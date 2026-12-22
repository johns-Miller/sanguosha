package com.sgs.engine;

import com.sgs.model.*;

import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.CombatEngine.*;
import static com.sgs.engine.SkillEngine.*;
import static com.sgs.engine.PlayEngine.*;
import static com.sgs.engine.ResponseEngine.*;
import static com.sgs.engine.DrawPhaseEngine.*;
import static com.sgs.engine.GameSetup.*;
import static com.sgs.engine.JudgeEngine.*;

import static com.sgs.engine.NewGeneralSkills.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 三国杀核心引擎门面（标准身份局 + 龙虎斗）。
 *
 * <p>规则实现按阶段拆分在 {@code com.sgs.engine} 包内：
 * <ul>
 *   <li>{@link GameSetup}：身份 / 候选分配、选将、发牌、开局换牌</li>
 *   <li>{@link JudgeEngine}：准备阶段观星 / 洛神、判定→摸牌衔接</li>
 *   <li>{@link DrawPhaseEngine}：判定牌结算、摸牌阶段技能</li>
 *   <li>{@link PlayEngine}：出牌阶段的全部牌与主动技能入口</li>
 *   <li>{@link ResponseEngine}：出闪 / 出杀 / 桃 / 无懈等响应</li>
 *   <li>{@link CombatEngine}：伤害、濒死、阵亡、胜负</li>
 *   <li>{@link SkillEngine}：被动 / 触发型技能与群体响应队列</li>
 *   <li>{@link NewGeneralSkills}：夏侯渊【神速】、曹仁【据守】/【解围】、界·徐盛【破军】、界·魏延【狂骨】/【奇谋】、张绣【雄乱】/【从谏】</li>
 *   <li>{@link SurrenderEngine}：投降投票（队友全票同意则阵营全员阵亡）</li>
 *   <li>{@link EngineUtils}：摸牌、弃牌、找牌、距离等公共工具</li>
 * </ul>
 *
 * 本类保留回合流程、弃牌 / 回合切换，以及所有对外 public 方法（门面），
 * 其他模块只通过包内可见的静态方法协作。
 */
public final class GameEngine {

    private GameEngine() {}

    static final String[] GENERALS = {
            "刘备", "关羽", "张飞", "赵云", "马超", "黄月英", "刘禅",
            "貂蝉", "孙尚香", "大乔", "小乔", "诸葛亮", "孙权",
            "黄盖", "甄姬", "甘宁", "吕蒙", "魏延",
            "曹操", "司马懿", "夏侯惇", "夏侯渊", "华佗", "郭嘉", "许褚", "祝融", "张辽", "陆逊",
            "周瑜", "张角", "吕布", "黄忠", "华雄", "刘焉", "曹仁", "裴秀",
            "周泰", "典韦", "张绣", "界·魏延",
            "于吉", "荀彧", "庞统", "太史慈", "姜维", "颜良文丑", "董卓",
            "袁绍", "徐晃", "曹丕",
            "孙坚", "孟获", "庞德", "贾诩", "孙策",
            "鲁肃", "张郃", "邓艾", "势邓艾", "张昭张纮", "左慈", "严颜", "族荀采",
            "族钟琰", "族荀淑", "族王淩"
    };
    static final Set<String> FEMALE =
            Set.of("黄月英", "貂蝉", "孙尚香", "大乔", "小乔", "甄姬", "乐·蔡文姬", "祝融");

    /** 神将：不在常规武将池里，各自独立 5% 概率出现在某个人的候选里 */
    public static final String SHEN_ZHAOYUN = "神·赵云";
    public static final String SHEN_GUANYU = "神·关羽";
    public static final String SHEN_ZHUGE = "神·诸葛亮";
    public static final String SHEN_LYMENG = "神·吕蒙";
    public static final String SHEN_HUATUO = "神·华佗";
    public static final String SHEN_ZHANGJIAO = "神·张角";
    public static final List<String> SHEN_GENERALS =
            List.of(SHEN_ZHAOYUN, SHEN_GUANYU, SHEN_ZHUGE, SHEN_LYMENG, SHEN_HUATUO, SHEN_ZHANGJIAO);

    /** 乐·蔡文姬：与神将一样，各自独立 5% 概率出现 */
    public static final String LE_CAIWENJI = "乐·蔡文姬";
    /** 卧龙诸葛：15% 概率出现 */
    public static final String WOLONG_ZHUGE = "卧龙诸葛";
    /** 神·姜维 / 武·陆逊：各 1% 概率出现 */
    public static final String SHEN_JIANGWEI = "神·姜维";
    public static final String WU_LUXUN = "武·陆逊";
    /** 界·徐盛：50% 概率出现的「界」武将 */
    public static final String JIE_XUSHENG = "界·徐盛";
    /** 妖·周泰：10% 概率出现的「妖」武将 */
    public static final String YAO_ZHOUTAI = "妖·周泰";

    /** 全部稀有武将（神将 + 乐将 + 界将 + 妖将），每位独立掷一次 */
    public static final List<String> RARE_GENERALS =
            List.of(SHEN_ZHAOYUN, SHEN_GUANYU, SHEN_ZHUGE, SHEN_LYMENG, SHEN_HUATUO,
                    SHEN_ZHANGJIAO, LE_CAIWENJI,
                    WOLONG_ZHUGE, SHEN_JIANGWEI, WU_LUXUN, JIE_XUSHENG, YAO_ZHOUTAI);
    public static final double SHEN_CHANCE = 0.05;

    /** 各稀有武将的独立出现概率：未列出的默认 5% */
    public static final java.util.Map<String, Double> RARE_CHANCES = java.util.Map.of(
            WOLONG_ZHUGE, 0.15,
            SHEN_JIANGWEI, 0.01,
            WU_LUXUN, 0.01,
            JIE_XUSHENG, 0.50,
            YAO_ZHOUTAI, 0.10);

    /** 自由模式可选的全部武将：66 名常规 + 12 名稀有（顺序即前端选将网格的展示顺序） */
    public static final List<String> ALL_GENERALS;

    static {
        List<String> all = new ArrayList<>(Arrays.asList(GENERALS));
        all.addAll(RARE_GENERALS);
        ALL_GENERALS = List.copyOf(all);
    }

    static final Random RND = new Random();

    // ==================== 对外门面：开局 / 选将 / 换牌（实现见 GameSetup） ====================

    public static void startGame(Game g) { GameSetup.startGame(g); }
    public static void prepareGame(Game g) { GameSetup.prepareGame(g); }
    public static void pickGeneral(Game g, String playerId, String general) {
        GameSetup.pickGeneral(g, playerId, general);
    }

    public static void reroll(Game g, String playerId) { GameSetup.reroll(g, playerId); }

    public static String poolModeOf(Game g) { return GameSetup.poolModeOf(g); }

    public static String poolCn(String mode) { return GameSetup.poolCn(mode); }

    public static void unpickGeneral(Game g, String playerId) {
        GameSetup.unpickGeneral(g, playerId);
    }

    public static void congjian(Game g, int seat, Integer cardId, Integer targetSeat) {
        SkillEngine.congjian(g, seat, cardId, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    public static void kuanggu(Game g, int seat, Integer option) {
        SkillEngine.kuanggu(g, seat, option);
    }

    // ==================== 对外门面：投降（实现在 SurrenderEngine） ====================

    /** 发起投降投票 */
    public static void surrender(Game g, String playerId) {
        SurrenderEngine.propose(g, playerId);
        SkillEngine.juejingSettle(g);
    }

    /** 队友表决：agree=true 同意投降 */
    public static void surrenderVote(Game g, String playerId, boolean agree) {
        SurrenderEngine.vote(g, playerId, agree);
        SkillEngine.juejingSettle(g);
    }

    /** 发起人撤回投票 */
    public static void surrenderWithdraw(Game g, String playerId) {
        SurrenderEngine.withdraw(g, playerId);
    }

    /** 刷新投降表决名单并在安全点执行已通过的阵亡 */
    public static void surrenderSettle(Game g) {
        SurrenderEngine.evaluate(g);
        SurrenderEngine.settle(g);
    }

    /** 该玩家现在能否发起投降 */
    public static boolean canSurrender(Game g, Player p) {
        return SurrenderEngine.canPropose(g, p);
    }

    /** 该玩家所在阵营的投降冷却剩余轮数 */
    public static int surrenderCooldown(Game g, Player p) {
        return p == null ? 0 : SurrenderEngine.cooldownLeft(g, SurrenderEngine.factionKey(g, p));
    }

    /** 阵营中文名 */
    public static String surrenderFactionCn(Game g, String key) {
        return SurrenderEngine.factionCn(g, key);
    }
    public static void mulligan(Game g, int seat, boolean active) { GameSetup.mulligan(g, seat, active); }

    /** 斗地主【叫分抢地主】：score=0 不叫，1/2/3 叫分（必须高于当前最高分） */
    public static void bid(Game g, int seat, int score) { GameSetup.bid(g, seat, score); }
    public static String genderOf(String general) { return GameSetup.genderOf(general); }

    // ==================== 对外门面：新武将技能（实现见 NewGeneralSkills） ====================

    public static void shensu(Game g, int seat, List<Integer> choices, Integer equipCardId) {
        NewGeneralSkills.shensu(g, seat, choices, equipCardId);
    }

    public static void shensuTarget(Game g, int seat, Integer targetSeat) {
        NewGeneralSkills.shensuTarget(g, seat, targetSeat);
    }

    public static void jushou(Game g, int seat, boolean active) {
        NewGeneralSkills.jushou(g, seat, active);
    }

    public static void jushouChoice(Game g, int seat, Integer option, Integer cardId) {
        NewGeneralSkills.jushouChoice(g, seat, option, cardId);
    }

    public static void jiewei(Game g, int seat, Integer cardId, Integer moveCardId, Integer targetSeat) {
        NewGeneralSkills.jiewei(g, seat, cardId, moveCardId, targetSeat);
    }

    public static void pojun(Game g, int seat, List<Integer> cardIds) {
        NewGeneralSkills.pojun(g, seat, cardIds);
    }

    // ==================== 对外门面：于吉 / 荀彧 / 庞统 / 太史慈 ====================

    public static void guhuo(Game g, int seat, Integer cardId, String declaredType,
                             Integer questionSeat, List<Integer> targets) {
        FourGeneralsSkills.guhuo(g, seat, cardId, declaredType, questionSeat, targets);
    }

    public static void guhuoAsk(Game g, int seat, boolean doubt) {
        FourGeneralsSkills.guhuoAsk(g, seat, doubt);
    }

    public static void quhu(Game g, int seat, Integer cardId, Integer targetSeat) {
        FourGeneralsSkills.quhu(g, seat, cardId, targetSeat);
    }

    public static void quhuResp(Game g, int seat, Integer cardId) {
        FourGeneralsSkills.quhuResp(g, seat, cardId);
    }

    public static void quhuDamage(Game g, int seat, Integer targetSeat) {
        FourGeneralsSkills.quhuDamage(g, seat, targetSeat);
    }

    public static void jieming(Game g, int seat, Integer targetSeat) {
        FourGeneralsSkills.jieming(g, seat, targetSeat);
    }

    public static void nieyu(Game g, int seat, boolean use) {
        FourGeneralsSkills.nieyu(g, seat, use);
    }

    public static void tianyi(Game g, int seat, Integer cardId, Integer targetSeat) {
        FourGeneralsSkills.tianyi(g, seat, cardId, targetSeat);
    }

    public static void tianyiResp(Game g, int seat, Integer cardId) {
        FourGeneralsSkills.tianyiResp(g, seat, cardId);
    }

    public static void shuangxiong(Game g, int seat, boolean active) {
        RebelSkills.shuangxiong(g, seat, active);
    }

    public static void bengkui(Game g, int seat, int option) {
        RebelSkills.bengkui(g, seat, option);
    }

    /** 姜维【志继】：选择回复体力或摸牌，然后减体力上限并获得观星 */
    public static void zhiji(Game g, int seat, int option) {
        JiangWeiSkills.zhiji(g, seat, option);
    }

    public static void baonue(Game g, int seat, boolean active) {
        RebelSkills.baonue(g, seat, active);
    }

    // ==================== 曹丕 ====================

    /** 曹丕【行殇】：是否获得阵亡角色的所有牌 */
    public static void xingshang(Game g, int seat, boolean active) {
        ThreeGeneralsSkills.xingshang(g, seat, active);
    }

    /** 曹丕【放逐】：targetSeat 为空表示不发动 */
    public static void fangzhu(Game g, int seat, Integer targetSeat) {
        ThreeGeneralsSkills.fangzhu(g, seat, targetSeat);
    }

    /** 曹丕【颂威】：是否令主公摸一张牌 */
    public static void songwei(Game g, int seat, boolean active) {
        ThreeGeneralsSkills.songwei(g, seat, active);
    }

    // ==================== 孙坚 / 孟获 / 庞德 / 贾诩 ====================

    /** 孙坚【英魂】：active=false 放弃；mode=1 摸 X 弃 1，mode=2 摸 1 弃 X */
    public static void yinghun(Game g, int seat, boolean active, Integer mode, Integer targetSeat) {
        WarlordSkills.yinghun(g, seat, active, mode, targetSeat);
    }

    /** 孟获【再起】：是否放弃摸牌改为亮牌回血 */
    public static void zaiqi(Game g, int seat, boolean active) {
        WarlordSkills.zaiqi(g, seat, active);
    }

    /** 庞德【鞬出】：cardId 为空表示不发动 */
    public static void jiandu(Game g, int seat, Integer cardId) {
        WarlordSkills.jiandu(g, seat, cardId);
    }

    /** 贾诩【乱武】：cardId / targetSeat 为空表示失去 1 点体力 */
    public static void luanwu(Game g, int seat, Integer cardId, Integer targetSeat) {
        WarlordSkills.luanwu(g, seat, cardId, targetSeat);
    }

    // ==================== 对外门面：伤害 / 胜负（兼容旧调用） ====================

    public static void damage(Game g, Player target, int amount, Player source,
                              boolean allowTransfer, String element, boolean ignoreArmor,
                              Card cause) {
        CombatEngine.damage(g, target, amount, source, allowTransfer, element, ignoreArmor, cause);
    }

    public static boolean checkWin(Game g) {
        return CombatEngine.checkWin(g);
    }

    public static void killPlayer(Game g, Player dead, Player killer) {
        CombatEngine.killPlayer(g, dead, killer);
    }

    /** 对外门面：座位距离 / 攻击范围（实现在 EngineUtils） */
    public static int distance(Game g, Player from, Player to) {
        return EngineUtils.distance(g, from, to);
    }

    public static boolean inAttackRange(Game g, Player from, Player to) {
        return EngineUtils.inAttackRange(g, from, to);
    }

    /** 对外门面：中途退出（实现在 CombatEngine） */
    public static void quit(Game g, String playerId) {
        CombatEngine.quit(g, playerId);
    }

    /** 对外门面：郭嘉【遗计】（实现在 CombatEngine） */
    public static void yiji(Game g, int seat, Integer cardId, Integer targetSeat) {
        CombatEngine.yiji(g, seat, cardId, targetSeat);
    }

    /** 对外门面：夏侯惇【刚烈】（实现在 CombatEngine） */
    public static void ganglie(Game g, int seat, Boolean active) {
        CombatEngine.ganglie(g, seat, active);
    }

    /** 对外门面：夏侯惇【刚烈】二选一（实现在 CombatEngine） */
    public static void ganglieChoice(Game g, int seat, Integer choice) {
        CombatEngine.ganglieChoice(g, seat, choice);
    }

    // ==================== 回合流程 ====================

    public static void beginTurn(Game g) {
        // 武·陆逊【雄幕】：「每轮开始时」先于任何角色的准备阶段结算；
        // 用 xiongmRound 记录已触发轮次，保证同一轮不会重复询问
        if (startXiongmRound(g)) return;
        beginTurnInternal(g);
        juejingSettle(g);
    }

    static void beginTurnInternal(Game g) {
        if (!g.isPlaying()) return;
        g.setResumePending(null);
        g.setNullify(null);
        g.setShaQueue(null);

        Player p = g.currentPlayer();
        if (p == null || !p.isAlive()) { nextTurn(g); return; }

        // 妖·周泰【断脉】：被指定的角色在自己的下回合开始时生效
        if (p.isDuanmaiArmed()) {
            p.setDuanmaiArmed(false);
            p.setDuanmaiActive(true);
            g.log("【断脉】" + p.getName() + " 本回合不能成为【桃】或【桃园结义】的目标");
        }

        // 神·诸葛亮：自己的下回合开始时，上一个【狂风】/【大雾】到期
        clearDivineEffectsOf(g, p.getSeat());
        p.setKuangfengUsed(false);
        p.setDawuUsed(false);
        g.setEndPhaseWaiting(false);

        p.setShaUsed(0);
        p.getUsedNameLengths().clear();  // 啸咏「首出」展示：回合开始清空
        p.setJiuUsed(false);
        p.setJiuBuff(false);
        p.setLuoyiActive(false);
        p.setLiangUsed(false);
        p.setHuangtianUsed(false);
        p.setSkipPlay(false);
        p.setSkipDraw(false);
        p.setSkipJudge(false);
        p.setSkipDiscard(false);
        p.setShensuSkipPlay(false);
        p.setSkillUsed(false);
        // 荀彧 / 太史慈 / 庞统：出牌阶段限一次与天义本回合状态
        p.setQuhuUsed(false);
        p.setDimengUsed(false);
        p.setTianyiUsed(false);
        p.setTianyiWin(false);
        p.setTianyiFailed(false);
        p.setLianhuanUsed(false);
        // 颜良文丑【双雄】 / 董卓【崩坏】的回合内状态
        p.setShuangxiongActive(false);
        p.setShuangxiongRed(false);
        p.setShuangxiongUsed(false);
        p.setBengkuiDone(false);
        p.setFeiyangAsked(false);
        p.setTiaoxinUsed(false);
        p.setFangquanAsked(false);
        p.setFangquanSkipped(false);
        p.setZhibaaUsed(false);
        p.setHuashenStartAsked(false);
        p.setHuashenEndAsked(false);
        p.setShiTuntianUsed(false);
        p.setShiChargeMax(Math.max(p.getShiChargeMax(), p.getShiCharge()));
        if (g.getShiJixiTargets() == null) g.setShiJixiTargets(new java.util.HashMap<>());
        g.getShiJixiTargets().clear();
        if (g.getShiJixiAsked() == null) g.setShiJixiAsked(new java.util.HashSet<>());
        g.getShiJixiAsked().clear();
        if (g.getDiscardPhaseCards() == null) g.setDiscardPhaseCards(new ArrayList<>());
        g.getDiscardPhaseCards().clear();
        g.setDiscardPhaseSeat(-1);
        g.setShunshouCtx(null);
        g.setJixiEndPhase(false);
        g.setDeckShuffledThisTurn(false);
        g.getUsedCardTypesThisTurn().clear();
        g.getTianjieAskedSeats().clear();
        g.getTianjieQueue().clear();
        g.setTianjieEndPhase(false);
        g.setLieshiOtherSeat(-1);
        g.setLieshiSourceSeat(-1);
        g.getLieshiOtherOptions().clear();
        p.setSijunAsked(false);
        p.setLieshiUsed(false);
        p.setDaojieUsed(false);
        ZuZhongYanSkills.resetOnTurn(g, p);
        ZuWangLingSkills.resetOnTurn(g, p);
        for (Player q : g.getPlayers()) q.setShenjunUsed(false);
        g.setShenjunEndPlaySeat(-1);
        // 神速 / 解围的回合内状态不能带到新回合
        g.setShensuActive(false);
        g.setShensuRemaining(0);
        g.setShensuTotal(0);
        g.setSkipTurnAfterJiewei(false);
        // 武·陆逊【雄幕】：每回合首次受伤减伤，新的回合重新计数
        for (Player q : g.getPlayers()) {
            if (q != null) q.setXiongmDamaged(false);
        }
        // 武·陆逊【儒贤】：直到自己的下回合开始
        p.setRuxianActive(false);
        g.setPhase(Phase.PREPARE);
        g.log("—— 第 " + g.getRound() + " 轮 · 【" + p.getName() + "】的回合 ——");
        // 势邓艾【屯田】：任意角色回合开始时，蓄力已满则摸牌并提升上限
        ShiDengAiSkills.onAnyTurnStart(g);

        // 左慈【化身】：回合开始时可以更改亮出的化身牌（放在翻面 / 神速之前）
        if (HuaShenSkills.maybeStartChange(g, p)) return;

        // 翻面：背面朝上的角色在回合开始时翻回正面，并跳过整个回合；
        // 曹仁【解围】在这次「背面 → 正面」时触发，结算完再跳过回合。
        if (p.isFlipped()) {
            p.setFlipped(false);
            g.log("【翻面】" + p.getName() + " 从背面翻至正面");
            if (p.hasSkill(Skill.JIEWEI) && canJiewei(g, p)) {
                g.setSkipTurnAfterJiewei(true);
                startJiewei(g, p);
                return;
            }
            g.log("【翻面】" + p.getName() + " 跳过本回合");
            nextTurn(g);
            return;
        }

        // 夏侯渊【神速】：回合开始时先做选择，再进入准备阶段
        if (p.hasSkill(Skill.SHENSU)) {
            startShensu(g, p);
            return;
        }

        startPreparePhase(g, p);
    }

    /** 左慈【化身】在回合开始选择完毕后，继续翻面 / 神速 / 准备阶段 */
    static void resumeAfterHuashenStart(Game g) {
        Player p = g.currentPlayer();
        if (p == null || !p.isAlive()) { nextTurn(g); return; }
        if (p.isFlipped()) {
            p.setFlipped(false);
            g.log("【翻面】" + p.getName() + " 从背面翻至正面");
            if (p.hasSkill(Skill.JIEWEI) && canJiewei(g, p)) {
                g.setSkipTurnAfterJiewei(true);
                startJiewei(g, p);
                return;
            }
            g.log("【翻面】" + p.getName() + " 跳过本回合");
            nextTurn(g);
            return;
        }
        if (p.hasSkill(Skill.SHENSU)) {
            startShensu(g, p);
            return;
        }
        startPreparePhase(g, p);
    }

    /** 准备阶段结束：若【神速】跳过了判定 / 摸牌，直接进入出牌（或弃牌）阶段 */
    static void afterPreparePhase(Game g, Player p) {
        if (!g.isPlaying() || p == null || !p.isAlive()) return;
        if (p.isSkipJudge()) {
            p.setSkipJudge(false);
            p.setSkipDraw(false);
            g.log("【神速】" + p.getName() + " 跳过判定阶段和摸牌阶段");
            // 徐晃【截辎】：跳过摸牌阶段后，徐晃摸一张牌
            ThreeGeneralsSkills.notifyDrawSkipped(g, p);
            afterDrawPhase(g, p);
            return;
        }
        g.setPhase(Phase.JUDGE);
        judgePhase(g);
    }

    /** 准备阶段：诸葛亮【观星】、甄姬【洛神】先结算，再进入判定阶段 */
    static void startPreparePhase(Game g, Player p) {
        if (!g.isPlaying() || p == null || !p.isAlive()) return;
        // 神·张角【肆军】：准备阶段「黄」数量大于牌堆张数
        if (ZhangJiaoGodSkills.maybeSijun(g, p)) return;
        // 姜维【志继】：准备阶段开始时若没有手牌则觉醒
        if (JiangWeiSkills.maybeZhiji(g, p)) return;
        // 刘禅【若愚】 / 孙策【魂姿】：主公技觉醒 / 1 血觉醒
        LiuShanSkills.maybeRuoyu(g, p);
        SunCeSkills.maybeHunzi(g, p);
        // 邓艾【凿险】：准备阶段开始时若【田】≥3 则觉醒
        DengAiSkills.maybeZaoxian(g, p);
        if (p.hasSkill(Skill.GUANXING) && !g.getDeck().isEmpty()) {
            startGuanxing(g, p);
            return;
        }
        if (p.hasSkill(Skill.LUOSHEN)) {
            startLuoshen(g, p);
            return;
        }
        // 孙坚【英魂】：准备阶段开始时，若已受伤则询问
        if (p.hasSkill(Skill.YINGHUN) && WarlordSkills.startYinghun(g, p)) {
            return;
        }
        afterPreparePhase(g, p);
    }

    public static void resolveGuanxing(Game g, int seat, List<Integer> topOrder,
                                List<Integer> bottomOrder) {
        JudgeEngine.resolveGuanxing(g, seat, topOrder, bottomOrder);
    }

    // ==================== 对外门面：摸牌阶段技能（实现见 DrawPhaseEngine） ====================

    public static void tuxi(Game g, int seat, List<Integer> targetSeats) {
        DrawPhaseEngine.tuxi(g, seat, targetSeats);
    }

    public static void luoyi(Game g, int seat, boolean active) {
        DrawPhaseEngine.luoyi(g, seat, active);
    }

    /** 斗地主地主【飞扬】：弃两张手牌，跳过一种判定；judgeCardId 为空表示放弃 */
    public static void feiyang(Game g, int seat, Integer judgeCardId, List<Integer> cardIds) {
        DrawPhaseEngine.feiyang(g, seat, judgeCardId, cardIds);
    }

    // ==================== 对外门面：鲁肃 / 张郃 / 邓艾 ====================

    /** 刘禅【享乐】：弃基本牌（cardId 为空则杀无效） */
    public static void xiangle(Game g, int seat, Integer cardId) {
        LiuShanSkills.xiangle(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    /** 刘禅【放权】：是否跳过出牌阶段 */
    public static void fangquan(Game g, int seat, boolean skip) {
        LiuShanSkills.fangquan(g, seat, skip);
        SkillEngine.juejingSettle(g);
    }

    /** 刘禅【放权】：结束阶段弃牌并指定额外回合目标 */
    public static void fangquanEnd(Game g, int seat, Integer cardId, Integer targetSeat) {
        LiuShanSkills.fangquanEnd(g, seat, cardId, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 主公技【激将】 */
    public static void jijiang(Game g, int seat, Integer cardId, List<Integer> targets) {
        Pending pd = g.getPending();
        if (pd != null && pd.getType() == Pending.Type.JIJIANG && pd.getSeat() == seat) {
            JijiangSkills.respond(g, seat, cardId);
        } else {
            JijiangSkills.start(g, seat, targets);
        }
        SkillEngine.juejingSettle(g);
    }

    /** 孙策【制霸】：吴势力角色发起拼点 */
    public static void zhibaa(Game g, int seat, Integer cardId) {
        SunCeSkills.zhibaaStart(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    /** 孙策【制霸】：是否拒绝拼点 */
    public static void zhibaaAccept(Game g, int seat, boolean accept) {
        SunCeSkills.zhibaaAccept(g, seat, accept);
        SkillEngine.juejingSettle(g);
    }

    /** 孙策【制霸】：孙策选择拼点牌 */
    public static void zhibaaResp(Game g, int seat, Integer cardId) {
        SunCeSkills.zhibaaResp(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    /** 势邓艾【屯田】：消耗蓄力点令角色获得红桃牌，并触发【凿险】 */
    public static void shiTuntian(Game g, int seat, int consumed, List<Integer> targets) {
        ShiDengAiSkills.useTuntian(g, seat, consumed, targets);
        SkillEngine.juejingSettle(g);
    }

    /** 左慈【化身】：选择 / 保持化身牌 */
    public static void huashen(Game g, int seat, String general) {
        huashen(g, seat, general, null);
    }

    /** 左慈【化身】：选择化身武将及其一个技能 */
    public static void huashen(Game g, int seat, String general, String skillName) {
        HuaShenSkills.change(g, seat, general, skillName);
    }

    /** 斗地主：农民阵亡奖励，draw=true 摸两张牌，false 回复 1 点体力 */
    public static void farmerReward(Game g, int seat, boolean draw) {
        CombatEngine.farmerReward(g, seat, draw);
    }

    /** 左慈【新生】：是否将游戏外武将牌置入化身牌堆 */
    public static void xinsheng(Game g, int seat, boolean active) {
        HuaShenSkills.xinsheng(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    /** 神·张角【三首】：是否亮牌防止伤害 */
    public static void sanshao(Game g, int seat, boolean active) {
        ZhangJiaoGodSkills.answerSanshao(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    /** 神·张角【肆军】：准备阶段是否发动 */
    public static void sijun(Game g, int seat, boolean active) {
        ZhangJiaoGodSkills.sijun(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    /** 神·张角【天劫】：选择至多三名角色 */
    public static void tianjie(Game g, int seat, List<Integer> targets) {
        ZhangJiaoGodSkills.answerTianjie(g, seat, targets);
        SkillEngine.juejingSettle(g);
    }

    /** 族荀采【烈誓】：主动选择一项并指定另一名角色 */
    public static void lieshi(Game g, int seat, int option, Integer targetSeat) {
        ZuXunCaiSkills.lieshi(g, seat, option, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 族荀采【烈誓】：被指定的角色选择另一项 */
    public static void lieshiOther(Game g, int seat, int option) {
        ZuXunCaiSkills.lieshiOther(g, seat, option);
        SkillEngine.juejingSettle(g);
    }

    /** 族荀采【蹈节】：选择失去体力 / 锁定技并交付同族角色 */
    public static void daojie(Game g, int seat, String loseSkill, Integer targetSeat) {
        ZuXunCaiSkills.daojie(g, seat, loseSkill, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 族钟琰【观骨】：阳看牌堆 / 阴看一名角色手牌；viewCount 为选择观看的张数（1~4） */
    public static void guangu(Game g, int seat, Integer targetSeat, Integer viewCount) {
        ZuZhongYanSkills.guangu(g, seat, targetSeat, viewCount);
        SkillEngine.juejingSettle(g);
    }

    /** 族钟琰【观骨】：选择观看牌中的一张 */
    public static void guanguChoose(Game g, int seat, Integer cardId) {
        ZuZhongYanSkills.chooseGuangu(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    /** 族钟琰【保族】：是否救援同族濒死角色 */
    public static void baozu(Game g, int seat, boolean active) {
        ZuZhongYanSkills.answerBaozu(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    /** 族荀淑【神君】：把神君牌当指定牌名使用 */
    public static void shenjun(Game g, int seat, String name, Integer targetSeat) {
        ZuXunShuSkills.answerShenjun(g, seat, name, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 族王淩【驳龙】：选择目标 */
    public static void bolong(Game g, int seat, Integer targetSeat) {
        ZuWangLingSkills.bolong(g, seat, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 族王淩【驳龙】：目标选择一项 */
    public static void bolongChoice(Game g, int seat, Integer option) {
        ZuWangLingSkills.choice(g, seat, option);
        SkillEngine.juejingSettle(g);
    }

    /** 族王淩【驳龙】：发动者交给目标一张牌 */
    public static void bolongGive(Game g, int seat, Integer cardId) {
        ZuWangLingSkills.give(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    /** 族王淩【驳龙】：目标交给发动者若干张牌 */
    public static void bolongTake(Game g, int seat, List<Integer> cardIds) {
        ZuWangLingSkills.take(g, seat, cardIds);
        SkillEngine.juejingSettle(g);
    }

    /** 严颜【拒战】：回答阳 / 阴询问 */
    public static void juzhan(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null) throw new IllegalArgumentException("当前没有【拒战】询问");
        if (pd.getType() == Pending.Type.JUZHAN_YANG) {
            YanYanSkills.answerYang(g, seat, active);
        } else if (pd.getType() == Pending.Type.JUZHAN_YIN) {
            YanYanSkills.answerYin(g, seat, active);
        } else {
            throw new IllegalArgumentException("当前不是【拒战】询问");
        }
        SkillEngine.juejingSettle(g);
    }

    /** 势邓艾【急袭】：弃当前回合角色一张牌，使用虚拟多目标【顺手牵羊】 */
    public static void shiJixi(Game g, int seat, Integer costCardId, List<Integer> targets) {
        ShiDengAiSkills.jixi(g, seat, costCardId, targets);
        SkillEngine.juejingSettle(g);
    }

    /** 张昭张纮【直谏】：装备牌置入其他角色装备区并摸一张 */
    public static void zhijian(Game g, int seat, Integer cardId, Integer targetSeat) {
        ZhangZhaoSkills.zhijian(g, seat, cardId, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    /** 张昭张纮【固政】：选择返还的弃牌 */
    public static void guzheng(Game g, int seat, Integer cardId) {
        ZhangZhaoSkills.guzheng(g, seat, cardId);
        SkillEngine.juejingSettle(g);
    }

    public static void haoshi(Game g, int seat, Boolean active) {
        LuSuSkills.haoshi(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    public static void haoshiGive(Game g, int seat, List<Integer> cardIds, Integer targetSeat) {
        LuSuSkills.haoshiGive(g, seat, cardIds, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    public static void dimeng(Game g, int seat, List<Integer> cardIds) {
        LuSuSkills.dimeng(g, seat, cardIds);
        SkillEngine.juejingSettle(g);
    }

    public static void qiaobian(Game g, int seat, List<Integer> cardIds) {
        ZhangHeSkills.qiaobian(g, seat, cardIds);
        SkillEngine.juejingSettle(g);
    }

    public static void qiaobianTake(Game g, int seat, List<Integer> targetSeats) {
        ZhangHeSkills.qiaobianTake(g, seat, targetSeats);
        SkillEngine.juejingSettle(g);
    }

    public static void qiaobianMove(Game g, int seat, Integer moveCardId, Integer targetSeat) {
        ZhangHeSkills.qiaobianMove(g, seat, moveCardId, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    public static void tuntian(Game g, int seat, Boolean active) {
        DengAiSkills.tuntian(g, seat, active);
        SkillEngine.juejingSettle(g);
    }

    public static void jixi(Game g, int seat, Integer tianCardId, Integer targetSeat) {
        DengAiSkills.jixi(g, seat, tianCardId, targetSeat);
        SkillEngine.juejingSettle(g);
    }

    public static void qixingInit(Game g, int seat, List<Integer> cardIds) {
        DrawPhaseEngine.qixingInit(g, seat, cardIds);
    }

    public static void qixingReplace(Game g, int seat, List<Integer> handIds, List<Integer> starIds) {
        DrawPhaseEngine.qixingReplace(g, seat, handIds, starIds);
    }

    public static void shelie(Game g, int seat, List<Integer> cardIds) {
        DrawPhaseEngine.shelie(g, seat, cardIds);
    }

    public static void gongxin(Game g, int seat, Integer cardId, String choice) {
        DrawPhaseEngine.gongxin(g, seat, cardId, choice);
    }

    // ==================== 对外门面：技能结算（实现见 SkillEngine） ====================

    public static void juejingSettle(Game g) { SkillEngine.juejingSettle(g); }
    public static void xiongmStart(Game g, int seat, boolean active) { SkillEngine.xiongmStart(g, seat, active); }
    public static void xiongmPut(Game g, int seat, List<Integer> cardIds) { SkillEngine.xiongmPut(g, seat, cardIds); }
    public static void jiufaSettle(Game g) { SkillEngine.jiufaSettle(g); }
    public static void jiufaStart(Game g, int seat, boolean active) { SkillEngine.jiufaStart(g, seat, active); }
    public static void jiufaPick(Game g, int seat, Integer cardId) { SkillEngine.jiufaPick(g, seat, cardId); }
    public static void yaowuSettle(Game g) { SkillEngine.yaowuSettle(g); }
    public static void yaowu(Game g, int seat, Integer option) { SkillEngine.yaowu(g, seat, option); }
    public static void lianyingCheck(Game g) { SkillEngine.lianyingCheck(g); }
    public static void lianyingSettle(Game g) { SkillEngine.lianyingSettle(g); }
    public static void lianying(Game g, int seat, Boolean active) { SkillEngine.lianying(g, seat, active); }
    public static void guanxing(Game g, int seat, List<Integer> topOrder, List<Integer> bottomOrder) {
        SkillEngine.guanxing(g, seat, topOrder, bottomOrder);
    }
    public static void liuli(Game g, int seat, Integer cardId, Integer targetSeat) {
        SkillEngine.liuli(g, seat, cardId, targetSeat);
    }
    public static void duanmai(Game g, int seat, Integer targetSeat) {
        SkillEngine.duanmai(g, seat, targetSeat);
    }
    public static void fenji(Game g, int seat, boolean active) {
        SkillEngine.fenji(g, seat, active);
    }
    public static void tianxiangSettle(Game g) { SkillEngine.tianxiangSettle(g); }
    public static void tianxiang(Game g, int seat, Integer cardId, Integer targetSeat) {
        SkillEngine.tianxiang(g, seat, cardId, targetSeat);
    }
    public static void tianxiangChoice(Game g, int seat, Integer option) { SkillEngine.tianxiangChoice(g, seat, option); }
    public static void guidao(Game g, int seat, Integer cardId) { SkillEngine.guidao(g, seat, cardId); }
    public static void leiji(Game g, int seat, Integer targetSeat) { SkillEngine.leiji(g, seat, targetSeat); }
    public static Player huangtianTarget(Game g) { return SkillEngine.huangtianTarget(g); }
    public static boolean canHuangtian(Game g, Player me) { return SkillEngine.canHuangtian(g, me); }
    public static void huangtian(Game g, int seat, Integer cardId) { SkillEngine.huangtian(g, seat, cardId); }
    public static void beifenSettle(Game g) { SkillEngine.beifenSettle(g); }
    public static void lierenSettle(Game g) { SkillEngine.lierenSettle(g); }
    public static void lieren(Game g, int seat, Integer cardId) { SkillEngine.lieren(g, seat, cardId); }

    // ==================== 对外门面：出牌（实现见 PlayEngine） ====================

    public static final int LIANG_MAX = 5;

    public static void playCard(Game g, int seat, Integer cardId, List<Integer> targets) {
        PlayEngine.playCard(g, seat, cardId, targets);
    }

    public static void playCard(Game g, int seat, Integer cardId, Integer extraCardId,
                                List<Integer> targets) {
        PlayEngine.playCard(g, seat, cardId, extraCardId, targets);
    }

    public static void playCard(Game g, int seat, Integer cardId, Integer extraCardId,
                                List<Integer> targets, boolean asFire) {
        PlayEngine.playCard(g, seat, cardId, extraCardId, targets, asFire);
    }

    public static void liang(Game g, int seat, int cardId, Integer toSeat) {
        PlayEngine.liang(g, seat, cardId, toSeat);
    }

    public static void useSkill(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets) {
        PlayEngine.useSkill(g, seat, skillName, cardIds, targets, null);
    }

    /** 带数值参数的主动技（界·魏延【奇谋】的 X） */
    public static void useSkill(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets, Integer amount) {
        PlayEngine.useSkill(g, seat, skillName, cardIds, targets, amount);
    }


    public static void lvxinChoice(Game g, int seat, Integer option) {
        PlayEngine.lvxinChoice(g, seat, option);
    }

    public static void fanjianSuit(Game g, int seat, String suitName) {
        PlayEngine.fanjianSuit(g, seat, suitName);
    }

    public static void recast(Game g, int seat, Integer cardId) {
        PlayEngine.recast(g, seat, cardId);
    }

    public static void pickCard(Game g, int seat, int cardId) {
        PlayEngine.pickCard(g, seat, cardId);
    }

    // ==================== 对外门面：响应（实现见 ResponseEngine） ====================

    public static void respond(Game g, int seat, Integer cardId) {
        ResponseEngine.respond(g, seat, cardId);
    }

    public static void respond(Game g, int seat, Integer cardId, List<Integer> cardIds) {
        ResponseEngine.respond(g, seat, cardId, cardIds);
    }

    public static void respond(Game g, int seat, Integer cardId, List<Integer> cardIds,
                               boolean asFire) {
        ResponseEngine.respond(g, seat, cardId, cardIds, asFire);
    }

    // ==================== 弃牌 / 回合切换 ====================

    public static void endPlayPhase(Game g, int seat) {
        endPlayPhaseInternal(g, seat);
        juejingSettle(g);
    }

    static void endPlayPhaseInternal(Game g, int seat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        // 族荀淑【神君】：出牌阶段结束时先询问是否转化使用
        Player current = g.currentPlayer();
        boolean shenjunAsked = ZuXunShuSkills.maybeShenjunEnd(g, current);
        if (shenjunAsked) return;
        ZuXunShuSkills.clearOtherMarks(g, current);
        enterDiscardPhase(g);
    }

    static void enterDiscardPhase(Game g) {
        Player p = g.currentPlayer();
        if (p == null) return;
        // 神速：跳过弃牌阶段并翻面
        if (p.isSkipDiscard()) {
            p.setSkipDiscard(false);
            g.log("【神速】" + p.getName() + " 跳过弃牌阶段");
            endPhase(g);
            g.touch();
            return;
        }
        // 克己：出牌阶段没出过杀，直接跳过弃牌阶段
        if (p.hasSkill(Skill.KUJI) && p.getShaUsed() == 0) {
            g.log("【克己】" + p.getName() + " 本回合未出杀，跳过弃牌阶段");
            endPhase(g);
            g.touch();
            return;
        }
        g.setPhase(Phase.DISCARD);
        // 张郃【巧变】：弃牌阶段开始时可弃一张手牌跳过
        if (ZhangHeSkills.tryQiaobian(g, p, Phase.DISCARD)) return;
        // 绝境：手牌数始终为 4，弃牌上限也按 4 张算
        // 不屈：只要武将牌上有【创】，手牌上限等于【创】的数量
        int limit = (p.hasSkill(Skill.BUQU) && p.getChuangCount() > 0) ? p.getChuangCount()
                : p.hasSkill(Skill.JUEJING) ? 4
                : (p.isHandLimitByMaxHp() ? Math.max(0, p.getMaxHp()) : Math.max(0, p.getHp()));
        // 袁绍【血裔】（主公技·锁定技）：手牌上限 +2 × 其他群势力角色数
        limit += ThreeGeneralsSkills.xueyiBonus(g, p);
        // 乐·蔡文姬【霜笳】：带「胡笳」标记的手牌不计入手牌上限
        int hujia = p.getHandCount() - p.getHujiaCount();
        int freeLimit = (int) p.getHand().stream().filter(Card::isNoHandLimit).count();
        int counted = p.hasSkill(Skill.JUEJING) ? p.getHandCount() : Math.max(0, hujia - freeLimit);
        if (counted > limit) {
            Pending pd = new Pending();
            pd.setType(Pending.Type.DISCARD);
            pd.setSeat(p.getSeat());
            pd.setNeed(counted - limit);
            pd.setOptions(p.getHand().stream().map(Card::getId).collect(Collectors.toList()));
            pd.setPrompt("手牌上限 " + limit + " 张，请弃置 " + pd.getNeed() + " 张牌"
                    + (p.getHujiaCount() > 0 || freeLimit > 0
                    ? "（「胡笳」与【雄幕】获得的 8 点牌不计入手牌上限）" : ""));
            g.setPending(pd);
        } else {
            endPhase(g);
        }
        g.touch();
    }

    public static void discardCards(Game g, int seat, List<Integer> cardIds) {
        discardCardsInternal(g, seat, cardIds);
        juejingSettle(g);
    }

    static void discardCardsInternal(Game g, int seat, List<Integer> cardIds) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.DISCARD) {
            throw new IllegalArgumentException("当前不是弃牌阶段");
        }
        if (pd.getSeat() != seat) throw new IllegalArgumentException("还没轮到你弃牌");
        if (cardIds == null || cardIds.size() != pd.getNeed()) {
            throw new IllegalArgumentException("需要弃置 " + pd.getNeed() + " 张牌");
        }

        Player p = g.playerAt(seat);
        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            if (picked.stream().anyMatch(x -> x.getId() == id)) {
                throw new IllegalArgumentException("不能重复弃置同一张牌");
            }
            picked.add(findInHand(p, id));
        }
        p.getHand().removeAll(picked);
        picked.forEach(c -> toDiscard(g, c));
        g.log("【" + p.getName() + "】弃置 " + picked.size() + " 张牌："
                + cardList(picked));
        ZhangZhaoSkills.recordDiscard(g, p, picked);

        g.setPending(null);
        endPhase(g);
        g.touch();
    }

    /** 结束阶段：据守 / 闭月 / 神·诸葛亮狂风大雾依次结算 */
    static void endPhase(Game g) {
        Player p = g.currentPlayer();
        // 张昭张纮【固政】：其他角色的弃牌阶段结束时询问
        if (g.getPhase() == Phase.DISCARD && ZhangZhaoSkills.maybeGuzheng(g, p)) return;
        g.setPhase(Phase.END);
        // 曹仁【据守】：结束阶段开始时询问是否翻面摸牌
        if (p != null && p.isAlive() && p.hasSkill(Skill.JUSHOU)) {
            startJushou(g, p);
            return;
        }
        endPhaseAfterJushou(g, p);
    }

    /** 据守结算完（或没发动）后继续结束阶段：崩坏 → 闭月 → 狂风 / 大雾 → 下一回合 */
    static void endPhaseAfterJushou(Game g, Player p) {
        if (p != null && p.isAlive() && p.hasSkill(Skill.BENGKUI)
                && !p.isBengkuiDone() && RebelSkills.hasLowerHp(g, p)) {
            RebelSkills.startBengkui(g, p);
            return;
        }
        if (p != null && p.isAlive() && p.hasSkill(Skill.BIYUE)) {
            drawCards(g, p, 1);
            g.log("【闭月】" + p.getName() + " 回合结束，摸 1 张牌");
        }
        if (p != null && p.isAlive() && p.hasSkill(Skill.QIXING) && hasEndPhaseSkill(p)) {
            g.setEndPhaseWaiting(true);
            g.setPending(null);
            g.log("【狂风】/【大雾】：" + p.getName() + " 可以发动结束阶段技能，或结束回合");
            g.touch();
            return;
        }
        // 刘禅【放权】：跳过出牌阶段后，结束阶段可弃一张手牌令他人获得额外回合
        if (LiuShanSkills.maybeFangquanEnd(g, p)) return;
        finishEndPhase(g);
    }

    /** 【崩坏】失去体力进入濒死后，救回或阵亡处理完继续结束阶段 */
    static void resumeBengkui(Game g) {
        int seat = g.getBengkuiResumeSeat();
        if (seat < 0) return;
        g.setBengkuiResumeSeat(-1);
        Player p = g.playerAt(seat);
        if (p != null && p.isAlive() && p.getHp() > 0 && g.isPlaying()) {
            endPhaseAfterJushou(g, p);
        }
    }

    /** 神·诸葛亮结束阶段：玩家选择不发动 / 发动完技能后结束回合 */
    public static void endPhaseTurn(Game g, int seat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.END || !g.isEndPhaseWaiting()) {
            throw new IllegalArgumentException("当前不是等待结束阶段技能的状态");
        }
        finishEndPhase(g);
        g.touch();
    }

    static void finishEndPhase(Game g) {
        g.setEndPhaseWaiting(false);
        g.setPending(null);
        Player cur = g.currentPlayer();
        // 左慈【化身】：回合结束时可以更改亮出的化身牌
        if (HuaShenSkills.maybeEndChange(g, cur)) return;
        // 势邓艾【急袭】：一名角色的回合结束时，若本回合指定过其他角色为目标
        if (ShiDengAiSkills.maybeJixi(g, cur)) return;
        // 神·张角【天劫】：本回合牌堆洗过牌时，回合结束阶段询问
        if (ZhangJiaoGodSkills.maybeTianjie(g)) return;
        nextTurn(g);
        g.touch();
    }

    /** 清除某个神·诸葛亮施加的狂风 / 大雾（其下回合开始或死亡时） */
    static void clearDivineEffectsOf(Game g, int ownerSeat) {
        for (Player x : g.getPlayers()) {
            if (x.getFireBonusOwnerSeat() == ownerSeat) {
                x.setFireDamageBonus(0);
                x.setFireBonusOwnerSeat(-1);
            }
            if (x.getFogOwnerSeat() == ownerSeat) {
                x.setNonThunderImmune(false);
                x.setFogOwnerSeat(-1);
            }
        }
    }

    static void nextTurn(Game g) {
        if (!g.isPlaying()) return;
        returnPojunCards(g);
        Player cur = g.currentPlayer();
        int from = cur == null ? 0 : cur.getSeat();
        // 刘禅【放权】：优先开始排队的额外回合（不推进轮次）
        while (!g.getExtraTurnSeats().isEmpty()) {
            int extraSeat = g.getExtraTurnSeats().remove(0);
            Player extra = g.playerAt(extraSeat);
            if (extra == null || !extra.isAlive()) continue;
            g.setExtraTurnReturnSeat(from);
            g.setCurrent(extraSeat);
            g.log("【放权】" + extra.getName() + " 开始一个额外的回合");
            beginTurn(g);
            return;
        }
        int resume = g.getExtraTurnReturnSeat();
        if (resume >= 0) {
            from = resume;
            g.setExtraTurnReturnSeat(-1);
        }
        // 【裸衣】只在本回合内生效，交回合时清掉
        if (cur != null) {
            cur.setLuoyiActive(false);
            cur.setDuanmaiActive(false);
        }
        int n = g.getPlayers().size();
        for (int i = 1; i <= n; i++) {
            int s = (from + i) % n;
            Player p = g.playerAt(s);
            if (p != null && p.isAlive()) {
                advanceRound(g, s);
                g.setCurrent(s);
                beginTurn(g);
                return;
            }
        }
        finish(g, "无人");
    }

    /**
     * 轮次推进：以轮次锚点（开局首位行动的玩家，身份局即主公）为界，
     * 只有再次轮到锚点才算进入新的一轮，而不是每绕过座位 0 就加一轮。
     * 锚点阵亡 / 退出后，把锚点顺延给接下来行动的玩家并从这里重新计轮。
     */
    static void advanceRound(Game g, int nextSeat) {
        Player anchor = g.getRoundAnchorSeat() >= 0 ? g.playerAt(g.getRoundAnchorSeat()) : null;
        if (anchor != null && anchor.isAlive()) {
            if (nextSeat == anchor.getSeat()) g.setRound(g.getRound() + 1);
        } else {
            g.setRoundAnchorSeat(nextSeat);
            g.setRound(g.getRound() + 1);
        }
    }

    /** 【破军】：当前回合结束，所有被扣置在武将牌旁的牌回到该角色手牌 */
    static void returnPojunCards(Game g) {
        for (Player p : g.getPlayers()) {
            if (p == null || p.getPojunCards().isEmpty()) continue;
            List<Card> back = new ArrayList<>(p.getPojunCards());
            p.getPojunCards().clear();
            if (p.isAlive()) {
                p.getHand().addAll(back);
                g.log("【破军】回合结束，【" + p.getName() + "】获得武将牌旁的 "
                        + back.size() + " 张牌");
            } else {
                back.forEach(c -> toDiscard(g, c));
            }
        }
    }

    static Player nextAlive(Game g, int fromSeat) {
        int n = g.getPlayers().size();
        for (int i = 1; i <= n; i++) {
            int s = (fromSeat + i) % n;
            Player p = g.playerAt(s);
            if (p != null && p.isAlive()) return p;
        }
        return null;
    }

}
