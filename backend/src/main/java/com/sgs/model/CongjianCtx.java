package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 张绣【从谏】：一次多目标锦囊的触发上下文，等玩家选择交牌 / 放弃后继续原锦囊结算。 */
@Data
public class CongjianCtx {
    /** 张绣座位 */
    private int ownerSeat;
    /** 实际结算的锦囊类型 */
    private CardType trickType;
    /** 这张锦囊的牌（用于日志与后续无懈） */
    private Card trickCard;
    /** 锦囊的转化来源（国色 / 奇袭等），普通使用为 null */
    private String viaSkill;
    /** 这张锦囊的全部实际目标座位 */
    private List<Integer> targets = new ArrayList<>();
}