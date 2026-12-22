package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;

/** 张昭张纮：【直谏】把装备牌置入其他角色装备区并摸牌；【固政】回收弃牌阶段的手牌。 */
final class ZhangZhaoSkills {

    private ZhangZhaoSkills() {
    }

    // ==================== 直谏 ====================

    static void zhijian(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.ZHIJIAN)) throw new IllegalArgumentException("你没有【直谏】");
        if (cardId == null) throw new IllegalArgumentException("请选择一张装备牌");
        if (targetSeat == null || targetSeat == seat) {
            throw new IllegalArgumentException("【直谏】需要选择一名其他角色");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");
        if (target.isEquipDisabled()) {
            throw new IllegalArgumentException("【" + target.getName() + "】的装备区已废除");
        }
        Card card = p.getHand().stream().filter(c -> c.getId() == cardId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("手牌中没有这张牌"));
        if (!card.getType().isEquipment()) {
            throw new IllegalArgumentException("【直谏】只能选择装备牌");
        }

        p.getHand().remove(card);
        card.setAsType(null);
        Card old = null;
        switch (card.getType().getCategory()) {
            case WEAPON -> { old = target.getWeapon(); target.setWeapon(card); }
            case ARMOR -> { old = target.getArmor(); target.setArmor(card); }
            case PLUS_HORSE -> { old = target.getPlusHorse(); target.setPlusHorse(card); }
            case MINUS_HORSE -> { old = target.getMinusHorse(); target.setMinusHorse(card); }
            case TREASURE -> {
                old = target.getTreasure();
                if (old != null && !target.getLiang().isEmpty()) {
                    List<Card> dump = new ArrayList<>(target.getLiang());
                    target.getLiang().clear();
                    dump.forEach(c -> toDiscard(g, c));
                    g.log("【直谏】" + target.getName() + " 的旧宝物被替换，"
                            + dump.size() + " 张粮进入弃牌堆");
                }
                target.setTreasure(card);
            }
            default -> throw new IllegalArgumentException("这不是装备牌");
        }
        if (old != null) {
            toDiscard(g, old);
            onLoseEquip(g, target, old);
        }
        g.log("【直谏】" + p.getName() + " 将 " + card.getType().getCn()
                + "（" + card.getLabel() + "）置入【" + target.getName() + "】的装备区");
        drawCards(g, p, 1);
        g.log("【直谏】" + p.getName() + " 摸 1 张牌");
        g.touch();
    }

    // ==================== 固政 ====================

    /** 记录弃牌阶段弃置的手牌（只记录，不触发；等弃牌阶段结束时再询问固政）。 */
    static void recordDiscard(Game g, Player p, List<Card> cards) {
        if (g == null || p == null || cards == null || cards.isEmpty()) return;
        if (g.getDiscardPhaseCards() == null) g.setDiscardPhaseCards(new ArrayList<>());
        if (g.getDiscardPhaseSeat() != p.getSeat()) {
            g.getDiscardPhaseCards().clear();
            g.setDiscardPhaseSeat(p.getSeat());
        }
        g.getDiscardPhaseCards().addAll(cards);
    }

    /** 弃牌阶段结束：其他角色有【固政】时询问。 */
    static boolean maybeGuzheng(Game g, Player current) {
        if (g == null || !g.isPlaying() || current == null) return false;
        List<Card> cards = g.getDiscardPhaseCards();
        if (cards == null || cards.isEmpty()) return false;
        if (g.getDiscardPhaseSeat() != current.getSeat()) {
            cards.clear();
            return false;
        }
        // 只保留还在弃牌堆里的牌
        cards.removeIf(c -> g.getDiscard().stream().noneMatch(x -> x.getId() == c.getId()));
        if (cards.isEmpty()) return false;
        Player owner = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getSeat() != current.getSeat()
                        && x.hasSkill(Skill.GUZHENG))
                .findFirst().orElse(null);
        if (owner == null) {
            cards.clear();
            return false;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.GUZHENG);
        pd.setSeat(owner.getSeat());
        pd.setSourceSeat(current.getSeat());
        pd.setOptions(cards.stream().map(Card::getId).collect(Collectors.toList()));
        pd.setRevealedCards(new ArrayList<>(cards));
        pd.setPrompt("【固政】：是否令【" + current.getName()
                + "】获得其于弃牌阶段弃置的一张手牌？若如此做，你获得其余的牌");
        g.setPending(pd);
        g.log("【固政】" + owner.getName() + " 询问是否回收【" + current.getName() + "】弃置的手牌");
        g.touch();
        return true;
    }

    static void guzheng(Game g, int seat, Integer cardId) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GUZHENG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【固政】的询问");
        }
        Player owner = g.playerAt(seat);
        Player target = g.playerAt(pd.getSourceSeat());
        List<Card> cards = g.getDiscardPhaseCards() == null
                ? new ArrayList<>() : new ArrayList<>(g.getDiscardPhaseCards());
        g.setPending(null);
        if (owner == null || target == null || !owner.isAlive() || !target.isAlive() || cards.isEmpty()) {
            g.getDiscardPhaseCards().clear();
            g.setDiscardPhaseSeat(-1);
            GameEngine.endPhase(g);
            g.touch();
            return;
        }
        if (cardId == null) {
            g.getDiscardPhaseCards().clear();
            g.setDiscardPhaseSeat(-1);
            g.log("【固政】" + owner.getName() + " 放弃发动");
            GameEngine.endPhase(g);
            g.touch();
            return;
        }
        Card chosen = cards.stream().filter(c -> c.getId() == cardId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("这张牌不在本次弃牌记录中"));
        cards.remove(chosen);
        removeFromDiscard(g, chosen);
        chosen.setAsType(null);
        target.getHand().add(chosen);
        g.log("【固政】" + target.getName() + " 收回 " + chosen.getType().getCn()
                + "（" + chosen.getLabel() + "）");

        for (Card c : cards) {
            removeFromDiscard(g, c);
            c.setAsType(null);
            owner.getHand().add(c);
        }
        if (!cards.isEmpty()) {
            g.log("【固政】" + owner.getName() + " 获得其余 " + cards.size() + " 张牌");
        }
        g.getDiscardPhaseCards().clear();
        g.setDiscardPhaseSeat(-1);
        GameEngine.endPhase(g);
        g.touch();
    }

    private static void removeFromDiscard(Game g, Card c) {
        for (int i = 0; i < g.getDiscard().size(); i++) {
            if (g.getDiscard().get(i).getId() == c.getId()) {
                g.getDiscard().remove(i);
                return;
            }
        }
    }
}
