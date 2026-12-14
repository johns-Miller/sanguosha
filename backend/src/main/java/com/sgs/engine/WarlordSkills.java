package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 孙坚【英魂】、孟获【祸首】【再起】、庞德【马术】【鞬出】、贾诩【完杀】【乱武】【帷幕】。
 *
 * <p>【乱武】是限定技，结算过程要逐个询问其他角色；每一刀【杀】的结算都是异步的
 * （目标可能出【闪】、可能进濒死），所以队列放在 {@link Game#getLuanwuQueue()}，
 * 由 {@link SkillEngine#juejingSettle} 在没有待响应时续跑，和【放逐】【颂威】同一套机制。</p>
 */
final class WarlordSkills {

    private WarlordSkills() {
    }

    // ==================== 孙坚【英魂】 ====================

    /**
     * 准备阶段开始时：若已受伤，询问【英魂】。
     * @return true 表示已经弹出询问（准备阶段要等它结算完再继续）
     */
    static boolean startYinghun(Game g, Player p) {
        if (g == null || !g.isPlaying() || p == null || !p.isAlive()) return false;
        if (!p.hasSkill(Skill.YINGHUN)) return false;
        int lost = lostHp(p);
        if (lost <= 0) return false;
        List<Integer> seats = g.getPlayers().stream()
                .filter(x -> x != null && x.isAlive() && x.getSeat() != p.getSeat())
                .map(Player::getSeat).collect(Collectors.toList());
        if (seats.isEmpty()) return false;

        Pending pd = new Pending();
        pd.setType(Pending.Type.YINGHUN);
        pd.setSeat(p.getSeat());
        pd.setNeed(lost);
        pd.setSeatOptions(seats);
        pd.setPrompt("【英魂】：选择一项——1.令一名其他角色摸 " + lost + " 张牌，然后弃置一张牌；"
                + "2.令一名其他角色摸一张牌，然后弃置 " + lost + " 张牌");
        g.setPending(pd);
        g.log("【英魂】询问【" + p.getName() + "】（已损失 " + lost + " 点体力）");
        g.touch();
        return true;
    }

    /**
     * 英魂结算：active=false 表示放弃；mode=1 令其摸 X 弃 1，mode=2 令其摸 1 弃 X。
     * 弃置由该角色自己完成，这里随机抽取（与【雌雄双股剑】【反馈】的处理一致）。
     */
    static void yinghun(Game g, int seat, boolean active, Integer mode, Integer targetSeat) {
        EngineUtils.requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.YINGHUN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【英魂】的询问");
        }
        Player owner = g.playerAt(seat);
        if (owner == null || !owner.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);

        if (!active) {
            g.log("【英魂】" + owner.getName() + " 放弃发动");
            GameEngine.afterPreparePhase(g, owner);
            g.touch();
            return;
        }
        if (targetSeat == null || !pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【英魂】请选择一名其他角色");
        }
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        int modeV = mode == null ? 1 : mode;
        if (modeV != 1 && modeV != 2) throw new IllegalArgumentException("【英魂】只能选择选项 1 或 2");

        int lost = lostHp(owner);
        if (lost <= 0) {
            g.log("【英魂】" + owner.getName() + " 体力已满，效果结束");
            GameEngine.afterPreparePhase(g, owner);
            g.touch();
            return;
        }

        if (modeV == 1) {
            EngineUtils.drawCards(g, t, lost);
            g.log("【英魂】" + owner.getName() + " 令【" + t.getName() + "】摸 " + lost
                    + " 张牌，然后弃置一张牌");
            discardRandom(g, t, 1);
        } else {
            EngineUtils.drawCards(g, t, 1);
            g.log("【英魂】" + owner.getName() + " 令【" + t.getName()
                    + "】摸 1 张牌，然后弃置 " + lost + " 张牌");
            discardRandom(g, t, lost);
        }
        PlayEngine.skillActivated(g, owner, Skill.YINGHUN);
        GameEngine.afterPreparePhase(g, owner);
        g.touch();
    }

    private static int lostHp(Player p) {
        return Math.max(0, p.getMaxHp() - p.getHp());
    }

    /** 随机弃置若干张牌：先手牌，手牌不够再动装备区（装备走 onLoseEquip 联动） */
    private static void discardRandom(Game g, Player t, int n) {
        List<Card> dropped = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Card c = PlayEngine.takeHandRandom(t);
            if (c == null) {
                List<Card> equips = new ArrayList<>(t.getAllEquips());
                if (equips.isEmpty()) break;
                c = equips.get(GameEngine.RND.nextInt(equips.size()));
                PlayEngine.takeVisibleCard(g, t, c.getId());
            }
            if (c == null) break;
            c.setAsType(null);
            EngineUtils.toDiscard(g, c);
            dropped.add(c);
        }
        if (dropped.isEmpty()) {
            g.log("【英魂】" + t.getName() + " 没有可弃置的牌");
        } else {
            g.log("【英魂】" + t.getName() + " 随机弃置 " + dropped.size() + " 张牌："
                    + EngineUtils.cardList(dropped));
        }
    }

    // ==================== 孟获【祸首】 ====================

    /** 祸首（锁定技）：其他角色使用的【南蛮入侵】造成伤害时，孟获成为伤害来源 */
    static Player huoshouSource(Game g, int userSeat) {
        if (g == null) return null;
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive() || !x.hasSkill(Skill.HUOSHOU)) continue;
            if (x.getSeat() == userSeat) continue;   // 自己用的【南蛮入侵】不转移来源
            return x;
        }
        return null;
    }

    // ==================== 孟获【再起】 ====================

    /**
     * 摸牌阶段开始时：若已受伤，询问是否放弃摸牌发动【再起】。
     * @return true 表示已经弹出询问
     */
    static boolean startZaiqi(Game g, Player p) {
        if (g == null || !g.isPlaying() || p == null || !p.isAlive()) return false;
        if (!p.hasSkill(Skill.ZAIQI)) return false;
        if (lostHp(p) <= 0) return false;
        if (g.getDeck().isEmpty() && g.getDiscard().isEmpty()) return false;

        Pending pd = new Pending();
        pd.setType(Pending.Type.ZAIQI);
        pd.setSeat(p.getSeat());
        pd.setNeed(lostHp(p));
        pd.setPrompt("【再起】：是否放弃摸牌，亮出 " + lostHp(p) + " 张牌？"
                + "每张红桃牌回复 1 点体力（红桃牌置入弃牌堆，其余收进手牌）");
        g.setPending(pd);
        g.log("【再起】询问【" + p.getName() + "】是否放弃摸牌（已损失 "
                + lostHp(p) + " 点体力）");
        g.touch();
        return true;
    }

    static void zaiqi(Game g, int seat, boolean active) {
        EngineUtils.requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.ZAIQI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【再起】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);

        if (!active) {
            g.log("【再起】" + p.getName() + " 放弃发动");
            JudgeEngine.normalDraw(g, p);
            g.touch();
            return;
        }
        int lost = lostHp(p);
        if (lost <= 0) {
            g.log("【再起】" + p.getName() + " 体力已满，改为正常摸牌");
            JudgeEngine.normalDraw(g, p);
            g.touch();
            return;
        }

        List<Card> revealed = new ArrayList<>();
        for (int i = 0; i < lost; i++) revealed.add(EngineUtils.drawOne(g));
        List<Card> hearts = revealed.stream()
                .filter(c -> DrawPhaseEngine.suitOf(p, c) == Suit.HEART)
                .collect(Collectors.toList());
        List<Card> rest = revealed.stream().filter(c -> !hearts.contains(c))
                .collect(Collectors.toList());

        g.log("【再起】" + p.getName() + " 放弃摸牌，亮出 " + revealed.size() + " 张牌："
                + EngineUtils.cardList(revealed));
        int heal = 0;
        if (!hearts.isEmpty()) {
            int before = p.getHp();
            p.setHp(Math.min(p.getMaxHp(), p.getHp() + hearts.size()));
            heal = p.getHp() - before;
            for (Card c : hearts) EngineUtils.toDiscard(g, c);
            g.log("【再起】其中红桃牌 " + hearts.size() + " 张，回复 " + heal
                    + " 点体力：" + p.getHp() + "/" + p.getMaxHp());
        }
        if (!rest.isEmpty()) {
            p.getHand().addAll(rest);
            g.log("【再起】" + p.getName() + " 获得其余的 " + rest.size() + " 张牌");
        }
        PlayEngine.skillActivated(g, p, Skill.ZAIQI);
        JudgeEngine.finishDrawPhase(g, p, revealed.size());
        g.touch();
    }

    // ==================== 庞德【鞬出】 ====================

    /**
     * 【杀】指定目标后：询问庞德是否弃置该目标一张牌。
     * @return true 表示已经弹出询问
     */
    static boolean maybeJiandu(Game g, Player source, Player target, Card shaCard,
                               List<Integer> rest, CardType shaType, int shaBonus) {
        if (source == null || !source.isAlive() || !source.hasSkill(Skill.JIANDU)) return false;
        if (shaCard == null) return false;
        if (target == null || !target.isAlive()) return false;
        if (target.getHand().isEmpty() && target.getAllEquips().isEmpty()) return false;

        List<Integer> cards = new ArrayList<>();
        target.getAllEquips().forEach(c -> cards.add(c.getId()));

        Pending pd = new Pending();
        pd.setType(Pending.Type.JIANDU);
        pd.setSeat(source.getSeat());
        pd.setSourceSeat(source.getSeat());
        pd.setTargetSeat(target.getSeat());
        pd.setSourceCard(shaCard);
        pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        // options 只放装备区的牌（可见）；手牌数是 need，前端用 cardId=-1 表示随机弃一张手牌
        pd.setOptions(cards);
        pd.setNeed(target.getHand().size());
        pd.setMinNeed(0);
        pd.setMaxNeed(1);
        pd.setPrompt("【鞬出】：可以弃置【" + target.getName() + "】一张牌；"
                + "若弃置的是装备牌，此【杀】不可被【闪】响应；若不是装备牌，其获得此【杀】");
        g.setPending(pd);
        g.log("【鞬出】询问【" + source.getName() + "】是否弃置【" + target.getName() + "】的牌");
        g.touch();
        return true;
    }

    /** 【鞬出】选择结果：cardId=null 不发动，cardId=-1 随机弃一张手牌，其余为装备区的牌 */
    static void jiandu(Game g, int seat, Integer cardId) {
        EngineUtils.requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIANDU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【鞬出】的选牌询问");
        }
        Player source = g.playerAt(seat);
        Player target = g.playerAt(pd.getTargetSeat());
        if (source == null || target == null) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);

        if (cardId == null) {
            g.log("【鞬出】" + source.getName() + " 放弃发动");
            PlayEngine.askShaOrPojun(g, source, pd.getTargetSeat(), pd.getSourceCard(),
                    pd.getQueue(), pd.getShaType(), pd.getShaBonus(), false);
            g.touch();
            return;
        }

        Card taken;
        boolean fromHand;
        if (cardId == -1) {
            // 手牌不可见：由弃牌方随机抽一张（与【过河拆桥】看不到手牌时的处理一致）
            taken = PlayEngine.takeHandRandom(target);
            fromHand = true;
        } else {
            if (!pd.getOptions().contains(cardId)) {
                throw new IllegalArgumentException("【鞬出】只能弃置目标装备区的牌，或手牌（随机）");
            }
            taken = PlayEngine.takeVisibleCard(g, target, cardId);
            fromHand = false;
        }
        if (taken == null) {
            g.log("【鞬出】这张牌已经不在目标区域，效果结束");
            PlayEngine.askShaOrPojun(g, source, pd.getTargetSeat(), pd.getSourceCard(),
                    pd.getQueue(), pd.getShaType(), pd.getShaBonus(), false);
            g.touch();
            return;
        }
        taken.setAsType(null);
        EngineUtils.toDiscard(g, taken);
        boolean equipCard = taken.getType().isEquipment();
        g.log("【鞬出】" + source.getName() + " 弃置【" + target.getName() + "】的 "
                + taken.getType().getCn() + "（" + taken.getLabel() + "）"
                + (fromHand ? "" : "（装备区）"));

        if (equipCard) {
            g.setJianduShaId(pd.getSourceCard().getId());
            g.log("【鞬出】弃置的是装备牌，此【" + pd.getShaType().getCn() + "】不可被【闪】响应");
        } else {
            // 非装备牌：该角色获得此【杀】
            Card sha = pd.getSourceCard();
            if (g.getDiscard().remove(sha)) {
                sha.setAsType(null);
                target.getHand().add(sha);
                g.log("【鞬出】弃置的不是装备牌，【" + target.getName() + "】获得此【"
                        + pd.getShaType().getCn() + "】（" + sha.getLabel() + "）");
            }
        }
        PlayEngine.askShaOrPojun(g, source, pd.getTargetSeat(), pd.getSourceCard(),
                pd.getQueue(), pd.getShaType(), pd.getShaBonus(), false);
        g.touch();
    }

    // ==================== 贾诩【完杀】 ====================

    /**
     * 完杀（锁定技）：贾诩的回合内，不处于濒死状态的其他角色不能使用【桃】。
     * @param g     对局
     * @param who   想用【桃】的角色
     * @param dying 当前濒死角色
     */
    static boolean wanshaLocks(Game g, Player who, Player dying) {
        if (g == null || who == null || dying == null) return false;
        if (who.getSeat() == dying.getSeat()) return false;   // 濒死角色自己可以用【桃】
        if (who.hasSkill(Skill.WANSHA)) return false;         // 贾诩本人不受【完杀】限制
        Player cur = g.currentPlayer();
        if (cur == null || !cur.isAlive() || !cur.hasSkill(Skill.WANSHA)) return false;
        return true;
    }

    // ==================== 贾诩【帷幕】 ====================

    /** 这张牌按使用者的颜色算是否为黑色 */
    static boolean isBlackCard(Player user, Card card) {
        if (card == null) return false;
        Suit s = DrawPhaseEngine.suitOf(user, card);
        return s == Suit.SPADE || s == Suit.CLUB;
    }

    /** 是否为锦囊牌（含延时锦囊） */
    static boolean isTrickCard(CardType type) {
        return type != null && (type.getCategory() == CardType.Category.TRICK
                || type.getCategory() == CardType.Category.DELAYED);
    }

    /** 复核一张锦囊是否踩到【帷幕】（群体锦囊在 queue 里跳过，不在这里报错） */
    static boolean blocksWeimu(Game g, Player user, Player target, Card card, CardType type) {
        if (target == null || !target.isAlive() || !target.hasSkill(Skill.WEIMU)) return false;
        if (user != null && target.getSeat() == user.getSeat()) return false;  // 自己贴自己不算
        if (!isTrickCard(type)) return false;
        return isBlackCard(user, card);
    }

    // ==================== 贾诩【乱武】 ====================

    /** 乱武（限定技）：所有其他角色依次对与其距离最近的角色出【杀】，否则失去 1 点体力 */
    static void doLuanwu(Game g, Player p) {
        if (p.isLuanwuUsed()) throw new IllegalArgumentException("【乱武】本局已发动过");
        p.setLuanwuUsed(true);
        PlayEngine.skillActivated(g, p, Skill.LUANWU);

        List<Integer> queue = new ArrayList<>();
        for (int step = 1; step < g.getPlayers().size(); step++) {
            int seat = (p.getSeat() + step) % g.getPlayers().size();
            Player q = g.playerAt(seat);
            if (q != null && q.isAlive() && seat != p.getSeat()) queue.add(seat);
        }
        g.setLuanwuQueue(queue);
        g.log("【乱武】" + p.getName() + " 发动限定技：所有其他角色需对与其距离最近的角色"
                + "使用一张【杀】，否则失去 1 点体力");
        if (queue.isEmpty()) {
            g.log("【乱武】没有其他角色，效果结束");
            return;
        }
        settleLuanwu(g);
    }

    /** 逐個询问还队列里的角色；有未完成的响应时先等着 */
    static void settleLuanwu(Game g) {
        if (g == null || !g.isPlaying()) return;
        List<Integer> queue = g.getLuanwuQueue();
        if (queue == null || queue.isEmpty()) return;
        if (g.isLuanwuBusy()) return;
        if (g.getPending() != null || g.getNullify() != null) return;

        while (!queue.isEmpty()) {
            int seat = queue.remove(0);
            Player q = g.playerAt(seat);
            if (q == null || !q.isAlive()) continue;
            List<Integer> nearest = nearestSeats(g, q);
            List<Integer> shas = q.getHand().stream()
                    .filter(c -> c.getType().isSha())
                    .map(Card::getId).collect(Collectors.toList());
            if (nearest.isEmpty() || shas.isEmpty()) {
                loseHpLuanwu(g, q, nearest.isEmpty() ? "没有可指定的角色" : "没有【杀】");
                if (g.getPending() != null) {
                    g.touch();
                    return;   // 进入濒死，等救回 / 阵亡结算完再继续
                }
                continue;
            }
            // 距离最近的未必在攻击范围内：不在范围内的目标不能成为这张【杀】的目标
            List<Integer> usable = nearest.stream().filter(s -> {
                Player x = g.playerAt(s);
                return x != null && x.isAlive()
                        && EngineUtils.inAttackRange(g, q, x)
                        && !EngineUtils.cannotBeShaTarget(x)
                        && !(x.hasSkill(Skill.KONGCHENG) && x.getHand().isEmpty());
            }).collect(Collectors.toList());
            if (usable.isEmpty()) {
                loseHpLuanwu(g, q, "距离最近的角色都不在攻击范围内");
                if (g.getPending() != null) {
                    g.touch();
                    return;
                }
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.LUANWU);
            pd.setSeat(seat);
            pd.setSourceSeat(g.getCurrent());
            pd.setOptions(shas);
            pd.setSeatOptions(usable);
            pd.setPrompt("【乱武】：请对距离最近的角色使用一张【杀】，否则失去 1 点体力"
                    + "（可选目标：" + usable.stream()
                            .map(s -> {
                                Player x = g.playerAt(s);
                                return x == null ? "?" : x.getName();
                            })
                            .collect(Collectors.joining("、")) + "）");
            g.setPending(pd);
            g.touch();
            return;
        }
        g.setLuanwuQueue(new ArrayList<>());
        g.log("【乱武】结算完毕");
        g.touch();
    }

    /** 乱武响应：cardId / targetSeat 为空表示失去 1 点体力 */
    static void luanwu(Game g, int seat, Integer cardId, Integer targetSeat) {
        EngineUtils.requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LUANWU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【乱武】的询问");
        }
        Player q = g.playerAt(seat);
        if (q == null || !q.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (cardId == null || targetSeat == null) {
            g.setPending(null);
            loseHpLuanwu(g, q, "放弃使用【杀】");
            if (g.getPending() == null) settleLuanwu(g);
            g.touch();
            return;
        }
        if (!pd.getOptions().contains(cardId)) {
            throw new IllegalArgumentException("【乱武】只能使用手牌里的【杀】");
        }
        if (!pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【乱武】只能对与其距离最近的角色使用【杀】");
        }
        Card sha = PlayEngine.findInHand(q, cardId);
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");

        g.setPending(null);
        g.log("【乱武】" + q.getName() + " 对【" + t.getName() + "】使用【杀】");
        // 队列里剩下的角色等这一刀结算完再继续；结算期间先挂上 busy，别让中途的安全点插队
        g.setLuanwuBusy(true);
        try {
            PlayEngine.useSha(g, q, List.of(sha), List.of(targetSeat), "乱武");
        } finally {
            g.setLuanwuBusy(false);
        }
        // 这一刀如果还有待响应（出闪 / 濒死），settleLuanwu 会自己跳过
        settleLuanwu(g);
        g.touch();
    }

    /** 乱武：失去 1 点体力（可能进入濒死） */
    private static void loseHpLuanwu(Game g, Player q, String why) {
        q.setHp(q.getHp() - 1);
        g.log("【乱武】" + q.getName() + " " + why + "，失去 1 点体力：" 
                + Math.max(0, q.getHp()) + "/" + q.getMaxHp());
        if (q.getHp() <= 0) {
            CombatEngine.enterDying(g, q, null);
        }
    }

    /** 与某名角色距离最近的其他存活角色（可能并列多名） */
    static List<Integer> nearestSeats(Game g, Player from) {
        List<Integer> result = new ArrayList<>();
        int best = Integer.MAX_VALUE;
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive() || x.getSeat() == from.getSeat()) continue;
            int d = EngineUtils.distance(g, from, x);
            if (d < best) {
                best = d;
                result.clear();
                result.add(x.getSeat());
            } else if (d == best) {
                result.add(x.getSeat());
            }
        }
        return new ArrayList<>(new LinkedHashSet<>(result));
    }
}