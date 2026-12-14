package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 夏侯渊【神速】、曹仁【据守】/【解围】的结算。
 *
 * <p>从 GameEngine 拆出的独立技能模块，只通过 GameEngine 暴露的包内工具方法
 * 操作牌局状态。GameEngine 保留同名 public 方法作为对外门面。
 */
final class NewGeneralSkills {

    private NewGeneralSkills() {}

    // ==================== 夏侯渊【神速】 ====================

    /** 神速可指定的目标：除自己外的存活角色；空城且无手牌的角色不能成为【杀】的目标 */
    static List<Integer> shensuTargets(Game g, Player p) {
        List<Integer> out = new ArrayList<>();
        for (Player t : g.getPlayers()) {
            if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) continue;
            if (t.hasSkill(Skill.KONGCHENG) && t.getHand().isEmpty()) continue;
            if (cannotBeShaTarget(t)) continue;
            out.add(t.getSeat());
        }
        return out;
    }

    static boolean isEquipmentCard(Card c) {
        if (c == null) return false;
        CardType.Category cat = c.getType().getCategory();
        return cat == CardType.Category.WEAPON || cat == CardType.Category.ARMOR
                || cat == CardType.Category.PLUS_HORSE || cat == CardType.Category.MINUS_HORSE
                || cat == CardType.Category.TREASURE;
    }

    /** 找手牌或装备区里的一张装备牌（不含木牛流马下的粮） */
    static Card findEquipmentCard(Player p, Integer cardId) {
        if (cardId == null) return null;
        Card c = p.getHand().stream().filter(x -> x.getId() == cardId).findFirst().orElse(null);
        if (isEquipmentCard(c)) return c;
        for (Card e : p.getAllEquips()) {
            if (e.getId() == cardId) return e;
        }
        return null;
    }

    static void startShensu(Game g, Player p) {
        List<Integer> targets = shensuTargets(g, p);
        if (targets.isEmpty()) {
            g.log("【神速】" + p.getName() + " 没有合法目标，不发动");
            startPreparePhase(g, p);
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.SHENSU);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setOptions(new ArrayList<>(List.of(1, 2, 3)));
        pd.setSeatOptions(new ArrayList<>(targets));
        pd.setPrompt("【神速】：可选择至多三项——1.跳过判定和摸牌阶段；"
                + "2.跳过出牌阶段并弃置一张装备牌；3.跳过弃牌阶段并翻面。"
                + "每选择一项，视为使用一张无距离限制的【杀】");
        g.setPending(pd);
        g.log("【神速】询问【" + p.getName() + "】是否发动（至多三项，每项视为一张无距离【杀】）");
        g.touch();
    }

    /**
     * 神速选择结果。
     *
     * @param choices     1/2/3 的子集，空表示不发动
     * @param equipCardId 选择第 2 项时，要弃置的装备牌 id
     */
    static void shensu(Game g, int seat, List<Integer> choices, Integer equipCardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHENSU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【神速】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        List<Integer> picks = choices == null ? new ArrayList<>() : new ArrayList<>(choices);
        picks = picks.stream().filter(Objects::nonNull).distinct().sorted().collect(Collectors.toList());
        for (Integer c : picks) {
            if (c < 1 || c > 3) throw new IllegalArgumentException("【神速】的选项只能是 1、2、3");
        }
        Card equip = null;
        if (picks.contains(2)) {
            equip = findEquipmentCard(p, equipCardId);
            if (equip == null) {
                throw new IllegalArgumentException("【神速】第 2 项需要弃置一张装备牌（手牌或装备区）");
            }
        }
        final Card equipCost = equip;

        g.setPending(null);
        if (picks.isEmpty()) {
            g.log("【神速】" + p.getName() + " 不发动");
            startPreparePhase(g, p);
            g.touch();
            return;
        }

        if (picks.contains(1)) {
            p.setSkipJudge(true);
            p.setSkipDraw(true);
            g.log("【神速】" + p.getName() + " 选择第 1 项：跳过判定阶段和摸牌阶段");
        }
        if (picks.contains(2)) {
            boolean fromHand = p.getHand().removeIf(x -> x.getId() == equipCost.getId());
            if (!fromHand) takeVisibleCard(g, p, equipCost.getId());
            toDiscard(g, equipCost);
            p.setSkipPlay(true);
            p.setShensuSkipPlay(true);
            g.log("【神速】" + p.getName() + " 选择第 2 项：跳过出牌阶段，弃置装备牌 "
                    + equipCost.getType().getCn() + "（" + equipCost.getLabel() + "）");
        }
        if (picks.contains(3)) {
            p.setSkipDiscard(true);
            p.setFlipped(!p.isFlipped());
            g.log("【神速】" + p.getName() + " 选择第 3 项：跳过弃牌阶段并翻面（当前"
                    + (p.isFlipped() ? "背面朝上" : "正面朝上") + "）");
        }

        g.setShensuActive(true);
        g.setShensuTotal(picks.size());
        g.setShensuRemaining(picks.size());
        g.log("【神速】" + p.getName() + " 共视为使用 " + picks.size() + " 张无距离限制的【杀】");
        askShensuTarget(g, p);
        g.touch();
    }

    static void askShensuTarget(Game g, Player p) {
        if (!g.isPlaying() || p == null || !p.isAlive()) {
            g.setShensuActive(false);
            return;
        }
        List<Integer> targets = shensuTargets(g, p);
        if (targets.isEmpty()) {
            g.log("【神速】没有合法目标，剩余的虚拟【杀】不再结算");
            g.setShensuRemaining(0);
            finishShensu(g, p);
            return;
        }
        int no = g.getShensuTotal() - g.getShensuRemaining() + 1;
        Pending pd = new Pending();
        pd.setType(Pending.Type.SHENSU_TARGET);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setSeatOptions(new ArrayList<>(targets));
        pd.setPrompt("【神速】：第 " + no + " / " + g.getShensuTotal()
                + " 张视为使用的【杀】，请选择目标（无距离限制）");
        g.setPending(pd);
        g.touch();
    }

    /** 神速：为当前这张虚拟【杀】选择目标 */
    static void shensuTarget(Game g, int seat, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHENSU_TARGET || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【神速】的选目标询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (targetSeat == null || !pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【神速】请选择一名合法目标");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");

        g.setPending(null);
        g.setShensuRemaining(Math.max(0, g.getShensuRemaining() - 1));
        int no = g.getShensuTotal() - g.getShensuRemaining();

        Card virtual = new Card(-300 - no, Suit.HEART, 1, CardType.SHA);
        virtual.setVirtual(true);
        g.log("【神速】" + p.getName() + " 视为使用第 " + no + " 张【杀】→【"
                + target.getName() + "】（无距离限制）");
        markArrows(g, p.getSeat(), List.of(target.getSeat()), "杀");
        askShan(g, p, target.getSeat(), virtual, new ArrayList<>(), CardType.SHA, 0);
        juejingSettle(g);
        g.touch();
    }

    /** 神速的虚拟【杀】结算完后，继续下一张；全部结算完再进入准备阶段 */
    static void shensuSettle(Game g) {
        if (!g.isPlaying() || !g.isShensuActive() || g.getPending() != null) return;
        Player p = g.currentPlayer();
        if (p == null || !p.isAlive()) {
            g.setShensuActive(false);
            g.setShensuRemaining(0);
            return;
        }
        if (g.getShensuRemaining() > 0) {
            askShensuTarget(g, p);
            return;
        }
        finishShensu(g, p);
    }

    static void finishShensu(Game g, Player p) {
        g.setShensuActive(false);
        g.setShensuRemaining(0);
        g.setShensuTotal(0);
        if (!g.isPlaying() || p == null || !p.isAlive()) return;
        startPreparePhase(g, p);
    }


    // ==================== 曹仁【据守】 ====================

    static void startJushou(Game g, Player p) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.JUSHOU);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setOptions(new ArrayList<>(List.of(1, 0)));
        pd.setPrompt("【据守】：是否翻面？若如此做，你摸四张牌，然后选择一项："
                + "1.弃置一张不为装备牌的牌；2.使用一张装备牌");
        g.setPending(pd);
        g.log("【据守】询问【" + p.getName() + "】是否翻面摸四张牌");
        g.touch();
    }

    /** 据守第一步：是否发动；active=true 翻面并摸四张，然后进入二选一 */
    static void jushou(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JUSHOU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【据守】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        g.setPending(null);
        if (!active) {
            g.log("【据守】" + p.getName() + " 不发动");
            endPhaseAfterJushou(g, p);
            g.touch();
            return;
        }

        boolean wasFlipped = p.isFlipped();
        p.setFlipped(!wasFlipped);
        drawCards(g, p, 4);
        g.log("【据守】" + p.getName() + " 翻面（当前" + (p.isFlipped() ? "背面朝上" : "正面朝上")
                + "），摸 4 张牌");

        List<Integer> nonEquip = new ArrayList<>();
        List<Integer> equip = new ArrayList<>();
        for (Card c : p.getHand()) {
            if (isEquipmentCard(c)) equip.add(c.getId());
            else nonEquip.add(c.getId());
        }
        if (nonEquip.isEmpty() && equip.isEmpty()) {
            g.log("【据守】" + p.getName() + " 没有可弃置的非装备牌，也没有可使用的装备牌");
            endPhaseAfterJushou(g, p);
            g.touch();
            return;
        }
        List<Integer> options = new ArrayList<>();
        if (!nonEquip.isEmpty()) options.add(1);
        if (!equip.isEmpty()) options.add(2);
        Pending choice = new Pending();
        choice.setType(Pending.Type.JUSHOU_CHOICE);
        choice.setSeat(p.getSeat());
        choice.setSourceSeat(p.getSeat());
        choice.setOptions(options);
        choice.setPrompt("【据守】：请选择一项——1.弃置一张非装备牌；2.使用一张装备牌");
        g.setPending(choice);
        g.touch();
    }

    /** 据守第二步：option=1 弃非装备牌，option=2 使用装备牌；cardId 为对应手牌 */
    static void jushouChoice(Game g, int seat, Integer option, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JUSHOU_CHOICE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【据守】的选择询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (option == null || (option != 1 && option != 2)) {
            throw new IllegalArgumentException("【据守】请选择 1 或 2");
        }
        if (!pd.getOptions().contains(option)) {
            throw new IllegalArgumentException(option == 1
                    ? "【据守】没有可弃置的非装备牌"
                    : "【据守】没有可使用的装备牌");
        }
        if (cardId == null) throw new IllegalArgumentException("请选择一张手牌");
        Card c = findInHand(p, cardId);
        if (option == 1) {
            if (isEquipmentCard(c)) throw new IllegalArgumentException("【据守】第 1 项只能弃置非装备牌");
            p.getHand().removeIf(x -> x.getId() == c.getId());
            toDiscard(g, c);
            g.log("【据守】" + p.getName() + " 弃置非装备牌 " + c.getType().getCn()
                    + "（" + c.getLabel() + "）");
        } else {
            if (!isEquipmentCard(c)) throw new IllegalArgumentException("【据守】第 2 项只能使用装备牌");
            g.log("【据守】" + p.getName() + " 使用装备牌 " + c.getType().getCn()
                    + "（" + c.getLabel() + "）");
            equip(g, p, c);
        }
        g.setPending(null);
        endPhaseAfterJushou(g, p);
        g.touch();
    }



    // ==================== 曹仁【解围】 ====================

    /** 解围是否能发动：至少要有一张可弃的牌，并且场上有一张能移动的牌 + 合法落点 */
    static boolean canJiewei(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.JIEWEI)) return false;
        if (p.getHand().isEmpty() && p.getAllEquips().isEmpty()) return false;
        return hasJieweiMove(g);
    }

    static boolean hasJieweiMove(Game g) {
        if (g == null) return false;
        for (Player from : g.getPlayers()) {
            if (from == null || !from.isAlive()) continue;
            List<Card> cards = new ArrayList<>(from.getAllEquips());
            cards.addAll(from.getJudges());
            for (Card c : cards) {
                for (Player to : g.getPlayers()) {
                    if (canMoveCardTo(from, c, to)) return true;
                }
            }
        }
        return false;
    }

    /** 装备牌的目标槽必须为空；判定牌的目标判定区不能已有同名牌 */
    static boolean canMoveCardTo(Player from, Card c, Player to) {
        if (from == null || c == null || to == null || !to.isAlive()
                || from.getSeat() == to.getSeat()) return false;
        boolean equipCard = from.getAllEquips().stream().anyMatch(e -> e.getId() == c.getId());
        if (equipCard) {
            if (to.isEquipDisabled()) return false;
            return switch (c.getType().getCategory()) {
                case WEAPON -> to.getWeapon() == null;
                case ARMOR -> to.getArmor() == null;
                case PLUS_HORSE -> to.getPlusHorse() == null;
                case MINUS_HORSE -> to.getMinusHorse() == null;
                // 木牛流马下面有粮时不移动，避免粮的归属歧义
                case TREASURE -> to.getTreasure() == null && from.getLiang().isEmpty();
                default -> false;
            };
        }
        boolean judgeCard = from.getJudges().stream().anyMatch(j -> j.getId() == c.getId());
        if (judgeCard) {
            if (to.isJudgeDisabled()) return false;
            return to.getJudges().stream().noneMatch(j -> j.getShowType() == c.getShowType());
        }
        return false;
    }

    static Player findFieldCardOwner(Game g, int cardId) {
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive()) continue;
            if (x.getAllEquips().stream().anyMatch(c -> c.getId() == cardId)) return x;
            if (x.getJudges().stream().anyMatch(c -> c.getId() == cardId)) return x;
        }
        return null;
    }

    static void startJiewei(Game g, Player p) {
        List<Integer> options = new ArrayList<>();
        p.getHand().forEach(c -> options.add(c.getId()));
        p.getAllEquips().forEach(c -> options.add(c.getId()));
        Pending pd = new Pending();
        pd.setType(Pending.Type.JIEWEI);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setOptions(options);
        pd.setPrompt("【解围】：你从背面翻至正面，可以弃一张牌，然后移动场上的一张牌；也可以放弃");
        g.setPending(pd);
        g.log("【解围】询问【" + p.getName() + "】是否弃一张牌并移动场上的一张牌");
        g.touch();
    }

    /**
     * 解围结算。cardId 为空表示放弃；否则弃掉 cardId 指定的手牌 / 装备，
     * 再把 moveCardId 从原持有者移动到 targetSeat 的对应区域。
     */
    static void jiewei(Game g, int seat, Integer cardId, Integer moveCardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIEWEI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【解围】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (cardId == null) {
            g.setPending(null);
            g.log("【解围】" + p.getName() + " 放弃发动");
            finishJiewei(g, p);
            g.touch();
            return;
        }

        Card discard = p.getHand().stream().filter(c -> c.getId() == cardId).findFirst().orElse(null);
        boolean discardFromEquip = false;
        if (discard == null) {
            discard = p.getAllEquips().stream().filter(c -> c.getId() == cardId).findFirst().orElse(null);
            discardFromEquip = discard != null;
        }
        if (discard == null) throw new IllegalArgumentException("【解围】只能弃置自己的手牌或装备牌");

        if (moveCardId == null || targetSeat == null) {
            throw new IllegalArgumentException("【解围】请选择要移动的场上牌和目标角色");
        }
        if (moveCardId == cardId) throw new IllegalArgumentException("不能移动刚刚弃置的同一张牌");
        Player from = findFieldCardOwner(g, moveCardId);
        if (from == null) throw new IllegalArgumentException("场上没有这张牌");
        Card moveCard = from.getAllEquips().stream().filter(c -> c.getId() == moveCardId).findFirst()
                .orElseGet(() -> from.getJudges().stream().filter(c -> c.getId() == moveCardId)
                        .findFirst().orElse(null));
        Player to = g.playerAt(targetSeat);
        if (moveCard == null) throw new IllegalArgumentException("这张牌不在可移动的区域");
        if (!canMoveCardTo(from, moveCard, to)) {
            throw new IllegalArgumentException("目标角色的对应区域已有牌，不能移动到那里");
        }

        // 先弃牌
        final Card discardCard = discard;
        if (discardFromEquip) {
            takeVisibleCard(g, p, discardCard.getId());
        } else {
            p.getHand().removeIf(c -> c.getId() == discardCard.getId());
        }
        toDiscard(g, discardCard);
        g.log("【解围】" + p.getName() + " 弃置 " + discardCard.getType().getCn()
                + "（" + discardCard.getLabel() + "）");

        // 再移动场上的牌
        boolean isEquip = from.getAllEquips().stream().anyMatch(c -> c.getId() == moveCard.getId());
        if (isEquip) {
            Card moved = takeVisibleCard(g, from, moveCard.getId());
            putEquipOn(to, moved);
            g.log("【解围】" + p.getName() + " 把【" + from.getName() + "】的 "
                    + moved.getType().getCn() + "（" + moved.getLabel() + "）移动到【"
                    + to.getName() + "】的装备区");
        } else {
            for (int i = 0; i < from.getJudges().size(); i++) {
                if (from.getJudges().get(i).getId() == moveCard.getId()) {
                    from.getJudges().remove(i);
                    break;
                }
            }
            to.getJudges().add(moveCard);
            g.log("【解围】" + p.getName() + " 把【" + from.getName() + "】判定区的 "
                    + moveCard.getShowType().getCn() + "（" + moveCard.getLabel() + "）移动到【"
                    + to.getName() + "】的判定区");
        }
        g.setPending(null);
        finishJiewei(g, p);
        g.touch();
    }

    static void putEquipOn(Player p, Card c) {
        switch (c.getType().getCategory()) {
            case WEAPON -> p.setWeapon(c);
            case ARMOR -> p.setArmor(c);
            case PLUS_HORSE -> p.setPlusHorse(c);
            case MINUS_HORSE -> p.setMinusHorse(c);
            case TREASURE -> p.setTreasure(c);
            default -> { }
        }
    }

    static void finishJiewei(Game g, Player p) {
        if (g.isSkipTurnAfterJiewei()) {
            g.setSkipTurnAfterJiewei(false);
            g.log("【解围】" + p.getName() + " 结算完毕，跳过本回合");
            nextTurn(g);
        }
        g.touch();
    }



    // ==================== 界·徐盛【破军】 ====================

    /**
     * 【破军】：使用【杀】指定目标后，询问是否扣置目标至多 X 张牌（X 为其体力值）。
     * 返回 true 表示已经发出询问，【杀】的后续结算由 pojun(...) 接续。
     */
    static boolean maybePojun(Game g, Player source, Player target, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus) {
        if (source == null || !source.isAlive() || !source.hasSkill(Skill.POJUN)) return false;
        if (target == null || !target.isAlive() || target.getHp() <= 0) return false;
        int total = target.getHand().size() + target.getAllEquips().size();
        int max = Math.min(target.getHp(), total);
        if (max <= 0) return false;

        List<Integer> cards = new ArrayList<>();
        target.getHand().forEach(c -> cards.add(c.getId()));
        target.getAllEquips().forEach(c -> cards.add(c.getId()));

        Pending pd = new Pending();
        pd.setType(Pending.Type.POJUN);
        pd.setSeat(source.getSeat());
        pd.setSourceSeat(source.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setSourceCard(shaCard);
        pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        pd.setOptions(cards);
        pd.setNeed(0);
        pd.setMinNeed(0);
        pd.setMaxNeed(max);
        pd.setPrompt("【破军】：你可以扣置【" + target.getName() + "】至多 " + max
                + " 张牌（其体力值 " + target.getHp() + "）于其武将牌旁，当前回合结束后其获得这些牌");
        g.setPending(pd);
        g.log("【破军】询问【" + source.getName() + "】是否扣置【" + target.getName()
                + "】的牌（至多 " + max + " 张）");
        g.touch();
        return true;
    }

    /** 【破军】选择结果：cardIds 为空表示不发动 */
    static void pojun(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.POJUN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【破军】的选牌询问");
        }
        Player source = g.playerAt(seat);
        Player target = g.playerAt(pd.getTargetSeat());
        if (source == null || target == null) throw new IllegalArgumentException("玩家状态异常");

        List<Integer> chosen = cardIds == null ? new ArrayList<>() : new ArrayList<>(cardIds);
        if (chosen.size() != new LinkedHashSet<>(chosen).size()) {
            throw new IllegalArgumentException("【破军】选择的牌重复");
        }
        if (chosen.size() > pd.getMaxNeed()) {
            throw new IllegalArgumentException("【破军】最多扣置 " + pd.getMaxNeed() + " 张牌");
        }
        Set<Integer> valid = new HashSet<>(pd.getOptions());
        for (Integer id : chosen) {
            if (id == null || !valid.contains(id)) {
                throw new IllegalArgumentException("【破军】选择的牌不在目标的手牌或装备区");
            }
        }

        g.setPending(null);
        List<Card> moved = new ArrayList<>();
        for (Integer id : chosen) {
            Card handCard = target.getHand().stream()
                    .filter(c -> c.getId() == id).findFirst().orElse(null);
            if (handCard != null) {
                target.getHand().remove(handCard);
                moved.add(handCard);
            } else {
                Card equip = takeVisibleCard(g, target, id);
                if (equip != null) moved.add(equip);
            }
        }
        target.getPojunCards().addAll(moved);
        if (moved.isEmpty()) {
            g.log("【破军】" + source.getName() + " 不发动");
        } else {
            g.log("【破军】" + source.getName() + " 扣置【" + target.getName() + "】的 "
                    + moved.size() + " 张牌于其武将牌旁，当前回合结束后归还");
        }

        List<Integer> rest = new ArrayList<>(pd.getQueue() == null ? List.of() : pd.getQueue());
        if (target.isAlive()) {
            askShan(g, source, target.getSeat(), pd.getSourceCard(), rest,
                    pd.getShaType(), pd.getShaBonus());
        } else {
            nextShaTarget(g, source, pd.getSourceCard(), rest, pd.getShaType(), pd.getShaBonus());
        }
        g.touch();
    }

    /** 界面高亮：某角色当前能否被【破军】选牌（供前端 / 电脑判断） */
    static boolean canPojun(Player p) {
        return p != null && p.isAlive() && p.getHp() > 0
                && p.getHand().size() + p.getAllEquips().size() > 0;
    }

}
