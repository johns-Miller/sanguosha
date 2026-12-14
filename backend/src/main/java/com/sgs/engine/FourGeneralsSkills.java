package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;
import static com.sgs.engine.CombatEngine.*;

/**
 * 于吉【蛊惑】、荀彧【节命】【驱虎】、庞统【连环】【涅槃】、太史慈【天义】。
 *
 * 这些技能都带有“先询问 / 再结算”的两段式流程，集中放在这里，
 * 避免继续把 GameEngine / PlayEngine 撑大。
 */
final class FourGeneralsSkills {

    private FourGeneralsSkills() {}

    // ==================== 于吉：蛊惑 ====================

    /**
     * 发动【蛊惑】：扣置一张手牌，声明牌名，并令一名其他角色选择是否质疑。
     * 被扣置的牌在质疑结果出来前仍留在手里，但通过 hiddenCardId 隐藏牌面。
     */
    static void guhuo(Game g, int seat, Integer cardId, String declaredType,
                      Integer questionSeat, List<Integer> targets) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");

        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.GUHUO)) throw new IllegalArgumentException("你的武将没有【蛊惑】");
        if (cardId == null) throw new IllegalArgumentException("请选择一张手牌");
        if (questionSeat == null) throw new IllegalArgumentException("请选择质疑角色");
        Player q = g.playerAt(questionSeat);
        if (q == null || !q.isAlive() || q.getSeat() == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        if (q.getSeat() == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        Card card = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (card == null) throw new IllegalArgumentException("手牌里没有这张牌");

        CardType type = parseGuhuoType(declaredType);
        List<Integer> targetList = targets == null ? new ArrayList<>() : new ArrayList<>(targets);
        validateGuhuoTargets(g, p, type, targetList);

        Pending pd = new Pending();
        pd.setType(Pending.Type.GUHUO_ASK);
        pd.setSeat(q.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setHiddenCardId(card.getId());
        pd.setDeclaredType(type.name());
        pd.setSeatOptions(targetList);
        pd.setPrompt("【蛊惑】" + p.getName() + " 扣置一张牌，声明为【" + type.getCn()
                + "】。是否质疑？");
        g.setPending(pd);
        g.log("【蛊惑】" + p.getName() + " 扣置一张手牌，声明为【" + type.getCn()
                + "】，等待【" + q.getName() + "】质疑");
        g.touch();
    }

    /** 质疑阶段结束：无人质疑 / 质疑错误 → 按声明结算；质疑正确 → 牌作废并结算惩罚 */
    static void guhuoAsk(Game g, int seat, boolean doubt) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.GUHUO_ASK || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【蛊惑】的质疑询问");
        }
        Player q = g.playerAt(seat);
        Player owner = g.playerAt(pd.getSourceSeat());
        if (q == null || !q.isAlive() || owner == null || !owner.isAlive()) {
            g.setPending(null);
            g.log("【蛊惑】询问双方状态异常，结算取消");
            g.touch();
            return;
        }
        Card card = owner.getHand().stream()
                .filter(c -> c.getId() == pd.getHiddenCardId()).findFirst().orElse(null);
        if (card == null) {
            g.setPending(null);
            g.log("【蛊惑】扣置的牌已不在手中，结算取消");
            g.touch();
            return;
        }
        CardType declared = parseGuhuoType(pd.getDeclaredType());
        boolean real = card.getType() == declared;
        g.setPending(null);

        if (doubt && !real) {
            // 质疑正确：牌作废，质疑者摸一张牌
            owner.getHand().removeIf(c -> c.getId() == card.getId());
            card.setAsType(null);
            toDiscard(g, card);
            drawCards(g, q, 1);
            g.log("【蛊惑】" + q.getName() + " 质疑成功！" + owner.getName()
                    + " 扣置的牌实际是【" + card.getType().getCn() + "】，蛊惑作废，"
                    + q.getName() + " 摸一张牌");
            g.touch();
            return;
        }

        if (doubt) {
            // 标于吉：质疑错误者失去 1 点体力，牌仍按声明结算
            q.setHp(q.getHp() - 1);
            g.log("【蛊惑】" + q.getName() + " 质疑错误，失去 1 点体力（"
                    + Math.max(0, q.getHp()) + "/" + q.getMaxHp() + "）");
            if (q.getHp() <= 0) CombatEngine.enterDying(g, q, null);
        } else {
            g.log("【蛊惑】无人质疑，" + owner.getName() + " 的牌按【"
                    + declared.getCn() + "】结算");
        }

        try {
            resolveGuhuoCard(g, owner, card, declared, pd.getSeatOptions());
        } catch (RuntimeException ex) {
            // 声明不合法（例如目标已不在攻击范围）：牌置入弃牌堆，不产生效果
            owner.getHand().removeIf(c -> c.getId() == card.getId());
            toDiscard(g, card);
            g.log("【蛊惑】" + owner.getName() + " 的蛊惑未能结算：" + ex.getMessage());
        }
        g.touch();
    }

    private static void resolveGuhuoCard(Game g, Player owner, Card card,
                                         CardType type, List<Integer> targets) {
        if (type.isSha()) {
            useSha(g, owner, new ArrayList<>(List.of(card)),
                    targets == null ? List.of() : targets, "蛊惑", type);
            return;
        }
        if (type == CardType.TAO) {
            if (targets == null || targets.size() != 1) {
                throw new IllegalArgumentException("【桃】需要指定 1 名角色");
            }
            Player t = g.playerAt(targets.get(0));
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
            if (t.getSeat() != owner.getSeat()) {
                throw new IllegalArgumentException("【蛊惑】声明【桃】时只能指定自己为目标");
            }
            if (t.getHp() >= t.getMaxHp()) throw new IllegalArgumentException("目标体力已满");
            owner.getHand().removeIf(c -> c.getId() == card.getId());
            card.setAsType(CardType.TAO);
            toDiscard(g, card);
            t.setHp(Math.min(t.getMaxHp(), t.getHp() + 1));
            g.log("【蛊惑】" + owner.getName() + " 的【桃】令【" + t.getName()
                    + "】回复 1 点体力（" + t.getHp() + "/" + t.getMaxHp() + "）");
            return;
        }
        castTrick(g, owner, card, type, targets == null ? List.of() : targets, "蛊惑", false);
    }

    private static CardType parseGuhuoType(String declaredType) {
        if (declaredType == null || declaredType.isBlank()) {
            throw new IllegalArgumentException("请选择声明的牌名");
        }
        CardType type;
        try {
            type = CardType.valueOf(declaredType);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("不支持的蛊惑牌名");
        }
        if (type.isDelayed() || type == CardType.WUXIE) {
            throw new IllegalArgumentException("【蛊惑】只能声明基本牌或普通锦囊牌");
        }
        if (type == CardType.SHAN || type == CardType.JIU) {
            throw new IllegalArgumentException("【蛊惑】不能主动声明【闪】或【酒】");
        }
        return type;
    }

    private static void validateGuhuoTargets(Game g, Player p, CardType type,
                                             List<Integer> targets) {
        int need = switch (type) {
            case SHA, HUOSHA, LEISHA, TAO, GUOHE, SHUNSHOU, JUEDOU,
                 LEIBU, BINGLIANG, HUOGONG, JIEDA -> 1;
            case TIEXUO -> 2;
            default -> 0;
        };
        if (type.isSha() || type == CardType.TAO) need = 1;
        if (need == 1 && targets.size() != 1) {
            throw new IllegalArgumentException("【" + type.getCn() + "】需要指定 1 个目标");
        }
        if (need == 2 && (targets.isEmpty() || targets.size() > 2)) {
            throw new IllegalArgumentException("【" + type.getCn() + "】需要指定 1 至 2 个目标");
        }
        if (type == CardType.TAO && (targets.size() != 1 || targets.get(0) != p.getSeat())) {
            throw new IllegalArgumentException("【蛊惑】声明【桃】时只能指定自己为目标");
        }
        if (need == 0 && !targets.isEmpty()) {
            throw new IllegalArgumentException("【" + type.getCn() + "】不需要指定目标");
        }
        for (int s : targets) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        }
    }

    // ==================== 荀彧：节命 ====================

    static void queueJieming(Game g, Player owner) {
        if (g == null || owner == null || !owner.isAlive() || !owner.hasSkill(Skill.JIEMING)) return;
        boolean any = g.getPlayers().stream().anyMatch(t -> t != null && t.isAlive()
                && t.getHandCount() < Math.min(5, t.getMaxHp()));
        if (any) g.getJiemingQueue().add(owner.getSeat());
    }

    static void jiemingSettle(Game g) {
        if (g == null || !g.isPlaying()) return;
        while (!g.getJiemingQueue().isEmpty()) {
            if (g.getPending() != null) return;
            int seat = g.getJiemingQueue().remove(0);
            Player owner = g.playerAt(seat);
            if (owner == null || !owner.isAlive() || !owner.hasSkill(Skill.JIEMING)) continue;
            List<Integer> options = g.getPlayers().stream()
                    .filter(t -> t != null && t.isAlive()
                            && t.getHandCount() < Math.min(5, t.getMaxHp()))
                    .map(Player::getSeat).collect(Collectors.toList());
            if (options.isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.JIEMING);
            pd.setSeat(owner.getSeat());
            pd.setTargetSeat(owner.getSeat());
            pd.setSeatOptions(options);
            pd.setPrompt("【节命】选择一名角色，将手牌摸至其体力上限（至多 5 张）");
            g.setPending(pd);
            g.log("【节命】询问【" + owner.getName() + "】选择摸牌角色");
            g.touch();
            return;
        }
    }

    static void jieming(Game g, int seat, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.JIEMING || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【节命】的选择");
        }
        if (targetSeat == null) {
            g.setPending(null);
            g.log("【节命】" + g.playerAt(seat).getName() + " 放弃选择摸牌角色");
            g.touch();
            SkillEngine.juejingSettle(g);
            return;
        }
        if (!pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("请选择一名手牌未满的角色");
        }
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");
        int limit = Math.min(5, target.getMaxHp());
        int need = Math.max(0, limit - target.getHandCount());
        g.setPending(null);
        if (need > 0) drawCards(g, target, need);
        g.log("【节命】" + g.playerAt(seat).getName() + " 令【" + target.getName()
                + "】摸 " + need + " 张牌（手牌 " + target.getHandCount()
                + "/" + limit + "）");
        g.touch();
        SkillEngine.juejingSettle(g);
    }

    // ==================== 荀彧：驱虎 ====================

    static void quhu(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.QUHU)) throw new IllegalArgumentException("你的武将没有【驱虎】");
        if (p.isQuhuUsed()) throw new IllegalArgumentException("【驱虎】本出牌阶段已经发动过了");
        if (cardId == null || targetSeat == null) throw new IllegalArgumentException("请选择拼点牌和目标");
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive() || t.getSeat() == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        if (t.getHp() <= p.getHp()) {
            throw new IllegalArgumentException("【驱虎】只能选择体力值大于你的角色");
        }
        if (t.getHand().isEmpty()) throw new IllegalArgumentException("目标没有手牌，无法拼点");
        Card mine = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (mine == null) throw new IllegalArgumentException("手牌里没有这张牌");
        p.getHand().remove(mine);

        Pending pd = new Pending();
        pd.setType(Pending.Type.QUHU_RESP);
        pd.setSeat(t.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(p.getSeat());
        pd.setRevealedCards(new ArrayList<>(List.of(mine)));
        pd.setOptions(t.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【驱虎】" + p.getName() + " 亮出【" + mine.getLabel()
                + "】（" + mine.getPointLabel() + " 点），请选一张手牌拼点");
        p.setQuhuUsed(true);
        g.setPending(pd);
        g.log("【驱虎】" + p.getName() + " 与【" + t.getName() + "】拼点，亮出 "
                + mine.getLabel() + "（" + mine.getPointLabel() + " 点）");
        g.touch();
    }

    static void quhuResp(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QUHU_RESP || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【驱虎】的拼点");
        }
        Player t = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        if (t == null || p == null || !t.isAlive() || !p.isAlive()) {
            g.setPending(null);
            g.touch();
            return;
        }
        Card theirs = t.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (theirs == null) throw new IllegalArgumentException("手牌里没有这张牌");
        Card mine = pd.getRevealedCards().isEmpty() ? null : pd.getRevealedCards().get(0);
        t.getHand().remove(theirs);
        g.setPending(null);
        if (mine != null) toDiscard(g, mine);
        toDiscard(g, theirs);
        if (mine == null) {
            g.log("【驱虎】拼点数据异常，双方拼点牌进入弃牌堆");
            g.touch();
            return;
        }
        int a = mine.getPoint();
        int b = theirs.getPoint();
        g.log("【驱虎】拼点：" + p.getName() + " " + mine.getLabel() + "（" + a
                + " 点） vs " + t.getName() + " " + theirs.getLabel() + "（" + b + " 点）");
        if (a > b) {
            List<Integer> options = g.getPlayers().stream()
                    .filter(x -> x != null && x.isAlive())
                    .filter(x -> EngineUtils.inAttackRange(g, t, x))
                    .map(Player::getSeat).collect(Collectors.toList());
            if (options.isEmpty()) {
                g.log("【驱虎】" + p.getName() + " 拼点获胜，但【" + t.getName()
                        + "】攻击范围内没有可选角色");
            } else {
                Pending np = new Pending();
                np.setType(Pending.Type.QUHU_DAMAGE);
                np.setSeat(p.getSeat());
                np.setSourceSeat(t.getSeat());
                np.setTargetSeat(t.getSeat());
                np.setSeatOptions(options);
                np.setPrompt("【驱虎】拼点获胜：选择【" + t.getName()
                        + "】攻击范围内的一名角色，令其受到 1 点伤害");
                g.setPending(np);
                g.log("【驱虎】" + p.getName() + " 拼点获胜，请选择伤害目标");
            }
        } else {
            g.log("【驱虎】" + p.getName() + " 拼点没赢，【" + t.getName()
                    + "】对其造成 1 点伤害");
            damage(g, p, 1, t);
            SkillEngine.juejingSettle(g);
        }
        g.touch();
    }

    static void quhuDamage(Game g, int seat, Integer targetSeat) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.QUHU_DAMAGE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【驱虎】的伤害选择");
        }
        if (targetSeat == null || !pd.getSeatOptions().contains(targetSeat)) {
            throw new IllegalArgumentException("请选择攻击范围内的一名角色");
        }
        Player source = g.playerAt(pd.getSourceSeat());
        Player target = g.playerAt(targetSeat);
        g.setPending(null);
        if (source == null || !source.isAlive() || target == null || !target.isAlive()) {
            g.log("【驱虎】伤害双方状态异常，结算取消");
            g.touch();
            return;
        }
        g.log("【驱虎】" + source.getName() + " 对【" + target.getName() + "】造成 1 点伤害");
        damage(g, target, 1, source);
        SkillEngine.juejingSettle(g);
        g.touch();
    }

    // ==================== 庞统：连环 ====================

    static void lianhuan(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【连环】需要选择 1 张梅花手牌");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.getSuit() != Suit.CLUB) {
            throw new IllegalArgumentException("【连环】只能将梅花手牌当【铁索连环】使用");
        }
        if (targets == null || targets.isEmpty()) {
            // 重铸：弃置此牌并摸一张
            p.getHand().removeIf(x -> x.getId() == c.getId());
            toDiscard(g, c);
            drawCards(g, p, 1);
            g.log("【连环】" + p.getName() + " 重铸梅花牌 " + c.getLabel() + "，摸 1 张牌");
            return;
        }
        castTrick(g, p, c, CardType.TIEXUO, targets, "连环", false);
    }

    // ==================== 庞统：涅槃 ====================

    static void nieyu(Game g, int seat, boolean use) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.NIEYU || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【涅槃】的询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) {
            g.setPending(null);
            g.touch();
            return;
        }
        int killerSeat = pd.getSourceSeat();
        g.setPending(null);
        if (!use) {
            g.log("【涅槃】" + p.getName() + " 放弃发动");
            enterDyingNormal(g, p, killerSeat < 0 ? null : g.playerAt(killerSeat));
            g.touch();
            return;
        }

        List<Card> discarded = new ArrayList<>();
        discarded.addAll(p.getHand());
        discarded.addAll(p.getAllEquips());
        discarded.addAll(p.getJudges());
        discarded.addAll(p.getLiang());
        // 手牌必须逐张进弃牌堆，不能只 clear 列表（否则这些牌会从牌局中消失）
        for (Card c : new ArrayList<>(p.getHand())) {
            toDiscard(g, c);
        }
        p.getHand().clear();
        // 逐张离开装备区并进入弃牌堆；装备区的牌不能只 clear 列表
        for (Card c : p.getAllEquips()) {
            clearEquip(p, c);
            toDiscard(g, c);
        }
        for (Card c : new ArrayList<>(p.getJudges())) {
            toDiscard(g, c);
        }
        p.getJudges().clear();
        for (Card c : new ArrayList<>(p.getLiang())) {
            toDiscard(g, c);
        }
        p.getLiang().clear();
        p.setFlipped(false);
        p.setChained(false);
        p.setHp(Math.min(3, p.getMaxHp()));
        p.setNieyuUsed(true);
        drawCards(g, p, 3);
        g.log("【涅槃】" + p.getName() + " 弃置区域里的 " + discarded.size()
                + " 张牌，复原武将牌，回复至 " + p.getHp() + " 点体力并摸 3 张牌");
        g.touch();
        SkillEngine.juejingSettle(g);
    }

    private static void clearEquip(Player p, Card c) {
        if (p.getWeapon() != null && p.getWeapon().getId() == c.getId()) p.setWeapon(null);
        else if (p.getArmor() != null && p.getArmor().getId() == c.getId()) p.setArmor(null);
        else if (p.getPlusHorse() != null && p.getPlusHorse().getId() == c.getId()) p.setPlusHorse(null);
        else if (p.getMinusHorse() != null && p.getMinusHorse().getId() == c.getId()) p.setMinusHorse(null);
        else if (p.getTreasure() != null && p.getTreasure().getId() == c.getId()) p.setTreasure(null);
    }

    // ==================== 太史慈：天义 ====================

    static void tianyi(Game g, int seat, Integer cardId, Integer targetSeat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (!p.hasSkill(Skill.TIANYI)) throw new IllegalArgumentException("你的武将没有【天义】");
        if (p.isTianyiUsed()) throw new IllegalArgumentException("【天义】本出牌阶段已经发动过了");
        if (cardId == null || targetSeat == null) throw new IllegalArgumentException("请选择拼点牌和目标");
        Player t = g.playerAt(targetSeat);
        if (t == null || !t.isAlive() || t.getSeat() == seat) {
            throw new IllegalArgumentException("请选择一名其他存活角色");
        }
        if (t.getHand().isEmpty()) throw new IllegalArgumentException("目标没有手牌，无法拼点");
        Card mine = p.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (mine == null) throw new IllegalArgumentException("手牌里没有这张牌");
        p.getHand().remove(mine);

        Pending pd = new Pending();
        pd.setType(Pending.Type.TIANYI_RESP);
        pd.setSeat(t.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(p.getSeat());
        pd.setRevealedCards(new ArrayList<>(List.of(mine)));
        pd.setOptions(t.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【天义】" + p.getName() + " 亮出【" + mine.getLabel()
                + "】（" + mine.getPointLabel() + " 点），请选一张手牌拼点");
        p.setTianyiUsed(true);
        g.setPending(pd);
        g.log("【天义】" + p.getName() + " 与【" + t.getName() + "】拼点，亮出 "
                + mine.getLabel() + "（" + mine.getPointLabel() + " 点）");
        g.touch();
    }

    static void tianyiResp(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.TIANYI_RESP || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【天义】的拼点");
        }
        Player t = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        if (t == null || p == null || !t.isAlive() || !p.isAlive()) {
            g.setPending(null);
            g.touch();
            return;
        }
        Card theirs = t.getHand().stream().filter(c -> c.getId() == cardId)
                .findFirst().orElse(null);
        if (theirs == null) throw new IllegalArgumentException("手牌里没有这张牌");
        Card mine = pd.getRevealedCards().isEmpty() ? null : pd.getRevealedCards().get(0);
        t.getHand().remove(theirs);
        g.setPending(null);
        if (mine != null) toDiscard(g, mine);
        toDiscard(g, theirs);
        if (mine == null) {
            g.log("【天义】拼点数据异常，双方拼点牌进入弃牌堆");
            g.touch();
            return;
        }
        int a = mine.getPoint();
        int b = theirs.getPoint();
        g.log("【天义】拼点：" + p.getName() + " " + mine.getLabel() + "（" + a
                + " 点） vs " + t.getName() + " " + theirs.getLabel() + "（" + b + " 点）");
        if (a > b) {
            p.setTianyiWin(true);
            p.setTianyiFailed(false);
            g.log("【天义】" + p.getName() + " 拼点获胜：本回合使用【杀】无距离限制，且可额外使用一张【杀】");
        } else {
            p.setTianyiWin(false);
            p.setTianyiFailed(true);
            g.log("【天义】" + p.getName() + " 拼点没赢：本回合不能使用【杀】");
        }
        g.touch();
    }
}
