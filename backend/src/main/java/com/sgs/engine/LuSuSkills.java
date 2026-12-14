package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.JudgeEngine.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 鲁肃：【好施】摸牌阶段多摸两张、手牌过半后分一半给手牌最少的人；
 * 【缔盟】出牌阶段限一次，弃 X 张牌让两名角色交换手牌。
 */
final class LuSuSkills {

    private LuSuSkills() {
    }

    // ==================== 好施 ====================

    /** 摸牌阶段开始时：询问是否发动【好施】 */
    static void startHaoshi(Game g, Player p) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.HAOSHI);
        pd.setSeat(p.getSeat());
        pd.setOptions(List.of(1, 0));
        pd.setPrompt("【好施】：是否多摸两张牌？若如此做，摸牌后手牌数大于 5 时，"
                + "需要将一半（向下取整）的手牌交给一名手牌最少的其他角色");
        g.setPending(pd);
        g.log("【好施】询问【" + p.getName() + "】是否多摸两张牌");
        g.touch();
    }

    /** 【好施】：active=true 多摸两张，否则正常摸两张 */
    static void haoshi(Game g, int seat, Boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.HAOSHI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【好施】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (active == null || !active) {
            g.log("【好施】" + p.getName() + " 不发动，正常摸 2 张牌");
            normalDraw(g, p);
            g.touch();
            return;
        }
        drawCards(g, p, 4);
        g.log("【好施】" + p.getName() + " 多摸两张牌，共摸 4 张，当前手牌 " + p.getHand().size() + " 张");
        if (p.getHand().size() > 5) {
            startHaoshiGive(g, p);
        } else {
            finishDrawPhase(g, p, 4);
        }
        g.touch();
    }

    private static void startHaoshiGive(Game g, Player p) {
        int give = p.getHand().size() / 2;
        int min = Integer.MAX_VALUE;
        for (Player t : g.getPlayers()) {
            if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) continue;
            min = Math.min(min, t.getHand().size());
        }
        List<Integer> seats = new ArrayList<>();
        if (min != Integer.MAX_VALUE) {
            for (Player t : g.getPlayers()) {
                if (t != null && t.isAlive() && t.getSeat() != p.getSeat()
                        && t.getHand().size() == min) {
                    seats.add(t.getSeat());
                }
            }
        }
        if (give <= 0 || seats.isEmpty()) {
            finishDrawPhase(g, p, 4);
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.HAOSHI_GIVE);
        pd.setSeat(p.getSeat());
        pd.setNeed(give);
        pd.setMinNeed(give);
        pd.setMaxNeed(give);
        pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setSeatOptions(seats);
        pd.setPrompt("【好施】：请选择 " + give + " 张手牌，交给一名手牌最少的其他角色（当前最少 "
                + min + " 张）");
        g.setPending(pd);
        g.log("【好施】" + p.getName() + " 手牌 " + p.getHand().size() + " 张，需要交出 "
                + give + " 张");
        g.touch();
    }

    /** 【好施】交牌：cardIds 必须是手牌，targetSeat 必须是手牌最少的其他角色 */
    static void haoshiGive(Game g, int seat, List<Integer> cardIds, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.HAOSHI_GIVE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【好施】的交牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (targetSeat == null || !pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【好施】只能交给手牌最少的其他角色");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标角色已阵亡");
        List<Integer> ids = cardIds == null ? new ArrayList<>() : cardIds;
        if (ids.size() != pd.getNeed()) {
            throw new IllegalArgumentException("【好施】需要交出 " + pd.getNeed() + " 张手牌");
        }
        if (ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("不能重复选择同一张牌");
        }
        List<Card> cards = new ArrayList<>();
        for (Integer id : ids) {
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("这张牌不在你的手牌里"));
            cards.add(c);
        }
        p.getHand().removeAll(cards);
        target.getHand().addAll(cards);
        g.setPending(null);
        g.log("【好施】" + p.getName() + " 将 " + cards.size() + " 张手牌交给【"
                + target.getName() + "】：" + cardList(cards));
        skillActivated(g, p, Skill.HAOSHI);
        finishDrawPhase(g, p, 4);
        g.touch();
    }

    // ==================== 缔盟 ====================

    /** 【缔盟】：targets 必须正好是两名其他存活角色 */
    static void dimengStart(Game g, Player p, List<Integer> targets) {
        if (p.isDimengUsed()) throw new IllegalArgumentException("【缔盟】本出牌阶段已经发动过了");
        List<Integer> seats = targets == null ? List.of()
                : targets.stream().filter(java.util.Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (seats.size() != 2) throw new IllegalArgumentException("【缔盟】需要选择两名其他角色");
        List<Player> two = new ArrayList<>();
        for (Integer s : seats) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标角色已阵亡");
            if (t.getSeat() == p.getSeat()) throw new IllegalArgumentException("【缔盟】不能选择自己");
            two.add(t);
        }
        int x = Math.abs(two.get(0).getHand().size() - two.get(1).getHand().size());
        if (p.getHand().size() < x) {
            throw new IllegalArgumentException("【缔盟】需要弃置 " + x + " 张牌，你的手牌不足");
        }
        p.setDimengUsed(true);
        if (x == 0) {
            swapHands(g, two.get(0), two.get(1));
            g.log("【缔盟】" + p.getName() + " 令【" + two.get(0).getName() + "】与【"
                    + two.get(1).getName() + "】交换手牌（两人手牌数相同，无需弃牌）");
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.DIMENG);
        pd.setSeat(p.getSeat());
        pd.setNeed(x);
        pd.setMinNeed(x);
        pd.setMaxNeed(x);
        pd.setOptions(List.of(two.get(0).getSeat(), two.get(1).getSeat()));
        pd.setPrompt("【缔盟】：【" + two.get(0).getName() + "】与【" + two.get(1).getName()
                + "】手牌数相差 " + x + "，请弃置 " + x + " 张手牌，然后令两人交换手牌");
        g.setPending(pd);
        g.log("【缔盟】" + p.getName() + " 选择【" + two.get(0).getName() + "】与【"
                + two.get(1).getName() + "】，需要弃置 " + x + " 张牌");
        g.touch();
    }

    /** 【缔盟】弃牌并交换手牌 */
    static void dimeng(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.DIMENG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【缔盟】的弃牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        List<Integer> ids = cardIds == null ? new ArrayList<>() : cardIds;
        if (ids.size() != pd.getNeed()) {
            throw new IllegalArgumentException("【缔盟】需要弃置 " + pd.getNeed() + " 张手牌");
        }
        if (ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("不能重复选择同一张牌");
        }
        List<Card> cards = new ArrayList<>();
        for (Integer id : ids) {
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("这张牌不在你的手牌里"));
            cards.add(c);
        }
        p.getHand().removeAll(cards);
        cards.forEach(c -> toDiscard(g, c));
        Player a = g.playerAt(pd.getOptions().get(0));
        Player b = g.playerAt(pd.getOptions().get(1));
        g.setPending(null);
        g.log("【缔盟】" + p.getName() + " 弃置 " + cards.size() + " 张手牌：" + cardList(cards));
        if (a == null || b == null || !a.isAlive() || !b.isAlive()) {
            g.log("【缔盟】目标角色已阵亡，交换取消");
            g.touch();
            return;
        }
        swapHands(g, a, b);
        g.log("【缔盟】" + p.getName() + " 令【" + a.getName() + "】与【" + b.getName()
                + "】交换手牌");
        skillActivated(g, p, Skill.DIMENG);
        g.touch();
    }

    private static void swapHands(Game g, Player a, Player b) {
        List<Card> ha = new ArrayList<>(a.getHand());
        List<Card> hb = new ArrayList<>(b.getHand());
        a.getHand().clear();
        b.getHand().clear();
        a.getHand().addAll(hb);
        b.getHand().addAll(ha);
    }
}