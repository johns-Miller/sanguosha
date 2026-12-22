package com.sgs.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PlayerVO {
    private int seat;
    private String name;
    private String general;
    /** M 男 / F 女（武将公开信息） */
    private String gender;
    /** 势力：魏 / 蜀 / 吴 / 群 / 神 */
    private String kingdom;
    /** 仅自己可见：当前这批候选武将（开局 3 个，重随后是新一批 3 个） */
    private List<CandidateVO> candidates = new ArrayList<>();
    /** 仅自己可见：重随前的上一批候选，仍然可以选择 */
    private List<CandidateVO> candidatesOld = new ArrayList<>();
    /** 仅自己可见：剩余重随次数 */
    private int rerollLeft;
    /** 是否已完成选将 */
    private boolean generalPicked;
    /** 技能枚举名，如 RENDE */
    private String skill;
    private String skillCn;
    private String skillDesc;
    /** ACTIVE / CONVERT / PASSIVE */
    private String skillKind;
    /** 该武将的全部技能（神·赵云有两个） */
    private List<SkillVO> skills = new ArrayList<>();
    /** 武将称号（前端「详情」悬浮） */
    private String generalDesc;
    /** 主动技本回合是否已发动 */
    private boolean skillUsed;
    /** 身份未知时为 null */
    private String role;
    private String roleCn;
    private int hp;
    private int maxHp;
    private int handCount;
    private List<CardVO> equips = new ArrayList<>();
    /** 乐·蔡文姬【霜笳】：手里的「胡笳」数量（所有人可见） */
    private int hujiaCount;
    /** 木牛流马下的粮：数量所有人可见 */
    private int liangCount;
    /** 木牛流马下的粮：只有本人可见具体是什么牌 */
    private List<CardVO> liang = new ArrayList<>();
    private List<CardVO> judges = new ArrayList<>();
    private boolean alive;
    /** 中途退出（视为阵亡） */
    private boolean quit;
    /** 战况统计：造成伤害 / 承受伤害 / 击杀数 */
    private int damageDealt;
    private int damageTaken;
    private int kills;
    private boolean current;
    private boolean you;
    /** 电脑玩家 */
    private boolean robot;
    /** 铁索连环：是否处于横置（连环）状态 */
    private boolean chained;
    /** 翻面：true = 背面朝上，下次回合开始翻回正面并跳过该回合 */
    private boolean flipped;
    /** 神·诸葛亮：武将牌旁的【星】数量（人人可见） */
    private int starCount;
    /** 神·诸葛亮：自己的星牌明细（仅本人可见） */
    private List<CardVO> stars = new ArrayList<>();
    /** 神·关羽：梦魇标记数量 */
    private int nightmareMarks;
    /** 许褚【裸衣】本回合是否已发动（伤害 +1 生效中） */
    private boolean luoyiActive;
    /** 神·诸葛亮【狂风】：火焰伤害 +1 */
    private int fireDamageBonus;
    /** 神·诸葛亮【大雾】：非雷电伤害被防止 */
    private boolean nonThunderImmune;
    /** 神·姜维：天任标记数量 */
    private int tianrenMarks;
    /** 神·姜维：九伐已累计的不同牌名数量 */
    private int jiufaCount;
    /** 神·姜维：九伐已凑满、等待发动 */
    private boolean jiufaPending;
    /** 神·姜维：自己的九伐牌名明细（仅本人可见） */
    private List<String> jiufaNames = new ArrayList<>();
    /** 武·陆逊：手牌上限按体力上限计算（平襄后） */
    private boolean handLimitByMaxHp;
    /** 武·陆逊：儒贤生效中（彰才任意点数可触发） */
    private boolean ruxianActive;
    /** 裴秀【行图】：上一张使用牌的点数（0 表示本局还没有使用过牌） */
    private int lastUsedPoint;
    /** 界·徐盛【破军】：武将牌旁扣置的牌数（人人可见） */
    private int pojunCount;
    /** 周泰【不屈】：武将牌上的【创】数量与明细（人人可见） */
    private int chuangCount;
    private List<CardVO> chuangCards = new ArrayList<>();
    /** 妖·周泰【断脉】：已被指定、下回合生效 */
    private boolean duanmaiArmed;
    /** 妖·周泰【断脉】：当前回合不能成为【桃】/【桃园结义】的目标 */
    private boolean duanmaiActive;
    /** 张绣【雄乱】：限定技是否已发动 */
    private boolean xiongluanUsed;
    /** 贾诩【乱武】：限定技是否已发动 */
    private boolean luanwuUsed;
    /** 张绣【雄乱】：本回合指定的目标座位（-1 表示无） */
    private int xiongluanTargetSeat = -1;
    /** 被【雄乱】指定：本回合不能使用或打出手牌 */
    private boolean handLocked;
    /** 张绣【雄乱】：判定区已废除 */
    private boolean judgeDisabled;
    /** 鲁肃【缔盟】：本出牌阶段是否已发动 */
    private boolean dimengUsed;
    /** 邓艾【屯田】：武将牌上【田】的数量 */
    private int tianCount;
    /** 邓艾【屯田】：武将牌上的【田】 */
    private List<CardVO> tian = new ArrayList<>();
    /** 张绣【雄乱】：装备区已废除 */
    private boolean equipDisabled;
    /** 界·魏延【奇谋】：限定技是否已发动 */
    private boolean qimouUsed;
    /** 界·魏延【奇谋】：本回合的 X */
    private int qimouX;
    /** 于吉【蛊惑】本回合是否已发动 */
    /** 荀彧【驱虎】本回合是否已发动 */
    private boolean quhuUsed;
    /** 太史慈【天义】本回合是否已发动 / 拼点结果 */
    private boolean tianyiUsed;
    private boolean tianyiWin;
    private boolean tianyiFailed;
    /** 庞统【涅槃】：限定技是否已发动 */
    private boolean nieyuUsed;
    /** 颜良文丑【双雄】：本回合是否已发动 / 判定牌是否为红色 */
    private boolean shuangxiongActive;
    private boolean shuangxiongRed;
    private boolean shuangxiongUsed;
    private boolean tiaoxinUsed;
    /** 姜维【挑衅】用：该角色的攻击范围内是否含有当前视角玩家 */
    private boolean tiaoxinInRange;
    /** 刘禅【放权】：本回合是否已跳过出牌阶段 */
    private boolean fangquanSkipped;
    /** 刘禅【若愚】：觉醒技是否已发动 */
    private boolean ruoyuUsed;
    /** 孙策【魂姿】：觉醒技是否已发动 */
    private boolean hunziUsed;
    /** 制霸：该吴势力角色本出牌阶段是否已发动 */
    private boolean zhibaaUsed;
    /** 势邓艾【屯田】：蓄力点 / 上限 */
    private int shiCharge;
    private int shiChargeMax;
    /** 势邓艾【屯田】：本出牌阶段是否已发动 */
    private boolean shiTuntianUsed;
    /** 左慈【化身】：化身牌数量（人人可见） */
    private int huashenCount;
    /** 左慈【化身】：当前亮出的化身牌（人人可见） */
    private String huashenRevealed;
    /** 左慈【化身】：当前获得的技能名（人人可见） */
    private String huashenSkill;
    /** 左慈【化身】：自己的全部化身牌（仅本人可见） */
    private List<String> huashenCards = new ArrayList<>();
    /** 严颜【拒战】：true=阳，false=阴 */
    private boolean juzhanYang;
    /** 神·张角【异兆】：「黄」标记数量 */
    private int huangMarks;
    /** 族荀采【烈誓】：本出牌阶段是否已发动 */
    private boolean lieshiUsed;
    /** 族荀采【蹈节】：本回合是否已触发 */
    private boolean daojieUsed;
    /** 族钟琰【观骨】：本出牌阶段是否已发动 / 当前阴阳 / 上次观看牌数 */
    private boolean guanguUsed;
    private boolean guanguYang;
    private int guanguViewed;
    /** 族钟琰【啸咏】展示：本回合已使用过的牌名字数集合；仅在该玩家自己的回合下发，其他时刻为空 */
    private List<Integer> usedNameLengths = new ArrayList<>();
    /** 族钟琰【保族】：限定技是否已发动 */
    private boolean baozuUsed;
    /** 族荀淑【神君】：已标记数量 / 标记牌名 */
    private int shenjunCount;
    private List<String> shenjunNames = new ArrayList<>();
    private boolean shenjunUsed;
    /** 族王淩【驳龙】：本出牌阶段是否已发动 */
    private boolean bolongUsed;
    private int distance = -1;
    private boolean inAttackRange;
}