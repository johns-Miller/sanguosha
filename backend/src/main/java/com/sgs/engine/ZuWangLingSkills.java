package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.CardType;
import com.sgs.model.Game;
import com.sgs.model.Pending;
import com.sgs.model.Phase;
import com.sgs.model.Player;
import com.sgs.model.Skill;
import com.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

/** 族王淩：驳龙 / 中流。 */
final class ZuWangLingSkills {
    private ZuWangLingSkills() {}

    /** 【驳龙】开始：让目标二选一。 */
    static void bolong(Game g, int seat, Integer targetSeat) {
        if (g == null || !g.isPlaying()) throw new IllegalArgumentException("游戏未开始");
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.BOLONG)) {
            throw new IllegalArgumentException("当前角色没有【驳龙】");
        }
        if (p.isBolongUsed()) throw new IllegalArgumentException("【驳龙】本出牌阶段已经发动过");
        if (targetSeat == null) throw new IllegalArgumentException("请选择一名其他角色");
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive() || target.getSeat() == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        if (!EngineUtils.inAttackRange(g, p, target)) {
            throw new IllegalArgumentException("目标不在攻击范围内");
        }
        p.setBolongUsed(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.BOLONG);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(seat);
        pd.setTargetSeat(target.getSeat());
        pd.setOptions(List.of(1, 2));
        pd.setPrompt("【驳龙】请选择：1. 令" + p.getName() + "交给你一张牌，视为其对你使用雷【杀】；"
                + "2. 交给你 " + p.getHandCount() + " 张牌，视为你对其使用【酒】");
        g.setPending(pd);
        g.log("【驳龙】" + p.getName() + " 令【" + target.getName() + "】选择一项");
        g.touch();
    }

    /** 目标选择驳龙选项。 */
    static void choice(Game g, int seat, Integer option) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BOLONG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【驳龙】选择");
        }
        Player target = g.playerAt(seat);
        Player source = g.playerAt(pd.getSourceSeat());
        if (target == null || source == null || !target.isAlive() || !source.isAlive()) {
            throw new IllegalArgumentException("角色状态异常");
        }
        if (option == null || (option != 1 && option != 2)) {
            throw new IllegalArgumentException("请选择第 1 或第 2 项");
        }
        if (option == 1) {
            if (source.getHand().isEmpty()) {
                throw new IllegalArgumentException("对方没有手牌，不能选择第 1 项");
            }
            Pending next = new Pending();
            next.setType(Pending.Type.BOLONG_GIVE);
            next.setSeat(source.getSeat());
            next.setSourceSeat(source.getSeat());
            next.setTargetSeat(target.getSeat());
            next.setRevealedCards(new ArrayList<>(source.getHand()));
            next.setOptions(source.getHand().stream().map(Card::getId).toList());
            next.setPrompt("【驳龙】请交给【" + target.getName() + "】一张牌，然后视为对其使用雷【杀】");
            g.setPending(next);
            g.log("【驳龙】" + target.getName() + " 选择第 1 项");
        } else {
            Pending next = new Pending();
            next.setType(Pending.Type.BOLONG_TAKE);
            next.setSeat(target.getSeat());
            next.setSourceSeat(source.getSeat());
            next.setTargetSeat(target.getSeat());
            next.setNeed(source.getHandCount());
            next.setMaxNeed(source.getHandCount());
            next.setRevealedCards(new ArrayList<>(target.getHand()));
            next.setOptions(target.getHand().stream().map(Card::getId).toList());
            next.setPrompt("【驳龙】请交给【" + source.getName() + "】"
                    + source.getHandCount() + " 张手牌；然后视为你对其使用【酒】");
            g.setPending(next);
            g.log("【驳龙】" + target.getName() + " 选择第 2 项");
        }
        g.touch();
    }

    /** 选项 1：源交给目标一张牌，然后视为使用雷【杀】。 */
    static void give(Game g, int seat, Integer cardId) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BOLONG_GIVE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【驳龙】交牌");
        }
        Player source = g.playerAt(seat);
        Player target = g.playerAt(pd.getTargetSeat());
        if (source == null || target == null || !source.isAlive() || !target.isAlive()) {
            throw new IllegalArgumentException("角色状态异常");
        }
        Card card = source.getHand().stream().filter(c -> c.getId() == cardId).findFirst().orElse(null);
        if (card == null) throw new IllegalArgumentException("请选择自己的一张手牌");
        source.getHand().remove(card);
        target.getHand().add(card);
        g.setPending(null);
        g.log("【驳龙】" + source.getName() + " 交给【" + target.getName() + "】"
                + card.getLabel() + "（" + card.getType().getCn() + "）");
        // 视为使用一张雷【杀】：使用虚拟牌，不进入弃牌堆
        int id = 89000 + g.getCardSeq();
        g.setCardSeq(g.getCardSeq() + 1);
        Card virtual = new Card(id, Suit.SPADE, 1, CardType.LEISHA);
        virtual.setVirtual(true);
        try {
            PlayEngine.useSha(g, source, List.of(virtual), List.of(target.getSeat()),
                    "驳龙", CardType.LEISHA);
        } catch (RuntimeException e) {
            g.log("【驳龙】雷【杀】结算失败：" + e.getMessage());
        }
        g.touch();
    }

    /** 选项 2：目标交给源与源手牌数等量的牌，源获得【酒】效果。 */
    static void take(Game g, int seat, List<Integer> cardIds) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.BOLONG_TAKE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【驳龙】交牌");
        }
        Player target = g.playerAt(seat);
        Player source = g.playerAt(pd.getSourceSeat());
        if (target == null || source == null || !target.isAlive() || !source.isAlive()) {
            throw new IllegalArgumentException("角色状态异常");
        }
        List<Integer> ids = cardIds == null ? new ArrayList<>() : new ArrayList<>(cardIds);
        if (ids.size() > pd.getNeed()) throw new IllegalArgumentException("交牌数量不能超过 " + pd.getNeed());
        List<Card> moved = new ArrayList<>();
        for (Integer id : ids) {
            Card c = target.getHand().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            if (c == null) throw new IllegalArgumentException("手牌中找不到所选牌");
            target.getHand().remove(c);
            source.getHand().add(c);
            moved.add(c);
        }
        g.setPending(null);
        if (!moved.isEmpty()) {
            g.log("【驳龙】" + target.getName() + " 交给【" + source.getName() + "】"
                    + moved.size() + " 张牌");
        }
        source.setJiuBuff(true);
        g.log("【驳龙】" + target.getName() + " 视为对【" + source.getName()
                + "】使用【酒】，其下一张【杀】伤害 +1");
        g.touch();
    }

    /** 【中流】：使用的牌若不是同族角色的手牌，重置武将牌上的技能发动记录。 */
    static void onCardUsed(Game g, Player p, Card card, boolean fromHand) {
        if (g == null || p == null || card == null || !p.hasSkill(Skill.ZHONGLIU)) return;
        if (fromHand) return;
        boolean changed = false;
        if (p.isBolongUsed()) {
            p.setBolongUsed(false);
            changed = true;
        }
        if (changed) {
            g.log("【中流】" + p.getName() + " 使用的牌不为同族角色手牌，视为未发动武将牌上的技能");
        }
    }

    static void resetOnTurn(Game g, Player p) {
        if (p == null) return;
        p.setBolongUsed(false);
    }
}
