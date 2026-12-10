package com.sgs.service;

import com.sgs.engine.GameEngine;
import com.sgs.engine.RobotBrain;
import com.sgs.model.Game;
import com.sgs.model.GameStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 机器人的「手」：定时扫描所有房间，遇到电脑玩家需要行动时替它执行一步。
 * 决策逻辑全部在 {@link RobotBrain}，这里只负责加锁、限步和异常兜底。
 */
@Slf4j
@Service
public class RobotDriver {

    /** 每个房间单次 tick 只走一步：0.65 秒一步，玩家能看清电脑的每次出牌 */
    private static final int MAX_STEPS = 1;

    private final RoomService roomService;

    public RobotDriver(RoomService roomService) {
        this.roomService = roomService;
    }

    @Scheduled(fixedDelay = 650L)
    public void tick() {
        for (Game g : roomService.activeGames()) {
            synchronized (g) {
                drive(g);
            }
        }
    }

    /** 把房间推进到「等真人操作」或「本 tick 步数用尽」为止；单测可直接调用 */
    public static void drive(Game g) {
        if (g.getStatus() != GameStatus.CHOOSING && !g.isPlaying()) return;
        // 已全票通过但被询问卡住的投降：每 tick 补一次结算，避免发起人挂机后一直不阵亡
        if (!g.getSurrenderDeathSeats().isEmpty()) {
            try {
                GameEngine.surrenderSettle(g);
            } catch (RuntimeException e) {
                log.warn("投降结算异常 room={} msg={}", g.getRoomId(), e.getMessage());
            }
        }
        for (int step = 0; step < MAX_STEPS; step++) {
            RobotBrain.Move move;
            try {
                move = RobotBrain.next(g);
            } catch (RuntimeException e) {
                log.warn("机器决策异常 room={}", g.getRoomId(), e);
                return;
            }
            if (move == null) return;
            try {
                move.apply(g);
            } catch (RuntimeException e) {
                log.warn("机器执行异常 room={} move={} msg={}", g.getRoomId(), move, e.getMessage());
                RobotBrain.Move fallback;
                try {
                    fallback = RobotBrain.fallback(g);
                } catch (RuntimeException ignore) {
                    return;
                }
                if (fallback == null) return;
                try {
                    fallback.apply(g);
                } catch (RuntimeException ignore) {
                    return;
                }
            }
        }
    }
}