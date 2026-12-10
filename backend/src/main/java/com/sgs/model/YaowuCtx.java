package com.sgs.model;

import lombok.Data;

/**
 * 华雄【耀武】：红色【杀】对华雄造成伤害后，伤害来源要二选一（回复 1 点体力 / 摸 1 张牌）。
 * 伤害往往发生在别人的回合结算中间，所以先把「谁伤害了谁」记进队列，等结算空档再逐个询问。
 */
@Data
public class YaowuCtx {
    /** 伤害来源座位（要做选择的人） */
    private int sourceSeat;
    /** 华雄座位（受伤的人） */
    private int targetSeat;

    public YaowuCtx() {}

    public YaowuCtx(int sourceSeat, int targetSeat) {
        this.sourceSeat = sourceSeat;
        this.targetSeat = targetSeat;
    }
}