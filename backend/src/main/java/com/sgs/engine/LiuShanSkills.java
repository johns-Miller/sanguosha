package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;

/** 刘禅：【享乐】【放权】【若愚】。 */
final class LiuShanSkills {

    private LiuShanSkills() {}

    // ==================== 享乐 ====================

    /**
     * 【享乐】：成为【杀】的目标后，使用者需弃一张基本牌，否则此【杀】对刘禅无效。
     * 返回 true 表示已挂起询问 / 已跳过本次【杀】。
     */
    static boolean tryXiangle(Game g, Player source, Player target, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus) {
        if (g == null || source == null || target == null || !target.isAlive()
                || !target.hasSkill(Skill.XIANGLE) || source.getSeat() == target.getSeat()) {
            return false;
        }
        List<Integer> basics = source.getHand().stream()
                .filter(c -> c.getShowType().isBasic())
                .map(Card::getId).collect(Collectors.toList());
        if (basics.isEmpty()) {
            g.log("【享乐】" + source.getName() + " 没有基本牌可弃，此【"
                    + shaType.getCn() + "】对【" + target.getName() + "】无效");
            PlayEngine.nextShaTarget(g, source, shaCard,
                    rest == null ? new ArrayList<>() : new ArrayList<>(rest), shaType, shaBonus);
            return true;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.XIANGLE);
        pd.setSeat(source.getSeat());
        pd.setSourceSeat(source.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setSourceCard(shaCard);
        pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        pd.setNeed(1);
        pd.setOptions(basics);
        pd.setPrompt("【享乐】：你使用【" + shaType.getCn() + "】指定【" + target.getName()
                + "】为目标，需弃置一张基本牌，否则此【" + shaType.getCn() + "】对其无效");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void xiangle(Game g, int seat, Integer cardId) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.XIANGLE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【享乐】的弃牌询问");
        }
        Player source = g.playerAt(seat);
        Player target = g.playerAt(pd.getTargetSeat());
        Card shaCard = pd.getSourceCard();
        List<Integer> rest = new ArrayList<>(pd.getQueue() == null ? List.of() : pd.getQueue());
        CardType shaType = pd.getShaType() == null ? CardType.SHA : pd.getShaType();
        int shaBonus = pd.getShaBonus();
        g.setPending(null);
        if (source == null || target == null) {
            g.touch();
            return;
        }
        if (cardId == null) {
            g.log("【享乐】" + source.getName() + " 选择不弃置基本牌，此【" + shaType.getCn()
                    + "】对【" + target.getName() + "】无效");
            PlayEngine.nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
            g.touch();
            return;
        }
        Card discard = source.getHand().stream()
                .filter(c -> c.getId() == cardId && c.getShowType().isBasic())
                .findFirst().orElseThrow(() -> new IllegalArgumentException("请选择一张基本牌"));
        source.getHand().remove(discard);
        toDiscard(g, discard);
        g.log("【享乐】" + source.getName() + " 弃置基本牌【" + discard.getLabel()
                + "】，此【" + shaType.getCn() + "】对【" + target.getName() + "】正常生效");
        PlayEngine.askShaOrPojun(g, source, pd.getTargetSeat(), shaCard, rest, shaType, shaBonus,
                true, false);
        g.touch();
    }

    // ==================== 放权 ====================

    /** 出牌阶段开始：有【放权】且还有别的存活角色时询问是否跳过出牌阶段 */
    static boolean startFangquan(Game g, Player p) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.FANGQUAN)
                || p.isFangquanAsked()) {
            return false;
        }
        List<Integer> others = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getSeat() != p.getSeat())
                .map(Player::getSeat).collect(Collectors.toList());
        if (others.isEmpty()) return false;
        p.setFangquanAsked(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.FANGQUAN);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setSeatOptions(others);
        pd.setPrompt("【放权】：是否跳过出牌阶段？若跳过，本回合结束时可以弃置一张手牌，"
                + "令一名其他角色获得一个额外的回合");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void fangquan(Game g, int seat, boolean skip) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FANGQUAN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【放权】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        p.setFangquanSkipped(skip);
        if (skip) {
            g.log("【放权】" + p.getName() + " 跳过出牌阶段");
            GameEngine.enterDiscardPhase(g);
        } else {
            ZhangHeSkills.enterPlayPhase(g, p);
        }
        g.touch();
    }

    /** 结束阶段：放权跳过出牌阶段后，可弃一张手牌令一名其他角色获得额外回合 */
    static boolean maybeFangquanEnd(Game g, Player p) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.FANGQUAN)
                || !p.isFangquanSkipped()) {
            return false;
        }
        List<Integer> others = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getSeat() != p.getSeat())
                .map(Player::getSeat).collect(Collectors.toList());
        if (p.getHand().isEmpty() || others.isEmpty()) {
            p.setFangquanSkipped(false);
            g.log("【放权】" + p.getName() + " 没有手牌或没有其他角色，无法令其获得额外回合");
            return false;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.FANGQUAN_END);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setNeed(1);
        pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setSeatOptions(others);
        pd.setPrompt("【放权】：弃置一张手牌，选择一名其他角色，令其获得一个额外的回合；也可以放弃");
        g.setPending(pd);
        g.touch();
        return true;
    }

    static void fangquanEnd(Game g, int seat, Integer cardId, Integer targetSeat) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FANGQUAN_END || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【放权】的结算");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (cardId == null) {
            p.setFangquanSkipped(false);
            g.log("【放权】" + p.getName() + " 放弃令他人获得额外回合");
            GameEngine.nextTurn(g);
            g.touch();
            return;
        }
        if (targetSeat == null || !pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        Card card = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("手牌里没有这张牌"));
        p.getHand().remove(card);
        toDiscard(g, card);
        p.setFangquanSkipped(false);
        g.getExtraTurnSeats().add(targetSeat);
        g.log("【放权】" + p.getName() + " 弃置【" + card.getLabel() + "】，令【"
                + g.playerAt(targetSeat).getName() + "】获得一个额外的回合");
        GameEngine.nextTurn(g);
        g.touch();
    }

    // ==================== 若愚 ====================

    /** 主公技·觉醒技：准备阶段若刘禅是体力最低者（或之一），加体力上限、回血、获得激将 */
    static void maybeRuoyu(Game g, Player p) {
        if (p == null || !p.isAlive() || !p.hasSkill(Skill.RUOYU)
                || p.isRuoyuUsed() || p.getRole() != Role.LORD) {
            return;
        }
        int min = g.getPlayers().stream().filter(x -> x != null && x.isAlive())
                .mapToInt(Player::getHp).min().orElse(p.getHp());
        if (p.getHp() != min) return;
        p.setRuoyuUsed(true);
        p.setMaxHp(p.getMaxHp() + 1);
        p.setHp(Math.min(p.getMaxHp(), p.getHp() + 1));
        if (!p.getSkills().contains(Skill.JIJIANG)) p.getSkills().add(Skill.JIJIANG);
        p.setSkill(Skill.JIJIANG);
        g.log("【若愚】" + p.getName() + " 是当前体力最低的角色，加 1 点体力上限并回复 1 点体力，获得【激将】");
    }
}
