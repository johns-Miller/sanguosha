package com.sgs.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PendingVO {
    /** 询问窗口编号：同一个人被连续问两次（如无懈被反后又轮回），编号不同 */
    private long uid;
    private String type;
    private int seat;
    private String prompt;
    private int need;
    private int minNeed;
    private int maxNeed;
    private List<Integer> options = new ArrayList<>();
    /** 可选座位（如【流离】可转移到的角色、突袭可选的武将） */
    private List<Integer> seatOptions = new ArrayList<>();
    /** 左慈【化身】：可选的武将名 */
    private List<String> generalOptions = new ArrayList<>();
    /** 左慈【化身】：当前亮出的武将名 */
    private String currentGeneral;
    /** 左慈【化身】：每个候选化身武将可选的技能（中文名） */
    private java.util.Map<String, java.util.List<String>> generalSkillOptions = new java.util.LinkedHashMap<>();
    /** 神·张角【三首】等：本次伤害数值 / 属性 */
    private int damageAmount;
    private String damageElement;
    /** 族荀采【蹈节】：可失去的锁定技名 */
    private List<String> skillOptions = new ArrayList<>();
    /** 七星替换：武将牌旁的【星】牌 id */
    private List<Integer> starOptions = new ArrayList<>();
    /** 仅向本次询问的响应者展示：涉猎亮出的牌堆顶牌、攻心看到的手牌 */
    private List<CardVO> revealedCards = new ArrayList<>();
    /** 于吉【蛊惑】声明的牌名（CardType 枚举名） */
    private String declaredType;
    private int sourceSeat;
    private int targetSeat;
    private boolean yours;
}