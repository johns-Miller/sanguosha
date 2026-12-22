package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 严颜【拒战】。
 *
 * <p>转换技：阳 / 阴两面共用同一个 player.juzhanYang 状态；只有真正发动当前面时才转换。
 * 两个方向都用「当前回合键」记录“本回合不能再使用牌指定某角色”的限制。</p>
 */
final class YanYanSkills {

    private YanYanSkills() {}

    /** 当前回合键：轮次 + 当前行动座位 */
    static int turnKey(Game g) {
        return g == null ? -1 : g.getRound() * 1000 + g.getCurrent();
    }

    /** 把「本回合不能再指定 target」记在 source 身上 */
    static void markBlocked(Game g, Player source, Player target) {
        if (source == null || target == null) return;
        int key = turnKey(g);
        if (source.getJuzhanBlockTurn() != key) {
            source.getJuzhanBlockedTargets().clear();
            source.setJuzhanBlockTurn(key);
        }
        source.getJuzhanBlockedTargets().add(target.getSeat());
    }

    /** source 本回合是否还能使用牌指定 target */
    static boolean canUseCardOn(Game g, Player source, Player target) {
        if (source == null || target == null || source == target) return true;
        if (!source.getJuzhanBlockedTargets().contains(target.getSeat())) return true;
        return source.getJuzhanBlockTurn() != turnKey(g);
    }

    /** 从群体目标 / 队列里剔除被【拒战】封锁的目标 */
    static List<Integer> filterBlocked(Game g, Player source, List<Integer> seats) {
        if (seats == null || seats.isEmpty()) return seats;
        return seats.stream()
                .filter(s -> canUseCardOn(g, source, g.playerAt(s)))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /** 阳：成为其他角色【杀】的目标后 */
    static boolean maybeYang(Game g, Player source, Player target, Card shaCard,
                             List<Integer> rest, CardType shaType, int shaBonus) {
        if (g == null || source == null || target == null || shaCard == null) return false;
        if (!source.isAlive() || !target.isAlive() || source.getSeat() == target.getSeat()) return false;
        if (!target.hasSkill(Skill.JUZHAN) || !target.isJuzhanYang()) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.JUZHAN_YANG);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(source.getSeat());
        pd.setSourceCard(shaCard);
        pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        pd.setPrompt("【拒战·阳】你成为【" + source.getName() + "】使用【"
                + shaType.getCn() + "】的目标。是否发动：与其各摸一张牌，然后其本回合不能再对你使用牌？");
        g.setPending(pd);
        g.touch();
        return true;
    }

    /** 回答【拒战·阳】 */
    static void answerYang(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JUZHAN_YANG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【拒战·阳】询问");
        }
        Player target = g.playerAt(seat);
        Player source = g.playerAt(pd.getSourceSeat());
        Card shaCard = pd.getSourceCard();
        List<Integer> rest = pd.getQueue() == null ? new ArrayList<>() : new ArrayList<>(pd.getQueue());
        CardType shaType = pd.getShaType();
        int shaBonus = pd.getShaBonus();
        g.setPending(null);
        if (active && target != null && target.isAlive() && source != null && source.isAlive()) {
            EngineUtils.drawCards(g, source, 1);
            EngineUtils.drawCards(g, target, 1);
            markBlocked(g, source, target);
            target.setJuzhanYang(false);
            g.log("【拒战·阳】" + target.getName() + " 与【" + source.getName()
                    + "】各摸一张牌；" + source.getName() + " 本回合不能再对【"
                    + target.getName() + "】使用牌");
        } else {
            g.log("【拒战·阳】" + (target == null ? "?" : target.getName()) + " 放弃发动");
        }
        g.touch();
        if (source != null && source.isAlive() && target != null && target.isAlive()) {
            PlayEngine.askShaOrPojun(g, source, target.getSeat(), shaCard, rest, shaType,
                    shaBonus, true, true, false);
        } else {
            PlayEngine.nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
        }
    }

    /** 阴：使用【杀】指定一名角色为目标后 */
    static boolean maybeYin(Game g, Player source, int targetSeat, List<Integer> rest,
                            Card shaCard, CardType shaType, int shaBonus) {
        if (g == null || source == null || shaCard == null) return false;
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive() || target.getSeat() == source.getSeat()) return false;
        if (!source.hasSkill(Skill.JUZHAN) || source.isJuzhanYang()) return false;
        if (target.getHand().isEmpty() && target.getAllEquips().isEmpty()
                && target.getJudges().isEmpty()) {
            return false;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.JUZHAN_YIN);
        pd.setSeat(source.getSeat());
        pd.setSourceSeat(target.getSeat());
        pd.setSourceCard(shaCard);
        pd.setTargetSeat(target.getSeat());
        pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        pd.setPrompt("【拒战·阴】你对【" + target.getName() + "】使用【" + shaType.getCn()
                + "】。是否发动：获得其一张牌，然后你本回合不能再对其使用牌？");
        g.setPending(pd);
        g.touch();
        return true;
    }

    /** 回答【拒战·阴】；发动后进入选牌 */
    static void answerYin(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JUZHAN_YIN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【拒战·阴】询问");
        }
        Player source = g.playerAt(seat);
        Player target = g.playerAt(pd.getSourceSeat());
        g.setPending(null);
        if (active && source != null && source.isAlive() && target != null && target.isAlive()) {
            source.setJuzhanYang(true);
            markBlocked(g, source, target);
            g.log("【拒战·阴】" + source.getName() + " 发动拒战，本回合不能再对【"
                    + target.getName() + "】使用牌");
            startYinPick(g, source, target, pd);
            return;
        }
        g.log("【拒战·阴】" + (source == null ? "?" : source.getName()) + " 放弃发动");
        g.touch();
        resumeAfterYin(g, source, target, pd);
    }

    /** 阴：选择获得目标的一张牌 */
    private static void startYinPick(Game g, Player source, Player target, Pending old) {
        List<Integer> visible = new ArrayList<>();
        target.getAllEquips().forEach(c -> visible.add(c.getId()));
        target.getJudges().forEach(c -> visible.add(c.getId()));
        Pending pd = new Pending();
        pd.setType(Pending.Type.PICK_CARD);
        pd.setSeat(source.getSeat());
        pd.setSourceSeat(target.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setSourceCard(old.getSourceCard());
        pd.setQueue(old.getQueue() == null ? new ArrayList<>() : new ArrayList<>(old.getQueue()));
        pd.setShaType(old.getShaType());
        pd.setShaBonus(old.getShaBonus());
        pd.setNeed(1);
        pd.setOptions(visible);
        pd.setPrompt("【拒战】请选择要获得【" + target.getName() + "】的哪张牌（手牌随机）");
        g.setPending(pd);
        g.touch();
    }

    /** 选牌完成后继续原来的【杀】结算 */
    static void finishYinPick(Game g, Player source, Pending pd) {
        Player target = pd == null ? null : g.playerAt(pd.getSourceSeat());
        if (source == null || target == null || !source.isAlive() || !target.isAlive()) {
            g.setPending(null);
            g.touch();
            return;
        }
        Card shaCard = pd.getSourceCard();
        List<Integer> rest = pd.getQueue() == null ? new ArrayList<>() : new ArrayList<>(pd.getQueue());
        CardType shaType = pd.getShaType();
        int shaBonus = pd.getShaBonus();
        g.setPending(null);
        g.log("【拒战·阴】" + source.getName() + " 获得【" + target.getName() + "】一张牌");
        PlayEngine.askShaOrPojun(g, source, target.getSeat(), shaCard, rest, shaType,
                shaBonus, true, true, true);
    }

    private static void resumeAfterYin(Game g, Player source, Player target, Pending pd) {
        if (source == null || target == null || !source.isAlive() || !target.isAlive()) {
            g.touch();
            return;
        }
        Card shaCard = pd.getSourceCard();
        List<Integer> rest = pd.getQueue() == null ? new ArrayList<>() : new ArrayList<>(pd.getQueue());
        PlayEngine.askShaOrPojun(g, source, target.getSeat(), shaCard, rest, pd.getShaType(),
                pd.getShaBonus(), true, true, true);
    }
}
