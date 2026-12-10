package com.sgs.model;

import lombok.Data;

/** 玩家互动道具：向其他玩家扔臭鸡蛋 / 番茄等，纯娱乐，不影响牌局 */
@Data
public class Interaction {
    /** 自增序号，前端按此增量播放动画 */
    private long id;
    private int fromSeat;
    private String fromName;
    private int toSeat;
    private String toName;
    /** EGG / TOMATO / FLOWER */
    private String item;
    private String itemCn;
    /** 展示文案，如「甲 向 乙 扔了臭鸡蛋」 */
    private String text;
    /** HH:mm:ss */
    private String time;

    /** 送花是正向互动，文案用「献上」而不是「扔了」 */
    public static boolean isGift(String item) {
        return "FLOWER".equals(item);
    }

    public static String cnOf(String item) {
        if (item == null) return null;
        return switch (item) {
            case "EGG" -> "臭鸡蛋";
            case "TOMATO" -> "番茄";
            case "FLOWER" -> "鲜花";
            default -> null;
        };
    }
}