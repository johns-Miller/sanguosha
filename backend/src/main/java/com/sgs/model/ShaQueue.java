package com.sgs.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 方天画戟多目标杀：某个目标结算时若被打断（濒死求桃等），
 * 把剩余目标存下来，等打断结束后继续。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShaQueue {
    private int sourceSeat;
    private Card shaCard;
    /** 这次杀的实际牌型（普通杀 / 火杀 / 雷杀） */
    private CardType shaType;
    /** 酒带来的伤害加成 */
    private int shaBonus = 0;
    private List<Integer> rest = new ArrayList<>();
}