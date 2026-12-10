package com.sgs.model;

public enum Role {
    LORD("主公"),
    LOYAL("忠臣"),
    REBEL("反贼"),
    SPY("内奸"),
    /** 龙虎斗：1/4 号位阵营 */
    DRAGON("龙"),
    /** 龙虎斗：2/3 号位阵营 */
    TIGER("虎");

    private final String cn;

    Role(String cn) { this.cn = cn; }

    public String getCn() { return cn; }
}