package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 投降投票：由阵营内一名玩家发起，同阵营其余存活队友全部同意才生效。
 * 任何一名队友反对即投降失败，该阵营进入 2 轮冷却。
 */
@Data
public class SurrenderVote {
    /** 投票序号，前端按它区分「同一阵营的两次投票」 */
    private long id;
    /** 阵营标识，见 SurrenderEngine.factionKey */
    private String faction;
    /** 发起人座位 */
    private int proposerSeat;
    /** 发起人名字（日志与界面展示） */
    private String proposerName;
    /** 发起时的轮次 */
    private int startRound;
    /** 还没表决的队友座位（不含发起人，发起人默认同意） */
    private List<Integer> waitSeats = new ArrayList<>();
    /** 已同意的座位，发起人排第一 */
    private List<Integer> agreeSeats = new ArrayList<>();
    /** 已反对的座位，非空即投降失败 */
    private List<Integer> refuseSeats = new ArrayList<>();
}
