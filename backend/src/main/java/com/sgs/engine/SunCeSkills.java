package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;

import static com.sgs.engine.EngineUtils.*;

/** 孙策：【激昂】【魂姿】【制霸】。 */
final class SunCeSkills {

    private SunCeSkills() {}

    // ==================== 激昂 ====================

    /** 使用红色【杀】或【决斗】指定目标后摸一张牌 */
    static void jiangOnUse(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.JIANG)) return;
        drawCards(g, p, 1);
        g.log("【激昂】" + p.getName() + " 使用红色【杀】/【决斗】，摸 1 张牌");
    }

    /** 成为红色【杀】或【决斗】的目标后摸一张牌 */
    static void jiangOnTarget(Game g, Player p, String reason) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.JIANG)) return;
        drawCards(g, p, 1);
        g.log("【激昂】" + p.getName() + " 成为" + reason + "的目标，摸 1 张牌");
    }

    // ==================== 魂姿 ====================

    /** 觉醒技：准备阶段体力为 1 时减 1 点上限，获得英姿、英魂 */
    static void maybeHunzi(Game g, Player p) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.HUNZI)
                || p.isHunziUsed() || p.getHp() != 1) {
            return;
        }
        p.setHunziUsed(true);
        p.setMaxHp(Math.max(1, p.getMaxHp() - 1));
        p.setHp(Math.min(p.getHp(), p.getMaxHp()));
        if (!p.getSkills().contains(Skill.YINGZI)) p.getSkills().add(Skill.YINGZI);
        if (!p.getSkills().contains(Skill.YINGHUN)) p.getSkills().add(Skill.YINGHUN);
        // 英姿：手牌上限等于体力上限
        p.setHandLimitByMaxHp(true);
        g.log("【魂姿】" + p.getName() + " 体力为 1，减 1 点体力上限，获得【英姿】和【英魂】");
    }

    // ==================== 制霸 ====================

    /** 吴势力角色的出牌阶段：向主公孙策发起拼点 */
    static void zhibaaStart(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!"吴".equals(GeneralInfo.kingdomOf(p))) {
            throw new IllegalArgumentException("【制霸】只有吴势力角色可以发动");
        }
        if (p.isZhibaaUsed()) throw new IllegalArgumentException("【制霸】本出牌阶段已经发动过了");
        if (cardId == null) throw new IllegalArgumentException("请选择一张手牌拼点");
        Player lord = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getRole() == Role.LORD
                        && x.hasSkill(Skill.ZHIBAA))
                .findFirst().orElse(null);
        if (lord == null) throw new IllegalArgumentException("场上没有拥有【制霸】的主公孙策");
        if (lord.getSeat() == seat) throw new IllegalArgumentException("不能与自己拼点");
        if (lord.getHand().isEmpty()) throw new IllegalArgumentException("孙策没有手牌，无法拼点");
        Card mine = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("手牌里没有这张牌"));
        p.getHand().remove(mine);
        p.setZhibaaUsed(true);
        g.log("【制霸】" + p.getName() + " 向孙策发起拼点，亮出【" + mine.getLabel()
                + "】（" + mine.getPointLabel() + " 点）");
        if (lord.isHunziUsed()) {
            Pending pd = new Pending();
            pd.setType(Pending.Type.ZHIBAA_ACCEPT);
            pd.setSeat(lord.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setRevealedCards(new ArrayList<>(List.of(mine)));
            pd.setPrompt("【制霸】" + p.getName() + " 与你拼点；你已发动【魂姿】，可以选择拒绝");
            g.setPending(pd);
            g.touch();
            return;
        }
        askZhibaaResp(g, lord, p, mine);
    }

    static void zhibaaAccept(Game g, int seat, boolean accept) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.ZHIBAA_ACCEPT || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【制霸】的拒绝询问");
        }
        Player lord = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        Card mine = pd.getRevealedCards().isEmpty() ? null : pd.getRevealedCards().get(0);
        g.setPending(null);
        if (lord == null || p == null || mine == null) { g.touch(); return; }
        if (!accept) {
            p.getHand().add(mine);
            g.log("【制霸】孙策拒绝与【" + p.getName() + "】拼点，拼点牌退回");
            g.touch();
            return;
        }
        if (lord.getHand().isEmpty()) {
            p.getHand().add(mine);
            g.log("【制霸】孙策没有手牌，拼点取消，拼点牌退回");
            g.touch();
            return;
        }
        askZhibaaResp(g, lord, p, mine);
    }

    private static void askZhibaaResp(Game g, Player lord, Player p, Card mine) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.ZHIBAA_RESP);
        pd.setSeat(lord.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setRevealedCards(new ArrayList<>(List.of(mine)));
        pd.setOptions(lord.getHand().stream().map(Card::getId).collect(java.util.stream.Collectors.toList()));
        pd.setPrompt("【制霸】" + p.getName() + " 亮出【" + mine.getLabel()
                + "】（" + mine.getPointLabel() + " 点），请选择一张手牌拼点");
        g.setPending(pd);
        g.touch();
    }

    static void zhibaaResp(Game g, int seat, Integer cardId) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.ZHIBAA_RESP || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【制霸】的拼点");
        }
        Player lord = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        Card mine = pd.getRevealedCards().isEmpty() ? null : pd.getRevealedCards().get(0);
        if (lord == null || p == null || mine == null) { g.setPending(null); g.touch(); return; }
        Card theirs = lord.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("手牌里没有这张牌"));
        lord.getHand().remove(theirs);
        g.setPending(null);
        int a = mine.getPoint();
        int b = theirs.getPoint();
        g.log("【制霸】拼点：" + p.getName() + " " + mine.getLabel() + "（" + a
                + " 点） vs 孙策 " + theirs.getLabel() + "（" + b + " 点）");
        if (a > b) {
            toDiscard(g, mine);
            toDiscard(g, theirs);
            g.log("【制霸】" + p.getName() + " 拼点获胜，两张拼点牌进入弃牌堆");
        } else {
            lord.getHand().add(mine);
            lord.getHand().add(theirs);
            g.log("【制霸】" + p.getName() + " 没赢，孙策获得两张拼点牌");
        }
        g.touch();
    }
}
