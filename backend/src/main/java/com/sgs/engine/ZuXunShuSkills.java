package com.sgs.engine;

import com.sgs.model.Card;
import com.sgs.model.CardType;
import com.sgs.model.Game;
import com.sgs.model.Pending;
import com.sgs.model.Phase;
import com.sgs.model.Player;
import com.sgs.model.Skill;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** 族荀淑：神君 / 八龙 / 蹈节（蹈节与族荀采共用实现）。 */
final class ZuXunShuSkills {
    private ZuXunShuSkills() {}

    static void init(Game g) {
        if (g == null) return;
        for (Player p : g.getPlayers()) {
            if (p != null && p.hasSkill(Skill.BALONG)) p.setBalongHpLast(p.getHp());
        }
    }

    /** 一名角色使用【杀】或普通锦囊时，标记族荀淑手中所有同名手牌为「神君」。 */
    static void onCardUsed(Game g, Player user, Card card) {
        if (g == null || card == null) return;
        CardType type = card.getShowType();
        if (type == null || !(type.isSha() || type.isTrick())) return;
        String name = type.getCn();
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.SHENJUN)) continue;
            int before = p.getShenjunCards().size();
            for (Card hand : p.getHand()) {
                if (hand.getShowType() != null && name.equals(hand.getShowType().getCn())) {
                    p.getShenjunCards().add(hand.getId());
                }
            }
            if (p.getShenjunCards().size() > before) {
                p.getShenjunNames().add(name);
                g.log("【神君】" + p.getName() + " 展示同名手牌「" + name + "」，当前「神君」牌 "
                        + p.getShenjunCards().size() + " 张");
            }
        }
    }

    /** 出牌阶段结束：族荀淑可以把当前所有神君牌当任意已标记牌名的牌使用。 */
    static boolean maybeShenjunEnd(Game g, Player current) {
        if (g == null || current == null) return false;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.SHENJUN)) continue;
            if (p.getShenjunCards().isEmpty() || p.isShenjunUsed()) continue;
            List<Card> marked = new ArrayList<>();
            for (Card c : p.getHand()) {
                if (p.getShenjunCards().contains(c.getId())) marked.add(c);
            }
            if (marked.isEmpty()) {
                p.getShenjunCards().clear();
                p.getShenjunNames().clear();
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.SHENJUN);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setRevealedCards(marked);
            pd.setOptions(marked.stream().map(Card::getId).toList());
            pd.setSkillOptions(new ArrayList<>(p.getShenjunNames()));
            pd.setSeatOptions(g.getPlayers().stream()
                    .filter(x -> x != null && x.isAlive() && x.getSeat() != p.getSeat())
                    .map(Player::getSeat).toList());
            pd.setMaxNeed(marked.size());
            pd.setPrompt("【神君】本阶段结束时，你可以将 " + marked.size()
                    + " 张「神君」牌当任意一种已标记牌名的牌使用");
            g.setPending(pd);
            g.setShenjunEndPlaySeat(current.getSeat());
            g.log("【神君】询问【" + p.getName() + "】是否使用 " + marked.size() + " 张神君牌");
            g.touch();
            return true;
        }
        return false;
    }

    /** 回答【神君】：把当前所有神君牌当指定牌名使用。 */
    static void answerShenjun(Game g, int seat, String name, Integer targetSeat) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.SHENJUN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【神君】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        List<Card> marked = new ArrayList<>();
        for (Card c : p.getHand()) if (pd.getOptions().contains(c.getId())) marked.add(c);

        if (name == null || name.isEmpty()) {
            clearShenjun(g, p);
            g.setPending(null);
            g.setShenjunEndPlaySeat(-1);
            g.log("【神君】" + p.getName() + " 放弃使用");
            g.touch();
            GameEngine.enterDiscardPhase(g);
            return;
        }
        CardType type = null;
        for (CardType t : CardType.values()) {
            if (t.getCn().equals(name)) { type = t; break; }
        }
        if (type == null || !pd.getSkillOptions().contains(name)) {
            throw new IllegalArgumentException("只能选择本次已标记的牌名");
        }
        if (marked.isEmpty()) {
            clearShenjun(g, p);
            g.setPending(null);
            g.setShenjunEndPlaySeat(-1);
            GameEngine.enterDiscardPhase(g);
            return;
        }
        if (needsTarget(type)) {
            if (targetSeat == null) throw new IllegalArgumentException("【神君】打出【" + name + "】需要选择目标");
            Player target = g.playerAt(targetSeat);
            if (target == null || !target.isAlive() || targetSeat == p.getSeat()) {
                throw new IllegalArgumentException("【神君】目标不存在或不能选择自己");
            }
        }
        // X 张神君牌当【杀】：逐张使用，且不计入本回合出杀次数；非当前回合也可临时切换当前角色结算
        if (type.isSha()) {
            startShenjunSha(g, p, type, marked, targetSeat);
            return;
        }
        if (g.getCurrent() != p.getSeat() || g.getPhase() != Phase.PLAY) {
            // 非当前回合的其他牌型只完成神君牌的转化展示，不强行改变当前回合
            for (Card c : marked) {
                p.getHand().removeIf(x -> x.getId() == c.getId());
                EngineUtils.toDiscard(g, c);
            }
            clearShenjun(g, p);
            g.setPending(null);
            g.setShenjunEndPlaySeat(-1);
            g.log("【神君】" + p.getName() + " 将 " + marked.size() + " 张牌转化为【"
                    + name + "】（非其回合，暂不结算使用）");
            g.touch();
            GameEngine.enterDiscardPhase(g);
            return;
        }
        p.setShenjunUsed(true);
        // 神君牌作为转化材料消耗
        for (Card c : marked) {
            p.getHand().removeIf(x -> x.getId() == c.getId());
            EngineUtils.toDiscard(g, c);
        }
        int id = 88000 + g.getCardSeq();
        g.setCardSeq(g.getCardSeq() + 1);
        Card virtual = new Card(id, com.sgs.model.Suit.SPADE, 1, type);
        virtual.setVirtual(true);
        p.getHand().add(virtual);
        g.setPending(null);
        g.log("【神君】" + p.getName() + " 将 " + marked.size() + " 张牌当【" + name + "】使用");
        List<Integer> useTargets = needsTarget(type) && targetSeat != null
                ? List.of(targetSeat) : List.of();
        int endSeat = g.getShenjunEndPlaySeat();
        int oldCurrent = g.getCurrent();
        boolean temp = oldCurrent != p.getSeat();
        if (temp) {
            // 神君可以在别人的阶段结束时使用；临时把“当前角色”切到族荀淑完成出牌
            g.setCurrent(p.getSeat());
            g.setShenjunEndPlaySeat(-1);
        }
        try {
            if (temp) {
                PlayEngine.playCardInternal(g, p.getSeat(), id, null, useTargets, false);
            } else {
                GameEngine.playCard(g, p.getSeat(), id, useTargets);
            }
        } catch (RuntimeException e) {
            p.getHand().removeIf(x -> x.getId() == id);
            g.log("【神君】使用失败：" + e.getMessage());
        } finally {
            if (temp) {
                g.setCurrent(oldCurrent);
                g.setShenjunEndPlaySeat(endSeat);
            }
        }
        clearShenjun(g, p);
        if (temp && g.getPending() == null) {
            SkillEngine.juejingSettle(g);
        }
        if (g.getPending() == null && g.getPhase() == Phase.PLAY
                && g.getShenjunEndPlaySeat() >= 0) {
            g.setShenjunEndPlaySeat(-1);
            GameEngine.enterDiscardPhase(g);
        } else if (g.getPending() == null) {
            g.setShenjunEndPlaySeat(-1);
        }
        g.touch();
    }

    /** 神君把 X 张牌当 X 张【杀】逐张结算。 */
    private static void startShenjunSha(Game g, Player p, CardType type,
                                        List<Card> marked, int targetSeat) {
        int endSeat = g.getShenjunEndPlaySeat();
        int oldCurrent = g.getCurrent();
        boolean temp = oldCurrent != p.getSeat();
        for (Card c : marked) {
            p.getHand().removeIf(x -> x.getId() == c.getId());
            EngineUtils.toDiscard(g, c);
        }
        p.setShenjunUsed(true);
        p.getShenjunCards().clear();
        p.getShenjunNames().clear();
        g.setPending(null);
        g.setShenjunShaRemaining(marked.size());
        g.setShenjunShaTarget(targetSeat);
        g.setShenjunShaOldCurrent(oldCurrent);
        g.setShenjunShaEndSeat(endSeat);
        g.setShenjunShaTemp(temp);
        g.setShenjunShaType(type);
        g.setShenjunShaActive(true);
        if (temp) g.setCurrent(p.getSeat());
        g.setShenjunEndPlaySeat(-1);
        g.log("【神君】" + p.getName() + " 将 " + marked.size() + " 张牌逐张当【"
                + type.getCn() + "】使用（不计入出杀次数）");
        shenjunShaSettle(g);
    }

    /** 安全结算点：继续逐张使用神君【杀】；每次响应结束后会再次进入。 */
    static void shenjunShaSettle(Game g) {
        if (g == null || g.getPending() != null) return;
        // 没有进行中的神君杀队列时直接返回，避免误清 shenjunEndPlaySeat（非杀牌型可能仍在等响应）
        if (!g.isShenjunShaActive()) return;
        if (g.getShenjunShaRemaining() <= 0) {
            finishShenjunSha(g);
            return;
        }
        if (!g.isPlaying()) {
            finishShenjunSha(g);
            return;
        }
        int targetSeat = g.getShenjunShaTarget();
        Player target = g.playerAt(targetSeat);
        Player p = g.playerAt(g.getCurrent());
        if (p == null || !p.isAlive() || target == null || !target.isAlive()) {
            finishShenjunSha(g);
            return;
        }
        while (g.getShenjunShaRemaining() > 0 && g.getPending() == null && g.isPlaying()) {
            if (!target.isAlive()) break;
            g.setShenjunShaRemaining(g.getShenjunShaRemaining() - 1);
            int id = 88000 + g.getCardSeq();
            g.setCardSeq(g.getCardSeq() + 1);
            Card virtual = new Card(id, com.sgs.model.Suit.SPADE, 1, g.getShenjunShaType());
            virtual.setVirtual(true);
            try {
                PlayEngine.useSha(g, p, List.of(virtual), List.of(targetSeat),
                        "神君", g.getShenjunShaType());
            } catch (RuntimeException e) {
                g.log("【神君】使用【杀】失败：" + e.getMessage());
                break;
            }
            if (g.getPending() != null) return;
            if (!g.isPlaying()) break;
        }
        if (g.getPending() == null) finishShenjunSha(g);
    }

    private static void finishShenjunSha(Game g) {
        if (g == null) return;
        boolean temp = g.isShenjunShaTemp();
        int oldCurrent = g.getShenjunShaOldCurrent();
        int endSeat = g.getShenjunShaEndSeat();
        g.setShenjunShaRemaining(0);
        g.setShenjunShaTarget(-1);
        g.setShenjunShaOldCurrent(-1);
        g.setShenjunShaEndSeat(-1);
        g.setShenjunShaTemp(false);
        g.setShenjunShaActive(false);
        if (temp && oldCurrent >= 0) g.setCurrent(oldCurrent);
        g.setShenjunEndPlaySeat(endSeat);
        if (g.getPending() == null && g.getPhase() == Phase.PLAY && endSeat >= 0
                && g.isPlaying()) {
            g.setShenjunEndPlaySeat(-1);
            GameEngine.enterDiscardPhase(g);
        }
        g.touch();
    }

    /** 出牌阶段结束时清空其他角色残留的神君标记（神君只在本阶段有效）。 */
    static void clearOtherMarks(Game g, Player current) {
        if (g == null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || p == current) continue;
            p.getShenjunCards().clear();
            p.getShenjunNames().clear();
        }
    }

    private static boolean needsTarget(CardType type) {
        if (type == null) return false;
        if (type.isSha() || type == CardType.JUEDOU || type == CardType.GUOHE
                || type == CardType.SHUNSHOU || type == CardType.LEIBU
                || type == CardType.BINGLIANG || type == CardType.HUOGONG) return true;
        return false;
    }

    private static void clearShenjun(Game g, Player p) {
        p.setShenjunUsed(true);
        p.getShenjunCards().clear();
        p.getShenjunNames().clear();
    }

    /** 安全结算点：神君使用的牌响应完后继续弃牌阶段。 */
    static void settle(Game g) {
        if (g == null || g.getPending() != null || g.getShenjunEndPlaySeat() < 0) return;
        if (g.getPhase() != Phase.PLAY) {
            g.setShenjunEndPlaySeat(-1);
            return;
        }
        int seat = g.getShenjunEndPlaySeat();
        g.setShenjunEndPlaySeat(-1);
        Player p = g.playerAt(seat);
        if (p != null) {
            p.setShenjunUsed(true);
            p.getShenjunCards().clear();
            p.getShenjunNames().clear();
        }
        GameEngine.enterDiscardPhase(g);
    }

    /** 【八龙】：每回合体力值首次变化后，若锦囊牌是唯一最多的类型，展示并摸至存活人数。 */
    static void checkBalong(Game g) {
        if (g == null || !g.isPlaying()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.BALONG)) continue;
            if (p.getBalongHpLast() < 0) {
                p.setBalongHpLast(p.getHp());
                continue;
            }
            if (p.getHp() == p.getBalongHpLast()) continue;
            int key = g.getRound() * 100 + g.getCurrent();
            int old = p.getBalongHpLast();
            p.setBalongHpLast(p.getHp());
            if (p.getBalongTurnKey() == key) continue;
            p.setBalongTurnKey(key);
            int basic = 0, trick = 0, equip = 0;
            for (Card c : p.getHand()) {
                CardType t = c.getShowType();
                if (t == null) continue;
                if (t.isTrick()) trick++;
                else if (t.isEquipment()) equip++;
                else basic++;
            }
            if (trick > 0 && trick > basic && trick > equip) {
                g.log("【八龙】" + p.getName() + " 体力 " + old + "→" + p.getHp()
                        + "，手牌锦囊牌 " + trick + " 张为唯一最多，展示手牌并摸至存活人数");
                for (Card c : p.getHand()) g.log("【八龙】展示 " + c.getLabel()
                        + "（" + c.getType().getCn() + "）");
                int alive = (int) g.getPlayers().stream().filter(x -> x != null && x.isAlive()).count();
                int need = Math.max(0, alive - p.getHandCount());
                for (int i = 0; i < need; i++) p.getHand().add(EngineUtils.drawOne(g));
                if (need > 0) g.log("【八龙】" + p.getName() + " 摸 " + need + " 张牌");
            }
        }
    }
}
