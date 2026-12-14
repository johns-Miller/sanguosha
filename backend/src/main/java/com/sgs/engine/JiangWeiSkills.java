package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.CardType;
import com.sgs.model.Game;
import com.sgs.model.Pending;
import com.sgs.model.Player;
import com.sgs.model.Skill;

import java.util.ArrayList;
import java.util.List;

import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;

/** 姜维：挑衅 / 志继 */
final class JiangWeiSkills {
    private JiangWeiSkills() {}

    // ==================== 志继 ====================

    /** 准备阶段：没有手牌时触发志继。返回 true 表示已生成选项，后续准备流程等待选择。 */
    static boolean maybeZhiji(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.ZHIJI)
                || p.isZhijiUsed() || !p.getHand().isEmpty()) {
            return false;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.ZHIJI);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setOptions(new ArrayList<>(List.of(1, 2)));
        pd.setPrompt("【志继】请选择：1.回复1点体力；2.摸两张牌");
        g.setPending(pd);
        g.log("【志继】" + p.getName() + " 准备觉醒");
        g.touch();
        return true;
    }

    static void zhiji(Game g, int seat, int option) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.ZHIJI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有待处理的【志继】");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.ZHIJI) || p.isZhijiUsed()) {
            throw new IllegalArgumentException("【志继】状态异常");
        }
        if (option != 1 && option != 2) {
            throw new IllegalArgumentException("【志继】请选择 1 或 2");
        }
        g.setPending(null);
        p.setZhijiUsed(true);
        if (option == 1) {
            if (p.getHp() < p.getMaxHp()) p.setHp(p.getHp() + 1);
            g.log("【志继】" + p.getName() + " 回复1点体力");
        } else {
            drawCards(g, p, 2);
            g.log("【志继】" + p.getName() + " 摸两张牌");
        }
        int newMax = Math.max(1, p.getMaxHp() - 1);
        p.setMaxHp(newMax);
        if (p.getHp() > newMax) p.setHp(newMax);
        if (!p.hasSkill(Skill.GUANXING)) {
            p.getSkills().add(Skill.GUANXING);
        }
        g.log("【志继】" + p.getName() + " 体力上限减1，获得「观星」");
        if (g.isPlaying() && p.isAlive()) {
            GameEngine.startPreparePhase(g, p);
        }
        g.touch();
    }

    // ==================== 挑衅 ====================

    static void tiaoxin(Game g, Player p, List<Integer> targets) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.TIAOXIN)) {
            throw new IllegalArgumentException("你的武将没有【挑衅】");
        }
        if (p.isTiaoxinUsed()) throw new IllegalArgumentException("【挑衅】本出牌阶段已发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【挑衅】请选择一名其他角色");
        }
        Player target = g.playerAt(targets.get(0));
        if (target == null || !target.isAlive() || target.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("【挑衅】目标无效");
        }
        if (!inAttackRange(g, target, p)) {
            throw new IllegalArgumentException("【挑衅】该角色的攻击范围内没有你");
        }
        p.setTiaoxinUsed(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.TIAOXIN);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(p.getSeat());
        pd.setOptions(respOptions(g, target, CardType.SHA));
        pd.setPrompt("【挑衅】" + p.getName() + " 令你使用一张【杀】，否则其弃置你一张牌");
        g.setPending(pd);
        g.log("【挑衅】" + p.getName() + " 令 " + target.getName() + " 使用【杀】");
        g.touch();
    }

    /** 目标选择不出【杀】：挑衅者弃置目标一张牌。 */
    static void declineTiaoxin(Game g, Pending pd) {
        Player target = g.playerAt(pd.getSeat());
        Player user = g.playerAt(pd.getSourceSeat());
        g.setPending(null);
        if (user == null || !user.isAlive() || target == null || !target.isAlive()) {
            g.touch();
            return;
        }
        List<Card> visible = new ArrayList<>(target.getAllEquips());
        visible.addAll(target.getJudges());
        if (!visible.isEmpty()) {
            Pending pick = new Pending();
            pick.setType(Pending.Type.PICK_CARD);
            pick.setSeat(user.getSeat());
            pick.setSourceSeat(target.getSeat());
            pick.setNeed(0);
            pick.setOptions(visible.stream().map(Card::getId).collect(java.util.stream.Collectors.toList()));
            pick.setPrompt("【挑衅】请选择要弃置【" + target.getName() + "】的哪张牌");
            g.setPending(pick);
            g.touch();
            return;
        }
        Card taken = takeHandRandom(target);
        if (taken != null) {
            settleGuohe(g, user, target, taken, false, true, "挑衅");
        } else {
            g.log("【挑衅】" + target.getName() + " 没有可弃置的牌");
        }
        g.touch();
    }

    /** 目标对挑衅者使用了【杀】。 */
    static void afterTiaoxinSha(Game g, Pending pd, Card played) {
        Player target = g.playerAt(pd.getSeat());
        Player user = g.playerAt(pd.getSourceSeat());
        g.setPending(null);
        if (target == null || !target.isAlive() || user == null || !user.isAlive()) {
            g.touch();
            return;
        }
        CardType shaType = played.getType().isSha() ? played.getType() : CardType.SHA;
        if (played.getType() != shaType) played.setAsType(shaType);
        playFromHand(g, target, played);
        g.log("【挑衅】" + target.getName() + " 对 " + user.getName()
                + " 使用【" + shaType.getCn() + "】" + played.getLabel());
        askShan(g, target, user.getSeat(), played, new ArrayList<>(), shaType, 0);
        g.touch();
    }
}
