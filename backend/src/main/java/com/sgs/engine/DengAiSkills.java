package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.sgs.engine.DrawPhaseEngine.performJudge;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 邓艾：【屯田】回合外失去牌后判定，非红桃判定牌成为【田】，锁定距离 -X；
 * 【凿险】觉醒：田 ≥3 时减 1 点体力上限并获得【急袭】；
 * 【急袭】把一张【田】当【顺手牵羊】使用。
 */
final class DengAiSkills {

    private DengAiSkills() {
    }

    // ==================== 屯田 ====================

    /**
     * 检测「回合外失去牌」：按手牌 + 装备 + 判定区的 id 快照做差。
     * 每次公开操作结算后调用一次，攒够次数再由 tuntianSettle 逐个询问。
     */
    static void tuntianCheck(Game g) {
        if (g == null || !g.isPlaying()) return;
        Player cur = g.currentPlayer();
        int curSeat = cur == null ? -1 : cur.getSeat();
        for (Player p : g.getPlayers()) {
            if (p == null) continue;
            Set<Integer> now = new HashSet<>();
            p.getHand().forEach(c -> now.add(c.getId()));
            p.getAllEquips().forEach(c -> now.add(c.getId()));
            p.getJudges().forEach(c -> now.add(c.getId()));
            if (!p.isAlive()) {
                g.getLastKnownCards().remove(p.getSeat());
                continue;
            }
            Set<Integer> old = g.getLastKnownCards().put(p.getSeat(), now);
            if (old == null) continue;
            int lost = 0;
            for (Integer id : old) {
                if (!now.contains(id)) lost++;
            }
            if (lost > 0 && p.hasSkill(Skill.TUNTIAN) && p.getSeat() != curSeat) {
                p.setTuntianPending(p.getTuntianPending() + lost);
            }
        }
    }

    /** 结算排队中的【屯田】：逐个询问是否判定 */
    static void tuntianSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.TUNTIAN)) continue;
            if (p.getTuntianPending() <= 0) continue;
            p.setTuntianPending(p.getTuntianPending() - 1);
            Pending pd = new Pending();
            pd.setType(Pending.Type.TUNTIAN);
            pd.setSeat(p.getSeat());
            pd.setPrompt("【屯田】：你于回合外失去了牌，是否进行判定？"
                    + "非红桃判定牌将置于你的武将牌上成为【田】");
            g.setPending(pd);
            g.log("【屯田】询问【" + p.getName() + "】是否判定（剩余 " + p.getTuntianPending() + " 次）");
            g.touch();
            return;
        }
    }

    /** 【屯田】：active=true 进行判定 */
    static void tuntian(Game g, int seat, Boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TUNTIAN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【屯田】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (active == null || !active) {
            g.log("【屯田】" + p.getName() + " 放弃判定");
            g.touch();
            return;
        }
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.TUNTIAN);
        jr.setOwnerSeat(p.getSeat());
        g.setJudgeResume(jr);
        Card judge = performJudge(g, p, "屯田");
        if (judge == null) return;
        g.setJudgeResume(null);
        afterTuntianJudge(g, p, judge);
        g.touch();
    }

    static void afterTuntianJudge(Game g, Player p, Card judge) {
        if (p == null || !p.isAlive() || judge == null) return;
        if (judge.getSuit() == Suit.HEART) {
            g.log("【屯田】判定为红桃（" + judge.getLabel() + "），判定牌置入弃牌堆，不获得【田】");
            toDiscard(g, judge);
            return;
        }
        judge.setAsType(null);
        p.getTianCards().add(judge);
        g.log("【屯田】判定为 " + judge.getLabel() + "（非红桃），置于武将牌上成为【田】，当前 "
                + p.getTianCards().size() + " 张");
        skillActivated(g, p, Skill.TUNTIAN);
    }

    // ==================== 凿险 ====================

    /** 准备阶段开始：田 ≥3 时觉醒 */
    static void maybeZaoxian(Game g, Player p) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.ZAOXIAN)) return;
        if (p.isZaoxianUsed() || p.getTianCards().size() < 3) return;
        p.setZaoxianUsed(true);
        p.setMaxHp(Math.max(1, p.getMaxHp() - 1));
        if (p.getHp() > p.getMaxHp()) p.setHp(p.getMaxHp());
        if (!p.hasSkill(Skill.JIXI)) {
            p.getSkills().add(Skill.JIXI);
            // 主展示技能切到【急袭】，前端才会出现“发动【急袭】”按钮
            p.setSkill(Skill.JIXI);
        }
        g.log("【凿险】" + p.getName() + " 觉醒：减 1 点体力上限（" + p.getMaxHp()
                + "），获得【急袭】");
    }

    // ==================== 急袭 ====================

    /** 【急袭】：把一张【田】当【顺手牵羊】使用 */
    static void jixi(Game g, int seat, Integer tianCardId, Integer targetSeat) {
        requirePlaying(g);
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.JIXI)) throw new IllegalArgumentException("你还没有获得【急袭】");
        if (tianCardId == null) throw new IllegalArgumentException("请选择一张【田】");
        Player target = targetSeat == null ? null : g.playerAt(targetSeat);
        if (target == null || !target.isAlive() || target.getSeat() == seat) {
            throw new IllegalArgumentException("【急袭】需要选择一名其他角色");
        }
        Card card = p.getTianCards().stream().filter(c -> c.getId() == tianCardId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("这张牌不是【田】"));
        p.getTianCards().remove(card);
        g.log("【急袭】" + p.getName() + " 将一张【田】（" + card.getType().getCn() + " "
                + card.getLabel() + "）当【顺手牵羊】使用");
        castTrick(g, p, card, CardType.SHUNSHOU, List.of(targetSeat), "急袭");
        g.touch();
    }
}