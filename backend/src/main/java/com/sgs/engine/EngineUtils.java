package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;

/**
 * GameEngine 的公共工具：摸牌 / 弃牌 / 找牌 / 响应可用牌 / 距离 / 座位与日志辅助。
 */
final class EngineUtils {

    private EngineUtils() {}


    static void requirePlaying(Game g) {
        if (g == null || !g.isPlaying()) throw new IllegalStateException("游戏未在进行中");
    }

    static void drawCards(Game g, Player p, int n) {
        for (int i = 0; i < n; i++) p.getHand().add(drawOne(g));
    }

    static Card drawOne(Game g) {
        if (g.getDeck().isEmpty()) {
            if (g.getDiscard().isEmpty()) {
                int id = 9900 + g.getCardSeq();
                g.setCardSeq(g.getCardSeq() + 1);
                return new Card(id, Suit.HEART, 2, CardType.SHAN);
            }
            g.setDeck(new ArrayList<>(g.getDiscard()));
            CardLibrary.shuffle(g.getDeck());
            g.setDeckShuffledThisTurn(true);
            g.getDiscard().clear();
            g.log("牌堆已空，弃牌堆洗回牌堆");
        }
        return g.getDeck().remove(0);
    }

    /** 从牌堆随机取一张指定点数的牌；没有则返回 null（牌堆空时先洗回弃牌堆） */
    static Card takeDeckCardOfPoint(Game g, int point) {
        if (g.getDeck().isEmpty() && !g.getDiscard().isEmpty()) {
            g.setDeck(new ArrayList<>(g.getDiscard()));
            CardLibrary.shuffle(g.getDeck());
            g.setDeckShuffledThisTurn(true);
            g.getDiscard().clear();
            g.log("牌堆已空，弃牌堆洗回牌堆");
        }
        List<Card> deck = g.getDeck();
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < deck.size(); i++) {
            if (deck.get(i).getPoint() == point) idx.add(i);
        }
        if (idx.isEmpty()) return null;
        return deck.remove((int) idx.get(RND.nextInt(idx.size())));
    }

    static void removeFromHand(Player p, Card c) {
        // 响应出牌可能是【木牛流马】下的粮：手牌里没有时从粮里取
        if (!p.getHand().removeIf(x -> x.getId() == c.getId())) {
            p.getLiang().removeIf(x -> x.getId() == c.getId());
        }
    }

    /** 失去装备区的牌：白银狮子回血、枭姬摸 2 张 */
    static void onLoseEquip(Game g, Player p, Card lost) {
        if (p == null || !p.isAlive()) return;
        // 白银狮子：失去装备区里的这张牌时回复 1 点体力（满血则不回复）
        if (lost != null && lost.getType() == CardType.BAIYINSHIZI && p.getHp() < p.getMaxHp()) {
            p.setHp(p.getHp() + 1);
            g.log("【白银狮子】" + p.getName() + " 失去装备，回复 1 点体力，体力 "
                    + p.getHp() + "/" + p.getMaxHp());
        }
        if (p.hasSkill(Skill.XIAOJI)) {
            drawCards(g, p, 2);
            g.log("【枭姬】" + p.getName() + " 失去装备，摸 2 张牌");
        }
    }

    /** 可用来响应某个牌型的手牌；龙胆可以把杀闪互换 */
    static List<Integer> respOptions(Player p, CardType need) {
        return respOptions(null, p, need);
    }

    static List<Integer> respOptions(Game g, Player p, CardType need) {
        // 被【雄乱】指定：本回合不能使用或打出手牌
        if (g != null && isHandLocked(g, p)) return List.of();
        boolean needSha = need != null && need.isSha();
        boolean needShan = need == CardType.SHAN;
        return p.getUsableCards().stream()
                .filter(c -> {
                    // 武神：红桃手牌视为【杀】，因此不能再当【桃】/【闪】/【无懈】等使用
                    if (p.hasSkill(Skill.WUSHEN) && c.getSuit() == Suit.HEART) {
                        return needSha;
                    }
                    // 需要「杀」时，普通杀 / 火杀 / 雷杀都行
                    if (needSha ? c.getType().isSha() : c.getType() == need) return true;
                    // 龙胆：闪当杀、杀当闪
                    if (p.hasSkill(Skill.LONGDAN)) {
                        if (needSha && c.getType() == CardType.SHAN) return true;
                        if (needShan && c.getType().isSha()) return true;
                    }
                    // 倾国：黑色牌当闪
                    if (p.hasSkill(Skill.QINGGUO) && needShan && !c.isRed()) return true;
                    // 看破：黑色牌当无懈可击
                    if (p.hasSkill(Skill.KANPO) && need == CardType.WUXIE && !c.isRed()) return true;
                    // 龙魂：红桃当桃、方块当火杀、梅花当闪（黑桃当无懈在无懈询问处单独处理）
                    if (p.hasSkill(Skill.LONGHUN)) {
                        if (need == CardType.TAO && c.getSuit() == Suit.HEART) return true;
                        if (needSha && c.getSuit() == Suit.DIAMOND) return true;
                        if (needShan && c.getSuit() == Suit.CLUB) return true;
                    }
                    return false;
                })
                .map(Card::getId).collect(Collectors.toList());
    }

    /** 记录响应出牌的日志，龙胆转化的牌单独说明 */
    static void logResponse(Game g, Player p, Card played, CardType need, String effect) {
        String how;
        if (played.getType() == need || (need.isSha() && played.getType().isSha())) {
            how = "【" + p.getName() + "】打出 【" + played.getType().getCn() + "】" + played.getLabel();
        } else {
            String skill = p.hasSkill(Skill.WUSHEN) && played.getSuit() == Suit.HEART
                    && need.isSha() ? "武神"
                    : p.hasSkill(Skill.LONGDAN) ? "龙胆"
                    : p.hasSkill(Skill.QINGGUO) ? "倾国"
                    : p.hasSkill(Skill.KANPO) && need == CardType.WUXIE ? "看破"
                    : p.hasSkill(Skill.LONGHUN) ? "龙魂" : "转化";
            how = "【" + p.getName() + "】【" + skill + "】将 " + played.getLabel()
                    + " 当【" + need.getCn() + "】打出";
        }
        g.log(how + (effect == null ? "" : "，" + effect));
    }
    /** 记录一次指向关系，前端据此画箭头 */
    static void markArrows(Game g, int fromSeat, List<Integer> toSeats, String cardCn) {
        if (toSeats == null || toSeats.isEmpty()) return;
        ArrowGroup a = new ArrowGroup();
        a.setId(g.getArrowSeq() + 1);
        a.setFromSeat(fromSeat);
        a.setToSeats(new ArrayList<>(toSeats));
        a.setCardCn(cardCn);
        g.setArrowSeq(a.getId());
        g.setArrows(a);
    }

    /** 日志用：把牌列成「杀（红桃2）、闪（黑桃7）」 */
    static String cardList(List<Card> cards) {
        return cards.stream()
                .map(c -> c.getDisplayName() + "（" + c.getLabel() + "）")
                .collect(Collectors.joining("、"));
    }

    static void toDiscard(Game g, Card c) {
        CardType shown = c.getShowType();
        boolean byUse = c.isUsedByPlay();
        boolean virtual = c.isVirtual();
        c.setAsType(null);   // 回到弃牌堆即恢复原本的牌
        c.setHujia(false);   // 「胡笳」标记只跟着初始手牌走，进了弃牌堆就不再是胡笳
        c.setNoHandLimit(false);
        c.setGuanguObtained(false);  // 观骨获得标记：进弃牌堆即清空，防止洗回牌堆后仍豁免出杀次数
        c.setUsedByPlay(false);
        if (virtual) return;
        g.getDiscard().add(c);
        // 神·姜维【天任】：基本牌 / 普通锦囊「不是因使用」进入弃牌堆时获得标记
        if (!byUse) tianrenOnDiscard(g, shown);
    }

    /** 【天任】：一张基本牌 / 普通锦囊因弃置、判定、拼点等进入弃牌堆时，神·姜维获得标记 */
    static void tianrenOnDiscard(Game g, CardType shown) {
        if (shown == null) return;
        CardType.Category cat = shown.getCategory();
        if (cat != CardType.Category.BASIC && cat != CardType.Category.TRICK) return;
        for (Player owner : g.getPlayers()) {
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.TIANREN)) continue;
            owner.setTianrenMarks(owner.getTianrenMarks() + 1);
            g.log("【天任】" + owner.getName() + " 获得 1 个「天任」标记（"
                    + owner.getTianrenMarks() + "）");
            while (owner.isAlive() && owner.getTianrenMarks() >= owner.getMaxHp()) {
                int need = owner.getMaxHp();
                owner.setTianrenMarks(owner.getTianrenMarks() - need);
                owner.setMaxHp(owner.getMaxHp() + 1);
                drawCards(g, owner, 2);
                g.log("【天任】" + owner.getName() + " 移去 " + need + " 个标记，增加 1 点体力上限（"
                        + owner.getMaxHp() + "）并摸 2 张牌");
            }
        }
    }

    static List<Integer> aliveSeatsFrom(Game g, int fromSeat) {
        List<Integer> list = new ArrayList<>();
        int n = g.getPlayers().size();
        for (int i = 0; i < n; i++) {
            int s = (fromSeat + i) % n;
            Player p = g.playerAt(s);
            if (p != null && p.isAlive()) list.add(s);
        }
        return list;
    }

    static List<Integer> otherAliveSeats(Game g, int excludeSeat) {
        List<Integer> list = new ArrayList<>();
        int n = g.getPlayers().size();
        for (int i = 1; i < n; i++) {
            int s = (excludeSeat + i) % n;
            Player p = g.playerAt(s);
            if (p != null && p.isAlive()) list.add(s);
        }
        return list;
    }

    /**
     * 座位距离：阵亡玩家不参与成圈，只在存活玩家之间按顺时针/逆时针取最小座位差，
     * 再按坐骑修正，最小 1。
     */
    static int distance(Game g, Player from, Player to) {
        if (from == null || to == null || from.getSeat() == to.getSeat()) return 1;

        List<Player> alive = new ArrayList<>();
        for (Player p : g.getPlayers()) {
            if (p != null && p.isAlive()) alive.add(p);
        }
        int m = alive.size();
        if (m <= 1) return 1;

        int fromIndex = -1;
        int toIndex = -1;
        for (int i = 0; i < m; i++) {
            if (alive.get(i).getSeat() == from.getSeat()) fromIndex = i;
            if (alive.get(i).getSeat() == to.getSeat()) toIndex = i;
        }
        if (fromIndex < 0 || toIndex < 0) return Integer.MAX_VALUE;

        // 张绣【雄乱】：本回合张绣对指定角色使用牌无距离限制
        if (isXiongluanTarget(g, from, to)) return 1;

        int diff = Math.abs(fromIndex - toIndex);
        int raw = Math.min(diff, m - diff);
        int d = raw + (to.getPlusHorse() == null ? 0 : 1) - (from.getMinusHorse() == null ? 0 : 1);
        // 乐·蔡文姬【霜笳】：其他角色计算与她的距离 +1/张「胡笳」（最多 +5）
        if (to.hasSkill(Skill.SHANGJIA)) {
            d += Math.min(5, to.getHujiaCount());
        }
        // 界·魏延【奇谋】：本回合计算与其他角色的距离 -X
        if (qimouX(g, from) > 0) d -= qimouX(g, from);
        // 庞德【马术】：锁定技，与其他角色的距离 -1
        if (from.hasSkill(Skill.MASHU)) d -= 1;
        // 邓艾【屯田】：锁定技，与其他角色的距离 -X（X 为【田】的数量）
        if (from.hasSkill(Skill.TUNTIAN)) d -= from.getTianCards().size();
        return Math.max(1, d);
    }

    /** 张绣【雄乱】是否仍在生效：只在发动者自己的本回合内，且目标正是当时指定的角色 */
    static boolean isXiongluanTarget(Game g, Player from, Player to) {
        if (from == null || to == null) return false;
        Player owner = from;
        if (!owner.hasSkill(Skill.XIONGLUAN)) return false;
        if (owner.getXiongluanTargetRound() != g.getRound()) return false;
        if (g.getCurrent() != owner.getSeat()) return false;
        return to.getSeat() == owner.getXiongluanTargetSeat();
    }

    /** 被【雄乱】指定后，目标在自己回合结束前不能使用或打出手牌 */
    static boolean isHandLocked(Game g, Player p) {
        if (p == null || p.getHandLockedBySeat() < 0) return false;
        if (p.getHandLockedRound() != g.getRound()) return false;
        Player owner = g.playerAt(p.getHandLockedBySeat());
        return owner != null && owner.isAlive() && g.getCurrent() == owner.getSeat();
    }

    /** 界·魏延【奇谋】当前生效的 X（只在发动者自己的本回合内） */
    static int qimouX(Game g, Player p) {
        if (p == null || p.getQimouX() <= 0) return 0;
        if (p.getQimouRound() != g.getRound()) return 0;
        if (g.getCurrent() != p.getSeat()) return 0;
        return p.getQimouX();
    }

    static boolean inAttackRange(Game g, Player from, Player to) {
        return distance(g, from, to) <= from.getWeaponRange();
    }

    /** 妖·周泰【不悔】：锁定技，不能成为【杀】的目标 */
    static boolean cannotBeShaTarget(Player p) {
        return p != null && p.hasSkill(Skill.BUXI);
    }
}
