package com.sgs.account;

import com.sgs.model.Game;
import com.sgs.model.Player;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 欢乐豆：入场校验、破产救济、斗地主一局结算。
 * 规则（与前端说明一致）：初始 10000，底注 1000，叫分即倍数；
 * 地主赢：两名农民各输 1000×倍数；地主输：给两名农民各 1000×倍数。
 * 允许负豆：输超了就记成负数（欠豆），后续靠赢局或每日救济回正；负豆 / 豆不足一手底注不能开新局。
 */
@Service
public class BeanService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AccountRepository repo;

    public BeanService(AccountRepository repo) {
        this.repo = repo;
    }

    /** 斗地主入场校验：欢乐豆不足一手底注不能开局 */
    public void checkCanEnter(Account a) {
        if (a == null) throw new IllegalArgumentException("请先登录后再玩斗地主");
        if (a.getBeans() < AuthService.BASE_STAKE) {
            throw new IllegalArgumentException("欢乐豆不足 " + AuthService.BASE_STAKE
                    + "（当前 " + a.getBeans() + "），无法进入斗地主（可领取破产救济）");
        }
    }

    /** 破产救济：欢乐豆低于一手底注时，每天可领 1000 */
    @Transactional
    public Account relief(long userId) {
        Account a = repo.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("账号不存在"));
        if (a.getBeans() >= AuthService.BASE_STAKE) {
            throw new IllegalArgumentException("欢乐豆足够一手底注，无需救济");
        }
        String today = LocalDate.now().toString();
        if (today.equals(a.getLastReliefDate())) {
            throw new IllegalArgumentException("今天已经领过救济了，明天再来");
        }
        long after = a.getBeans() + AuthService.RELIEF_BEANS;
        repo.setBeans(userId, after);
        repo.setReliefDate(userId, today);
        repo.logBeans(userId, AuthService.RELIEF_BEANS, after, "破产救济", null,
                LocalDateTime.now().format(TS));
        a.setBeans(after);
        a.setLastReliefDate(today);
        return a;
    }

    /**
     * 斗地主结算：由引擎在游戏结束时调用（GameSettlement 静态钩子）。
     * 只结算有账号的真人玩家，电脑不参与；一局只结算一次。
     */
    @Transactional
    public void settleDouDizhu(Game g) {
        if (g == null || !g.isDouDizhu() || g.isBeansSettled()) return;
        g.setBeansSettled(true);

        Player dizhu = g.playerAt(g.getDizhuSeat());
        boolean landlordWin = dizhu != null && dizhu.isAlive();
        int base = Math.max(1, g.getBaseScore());
        int unit = AuthService.BASE_STAKE * base;
        String now = LocalDateTime.now().format(TS);

        for (Player p : g.getPlayers()) {
            if (p.getUserId() == null) continue;
            boolean isLandlord = p.getSeat() == g.getDizhuSeat();
            boolean win = isLandlord == landlordWin;
            int delta = isLandlord ? unit * 2 : unit;
            if (!win) delta = -delta;

            // 允许负豆：输超了直接记负数（欠豆），不再截断到 0；余额不足只影响能不能再入场
            long balance = repo.beans(p.getUserId());
            long after = balance + delta;
            repo.setBeans(p.getUserId(), after);
            repo.addResult(p.getUserId(), win);
            repo.logBeans(p.getUserId(), delta, after,
                    (win ? "斗地主胜利" : "斗地主失败") + "（" + base + " 分场）", g.getRoomId(), now);
            repo.logMatch(g.getRoomId(), p.getUserId(), p.getSeat(),
                    isLandlord ? "地主" : "农民", win ? "WIN" : "LOSE", base, delta, now);
            g.log("【欢乐豆】" + p.getName() + "（" + (isLandlord ? "地主" : "农民") + "）"
                    + (win ? "赢得 " : "输掉 ") + Math.abs(delta) + " 豆，余额 " + after);
        }
    }

    public List<Map<String, Object>> matches(long userId, int limit) {
        return repo.recentMatches(userId, Math.max(1, Math.min(50, limit)));
    }

    public List<Map<String, Object>> beanLogs(long userId, int limit) {
        return repo.recentBeanLogs(userId, Math.max(1, Math.min(100, limit)));
    }
}