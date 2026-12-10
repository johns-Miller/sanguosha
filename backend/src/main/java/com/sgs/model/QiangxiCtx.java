package com.sgs.model;

import lombok.Data;

/**
 * 典韦【强袭】：失去体力进入濒死后，救回来再继续对目标造成伤害的上下文。
 */
@Data
public class QiangxiCtx {
    private int ownerSeat;
    private int targetSeat;
}