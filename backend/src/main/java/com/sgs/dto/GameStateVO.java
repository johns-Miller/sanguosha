package com.sgs.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class GameStateVO {
    private String roomId;
    private String status;
    private String statusCn;
    private String phase;
    private String phaseCn;
    private int round;
    private int currentSeat;
    private String winner;
    private List<String> log = new ArrayList<>();
    /** 战况日志（按轮次分组用） */
    private List<com.sgs.model.LogEntry> logs = new ArrayList<>();
    /** 局内聊天记录 */
    private List<com.sgs.model.ChatMessage> chat = new ArrayList<>();
    /** 玩家互动道具记录（前端按 id 增量播放动画） */
    private List<com.sgs.model.Interaction> interactions = new ArrayList<>();
    /** 最近一次攻击指向（前端按 id 去重后画箭头） */
    private com.sgs.model.ArrowGroup arrows;
    private int mySeat = -1;
    private String myRole;
    private String myRoleCn;
    /** 开局后每名玩家的身份（控制台打印用；界面仍按身份局规则隐藏） */
    private List<String> roleList = new ArrayList<>();
    private PendingVO pending;
    private List<PlayerVO> players = new ArrayList<>();
    private List<CardVO> hand = new ArrayList<>();
    /** 自己木牛流马下的粮（可像手牌一样使用 / 打出） */
    private List<CardVO> liang = new ArrayList<>();
    /** 自己本回合是否还能补粮 */
    private boolean canLiang;
    /** 自己现在能否发动【黄天】（群势力、出牌阶段、场上有当主公的张角） */
    private boolean canHuangtian;
    /** 张角【黄天】的接收者座位，-1 表示无 */
    private int huangtianSeat = -1;
    /** 神·诸葛亮结束阶段：正在等待发动狂风 / 大雾或结束回合 */
    private boolean endPhaseWaiting;
    /** 当前可用的结束阶段技能枚举名 */
    private List<String> endPhaseSkills = new ArrayList<>();
    private int deckCount;
    private int discardCount;
    private int playerCount;
    /** 房主座位（房主中途退出后会转让） */
    private int hostSeat;
    /** 自由模式：全部武将可选（含稀有武将） */
    private boolean freeMode;
    /** 武将总数（自由模式提示「全部 X 名武将任选」用） */
    private int generalTotal;
    /** 是否龙虎斗 2v2（固定 4 人、1/4 号位龙 vs 2/3 号位虎，无主公） */
    private boolean dragonTiger;
    /** 是否斗地主（固定 3 人，叫分抢地主，需要登录 + 欢乐豆） */
    private boolean douDizhu;
    /** 斗地主：地主座位，-1 表示还在叫分 */
    private int dizhuSeat = -1;
    /** 斗地主：底分（叫分 1/2/3） */
    private int baseScore = 1;
    /** 斗地主：各座位叫分，0 表示不叫 / 还没叫 */
    private int[] bids = new int[0];
    /** 武将池模式：CLASSIC 经典 / STANDARD 标准 / GODS 诸神之战 */
    private String generalPool;
    /** 武将池模式中文名：经典 / 标准 / 诸神之战 */
    private String generalPoolCn;
    /** 我是否还能整组重随一次候选武将 */
    private boolean canReroll;
    /** 进行中的投降投票，null 表示没有 */
    private SurrenderVO surrender;
    /** 我能否发起投降投票 */
    private boolean canSurrender;
    /** 我的阵营投降冷却剩余轮数，0 表示无冷却 */
    private int surrenderCooldown;
    /** 投降已全票通过、正在等待安全点执行阵亡 */
    private boolean surrenderPending;
    /** 战况统计汇总 */
    private StatsVO stats;
    private long updatedAt;
}