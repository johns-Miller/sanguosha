package com.sgs.model;

import lombok.Data;

/**
 * 董卓【暴虐】：其他群势力角色造成伤害后，该角色可以判定，黑桃则董卓回复 1 点体力。
 * 伤害可能发生在结算链中间，所以先排队，等当前操作结算的空档再依次询问。
 */
@Data
public class BaonueCtx {
    /** 造成伤害的群势力角色座位（进行判定的角色） */
    private int sourceSeat;
    /** 拥有【暴虐】的董卓座位（判定为黑桃时回复体力） */
    private int lordSeat;

    public BaonueCtx() {}

    public BaonueCtx(int sourceSeat, int lordSeat) {
        this.sourceSeat = sourceSeat;
        this.lordSeat = lordSeat;
    }
}
