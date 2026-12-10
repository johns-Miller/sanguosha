package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次指向关系（谁打向谁），前端据此在牌桌上画箭头。
 * 每次出牌 / 出杀产生一组，id 递增，前端按 id 去重后短暂展示。
 */
@Data
public class ArrowGroup {
    private int id;
    /** 发动方座位 */
    private int fromSeat;
    /** 承受方座位（群体锦囊会有多个） */
    private List<Integer> toSeats = new ArrayList<>();
    /** 牌名，用于箭头上的小标签，如「杀」「南蛮入侵」 */
    private String cardCn;
}
