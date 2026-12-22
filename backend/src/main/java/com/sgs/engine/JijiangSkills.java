package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.sgs.engine.EngineUtils.*;

/** 主公技【激将】：令其他蜀势力角色打出一张【杀】，视为由主公使用 / 打出。 */
final class JijiangSkills {

    private JijiangSkills() {}

    static void start(Game g, int seat, List<Integer> targets) {
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.JIJIANG)) throw new IllegalArgumentException("你没有【激将】");
        if (p.getRole() != Role.LORD) throw new IllegalArgumentException("【激将】是主公技，只有主公可以发动");

        boolean response = false;
        Pending resume = null;
        Pending cur = g.getPending();
        if (cur != null) {
            if (cur.getSeat() != seat) throw new IllegalArgumentException("还没轮到你响应");
            if (cur.getType() != Pending.Type.SHA_RESP
                    && cur.getType() != Pending.Type.JUEDOU
                    && cur.getType() != Pending.Type.JIEDA) {
                throw new IllegalArgumentException("当前不是需要出【杀】的响应");
            }
            response = true;
            resume = cur;
        } else {
            if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
            if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
            if (targets == null || targets.isEmpty()) throw new IllegalArgumentException("请选择【杀】的目标");
        }

        List<Integer> allies = new ArrayList<>();
        for (Player x : g.getPlayers()) {
            if (x == null || x == p || !x.isAlive()) continue;
            if (!"蜀".equals(GeneralInfo.kingdomOf(x))) continue;
            if (x.getHand().stream().anyMatch(c -> c.getShowType().isSha())) {
                allies.add(x.getSeat());
            }
        }
        if (allies.isEmpty()) throw new IllegalArgumentException("没有蜀势力角色手中有【杀】");

        JijiangCtx ctx = new JijiangCtx();
        ctx.setLordSeat(seat);
        ctx.setPlay(!response);
        ctx.setTargets(targets == null ? new ArrayList<>() : new ArrayList<>(targets));
        ctx.setResume(resume);
        ctx.setQueue(allies);
        askNext(g, ctx);
        g.touch();
    }

    private static void askNext(Game g, JijiangCtx ctx) {
        Player lord = g.playerAt(ctx.getLordSeat());
        while (!ctx.getQueue().isEmpty()) {
            int s = ctx.getQueue().remove(0);
            Player ally = g.playerAt(s);
            if (ally == null || !ally.isAlive()) continue;
            List<Integer> shaIds = ally.getHand().stream()
                    .filter(c -> c.getShowType().isSha())
                    .map(Card::getId).collect(Collectors.toList());
            if (shaIds.isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.JIJIANG);
            pd.setSeat(ally.getSeat());
            pd.setSourceSeat(ctx.getLordSeat());
            pd.setNeed(1);
            pd.setOptions(shaIds);
            pd.setPrompt("【激将】：" + (lord == null ? "主公" : lord.getName())
                    + " 需要一张【杀】，你是否打出一张【杀】？");
            g.setJijiang(ctx);
            g.setPending(pd);
            return;
        }
        // 没人出杀
        g.setJijiang(null);
        if (ctx.isPlay()) {
            g.setPending(null);
            g.log("【激将】没有蜀势力角色打出【杀】");
        } else {
            Pending resume = ctx.getResume();
            if (resume != null && g.getPlayers().stream()
                    .anyMatch(x -> x != null && x.isAlive() && x.getSeat() == resume.getSeat())) {
                g.setPending(resume);
                g.log("【激将】没有蜀势力角色打出【杀】，主公有自己的【杀】可以继续响应");
            } else {
                g.setPending(null);
            }
        }
    }

    static void respond(Game g, int seat, Integer cardId) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIJIANG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【激将】的响应");
        }
        JijiangCtx ctx = g.getJijiang();
        Player ally = g.playerAt(seat);
        Player lord = ctx == null ? null : g.playerAt(ctx.getLordSeat());
        if (ctx == null || ally == null || lord == null) {
            g.setPending(null);
            g.setJijiang(null);
            g.touch();
            return;
        }
        g.setPending(null);
        if (cardId == null) {
            g.log("【激将】" + ally.getName() + " 选择不出【杀】");
            askNext(g, ctx);
            g.touch();
            return;
        }
        Card sha = ally.getHand().stream()
                .filter(c -> c.getId() == cardId && c.getShowType().isSha())
                .findFirst().orElseThrow(() -> new IllegalArgumentException("请选择一张【杀】"));
        ally.getHand().remove(sha);
        lord.getHand().add(sha);
        g.setJijiang(null);
        g.log("【激将】" + ally.getName() + " 打出【杀】" + sha.getLabel()
                + "，视为由【" + lord.getName() + "】使用 / 打出");
        if (ctx.isPlay()) {
            try {
                PlayEngine.useSha(g, lord, List.of(sha), ctx.getTargets(), "激将");
            } catch (RuntimeException e) {
                // 目标 / 距离不合法时把牌退回，避免凭空消失
                lord.getHand().remove(sha);
                ally.getHand().add(sha);
                throw e;
            }
        } else {
            Pending resume = ctx.getResume();
            if (resume != null) {
                if (resume.getOptions() == null) resume.setOptions(new ArrayList<>());
                resume.getOptions().add(sha.getId());
                g.setPending(resume);
                GameEngine.respond(g, lord.getSeat(), sha.getId());
            }
        }
        g.touch();
    }
}
