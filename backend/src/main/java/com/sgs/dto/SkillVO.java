package com.sgs.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 武将的一个技能：枚举名 + 中文名 + 说明 + 类型 */
@Data
@AllArgsConstructor
public class SkillVO {
    private String name;
    private String cn;
    private String desc;
    /** ACTIVE / CONVERT / PASSIVE */
    private String kind;
}
