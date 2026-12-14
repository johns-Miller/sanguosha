package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.DrawPhaseEngine.*;

/**
 * 准备阶段的判定类技能（诸葛亮【观星】、甄姬【洛神】），
 * 以及判定阶段结束 → 摸牌阶段 / 弃牌阶段的衔接。
 */
final class JudgeEngine {

    private JudgeEngine() {}


    /** 观星：亮出牌堆顶 X 张（X = 存活人数，至多 5），等玩家调整顺序 */
    static void startGuanxing(Game g, Player p) {
        int alive = (int) g.getPlayers().stream().filter(x -> x != null && x.isAlive()).count();
        int x = Math.min(5, Math.max(1, alive));
        x = Math.min(x, g.getDeck().size());
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < x; i++) cards.add(g.getDeck().remove(0));
        Pending pd = new Pending();
        pd.setType(Pending.Type.GUANXING);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setRevealedCards(cards);
        pd.setOptions(cards.stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【观星】：观看牌堆顶 " + x + " 张牌，可调整顺序，或把任意张牌置于牌堆底");
        g.setPending(pd);
        g.log("【观星】" + p.getName() + " 观看牌堆顶 " + x + " 张牌");
        g.touch();
    }

    /** 观星结算：topOrder 按顺序放回牌堆顶，bottomOrder 依次置于牌堆底 */
    static void resolveGuanxing(Game g, int seat, List<Integer> topOrder,
                                       List<Integer> bottomOrder) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GUANXING) {
            throw new IllegalArgumentException("当前没有【观星】的询问");
        }
        if (pd.getSeat() != seat) throw new IllegalArgumentException("当前不是你的【观星】");
        Player p = g.playerAt(seat);
        List<Card> cards = pd.getRevealedCards() == null ? new ArrayList<>() : pd.getRevealedCards();
        List<Integer> top = topOrder == null ? new ArrayList<>() : new ArrayList<>(topOrder);
        List<Integer> bottom = bottomOrder == null ? new ArrayList<>() : new ArrayList<>(bottomOrder);
        List<Integer> all = new ArrayList<>();
        all.addAll(top);
        all.addAll(bottom);
        List<Integer> ids = cards.stream().map(Card::getId).collect(Collectors.toList());
        if (all.size() != ids.size() || !all.containsAll(ids) || !ids.containsAll(all)) {
            throw new IllegalArgumentException("【观星】需要把亮出的牌全部安排：放回牌堆顶或置于牌堆底");
        }
        List<Card> topCards = new ArrayList<>();
        for (Integer id : top) topCards.add(cards.stream()
                .filter(c -> c.getId() == id).findFirst().orElseThrow());
        List<Card> bottomCards = new ArrayList<>();
        for (Integer id : bottom) bottomCards.add(cards.stream()
                .filter(c -> c.getId() == id).findFirst().orElseThrow());
        g.getDeck().addAll(0, topCards);
        g.getDeck().addAll(bottomCards);
        g.setPending(null);
        g.log("【观星】" + (p == null ? "" : p.getName()) + " 把 " + topCards.size()
                + " 张牌放回牌堆顶，"
                + (bottomCards.isEmpty() ? "没有牌置于牌堆底" : bottomCards.size() + " 张牌置于牌堆底"));
        afterPreparePhase(g, p);
        g.touch();
    }

    // ==================== 甄姬【洛神】 ====================

    static void startLuoshen(Game g, Player p) {
        g.setLuoshenCards(new ArrayList<>());
        g.log("【洛神】" + p.getName() + " 开始判定");
        luoshenJudge(g, p);
    }

    /** 洛神的一次判定；鬼道 / 鬼才挂起时直接 return，由 resumeJudge 续跑 */
    static void luoshenJudge(Game g, Player p) {
        if (!g.isPlaying() || p == null || !p.isAlive()) { finishLuoshen(g, p); return; }
        if (g.getDeck().isEmpty() && g.getDiscard().isEmpty()) { finishLuoshen(g, p); return; }
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.LUOSHEN);
        jr.setOwnerSeat(p.getSeat());
        g.setJudgeResume(jr);
        Card c = performJudge(g, p, "洛神");
        if (c == null) return;
        g.setJudgeResume(null);
        luoshenApply(g, p, c);
    }

    static void luoshenApply(Game g, Player p, Card c) {
        if (c == null) { finishLuoshen(g, p); return; }
        if (c.getSuit() != null && !c.getSuit().isRed()) {
            g.getLuoshenCards().add(c);
            g.log("【洛神】判定 " + c.getLabel() + " 为黑色，收入囊中并继续判定");
            luoshenJudge(g, p);
        } else {
            g.log("【洛神】判定 " + c.getLabel() + " 为红色，洛神结束");
            toDiscard(g, c);
            finishLuoshen(g, p);
        }
    }

    static void finishLuoshen(Game g, Player p) {
        List<Card> got = g.getLuoshenCards();
        g.setLuoshenCards(new ArrayList<>());
        if (p != null && got != null && !got.isEmpty()) {
            p.getHand().addAll(got);
            g.log("【洛神】" + p.getName() + " 获得 " + got.size() + " 张黑色判定牌："
                    + cardList(got));
        }
        if (!g.isPlaying()) return;
        afterPreparePhase(g, p);
    }

    /** 判定阶段结束（可能被鬼道挂起后异步走到这里）：进入摸牌阶段 */
    static void afterJudgePhase(Game g, Player p) {
        if (!g.isPlaying() || p == null || !p.isAlive()) return;

        g.setPhase(Phase.DRAW);
        // 张郃【巧变】：摸牌阶段开始时可弃一张手牌跳过
        if (!p.isSkipDraw() && ZhangHeSkills.tryQiaobian(g, p, Phase.DRAW)) return;
        // 鲁肃【好施】：摸牌阶段开始，先问是否多摸两张
        if (!p.isSkipDraw() && p.hasSkill(Skill.HAOSHI)) {
            LuSuSkills.startHaoshi(g, p);
            return;
        }
        if (!p.isSkipDraw() && p.hasSkill(Skill.SHUANGXIONG)) {
            RebelSkills.startShuangxiong(g, p);
            return;
        }
        if (!p.isSkipDraw() && p.hasSkill(Skill.TUXI)) {
            startTuxi(g, p);
            return;
        }
        if (!p.isSkipDraw() && p.hasSkill(Skill.SHELIE)) {
            startShelie(g, p);
            return;
        }
        if (!p.isSkipDraw() && p.hasSkill(Skill.LUOYI)) {
            startLuoyi(g, p);
            return;
        }
        // 孟获【再起】：摸牌阶段开始时，若已受伤可放弃摸牌改为亮牌回血
        if (!p.isSkipDraw() && p.hasSkill(Skill.ZAIQI) && WarlordSkills.startZaiqi(g, p)) {
            return;
        }
        normalDraw(g, p);
    }

    /** 正常摸牌阶段（不触发摸牌阶段开始时的技能），供双雄放弃等流程复用 */
    static void normalDraw(Game g, Player p) {
        int drawCount = 2;
        // 龙虎斗：1 号位（轮次锚点）的第一个摸牌阶段只摸 1 张，削弱先手压制
        if (g.isDragonTiger() && g.getRound() == 1 && p.getSeat() == g.getRoundAnchorSeat()) {
            drawCount = 1;
            g.log("【龙虎斗】" + p.getName() + " 作为 1 号位，首个摸牌阶段只摸 1 张牌");
        }
        if (p.hasSkill(Skill.YINGZI)) {
            drawCount += 1;
            g.log("【英姿】" + p.getName() + " 摸牌阶段额外摸 1 张牌");
        }
        if (p.isSkipDraw()) {
            drawCount = 0;
            p.setSkipDraw(false);
            g.log(p.getName() + " 受兵粮寸断影响，跳过摸牌");
            // 徐晃【截辎】：一名其他角色跳过摸牌阶段后，徐晃摸一张牌
            ThreeGeneralsSkills.notifyDrawSkipped(g, p);
        }
        if (drawCount > 0) {
            drawCards(g, p, drawCount);
            g.log(p.getName() + " 摸 " + drawCount + " 张牌");
        }

        finishDrawPhase(g, p, drawCount);
    }

    /** 摸牌阶段收尾：七星替换（若摸到牌）→ 出牌阶段 */
    static void finishDrawPhase(Game g, Player p, int drawCount) {
        // 七星：摸牌阶段结束时，可用至少一张手牌替换等量的【星】
        if (drawCount > 0 && p.hasSkill(Skill.QIXING)
                && !p.getStars().isEmpty() && !p.getHand().isEmpty()) {
            startQixingReplace(g, p);
            return;
        }
        afterDrawPhase(g, p);
    }

}
