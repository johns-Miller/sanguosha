package com.sgs.engine;

import com.sgs.model.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 左慈：化身 / 新生。
 *
 * <p>化身牌用武将名表示；亮出的化身牌会临时给左慈添加该武将的一个技能，
 * 同时改变左慈的性别与势力。技能本身仍由各引擎按 hasSkill 正常结算。</p>
 */
final class HuaShenSkills {

    private HuaShenSkills() {}

    /** 开局初始化：随机获得两张游戏外武将牌，亮出其中一张 */
    static void init(Game g) {
        if (g == null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || !p.hasSkill(Skill.HUASHEN)) continue;
            if (!p.getHuashenCards().isEmpty()) continue;
            List<String> pool = externalPool(g, p);
            Collections.shuffle(pool, ThreadLocalRandom.current());
            int count = Math.min(2, pool.size());
            for (int i = 0; i < count; i++) p.getHuashenCards().add(pool.get(i));
            if (p.getHuashenCards().isEmpty()) {
                g.log("【化身】" + p.getName() + " 没有可用的游戏外武将牌");
                continue;
            }
            String first = p.getHuashenCards().get(
                    ThreadLocalRandom.current().nextInt(p.getHuashenCards().size()));
            g.log("【化身】" + p.getName() + " 获得 " + p.getHuashenCards().size()
                    + " 张化身牌：" + String.join("、", p.getHuashenCards()));
            reveal(g, p, first);
        }
    }

    /** 游戏外武将牌：排除本局已经登场的武将、左慈自己已有的化身牌和左慈本身 */
    static List<String> externalPool(Game g, Player p) {
        List<String> used = g.getPlayers().stream()
                .filter(x -> x != null && x.getGeneral() != null)
                .map(Player::getGeneral)
                .collect(Collectors.toList());
        used.add("左慈");
        used.addAll(p.getHuashenCards());
        List<String> pool = new ArrayList<>();
        for (String name : GameEngine.ALL_GENERALS) {
            if (!used.contains(name)) pool.add(name);
        }
        // 极端情况下游戏外已经没有武将：允许重复使用现有化身牌之外的武将
        if (pool.isEmpty()) {
            for (String name : GameEngine.ALL_GENERALS) {
                if (!"左慈".equals(name) && !p.getHuashenCards().contains(name)) pool.add(name);
            }
        }
        return pool;
    }

    /** 当前候选化身武将可选的技能（用于前端选择） */
    static java.util.Map<String, List<String>> candidateSkills(Player p) {
        java.util.Map<String, List<String>> map = new java.util.LinkedHashMap<>();
        if (p == null) return map;
        for (String general : p.getHuashenCards()) {
            map.put(general, Skill.allOfGeneral(general).stream()
                    .map(Skill::getCn).distinct().toList());
        }
        return map;
    }

    /** 亮出一张化身牌，替换旧化身技能，并同步性别 */
    static void reveal(Game g, Player p, String general) {
        reveal(g, p, general, null);
    }

    /** skill=null 时随机（兼容旧客户端），否则由玩家自主选择该武将的一个技能 */
    static void reveal(Game g, Player p, String general, String skillName) {
        if (p == null || general == null) return;
        List<Skill> candidates = new ArrayList<>(Skill.allOfGeneral(general));
        Skill gained = null;
        if (skillName != null && !skillName.isBlank()) {
            gained = candidates.stream().filter(x -> skillName.equals(x.getCn())).findFirst().orElse(null);
            if (gained == null) {
                throw new IllegalArgumentException("该化身武将没有技能【" + skillName + "】");
            }
        } else if (!candidates.isEmpty()) {
            gained = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        }
        Skill old = p.getHuashenSkill();
        if (old != null) {
            p.getSkills().remove(old);
            if (p.getSkill() == old) p.setSkill(null);
        }
        p.setHuashenRevealed(general);
        p.setHuashenSkill(gained);
        if (gained != null) {
            if (!p.getSkills().contains(gained)) p.getSkills().add(gained);
            if (gained.isManual()) p.setSkill(gained);
            if (gained == Skill.JUZHAN) p.setJuzhanYang(true);
        }
        // 左慈的性别视为与亮出的化身牌相同
        p.setGender(GameSetup.genderOf(general));
        g.log("【化身】" + p.getName() + " 亮出【" + general + "】"
                + (gained == null ? "" : "，获得技能【" + gained.getCn() + "】")
                + "；性别视为 " + ("F".equals(p.getGender()) ? "女" : "男")
                + "，势力视为 " + GeneralInfo.kingdomOf(p));
    }

    /** 回合开始时询问是否更改化身 */
    static boolean maybeStartChange(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.HUASHEN)
                || p.isHuashenStartAsked() || g.getPending() != null) {
            return false;
        }
        p.setHuashenStartAsked(true);
        if (p.getHuashenCards().size() < 2) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.HUASHEN);
        pd.setSeat(p.getSeat());
        pd.setGeneralOptions(new ArrayList<>(p.getHuashenCards()));
        pd.setCurrentGeneral(p.getHuashenRevealed());
        pd.setGeneralSkillOptions(candidateSkills(p));
        pd.setPrompt("【化身】回合开始：你可以更改亮出的化身牌（当前："
                + (p.getHuashenRevealed() == null ? "无" : p.getHuashenRevealed()) + "）");
        g.setPending(pd);
        g.touch();
        return true;
    }

    /** 回合结束时询问是否更改化身 */
    static boolean maybeEndChange(Game g, Player p) {
        if (g == null || p == null || !p.isAlive() || !p.hasSkill(Skill.HUASHEN)
                || p.isHuashenEndAsked() || g.getPending() != null) {
            return false;
        }
        p.setHuashenEndAsked(true);
        if (p.getHuashenCards().size() < 2) return false;
        Pending pd = new Pending();
        pd.setType(Pending.Type.HUASHEN);
        pd.setSeat(p.getSeat());
        pd.setGeneralOptions(new ArrayList<>(p.getHuashenCards()));
        pd.setCurrentGeneral(p.getHuashenRevealed());
        pd.setGeneralSkillOptions(candidateSkills(p));
        pd.setPrompt("【化身】回合结束：你可以更改亮出的化身牌（当前："
                + (p.getHuashenRevealed() == null ? "无" : p.getHuashenRevealed()) + "）");
        g.setPending(pd);
        g.touch();
        return true;
    }

    /** 兼容旧调用：不指定技能，保持原来的随机技能行为 */
    static void change(Game g, int seat, String general) {
        change(g, seat, general, null);
    }

    /** 选择化身牌；general=null 表示保持不变；skillName 为选择的技能（为空时随机） */
    static void change(Game g, int seat, String general, String skillName) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.HUASHEN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【化身】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (general != null && !p.getHuashenCards().contains(general)) {
            throw new IllegalArgumentException("这张化身牌不在你的化身牌堆里");
        }
        boolean end = pd.getPrompt() != null && pd.getPrompt().contains("回合结束");
        g.setPending(null);
        if (general != null && (!general.equals(p.getHuashenRevealed()) || skillName != null)) {
            reveal(g, p, general, skillName);
        } else {
            g.log("【化身】" + p.getName() + " 保持亮出【" + p.getHuashenRevealed() + "】");
        }
        g.touch();
        if (end) {
            GameEngine.finishEndPhase(g);
        } else {
            GameEngine.resumeAfterHuashenStart(g);
        }
    }

    /** 受伤后排队新生：每 1 点伤害一次 */
    static void queueXinsheng(Game g, Player p, int amount) {
        if (p == null || amount <= 0 || !p.hasSkill(Skill.XINSHENG)) return;
        p.setXinshengPending(p.getXinshengPending() + amount);
    }

    /** 在安全点逐个询问新生 */
    static void xinshengSettle(Game g) {
        if (g == null || !g.isPlaying() || g.getPending() != null) return;
        for (Player p : g.getPlayers()) {
            if (p == null || !p.isAlive() || p.getXinshengPending() <= 0) continue;
            p.setXinshengPending(p.getXinshengPending() - 1);
            List<String> pool = externalPool(g, p);
            if (pool.isEmpty()) {
                g.log("【新生】" + p.getName() + " 没有可加入的游戏外武将牌");
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.XINSHENG);
            pd.setSeat(p.getSeat());
            pd.setPrompt("【新生】你受到 1 点伤害，是否随机将一张游戏外武将牌置入化身牌堆？");
            g.setPending(pd);
            g.touch();
            return;
        }
    }

    /** 新生：active=false 放弃 */
    static void xinsheng(Game g, int seat, boolean active) {
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.XINSHENG || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【新生】询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (active) {
            List<String> pool = externalPool(g, p);
            if (pool.isEmpty()) {
                g.log("【新生】" + p.getName() + " 没有可加入的游戏外武将牌");
            } else {
                String name = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
                p.getHuashenCards().add(name);
                g.log("【新生】" + p.getName() + " 将【" + name
                        + "】置入化身牌堆（共 " + p.getHuashenCards().size() + " 张）");
            }
        } else {
            g.log("【新生】" + p.getName() + " 放弃置入化身牌");
        }
        g.touch();
    }
}
