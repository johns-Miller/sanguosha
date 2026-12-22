package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.JudgeEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;
import static com.sgs.engine.CombatEngine.*;

/**
 * 判定 / 摸牌阶段：判定牌结算（乐不思蜀、兵粮寸断、闪电、铁骑、八卦阵、
 * 刚烈、洛神等共用），以及突袭、裸衣、七星替换、涉猎、攻心。
 */
final class DrawPhaseEngine {

    private DrawPhaseEngine() {}


    /** 摸牌阶段开始时：挑选 1-2 名有手牌的其他角色，放弃摸牌改为各拿一张手牌 */
    static void startTuxi(Game g, Player p) {
        List<Integer> seats = new ArrayList<>();
        for (Player t : g.getPlayers()) {
            if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) continue;
            if (t.getHand().isEmpty()) continue;
            seats.add(t.getSeat());
        }
        if (seats.isEmpty()) {
            g.log("【突袭】" + p.getName() + " 没有可突袭的角色（其他角色都没有手牌），正常摸牌");
            drawCards(g, p, 2);
            g.log(p.getName() + " 摸 2 张牌");
            finishDrawPhase(g, p, 2);
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.TUXI);
        pd.setSeat(p.getSeat());
        pd.setOptions(seats);
        pd.setMinNeed(1);
        pd.setMaxNeed(2);
        pd.setPrompt("【突袭】：是否放弃摸牌，改为选择一至两名角色各获得其一张手牌？"
                + "可选 " + seats.size() + " 名角色");
        g.setPending(pd);
        g.log("【突袭】询问【" + p.getName() + "】是否放弃摸牌并突袭其他角色");
        g.touch();
    }

    /** 【突袭】：targetSeats 为空表示放弃突袭、正常摸 2 张；否则各拿一张手牌 */
    static void tuxi(Game g, int seat, List<Integer> targetSeats) {
        tuxiInternal(g, seat, targetSeats);
        if (targetSeats != null && !targetSeats.isEmpty()) {
            skillActivated(g, g.playerAt(seat), Skill.TUXI);
        }
        juejingSettle(g);
    }

    static void tuxiInternal(Game g, int seat, List<Integer> targetSeats) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TUXI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【突袭】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        List<Integer> picks = targetSeats == null ? new ArrayList<>()
                : targetSeats.stream().filter(java.util.Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (picks.isEmpty()) {
            g.setPending(null);
            drawCards(g, p, 2);
            g.log("【突袭】" + p.getName() + " 放弃突袭，正常摸 2 张牌");
            finishDrawPhase(g, p, 2);
            g.touch();
            return;
        }
        if (picks.size() > 2) throw new IllegalArgumentException("【突袭】最多选择两名角色");
        for (Integer s2 : picks) {
            if (!pd.getOptions().contains(s2)) {
                throw new IllegalArgumentException("【突袭】只能选择有手牌的其他角色");
            }
        }
        g.setPending(null);
        List<String> names = new ArrayList<>();
        for (Integer s2 : picks) {
            Player t = g.playerAt(s2);
            if (t == null || !t.isAlive() || t.getHand().isEmpty()) continue;
            Card c = t.getHand().remove(RND.nextInt(t.getHand().size()));
            c.setAsType(null);
            p.getHand().add(c);
            names.add(t.getName());
            SkillEngine.fenjiTrigger(g, t, p, "获得");
        }
        if (names.isEmpty()) {
            g.log("【突袭】目标都没有手牌，改为正常摸 2 张");
            drawCards(g, p, 2);
            g.log(p.getName() + " 摸 2 张牌");
            finishDrawPhase(g, p, 2);
            g.touch();
            return;
        }
        g.log("【突袭】" + p.getName() + " 放弃摸牌，获得【"
                + String.join("、", names) + "】各一张手牌");
        finishDrawPhase(g, p, 0);
        g.touch();
    }

    // ==================== 许褚【裸衣】 ====================

    /** 摸牌阶段：询问是否发动【裸衣】（少摸一张，本回合杀 / 决斗伤害 +1） */
    static void startLuoyi(Game g, Player p) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.LUOYI);
        pd.setSeat(p.getSeat());
        pd.setPrompt("【裸衣】：是否少摸一张牌？若发动，本回合你使用【杀】或【决斗】"
                + "造成的伤害 +1");
        g.setPending(pd);
        g.log("【裸衣】询问【" + p.getName() + "】是否发动（少摸一张，本回合杀 / 决斗伤害 +1）");
        g.touch();
    }

    /** 许褚【裸衣】：active=true 少摸一张并让本回合杀 / 决斗伤害 +1；false 正常摸 2 张 */
    static void luoyi(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LUOYI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是许褚的裸衣询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        g.setPending(null);
        int drawCount;
        if (active) {
            p.setLuoyiActive(true);
            drawCount = 1;
            drawCards(g, p, drawCount);
            g.log("【裸衣】" + p.getName() + " 少摸一张牌，摸 " + drawCount
                    + " 张；本回合使用【杀】或【决斗】造成的伤害 +1");
            skillActivated(g, p, Skill.LUOYI);
        } else {
            drawCount = 2;
            drawCards(g, p, drawCount);
            g.log("【裸衣】" + p.getName() + " 不发动，正常摸 " + drawCount + " 张牌");
        }
        finishDrawPhase(g, p, drawCount);
        juejingSettle(g);
        g.touch();
    }

    static void afterDrawPhase(Game g, Player p) {
        if (p.isSkipPlay()) {
            p.setSkipPlay(false);
            if (p.isShensuSkipPlay()) {
                p.setShensuSkipPlay(false);
                g.log("【神速】" + p.getName() + " 跳过出牌阶段");
            } else {
                g.log(p.getName() + " 受乐不思蜀影响，跳过出牌阶段");
            }
            enterDiscardPhase(g);
        } else {
            ZhangHeSkills.enterPlayPhase(g, p);
        }
        g.touch();
    }

    /** 七星起始选牌：从 11 张中选 4 张作为手牌，其余成为【星】 */
public static void qixingInit(Game g, int seat, List<Integer> cardIds) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QIXING_INIT || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是七星选牌");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (cardIds == null || cardIds.size() != 4) {
            throw new IllegalArgumentException("【七星】需要选择 4 张起始手牌");
        }
        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            if (picked.stream().anyMatch(x -> x.getId() == id)) {
                throw new IllegalArgumentException("不能重复选择同一张牌");
            }
            picked.add(findInHand(p, id));
        }
        List<Card> rest = new ArrayList<>(p.getHand());
        rest.removeAll(picked);
        p.setHand(new ArrayList<>(picked));
        p.getStars().clear();
        p.getStars().addAll(rest);
        g.setPending(null);
        g.log("【七星】" + p.getName() + " 选择 " + picked.size() + " 张作为手牌，其余 "
                + rest.size() + " 张置于武将牌旁成为【星】");
        beginTurn(g);
        g.touch();
    }

    /** 七星替换：手牌与【星】等量交换；传空表示跳过 */
    static void qixingReplace(Game g, int seat, List<Integer> handIds, List<Integer> starIds) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QIXING_REPLACE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是七星替换");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        List<Integer> hs = handIds == null ? List.of() : handIds;
        List<Integer> ss = starIds == null ? List.of() : starIds;
        if (hs.isEmpty() && ss.isEmpty()) {
            g.setPending(null);
            g.log("【七星】" + p.getName() + " 不替换【星】");
            afterDrawPhase(g, p);
            return;
        }
        if (hs.size() != ss.size()) {
            throw new IllegalArgumentException("手牌与【星】必须等量交换");
        }
        if (hs.size() < pd.getMinNeed() || hs.size() > pd.getMaxNeed()) {
            throw new IllegalArgumentException("最多只能替换 " + pd.getMaxNeed() + " 张");
        }
        if (new LinkedHashSet<>(hs).size() != hs.size()
                || new LinkedHashSet<>(ss).size() != ss.size()) {
            throw new IllegalArgumentException("不能重复选择同一张牌");
        }

        List<Card> handCards = new ArrayList<>();
        for (Integer id : hs) handCards.add(findInHand(p, id));
        List<Card> starCards = new ArrayList<>();
        for (Integer id : ss) {
            Card c = p.getStars().stream().filter(x -> x.getId() == id).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("【星】中没有这张牌"));
            starCards.add(c);
        }
        p.getHand().removeAll(handCards);
        p.getStars().removeAll(starCards);
        p.getHand().addAll(starCards);
        p.getStars().addAll(handCards);
        g.setPending(null);
        g.log("【七星】" + p.getName() + " 用 " + handCards.size()
                + " 张手牌替换了等量的【星】");
        afterDrawPhase(g, p);
    }

    static void startQixingReplace(Game g, Player p) {
        int max = Math.min(p.getHand().size(), p.getStars().size());
        Pending pd = new Pending();
        pd.setType(Pending.Type.QIXING_REPLACE);
        pd.setSeat(p.getSeat());
        pd.setMinNeed(1);
        pd.setMaxNeed(max);
        pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setStarOptions(p.getStars().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【七星】：摸牌阶段结束，可用至少一张手牌替换等量的【星】，或直接跳过");
        g.setPending(pd);
        g.touch();
    }

    /** 神·吕蒙【涉猎】：选择亮出的牌，每种花色至多 1 张；空集合表示不发动并正常摸 2 张 */
    static void shelie(Game g, int seat, List<Integer> cardIds) {
        shelieInternal(g, seat, cardIds);
        if (cardIds != null && !cardIds.isEmpty()) skillActivated(g, g.playerAt(seat), Skill.SHELIE);
        juejingSettle(g);
        g.touch();
    }

    static void shelieInternal(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHELIE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是神·吕蒙的涉猎选牌");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (cardIds == null || cardIds.isEmpty()) {
            g.setPending(null);
            g.log("【涉猎】" + p.getName() + " 不发动，改为正常摸 2 张牌");
            drawCards(g, p, 2);
            afterDrawPhase(g, p);
            return;
        }

        List<Card> revealed = pd.getRevealedCards();
        List<Card> selected = new ArrayList<>();
        for (Integer id : cardIds) {
            if (selected.stream().anyMatch(c -> c.getId() == id)) {
                throw new IllegalArgumentException("不能重复选择同一张牌");
            }
            Card c = revealed.stream().filter(x -> x.getId() == id).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("亮出的牌中没有这张牌"));
            if (selected.stream().anyMatch(x -> x.getSuit() == c.getSuit())) {
                throw new IllegalArgumentException("每种花色最多选择 1 张");
            }
            selected.add(c);
        }

        List<Card> removedFromDeck = new ArrayList<>();
        for (Card c : selected) {
            if (!g.getDeck().remove(c)) {
                throw new IllegalStateException("涉猎期间牌堆已变化，不能获得这张牌");
            }
            removedFromDeck.add(c);
        }
        p.getHand().addAll(selected);

        List<Card> left = new ArrayList<>(revealed);
        left.removeAll(selected);
        List<Card> discarded = new ArrayList<>();
        for (Card c : left) {
            if (g.getDeck().remove(c)) {
                toDiscard(g, c);
                discarded.add(c);
            }
        }

        g.setPending(null);
        g.log("【涉猎】" + p.getName() + " 亮出 " + cardList(revealed)
                + "，获得 " + cardList(selected) + "，其余 " + discarded.size()
                + " 张进入弃牌堆");
        afterDrawPhase(g, p);
    }

    static void startShelie(Game g, Player p) {
        List<Card> revealed = peekTopCards(g, 5);
        if (revealed.isEmpty()) {
            g.log("【涉猎】" + p.getName() + " 的牌堆没有可亮出的牌，改为正常摸 2 张");
            drawCards(g, p, 2);
            afterDrawPhase(g, p);
            return;
        }
        int maxDistinctSuits = (int) revealed.stream().map(Card::getSuit).distinct().count();
        Pending pd = new Pending();
        pd.setType(Pending.Type.SHELIE);
        pd.setSeat(p.getSeat());
        pd.setMaxNeed(maxDistinctSuits);
        pd.setOptions(revealed.stream().map(Card::getId).collect(Collectors.toList()));
        pd.setRevealedCards(new ArrayList<>(revealed));
        pd.setPrompt("【涉猎】：牌堆顶 5 张已亮出，每种花色至多获得 1 张；"
                + "不选择则改为正常摸 2 张");
        g.setPending(pd);
        g.touch();
    }

    /** 神·吕蒙【攻心】：选择观看目标手牌 */
    static void doGongxin(Game g, Player p, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【攻心】本回合已发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【攻心】需要指定 1 名其他角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("目标不合法");
        }

        List<Card> revealed = new ArrayList<>(t.getHand());
        List<Integer> heartIds = revealed.stream()
                .filter(c -> c.getSuit() == Suit.HEART)
                .map(Card::getId)
                .collect(Collectors.toList());

        p.setSkillUsed(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.GONGXIN);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(t.getSeat());
        pd.setMaxNeed(heartIds.size());
        pd.setOptions(heartIds);
        pd.setRevealedCards(revealed);
        pd.setPrompt("【攻心】：正在观看【" + t.getName() + "】的 " + revealed.size()
                + " 张手牌，可选择一张红桃弃置或置于牌堆顶，也可以放弃");
        g.setPending(pd);
        g.log("【攻心】" + p.getName() + " 观看【" + t.getName() + "】的手牌");
    }

    /** 神·吕蒙【攻心】的后续处置；cardId / choice 为空表示放弃 */
    static void gongxin(Game g, int seat, Integer cardId, String choice) {
        gongxinInternal(g, seat, cardId, choice);
        if (cardId != null && choice != null && !"GIVE_UP".equalsIgnoreCase(choice)) {
            skillActivated(g, g.playerAt(seat), Skill.GONGXIN);
        }
        juejingSettle(g);
        g.touch();
    }

    static void gongxinInternal(Game g, int seat, Integer cardId, String choice) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GONGXIN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是神·吕蒙的攻心结算");
        }
        Player p = g.playerAt(seat);
        Player t = g.playerAt(pd.getTargetSeat());
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (cardId == null || choice == null || "GIVE_UP".equalsIgnoreCase(choice)) {
            g.setPending(null);
            if (t != null && t.isAlive()) {
                g.log("【攻心】" + p.getName() + " 放弃处置【" + t.getName() + "】的手牌");
            } else {
                g.log("【攻心】" + p.getName() + " 放弃处置目标手牌");
            }
            return;
        }
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("攻心目标已不在场");

        Card c = pd.getRevealedCards().stream()
                .filter(x -> x.getId() == cardId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("攻心时没有这张手牌"));
        if (c.getSuit() != Suit.HEART) {
            throw new IllegalArgumentException("【攻心】只能处置红桃手牌");
        }
        if (pd.getOptions() == null || !pd.getOptions().contains(cardId)) {
            throw new IllegalArgumentException("这张红桃牌已不能用于本次攻心");
        }
        if (!t.getHand().removeIf(x -> x.getId() == cardId)) {
            throw new IllegalStateException("攻心期间目标手牌已变化");
        }

        String action;
        if ("DISCARD".equalsIgnoreCase(choice)) {
            toDiscard(g, c);
            action = "弃置";
            g.log("【攻心】" + p.getName() + " 将【" + t.getName() + "】的 "
                    + c.getLabel() + " 置入弃牌堆");
            SkillEngine.fenjiTrigger(g, t, p, "弃置");
        } else if ("TOP".equalsIgnoreCase(choice) || "DECK_TOP".equalsIgnoreCase(choice)) {
            c.setAsType(null);
            g.getDeck().add(0, c);
            action = "置于牌堆顶";
            g.log("【攻心】" + p.getName() + " 将【" + t.getName() + "】的 "
                    + c.getLabel() + " 置于牌堆顶");
        } else {
            throw new IllegalArgumentException("攻心处置方式只能是 DISCARD 或 TOP");
        }
        g.log("【攻心】" + c.getDisplayName() + "（" + c.getLabel() + "）" + action
                + "，【" + t.getName() + "】剩余手牌 " + t.getHand().size() + " 张");
        g.setPending(null);
    }

    static List<Card> peekTopCards(Game g, int n) {
        while (g.getDeck().size() < n && !g.getDiscard().isEmpty()) {
            g.setDeck(new ArrayList<>(g.getDiscard()));
            CardLibrary.shuffle(g.getDeck());
            g.setDeckShuffledThisTurn(true);
            g.getDiscard().clear();
            g.log("牌堆已空，弃牌堆洗回牌堆");
        }
        return new ArrayList<>(g.getDeck().subList(0, Math.min(n, g.getDeck().size())));
    }

    /** 从 fromSeat 之后找下一名判定区未废除的存活角色（闪电传递用） */
    static Player nextJudgeEnabled(Game g, int fromSeat) {
        int n = g.getPlayers().size();
        for (int i = 1; i < n; i++) {
            Player q = g.playerAt((fromSeat + i) % n);
            if (q != null && q.isAlive() && !q.isJudgeDisabled()) return q;
        }
        return null;
    }

    static void judgePhase(Game g) {
        Player p = g.currentPlayer();
        if (p == null) return;

        // 斗地主地主【跋扈】：判定阶段开始时先摸 1 张牌（先于【飞扬】结算，每回合一次）
        int turnKey = g.getRound() * 100 + p.getSeat();
        if (g.isDouDizhu() && p.getSeat() == g.getDizhuSeat() && p.getBayuTurnKey() != turnKey) {
            p.setBayuTurnKey(turnKey);
            drawCards(g, p, 1);
            g.log("【跋扈】" + p.getName() + " 判定阶段开始时摸 1 张牌（锁定技）");
        }

        if (p.getJudges().isEmpty()) {
            afterJudgePhase(g, p);
            return;
        }

        // 张郃【巧变】：判定阶段开始时可弃一张手牌跳过
        if (ZhangHeSkills.tryQiaobian(g, p, Phase.JUDGE)) return;

        // 斗地主地主【飞扬】：判定阶段开始时，可弃两张手牌跳过其中一种判定
        if (p.hasSkill(Skill.FEIYANG) && p.getHand().size() >= 2) {
            Pending pd = new Pending();
            pd.setType(Pending.Type.FEIYANG);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setNeed(2);
            pd.setMinNeed(2);
            pd.setMaxNeed(2);
            pd.setOptions(p.getJudges().stream().map(Card::getId).collect(Collectors.toList()));
            pd.setPrompt("【飞扬】判定区有 " + p.getJudges().size()
                    + " 张牌：选择一种判定跳过，并弃置两张手牌；也可以放弃");
            g.setPending(pd);
            g.touch();
            return;
        }
        resolveJudgeCards(g, p);
    }

    /** 把判定区的牌全部取出，逐张结算 */
    static void resolveJudgeCards(Game g, Player p) {
        List<Card> judges = new ArrayList<>(p.getJudges());
        p.getJudges().clear();
        judgeLoop(g, p, judges);
    }

    /** 【飞扬】：judgeCardId 为空表示放弃；否则弃两张手牌，跳过 judgeCardId 这一种判定 */
    static void feiyang(Game g, int seat, Integer judgeCardId, List<Integer> cardIds) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FEIYANG) {
            throw new IllegalArgumentException("当前没有【飞扬】的询问");
        }
        if (pd.getSeat() != seat) throw new IllegalArgumentException("当前不是你的【飞扬】");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.FEIYANG)) throw new IllegalArgumentException("你没有【飞扬】");

        if (judgeCardId == null || cardIds == null || cardIds.isEmpty()) {
            g.setPending(null);
            g.log("【飞扬】" + p.getName() + " 放弃发动");
            resolveJudgeCards(g, p);
            g.touch();
            return;
        }
        if (cardIds.size() != 2) throw new IllegalArgumentException("【飞扬】需要弃置 2 张手牌");
        if (cardIds.get(0).equals(cardIds.get(1))) {
            throw new IllegalArgumentException("不能重复选择同一张牌");
        }
        if (p.getHand().size() < 2) throw new IllegalArgumentException("手牌不足 2 张，无法发动【飞扬】");
        Card skipped = p.getJudges().stream().filter(c -> c.getId() == judgeCardId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("这张牌不在你的判定区里"));
        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("这张牌不在你的手牌里"));
            picked.add(c);
        }
        p.getHand().removeAll(picked);
        picked.forEach(c -> toDiscard(g, c));

        p.getJudges().remove(skipped);
        toDiscard(g, skipped);
        g.setPending(null);
        g.log("【飞扬】" + p.getName() + " 弃置 " + cardList(picked)
                + "，跳过【" + skipped.getDisplayName() + "】的判定（置入弃牌堆）");
        if (p.getJudges().isEmpty()) afterJudgePhase(g, p);
        else resolveJudgeCards(g, p);
        g.touch();
    }

    /** 依次结算判定区的牌；鬼道挂起时直接 return，由 resumeJudge 继续 */
    static void judgeLoop(Game g, Player p, List<Card> judges) {
        while (!judges.isEmpty()) {
            Card j = judges.remove(0);
            // 被闪电劈死或劈进濒死时中断后续判定
            if (!g.isPlaying() || !p.isAlive() || g.getPending() != null) {
                toDiscard(g, j);
                continue;
            }
            // 延时锦囊在「判定阶段生效前」才询问无懈可击
            if (j.getShowType() != null
                    && j.getShowType().getCategory() == CardType.Category.DELAYED) {
                startDelayedNullify(g, p, j, judges);
                return;
            }
            judgeOne(g, p, j, judges);
            return;
        }
        if (g.isPlaying()) afterJudgePhase(g, p);
    }

    /** 对一张判定区的牌进行判定并落实结果，然后继续判剩下的 */
    static void judgeOne(Game g, Player p, Card j, List<Card> remaining) {
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.PHASE);
        jr.setOwnerSeat(p.getSeat());
        jr.setDelayed(j);
        jr.setRemaining(new ArrayList<>(remaining));
        g.setJudgeResume(jr);
        Card result = performJudge(g, p, j.getShowType().getCn());
        if (result == null) return;
        g.setJudgeResume(null);
        judgeApply(g, p, j, result);
        judgeLoop(g, p, remaining);
    }

    /** 判定阶段：把一张延时锦囊的判定结果落实 */
    static void judgeApply(Game g, Player p, Card j, Card result) {
        boolean alreadyDiscarded = false;
        switch (j.getShowType()) {
            case LEIBU -> {
                if (result.getSuit() != Suit.HEART) {
                    p.setSkipPlay(true);
                    g.log("乐不思蜀判定 " + result.getLabel() + "，非红桃，跳过出牌阶段");
                } else {
                    g.log("乐不思蜀判定 " + result.getLabel() + "，红桃，判定通过");
                }
            }
            case BINGLIANG -> {
                if (result.getSuit() != Suit.CLUB) {
                    p.setSkipDraw(true);
                    g.log("兵粮寸断判定 " + result.getLabel() + "，非梅花，跳过摸牌");
                } else {
                    g.log("兵粮寸断判定 " + result.getLabel() + "，梅花，判定通过");
                }
            }
            case SHANDIAN -> {
                boolean hit = result.getSuit() == Suit.SPADE
                        && result.getPoint() >= 2 && result.getPoint() <= 9;
                if (hit) {
                    g.log("闪电判定 " + result.getLabel() + "，黑桃 2-9，受到 3 点雷电伤害");
                    toDiscard(g, j);
                    alreadyDiscarded = true;
                    CombatEngine.damage(g, p, 3, null, true, "雷", false, j);
                } else {
                    Player next = nextJudgeEnabled(g, p.getSeat());
                    if (next != null) {
                        next.getJudges().add(j);
                        g.log("闪电判定 " + result.getLabel() + " 未命中，移动到 " + next.getName() + " 判定区");
                        alreadyDiscarded = true;
                    } else {
                        g.log("闪电判定 " + result.getLabel() + " 未命中，但其他角色的判定区都已废除，闪电置入弃牌堆");
                    }
                }
            }
            case DASHANDIAN -> {
                // 大闪电：只认黑桃 9，命中劈 8 点雷电伤害；否则原样传给下一名存活角色
                boolean hit = result.getSuit() == Suit.SPADE && result.getPoint() == 9;
                if (hit) {
                    g.log("⚡ 大闪电判定 " + result.getLabel() + "，正中黑桃 9，受到 8 点雷电伤害");
                    toDiscard(g, j);
                    alreadyDiscarded = true;
                    CombatEngine.damage(g, p, 8, null, true, "雷", false, j);
                } else {
                    Player next = nextJudgeEnabled(g, p.getSeat());
                    if (next != null) {
                        next.getJudges().add(j);
                        g.log("大闪电判定 " + result.getLabel() + " 未命中（需黑桃 9），移动到 "
                                + next.getName() + " 判定区");
                        alreadyDiscarded = true;
                    } else {
                        g.log("大闪电判定 " + result.getLabel() + " 未命中，但其他角色的判定区都已废除，"
                                + "大闪电置入弃牌堆");
                    }
                }
            }
            default -> { }
        }
        if (!alreadyDiscarded) toDiscard(g, j);
    }

    /**
     * 进行一次判定。
     *
     * 张角【鬼道】会在判定牌生效前打断流程：此时返回 null，调用方必须立刻 return，
     * 由 {@link #resumeJudge(Game)} 在张角答复后接着跑。
     */
    static Card performJudge(Game g, Player p, String reason) {
        Card pendingCard = g.getJudgePendingCard();
        if (pendingCard != null) {
            // 鬼道 / 鬼才已经结算完：这张就是最终判定牌
            g.setJudgePendingCard(null);
            return finishJudge(g, p, pendingCard, reason);
        }
        Card c = drawOne(g);
        g.log("【" + p.getName() + "】" + reason + " 判定：" + c.getType().getCn() + " " + c.getLabel());
        // 张角【鬼道】/ 司马懿【鬼才】：判定牌生效前，可以打出一张牌替换之
        JudgeResume jr = g.getJudgeResume();
        if (jr != null) {
            jr.setReason(reason);
            jr.setReplacers(judgeReplacerSeats(g));
            return askJudgeReplacer(g, p, reason, c, jr);
        }
        return finishJudge(g, p, c, reason);
    }

    /** 找判定替换者：存活、且有【鬼道】(黑色手牌) 或【鬼才】(任意手牌)，从当前回合角色开始按座位排 */
    static List<Integer> judgeReplacerSeats(Game g) {
        List<Integer> out = new ArrayList<>();
        int n = g.getPlayers().size();
        if (n == 0) return out;
        Player cur = g.currentPlayer();
        int start = cur == null ? 0 : cur.getSeat();
        for (int i = 0; i < n; i++) {
            int seat = (start + i) % n;
            Player x = g.playerAt(seat);
            if (x == null || !x.isAlive()) continue;
            if (judgeReplaceCards(x).isEmpty()) continue;
            out.add(seat);
        }
        return out;
    }

    /** 该角色能用来替换判定牌的牌：鬼道只限黑色手牌，鬼才任意手牌 */
    static List<Card> judgeReplaceCards(Player x) {
        if (x.hasSkill(Skill.GUIDAO)) {
            return x.getHand().stream()
                    .filter(c -> c.getSuit() != null && !c.getSuit().isRed())
                    .collect(Collectors.toList());
        }
        if (x.hasSkill(Skill.GUICAI)) return new ArrayList<>(x.getHand());
        return new ArrayList<>();
    }

    /**
     * 依次询问判定替换者；选中一名时挂起并返回 null，由 resumeJudge 续跑。
     * 全部放弃则返回最终判定牌。
     */
    static Card askJudgeReplacer(Game g, Player owner, String reason, Card card,
                                         JudgeResume jr) {
        List<Integer> seats = jr == null ? new ArrayList<>()
                : (jr.getReplacers() == null ? new ArrayList<>() : new ArrayList<>(jr.getReplacers()));
        while (!seats.isEmpty()) {
            int seat = seats.remove(0);
            if (jr != null) jr.setReplacers(seats);
            Player x = g.playerAt(seat);
            if (x == null || !x.isAlive()) continue;
            List<Card> pool = judgeReplaceCards(x);
            if (pool.isEmpty()) continue;
            boolean guidao = x.hasSkill(Skill.GUIDAO);
            g.setJudgePendingCard(card);
            Pending pd = new Pending();
            pd.setType(Pending.Type.GUIDAO);
            pd.setSeat(x.getSeat());
            pd.setTargetSeat(owner.getSeat());
            pd.setSourceCard(card);
            pd.setJudgeReason(reason);
            pd.setOptions(pool.stream().map(Card::getId).collect(Collectors.toList()));
            pd.setPrompt("【" + (guidao ? "鬼道" : "鬼才") + "】：【" + owner.getName() + "】的"
                    + reason + "判定为 " + card.getLabel() + "，你可以打出一张"
                    + (guidao ? "黑色牌" : "手牌") + "替换之");
            g.setPending(pd);
            g.touch();
            return null;
        }
        return finishJudge(g, owner, card, reason);
    }

    /** 判定牌生效：郭嘉【天妒】获得此牌，否则进弃牌堆 */
    static Card finishJudge(Game g, Player p, Card c) {
        return finishJudge(g, p, c, null);
    }

    /** 红颜：小乔的黑桃牌视为红桃牌（其余花色不变） */
    static Suit suitOf(Player owner, Card c) {
        if (c == null || c.getSuit() == null) return null;
        if (owner != null && owner.hasSkill(Skill.HONGYAN) && c.getSuit() == Suit.SPADE) {
            return Suit.HEART;
        }
        return c.getSuit();
    }

    /** 天香可用的牌：手牌里视为红桃的牌（红颜下的黑桃也算） */
    static List<Card> tianxiangHearts(Player p) {
        return p.getHand().stream()
                .filter(c -> suitOf(p, c) == Suit.HEART)
                .collect(Collectors.toList());
    }

    /** 判定牌生效：洛神的牌由洛神自己收走；郭嘉【天妒】获得；否则进弃牌堆 */
    static Card finishJudge(Game g, Player p, Card c, String reason) {
        // 曹丕【颂威】：其他魏势力角色的黑色判定牌生效后，其可以令主公摸一张牌
        if (c != null && (suitOf(p, c) == Suit.SPADE || suitOf(p, c) == Suit.CLUB)) {
            ThreeGeneralsSkills.queueSongwei(g, p);
        }
        if ("洛神".equals(reason)) return c;
        // 双雄：判定牌由技能获得，不能先进入弃牌堆
        if ("双雄".equals(reason)) return c;
        // 屯田：判定牌要置于武将牌上成为【田】，由 afterTuntianJudge 处理
        if ("屯田".equals(reason)) return c;
        if (p.hasSkill(Skill.TIANDU)) {
            c.setAsType(null);
            p.getHand().add(c);
            g.log("【天妒】" + p.getName() + " 获得判定牌 " + c.getType().getCn()
                    + "（" + c.getLabel() + "）");
        } else {
            toDiscard(g, c);
        }
        return c;
    }

}
