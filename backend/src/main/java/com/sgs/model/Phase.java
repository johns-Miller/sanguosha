package com.sgs.model;

public enum Phase {
    PREPARE("准备阶段"),
    JUDGE("判定阶段"),
    DRAW("摸牌阶段"),
    PLAY("出牌阶段"),
    DISCARD("弃牌阶段"),
    END("结束阶段");

    private final String cn;

    Phase(String cn) { this.cn = cn; }

    public String getCn() { return cn; }
}