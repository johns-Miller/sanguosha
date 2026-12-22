package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 主公技【激将】的续跑上下文：
 * - play=true 时为刘禅出牌阶段主动使用【杀】；
 * - play=false 时对应某个需要出【杀】的响应 pending（resume）。
 */
@Data
public class JijiangCtx {
    private int lordSeat = -1;
    private boolean play;
    /** 出牌阶段使用【杀】的目标座位 */
    private List<Integer> targets = new ArrayList<>();
    /** 响应模式下被打断的原始 pending */
    private Pending resume;
    /** 还可以询问的蜀势力角色座位 */
    private List<Integer> queue = new ArrayList<>();
}
