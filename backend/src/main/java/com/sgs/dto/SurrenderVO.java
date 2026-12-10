package com.sgs.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 投降投票状态：null 表示当前没有进行中的投票 */
@Data
public class SurrenderVO {
    /** 投票序号，前端按它区分同一阵营的两次投票 */
    private long id;
    /** 阵营标识 */
    private String faction;
    /** 阵营中文名：主忠方 / 反贼方 / 内奸 / 龙队 / 虎队 */
    private String factionCn;
    private int proposerSeat;
    private String proposerName;
    private int startRound;
    /** 已同意（发起人排第一，发起人自动同意） */
    private List<Integer> agreeSeats = new ArrayList<>();
    /** 还没表决 */
    private List<Integer> waitSeats = new ArrayList<>();
    /** 已反对，非空即投降失败 */
    private List<Integer> refuseSeats = new ArrayList<>();
    /** 应到票数 = agree + wait + refuse */
    private int total;
    /** 当前查询者是否需要投票 */
    private boolean canVote;
    /** 当前查询者已表态（含发起人自动同意） */
    private boolean voted;
    /** 当前查询者是否属于这次投票的阵营 */
    private boolean mine;
}
