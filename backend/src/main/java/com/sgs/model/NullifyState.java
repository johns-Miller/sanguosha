package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次锦囊结算前的「无懈可击」询问状态。
 *
 * level = 已经打出的无懈可击张数：
 *   偶数 → 原锦囊生效
 *   奇数 → 原锦囊被抵消
 * 每有人打出无懈，就重新开一轮询问（针对刚打出的那张无懈）。
 */
@Data
public class NullifyState {
    private CardType cardType;
    /** 正在结算的那张锦囊实体（延时锦囊被抵消时要进弃牌堆） */
    private Card card;
    private int userSeat;
    private List<Integer> targets = new ArrayList<>();
    private int level = 0;
    /** 本轮还没问到的座位 */
    private List<Integer> queue = new ArrayList<>();
    /** 最后打出无懈的人 */
    private int lastNullifier = -1;
    /** 是否是延时锦囊在判定阶段生效前的询问 */
    private boolean judgeDelayed;
    /** 延时锦囊判定归属的座位 */
    private int judgeOwnerSeat = -1;
    /** 判完这张延时锦囊后还要继续判定的牌 */
    private List<Card> remaining = new ArrayList<>();
}