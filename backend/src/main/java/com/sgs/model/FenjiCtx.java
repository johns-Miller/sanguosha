package com.sgs.model;

import lombok.Data;

/**
 * 周泰【奋激】：一次「手牌被其他角色弃置 / 获得」的待询问上下文。
 */
@Data
public class FenjiCtx {
    /** 奋激持有者（周泰）座位 */
    private int ownerSeat;
    /** 手牌被弃置 / 获得的角色座位 */
    private int victimSeat;
    /** 造成弃置 / 获得的角色座位 */
    private int sourceSeat;
    /** 日志用原因，如「过河拆桥」 */
    private String reason;
}