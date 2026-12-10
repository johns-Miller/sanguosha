package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 张角【雷击】的续跑上下文。
 *
 * 【闪】的打出可能发生在：响应【杀】、响应【万箭齐发】、八卦阵视为打出。
 * 雷击询问与判定期间，原来的结算流程挂起，结算完再按 kind 继续。
 */
@Data
public class LeijiState {

    public enum Kind {
        /** 响应【杀】出闪：结算完继续走青龙偃月刀 / 贯石斧 / 下一个目标 */
        SHA,
        /** 响应【万箭齐发】出闪：结算完继续群体响应队列 */
        GROUP,
        /** 八卦阵视为出闪：结算完直接询问下一个目标 */
        BAGUA
    }

    private Kind kind;
    private int zhangjiaoSeat;
    private int sourceSeat = -1;
    private int shaTargetSeat = -1;
    private Card shaCard;
    private List<Integer> rest = new ArrayList<>();
    private CardType shaType;
    private int shaBonus;
    /** 群体锦囊续跑：剩余响应队列 */
    private List<Integer> queue = new ArrayList<>();
    /** 雷击判定的目标 */
    private int targetSeat = -1;
}