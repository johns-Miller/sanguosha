package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.Game;
import com.sgs.model.GeneralInfo;
import com.sgs.model.Pending;
import com.sgs.model.Phase;
import com.sgs.model.Player;
import com.sgs.model.Skill;

import java.util.ArrayList;
import java.util.List;

/** 族钟琰：观骨 / 啸咏 / 保族。 */
final class ZuZhongYanSkills {
    private ZuZhongYanSkills() {}

    /** 【观骨】开始：阳看牌堆顶，阴看一名角色手牌；viewCount 为选择观看的张数（1~4）。 */
    static void guangu(Game g, int seat, Integer targetSeat, Integer viewCount) {
        if (g == null || !g.isPlaying()) throw new IllegalArgumentException("游戏未开始");
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.GUANGU)) {
            throw new IllegalArgumentException("当前角色没有【观骨】");
        }
        if (p.isGuanguUsed()) throw new IllegalArgumentException("【观骨】本出牌阶段已经发动过");
        int n = viewCount == null ? 4 : viewCount;
        if (n < 1 || n > 4) throw new IllegalArgumentException("【观骨】观看张数须为 1~4 张");

        boolean yang = p.isGuanguYang();
        Player target = null;
        List<Card> viewed;
        if (yang) {
            viewed = DrawPhaseEngine.peekTopCards(g, n);
            if (viewed.isEmpty()) throw new IllegalArgumentException("牌堆和弃牌堆都没有牌");
        } else {
            if (targetSeat == null) throw new IllegalArgumentException("【观骨·阴】请选择一名角色");
            target = g.playerAt(targetSeat);
            if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");
            if (target.getHand().isEmpty()) throw new IllegalArgumentException("该角色没有手牌");
            viewed = new ArrayList<>(target.getHand().subList(0, Math.min(n, target.getHand().size())));
        }

        p.setGuanguUsed(true);
        p.setGuanguViewed(viewed.size());
        // 转换技：本次发动后切换阴阳
        p.setGuanguYang(!yang);

        Pending pd = new Pending();
        pd.setType(Pending.Type.GUANGU);
        pd.setSeat(seat);
        pd.setSourceSeat(seat);
        pd.setTargetSeat(target == null ? -1 : target.getSeat());
        pd.setRevealedCards(new ArrayList<>(viewed));
        pd.setOptions(viewed.stream().map(Card::getId).toList());
        pd.setMaxNeed(viewed.size());
        pd.setPrompt(yang
                ? "【观骨·阳】观看牌堆顶 " + viewed.size() + " 张牌，选择一张获得（之后可使用）"
                : "【观骨·阴】观看【" + target.getName() + "】的 " + viewed.size()
                + " 张手牌，选择一张获得（之后可使用）");
        g.setPending(pd);
        g.log("【观骨】" + p.getName() + " 观看" + (yang ? "牌堆顶" : "【" + target.getName() + "】手牌")
                + " " + viewed.size() + " 张牌");
        g.touch();
    }

    /** 【观骨】选择观看牌中的一张：置入族钟琰手牌，随后可正常使用。 */
    static void chooseGuangu(Game g, int seat, Integer cardId) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GUANGU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【观骨】选择");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (cardId == null) {
            g.setPending(null);
            g.log("【观骨】" + p.getName() + " 放弃选择");
            g.touch();
            return;
        }
        Card card = pd.getRevealedCards().stream()
                .filter(c -> c.getId() == cardId).findFirst().orElse(null);
        if (card == null) throw new IllegalArgumentException("只能选择本次观看的牌");

        if (pd.getTargetSeat() < 0) {
            // 阳：从牌堆顶取走
            if (!g.getDeck().removeIf(c -> c.getId() == cardId)) {
                throw new IllegalArgumentException("牌堆中找不到这张牌");
            }
        } else {
            Player target = g.playerAt(pd.getTargetSeat());
            if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标已不存在");
            if (!target.getHand().removeIf(c -> c.getId() == cardId)) {
                throw new IllegalArgumentException("目标手牌中找不到这张牌");
            }
        }
        card.setGuanguObtained(true);   // 经【观骨】获得：打出【杀】无次数限制且不计入出杀次数
        p.getHand().add(card);
        g.setPending(null);
        g.log("【观骨】" + p.getName() + " 获得 " + card.getLabel()
                + "（" + card.getType().getCn() + "）");
        g.touch();
    }

    /** 【啸咏】：本回合首次使用牌名字数等于上次观骨观看数的牌，重置观骨。 */
    static void onCardUsed(Game g, Player p, Card card) {
        if (g == null || p == null || card == null || !p.hasSkill(Skill.XIAOYONG)) return;
        if (g.getCurrent() != p.getSeat() || p.getGuanguViewed() <= 0) return;
        String cn = card.getShowType() == null ? "" : card.getShowType().getCn();
        if (cn.length() != p.getGuanguViewed()) return;
        int key = g.getRound() * 100 + p.getSeat();
        if (p.getXiaoyongTurnKey() == key) return;
        p.setXiaoyongTurnKey(key);
        p.setGuanguUsed(false);
        g.log("【啸咏】" + p.getName() + " 本回合首次使用 " + cn.length()
                + " 字牌【" + cn + "】，视为未发动【观骨】");
    }

    /** 【保族】：同族角色进入濒死时，询问族钟琰。 */
    static boolean maybeBaozu(Game g, Player dying, Player killer) {
        if (g == null || dying == null) return false;
        for (Player owner : g.getPlayers()) {
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.BAOZU) || owner.isBaozuUsed()) continue;
            if (!sameClan(owner, dying)) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.BAOZU);
            pd.setSeat(owner.getSeat());
            pd.setSourceSeat(owner.getSeat());
            pd.setTargetSeat(dying.getSeat());
            pd.setDyingKillerSeat(killer == null ? -1 : killer.getSeat());
            pd.setPrompt("【保族】同族角色【" + dying.getName()
                    + "】进入濒死：是否令其横置并回复 1 点体力？");
            g.setPending(pd);
            g.log("【保族】询问【" + owner.getName() + "】是否救援【" + dying.getName() + "】");
            g.touch();
            return true;
        }
        return false;
    }

    static void answerBaozu(Game g, int seat, boolean active) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BAOZU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【保族】询问");
        }
        Player owner = g.playerAt(seat);
        Player dying = g.playerAt(pd.getTargetSeat());
        Player killer = pd.getDyingKillerSeat() < 0 ? null : g.playerAt(pd.getDyingKillerSeat());
        g.setPending(null);
        if (!active) {
            g.log("【保族】" + owner.getName() + " 放弃发动");
            CombatEngine.enterDyingNormal(g, dying, killer);
            g.touch();
            return;
        }
        owner.setBaozuUsed(true);
        if (dying != null && dying.isAlive()) {
            dying.setChained(true);
            dying.setHp(Math.min(dying.getMaxHp(), dying.getHp() + 1));
            g.log("【保族】" + owner.getName() + " 令【" + dying.getName()
                    + "】横置并回复 1 点体力（当前 " + dying.getHp() + " 点）");
        }
        if (dying != null && dying.isAlive() && dying.getHp() > 0) {
            SkillEngine.juejingSettle(g);
            CombatEngine.continueDyingQueue(g);
        } else if (dying != null && dying.isAlive()) {
            CombatEngine.enterDyingNormal(g, dying, killer);
        }
        g.touch();
    }

    private static boolean sameClan(Player a, Player b) {
        if (a == null || b == null) return false;
        String ca = GeneralInfo.clanOf(a.getGeneral());
        return !ca.isEmpty() && ca.equals(GeneralInfo.clanOf(b.getGeneral()));
    }

    /** 观骨 / 保族都是出牌阶段限一次 / 限定技，回合开始时重置。 */
    static void resetOnTurn(Game g, Player p) {
        if (g == null || p == null) return;
        p.setGuanguUsed(false);
        p.setXiaoyongTurnKey(-1);
    }
}
