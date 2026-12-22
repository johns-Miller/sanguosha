package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 神·张角：异兆 / 三首 / 肆军 / 天劫。
 *
 * <p>【异兆】用「牌堆 / 手牌 / 装备 / 判定 / 粮」的并集快照发现离开这些区域的牌，
 * 只有进入弃牌堆的牌才计为「因弃置进入弃牌堆」；使用 / 打出另外显式记一次，
 * 并用 huangUsedCards 避免同一张牌在随后进入弃牌堆时重复计数。</p>
 */
final class ZhangJiaoGodSkills {

    private ZhangJiaoGodSkills() {}

    // ==================== 异兆 ====================

    static void initSnapshot(Game g) {
        for (Player p : g.getPlayers()) {
            if (p != null && p.hasSkill(Skill.YIZHAO)) {
                p.getHuangKnownCards().clear();
                p.getHuangKnownCards().addAll(allCardIds(p));
            }
        }
    }

    private static Set<Integer> allCardIds(Player p) {
        Set<Integer> ids = new LinkedHashSet<>();
        p.getHand().forEach(c -> ids.add(c.getId()));
        p.getAllEquips().forEach(c -> ids.add(c.getId()));
        p.getJudges().forEach(c -> ids.add(c.getId()));
        p.getLiang().forEach(c -> ids.add(c.getId()));
        return ids;
    }

    /** 使用 / 打出一张牌；只对神·张角生效 */
    static void onCardUsed(Game g, Player p, Card card) {
        if (g == null || p == null || card == null || card.isVirtual()) return;
        if (!p.hasSkill(Skill.YIZHAO)) return;
        addHuang(g, p, Math.max(0, card.getPoint()));
        // 装备会留在装备区，之后被弃置时仍应计一次「因弃置进入弃牌堆」；
        // 其他牌使用后离开原区域，记下来避免后续弃牌重复计数。
        if (!card.getType().isEquipment()) {
            p.getHuangUsedCards().add(card.getId());
        }
    }

    /** 发现神·张角因弃置而离开原区域、且已经进入弃牌堆的牌 */
    static void checkLoss(Game g) {
        if (g == null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.hasSkill(Skill.YIZHAO)) continue;
            Set<Integer> now = allCardIds(p);
            for (Integer id : new ArrayList<>(p.getHuangKnownCards())) {
                if (now.contains(id)) continue;
                p.getHuangKnownCards().remove(id);
                if (p.getHuangUsedCards().remove(id)) continue;
                boolean inDiscard = g.getDiscard().stream().anyMatch(c -> c.getId() == id);
                if (!inDiscard) continue;
                Card card = g.getDiscard().stream().filter(c -> c.getId() == id).findFirst().orElse(null);
                if (card != null) addHuang(g, p, Math.max(0, card.getPoint()));
            }
            p.getHuangKnownCards().addAll(now);
        }
    }

    private static void addHuang(Game g, Player p, int points) {
        if (points <= 0) return;
        int old = p.getHuangMarks();
        int now = old + points;
        p.setHuangMarks(now);
        g.log("【异兆】" + p.getName() + " 获得 " + points + " 枚「黄」（"
                + old + " → " + now + "）");
        int oldTens = old / 10;
        int newTens = now / 10;
        if (newTens == oldTens || newTens < 1) return;
        Card gained = EngineUtils.takeDeckCardOfPoint(g, newTens);
        if (gained == null) {
            g.log("【异兆】牌堆中没有 " + newTens + " 点的牌");
            return;
        }
        p.getHand().add(gained);
        g.log("【异兆】「黄」的十位数由 " + oldTens + " 变为 " + newTens
                + "，获得牌堆中的 " + gained.getLabel() + "（" + gained.getDisplayName() + "）");
    }

    // ==================== 肆军 ====================

    static boolean maybeSijun(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.SIJUN)
                || p.isSijunAsked() || g.getPending() != null) {
            return false;
        }
        p.setSijunAsked(true);
        if (p.getHuangMarks() <= g.getDeck().size()) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.SIJUN);
        pd.setSeat(p.getSeat());
        pd.setPrompt("【肆军】「黄」有 " + p.getHuangMarks() + " 枚，大于牌堆 "
                + g.getDeck().size() + " 张，是否移去所有「黄」，随机获得点数之和为 36 的牌并洗牌？");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void sijun(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SIJUN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【肆军】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (active) {
            int marks = p.getHuangMarks();
            p.setHuangMarks(0);
            List<Card> chosen = pickSum36(g);
            if (chosen.isEmpty()) {
                g.log("【肆军】" + p.getName() + " 移去 " + marks
                        + " 枚「黄」，但牌堆中没有点数之和为 36 的牌");
            } else {
                Set<Integer> ids = chosen.stream().map(Card::getId).collect(Collectors.toSet());
                g.getDeck().removeIf(c -> ids.contains(c.getId()));
                p.getHand().addAll(chosen);
                g.log("【肆军】" + p.getName() + " 移去 " + marks + " 枚「黄」，获得 "
                        + chosen.stream().map(c -> c.getLabel() + "(" + c.getPoint() + ")")
                        .collect(Collectors.joining("、")) + "，共 36 点");
            }
            CardLibrary.shuffle(g.getDeck());
            g.setDeckShuffledThisTurn(true);
            g.log("【肆军】牌堆已洗牌");
        } else {
            g.log("【肆军】" + p.getName() + " 放弃发动");
        }
        g.touch();
        GameEngine.startPreparePhase(g, p);
    }

    /** 在牌堆随机找一个点数和为 36 的子集 */
    private static List<Card> pickSum36(Game g) {
        List<Card> pool = new ArrayList<>(g.getDeck());
        Collections.shuffle(pool);
        List<Card> chosen = new ArrayList<>();
        if (findSum(pool, 0, 36, chosen, 0)) return new ArrayList<>(chosen);
        return List.of();
    }

    private static boolean findSum(List<Card> pool, int from, int remain, List<Card> chosen,
                                   int depth) {
        if (remain == 0) return true;
        if (remain < 0 || from >= pool.size() || depth > 24) return false;
        // 先尝试当前牌，再跳过；牌堆最多 145 张，加入简单剪枝
        Card c = pool.get(from);
        if (c.getPoint() <= remain) {
            chosen.add(c);
            if (findSum(pool, from + 1, remain - c.getPoint(), chosen, depth + 1)) return true;
            chosen.remove(chosen.size() - 1);
        }
        return findSum(pool, from + 1, remain, chosen, depth);
    }

    // ==================== 三首 ====================

    static boolean maybeSanshao(Game g, Player target, int amount, Player source,
                                boolean allowTransfer, String element,
                                boolean ignoreArmor, Card cause) {
        if (g == null || target == null || !target.isAlive() || amount <= 0) return false;
        if (!target.hasSkill(Skill.SANSHAO) || g.getPending() != null) return false;
        List<Card> top = DrawPhaseEngine.peekTopCards(g, 3);
        if (top.isEmpty()) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.SANSHAO);
        pd.setSeat(target.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setSourceSeat(source == null ? -1 : source.getSeat());
        pd.setSourceCard(cause);
        pd.setRevealedCards(new ArrayList<>(top));
        pd.setDamageAmount(amount);
        pd.setDamageElement(element);
        pd.setDamageTransfer(allowTransfer);
        pd.setDamageIgnoreArmor(ignoreArmor);
        pd.setPrompt("【三首】你受到 " + amount + " 点伤害：" + top.stream()
                .map(c -> c.getDisplayName() + "(" + c.getPoint() + ")")
                .collect(Collectors.joining("、"))
                + "。是否亮出牌堆顶三张牌，尝试防止此伤害？");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void answerSanshao(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SANSHAO || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【三首】询问");
        }
        Player target = g.playerAt(seat);
        Player source = g.playerAt(pd.getSourceSeat());
        g.setPending(null);
        if (target == null || !target.isAlive()) {
            g.touch();
            return;
        }
        boolean prevent = false;
        if (active) {
            prevent = pd.getRevealedCards().stream()
                    .map(Card::getShowType)
                    .anyMatch(t -> t != null && !g.getUsedCardTypesThisTurn().contains(t));
            if (prevent) {
                g.log("【三首】" + target.getName() + " 亮出牌堆顶三张牌，其中有本回合未使用过的类型，防止此伤害");
            } else {
                g.log("【三首】" + target.getName() + " 亮出牌堆顶三张牌，但类型本回合都已使用过，伤害不防止");
            }
        } else {
            g.log("【三首】" + target.getName() + " 放弃亮牌");
        }
        if (prevent) {
            g.touch();
            SkillEngine.juejingSettle(g);
            return;
        }
        CombatEngine.damageNoSanshao(g, target, pd.getDamageAmount(), source,
                pd.isDamageTransfer(), pd.getDamageElement(), pd.isDamageIgnoreArmor(),
                pd.getSourceCard());
        if (g.getPending() == null) SkillEngine.juejingSettle(g);
    }

    // ==================== 天劫 ====================

    static boolean maybeTianjie(Game g) {
        if (g == null || !g.isPlaying() || !g.isDeckShuffledThisTurn() || g.getPending() != null) {
            return false;
        }
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.TIANJIE)) continue;
            int seat = p.getSeat();
            if (g.getTianjieAskedSeats().contains(seat)) continue;
            g.getTianjieAskedSeats().add(seat);
            List<Integer> targets = g.getPlayers().stream()
                    .filter(t -> t != null && t.isAlive() && t.getSeat() != seat)
                    .map(Player::getSeat).collect(Collectors.toList());
            if (targets.isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.TIANJIE);
            pd.setSeat(seat);
            pd.setSeatOptions(targets);
            pd.setMaxNeed(Math.min(3, targets.size()));
            pd.setPrompt("【天劫】本回合牌堆洗过牌，你可以选择至多 3 名其他角色，"
                    + "分别造成其手牌中【闪】数量（至少 1）的雷电伤害");
            g.setPending(pd);
            g.touch();
            return true;
        }
        return false;
    }

    static void answerTianjie(Game g, int seat, List<Integer> targets) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TIANJIE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【天劫】询问");
        }
        List<Integer> picked = targets == null ? new ArrayList<>() : new ArrayList<>(targets);
        picked = picked.stream().distinct().collect(Collectors.toList());
        if (picked.size() > 3) throw new IllegalArgumentException("【天劫】至多选择 3 名角色");
        for (Integer s : picked) {
            if (!pd.getSeatOptions().contains(s)) {
                throw new IllegalArgumentException("【天劫】只能选择其他存活角色");
            }
        }
        g.setPending(null);
        g.setTianjieSourceSeat(seat);
        g.getTianjieQueue().clear();
        g.getTianjieQueue().addAll(picked);
        g.setTianjieEndPhase(true);
        if (picked.isEmpty()) g.log("【天劫】" + g.playerAt(seat).getName() + " 放弃发动");
        else g.log("【天劫】" + g.playerAt(seat).getName() + " 选择 " + picked.size() + " 名角色");
        tianjieSettle(g);
    }

    static void tianjieSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        while (!g.getTianjieQueue().isEmpty()) {
            int seat = g.getTianjieQueue().remove(0);
            Player target = g.playerAt(seat);
            Player source = g.playerAt(g.getTianjieSourceSeat());
            if (target == null || !target.isAlive()) continue;
            int x = Math.max(1, (int) target.getHand().stream()
                    .filter(c -> c.getShowType() == CardType.SHAN).count());
            g.log("【天劫】对【" + target.getName() + "】造成 " + x
                    + " 点雷电伤害（手牌【闪】" + x + " 张）");
            CombatEngine.damage(g, target, x, source, true, "雷");
            if (g.getPending() != null) return;
        }
        if (g.isTianjieEndPhase()) {
            g.setTianjieEndPhase(false);
            GameEngine.finishEndPhase(g);
        }
    }

    /** 记录本回合使用过的牌类型（所有角色），供【三首】判断 */
    static void noteUsedType(Game g, Card card) {
        if (g == null || card == null) return;
        CardType t = card.getShowType();
        if (t != null) g.getUsedCardTypesThisTurn().add(t);
    }
}
