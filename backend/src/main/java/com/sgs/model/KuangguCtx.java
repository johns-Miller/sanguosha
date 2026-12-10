package com.sgs.model;

import lombok.Data;

/** 狂骨：每对距离 1 以内角色造成 1 点伤害，排队一次「回复 1 点体力或摸一张牌」的选择。 */
@Data
public class KuangguCtx {
    /** 拥有狂骨的伤害来源座位 */
    private int ownerSeat;
    /** 受到伤害的角色座位 */
    private int targetSeat;

    public KuangguCtx() {}

    public KuangguCtx(int ownerSeat, int targetSeat) {
        this.ownerSeat = ownerSeat;
        this.targetSeat = targetSeat;
    }
}