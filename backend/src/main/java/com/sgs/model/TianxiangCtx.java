package com.sgs.model;

import lombok.Data;

/**
 * 小乔【天香】被挂起的一次伤害。
 *
 * <p>天香的触发点是「受到伤害时」，但本引擎的伤害结算是同步展开的，无法在伤害中途停下来等玩家点按钮。
 * 因此伤害到达天香判定点时先把这次伤害「寄存」在这里（本次伤害不生效、不扣血、不进入濒死），
 * 等当前操作结算完、没有别的询问占用窗口时，再弹出天香面板；玩家的选择决定这次伤害是被防止还是照常结算。
 */
@Data
public class TianxiangCtx {
    /** 受伤者（小乔）座位 */
    private int targetSeat;
    /** 伤害来源座位，无来源时为 -1 */
    private int sourceSeat;
    /** 原本要受到的伤害点数 */
    private int amount;
    /** 属性伤害：「火」「雷」，普通伤害为 null */
    private String element;
    /** 是否允许继续传导（铁索连环用） */
    private boolean allowTransfer = true;
    /** 是否无视防具（青釭剑） */
    private boolean ignoreArmor;
    /** 是否允许这次伤害向外传导（连环传导出去的伤害不再二次传导） */
    private boolean canSpread = true;
    /** 造成伤害的牌（杀 / 锦囊 / 闪电），技能伤害为 null */
    private Card cause;
    /** 天香弃置的那张红桃牌，未选时为 null */
    private Card heart;
    /** 天香转移给的目标座位，未选时为 -1 */
    private int pickSeat = -1;
}
