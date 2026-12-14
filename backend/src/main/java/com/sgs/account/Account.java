package com.sgs.account;

import lombok.Data;

/** 账号（斗地主模式需要登录；身份局 / 龙虎斗仍可游客开房） */
@Data
public class Account {
    private long id;
    private String username;
    private String nickname;
    /** 欢乐豆余额（允许为负：输超了就是欠豆，靠救济 / 赢局回正） */
    private long beans;
    private int wins;
    private int losses;
    private String createdAt;
    /** 最近一次领取破产救济的日期（yyyy-MM-dd），null 表示没领过 */
    private String lastReliefDate;
}