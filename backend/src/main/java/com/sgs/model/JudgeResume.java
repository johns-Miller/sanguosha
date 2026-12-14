package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 判定续跑上下文。
 *
 * 张角【鬼道】需要在「判定牌生效前」询问是否用黑色牌替换，而判定本身分散在
 * 判定阶段、铁骑、八卦阵、刚烈、雷击等同步流程里。这里把「判定结束之后要继续做的事」
 * 序列化成一个上下文挂在 Game 上：鬼道询问期间流程挂起，张角答复后按 kind 续跑。
 */
@Data
public class JudgeResume {

    public enum Kind {
        /** 判定阶段的延时锦囊判定：生效后继续处理剩余的判定牌 */
        PHASE,
        /** 马超【铁骑】：判定后决定是否命中，或继续防具 / 出闪流程 */
        TIEJI,
        /** 八卦阵：判定后决定视为出闪还是继续询问出闪 */
        BAGUA,
        /** 夏侯惇【刚烈】：判定后决定是否进入二选一 */
        GANGLIE,
        /** 张角【雷击】：判定后按花色造成伤害 / 回复，再续跑原来的杀或群体锦囊流程 */
        LEIJI,
        /** 甄姬【洛神】：准备阶段的连续判定，黑色收牌继续判，红色结束 */
        LUOSHEN,
        /** 颜良文丑【双雄】：摸牌阶段判定，生效后获得判定牌 */
        SHUANGXIONG,
        /** 董卓【暴虐】：其他群势力造成伤害后判定，黑桃令董卓回复 1 点体力 */
        BAONUE,
        /** 邓艾【屯田】：回合外失去牌后的判定，非红桃牌置于武将牌上成为【田】 */
        TUNTIAN
    }

    private Kind kind;
    /** 判定者座位 */
    private int ownerSeat;
    /** 本次判定的原因（用于鬼道 / 鬼才的提示与洛神收牌） */
    private String reason;
    /** 还没轮到询问的判定替换者座位（鬼道 / 鬼才按座位轮流） */
    private List<Integer> replacers = new ArrayList<>();
    /** 杀 / 伤害来源座位，-1 表示无 */
    private int sourceSeat = -1;
    /** 杀目标座位 / 雷击目标座位，-1 表示无 */
    private int targetSeat = -1;
    /** PHASE：当前正在判定的延时锦囊牌 */
    private Card delayed;
    /** PHASE：还没处理的后续判定牌（按原顺序） */
    private List<Card> remaining = new ArrayList<>();
    /** 杀流程续跑用 */
    private Card shaCard;
    private List<Integer> rest = new ArrayList<>();
    private CardType shaType;
    private int shaBonus;
}