package com.sgs.dto;

import lombok.Data;

import java.util.List;

public class Requests {

    @Data
    public static class Create {
        private String playerId;
        private String nickname;
        /** 人机对战：创建房间时直接补几名电脑玩家（0 表示普通多人房间） */
        private Integer robots;
        /** 自由模式：全部武将可选（含稀有武将），用于测试武将 */
        private Boolean freeMode;
        /** 对局模式：DRAGON_TIGER = 龙虎斗 2v2（固定 4 人）；null / 其它值 = 身份局 */
        private String mode;
        /** 武将池：CLASSIC 经典（默认）/ STANDARD 标准（无稀有）/ GODS 诸神之战（只有稀有） */
        private String generalPool;
    }

    @Data
    public static class Auth {
        private String username;
        private String password;
        /** 注册时的显示昵称，可省略（默认与用户名相同） */
        private String nickname;
    }

    @Data
    public static class Bid {
        private String playerId;
        /** 叫分：0 不叫，1/2/3 分（必须高于当前最高分） */
        private Integer score;
    }

    @Data
    public static class Chat {
        private String playerId;
        /** 观战者发言时的显示名（玩家可省略，用座位昵称） */
        private String nickname;
        private String text;
    }

    @Data
    public static class Choose {
        private String playerId;
        /** 候选武将之一 */
        private String general;
    }

    @Data
    public static class Join {
        private String playerId;
        private String nickname;
    }

    @Data
    public static class PlayerOnly {
        private String playerId;
    }

    /** 祝融【烈刃】：拼点选牌；cardId=null 表示放弃 */
    @Data
    public static class Lieren {
        private String playerId;
        private Integer cardId;
    }

    /** 张辽【突袭】：要获得手牌的角色座位（空表示放弃突袭、正常摸牌） */
    @Data
    public static class Tuxi {
        private String playerId;
        private List<Integer> targetSeats;
    }

    /** 陆逊【连营】：是否失去最后一张手牌后摸一张 */
    @Data
    public static class Lianying {
        private String playerId;
        private Boolean active;
    }

    /** 周瑜【反间】：目标选择的花色（SPADE / HEART / CLUB / DIAMOND） */
    @Data
    public static class FanjianSuit {
        private String playerId;
        private String suit;
    }

    /** 张角【鬼道】：打出一张黑色牌替换判定牌；cardId=null 表示放弃 */
    @Data
    public static class Guidao {
        private String playerId;
        private Integer cardId;
    }

    /** 诸葛亮【观星】：topOrder 放回牌堆顶（按顺序），bottomOrder 依次置于牌堆底 */
    @Data
    public static class Guanxing {
        private String playerId;
        private List<Integer> topOrder;
        private List<Integer> bottomOrder;
    }

    /** 大乔【流离】：cardId=null 表示放弃；否则弃该牌并把【杀】转给 targetSeat */
    @Data
    public static class Liuli {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 小乔【天香】第一步：cardId=null 表示放弃；否则弃该红桃牌并转移给 targetSeat */
    @Data
    public static class Tianxiang {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 小乔【天香】第二步：option=1 选项一（受 1 点伤害后摸牌），option=2 选项二（失去 1 点体力后拿牌） */
    @Data
    public static class TianxiangChoice {
        private String playerId;
        private Integer option;
    }

    /** 张角【雷击】：判定目标座位；targetSeat=null 表示放弃 */
    @Data
    public static class Leiji {
        private String playerId;
        private Integer targetSeat;
    }

    /** 张角【黄天】：群势力角色交给张角的【闪】或【闪电】 */
    @Data
    public static class Huangtian {
        private String playerId;
        private Integer cardId;
    }

    /** 夏侯惇【刚烈】：是否进行判定 */
    @Data
    public static class Ganglie {
        private String playerId;
        private Boolean active;
    }

    /** 夏侯惇【刚烈】：伤害来源选择 1=弃置两张手牌 / 2=受到 1 点伤害 */
    @Data
    public static class GanglieChoice {
        private String playerId;
        private Integer choice;
    }

    /** 神·华佗【滤心】：1=令目标摸 X 张牌，2=令目标随机弃置 X 张手牌 */
    @Data
    public static class LvxinChoice {
        private String playerId;
        private Integer option;
    }

    /** 华雄【耀武】：1=回复 1 点体力，2=摸 1 张牌 */
    @Data
    public static class Yaowu {
        private String playerId;
        private Integer option;
    }

    /** 许褚【裸衣】：是否发动（发动则少摸一张牌，本回合杀 / 决斗伤害 +1） */
    @Data
    public static class Luoyi {
        private String playerId;
        private Boolean active;
    }

    /** 开局换牌：active=true 换掉全部初始手牌，false 保留 */
    @Data
    public static class Mulligan {
        private String playerId;
        private Boolean active;
    }

    /** 武·陆逊【雄幕】：是否发动 */
    @Data
    public static class XiongmStart {
        private String playerId;
        private Boolean active;
    }

    /** 武·陆逊【雄幕】：选择要随机置入牌堆的手牌（cardIds 为空表示跳过） */
    @Data
    public static class XiongmPut {
        private String playerId;
        private java.util.List<Integer> cardIds;
    }

    /** 神·姜维【九伐】：是否亮出牌堆顶九张牌 */
    @Data
    public static class JiufaStart {
        private String playerId;
        private Boolean active;
    }

    /** 神·姜维【九伐】：选择获得一张点数重复的牌（cardId 为空表示放弃剩余选牌） */
    @Data
    public static class JiufaPick {
        private String playerId;
        private Integer cardId;
    }

    /** 房主切换「自由模式」（仅等待开局阶段可用） */
    @Data
    public static class FreeMode {
        private String playerId;
        private Boolean freeMode;
    }

    /** 切换武将池模式：CLASSIC / STANDARD / GODS */
    @Data
    public static class GeneralPool {
        private String playerId;
        private String generalPool;
    }

    @Data
    public static class Interact {
        private String playerId;
        private Integer targetSeat;
        /** EGG / TOMATO */
        private String item;
    }

    /** 顺手牵羊 / 过河拆桥：挑选目标的一张牌，cardId = -1 表示从手牌随机拿一张 */
    @Data
    public static class PickCard {
        private String playerId;
        private Integer cardId;
    }

    @Data
    public static class Play {
        private String playerId;
        private Integer cardId;
        /** 丈八蛇矛：第二张手牌，其余情况不传 */
        private Integer extraCardId;
        /** 朱雀羽扇：把普通【杀】当火【杀】使用 */
        private Boolean asFire;
        private List<Integer> targets;
    }

    @Data
    public static class Respond {
        private String playerId;
        /** null 表示放弃 */
        private Integer cardId;
        /** 贯石斧弃两张牌时使用 */
        private List<Integer> cardIds;
        /** 朱雀羽扇：响应借刀杀人时把普通【杀】当火【杀】打出 */
        private Boolean asFire;
        private Boolean giveUp;
    }

    @Data
    public static class Discard {
        private String playerId;
        private List<Integer> cardIds;
    }

    /** 【木牛流马】补粮：把一张手牌扣为粮；toSeat 有效时转移整张宝物及全部粮 */
    @Data
    public static class Liang {
        private String playerId;
        private Integer cardId;
        /** 整宝转移目标座位；不传 / 负数表示粮留在自己的木牛流马下 */
        private Integer toSeat;
    }

    /** 神·诸葛亮【七星】：起始选牌 / 摸牌阶段替换 */
    @Data
    public static class Qixing {
        private String playerId;
        /** 起始：选作手牌的 4 张；替换：要放入【星】的手牌 */
        private List<Integer> cardIds;
        /** 替换：要取回手牌的【星】牌 id，与 cardIds 等量 */
        private List<Integer> starIds;
    }

    /** 神·吕蒙【涉猎】：选择要获得的花色代表牌；cardIds 为空表示不发动 */
    @Data
    public static class Shelie {
        private String playerId;
        private List<Integer> cardIds;
    }

    /** 神·吕蒙【攻心】：choice = DISCARD / TOP，null / GIVE_UP 表示放弃 */
    @Data
    public static class Gongxin {
        private String playerId;
        private Integer cardId;
        private String choice;
    }

    /** 郭嘉【遗计】：把亮出的一张牌交给 targetSeat；cardId / targetSeat 为空表示放弃剩余牌 */
    @Data
    public static class Yiji {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 重铸【铁索连环】 */
    @Data
    public static class Recast {
        private String playerId;
        private Integer cardId;
    }

    /** 夏侯渊【神速】：choices 为 1/2/3 的子集；选 2 时 equipCardId 为要弃置的装备牌 */
    @Data
    public static class Shensu {
        private String playerId;
        private List<Integer> choices;
        private Integer equipCardId;
    }

    /** 夏侯渊【神速】：为一张虚拟【杀】选择目标 */
    @Data
    public static class ShensuTarget {
        private String playerId;
        private Integer targetSeat;
    }

    /** 曹仁【据守】：是否翻面并摸四张牌 */
    @Data
    public static class Jushou {
        private String playerId;
        private Boolean active;
    }

    /** 曹仁【据守】：option=1 弃一张非装备牌，option=2 使用一张装备牌 */
    @Data
    public static class JushouChoice {
        private String playerId;
        private Integer option;
        private Integer cardId;
    }

    /** 曹仁【解围】：cardId 为空表示放弃；否则弃一张牌并把 moveCardId 移到 targetSeat */
    @Data
    public static class Jiewei {
        private String playerId;
        private Integer cardId;
        private Integer moveCardId;
        private Integer targetSeat;
    }

    /** 界·徐盛【破军】：cardIds 为空表示不发动 */
    @Data
    public static class Pojun {
        private String playerId;
        private List<Integer> cardIds;
    }

    /** 妖·周泰【断脉】：targetSeat=null 表示不发动 */
    @Data
    public static class Duanmai {
        private String playerId;
        private Integer targetSeat;
    }

    /** 周泰【奋激】：是否失去 1 点体力令其摸两张牌 */
    @Data
    public static class Fenji {
        private String playerId;
        private Boolean active;
    }

    @Data
    public static class Unchoose {
        private String playerId;
    }

    @Data
    public static class Congjian {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    @Data
    public static class Kuanggu {
        private String playerId;
        private Integer option;
    }

    /** 发起 / 撤回投降投票 */
    @Data
    public static class Surrender {
        private String playerId;
    }

    /** 投降表决：agree=true 同意投降 */
    @Data
    public static class SurrenderVote {
        private String playerId;
        private Boolean agree;
    }

    @Data
    public static class UseSkill {
        private String playerId;
        /** 技能枚举名，如 RENDE / ZHIENG / LIJIAN / WUSHENG / GUOSE */
        private String skill;
        private List<Integer> cardIds;
        private List<Integer> targets;
        /** 带数值的主动技参数（界·魏延【奇谋】的 X） */
        private Integer amount;
    }

    /** 于吉【蛊惑】：扣置 cardId，声明 declaredType，令 questionSeat 质疑 */
    @Data
    public static class Guhuo {
        private String playerId;
        private Integer cardId;
        /** CardType 枚举名，如 SHA / TAO / WUZHONG */
        private String declaredType;
        private Integer questionSeat;
        private List<Integer> targets;
    }

    /** 于吉【蛊惑】：质疑者选择是否质疑 */
    @Data
    public static class GuhuoAsk {
        private String playerId;
        private Boolean doubt;
    }

    /** 荀彧【驱虎】：cardId 拼点牌，targetSeat 被拼点角色 */
    @Data
    public static class Quhu {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 荀彧【驱虎】：被拼点角色选牌 */
    @Data
    public static class QuhuResp {
        private String playerId;
        private Integer cardId;
    }

    /** 荀彧【驱虎】：拼点赢后选择伤害目标 */
    @Data
    public static class QuhuDamage {
        private String playerId;
        private Integer targetSeat;
    }

    /** 荀彧【节命】：选择摸牌角色 */
    @Data
    public static class Jieming {
        private String playerId;
        private Integer targetSeat;
    }

    /** 庞统【涅槃】：use=true 发动 */
    @Data
    public static class Nieyu {
        private String playerId;
        private Boolean use;
    }

    /** 太史慈【天义】：cardId 拼点牌，targetSeat 被拼点角色 */
    @Data
    public static class Tianyi {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 太史慈【天义】：被拼点角色选牌 */
    @Data
    public static class TianyiResp {
        private String playerId;
        private Integer cardId;
    }

    /** 颜良文丑【双雄】：是否放弃摸牌并判定 */
    @Data
    public static class Shuangxiong {
        private String playerId;
        private Boolean active;
    }

    /** 董卓【崩坏】：option=1 失去 1 点体力，option=2 减 1 点体力上限 */
    @Data
    public static class Bengkui {
        private String playerId;
        private Integer option;
    }

    /** 斗地主：农民阵亡奖励，draw=true 摸两张牌，false 回复 1 点体力 */
    @Data
    public static class FarmerReward {
        private String playerId;
        private Boolean draw;
    }

    /** 斗地主地主【飞扬】：judgeCardId 为空表示放弃；否则弃 2 张手牌并跳过该判定 */
    @Data
    public static class Feiyang {
        private String playerId;
        /** 要跳过的那张判定牌 id（必须在判定区里） */
        private Integer judgeCardId;
        /** 要弃置的 2 张手牌 */
        private List<Integer> cardIds;
    }

    /** 鲁肃【好施】：是否多摸两张 */
    @Data
    public static class Haoshi {
        private String playerId;
        private Boolean active;
    }

    /** 鲁肃【好施】：交出 N 张手牌给手牌最少的角色 */
    @Data
    public static class HaoshiGive {
        private String playerId;
        private List<Integer> cardIds;
        private Integer targetSeat;
    }

    /** 鲁肃【缔盟】：弃 X 张手牌 */
    @Data
    public static class Dimeng {
        private String playerId;
        private List<Integer> cardIds;
    }

    /** 张郃【巧变】：弃一张手牌跳过当前阶段 */
    @Data
    public static class Qiaobian {
        private String playerId;
        private List<Integer> cardIds;
    }

    /** 张郃【巧变】：跳过摸牌后的拿牌目标 */
    @Data
    public static class QiaobianTake {
        private String playerId;
        private List<Integer> targetSeats;
    }

    /** 张郃【巧变】：跳过出牌后的移牌 */
    @Data
    public static class QiaobianMove {
        private String playerId;
        private Integer moveCardId;
        private Integer targetSeat;
    }

    /** 邓艾【屯田】：是否判定 */
    @Data
    public static class Tuntian {
        private String playerId;
        private Boolean active;
    }

    /** 邓艾【急袭】：一张【田】当【顺手牵羊】 */
    @Data
    public static class Jixi {
        private String playerId;
        private Integer tianCardId;
        private Integer targetSeat;
    }

    /** 董卓【暴虐】：是否进行判定 */
    @Data
    public static class Baonue {
        private String playerId;
        private Boolean active;
    }

    /** 刘禅【享乐】：弃置一张基本牌（cardId 为空表示不弃，杀无效） */
    @Data
    public static class Xiangle {
        private String playerId;
        private Integer cardId;
    }

    /** 刘禅【放权】：是否跳过出牌阶段 */
    @Data
    public static class Fangquan {
        private String playerId;
        private Boolean skip;
    }

    /** 刘禅【放权】：结束阶段弃一张手牌并令目标获得额外回合 */
    @Data
    public static class FangquanEnd {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 主公技【激将】：cardId 为蜀势力角色打出的【杀】；targets 为出牌阶段使用【杀】的目标 */
    @Data
    public static class Jijiang {
        private String playerId;
        private Integer cardId;
        private List<Integer> targets;
    }

    /** 孙策【制霸】：吴势力角色发起拼点，cardId 为拼点牌 */
    @Data
    public static class Zhibaa {
        private String playerId;
        private Integer cardId;
    }

    /** 孙策【制霸】：已觉醒的孙策选择是否拒绝拼点 */
    @Data
    public static class ZhibaaAccept {
        private String playerId;
        private Boolean accept;
    }

    /** 孙策【制霸】：孙策选择拼点牌 */
    @Data
    public static class ZhibaaResp {
        private String playerId;
        private Integer cardId;
    }

    /** 姜维【志继】：option=1 回复1点体力，option=2 摸两张牌 */
    @Data
    public static class Zhiji {
        private String playerId;
        private Integer option;
    }

    /** 曹丕【行殇】：是否获得阵亡角色的所有牌 */
    @Data
    public static class Xingshang {
        private String playerId;
        private Boolean active;
    }

    /** 曹丕【放逐】：令一名其他角色摸牌并翻面；targetSeat 为空表示不发动 */
    @Data
    public static class Fangzhu {
        private String playerId;
        private Integer targetSeat;
    }

    /** 曹丕【颂威】：是否令主公摸一张牌 */
    @Data
    public static class Songwei {
        private String playerId;
        private Boolean active;
    }

    /** 孙坚【英魂】：active=false 放弃；mode=1 令其摸 X 弃 1，mode=2 令其摸 1 弃 X */
    @Data
    public static class Yinghun {
        private String playerId;
        private Boolean active;
        private Integer mode;
        private Integer targetSeat;
    }

    /** 孟获【再起】：是否放弃摸牌改为亮牌回血 */
    @Data
    public static class Zaiqi {
        private String playerId;
        private Boolean active;
    }

    /** 庞德【鞬出】：弃置目标的一张牌；cardId 为空表示不发动 */
    @Data
    public static class Jiandu {
        private String playerId;
        private Integer cardId;
    }

    /** 贾诩【乱武】：cardId / targetSeat 为空表示不出【杀】，失去 1 点体力 */
    @Data
    public static class Luanwu {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 势邓艾【屯田】：consumed 为消耗的蓄力点，targets 为获得红桃牌的角色 */
    @Data
    public static class ShiTuntian {
        private String playerId;
        private Integer consumed;
        private List<Integer> targets;
    }

    /** 势邓艾【急袭】：costCardId=-1 表示随机弃当前回合角色一张手牌；空表示放弃 */
    @Data
    public static class ShiJixi {
        private String playerId;
        private Integer costCardId;
        private List<Integer> targets;
    }

    /** 张昭张纮【直谏】：cardId 为装备牌，targetSeat 为目标角色 */
    @Data
    public static class Zhijian {
        private String playerId;
        private Integer cardId;
        private Integer targetSeat;
    }

    /** 张昭张纮【固政】：cardId 为返还的牌；空表示放弃 */
    @Data
    public static class Guzheng {
        private String playerId;
        private Integer cardId;
    }

    /** 左慈【化身】：general 为空表示保持当前亮出的化身牌 */
    @Data
    public static class HuaShen {
        private String playerId;
        private String general;
        /** 化身武将的一个技能（中文名）；为空时保持旧版随机行为 */
        private String skill;
    }

    /** 左慈【新生】：active=false 放弃 */
    @Data
    public static class XinSheng {
        private String playerId;
        private Boolean active;
    }

    /** 严颜【拒战】：回答当前阳 / 阴询问 */
    @Data
    public static class Juzhan {
        private String playerId;
        private Boolean active;
    }

    /** 神·张角【三首】：是否亮牌防止伤害 */
    @Data
    public static class Sanshao {
        private String playerId;
        private Boolean active;
    }

    /** 神·张角【肆军】：是否发动 */
    @Data
    public static class Sijun {
        private String playerId;
        private Boolean active;
    }

    /** 神·张角【天劫】：至多三名目标 */
    @Data
    public static class Tianjie {
        private String playerId;
        private List<Integer> targets;
    }

    /** 族荀采【烈誓】：选项 + 另一名角色 */
    @Data
    public static class Lieshi {
        private String playerId;
        private Integer option;
        private Integer targetSeat;
    }

    /** 族荀采【烈誓】：被指定角色选择另一项 */
    @Data
    public static class LieshiOther {
        private String playerId;
        private Integer option;
    }

    /** 族荀采【蹈节】：loseSkill 为空表示失去 1 点体力 */
    @Data
    public static class Daojie {
        private String playerId;
        private String loseSkill;
        private Integer targetSeat;
    }

    /** 族钟琰【观骨】：开始观看（阴需要 targetSeat） */
    @Data
    public static class Guangu {
        private String playerId;
        private Integer targetSeat;
        /** 选择观看的张数（1~4，缺省 4；阴按目标手牌数封顶） */
        private Integer viewCount;
    }

    /** 族钟琰【观骨】：选择观看牌中的一张 */
    @Data
    public static class GuanguChoose {
        private String playerId;
        private Integer cardId;
    }

    /** 族钟琰【保族】：是否发动 */
    @Data
    public static class Baozu {
        private String playerId;
        private Boolean active;
    }

    /** 族荀淑【神君】：选择牌名与目标 */
    @Data
    public static class Shenjun {
        private String playerId;
        private String name;
        private Integer targetSeat;
    }

    /** 族王淩【驳龙】：开始选择目标 */
    @Data
    public static class Bolong {
        private String playerId;
        private Integer targetSeat;
    }

    /** 族王淩【驳龙】：目标选择第 1 / 2 项 */
    @Data
    public static class BolongChoice {
        private String playerId;
        private Integer option;
    }

    /** 族王淩【驳龙】：发动者交牌 */
    @Data
    public static class BolongGive {
        private String playerId;
        private Integer cardId;
    }

    /** 族王淩【驳龙】：目标交牌 */
    @Data
    public static class BolongTake {
        private String playerId;
        private List<Integer> cardIds;
    }
}