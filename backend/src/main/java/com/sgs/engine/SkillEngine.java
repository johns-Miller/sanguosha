package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.JudgeEngine.*;
import static com.sgs.engine.DrawPhaseEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;
import static com.sgs.engine.ResponseEngine.*;
import static com.sgs.engine.CombatEngine.*;
import static com.sgs.engine.NewGeneralSkills.*;
import static com.sgs.engine.FourGeneralsSkills.*;

/**
 * 被动 / 触发型技能与群体响应队列：绝境、雄幕、九伐、耀武、连营、鬼道、
 * 天香、霜笳 / 悲愤、巨象、烈刃，以及无懈以外的群体响应续跑。
 */
final class SkillEngine {

    private SkillEngine() {}


    /**
     * 绝境（锁定技）：神·赵云的手牌数始终为 4 张。
     * 多于 4 张时弃置多出来的牌（从最新摸到的开始弃），少于 4 张时摸牌补到 4 张。
     * 在每次操作结算完成后统一收敛，保证任何一次状态同步看到的都是 4 张。
     */
    static void juejingSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.JUEJING)) continue;
            int size = p.getHand().size();
            if (size == 4) continue;
            if (size > 4) {
                List<Card> removed = new ArrayList<>();
                while (p.getHand().size() > 4) {
                    Card c = p.getHand().remove(p.getHand().size() - 1);
                    removed.add(c);
                    toDiscard(g, c);
                }
                g.log("【绝境】" + p.getName() + " 手牌超过 4 张，弃置 "
                        + removed.size() + " 张：" + cardList(removed));
            } else {
                int need = 4 - size;
                for (int i = 0; i < need; i++) p.getHand().add(drawOne(g));
                g.log("【绝境】" + p.getName() + " 手牌不足 4 张，摸 " + need + " 张补至 4 张");
            }
        }
        // 每次操作结算完顺带推进排队中的【遗计】（当前有待响应时它会自己跳过）
        // 小乔【天香】是「受到伤害时」，比遗计 / 刚烈更早，排在排空链最前面
        tianxiangSettle(g);
        yijiSettle(g);
        // 华雄【耀武】：红色【杀】伤害结算完，再问伤害来源二选一
        yaowuSettle(g);
        // 乐·蔡文姬【悲愤】：同一次结算里失去「胡笳」后立刻补偿
        beifenSettle(g);
        // 祝融【烈刃】：杀伤害结算完再逐个询问拼点
        lierenSettle(g);
        // 夏侯惇【刚烈】：伤害结算完再询问是否判定
        ganglieSettle(g);
        // 神·姜维【九伐】：凑满 9 个牌名后询问是否亮牌
        jiufaSettle(g);
        // 武·陆逊【雄幕】：轮开始时的发动询问
        xiongmSettle(g);
        // 陆逊【连营】：先记录手牌快照，发现「失去最后的手牌」就排队询问
        lianyingCheck(g);
        lianyingSettle(g);
        // 势邓艾【屯田】：失去非伤害牌获得蓄力点（先于旧邓艾的快照更新）
        ShiDengAiSkills.checkLoss(g);
        // 神·张角【异兆】：检测因弃置进入弃牌堆的牌
        ZhangJiaoGodSkills.checkLoss(g);
        // 邓艾【屯田】：对比上一次快照，检测回合外失去牌
        DengAiSkills.tuntianCheck(g);
        DengAiSkills.tuntianSettle(g);
        // 夏侯渊【神速】：上一张虚拟【杀】结算完，继续下一张
        shensuSettle(g);
        // 妖·周泰【断脉】：成为非【杀】伤害牌目标后，结算空档再询问
        duanmaiSettle(g);
        // 周泰【奋激】：先补算已选择发动的摸牌，再询问下一次
        fenjiDrawSettle(g);
        fenjiSettle(g);
        // 典韦【强袭】：失去体力进入濒死，救回后继续结算伤害
        qiangxiSettle(g);
        // 张绣【从谏】：多目标锦囊先问交牌，再继续无懈询问
        congjianSettle(g);
        // 界·魏延【狂骨】：伤害结算后询问回血 / 摸牌
        kuangguSettle(g);
        // 荀彧【节命】：伤害结算后询问令谁摸牌
        jiemingSettle(g);
        // 董卓【暴虐】：其他群势力造成伤害后的判定队列
        RebelSkills.baonueSettle(g);
        // 曹丕【放逐】：受伤后的「令一名其他角色摸牌并翻面」队列
        ThreeGeneralsSkills.fangzhuSettle(g);
        // 曹丕【颂威】：魏势力黑色判定牌生效后的询问队列
        ThreeGeneralsSkills.songweiSettle(g);
        // 曹丕【行殇】：阵亡角色的牌等待曹丕决定是否获得
        ThreeGeneralsSkills.xingshangSettle(g);
        // 贾诩【乱武】：上一名角色出完【杀】后，继续询问下一个
        WarlordSkills.settleLuanwu(g);
        // 左慈【新生】：伤害后排队询问是否扩充化身牌堆
        HuaShenSkills.xinshengSettle(g);
        // 族荀采【烈誓】：选项 1 的伤害响应结束后补发另一项询问
        ZuXunCaiSkills.settleDeferred(g);
        // 族荀淑【神君】：先把 X 张神君牌逐张当【杀】使用完
        ZuXunShuSkills.shenjunShaSettle(g);
        // 族荀淑【神君】：使用神君牌后的响应结束，继续弃牌阶段
        ZuXunShuSkills.settle(g);
        // 族荀淑【八龙】：体力首次变化后的锁定技检查
        ZuXunShuSkills.checkBalong(g);
        // 神·张角【天劫】：伤害队列结算完后继续
        ZhangJiaoGodSkills.tianjieSettle(g);
        // 投降：队友减员时刷新表决名单，全票通过后在安全点执行阵营阵亡
        SurrenderEngine.evaluate(g);
        SurrenderEngine.settle(g);
    }

    /** 典韦【强袭】：失去体力进入濒死后，救回来再对目标造成伤害 */
    static void qiangxiSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getQiangxiQueue().isEmpty()) {
            if (g.getPending() != null) return;
            QiangxiCtx ctx = g.getQiangxiQueue().remove(0);
            Player owner = g.playerAt(ctx.getOwnerSeat());
            Player target = g.playerAt(ctx.getTargetSeat());
            if (owner == null || !owner.isAlive()) continue;
            if (target == null || !target.isAlive()) continue;
            g.log("【强袭】" + owner.getName() + " 被救回，继续对【" + target.getName()
                    + "】造成 1 点伤害");
            damage(g, target, 1, owner);
            if (g.getPending() != null) return;
        }
    }

    // ==================== 妖·周泰：不悔 / 断脉 ====================

    /** 把「成为非【杀】伤害牌目标」的妖·周泰加入【断脉】询问队列 */
    static void queueDuanmai(Game g, CardType type, List<Integer> targets) {
        if (g == null || targets == null || targets.isEmpty()) return;
        if (type != CardType.JUEDOU && type != CardType.NANMAN
                && type != CardType.WANJIAN && type != CardType.HUOGONG) {
            return;
        }
        for (Integer s : targets) {
            Player t = g.playerAt(s);
            if (t != null && t.isAlive() && t.hasSkill(Skill.DUANMAI)) {
                g.getDuanmaiQueue().add(t.getSeat());
            }
        }
    }

    /** 推进排队中的【断脉】：当前没有待响应询问时，向妖·周泰弹出选人面板 */
    static void duanmaiSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getDuanmaiQueue().isEmpty()) {
            if (g.getPending() != null) return;
            int seat = g.getDuanmaiQueue().remove(0);
            Player p = g.playerAt(seat);
            int turnKey = g.getRound() * 100 + g.getCurrent();
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.DUANMAI)
                    || p.getDuanmaiUsedTurnKey() == turnKey) {
                continue;
            }
            List<Integer> seats = new ArrayList<>();
            for (Player t : g.getPlayers()) {
                if (t != null && t.isAlive()) seats.add(t.getSeat());
            }
            if (seats.isEmpty()) continue;
            p.setDuanmaiUsedTurnKey(turnKey);
            Pending pd = new Pending();
            pd.setType(Pending.Type.DUANMAI);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setSeatOptions(seats);
            pd.setPrompt("【断脉】：请指定一名角色，令其在其下回合不能成为【桃】或【桃园结义】的目标");
            g.setPending(pd);
            g.log("【断脉】询问【" + p.getName() + "】要指定哪名角色（本回合限一次）");
            g.touch();
            return;
        }
    }

    /** 妖·周泰【断脉】选择目标；targetSeat 为 null / -1 表示放弃 */
    static void duanmai(Game g, int seat, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.DUANMAI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【断脉】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (targetSeat == null || targetSeat < 0) {
            g.log("【断脉】" + p.getName() + " 放弃指定角色");
            g.touch();
            juejingSettle(g);
            return;
        }
        if (!pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【断脉】请选择一名存活角色");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");
        target.setDuanmaiArmed(true);
        g.log("【断脉】" + p.getName() + " 指定【" + target.getName()
                + "】：其下回合不能成为【桃】或【桃园结义】的目标");
        g.touch();
        juejingSettle(g);
    }

    // ==================== 周泰：不屈 / 奋激 ====================

    /**
     * 周泰【奋激】：记录一次「手牌被其他角色弃置 / 获得」。
     * 同一时点只可能有一名周泰，直接入队，结算空档再询问。
     */
    static void fenjiTrigger(Game g, Player victim, Player source, String reason) {
        if (g == null || !g.isPlaying() || victim == null || source == null) return;
        if (!victim.isAlive() || !source.isAlive()) return;
        if (victim.getSeat() == source.getSeat()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.FENJI)) continue;
            FenjiCtx ctx = new FenjiCtx();
            ctx.setOwnerSeat(p.getSeat());
            ctx.setVictimSeat(victim.getSeat());
            ctx.setSourceSeat(source.getSeat());
            ctx.setReason(reason);
            g.getFenjiQueue().add(ctx);
            return;
        }
    }

    /** 推进排队中的【奋激】：当前没有待响应询问时，向周泰弹出是否发动的面板 */
    static void fenjiSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getFenjiQueue().isEmpty()) {
            if (g.getPending() != null) return;
            FenjiCtx ctx = g.getFenjiQueue().remove(0);
            Player owner = g.playerAt(ctx.getOwnerSeat());
            Player victim = g.playerAt(ctx.getVictimSeat());
            Player source = g.playerAt(ctx.getSourceSeat());
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.FENJI)
                    || victim == null || !victim.isAlive()
                    || source == null || !source.isAlive()) {
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.FENJI);
            pd.setSeat(owner.getSeat());
            pd.setSourceSeat(source.getSeat());
            pd.setTargetSeat(victim.getSeat());
            pd.setPrompt("【奋激】：【" + victim.getName() + "】的手牌被【" + source.getName()
                    + "】" + (ctx.getReason() == null ? "弃置 / 获得" : ctx.getReason())
                    + "。是否失去 1 点体力，令【" + victim.getName() + "】摸两张牌？");
            g.setPending(pd);
            g.log("【奋激】询问【" + owner.getName() + "】是否失去 1 点体力，令【"
                    + victim.getName() + "】摸两张牌");
            g.touch();
            return;
        }
    }

    /** 周泰【奋激】：是否发动 */
    static void fenji(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FENJI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【奋激】的询问");
        }
        Player owner = g.playerAt(seat);
        Player victim = g.playerAt(pd.getTargetSeat());
        g.setPending(null);
        if (!active) {
            g.log("【奋激】" + (owner == null ? "?" : owner.getName()) + " 不发动");
            g.touch();
            juejingSettle(g);
            return;
        }
        if (owner == null || !owner.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (victim == null || !victim.isAlive()) {
            g.log("【奋激】手牌被弃置的角色已不在场，效果结束");
            g.touch();
            juejingSettle(g);
            return;
        }

        owner.setHp(owner.getHp() - 1);
        g.log("【奋激】" + owner.getName() + " 失去 1 点体力（当前 " + owner.getHp()
                + "/" + owner.getMaxHp() + "），令【" + victim.getName() + "】摸两张牌");

        if (owner.getHp() <= 0) {
            FenjiCtx draw = new FenjiCtx();
            draw.setOwnerSeat(owner.getSeat());
            draw.setVictimSeat(victim.getSeat());
            draw.setReason("奋激");
            g.getFenjiDrawQueue().add(draw);
            enterDying(g, owner, null);
            if (g.getPending() == null && owner.isAlive()) {
                fenjiDrawSettle(g);
                juejingSettle(g);
            }
            g.touch();
            return;
        }

        drawCards(g, victim, 2);
        g.touch();
        juejingSettle(g);
    }

    /** 【奋激】失去体力进入濒死时，救回来后再让受害者摸牌 */
    static void fenjiDrawSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getFenjiDrawQueue().isEmpty()) {
            if (g.getPending() != null) return;
            FenjiCtx ctx = g.getFenjiDrawQueue().remove(0);
            Player owner = g.playerAt(ctx.getOwnerSeat());
            Player victim = g.playerAt(ctx.getVictimSeat());
            if (owner == null || !owner.isAlive()) continue;
            if (victim == null || !victim.isAlive()) continue;
            drawCards(g, victim, 2);
            g.log("【奋激】" + owner.getName() + " 被救回，【" + victim.getName()
                    + "】补摸两张牌");
        }
    }

    // ==================== 武·陆逊：雄幕 / 彰才 / 儒贤 ====================

    /** 轮开始：收集本轮尚未触发【雄幕】的武·陆逊，逐个询问；返回 true 表示已挂起等待操作 */
    static boolean startXiongmRound(Game g) {
        g.getXiongmQueue().clear();
        for (Player p : g.getPlayers()) {
            if (p != null && p.isAlive() && p.hasSkill(Skill.XIONGMU)
                    && p.getXiongmRound() != g.getRound()) {
                p.setXiongmRound(g.getRound());
                g.getXiongmQueue().add(p.getSeat());
            }
        }
        if (g.getXiongmQueue().isEmpty()) return false;
        g.setRoundStartSeat(g.getCurrent());
        askXiongmStart(g);
        return true;
    }

    static void askXiongmStart(Game g) {
        while (!g.getXiongmQueue().isEmpty()) {
            int seat = g.getXiongmQueue().remove(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.XIONGMU)) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.XIONGMU_START);
            pd.setSeat(seat);
            pd.setSourceSeat(seat);
            pd.setOptions(new ArrayList<>(List.of(1, 0)));
            pd.setPrompt("【雄幕】：是否将手牌摸至体力上限（" + p.getMaxHp()
                    + "），然后可将任意张牌随机置入牌堆并换取等量点数为 8 的牌？");
            g.setPending(pd);
            g.touch();
            return;
        }
        finishXiongmRound(g);
    }

    /** 雄幕是否发动；发动后先摸至体力上限，再选择要洗回牌堆的牌 */
    static void xiongmStart(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.XIONGMU_START || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【雄幕】的发动询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (!active) {
            g.log("【雄幕】" + p.getName() + " 不发动");
            askXiongmStart(g);
            return;
        }
        int before = p.getHand().size();
        while (p.getHand().size() < p.getMaxHp()) p.getHand().add(drawOne(g));
        g.log("【雄幕】" + p.getName() + " 将手牌摸至体力上限 " + p.getMaxHp()
                + "（" + before + " → " + p.getHand().size() + "）");
        if (p.getHand().isEmpty()) {
            askXiongmStart(g);
            return;
        }
        Pending put = new Pending();
        put.setType(Pending.Type.XIONGMU_PUT);
        put.setSeat(seat);
        put.setSourceSeat(seat);
        put.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        put.setMinNeed(0);
        put.setMaxNeed(p.getHand().size());
        put.setPrompt("【雄幕】：选择任意张手牌随机置入牌堆，然后从牌堆 / 弃牌堆获得等量点数为 8 的牌"
                + "（可不选，直接跳过）");
        g.setPending(put);
        g.touch();
    }

    /** 雄幕换牌：选中的手牌随机洗回牌堆，再从弃牌堆 / 牌堆获得等量 8 点牌 */
    static void xiongmPut(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.XIONGMU_PUT || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【雄幕】的换牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        List<Card> put = new ArrayList<>();
        if (cardIds != null) {
            for (Integer id : cardIds) {
                if (put.stream().anyMatch(c -> c.getId() == id)) {
                    throw new IllegalArgumentException("不能重复选择同一张牌");
                }
                put.add(findInHand(p, id));
            }
        }
        g.setPending(null);
        for (Card c : put) {
            p.getHand().remove(c);
            c.setAsType(null);
            c.setHujia(false);        // 离开手牌后不再是「胡笳」
            c.setNoHandLimit(false);  // 也不再享受雄幕的手牌上限豁免
            int pos = g.getDeck().size() <= 1 ? g.getDeck().size() : RND.nextInt(g.getDeck().size() + 1);
            g.getDeck().add(pos, c);
        }
        if (!put.isEmpty()) {
            g.log("【雄幕】" + p.getName() + " 将 " + put.size() + " 张手牌随机置入牌堆："
                    + cardList(put));
        }
        int want = put.size();
        List<Card> gained = new ArrayList<>();
        // 先从弃牌堆找 8 点牌，再从牌堆顶往下找
        for (int i = 0; i < g.getDiscard().size() && gained.size() < want; ) {
            Card c = g.getDiscard().get(i);
            if (c.getPoint() == 8) {
                g.getDiscard().remove(i);
                gained.add(c);
            } else {
                i++;
            }
        }
        for (int i = 0; i < g.getDeck().size() && gained.size() < want; ) {
            Card c = g.getDeck().get(i);
            if (c.getPoint() == 8) {
                g.getDeck().remove(i);
                gained.add(c);
            } else {
                i++;
            }
        }
        for (Card c : gained) {
            c.setNoHandLimit(true);
            p.getHand().add(c);
        }
        if (want > 0) {
            g.log("【雄幕】" + p.getName() + " 获得 " + gained.size() + " 张点数为 8 的牌"
                    + (gained.size() < want ? "（牌堆与弃牌堆中不足 " + want + " 张）" : "")
                    + (gained.isEmpty() ? "" : "：" + cardList(gained))
                    + "，这些牌不计入手牌上限");
        }
        askXiongmStart(g);
    }

    /** 雄幕队列推进：还有陆逊就继续问，否则开始被挂起的回合 */
    static void xiongmSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        if (!g.getXiongmQueue().isEmpty()) {
            askXiongmStart(g);
            return;
        }
        if (g.getRoundStartSeat() >= 0) {
            int seat = g.getRoundStartSeat();
            g.setRoundStartSeat(-1);
            Player p = g.playerAt(seat);
            if (p != null && p.isAlive()) {
                beginTurn(g);
            } else {
                nextTurn(g);
            }
        }
    }

    static void finishXiongmRound(Game g) {
        if (g.getRoundStartSeat() >= 0) {
            int seat = g.getRoundStartSeat();
            g.setRoundStartSeat(-1);
            Player p = g.playerAt(seat);
            if (p != null && p.isAlive()) beginTurn(g);
            else nextTurn(g);
        }
    }

    // ==================== 神·姜维：九伐 ====================

    /** 【九伐】结算入口：有 9 个牌名且当前没有其他询问时，询问是否亮出牌堆顶九张 */
    static void jiufaSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        Player owner = g.getPlayers().stream()
                .filter(p -> p != null && p.isAlive() && p.isJiufaPending()
                        && p.hasSkill(Skill.JIUFA))
                .findFirst().orElse(null);
        if (owner == null) return;
        Pending pd = new Pending();
        pd.setType(Pending.Type.JIUFA_START);
        pd.setSeat(owner.getSeat());
        pd.setSourceSeat(owner.getSeat());
        pd.setOptions(new ArrayList<>(List.of(1, 0)));
        pd.setPrompt("【九伐】：你已使用 / 打出 9 个不同牌名，是否亮出牌堆顶九张牌？");
        g.setPending(pd);
        g.touch();
    }

    /** 是否发动【九伐】 */
    static void jiufaStart(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIUFA_START || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【九伐】的发动询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        p.setJiufaPending(false);
        if (!active) {
            p.getJiufaNames().clear();
            g.log("【九伐】" + p.getName() + " 放弃发动，牌名计数重新开始");
            g.touch();
            return;
        }
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < 9; i++) cards.add(drawOne(g));
        g.setJiufaCards(cards);
        g.log("【九伐】" + p.getName() + " 亮出牌堆顶九张牌：" + cardList(cards));
        askJiufaPick(g, p);
    }

    /** 在当前亮出的九张里，挑出「点数重复」的牌，逐组询问获取；其余置入弃牌堆 */
    static void askJiufaPick(Game g, Player p) {
        List<Card> cards = g.getJiufaCards();
        java.util.Map<Integer, List<Card>> byPoint = new java.util.LinkedHashMap<>();
        for (Card c : cards) {
            byPoint.computeIfAbsent(c.getPoint(), k -> new ArrayList<>()).add(c);
        }
        List<Integer> options = new ArrayList<>();
        for (List<Card> group : byPoint.values()) {
            if (group.size() >= 2) {
                group.forEach(c -> options.add(c.getId()));
            }
        }
        if (options.isEmpty()) {
            List<Card> rest = new ArrayList<>(cards);
            g.getJiufaCards().clear();
            rest.forEach(c -> toDiscard(g, c));
            g.log("【九伐】没有点数重复的牌，亮出的牌全部置入弃牌堆");
            g.setPending(null);
            g.touch();
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.JIUFA_PICK);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setOptions(options);
        pd.setRevealedCards(new ArrayList<>(cards));
        pd.setPrompt("【九伐】：选择一张点数重复的牌获得（同点数的其余牌置入弃牌堆）");
        g.setPending(pd);
        g.touch();
    }

    /** 【九伐】选牌：获得所选牌，同点数的其他牌进弃牌堆，再询问下一组 */
    static void jiufaPick(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIUFA_PICK || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【九伐】的选牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (cardId == null) {
            // 放弃剩余的所有选牌，亮出的牌全部进弃牌堆
            List<Card> rest = new ArrayList<>(g.getJiufaCards());
            g.getJiufaCards().clear();
            rest.forEach(c -> toDiscard(g, c));
            g.setPending(null);
            g.log("【九伐】" + p.getName() + " 放弃剩余的选牌");
            g.touch();
            return;
        }
        Card chosen = g.getJiufaCards().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("亮出的牌中没有这张牌"));
        List<Card> samePoint = g.getJiufaCards().stream()
                .filter(c -> c.getPoint() == chosen.getPoint()).collect(Collectors.toList());
        g.getJiufaCards().removeAll(samePoint);
        p.getHand().add(chosen);
        samePoint.remove(chosen);
        samePoint.forEach(c -> toDiscard(g, c));
        g.log("【九伐】" + p.getName() + " 获得 " + chosen.getDisplayName()
                + "（" + chosen.getLabel() + "），同点数的其他 "
                + samePoint.size() + " 张牌置入弃牌堆");
        g.setPending(null);
        askJiufaPick(g, p);
    }

    // ==================== 华雄：耀武 ====================

    /**
     * 华雄【耀武】：红色【杀】对华雄造成伤害后，伤害来源选择「回复 1 点体力」或「摸 1 张牌」。
     * 与遗计、刚烈一样先排队，等这次伤害链结算完再弹窗。
     */
    static void yaowuSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        while (!g.getYaowuQueue().isEmpty()) {
            YaowuCtx ctx = g.getYaowuQueue().remove(0);
            Player src = g.playerAt(ctx.getSourceSeat());
            if (src == null || !src.isAlive()) continue;
            Player hx = g.playerAt(ctx.getTargetSeat());
            boolean canHeal = src.getHp() < src.getMaxHp();
            Pending pd = new Pending();
            pd.setType(Pending.Type.YAOWU);
            pd.setSeat(src.getSeat());
            pd.setSourceSeat(src.getSeat());
            pd.setTargetSeat(hx == null ? -1 : hx.getSeat());
            pd.setOptions(new ArrayList<>(canHeal ? List.of(1, 2) : List.of(2)));
            pd.setPrompt("【耀武】：你用红色【杀】对【" + (hx == null ? "华雄" : hx.getName())
                    + "】造成伤害，请选择：1. 回复 1 点体力；2. 摸 1 张牌"
                    + (canHeal ? "" : "（你未受伤，只能摸牌）"));
            g.setPending(pd);
            g.log("【耀武】" + src.getName() + " 使用红色【杀】对【"
                    + (hx == null ? "华雄" : hx.getName()) + "】造成伤害，需选择回复体力或摸牌");
            g.touch();
            return;
        }
    }

    /** 【耀武】的二选一：1 = 回复 1 点体力（未受伤时改为摸牌），2 = 摸 1 张牌 */
    static void yaowu(Game g, int seat, Integer option) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.YAOWU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【耀武】的选择询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (option == null || (option != 1 && option != 2)) {
            throw new IllegalArgumentException("【耀武】请选择 1（回复 1 点体力）或 2（摸 1 张牌）");
        }
        g.setPending(null);
        if (option == 1 && p.getHp() < p.getMaxHp()) {
            p.setHp(p.getHp() + 1);
            g.log("【耀武】" + p.getName() + " 选择回复 1 点体力：" + p.getHp() + "/" + p.getMaxHp());
        } else {
            drawCards(g, p, 1);
            g.log("【耀武】" + p.getName() + " 选择摸 1 张牌"
                    + (option == 1 ? "（体力已满，改为摸牌）" : ""));
        }
        skillActivated(g, p, Skill.YAOWU);
        juejingSettle(g);
        g.touch();
    }

    // ==================== 陆逊：谦逊 / 连营 ====================

    /**
     * 【连营】：手牌列表（Player.Hand）把牌移出去并清空时会给玩家打标，
     * 这里把标记转成一次排队（不管丢完之后有没有立刻补牌），
     * 后续由 {@link #lianyingSettle(Game)} 逐个询问。
     */
    static void lianyingCheck(Game g) {
        if (g == null || !g.isPlaying()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.hasSkill(Skill.LIANYING) || !p.isHandEmptied()) continue;
            p.setHandEmptied(false);
            if (!p.isAlive()) continue;
            p.setLianyingPending(p.getLianyingPending() + 1);
        }
    }

    /** 结算排队中的【连营】：询问陆逊是否摸一张牌 */
    static void lianyingSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.LIANYING)) continue;
            if (p.getLianyingPending() <= 0) continue;
            p.setLianyingPending(p.getLianyingPending() - 1);
            Pending pd = new Pending();
            pd.setType(Pending.Type.LIANYING);
            pd.setSeat(p.getSeat());
            pd.setPrompt("【连营】：你失去了最后的手牌，是否摸一张牌？");
            g.setPending(pd);
            g.log("【连营】" + p.getName() + " 失去了最后的手牌，询问是否摸一张牌");
            g.touch();
            return;
        }
    }

    /** 【连营】：陆逊选择是否摸一张牌 */
    static void lianying(Game g, int seat, Boolean active) {
        if (g == null || !g.isPlaying()) throw new IllegalArgumentException("游戏未在进行中");
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LIANYING || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【连营】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家不存在");
        g.setPending(null);
        if (Boolean.TRUE.equals(active)) {
            Card c = drawOne(g);
            p.getHand().add(c);
            g.log("【连营】" + p.getName() + " 摸一张牌：" + c.getLabel());
            skillActivated(g, p, Skill.LIANYING);
        } else {
            g.log("【连营】" + p.getName() + " 放弃摸牌");
        }
        juejingSettle(g);
        g.touch();
    }

    // ==================== 张角：鬼道 / 黄天 / 雷击 ====================

    /**
     * 【鬼道】：打出一张黑色牌替换判定牌；cardId = null 表示放弃。
     * 替换后由 resumeJudge 按挂起的上下文继续原来的结算。
     */
    /** 诸葛亮【观星】：调整牌堆顶 X 张牌的顺序 */
    static void guanxing(Game g, int seat, List<Integer> topOrder, List<Integer> bottomOrder) {
        skillActivated(g, g.playerAt(seat), Skill.GUANXING);
        JudgeEngine.resolveGuanxing(g, seat, topOrder, bottomOrder);
        juejingSettle(g);
    }

    /** 大乔【流离】：弃一张牌，把【杀】转移给攻击范围内的其他角色 */
    static void liuli(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LIULI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【流离】的询问");
        }
        Player dq = g.playerAt(seat);
        if (dq == null || !dq.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        Player source = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;

        if (cardId == null) {
            g.setPending(null);
            g.log("【流离】" + dq.getName() + " 放弃转移【杀】");
            shaDefenseBody(g, source, dq, pd.getSourceCard(),
                    pd.getQueue(), pd.getShaType(), pd.getShaBonus());
            g.touch();
            shensuSettle(g);
            return;
        }
        if (targetSeat == null) throw new IllegalArgumentException("【流离】请选择一名其他角色");
        Player newTarget = g.playerAt(targetSeat);
        if (newTarget == null || !newTarget.isAlive()) throw new IllegalArgumentException("目标不存在");
        List<Integer> allowed = pd.getSeatOptions() == null
                ? new ArrayList<>() : pd.getSeatOptions();
        if (!allowed.contains(targetSeat)) {
            throw new IllegalArgumentException("【流离】只能把【杀】转移给你攻击范围内的其他角色");
        }
        if (cannotBeShaTarget(newTarget)) {
            throw new IllegalArgumentException("【" + newTarget.getName() + "】不悔：不能成为【杀】的目标");
        }
        Card card = dq.getHand().stream().filter(c -> c.getId() == cardId).findFirst().orElse(null);
        boolean inHand = card != null;
        if (card == null) {
            card = dq.getAllEquips().stream().filter(c -> c.getId() == cardId)
                    .findFirst().orElse(null);
        }
        if (card == null) throw new IllegalArgumentException("手牌或装备里没有这张牌");
        if (inHand) removeFromHand(dq, card);
        else takeVisibleCard(g, dq, card.getId());
        toDiscard(g, card);
        g.setPending(null);
        g.log("【流离】" + dq.getName() + " 弃置 " + card.getType().getCn() + "（" + card.getLabel()
                + "），把【" + pd.getShaType().getCn() + "】转移给【" + newTarget.getName() + "】");
        skillActivated(g, dq, Skill.LIULI);
        shaDefense(g, source, newTarget, pd.getSourceCard(),
                pd.getQueue(), pd.getShaType(), pd.getShaBonus());
        g.touch();
        shensuSettle(g);
    }

    // ==================== 小乔：天香（受到伤害时，手动二选一） ====================

    /**
     * 推进排队中的【天香】：当前没有任何待响应询问时，向小乔弹出「弃哪张红桃 + 转移给谁」面板。
     * 伤害在 damageInternal 里已被寄存（暂不扣血、不进濒死），这里只负责把询问弹出来。
     */
    static void tianxiangSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getTianxiangQueue().isEmpty()) {
            if (g.getPending() != null || g.getTianxiangAsk() != null) return;
            TianxiangCtx ctx = g.getTianxiangQueue().remove(0);
            Player t = g.playerAt(ctx.getTargetSeat());
            Player src = ctx.getSourceSeat() >= 0 ? g.playerAt(ctx.getSourceSeat()) : null;
            List<Card> hearts = t == null ? List.of() : tianxiangHearts(t);
            List<Integer> seats = t == null ? List.of() : otherAliveSeats(g, t.getSeat());
            if (t == null || !t.isAlive() || !t.hasSkill(Skill.TIANXIANG)
                    || src == null || !src.isAlive() || hearts.isEmpty() || seats.isEmpty()) {
                // 已经不具备发动条件（阵亡 / 红桃牌被打出 / 没有可选目标）：这次伤害照常结算
                applyParkedDamage(g, ctx);
                continue;
            }
            g.setTianxiangAsk(ctx);
            Pending pd = new Pending();
            pd.setType(Pending.Type.TIANXIANG);
            pd.setSeat(t.getSeat());
            pd.setSourceSeat(src.getSeat());
            pd.setTargetSeat(t.getSeat());
            pd.setCauseCard(ctx.getCause());
            pd.setOptions(hearts.stream().map(Card::getId).collect(Collectors.toList()));
            pd.setSeatOptions(new ArrayList<>(seats));
            pd.setPrompt("【天香】：你即将受到 " + ctx.getAmount() + " 点伤害，可弃置一张红桃手牌防止此伤害，"
                    + "并把这次伤害转移给一名其他角色");
            g.setPending(pd);
            g.log("【天香】询问 " + t.getName() + " 是否弃置红桃手牌转移这 " + ctx.getAmount() + " 点伤害");
            g.touch();
            return;
        }
    }

    /** 补算一笔被天香寄存的伤害（放弃天香 / 无法发动时） */
    static void applyParkedDamage(Game g, TianxiangCtx ctx) {
        Player t = g.playerAt(ctx.getTargetSeat());
        Player src = ctx.getSourceSeat() >= 0 ? g.playerAt(ctx.getSourceSeat()) : null;
        if (t == null || !t.isAlive()) return;
        g.setTianxiangApplying(true);
        try {
            List<Player> dying = new ArrayList<>();
            damageInternal(g, t, ctx.getAmount(), src, ctx.isAllowTransfer(), ctx.getElement(),
                    ctx.isIgnoreArmor(), ctx.getCause(), ctx.isCanSpread(), dying);
            settleDying(g, dying, src);
        } finally {
            g.setTianxiangApplying(false);
        }
        yijiSettle(g);
    }

    /**
     * 【天香】第一步：选择要弃置的红桃手牌与转移目标。
     *
     * @param cardId     要弃置的红桃手牌（红颜下黑桃同样视为红桃）；传 null 表示放弃天香，这次伤害照常结算
     * @param targetSeat 转移目标座位，必须在天香询问的 seatOptions 里
     */
    static void tianxiang(Game g, int seat, Integer cardId, Integer targetSeat) {
        tianxiangInternal(g, seat, cardId, targetSeat);
        if (cardId != null && targetSeat != null) {
            skillActivated(g, g.playerAt(seat), Skill.TIANXIANG);
        }
        juejingSettle(g);
    }

    static void tianxiangInternal(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TIANXIANG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【天香】的询问");
        }
        TianxiangCtx ctx = g.getTianxiangAsk();
        Player t = g.playerAt(seat);
        if (ctx == null || t == null || !t.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        Player src = ctx.getSourceSeat() >= 0 ? g.playerAt(ctx.getSourceSeat()) : null;

        if (cardId == null) {
            g.setPending(null);
            g.setTianxiangAsk(null);
            g.log("【天香】" + t.getName() + " 放弃转移，这 " + ctx.getAmount() + " 点伤害照常结算");
            applyParkedDamage(g, ctx);
            resumeAfterTianxiang(g);
            return;
        }
        if (targetSeat == null) throw new IllegalArgumentException("【天香】请选择一名其他角色");
        Card heart = t.getHand().stream().filter(c -> c.getId() == cardId).findFirst().orElse(null);
        if (heart == null) throw new IllegalArgumentException("手牌里没有这张牌");
        if (suitOf(t, heart) != Suit.HEART) {
            throw new IllegalArgumentException("【天香】只能弃置红桃手牌（红颜下黑桃视为红桃）");
        }
        Player pick = g.playerAt(targetSeat);
        List<Integer> allowed = pd.getSeatOptions() == null
                ? new ArrayList<>() : pd.getSeatOptions();
        if (pick == null || !pick.isAlive() || !allowed.contains(targetSeat)) {
            throw new IllegalArgumentException("【天香】只能转移给一名其他存活角色");
        }
        removeFromHand(t, heart);
        ctx.setHeart(heart);
        ctx.setPickSeat(targetSeat);

        g.log("【天香】" + t.getName() + " 弃置 " + heart.getLabel() + "（红桃），防止这 "
                + ctx.getAmount() + " 点伤害，转移给【" + pick.getName() + "】");
        Pending np = new Pending();
        np.setType(Pending.Type.TIANXIANG_CHOICE);
        np.setSeat(seat);
        np.setSourceSeat(src == null ? -1 : src.getSeat());
        np.setTargetSeat(targetSeat);
        np.setCauseCard(heart);
        String who = src == null || src == pick ? "" : "【" + src.getName() + "】";
        np.setPrompt("【天香】二选一：选项一 = 令【" + pick.getName() + "】受到" + who
                + "造成的 1 点伤害，再摸 X 张牌（X 为其已损失体力且至多 5）；"
                + "选项二 = 令【" + pick.getName() + "】失去 1 点体力，然后其获得你弃置的牌");
        g.setPending(np);
        g.touch();
    }

    /** 【天香】第二步：二选一 */
    static void tianxiangChoice(Game g, int seat, Integer option) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TIANXIANG_CHOICE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【天香】的二选一询问");
        }
        if (option == null || (option != 1 && option != 2)) {
            throw new IllegalArgumentException("请选择选项一或选项二");
        }
        TianxiangCtx ctx = g.getTianxiangAsk();
        Player t = g.playerAt(seat);
        if (ctx == null || ctx.getHeart() == null || t == null) {
            throw new IllegalArgumentException("玩家状态异常");
        }
        Player pick = g.playerAt(ctx.getPickSeat());
        Player src = ctx.getSourceSeat() >= 0 ? g.playerAt(ctx.getSourceSeat()) : null;
        if (pick == null || !pick.isAlive()) {
            g.setPending(null);
            g.setTianxiangAsk(null);
            toDiscard(g, ctx.getHeart());
            g.log("【天香】目标已不在场上，弃置的牌进入弃牌堆");
            resumeAfterTianxiang(g);
            return;
        }
        g.setPending(null);
        g.setTianxiangAsk(null);
        Card heart = ctx.getHeart();

        if (option == 1) {
            toDiscard(g, heart);
            g.log("【天香】选项一：令【" + pick.getName() + "】受到 1 点伤害，然后摸 X 张牌");
            List<Player> dying = new ArrayList<>();
            g.setTianxiangApplying(true);
            try {
                damageInternal(g, pick, 1, src, false, null, false, ctx.getCause(), false, dying);
                if (pick.isAlive()) {
                    int x = Math.min(5, Math.max(0, pick.getMaxHp() - pick.getHp()));
                    if (x > 0) {
                        drawCards(g, pick, x);
                        g.log("【天香】" + pick.getName() + " 已损失 " + x + " 点体力，摸 " + x + " 张牌");
                    }
                }
                settleDying(g, dying, src);
            } finally {
                g.setTianxiangApplying(false);
            }
        } else {
            g.log("【天香】选项二：令【" + pick.getName() + "】失去 1 点体力，然后其获得弃置的牌");
            List<Player> dying = new ArrayList<>();
            pick.setHp(pick.getHp() - 1);
            g.log("【" + pick.getName() + "】失去 1 点体力，体力 "
                    + Math.max(0, pick.getHp()) + "/" + pick.getMaxHp());
            heart.setAsType(null);
            pick.getHand().add(heart);
            g.log("【天香】" + pick.getName() + " 获得 " + heart.getLabel());
            if (pick.getHp() <= 0) dying.add(pick);
            settleDying(g, dying, src);
        }
        yijiSettle(g);
        resumeAfterTianxiang(g);
        g.touch();
    }

    /** 天香答完后恢复被打断的群体响应 / 多目标杀流程 */
    static void resumeAfterTianxiang(Game g) {
        if (!g.isPlaying()) return;
        if (g.getPending() != null) return;
        ShaQueue sq = g.getShaQueue();
        if (sq != null) {
            g.setShaQueue(null);
            nextShaTarget(g, g.playerAt(sq.getSourceSeat()), sq.getShaCard(), sq.getRest(),
                    sq.getShaType(), sq.getShaBonus());
            g.touch();
            return;
        }
        Pending r = g.getResumePending();
        g.setResumePending(null);
        if (r != null) {
            advanceQueue(g, r);
            g.touch();
            return;
        }
        tianxiangSettle(g);
        // 神速的虚拟【杀】被天香打断后继续
        shensuSettle(g);
    }

    static void guidao(Game g, int seat, Integer cardId) {
        guidaoInternal(g, seat, cardId);
        if (cardId != null) skillActivated(g, g.playerAt(seat), Skill.GUIDAO);
        juejingSettle(g);
    }

    static void guidaoInternal(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GUIDAO || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【鬼道】的询问");
        }
        Player zj = g.playerAt(seat);
        if (zj == null || !zj.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        Card original = g.getJudgePendingCard();
        if (original == null) throw new IllegalArgumentException("判定牌状态异常");

        boolean guidao = zj.hasSkill(Skill.GUIDAO);
        String skillCn = guidao ? "鬼道" : "鬼才";
        Card replace = null;
        if (cardId != null) {
            replace = zj.getHand().stream().filter(x -> x.getId() == cardId).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("手牌里没有这张牌"));
            if (guidao && (replace.getSuit() == null || replace.getSuit().isRed())) {
                throw new IllegalArgumentException("【鬼道】只能打出黑色牌");
            }
        }

        g.setPending(null);
        if (replace != null) {
            if (EngineUtils.isHandLocked(g, zj)) {
                throw new IllegalArgumentException("【雄乱】：你本回合不能使用或打出手牌");
            }
            zj.getHand().remove(replace);
            g.log("【" + skillCn + "】" + zj.getName() + " 打出 " + replace.getType().getCn() + " "
                    + replace.getLabel() + " 替换判定牌（原判定牌 " + original.getLabel() + "）");
            toDiscard(g, original);
            g.setJudgePendingCard(replace);
        } else {
            g.log("【" + skillCn + "】" + zj.getName() + " 放弃替换判定牌");
        }
        resumeJudge(g);
        g.touch();
    }

    /** 鬼道结算完：最终判定牌生效，并按挂起的上下文继续 */
    static void resumeJudge(Game g) {
        JudgeResume r = g.getJudgeResume();
        g.setJudgeResume(null);
        Card card = g.getJudgePendingCard();
        g.setJudgePendingCard(null);
        if (r == null || card == null) return;
        Player owner = g.playerAt(r.getOwnerSeat());
        if (owner == null) return;
        // 还有下一个鬼道 / 鬼才要问：继续挂起
        Card next = askJudgeReplacer(g, owner, r.getReason(), card, r);
        if (next == null) {
            g.setJudgeResume(r);
            return;
        }
        Card result = finishJudge(g, owner, next, r.getReason());
        switch (r.getKind()) {
            case PHASE -> {
                judgeApply(g, owner, r.getDelayed(), result);
                judgeLoop(g, owner, r.getRemaining() == null ? new ArrayList<>() : r.getRemaining());
            }
            case TIEJI -> afterTiejiJudge(g, r, result);
            case BAGUA -> afterBaguaJudge(g, r, result);
            case GANGLIE -> afterGanglieJudge(g, owner, g.playerAt(r.getSourceSeat()), result);
            case LEIJI -> afterLeijiJudge(g, owner, r.getTargetSeat(), result);
            case LUOSHEN -> luoshenApply(g, owner, result);
            case SHUANGXIONG -> RebelSkills.afterShuangxiongJudge(g, owner, result);
            case BAONUE -> RebelSkills.afterBaonueJudge(g, owner,
                    g.playerAt(r.getTargetSeat()), result);
            case TUNTIAN -> DengAiSkills.afterTuntianJudge(g, owner, result);
        }
    }

    /** 构造一张【闪】的雷击续跑上下文 */
    static LeijiState leijiShaState(Player zj, Player source, Card shaCard,
                                            List<Integer> rest, CardType shaType, int shaBonus,
                                            LeijiState.Kind kind) {
        LeijiState st = new LeijiState();
        st.setKind(kind);
        st.setZhangjiaoSeat(zj.getSeat());
        st.setSourceSeat(source == null ? -1 : source.getSeat());
        st.setShaTargetSeat(zj.getSeat());
        st.setShaCard(shaCard);
        st.setRest(new ArrayList<>(rest == null ? List.of() : rest));
        st.setShaType(shaType);
        st.setShaBonus(shaBonus);
        return st;
    }

    /** 【雷击】：张角使用 / 打出【闪】后，询问是否令一名其他角色判定；返回 true 表示已挂起 */
    static boolean maybeLeiji(Game g, Player zj, LeijiState st) {
        if (zj == null || !zj.isAlive() || !zj.hasSkill(Skill.LEIJI)) return false;
        if (otherAliveSeats(g, zj.getSeat()).isEmpty()) return false;
        st.setZhangjiaoSeat(zj.getSeat());
        g.setLeijiState(st);
        Pending pd = new Pending();
        pd.setType(Pending.Type.LEIJI);
        pd.setSeat(zj.getSeat());
        pd.setSourceSeat(st.getSourceSeat());
        pd.setPrompt("【雷击】：你使用 / 打出了【闪】，是否令一名其他角色进行判定？"
                + "黑桃：你对其造成 2 点雷电伤害；梅花：你回复 1 点体力，然后对其造成 1 点雷电伤害");
        g.setPending(pd);
        g.log("【雷击】" + zj.getName() + " 打出了【闪】，询问是否发动【雷击】");
        g.touch();
        return true;
    }

    /** 【雷击】：targetSeat = null 表示放弃 */
    static void leiji(Game g, int seat, Integer targetSeat) {
        leijiInternal(g, seat, targetSeat);
        if (targetSeat != null) skillActivated(g, g.playerAt(seat), Skill.LEIJI);
        juejingSettle(g);
    }

    static void leijiInternal(Game g, int seat, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LEIJI || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【雷击】的询问");
        }
        Player zj = g.playerAt(seat);
        LeijiState st = g.getLeijiState();
        if (zj == null || !zj.isAlive() || st == null) {
            g.setPending(null);
            g.setLeijiState(null);
            g.touch();
            return;
        }
        if (targetSeat == null) {
            g.setPending(null);
            g.log("【雷击】" + zj.getName() + " 放弃发动");
            resumeLeijiFlow(g);
            return;
        }
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive() || targetSeat == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        st.setTargetSeat(targetSeat);
        g.setPending(null);
        g.log("【雷击】" + zj.getName() + " 令【" + t.getName() + "】进行判定");
        JudgeResume jr = new JudgeResume();
        jr.setKind(JudgeResume.Kind.LEIJI);
        jr.setOwnerSeat(zj.getSeat());
        jr.setSourceSeat(zj.getSeat());
        jr.setTargetSeat(targetSeat);
        g.setJudgeResume(jr);
        Card judge = performJudge(g, zj, "雷击");
        if (judge == null) return;
        g.setJudgeResume(null);
        afterLeijiJudge(g, zj, targetSeat, judge);
        g.touch();
    }

    /** 雷击判定结果：黑桃 2 点雷电伤害；梅花回 1 血再造成 1 点雷电伤害 */
    static void afterLeijiJudge(Game g, Player zj, int targetSeat, Card judge) {
        Player t = g.playerAt(targetSeat);
        Suit s = judge.getSuit();
        if (t != null && t.isAlive()) {
            if (s == Suit.SPADE) {
                g.log("【雷击】判定为黑桃 " + judge.getPointLabel() + "，对【" + t.getName()
                        + "】造成 2 点雷电伤害");
                CombatEngine.damage(g, t, 2, zj, true, "雷", false, null);
            } else if (s == Suit.CLUB) {
                if (zj != null && zj.isAlive()) {
                    if (zj.getHp() < zj.getMaxHp()) {
                        zj.setHp(zj.getHp() + 1);
                        g.log("【雷击】判定为梅花 " + judge.getPointLabel() + "，【" + zj.getName()
                                + "】回复 1 点体力（" + zj.getHp() + "/" + zj.getMaxHp() + "）");
                    } else {
                        g.log("【雷击】判定为梅花 " + judge.getPointLabel() + "，【" + zj.getName()
                                + "】已满体力，不回复");
                    }
                }
                g.log("【雷击】对【" + t.getName() + "】造成 1 点雷电伤害");
                CombatEngine.damage(g, t, 1, zj, true, "雷", false, null);
            } else {
                g.log("【雷击】判定为" + (s == null ? "?" : s.getCn()) + " " + judge.getPointLabel()
                        + "，雷击未生效");
            }
        }
        // 伤害可能把目标打进濒死：此时先挂起，由 resumeOrClear 接着续跑
        if (g.getPending() == null) resumeLeijiFlow(g);
        else g.touch();
    }

    /** 雷击结算完，回到原来的【杀】/【万箭齐发】/【八卦阵】流程 */
    static void resumeLeijiFlow(Game g) {
        LeijiState st = g.getLeijiState();
        g.setLeijiState(null);
        if (st == null) {
            g.touch();
            return;
        }
        Player zj = g.playerAt(st.getZhangjiaoSeat());
        Player source = g.playerAt(st.getSourceSeat());
        switch (st.getKind()) {
            case SHA -> {
                Pending pd = new Pending();
                pd.setType(Pending.Type.SHAN);
                pd.setSeat(st.getZhangjiaoSeat());
                pd.setSourceSeat(st.getSourceSeat());
                pd.setSourceCard(st.getShaCard());
                pd.setQueue(new ArrayList<>(st.getRest() == null ? List.of() : st.getRest()));
                pd.setShaType(st.getShaType());
                pd.setShaBonus(st.getShaBonus());
                g.setPending(null);
                if (zj != null && zj.isAlive()) afterShan(g, pd, zj);
            }
            case GROUP -> {
                Pending pd = new Pending();
                pd.setType(Pending.Type.SHAN_RESP);
                pd.setSourceSeat(st.getSourceSeat());
                pd.setSourceCard(st.getShaCard());
                pd.setQueue(new ArrayList<>(st.getQueue() == null ? List.of() : st.getQueue()));
                g.setPending(null);
                advanceQueue(g, pd);
            }
            case BAGUA -> {
                g.setPending(null);
                nextShaTarget(g, source, st.getShaCard(),
                        new ArrayList<>(st.getRest() == null ? List.of() : st.getRest()),
                        st.getShaType(), st.getShaBonus());
            }
        }
        g.touch();
    }

    // ---------- 黄天 ----------

    /** 可作为【黄天】接收者的张角：存活、当主公、有黄天 */
    static Player huangtianTarget(Game g) {
        for (Player x : g.getPlayers()) {
            if (x == null || !x.isAlive() || !x.hasSkill(Skill.HUANGTIAN)) continue;
            if (x.getRole() == Role.LORD) return x;
        }
        return null;
    }

    /** 当前玩家能否发动【黄天】（群势力、出牌阶段、本回合未发动、手牌有【闪】或【闪电】） */
    static boolean canHuangtian(Game g, Player me) {
        if (me == null || !me.isAlive() || me.isHuangtianUsed()) return false;
        if (!"群".equals(GeneralInfo.kingdomOf(me))) return false;
        if (g.getPhase() != Phase.PLAY || g.getCurrent() != me.getSeat()) return false;
        if (g.getPending() != null || g.getNullify() != null) return false;
        Player zj = huangtianTarget(g);
        if (zj == null || zj.getSeat() == me.getSeat()) return false;
        return me.getHand().stream().anyMatch(c -> c.getType() == CardType.SHAN
                || c.getType() == CardType.SHANDIAN);
    }

    /** 【黄天】：其他群势力角色把一张【闪】或【闪电】交给主公张角 */
    static void huangtian(Game g, int seat, Integer cardId) {
        huangtianInternal(g, seat, cardId);
        if (cardId != null) skillActivated(g, g.playerAt(seat), Skill.HUANGTIAN);
        g.touch();
    }

    static void huangtianInternal(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getPhase() != Phase.PLAY || g.getCurrent() != seat) {
            throw new IllegalArgumentException("【黄天】只能在你的出牌阶段发动");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        Player zj = huangtianTarget(g);
        if (zj == null) throw new IllegalArgumentException("场上没有当主公的【张角】，无法发动【黄天】");
        if (zj.getSeat() == seat) throw new IllegalArgumentException("【黄天】只能由其他群势力角色发动");
        if (!"群".equals(GeneralInfo.kingdomOf(p))) {
            throw new IllegalArgumentException("【黄天】只有群势力角色可以发动");
        }
        if (p.isHuangtianUsed()) throw new IllegalArgumentException("【黄天】本回合已发动过");
        if (cardId == null) throw new IllegalArgumentException("请选择一张【闪】或【闪电】");
        Card c = p.getHand().stream().filter(x -> x.getId() == cardId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("手牌里没有这张牌"));
        if (c.getType() != CardType.SHAN && c.getType() != CardType.SHANDIAN) {
            throw new IllegalArgumentException("【黄天】只能交出【闪】或【闪电】");
        }
        p.getHand().remove(c);
        zj.getHand().add(c);
        p.setHuangtianUsed(true);
        g.log("【黄天】" + p.getName() + " 将 " + c.getType().getCn() + " " + c.getLabel()
                + " 交给【" + zj.getName() + "】");
    }

    // ==================== 乐·蔡文姬：霜笳 / 悲愤 ====================

    /**
     * 【悲愤】（锁定技）：当你失去「胡笳」后，你获得与手中「胡笳」花色均不同的牌各一张。
     * 用「上一次结算时手里的胡笳 id 快照」做差发现失去；一次操作里失去几张也只结算一次。
     */
    static void beifenSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.BEIFEN)) continue;
            List<Card> hujia = p.getHujiaCards();
            List<Integer> nowIds = hujia.stream().map(Card::getId).collect(Collectors.toList());
            boolean lost = p.getHujiaSeen().stream().anyMatch(id -> !nowIds.contains(id));
            p.setHujiaSeen(nowIds);
            if (!lost) continue;

            Set<Suit> have = hujia.stream().map(Card::getSuit).collect(Collectors.toSet());
            List<Card> got = new ArrayList<>();
            for (Suit s : Suit.values()) {
                if (have.contains(s)) continue;
                Card c = takeFromDeckBySuit(g, s);
                if (c != null) got.add(c);
            }
            if (got.isEmpty()) {
                g.log("【悲愤】" + p.getName() + " 失去「胡笳」，但牌堆里没有可获得的牌");
                continue;
            }
            p.getHand().addAll(got);
            g.log("【悲愤】" + p.getName() + " 失去「胡笳」，获得与手中「胡笳」花色均不同的牌各一张："
                    + cardList(got));
        }
    }

    /** 从牌堆里找一张指定花色的牌拿走（牌堆没有就把弃牌堆洗回牌堆再找），找不到返回 null */
    static Card takeFromDeckBySuit(Game g, Suit suit) {
        for (int pass = 0; pass < 2; pass++) {
            for (Card c : new ArrayList<>(g.getDeck())) {
                if (c.getSuit() == suit) {
                    g.getDeck().remove(c);
                    c.setAsType(null);
                    c.setHujia(false);
                    return c;
                }
            }
            if (g.getDiscard().isEmpty()) return null;
            g.getDeck().addAll(g.getDiscard());
            g.getDiscard().clear();
            CardLibrary.shuffle(g.getDeck());
            g.setDeckShuffledThisTurn(true);
        }
        return null;
    }



    static void startQueue(Game g, Pending.Type type, List<Integer> queue,
                                   int sourceSeat, Card sourceCard, String prompt) {
        Pending pd = new Pending();
        pd.setType(type);
        pd.setSourceSeat(sourceSeat);
        pd.setSourceCard(sourceCard);
        pd.setQueue(queue);
        pd.setPrompt(prompt);
        advanceQueue(g, pd);
    }

    static void advanceQueue(Game g, Pending pd) {
        CardType need = pd.getType() == Pending.Type.SHA_RESP ? CardType.SHA : CardType.SHAN;
        while (pd.getQueue() != null && !pd.getQueue().isEmpty()) {
            int seat = pd.getQueue().remove(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive()) continue;
            // 藤甲：南蛮入侵、万箭齐发无效
            if (p.getArmor() != null && p.getArmor().getType() == CardType.TENGJIA
                    && (pd.getType() == Pending.Type.SHA_RESP
                        || pd.getType() == Pending.Type.SHAN_RESP)) {
                String trick = pd.getType() == Pending.Type.SHA_RESP ? "南蛮入侵" : "万箭齐发";
                g.log("【藤甲】" + p.getName() + " 不受【" + trick + "】影响");
                continue;
            }
            // 巨象（锁定技）：【南蛮入侵】对祝融无效
            boolean nanman = pd.getSourceCard() != null
                    && pd.getSourceCard().getType() == CardType.NANMAN;
            if (nanman && p.hasSkill(Skill.JUXIANG)) {
                g.log("【巨象】" + p.getName() + " 不受【南蛮入侵】影响");
                continue;
            }
            // 祸首（锁定技）：【南蛮入侵】对孟获无效
            if (nanman && p.hasSkill(Skill.HUOSHOU)) {
                g.log("【祸首】" + p.getName() + " 不受【南蛮入侵】影响");
                continue;
            }
            // 帷幕（锁定技）：不能被选择为黑色锦囊牌的目标（群体锦囊直接跳过）
            if (pd.getType() == Pending.Type.SHA_RESP && p.hasSkill(Skill.WEIMU)
                    && WarlordSkills.isBlackCard(g.playerAt(pd.getSourceSeat()), pd.getSourceCard())) {
                g.log("【帷幕】" + p.getName() + " 不能被选择为黑色锦囊牌的目标");
                continue;
            }
            pd.setSeat(seat);
            pd.setOptions(respOptions(g, p, need));
            g.setPending(pd);
            g.touch();
            return;
        }
        g.setPending(null);
        // 群体锦囊结算完毕：巨象把其他人用过的【南蛮入侵】收进手里
        if (pd.getType() == Pending.Type.SHA_RESP
                && (pd.getSourceCard() == null
                    || pd.getSourceCard().getType() == CardType.NANMAN)) {
            juxiangTake(g, pd.getSourceSeat(), pd.getSourceCard());
        }
        g.touch();
    }

    // ==================== 祝融：巨象 ====================

    /**
     * 【巨象】：其他角色使用的【南蛮入侵】结算完毕置入弃牌堆后，祝融获得之。
     * 牌在 castTrick 时就已经进了弃牌堆，这里把它从弃牌堆拿出来交给祝融；
     * 若牌已被别人（奸雄等）拿走则跳过。多名祝融时按座位顺序先到先得。
     */
    static void juxiangTake(Game g, int sourceSeat, Card card) {
        if (g == null || !g.isPlaying() || card == null) return;
        if (card.getType() != CardType.NANMAN) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.JUXIANG)) continue;
            if (p.getSeat() == sourceSeat) continue;       // 只获得其他角色使用的
            if (!g.getDiscard().remove(card)) continue;    // 已被别人拿走
            card.setAsType(null);
            card.setHujia(false);
            p.getHand().add(card);
            g.log("【巨象】" + p.getName() + " 获得【南蛮入侵】进入手牌");
            return;
        }
    }

    // ==================== 祝融：烈刃 ====================

    /**
     * 结算排队中的【烈刃】：每次消费一个目标座位，询问祝融是否拼点。
     * 当前有待响应（濒死求桃等）时不动，等响应处理完由操作入口再次调用。
     */
    static void lierenSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.LIEREN)) continue;
            while (!p.getLierenQueue().isEmpty()) {
                int seat = p.getLierenQueue().remove(0);
                Player t = g.playerAt(seat);
                if (t == null || !t.isAlive()) continue;
                if (p.getHand().isEmpty()) {
                    g.log("【烈刃】" + p.getName() + " 手里没有牌，无法与【"
                            + t.getName() + "】拼点");
                    continue;
                }
                if (t.getHand().isEmpty()) {
                    g.log("【烈刃】" + t.getName() + " 没有手牌，无法拼点");
                    continue;
                }
                Pending pd = new Pending();
                pd.setType(Pending.Type.LIEREN);
                pd.setSeat(p.getSeat());
                pd.setSourceSeat(p.getSeat());
                pd.setTargetSeat(seat);
                pd.setOptions(p.getHand().stream().map(Card::getId)
                        .collect(Collectors.toList()));
                pd.setPrompt("【烈刃】：是否与【" + t.getName()
                        + "】拼点？选一张手牌拼点，赢了获得其一张牌；也可以放弃");
                g.setPending(pd);
                g.log("【烈刃】询问【" + p.getName() + "】是否与【" + t.getName() + "】拼点");
                g.touch();
                return;
            }
        }
    }

    /** 祝融【烈刃】：选一张手牌拼点（cardId=null 放弃） */
    static void lieren(Game g, int seat, Integer cardId) {
        lierenInternal(g, seat, cardId);
        if (cardId != null) skillActivated(g, g.playerAt(seat), Skill.LIEREN);
        juejingSettle(g);
    }

    static void lierenInternal(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || (pd.getType() != Pending.Type.LIEREN
                && pd.getType() != Pending.Type.LIEREN_RESP) || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【烈刃】的拼点");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        if (pd.getType() == Pending.Type.LIEREN) {
            if (cardId == null) {
                g.setPending(null);
                g.log("【烈刃】" + p.getName() + " 放弃拼点");
                g.touch();
                return;
            }
            Card mine = p.getHand().stream().filter(c -> c.getId() == cardId)
                    .findFirst().orElse(null);
            if (mine == null) throw new IllegalArgumentException("手牌里没有这张牌");
            Player t = g.playerAt(pd.getTargetSeat());
            if (t == null || !t.isAlive() || t.getHand().isEmpty()) {
                g.setPending(null);
                g.log("【烈刃】目标状态异常，拼点取消");
                g.touch();
                return;
            }
            p.getHand().remove(mine);
            Pending np = new Pending();
            np.setType(Pending.Type.LIEREN_RESP);
            np.setSeat(t.getSeat());
            np.setSourceSeat(p.getSeat());
            np.setTargetSeat(p.getSeat());
            np.setRevealedCards(new ArrayList<>(List.of(mine)));
            np.setOptions(t.getHand().stream().map(Card::getId)
                    .collect(Collectors.toList()));
            np.setPrompt("【烈刃】" + p.getName() + " 亮出【" + mine.getLabel() + "】"
                    + mine.getShowType().getCn() + "（" + mine.getPointLabel()
                    + " 点），请选一张手牌拼点");
            g.setPending(np);
            g.log("【烈刃】" + p.getName() + " 亮出 " + mine.getLabel()
                    + mine.getShowType().getCn() + "（" + mine.getPointLabel() + " 点），等待【"
                    + t.getName() + "】拼点");
            g.touch();
            return;
        }

        // LIEREN_RESP：被拼点的一方选牌，比点数
        Card theirs = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (theirs == null) throw new IllegalArgumentException("手牌里没有这张牌");
        Card mine = pd.getRevealedCards().isEmpty() ? null : pd.getRevealedCards().get(0);
        p.getHand().remove(theirs);
        g.setPending(null);
        if (mine != null) toDiscard(g, mine);
        toDiscard(g, theirs);
        Player src = g.playerAt(pd.getSourceSeat());
        if (mine == null || src == null) {
            g.log("【烈刃】拼点数据异常，双方拼点牌进入弃牌堆");
            g.touch();
            return;
        }
        int a = mine.getPoint();
        int b = theirs.getPoint();
        g.log("【烈刃】拼点：" + src.getName() + " " + mine.getLabel() + "（" + a
                + " 点） vs " + p.getName() + " " + theirs.getLabel() + "（" + b + " 点）");
        if (a > b) {
            java.util.Set<Integer> handIds = p.getHand().stream()
                    .map(Card::getId).collect(Collectors.toSet());
            Card got = takeRandomOwnCard(g, p);
            if (got == null) {
                g.log("【烈刃】" + src.getName() + " 拼点获胜，但【" + p.getName()
                        + "】没有牌可拿");
            } else {
                got.setAsType(null);
                src.getHand().add(got);
                if (handIds.contains(got.getId())) {
                    fenjiTrigger(g, p, src, "获得");
                }
                g.log("【烈刃】" + src.getName() + " 拼点获胜，获得【" + p.getName() + "】的 "
                        + got.getShowType().getCn() + "（" + got.getLabel() + "）");
            }
        } else if (a == b) {
            g.log("【烈刃】拼点平局，无人获胜");
        } else {
            g.log("【烈刃】" + src.getName() + " 拼点失败，无法获得牌");
        }
        g.touch();
    }

    /** 群体响应中有人进濒死：保存队列，救完继续 */
    static void afterGroupDamage(Game g, Pending group) {
        Pending now = g.getPending();
        if (CombatEngine.isDyingPending(now)) {
            g.setResumePending(group);
        } else if (g.isPlaying() && group.getQueue() != null && !group.getQueue().isEmpty()) {
            advanceQueue(g, group);
        }
    }

    /** 濒死处理结束后恢复被打断的流程 */
    static void resumeOrClear(Game g) {
        if (!g.isPlaying()) { g.setPending(null); return; }

        // 方天画戟多目标杀优先续结算
        ShaQueue sq = g.getShaQueue();
        if (sq != null) {
            g.setShaQueue(null);
            Player src = g.playerAt(sq.getSourceSeat());
            nextShaTarget(g, src, sq.getShaCard(), sq.getRest(),
                    sq.getShaType(), sq.getShaBonus());
            g.touch();
            return;
        }

        // 雷击伤害结算完（可能经历过濒死）：继续原来的杀 / 群体锦囊流程
        if (g.getLeijiState() != null) {
            resumeLeijiFlow(g);
            return;
        }

        Pending r = g.getResumePending();
        g.setResumePending(null);
        if (r != null) {
            advanceQueue(g, r);
            g.touch();
            return;
        }

        Pending now = g.getPending();
        if (now != null && now.getType() == Pending.Type.TAO) g.setPending(null);
        // 濒死 / 群体响应走完后，补一次天香询问
        tianxiangSettle(g);
        // 神速的虚拟【杀】被濒死打断后继续
        shensuSettle(g);
        g.touch();
    }


    // ==================== 张绣：从谏 ====================

    /**
     * 张绣成为目标数大于 1 的锦囊目标时，把这次询问排队。
     * @param targets 这张锦囊的实际目标（群体锦囊含所有存活角色）
     * @return 是否有张绣需要询问
     */
    static boolean queueCongjian(Game g, CardType type, List<Integer> targets,
                                 Card card, String viaSkill, int userSeat,
                                 List<Integer> nullifyTargets) {
        if (g == null || targets == null || targets.size() <= 1) return false;
        boolean queued = false;
        for (Integer s : targets) {
            Player owner = g.playerAt(s);
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.CONGJIAN)) continue;
            boolean hasOther = targets.stream().anyMatch(x -> x != s
                    && g.playerAt(x) != null && g.playerAt(x).isAlive());
            if (!hasOther) continue;
            if (owner.getHand().isEmpty() && owner.getAllEquips().isEmpty()) continue;
            CongjianCtx ctx = new CongjianCtx();
            ctx.setOwnerSeat(s);
            ctx.setTrickType(type);
            ctx.setTrickCard(card);
            ctx.setViaSkill(viaSkill);
            ctx.setTargets(new ArrayList<>(targets));
            g.getCongjianQueue().add(ctx);
            queued = true;
        }
        return queued;
    }

    /** 推进【从谏】询问；全部询问完再继续这张锦囊的无懈流程 */
    static void congjianSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getCongjianQueue().isEmpty()) {
            if (g.getPending() != null) return;
            CongjianCtx ctx = g.getCongjianQueue().remove(0);
            Player p = g.playerAt(ctx.getOwnerSeat());
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.CONGJIAN)) continue;

            List<Integer> otherSeats = ctx.getTargets().stream()
                    .filter(s -> s != p.getSeat())
                    .filter(s -> {
                        Player t = g.playerAt(s);
                        return t != null && t.isAlive();
                    })
                    .collect(Collectors.toList());
            List<Integer> cardIds = new ArrayList<>();
            p.getHand().forEach(c -> cardIds.add(c.getId()));
            p.getAllEquips().forEach(c -> cardIds.add(c.getId()));
            if (otherSeats.isEmpty() || cardIds.isEmpty()) continue;

            Pending pd = new Pending();
            pd.setType(Pending.Type.CONGJIAN);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setSourceCard(ctx.getTrickCard());
            pd.setOptions(cardIds);
            pd.setSeatOptions(otherSeats);
            pd.setQueue(new ArrayList<>(ctx.getTargets()));
            pd.setPrompt("【从谏】：你成为【" + ctx.getTrickType().getCn()
                    + "】的目标，可交给其中一名其他目标角色一张牌，然后摸一张牌"
                    + "（交出装备牌则改为摸两张）");
            g.setPending(pd);
            g.log("【从谏】询问【" + p.getName() + "】是否交出一张牌（目标："
                    + otherSeats.stream().map(s -> g.playerAt(s).getName())
                    .collect(Collectors.joining("、")) + "）");
            g.touch();
            return;
        }
        if (g.isCongjianAwaitingNullify() && g.getPending() == null && g.getNullify() != null) {
            g.setCongjianAwaitingNullify(false);
            NullifyState ns = g.getNullify();
            beginNullifyRound(g, ns, (ns.getUserSeat() + 1) % g.getPlayers().size());
            g.touch();
        }
    }

    /** 张绣【从谏】选择交牌 / 放弃：cardId、targetSeat 任一为空表示放弃 */
    static void congjian(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.CONGJIAN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【从谏】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (cardId == null || targetSeat == null) {
            g.log("【从谏】" + p.getName() + " 放弃交牌");
            g.touch();
            congjianSettle(g);
            return;
        }
        if (!pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("【从谏】请选择这张锦囊的其他目标角色");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");

        Card given = p.getHand().stream()
                .filter(c -> c.getId() == cardId).findFirst().orElse(null);
        boolean equip = false;
        if (given != null) {
            p.getHand().removeIf(c -> c.getId() == cardId);
        }
        if (given == null) {
            given = takeVisibleCard(g, p, cardId);
            equip = given != null;
        } else {
            equip = isEquipmentCard(given);
        }
        if (given == null) throw new IllegalArgumentException("【从谏】这张牌不在你的手牌或装备区");

        target.getHand().add(given);
        int draw = equip ? 2 : 1;
        drawCards(g, p, draw);
        g.log("【从谏】" + p.getName() + " 交给【" + target.getName() + "】一张 "
                + given.getType().getCn() + (given.getLabel().isEmpty() ? "" : "（" + given.getLabel() + "）")
                + "，然后摸 " + draw + " 张牌");
        g.touch();
        congjianSettle(g);
    }

    // ==================== 界·魏延：狂骨 ====================

    /** 每次对距离 1 以内角色造成 1 点伤害，排队一次【狂骨】选择 */
    static void queueKuanggu(Game g, Player source, Player target, int amount) {
        if (g == null || source == null || target == null || amount <= 0) return;
        if (!source.isAlive() || source.getSeat() == target.getSeat()) return;
        if (!source.hasSkill(Skill.KUANGGU)) return;
        // 仅界·魏延使用可选择的新版狂骨；普通魏延走自动回复逻辑
        if (!source.hasSkill(Skill.QIMOU)) return;
        if (EngineUtils.distance(g, source, target) > 1) return;
        for (int i = 0; i < amount; i++) {
            g.getKuangguQueue().add(new KuangguCtx(source.getSeat(), target.getSeat()));
        }
    }

    /** 推进【狂骨】询问 */
    static void kuangguSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getKuangguQueue().isEmpty()) {
            if (g.getPending() != null) return;
            KuangguCtx ctx = g.getKuangguQueue().remove(0);
            Player p = g.playerAt(ctx.getOwnerSeat());
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.KUANGGU)) continue;
            List<Integer> opts = new ArrayList<>();
            if (p.getHp() < p.getMaxHp()) opts.add(1);
            opts.add(2);
            Pending pd = new Pending();
            pd.setType(Pending.Type.KUANGGU);
            pd.setSeat(p.getSeat());
            pd.setSourceSeat(p.getSeat());
            pd.setTargetSeat(ctx.getTargetSeat());
            pd.setOptions(opts);
            pd.setPrompt("【狂骨】：你对距离 1 以内的角色造成了 1 点伤害，选择回复 1 点体力或摸一张牌");
            g.setPending(pd);
            g.log("【狂骨】询问【" + p.getName() + "】选择回复体力或摸牌");
            g.touch();
            return;
        }
    }

    /** 界·魏延【狂骨】二选一：1=回复 1 点体力，2=摸一张牌 */
    static void kuanggu(Game g, int seat, Integer option) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.KUANGGU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【狂骨】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        int opt = option == null ? 2 : option;
        if (!pd.getOptions().contains(opt)) {
            throw new IllegalArgumentException("【狂骨】当前不能选择该选项");
        }
        g.setPending(null);
        if (opt == 1) {
            p.setHp(p.getHp() + 1);
            g.log("【狂骨】" + p.getName() + " 回复 1 点体力（当前 "
                    + p.getHp() + "/" + p.getMaxHp() + "）");
        } else {
            drawCards(g, p, 1);
            g.log("【狂骨】" + p.getName() + " 摸 1 张牌");
        }
        g.touch();
        kuangguSettle(g);
        juejingSettle(g);
    }

}
