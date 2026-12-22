package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 电脑玩家的决策器：只算出「下一步做什么」，不修改游戏状态，方便单测。
 * 真正的执行由 {@link com.sgs.service.RobotDriver} 在房间锁内调用。
 */
public final class RobotBrain {

    private RobotBrain() {}

    // ==================== 动作 ====================

    /** 一步动作，apply 时转成 GameEngine 的公开方法 */
    public static final class Move {
        public enum Kind {
            CHOOSE, PLAY, RESPOND, PICK, DISCARD, RECAST, LIANG, END_PLAY,
            QIXING_INIT, QIXING_REPLACE, SKILL, END_PHASE,
            SHELIE, GONGXIN, YIJI, LUOYI, LIEREN, GANGLIE, GANGLIE_CHOICE, TUXI, LIANYING,
            GUIDAO, LEIJI, FANJIAN_SUIT, HUANGTIAN, GUANXING, LIULI,
            TIANXIANG, TIANXIANG_CHOICE, LVXIN_CHOICE, YAOWU,
            MULLIGAN, XIONGMU_START, XIONGMU_PUT, JIUFA_START, JIUFA_PICK,
            SHENSU, SHENSU_TARGET, JUSHOU, JUSHOU_CHOICE, JIEWEI, POJUN,
            DUANMAI, FENJI, CONGJIAN, KUANGGU, QIMOU, SURRENDER,
            GUHUO_ASK, QUHU_RESP, QUHU_DAMAGE, JIEMING, NIEYU, TIANYI_RESP,
            SHUANGXIONG, BENGKUI, BAONUE, FEIYANG, ZHIJI,
            YINGHUN, ZAIQI, JIANDU, LUANWU, XINGSHANG, FANGZHU, SONGWEI,
            HAOSHI, HAOSHI_GIVE, DIMENG, QIAOBIAN, QIAOBIAN_TAKE, QIAOBIAN_MOVE,
            TUNTIAN, JIXI, XIANGLE, FANGQUAN, FANGQUAN_END, JIJIANG,
            ZHIBAA, ZHIBAA_ACCEPT, ZHIBAA_RESP, SHI_JIXI, GUZHENG,
            HUASHEN, XINSHENG, JUZHAN, SANSHAO, SIJUN, TIANJIE, LIESHI_OTHER, DAOJIE,
            GUANGU, SHENJUN, BAOZU, BOLONG, BOLONG_GIVE, BOLONG_TAKE, DIZHU_BID, FARMER_REWARD
        }

        private final Kind kind;
        private final int seat;
        private final String playerId;
        private final String general;
        private final String skill;
        private final Integer cardId;
        private final List<Integer> cardIds;
        private final List<Integer> targets;

        private Move(Kind kind, int seat, String playerId, String general, String skill,
                     Integer cardId, List<Integer> cardIds, List<Integer> targets) {
            this.kind = kind;
            this.seat = seat;
            this.playerId = playerId;
            this.general = general;
            this.skill = skill;
            this.cardId = cardId;
            this.cardIds = cardIds;
            this.targets = targets;
        }

        public void apply(Game g) {
            switch (kind) {
                case CHOOSE -> GameEngine.pickGeneral(g, playerId, general);
                case PLAY -> GameEngine.playCard(g, seat, cardId, targets);
                case RESPOND -> GameEngine.respond(g, seat, cardId);
                case PICK -> GameEngine.pickCard(g, seat, cardId);
                case DISCARD -> GameEngine.discardCards(g, seat, cardIds);
                case RECAST -> GameEngine.recast(g, seat, cardId);
                // 补粮：targets 的第一个元素是整宝转移目标（空表示粮留在自己木牛流马下）
                case LIANG -> GameEngine.liang(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case END_PLAY -> GameEngine.endPlayPhase(g, seat);
                case QIXING_INIT -> GameEngine.qixingInit(g, seat, cardIds);
                case QIXING_REPLACE -> GameEngine.qixingReplace(g, seat, cardIds, targets);
                case SKILL -> GameEngine.useSkill(g, seat, skill, cardIds, targets);
                case END_PHASE -> GameEngine.endPhaseTurn(g, seat);
                // 涉猎：cardIds 是亮出的 5 张中要获得的牌
                case SHELIE -> GameEngine.shelie(g, seat, cardIds);
                // 攻心：cardId 为空则放弃；targets 存 choice 的稳定字符串
                case GONGXIN -> GameEngine.gongxin(g, seat, cardId,
                        targets == null || targets.isEmpty()
                                ? null
                                : targets.get(0) == 1 ? "DISCARD" : "TOP");
                // 遗计：cardId 为空则放弃；targets 的第一个元素是收牌的座位
                case YIJI -> GameEngine.yiji(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 裸衣：targets 的第一个元素 1 = 发动，0 = 不发动
                case LUOYI -> GameEngine.luoyi(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 烈刃：cardId 为空表示放弃；否则打出手里这张牌拼点
                case LIEREN -> GameEngine.lieren(g, seat, cardId);
                // 突袭：targets 是要拿手牌的座位，空表示放弃摸牌改回正常摸牌
                case TUXI -> GameEngine.tuxi(g, seat, targets == null ? List.of() : targets);
                // 刚烈：targets 的第一个元素 1 = 进行判定，0 = 放弃
                case GANGLIE -> GameEngine.ganglie(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 刚烈二选一：1 = 弃两张手牌，2 = 受 1 点伤害
                case GANGLIE_CHOICE -> GameEngine.ganglieChoice(g, seat,
                        targets == null || targets.isEmpty() ? 2 : targets.get(0));
                // 连营：targets 的第一个元素 1 = 摸一张，0 = 放弃
                case LIANYING -> GameEngine.lianying(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 鬼道：cardId 为空表示放弃替换
                case GUIDAO -> GameEngine.guidao(g, seat, cardId);
                // 雷击：targets 的第一个元素是判定目标，空表示放弃
                case LEIJI -> GameEngine.leiji(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 反间花色：skill 里放花色名
                case FANJIAN_SUIT -> GameEngine.fanjianSuit(g, seat, skill);
                // 黄天：把这张【闪】/【闪电】交给张角
                case HUANGTIAN -> GameEngine.huangtian(g, seat, cardId);
                // 观星：cardIds 是按顺序放回牌堆顶的牌，targets 是置于牌堆底的牌
                case GUANXING -> GameEngine.guanxing(g, seat, cardIds,
                        targets == null ? List.of() : targets);
                // 流离：cardId 为空表示放弃
                case LIULI -> GameEngine.liuli(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 天香第一步：cardId 为空表示放弃；targets 是转移目标
                case TIANXIANG -> GameEngine.tianxiang(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 天香第二步：targets 的第一个元素是选项 1 / 2
                case TIANXIANG_CHOICE -> GameEngine.tianxiangChoice(g, seat,
                        targets == null || targets.isEmpty() ? 1 : targets.get(0));
                // 滤心二选一：targets 的第一个元素是选项 1 / 2
                case LVXIN_CHOICE -> GameEngine.lvxinChoice(g, seat,
                        targets == null || targets.isEmpty() ? 1 : targets.get(0));
                // 耀武二选一：targets 的第一个元素是选项 1 / 2
                case YAOWU -> GameEngine.yaowu(g, seat,
                        targets == null || targets.isEmpty() ? 2 : targets.get(0));
                // 开局换牌：targets 的第一个元素 1 = 换牌，0 = 保留
                case MULLIGAN -> GameEngine.mulligan(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 雄幕：targets 的第一个元素 1 = 发动，0 = 不发动
                case XIONGMU_START -> GameEngine.xiongmStart(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 雄幕换牌：cardIds 为空表示不换
                case XIONGMU_PUT -> GameEngine.xiongmPut(g, seat,
                        cardIds == null ? List.of() : cardIds);
                // 九伐：targets 的第一个元素 1 = 发动，0 = 不发动
                case JIUFA_START -> GameEngine.jiufaStart(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 九伐选牌：cardId 为空表示放弃剩余
                case JIUFA_PICK -> GameEngine.jiufaPick(g, seat, cardId);
                // 神速：cardIds 是选项 1/2/3，cardId 是第 2 项要弃的装备
                case SHENSU -> GameEngine.shensu(g, seat, cardIds, cardId);
                // 神速选目标
                case SHENSU_TARGET -> GameEngine.shensuTarget(g, seat, cardId);
                // 据守：targets 第一个元素 1 = 发动
                case JUSHOU -> GameEngine.jushou(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 据守二选一：targets 第一个元素是 1/2，cardId 是选中的手牌
                case JUSHOU_CHOICE -> GameEngine.jushouChoice(g, seat,
                        targets == null || targets.isEmpty() ? 1 : targets.get(0), cardId);
                // 解围：电脑默认放弃
                case JIEWEI -> GameEngine.jiewei(g, seat, null, null, null);
                // 破军：cardIds 为空表示不发动
                case POJUN -> GameEngine.pojun(g, seat, cardIds == null ? List.of() : cardIds);
                // 断脉：target 为空表示不发动
                case DUANMAI -> GameEngine.duanmai(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 奋激：targets 第一个元素 1 = 发动
                case FENJI -> GameEngine.fenji(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 从谏：cardId 为空表示放弃；targets 第一个元素是收牌目标
                case CONGJIAN -> GameEngine.congjian(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 狂骨：targets 第一个元素 1 = 回复体力，2 = 摸牌
                case KUANGGU -> GameEngine.kuanggu(g, seat,
                        targets == null || targets.isEmpty() ? 2 : targets.get(0));
                // 奇谋：targets 第一个元素是 X
                case QIMOU -> GameEngine.useSkill(g, seat, "QIMOU", List.of(), List.of(),
                        targets == null || targets.isEmpty() ? 1 : targets.get(0));
                // 投降表决：targets 第一个元素 1 = 同意投降，0 = 反对
                case SURRENDER -> GameEngine.surrenderVote(g, playerId,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case GUHUO_ASK -> FourGeneralsSkills.guhuoAsk(g, seat,
                        targets == null || targets.isEmpty() || targets.get(0) == 1);
                case QUHU_RESP -> FourGeneralsSkills.quhuResp(g, seat, cardId);
                case QUHU_DAMAGE -> FourGeneralsSkills.quhuDamage(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case JIEMING -> FourGeneralsSkills.jieming(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case NIEYU -> FourGeneralsSkills.nieyu(g, seat,
                        targets == null || targets.isEmpty() || targets.get(0) == 1);
                case TIANYI_RESP -> FourGeneralsSkills.tianyiResp(g, seat, cardId);
                case SHUANGXIONG -> RebelSkills.shuangxiong(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case BENGKUI -> RebelSkills.bengkui(g, seat,
                        targets == null || targets.isEmpty() ? 2 : targets.get(0));
                case BAONUE -> RebelSkills.baonue(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 飞扬：cardId = 要跳过的判定牌，cardIds = 弃置的 2 张手牌（都为空表示放弃）
                case FEIYANG -> GameEngine.feiyang(g, seat, cardId,
                        cardIds == null ? List.of() : cardIds);
                case ZHIJI -> GameEngine.zhiji(g, seat,
                        targets == null || targets.isEmpty() ? 2 : targets.get(0));
                // 英魂：targets = [mode, 目标座位]，空表示不发动
                case YINGHUN -> GameEngine.yinghun(g, seat,
                        targets != null && targets.size() >= 2,
                        targets == null || targets.size() < 2 ? 1 : targets.get(0),
                        targets == null || targets.size() < 2 ? null : targets.get(1));
                // 再起：targets 的第一个元素 1 = 发动
                case ZAIQI -> GameEngine.zaiqi(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 鞬出：cardId 为空表示不发动
                case JIANDU -> GameEngine.jiandu(g, seat, cardId);
                // 乱武：cardId / targets[0] 为空表示失去 1 点体力
                case LUANWU -> GameEngine.luanwu(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 行殇 / 颂威：targets 第一个元素 1 = 发动
                case XINGSHANG -> GameEngine.xingshang(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case SONGWEI -> GameEngine.songwei(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 放逐：targets 第一个元素是目标座位，空表示不发动
                case FANGZHU -> GameEngine.fangzhu(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 鲁肃【好施】：targets 第一个元素 1 = 多摸两张
                case HAOSHI -> GameEngine.haoshi(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 鲁肃【好施】交牌：cardIds = 手牌，targets 第一个元素 = 目标座位
                case HAOSHI_GIVE -> GameEngine.haoshiGive(g, seat,
                        cardIds == null ? List.of() : cardIds,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 鲁肃【缔盟】：cardIds = 要弃置的手牌
                case DIMENG -> GameEngine.dimeng(g, seat, cardIds == null ? List.of() : cardIds);
                // 张郃【巧变】：cardIds 为空表示放弃
                case QIAOBIAN -> GameEngine.qiaobian(g, seat, cardIds == null ? List.of() : cardIds);
                // 张郃【巧变】拿牌：targets = 目标座位
                case QIAOBIAN_TAKE -> GameEngine.qiaobianTake(g, seat,
                        targets == null ? List.of() : targets);
                // 张郃【巧变】移牌：cardId = 场上的牌，targets 第一个元素 = 目标
                case QIAOBIAN_MOVE -> GameEngine.qiaobianMove(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 邓艾【屯田】：targets 第一个元素 1 = 判定
                case TUNTIAN -> GameEngine.tuntian(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 邓艾【急袭】：cardId = 【田】，targets 第一个元素 = 目标
                case JIXI -> GameEngine.jixi(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 刘禅【享乐】：cardId 为空表示不弃基本牌
                case XIANGLE -> GameEngine.xiangle(g, seat, cardId);
                // 刘禅【放权】：targets 第一个元素 1 = 跳过出牌阶段
                case FANGQUAN -> GameEngine.fangquan(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 刘禅【放权】：cardId 为空表示放弃；targets 第一个元素为目标
                case FANGQUAN_END -> GameEngine.fangquanEnd(g, seat, cardId,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                // 主公技【激将】：cardId = 蜀势力角色打出的【杀】；targets = 出牌阶段目标
                case JIJIANG -> GameEngine.jijiang(g, seat, cardId, targets);
                // 孙策【制霸】：cardId = 吴势力拼点牌
                case ZHIBAA -> GameEngine.zhibaa(g, seat, cardId);
                // 孙策【制霸】：targets 第一个元素 1 = 接受
                case ZHIBAA_ACCEPT -> GameEngine.zhibaaAccept(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 孙策【制霸】：cardId = 孙策的拼点牌
                case ZHIBAA_RESP -> GameEngine.zhibaaResp(g, seat, cardId);
                // 势邓艾【急袭】
                case SHI_JIXI -> GameEngine.shiJixi(g, seat, cardId,
                        targets == null ? List.of() : targets);
                // 张昭张纮【固政】
                case GUZHENG -> GameEngine.guzheng(g, seat, cardId);
                // 左慈【化身】/【新生】
                case HUASHEN -> GameEngine.huashen(g, seat, general);
                case XINSHENG -> GameEngine.xinsheng(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                // 严颜【拒战】
                case JUZHAN -> GameEngine.juzhan(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case SANSHAO -> GameEngine.sanshao(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case SIJUN -> GameEngine.sijun(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
                case TIANJIE -> GameEngine.tianjie(g, seat, targets == null ? List.of() : targets);
                case LIESHI_OTHER -> GameEngine.lieshiOther(g, seat,
                        targets == null || targets.isEmpty() ? 1 : targets.get(0));
                case DAOJIE -> GameEngine.daojie(g, seat, null,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case GUANGU -> GameEngine.guanguChoose(g, seat, cardId);
                case SHENJUN -> GameEngine.shenjun(g, seat, general,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case BAOZU -> GameEngine.baozu(g, seat, true);
                case BOLONG -> GameEngine.bolongChoice(g, seat,
                        targets == null || targets.isEmpty() ? 1 : targets.get(0));
                case BOLONG_GIVE -> GameEngine.bolongGive(g, seat,
                        targets == null || targets.isEmpty() ? null : targets.get(0));
                case BOLONG_TAKE -> GameEngine.bolongTake(g, seat, List.of());
                // 斗地主叫分：targets 第一个元素是 0/1/2/3
                case DIZHU_BID -> GameEngine.bid(g, seat,
                        targets == null || targets.isEmpty() ? 0 : targets.get(0));
                // 斗地主农民奖励：targets 第一个元素为 1 表示摸两张牌，否则回血
                case FARMER_REWARD -> GameEngine.farmerReward(g, seat,
                        targets != null && !targets.isEmpty() && targets.get(0) == 1);
            }
        }

        public Kind getKind() { return kind; }

        public List<Integer> getTargets() { return targets; }

        @Override
        public String toString() {
            return kind + (cardId == null ? "" : "#" + cardId) + (targets == null ? "" : "→" + targets);
        }
    }

    private static Move choose(Player p, String general) {
        return new Move(Move.Kind.CHOOSE, p.getSeat(), p.getPlayerId(), general, null,
                null, null, null);
    }

    private static Move play(Player p, int cardId, List<Integer> targets) {
        return new Move(Move.Kind.PLAY, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targets);
    }

    private static Move guanxing(Player p, List<Integer> topOrder, List<Integer> bottomOrder) {
        return new Move(Move.Kind.GUANXING, p.getSeat(), p.getPlayerId(), null, null,
                null, topOrder, bottomOrder);
    }

    /** 斗地主农民奖励：draw=true 摸两张牌，false 回复 1 点体力 */
    private static Move farmerReward(Player p, boolean draw) {
        return new Move(Move.Kind.FARMER_REWARD, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(draw ? 1 : 0));
    }

    /** 斗地主叫分：targets 第一个元素是分数 */
    private static Move bid(Player p, int score) {
        return new Move(Move.Kind.DIZHU_BID, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(score));
    }

    /**
     * 斗地主叫分启发式：杀越多越敢叫（每张 2 分），桃保命（每张 3 分），
     * 大点数牌也算一点底气；只能叫高于当前最高分的分数，或 0 不叫。
     */
    private static int chooseBidScore(Player p, Pending pd) {
        int sha = 0, tao = 0, big = 0;
        for (Card c : p.getHand()) {
            if (c.getType().isSha()) sha++;
            else if (c.getType() == CardType.TAO) tao++;
            if (c.getPoint() >= 12) big++;
        }
        int strength = sha * 2 + tao * 3 + big;
        int want = strength >= 12 ? 3 : strength >= 9 ? 2 : strength >= 6 ? 1 : 0;
        int best = 0;
        for (Integer o : pd.getOptions()) {
            if (o > 0 && o <= want && o > best) best = o;
        }
        return best;
    }

    /**
     * 电脑小乔的天香决策：
     * 这刀会把自己打死、或打完就残（体力 &lt;= 2）、或伤害 >= 2 点时发动，
     * 弃最不值钱的红桃，转移给伤害来源（来源是友军时改挑血量最高的敌人）。
     */
    private static Move tianxiangDecision(Game g, Player who, Pending pd) {
        com.sgs.model.TianxiangCtx ctx = g.getTianxiangAsk();
        int amount = ctx == null ? 1 : ctx.getAmount();
        boolean lethal = who.getHp() - amount <= 0;
        if (!lethal && who.getHp() > 2 && amount < 2) return tianxiang(who, null, null);
        Card heart = null;
        for (Integer id : pd.getOptions()) {
            Card c = who.getHand().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            if (c == null) continue;
            if (c.getType() != CardType.TAO && c.getType() != CardType.SHAN
                    && c.getType() != CardType.WUXIE) { heart = c; break; }
            if (heart == null) heart = c;
        }
        if (heart == null) return tianxiang(who, null, null);
        Player src = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;
        int pickSeat = -1;
        if (src != null && src.isAlive() && !RoleRead.of(g, who).isEnemy(g, src)) pickSeat = src.getSeat();
        if (pickSeat < 0) {
            Player best = null;
            for (Integer seat : pd.getSeatOptions()) {
                Player c2 = g.playerAt(seat);
                if (c2 == null || !c2.isAlive()) continue;
                if (best == null || c2.getHp() > best.getHp()) best = c2;
            }
            if (best == null) return tianxiang(who, null, null);
            pickSeat = best.getSeat();
        }
        return tianxiang(who, heart.getId(), pickSeat);
    }

    private static Move tianxiang(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.TIANXIANG, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? null : List.of(targetSeat));
    }

    private static Move tianxiangChoice(Player p, int option) {
        return new Move(Move.Kind.TIANXIANG_CHOICE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    private static Move liuli(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.LIULI, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? null : List.of(targetSeat));
    }

    /** 妖·周泰【断脉】：target 为空表示不发动 */
    private static Move duanmai(Player p, Integer targetSeat) {
        return new Move(Move.Kind.DUANMAI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, targetSeat == null ? null : List.of(targetSeat));
    }

    /** 张绣【从谏】：cardId 为空表示不发动 */
    private static Move congjian(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.CONGJIAN, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? null : List.of(targetSeat));
    }

    /** 投降表决：agree=true 同意 */
    private static Move surrenderVote(Player p, boolean agree) {
        return new Move(Move.Kind.SURRENDER, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(agree ? 1 : 0));
    }

    /** 界·魏延【狂骨】：1=回复体力，2=摸牌 */
    private static Move kuanggu(Player p, int option) {
        return new Move(Move.Kind.KUANGGU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    /** 于吉【蛊惑】：是否质疑 */
    private static Move guhuoAsk(Player p, boolean doubt) {
        return new Move(Move.Kind.GUHUO_ASK, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(doubt ? 1 : 0));
    }

    /** 荀彧【驱虎】：被拼点出牌 */
    private static Move quhuResp(Player p, Integer cardId) {
        return new Move(Move.Kind.QUHU_RESP, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    /** 荀彧【驱虎】：选择伤害目标 */
    private static Move quhuDamage(Player p, int seat) {
        return new Move(Move.Kind.QUHU_DAMAGE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(seat));
    }

    /** 荀彧【节命】：选择摸牌角色 */
    private static Move jieming(Player p, int seat) {
        return new Move(Move.Kind.JIEMING, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(seat));
    }

    /** 庞统【涅槃】：是否发动 */
    private static Move nieyu(Player p, boolean use) {
        return new Move(Move.Kind.NIEYU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(use ? 1 : 0));
    }

    /** 太史慈【天义】：被拼点出牌 */
    private static Move tianyiResp(Player p, Integer cardId) {
        return new Move(Move.Kind.TIANYI_RESP, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    /** 颜良文丑【双雄】：是否放弃摸牌并判定 */
    private static Move shuangxiong(Player p, boolean active) {
        return new Move(Move.Kind.SHUANGXIONG, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 董卓【崩坏】：1=失去体力，2=减上限 */
    private static Move bengkui(Player p, int option) {
        return new Move(Move.Kind.BENGKUI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    /** 董卓【暴虐】：是否判定 */
    private static Move baonue(Player p, boolean active) {
        return new Move(Move.Kind.BAONUE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 姜维【志继】：1=回复体力，2=摸两张牌 */
    private static Move zhiji(Player p, int option) {
        return new Move(Move.Kind.ZHIJI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    private static Move haoshi(Player p, boolean active) {
        return new Move(Move.Kind.HAOSHI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move haoshiGive(Player p, List<Integer> cardIds, Integer targetSeat) {
        return new Move(Move.Kind.HAOSHI_GIVE, p.getSeat(), p.getPlayerId(), null, null,
                null, cardIds, targetSeat == null ? List.of() : List.of(targetSeat));
    }

    /** 邓艾【急袭】：把一张【田】当【顺手牵羊】 */
    private static Move jixi(Player p, int tianCardId, int targetSeat) {
        return new Move(Move.Kind.JIXI, p.getSeat(), p.getPlayerId(), null, null,
                tianCardId, null, List.of(targetSeat));
    }

    private static Move dimeng(Player p, List<Integer> cardIds) {
        return new Move(Move.Kind.DIMENG, p.getSeat(), p.getPlayerId(), null, null,
                null, cardIds, null);
    }

    private static Move qiaobian(Player p, List<Integer> cardIds) {
        return new Move(Move.Kind.QIAOBIAN, p.getSeat(), p.getPlayerId(), null, null,
                null, cardIds, null);
    }

    private static Move qiaobianTake(Player p, List<Integer> seats) {
        return new Move(Move.Kind.QIAOBIAN_TAKE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, seats);
    }

    private static Move qiaobianMove(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.QIAOBIAN_MOVE, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? List.of() : List.of(targetSeat));
    }

    private static Move tuntian(Player p, boolean active) {
        return new Move(Move.Kind.TUNTIAN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move xiangle(Player p, Integer cardId) {
        return new Move(Move.Kind.XIANGLE, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move fangquan(Player p, boolean skip) {
        return new Move(Move.Kind.FANGQUAN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(skip ? 1 : 0));
    }

    private static Move fangquanEnd(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.FANGQUAN_END, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? null : List.of(targetSeat));
    }

    private static Move jijiang(Player p, Integer cardId, List<Integer> targets) {
        return new Move(Move.Kind.JIJIANG, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targets);
    }

    private static Move zhibaa(Player p, Integer cardId) {
        return new Move(Move.Kind.ZHIBAA, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move zhibaaAccept(Player p, boolean accept) {
        return new Move(Move.Kind.ZHIBAA_ACCEPT, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(accept ? 1 : 0));
    }

    private static Move zhibaaResp(Player p, Integer cardId) {
        return new Move(Move.Kind.ZHIBAA_RESP, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move shiJixi(Player p, Integer costCardId, List<Integer> targets) {
        return new Move(Move.Kind.SHI_JIXI, p.getSeat(), p.getPlayerId(), null, null,
                costCardId, null, targets);
    }

    private static Move guzheng(Player p, Integer cardId) {
        return new Move(Move.Kind.GUZHENG, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move huashen(Player p, String general) {
        return new Move(Move.Kind.HUASHEN, p.getSeat(), p.getPlayerId(), general, null,
                null, null, null);
    }

    private static Move xinsheng(Player p, boolean active) {
        return new Move(Move.Kind.XINSHENG, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(active ? 1 : 0));
    }

    private static Move juzhan(Player p, boolean active) {
        return new Move(Move.Kind.JUZHAN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(active ? 1 : 0));
    }

    private static Move sanshao(Player p, boolean active) {
        return new Move(Move.Kind.SANSHAO, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(active ? 1 : 0));
    }

    private static Move sijun(Player p, boolean active) {
        return new Move(Move.Kind.SIJUN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(active ? 1 : 0));
    }

    private static Move tianjie(Player p, java.util.List<Integer> targets) {
        return new Move(Move.Kind.TIANJIE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, targets);
    }

    private static Move lieshiOther(Player p, int option) {
        return new Move(Move.Kind.LIESHI_OTHER, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(option));
    }

    private static Move daojie(Player p, Integer targetSeat) {
        return new Move(Move.Kind.DAOJIE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, targetSeat == null ? new java.util.ArrayList<>() : java.util.List.of(targetSeat));
    }

    private static Move guangu(Player p, Integer cardId) {
        return new Move(Move.Kind.GUANGU, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move shenjun(Player p, String name, Integer targetSeat) {
        return new Move(Move.Kind.SHENJUN, p.getSeat(), p.getPlayerId(), null, name,
                null, null, targetSeat == null ? new java.util.ArrayList<>() : java.util.List.of(targetSeat));
    }

    private static Move baozu(Player p) {
        return new Move(Move.Kind.BAOZU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, new java.util.ArrayList<>());
    }

    private static Move bolong(Player p, int option) {
        return new Move(Move.Kind.BOLONG, p.getSeat(), p.getPlayerId(), null, null,
                null, null, java.util.List.of(option));
    }

    private static Move bolongGive(Player p, Integer cardId) {
        return new Move(Move.Kind.BOLONG_GIVE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, cardId == null ? new java.util.ArrayList<>() : java.util.List.of(cardId));
    }

    private static Move bolongTake(Player p) {
        return new Move(Move.Kind.BOLONG_TAKE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, new java.util.ArrayList<>());
    }

    private static Move feiyang(Player p, Integer judgeCardId, List<Integer> cardIds) {
        return new Move(Move.Kind.FEIYANG, p.getSeat(), p.getPlayerId(), null, null,
                judgeCardId, cardIds, null);
    }

    /** 孙坚【英魂】：mode=1 令其摸 X 弃 1，mode=2 令其摸 1 弃 X；targetSeat 为空表示放弃 */
    private static Move yinghun(Player p, Integer mode, Integer targetSeat) {
        List<Integer> t = (mode == null || targetSeat == null)
                ? List.of() : List.of(mode, targetSeat);
        return new Move(Move.Kind.YINGHUN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, t);
    }

    /** 孟获【再起】：是否放弃摸牌 */
    private static Move zaiqi(Player p, boolean active) {
        return new Move(Move.Kind.ZAIQI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 庞德【鞬出】：弃置目标的一张牌，cardId 为空表示不发动 */
    private static Move jiandu(Player p, Integer cardId) {
        return new Move(Move.Kind.JIANDU, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    /** 贾诩【乱武】：cardId / targetSeat 为空表示失去 1 点体力 */
    private static Move luanwu(Player p, Integer cardId, Integer targetSeat) {
        return new Move(Move.Kind.LUANWU, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, targetSeat == null ? List.of() : List.of(targetSeat));
    }

    /** 曹丕【行殇】：是否获得阵亡角色的牌 */
    private static Move xingshang(Player p, boolean active) {
        return new Move(Move.Kind.XINGSHANG, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 曹丕【放逐】：targetSeat 为空表示不发动 */
    private static Move fangzhu(Player p, Integer targetSeat) {
        return new Move(Move.Kind.FANGZHU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, targetSeat == null ? List.of() : List.of(targetSeat));
    }

    /** 曹丕【颂威】：是否令主公摸牌 */
    private static Move songwei(Player p, boolean active) {
        return new Move(Move.Kind.SONGWEI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 界·魏延【奇谋】：X 为失去的体力 */
    private static Move qimou(Player p, int x) {
        return new Move(Move.Kind.QIMOU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(x));
    }

    /** 周泰【奋激】：active=true 失去 1 点体力令其摸两张牌 */
    private static Move fenji(Player p, boolean active) {
        return new Move(Move.Kind.FENJI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move lvxinChoice(Player p, int option) {
        return new Move(Move.Kind.LVXIN_CHOICE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    private static Move yaowu(Player p, int option) {
        return new Move(Move.Kind.YAOWU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(option));
    }

    /** 装备牌（武器 / 防具 / 坐骑 / 宝物） */
    private static boolean isEquipCard(Card c) {
        if (c == null) return false;
        CardType.Category cat = c.getType().getCategory();
        return cat == CardType.Category.WEAPON || cat == CardType.Category.ARMOR
                || cat == CardType.Category.PLUS_HORSE || cat == CardType.Category.MINUS_HORSE
                || cat == CardType.Category.TREASURE;
    }

    /** 初始手牌质量：杀 / 闪 / 桃 / 无懈各算 1，普通牌不算，避免机器人无意义换牌 */
    private static int startingHandValue(Player p) {        int value = 0;
        for (Card c : p.getHand()) {
            CardType t = c.getShowType();
            if (t == CardType.TAO || t == CardType.SHAN || t == CardType.WUXIE || t.isSha()) {
                value++;
            }
        }
        return value;
    }

    private static Move mulligan(Player p, boolean active) {
        return new Move(Move.Kind.MULLIGAN, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move xiongmStart(Player p, boolean active) {
        return new Move(Move.Kind.XIONGMU_START, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move xiongmPut(Player p, List<Integer> ids) {
        return new Move(Move.Kind.XIONGMU_PUT, p.getSeat(), p.getPlayerId(), null, null,
                null, ids, null);
    }

    private static Move jiufaStart(Player p, boolean active) {
        return new Move(Move.Kind.JIUFA_START, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move jiufaPick(Player p, Integer cardId) {
        return new Move(Move.Kind.JIUFA_PICK, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move shensu(Player p, List<Integer> choices, Integer equipCardId) {
        return new Move(Move.Kind.SHENSU, p.getSeat(), p.getPlayerId(), null, null,
                equipCardId, choices, null);
    }

    private static Move shensuTarget(Player p, int targetSeat) {
        return new Move(Move.Kind.SHENSU_TARGET, p.getSeat(), p.getPlayerId(), null, null,
                targetSeat, null, null);
    }

    private static Move jushou(Player p, boolean active) {
        return new Move(Move.Kind.JUSHOU, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move jushouChoice(Player p, int option, int cardId) {
        return new Move(Move.Kind.JUSHOU_CHOICE, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, List.of(option));
    }

    private static Move jiewei(Player p) {
        return new Move(Move.Kind.JIEWEI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, null);
    }

    private static Move pojun(Player p, List<Integer> ids) {
        return new Move(Move.Kind.POJUN, p.getSeat(), p.getPlayerId(), null, null,
                null, ids == null ? List.of() : ids, null);
    }

    private static Move respond(Player p, Integer cardId) {
        return new Move(Move.Kind.RESPOND, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move pick(Player p, int cardId) {
        return new Move(Move.Kind.PICK, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    private static Move discard(Player p, List<Integer> ids) {
        return new Move(Move.Kind.DISCARD, p.getSeat(), p.getPlayerId(), null, null,
                null, ids, null);
    }

    private static Move recast(Player p, int cardId) {
        return new Move(Move.Kind.RECAST, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    /** 补粮：toSeat == null 表示留在自己的【木牛流马】下 */
    private static Move liang(Player p, int cardId, Integer toSeat) {
        return new Move(Move.Kind.LIANG, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, toSeat == null ? List.of() : List.of(toSeat));
    }

    private static Move endPlay(Player p) {
        return new Move(Move.Kind.END_PLAY, p.getSeat(), p.getPlayerId(), null, null,
                null, null, null);
    }

    private static Move qixingInit(Player p, List<Integer> ids) {
        return new Move(Move.Kind.QIXING_INIT, p.getSeat(), p.getPlayerId(), null, null,
                null, ids, null);
    }

    private static Move qixingReplace(Player p, List<Integer> handIds, List<Integer> starIds) {
        return new Move(Move.Kind.QIXING_REPLACE, p.getSeat(), p.getPlayerId(), null, null,
                null, handIds, starIds);
    }

    private static Move guidao(Player p, Integer cardId) {
        return new Move(Move.Kind.GUIDAO, p.getSeat(), p.getPlayerId(), null, null, cardId, null, null);
    }

    private static Move leiji(Player p, Integer targetSeat) {
        return new Move(Move.Kind.LEIJI, p.getSeat(), p.getPlayerId(), null, null, null, null,
                targetSeat == null ? null : List.of(targetSeat));
    }

    private static Move fanjianSuit(Player p, Suit suit) {
        return new Move(Move.Kind.FANJIAN_SUIT, p.getSeat(), p.getPlayerId(), null,
                suit == null ? "SPADE" : suit.name(), null, null, null);
    }

    private static Move huangtian(Player p, Integer cardId) {
        return new Move(Move.Kind.HUANGTIAN, p.getSeat(), p.getPlayerId(), null, null, cardId, null, null);
    }

    private static Move skill(Player p, String name, List<Integer> cardIds, List<Integer> targets) {
        return new Move(Move.Kind.SKILL, p.getSeat(), p.getPlayerId(), null, name, null, cardIds, targets);
    }

    private static Move skill(Player p, String name, List<Integer> targets) {
        return new Move(Move.Kind.SKILL, p.getSeat(), p.getPlayerId(), null, name,
                null, null, targets);
    }

    private static Move shelie(Player p, List<Integer> ids) {
        return new Move(Move.Kind.SHELIE, p.getSeat(), p.getPlayerId(), null, null,
                null, ids, null);
    }

    /** 攻心处置：choice=1 弃置，choice=2 放牌堆顶，null 放弃 */
    /** 遗计：把这张牌交给 toSeat；cardId 为空表示放弃 */
    private static Move yiji(Player p, Integer cardId, Integer toSeat) {
        return new Move(Move.Kind.YIJI, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, toSeat == null ? List.of() : List.of(toSeat));
    }

    /** 突袭：优先挑手牌最多的敌人，最多两名；一个敌人都没有就放弃 */
    private static List<Integer> tuxiTargets(Game g, Player me, Pending pd) {
        RoleRead read = RoleRead.of(g, me);
        List<Player> enemies = read.enemiesOf(g, me);
        List<Integer> seats = new ArrayList<>();
        for (Player e : enemies) {
            if (e == null || !e.isAlive() || e.getSeat() == me.getSeat()) continue;
            if (e.getHand().isEmpty()) continue;
            if (!pd.getOptions().contains(e.getSeat())) continue;
            seats.add(e.getSeat());
        }
        seats.sort(Comparator.comparingInt((Integer s2) -> {
            Player t = g.playerAt(s2);
            return t == null ? -1 : t.getHand().size();
        }).reversed());
        return seats.size() > 2 ? new ArrayList<>(seats.subList(0, 2)) : seats;
    }

    /** 刚烈二选一：血量吃紧就弃牌，血厚就吃这 1 点伤害 */
    /** 【鬼道】电脑决策：只在自己判定时用黑桃救雷击、或用非黑桃 2-9 躲开闪电 */
    private static Move guidaoChoice(Game g, Player p, Pending pd) {
        Card judge = pd.getSourceCard();
        List<Integer> opts = pd.getOptions() == null ? List.of() : pd.getOptions();
        if (judge == null || opts.isEmpty() || pd.getTargetSeat() != p.getSeat()) {
            return guidao(p, null);
        }
        String reason = pd.getJudgeReason() == null ? "" : pd.getJudgeReason();
        List<Card> black = p.getHand().stream()
                .filter(c -> opts.contains(c.getId()))
                .collect(Collectors.toList());
        Card pick = null;
        if (reason.contains("雷击")) {
            // 雷击要黑桃：没有黑桃时退而求其次拿梅花（回 1 血 + 1 点伤害）
            if (judge.getSuit() != Suit.SPADE) {
                pick = black.stream().filter(c -> c.getSuit() == Suit.SPADE).findFirst().orElse(null);
                if (pick == null && judge.getSuit() != Suit.CLUB) {
                    pick = black.stream().filter(c -> c.getSuit() == Suit.CLUB).findFirst().orElse(null);
                }
            }
        } else if (reason.contains("闪电")) {
            boolean hit = judge.getSuit() == Suit.SPADE
                    && judge.getPoint() >= 2 && judge.getPoint() <= 9;
            if (hit) {
                pick = black.stream()
                        .filter(c -> !(c.getSuit() == Suit.SPADE
                                && c.getPoint() >= 2 && c.getPoint() <= 9))
                        .findFirst().orElse(null);
            }
        }
        return guidao(p, pick == null ? null : pick.getId());
    }

    private static int ganglieChoiceOf(Player p, Pending pd) {
        boolean canDiscard = pd.getOptions() != null && pd.getOptions().contains(1);
        if (!canDiscard) return 2;
        return p.getHp() <= 2 ? 1 : 2;
    }

    /** 手里点数最大的牌（拼点用） */
    private static Card biggestPoint(Player p) {
        Card best = null;
        for (Card c : p.getHand()) {
            if (best == null || c.getPoint() > best.getPoint()) best = c;
        }
        return best;
    }

    /** 烈刃：cardId 为空表示放弃拼点 */
    private static Move lieren(Player p, Integer cardId) {
        return new Move(Move.Kind.LIEREN, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, null);
    }

    /** 突袭：targets 为要拿手牌的座位 */
    private static Move tuxi(Player p, List<Integer> seats) {
        return new Move(Move.Kind.TUXI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, seats);
    }

    /** 连营：active=true 摸一张牌 */
    private static Move lianying(Player p, boolean active) {
        return new Move(Move.Kind.LIANYING, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 刚烈：active=true 进行判定 */
    private static Move ganglie(Player p, boolean active) {
        return new Move(Move.Kind.GANGLIE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    /** 刚烈二选一：1 = 弃两张手牌，2 = 受 1 点伤害 */
    private static Move ganglieChoice(Player p, int choice) {
        return new Move(Move.Kind.GANGLIE_CHOICE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(choice));
    }

    /** 裸衣：active=true 少摸一张换伤害 +1 */
    private static Move luoyi(Player p, boolean active) {
        return new Move(Move.Kind.LUOYI, p.getSeat(), p.getPlayerId(), null, null,
                null, null, List.of(active ? 1 : 0));
    }

    private static Move gongxin(Player p, Integer cardId, Integer choice) {
        return new Move(Move.Kind.GONGXIN, p.getSeat(), p.getPlayerId(), null, null,
                cardId, null, choice == null ? List.of() : List.of(choice));
    }

    private static Move endPhase(Player p) {
        return new Move(Move.Kind.END_PHASE, p.getSeat(), p.getPlayerId(), null, null,
                null, null, null);
    }

    // ==================== 身份推测 ====================

    /**
     * 电脑可见的信息模型：
     * - 主公身份、阵亡者身份、自己的身份是公开 / 私有已知信息；
     * - 其他存活玩家的身份一律未知，只能根据战况日志里的攻击、救援等行为推测。
     */
    private static final class RoleRead {
        private static final Pattern DAMAGE =
                Pattern.compile("【(.+?)】受到 .*?伤害（来自【(.+?)】）");
        private static final Pattern PEACH =
                Pattern.compile("^【(.+?)】.*救援【(.+?)】");
        private static final Pattern RENDE =
                Pattern.compile("^【仁德】(.+?) 将 .*?交给【(.+?)】");

        private final int n;
        private final double[] side;
        private final Role[] known;
        private final int[] hostileToMe;
        private final int[] helpToMe;
        private final int fallbackSeat;
        private final Player me;

        static RoleRead of(Game g, Player me) {
            return new RoleRead(g, me);
        }

        private RoleRead(Game g, Player me) {
            this.me = me;
            this.n = g.getPlayers().size();
            this.side = new double[n];
            this.known = new Role[n];
            this.hostileToMe = new int[n];
            this.helpToMe = new int[n];
            Map<String, Integer> byName = new HashMap<>();
            for (Player p : g.getPlayers()) byName.putIfAbsent(p.getName(), p.getSeat());

            // 龙虎斗阵营全公开（1/4 号位为龙、2/3 号位为虎），机器人直接按阵营找敌人
            boolean dragonTiger = g.isDragonTiger();
            // 斗地主：地主 / 农民身份全公开，电脑直接按阵营找敌人
            boolean openRoles = dragonTiger || g.isDouDizhu();
            for (Player p : g.getPlayers()) {
                int s = p.getSeat();
                // 主公与已阵亡/退出者身份公开；自己的身份当然已知。
                if (openRoles || p.getRole() == Role.LORD || !p.isAlive() || p == me) {
                    known[s] = p.getRole();
                }
                if (known[s] != null) side[s] = sideOfKnownRole(known[s]);
                if (p == me && side[s] == 0 && me.getRole() != Role.SPY) {
                    side[s] = me.getRole() == Role.REBEL ? -1 : 1;
                }
            }

            int[][] hostile = new int[n][n];
            int[][] help = new int[n][n];
            for (LogEntry e : g.getLogs()) {
                Matcher m = DAMAGE.matcher(e.getText());
                while (m.find()) {
                    Integer t = byName.get(m.group(1));
                    Integer src = byName.get(m.group(2));
                    if (t == null || src == null || t.equals(src)) continue;
                    hostile[src][t]++;
                    hostile[t][src]++;
                    if (t.equals(me.getSeat())) hostileToMe[src]++;
                    if (src.equals(me.getSeat())) hostileToMe[t]++;
                }
                m = PEACH.matcher(e.getText());
                while (m.find()) {
                    Integer helper = byName.get(m.group(1));
                    Integer dying = byName.get(m.group(2));
                    if (helper == null || dying == null || helper.equals(dying)) continue;
                    help[helper][dying]++;
                    help[dying][helper]++;
                    if (dying.equals(me.getSeat())) helpToMe[helper]++;
                }
                m = RENDE.matcher(e.getText());
                while (m.find()) {
                    Integer giver = byName.get(m.group(1));
                    Integer taker = byName.get(m.group(2));
                    if (giver == null || taker == null || giver.equals(taker)) continue;
                    help[giver][taker]++;
                    help[taker][giver]++;
                    if (taker.equals(me.getSeat())) helpToMe[giver]++;
                }
            }

            // 已知阵营先稳定，再让相邻行为逐步扩散：攻击=异阵营，救援/给牌=同阵营。
            for (int iter = 0; iter < 5; iter++) {
                for (int i = 0; i < n; i++) {
                    if (known[i] != null || Math.abs(side[i]) >= 0.999) continue;
                    double v = side[i];
                    for (int j = 0; j < n; j++) {
                        if (i == j || known[j] == null) continue;
                        double sign = side[j];
                        if (Math.abs(sign) < 0.35) continue;
                        double good = sign > 0 ? 1 : -1;
                        int h = hostile[i][j];
                        int hp = help[i][j];
                        if (h > 0) {
                            v += 0.12 * Math.min(3, h) * (-good - v);
                        }
                        if (hp > 0) {
                            v += 0.08 * Math.min(3, hp) * (good - v);
                        }
                    }
                    side[i] = Math.max(-1, Math.min(1, v));
                }
                // 未知玩家之间的行为也构成相对阵营，等某一方被锚定后再传播。
                for (int i = 0; i < n; i++) {
                    if (known[i] != null || Math.abs(side[i]) < 0.35) continue;
                    for (int j = 0; j < n; j++) {
                        if (i == j || known[j] != null || Math.abs(side[j]) >= 0.999) continue;
                        int h = hostile[i][j];
                        int hp = help[i][j];
                        double v = side[j];
                        if (h > 0) v += 0.08 * Math.min(3, h) * (-side[i] - v);
                        if (hp > 0) v += 0.05 * Math.min(3, hp) * (side[i] - v);
                        side[j] = Math.max(-1, Math.min(1, v));
                    }
                }
            }

            int best = -1;
            double bestScore = -1e9;
            boolean hasEnemy = false;
            for (Player p : g.getPlayers()) {
                if (p == me || !p.isAlive() || p.isQuit()) continue;
                double sc = rawEnemyScore(g, p);
                if (sc > 0.25) { hasEnemy = true; break; }
                if (sc > bestScore) { bestScore = sc; best = p.getSeat(); }
            }
            this.fallbackSeat = hasEnemy ? -1 : best;
        }

        private double sideOfKnownRole(Role r) {
            if (r == Role.LORD || r == Role.LOYAL) return 1;
            if (r == Role.REBEL) return -1;
            return 0;
        }

        private double rawEnemyScore(Game g, Player other) {
            if (known[other.getSeat()] != null) {
                return exactEnemy(me.getRole(), known[other.getSeat()], alive(g)) ? 2 : -2;
            }
            double v = side[other.getSeat()];
            double base;
            if (me.getRole() == Role.REBEL) {
                // 反贼已知主公是敌人；正 side 更可能是主忠，负 side 更可能是同伙。
                base = v;
            } else if (me.getRole() == Role.SPY) {
                // 内奸优先打更像反贼的人（对主公侧为负）。
                base = -v;
            } else {
                base = -v;
            }
            double personal = 0.28 * hostileToMe[other.getSeat()]
                    - 0.18 * helpToMe[other.getSeat()];
            if (me.getRole() == Role.REBEL) personal = -personal;
            if (me.getRole() == Role.SPY) {
                long aliveNow = alive(g);
                if (aliveNow <= 2) base += 0.8;
            }
            return base + personal;
        }

        private boolean isEnemy(Game g, Player other) {
            if (other == me) return false;
            if (known[other.getSeat()] != null) {
                return exactEnemy(me.getRole(), known[other.getSeat()], alive(g));
            }
            double score = rawEnemyScore(g, other);
            return score > 0.25 || (fallbackSeat >= 0 && other.getSeat() == fallbackSeat);
        }

        private List<Player> enemiesOf(Game g, Player me) {
            List<Player> out = new ArrayList<>();
            List<Player> suspects = new ArrayList<>();
            for (Player p : g.getPlayers()) {
                if (p.getSeat() == me.getSeat() || !p.isAlive() || p.isQuit()) continue;
                if (isEnemy(g, p)) out.add(p);
                else suspects.add(p);
            }
            if (!out.isEmpty()) {
                out.sort(Comparator
                        .comparingDouble((Player p) -> -rawEnemyScore(g, p))
                        .thenComparingInt(Player::getHp)
                        .thenComparingInt(Player::getSeat));
                return out;
            }
            // 没有足够把握时不把所有身份当成已知，只挑当前行为最可疑的一名玩家试探。
            if (suspects.isEmpty()) return out;
            suspects.sort(Comparator
                    .comparingDouble((Player p) -> -rawEnemyScore(g, p))
                    .thenComparingInt(Player::getHp)
                    .thenComparingInt(Player::getSeat));
            return List.of(suspects.get(0));
        }
    }

    private static boolean exactEnemy(Role a, Role b, long alive) {
        // 龙虎斗：同阵营为友，另一阵营为敌（不存在内奸跳边）
        if (a == Role.DRAGON || a == Role.TIGER) {
            return b != a;
        }
        // 斗地主：地主 vs 农民，另一边全是敌人
        if (a == Role.LANDLORD || a == Role.FARMER) {
            return b != a;
        }
        if (a == Role.SPY) {
            if (b == Role.REBEL) return true;
            return alive <= 2 && b != Role.SPY;
        }
        boolean meGood = a == Role.LORD || a == Role.LOYAL;
        boolean otGood = b == Role.LORD || b == Role.LOYAL;
        if (b == Role.SPY) return true;
        return meGood != otGood;
    }

    private static long alive(Game g) {
        return g.getPlayers().stream().filter(Player::isAlive).count();
    }

    // ==================== 入口 ====================

    /** 电脑选将：自由模式随机挑一个，其他模式固定取第一个候选 */
    private static String robotGeneral(Game g, Player p) {
        return g.isFreeMode()
                ? p.getCandidates().get(ThreadLocalRandom.current().nextInt(p.getCandidates().size()))
                : p.getCandidates().get(0);
    }

    /** 该电脑玩家此刻该做什么；null 表示无需动作（等待真人）。 */
    public static Move next(Game g) {
        if (g.getStatus() == GameStatus.CHOOSING) {
            Player lord = g.getPlayers().stream()
                    .filter(x -> x.getRole() == Role.LORD)
                    .findFirst().orElse(null);
            // 身份局：主公没选完之前，其他电脑必须等待（主公是真人时，整桌都等真人）
            if (lord != null && !lord.isGeneralPicked()) {
                if (lord.isRobot() && !lord.getCandidates().isEmpty()) {
                    return choose(lord, robotGeneral(g, lord));
                }
                return null;
            }
            for (Player p : g.getPlayers()) {
                if (p.isRobot() && !p.isGeneralPicked() && !p.getCandidates().isEmpty()) {
                    return choose(p, robotGeneral(g, p));
                }
            }
            return null;
        }
        if (!g.isPlaying()) return null;

        // 投降投票：轮到电脑队友表决时一律投同意（真人发起后不会被电脑卡住）
        SurrenderVote sv = g.getSurrender();
        if (sv != null) {
            for (Integer vs : sv.getWaitSeats()) {
                Player voter = g.playerAt(vs);
                if (voter != null && voter.isRobot() && voter.isAlive()) {
                    return surrenderVote(voter, true);
                }
            }
        }

        Pending pd = g.getPending();
        if (pd != null) {
            Player who = g.playerAt(pd.getSeat());
            if (who == null || !who.isRobot() || !who.isAlive()) return null;
            if (pd.getType() == Pending.Type.QIXING_INIT) {
                List<Integer> ids = who.getHand().stream()
                        .filter(c -> pd.getOptions().contains(c.getId()))
                        .sorted(Comparator.comparingInt((Card c) -> valueOf(c.getType())).reversed())
                        .limit(4).map(Card::getId).collect(Collectors.toList());
                return ids.size() == 4 ? qixingInit(who, ids) : null;
            }
            if (pd.getType() == Pending.Type.QIXING_REPLACE) {
                // 电脑简单跳过七星替换
                return qixingReplace(who, List.of(), List.of());
            }
            if (pd.getType() == Pending.Type.SHELIE) {
                return shelie(who, bestShelieIds(pd));
            }
            if (pd.getType() == Pending.Type.GONGXIN) {
                return gongxinChoice(g, who, pd);
            }
            if (pd.getType() == Pending.Type.YIJI) {
                List<Integer> ids = pd.getOptions() == null ? List.of() : pd.getOptions();
                return ids.isEmpty() ? yiji(who, null, null) : yiji(who, ids.get(0), who.getSeat());
            }
            if (pd.getType() == Pending.Type.LUOYI) {
                // 手里有【杀】或【决斗】且场上还有敌人时，少摸一张换 +1 伤害更划算
                boolean worth = who.getHand().stream()
                        .anyMatch(c -> c.getType().isSha() || c.getType() == CardType.JUEDOU);
                return luoyi(who, worth);
            }
            if (pd.getType() == Pending.Type.LIEREN) {
                // 手里点数够大才拼点，否则放弃（拼点牌会被丢掉）
                Card best = biggestPoint(who);
                if (best == null || best.getPoint() < 9) return lieren(who, null);
                return lieren(who, best.getId());
            }
            if (pd.getType() == Pending.Type.LIEREN_RESP) {
                // 被拼点：必须出牌，出点数最大的
                Card best = biggestPoint(who);
                return lieren(who, best == null ? null : best.getId());
            }
            if (pd.getType() == Pending.Type.TUXI) {
                return tuxi(who, tuxiTargets(g, who, pd));
            }
            if (pd.getType() == Pending.Type.GANGLIE) {
                // 判定不消耗牌，只要能判定就判定
                return ganglie(who, true);
            }
            if (pd.getType() == Pending.Type.GANGLIE_CHOICE) {
                return ganglieChoice(who, ganglieChoiceOf(who, pd));
            }
            if (pd.getType() == Pending.Type.LIANYING) {
                // 白摸一张，永远发动
                return lianying(who, true);
            }
            if (pd.getType() == Pending.Type.GUIDAO) {
                return guidaoChoice(g, who, pd);
            }
            if (pd.getType() == Pending.Type.LEIJI) {
                // 判定黑桃是 2 点伤害、梅花是回血 + 1 点伤害，没有不打的理由；
                // 优先劈残血的敌人
                Player t = weakest(RoleRead.of(g, who).enemiesOf(g, who));
                return leiji(who, t == null ? null : t.getSeat());
            }
            if (pd.getType() == Pending.Type.GUANXING) {
                // 电脑不改顺序：原样放回牌堆顶
                List<Integer> ids = pd.getOptions() == null ? List.of() : pd.getOptions();
                return guanxing(who, ids, List.of());
            }
            if (pd.getType() == Pending.Type.DUANMAI) {
                // 优先封锁敌方里最可能濒死 / 最需要桃的角色
                Player t = weakest(RoleRead.of(g, who).enemiesOf(g, who));
                return duanmai(who, t == null ? null : t.getSeat());
            }
            if (pd.getType() == Pending.Type.FENJI) {
                Player victim = g.playerAt(pd.getTargetSeat());
                boolean ally = victim != null
                        && (victim.getSeat() == who.getSeat()
                        || !RoleRead.of(g, who).isEnemy(g, victim));
                // 1 点体力换队友两张牌；自己只剩 1 点体力时不冒险
                return fenji(who, ally && who.getHp() > 1);
            }
            if (pd.getType() == Pending.Type.CONGJIAN) {
                // 有队友目标时交一张最便宜的牌换摸牌；装备优先（摸两张）
                Player best = null;
                for (Integer seat : pd.getSeatOptions()) {
                    Player t = g.playerAt(seat);
                    if (t == null || !t.isAlive()) continue;
                    if (best == null || (!RoleRead.of(g, who).isEnemy(g, t)
                            && RoleRead.of(g, who).isEnemy(g, best))) {
                        best = t;
                    }
                }
                if (best == null) return congjian(who, null, null);
                // 装备优先：交装备牌可以从谏摸两张；没有装备再交非基本牌 / 最便宜的牌
                Card give = who.getAllEquips().stream()
                        .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .orElse(null);
                if (give == null) {
                    give = who.getHand().stream()
                            .filter(c -> c.getType().getCategory() != CardType.Category.BASIC)
                            .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                            .orElse(null);
                }
                if (give == null) {
                    give = who.getHand().stream()
                            .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                            .orElse(null);
                }
                return give == null ? congjian(who, null, null)
                        : congjian(who, give.getId(), best.getSeat());
            }
            if (pd.getType() == Pending.Type.KUANGGU) {
                // 受伤且体力不健康就回血，否则摸牌
                return kuanggu(who, who.getHp() < who.getMaxHp()
                        && who.getHp() <= 2 ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.LIULI) {
                // 电脑大乔不主动用流离（省牌）
                return liuli(who, null, null);
            }
            if (pd.getType() == Pending.Type.TIANXIANG) {
                return tianxiangDecision(g, who, pd);
            }
            if (pd.getType() == Pending.Type.TIANXIANG_CHOICE) {
                Player pick = g.playerAt(pd.getTargetSeat());
                if (pick == null) return tianxiangChoice(who, 1);
                // 敌人走选项一（实打实的 1 点伤害），友军走选项二（只失去体力并拿到牌）
                return tianxiangChoice(who, RoleRead.of(g, who).isEnemy(g, pick) ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.FANJIAN_SUIT) {
                // 电脑不知道周瑜手里的牌，随机报一个花色
                Suit[] all = {Suit.SPADE, Suit.HEART, Suit.CLUB, Suit.DIAMOND};
                return fanjianSuit(who, all[ThreadLocalRandom.current().nextInt(all.length)]);
            }
            if (pd.getType() == Pending.Type.LVXIN_CHOICE) {
                // 目标是自己人就让他摸牌，是敌人就让他随机弃牌
                Player target = g.playerAt(pd.getTargetSeat());
                boolean enemy = target != null && RoleRead.of(g, who).isEnemy(g, target);
                return lvxinChoice(who, enemy ? 2 : 1);
            }
            if (pd.getType() == Pending.Type.YAOWU) {
                // 受伤就回血，没受伤就摸牌
                return yaowu(who, who.isWounded() ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.MULLIGAN) {
                // 初始手牌里几乎没有能立刻保命 / 输出的牌时才换一批
                return mulligan(who, startingHandValue(who) <= 1);
            }
            if (pd.getType() == Pending.Type.DIZHU_BID) {
                return bid(who, chooseBidScore(who, pd));
            }
            if (pd.getType() == Pending.Type.FARMER_REWARD) {
                // 满血摸牌，受伤回血
                return farmerReward(who, !who.isWounded());
            }
            if (pd.getType() == Pending.Type.XIONGMU_START) {
                return xiongmStart(who, true);
            }
            if (pd.getType() == Pending.Type.XIONGMU_PUT) {
                // 电脑不主动换牌，只享受「摸至体力上限」
                return xiongmPut(who, List.of());
            }
            if (pd.getType() == Pending.Type.JIUFA_START) {
                return jiufaStart(who, true);
            }
            if (pd.getType() == Pending.Type.JIUFA_PICK) {
                List<Integer> ids = pd.getOptions() == null ? List.of() : pd.getOptions();
                return jiufaPick(who, ids.isEmpty() ? null : ids.get(0));
            }
            if (pd.getType() == Pending.Type.SHENSU) {
                // 神速第 1 项：跳过判定和摸牌，白赚一张无距离【杀】；不主动翻面
                return shensu(who, List.of(1), null);
            }
            if (pd.getType() == Pending.Type.SHENSU_TARGET) {
                List<Player> candidates = pd.getSeatOptions().stream().map(g::playerAt)
                        .filter(x -> x != null && x.isAlive()).collect(Collectors.toList());
                List<Player> enemies = candidates.stream()
                        .filter(x -> RoleRead.of(g, who).isEnemy(g, x)).collect(Collectors.toList());
                Player t = weakest(enemies.isEmpty() ? candidates : enemies);
                return t == null ? null : shensuTarget(who, t.getSeat());
            }
            if (pd.getType() == Pending.Type.JUSHOU) {
                // 手牌少、体力够时才翻面摸四张
                return jushou(who, who.getHand().size() <= 3 && who.getHp() >= 2);
            }
            if (pd.getType() == Pending.Type.JUSHOU_CHOICE) {
                int option = pd.getOptions().contains(1) ? 1 : 2;
                Card pick = who.getHand().stream()
                        .filter(c -> option == 1 ? !isEquipCard(c) : isEquipCard(c))
                        .findFirst().orElse(null);
                return pick == null ? null : jushouChoice(who, option, pick.getId());
            }
            if (pd.getType() == Pending.Type.JIEWEI) {
                // 电脑默认放弃解围的弃牌 + 移牌
                return jiewei(who);
            }
            if (pd.getType() == Pending.Type.SHUANGXIONG) {
                // 手牌不是空的就赌一次判定，多一张牌且获得转化能力
                return shuangxiong(who, !who.getHand().isEmpty());
            }
            if (pd.getType() == Pending.Type.BENGKUI) {
                // 体力还够时优先减上限，避免当场进入濒死
                return bengkui(who, who.getHp() > 1 ? 2 : 1);
            }
            if (pd.getType() == Pending.Type.BAONUE) {
                return baonue(who, true);
            }
            if (pd.getType() == Pending.Type.ZHIJI) {
                return zhiji(who, who.isWounded() ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.FEIYANG) {
                // 判定区有闪电 / 多张延时锦囊、且手牌宽裕时才发动；弃最便宜的两张
                boolean lightning = who.getJudges().stream().anyMatch(c ->
                        c.getShowType() == CardType.SHANDIAN
                                || c.getShowType() == CardType.DASHANDIAN);
                boolean worth = who.getHand().size() >= 2
                        && (lightning || who.getJudges().size() >= 2 || who.getHand().size() >= 5);
                if (!worth) return feiyang(who, null, List.of());
                // 优先跳过最危险的判定：闪电 / 大闪电 > 乐不思蜀 > 兵粮寸断
                Card skip = who.getJudges().stream()
                        .min(Comparator.comparingInt(c -> switch (c.getShowType()) {
                            case SHANDIAN, DASHANDIAN -> 0;
                            case LEIBU -> 1;
                            case BINGLIANG -> 2;
                            default -> 3;
                        })).orElse(null);
                List<Integer> ids = who.getHand().stream()
                        .sorted(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .limit(2).map(Card::getId).collect(Collectors.toList());
                return skip != null && ids.size() == 2
                        ? feiyang(who, skip.getId(), ids) : feiyang(who, null, List.of());
            }
            if (pd.getType() == Pending.Type.HAOSHI) {
                // 队友手牌少时多摸两张分牌；否则正常摸牌
                boolean allyLow = g.getPlayers().stream().anyMatch(t -> t != null && t.isAlive()
                        && t.getSeat() != who.getSeat() && !RoleRead.of(g, who).isEnemy(g, t)
                        && t.getHand().size() <= 2);
                return haoshi(who, allyLow && who.getHand().size() >= 3);
            }
            if (pd.getType() == Pending.Type.HAOSHI_GIVE) {
                int need = Math.max(1, pd.getNeed());
                List<Integer> ids = who.getHand().stream()
                        .sorted(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .limit(need).map(Card::getId).collect(Collectors.toList());
                Integer to = pd.getSeatOptions() == null || pd.getSeatOptions().isEmpty()
                        ? null : pd.getSeatOptions().get(0);
                return haoshiGive(who, ids, to);
            }
            if (pd.getType() == Pending.Type.DIMENG) {
                int need = Math.max(0, pd.getNeed());
                List<Integer> ids = who.getHand().stream()
                        .sorted(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .limit(need).map(Card::getId).collect(Collectors.toList());
                return dimeng(who, ids);
            }
            if (pd.getType() == Pending.Type.QIAOBIAN) {
                Phase ph = g.getPhase();
                boolean accept = false;
                if (ph == Phase.JUDGE) accept = !who.getJudges().isEmpty() && who.getHand().size() >= 3;
                else if (ph == Phase.DRAW) accept = who.getHand().size() >= 2
                        && g.getPlayers().stream().anyMatch(t -> t != null && t.isAlive()
                        && t.getSeat() != who.getSeat() && !t.getHand().isEmpty());
                else if (ph == Phase.DISCARD) {
                    int limit = Math.max(0, who.getHp());
                    accept = who.getHand().size() >= limit + 2 && who.getHand().size() >= 2;
                }
                if (!accept) return qiaobian(who, List.of());
                Card cost = who.getHand().stream()
                        .min(Comparator.comparingInt((Card c) -> valueOf(c.getType()))).orElse(null);
                return qiaobian(who, cost == null ? List.of() : List.of(cost.getId()));
            }
            if (pd.getType() == Pending.Type.QIAOBIAN_TAKE) {
                List<Integer> seats = new ArrayList<>();
                RoleRead rr = RoleRead.of(g, who);
                for (Integer s : pd.getOptions()) {
                    Player t = g.playerAt(s);
                    if (t != null && t.isAlive() && !t.getHand().isEmpty()
                            && rr.isEnemy(g, t)) seats.add(s);
                }
                if (seats.isEmpty()) {
                    for (Integer s : pd.getOptions()) {
                        Player t = g.playerAt(s);
                        if (t != null && t.isAlive() && !t.getHand().isEmpty()) seats.add(s);
                    }
                }
                return qiaobianTake(who, seats.stream().limit(2).collect(Collectors.toList()));
            }
            if (pd.getType() == Pending.Type.QIAOBIAN_MOVE) {
                // 电脑不主动移牌，直接放弃
                return qiaobianMove(who, null, null);
            }
            if (pd.getType() == Pending.Type.TUNTIAN) {
                return tuntian(who, true);
            }
            if (pd.getType() == Pending.Type.XIANGLE) {
                Player target = g.playerAt(pd.getTargetSeat());
                RoleRead rr = RoleRead.of(g, who);
                boolean enemy = target != null && rr.isEnemy(g, target);
                if (!enemy) return xiangle(who, null);
                Card cost = who.getHand().stream()
                        .filter(c -> c.getShowType().isBasic())
                        .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .orElse(null);
                return xiangle(who, cost == null ? null : cost.getId());
            }
            if (pd.getType() == Pending.Type.FANGQUAN) {
                // 手牌少 / 没有可出的牌时跳过出牌阶段，把机会让给队友
                boolean hasPlayable = who.getHand().stream().anyMatch(c ->
                        c.getType().isSha() || c.getType() == CardType.JUEDOU
                                || c.getType() == CardType.WUZHONG
                                || c.getType() == CardType.TAOYUAN);
                return fangquan(who, !hasPlayable || who.getHand().size() <= 2);
            }
            if (pd.getType() == Pending.Type.FANGQUAN_END) {
                RoleRead rr = RoleRead.of(g, who);
                Player best = null;
                for (Integer s : pd.getSeatOptions()) {
                    Player t = g.playerAt(s);
                    if (t == null || !t.isAlive() || rr.isEnemy(g, t)) continue;
                    if (best == null || t.getHandCount() < best.getHandCount()) best = t;
                }
                if (best == null) return fangquanEnd(who, null, null);
                Card cost = who.getHand().stream()
                        .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .orElse(null);
                return cost == null ? fangquanEnd(who, null, null)
                        : fangquanEnd(who, cost.getId(), best.getSeat());
            }
            if (pd.getType() == Pending.Type.JIJIANG) {
                Player lord = g.playerAt(pd.getSourceSeat());
                boolean ally = lord != null && !RoleRead.of(g, who).isEnemy(g, lord);
                if (!ally) return jijiang(who, null, null);
                Integer id = pd.getOptions().isEmpty() ? null : pd.getOptions().get(0);
                return jijiang(who, id, null);
            }
            if (pd.getType() == Pending.Type.ZHIBAA_ACCEPT) {
                Player asker = g.playerAt(pd.getSourceSeat());
                boolean enemy = asker != null && RoleRead.of(g, who).isEnemy(g, asker);
                return zhibaaAccept(who, !enemy);
            }
            if (pd.getType() == Pending.Type.ZHIBAA_RESP) {
                Card best = biggestPoint(who);
                return zhibaaResp(who, best == null ? null : best.getId());
            }
            if (pd.getType() == Pending.Type.SHI_JIXI) {
                Player current = g.playerAt(pd.getSourceSeat());
                if (current == null) return shiJixi(who, null, null);
                List<Integer> chosen = new java.util.ArrayList<>();
                RoleRead rr = RoleRead.of(g, who);
                for (Integer s : pd.getSeatOptions()) {
                    Player t = g.playerAt(s);
                    if (t != null && t.isAlive() && rr.isEnemy(g, t)) chosen.add(s);
                }
                if (chosen.isEmpty()) return shiJixi(who, null, null);
                Card cost = pd.getRevealedCards() == null ? null
                        : pd.getRevealedCards().stream()
                        .min(Comparator.comparingInt((Card c) -> valueOf(c.getType()))).orElse(null);
                Integer costId = cost != null ? cost.getId()
                        : (!current.getHand().isEmpty() ? -1 : null);
                return costId == null ? shiJixi(who, null, null)
                        : shiJixi(who, costId, chosen);
            }
            if (pd.getType() == Pending.Type.GUZHENG) {
                Player target = g.playerAt(pd.getSourceSeat());
                RoleRead rr = RoleRead.of(g, who);
                boolean ally = target != null && !rr.isEnemy(g, target);
                List<Integer> opts = pd.getOptions() == null ? List.of() : pd.getOptions();
                if (opts.isEmpty()) return guzheng(who, null);
                if (!ally && opts.size() <= 1) return guzheng(who, null);
                Card give = (pd.getRevealedCards() == null ? List.<Card>of() : pd.getRevealedCards())
                        .stream().min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                        .orElse(null);
                return guzheng(who, give == null ? opts.get(0) : give.getId());
            }
            if (pd.getType() == Pending.Type.HUASHEN) {
                // 电脑不主动更换化身，保持当前亮出的化身牌
                return huashen(who, null);
            }
            if (pd.getType() == Pending.Type.XINSHENG) {
                return xinsheng(who, true);
            }
            if (pd.getType() == Pending.Type.JUZHAN_YANG) {
                Player src = g.playerAt(pd.getSourceSeat());
                boolean enemy = src != null && RoleRead.of(g, who).isEnemy(g, src);
                return juzhan(who, enemy);
            }
            if (pd.getType() == Pending.Type.JUZHAN_YIN) {
                Player t = g.playerAt(pd.getSourceSeat());
                boolean enemy = t != null && RoleRead.of(g, who).isEnemy(g, t);
                return juzhan(who, enemy);
            }
            if (pd.getType() == Pending.Type.YINGHUN) {
                // 英魂：优先让手牌最多的敌人弃 X 张；没有敌人就帮手牌最少的队友摸 X 张
                Player enemy = null;
                Player ally = null;
                for (Integer s : pd.getSeatOptions()) {
                    Player x = g.playerAt(s);
                    if (x == null || !x.isAlive()) continue;
                    if (RoleRead.of(g, who).isEnemy(g, x)) {
                        if (enemy == null || x.getHandCount() > enemy.getHandCount()) enemy = x;
                    } else if (ally == null || x.getHandCount() < ally.getHandCount()) {
                        ally = x;
                    }
                }
                if (enemy != null) return yinghun(who, 2, enemy.getSeat());
                if (ally != null) return yinghun(who, 1, ally.getSeat());
                return yinghun(who, null, null);
            }
            if (pd.getType() == Pending.Type.ZAIQI) {
                int lost = Math.max(0, who.getMaxHp() - who.getHp());
                return zaiqi(who, lost >= 2 || who.getHp() <= 2);
            }
            if (pd.getType() == Pending.Type.JIANDU) {
                Player jt = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                if (jt == null || !RoleRead.of(g, who).isEnemy(g, jt)) return jiandu(who, null);
                List<Integer> jopts = pd.getOptions() == null ? List.of() : pd.getOptions();
                // 优先弃装备：这样这一刀不能被【闪】响应
                Integer pick = jopts.isEmpty() ? null : jopts.get(0);
                if (pick == null && pd.getNeed() > 0) pick = -1;
                return jiandu(who, pick);
            }
            if (pd.getType() == Pending.Type.LUANWU) {
                List<Integer> lopts = pd.getOptions() == null ? List.of() : pd.getOptions();
                if (lopts.isEmpty()) return luanwu(who, null, null);
                Integer ltarget = null;
                for (Integer s : pd.getSeatOptions()) {
                    Player t = g.playerAt(s);
                    if (t == null || !t.isAlive()) continue;
                    if (!EngineUtils.inAttackRange(g, who, t)) continue;
                    if (EngineUtils.cannotBeShaTarget(t)) continue;
                    if (t.hasSkill(Skill.KONGCHENG) && t.getHand().isEmpty()) continue;
                    ltarget = s;
                    if (RoleRead.of(g, who).isEnemy(g, t)) break;
                }
                if (ltarget == null) return luanwu(who, null, null);
                return luanwu(who, lopts.get(0), ltarget);
            }
            if (pd.getType() == Pending.Type.XINGSHANG) {
                return xingshang(who, true);
            }
            if (pd.getType() == Pending.Type.SONGWEI) {
                return songwei(who, true);
            }
            if (pd.getType() == Pending.Type.FANGZHU) {
                Player best = null;
                for (Integer s : pd.getSeatOptions()) {
                    Player x = g.playerAt(s);
                    if (x == null || !x.isAlive() || !RoleRead.of(g, who).isEnemy(g, x)) continue;
                    if (best == null || x.getHandCount() < best.getHandCount()) best = x;
                }
                return fangzhu(who, best == null ? null : best.getSeat());
            }
            if (pd.getType() == Pending.Type.GUHUO_ASK) {
                // 电脑倾向质疑；即便质疑错也只是失去 1 点体力
                return guhuoAsk(who, true);
            }
            if (pd.getType() == Pending.Type.QUHU_RESP
                    || pd.getType() == Pending.Type.TIANYI_RESP) {
                Card best = biggestPoint(who);
                return pd.getType() == Pending.Type.QUHU_RESP
                        ? quhuResp(who, best == null ? null : best.getId())
                        : tianyiResp(who, best == null ? null : best.getId());
            }
            if (pd.getType() == Pending.Type.QUHU_DAMAGE) {
                List<Player> seats = pd.getSeatOptions().stream().map(g::playerAt)
                        .filter(x -> x != null && x.isAlive()).collect(Collectors.toList());
                List<Player> enemies = seats.stream()
                        .filter(x -> RoleRead.of(g, who).isEnemy(g, x)).collect(Collectors.toList());
                Player t = weakest(enemies.isEmpty() ? seats : enemies);
                return t == null ? null : quhuDamage(who, t.getSeat());
            }
            if (pd.getType() == Pending.Type.JIEMING) {
                // 优先给自己补到上限，否则给手牌最少的队友
                int target = who.getSeat();
                int need = Math.min(5, who.getMaxHp()) - who.getHand().size();
                if (need <= 0) {
                    Player best = null;
                    for (Integer s : pd.getSeatOptions()) {
                        Player p2 = g.playerAt(s);
                        if (p2 == null || !p2.isAlive() || RoleRead.of(g, who).isEnemy(g, p2)) continue;
                        int miss = Math.min(5, p2.getMaxHp()) - p2.getHand().size();
                        if (miss > 0 && (best == null || miss > Math.min(5, best.getMaxHp()) - best.getHand().size())) {
                            best = p2;
                        }
                    }
                    if (best != null) target = best.getSeat();
                }
                // 自己手牌已满且没有合适队友时：退到第一个可选项，仍无则放弃
                List<Integer> opts = pd.getSeatOptions() == null ? List.of() : pd.getSeatOptions();
                if (!opts.contains(target)) target = opts.isEmpty() ? -1 : opts.get(0);
                return jieming(who, target < 0 ? null : target);
            }
            if (pd.getType() == Pending.Type.NIEYU) {
                return nieyu(who, true);
            }
            return respondTo(g, who, pd, RoleRead.of(g, who));
        }

        Player cur = g.currentPlayer();
        if (cur == null || !cur.isRobot() || !cur.isAlive()) return null;
        RoleRead read = RoleRead.of(g, cur);
        if (g.isEndPhaseWaiting() && g.getPhase() == Phase.END) {
            if (!cur.isKuangfengUsed() && !cur.getStars().isEmpty()) {
                Player enemy = weakest(read.enemiesOf(g, cur));
                if (enemy != null) return skill(cur, "KUANGFENG", List.of(enemy.getSeat()));
            }
            if (!cur.isDawuUsed() && !cur.getStars().isEmpty()) {
                return skill(cur, "DAWU", List.of(cur.getSeat()));
            }
            return endPhase(cur);
        }
        if (g.getPhase() != Phase.PLAY) return null;
        return playPhase(g, cur, read);
    }

    /** 兜底：让机器人放弃当前响应 / 结束出牌，避免卡死。 */
    public static Move fallback(Game g) {
        Pending pd = g.getPending();
        if (pd != null) {
            Player who = g.playerAt(pd.getSeat());
            if (who == null || !who.isRobot()) return null;
            if (pd.getType() == Pending.Type.QIXING_INIT) {
                List<Integer> ids = pd.getOptions().stream().limit(4).collect(Collectors.toList());
                return ids.size() == 4 ? qixingInit(who, ids) : null;
            }
            if (pd.getType() == Pending.Type.QIXING_REPLACE) {
                return qixingReplace(who, List.of(), List.of());
            }
            if (pd.getType() == Pending.Type.SHELIE) {
                return shelie(who, List.of());
            }
            if (pd.getType() == Pending.Type.GONGXIN) {
                return gongxin(who, null, null);
            }
            if (pd.getType() == Pending.Type.YIJI) {
                return yiji(who, null, null);
            }
            // 斗地主叫分：兜底不叫
            if (pd.getType() == Pending.Type.DIZHU_BID) {
                return bid(who, 0);
            }
            if (pd.getType() == Pending.Type.FARMER_REWARD) {
                return farmerReward(who, !who.isWounded());
            }
            // 新增武将的安全兜底：一律放弃 / 给合法值，保证对局不会卡住
            if (pd.getType() == Pending.Type.DUANMAI) {
                return duanmai(who, null);
            }
            if (pd.getType() == Pending.Type.FENJI) {
                return fenji(who, false);
            }
            if (pd.getType() == Pending.Type.CONGJIAN) {
                return congjian(who, null, null);
            }
            if (pd.getType() == Pending.Type.KUANGGU) {
                return kuanggu(who, 2);
            }
            if (pd.getType() == Pending.Type.GUANXING) {
                return guanxing(who, pd.getOptions(), List.of());
            }
            if (pd.getType() == Pending.Type.LIULI) {
                return liuli(who, null, null);
            }
            if (pd.getType() == Pending.Type.GUIDAO) {
                return guidao(who, null);
            }
            if (pd.getType() == Pending.Type.LEIJI) {
                return leiji(who, null);
            }
            if (pd.getType() == Pending.Type.FANJIAN_SUIT) {
                return fanjianSuit(who, Suit.HEART);
            }
            if (pd.getType() == Pending.Type.TIANXIANG) {
                return tianxiang(who, null, null);
            }
            if (pd.getType() == Pending.Type.TIANXIANG_CHOICE) {
                return tianxiangChoice(who, 1);
            }
            if (pd.getType() == Pending.Type.LUOYI) {
                return luoyi(who, false);
            }
            if (pd.getType() == Pending.Type.LIEREN) {
                return lieren(who, null);
            }
            if (pd.getType() == Pending.Type.LIEREN_RESP) {
                Card best = biggestPoint(who);
                return lieren(who, best == null ? null : best.getId());
            }
            if (pd.getType() == Pending.Type.TUXI) {
                return tuxi(who, tuxiTargets(g, who, pd));
            }
            if (pd.getType() == Pending.Type.GANGLIE) {
                return ganglie(who, true);
            }
            if (pd.getType() == Pending.Type.GANGLIE_CHOICE) {
                return ganglieChoice(who, ganglieChoiceOf(who, pd));
            }
            if (pd.getType() == Pending.Type.LIANYING) {
                return lianying(who, true);
            }
            if (pd.getType() == Pending.Type.LVXIN_CHOICE) {
                return lvxinChoice(who, 1);
            }
            if (pd.getType() == Pending.Type.YAOWU) {
                return yaowu(who, who.isWounded() ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.MULLIGAN) {
                return mulligan(who, false);
            }
            if (pd.getType() == Pending.Type.XIONGMU_START) {
                return xiongmStart(who, true);
            }
            if (pd.getType() == Pending.Type.XIONGMU_PUT) {
                return xiongmPut(who, List.of());
            }
            if (pd.getType() == Pending.Type.JIUFA_START) {
                return jiufaStart(who, true);
            }
            if (pd.getType() == Pending.Type.JIUFA_PICK) {
                List<Integer> ids = pd.getOptions() == null ? List.of() : pd.getOptions();
                return jiufaPick(who, ids.isEmpty() ? null : ids.get(0));
            }
            if (pd.getType() == Pending.Type.SHENSU) {
                return shensu(who, List.of(), null);
            }
            if (pd.getType() == Pending.Type.SHENSU_TARGET) {
                return pd.getSeatOptions().isEmpty() ? null : shensuTarget(who, pd.getSeatOptions().get(0));
            }
            if (pd.getType() == Pending.Type.JUSHOU) {
                return jushou(who, false);
            }
            if (pd.getType() == Pending.Type.JUSHOU_CHOICE) {
                int option = pd.getOptions().contains(1) ? 1 : 2;
                Card pick = who.getHand().stream()
                        .filter(c -> option == 1 ? !isEquipCard(c) : isEquipCard(c))
                        .findFirst().orElse(null);
                return pick == null ? null : jushouChoice(who, option, pick.getId());
            }
            if (pd.getType() == Pending.Type.JIEWEI) {
                return jiewei(who);
            }
            if (pd.getType() == Pending.Type.SHUANGXIONG) {
                return shuangxiong(who, false);
            }
            if (pd.getType() == Pending.Type.BENGKUI) {
                return bengkui(who, who.getHp() > 1 ? 2 : 1);
            }
            if (pd.getType() == Pending.Type.BAONUE) {
                return baonue(who, true);
            }
            if (pd.getType() == Pending.Type.ZHIJI) {
                return zhiji(who, who.isWounded() ? 1 : 2);
            }
            if (pd.getType() == Pending.Type.FEIYANG) {
                return feiyang(who, null, List.of());
            }
            if (pd.getType() == Pending.Type.HAOSHI) {
                return haoshi(who, false);
            }
            if (pd.getType() == Pending.Type.HAOSHI_GIVE) {
                int need = Math.max(1, pd.getNeed());
                List<Integer> ids = who.getHand().stream().limit(need)
                        .map(Card::getId).collect(Collectors.toList());
                Integer to = pd.getSeatOptions() == null || pd.getSeatOptions().isEmpty()
                        ? null : pd.getSeatOptions().get(0);
                return haoshiGive(who, ids, to);
            }
            if (pd.getType() == Pending.Type.DIMENG) {
                List<Integer> ids = who.getHand().stream().limit(Math.max(0, pd.getNeed()))
                        .map(Card::getId).collect(Collectors.toList());
                return dimeng(who, ids);
            }
            if (pd.getType() == Pending.Type.QIAOBIAN) {
                return qiaobian(who, List.of());
            }
            if (pd.getType() == Pending.Type.QIAOBIAN_TAKE) {
                return qiaobianTake(who, List.of());
            }
            if (pd.getType() == Pending.Type.QIAOBIAN_MOVE) {
                return qiaobianMove(who, null, null);
            }
            if (pd.getType() == Pending.Type.TUNTIAN) {
                return tuntian(who, false);
            }
            if (pd.getType() == Pending.Type.GUHUO_ASK) {
                return guhuoAsk(who, false);
            }
            if (pd.getType() == Pending.Type.QUHU_RESP) {
                Card c = biggestPoint(who);
                return quhuResp(who, c == null ? null : c.getId());
            }
            if (pd.getType() == Pending.Type.TIANYI_RESP) {
                Card c = biggestPoint(who);
                return tianyiResp(who, c == null ? null : c.getId());
            }
            if (pd.getType() == Pending.Type.QUHU_DAMAGE) {
                return pd.getSeatOptions().isEmpty() ? null : quhuDamage(who, pd.getSeatOptions().get(0));
            }
            if (pd.getType() == Pending.Type.JIEMING) {
                List<Integer> opts = pd.getSeatOptions() == null ? List.of() : pd.getSeatOptions();
                return jieming(who, opts.isEmpty() ? null : opts.get(0));
            }
            if (pd.getType() == Pending.Type.NIEYU) {
                return nieyu(who, true);
            }
            if (pd.getType() == Pending.Type.XIANGLE) return xiangle(who, null);
            if (pd.getType() == Pending.Type.FANGQUAN) return fangquan(who, false);
            if (pd.getType() == Pending.Type.FANGQUAN_END) return fangquanEnd(who, null, null);
            if (pd.getType() == Pending.Type.JIJIANG) return jijiang(who, null, null);
            if (pd.getType() == Pending.Type.ZHIBAA_ACCEPT) return zhibaaAccept(who, true);
            if (pd.getType() == Pending.Type.ZHIBAA_RESP) {
                Card best = biggestPoint(who);
                return zhibaaResp(who, best == null ? null : best.getId());
            }
            if (pd.getType() == Pending.Type.SHI_JIXI) return shiJixi(who, null, null);
            if (pd.getType() == Pending.Type.GUZHENG) return guzheng(who, null);
            if (pd.getType() == Pending.Type.HUASHEN) return huashen(who, null);
            if (pd.getType() == Pending.Type.XINSHENG) return xinsheng(who, true);
            if (pd.getType() == Pending.Type.JUZHAN_YANG
                    || pd.getType() == Pending.Type.JUZHAN_YIN) return juzhan(who, false);
            if (pd.getType() == Pending.Type.SANSHAO) return sanshao(who, true);
            if (pd.getType() == Pending.Type.SIJUN) return sijun(who, true);
            if (pd.getType() == Pending.Type.TIANJIE) {
                List<Integer> chosen = new ArrayList<>();
                RoleRead rr = RoleRead.of(g, who);
                for (Integer s : pd.getSeatOptions()) {
                    Player t = g.playerAt(s);
                    if (t != null && t.isAlive() && rr.isEnemy(g, t)) chosen.add(s);
                }
                return tianjie(who, chosen);
            }
            if (pd.getType() == Pending.Type.LIESHI_OTHER) {
                return lieshiOther(who, pd.getOptions().isEmpty() ? 1 : pd.getOptions().get(0));
            }
            if (pd.getType() == Pending.Type.DAOJIE) {
                Integer target = pd.getSeatOptions().isEmpty() ? null : pd.getSeatOptions().get(0);
                return daojie(who, target);
            }
            if (pd.getType() == Pending.Type.GUANGU) {
                return guangu(who, pd.getOptions().isEmpty() ? null : pd.getOptions().get(0));
            }
            if (pd.getType() == Pending.Type.SHENJUN) {
                String name = pd.getSkillOptions().isEmpty() ? null : pd.getSkillOptions().get(0);
                Integer target = pd.getSeatOptions().isEmpty() ? null : pd.getSeatOptions().get(0);
                return shenjun(who, name, target);
            }
            if (pd.getType() == Pending.Type.BAOZU) return baozu(who);
            if (pd.getType() == Pending.Type.BOLONG) return bolong(who, 1);
            if (pd.getType() == Pending.Type.BOLONG_GIVE) {
                return bolongGive(who, pd.getOptions().isEmpty() ? null : pd.getOptions().get(0));
            }
            if (pd.getType() == Pending.Type.BOLONG_TAKE) {
                return bolongTake(who);
            }
            if (pd.getType() == Pending.Type.POJUN) {
                // 兜底不发动，保证【杀】继续结算
                return pojun(who, List.of());
            }
            if (pd.getType() == Pending.Type.DISCARD) {
                List<Integer> ids = lowValueIds(who, pd.getNeed());
                return ids.size() == pd.getNeed() ? discard(who, ids) : null;
            }
            if (pd.getType() == Pending.Type.HUOGONG_SHOW) {
                return pd.getOptions() == null || pd.getOptions().isEmpty()
                        ? null : respond(who, pd.getOptions().get(0));
            }
            if (pd.getType() == Pending.Type.PICK_CARD) {
                // 目标只有手牌时 options 为空，-1 表示随机抽一张手牌
                return pd.getOptions() == null || pd.getOptions().isEmpty()
                        ? pick(who, -1) : pick(who, pd.getOptions().get(0));
            }
            return respond(who, null);
        }
        Player cur = g.currentPlayer();
        if (cur == null || !cur.isRobot()) return null;
        if (g.isEndPhaseWaiting() && g.getPhase() == Phase.END) return endPhase(cur);
        return g.getPhase() == Phase.PLAY ? endPlay(cur) : null;
    }

    // ==================== 出牌阶段 ====================

    private static Move playPhase(Game g, Player p, RoleRead read) {
        // 粮能像手牌一样使用，机器人一并按手牌规划
        List<Card> all = p.getUsableCards();
        // 武神：红桃非【杀】牌不能按原牌型使用
        List<Card> hand = all.stream()
                .filter(c -> !(p.hasSkill(Skill.WUSHEN) && c.getSuit() == Suit.HEART
                        && !c.getType().isSha()))
                // 张绣【雄乱】废除判定区后，闪电 / 大闪电无法再放进判定区
                .filter(c -> !(p.isJudgeDisabled()
                        && (c.getType() == CardType.SHANDIAN || c.getType() == CardType.DASHANDIAN)))
                .collect(Collectors.toList());
        // 鲁肃【缔盟】：把敌人手里的大牌换给手牌最少的队友
        if (p.hasSkill(Skill.DIMENG) && !p.isDimengUsed()) {
            RoleRead rr = RoleRead.of(g, p);
            Player ally = null;
            Player enemy = null;
            for (Player t : g.getPlayers()) {
                if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) continue;
                if (rr.isEnemy(g, t)) {
                    if (enemy == null || t.getHand().size() > enemy.getHand().size()) enemy = t;
                } else {
                    if (ally == null || t.getHand().size() < ally.getHand().size()) ally = t;
                }
            }
            if (ally != null && enemy != null) {
                int x = Math.abs(enemy.getHand().size() - ally.getHand().size());
                if (x >= 1 && x <= p.getHand().size()
                        && enemy.getHand().size() >= ally.getHand().size() + 2) {
                    return skill(p, "DIMENG", List.of(enemy.getSeat(), ally.getSeat()));
                }
            }
        }
        // 挑衅：优先挑攻击范围内有牌的敌人，逼其出【杀】或弃牌
        if (p.hasSkill(Skill.TIAOXIN) && !p.isTiaoxinUsed()) {
            Player tt = read.enemiesOf(g, p).stream()
                    .filter(t -> t.isAlive() && EngineUtils.inAttackRange(g, t, p)
                            && (!t.getHand().isEmpty() || !t.getAllEquips().isEmpty()
                            || !t.getJudges().isEmpty()))
                    .min(Comparator.comparingInt(t -> t.getHp()))
                    .orElse(null);
            if (tt != null) return skill(p, "TIAOXIN", List.of(tt.getSeat()));
        }
        // 苦肉：体力 ≥3、手里没【桃】且缺【杀】（或手牌很少）时压 1 点血摸两张，
        // 最多把自己压到 2 点体力，不会把自己压进濒死；手里捏着【桃】时不苦肉，避免摸完再吃桃来回折腾
        if (p.hasSkill(Skill.KUROU) && p.getHp() >= 3
                && hand.stream().noneMatch(c -> c.getType() == CardType.TAO)
                && (hand.size() <= 2 || hand.stream().noneMatch(c -> c.getType().isSha()))) {
            return skill(p, "KUROU", List.of());
        }
        // 强袭：优先弃一张多余的手牌武器；没有就失去 1 点体力（体力 >1 时），
            // 打攻击范围内体力最少的敌人
            if (p.hasSkill(Skill.QIANGXI) && !p.isSkillUsed()) {
                Player qt = weakest(read.enemiesOf(g, p).stream()
                        .filter(t -> GameEngine.inAttackRange(g, p, t))
                        .collect(Collectors.toList()));
                if (qt != null) {
                    Card spareWeapon = p.getHand().stream()
                            .filter(c -> c.getType().getCategory() == CardType.Category.WEAPON)
                            .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                            .orElse(null);
                    if (spareWeapon != null) {
                        return skill(p, "QIANGXI", List.of(spareWeapon.getId()),
                                List.of(qt.getSeat()));
                    }
                    if (p.getHp() > 1) {
                        return skill(p, "QIANGXI", List.of(), List.of(qt.getSeat()));
                    }
                    if (p.getWeapon() != null) {
                        return skill(p, "QIANGXI", List.of(p.getWeapon().getId()),
                                List.of(qt.getSeat()));
                    }
                }
            }
            // 儒贤：手里有 8 点牌时提前开启，之后任意点数都能触发彰才
        if (p.hasSkill(Skill.RUXIAN) && !p.isRuxianUsed()
                && p.getHand().stream().filter(c -> c.getPoint() == 8).count() >= 2) {
            return skill(p, "RUXIAN", List.of());
        }
        // 平襄：体力上限攒得足够高（≥10）且场上有敌人时才孤注一掷
        if (p.hasSkill(Skill.PINGXIANG) && !p.isPingxiangUsed() && p.getMaxHp() >= 10) {
            Player pt = shaTarget(g, p, read.enemiesOf(g, p));
            if (pt != null) return skill(p, "PINGXIANG", List.of(pt.getSeat()));
        }
        // 火计：红手牌当【火攻】，优先打手牌多的敌人
        if (p.hasSkill(Skill.HUOJI)) {
            Card red = p.getHand().stream().filter(Card::isRed)
                    .min(Comparator.comparingInt((Card c) -> valueOf(c.getType())))
                    .orElse(null);
            Player ht = read.enemiesOf(g, p).stream()
                    .filter(t -> t.isAlive() && !t.getHand().isEmpty())
                    .max(Comparator.comparingInt(t -> t.getHand().size())).orElse(null);
            if (red != null && ht != null) {
                return skill(p, "HUOJI", List.of(red.getId()), List.of(ht.getSeat()));
            }
        }
        // 雄乱：限定技，装备/判定区为空时锁定手牌最多的敌人，方便本回合强攻
        if (p.hasSkill(Skill.XIONGLUAN) && !p.isXiongluanUsed()
                && p.getAllEquips().isEmpty() && p.getJudges().isEmpty()) {
            Player xt = read.enemiesOf(g, p).stream()
                    .filter(Player::isAlive)
                    .max(Comparator.comparingInt(t -> t.getHand().size())).orElse(null);
            if (xt != null && !hand.isEmpty()) {
                return skill(p, "XIONGLUAN", List.of(xt.getSeat()));
            }
        }
        // 乱武：限定技，场上还有其他角色时就发动，逼迫全场出【杀】或掉血
        if (p.hasSkill(Skill.LUANWU) && !p.isLuanwuUsed()
                && g.getPlayers().stream().anyMatch(x -> x.isAlive() && x.getSeat() != p.getSeat())) {
            return skill(p, "LUANWU", List.of());
        }
        // 奇谋：手里有【杀】、体力 >1 时失去至多 2 点体力换距离 / 出杀次数
        if (p.hasSkill(Skill.QIMOU) && !p.isQimouUsed() && p.getHp() > 1
                && hand.stream().anyMatch(c -> c.getType().isSha())) {
            Player qt = read.enemiesOf(g, p).stream().filter(Player::isAlive).findFirst().orElse(null);
            if (qt != null) return qimou(p, Math.min(2, p.getHp() - 1));
        }
        if (hand.isEmpty()) {
            List<Player> idleEnemies = read.enemiesOf(g, p);
            Player gongxinTarget = gongxinTarget(p, idleEnemies);
            return gongxinTarget == null ? endPlay(p)
                    : skill(p, "GONGXIN", List.of(gongxinTarget.getSeat()));
        }
        // 立牧：受伤且有方块牌、判定区没有乐不思蜀时，贴自己一张乐不思蜀回 1 点体力，
        // 顺带让判定区有牌，本回合出杀不再受次数限制
        if (p.hasSkill(Skill.LIMU) && p.isWounded()
                && p.getJudges().stream().noneMatch(c -> c.getShowType() == CardType.LEIBU)) {
            Card diamond = p.getHand().stream()
                    .filter(c -> c.getSuit() == Suit.DIAMOND)
                    .min(Comparator.comparingInt((Card c) -> valueOf(c.getType()))
                            .thenComparingInt(Card::getPoint))
                    .orElse(null);
            if (diamond != null) {
                return skill(p, "LIMU", List.of(diamond.getId()), List.of());
            }
        }
        // 滤心：手里有富余的牌、场上有敌人时，把最不值钱的一张交给敌人，换他随机弃 X 张
        // （X 随轮数增长，轮数越大越赚；第 1 轮只是换个牌，顺带可能挂上掉血效果）
        if (p.hasSkill(Skill.LVXIN) && !p.isSkillUsed() && p.getHand().size() >= 2) {
            Player lvxinTarget = read.enemiesOf(g, p).stream()
                    .filter(Player::isAlive).findFirst().orElse(null);
            Card give = p.getHand().stream()
                    .min(Comparator.comparingInt((Card c) -> valueOf(c.getType()))
                            .thenComparingInt(Card::getPoint))
                    .orElse(null);
            if (lvxinTarget != null && give != null) {
                return skill(p, "LVXIN", List.of(give.getId()), List.of(lvxinTarget.getSeat()));
            }
        }
        List<Player> enemies = read.enemiesOf(g, p);
        Player gongxinTarget = gongxinTarget(p, enemies);
        if (gongxinTarget != null) return skill(p, "GONGXIN", List.of(gongxinTarget.getSeat()));

        // 武神：用红桃手牌当【杀】
        if (p.hasSkill(Skill.WUSHEN) && canUseSha(p)) {
            Player wt = shaTarget(g, p, enemies);
            Card heart = all.stream()
                    .filter(c -> c.getSuit() == Suit.HEART && !c.getType().isSha())
                    .findFirst().orElse(null);
            if (wt != null && heart != null) {
                // 武神必须指定具体哪张红桃手牌当【杀】，否则引擎会判非法
                return skill(p, "WUSHEN", List.of(heart.getId()), List.of(wt.getSeat()));
            }
        }

        // 1. 受伤先吃桃
        Card tao = firstOf(hand, CardType.TAO);
        if (tao != null && p.isWounded() && !p.isDuanmaiActive()) {
            return play(p, tao.getId(), List.of());
        }

        // 2. 装备：对应槽位空着就穿（雄乱废除装备区后不能再穿，否则会触发非法操作）
        Card equip = p.isEquipDisabled() ? null : pickEquip(p, hand);
        if (equip != null) return play(p, equip.getId(), List.of());

        // 3. 无中生有
        Card wuzhong = firstOf(hand, CardType.WUZHONG);
        if (wuzhong != null) return play(p, wuzhong.getId(), List.of());

        // 4. 五谷丰登（手牌不多时才用）
        Card wugu = firstOf(hand, CardType.WUGU);
        if (wugu != null && hand.size() <= 3) return play(p, wugu.getId(), List.of());

        // 5. 桃园结义：自己受伤才用
        Card taoyuan = firstOf(hand, CardType.TAOYUAN);
        if (taoyuan != null && p.isWounded()) return play(p, taoyuan.getId(), List.of());

        boolean canSha = canUseSha(p);
        Player shaTarget = canSha ? shaTarget(g, p, enemies) : null;

        // 6. 【酒】先喝，下一张杀 +1 伤害
        Card jiu = firstOf(hand, CardType.JIU);
        if (jiu != null && !p.isJiuUsed() && shaTarget != null) {
            return play(p, jiu.getId(), List.of());
        }

        // 7. 杀
        if (shaTarget != null) {
            Card sha = bestSha(p, hand);
            if (sha != null) return play(p, sha.getId(), List.of(shaTarget.getSeat()));
        }

        // 8. 决斗：手里有富余才拼
        Card juedou = firstOf(hand, CardType.JUEDOU);
        if (juedou != null && !enemies.isEmpty() && hand.size() >= 3) {
            Card card = juedou;
            Player t = weakest(enemies.stream()
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, card, card.getType()))
                    .collect(Collectors.toList()));
            if (t != null) return play(p, juedou.getId(), List.of(t.getSeat()));
        }

        // 9. 火攻：目标要有手牌
        Card huogong = firstOf(hand, CardType.HUOGONG);
        if (huogong != null) {
            Player t = enemies.stream()
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, huogong, huogong.getType()))
                    .filter(x -> !x.getHand().isEmpty())
                    .max(Comparator.comparingInt(Player::getHp)).orElse(null);
            if (t != null) return play(p, huogong.getId(), List.of(t.getSeat()));
        }

        // 9.5 借刀杀人：找有武器的敌人，逼他打另一名敌人（打不到就白拿一把武器）
        Card jieda = firstOf(hand, CardType.JIEDA);
        if (jieda != null) {
            for (Player holder : enemies) {
                if (holder.getWeapon() == null) continue;
                if (WarlordSkills.blocksWeimu(g, p, holder, jieda, jieda.getType())) continue;
                Player victim = enemies.stream()
                        .filter(x -> x.getSeat() != holder.getSeat())
                        .filter(x -> GameEngine.inAttackRange(g, holder, x))
                        .filter(x -> !(x.hasSkill(Skill.KONGCHENG) && x.getHand().isEmpty()))
                        .filter(x -> !EngineUtils.cannotBeShaTarget(x))
                        .min(Comparator.comparingInt(Player::getHp)).orElse(null);
                if (victim != null) {
                    return play(p, jieda.getId(),
                            List.of(holder.getSeat(), victim.getSeat()));
                }
            }
        }

        // 10. 顺手牵羊：距离 1 且有牌可拿
        Card shunshou = firstOf(hand, CardType.SHUNSHOU);
        if (shunshou != null) {
            Player t = enemies.stream().filter(x -> !x.hasSkill(Skill.QIANXUN))
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, shunshou, shunshou.getType()))
                    .filter(x -> GameEngine.distance(g, p, x) <= 1
                            && (!x.getHand().isEmpty() || !x.getAllEquips().isEmpty()
                                || !x.getJudges().isEmpty()))
                    .findFirst().orElse(null);
            if (t != null) return play(p, shunshou.getId(), List.of(t.getSeat()));
        }

        // 11. 过河拆桥
        Card guohe = firstOf(hand, CardType.GUOHE);
        if (guohe != null) {
            Player t = enemies.stream()
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, guohe, guohe.getType()))
                    .filter(x -> !x.getHand().isEmpty()
                            || !x.getAllEquips().isEmpty() || !x.getJudges().isEmpty())
                    .findFirst().orElse(null);
            if (t != null) return play(p, guohe.getId(), List.of(t.getSeat()));
        }

        // 12. 乐不思蜀（无距离限制）
        Card leibu = firstOf(hand, CardType.LEIBU);
        if (leibu != null) {
            Player t = enemies.stream().filter(x -> !x.hasSkill(Skill.QIANXUN))
                    .filter(x -> !x.isJudgeDisabled())
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, leibu, leibu.getType()))
                    .filter(x -> x.getJudges().stream()
                            .noneMatch(c -> c.getShowType() == CardType.LEIBU))
                    .findFirst().orElse(null);
            if (t != null) return play(p, leibu.getId(), List.of(t.getSeat()));
        }

        // 13. 兵粮寸断（距离 1）
        Card bingliang = firstOf(hand, CardType.BINGLIANG);
        if (bingliang != null) {
            Player t = enemies.stream()
                    .filter(x -> !x.isJudgeDisabled())
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, bingliang, bingliang.getType()))
                    .filter(x -> GameEngine.distance(g, p, x) <= 1)
                    .filter(x -> x.getJudges().stream()
                            .noneMatch(c -> c.getShowType() == CardType.BINGLIANG))
                    .findFirst().orElse(null);
            if (t != null) return play(p, bingliang.getId(), List.of(t.getSeat()));
        }

        // 14. 南蛮入侵 / 万箭齐发：敌人都可能受伤才划算
        Card nanman = firstOf(hand, CardType.NANMAN);
        if (nanman != null && enemies.size() >= 1) return play(p, nanman.getId(), List.of());

        Card wanjian = firstOf(hand, CardType.WANJIAN);
        if (wanjian != null && enemies.size() >= 1) return play(p, wanjian.getId(), List.of());

        // 15. 铁索连环：手里备着火 / 雷杀就串人，否则手牌偏多时重置换一张
        Card tie = firstOf(hand, CardType.TIEXUO);
        if (tie != null) {
            boolean elemental = hand.stream()
                    .anyMatch(c -> c.getType() == CardType.HUOSHA || c.getType() == CardType.LEISHA);
            List<Player> targets = enemies.stream()
                    .filter(x -> !WarlordSkills.blocksWeimu(g, p, x, tie, tie.getType()))
                    .filter(x -> !x.isChained()).limit(2)
                    .collect(Collectors.toList());
            if (elemental && targets.size() == 2) {
                return play(p, tie.getId(),
                        targets.stream().map(Player::getSeat).collect(Collectors.toList()));
            }
            // 重铸只接受手牌，粮（木牛流马）不能重铸
            if (hand.size() >= 5 && p.getHand().stream().anyMatch(c -> c.getId() == tie.getId())) {
                return recast(p, tie.getId());
            }
        }

        // 16. 大闪电：只有一张，判定只认黑桃 9，命中劈 8 血。轮次越早布置越容易劈到别人
        Card dashandian = firstOf(hand, CardType.DASHANDIAN);
        if (dashandian != null
                && p.getJudges().stream().noneMatch(c -> c.getShowType() == CardType.DASHANDIAN)) {
            return play(p, dashandian.getId(), List.of());
        }

        // 17. 木牛流马：手牌偏多时把最不值钱的一张扣成粮（粮不算手牌，能躲拆顺与弃牌阶段）
        if (p.getTreasure() != null && p.getTreasure().getType() == CardType.MUNIU
                && !p.isLiangUsed() && p.getLiang().size() < GameEngine.LIANG_MAX
                && p.getHand().size() >= 4) {
            Card worst = p.getHand().stream()
                    .min(Comparator.comparingInt(c -> valueOf(c.getType())))
                    .orElse(null);
            // 桃 / 闪 留在手里更稳妥，其余牌扣成粮可以躲拆顺和弃牌阶段
            if (worst != null && valueOf(worst.getType()) <= 6) {
                boolean keepTao = worst.getType() == CardType.TAO && p.isWounded();
                if (!keepTao) return liang(p, worst.getId(), null);
            }
        }

        // 反间：手里牌多、场上有敌人时，把最不值钱的一张塞给残血敌人碰运气
        if (p.hasSkill(Skill.FANJIAN) && !p.isSkillUsed() && !p.getHand().isEmpty()) {
            Player t = weakest(RoleRead.of(g, p).enemiesOf(g, p));
            Card worst = p.getHand().stream()
                    .min(Comparator.comparingInt(c -> valueOf(c.getType()))).orElse(null);
            if (t != null && worst != null) {
                return skill(p, "FANJIAN", List.of(worst.getId()), List.of(t.getSeat()));
            }
        }

        // 黄天：自己人里的张角当主公时，把【闪电】优先、【闪】其次交过去
        if (GameEngine.canHuangtian(g, p)) {
            Player zj = GameEngine.huangtianTarget(g);
            if (zj != null && !RoleRead.of(g, p).isEnemy(g, zj)) {
                Card give = p.getHand().stream()
                        .filter(c -> c.getType() == CardType.SHANDIAN
                                || c.getType() == CardType.SHAN)
                        .min(Comparator.comparingInt(
                                c -> c.getType() == CardType.SHANDIAN ? 0 : 1))
                        .orElse(null);
                if (give != null) return huangtian(p, give.getId());
            }
        }

        // 急袭：有【田】且距离 1 内有有牌敌人时，把一张【田】当【顺手牵羊】用掉
        if (p.hasSkill(Skill.JIXI) && !p.getTianCards().isEmpty()) {
            Player victim = enemies.stream()
                    .filter(x -> EngineUtils.distance(g, p, x) <= 1)
                    .filter(x -> !x.getHand().isEmpty() || !x.getAllEquips().isEmpty()
                            || !x.getJudges().isEmpty())
                    .findFirst().orElse(null);
            if (victim != null) return jixi(p, p.getTianCards().get(0).getId(), victim.getSeat());
        }

        // 爵制：手牌富余时用两张最不值钱的牌换一张随机点数牌，反复发动直到手牌回到 4 张
        if (p.hasSkill(Skill.JUECHI) && p.getHand().size() >= 5) {
            // 爵制只能弃置自己的手牌或装备牌，不能用木牛流马的粮
            List<Card> sorted = new ArrayList<>(p.getHand());
            sorted.sort(Comparator.comparingInt((Card c) -> valueOf(c.getType()))
                    .thenComparingInt(Card::getPoint));
            List<Integer> ids = sorted.stream().limit(2).map(Card::getId)
                    .collect(Collectors.toList());
            if (ids.size() == 2) return skill(p, "JUECHI", ids, List.of());
        }

        return endPlay(p);
    }

    /** 非【行图】的无限出杀来源 */
    private static boolean infiniteSha(Player p) {
        return (p.getWeapon() != null && p.getWeapon().getType() == CardType.ZHUGENU)
                || p.hasSkill(Skill.PAOXIAO)
                || (p.hasSkill(Skill.BEIFEN) && p.isBeifenFree())
                || (p.hasSkill(Skill.LIMU) && !p.getJudges().isEmpty());
    }

    /** 这张【杀】能否靠【行图】跳过本回合的出杀次数限制 */
    private static boolean xingtuFreeSha(Player p, Card c) {
        if (p == null || c == null || !p.hasSkill(Skill.XINGTU)) return false;
        if (c.getType() != CardType.SHA && c.getType() != CardType.HUOSHA
                && c.getType() != CardType.LEISHA) return false;
        int x = p.getLastUsedPoint();
        return x > 0 && c.getPoint() % x == 0;
    }

    private static boolean canUseSha(Player p) {
        if (infiniteSha(p)) return true;
        if (p.getShaUsed() < 1 + p.getShaExtraLimit()) return true;
        return p.getUsableCards().stream().anyMatch(c -> xingtuFreeSha(p, c));
    }

    private static Card bestSha(Player p, List<Card> hand) {
        boolean blocked = p.getShaUsed() >= 1 + p.getShaExtraLimit() && !infiniteSha(p);
        Card normal = null;
        for (Card c : hand) {
            if (c.getType() != CardType.SHA && c.getType() != CardType.HUOSHA
                    && c.getType() != CardType.LEISHA) continue;
            if (blocked && !xingtuFreeSha(p, c)) continue;
            if (c.getType() == CardType.HUOSHA || c.getType() == CardType.LEISHA) return c;
            if (normal == null) normal = c;
        }
        return normal;
    }

    private static Player shaTarget(Game g, Player p, List<Player> enemies) {
        Player best = null;
        for (Player t : enemies) {
            if (!GameEngine.inAttackRange(g, p, t)) continue;
            if (t.hasSkill(Skill.KONGCHENG) && t.getHand().isEmpty()) continue;
            if (EngineUtils.cannotBeShaTarget(t)) continue;
            if (best == null || t.getHp() < best.getHp()) best = t;
        }
        return best;
    }

    private static Player weakest(List<Player> list) {
        return list.stream().min(Comparator.comparingInt(Player::getHp)).orElse(null);
    }

    private static Card pickEquip(Player p, List<Card> hand) {
        for (Card c : hand) {
            CardType t = c.getType();
            if (t.getCategory() == CardType.Category.WEAPON && p.getWeapon() == null) return c;
            if (t.getCategory() == CardType.Category.ARMOR && p.getArmor() == null) return c;
            if (t.getCategory() == CardType.Category.PLUS_HORSE && p.getPlusHorse() == null) return c;
            if (t.getCategory() == CardType.Category.MINUS_HORSE && p.getMinusHorse() == null) return c;
            if (t.getCategory() == CardType.Category.TREASURE && p.getTreasure() == null) return c;
        }
        return null;
    }

    /**
     * 电脑对「无懈可击」询问的态度。
     * level 偶数 → 此刻锦囊会生效；奇数 → 此刻锦囊被抵消。
     * 先估这张锦囊结算完对己方的净收益，再决定要不要花一张无懈去翻转奇偶。
     */
    private static Move nullifyAnswer(Game g, Player p, List<Integer> options, RoleRead read) {
        if (options.isEmpty()) return respond(p, null);
        NullifyState ns = g.getNullify();
        if (ns == null || ns.getCardType() == null) return respond(p, null);
        int v = trickBias(g, p, ns.getCardType(), ns.getUserSeat(), ns.getTargets(), read);
        // 已经来回叠了三层，就别再打消耗战，让这条链落定
        if (ns.getLevel() >= 3 && !chance(0.35)) return respond(p, null);
        boolean lands = ns.getLevel() % 2 == 0;
        boolean flip = (lands && v <= -2) || (!lands && v >= 2);
        if (flip && chance(0.85)) return respond(p, options.get(0));
        return respond(p, null);
    }

    /** 这张锦囊结算完，对电脑来说是赚（正数）还是亏（负数）；0 = 无所谓，不值得花无懈 */
    private static int trickBias(Game g, Player me, CardType type, int userSeat,
                                 List<Integer> targets, RoleRead read) {
        Player user = g.playerAt(userSeat);
        if (user == null) return 0;
        boolean userEnemy = read.isEnemy(g, user);
        List<Player> ts = new ArrayList<>();
        if (targets != null) {
            for (Integer s : targets) {
                Player t = g.playerAt(s);
                if (t != null) ts.add(t);
            }
        }
        switch (type) {
            case GUOHE, SHUNSHOU, LEIBU, BINGLIANG, JUEDOU, HUOGONG -> {
                int v = 0;
                for (Player t : ts) {
                    if (t.getSeat() == me.getSeat()) v -= 3;
                    else if (read.isEnemy(g, t)) v += 2;
                    else v -= 2;
                }
                return v;
            }
            case WUZHONG -> { return userEnemy ? -2 : 2; }
            case WUGU -> { return userEnemy ? -1 : 1; }
            case TAOYUAN -> {
                int v = 0;
                for (Player x : g.getPlayers()) {
                    if (!x.isAlive() || x.getHp() >= x.getMaxHp()) continue;
                    v += read.isEnemy(g, x) ? 1 : -1;
                }
                return v == 0 ? (userEnemy ? -1 : 1) : v;
            }
            case NANMAN, WANJIAN -> {
                CardType need = type == CardType.NANMAN ? CardType.SHA : CardType.SHAN;
                int v = 0;
                for (Player x : g.getPlayers()) {
                    if (!x.isAlive() || x.getSeat() == userSeat) continue;
                    boolean canAnswer = x.getHand().stream().anyMatch(c -> c.getType() == need)
                            || (need == CardType.SHAN && x.getArmor() != null
                                && x.getArmor().getType() == CardType.BAGUA);
                    if (canAnswer) continue;
                    v += read.isEnemy(g, x) ? 1 : -1;
                }
                return v;
            }
            case TIEXUO -> {
                int v = 0;
                for (Player t : ts) v += read.isEnemy(g, t) ? 1 : -1;
                return v;
            }
            case JIEDA -> {
                if (ts.stream().anyMatch(t -> t.getSeat() == me.getSeat())) return -4;
                return userEnemy ? -2 : 2;
            }
            default -> { return 0; }
        }
    }

    private static Card firstOf(List<Card> hand, CardType type) {
        for (Card c : hand) if (c.getType() == type) return c;
        return null;
    }

    /** 攻心：免费拆掉敌人手里最有价值的一张红桃，优先红桃数量最多的目标 */
    private static Player gongxinTarget(Player p, List<Player> enemies) {
        if (!p.hasSkill(Skill.GONGXIN) || p.isSkillUsed()) return null;
        return enemies.stream()
                .filter(x -> x.getHand().stream().anyMatch(c -> c.getSuit() == Suit.HEART))
                .max(Comparator.comparingInt((Player x) ->
                                (int) x.getHand().stream().filter(c -> c.getSuit() == Suit.HEART).count())
                        .thenComparingInt(Player::getHandCount))
                .orElse(null);
    }

    /** 涉猎：每种花色挑价值最高的一张；没有可拿牌时不发动 */
    private static List<Integer> bestShelieIds(Pending pd) {
        Map<Suit, Card> best = new HashMap<>();
        for (Card c : pd.getRevealedCards()) {
            if (pd.getOptions() != null && !pd.getOptions().contains(c.getId())) continue;
            Card old = best.get(c.getSuit());
            if (old == null || valueOf(c.getType()) > valueOf(old.getType())) {
                best.put(c.getSuit(), c);
            }
        }
        return best.values().stream().sorted(Comparator.comparingInt(Card::getId))
                .map(Card::getId).collect(Collectors.toList());
    }

    private static Move gongxinChoice(Game g, Player p, Pending pd) {
        List<Integer> options = pd.getOptions() == null ? List.of() : pd.getOptions();
        Player t = g.playerAt(pd.getTargetSeat());
        if (t == null || !t.isAlive() || options.isEmpty()) {
            return gongxin(p, null, null);
        }
        Card choose = pd.getRevealedCards().stream()
                .filter(c -> options.contains(c.getId()))
                .max(Comparator.comparingInt(c -> valueOf(c.getType())))
                .orElse(null);
        if (choose == null) return gongxin(p, null, null);
        // 敌人手牌里的关键红桃拆掉；对友军只是把红桃放回牌堆顶。
        int action = RoleRead.of(g, p).isEnemy(g, t) ? 1 : 2;
        return gongxin(p, choose.getId(), action);
    }

    // ==================== 响应 ====================

    private static Move respondTo(Game g, Player p, Pending pd, RoleRead read) {
        // 张绣【雄乱】封锁手牌：手牌不能使用 / 打出，直接放弃响应
        if (EngineUtils.isHandLocked(g, p)) return respond(p, null);
        List<Integer> options = pd.getOptions() == null ? List.of() : pd.getOptions();

        switch (pd.getType()) {
            case SHAN, SHAN_RESP -> {
                // 有闪基本都会闪，偶尔留一手
                if (!options.isEmpty() && chance(0.92)) return respond(p, options.get(0));
                return respond(p, null);
            }
            case SHA_RESP -> {
                if (!options.isEmpty()) return respond(p, options.get(0));
                return respond(p, null);
            }
            case JUEDOU -> {
                if (!options.isEmpty() && (p.getHand().size() > 1 || chance(0.5))) {
                    return respond(p, options.get(0));
                }
                return respond(p, null);
            }
            case TAO -> {
                Player dying = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                // 妖·周泰【断脉】：本回合不能成为【桃】的目标，别再尝试救
                boolean shouldSave = dying != null && !dying.isDuanmaiActive()
                        && (dying.getSeat() == p.getSeat() || !read.isEnemy(g, dying));
                if (shouldSave && !options.isEmpty()) return respond(p, options.get(0));
                return respond(p, null);
            }
            case NULLIFY -> {
                return nullifyAnswer(g, p, options, read);
            }
            case LONGDAO, GUANSHI -> {
                return respond(p, null);
            }
            case JIEDA -> {
                Player victim = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                boolean victimIsEnemy = victim != null && read.isEnemy(g, victim);
                if (victimIsEnemy && !options.isEmpty()) return respond(p, options.get(0));
                return respond(p, null);
            }
            case TIAOXIN -> {
                if (!options.isEmpty()) return respond(p, options.get(0));
                return respond(p, null);
            }
            case POJUN -> {
                Player target = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                if (target == null || !read.isEnemy(g, target)) return pojun(p, List.of());
                int max = Math.max(0, pd.getMaxNeed());
                List<Integer> ids = options.stream().limit(max).collect(Collectors.toList());
                return pojun(p, ids);
            }
            case PICK_CARD -> {
                return options.isEmpty() ? pick(p, -1) : pick(p, options.get(0));
            }
            case WUGU_PICK -> {
                // 五谷丰登：从亮出的牌里挑当前最值钱的一张
                Card best = g.getWuguCards().stream()
                        .filter(c -> options.contains(c.getId()))
                        .max(Comparator.comparingInt(c -> valueOf(c.getType())))
                        .orElse(null);
                return best == null ? null : pick(p, best.getId());
            }
            case DISCARD -> {
                List<Integer> ids = lowValueIds(p, pd.getNeed());
                if (ids.size() < pd.getNeed()) return null;
                return discard(p, ids);
            }
            case HUOGONG_SHOW -> {
                if (!options.isEmpty()) {
                    int idx = ThreadLocalRandom.current().nextInt(options.size());
                    return respond(p, options.get(idx));
                }
                return null;
            }
            case HUOGONG_DISCARD -> {
                Player target = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                boolean worth = target != null && read.isEnemy(g, target);
                if (worth && !options.isEmpty()) return respond(p, options.get(0));
                return respond(p, null);
            }
            default -> {
                return respond(p, null);
            }
        }
    }

    /** 弃牌：按价值从低到高挑 need 张 */
    private static List<Integer> lowValueIds(Player p, int need) {
        List<Card> sorted = new ArrayList<>(p.getHand());
        sorted.sort(Comparator.comparingInt(c -> valueOf(c.getType())));
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < sorted.size() && ids.size() < need; i++) {
            ids.add(sorted.get(i).getId());
        }
        return ids;
    }

    private static int valueOf(CardType t) {
        return switch (t) {
            case TAO -> 10;
            case SHAN -> 8;
            case WUZHONG -> 7;
            case JIU -> 6;
            case SHA, HUOSHA, LEISHA -> 5;
            case GUOHE, SHUNSHOU, JUEDOU, HUOGONG, NANMAN, WANJIAN, WUXIE -> 4;
            case LEIBU, BINGLIANG, SHANDIAN, DASHANDIAN, TIEXUO -> 3;
            case MUNIU -> 4;
            default -> 2;   // 装备
        };
    }

    // ==================== 阵营 ====================

    private static boolean chance(double p) {
        return ThreadLocalRandom.current().nextDouble() < p;
    }
}