package com.sgs.model;

import lombok.Data;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Data
public class Game {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private String roomId;
    private List<Player> players = new ArrayList<>();
    /** 房主座位；房主中途退出后自动转让给下一位存活玩家 */
    private int hostSeat = 0;
    /** 自由模式：可从全部武将（含 5% 稀有武将）里随便选，用于测试武将；不影响其他规则 */
    private boolean freeMode;
    /**
     * 龙虎斗 2v2：固定 4 人，1/4 号位为【龙】、2/3 号位为【虎】（座位不重排）；
     * 无主公，1/4 号位初始 4 张、4 号位 5 张，1 号位首个摸牌阶段只摸 1 张；一方两人全灭即败。
     */
    private boolean dragonTiger;

    /** 斗地主模式：固定 3 人，叫分抢地主（地主 1 人 vs 农民 2 人，地主体力上限 +1、起手多 1 张） */
    private boolean douDizhu;
    /** 斗地主：地主座位，-1 表示还没确定 */
    private int dizhuSeat = -1;
    /** 斗地主：底分 = 叫分（1/2/3），用于欢乐豆结算 */
    private int baseScore = 1;
    /** 邓艾【屯田】：上一轮结算后各座位的牌 id 快照（手牌 + 装备 + 判定区），用于检测「失去牌」 */
    private java.util.Map<Integer, java.util.Set<Integer>> lastKnownCards = new java.util.HashMap<>();
    /** 斗地主：叫分记录（0 表示不叫），索引为座位号 */
    private int[] bids = new int[0];
    /** 斗地主：还没叫分的座位队列 */
    private List<Integer> bidQueue = new ArrayList<>();
    /** 斗地主：当前最高叫分与叫分者座位 */
    private int bidHigh;
    private int bidHighSeat = -1;
    /** 斗地主：欢乐豆是否已经结算（一局只结算一次） */
    private boolean beansSettled;

    /**
     * 武将池模式：
     * CLASSIC 经典 = 普通武将池 + 神 / 乐 / 界 / 妖按各自概率顶替候选位（默认）；
     * STANDARD 标准 = 只有普通概率武将，绝不出现稀有武将；
     * GODS 诸神之战 = 只从特殊概率武将（神 / 乐 / 界 / 妖）里随机。
     */
    private String generalPool = "CLASSIC";

    /** 摸牌堆，index 0 为牌堆顶 */
    private List<Card> deck = new ArrayList<>();
    /** 弃牌堆 */
    private List<Card> discard = new ArrayList<>();

    private int current = 0;
    private int round = 1;
    /**
     * 轮次锚点座位：正式开局时置为首位行动的玩家（有主公即主公），
     * 之后只有再次轮到该座位才 +1 轮；该座位阵亡后锚点顺延到下一个行动的玩家。
     */
    private int roundAnchorSeat = -1;
    private Phase phase = Phase.PREPARE;
    private GameStatus status = GameStatus.WAITING;
    private Pending pending;

    /** 判定续跑上下文：张角【鬼道】询问期间挂起，答复后继续 */
    private JudgeResume judgeResume;
    /** 已经抽出、等待【鬼道】替换的判定牌 */
    private Card judgePendingCard;

    /** 甄姬【洛神】已经判定出的黑色牌（等这一轮判定全部结束后一起收入手牌） */
    private List<Card> luoshenCards = new ArrayList<>();
    /** 五谷丰登：已经亮出、还没被选走的牌 */
    private List<Card> wuguCards = new ArrayList<>();
    /** 五谷丰登：还没选牌的座位（使用者在前，其余按座位顺序） */
    private List<Integer> wuguQueue = new ArrayList<>();
    /** 开局换牌：正式对房开启，旧内部测试可保持关闭 */
    private boolean mulliganEnabled;
    /** 开局换牌：等待询问的座位队列 */
    private List<Integer> mulliganQueue = new ArrayList<>();
    /** 神·姜维【九伐】：亮出、还没被拿走的牌 */
    private List<Card> jiufaCards = new ArrayList<>();
    /** 神·姜维【平襄】：还没结算的火【杀】目标座位（可重复） */
    private List<Integer> pingxiangQueue = new ArrayList<>();
    /** 神·姜维【平襄】：已结算 / 总共要结算的火【杀】数 */
    private int pingxiangDone = 0;
    /** 武·陆逊【雄幕】：轮开始时等待发动的座位队列 */
    private List<Integer> xiongmQueue = new ArrayList<>();
    /** 武·陆逊【雄幕】：轮开始结算完后要开始的回合座位（-1 表示无需续跑） */
    private int roundStartSeat = -1;
    /** 小乔【天香】：排队等待询问的挂起伤害（受到伤害时触发，先寄存、结算空档再问） */
    private List<com.sgs.model.TianxiangCtx> tianxiangQueue = new ArrayList<>();
    /** 小乔【天香】：当前正在询问的那次挂起伤害 */
    private com.sgs.model.TianxiangCtx tianxiangAsk;
    /** 小乔【天香】：正在补算被挂起的伤害，此时不再重复触发天香 */
    private boolean tianxiangApplying;
    /** 张角【雷击】的续跑上下文 */
    private LeijiState leijiState;
    /** 濒死结算打断的群体响应队列，救完继续 */
    private Pending resumePending;
    /** 刘禅【放权】：排队等待结算的额外回合座位 */
    private List<Integer> extraTurnSeats = new ArrayList<>();
    /** 刘禅【放权】：额外回合结束后，从哪个座位继续正常回合（-1 表示无） */
    private int extraTurnReturnSeat = -1;
    /** 主公技【激将】：正在等待蜀势力角色打【杀】的上下文 */
    private JijiangCtx jijiang;
    /** 势邓艾【屯田】：上一次结算后各座位的「非伤害牌」id 快照 */
    private java.util.Map<Integer, java.util.Set<Integer>> lastKnownShiCards = new java.util.HashMap<>();
    /** 势邓艾【急袭】：本回合势邓艾使用牌指定过的其他角色座位 */
    private java.util.Map<Integer, java.util.Set<Integer>> shiJixiTargets = new java.util.HashMap<>();
    /** 势邓艾【急袭】：本回合已经询问过急袭的势邓艾座位 */
    private java.util.Set<Integer> shiJixiAsked = new java.util.HashSet<>();
    /** 张昭张纮【固政】：本次弃牌阶段当前角色弃置的手牌 */
    private java.util.List<Card> discardPhaseCards = new java.util.ArrayList<>();
    /** 张昭张纮【固政】：上述弃牌阶段属于哪个座位 */
    private int discardPhaseSeat = -1;
    /** 急袭的虚拟【顺手牵羊】：多目标续跑上下文 */
    private ShunshouCtx shunshouCtx;
    /** 急袭结算完后是否要继续结束回合 */
    private boolean jixiEndPhase = false;
    /** 本回合牌堆是否洗过牌（神·张角【天劫】） */
    private boolean deckShuffledThisTurn = false;
    /** 本回合已经使用过的牌类型（神·张角【三首】） */
    private java.util.Set<com.sgs.model.CardType> usedCardTypesThisTurn = new java.util.HashSet<>();
    /** 已经询问过【天劫】的神·张角座位 */
    private java.util.Set<Integer> tianjieAskedSeats = new java.util.HashSet<>();
    /** 【天劫】待造成伤害的目标队列 */
    private java.util.List<Integer> tianjieQueue = new java.util.ArrayList<>();
    /** 【天劫】伤害结算完后是否继续结束阶段 */
    private boolean tianjieEndPhase = false;
    /** 【天劫】伤害来源座位 */
    private int tianjieSourceSeat = -1;
    /** 族荀淑【神君】：在出牌阶段结束时等待神君使用，answer 后继续弃牌阶段 */
    private int shenjunEndPlaySeat = -1;
    /** 族荀淑【神君】：把 X 张神君牌当 X 张【杀】逐张结算的队列 */
    private int shenjunShaRemaining = 0;
    private int shenjunShaTarget = -1;
    private int shenjunShaOldCurrent = -1;
    private int shenjunShaEndSeat = -1;
    private boolean shenjunShaTemp = false;
    private CardType shenjunShaType = CardType.SHA;
    /** 族荀淑【神君】：是否有进行中的「X 张神君牌当 X 张杀」队列；防止空队列误清 shenjunEndPlaySeat */
    private boolean shenjunShaActive = false;
    /** 【烈誓】主动选项结算后延迟到安全结算点再询问另一项 */
    private int lieshiOtherSeat = -1;
    private int lieshiSourceSeat = -1;
    private java.util.List<Integer> lieshiOtherOptions = new java.util.ArrayList<>();
    /** 正在询问无懈可击的锦囊 */
    private NullifyState nullify;
    /** 方天画戟多目标杀被打断时的待结算队列 */
    private ShaQueue shaQueue;
    /** 铁索连环传导造成的多人同时濒死：前一个救完再结算后一个 */
    private List<Integer> dyingQueue = new ArrayList<>();
    /** 神·诸葛亮结束阶段：等待其发动【狂风】/【大雾】或结束回合 */
    private boolean endPhaseWaiting = false;
    /** 夏侯渊【神速】：本回合开始阶段还有虚拟【杀】待结算 */
    private boolean shensuActive = false;
    /** 夏侯渊【神速】：剩余待结算的虚拟【杀】数量 */
    private int shensuRemaining = 0;
    /** 夏侯渊【神速】：本次一共视为使用了几张【杀】（日志用） */
    private int shensuTotal = 0;
    /** 曹仁【解围】：翻回正面后先结算解围，再跳过本回合 */
    private boolean skipTurnAfterJiewei = false;
    /** 最近一次指向关系（前端画箭头用） */
    private ArrowGroup arrows;
    private int arrowSeq;

    /** 神·华佗【静域】：「座位:技能」→ 上次触发时的轮次（每名静域持有者的每个技能每轮限一次） */
    private java.util.Map<String, Integer> jingyuRounds = new java.util.HashMap<>();
    /** 华雄【耀武】：待询问的伤害来源队列（红色【杀】造成伤害后入队，结算空档再逐个询问） */
    private java.util.List<YaowuCtx> yaowuQueue = new java.util.ArrayList<>();
    /** 妖·周泰【断脉】：待询问的持有者座位队列（成为非【杀】伤害牌目标后入队） */
    private java.util.List<Integer> duanmaiQueue = new java.util.ArrayList<>();
    /** 周泰【奋激】：待询问的「手牌被其他角色弃置 / 获得」上下文队列 */
    private java.util.List<FenjiCtx> fenjiQueue = new java.util.ArrayList<>();
    /** 周泰【奋激】：已选择失去体力、等待濒死结算完后让受害者摸牌的上下文队列 */
    private java.util.List<FenjiCtx> fenjiDrawQueue = new java.util.ArrayList<>();
    /** 典韦【强袭】：失去体力进入濒死后，等待救回再对目标造成伤害的上下文队列 */
    private java.util.List<QiangxiCtx> qiangxiQueue = new java.util.ArrayList<>();
    /** 张绣【从谏】：多目标锦囊等待张绣选择交牌 / 放弃的上下文队列 */
    private java.util.List<CongjianCtx> congjianQueue = new java.util.ArrayList<>();
    /** 界·魏延【狂骨】：待询问的「回复体力或摸牌」上下文队列（每 1 点伤害一条） */
    private java.util.List<KuangguCtx> kuangguQueue = new java.util.ArrayList<>();
    /** 荀彧【节命】：待询问的持有者座位队列（每受到 1 点伤害一条） */
    private java.util.List<Integer> jiemingQueue = new java.util.ArrayList<>();
    /** 董卓【暴虐】：其他群势力角色造成伤害后，待询问是否判定的上下文队列 */
    private java.util.List<BaonueCtx> baonueQueue = new java.util.ArrayList<>();
    /** 董卓【崩坏】：失去体力进入濒死后，等待救回 / 阵亡结算结束再继续结束阶段 */
    private int bengkuiResumeSeat = -1;
    /** 曹丕【放逐】：待询问的持有者座位队列（每次受到伤害后入队一条） */
    private java.util.List<Integer> fangzhuQueue = new java.util.ArrayList<>();
    /** 曹丕【颂威】：待询问的魏势力判定者座位队列（黑色判定牌生效后入队） */
    private java.util.List<Integer> songweiQueue = new java.util.ArrayList<>();
    /** 曹丕【行殇】：待询问的「阵亡角色的牌」上下文队列 */
    private java.util.List<XingshangCtx> xingshangQueue = new java.util.ArrayList<>();
    /** 贾诩【乱武】：还没轮到询问「出杀或失去 1 点体力」的座位队列 */
    private java.util.List<Integer> luanwuQueue = new java.util.ArrayList<>();
    /** 【乱武】正在结算某一张【杀】：避免中途的安全点把队列推进到下一名角色 */
    private boolean luanwuBusy = false;
    /** 庞德【鞬出】：因弃置装备牌而不可被【闪】响应的那张【杀】的 id（-1 表示没有） */
    private int jianduShaId = -1;
    /** 【从谏】询问结束后是否还要继续开这一张锦囊的无懈询问 */
    private boolean congjianAwaitingNullify = false;

    /** 投降投票：同阵营队友全票同意才生效；null 表示当前没有进行中的投票 */
    private com.sgs.model.SurrenderVote surrender;
    /** 投降投票自增序号，前端按它区分两次投票 */
    private long surrenderSeq;
    /** 阵营标识 → 被否决后可以再次发起投降的轮次 */
    private java.util.Map<String, Integer> surrenderCooldown = new java.util.HashMap<>();
    /** 投降通过后等待安全点执行阵亡的座位 */
    private List<Integer> surrenderDeathSeats = new ArrayList<>();

    /** 战况日志（结构化，带轮次与时间戳），最多保留 200 条 */
    private List<LogEntry> logs = new ArrayList<>();
    /** 局内聊天，最多保留 100 条 */
    private List<ChatMessage> chat = new ArrayList<>();
    private long chatSeq = 0;
    /** 玩家互动道具记录，最多保留 60 条 */
    private List<Interaction> interactions = new ArrayList<>();
    private long interactionSeq = 0;
    /** 每人最近一次互动时间，用于限流 */
    private java.util.Map<String, Long> lastInteract = new java.util.HashMap<>();
    private String winner;
    private long updatedAt = System.currentTimeMillis();
    private int cardSeq = 0;

    public Player playerAt(int seat) {
        return players.stream().filter(p -> p.getSeat() == seat).findFirst().orElse(null);
    }

    public Player currentPlayer() {
        return playerAt(current);
    }

    /** 追加一条战况日志，自动带上当前轮次与 [HH:mm:ss] 时间戳 */
    public void log(String msg) {
        LogEntry e = new LogEntry();
        e.setRound(round);
        e.setTime(LocalTime.now(ZONE).format(LOG_TIME));
        e.setText(msg);
        logs.add(e);
        if (logs.size() > 300) logs = new ArrayList<>(logs.subList(logs.size() - 200, logs.size()));
    }

    /** 纯文本视图（"[HH:mm:ss] 正文"），保留给旧调用方与测试使用 */
    public List<String> getLog() {
        List<String> out = new ArrayList<>(logs.size());
        for (LogEntry e : logs) out.add("[" + e.getTime() + "] " + e.getText());
        return out;
    }

    public void touch() { this.updatedAt = System.currentTimeMillis(); }

    public boolean isPlaying() { return status == GameStatus.PLAYING; }
}