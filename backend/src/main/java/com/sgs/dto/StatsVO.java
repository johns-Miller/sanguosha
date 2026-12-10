package com.sgs.dto;

import lombok.Data;

/** 战况统计汇总 */
@Data
public class StatsVO {
    /** 当前轮次 */
    private int round;
    /** 存活人数（不含中途退出） */
    private int aliveCount;
    /** 对局总人数 */
    private int totalPlayers;
    /** 累计造成伤害 */
    private int totalDamage;
    /** 累计阵亡（含中途退出） */
    private int totalKills;
}