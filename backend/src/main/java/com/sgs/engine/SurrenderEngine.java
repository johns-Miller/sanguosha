package com.sgs.engine;

import com.sgs.model.Game;
import com.sgs.model.GameStatus;
import com.sgs.model.NullifyState;
import com.sgs.model.Pending;
import com.sgs.model.Player;
import com.sgs.model.Role;
import com.sgs.model.ShaQueue;
import com.sgs.model.SurrenderVote;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.sgs.engine.CombatEngine.checkWin;
import static com.sgs.engine.CombatEngine.discardAll;
import static com.sgs.engine.GameEngine.clearDivineEffectsOf;
import static com.sgs.engine.GameEngine.nextTurn;

/**
 * 投降：阵营内发起投票，<b>队友全部同意才算投降成功</b>。
 *
 * <p>规则口径：
 * <ul>
 *   <li>阵营：龙虎斗按【龙】/【虎】；身份局主公与忠臣同属【主忠方】，反贼为【反贼方】，
 *       内奸只有自己一队（无队友，发起即通过）。</li>
 *   <li>发起人自动记为同意，其余存活队友各有一票；全票同意 → 该阵营全员阵亡，
 *       不计击杀、不触发奖惩与死亡技，之后继续按 checkWin 判定胜负。</li>
 *   <li>任何一名队友反对 → 本次投降失败，该阵营冷却 {@link #COOLDOWN_ROUNDS} 轮。</li>
 *   <li>投票期间队友阵亡 / 退出会自动退出表决；发起人阵亡则投票作废。</li>
 *   <li>阵亡在「安全点」（没有任何待响应与排队结算）才执行，避免打断正在进行的一次结算。</li>
 * </ul>
 */
final class SurrenderEngine {

    private SurrenderEngine() {}

    /** 投降被否决后的冷却轮数 */
    static final int COOLDOWN_ROUNDS = 2;

    /** 阵营标识：同一 key 互为队友，共同表决、共同投降 */
    static String factionKey(Game g, Player p) {
        if (p == null || p.getRole() == null) return "SOLO";
        if (g.isDragonTiger()) {
            return p.getRole() == Role.DRAGON ? "DRAGON" : "TIGER";
        }
        if (g.isDouDizhu()) {
            // 斗地主：两名农民互为队友，可一起投降；地主独自一方
            return p.getRole() == Role.LANDLORD ? "LANDLORD" : "FARMER";
        }
        boolean hasLord = g.getPlayers().stream().anyMatch(x -> x.getRole() == Role.LORD);
        return switch (p.getRole()) {
            case LORD, LOYAL -> hasLord ? "LOYAL_SIDE" : "LOYAL";
            case REBEL -> "REBEL";
            case SPY -> "SPY";
            default -> "SOLO";
        };
    }

    /** 阵营中文名：日志与界面展示 */
    static String factionCn(Game g, String key) {
        return switch (key) {
            case "DRAGON" -> "龙队";
            case "TIGER" -> "虎队";
            case "LANDLORD" -> "地主";
            case "FARMER" -> "农民";
            case "LOYAL_SIDE" -> "主忠方";
            case "LOYAL" -> "忠臣方";
            case "REBEL" -> "反贼方";
            case "SPY" -> "内奸";
            default -> "本方";
        };
    }

    /** 某阵营当前仍在场的成员（存活且未退出） */
    static List<Player> sideOf(Game g, String key) {
        List<Player> out = new ArrayList<>();
        for (Player p : g.getPlayers()) {
            if (p.isAlive() && !p.isQuit() && key.equals(factionKey(g, p))) out.add(p);
        }
        return out;
    }

    /** 该阵营是否处于投降冷却期 */
    static boolean inCooldown(Game g, String key) {
        Integer until = g.getSurrenderCooldown().get(key);
        return until != null && g.getRound() < until;
    }

    /** 冷却剩余轮数，0 表示没有冷却 */
    static int cooldownLeft(Game g, String key) {
        Integer until = g.getSurrenderCooldown().get(key);
        return until == null ? 0 : Math.max(0, until - g.getRound());
    }

    /** 该玩家现在能否发起投降 */
    static boolean canPropose(Game g, Player p) {
        if (g == null || p == null || g.getStatus() != GameStatus.PLAYING) return false;
        if (!p.isAlive() || p.isQuit()) return false;
        if (g.getSurrender() != null) return false;
        if (!g.getSurrenderDeathSeats().isEmpty()) return false;
        return !inCooldown(g, factionKey(g, p));
    }

    /** 发起投降投票；没有存活队友时直接通过 */
    static void propose(Game g, String playerId) {
        Player p = byId(g, playerId);
        if (g.getStatus() != GameStatus.PLAYING) {
            throw new IllegalArgumentException("对局进行中才能发起投降");
        }
        if (p.isQuit()) throw new IllegalArgumentException("你已经退出对局，不能发起投降");
        if (!p.isAlive()) throw new IllegalArgumentException("你已经阵亡，不能发起投降");
        if (g.getSurrender() != null) throw new IllegalArgumentException("已经有投降投票正在进行中");
        if (!g.getSurrenderDeathSeats().isEmpty()) {
            throw new IllegalArgumentException("上一次投降正在结算，请稍候");
        }
        String key = factionKey(g, p);
        if (inCooldown(g, key)) {
            throw new IllegalArgumentException("上次投降被否决，还需 " + cooldownLeft(g, key)
                    + " 轮才能再次发起投降");
        }

        SurrenderVote v = new SurrenderVote();
        long seq = g.getSurrenderSeq() + 1;
        g.setSurrenderSeq(seq);
        v.setId(seq);
        v.setFaction(key);
        v.setProposerSeat(p.getSeat());
        v.setProposerName(p.getName());
        v.setStartRound(g.getRound());
        v.getAgreeSeats().add(p.getSeat());
        for (Player mate : sideOf(g, key)) {
            if (mate.getSeat() != p.getSeat()) v.getWaitSeats().add(mate.getSeat());
        }
        g.setSurrender(v);
        g.log("🏳️ 【" + p.getName() + "】发起投降（" + factionCn(g, key) + "），"
                + (v.getWaitSeats().isEmpty() ? "没有其余队友，直接生效"
                        : "等待 " + v.getWaitSeats().size() + " 名队友表决"));
        evaluate(g);
        g.touch();
    }

    /** 队友表决：agree=true 同意投降，false 反对 */
    static void vote(Game g, String playerId, boolean agree) {
        SurrenderVote v = g.getSurrender();
        if (v == null) throw new IllegalArgumentException("当前没有进行中的投降投票");
        Player p = byId(g, playerId);
        if (!v.getWaitSeats().contains(p.getSeat())) {
            throw new IllegalArgumentException("你没有需要表决的投降投票");
        }
        v.getWaitSeats().remove(Integer.valueOf(p.getSeat()));
        if (agree) v.getAgreeSeats().add(p.getSeat());
        else v.getRefuseSeats().add(p.getSeat());
        int total = v.getAgreeSeats().size() + v.getRefuseSeats().size() + v.getWaitSeats().size();
        g.log("🗳️ 【" + p.getName() + "】" + (agree ? "同意" : "反对") + "投降（"
                + v.getAgreeSeats().size() + "/" + total + " 同意）");
        evaluate(g);
        g.touch();
    }

    /** 发起人撤回投票（不进冷却） */
    static void withdraw(Game g, String playerId) {
        SurrenderVote v = g.getSurrender();
        if (v == null) throw new IllegalArgumentException("当前没有进行中的投降投票");
        Player p = byId(g, playerId);
        if (p.getSeat() != v.getProposerSeat()) {
            throw new IllegalArgumentException("只有发起投降的人可以撤回");
        }
        g.setSurrender(null);
        g.log("🏳️ 【" + p.getName() + "】撤回了投降投票");
        g.touch();
    }

    /** 结算投票：有人反对即失败，全部同意即通过，否则继续等待 */
    static void evaluate(Game g) {
        SurrenderVote v = g.getSurrender();
        if (v == null) return;
        if (g.getStatus() != GameStatus.PLAYING) {
            g.setSurrender(null);
            return;
        }
        Player proposer = g.playerAt(v.getProposerSeat());
        if (proposer == null || !proposer.isAlive() || proposer.isQuit()) {
            g.setSurrender(null);
            g.log("🏳️ 发起投降的玩家已不在场，本次投票作废");
            return;
        }
        // 阵营减员：阵亡 / 退出的队友不再计票
        List<Integer> onSide = sideOf(g, v.getFaction()).stream().map(Player::getSeat).toList();
        for (Integer s : new ArrayList<>(v.getWaitSeats())) {
            if (onSide.contains(s)) continue;
            v.getWaitSeats().remove(s);
            Player gone = g.playerAt(s);
            g.log("🏳️ 【" + (gone == null ? "?" : gone.getName()) + "】已不在场，退出本次表决");
        }

        if (!v.getRefuseSeats().isEmpty()) {
            String key = v.getFaction();
            Player who = g.playerAt(v.getRefuseSeats().get(0));
            g.setSurrender(null);
            g.getSurrenderCooldown().put(key, g.getRound() + COOLDOWN_ROUNDS);
            g.log("🚫 投降被【" + (who == null ? "?" : who.getName()) + "】否决（"
                    + v.getAgreeSeats().size() + " 同意 / " + v.getRefuseSeats().size()
                    + " 反对），" + factionCn(g, key) + "需再等 " + COOLDOWN_ROUNDS + " 轮");
            return;
        }
        if (!v.getWaitSeats().isEmpty()) return;

        List<Integer> seats = new ArrayList<>();
        for (Player mate : sideOf(g, v.getFaction())) seats.add(mate.getSeat());
        if (!seats.contains(v.getProposerSeat())) seats.add(v.getProposerSeat());
        int agreed = v.getAgreeSeats().size();
        int total = seats.size();
        String key = v.getFaction();
        g.setSurrender(null);
        g.getSurrenderDeathSeats().clear();
        g.getSurrenderDeathSeats().addAll(seats);
        g.log("🏳️ " + factionCn(g, key) + " 全票同意投降（" + agreed + "/" + total + "），全员阵亡");
        settle(g);
    }

    /** 安全点结算：把已通过的投降阵营成员全部判死 */
    static void settle(Game g) {
        if (g == null || g.getSurrenderDeathSeats().isEmpty()) return;
        if (g.getStatus() != GameStatus.PLAYING) {
            g.getSurrenderDeathSeats().clear();
            return;
        }

        List<Integer> seats = new ArrayList<>(g.getSurrenderDeathSeats());
        // 先摘掉名单，避免结算过程中重入再把同一批人杀一次
        g.getSurrenderDeathSeats().clear();
        if (!isSafePoint(g) && !releaseBlockedByDoomed(g, seats)) {
            // 还有存活者欠着行动：把名单放回，等下一个安全点
            g.getSurrenderDeathSeats().addAll(seats);
            return;
        }
        // 当前行动者最后阵亡，避免一次结算里反复切回合
        int cur = g.getCurrent();
        seats.sort((a, b) -> Integer.compare(a == cur ? 1 : 0, b == cur ? 1 : 0));

        for (Integer s : seats) {
            Player p = g.playerAt(s);
            if (p == null || !p.isAlive()) continue;
            p.setAlive(false);
            p.setHp(0);
            String roleCn = p.getRole() == null ? "?" : p.getRole().getCn();
            g.log("💀 【" + p.getName() + "】（" + roleCn + "）投降阵亡");
            discardAll(g, p);
            clearDivineEffectsOf(g, p.getSeat());
            if (g.getCurrent() == p.getSeat()) nextTurnAfterSurrender(g, p);
            if (g.getStatus() != GameStatus.PLAYING) break;
        }
        if (g.getStatus() == GameStatus.PLAYING) checkWin(g);
        g.touch();
    }

    /** 投降导致当前行动者阵亡时推进回合（本批其余人先落魂，回合只切一次） */
    private static void nextTurnAfterSurrender(Game g, Player dead) {
        if (g.getStatus() != GameStatus.PLAYING) return;
        if (checkWin(g)) return;
        nextTurn(g);
    }

    /**
     * 卡住结算的询问如果都只是「投降者自己欠下的」，就替他们放弃这些询问
     * （与「中途退出」同一口径：退出者不再响应任何询问），让阵亡立刻执行。
     * 只要有存活者在同一次结算里还欠着行动，就返回 false，等下一个安全点。
     */
    private static boolean releaseBlockedByDoomed(Game g, List<Integer> doomed) {
        Pending pd = g.getPending();
        Pending rp = g.getResumePending();
        NullifyState ns = g.getNullify();
        ShaQueue sq = g.getShaQueue();
        if (pd != null && (!doomed.contains(pd.getSeat()) || !allDoomed(pd.getQueue(), doomed))) return false;
        if (rp != null && (!doomed.contains(rp.getSeat()) || !allDoomed(rp.getQueue(), doomed))) return false;
        if (ns != null && !allDoomed(ns.getQueue(), doomed)) return false;
        if (sq != null && !allDoomed(sq.getRest(), doomed)) return false;
        if (g.isEndPhaseWaiting() && !doomed.contains(g.getCurrent())) return false;

        boolean mulliganAsk = pd != null && pd.getType() == Pending.Type.MULLIGAN;
        g.setPending(null);
        g.setResumePending(null);
        g.setNullify(null);
        g.setShaQueue(null);
        g.setEndPhaseWaiting(false);
        // 各类排队名单里只摘掉投降者，存活者后续的询问照常
        g.getDyingQueue().removeIf(doomed::contains);
        g.getWuguQueue().removeIf(doomed::contains);
        g.getMulliganQueue().removeIf(doomed::contains);
        g.getXiongmQueue().removeIf(doomed::contains);
        g.getDuanmaiQueue().removeIf(doomed::contains);
        g.getYaowuQueue().removeIf(c -> doomed.contains(c.getSourceSeat()) || doomed.contains(c.getTargetSeat()));
        g.getFenjiQueue().removeIf(c -> doomed.contains(c.getOwnerSeat()));
        g.getFenjiDrawQueue().removeIf(c -> doomed.contains(c.getOwnerSeat()));
        g.getQiangxiQueue().removeIf(c -> doomed.contains(c.getOwnerSeat()));
        g.getCongjianQueue().removeIf(c -> doomed.contains(c.getOwnerSeat()));
        g.getKuangguQueue().removeIf(c -> doomed.contains(c.getOwnerSeat()));
        if (mulliganAsk) {
            // 开局换牌：跳过投降者的询问，让流程继续走到首个回合
            GameSetup.askMulligan(g);
        }
        return true;
    }

    /** 需要行动的座位是否都在投降名单里 */
    private static boolean allDoomed(List<Integer> seats, List<Integer> doomed) {
        return seats == null || seats.isEmpty() || doomed.containsAll(seats);
    }

    /** 没有任何待响应 / 排队结算时才算安全点 */
    static boolean isSafePoint(Game g) {
        return g.getPending() == null
                && g.getResumePending() == null
                && g.getNullify() == null
                && g.getShaQueue() == null
                && g.getDyingQueue().isEmpty()
                && g.getWuguQueue().isEmpty()
                && g.getCongjianQueue().isEmpty()
                && g.getKuangguQueue().isEmpty()
                && g.getFenjiQueue().isEmpty()
                && g.getFenjiDrawQueue().isEmpty()
                && g.getYaowuQueue().isEmpty()
                && g.getDuanmaiQueue().isEmpty()
                && g.getQiangxiQueue().isEmpty()
                && g.getXiongmQueue().isEmpty()
                && g.getMulliganQueue().isEmpty()
                && !g.isEndPhaseWaiting();
    }

    private static Player byId(Game g, String playerId) {
        return g.getPlayers().stream()
                .filter(x -> Objects.equals(x.getPlayerId(), playerId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
    }
}
