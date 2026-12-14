package com.sgs.account;

import com.sgs.model.Game;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 引擎 → 账号库的结算钩子。
 * 引擎（GameEngine / CombatEngine）是纯静态方法，这里用 Spring 启动时注入的静态引用回调欢乐豆结算；
 * 单元测试直接跑引擎时该引用为 null，不会触发数据库。
 */
@Component
public class GameSettlement {

    private static final Logger log = LoggerFactory.getLogger(GameSettlement.class);
    private static volatile BeanService beanService;

    public GameSettlement(BeanService beanService) {
        GameSettlement.beanService = beanService;
    }

    /** 游戏结束时调用：只有斗地主模式且有登录玩家时才结算 */
    public static void onGameFinish(Game g) {
        BeanService svc = beanService;
        if (svc == null || g == null || !g.isDouDizhu() || g.isBeansSettled()) return;
        try {
            svc.settleDouDizhu(g);
        } catch (RuntimeException ex) {
            log.warn("斗地主欢乐豆结算失败 room={}: {}", g.getRoomId(), ex.getMessage(), ex);
        }
    }
}