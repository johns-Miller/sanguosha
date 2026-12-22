package com.sgs.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 势邓艾【急袭】：一张虚拟【顺手牵羊】指定多名角色时，逐个处理目标。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShunshouCtx {
    private int userSeat;
    private Card card;
    /** 还没处理的目标座位 */
    private List<Integer> rest = new ArrayList<>();
}
