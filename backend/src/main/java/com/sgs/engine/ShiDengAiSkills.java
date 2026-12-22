package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;

/**
 * 势邓艾：
 * 【屯田】蓄力点；失去非伤害牌充能，出牌阶段消耗蓄力令角色获得红桃牌；
 * 回合开始满蓄力成长；【凿险】按一次性消耗量从弃牌堆取牌；
 * 【急袭】回合结束弃当前回合角色一张牌并虚拟【顺手牵羊】。
 */
final class ShiDengAiSkills {

    private ShiDengAiSkills() {
    }

    /** 当前实现认定的伤害类牌：杀 / 决斗 / 南蛮 / 万箭 / 火攻 / 闪电。 */
    private static final Set<CardType> DAMAGE_CARDS = EnumSet.of(
            CardType.SHA, CardType.HUOSHA, CardType.LEISHA, CardType.JUEDOU,
            CardType.NANMAN, CardType.WANJIAN, CardType.HUOGONG,
            CardType.SHANDIAN, CardType.DASHANDIAN);

    static boolean isDamageCard(Card c) {
        return c != null && DAMAGE_CARDS.contains(c.getShowType());
    }

    /** 开局发牌 / 换牌完成后初始化快照，避免把发牌动作算成失去牌。 */
    static void initSnapshot(Game g) {
        if (g == null) return;
        Map<Integer, Set<Integer>> map = new HashMap<>();
        for (Player p : g.getPlayers()) {
            if (p != null) map.put(p.getSeat(), nonDamageIds(p));
        }
        g.setLastKnownShiCards(map);
    }

    /** 每次结算空档比较快照：失去一张非伤害牌就获得 1 点蓄力。 */
    static void checkLoss(Game g) {
        if (g == null || !g.isPlaying()) return;
        if (g.getLastKnownShiCards() == null) g.setLastKnownShiCards(new HashMap<>());
        for (Player p : g.getPlayers()) {
            if (p == null) continue;
            Set<Integer> now = nonDamageIds(p);
            Set<Integer> old = g.getLastKnownShiCards().put(p.getSeat(), now);
            if (old == null || !p.isAlive() || !p.hasSkill(Skill.SHI_TUNTIAN)) continue;
            int lost = 0;
            for (Integer id : old) if (!now.contains(id)) lost++;
            if (lost <= 0) continue;
            int room = Math.max(0, p.getShiChargeMax() - p.getShiCharge());
            int gain = Math.min(lost, room);
            if (gain > 0) {
                p.setShiCharge(p.getShiCharge() + gain);
                g.log("【屯田】" + p.getName() + " 失去 " + lost + " 张非伤害牌，获得 "
                        + gain + " 点蓄力点（" + p.getShiCharge() + "/" + p.getShiChargeMax() + "）");
            } else if (p.getShiChargeMax() <= 0 || lost > 0) {
                g.log("【屯田】" + p.getName() + " 失去 " + lost + " 张非伤害牌，但蓄力点已满或上限为 0");
            }
        }
    }

    private static Set<Integer> nonDamageIds(Player p) {
        Set<Integer> ids = new HashSet<>();
        p.getHand().stream().filter(c -> !isDamageCard(c)).forEach(c -> ids.add(c.getId()));
        p.getAllEquips().stream().filter(c -> !isDamageCard(c)).forEach(c -> ids.add(c.getId()));
        p.getJudges().stream().filter(c -> !isDamageCard(c)).forEach(c -> ids.add(c.getId()));
        p.getLiang().stream().filter(c -> !isDamageCard(c)).forEach(c -> ids.add(c.getId()));
        return ids;
    }

    /** 任意角色的回合开始时：若势邓艾蓄力已满，摸一张且上限 +1。 */
    static void onAnyTurnStart(Game g) {
        if (g == null || !g.isPlaying()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.SHI_TUNTIAN)) continue;
            p.setShiChargeMax(Math.max(p.getShiChargeMax(), p.getShiCharge()));
            if (p.getShiCharge() < p.getShiChargeMax()) continue;
            drawCards(g, p, 1);
            p.setShiChargeMax(p.getShiChargeMax() + 1);
            g.log("【屯田】" + p.getName() + " 回合开始，蓄力点已满：摸 1 张牌，"
                    + "蓄力点上限 +1（" + p.getShiCharge() + "/" + p.getShiChargeMax() + "）");
        }
    }

    // ==================== 屯田（主动消耗） ====================

    static void useTuntian(Game g, int seat, int consumed, List<Integer> targets) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.SHI_TUNTIAN)) throw new IllegalArgumentException("你没有【屯田】");
        if (p.isShiTuntianUsed()) throw new IllegalArgumentException("【屯田】本出牌阶段已经发动过了");
        if (consumed <= 0) throw new IllegalArgumentException("至少消耗 1 点蓄力点");
        if (consumed > p.getShiCharge()) {
            throw new IllegalArgumentException("蓄力点不足，当前只有 " + p.getShiCharge() + " 点");
        }
        List<Integer> ts = targets == null ? new ArrayList<>() : new ArrayList<>(targets);
        LinkedHashSet<Integer> uniq = new LinkedHashSet<>(ts);
        if (uniq.size() != ts.size()) throw new IllegalArgumentException("目标重复");
        if (ts.size() > consumed) throw new IllegalArgumentException("至多令等量名角色获得红桃牌");
        for (Integer s : ts) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        }
        int hearts = countHearts(g);
        if (hearts < ts.size()) {
            throw new IllegalArgumentException("牌堆与弃牌堆中的红桃牌不足（需要 "
                    + ts.size() + " 张，实际 " + hearts + " 张）");
        }

        p.setShiCharge(p.getShiCharge() - consumed);
        p.setShiTuntianUsed(true);
        g.log("【屯田】" + p.getName() + " 消耗 " + consumed + " 点蓄力点（剩余 "
                + p.getShiCharge() + "/" + p.getShiChargeMax() + "）");

        // 【凿险】锁定技：一次性消耗量达到 3 / 5 / 7，依次取对应锦囊
        // 先结算凿险，避免对应锦囊恰好是红桃时被屯田先发给其他角色
        if (consumed >= 3) takeDiscardType(g, p, CardType.WUZHONG);
        if (consumed >= 5) takeDiscardType(g, p, CardType.WUXIE);
        if (consumed >= 7) takeDiscardType(g, p, CardType.WUGU);

        for (Integer s : ts) {
            Player t = g.playerAt(s);
            Card heart = takeHeartCard(g);
            if (heart == null) continue;
            t.getHand().add(heart);
            g.log("【屯田】" + t.getName() + " 获得红桃牌 " + heart.getLabel());
        }
        g.touch();
    }

    private static int countHearts(Game g) {
        int n = 0;
        for (Card c : g.getDiscard()) if (c.getSuit() == Suit.HEART) n++;
        for (Card c : g.getDeck()) if (c.getSuit() == Suit.HEART) n++;
        return n;
    }

    /** 先取弃牌堆，再取牌堆；两边都是搜索而不是随机亮出。 */
    private static Card takeHeartCard(Game g) {
        for (int i = 0; i < g.getDiscard().size(); i++) {
            Card c = g.getDiscard().get(i);
            if (c.getSuit() == Suit.HEART) return g.getDiscard().remove(i);
        }
        for (int i = 0; i < g.getDeck().size(); i++) {
            Card c = g.getDeck().get(i);
            if (c.getSuit() == Suit.HEART) return g.getDeck().remove(i);
        }
        return null;
    }

    private static void takeDiscardType(Game g, Player p, CardType type) {
        for (int i = 0; i < g.getDiscard().size(); i++) {
            Card c = g.getDiscard().get(i);
            if (c.getShowType() == type) {
                g.getDiscard().remove(i);
                c.setAsType(null);
                p.getHand().add(c);
                g.log("【凿险】" + p.getName() + " 从弃牌堆获得 " + type.getCn());
                return;
            }
        }
        g.log("【凿险】弃牌堆中没有" + type.getCn() + "，无法获得");
    }

    // ==================== 急袭 ====================

    static void trackTargets(Game g, Player source, List<Integer> targets) {
        if (g == null || source == null || !source.isAlive()
                || !source.hasSkill(Skill.SHI_JIXI) || targets == null) return;
        Set<Integer> set = g.getShiJixiTargets()
                .computeIfAbsent(source.getSeat(), k -> new LinkedHashSet<>());
        for (Integer s : targets) {
            Player t = g.playerAt(s);
            if (t != null && t.isAlive() && t.getSeat() != source.getSeat()) {
                set.add(t.getSeat());
            }
        }
    }

    /** 结束阶段：势邓艾是否要发动急袭；返回 true 表示已挂起等待选择。 */
    static boolean maybeJixi(Game g, Player current) {
        if (g == null || !g.isPlaying() || current == null || g.getPending() != null) return false;
        if (g.getShiJixiAsked() == null) g.setShiJixiAsked(new HashSet<>());
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.SHI_JIXI)) continue;
            if (g.getShiJixiAsked().contains(p.getSeat())) continue;
            Set<Integer> raw = g.getShiJixiTargets().get(p.getSeat());
            if (raw == null) continue;
            List<Integer> valid = raw.stream()
                    .filter(s -> {
                        Player t = g.playerAt(s);
                        return t != null && t.isAlive() && t.getSeat() != p.getSeat()
                                && !(t.getHand().isEmpty() && t.getAllEquips().isEmpty()
                                && t.getJudges().isEmpty()) && !t.hasSkill(Skill.QIANXUN);
                    }).collect(Collectors.toList());
            if (valid.isEmpty()) continue;
            List<Card> cost = costCards(current);
            if (cost.isEmpty() && current.getHand().isEmpty()) continue;

            g.getShiJixiAsked().add(p.getSeat());
            Pending pd = new Pending();
            pd.setType(Pending.Type.SHI_JIXI);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(current.getSeat());
            pd.setOptions(cost.stream().map(Card::getId).collect(Collectors.toList()));
            pd.setRevealedCards(cost);
            pd.setSeatOptions(valid);
            pd.setMaxNeed(valid.size());
            pd.setPrompt("【急袭】：可弃置【" + current.getName()
                    + "】一张牌，然后对其中任意名角色使用无视距离的【顺手牵羊】");
            g.setPending(pd);
            g.log("【急袭】" + p.getName() + " 询问是否弃置【" + current.getName() + "】一张牌发动");
            g.touch();
            return true;
        }
        return false;
    }

    private static List<Card> costCards(Player p) {
        List<Card> out = new ArrayList<>();
        out.addAll(p.getAllEquips());
        out.addAll(p.getJudges());
        return out;
    }

    static void jixi(Game g, int seat, Integer costCardId, List<Integer> targets) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHI_JIXI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【急袭】的询问");
        }
        Player p = g.playerAt(seat);
        Player current = g.playerAt(pd.getSourceSeat());
        if (p == null || !p.isAlive() || current == null || !current.isAlive()) {
            throw new IllegalArgumentException("玩家状态异常");
        }
        // 不发动：costCardId / targets 都为空
        if (costCardId == null && (targets == null || targets.isEmpty())) {
            g.setPending(null);
            g.log("【急袭】" + p.getName() + " 放弃发动");
            GameEngine.finishEndPhase(g);
            g.touch();
            return;
        }
        List<Integer> targets0 = targets == null ? new ArrayList<>() : new ArrayList<>(targets);
        LinkedHashSet<Integer> uniq = new LinkedHashSet<>(targets0);
        if (uniq.size() != targets0.size()) throw new IllegalArgumentException("目标重复");
        if (targets0.isEmpty()) throw new IllegalArgumentException("至少选择一名角色");
        for (Integer s : targets0) {
            if (pd.getSeatOptions() == null || !pd.getSeatOptions().contains(s)) {
                throw new IllegalArgumentException("只能选择本回合你使用过牌指定过的角色");
            }
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        }
        // 先按虚拟顺手牵羊校验目标，避免扣了成本才发现目标不可选
        PlayEngine.validateTrickTargets(g, p, CardType.SHUNSHOU, targets0, false, true, true);

        Card cost;
        if (costCardId != null && costCardId == -1) {
            if (current.getHand().isEmpty()) throw new IllegalArgumentException("当前回合角色没有手牌");
            cost = current.getHand().remove((int) (Math.random() * current.getHand().size()));
        } else if (costCardId != null) {
            cost = current.getHand().stream().filter(c -> c.getId() == costCardId)
                    .findFirst().orElse(null);
            if (cost != null) {
                current.getHand().remove(cost);
            } else {
                cost = PlayEngine.takeVisibleCard(g, current, costCardId);
            }
            if (cost == null) throw new IllegalArgumentException("当前回合角色没有这张牌");
        } else {
            throw new IllegalArgumentException("请选择要弃置的牌");
        }
        toDiscard(g, cost);
        g.log("【急袭】" + p.getName() + " 弃置【" + current.getName() + "】的 "
                + cost.getType().getCn() + "（" + cost.getLabel() + "）");

        // 若目标恰好是当前回合角色，弃掉其最后一张牌后可能已无牌可拿
        List<Integer> validTargets = targets0.stream().filter(s -> {
            Player t = g.playerAt(s);
            return t != null && t.isAlive()
                    && !(t.getHand().isEmpty() && t.getAllEquips().isEmpty()
                    && t.getJudges().isEmpty());
        }).collect(Collectors.toList());
        if (validTargets.isEmpty()) {
            g.setPending(null);
            g.setJixiEndPhase(false);
            g.log("【急袭】没有仍有牌的目标，效果结束");
            GameEngine.finishEndPhase(g);
            g.touch();
            return;
        }

        g.setPending(null);
        Card virtual = new Card(-100000 - g.getCardSeq(), Suit.HEART, 1, CardType.SHUNSHOU);
        virtual.setVirtual(true);
        g.setJixiEndPhase(true);
        PlayEngine.castTrick(g, p, virtual, CardType.SHUNSHOU, validTargets, "急袭",
                false, true, true, true);
        finishJixiIfDone(g);
        g.touch();
    }

    /** 所有急袭目标 / 无懈都结束后，继续结束阶段。 */
    static void finishJixiIfDone(Game g) {
        if (g == null || !g.isJixiEndPhase()) return;
        if (g.getPending() != null || g.getNullify() != null || g.getShunshouCtx() != null) return;
        g.setJixiEndPhase(false);
        GameEngine.finishEndPhase(g);
    }
}
