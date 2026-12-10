package com.sgs.model;

public enum GameStatus {
    WAITING("等待加入"),
    CHOOSING("选将中"),
    PLAYING("进行中"),
    FINISHED("已结束");

    private final String cn;

    GameStatus(String cn) { this.cn = cn; }

    public String getCn() { return cn; }
}