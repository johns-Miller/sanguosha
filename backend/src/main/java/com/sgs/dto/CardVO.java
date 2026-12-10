package com.sgs.dto;

import lombok.Data;

@Data
public class CardVO {
    private int id;
    private String suit;
    /** 中文花色：黑桃 / 红桃 / 梅花 / 方块 */
    private String suitCn;
    private boolean red;
    private String point;
    private String label;
    private String type;
    private String typeCn;
    private String category;
    private String categoryCn;
    private int range;
    private String desc;
    /** 乐·蔡文姬【霜笳】：「胡笳」标记（不计入手牌上限，其他角色与持有者距离 +1/张） */
    private boolean hujia;
}