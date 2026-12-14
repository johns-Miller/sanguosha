package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 曹丕【行殇】：一名角色阵亡时，把他区域里的牌暂存起来，
 * 等这次死亡结算结束后的空档再问曹丕是否获得（避免打断濒死 / 胜负流程）。
 */
@Data
public class XingshangCtx {
    /** 阵亡角色座位 */
    private int deadSeat;
    /** 阵亡角色区域里的牌（手牌 + 装备 + 判定区 + 木牛流马下的粮） */
    private List<Card> cards = new ArrayList<>();

    public XingshangCtx() {
    }

    public XingshangCtx(int deadSeat, List<Card> cards) {
        this.deadSeat = deadSeat;
        this.cards = cards;
    }
}