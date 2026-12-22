package com.sgs.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 等待某位玩家做出响应（出闪 / 出桃 / 弃牌）。
 * 同一时刻最多只有一个 pending。
 */
@Data
public class Pending {
    public enum Type {
        /** 被杀指定，需要出闪 */
        SHAN,
        /** 南蛮入侵：需要出杀 */
        SHA_RESP,
        /** 万箭齐发：需要出闪 */
        SHAN_RESP,
        /** 决斗：需要出杀 */
        JUEDOU,
        /** 濒死求桃 */
        TAO,
        /** 弃牌阶段超出手牌上限 */
        DISCARD,
        /** 询问是否使用无懈可击 */
        NULLIFY,
        /** 青龙偃月刀：杀被闪避后是否追加一张杀 */
        LONGDAO,
        /** 贯石斧：杀被闪避后是否弃两张牌强制命中 */
        GUANSHI,
        /** 顺手牵羊 / 过河拆桥：由使用者挑选目标的一张牌 */
        PICK_CARD,
        /** 五谷丰登：从亮出的牌里选 1 张（使用者先选，其余按座位顺序） */
        WUGU_PICK,
        /** 火攻：目标展示一张手牌 */
        HUOGONG_SHOW,
        /** 火攻：使用者可弃一张同花色手牌造成 1 点火焰伤害 */
        HUOGONG_DISCARD,
        /** 借刀杀人：持刀者需对指定角色出【杀】，否则把武器交给使用者 */
        JIEDA,
        /** 神·诸葛亮【七星】：起始 11 张牌选择 4 张作为手牌 */
        QIXING_INIT,
        /** 神·诸葛亮【七星】：摸牌阶段结束时用手牌替换【星】 */
        QIXING_REPLACE,
        /** 许褚【裸衣】：摸牌阶段询问是否少摸一张牌换取本回合杀 / 决斗伤害 +1 */
        LUOYI,
        /** 神·吕蒙【涉猎】：从亮出的 5 张牌中每种花色至多选 1 张 */
        SHELIE,
        /** 神·吕蒙【攻心】：观看目标手牌并选择一张红桃牌处置 */
        GONGXIN,
        /** 郭嘉【遗计】：观看牌堆顶两张，逐张交给角色 */
        YIJI,
        /** 祝融【烈刃】：是否与刚被【杀】伤害的目标拼点并选择自己的拼点牌 */
        LIEREN,
        /** 祝融【烈刃】：被拼点的一方选择自己的拼点牌 */
        LIEREN_RESP,
        /** 张辽【突袭】：摸牌阶段开始时选择 1-2 名角色，放弃摸牌改为各拿一张手牌 */
        TUXI,
        /** 夏侯惇【刚烈】：受到伤害后询问是否进行判定 */
        GANGLIE,
        /** 夏侯惇【刚烈】：判定不为红桃后，伤害来源选择弃两张手牌或受到 1 点伤害 */
        GANGLIE_CHOICE,
        /** 陆逊【连营】：失去最后的手牌后询问是否摸一张牌 */
        LIANYING,
        /** 周瑜【反间】：目标选择一种花色 */
        FANJIAN_SUIT,
        /** 张角【鬼道】：判定牌生效前，张角可打出黑色牌替换 */
        GUIDAO,
        /** 张角【雷击】：使用 / 打出【闪】后选择一名其他角色进行判定 */
        LEIJI,
        /** 诸葛亮【观星】：准备阶段观看牌堆顶 X 张牌并调整顺序 */
        GUANXING,
        /** 大乔【流离】：成为【杀】目标时弃一张牌并把【杀】转移给攻击范围内的其他角色 */
        LIULI,
        /** 小乔【天香】：受到伤害时询问是否弃一张红桃手牌把这次伤害转移给一名其他角色 */
        TIANXIANG,
        /** 小乔【天香】：已选定目标，询问二选一（选项一 / 选项二） */
        TIANXIANG_CHOICE,
        /** 神·华佗【滤心】：交出牌后选择令目标摸牌还是随机弃牌 */
        LVXIN_CHOICE,
        /** 华雄【耀武】：红色【杀】造成伤害后，伤害来源选择回复体力或摸牌 */
        YAOWU,
        /** 开局换牌：是否将全部初始手牌换成等量随机新牌 */
        MULLIGAN,
        /** 斗地主：叫分抢地主（options = 0 不叫 / 高于当前最高分的 1-3） */
        DIZHU_BID,
        /** 斗地主地主【飞扬】：判定阶段开始时，是否弃两张手牌跳过一种判定 */
        FEIYANG,
        /** 斗地主：农民阵亡后，存活农民选择摸两张牌或回复 1 点体力 */
        FARMER_REWARD,
        /** 鲁肃【好施】：摸牌阶段是否多摸两张牌 */
        HAOSHI,
        /** 鲁肃【好施】：手牌大于 5 时，选择一半手牌交给手牌最少的角色 */
        HAOSHI_GIVE,
        /** 鲁肃【缔盟】：选择 X 张手牌弃置后交换两名角色的手牌 */
        DIMENG,
        /** 张郃【巧变】：是否弃一张手牌跳过当前阶段 */
        QIAOBIAN,
        /** 张郃【巧变】：跳过摸牌阶段后，选择 1-2 名有手牌的角色各获得一张手牌 */
        QIAOBIAN_TAKE,
        /** 张郃【巧变】：跳过出牌阶段后，移动场上的一张牌 */
        QIAOBIAN_MOVE,
        /** 邓艾【屯田】：回合外失去牌后，是否进行判定 */
        TUNTIAN,
        /** 武·陆逊【雄幕】：轮开始时询问是否发动 */
        XIONGMU_START,
        /** 武·陆逊【雄幕】：选择任意张手牌随机置入牌堆 */
        XIONGMU_PUT,
        /** 神·姜维【九伐】：凑满九个牌名后询问是否亮牌 */
        JIUFA_START,
        /** 神·姜维【九伐】：从亮出的牌里选择点数重复的牌 */
        JIUFA_PICK,
        /** 夏侯渊【神速】：回合开始选择至多三项 */
        SHENSU,
        /** 夏侯渊【神速】：为一张虚拟【杀】选择目标 */
        SHENSU_TARGET,
        /** 曹仁【据守】：结束阶段是否翻面并摸四张牌 */
        JUSHOU,
        /** 曹仁【据守】：摸牌后选择弃一张非装备牌 / 使用一张装备牌 */
        JUSHOU_CHOICE,
        /** 曹仁【解围】：从背面翻至正面时，弃一张牌并移动场上的一张牌 */
        JIEWEI,
        /** 界·徐盛【破军】：选择目标至多 X 张牌扣置于其武将牌旁 */
        POJUN,
        /** 妖·周泰【断脉】：选择一名角色，令其下回合不能成为【桃】/【桃园结义】的目标 */
        DUANMAI,
        /** 周泰【奋激】：是否失去 1 点体力令手牌被弃置 / 获得的角色摸两张牌 */
        FENJI,
        /** 张绣【从谏】：是否交给另一名目标一张牌 */
        CONGJIAN,
        /** 界·魏延【狂骨】：回复 1 点体力或摸一张牌 */
        KUANGGU,
        /** 于吉【蛊惑】：令一名其他角色选择是否质疑 */
        GUHUO_ASK,
        /** 荀彧【驱虎】：被拼点的角色选择拼点牌 */
        QUHU_RESP,
        /** 荀彧【驱虎】：拼点赢后，为伤害来源选择攻击范围内的角色 */
        QUHU_DAMAGE,
        /** 荀彧【节命】：选择一名角色将手牌摸至其体力上限（至多 5） */
        JIEMING,
        /** 庞统【涅槃】：濒死时是否发动限定技 */
        NIEYU,
        /** 太史慈【天义】：被拼点的角色选择拼点牌 */
        TIANYI_RESP,
        /** 颜良文丑【双雄】：摸牌阶段是否放弃摸牌并进行判定 */
        SHUANGXIONG,
        /** 董卓【崩坏】：结束阶段选择失去 1 点体力或减 1 点体力上限 */
        BENGKUI,
        /** 董卓【暴虐】：其他群势力角色造成伤害后，是否进行判定 */
        BAONUE,
        /** 姜维【挑衅】：目标需对姜维使用一张【杀】，否则其被弃置一张牌 */
        TIAOXIN,
        /** 姜维【志继】：准备阶段选择回复体力或摸牌，然后减体力上限并获得观星 */
        ZHIJI,
        /** 曹丕【行殇】：其他角色阵亡后，是否获得其所有牌 */
        XINGSHANG,
        /** 曹丕【放逐】：受到伤害后，选择一名其他角色令其摸牌并翻面 */
        FANGZHU,
        /** 曹丕【颂威】：其他魏势力角色的黑色判定牌生效后，是否令主公摸一张牌 */
        SONGWEI,
        /** 孙坚【英魂】：已受伤时，准备阶段选择一项并指定一名其他角色 */
        YINGHUN,
        /** 孟获【再起】：摸牌阶段开始时，是否放弃摸牌改为亮牌回血 */
        ZAIQI,
        /** 庞德【鞬出】：使用【杀】指定目标后，选择弃置其一张牌 */
        JIANDU,
        /** 贾诩【乱武】：对距离最近的角色使用一张【杀】，否则失去 1 点体力 */
        LUANWU,
        /** 刘禅【享乐】：使用【杀】指定刘禅后，需弃一张基本牌，否则此【杀】无效 */
        XIANGLE,
        /** 刘禅【放权】：出牌阶段开始时是否跳过出牌阶段 */
        FANGQUAN,
        /** 刘禅【放权】：结束阶段弃一张手牌，选择一名角色获得额外回合 */
        FANGQUAN_END,
        /** 主公技【激将】：蜀势力角色选择是否打出一张【杀】 */
        JIJIANG,
        /** 孙策【制霸】：已觉醒的孙策选择是否拒绝吴势力角色的拼点 */
        ZHIBAA_ACCEPT,
        /** 孙策【制霸】：孙策选择拼点牌 */
        ZHIBAA_RESP,
        /** 势邓艾【急袭】：弃当前回合角色一张牌并使用虚拟【顺手牵羊】 */
        SHI_JIXI,
        /** 张昭张纮【固政】：选择返还给当前回合角色的一张弃牌 */
        GUZHENG,
        /** 左慈【化身】：回合开始 / 结束时选择更改亮出的化身牌 */
        HUASHEN,
        /** 左慈【新生】：受到伤害后是否将游戏外武将牌置入化身牌堆 */
        XINSHENG,
        /** 严颜【拒战·阳】：成为其他角色【杀】的目标后是否发动 */
        JUZHAN_YANG,
        /** 严颜【拒战·阴】：使用【杀】指定目标后是否发动 */
        JUZHAN_YIN,
        /** 神·张角【三首】：受到伤害时是否亮出牌堆顶三张牌防止伤害 */
        SANSHAO,
        /** 神·张角【肆军】：准备阶段是否移去所有黄并随机获得点数和 36 的牌 */
        SIJUN,
        /** 神·张角【天劫】：回合结束时选择至多三名角色造成雷电伤害 */
        TIANJIE,
        /** 族荀采【烈誓】：被指定的角色选择另一项 */
        LIESHI_OTHER,
        /** 族荀采 / 族荀淑【蹈节】：选择失去体力 / 锁定技，并选择同族角色获得此牌 */
        DAOJIE,
        /** 族钟琰【观骨】：从观看的牌中选择一张 */
        GUANGU,
        /** 族荀淑【神君】：选择要转化的神君牌名并使用 */
        SHENJUN,
        /** 族钟琰【保族】：同族角色濒死是否发动 */
        BAOZU,
        /** 族王淩【驳龙】：目标选择一项 */
        BOLONG,
        /** 族王淩【驳龙】：发动者选择交给目标的一张牌 */
        BOLONG_GIVE,
        /** 族王淩【驳龙】：目标交给发动者若干张牌 */
        BOLONG_TAKE
    }

    /** 询问窗口序号：每新开一次询问自增一次，前端用它区分「同类型同座位」的两次询问 */
    private static final java.util.concurrent.atomic.AtomicLong SEQ =
            new java.util.concurrent.atomic.AtomicLong();

    /** 本次询问的唯一编号（同一个 pending 被问多次，编号不同） */
    private long uid = SEQ.incrementAndGet();

    private Type type;
    /** 需要响应的玩家座位 */
    private int seat;
    /** 发起方座位（伤害来源），-1 表示无来源 */
    private int sourceSeat = -1;
    private String prompt;
    /** 触发这次响应的牌 */
    private Card sourceCard;
    /** 造成伤害的牌（火攻等 sourceCard 被占用时单独记录，供奸雄结算） */
    private Card causeCard;
    /** 濒死还需要几个桃 / 弃牌阶段需要弃几张 */
    private int need;
    /** 七星替换：最少 / 最多可替换的张数（0 表示按 need 精确匹配） */
    private int minNeed;
    private int maxNeed;
    /** 七星替换：武将牌旁的【星】牌 id */
    private List<Integer> starOptions = new ArrayList<>();
    /** 仅向响应者展示的牌（涉猎的牌堆顶 5 张、攻心看到的目标手牌） */
    private List<Card> revealedCards = new ArrayList<>();
    /** 攻心查看的目标座位，也用于濒死求桃时记录濒死玩家 */
    private int targetSeat = -1;
    /** 濒死求桃的询问队列（座位顺序） */
    private List<Integer> queue = new ArrayList<>();
    private int queueIndex = 0;
    /** 当前可出的牌 id（前端高亮） */
    private List<Integer> options = new ArrayList<>();
    /** 【蛊惑】：扣置的牌 id（不能通过 sourceCard 暴露给质疑者） */
    @JsonIgnore
    private int hiddenCardId = -1;
    /** 【蛊惑】：声明的牌名（CardType.name()） */
    private String declaredType;

    /** 判定类询问的原因（如「雷击」「闪电」），供电脑决策使用 */
    private String judgeReason;
    /** 这次【杀】的实际牌型：普通杀 / 火杀 / 雷杀（转化杀按转化后的算） */
    /** 可选座位（流离等需要选人的询问） */
    private List<Integer> seatOptions = new ArrayList<>();
    /** 左慈【化身】：可选的武将名 */
    private List<String> generalOptions = new ArrayList<>();
    /** 左慈【化身】：当前亮出的武将名 */
    private String currentGeneral;
    /** 左慈【化身】：每个候选化身武将可选的技能（中文名） */
    private java.util.Map<String, java.util.List<String>> generalSkillOptions = new java.util.LinkedHashMap<>();
    /** 神·张角【三首】/【天劫】等：本次伤害数值 / 属性 / 是否可传导 / 是否无视防具 */
    private int damageAmount;
    private String damageElement;
    private boolean damageTransfer = true;
    private boolean damageIgnoreArmor = false;
    /** 族荀采 / 族荀淑【蹈节】：可失去的锁定技名；神君时为可选牌名 */
    private List<String> skillOptions = new ArrayList<>();
    /** 保族：造成濒死的伤害来源座位（-1 无来源） */
    private int dyingKillerSeat = -1;

    private CardType shaType;
    /** 这次【杀】的伤害加成（酒 / 烈弓） */
    private int shaBonus = 0;

    /**
     * 【无双】：每次响应需要连续打出的张数（1 = 普通）。
     * 杀需要连续 2 张【闪】，决斗双方每次响应需要连续 2 张【杀】。
     */
    private int respEach = 1;
    /** 【无双】：本次响应还需再打出几张（每打出一张 -1，打满 respEach 才算响应成功） */
    private int respLeft = 1;
}