package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.DrawPhaseEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.GameSetup.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 伤害、伤害后技能（奸雄 / 反馈 / 遗计 / 刚烈）、濒死求桃、
 * 阵亡 / 中途退出、铁索传导、胜负判定与游戏结束。
 */
final class CombatEngine {

    private CombatEngine() {}


    static void damage(Game g, Player target, int amount, Player source) {
        damage(g, target, amount, source, true, null);
    }

    static void damage(Game g, Player target, int amount, Player source,
                               boolean allowTransfer) {
        damage(g, target, amount, source, allowTransfer, null);
    }

    /** @param element 属性伤害：「火」「雷」；普通伤害传 null */
    static void damage(Game g, Player target, int amount, Player source,
                               boolean allowTransfer, String element) {
        damage(g, target, amount, source, allowTransfer, element, false);
    }

    /**
     * @param ignoreArmor 青釭剑：该次【杀】无视防具，藤甲的火焰伤害 +1 也不生效
     */
    static void damage(Game g, Player target, int amount, Player source,
                               boolean allowTransfer, String element, boolean ignoreArmor) {
        damage(g, target, amount, source, allowTransfer, element, ignoreArmor, null);
    }

    /**
     * @param cause 造成这次伤害的牌（【杀】/锦囊/闪电），供【奸雄】结算；技能伤害传 null
     */
    static void damage(Game g, Player target, int amount, Player source,
                               boolean allowTransfer, String element, boolean ignoreArmor,
                               Card cause) {
        List<Player> dying = new ArrayList<>();
        damageInternal(g, target, amount, source, allowTransfer, element, ignoreArmor,
                cause, true, dying);
        ZuXunShuSkills.checkBalong(g);
        settleDying(g, dying, source);
        yijiSettle(g);
        SkillEngine.kuangguSettle(g);
        // 左慈【新生】：伤害结算完，若无其他待响应则询问是否扩充化身牌堆
        HuaShenSkills.xinshengSettle(g);
    }

    /** 【三首】已经询问过，按原参数继续结算伤害 */
    static void damageNoSanshao(Game g, Player target, int amount, Player source,
                                boolean allowTransfer, String element, boolean ignoreArmor,
                                Card cause) {
        List<Player> dying = new ArrayList<>();
        damageInternal(g, target, amount, source, allowTransfer, element, ignoreArmor,
                cause, true, dying, false);
        ZuXunShuSkills.checkBalong(g);
        settleDying(g, dying, source);
        yijiSettle(g);
        SkillEngine.kuangguSettle(g);
        HuaShenSkills.xinshengSettle(g);
    }

    /**
     * @param canSpread 是否允许这次属性伤害继续向外传导（铁索连环传导出去的伤害不再二次传导）
     * @param dying     收集本次伤害链中的濒死者，全部伤害结算完再统一处理濒死
     */
    static void damageInternal(Game g, Player target, int amount, Player source,
                                       boolean allowTransfer, String element, boolean ignoreArmor,
                                       Card cause, boolean canSpread, List<Player> dying) {
        damageInternal(g, target, amount, source, allowTransfer, element, ignoreArmor,
                cause, canSpread, dying, true);
    }

    /** 已经通过【三首】询问后再次进入伤害，避免递归重复询问 */
    static void damageInternal(Game g, Player target, int amount, Player source,
                               boolean allowTransfer, String element, boolean ignoreArmor,
                               Card cause, boolean canSpread, List<Player> dying,
                               boolean checkSanshao) {
        if (target == null || !target.isAlive()) return;
        final int baseAmount = amount;

        // 大雾：非雷电伤害在结算开始时被防止（包括火焰、普通伤害）
        if (target.isNonThunderImmune() && !"雷".equals(element)) {
            g.log("【大雾】" + target.getName() + " 受到的非雷电伤害被防止");
            g.touch();
            return;
        }

        // 神·张角【三首】：受到伤害时可以亮出牌堆顶三张牌尝试防止
        if (checkSanshao && ZhangJiaoGodSkills.maybeSanshao(g, target, amount, source,
                allowTransfer, element, ignoreArmor, cause)) {
            return;
        }

        // 武·陆逊【雄幕】：每回合受到第一次伤害时，若手牌数不大于体力值，此伤害 -1
        if (target.hasSkill(Skill.XIONGMU) && !target.isXiongmDamaged()) {
            target.setXiongmDamaged(true);
            if (target.getHand().size() <= target.getHp()) {
                amount = Math.max(0, amount - 1);
                g.log("【雄幕】" + target.getName() + " 本回合首次受伤，手牌数不大于体力值，"
                        + "此伤害 -1");
            }
        }

        // 狂风：火焰伤害在结算开始时 +1
        if ("火".equals(element) && target.getFireDamageBonus() > 0) {
            amount += target.getFireDamageBonus();
            g.log("【狂风】" + target.getName() + " 受到的火焰伤害 +"
                    + target.getFireDamageBonus());
        }

        // 许褚【裸衣】：本回合用【杀】或【决斗】造成的伤害 +1
        if (source != null && source != target && source.hasSkill(Skill.LUOYI)
                && source.isLuoyiActive()
                && cause != null
                && (cause.getType().isSha() || cause.getType() == CardType.JUEDOU)) {
            amount += 1;
            g.log("【裸衣】" + source.getName() + " 使用【" + cause.getType().getCn()
                    + "】造成的伤害 +1");
        }

        // 藤甲：受到火焰伤害 +1（火杀 / 火攻等所有火属性伤害）
        if (!ignoreArmor && "火".equals(element) && target.getArmor() != null
                && target.getArmor().getType() == CardType.TENGJIA) {
            amount += 1;
            g.log("【藤甲】受到火焰伤害 +1");
        }

        // 天香：受到伤害时触发。伤害结算在本引擎里是同步展开的，无法在伤害中途停下等玩家点按钮，
        // 所以这里先把这次伤害「寄存」进 tianxiangQueue（本次伤害暂不生效、不扣血、不进濒死），
        // 等当前操作结算完、询问窗口空出来时再由 tianxiangSettle 弹出「弃哪张红桃 / 转移给谁 / 二选一」面板。
        if (!g.isTianxiangApplying() && allowTransfer && amount > 0
                && target.hasSkill(Skill.TIANXIANG)
                && source != null && source != target && source.isAlive()
                && !tianxiangHearts(target).isEmpty()
                && !otherAliveSeats(g, target.getSeat()).isEmpty()) {
            TianxiangCtx ctx = new TianxiangCtx();
            ctx.setTargetSeat(target.getSeat());
            ctx.setSourceSeat(source.getSeat());
            ctx.setAmount(amount);
            ctx.setElement(element);
            ctx.setAllowTransfer(allowTransfer);
            ctx.setIgnoreArmor(ignoreArmor);
            ctx.setCanSpread(canSpread);
            ctx.setCause(cause);
            g.getTianxiangQueue().add(ctx);
            g.log("【天香】" + target.getName() + " 即将受到 " + amount + " 点伤害，"
                    + "伤害先寄存，等待【天香】结算");
            g.touch();
            return;
        }

        // 白银狮子：单次受到的伤害最多 1 点，多余伤害被防止（青釭剑无视防具时不生效）
        if (!ignoreArmor && amount > 1 && target.getArmor() != null
                && target.getArmor().getType() == CardType.BAIYINSHIZI) {
            g.log("【白银狮子】防止多余伤害，" + target.getName() + " 本次只受 1 点（原 "
                    + amount + " 点）");
            amount = 1;
        }

        target.setDamageTaken(target.getDamageTaken() + amount);
        if (source != null && source != target) {
            source.setDamageDealt(source.getDamageDealt() + amount);
        }
        target.setHp(target.getHp() - amount);
        String from = source == null ? "" : "（来自【" + source.getName() + "】）";
        String elem = element == null ? "" : element + "属性";
        g.log("【" + target.getName() + "】受到 " + amount + " 点" + elem + "伤害" + from
                + "，体力 " + Math.max(0, target.getHp()) + "/" + target.getMaxHp());

        // 狂骨：普通魏延保持自动回复 1 点体力；界·魏延改为每 1 点伤害询问「回复体力或摸牌」
        if (source != null && source != target && source.isAlive()
                && source.hasSkill(Skill.KUANGGU)) {
            if (!source.hasSkill(Skill.QIMOU)) {
                if (source.getHp() < source.getMaxHp()) {
                    source.setHp(source.getHp() + 1);
                    g.log("【狂骨】" + source.getName() + " 回复 1 点体力，体力 "
                            + source.getHp() + "/" + source.getMaxHp());
                }
            } else {
                SkillEngine.queueKuanggu(g, source, target, amount);
            }
        }

        // 受到伤害后的技能：奸雄 / 反馈 / 刚烈 / 节命（节命按每 1 点伤害分别触发）
        afterDamageSkills(g, target, source, cause, amount);

        // 董卓【暴虐】：其他群势力角色造成伤害后，排队询问是否判定
        if (source != null && source != target && amount > 0) {
            RebelSkills.maybeQueueBaonue(g, source, target);
        }

        // 郭嘉【遗计】：每受到 1 点伤害后，观看牌堆顶两张并分配给角色（多点伤害分多轮）
        if (target.hasSkill(Skill.YIJI)) yijiTrigger(g, target, amount);

        // 祝融【烈刃】：使用【杀】对目标造成伤害后，可以与其拼点
        if (source != null && source != target && source.isAlive()
                && source.hasSkill(Skill.LIEREN)
                && cause != null && cause.getType().isSha()) {
            source.getLierenQueue().add(target.getSeat());
        }

        if (target.getHp() <= 0) dying.add(target);

        // 铁索连环：横置角色受到属性伤害后重置，并把这次伤害传导给其他横置角色
        if (element != null && target.isChained()) {
            target.setChained(false);
            g.log("🔗 【" + target.getName() + "】受到" + element + "属性伤害，连环状态重置");
            if (canSpread) {
                spreadChain(g, target, baseAmount, source, element, ignoreArmor, cause, dying);
            }
        }
        g.touch();
    }

    /** 受到伤害后的自动技能：奸雄（拿伤害牌）、反馈（拿来源一张牌）、刚烈（排队待询问） */
    static void afterDamageSkills(Game g, Player target, Player source, Card cause, int amount) {
        if (target == null || !target.isAlive()) return;
        if (target.hasSkill(Skill.JIANXIONG)) jianxiong(g, target, cause);
        if (target.hasSkill(Skill.FANKUI)) fankui(g, target, source);
        // 夏侯惇【刚烈】：先排队，等这次伤害链（含濒死）结算完再询问是否判定
        if (target.hasSkill(Skill.GANGLIE) && source != null && source != target) {
            target.getGanglieQueue().add(source.getSeat());
        }
        // 荀彧【节命】：每受到 1 点伤害后排队询问（等这次伤害链结算完再问）
        if (target.hasSkill(Skill.JIEMING)) {
            for (int i = 0; i < Math.max(0, amount); i++) {
                FourGeneralsSkills.queueJieming(g, target);
            }
        }
        // 曹丕【放逐】：每次受到伤害后排队询问一次（按伤害事件询问，不按点数）
        if (amount > 0 && target.hasSkill(Skill.FANGZHU)) {
            ThreeGeneralsSkills.queueFangzhu(g, target);
        }
        // 左慈【新生】：每受到 1 点伤害后排队一次
        if (amount > 0) HuaShenSkills.queueXinsheng(g, target, amount);
        if (target.hasSkill(Skill.WUHUN) && source != null && source != target
                && source.isAlive()) {
            source.setNightmareMarks(source.getNightmareMarks() + 1);
            g.log("【武魂】" + target.getName() + " 受到伤害，伤害来源【"
                    + source.getName() + "】获得 1 枚梦魇标记（共 "
                    + source.getNightmareMarks() + " 枚）");
        }
    }

/**
     * 郭嘉【遗计】：每受到 1 点伤害就把 1 点记在武将身上，等这次伤害链结算完
     * （濒死等响应处理完、当前没有待响应）再逐点亮出牌堆顶两张交给郭嘉分配。
     */
    static void yijiTrigger(Game g, Player p, int points) {
        if (points <= 0) return;
        p.setYijiPending(p.getYijiPending() + points);
    }

    /**
     * 结算排队中的【遗计】：每次消费 1 点伤害，亮出牌堆顶两张交给郭嘉分配。
     * 当前有待响应（濒死求桃等）时不动，等响应处理完由操作入口再次调用。
     */
    static void yijiSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || p.getYijiPending() <= 0) continue;
            p.setYijiPending(p.getYijiPending() - 1);
            List<Card> cards = peekTopCards(g, 2);
            List<Card> taken = new ArrayList<>();
            for (Card c : cards) {
                if (g.getDeck().remove(c)) taken.add(c);
            }
            if (taken.isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.YIJI);
            pd.setSeat(p.getSeat());
            pd.setRevealedCards(taken);
            pd.setNeed(taken.size());
            pd.setOptions(taken.stream().map(Card::getId).collect(Collectors.toList()));
            pd.setPrompt("【遗计】观看牌堆顶 " + taken.size()
                    + " 张，选择一张交给一名角色（可以给自己）；也可以放弃");
            g.setPending(pd);
            g.log("【遗计】" + p.getName() + " 观看牌堆顶 " + taken.size() + " 张牌");
            g.touch();
            return;
        }
    }

    /** 【遗计】分牌：把亮出的一张牌交给 targetSeat；cardId / targetSeat 为空表示放弃剩余牌 */
    static void yiji(Game g, int seat, Integer cardId, Integer targetSeat) {
        yijiInternal(g, seat, cardId, targetSeat);
        if (cardId != null && targetSeat != null) skillActivated(g, g.playerAt(seat), Skill.YIJI);
        juejingSettle(g);
    }

    static void yijiInternal(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.YIJI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是郭嘉【遗计】的分牌");
        }
        Player p = g.playerAt(seat);
        if (p == null) throw new IllegalArgumentException("玩家状态异常");

        if (cardId == null || targetSeat == null) {
            List<Card> left = new ArrayList<>(pd.getRevealedCards());
            for (Card c : left) toDiscard(g, c);
            pd.getRevealedCards().clear();
            g.setPending(null);
            g.log("【遗计】" + p.getName() + " 放弃分配"
                    + (left.isEmpty() ? "" : "，" + cardList(left) + " 进入弃牌堆"));
            g.touch();
            return;
        }

        Card picked = pd.getRevealedCards().stream()
                .filter(c -> c.getId() == cardId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("亮出的牌里没有这张牌"));
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标角色不存在");

        pd.getRevealedCards().remove(picked);
        picked.setAsType(null);
        t.getHand().add(picked);
        g.log("【遗计】" + p.getName() + " 将 " + picked.getType().getCn()
                + "（" + picked.getLabel() + "）交给【" + t.getName() + "】");

        if (!pd.getRevealedCards().isEmpty()) {
            pd.setNeed(pd.getRevealedCards().size());
            pd.setOptions(pd.getRevealedCards().stream().map(Card::getId)
                    .collect(Collectors.toList()));
            pd.setPrompt("【遗计】还剩 " + pd.getRevealedCards().size()
                    + " 张牌，选择一张交给一名角色（可以给自己）");
            g.touch();
            return;
        }
        g.setPending(null);
        g.touch();
    }

    /** 奸雄：获得造成这次伤害的牌（牌已进入弃牌堆；技能伤害没有牌则无事发生） */
    static void jianxiong(Game g, Player target, Card cause) {
        if (cause == null) return;
        Card card = g.getDiscard().stream()
                .filter(x -> x.getId() == cause.getId())
                .findFirst().orElse(null);
        if (card == null) return;
        g.getDiscard().remove(card);
        card.setAsType(null);
        target.getHand().add(card);
        g.log("【奸雄】" + target.getName() + " 获得造成伤害的牌 "
                + card.getType().getCn() + "（" + card.getLabel() + "）");
    }

    /** 反馈：从伤害来源的手牌 / 装备中随机获得一张 */
    static void fankui(Game g, Player target, Player source) {
        if (source == null || source == target || !source.isAlive()) return;
        List<Card> equips = new ArrayList<>(source.getAllEquips());
        List<Card> hand = source.getHand();
        if (hand.isEmpty() && equips.isEmpty()) return;

        java.util.Set<Integer> handIds = hand.stream()
                .map(Card::getId).collect(Collectors.toSet());
        Card taken;
        if (!hand.isEmpty() && (equips.isEmpty() || RND.nextBoolean())) {
            taken = hand.remove(RND.nextInt(hand.size()));
        } else {
            Card visible = equips.get(RND.nextInt(equips.size()));
            taken = takeVisibleCard(g, source, visible.getId());
        }
        if (taken == null) return;
        taken.setAsType(null);
        target.getHand().add(taken);
        if (handIds.contains(taken.getId())) {
            SkillEngine.fenjiTrigger(g, source, target, "获得");
        }
        g.log("【反馈】" + target.getName() + " 获得【" + source.getName() + "】的 "
                + taken.getType().getCn());
    }

    /** 刚烈：判定红色则对来源造成 1 点伤害，黑色则弃置来源一张牌 */
    /**
     * 结算排队中的【刚烈】：每次取一个伤害来源，询问夏侯惇是否进行判定。
     * 当前有待响应（濒死求桃等）时不动，等响应处理完由操作入口再次调用。
     */
    static void ganglieSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.GANGLIE)) continue;
            while (!p.getGanglieQueue().isEmpty()) {
                int seat = p.getGanglieQueue().remove(0);
                Player src = g.playerAt(seat);
                if (src == null || !src.isAlive()) continue;
                Pending pd = new Pending();
                pd.setType(Pending.Type.GANGLIE);
                pd.setSeat(p.getSeat());
                pd.setSourceSeat(seat);
                pd.setTargetSeat(seat);
                pd.setPrompt("【刚烈】：是否进行判定？判定结果不为红桃时，【"
                        + src.getName() + "】须选择弃置两张手牌或受到你造成的 1 点伤害");
                g.setPending(pd);
                g.log("【刚烈】" + p.getName() + " 受到【" + src.getName() + "】的伤害，询问是否判定");
                g.touch();
                return;
            }
        }
    }

    /** 【刚烈】：夏侯惇选择是否进行判定；判定不为红桃则转给伤害来源二选一 */
    static void ganglie(Game g, int seat, Boolean active) {
        ganglieInternal(g, seat, active);
        if (Boolean.TRUE.equals(active)) skillActivated(g, g.playerAt(seat), Skill.GANGLIE);
        juejingSettle(g);
    }

    static void ganglieInternal(Game g, int seat, Boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GANGLIE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【刚烈】的判定询问");
        }
        Player p = g.playerAt(seat);
        Player src = g.playerAt(pd.getSourceSeat());
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (active == null || !active) {
            g.log("【刚烈】" + p.getName() + " 放弃判定");
            g.touch();
            return;
        }
        if (src == null || !src.isAlive()) {
            g.log("【刚烈】伤害来源已阵亡，判定取消");
            g.touch();
            return;
        }
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.GANGLIE);
        jr.setOwnerSeat(p.getSeat());
        jr.setSourceSeat(src.getSeat());
        g.setJudgeResume(jr);
        Card judge = performJudge(g, p, "刚烈");
        if (judge == null) return;
        g.setJudgeResume(null);
        afterGanglieJudge(g, p, src, judge);
        g.touch();
    }

    /** 刚烈判定结束：非红桃则伤害来源二选一 */
    static void afterGanglieJudge(Game g, Player p, Player src, Card judge) {
        if (p == null || !p.isAlive() || src == null || !src.isAlive()) {
            g.log("【刚烈】相关角色已阵亡，效果取消");
            g.touch();
            return;
        }
        String suitCn = judge.getSuit() == null ? "" : judge.getSuit().getCn();
        if (judge.getSuit() == Suit.HEART) {
            g.log("【刚烈】判定为红桃（" + suitCn + judge.getPoint() + "），刚烈不生效");
            g.touch();
            return;
        }
        boolean canDiscard = src.getHand().size() >= 2;
        Pending next = new Pending();
        next.setType(Pending.Type.GANGLIE_CHOICE);
        next.setSeat(src.getSeat());
        next.setSourceSeat(p.getSeat());
        next.setTargetSeat(p.getSeat());
        next.setOptions(canDiscard ? List.of(1, 2) : List.of(2));
        next.setPrompt("【刚烈】判定为" + suitCn + judge.getPoint()
                + "，请选择：1. 弃置两张手牌；2. 受到【" + p.getName() + "】造成的 1 点伤害"
                + (canDiscard ? "" : "（手牌不足两张，只能选 2）"));
        g.setPending(next);
        g.touch();
    }

    /** 【刚烈】：伤害来源选择 1=弃两张手牌、2=受 1 点伤害 */
    static void ganglieChoice(Game g, int seat, Integer choice) {
        ganglieChoiceInternal(g, seat, choice);
        juejingSettle(g);
    }

    static void ganglieChoiceInternal(Game g, int seat, Integer choice) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GANGLIE_CHOICE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【刚烈】的选择询问");
        }
        Player src = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        if (src == null || !src.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        int pick = choice == null ? 2 : choice;
        if (pick == 1 && src.getHand().size() < 2) {
            throw new IllegalArgumentException("手牌不足两张，无法弃置两张手牌");
        }
        g.setPending(null);
        if (pick == 1) {
            List<Card> dropped = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Card c = src.getHand().remove(RND.nextInt(src.getHand().size()));
                dropped.add(c);
                toDiscard(g, c);
            }
            g.log("【刚烈】" + src.getName() + " 选择弃置两张手牌：" + cardList(dropped));
            SkillEngine.fenjiTrigger(g, src, p, "弃置");
            g.touch();
            return;
        }
        if (p == null || !p.isAlive()) {
            g.log("【刚烈】" + src.getName() + " 选择受到 1 点伤害，但【刚烈】来源已阵亡");
            g.touch();
            return;
        }
        g.log("【刚烈】" + src.getName() + " 选择受到【" + p.getName() + "】造成的 1 点伤害");
        damage(g, src, 1, p);
        g.touch();
    }

    /** 从一名角色的手牌或装备中随机取走一张（优先随机手牌；取装备时同步清理装备栏） */
    static Card takeRandomOwnCard(Game g, Player from) {
        if (from == null) return null;
        List<Card> hand = from.getHand();
        List<Card> equips = from.getAllEquips();
        if (hand.isEmpty() && equips.isEmpty()) return null;
        if (!hand.isEmpty() && (equips.isEmpty() || RND.nextBoolean())) {
            return hand.remove(RND.nextInt(hand.size()));
        }
        Card visible = equips.get(RND.nextInt(equips.size()));
        return takeVisibleCard(g, from, visible.getId());
    }

    /** 铁索连环：把这次属性伤害原样传导给其他横置角色（不再二次传导） */
    static void spreadChain(Game g, Player origin, int amount, Player source, String element,
                                    boolean ignoreArmor, Card cause, List<Player> dying) {
        List<Player> others = g.getPlayers().stream()
                .filter(p -> p.getSeat() != origin.getSeat() && p.isAlive() && p.isChained())
                .collect(Collectors.toList());
        if (others.isEmpty()) return;
        g.log("🔗 【铁索连环】" + element + "属性伤害由【" + origin.getName() + "】传导给【"
                + others.stream().map(Player::getName).collect(Collectors.joining("、")) + "】");
        for (Player t : others) {
            damageInternal(g, t, amount, source, true, element, ignoreArmor, cause,
                    false, dying);
        }
    }

    /** 统一处理一次伤害链产生的濒死：前面有人正在被救时排队，救完再继续 */
    static void settleDying(Game g, List<Player> dying, Player source) {
        for (Player d : dying) {
            if (d == null || !d.isAlive() || d.getHp() > 0) continue;
            Pending now = g.getPending();
            if (isDyingPending(now)) {
                g.getDyingQueue().add(d.getSeat());
            } else {
                enterDying(g, d, source);
            }
        }
    }

    /** 前面的濒死结算完后，接着处理排队中的濒死 */
    static void continueDyingQueue(Game g) {
        if (!g.isPlaying()) {
            g.getDyingQueue().clear();
            return;
        }
        while (!g.getDyingQueue().isEmpty()) {
            int seat = g.getDyingQueue().remove(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive() || p.getHp() > 0) continue;
            enterDying(g, p, null);
            Pending now = g.getPending();
            if (isDyingPending(now)) return;
        }
    }

    /** 当前是否正在处理某个角色的濒死（求桃，或庞统【涅槃】询问） */
    static boolean isDyingPending(Pending pd) {
        return pd != null && (pd.getType() == Pending.Type.TAO
                || pd.getType() == Pending.Type.NIEYU
                || pd.getType() == Pending.Type.BAOZU
                || pd.getType() == Pending.Type.FARMER_REWARD);
    }

    static void enterDying(Game g, Player p, Player killer) {
        // 族钟琰【保族】：同族角色濒死时先询问
        if (ZuZhongYanSkills.maybeBaozu(g, p, killer)) return;
        // 族荀采【还阴】：进入濒死时先将手牌摸至四张
        ZuXunCaiSkills.onEnterDying(g, p);
        // 庞统【涅槃】：限定技，濒死时先询问是否发动
        if (p.hasSkill(Skill.NIEYU) && !p.isNieyuUsed()) {
            Pending pd = new Pending();
            pd.setType(Pending.Type.NIEYU);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(killer == null ? -1 : killer.getSeat());
            pd.setPrompt("【涅槃】：是否弃置区域里的所有牌，复原武将牌，摸三张牌并回复至 3 点体力？");
            g.setPending(pd);
            g.log("【涅槃】询问【" + p.getName() + "】是否发动限定技");
            g.touch();
            return;
        }
        enterDyingNormal(g, p, killer);
    }

    static void enterDyingNormal(Game g, Player p, Player killer) {
        // 周泰【不屈】：濒死时先亮出牌堆顶一张牌作为【创】
        if (p.hasSkill(Skill.BUQU)) {
            Card reveal = drawOne(g);
            p.getChuangCards().add(reveal);
            boolean duplicate = p.getChuangCards().stream()
                    .anyMatch(c -> c.getId() != reveal.getId() && c.getPoint() == reveal.getPoint());
            if (!duplicate) {
                p.setHp(1);
                g.log("【不屈】" + p.getName() + " 亮出 " + reveal.getType().getCn()
                        + " " + reveal.getLabel() + "（" + reveal.getPoint()
                        + " 点），与已有的【创】点数均不同，回复至 1 点体力"
                        + "（当前【创】" + p.getChuangCount() + " 张）");
                g.touch();
                return;
            }
            p.getChuangCards().remove(reveal);
            toDiscard(g, reveal);
            g.log("【不屈】" + p.getName() + " 亮出 " + reveal.getType().getCn()
                    + " " + reveal.getLabel() + "（" + reveal.getPoint()
                    + " 点），与已有的【创】点数相同，置入弃牌堆");
        }

        List<Integer> queue = aliveSeatsFrom(g, p.getSeat());
        Pending pd = new Pending();
        pd.setType(Pending.Type.TAO);
        pd.setTargetSeat(p.getSeat());
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(killer == null ? -1 : killer.getSeat());
        pd.setNeed(1 - p.getHp());
        pd.setQueue(queue);
        g.setPending(pd);
        g.log("⚠️ 【" + p.getName() + "】进入濒死，需要 " + pd.getNeed() + " 个【桃】");
        if (!askNextPeach(g, pd, p)) {
            g.setPending(null);
            killPlayer(g, p, killer);
        }
        g.touch();
    }

    /** 找下一个能出桃的人；找不到返回 false */
    static boolean askNextPeach(Game g, Pending pd, Player dying) {
        while (!pd.getQueue().isEmpty()) {
            int seat = pd.getQueue().remove(0);
            Player q = g.playerAt(seat);
            if (q == null || !q.isAlive()) continue;
            // 被【雄乱】指定：本回合不能使用或打出手牌，不能出桃 / 酒救人（也不能自救）
            if (EngineUtils.isHandLocked(g, q)) continue;
            boolean self = seat == dying.getSeat();
            boolean duanmaiLocked = dying.isDuanmaiActive();
            // 贾诩【完杀】：他的回合内，不处于濒死状态的其他角色不能使用【桃】
            boolean wanshaLocked = WarlordSkills.wanshaLocks(g, q, dying);
            // 华佗【急救】：自己的回合外，可以把一张红色牌当【桃】使用
            boolean jijiu = q.hasSkill(Skill.JIJIU) && seat != g.getCurrent();
            List<Integer> ids = q.getUsableCards().stream()
                    .filter(c -> !(q.hasSkill(Skill.WUSHEN) && c.getSuit() == Suit.HEART))
                    .filter(c -> {
                        // 妖·周泰【断脉】：本回合不能成为【桃】的目标；
                        // 濒死角色自己仍可使用【酒】自救
                        if (duanmaiLocked) {
                            return self && c.getType() == CardType.JIU;
                        }
                        // 完杀：非濒死角色不能用【桃】（含【急救】【龙魂】的转化）
                        if (wanshaLocked) return false;
                        return c.getType() == CardType.TAO
                                || (self && c.getType() == CardType.JIU)
                                || (q.hasSkill(Skill.LONGHUN) && c.getSuit() == Suit.HEART)
                                || (jijiu && c.isRed());
                    })
                    .map(Card::getId).collect(Collectors.toList());
            if (ids.isEmpty()) {
                if (wanshaLocked && q.getHand().stream()
                        .anyMatch(c -> c.getType() == CardType.TAO)) {
                    g.log("【完杀】" + q.getName() + " 本回合不能使用【桃】救援");
                }
                continue;
            }

            pd.setSeat(seat);
            pd.setOptions(ids);
            pd.setPrompt("【" + dying.getName() + "】濒死，是否使用"
                    + (duanmaiLocked ? "【酒】自救" : (self ? "【桃】或【酒】" : "【桃】"))
                    + "救援？"
                    + (duanmaiLocked ? "（【断脉】：本回合不能成为【桃】的目标）" : "")
                    + (jijiu ? "（【急救】：可用红色牌当【桃】）" : "")
                    + "（还需 " + pd.getNeed() + " 个）");
            g.setPending(pd);
            g.touch();
            return true;
        }
        return false;
    }

    static void resolvePeach(Game g, Pending pd, Player p, Card played) {
        Player dying = g.playerAt(pd.getTargetSeat());
        if (dying == null) {
            g.setPending(null);
            SkillEngine.resumeOrClear(g);
            return;
        }

        if (played != null) {
            boolean isJiu = played.getType() == CardType.JIU;
            if (dying.isDuanmaiActive() && (!isJiu || p.getSeat() != dying.getSeat())) {
                throw new IllegalArgumentException("【断脉】" + dying.getName()
                        + " 本回合不能成为【桃】的目标，只能使用【酒】自救");
            }
            // 完杀：非濒死角色不能使用【桃】
            if (!isJiu && WarlordSkills.wanshaLocks(g, p, dying)) {
                throw new IllegalArgumentException("【完杀】" + p.getName()
                        + " 在本回合不能使用【桃】");
            }
            useFromHand(g, p, played);
            String what = isJiu ? "【酒】" : "【桃】";
            String viaLonghun = "";
            if (!isJiu && played.getType() != CardType.TAO) {
                // 红桃当桃是龙魂，其他红牌当桃是华佗的急救
                viaLonghun = (p.hasSkill(Skill.LONGHUN) && played.getSuit() == Suit.HEART)
                        ? "【龙魂】" : "【急救】";
            }
            String how = (isJiu && p.getSeat() == dying.getSeat())
                    ? " 自救" : " 救援【" + dying.getName() + "】";
            g.log("【" + p.getName() + "】" + viaLonghun + "使用 " + what + played.getLabel() + how);
            // 孙权【救援】：主公技，其他吴势力角色对处于濒死状态的孙权使用的【桃】回复 +1
            boolean jiuyuan = !isJiu && dying.hasSkill(Skill.JIUYUAN)
                    && dying.getRole() == Role.LORD
                    && p.getSeat() != dying.getSeat()
                    && "吴".equals(GeneralInfo.kingdomOf(p));
            int heal = jiuyuan ? 2 : 1;
            if (jiuyuan) {
                g.log("【救援】" + p.getName() + " 为吴势力角色，此【桃】对【" + dying.getName()
                        + "】回复 " + heal + " 点体力");
            }
            dying.setHp(dying.getHp() + heal);
            pd.setNeed(1 - dying.getHp());
            if (pd.getNeed() > 0) {
                g.log("【" + dying.getName() + "】体力 " + dying.getHp()
                        + "，还需 " + pd.getNeed() + " 个【桃】");
            }
        } else {
            g.log("【" + p.getName() + "】放弃救援");
        }

        if (pd.getNeed() <= 0) {
            if (dying.getHp() <= 0) dying.setHp(1);
            g.log("【" + dying.getName() + "】被救回，体力恢复到 " + dying.getHp());
            g.setPending(null);
            continueDyingQueue(g);
            if (g.getPending() == null) {
                SkillEngine.resumeOrClear(g);
                if (g.getPending() == null) GameEngine.resumeBengkui(g);
            }
            return;
        }

        // 一次救援后若仍未脱离濒死，濒死角色应重新获得自救机会。
        // 否则其座位已从队列弹出，即使手里还有【桃】/【酒】也会直接被判死亡。
        if (played != null && pd.getNeed() > 0 && !pd.getQueue().contains(dying.getSeat())) {
            pd.getQueue().add(0, dying.getSeat());
        }
        if (!askNextPeach(g, pd, dying)) {
            g.setPending(null);
            killPlayer(g, dying, g.playerAt(pd.getSourceSeat()));
            continueDyingQueue(g);
            if (g.getPending() == null) SkillEngine.resumeOrClear(g);
        }
    }

    static void killPlayer(Game g, Player dead, Player killer) {
        dead.setAlive(false);
        dead.setHp(0);
        if (g.getBengkuiResumeSeat() == dead.getSeat()) g.setBengkuiResumeSeat(-1);
        String roleCn = dead.getRole() == null ? "?" : dead.getRole().getCn();
        g.log("💀 【" + dead.getName() + "】（" + roleCn + "）阵亡");

        // 曹丕【行殇】：阵亡角色的手牌 / 装备 / 判定区先收进队列（等死亡结算完再问是否获得），
        // 收走后 discardAll 只剩【星】【破军】【创】等武将牌旁的牌需要清理
        ThreeGeneralsSkills.xingshangCapture(g, dead);
        discardAll(g, dead);
        // 神·诸葛亮死亡：其狂风 / 大雾立即失效
        clearDivineEffectsOf(g, dead.getSeat());

        // 武魂：神·关羽死亡时，令梦魇标记最多的一名其他角色判定
        if (dead.hasSkill(Skill.WUHUN)) {
            wuhunDeath(g, dead);
            if (!g.isPlaying()) return;
        }

        if (killer != null && killer.getSeat() != dead.getSeat()) {
            killer.setKills(killer.getKills() + 1);
        }

        // 奖惩
        if (killer != null && killer.isAlive() && killer.getSeat() != dead.getSeat()) {
            if (dead.getRole() == Role.REBEL) {
                drawCards(g, killer, 3);
                g.log("【" + killer.getName() + "】击杀反贼，摸 3 张牌");
            } else if (dead.getRole() == Role.LOYAL && killer.getRole() == Role.LORD) {
                List<Card> drop = new ArrayList<>(killer.getHand());
                drop.addAll(killer.getAllEquips());
                drop.addAll(killer.getLiang());
                killer.getHand().clear();
                killer.setWeapon(null);
                killer.setArmor(null);
                killer.setPlusHorse(null);
                killer.setMinusHorse(null);
                killer.setTreasure(null);
                killer.getLiang().clear();
                drop.forEach(c -> toDiscard(g, c));
                g.log("主公误杀忠臣，弃置全部 " + drop.size() + " 张牌："
                        + cardList(drop));
            }
        }

        if (checkWin(g)) return;
        // 斗地主：一名农民阵亡后，另一名存活农民选择摸两张牌或回复 1 点体力
        if (maybeFarmerReward(g, dead)) return;
        if (dead.getSeat() == g.getCurrent()) nextTurn(g);
        g.touch();
    }

    /** 斗地主农民阵亡奖励；返回 true 表示已挂起询问。 */
    private static boolean maybeFarmerReward(Game g, Player dead) {
        if (g == null || !g.isDouDizhu() || dead == null || dead.getRole() != Role.FARMER) {
            return false;
        }
        Player mate = g.getPlayers().stream()
                .filter(p -> p != null && p.isAlive() && p.getHp() > 0
                        && p.getRole() == Role.FARMER && p.getSeat() != dead.getSeat())
                .findFirst().orElse(null);
        if (mate == null) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.FARMER_REWARD);
        pd.setSeat(mate.getSeat());
        pd.setSourceSeat(dead.getSeat());
        pd.setTargetSeat(dead.getSeat());
        pd.setOptions(List.of(0, 1));
        pd.setPrompt("【斗地主】农民【" + dead.getName() + "】阵亡，请选择奖励：摸两张牌，或回复 1 点体力");
        g.setPending(pd);
        g.log("【斗地主】农民【" + dead.getName() + "】阵亡，【" + mate.getName()
                + "】选择摸两张牌或回复 1 点体力");
        g.touch();
        return true;
    }

    /** 回答斗地主农民阵亡奖励。 */
    static void farmerReward(Game g, int seat, boolean draw) {
        Pending pd = g == null ? null : g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FARMER_REWARD || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是斗地主农民阵亡奖励询问");
        }
        Player p = g.playerAt(seat);
        Player dead = g.playerAt(pd.getSourceSeat());
        if (p == null || !p.isAlive()) {
            g.setPending(null);
            g.touch();
            return;
        }
        g.setPending(null);
        boolean deadWasCurrent = dead != null && dead.getSeat() == g.getCurrent();
        if (draw) {
            drawCards(g, p, 2);
            g.log("【斗地主】" + p.getName() + " 选择农民阵亡奖励：摸两张牌");
        } else {
            int old = p.getHp();
            p.setHp(Math.min(p.getMaxHp(), p.getHp() + 1));
            g.log("【斗地主】" + p.getName() + " 选择农民阵亡奖励：回复 1 点体力（"
                    + old + "→" + p.getHp() + "）");
        }
        if (checkWin(g)) return;
        if (deadWasCurrent) nextTurn(g);
        g.touch();
    }

    /** 武魂：死亡时令梦魇标记最多的一名其他角色判定，非桃 / 桃园结义则直接死亡 */
    static void wuhunDeath(Game g, Player dead) {
        List<Player> candidates = g.getPlayers().stream()
                .filter(x -> x.isAlive() && x.getSeat() != dead.getSeat())
                .filter(x -> x.getNightmareMarks() > 0)
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            g.log("【武魂】没有任何其他角色拥有梦魇标记");
            return;
        }
        int max = candidates.stream().mapToInt(Player::getNightmareMarks).max().orElse(0);
        List<Player> top = candidates.stream()
                .filter(x -> x.getNightmareMarks() == max).collect(Collectors.toList());
        Player victim = top.get(RND.nextInt(top.size()));
        g.log("【武魂】" + dead.getName() + " 死亡，拥有最多梦魇标记（" + max + " 枚）的【"
                + victim.getName() + "】进行判定");
        Card judge = performJudge(g, victim, "武魂");
        if (judge.getType() == CardType.TAO || judge.getType() == CardType.TAOYUAN) {
            g.log("【武魂】判定为 " + judge.getType().getCn() + "，【"
                    + victim.getName() + "】逃过一劫");
            return;
        }
        g.log("【武魂】判定不是【桃】或【桃园结义】，【" + victim.getName() + "】直接死亡");
        killPlayer(g, victim, dead);
    }

    /** 弃置一名玩家的所有手牌、装备与判定区牌 */
    static void discardAll(Game g, Player p) {
        List<Card> all = new ArrayList<>(p.getHand());
        all.addAll(p.getAllEquips());
        all.addAll(p.getLiang());
        all.addAll(p.getJudges());
        all.addAll(p.getStars());
        all.addAll(p.getPojunCards());
        all.addAll(p.getChuangCards());
        all.addAll(p.getTianCards());
        p.getHand().clear();
        p.getStars().clear();
        p.getPojunCards().clear();
        p.getChuangCards().clear();
        p.getTianCards().clear();
        p.setWeapon(null);
        p.setArmor(null);
        p.setPlusHorse(null);
        p.setMinusHorse(null);
        p.setTreasure(null);
        p.getLiang().clear();
        p.getJudges().clear();
        all.forEach(c -> toDiscard(g, c));
        if (!all.isEmpty()) {
            g.log("【" + p.getName() + "】弃置全部 " + all.size() + " 张牌："
                    + cardList(all));
        }
    }

    /**
     * 中途退出：弃置所有牌、视为阵亡，其余玩家继续。
     * 房主退出后的房主转让由 RoomService 负责。
     */
    static void quit(Game g, String playerId) {
        quitInternal(g, playerId);
        juejingSettle(g);
    }

    static void quitInternal(Game g, String playerId) {
        Player p = g.getPlayers().stream()
                .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                .findFirst().orElse(null);
        if (p == null || p.isQuit()) return;
        if (g.getStatus() != GameStatus.CHOOSING && g.getStatus() != GameStatus.PLAYING) {
            throw new IllegalArgumentException("当前不能退出对局");
        }

        boolean choosing = g.getStatus() == GameStatus.CHOOSING;
        boolean wasCurrent = g.getCurrent() == p.getSeat();

        // 退出者不再响应任何询问，清空待结算状态避免卡住
        g.setPending(null);
        g.setNullify(null);
        g.setShaQueue(null);
        g.setResumePending(null);
        g.setEndPhaseWaiting(false);
        g.setWuguCards(new ArrayList<>());
        g.setWuguQueue(new ArrayList<>());

        p.setQuit(true);
        p.setAlive(false);
        p.setHp(0);
        String roleCn = p.getRole() == null ? "?" : p.getRole().getCn();
        g.log("🏳️ 【" + p.getName() + "】（" + roleCn + "）中途退出，视为阵亡");
        discardAll(g, p);

        if (choosing) {
            boolean all = g.getPlayers().stream()
                    .filter(Player::isAlive)
                    .allMatch(Player::isGeneralPicked);
            if (all) beginGame(g);
            g.touch();
            return;
        }

        if (checkWin(g)) {
            g.touch();
            return;
        }
        // 退出者是自己回合 / 弃牌阶段被打断时，推进到下一位
        if (wasCurrent || g.getPhase() == Phase.DISCARD) nextTurn(g);
        g.touch();
    }

    static boolean checkWin(Game g) {
        // 斗地主：地主阵亡 → 农民胜；地主必须杀光所有农民才算赢（死一个农民游戏继续）
        if (g.isDouDizhu()) {
            Player dz = g.playerAt(g.getDizhuSeat());
            if (dz != null && !dz.isAlive()) {
                finish(g, "农民");
                return true;
            }
            boolean farmerAlive = g.getPlayers().stream()
                    .anyMatch(p -> p.getRole() == Role.FARMER && p.isAlive());
            if (!farmerAlive) {
                finish(g, "地主 " + (dz == null ? "" : dz.getName()));
                return true;
            }
            return false;
        }
        if (g.isDragonTiger()) {
            long dragons = g.getPlayers().stream()
                    .filter(p -> p.isAlive() && p.getRole() == Role.DRAGON).count();
            long tigers = g.getPlayers().stream()
                    .filter(p -> p.isAlive() && p.getRole() == Role.TIGER).count();
            if (dragons == 0 && tigers == 0) {
                finish(g, "无人（双方同归于尽）");
                return true;
            }
            if (dragons == 0) {
                finish(g, "虎");
                return true;
            }
            if (tigers == 0) {
                finish(g, "龙");
                return true;
            }
            return false;
        }
        Player lord = g.getPlayers().stream()
                .filter(p -> p.getRole() == Role.LORD).findFirst().orElse(null);
        List<Player> alive = g.getPlayers().stream().filter(Player::isAlive).toList();

        // 无主公局（2 人忠臣 vs 反贼）：一方全灭即结束
        if (lord == null) {
            long loyal = alive.stream().filter(p -> p.getRole() == Role.LOYAL).count();
            long rebels = alive.stream().filter(p -> p.getRole() == Role.REBEL).count();
            if (rebels == 0) {
                finish(g, "忠臣");
                return true;
            }
            if (loyal == 0) {
                finish(g, "反贼");
                return true;
            }
            return false;
        }

        boolean lordAlive = lord.isAlive();
        if (!lordAlive) {
            if (alive.size() == 1 && alive.get(0).getRole() == Role.SPY) {
                finish(g, "内奸 " + alive.get(0).getName());
            } else {
                finish(g, "反贼");
            }
            return true;
        }

        long rebels = alive.stream().filter(p -> p.getRole() == Role.REBEL).count();
        long spies = alive.stream().filter(p -> p.getRole() == Role.SPY).count();
        if (rebels == 0 && spies == 0) {
            finish(g, "主公方");
            return true;
        }
        return false;
    }

    static void finish(Game g, String winner) {
        g.setSurrender(null);
        g.getSurrenderDeathSeats().clear();
        g.setStatus(GameStatus.FINISHED);
        g.setWinner(winner);
        g.setPending(null);
        g.setNullify(null);
        g.setShaQueue(null);
        g.setResumePending(null);
        g.setEndPhaseWaiting(false);
        g.log("🏆 游戏结束：" + winner + " 获胜");
        // 斗地主：结算欢乐豆与战绩（静态钩子，单元测试里没有 Spring 上下文时自动跳过）
        com.sgs.account.GameSettlement.onGameFinish(g);
        g.touch();
    }

}
