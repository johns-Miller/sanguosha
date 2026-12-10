package com.sgs.model;

import lombok.Data;

/** 战况日志条目：带轮次与时间戳，供前端按「本轮行动 / 历史轮」分组展示 */
@Data
public class LogEntry {
    /** 第几轮（从主公起算，座位走一圈为一轮） */
    private int round;
    /** HH:mm:ss（Asia/Shanghai） */
    private String time;
    /** 正文，不含时间戳 */
    private String text;
}