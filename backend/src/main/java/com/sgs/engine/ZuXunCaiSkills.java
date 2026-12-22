package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 族荀采：烈誓 / 点盏 / 还阴 / 蹈节。
 */
final class ZuXunCaiSkills {

    private ZuXunCaiSkills() {}

    // ==================== 烈誓 ====================

    static void lieshi(Game g, int seat, int option, Integer targetSeat) {
        EngineUtils.requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("【烈誓】只能在出牌阶段发动");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.LIESHI)) {
            throw new IllegalArgumentException("玩家状态异常");
        }
        if (p.isLieshiUsed()) throw new IllegalArgumentException("【烈誓】本出牌阶段已发动过");
        if (option < 1 || option > 3) throw new IllegalArgumentException("【烈誓】选项必须是 1 / 2 / 3");
        Player target = g.playerAt(targetSeat == null ? -1 : targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("请选择一名存活角色");
        p.setLieshiUsed(true);
        applyLieshiOption(g, p, option);
        List<Integer> other = new ArrayList<>();
        for (int i = 1; i <= 3; i++) if (i != option) other.add(i);
        // 选项 1 的火焰伤害可能先触发【三首】/濒死求桃；等这些响应结束后再问另一项。
        // 即使 p 已到 0 血，只要还在濒死询问中，也先记下；救回后再由安全结算点补发。
        if (g.getPending() != null) {
            g.setLieshiSourceSeat(p.getSeat());
            g.setLieshiOtherSeat(target.getSeat());
            g.setLieshiOtherOptions(other);
            return;
        }
        if (!p.isAlive()) {
            g.setLieshiOtherSeat(-1);
            g.touch();
            return;
        }
        startLieshiOther(g, p, target, other);
    }

    private static void startLieshiOther(Game g, Player source, Player target,
                                         List<Integer> other) {
        Pending pd = new Pending();
        pd.setType(Pending.Type.LIESHI_OTHER);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(source.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setOptions(other);
        pd.setPrompt("【烈誓】" + source.getName()
                + " 已选择一项；请从另外两项中选择一项执行");
        g.setPending(pd);
        g.touch();
    }

    /** 安全结算点：补发因选项 1 伤害响应而延迟的【烈誓】另一项询问 */
    static void settleDeferred(Game g) {
        if (g == null || g.getPending() != null) return;
        int targetSeat = g.getLieshiOtherSeat();
        if (targetSeat < 0) return;
        int sourceSeat = g.getLieshiSourceSeat();
        Player source = g.playerAt(sourceSeat);
        Player target = g.playerAt(targetSeat);
        List<Integer> opts = new ArrayList<>(g.getLieshiOtherOptions());
        g.setLieshiOtherSeat(-1);
        g.setLieshiSourceSeat(-1);
        g.getLieshiOtherOptions().clear();
        if (source == null || !source.isAlive() || target == null || !target.isAlive()) return;
        startLieshiOther(g, source, target, opts);
    }

    private static void applyLieshiOption(Game g, Player p, int option) {
        switch (option) {
            case 1 -> {
                p.setJudgeDisabled(true);
                // 废除判定区：判定区里已有的牌一并置入弃牌堆
                if (!p.getJudges().isEmpty()) {
                    List<Card> judges = new ArrayList<>(p.getJudges());
                    p.getJudges().clear();
                    for (Card c : judges) EngineUtils.toDiscard(g, c);
                    g.log("【烈誓】" + p.getName() + " 废除判定区，弃置判定牌 "
                            + judges.size() + " 张");
                }
                g.log("【烈誓】" + p.getName() + " 废除判定区，并受到 1 点火焰伤害");
                CombatEngine.damage(g, p, 1, null, true, "火");
            }
            case 2 -> discardAllOfType(g, p, CardType.SHAN);
            case 3 -> discardAllOfType(g, p, CardType.SHA);
            default -> { }
        }
    }

    private static void discardAllOfType(Game g, Player p, CardType type) {
        List<Card> cards = p.getHand().stream()
                .filter(c -> c.getShowType() == type)
                .collect(Collectors.toList());
        for (Card c : cards) {
            p.getHand().removeIf(x -> x.getId() == c.getId());
            EngineUtils.toDiscard(g, c);
        }
        g.log("【烈誓】" + p.getName() + " 弃置所有【" + type.getCn() + "】共 "
                + cards.size() + " 张");
    }

    static void lieshiOther(Game g, int seat, int option) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LIESHI_OTHER || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【烈誓】的另一项询问");
        }
        if (!pd.getOptions().contains(option)) {
            throw new IllegalArgumentException("只能选择刚才没有选择的另外两项");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        g.log("【烈誓】" + p.getName() + " 选择第 " + option + " 项");
        applyLieshiOption(g, p, option);
        g.touch();
    }

    // ==================== 点盏 ====================

    /** 使用一张牌后调用；targets 是这张牌指定的目标座位 */
    static void onCardUsed(Game g, Player p, Card card, List<Integer> targets) {
        if (g == null || p == null || card == null || card.isVirtual()) return;
        if (!p.hasSkill(Skill.DIANZHAN)) return;
        int round = g.getRound();
        if (p.getDianzhanRound() != round) {
            p.setDianzhanRound(round);
            p.getDianzhanSuits().clear();
        }
        Suit suit = card.getSuit();
        if (suit == null || !p.getDianzhanSuits().add(suit.name())) return;

        // 唯一目标
        Player target = null;
        if (targets != null) {
            List<Integer> uniq = new ArrayList<>(new LinkedHashSet<>(targets));
            if (uniq.size() == 1) {
                Player t = g.playerAt(uniq.get(0));
                if (t != null && t.isAlive()) {
                    target = t;
                    if (!t.isChained()) {
                        t.setChained(true);
                        g.log("【点盏】" + p.getName() + " 使用 " + card.getLabel()
                                + "，横置唯一目标【" + t.getName() + "】");
                    } else {
                        g.log("【点盏】" + p.getName() + " 使用 " + card.getLabel()
                                + "，唯一目标【" + t.getName() + "】已横置");
                    }
                }
            }
        }

        // 重铸此花色所有手牌；快照避免把重铸摸到的新牌继续重铸
        List<Card> sameSuit = p.getHand().stream()
                .filter(c -> c.getSuit() == suit)
                .collect(Collectors.toList());
        int recast = 0;
        for (Card c : sameSuit) {
            if (p.getHand().removeIf(x -> x.getId() == c.getId())) {
                EngineUtils.toDiscard(g, c);
                EngineUtils.drawCards(g, p, 1);
                recast++;
            }
        }
        if (recast > 0) g.log("【点盏】" + p.getName() + " 重铸 " + suit.getCn()
                + " 花色手牌 " + recast + " 张");
        if (target != null || recast > 0) {
            EngineUtils.drawCards(g, p, 1);
            g.log("【点盏】横置或重铸已完成，摸 1 张牌");
        } else {
            g.log("【点盏】既未横置也未重铸，不摸牌");
        }
        g.touch();
    }

    // ==================== 还阴 ====================

    static void onEnterDying(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.HUANYIN)) return;
        int draw = 4 - p.getHandCount();
        if (draw <= 0) return;
        EngineUtils.drawCards(g, p, draw);
        g.log("【还阴】" + p.getName() + " 进入濒死，将手牌摸至四张（摸 " + draw + "）");
        g.touch();
    }

    // ==================== 蹈节 ====================

    private static boolean isNonDamageTrick(Card card) {
        if (card == null) return false;
        CardType t = card.getShowType();
        if (t == null || !t.isTrick()) return false;
        return t != CardType.JUEDOU && t != CardType.NANMAN
                && t != CardType.WANJIAN && t != CardType.HUOGONG;
    }

    /** 使用一张非伤害锦囊后调用；返回 true 表示已经弹出【蹈节】询问 */
    static boolean onTrickUsed(Game g, Player p, Card card) {
        if (g == null || p == null || card == null || card.isVirtual()) return false;
        if (!p.hasSkill(Skill.DAOJIE) || p.isDaojieUsed() || !isNonDamageTrick(card)) return false;
        if (g.getPending() != null || g.getNullify() != null) return false;
        // 此牌必须已经进入弃牌堆，才能交给同族角色
        Card inDiscard = g.getDiscard().stream()
                .filter(c -> c.getId() == card.getId()).findFirst().orElse(null);
        if (inDiscard == null) return false;
        String clan = GeneralInfo.clanOf(p.getGeneral());
        if (clan.isEmpty()) return false;
        List<Integer> sameClan = g.getPlayers().stream()
                .filter(t -> t != null && t.isAlive() && clan.equals(GeneralInfo.clanOf(t.getGeneral())))
                .map(Player::getSeat).collect(Collectors.toList());
        if (sameClan.isEmpty()) return false;
        p.setDaojieUsed(true);
        List<String> skills = p.getSkills().stream()
                .filter(s -> s.getKind() == Skill.Kind.PASSIVE)
                .map(Skill::name).collect(Collectors.toList());
        Pending pd = new Pending();
        pd.setType(Pending.Type.DAOJIE);
        pd.setSeat(p.getSeat());
        pd.setSourceCard(inDiscard);
        pd.setSeatOptions(sameClan);
        pd.setSkillOptions(skills);
        pd.setPrompt("【蹈节】你首次使用非伤害锦囊【" + card.getDisplayName()
                + "】：请失去 1 点体力或一个锁定技，令一名同族角色获得此牌");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void daojie(Game g, int seat, String loseSkill, Integer targetSeat) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.DAOJIE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【蹈节】询问");
        }
        Player p = g.playerAt(seat);
        Player target = g.playerAt(targetSeat == null ? -1 : targetSeat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (target == null || !target.isAlive() || !pd.getSeatOptions().contains(target.getSeat())) {
            throw new IllegalArgumentException("请选择一名同族存活角色");
        }
        if (loseSkill != null && !pd.getSkillOptions().contains(loseSkill)) {
            throw new IllegalArgumentException("这个技能不是可失去的锁定技");
        }
        g.setPending(null);
        if (loseSkill != null) {
            Skill lost = Skill.valueOf(loseSkill);
            p.getSkills().remove(lost);
            if (p.getSkill() == lost) p.setSkill(null);
            g.log("【蹈节】" + p.getName() + " 失去锁定技【" + lost.getCn() + "】");
        } else {
            p.setHp(p.getHp() - 1);
            g.log("【蹈节】" + p.getName() + " 失去 1 点体力（当前 " + p.getHp() + "）");
        }
        Card card = pd.getSourceCard();
        if (card != null && g.getDiscard().removeIf(c -> c.getId() == card.getId())) {
            card.setAsType(null);
            target.getHand().add(card);
            g.log("【蹈节】" + target.getName() + " 获得【" + card.getDisplayName()
                    + "】（" + card.getLabel() + "）");
        } else {
            g.log("【蹈节】这张牌已经不在弃牌堆，无法交给同族角色");
        }
        if (p.getHp() <= 0) CombatEngine.enterDying(g, p, null);
        g.touch();
    }
}
