package com.sgs.model;

import lombok.Data;

/** 局内聊天消息（玩家与观战者共用） */
@Data
public class ChatMessage {
    private long id;
    /** 显示名：玩家用座位昵称，观战者用自填昵称 */
    private String name;
    /** 发言者座位，观战者为 -1 */
    private int seat = -1;
    /** PLAYER / WATCHER / SYSTEM（互动道具等系统事件） */
    private String kind = "PLAYER";
    private String text;
    private long time;
}
