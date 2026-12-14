package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 袁绍【乱击】【血裔】、徐晃【断粮】【截辎】、曹丕【行殇】【放逐】【颂威】。
 *
 * <p>【放逐】【颂威】【行殇】都属于「事件发生后排队、等这次结算结束再询问」的类型，
 * 与【节命】【暴虐】一致：入队 → 在 {@link SkillEngine#juejingSettle} 的空档统一弹询问。</p>
 */
final class ThreeGeneralsSkills {

    private ThreeGeneralsSkills() {
    }

    // ==================== 袁绍【乱击】 ====================

    /** 乱击：两张花色相同的手牌当【万箭齐发】使用 */
    static void luanji(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 2) {
            throw new IllegalArgumentException("【乱击】需要选择 2 张花色相同的手牌");
        }
        Card c1 = PlayEngine.findInHand(p, cardIds.get(0));
        Card c2 = PlayEngine.findInHand(p, cardIds.get(1));
        if (c1.getId() == c2.getId()) {
            throw new IllegalArgumentException("【乱击】需要选择两张不同的手牌");
        }
        if (c1.getSuit() == null || c1.getSuit() != c2.getSuit()) {
            throw new IllegalArgumentException("【乱击】需要两张花色相同的手牌");
        }
        // 副牌先弃置，主牌按【万箭齐发】结算（无目标，打向所有其他角色）
        EngineUtils.removeFromHand(p, c2);
        EngineUtils.toDiscard(g, c2);
        g.log("【乱击】" + p.getName() + " 弃置 " + c2.getLabel() + "，与 " + c1.getLabel()
                + " 一起作为【万箭齐发】");
        PlayEngine.castTrick(g, p, c1, CardType.WANJIAN, List.of(), "乱击");
    }

    // ==================== 袁绍【血裔】 ====================

    /** 血裔（主公技，锁定技）：手牌上限 +2 × 其他群势力角色数 */
    static int xueyiBonus(Game g, Player p) {
        if (g == null || p == null || !p.hasSkill(Skill.XUEYI)) return 0;
        if (p.getRole() != Role.LORD) return 0;
        long qun = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getSeat() != p.getSeat())
                .filter(x -> "群".equals(GeneralInfo.kingdomOf(x.getGeneral())))
                .count();
        return 2 * (int) qun;
    }

    // ==================== 徐晃【断粮】 ====================

    /** 断粮：一张黑色基本牌或装备牌当【兵粮寸断】使用 */
    static void duanliang(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【断粮】需要选择 1 张黑色基本牌或装备牌");
        }
        Card c = PlayEngine.findInHand(p, cardIds.get(0));
        CardType ct = c.getType();
        boolean basicOrEquip = ct != null && (ct.isBasic() || ct.isEquipment());
        if (!basicOrEquip || c.isRed()) {
            throw new IllegalArgumentException("【断粮】只能使用黑色基本牌或装备牌当【兵粮寸断】");
        }
        PlayEngine.castTrick(g, p, c, CardType.BINGLIANG, targets, "断粮");
    }

    /** 断粮：目标手牌数 ≥ 你的手牌数时，对其使用【兵粮寸断】无距离限制 */
    static boolean duanliangNoDistance(Player p, Player target) {
        return p != null && target != null && p.hasSkill(Skill.DUANLIANG)
                && target.getHand().size() >= p.getHand().size();
    }

    // ==================== 徐晃【截辎】 ====================

    /** 截辎（锁定技）：一名其他角色跳过摸牌阶段后，徐晃摸 1 张牌 */
    static void notifyDrawSkipped(Game g, Player who) {
        if (g == null || !g.isPlaying() || who == null) return;
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive() || x.getSeat() == who.getSeat()) continue;
            if (!x.hasSkill(Skill.JIEZI)) continue;
            EngineUtils.drawCards(g, x, 1);
            g.log("【截辎】" + who.getName() + " 跳过摸牌阶段，" + x.getName() + " 摸 1 张牌");
        }
    }

    // ==================== 曹丕【行殇】 ====================

    /**
     * 行殇：阵亡角色的牌先收进队列（从原区域取走，避免被 discardAll 弃掉），
     * 等死亡结算结束后的空档再问曹丕。没有曹丕时返回 false，走原来的弃置流程。
     */
    static boolean xingshangCapture(Game g, Player dead) {
        if (g == null || dead == null) return false;
        boolean any = g.getPlayers().stream()
                .anyMatch(x -> x != null && x.isAlive() && x.getSeat() != dead.getSeat()
                        && x.hasSkill(Skill.XINGSHANG));
        if (!any) return false;
        List<Card> cards = new ArrayList<>(dead.getHand());
        cards.addAll(dead.getAllEquips());
        cards.addAll(dead.getLiang());
        cards.addAll(dead.getJudges());
        if (cards.isEmpty()) return false;
        dead.getHand().clear();
        dead.setWeapon(null);
        dead.setArmor(null);
        dead.setPlusHorse(null);
        dead.setMinusHorse(null);
        dead.setTreasure(null);
        dead.getLiang().clear();
        dead.getJudges().clear();
        g.getXingshangQueue().add(new XingshangCtx(dead.getSeat(), cards));
        g.log("【行殇】" + dead.getName() + " 阵亡，区域里的 " + cards.size()
                + " 张牌等待曹丕选择是否获得");
        return true;
    }

    static void xingshangSettle(Game g) {
        if (g == null) return;
        while (!g.getXingshangQueue().isEmpty()) {
            XingshangCtx ctx = g.getXingshangQueue().get(0);
            if (!g.isPlaying()) {
                // 游戏已结束：直接把牌弃置，避免凭空消失
                g.getXingshangQueue().remove(0);
                ctx.getCards().forEach(c -> EngineUtils.toDiscard(g, c));
                continue;
            }
            if (g.getPending() != null) return;
            Player owner = g.getPlayers().stream()
                    .filter(x -> x != null && x.isAlive() && x.getSeat() != ctx.getDeadSeat()
                            && x.hasSkill(Skill.XINGSHANG))
                    .findFirst().orElse(null);
            g.getXingshangQueue().remove(0);
            if (owner == null) {
                ctx.getCards().forEach(c -> EngineUtils.toDiscard(g, c));
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.XINGSHANG);
            pd.setSeat(owner.getSeat());
            pd.setNeed(ctx.getCards().size());
            pd.setPrompt("【行殇】：是否获得阵亡角色的 " + ctx.getCards().size() + " 张牌（"
                    + ctx.getCards().stream().map(Card::getLabel)
                    .collect(Collectors.joining("、")) + "）");
            g.setPending(pd);
            // 把上下文挂回队首，等玩家响应时再取
            g.getXingshangQueue().add(0, ctx);
            g.touch();
            return;
        }
    }

    /** 行殇响应：true 获得全部牌，false 弃置 */
    static void xingshang(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.XINGSHANG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【行殇】的询问");
        }
        if (g.getXingshangQueue().isEmpty()) {
            throw new IllegalStateException("【行殇】的牌已结算");
        }
        XingshangCtx ctx = g.getXingshangQueue().remove(0);
        g.setPending(null);
        Player owner = g.playerAt(seat);
        int n = ctx.getCards().size();
        if (active && owner != null && owner.isAlive()) {
            owner.getHand().addAll(ctx.getCards());
            g.log("【行殇】" + owner.getName() + " 获得阵亡角色的 " + n + " 张牌");
        } else {
            ctx.getCards().forEach(c -> EngineUtils.toDiscard(g, c));
            g.log("【行殇】" + (owner == null ? "?" : owner.getName()) + " 放弃获得，"
                    + n + " 张牌进入弃牌堆");
        }
        g.touch();
        xingshangSettle(g);
    }

    // ==================== 曹丕【放逐】 ====================

    /** 放逐：每次受到伤害后入队一条（按伤害事件，不按点数） */
    static void queueFangzhu(Game g, Player owner) {
        if (g == null || owner == null) return;
        g.getFangzhuQueue().add(owner.getSeat());
    }

    static void fangzhuSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getFangzhuQueue().isEmpty()) {
            if (g.getPending() != null) return;
            int seat = g.getFangzhuQueue().remove(0);
            Player owner = g.playerAt(seat);
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.FANGZHU)) continue;
            int lost = Math.max(0, owner.getMaxHp() - owner.getHp());
            if (lost <= 0) continue;
            List<Integer> opts = g.getPlayers().stream()
                    .filter(x -> x != null && x.isAlive() && x.getSeat() != seat)
                    .map(Player::getSeat).collect(Collectors.toList());
            if (opts.isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.FANGZHU);
            pd.setSeat(seat);
            pd.setNeed(lost);
            pd.setSeatOptions(opts);
            pd.setPrompt("【放逐】：令一名其他角色摸 " + lost + " 张牌，然后其翻面");
            g.setPending(pd);
            g.touch();
            return;
        }
    }

    /** 放逐响应：targetSeat 为 null 表示不发动 */
    static void fangzhu(Game g, int seat, Integer targetSeat) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FANGZHU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【放逐】的选择");
        }
        Player owner = g.playerAt(seat);
        g.setPending(null);
        if (targetSeat == null) {
            g.log("【放逐】" + (owner == null ? "?" : owner.getName()) + " 放弃发动");
            g.touch();
            fangzhuSettle(g);
            return;
        }
        if (!pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("只能选择一名其他角色");
        }
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标已阵亡");
        int x = pd.getNeed();
        EngineUtils.drawCards(g, t, x);
        g.log("【放逐】" + (owner == null ? "?" : owner.getName()) + " 令【" + t.getName()
                + "】摸 " + x + " 张牌");
        t.setFlipped(!t.isFlipped());
        g.log("【放逐】" + t.getName() + (t.isFlipped()
                ? " 翻至背面，将跳过下一个回合" : " 翻回正面，不再跳过回合"));
        g.touch();
        fangzhuSettle(g);
    }

    // ==================== 曹丕【颂威】 ====================

    /** 颂威：其他魏势力角色的黑色判定牌生效后入队 */
    static void queueSongwei(Game g, Player judge) {
        if (g == null || judge == null) return;
        if (!"魏".equals(GeneralInfo.kingdomOf(judge.getGeneral()))) return;
        Player lord = lordWith(g, Skill.SONGWEI);
        if (lord == null || lord.getSeat() == judge.getSeat()) return;
        g.getSongweiQueue().add(judge.getSeat());
    }

    static void songweiSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getSongweiQueue().isEmpty()) {
            if (g.getPending() != null) return;
            int seat = g.getSongweiQueue().remove(0);
            Player judge = g.playerAt(seat);
            Player lord = lordWith(g, Skill.SONGWEI);
            if (judge == null || !judge.isAlive() || lord == null
                    || lord.getSeat() == seat) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.SONGWEI);
            pd.setSeat(seat);
            pd.setTargetSeat(lord.getSeat());
            pd.setPrompt("【颂威】：是否令主公【" + lord.getName() + "】摸 1 张牌");
            g.setPending(pd);
            g.touch();
            return;
        }
    }

    static void songwei(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SONGWEI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前没有【颂威】的询问");
        }
        g.setPending(null);
        Player judge = g.playerAt(seat);
        Player lord = g.playerAt(pd.getTargetSeat());
        if (active && judge != null && lord != null && lord.isAlive()) {
            EngineUtils.drawCards(g, lord, 1);
            g.log("【颂威】" + judge.getName() + " 令主公【" + lord.getName() + "】摸 1 张牌");
        } else {
            g.log("【颂威】" + (judge == null ? "?" : judge.getName()) + " 放弃发动");
        }
        g.touch();
        songweiSettle(g);
    }

    // ==================== 公共 ====================

    /** 存活的主公且拥有指定主公技 */
    static Player lordWith(Game g, Skill skill) {
        if (g == null) return null;
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive()) continue;
            if (x.getRole() != Role.LORD) continue;
            if (x.hasSkill(skill)) return x;
        }
        return null;
    }
}