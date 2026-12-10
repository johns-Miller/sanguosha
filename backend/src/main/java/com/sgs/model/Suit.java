package com.sgs.model;

/**
 * 花色。red=true 用于判定（八卦阵、乐不思蜀等）
 */
public enum Suit {
    SPADE("♠", false, "黑桃"),
    HEART("♥", true, "红桃"),
    CLUB("♣", false, "梅花"),
    DIAMOND("♦", true, "方块");

    private final String symbol;
    private final boolean red;
    /** 文字版花色，日志和界面展示用 */
    private final String cn;

    Suit(String symbol, boolean red, String cn) {
        this.symbol = symbol;
        this.red = red;
        this.cn = cn;
    }

    public String getSymbol() { return symbol; }
    public boolean isRed() { return red; }
    public String getCn() { return cn; }
}