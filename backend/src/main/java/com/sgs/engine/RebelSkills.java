package com.sgs.engine;

import com.sgs.model.BaonueCtx;
import com.sgs.model.Card;
import com.sgs.model.CardType;
import com.sgs.model.Game;
import com.sgs.model.GeneralInfo;
import com.sgs.model.JudgeResume;
import com.sgs.model.Pending;
import com.sgs.model.Player;
import com.sgs.model.Role;
import com.sgs.model.Skill;
import com.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

import static com.sgs.engine.CombatEngine.enterDying;
import static com.sgs.engine.DrawPhaseEngine.performJudge;
import static com.sgs.engine.JudgeEngine.finishDrawPhase;
import static com.sgs.engine.JudgeEngine.normalDraw;
import static com.sgs.engine.PlayEngine.castTrick;
import static com.sgs.engine.PlayEngine.useJiu;
import static com.sgs.engine.SkillEngine.juejingSettle;

/**
 * 颜良文丑 / 董卓的技能。
 *
 * 双雄是摸牌阶段开始时的可选判定；酒池是出牌阶段的黑桃手牌转化；
 * 肉林在 PlayEngine 的【杀】响应里处理；崩坏在结束阶段询问；
 * 暴虐是主公技，伤害结束后排队判定。
 */
final class RebelSkills {

    private RebelSkills() {}

    // ==================== 颜良文丑：双雄 ====================

    static void startShuangxiong(Game g, Player p) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.SHUANGXIONG);
        pd.setSeat(p.getSeat());
        pd.setPrompt("【双雄】：是否放弃摸牌，进行判定？若如此做，你获得判定牌，"
                + "本回合可将与判定牌颜色不同的一张手牌当【决斗】使用");
        g.setPending(pd);
        g.log("【双雄】询问【" + p.getName() + "】是否放弃摸牌并进行判定");
        g.touch();
    }

    static void shuangxiong(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHUANGXIONG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【双雄】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (!active) {
            g.log("【双雄】" + p.getName() + " 放弃发动，正常摸牌");
            normalDraw(g, p);
            g.touch();
            return;
        }
        g.log("【双雄】" + p.getName() + " 放弃摸牌，进行判定");
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.SHUANGXIONG);
        jr.setOwnerSeat(p.getSeat());
        g.setJudgeResume(jr);
        Card result = performJudge(g, p, "双雄");
        if (result == null) return;
        g.setJudgeResume(null);
        afterShuangxiongJudge(g, p, result);
    }

    static void afterShuangxiongJudge(Game g, Player p, Card result) {
        if (g == null || p == null || !p.isAlive() || result == null) return;
        result.setAsType(null);
        p.getHand().add(result);
        boolean red = result.getSuit() != null && result.getSuit().isRed();
        p.setShuangxiongActive(true);
        p.setShuangxiongRed(red);
        g.log("【双雄】" + p.getName() + " 获得判定牌 " + result.getLabel()
                + "（" + (red ? "红色" : "黑色") + "），本回合可将颜色不同的手牌当【决斗】使用");
        finishDrawPhase(g, p, 0);
        g.touch();
    }

    // ==================== 董卓：酒池 ====================

    static void jiuchi(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【酒池】请选择一张黑桃手牌");
        }
        if (targets != null && !targets.isEmpty()) {
            throw new IllegalArgumentException("【酒池】不需要选择目标");
        }
        Card card = p.getHand().stream()
                .filter(c -> c.getId() == cardIds.get(0))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("【酒池】请选择自己的手牌"));
        if (card.getSuit() != Suit.SPADE) {
            throw new IllegalArgumentException("【酒池】只能将黑桃手牌当【酒】使用");
        }
        g.log("【酒池】" + p.getName() + " 将黑桃手牌 " + card.getLabel() + " 当【酒】使用");
        card.setAsType(CardType.JIU);
        useJiu(g, p, card);
    }

    // ==================== 颜良文丑：双雄转化【决斗】 ====================

    static void shuangxiong(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (!p.isShuangxiongActive()) {
            throw new IllegalArgumentException("本回合还没有发动【双雄】");
        }
        if (p.isShuangxiongUsed()) {
            throw new IllegalArgumentException("本回合已经使用过【双雄】的【决斗】");
        }
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【双雄】请选择一张手牌");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【双雄】请选择一名目标角色");
        }
        Card card = p.getHand().stream()
                .filter(c -> c.getId() == cardIds.get(0))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("【双雄】请选择自己的手牌"));
        boolean red = card.getSuit() != null && card.getSuit().isRed();
        if (red == p.isShuangxiongRed()) {
            throw new IllegalArgumentException("【双雄】只能选择与判定牌颜色不同的手牌");
        }
        g.log("【双雄】" + p.getName() + " 将 " + card.getLabel() + " 当【决斗】使用");
        card.setAsType(CardType.JUEDOU);
        p.setShuangxiongUsed(true);
        castTrick(g, p, card, CardType.JUEDOU, targets, "双雄");
    }

    // ==================== 董卓：崩坏 ====================

    static boolean hasLowerHp(Game g, Player p) {
        if (g == null || p == null) return false;
        for (Player x : g.getPlayers()) {
            if (x != null && x != p && x.isAlive() && x.getHp() < p.getHp()) return true;
        }
        return false;
    }

    static void startBengkui(Game g, Player p) {
        p.setBengkuiDone(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.BENGKUI);
        pd.setSeat(p.getSeat());
        pd.setOptions(List.of(1, 2));
        pd.setPrompt("【崩坏】：有体力值小于你的角色，请选择：1. 失去 1 点体力；2. 减 1 点体力上限");
        g.setPending(pd);
        g.log("【崩坏】询问【" + p.getName() + "】：失去 1 点体力，或减 1 点体力上限");
        g.touch();
    }

    static void bengkui(Game g, int seat, int option) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BENGKUI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【崩坏】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (option == 1) {
            p.setHp(p.getHp() - 1);
            g.log("【崩坏】" + p.getName() + " 选择失去 1 点体力，体力 "
                    + Math.max(0, p.getHp()) + "/" + p.getMaxHp());
            if (p.getHp() <= 0) {
                g.setBengkuiResumeSeat(p.getSeat());
                enterDying(g, p, null);
                if (g.getPending() != null) {
                    g.touch();
                    return;
                }
                g.setBengkuiResumeSeat(-1);
                // 没有人救回：角色已死亡（或游戏已结束），不能再继续其结束阶段
                if (!p.isAlive() || !g.isPlaying()) {
                    g.touch();
                    return;
                }
            }
        } else if (option == 2) {
            p.setMaxHp(Math.max(1, p.getMaxHp() - 1));
            if (p.getHp() > p.getMaxHp()) p.setHp(p.getMaxHp());
            g.log("【崩坏】" + p.getName() + " 选择减 1 点体力上限，体力 "
                    + p.getHp() + "/" + p.getMaxHp());
        } else {
            throw new IllegalArgumentException("【崩坏】请选择 1 或 2");
        }
        GameEngine.endPhaseAfterJushou(g, p);
        g.touch();
    }

    // ==================== 董卓：暴虐 ====================

    static void queueBaonue(Game g, Player source, Player lord) {
        if (g == null || source == null || lord == null || source == lord) return;
        if (!source.isAlive() || !lord.isAlive() || !lord.hasSkill(Skill.BAONUE)
                || lord.getRole() != Role.LORD) return;
        if (!"群".equals(GeneralInfo.kingdomOf(source.getGeneral()))) return;
        g.getBaonueQueue().add(new BaonueCtx(source.getSeat(), lord.getSeat()));
    }

    static void baonueSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        while (!g.getBaonueQueue().isEmpty()) {
            BaonueCtx ctx = g.getBaonueQueue().remove(0);
            Player source = g.playerAt(ctx.getSourceSeat());
            Player lord = g.playerAt(ctx.getLordSeat());
            if (source == null || !source.isAlive()) continue;
            if (lord == null || !lord.isAlive() || !lord.hasSkill(Skill.BAONUE)) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.BAONUE);
            pd.setSeat(source.getSeat());
            pd.setSourceSeat(source.getSeat());
            pd.setTargetSeat(lord.getSeat());
            pd.setPrompt("【暴虐】：是否进行判定？若为黑桃，主公【" + lord.getName() + "】回复 1 点体力");
            g.setPending(pd);
            g.log("【暴虐】询问【" + source.getName() + "】是否进行判定");
            g.touch();
            return;
        }
    }

    static void baonue(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BAONUE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【暴虐】询问");
        }
        Player source = g.playerAt(seat);
        Player lord = g.playerAt(pd.getTargetSeat());
        g.setPending(null);
        if (!active) {
            g.log("【暴虐】" + (source == null ? "?" : source.getName()) + " 放弃判定");
            juejingSettle(g);
            g.touch();
            return;
        }
        if (source == null || !source.isAlive() || lord == null || !lord.isAlive()) {
            juejingSettle(g);
            g.touch();
            return;
        }
        g.log("【暴虐】" + source.getName() + " 进行判定");
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.BAONUE);
        jr.setOwnerSeat(source.getSeat());
        jr.setSourceSeat(source.getSeat());
        jr.setTargetSeat(lord.getSeat());
        g.setJudgeResume(jr);
        Card result = performJudge(g, source, "暴虐");
        if (result == null) return;
        g.setJudgeResume(null);
        afterBaonueJudge(g, source, lord, result);
    }

    static void afterBaonueJudge(Game g, Player source, Player lord, Card result) {
        if (source != null && source.isAlive() && lord != null && lord.isAlive()
                && result != null && result.getSuit() == Suit.SPADE) {
            if (lord.getHp() < lord.getMaxHp()) {
                lord.setHp(lord.getHp() + 1);
                g.log("【暴虐】判定为黑桃，" + lord.getName() + " 回复 1 点体力，体力 "
                        + lord.getHp() + "/" + lord.getMaxHp());
            } else {
                g.log("【暴虐】判定为黑桃，但" + lord.getName() + "体力已满");
            }
        } else {
            g.log("【暴虐】判定不为黑桃，效果取消");
        }
        juejingSettle(g);
        g.touch();
    }

    /** 兼容旧代码：双雄判定后由这里获得判定牌（不再经过 DrawPhase 的七星替换） */
    static void finishShuangxiong(Game g, Player p, Card result) {
        afterShuangxiongJudge(g, p, result);
    }

    /** 伤害来源为群势力时，尝试把暴虐加入队列 */
    static void maybeQueueBaonue(Game g, Player source, Player target) {
        if (source == null || target == null || source == target) return;
        Player lord = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getRole() == Role.LORD
                        && x.hasSkill(Skill.BAONUE))
                .findFirst().orElse(null);
        if (lord != null) queueBaonue(g, source, lord);
    }

    /** 供外部调用的酒池校验（当前没有额外目标要求） */
    static boolean canJiuchi(Player p, Card card) {
        return p != null && p.hasSkill(Skill.JIUCHI) && card != null && card.getSuit() == Suit.SPADE;
    }

    /** 供外部调用的双雄颜色判断 */
    static boolean canShuangxiongCard(Player p, Card card) {
        if (p == null || card == null || !p.isShuangxiongActive()) return false;
        boolean red = card.getSuit() != null && card.getSuit().isRed();
        return red != p.isShuangxiongRed();
    }
}
