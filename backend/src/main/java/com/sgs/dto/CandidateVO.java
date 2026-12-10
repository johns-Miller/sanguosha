package com.sgs.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 选将阶段的候选武将 */
@Data
public class CandidateVO {
    private String general;
    /** M / F */
    private String gender;
    /** 势力：魏 / 蜀 / 吴 / 群 / 神 */
    private String kingdom;
    private String genderCn;
    /** 武将体力上限（选将时展示，主公加成另算） */
    private int hp;
    /** 技能枚举名，如 RENDE */
    private String skill;
    private String skillCn;
    private String skillDesc;
    /** ACTIVE / CONVERT / PASSIVE */
    private String skillKind;
    /** 该武将的全部技能（神·赵云有两个） */
    private List<SkillVO> skills = new ArrayList<>();
    /** 武将称号（前端「详情」悬浮） */
    private String generalDesc;
}
