package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 张郃【巧变】：弃一张手牌跳过判定 / 摸牌 / 出牌 / 弃牌阶段。
 * 跳过摸牌：获得 1-2 名有手牌角色各一张手牌；跳过出牌：移动场上一张牌。
 */
final class ZhangHeSkills {

    private ZhangHeSkills() {
    }

    /**
     * 当前阶段开始时尝试询问【巧变】。返回 true 表示已经挂起询问。
     * 每个「回合 + 阶段」只问一次，避免放弃后被反复询问。
     */
    static boolean tryQiaobian(Game g, Player p, Phase phase) {
        if (g == null || p == null || !p.isAlive() || !g.isPlaying()) return false;
        if (phase == Phase.PREPARE || phase == Phase.END) return false;
        if (!p.hasSkill(Skill.QIAOBIAN) || p.getHand().isEmpty()) return false;
        int key = g.getRound() * 10000 + phase.ordinal();
        if (p.getQiaobianAskedKey() == key) return false;
        p.setQiaobianAskedKey(key);
        Pending pd = new Pending();
        pd.setType(Pending.Type.QIAOBIAN);
        pd.setSeat(p.getSeat());
        pd.setNeed(1);
        pd.setMinNeed(1);
        pd.setMaxNeed(1);
        pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【巧变】：是否弃置一张手牌，跳过本" + phase.getCn() + "阶段？");
        g.setPending(pd);
        g.log("【巧变】询问【" + p.getName() + "】是否弃一张手牌跳过" + phase.getCn() + "阶段");
        g.touch();
        return true;
    }

    /** 【巧变】：cardIds 为空表示放弃；否则弃一张手牌并跳过当前阶段 */
    static void qiaobian(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QIAOBIAN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【巧变】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        Phase phase = g.getPhase();
        List<Integer> ids = cardIds == null ? List.of() : cardIds;

        if (ids.isEmpty()) {
            g.setPending(null);
            g.log("【巧变】" + p.getName() + " 放弃发动");
            switch (phase) {
                case JUDGE -> DrawPhaseEngine.judgePhase(g);
                case DRAW -> JudgeEngine.afterJudgePhase(g, p);
                case PLAY -> { /* 继续正常出牌 */ }
                case DISCARD -> GameEngine.enterDiscardPhase(g);
                default -> { }
            }
            g.touch();
            return;
        }
        if (ids.size() != 1) throw new IllegalArgumentException("【巧变】需要弃置 1 张手牌");
        Card cost = p.getHand().stream().filter(c -> c.getId() == ids.get(0)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("这张牌不在你的手牌里"));
        p.getHand().remove(cost);
        toDiscard(g, cost);
        g.setPending(null);
        g.log("【巧变】" + p.getName() + " 弃置 " + cost.getType().getCn() + "（"
                + cost.getLabel() + "），跳过" + phase.getCn() + "阶段");

        switch (phase) {
            case JUDGE -> {
                // 判定区的牌保留，直接进入摸牌阶段
                JudgeEngine.afterJudgePhase(g, p);
            }
            case DRAW -> {
                List<Integer> seats = new ArrayList<>();
                for (Player t : g.getPlayers()) {
                    if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) continue;
                    if (t.getHand().isEmpty()) continue;
                    seats.add(t.getSeat());
                }
                if (seats.isEmpty()) {
                    g.log("【巧变】没有可拿牌的角色，跳过摸牌阶段");
                    enterPlayPhase(g, p);
                } else {
                    Pending take = new Pending();
                    take.setType(Pending.Type.QIAOBIAN_TAKE);
                    take.setSeat(p.getSeat());
                    take.setOptions(seats);
                    take.setMinNeed(1);
                    take.setMaxNeed(2);
                    take.setPrompt("【巧变】：选择一至两名有手牌的其他角色，各获得其一张手牌"
                            + "（可放弃）");
                    g.setPending(take);
                }
            }
            case PLAY -> startQiaobianMove(g, p);
            case DISCARD -> GameEngine.endPhase(g);
            default -> { }
        }
        g.touch();
    }

    // ==================== 跳过摸牌：获得 1-2 名角色各一张手牌 ====================

    static void qiaobianTake(Game g, int seat, List<Integer> targetSeats) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QIAOBIAN_TAKE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【巧变】的拿牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        List<Integer> picks = targetSeats == null ? new ArrayList<>()
                : targetSeats.stream().filter(java.util.Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (picks.size() > 2) throw new IllegalArgumentException("【巧变】最多选择两名角色");
        for (Integer s : picks) {
            if (!pd.getOptions().contains(s)) {
                throw new IllegalArgumentException("【巧变】只能选择有手牌的其他角色");
            }
        }
        g.setPending(null);
        List<String> got = new ArrayList<>();
        for (Integer s : picks) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive() || t.getHand().isEmpty()) continue;
            Card c = t.getHand().remove(RND.nextInt(t.getHand().size()));
            p.getHand().add(c);
            got.add("【" + t.getName() + "】的 " + c.getType().getCn() + "（" + c.getLabel() + "）");
        }
        if (got.isEmpty()) {
            g.log("【巧变】" + p.getName() + " 没有获得牌");
        } else {
            g.log("【巧变】" + p.getName() + " 获得 " + String.join("、", got));
        }
        enterPlayPhase(g, p);
        g.touch();
    }

    // ==================== 跳过出牌：移动场上的一张牌 ====================

    private static void startQiaobianMove(Game g, Player p) {
        List<Integer> fieldCards = new ArrayList<>();
        List<Integer> targets = new ArrayList<>();
        for (Player t : g.getPlayers()) {
            if (t == null || !t.isAlive()) continue;
            t.getAllEquips().forEach(c -> fieldCards.add(c.getId()));
            t.getJudges().forEach(c -> fieldCards.add(c.getId()));
            targets.add(t.getSeat());
        }
        if (fieldCards.isEmpty() || targets.size() < 2) {
            g.log("【巧变】场上没有可移动的牌，跳过出牌阶段后直接进入弃牌阶段");
            GameEngine.enterDiscardPhase(g);
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.QIAOBIAN_MOVE);
        pd.setSeat(p.getSeat());
        pd.setOptions(fieldCards);
        pd.setSeatOptions(targets);
        pd.setPrompt("【巧变】：选择场上一张牌（判定区 / 装备区）和一名目标角色，将该牌移到其对应区域；"
                + "也可以放弃");
        g.setPending(pd);
        g.touch();
    }

    /** 【巧变】移牌：moveCardId 为空表示放弃 */
    static void qiaobianMove(Game g, int seat, Integer moveCardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QIAOBIAN_MOVE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【巧变】的移牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (moveCardId == null || targetSeat == null) {
            g.setPending(null);
            g.log("【巧变】" + p.getName() + " 放弃移牌");
            GameEngine.enterDiscardPhase(g);
            g.touch();
            return;
        }
        Player from = NewGeneralSkills.findFieldCardOwner(g, moveCardId);
        if (from == null) throw new IllegalArgumentException("场上没有这张牌");
        Card moveCard = from.getAllEquips().stream().filter(c -> c.getId() == moveCardId)
                .findFirst()
                .orElseGet(() -> from.getJudges().stream().filter(c -> c.getId() == moveCardId)
                        .findFirst().orElse(null));
        Player to = g.playerAt(targetSeat);
        if (moveCard == null) throw new IllegalArgumentException("这张牌不在可移动的区域");
        if (to == null || !to.isAlive()) throw new IllegalArgumentException("目标角色已阵亡");
        if (!NewGeneralSkills.canMoveCardTo(from, moveCard, to)) {
            throw new IllegalArgumentException("目标角色的对应区域已有牌 / 已废除，不能移动到那里");
        }
        boolean isEquip = from.getAllEquips().stream().anyMatch(c -> c.getId() == moveCard.getId());
        if (isEquip) {
            Card moved = takeVisibleCard(g, from, moveCard.getId());
            NewGeneralSkills.putEquipOn(to, moved);
            g.log("【巧变】" + p.getName() + " 把【" + from.getName() + "】的 "
                    + moved.getType().getCn() + "（" + moved.getLabel() + "）移到【"
                    + to.getName() + "】的装备区");
        } else {
            from.getJudges().removeIf(c -> c.getId() == moveCard.getId());
            to.getJudges().add(moveCard);
            g.log("【巧变】" + p.getName() + " 把【" + from.getName() + "】判定区的 "
                    + moveCard.getShowType().getCn() + "（" + moveCard.getLabel() + "）移到【"
                    + to.getName() + "】的判定区");
        }
        g.setPending(null);
        GameEngine.enterDiscardPhase(g);
        g.touch();
    }

    /** 进入出牌阶段：先问【巧变】是否跳过，否则正常出牌 */
    static void enterPlayPhase(Game g, Player p) {
        g.setPhase(Phase.PLAY);
        // 刘禅【放权】：出牌阶段开始时可跳过整个出牌阶段
        if (LiuShanSkills.startFangquan(g, p)) return;
        if (tryQiaobian(g, p, Phase.PLAY)) return;
        g.touch();
    }
}