package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.DrawPhaseEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.CombatEngine.*;
import static com.sgs.engine.ResponseEngine.*;
import static com.sgs.engine.NewGeneralSkills.*;

/**
 * 出牌阶段的牌的结算：基本牌、锦囊、装备、技能发动入口、
 * 木牛流马补粮、重铸与选牌。
 */
final class PlayEngine {

    private PlayEngine() {}


    static void playCard(Game g, int seat, Integer cardId, List<Integer> targets) {
        playCard(g, seat, cardId, null, targets);
    }

    /**
     * @param extraCardId 丈八蛇矛的第二张牌；其他情况传 null
     */
    static void playCard(Game g, int seat, Integer cardId, Integer extraCardId,
                                List<Integer> targets) {
        playCard(g, seat, cardId, extraCardId, targets, false);
    }

    /**
     * @param asFire 朱雀羽扇：把一张普通【杀】当火【杀】使用
     */
    static void playCard(Game g, int seat, Integer cardId, Integer extraCardId,
                                List<Integer> targets, boolean asFire) {
        playCardInternal(g, seat, cardId, extraCardId, targets, asFire);
        juejingSettle(g);
    }

    static void playCardInternal(Game g, int seat, Integer cardId, Integer extraCardId,
                                List<Integer> targets, boolean asFire) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");

        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (EngineUtils.isHandLocked(g, p)) {
            throw new IllegalArgumentException("【雄乱】：你本回合不能使用或打出手牌");
        }

        Card card = findPlayable(p, cardId);
        ZhangJiaoGodSkills.noteUsedType(g, card);

        // 武神：红桃手牌均视为【杀】，不能按原牌型主动使用（红桃【杀】/【火杀】本身除外）
        if (p.hasSkill(Skill.WUSHEN) && card.getSuit() == Suit.HEART
                && !card.getType().isSha()) {
            throw new IllegalArgumentException("【武神】红桃手牌视为【杀】，请用武神或直接出杀");
        }

        // 丈八蛇矛：两张手牌当一张杀
        if (extraCardId != null) {
            if (asFire) {
                throw new IllegalArgumentException("朱雀羽扇只能把一张普通【杀】当火【杀】，不能和丈八蛇矛同时使用");
            }
            Card extra = findPlayable(p, extraCardId);
            if (extra.getId() == card.getId()) throw new IllegalArgumentException("不能重复选择同一张牌");
            if (p.getWeapon() == null || p.getWeapon().getType() != CardType.ZHANGBA) {
                throw new IllegalArgumentException("只有装备丈八蛇矛才能将两张手牌当【杀】使用");
            }
            useSha(g, p, List.of(card, extra), targets);
            // 族荀采【点盏】：丈八蛇矛两张手牌当【杀】也要触发
            ZuXunCaiSkills.onCardUsed(g, p, card, targets);
            return;
        }

        switch (card.getType()) {
            case SHA -> {
                if (asFire) useFanSha(g, p, card, targets);
                else useSha(g, p, List.of(card), targets);
            }
            case HUOSHA, LEISHA -> {
                if (asFire) {
                    throw new IllegalArgumentException("只有普通【杀】可以通过【朱雀羽扇】当火【杀】使用");
                }
                useSha(g, p, List.of(card), targets);
            }
            case TAO -> useTao(g, p, card);
            case JIU -> useJiu(g, p, card);
            case SHAN -> throw new IllegalArgumentException("闪只能用于响应，不能主动打出");
            case WUXIE -> throw new IllegalArgumentException("无懈可击只能在锦囊结算时使用");
            case ZHUGENU, QINGGANG, CIXIONG, QINGLONG, ZHANGBA, GUANSHI, FANGTIAN, QILIN,
                 GUDINGDAO, ZHUQUE,
                 BAGUA, RENWANG, TENGJIA, BAIYINSHIZI, CHITU, DAYUAN, ZIXING, DELU, JUEYING, ZHUAHUANG,
                 MUNIU -> equip(g, p, card);
            case GUOHE, SHUNSHOU, WUZHONG, JUEDOU, NANMAN, WANJIAN, TAOYUAN, WUGU,
                 LEIBU, BINGLIANG, SHANDIAN, DASHANDIAN, HUOGONG, TIEXUO, JIEDA ->
                    castTrick(g, p, card, targets);
            default -> throw new IllegalArgumentException("暂不支持这张牌：" + card.getType().getCn());
        }
        // 族荀采【点盏】/【蹈节】：使用牌 / 非伤害锦囊后的触发
        ZuXunCaiSkills.onCardUsed(g, p, card, targets);
        ZuXunCaiSkills.onTrickUsed(g, p, card);
        g.touch();
    }

    static Card findInHand(Player p, Integer cardId) {
        return p.getHand().stream()
                .filter(c -> c.getId() == cardId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("手牌中没有这张牌"));
    }

    /**
     * 使用 / 打出一张牌时的取牌：手牌优先，其次是【木牛流马】下的「粮」（粮可如手牌般使用或打出）。
     */
    static Card findPlayable(Player p, Integer cardId) {
        Card c = p.findUsable(cardId);
        if (c == null) throw new IllegalArgumentException("手牌中没有这张牌");
        return c;
    }

    /** 从手牌或粮里取走正在使用/打出的那张牌 */
    static void takePlayCard(Player p, Card c) {
        p.takeCard(c.getId());
    }

    // ---------- 新武将的公共取牌 / 触发钩子 ----------

    /** 「使用」一张牌：取牌后记录【九伐】牌名、触发【彰才】，进弃牌堆时【天任】不计 */
    /** 裴秀【行图】：记录上一张使用牌的点数；若当前牌点数是其约数则摸一张 */
    static void xingtuTrigger(Game g, Player p, int point) {
        if (p == null || !p.hasSkill(Skill.XINGTU) || point <= 0) return;
        int x = p.getLastUsedPoint();
        if (x > 0 && x % point == 0) {
            drawCards(g, p, 1);
            g.log("【行图】" + p.getName() + " 使用的牌为 " + point + " 点，是上一张牌 "
                    + x + " 点的约数，摸 1 张牌");
        }
        p.setLastUsedPoint(point);
    }

    /** 裴秀【行图】：当前牌点数是否为上一张牌点数的倍数（非转化牌才可享受无次数限制） */
    static boolean xingtuFreeUse(Player p, Card c) {
        if (p == null || c == null || !p.hasSkill(Skill.XINGTU)) return false;
        int x = p.getLastUsedPoint();
        return x > 0 && c.getPoint() > 0 && c.getPoint() % x == 0;
    }

    static void takeUsedCard(Game g, Player p, Card c) {
        if (EngineUtils.isHandLocked(g, p)) {
            throw new IllegalArgumentException("【雄乱】：你本回合不能使用或打出手牌");
        }
        boolean fromHand = p.getHand().stream().anyMatch(x -> x.getId() == c.getId());
        p.takeCard(c.getId());
        c.setUsedByPlay(true);
        // 族钟琰【啸咏】展示：记录本回合已使用的牌名字数（仅「使用」计入，与啸咏触发路径一致）
        CardType usedShown = c.getShowType();
        if (usedShown != null) p.getUsedNameLengths().add(usedShown.getCn().length());
        ZhangJiaoGodSkills.noteUsedType(g, c);
        ZhangJiaoGodSkills.onCardUsed(g, p, c);
        ZuZhongYanSkills.onCardUsed(g, p, c);
        ZuXunShuSkills.onCardUsed(g, p, c);
        ZuWangLingSkills.onCardUsed(g, p, c, fromHand);
        noteCardName(g, p, c);
        zhangcaiTrigger(g, p, c);
    }

    /** 「打出」一张响应牌（闪 / 杀 / 无懈 / 桃等）：不计使用，但计入【九伐】并触发【彰才】 */
    static void playFromHand(Game g, Player p, Card c) {
        if (EngineUtils.isHandLocked(g, p)) {
            throw new IllegalArgumentException("【雄乱】：你本回合不能使用或打出手牌");
        }
        removeFromHand(p, c);
        c.setUsedByPlay(false);
        ZhangJiaoGodSkills.noteUsedType(g, c);
        ZhangJiaoGodSkills.onCardUsed(g, p, c);
        noteCardName(g, p, c);
        zhangcaiTrigger(g, p, c);
        toDiscard(g, c);
    }

    /** 「使用」一张响应牌（濒死使用的桃 / 酒）：计入牌名与【彰才】，但【天任】按使用处理 */
    static void useFromHand(Game g, Player p, Card c) {
        if (EngineUtils.isHandLocked(g, p)) {
            throw new IllegalArgumentException("【雄乱】：你本回合不能使用或打出手牌");
        }
        removeFromHand(p, c);
        c.setUsedByPlay(true);
        ZhangJiaoGodSkills.noteUsedType(g, c);
        ZhangJiaoGodSkills.onCardUsed(g, p, c);
        noteCardName(g, p, c);
        zhangcaiTrigger(g, p, c);
        xingtuTrigger(g, p, c.getPoint());
        toDiscard(g, c);
    }

    /** 神·姜维【九伐】：记录使用 / 打出的不同牌名，凑满 9 个后等待结算 */
    static void noteCardName(Game g, Player p, Card c) {
        if (c == null || c.isVirtual() || !p.hasSkill(Skill.JIUFA)) return;
        if (p.isJiufaPending()) return;
        String name = c.getShowType() == null ? "" : c.getShowType().getCn();
        if (name.isEmpty()) return;
        if (p.getJiufaNames().add(name)) {
            int size = p.getJiufaNames().size();
            if (size >= 9) {
                p.setJiufaPending(true);
                g.log("【九伐】" + p.getName() + " 已使用 / 打出 9 个不同牌名，可以发动【九伐】");
            } else if (size >= 7) {
                g.log("【九伐】" + p.getName() + " 已累计 " + size + " / 9 个不同牌名");
            }
        }
    }

    /** 武·陆逊【彰才】：使用 / 打出 8 点牌（【儒贤】生效时任意点数）摸 X 张，X≥1 */
    static void zhangcaiTrigger(Game g, Player p, Card c) {
        if (c == null || c.isVirtual() || !p.hasSkill(Skill.ZHANGCAI)) return;
        if (!p.isRuxianActive() && c.getPoint() != 8) return;
        int x = 0;
        for (Card h : p.getHand()) {
            if (h.getPoint() == 8) x++;
        }
        x = Math.max(1, x);
        drawCards(g, p, x);
        g.log("【彰才】" + p.getName() + " 使用 / 打出 " + c.getLabel() + "（"
                + c.getPoint() + " 点），摸 " + x + " 张牌");
    }

    // ---------- 杀 ----------

    /** 朱雀羽扇：把一张普通【杀】当火【杀】使用（攻击范围与次数限制照常） */
    static void useFanSha(Game g, Player p, Card card, List<Integer> targets) {
        if (p.getWeapon() == null || p.getWeapon().getType() != CardType.ZHUQUE) {
            throw new IllegalArgumentException("只有装备【朱雀羽扇】才能把普通【杀】当火【杀】使用");
        }
        useSha(g, p, List.of(card), targets, "朱雀羽扇", CardType.HUOSHA);
    }

    static void useSha(Game g, Player p, List<Card> materials, List<Integer> targets) {
        useSha(g, p, materials, targets, null);
    }

    /**
     * @param viaSkill 通过技能转化而来时的技能名（如「武圣」），普通出杀传 null
     */
    static void useSha(Game g, Player p, List<Card> materials, List<Integer> targets,
                               String viaSkill) {
        useSha(g, p, materials, targets, viaSkill, null);
    }

    /**
     * @param fixedType 强制结算成某种杀（龙魂：方块当火【杀】）；其它转化技传 null
     */
    static void useSha(Game g, Player p, List<Card> materials, List<Integer> targets,
                               String viaSkill, CardType fixedType) {
        CardType weapon = p.getWeapon() == null ? null : p.getWeapon().getType();
        boolean zhangba = materials.size() == 2;
        if (zhangba && weapon != CardType.ZHANGBA) {
            throw new IllegalArgumentException("只有装备丈八蛇矛才能两张牌当杀");
        }
        if (targets == null || targets.isEmpty()) throw new IllegalArgumentException("杀需要指定目标");

        List<Integer> seats = new ArrayList<>(new LinkedHashSet<>(targets));
        if (seats.size() != targets.size()) throw new IllegalArgumentException("目标重复");

        // 方天画戟：最后一张手牌可以指定至多 3 个目标
        boolean fangtian = weapon == CardType.FANGTIAN && p.getHand().size() == materials.size();
        int maxTargets = fangtian ? 3 : 1;
        if (seats.size() > maxTargets) {
            throw new IllegalArgumentException(fangtian
                    ? "方天画戟最多指定 3 个目标"
                    : "杀只能指定 1 个目标（方天画戟用最后一张手牌时可指定至多 3 个）");
        }

        // 太史慈【天义】：拼点没赢时本回合不能使用【杀】
        if (p.hasSkill(Skill.TIANYI) && p.isTianyiFailed()) {
            throw new IllegalArgumentException("【天义】拼点没赢，本回合不能使用【杀】");
        }

        // 咆哮 / 诸葛连弩 / 悲愤 / 立牧：出杀无次数限制
        // 刘焉【立牧】：判定区有牌时，对攻击范围内的其他角色使用牌没有次数和距离限制
        boolean beifen = p.hasSkill(Skill.BEIFEN) && p.isBeifenFree();
        boolean limuFree = p.hasSkill(Skill.LIMU) && !p.getJudges().isEmpty();
        // 裴秀【行图】：非转化牌点数为上一张牌点数的倍数时无次数限制
        int xingtuPrev = p.getLastUsedPoint();
        boolean xingtuFree = viaSkill == null && fixedType == null && materials.size() == 1
                && xingtuFreeUse(p, materials.get(0));
        // 张绣【雄乱】：对其使用牌无距离和次数限制；界·魏延【奇谋】：本回合可多用 X 张【杀】
        boolean xiongluanFree = seats.stream().anyMatch(s ->
                EngineUtils.isXiongluanTarget(g, p, g.playerAt(s)));
        // 贾诩【乱武】要求的是「使用一张【杀】」，不计入该角色的出杀次数
        boolean luanwuFree = "乱武".equals(viaSkill);
        // 族荀淑【神君】：X 张神君牌逐张当【杀】使用，不计入本回合出杀次数
        boolean shenjunFree = "神君".equals(viaSkill);
        // 族钟琰【观骨】：经【观骨】获得的牌打出【杀】时无次数限制，且不计入本回合出杀次数
        boolean guanguFree = materials.stream().anyMatch(Card::isGuanguObtained);
        int extraSha = EngineUtils.qimouX(g, p)
                + (p.hasSkill(Skill.TIANYI) && p.isTianyiWin() ? 1 : 0)
                + p.getShaExtraLimit();
        boolean infinite = weapon == CardType.ZHUGENU || p.hasSkill(Skill.PAOXIAO)
                || beifen || limuFree || xingtuFree || xiongluanFree || luanwuFree || shenjunFree
                || guanguFree;
        if (!infinite && p.getShaUsed() >= 1 + extraSha) {
            boolean nujinInHand = p.getHand().stream().anyMatch(c -> c.getType() == CardType.ZHUGENU);
            throw new IllegalArgumentException(nujinInHand
                    ? "本回合已出过【杀】：手里的【诸葛连弩】要先「使用」装备到武器栏，才能一回合出多张杀"
                    : "本回合已出过【杀】（把【诸葛连弩】装备上、或张飞【咆哮】，才能一回合出多张杀）");
        }
        if (!xiongluanFree && !luanwuFree && !shenjunFree && !guanguFree) p.setShaUsed(p.getShaUsed() + 1);

        // 武神：使用红桃【杀】无距离限制（包括红桃牌当【杀】、红桃【杀】/【火杀】本身）
        boolean wushenHeart = p.hasSkill(Skill.WUSHEN)
                && materials.size() == 1 && materials.get(0).getSuit() == Suit.HEART;
        // 太史慈【天义】拼点获胜：本回合使用【杀】无距离限制
        boolean tianyiFree = p.hasSkill(Skill.TIANYI) && p.isTianyiWin();

        // 烈弓：出杀时可以指定「距离小于等于此【杀】点数」的角色（不受武器攻击范围限制）
        boolean liegong = p.hasSkill(Skill.LIEGONG) && materials.size() == 1;
        int liegongPoint = liegong ? materials.get(0).getPoint() : 0;

        List<Player> tps = new ArrayList<>();
        for (int s : seats) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
            if (s == p.getSeat()) throw new IllegalArgumentException("不能杀自己");
            if (!YanYanSkills.canUseCardOn(g, p, t)) {
                throw new IllegalArgumentException("【拒战】你本回合不能再对【" + t.getName() + "】使用牌");
            }
            if (EngineUtils.cannotBeShaTarget(t)) {
                throw new IllegalArgumentException("【" + t.getName() + "】不悔：不能成为【杀】的目标");
            }
            boolean liegongReach = liegong && EngineUtils.distance(g, p, t) <= liegongPoint;
            if (!wushenHeart && !beifen && !liegongReach && !tianyiFree
                    && !EngineUtils.inAttackRange(g, p, t)) {
                throw new IllegalArgumentException("【" + t.getName() + "】不在攻击范围内：与其距离 "
                        + EngineUtils.distance(g, p, t) + "，当前武器【" + (p.getWeapon() == null ? "无武器" : p.getWeapon().getType().getCn())
                        + "】攻击范围 " + p.getWeaponRange()
                        + "（【诸葛连弩】只加出杀次数、攻击范围仍是 1，可以装【-1 马】或用长射程武器缩短距离）");
            }
            if (t.hasSkill(Skill.KONGCHENG) && t.getHand().isEmpty()) {
                throw new IllegalArgumentException("【" + t.getName() + "】空城：没有手牌不能被杀指定");
            }
            tps.add(t);
        }
        // 势邓艾【急袭】：记录本回合势邓艾使用牌指定过的其他角色
        ShiDengAiSkills.trackTargets(g, p, seats);

        // 实际结算的杀的牌型：转化杀（武圣/龙胆/丈八）一律是普通杀；龙魂指定为火杀
        CardType shaType = fixedType != null ? fixedType
                : (zhangba || viaSkill != null || materials.size() != 1)
                ? CardType.SHA : materials.get(0).getShowType();
        if (!shaType.isSha()) shaType = CardType.SHA;

        // 孙策【激昂】：使用红色【杀】指定目标后摸 1 张；成为红色【杀】目标后摸 1 张
        boolean redSha = materials.size() == 1 && materials.get(0).isRed();
        if (redSha) {
            SunCeSkills.jiangOnUse(g, p);
            for (Player t : tps) {
                if (t != p) SunCeSkills.jiangOnTarget(g, t, "红色【" + shaType.getCn() + "】");
            }
        }

        // 酒：本回合下一张杀伤害 +1，出杀即消耗（被闪掉也算用掉了）
        int shaBonus = 0;
        if (p.isJiuBuff()) {
            shaBonus = 1;
            p.setJiuBuff(false);
        }

        markArrows(g, p.getSeat(), seats, shaType.getCn());

        for (Card c : materials) {
            takeUsedCard(g, p, c);
            toDiscard(g, c);
        }
        if (xingtuFree) {
            g.log("【行图】" + p.getName() + " 使用的【" + shaType.getCn() + "】点数为上一张牌 "
                    + xingtuPrev + " 点的倍数，本张不计出杀次数");
        }
        xingtuTrigger(g, p, materials.size() == 1 ? materials.get(0).getPoint() : 0);

        String label = materials.stream().map(Card::getLabel).collect(Collectors.joining("+"));
        String names = tps.stream().map(Player::getName).collect(Collectors.joining("、"));
        String prefix = viaSkill == null ? "" : "【" + viaSkill + "】";
        g.log("【" + p.getName() + "】" + prefix + "对【" + names + "】使用 【" + shaType.getCn() + "】"
                + (zhangba ? "（丈八蛇矛 " + label + "）" : " " + label)
                + (shaBonus > 0 ? "，【酒】伤害 +1" : ""));

        // 刘焉【图射】：使用非装备牌指定目标后，若手上没有基本牌，摸 X 张（X＝目标数）
        tushe(g, p, seats.size(), shaType);

        // 雌雄双股剑：对异性目标，目标弃一张手牌，否则自己摸一张
        if (weapon == CardType.CIXIONG) {
            for (Player t : tps) {
                if (Objects.equals(p.getGender(), t.getGender())) continue;
                if (!t.getHand().isEmpty()) {
                    Card d = t.getHand().remove(RND.nextInt(t.getHand().size()));
                    toDiscard(g, d);
                    g.log("雌雄双股剑：" + t.getName() + " 弃置 1 张手牌："
                            + cardList(List.of(d)));
                } else {
                    drawCards(g, p, 1);
                    g.log("雌雄双股剑：" + t.getName() + " 没有手牌，" + p.getName() + " 摸 1 张牌");
                }
                break;
            }
        }

        List<Integer> rest = new ArrayList<>(seats);
        int first = rest.remove(0);
        // 严颜【拒战·阴】：使用【杀】指定目标后
        if (YanYanSkills.maybeYin(g, p, first, rest, materials.get(0), shaType, shaBonus)) {
            return;
        }
        askShaOrPojun(g, p, first, materials.get(0), rest, shaType, shaBonus);
    }

    /** 【杀】指定目标后：先询问界·徐盛【破军】，再进入出闪流程 */
    static void askShaOrPojun(Game g, Player source, int targetSeat, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus) {
        askShaOrPojun(g, source, targetSeat, shaCard, rest, shaType, shaBonus,
                true, true, true);
    }

    /**
     * @param allowJiandu 是否还要询问庞德【鞬出】（选定后继续走同一个方法，避免重复询问）
     */
    static void askShaOrPojun(Game g, Player source, int targetSeat, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus,
                              boolean allowJiandu) {
        // 带 allowJiandu 的重载只用于【鞬出】等「已经过目标指定阶段」的续跑，
        // 不再重复询问【享乐】；初始出杀走 8 参入口。
        askShaOrPojun(g, source, targetSeat, shaCard, rest, shaType, shaBonus,
                allowJiandu, false);
    }

    /**
     * @param allowXiangle 是否还要询问刘禅【享乐】（弃基本牌，否则此【杀】无效）
     */
    static void askShaOrPojun(Game g, Player source, int targetSeat, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus,
                              boolean allowJiandu, boolean allowXiangle) {
        // 9 参入口用于【享乐】等续跑，阳 / 阴已经在此前的目标指定阶段询问过
        askShaOrPojun(g, source, targetSeat, shaCard, rest, shaType, shaBonus,
                allowJiandu, allowXiangle, false);
    }

    /**
     * @param allowJuzhanYang 是否还要询问严颜【拒战·阳】；由【拒战】续跑时为 false
     */
    static void askShaOrPojun(Game g, Player source, int targetSeat, Card shaCard,
                              List<Integer> rest, CardType shaType, int shaBonus,
                              boolean allowJiandu, boolean allowXiangle,
                              boolean allowJuzhanYang) {
        Player target = g.playerAt(targetSeat);
        if (allowJuzhanYang && YanYanSkills.maybeYang(g, source, target, shaCard,
                rest, shaType, shaBonus)) {
            return;
        }
        if (allowXiangle && LiuShanSkills.tryXiangle(g, source, target, shaCard,
                rest, shaType, shaBonus)) {
            return;
        }
        // 庞德【鞬出】：使用【杀】指定目标后，可以弃置其一张牌
        if (allowJiandu && WarlordSkills.maybeJiandu(g, source, target, shaCard,
                rest, shaType, shaBonus)) {
            return;
        }
        if (NewGeneralSkills.maybePojun(g, source, target, shaCard, rest, shaType, shaBonus)) {
            return;
        }
        askShan(g, source, targetSeat, shaCard, rest, shaType, shaBonus);
    }

    /** 询问某个目标出闪 */
    static void askShan(Game g, Player source, int targetSeat, Card shaCard,
                                List<Integer> rest, CardType shaType, int shaBonus) {
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) {
            nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
            return;
        }

        // 庞德【鞬出】：弃置的是装备牌时，此【杀】不可被【闪】响应
        if (shaCard != null && g.getJianduShaId() == shaCard.getId()) {
            g.setJianduShaId(-1);
            g.log("【鞬出】此【" + shaType.getCn() + "】不可被【闪】响应，【"
                    + target.getName() + "】直接受到伤害");
            Pending fp = new Pending();
            fp.setSourceSeat(source == null ? -1 : source.getSeat());
            fp.setSourceCard(shaCard);
            fp.setTargetSeat(target.getSeat());
            fp.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
            fp.setShaType(shaType);
            fp.setShaBonus(shaBonus);
            g.setPending(null);
            shaHit(g, fp, target);
            return;
        }

        // 铁骑：杀指定目标后判定，红色则目标不能出闪
        if (source != null && source.hasSkill(Skill.TIEJI)) {
            JudgeResume jr = new JudgeResume();
            jr.setKind(JudgeResume.Kind.TIEJI);
            jr.setOwnerSeat(source.getSeat());
            jr.setSourceSeat(source.getSeat());
            jr.setTargetSeat(target.getSeat());
            jr.setShaCard(shaCard);
            jr.setRest(new ArrayList<>(rest == null ? List.of() : rest));
            jr.setShaType(shaType);
            jr.setShaBonus(shaBonus);
            g.setJudgeResume(jr);
            Card judge = performJudge(g, source, "铁骑");
            if (judge == null) return;
            g.setJudgeResume(null);
            afterTiejiJudge(g, jr, judge);
            return;
        }

        shaDefense(g, source, target, shaCard, rest, shaType, shaBonus);
    }

    /** 铁骑判定结束：红色直接命中，否则继续防具 / 出闪流程 */
    static void afterTiejiJudge(Game g, JudgeResume jr, Card judge) {
        Player source = g.playerAt(jr.getSourceSeat());
        Player target = g.playerAt(jr.getTargetSeat());
        List<Integer> rest = new ArrayList<>(jr.getRest() == null ? List.of() : jr.getRest());
        if (judge.isRed()) {
            g.log("【铁骑】判定为红色，【" + (target == null ? "?" : target.getName()) + "】不能出【闪】");
            if (target == null || !target.isAlive()) {
                nextShaTarget(g, source, jr.getShaCard(), rest, jr.getShaType(), jr.getShaBonus());
                return;
            }
            Pending fp = new Pending();
            fp.setSourceSeat(source == null ? -1 : source.getSeat());
            fp.setSourceCard(jr.getShaCard());
            fp.setTargetSeat(target.getSeat());
            fp.setQueue(rest);
            fp.setShaType(jr.getShaType());
            fp.setShaBonus(jr.getShaBonus());
            g.setPending(null);
            shaHit(g, fp, target);
            return;
        }
        shaDefense(g, source, target, jr.getShaCard(), rest, jr.getShaType(), jr.getShaBonus());
    }

    /** 防具判定与出闪询问 */
    /** 大乔【流离】：成为【杀】的目标时，可弃一张牌把【杀】转移给攻击范围内的其他角色 */
    static void shaDefense(Game g, Player source, Player target, Card shaCard,
                                   List<Integer> rest, CardType shaType, int shaBonus) {
        boolean canLiuli = target != null && target.isAlive() && target.hasSkill(Skill.LIULI)
                && (!target.getHand().isEmpty() || !target.getAllEquips().isEmpty());
        if (canLiuli) {
            List<Integer> seatOptions = new ArrayList<>();
            for (Player x : g.getPlayers()) {
                if (x == null || !x.isAlive() || x.getSeat() == target.getSeat()) continue;
                if (source != null && x.getSeat() == source.getSeat()) continue;
                if (!EngineUtils.inAttackRange(g, target, x)) continue;
                if (EngineUtils.cannotBeShaTarget(x)) continue;
                seatOptions.add(x.getSeat());
            }
            if (!seatOptions.isEmpty()) {
                Pending pd = new Pending();
                pd.setType(Pending.Type.LIULI);
                pd.setSeat(target.getSeat());
                pd.setSourceSeat(source == null ? -1 : source.getSeat());
                pd.setTargetSeat(target.getSeat());
                pd.setSourceCard(shaCard);
                pd.setQueue(rest == null ? new ArrayList<>() : new ArrayList<>(rest));
                pd.setShaType(shaType);
                pd.setShaBonus(shaBonus);
                pd.setSeatOptions(seatOptions);
                List<Integer> cards = new ArrayList<>();
                target.getHand().forEach(c -> cards.add(c.getId()));
                target.getAllEquips().forEach(c -> cards.add(c.getId()));
                pd.setOptions(cards);
                pd.setPrompt("【流离】：你成为【" + shaType.getCn() + "】的目标，可弃一张牌把这张【杀】"
                        + "转移给你攻击范围内的其他角色");
                g.setPending(pd);
                g.touch();
                return;
            }
        }
        shaDefenseBody(g, source, target, shaCard, rest, shaType, shaBonus);
    }

    static void shaDefenseBody(Game g, Player source, Player target, Card shaCard,
                                       List<Integer> rest, CardType shaType, int shaBonus) {
        if (target == null || !target.isAlive()) {
            nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
            return;
        }

        // 青釭剑：无视防具（仁王盾、藤甲、八卦阵都会被跳过）
        boolean ignoreArmor = source != null && source.getWeapon() != null
                && source.getWeapon().getType() == CardType.QINGGANG;
        CardType armorType = ignoreArmor ? null
                : (target.getArmor() != null ? target.getArmor().getType()
                : (target.hasSkill(Skill.BAZHEN) ? CardType.BAGUA : null));

        // 仁王盾：黑色的杀无效
        if (armorType == CardType.RENWANG && !shaCard.isRed()) {
            g.log("【仁王盾】黑色的【" + shaType.getCn() + "】对【" + target.getName() + "】无效");
            nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
            return;
        }

        // 藤甲：普通杀无效；火杀 / 雷杀照常命中（火焰伤害 +1 在命中时结算）
        if (armorType == CardType.TENGJIA && shaType == CardType.SHA) {
            g.log("【藤甲】普通的【杀】对【" + target.getName() + "】无效");
            nextShaTarget(g, source, shaCard, rest, shaType, shaBonus);
            return;
        }

        // 烈弓：指定目标后按其手牌数 / 体力值执行效果
        boolean liegong = source != null && source.isAlive() && source.hasSkill(Skill.LIEGONG);
        boolean liegongNoShan = false;
        if (liegong) {
            if (target.getHand().size() <= source.getHand().size()) {
                liegongNoShan = true;
                g.log("【烈弓】" + target.getName() + " 的手牌数不大于【" + source.getName()
                        + "】，此【" + shaType.getCn() + "】不可被【闪】响应");
            }
            if (target.getHp() >= source.getHp()) {
                shaBonus += 1;
                g.log("【烈弓】" + target.getName() + " 的体力值不小于【" + source.getName()
                        + "】，此【" + shaType.getCn() + "】伤害 +1");
            }
        }

        // 烈弓命中且不能出闪：跳过八卦阵，直接结算伤害
        if (liegongNoShan) {
            Pending fp = new Pending();
            fp.setSourceSeat(source == null ? -1 : source.getSeat());
            fp.setSourceCard(shaCard);
            fp.setTargetSeat(target.getSeat());
            fp.setQueue(new ArrayList<>(rest == null ? List.of() : rest));
            fp.setShaType(shaType);
            fp.setShaBonus(shaBonus);
            g.setPending(null);
            shaHit(g, fp, target);
            return;
        }

        if (armorType == CardType.BAGUA) {
            JudgeResume jr = new JudgeResume();
            jr.setKind(JudgeResume.Kind.BAGUA);
            jr.setOwnerSeat(target.getSeat());
            jr.setSourceSeat(source == null ? -1 : source.getSeat());
            jr.setTargetSeat(target.getSeat());
            jr.setShaCard(shaCard);
            jr.setRest(new ArrayList<>(rest == null ? List.of() : rest));
            jr.setShaType(shaType);
            jr.setShaBonus(shaBonus);
            g.setJudgeResume(jr);
            Card judge = performJudge(g, target, "八卦阵");
            if (judge == null) return;
            g.setJudgeResume(null);
            afterBaguaJudge(g, jr, judge);
            return;
        }

        askShanCard(g, source, target, shaCard, rest, shaType, shaBonus);
    }

    /** 八卦阵判定结束：红色视为打出闪（可触发雷击），黑色继续询问出闪 */
    static void afterBaguaJudge(Game g, JudgeResume jr, Card judge) {
        Player source = g.playerAt(jr.getSourceSeat());
        Player target = g.playerAt(jr.getTargetSeat());
        List<Integer> rest = new ArrayList<>(jr.getRest() == null ? List.of() : jr.getRest());
        if (judge.isRed()) {
            g.log("八卦阵生效，" + (target == null ? "?" : target.getName()) + " 视为打出一张闪");
            if (target != null && SkillEngine.maybeLeiji(g, target,
                    SkillEngine.leijiShaState(target, source, jr.getShaCard(), rest, jr.getShaType(),
                            jr.getShaBonus(), LeijiState.Kind.BAGUA))) {
                return;
            }
            // 无双 / 肉林：八卦阵只算 1 张【闪】，还要再补 1 张
            boolean extraShan = target != null && target.isAlive() && source != null
                    && (source.hasSkill(Skill.WUSHUANG)
                        || (source.hasSkill(Skill.ROULIN) && "F".equals(target.getGender()))
                        || (target.hasSkill(Skill.ROULIN) && "F".equals(source.getGender())));
            if (extraShan) {
                g.log("【" + (source.hasSkill(Skill.WUSHUANG) ? "无双" : "肉林") + "】"
                        + target.getName() + " 还需再打出 1 张【闪】");
                askShanCard(g, source, target, jr.getShaCard(), rest, jr.getShaType(),
                        jr.getShaBonus(), 1);
                return;
            }
            nextShaTarget(g, source, jr.getShaCard(), rest, jr.getShaType(), jr.getShaBonus());
            return;
        }
        askShanCard(g, source, target, jr.getShaCard(), rest, jr.getShaType(), jr.getShaBonus());
    }

    /** 构造一张【闪】的询问 */
    static void askShanCard(Game g, Player source, Player target, Card shaCard,
                                    List<Integer> rest, CardType shaType, int shaBonus) {
        askShanCard(g, source, target, shaCard, rest, shaType, shaBonus, -1);
    }

    /**
     * @param needShan 还需要几张【闪】（无双：2 张；八卦阵已经抵掉 1 张时只补 1 张）；
     *                 -1 表示按【无双】自动判断
     */
    static void askShanCard(Game g, Player source, Player target, Card shaCard,
                                    List<Integer> rest, CardType shaType, int shaBonus,
                                    int needShan) {
        List<Integer> shanIds = respOptions(g, target, CardType.SHAN);

        boolean wushuang = source != null && source.hasSkill(Skill.WUSHUANG);
        // 董卓【肉林】：董卓对女性出杀，或女性对董卓出杀，目标需连续出 2 张闪
        boolean roulin = source != null
                && ((source.hasSkill(Skill.ROULIN) && "F".equals(target.getGender()))
                    || (target.hasSkill(Skill.ROULIN) && "F".equals(source.getGender())));
        int each = (wushuang || roulin) ? 2 : 1;
        int left = needShan > 0 ? Math.min(needShan, each) : each;

        Pending pd = new Pending();
        pd.setType(Pending.Type.SHAN);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(source == null ? -1 : source.getSeat());
        pd.setSourceCard(shaCard);
        pd.setOptions(shanIds);
        pd.setQueue(new ArrayList<>(rest == null ? List.of() : rest));
        pd.setShaType(shaType);
        pd.setShaBonus(shaBonus);
        pd.setRespEach(each);
        pd.setRespLeft(left);
        pd.setPrompt("【" + (source == null ? "?" : source.getName()) + "】对你使用【" + shaType.getCn() + "】"
                + (shaBonus > 0 ? "（伤害 +" + shaBonus + "）" : "")
                + (each > 1 ? "（【" + (wushuang ? "无双" : "肉林") + "】：需连续打出 "
                        + left + " 张【闪】）" : "")
                + "，请出【闪】或放弃");
        g.setPending(pd);
        g.touch();
    }

    static void nextShaTarget(Game g, Player source, Card shaCard, List<Integer> rest,
                                      CardType shaType, int shaBonus) {
        List<Integer> queue = rest == null ? new ArrayList<>() : new ArrayList<>(rest);
        while (!queue.isEmpty()) {
            int next = queue.remove(0);
            Player np = g.playerAt(next);
            if (np == null || !np.isAlive()) continue;
            if (source == null || !source.isAlive()) continue;
            askShaOrPojun(g, source, next, shaCard, queue, shaType, shaBonus);
            return;
        }
        // 神·姜维【平襄】：上一张火【杀】结算完，继续下一张
        if (source != null && source.isPingxiangUsed() && !g.getPingxiangQueue().isEmpty()) {
            int next = g.getPingxiangQueue().remove(0);
            startPingxiangSha(g, source, g.playerAt(next));
            return;
        }
        g.setPending(null);
        g.touch();
    }

    static void useTao(Game g, Player p, Card card) {
        if (p.isDuanmaiActive()) {
            throw new IllegalArgumentException("【断脉】你本回合不能成为【桃】的目标");
        }
        if (p.hasSkill(Skill.WUSHEN) && card.getSuit() == Suit.HEART) {
            throw new IllegalArgumentException("【武神】红桃手牌视为【杀】，不能当【桃】使用");
        }
        if (!p.isWounded()) throw new IllegalArgumentException("体力已满，不能使用桃");
        takeUsedCard(g, p, card);
        xingtuTrigger(g, p, card.getPoint());
        p.setHp(p.getHp() + 1);
        g.log("【" + p.getName() + "】使用 【桃】，回复 1 点体力");
        toDiscard(g, card);
    }

    /** 酒：出牌阶段对自己使用，本回合下一张【杀】伤害 +1（每回合限一次） */
    static void useJiu(Game g, Player p, Card card) {
        if (p.hasSkill(Skill.WUSHEN) && card.getSuit() == Suit.HEART) {
            throw new IllegalArgumentException("【武神】红桃手牌视为【杀】，不能当【酒】使用");
        }
        boolean xingtuFree = xingtuFreeUse(p, card);
        if (p.isJiuUsed() && !xingtuFree) {
            throw new IllegalArgumentException("本回合已经使用过【酒】");
        }
        if (p.isJiuBuff() && !xingtuFree) {
            throw new IllegalArgumentException("【酒】的效果还没用掉，不能重复使用");
        }
        takeUsedCard(g, p, card);
        if (xingtuFree && p.isJiuUsed()) {
            g.log("【行图】" + p.getName() + " 使用的【酒】点数为上一张牌 "
                    + p.getLastUsedPoint() + " 点的倍数，本张不计入用酒次数");
        }
        xingtuTrigger(g, p, card.getPoint());
        toDiscard(g, card);
        p.setJiuUsed(true);
        p.setJiuBuff(true);
        g.log("【" + p.getName() + "】使用 【酒】" + card.getLabel()
                + "，本回合下一张【杀】伤害 +1");
    }

    static void equip(Game g, Player p, Card card) {
        if (p.isEquipDisabled()) {
            throw new IllegalArgumentException("【雄乱】：你的装备区已废除，不能再使用装备牌");
        }
        takeUsedCard(g, p, card);
        xingtuTrigger(g, p, card.getPoint());
        Card old = null;
        switch (card.getType().getCategory()) {
            case WEAPON -> { old = p.getWeapon(); p.setWeapon(card); }
            case ARMOR -> { old = p.getArmor(); p.setArmor(card); }
            case PLUS_HORSE -> { old = p.getPlusHorse(); p.setPlusHorse(card); }
            case MINUS_HORSE -> { old = p.getMinusHorse(); p.setMinusHorse(card); }
            case TREASURE -> {
                // 宝物栏只能放一件宝物：替换时旧宝物下的粮一并进入弃牌堆
                Card prev = p.getTreasure();
                if (prev != null && !p.getLiang().isEmpty()) {
                    g.log("【" + p.getName() + "】换上新的宝物，"
                            + prev.getType().getCn() + "下的 " + p.getLiang().size() + " 张粮进入弃牌堆："
                            + cardList(new ArrayList<>(p.getLiang())));
                    new ArrayList<>(p.getLiang()).forEach(c -> { p.getLiang().remove(c); toDiscard(g, c); });
                }
                old = prev;
                p.setTreasure(card);
            }
            default -> { }
        }
        if (old != null) {
            toDiscard(g, old);
            g.log("【" + p.getName() + "】装备 " + card.getType().getCn()
                    + "，替换下 " + old.getType().getCn() + "（" + old.getLabel() + "）");
            onLoseEquip(g, p, old);
        } else {
            g.log("【" + p.getName() + "】装备 " + card.getType().getCn());
        }
    }

    // ---------- 木牛流马：补粮 ----------

    /** 一名角色宝物栏下最多扣置的粮数（防止无限囤积） */
    /**
     * 出牌阶段限一次：将一张手牌扣在【木牛流马】下当作「粮」。
     * toSeat 有效时，把整张【木牛流马】及其下所有粮一起转移给该宝物栏为空的玩家。
     * 粮不是手牌：不计入手牌数、不参与弃牌阶段，但可以像手牌一样使用或打出。
     */
    static void liang(Game g, int seat, int cardId, Integer toSeat) {
        liangInternal(g, seat, cardId, toSeat);
        juejingSettle(g);
    }

    static void liangInternal(Game g, int seat, int cardId, Integer toSeat) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) {
            throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        }
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");

        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (p.getTreasure() == null || p.getTreasure().getType() != CardType.MUNIU) {
            throw new IllegalArgumentException("需要先装备【木牛流马】才能补粮");
        }
        if (p.isLiangUsed()) throw new IllegalArgumentException("本回合已经补过粮了（出牌阶段限一次）");
        if (p.getLiang().size() >= LIANG_MAX) {
            throw new IllegalArgumentException("【木牛流马】下的粮已满 " + LIANG_MAX + " 张");
        }
        Card c = p.getHand().stream().filter(x -> x.getId() == cardId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("只能把手牌扣为粮"));
        c.setAsType(null);

        if (toSeat != null && toSeat >= 0) {
            Player t = g.playerAt(toSeat);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("寄粮的对象不存在");
            if (t.getSeat() == p.getSeat()) {
                throw new IllegalArgumentException("留给自己时不需要指定对象");
            }
            if (t.getTreasure() != null) {
                throw new IllegalArgumentException("【" + t.getName() + "】宝物栏已有牌，不能再寄粮");
            }
            if (!t.getLiang().isEmpty()) {
                throw new IllegalArgumentException("【" + t.getName() + "】的宝物栏状态异常，先清掉残留粮牌");
            }

            Card muniu = p.getTreasure();
            // 新粮先进入原主人的粮堆，保证转移日志里的顺序就是目标玩家接下来看到的顺序。
            p.getHand().removeIf(x -> x.getId() == cardId);
            p.getLiang().add(c);
            t.setTreasure(muniu);
            t.getLiang().addAll(p.getLiang());
            p.setTreasure(null);
            p.getLiang().clear();
            p.setLiangUsed(true);
            g.log("【木牛流马】" + p.getName() + " 将整张 【木牛流马】（" + muniu.getLabel()
                    + "）连同 " + t.getLiang().size() + " 张粮一并交给【" + t.getName()
                    + "】：" + cardList(new ArrayList<>(t.getLiang())));
        } else {
            p.getHand().removeIf(x -> x.getId() == cardId);
            p.getLiang().add(c);
            p.setLiangUsed(true);
            g.log("【木牛流马】" + p.getName() + " 将 " + c.getType().getCn() + c.getLabel()
                    + " 扣为粮（现有 " + p.getLiang().size() + " 张）");
        }
        g.touch();
    }

    // ---------- 武将技能（主动 / 转化） ----------

    /** 出牌阶段主动发动技能 */
    static void useSkill(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets) {
        useSkill(g, seat, skillName, cardIds, targets, null);
    }

    static void useSkill(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets, Integer amount) {
        useSkillInternal(g, seat, skillName, cardIds, targets, amount);
        juejingSettle(g);
    }

    private static void doQuhu(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【驱虎】需要选择 1 张手牌拼点");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【驱虎】需要选择 1 名角色");
        }
        FourGeneralsSkills.quhu(g, p.getSeat(), cardIds.get(0), targets.get(0));
    }

    private static void doTianyi(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【天义】需要选择 1 张手牌拼点");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【天义】需要选择 1 名角色");
        }
        FourGeneralsSkills.tianyi(g, p.getSeat(), cardIds.get(0), targets.get(0));
    }

    static void useSkillInternal(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets) {
        useSkillInternal(g, seat, skillName, cardIds, targets, null);
    }

    static void useSkillInternal(Game g, int seat, String skillName,
                                List<Integer> cardIds, List<Integer> targets, Integer amount) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) {
            throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        }
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");

        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        Skill sk = p.getSkills().stream()
                .filter(x -> x.name().equalsIgnoreCase(skillName))
                .findFirst()
                .orElseGet(() -> p.getSkill() != null
                        && p.getSkill().name().equalsIgnoreCase(skillName) ? p.getSkill() : null);
        if (sk == null) {
            throw new IllegalArgumentException("你的武将没有这个技能");
        }
        if (!sk.isManual()) {
            throw new IllegalArgumentException("【" + sk.getCn() + "】是自动生效的技能，无需发动");
        }

        boolean endSkill = sk == Skill.KUANGFENG || sk == Skill.DAWU;
        if (endSkill) {
            if (g.getPhase() != Phase.END || !g.isEndPhaseWaiting()) {
                throw new IllegalArgumentException("【" + sk.getCn() + "】只能在你的结束阶段发动");
            }
        } else if (g.getPhase() != Phase.PLAY) {
            throw new IllegalArgumentException("当前不是出牌阶段");
        }

        switch (sk) {
            case RENDE -> doRende(g, p, cardIds, targets);
            case ZHIENG -> doZhiheng(g, p, cardIds);
            case JUECHI -> doJuechi(g, p, cardIds);
            case FANJIAN -> doFanjian(g, p, cardIds, targets);
            case LIJIAN -> doLijian(g, p, cardIds, targets);
            case JIEYIN -> doJieyin(g, p, cardIds, targets);
            case WUSHENG -> doWusheng(g, p, cardIds, targets);
            case GUOSE -> doGuose(g, p, cardIds, targets);
            case LONGDAN -> doLongdan(g, p, cardIds, targets);
            case KUROU -> doKurou(g, p);
            case LONGHUN -> doLonghun(g, p, cardIds, targets);
            case QIXI -> doQixi(g, p, cardIds, targets);
            case WUSHEN -> doWushen(g, p, cardIds, targets);
            case KUANGFENG -> doKuangfeng(g, p, targets);
            case DAWU -> doDawu(g, p, targets);
            case GONGXIN -> doGongxin(g, p, targets);
            case QINGNANG -> doQingnang(g, p, cardIds, targets);
            case LVXIN -> doLvxin(g, p, cardIds, targets);
            case LIMU -> doLimu(g, p, cardIds, targets);
            case HUOJI -> doHuoji(g, p, cardIds, targets);
            case PINGXIANG -> doPingxiang(g, p, targets);
            case QIANGXI -> doQiangxi(g, p, cardIds, targets);
            case XIONGLUAN -> doXiongluan(g, p, targets);
            case DIMENG -> LuSuSkills.dimengStart(g, p, targets);
            case QIMOU -> doQimou(g, p, amount);
            case RUXIAN -> doRuxian(g, p);
            case QUHU -> doQuhu(g, p, cardIds, targets);
            case TIANYI -> doTianyi(g, p, cardIds, targets);
            case JIUCHI -> RebelSkills.jiuchi(g, p, cardIds, targets);
            case SHUANGXIONG -> RebelSkills.shuangxiong(g, p, cardIds, targets);
            case TIAOXIN -> JiangWeiSkills.tiaoxin(g, p, targets);
            case LIANHUAN -> FourGeneralsSkills.lianhuan(g, p, cardIds, targets);
            case LUANJI -> ThreeGeneralsSkills.luanji(g, p, cardIds, targets);
            case DUANLIANG -> ThreeGeneralsSkills.duanliang(g, p, cardIds, targets);
            case LUANWU -> WarlordSkills.doLuanwu(g, p);
            case QINGGUO -> throw new IllegalArgumentException("【倾国】在需要出【闪】时才能使用，无需主动发动");
            default -> throw new IllegalArgumentException("该技能暂不支持主动发动");
        }
        // 主动技结算完成后上报一次「发动技能」，供神·华佗【静域】与【滤心】的挂起效果结算
        skillActivated(g, p, sk);
        g.touch();
    }

    /**
     * 技能发动钩子（神·华佗相关）：
     * 1）【滤心】挂起的「下次发动技能时回复 / 失去 1 点体力」在这里结算；
     * 2）【静域】锁定技：每个技能每轮限一次，有角色发动除【静域】外的技能时摸一张牌。
     * 有未完成的询问时（例如遗计还在逐张发牌）不结算滤心的体力变化，留到下一次发动。
     */
    static void skillActivated(Game g, Player who, Skill sk) {
        if (g == null || who == null || sk == null) return;
        if (g.getStatus() != GameStatus.PLAYING) return;
        if (sk == Skill.JINGYU) return;

        Integer delta = who.getLvxinHpDelta();
        if (delta != null && who.isAlive() && g.getPending() == null) {
            who.setLvxinHpDelta(null);
            if (delta > 0) {
                int before = who.getHp();
                who.setHp(Math.min(who.getMaxHp(), who.getHp() + 1));
                g.log("【滤心】" + who.getName() + " 发动【" + sk.getCn() + "】时回复 "
                        + (who.getHp() - before) + " 点体力：" + who.getHp() + "/" + who.getMaxHp());
            } else {
                who.setHp(who.getHp() - 1);
                g.log("【滤心】" + who.getName() + " 发动【" + sk.getCn() + "】时失去 1 点体力："
                        + who.getHp() + "/" + who.getMaxHp());
                if (who.getHp() <= 0) {
                    enterDying(g, who, null);
                    return;
                }
            }
        }

        // 【静域】：每名持有者的每个技能在同一轮里只触发一次
        for (Player watcher : g.getPlayers()) {
            if (watcher == null || !watcher.isAlive() || !watcher.hasSkill(Skill.JINGYU)) continue;
            String key = watcher.getSeat() + ":" + sk.name();
            Integer fired = g.getJingyuRounds().get(key);
            if (fired != null && fired == g.getRound()) continue;
            g.getJingyuRounds().put(key, g.getRound());
            drawCards(g, watcher, 1);
            g.log("【静域】" + who.getName() + " 发动【" + sk.getCn() + "】，"
                    + watcher.getName() + " 摸 1 张牌");
        }
    }

    /**
     * 神·华佗【滤心】：交给一名其他角色一张手牌，然后选择令其摸 X 张牌或随机弃置 X 张手牌
     * （X 为游戏轮数且最多为 5）。若其因此摸到 / 弃置了与交出牌同名的牌，
     * 该角色下次发动技能时回复 / 失去 1 点体力。
     */
    static void doLvxin(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【滤心】本回合已发动过");
        if (p.getHand().isEmpty()) throw new IllegalArgumentException("【滤心】需要先有手牌才能交给别人");
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【滤心】需要交给目标 1 张手牌");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【滤心】需要指定 1 名其他角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("目标不合法");
        }
        Card given = pickHandCards(p, cardIds).get(0);
        p.getHand().remove(given);
        t.getHand().add(given);
        p.setSkillUsed(true);

        int x = Math.min(5, Math.max(1, g.getRound()));
        g.log("【滤心】" + p.getName() + " 交给【" + t.getName() + "】一张手牌（X=" + x + "）");

        Pending pd = new Pending();
        pd.setType(Pending.Type.LVXIN_CHOICE);
        pd.setSeat(p.getSeat());
        pd.setTargetSeat(t.getSeat());
        pd.setSourceCard(given);
        pd.setNeed(x);
        pd.setOptions(new ArrayList<>(List.of(1, 2)));
        pd.setPrompt("【滤心】：1. 令【" + t.getName() + "】摸 " + x + " 张牌；2. 令其随机弃置 " + x + " 张手牌");
        g.setPending(pd);
        g.touch();
    }

    /** 【滤心】的二选一：1 = 摸 X 张，2 = 随机弃 X 张 */
    static void lvxinChoice(Game g, int seat, Integer option) {
        lvxinChoiceInternal(g, seat, option);
        juejingSettle(g);
        g.touch();
    }

    static void lvxinChoiceInternal(Game g, int seat, Integer option) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.LVXIN_CHOICE || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【滤心】的选择询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        if (option == null || (option != 1 && option != 2)) {
            throw new IllegalArgumentException("【滤心】请选择 1（摸牌）或 2（随机弃牌）");
        }
        Player t = g.playerAt(pd.getTargetSeat());
        Card given = pd.getSourceCard();
        int x = Math.max(1, pd.getNeed());
        g.setPending(null);
        skillActivated(g, p, Skill.LVXIN);
        if (t == null || !t.isAlive()) {
            g.log("【滤心】目标已不在场，效果结束");
            return;
        }

        if (option == 1) {
            java.util.Set<Integer> had = t.getHand().stream()
                    .map(Card::getId).collect(Collectors.toSet());
            drawCards(g, t, x);
            List<Card> drawn = t.getHand().stream()
                    .filter(c -> !had.contains(c.getId())).collect(Collectors.toList());
            g.log("【滤心】" + p.getName() + " 令【" + t.getName() + "】摸 " + x + " 张牌");
            boolean hit = given != null && drawn.stream().anyMatch(c -> c.getType() == given.getType());
            if (hit) {
                t.setLvxinHpDelta(1);
                g.log("【滤心】" + t.getName() + " 摸到了与交出牌同名的牌，其下次发动技能时回复 1 点体力");
            }
            return;
        }

        int n = Math.min(x, t.getHand().size());
        List<Card> pool = new ArrayList<>(t.getHand());
        Collections.shuffle(pool, RND);
        List<Card> discarded = new ArrayList<>(pool.subList(0, n));
        t.getHand().removeAll(discarded);
        discarded.forEach(c -> toDiscard(g, c));
        if (!discarded.isEmpty()) {
            SkillEngine.fenjiTrigger(g, t, p, "弃置");
        }
        g.log("【滤心】" + p.getName() + " 令【" + t.getName() + "】随机弃置 " + n + " 张手牌"
                + (discarded.isEmpty() ? "" : "：" + cardList(discarded)));
        boolean hit = given != null && discarded.stream().anyMatch(c -> c.getType() == given.getType());
        if (hit) {
            t.setLvxinHpDelta(-1);
            g.log("【滤心】" + t.getName() + " 弃置了与交出牌同名的牌，其下次发动技能时失去 1 点体力");
        }
    }

    static List<Card> pickHandCards(Player p, List<Integer> cardIds) {
        if (cardIds == null || cardIds.isEmpty()) {
            throw new IllegalArgumentException("请至少选择 1 张手牌");
        }
        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            if (picked.stream().anyMatch(x -> x.getId() == id)) {
                throw new IllegalArgumentException("不能重复选择同一张牌");
            }
            picked.add(findInHand(p, id));
        }
        return picked;
    }

    /** 仁德：把任意张手牌交给一名其他角色，给出 ≥2 张则回复 1 点体力 */
    static void doRende(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【仁德】本回合已发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【仁德】需要指定 1 名其他角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("目标不合法");
        }
        List<Card> picked = pickHandCards(p, cardIds);
        p.getHand().removeAll(picked);
        t.getHand().addAll(picked);
        p.setSkillUsed(true);
        g.log("【仁德】" + p.getName() + " 将 " + picked.size() + " 张手牌交给【" + t.getName() + "】");
        if (picked.size() >= 2 && p.isWounded()) {
            p.setHp(p.getHp() + 1);
            g.log("【仁德】" + p.getName() + " 回复 1 点体力，当前 "
                    + p.getHp() + "/" + p.getMaxHp());
        }
    }

    /** 结姻：弃两张手牌，令自己和一名已受伤的男性角色各回复 1 点体力 */
    /**
     * 华佗【青囊】：出牌阶段限一次，弃置一张手牌，令一名已受伤的角色回复 1 点体力（可以是自己）。
     */
    static void doQingnang(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【青囊】本回合已发动过");
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【青囊】需要弃置 1 张手牌");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【青囊】需要指定 1 名已受伤的角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不合法");
        if (!t.isWounded()) {
            throw new IllegalArgumentException("【青囊】只能选择已受伤的角色");
        }

        List<Card> picked = pickHandCards(p, cardIds);
        p.getHand().removeAll(picked);
        picked.forEach(c -> toDiscard(g, c));
        p.setSkillUsed(true);

        int oldHp = t.getHp();
        t.setHp(Math.min(t.getMaxHp(), t.getHp() + 1));
        g.log("【青囊】" + p.getName() + " 弃置 " + cardList(picked) + "，令【" + t.getName()
                + "】回复 " + (t.getHp() - oldHp) + " 点体力："
                + t.getHp() + "/" + t.getMaxHp());
    }

    static void doJieyin(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【结姻】本回合已发动过");
        if (cardIds == null || cardIds.size() != 2) {
            throw new IllegalArgumentException("【结姻】需要弃置 2 张手牌");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【结姻】需要指定 1 名已受伤的男性角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive() || t.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("目标不合法");
        }
        if (!"M".equals(t.getGender())) {
            throw new IllegalArgumentException("【结姻】只能指定男性角色");
        }
        if (!t.isWounded()) {
            throw new IllegalArgumentException("【结姻】只能选择已受伤的角色");
        }

        List<Card> picked = pickHandCards(p, cardIds);
        p.getHand().removeAll(picked);
        picked.forEach(c -> toDiscard(g, c));
        p.setSkillUsed(true);

        int oldHp = p.getHp();
        p.setHp(Math.min(p.getMaxHp(), p.getHp() + 1));
        int healed = p.getHp() - oldHp;

        int oldTargetHp = t.getHp();
        t.setHp(Math.min(t.getMaxHp(), t.getHp() + 1));
        int targetHealed = t.getHp() - oldTargetHp;

        g.log("【结姻】" + p.getName() + " 弃置 " + cardList(picked)
                + "，与【" + t.getName() + "】各回复 1 点体力："
                + p.getName() + " " + p.getHp() + "/" + p.getMaxHp()
                + "，" + t.getName() + " " + t.getHp() + "/" + t.getMaxHp());
        if (healed == 0 || targetHealed == 0) {
            g.log("【结姻】体力已达到上限，回复效果不再增加");
        }
    }

    /** 制衡：弃置至少一张牌（手牌或装备），摸等量的牌 */
    static void doZhiheng(Game g, Player p, List<Integer> cardIds) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【制衡】本回合已发动过");
        if (cardIds == null || cardIds.isEmpty()) {
            throw new IllegalArgumentException("【制衡】请至少弃置 1 张牌");
        }
        List<Card> picked = new ArrayList<>();
        for (Integer id : cardIds) {
            if (picked.stream().anyMatch(x -> x.getId() == id)) {
                throw new IllegalArgumentException("不能重复选择同一张牌");
            }
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            if (c == null) {
                c = p.getAllEquips().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            }
            if (c == null) throw new IllegalArgumentException("手牌或装备里没有这张牌");
            picked.add(c);
        }
        // 若本次弃置包含全部手牌，额外摸一张
        List<Card> handBefore = new ArrayList<>(p.getHand());
        boolean allHand = !handBefore.isEmpty()
                && handBefore.stream().allMatch(c -> picked.stream().anyMatch(x -> x.getId() == c.getId()));
        for (Card c : picked) {
            boolean inHand = p.getHand().removeIf(x -> x.getId() == c.getId());
            if (!inHand) takeVisibleCard(g, p, c.getId());
            toDiscard(g, c);
        }
        p.setSkillUsed(true);
        int drawCount = picked.size() + (allHand ? 1 : 0);
        g.log("【制衡】" + p.getName() + " 弃置 " + picked.size() + " 张牌："
                + cardList(picked) + "，摸 " + drawCount + " 张牌"
                + (allHand ? "（弃光了全部手牌，额外摸 1 张）" : ""));
        drawCards(g, p, drawCount);
    }

    /**
     * 裴秀【爵制】：弃置至少两张牌，从牌堆随机获得一张点数为 X 的牌。
     * X = 弃置牌点数之和 mod 13，余数为 0 时 X = 13。可反复发动。
     */
    static void doJuechi(Game g, Player p, List<Integer> cardIds) {
        if (cardIds == null || cardIds.size() < 2) {
            throw new IllegalArgumentException("【爵制】需要弃置至少 2 张牌");
        }
        List<Card> picked = new ArrayList<>();
        int sum = 0;
        for (Integer id : cardIds) {
            if (id == null) throw new IllegalArgumentException("【爵制】牌不合法");
            if (picked.stream().anyMatch(x -> x.getId() == id)) {
                throw new IllegalArgumentException("【爵制】不能重复选择同一张牌");
            }
            Card c = p.getHand().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            if (c == null) {
                c = p.getAllEquips().stream().filter(x -> x.getId() == id).findFirst().orElse(null);
            }
            if (c == null) throw new IllegalArgumentException("【爵制】只能弃置自己的手牌或装备牌");
            picked.add(c);
            sum += c.getPoint();
        }
        for (Card c : picked) {
            boolean inHand = p.getHand().removeIf(x -> x.getId() == c.getId());
            if (!inHand) takeVisibleCard(g, p, c.getId());
            toDiscard(g, c);
        }
        int x = sum % 13;
        if (x == 0) x = 13;
        Card gained = takeDeckCardOfPoint(g, x);
        g.log("【爵制】" + p.getName() + " 弃置 " + picked.size() + " 张牌（点数和 " + sum
                + "），" + (gained == null
                ? "牌堆里没有 " + x + " 点的牌，未获得牌"
                : "从牌堆随机获得 1 张 " + x + " 点的牌"));
        if (gained != null) p.getHand().add(gained);
    }

    /** 周瑜【反间】：令一名其他角色选择一种花色，然后获得并展示周瑜的一张手牌 */
    static void doFanjian(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【反间】本回合已发动过");
        if (p.getHand().isEmpty()) throw new IllegalArgumentException("【反间】需要至少一张手牌");
        List<Card> picked = pickHandCards(p, cardIds);
        if (picked.size() != 1) throw new IllegalArgumentException("【反间】需要选择 1 张手牌");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【反间】需要指定 1 名其他角色");
        }
        int ts = targets.get(0);
        if (ts == p.getSeat()) throw new IllegalArgumentException("【反间】不能指定自己");
        Player t = g.playerAt(ts);
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        p.setSkillUsed(true);
        Pending pd = new Pending();
        pd.setType(Pending.Type.FANJIAN_SUIT);
        pd.setSeat(ts);
        pd.setSourceSeat(p.getSeat());
        pd.setSourceCard(picked.get(0));
        pd.setPrompt("【反间】：【" + p.getName() + "】令你选择一种花色，然后你获得其一张手牌并展示之；"
                + "若此牌的花色与你所选不同，你受到 1 点伤害");
        g.setPending(pd);
        g.log("【反间】" + p.getName() + " 令【" + t.getName() + "】选择一种花色");
    }

    /** 【反间】：目标选择花色后，获得并展示周瑜的手牌 */
    static void fanjianSuit(Game g, int seat, String suitName) {
        fanjianSuitInternal(g, seat, suitName);
        juejingSettle(g);
    }

    static void fanjianSuitInternal(Game g, int seat, String suitName) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.FANJIAN_SUIT || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是【反间】的花色选择询问");
        }
        Suit chosen;
        try {
            chosen = Suit.valueOf(suitName == null ? "" : suitName.trim().toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException("请选择一种花色：SPADE / HEART / CLUB / DIAMOND");
        }
        Player t = g.playerAt(seat);
        Player p = g.playerAt(pd.getSourceSeat());
        Card give = pd.getSourceCard();
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        g.setPending(null);
        if (p == null || !p.isAlive() || give == null) {
            g.log("【反间】发起者已阵亡，效果取消");
            g.touch();
            return;
        }
        Card c = p.getHand().stream().filter(x -> x.getId() == give.getId()).findFirst().orElse(null);
        if (c == null) {
            g.log("【反间】指定的手牌已不在【" + p.getName() + "】手中，效果取消");
            g.touch();
            return;
        }
        p.getHand().remove(c);
        t.getHand().add(c);
        g.log("【反间】" + t.getName() + " 选择了" + chosen.getCn() + "，获得【" + p.getName()
                + "】的一张手牌并展示：" + c.getType().getCn() + " " + c.getLabel());
        SkillEngine.fenjiTrigger(g, p, t, "获得");
        if (c.getSuit() == chosen) {
            g.log("【反间】展示牌的花色与所选相同，不造成伤害");
        } else {
            g.log("【反间】展示牌的花色（" + (c.getSuit() == null ? "?" : c.getSuit().getCn())
                    + "）与所选不同，" + t.getName() + " 受到 1 点伤害");
            damage(g, t, 1, p);
        }
        g.touch();
    }

    /** 离间：弃一张手牌，令两名男性角色决斗 */
    static void doLijian(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【离间】本回合已发动过");
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【离间】需要弃置 1 张手牌");
        }
        if (targets == null || targets.size() != 2) {
            throw new IllegalArgumentException("【离间】需要指定 2 名男性角色");
        }
        Player t1 = g.playerAt(targets.get(0));
        Player t2 = g.playerAt(targets.get(1));
        if (t1 == null || t2 == null || !t1.isAlive() || !t2.isAlive() || t1 == t2) {
            throw new IllegalArgumentException("目标不合法");
        }
        if (t1.getSeat() == p.getSeat() || t2.getSeat() == p.getSeat()) {
            throw new IllegalArgumentException("不能指定自己");
        }
        if (!"M".equals(t1.getGender()) || !"M".equals(t2.getGender())) {
            throw new IllegalArgumentException("【离间】只能指定男性角色");
        }
        if ((t1.hasSkill(Skill.KONGCHENG) && t1.getHand().isEmpty())
                || (t2.hasSkill(Skill.KONGCHENG) && t2.getHand().isEmpty())) {
            throw new IllegalArgumentException("空城角色不能成为决斗目标");
        }

        Card cost = findInHand(p, cardIds.get(0));
        p.getHand().removeIf(c -> c.getId() == cost.getId());
        toDiscard(g, cost);
        p.setSkillUsed(true);
        g.log("【离间】" + p.getName() + " 弃置 " + cost.getLabel()
                + "，令【" + t1.getName() + "】与【" + t2.getName() + "】决斗");
        markArrows(g, p.getSeat(), targets, "离间");

        Pending pd = new Pending();
        pd.setType(Pending.Type.JUEDOU);
        pd.setSeat(t2.getSeat());
        pd.setSourceSeat(t1.getSeat());
        pd.setOptions(respOptions(g, t2, CardType.SHA));
        pd.setPrompt("【" + t1.getName() + "】与你决斗（离间），请出【杀】或受到 1 点伤害");
        g.setPending(pd);
    }

    /** 武圣：红色手牌当杀 */
    static void doWusheng(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【武圣】需要选择 1 张红色手牌");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (!c.isRed()) throw new IllegalArgumentException("【武圣】只能使用红色牌当【杀】");
        useSha(g, p, List.of(c), targets, "武圣");
    }

    /** 武神：红桃手牌当【杀】使用（响应侧的转化在 respOptions 中处理） */
    static void doWushen(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【武神】需要选择 1 张红桃手牌");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.getSuit() != Suit.HEART) {
            throw new IllegalArgumentException("【武神】只能将红桃手牌当【杀】使用");
        }
        useSha(g, p, List.of(c), targets, "武神");
    }

    /** 狂风：弃一张【星】，令一名角色直到神·诸葛亮下回合开始前火焰伤害 +1 */
    static void doKuangfeng(Game g, Player p, List<Integer> targets) {
        if (p.isKuangfengUsed()) throw new IllegalArgumentException("【狂风】本回合已发动过");
        if (p.getStars().isEmpty()) throw new IllegalArgumentException("没有【星】可以置入弃牌堆");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【狂风】需要指定 1 名角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");

        Card star = p.getStars().remove(RND.nextInt(p.getStars().size()));
        toDiscard(g, star);
        p.setKuangfengUsed(true);
        t.setFireDamageBonus(1);
        t.setFireBonusOwnerSeat(p.getSeat());
        g.log("【狂风】" + p.getName() + " 将一张【星】置入弃牌堆，选择【" + t.getName()
                + "】：直到其下回合开始前，其受到的火焰伤害 +1");
        if (!hasEndPhaseSkill(p)) finishEndPhase(g);
    }

    /** 大雾：弃至少一张【星】，令等量角色直到神·诸葛亮下回合开始前免受非雷电伤害 */
    static void doDawu(Game g, Player p, List<Integer> targets) {
        if (p.isDawuUsed()) throw new IllegalArgumentException("【大雾】本回合已发动过");
        if (targets == null || targets.isEmpty()) {
            throw new IllegalArgumentException("【大雾】至少指定 1 名角色");
        }
        List<Integer> seats = new ArrayList<>(new LinkedHashSet<>(targets));
        if (seats.size() != targets.size()) throw new IllegalArgumentException("目标重复");
        if (p.getStars().size() < seats.size()) {
            throw new IllegalArgumentException("【星】不足，需要 " + seats.size() + " 张");
        }
        List<Player> ts = new ArrayList<>();
        for (int s : seats) {
            Player t = g.playerAt(s);
            if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
            ts.add(t);
        }
        for (int i = 0; i < ts.size(); i++) {
            Card star = p.getStars().remove(p.getStars().size() - 1);
            toDiscard(g, star);
        }
        p.setDawuUsed(true);
        for (Player t : ts) {
            t.setNonThunderImmune(true);
            t.setFogOwnerSeat(p.getSeat());
        }
        g.log("【大雾】" + p.getName() + " 将 " + ts.size() + " 张【星】置入弃牌堆，选择【"
                + ts.stream().map(Player::getName).collect(Collectors.joining("、"))
                + "】：直到其下回合开始前，其受到的非雷电伤害被防止");
        if (!hasEndPhaseSkill(p)) finishEndPhase(g);
    }

    static boolean hasEndPhaseSkill(Player p) {
        return p.getStars() != null && !p.getStars().isEmpty()
                && (!p.isKuangfengUsed() || !p.isDawuUsed());
    }

    /** 龙胆：闪当杀（响应侧的「杀当闪」在 respOptions 中处理） */
    static void doLongdan(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【龙胆】需要选择 1 张【闪】");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.getType() != CardType.SHAN) {
            throw new IllegalArgumentException("【龙胆】只能将【闪】当【杀】使用");
        }
        useSha(g, p, List.of(c), targets, "龙胆");
    }

    /** 国色：方块手牌当乐不思蜀 */
    static void doGuose(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【国色】需要选择 1 张方块手牌");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.getSuit() != Suit.DIAMOND) {
            throw new IllegalArgumentException("【国色】只能使用方块牌当【乐不思蜀】");
        }
        castTrick(g, p, c, CardType.LEIBU, targets, "国色");
    }

    /** 火计：一张红色手牌当【火攻】使用 */
    static void doHuoji(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【火计】需要选择 1 张红色手牌");
        }
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【火攻】需要指定 1 个目标");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (!c.isRed()) {
            throw new IllegalArgumentException("【火计】只能使用红色手牌当【火攻】");
        }
        castTrick(g, p, c, CardType.HUOGONG, targets, "火计");
    }

    /** 平襄：减 9 点体力上限，视为使用至多九张火【杀】；然后失去【九伐】，手牌上限＝体力上限 */
    static void doPingxiang(Game g, Player p, List<Integer> targets) {
        if (p.isPingxiangUsed()) throw new IllegalArgumentException("【平襄】本局已经发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【平襄】需要指定 1 名角色承受火【杀】");
        }
        Player target = g.playerAt(targets.get(0));
        if (target == null || !target.isAlive()) throw new IllegalArgumentException("目标不存在");
        if (target.getSeat() == p.getSeat()) throw new IllegalArgumentException("不能以自己为目标");
        if (EngineUtils.cannotBeShaTarget(target)) {
            throw new IllegalArgumentException("【" + target.getName() + "】不悔：不能成为【杀】的目标");
        }

        p.setPingxiangUsed(true);
        int reduce = Math.min(9, Math.max(0, p.getMaxHp() - 1));
        p.setMaxHp(p.getMaxHp() - reduce);
        if (p.getHp() > p.getMaxHp()) p.setHp(p.getMaxHp());
        // 失去【九伐】；限定技本身也从技能列表移除
        p.getSkills().remove(Skill.JIUFA);
        p.getSkills().remove(Skill.PINGXIANG);
        if (p.getSkill() == Skill.PINGXIANG) {
            p.setSkill(p.getSkills().stream().filter(Skill::isManual).findFirst().orElse(null));
        }
        p.setHandLimitByMaxHp(true);
        p.getJiufaNames().clear();
        p.setJiufaPending(false);
        g.log("【平襄】" + p.getName() + " 减 " + reduce + " 点体力上限（当前体力上限 " + p.getMaxHp()
                + "），失去【九伐】，本局手牌上限改为体力上限；视为对【" + target.getName()
                + "】使用九张火【杀】");

        List<Integer> queue = new ArrayList<>();
        // 第一张已经在这里开打，队列里放剩余 8 张
        for (int i = 0; i < 8; i++) queue.add(target.getSeat());
        g.setPingxiangQueue(queue);
        g.setPingxiangDone(0);
        startPingxiangSha(g, p, target);
    }

    /** 平襄的九张火【杀】逐张结算（每张都单独询问【闪】） */
    static void startPingxiangSha(Game g, Player p, Player target) {
        if (p == null || !p.isAlive() || target == null || !target.isAlive()) {
            g.getPingxiangQueue().clear();
            g.setPending(null);
            return;
        }
        int done = g.getPingxiangDone() + 1;
        g.setPingxiangDone(done);
        Card virtual = new Card(-100 - done, Suit.HEART, 1, CardType.HUOSHA);
        virtual.setVirtual(true);
        g.log("【平襄】第 " + done + " 张火【杀】→【" + target.getName() + "】");
        markArrows(g, p.getSeat(), List.of(target.getSeat()), "火杀");
        askShan(g, p, target.getSeat(), virtual, new ArrayList<>(), CardType.HUOSHA, 0);
    }

    /** 儒贤：限定技，令【彰才】对所有点数生效，直到自己的下回合开始 */
    static void doRuxian(Game g, Player p) {
        if (p.isRuxianUsed()) throw new IllegalArgumentException("【儒贤】本局已经发动过");
        p.setRuxianUsed(true);
        p.setRuxianActive(true);
        p.getSkills().remove(Skill.RUXIAN);
        if (p.getSkill() == Skill.RUXIAN) {
            p.setSkill(p.getSkills().stream().filter(Skill::isManual).findFirst().orElse(null));
        }
        g.log("【儒贤】" + p.getName() + " 令【彰才】对所有点数生效，直到其下回合开始");
    }

    /**
     * 刘焉【立牧】：出牌阶段，将一张方块牌当【乐不思蜀】对自己使用，然后回复 1 点体力。
     * 没有次数限制，但判定区不能重复贴同名延时锦囊，所以判定区已有【乐不思蜀】时不能再发动。
     */
    static void doLimu(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【立牧】需要选择 1 张方块手牌");
        }
        if (targets != null && !targets.isEmpty()) {
            throw new IllegalArgumentException("【立牧】把【乐不思蜀】贴在自己判定区，不用选目标");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.getSuit() != Suit.DIAMOND) {
            throw new IllegalArgumentException("【立牧】只能使用方块牌当【乐不思蜀】");
        }
        if (p.getJudges().stream().anyMatch(x -> x.getShowType() == CardType.LEIBU)) {
            throw new IllegalArgumentException("你的判定区已有【乐不思蜀】，不能再发动【立牧】");
        }
        castTrick(g, p, c, CardType.LEIBU, List.of(p.getSeat()), "立牧", true);
        // 然后回复 1 点体力（满血时无事发生）
        if (p.getHp() < p.getMaxHp()) {
            int before = p.getHp();
            p.setHp(Math.min(p.getMaxHp(), p.getHp() + 1));
            g.log("【立牧】" + p.getName() + " 回复 " + (p.getHp() - before)
                    + " 点体力：" + p.getHp() + "/" + p.getMaxHp());
        }
    }

    /**
     * 刘焉【图射】：使用非装备牌指定目标后，若你没有基本牌，摸 X 张牌（X＝此牌指定的目标数）。
     * 摸牌为纯收益，引擎自动执行（不再单独询问「是否发动」）。
     */
    static void tushe(Game g, Player p, int targetCount, CardType used) {
        if (!p.hasSkill(Skill.TUSHE) || used == null) return;
        if (targetCount <= 0) return;
        boolean hasBasic = p.getHand().stream()
                .anyMatch(c -> c.getType().getCategory() == CardType.Category.BASIC);
        if (hasBasic) return;
        drawCards(g, p, targetCount);
        g.log("【图射】" + p.getName() + " 使用【" + used.getCn() + "】指定 " + targetCount
                + " 个目标且没有基本牌，摸 " + targetCount + " 张牌");
    }

    /** 一张锦囊实际指定的目标数（群体锦囊按场上存活人数算，供【图射】取 X） */
    static int trickTargetCount(Game g, Player p, CardType type, List<Integer> targets) {
        return switch (type) {
            case NANMAN, WANJIAN -> (int) g.getPlayers().stream()
                    .filter(x -> x.isAlive() && x.getSeat() != p.getSeat()).count();
            case TAOYUAN, WUGU -> (int) g.getPlayers().stream().filter(Player::isAlive).count();
            case WUZHONG, SHANDIAN, DASHANDIAN, LEIBU, BINGLIANG -> 1;
            default -> targets == null ? 0 : targets.size();
        };
    }

    /**
     * 龙魂：把指定花色的牌当对应牌使用。
     * 红桃当【桃】、方块当火【杀】、梅花当【闪】、黑桃当【无懈可击】。
     * 出牌阶段只有红桃（桃）和方块（火杀）能主动使用，梅花 / 黑桃只能在响应时打出。
     */
    static void doLonghun(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【龙魂】需要选择 1 张牌");
        }
        Card c = findPlayable(p, cardIds.get(0));
        switch (c.getSuit()) {
            case HEART -> {
                if (targets != null && !targets.isEmpty()) {
                    throw new IllegalArgumentException("【龙魂】红桃当【桃】，只对自己生效，不用选目标");
                }
                c.setAsType(CardType.TAO);
                useTao(g, p, c);
                g.log("【龙魂】" + p.getName() + " 将 " + c.getLabel() + " 当【桃】使用");
            }
            case DIAMOND -> {
                c.setAsType(CardType.HUOSHA);
                useSha(g, p, List.of(c), targets, "龙魂", CardType.HUOSHA);
            }
            case CLUB -> throw new IllegalArgumentException(
                    "【龙魂】梅花牌当【闪】，只能在需要出【闪】时打出");
            default -> throw new IllegalArgumentException(
                    "【龙魂】黑桃牌当【无懈可击】，只能在锦囊结算时打出");
        }
    }

    /**
     * 苦肉：失去 1 点体力，然后摸 2 张牌。
     * 标准包黄盖没有「每回合限一次」，出牌阶段想发动几次都可以（体力掉到 0 就先走濒死）。
     */
    // ---------------- 张绣【雄乱】 / 界·魏延【奇谋】 ----------------

    /**
     * 雄乱（限定技）：废除判定区和装备区（弃置其中所有牌），指定一名其他角色。
     * 本回合张绣对其使用牌无距离和次数限制，且其不能使用或打出手牌。
     */
    static void doXiongluan(Game g, Player p, List<Integer> targets) {
        if (p.isXiongluanUsed()) throw new IllegalArgumentException("【雄乱】本局已发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【雄乱】需要指定 1 名其他角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        if (t.getSeat() == p.getSeat()) throw new IllegalArgumentException("【雄乱】不能以自己为目标");

        p.setXiongluanUsed(true);
        p.setJudgeDisabled(true);
        p.setEquipDisabled(true);

        List<Card> dropped = new ArrayList<>();
        if (!p.getJudges().isEmpty()) {
            dropped.addAll(p.getJudges());
            p.getJudges().clear();
        }
        List<Card> equips = new ArrayList<>(p.getAllEquips());
        for (Card c : equips) {
            if (p.getWeapon() != null && p.getWeapon().getId() == c.getId()) p.setWeapon(null);
            else if (p.getArmor() != null && p.getArmor().getId() == c.getId()) p.setArmor(null);
            else if (p.getPlusHorse() != null && p.getPlusHorse().getId() == c.getId()) p.setPlusHorse(null);
            else if (p.getMinusHorse() != null && p.getMinusHorse().getId() == c.getId()) p.setMinusHorse(null);
            else if (p.getTreasure() != null && p.getTreasure().getId() == c.getId()) p.setTreasure(null);
        }
        if (!p.getLiang().isEmpty()) {
            dropped.addAll(p.getLiang());
            p.getLiang().clear();
        }
        dropped.addAll(equips);
        for (Card c : dropped) toDiscard(g, c);
        // 失去装备的联动（白银狮子回血 / 枭姬摸牌）在牌真正离开装备区后逐张结算
        for (Card c : equips) onLoseEquip(g, p, c);

        p.setXiongluanTargetSeat(t.getSeat());
        p.setXiongluanTargetRound(g.getRound());
        t.setHandLockedBySeat(p.getSeat());
        t.setHandLockedRound(g.getRound());
        g.log("【雄乱】" + p.getName() + " 废除判定区和装备区"
                + (dropped.isEmpty() ? "" : "，弃置 " + dropped.size() + " 张牌")
                + "，指定【" + t.getName() + "】：本回合对其使用牌无距离和次数限制，"
                + "且其不能使用或打出手牌");
    }

    /** 奇谋（限定技）：失去任意点体力 X，本回合计算距离 -X，并可多用 X 张【杀】 */
    static void doQimou(Game g, Player p, Integer amount) {
        if (p.isQimouUsed()) throw new IllegalArgumentException("【奇谋】本局已发动过");
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("【奇谋】请选择要失去的体力值 X（至少 1 点）");
        }
        if (amount > p.getHp()) {
            throw new IllegalArgumentException("【奇谋】最多失去 " + p.getHp() + " 点体力");
        }
        p.setQimouUsed(true);
        p.setQimouX(amount);
        p.setQimouRound(g.getRound());
        p.setHp(p.getHp() - amount);
        g.log("【奇谋】" + p.getName() + " 失去 " + amount + " 点体力（当前 "
                + Math.max(0, p.getHp()) + "/" + p.getMaxHp() + "）：本回合计算距离 -"
                + amount + "，可额外使用 " + amount + " 张【杀】");
        if (p.getHp() <= 0) {
            enterDying(g, p, null);
        }
    }

    // ---------------- 典韦【强袭】 ----------------

    /**
     * 强袭：出牌阶段限一次，失去 1 点体力或弃置一张武器牌，
     * 对攻击范围内的一名其他角色造成 1 点伤害。
     */
    static void doQiangxi(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (p.isSkillUsed()) throw new IllegalArgumentException("【强袭】本回合已发动过");
        if (targets == null || targets.size() != 1) {
            throw new IllegalArgumentException("【强袭】需要指定 1 名攻击范围内的其他角色");
        }
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
        if (t.getSeat() == p.getSeat()) throw new IllegalArgumentException("【强袭】不能以自己为目标");
        if (!EngineUtils.inAttackRange(g, p, t)) {
            throw new IllegalArgumentException("【" + t.getName() + "】不在攻击范围内（距离 "
                    + EngineUtils.distance(g, p, t) + "，武器范围 " + p.getWeaponRange() + "）");
        }
        List<Integer> ids = cardIds == null ? new ArrayList<>() : new ArrayList<>(cardIds);
        if (ids.size() > 1) throw new IllegalArgumentException("【强袭】最多弃置 1 张武器牌");
        if (!ids.isEmpty()) {
            Card weapon = findQiangxiWeapon(p, ids.get(0));
            if (weapon == null) {
                throw new IllegalArgumentException("【强袭】只能弃置一张武器牌（手牌或装备区）");
            }
            boolean fromHand = p.getHand().removeIf(x -> x.getId() == weapon.getId());
            if (!fromHand) takeVisibleCard(g, p, weapon.getId());
            toDiscard(g, weapon);
            g.log("【强袭】" + p.getName() + " 弃置武器牌 "
                    + weapon.getType().getCn() + "（" + weapon.getLabel() + "）");
        } else {
            p.setHp(p.getHp() - 1);
            g.log("【强袭】" + p.getName() + " 失去 1 点体力（当前 "
                    + Math.max(0, p.getHp()) + "/" + p.getMaxHp() + "）");
        }
        p.setSkillUsed(true);
        if (p.getHp() <= 0) {
            QiangxiCtx ctx = new QiangxiCtx();
            ctx.setOwnerSeat(p.getSeat());
            ctx.setTargetSeat(t.getSeat());
            g.getQiangxiQueue().add(ctx);
            enterDying(g, p, null);
            if (g.getPending() == null && p.isAlive()) {
                SkillEngine.qiangxiSettle(g);
            }
            g.touch();
            return;
        }
        damage(g, t, 1, p);
        g.touch();
    }

    /** 强袭可弃置的武器牌：手牌或装备区的武器 */
    static Card findQiangxiWeapon(Player p, Integer cardId) {
        if (cardId == null) return null;
        Card c = p.getHand().stream()
                .filter(x -> x.getId() == cardId
                        && x.getType().getCategory() == CardType.Category.WEAPON)
                .findFirst().orElse(null);
        if (c != null) return c;
        return p.getAllEquips().stream()
                .filter(x -> x.getId() == cardId
                        && x.getType().getCategory() == CardType.Category.WEAPON)
                .findFirst().orElse(null);
    }

    static void doKurou(Game g, Player p) {
        p.setHp(p.getHp() - 1);
        g.log("【" + p.getName() + "】发动【苦肉】，失去 1 点体力，体力 "
                + Math.max(0, p.getHp()) + "/" + p.getMaxHp());
        if (p.getHp() <= 0) enterDying(g, p, null);
        if (p.isAlive()) drawCards(g, p, 2);
    }

    /** 奇袭：黑色手牌当过河拆桥 */
    static void doQixi(Game g, Player p, List<Integer> cardIds, List<Integer> targets) {
        if (cardIds == null || cardIds.size() != 1) {
            throw new IllegalArgumentException("【奇袭】需要选择 1 张黑色手牌");
        }
        Card c = findInHand(p, cardIds.get(0));
        if (c.isRed()) throw new IllegalArgumentException("【奇袭】只能使用黑色牌当【过河拆桥】");
        castTrick(g, p, c, CardType.GUOHE, targets, "奇袭");
    }

    // ---------- 锦囊：使用 → 无懈询问 → 结算 ----------

    static void castTrick(Game g, Player p, Card card, List<Integer> targets) {
        castTrick(g, p, card, card.getType(), targets, null, false);
    }

    /**
     * @param type     实际结算的锦囊类型（国色会把方块牌当乐不思蜀）
     * @param viaSkill 转化技名称，普通使用传 null
     */
    static void castTrick(Game g, Player p, Card card, CardType type,
                                  List<Integer> targets, String viaSkill) {
        castTrick(g, p, card, type, targets, viaSkill, false);
    }

    /**
     * @param allowSelf 允许对自己使用原本不能指向自己的锦囊（刘焉【立牧】把方块当【乐不思蜀】贴自己）
     */
    static void castTrick(Game g, Player p, Card card, CardType type,
                                  List<Integer> targets, String viaSkill, boolean allowSelf) {
        castTrick(g, p, card, type, targets, viaSkill, allowSelf, false, false, false);
    }

    /**
     * @param virtual 虚拟牌：不消耗实体牌、不进弃牌堆
     * @param ignoreDistance 无视锦囊距离（急袭）
     * @param multiShunshou 允许一张【顺手牵羊】指定多名目标（急袭）
     */
    static void castTrick(Game g, Player p, Card card, CardType type,
                                  List<Integer> targets, String viaSkill, boolean allowSelf,
                                  boolean virtual, boolean ignoreDistance, boolean multiShunshou) {
        validateTrickTargets(g, p, type, targets, allowSelf, ignoreDistance, multiShunshou);
        // 贾诩【帷幕】：不能被选择为黑色锦囊牌的目标（自己贴自己不算，群体锦囊在结算队列里跳过）
        if (targets != null) {
            for (Integer s : targets) {
                Player t = g.playerAt(s);
                if (WarlordSkills.blocksWeimu(g, p, t, card, type)) {
                    throw new IllegalArgumentException("【帷幕】" + t.getName()
                            + " 不能被选择为黑色锦囊牌的目标");
                }
            }
        }

        // 群体锦囊打向所有其他存活角色，指向型锦囊打向指定目标
        List<Integer> arrowTo = switch (type) {
            case NANMAN, WANJIAN -> g.getPlayers().stream()
                    .filter(x -> x.isAlive() && x.getSeat() != p.getSeat())
                    .map(Player::getSeat).collect(Collectors.toList());
            case JUEDOU, GUOHE, SHUNSHOU, LEIBU, BINGLIANG, HUOGONG, TIEXUO, JIEDA ->
                    targets == null ? List.of() : targets;
            default -> List.of();
        };
        arrowTo = YanYanSkills.filterBlocked(g, p, arrowTo);
        markArrows(g, p.getSeat(), arrowTo, type.getCn());
        List<Integer> tracked = new ArrayList<>(arrowTo);
        if (type == CardType.TAOYUAN || type == CardType.WUGU) {
            tracked = g.getPlayers().stream().filter(Player::isAlive)
                    .map(Player::getSeat).collect(Collectors.toList());
            tracked = YanYanSkills.filterBlocked(g, p, tracked);
        }
        ShiDengAiSkills.trackTargets(g, p, tracked);

        // 转化锦囊（火计 / 国色 / 立牧）按实际牌名计入【九伐】与【彰才】
        if (!virtual) {
            if (card.getType() != type) card.setAsType(type);
            takeUsedCard(g, p, card);
            xingtuTrigger(g, p, card.getPoint());
        }
        boolean delayed = type.getCategory() == CardType.Category.DELAYED;
        if (!delayed && !virtual) {
            // 延时锦囊等结算完进判定区，被无懈才弃置
            toDiscard(g, card);
        }

        String tgt = "";
        if (targets != null && !targets.isEmpty()) {
            tgt = " 对【" + targets.stream()
                    .map(s -> g.playerAt(s) == null ? "?" : g.playerAt(s).getName())
                    .collect(Collectors.joining("、")) + "】";
        }
        String prefix = viaSkill == null ? "" : "【" + viaSkill + "】";
        String src = viaSkill == null ? "" : "（" + card.getLabel() + "）";
        g.log("【" + p.getName() + "】" + prefix + tgt + "使用 【" + type.getCn() + "】" + src);

        // 妖·周泰【断脉】：成为除【杀】以外的伤害牌目标后触发（无懈抵消也照样触发）
        SkillEngine.queueDuanmai(g, type, arrowTo);

        // 刘焉【图射】：使用非装备牌指定目标后，若手上没有基本牌，摸 X 张（X＝此牌目标数）
        if (!virtual) tushe(g, p, trickTargetCount(g, p, type, targets), type);

        // 集智：使用锦囊摸 1 张
        if (p.hasSkill(Skill.JIZHI)) {
            drawCards(g, p, 1);
            g.log("【集智】" + p.getName() + " 使用锦囊，摸 1 张牌");
        }

        // 延时锦囊使用时不询问无懈，等判定阶段「生效前」再问
        if (delayed) {
            resolveTrick(g, p.getSeat(), type, targets, card);
            g.touch();
            return;
        }

        // 张绣【从谏】：目标数大于 1 的锦囊，先询问张绣是否交牌，再进入无懈询问
        List<Integer> congjianTargets = switch (type) {
            case NANMAN, WANJIAN -> g.getPlayers().stream()
                    .filter(x -> x.isAlive() && x.getSeat() != p.getSeat())
                    .map(Player::getSeat).collect(Collectors.toList());
            case TAOYUAN, WUGU -> g.getPlayers().stream()
                    .filter(Player::isAlive).map(Player::getSeat).collect(Collectors.toList());
            case TIEXUO, JIEDA -> targets == null ? List.of() : targets;
            default -> targets == null ? List.of() : targets;
        };
        NullifyState ns = new NullifyState();
        ns.setCardType(type);
        ns.setCard(card);
        ns.setUserSeat(p.getSeat());
        ns.setTargets(targets == null ? new ArrayList<>() : new ArrayList<>(targets));
        ns.setLevel(0);
        g.setNullify(ns);
        g.setPending(null);

        if (SkillEngine.queueCongjian(g, type, congjianTargets, card, viaSkill,
                p.getSeat(), targets)) {
            g.setCongjianAwaitingNullify(true);
            SkillEngine.congjianSettle(g);
            g.touch();
            return;
        }

        beginNullifyRound(g, ns, (p.getSeat() + 1) % g.getPlayers().size());
        g.touch();
    }

    static void validateTrickTargets(Game g, Player p, CardType type,
                                             List<Integer> targets, boolean allowSelf) {
        validateTrickTargets(g, p, type, targets, allowSelf, false, false);
    }

    static void validateTrickTargets(Game g, Player p, CardType type,
                                             List<Integer> targets, boolean allowSelf,
                                             boolean ignoreDistance, boolean multiShunshou) {
        // 严颜【拒战】：本回合不能再使用牌指定被封锁的角色
        if (targets != null) {
            for (Integer s : targets) {
                Player t = g.playerAt(s);
                if (t != null && !YanYanSkills.canUseCardOn(g, p, t)) {
                    throw new IllegalArgumentException("【拒战】你本回合不能再对【"
                            + t.getName() + "】使用牌");
                }
            }
        }
        if (multiShunshou && type == CardType.SHUNSHOU) {
            if (targets == null || targets.isEmpty()) {
                throw new IllegalArgumentException("顺手牵羊至少需要指定 1 个目标");
            }
            for (Integer s : targets) {
                Player t = g.playerAt(s);
                if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
                if (t.getSeat() == p.getSeat()) {
                    throw new IllegalArgumentException("不能对自己使用顺手牵羊");
                }
                if (t.hasSkill(Skill.QIANXUN)) {
                    throw new IllegalArgumentException("【谦逊】" + t.getName()
                            + " 不能成为【顺手牵羊】的目标");
                }
                if (!ignoreDistance && EngineUtils.distance(g, p, t) > 1
                        && !p.hasSkill(Skill.QICAI)
                        && !(p.hasSkill(Skill.BEIFEN) && p.isBeifenFree())) {
                    throw new IllegalArgumentException("顺手牵羊只能对距离 1 以内的玩家使用");
                }
                if (t.getHand().isEmpty() && t.getAllEquips().isEmpty()
                        && t.getJudges().isEmpty()) {
                    throw new IllegalArgumentException("目标没有可拿的牌");
                }
            }
            return;
        }
        switch (type) {
            case GUOHE, SHUNSHOU, JUEDOU, LEIBU, BINGLIANG, HUOGONG -> {
                if (targets == null || targets.size() != 1) {
                    throw new IllegalArgumentException(type.getCn() + " 需要指定 1 个目标");
                }
                Player t = g.playerAt(targets.get(0));
                if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
                if (t.getSeat() == p.getSeat() && !(allowSelf && type == CardType.LEIBU)) {
                    throw new IllegalArgumentException("不能对自己使用" + type.getCn());
                }
                // 张绣【雄乱】：判定区已废除，不能再被放置延时锦囊
                if (t.isJudgeDisabled()
                        && (type == CardType.LEIBU || type == CardType.BINGLIANG)) {
                    throw new IllegalArgumentException("【" + t.getName()
                            + "】的判定区已废除，不能成为【" + type.getCn() + "】的目标");
                }
                // 陆逊【谦逊】（锁定技）：不能成为【顺手牵羊】和【乐不思蜀】的目标
                if ((type == CardType.SHUNSHOU || type == CardType.LEIBU)
                        && t.hasSkill(Skill.QIANXUN)) {
                    throw new IllegalArgumentException("【谦逊】" + t.getName()
                            + " 不能成为【" + type.getCn() + "】的目标");
                }
                // 黄月英【奇才】：使用锦囊牌无距离限制
                // 刘焉【立牧】：判定区有牌时，对攻击范围内的其他角色使用牌没有距离限制
                boolean limuFree = p.hasSkill(Skill.LIMU) && !p.getJudges().isEmpty()
                        && EngineUtils.inAttackRange(g, p, t);
                boolean noDistance = p.hasSkill(Skill.QICAI)
                        || (p.hasSkill(Skill.BEIFEN) && p.isBeifenFree()) || limuFree
                        // 徐晃【断粮】：目标手牌数 ≥ 你的手牌数时，对其使用【兵粮寸断】无距离限制
                        || (type == CardType.BINGLIANG
                            && ThreeGeneralsSkills.duanliangNoDistance(p, t));
                if (type == CardType.SHUNSHOU && EngineUtils.distance(g, p, t) > 1 && !noDistance) {
                    throw new IllegalArgumentException("顺手牵羊只能对距离 1 以内的玩家使用");
                }
                // 兵粮寸断：距离 1 以内；乐不思蜀无距离限制（原版规则）
                if (type == CardType.BINGLIANG && EngineUtils.distance(g, p, t) > 1 && !noDistance) {
                    throw new IllegalArgumentException("兵粮寸断只能对距离 1 以内的角色使用");
                }
                if (t.getJudges().stream().anyMatch(c -> c.getShowType() == type)) {
                    throw new IllegalArgumentException("目标判定区已有同名牌");
                }
                if ((type == CardType.GUOHE || type == CardType.SHUNSHOU) && t.getHand().isEmpty()
                        && t.getAllEquips().isEmpty() && t.getJudges().isEmpty()) {
                    throw new IllegalArgumentException(type == CardType.GUOHE
                            ? "目标没有可拆的牌" : "目标没有可拿的牌");
                }
                if (type == CardType.JUEDOU && t.hasSkill(Skill.KONGCHENG)
                        && t.getHand().isEmpty()) {
                    throw new IllegalArgumentException("【" + t.getName() + "】空城：没有手牌不能被决斗");
                }
                if (type == CardType.HUOGONG && t.getHand().isEmpty()) {
                    throw new IllegalArgumentException("【火攻】只能对有手牌的角色使用");
                }
            }
            case JIEDA -> {
                if (targets == null || targets.size() != 2) {
                    throw new IllegalArgumentException("借刀杀人需要指定 2 名角色：先选持刀者，再选被【杀】的目标");
                }
                Player holder = g.playerAt(targets.get(0));
                Player victim = g.playerAt(targets.get(1));
                if (holder == null || !holder.isAlive() || victim == null || !victim.isAlive()) {
                    throw new IllegalArgumentException("目标不存在");
                }
                if (holder.getSeat() == p.getSeat()) {
                    throw new IllegalArgumentException("不能对自己使用借刀杀人");
                }
                if (holder.getSeat() == victim.getSeat()) {
                    throw new IllegalArgumentException("持刀者与被【杀】的目标不能是同一名角色");
                }
                if (holder.getWeapon() == null) {
                    throw new IllegalArgumentException("【" + holder.getName()
                            + "】装备区里没有武器牌，不能成为借刀杀人的目标");
                }
                if (!EngineUtils.inAttackRange(g, holder, victim)
                        && !(holder.hasSkill(Skill.BEIFEN) && holder.isBeifenFree())) {
                    throw new IllegalArgumentException("【" + victim.getName() + "】不在【"
                            + holder.getName() + "】的攻击范围内（距离 "
                            + EngineUtils.distance(g, holder, victim) + "，武器范围 "
                            + holder.getWeaponRange() + "）");
                }
                if (victim.hasSkill(Skill.KONGCHENG) && victim.getHand().isEmpty()) {
                    throw new IllegalArgumentException("【" + victim.getName()
                            + "】空城：没有手牌，不能成为【杀】的目标");
                }
                if (EngineUtils.cannotBeShaTarget(victim)) {
                    throw new IllegalArgumentException("【" + victim.getName()
                            + "】不悔：不能成为【杀】的目标");
                }
            }
            case TIEXUO -> {
                if (targets == null || targets.isEmpty() || targets.size() > 2) {
                    throw new IllegalArgumentException("铁索连环需要指定 1-2 名角色");
                }
                if (targets.size() == 2 && targets.get(0).equals(targets.get(1))) {
                    throw new IllegalArgumentException("不能重复指定同一名角色");
                }
                for (Integer s : targets) {
                    Player t = g.playerAt(s);
                    if (t == null || !t.isAlive()) throw new IllegalArgumentException("目标不存在");
                }
            }
            case SHANDIAN -> {
                if (p.isJudgeDisabled()) {
                    throw new IllegalArgumentException("【雄乱】：你的判定区已废除，不能再使用【闪电】");
                }
                if (p.getJudges().stream().anyMatch(c -> c.getType() == CardType.SHANDIAN)) {
                    throw new IllegalArgumentException("判定区已有闪电");
                }
            }
            case DASHANDIAN -> {
                if (p.isJudgeDisabled()) {
                    throw new IllegalArgumentException("【雄乱】：你的判定区已废除，不能再使用【大闪电】");
                }
                if (p.getJudges().stream().anyMatch(c -> c.getShowType() == CardType.DASHANDIAN)) {
                    throw new IllegalArgumentException("判定区已有大闪电");
                }
            }
            default -> { }
        }
    }

    // ---------- 无懈可击 ----------

    static void beginNullifyRound(Game g, NullifyState ns, int fromSeat) {
        ns.setQueue(aliveSeatsFrom(g, fromSeat));
        nextNullifySeat(g, ns);
    }

    /**
     * 延时锦囊在判定阶段生效前开一轮无懈询问：
     * 有人打无懈且没有被顶回来，就整张抵消（不进判定）；否则正常判定。
     */
    static void startDelayedNullify(Game g, Player owner, Card card, List<Card> remaining) {
        NullifyState ns = new NullifyState();
        ns.setCardType(card.getShowType());
        ns.setCard(card);
        ns.setUserSeat(owner.getSeat());
        ns.setTargets(new ArrayList<>(List.of(owner.getSeat())));
        ns.setLevel(0);
        ns.setJudgeDelayed(true);
        ns.setJudgeOwnerSeat(owner.getSeat());
        ns.setRemaining(new ArrayList<>(remaining));
        g.setNullify(ns);
        g.setPending(null);
        g.log("【" + card.getShowType().getCn() + "】生效前，询问是否使用【无懈可击】");
        beginNullifyRound(g, ns, owner.getSeat());
        g.touch();
    }

    /** 延时锦囊的无懈询问结果：抵消则不判定，否则照常判定并继续后面的牌 */
    static void resolveDelayedNullify(Game g, NullifyState ns) {
        Player owner = g.playerAt(ns.getJudgeOwnerSeat());
        if (owner == null || !owner.isAlive()) {
            if (ns.getCard() != null) toDiscard(g, ns.getCard());
            return;
        }
        if (ns.getLevel() % 2 == 1) {
            toDiscard(g, ns.getCard());
            g.log("✨ 【" + ns.getCardType().getCn() + "】被【无懈可击】抵消，不再判定");
            judgeLoop(g, owner, ns.getRemaining());
            return;
        }
        judgeOne(g, owner, ns.getCard(), ns.getRemaining());
    }

    static void nextNullifySeat(Game g, NullifyState ns) {
        while (!ns.getQueue().isEmpty()) {
            int seat = ns.getQueue().remove(0);
            // 不能无懈自己刚打出的那张无懈，没有意义
            if (seat == ns.getLastNullifier()) continue;
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive()) continue;
            // 粮（木牛流马下的牌）也能当手牌打出无懈可击；曹仁【解围】还能用装备区的牌
            List<Integer> ids = p.getUsableCards().stream()
                    .filter(c -> !(p.hasSkill(Skill.WUSHEN) && c.getSuit() == Suit.HEART))
                    .filter(c -> c.getType() == CardType.WUXIE
                            || (p.hasSkill(Skill.LONGHUN) && c.getSuit() == Suit.SPADE)
                            || (p.hasSkill(Skill.KANPO) && !c.isRed()))
                    .map(Card::getId).collect(Collectors.toList());
            if (p.hasSkill(Skill.JIEWEI)) {
                p.getAllEquips().forEach(c -> ids.add(c.getId()));
            }
            if (ids.isEmpty()) continue;

            Pending pd = new Pending();
            pd.setType(Pending.Type.NULLIFY);
            pd.setSeat(seat);
            pd.setSourceSeat(ns.getUserSeat());
            pd.setOptions(ids);
            pd.setPrompt(nullifyPrompt(g, ns));
            g.setPending(pd);
            g.touch();
            return;
        }
        resolveNullify(g, ns);
    }

    /** 询问文案：分清「抵消锦囊」和「抵消对手那张无懈可击」，避免看不出这是一条可以来回顶的链 */
    static String nullifyPrompt(Game g, NullifyState ns) {
        String trick = ns.getCardType().getCn();
        if (ns.getLevel() == 0) {
            return "是否对【" + trick + "】使用【无懈可击】？";
        }
        Player last = g.playerAt(ns.getLastNullifier());
        String who = last == null ? "上一张" : "【" + last.getName() + "】的";
        if (ns.getLevel() % 2 == 1) {
            return who + "【无懈可击】已经把【" + trick + "】抵消了，"
                    + "再打一张【无懈可击】可以让【" + trick + "】重新生效（当前第 " + ns.getLevel() + " 张）";
        }
        return who + "【无懈可击】抵消了上一张【无懈可击】，【" + trick + "】即将生效，"
                + "可再打一张【无懈可击】把它抵消（当前第 " + ns.getLevel() + " 张）";
    }

    static void resolveNullify(Game g, NullifyState ns) {
        g.setNullify(null);
        g.setPending(null);
        if (ns.isJudgeDelayed()) {
            resolveDelayedNullify(g, ns);
            g.touch();
            return;
        }
        if (ns.getLevel() % 2 == 1) {
            if (ns.getCard() != null
                    && ns.getCardType().getCategory() == CardType.Category.DELAYED) {
                toDiscard(g, ns.getCard());
            }
            g.log("✨ 【" + ns.getCardType().getCn() + "】被【无懈可击】抵消");
            if (ns.getCardType() == CardType.NANMAN) {
                SkillEngine.juxiangTake(g, ns.getUserSeat(), ns.getCard());
            }
            ShiDengAiSkills.finishJixiIfDone(g);
            g.touch();
            return;
        }
        resolveTrick(g, ns.getUserSeat(), ns.getCardType(), ns.getTargets(), ns.getCard());
        ShiDengAiSkills.finishJixiIfDone(g);
        g.touch();
    }

    static void resolveTrick(Game g, int userSeat, CardType type,
                                     List<Integer> targets, Card card) {
        Player p = g.playerAt(userSeat);
        if (p == null) return;
        switch (type) {
            case GUOHE -> doGuohe(g, p, targets, false, card);
            case SHUNSHOU -> doGuohe(g, p, targets, true, card);
            case WUZHONG -> {
                g.log("无中生有：摸 2 张牌");
                drawCards(g, p, 2);
            }
            case JUEDOU -> doJuedou(g, p, card, targets);
            case NANMAN -> doGroupSha(g, p, card);
            case WANJIAN -> doGroupShan(g, p, card);
            case TAOYUAN -> {
                g.log("桃园结义：所有角色回复 1 点体力");
                for (Player t : g.getPlayers()) {
                    if (!t.isAlive() || !t.isWounded()) continue;
                    if (!YanYanSkills.canUseCardOn(g, p, t)) continue;
                    if (t.isDuanmaiActive()) {
                        g.log("【断脉】" + t.getName() + " 本回合不能成为【桃园结义】的目标，不回复体力");
                        continue;
                    }
                    t.setHp(t.getHp() + 1);
                }
            }
            case WUGU -> startWugu(g, p);
            case LEIBU, BINGLIANG, SHANDIAN, DASHANDIAN -> doDelayed(g, p, card, type, targets);
            case HUOGONG -> doHuogong(g, p, card, targets);
            case TIEXUO -> doTieSuo(g, p, targets);
            case JIEDA -> doJiedao(g, p, targets);
            default -> { }
        }
        ShiDengAiSkills.finishJixiIfDone(g);
        if (g.getPending() == null) ZuXunCaiSkills.onTrickUsed(g, p, card);
    }

    /**
     * 五谷丰登：亮出与存活人数相同数量的牌，使用者先选 1 张，
     * 其余存活角色按座位顺序（从使用者的下家开始）依次各选 1 张。
     */
    static void startWugu(Game g, Player user) {
        int alive = (int) g.getPlayers().stream().filter(Player::isAlive).count();
        List<Card> revealed = new ArrayList<>();
        for (int i = 0; i < alive; i++) {
            revealed.add(drawOne(g));
        }
        g.setWuguCards(revealed);
        List<Integer> queue = new ArrayList<>();
        queue.add(user.getSeat());
        for (int step = 1; step < g.getPlayers().size(); step++) {
            int seat = (user.getSeat() + step) % g.getPlayers().size();
            Player p = g.playerAt(seat);
            if (p != null && p.isAlive() && YanYanSkills.canUseCardOn(g, user, p)) queue.add(seat);
        }
        g.setWuguQueue(queue);
        g.log("五谷丰登：亮出 " + revealed.size() + " 张牌，由【" + user.getName()
                + "】先选，其余角色按座位顺序各选 1 张");
        askWuguPick(g);
    }

    /** 依次询问下一个还没选牌的角色；都选完了就把剩下的牌置入弃牌堆 */
    static void askWuguPick(Game g) {
        List<Card> cards = g.getWuguCards();
        List<Integer> queue = g.getWuguQueue();
        if (cards.isEmpty()) {
            queue.clear();
            g.setPending(null);
            g.touch();
            return;
        }
        while (!queue.isEmpty()) {
            int seat = queue.get(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive()) {
                queue.remove(0);
                continue;
            }
            Pending pd = new Pending();
            pd.setType(Pending.Type.WUGU_PICK);
            pd.setSeat(seat);
            pd.setOptions(cards.stream().map(Card::getId).collect(Collectors.toList()));
            pd.setRevealedCards(new ArrayList<>(cards));
            pd.setPrompt("【五谷丰登】：从亮出的 " + cards.size() + " 张牌中选择 1 张");
            g.setPending(pd);
            g.touch();
            return;
        }
        for (Card c : cards) toDiscard(g, c);
        g.setWuguCards(new ArrayList<>());
        g.setPending(null);
        g.touch();
    }

    /** 五谷丰登选牌：从亮出的牌里取走一张进手牌，然后继续问下一个人 */
    static void pickWugu(Game g, int seat, int cardId, Pending pd) {
        if (pd.getSeat() != seat) throw new IllegalArgumentException("还没轮到你选牌");
        Card c = g.getWuguCards().stream()
                .filter(x -> x.getId() == cardId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("这张牌不在亮出的牌里"));
        Player p = g.playerAt(seat);
        if (p == null) {
            g.setPending(null);
            return;
        }
        g.getWuguCards().remove(c);
        if (!g.getWuguQueue().isEmpty() && g.getWuguQueue().get(0) == seat) {
            g.getWuguQueue().remove(0);
        }
        p.getHand().add(c);
        g.setPending(null);
        g.log("【五谷丰登】" + p.getName() + " 拿走 " + c.getType().getCn() + "（" + c.getLabel() + "）");
        askWuguPick(g);
    }

    /**
     * 借刀杀人：持刀者需对你指定的另一名角色使用一张【杀】，否则把装备区里的武器交给你。
     * 借来的杀由持刀者打出，伤害来源、武器特效（青龙偃月刀、贯石斧、麒麟弓等）都按持刀者结算。
     */
    static void doJiedao(Game g, Player p, List<Integer> targets) {
        Player holder = g.playerAt(targets.get(0));
        Player victim = g.playerAt(targets.get(1));
        if (holder == null || !holder.isAlive() || holder.getWeapon() == null) {
            g.log("【借刀杀人】结算时持刀者已没有武器，效果结束");
            return;
        }
        if (victim == null || !victim.isAlive()) {
            g.log("【借刀杀人】结算时被【杀】的目标已阵亡，效果结束");
            return;
        }
        List<Integer> shaIds = respOptions(g, holder, CardType.SHA);
        Pending pd = new Pending();
        pd.setType(Pending.Type.JIEDA);
        pd.setSeat(holder.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(victim.getSeat());
        pd.setOptions(shaIds);
        pd.setPrompt("【" + p.getName() + "】对你使用【借刀杀人】：请对【" + victim.getName()
                + "】使用一张【杀】，否则将武器【" + holder.getWeapon().getType().getCn()
                + "】交给【" + p.getName() + "】");
        g.setPending(pd);
        g.touch();
    }

    /**
     * 铁索连环：横置或重置 1-2 名角色的武将牌（无距离限制，可指定自己）。
     * 横置状态本身不产生任何效果，只有受到属性伤害时才在横置角色之间传导。
     */
    static void doTieSuo(Game g, Player p, List<Integer> targets) {
        for (Integer seat : targets) {
            Player t = g.playerAt(seat);
            if (t == null || !t.isAlive()) continue;
            t.setChained(!t.isChained());
            if (t.isChained()) {
                g.log("🔗 【" + t.getName() + "】被【铁索连环】横置");
            } else {
                g.log("🔗 【" + t.getName() + "】的连环状态被重置");
            }
        }
    }

    /**
     * 重铸：出牌阶段弃置一张【铁索连环】并摸一张牌，不算使用牌、不占出杀次数。
     */
    static void recast(Game g, int seat, Integer cardId) {
        recastInternal(g, seat, cardId);
        juejingSettle(g);
    }

    static void recastInternal(Game g, int seat, Integer cardId) {
        requirePlaying(g);
        if (g.getPending() != null) throw new IllegalArgumentException("请先完成当前响应");
        if (g.getNullify() != null) throw new IllegalArgumentException("锦囊结算中，请先完成无懈可击询问");
        if (g.getCurrent() != seat) throw new IllegalArgumentException("还没轮到你");
        if (g.getPhase() != Phase.PLAY) throw new IllegalArgumentException("当前不是出牌阶段");
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        Card card = findInHand(p, cardId);
        if (card.getType() != CardType.TIEXUO) {
            throw new IllegalArgumentException("只有【铁索连环】可以重铸");
        }
        p.getHand().removeIf(c -> c.getId() == card.getId());
        toDiscard(g, card);
        g.log("【" + p.getName() + "】重铸 【铁索连环】" + card.getLabel() + "，摸 1 张牌");
        drawCards(g, p, 1);
        g.touch();
    }

    /**
     * 火攻：目标先展示一张手牌，使用者可弃一张同花色手牌对其造成 1 点火焰伤害。
     * 展示的牌仍留在目标手中，不弃置。
     */
    static void doHuogong(Game g, Player p, Card card, List<Integer> targets) {
        Player t = g.playerAt(targets.get(0));
        if (t == null || !t.isAlive()) return;
        if (t.getHand().isEmpty()) {
            g.log("但目标没有手牌，【火攻】无效");
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.HUOGONG_SHOW);
        pd.setSeat(t.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setTargetSeat(t.getSeat());
        pd.setCauseCard(card);
        pd.setOptions(t.getHand().stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt("【" + p.getName() + "】对你使用【火攻】，请展示一张手牌");
        g.setPending(pd);
        g.log("【火攻】等待【" + t.getName() + "】展示一张手牌");
    }

    static void doGuohe(Game g, Player p, List<Integer> targets, boolean steal, Card card) {
        if (targets == null || targets.isEmpty()) return;
        List<Integer> seats = new ArrayList<>(new LinkedHashSet<>(targets));
        if (seats.size() > 1) {
            int first = seats.remove(0);
            g.setShunshouCtx(new ShunshouCtx(p.getSeat(), card, seats));
            doGuoheOne(g, p, first, steal, card);
        } else {
            g.setShunshouCtx(null);
            doGuoheOne(g, p, seats.get(0), steal, card);
        }
    }

    /** 处理【顺手牵羊 / 过河拆桥】的一个目标；多目标时由 ShunshouCtx 续跑。 */
    private static void doGuoheOne(Game g, Player p, int targetSeat,
                                   boolean steal, Card card) {
        Player target = g.playerAt(targetSeat);
        if (target == null || !target.isAlive()) {
            nextShunshou(g);
            return;
        }
        if (target.getHand().isEmpty() && target.getAllEquips().isEmpty()
                && target.getJudges().isEmpty()) {
            g.log("但对方没有可拿的牌");
            nextShunshou(g);
            return;
        }
        // 目标只有手牌时没得挑，直接随机拿一张；有明牌（装备 / 判定）才让使用者选择
        List<Card> visible = new ArrayList<>(target.getAllEquips());
        visible.addAll(target.getJudges());
        if (visible.isEmpty()) {
            settleGuohe(g, p, target, takeHandRandom(target), steal, true);
            nextShunshou(g);
            return;
        }
        Pending pd = new Pending();
        pd.setType(Pending.Type.PICK_CARD);
        pd.setSeat(p.getSeat());
        pd.setSourceSeat(target.getSeat());
        pd.setSourceCard(card);
        pd.setNeed(steal ? 1 : 0);
        pd.setOptions(visible.stream().map(Card::getId).collect(Collectors.toList()));
        pd.setPrompt(steal
                ? "【顺手牵羊】请选择要获得【" + target.getName() + "】的哪张牌"
                : "【过河拆桥】请选择要弃置【" + target.getName() + "】的哪张牌");
        g.setPending(pd);
    }

    /** 多目标【顺手牵羊】继续处理下一个目标。 */
    static void nextShunshou(Game g) {
        ShunshouCtx ctx = g.getShunshouCtx();
        if (ctx == null) return;
        Player p = g.playerAt(ctx.getUserSeat());
        if (p == null || !p.isAlive()) {
            g.setShunshouCtx(null);
            return;
        }
        while (ctx.getRest() != null && !ctx.getRest().isEmpty()) {
            int seat = ctx.getRest().remove(0);
            Player target = g.playerAt(seat);
            if (target == null || !target.isAlive()) continue;
            doGuoheOne(g, p, seat, true, ctx.getCard());
            return;
        }
        g.setShunshouCtx(null);
    }

    /** 选牌结算：cardId = -1 表示从手牌随机拿一张，否则取指定的装备 / 判定牌 */
    static void pickCard(Game g, int seat, int cardId) {
        pickCardInternal(g, seat, cardId);
        juejingSettle(g);
    }

    static void pickCardInternal(Game g, int seat, int cardId) {
        Pending pd = g.getPending();
        if (pd == null) {
            throw new IllegalArgumentException("现在不需要选牌");
        }
        if (pd.getType() == Pending.Type.WUGU_PICK) {
            pickWugu(g, seat, cardId, pd);
            return;
        }
        if (pd.getType() != Pending.Type.PICK_CARD) {
            throw new IllegalArgumentException("现在不需要选牌");
        }
        if (pd.getSeat() != seat) throw new IllegalArgumentException("还没轮到你选牌");
        Player p = g.playerAt(seat);
        Player target = g.playerAt(pd.getSourceSeat());
        if (p == null || target == null) {
            g.setPending(null);
            return;
        }
        boolean steal = pd.getNeed() == 1;
        boolean juzhan = pd.getPrompt() != null && pd.getPrompt().startsWith("【拒战】");
        Card taken;
        boolean fromHand = cardId == -1;
        if (fromHand) {
            taken = takeHandRandom(target);
        } else {
            if (!pd.getOptions().contains(cardId)) {
                throw new IllegalArgumentException("这张牌不在可选的范围内");
            }
            taken = takeVisibleCard(g, target, cardId);
        }
        g.setPending(null);
        if (taken == null) {
            g.log("但对方没有可拿的牌");
            if (juzhan) {
                YanYanSkills.finishYinPick(g, p, pd);
            } else {
                g.touch();
            }
            return;
        }
        String action = pd.getPrompt() != null && pd.getPrompt().startsWith("【挑衅】")
                ? "挑衅" : "过河拆桥";
        settleGuohe(g, p, target, taken, steal, fromHand, action);
        if (juzhan) {
            YanYanSkills.finishYinPick(g, p, pd);
            return;
        }
        nextShunshou(g);
        ShiDengAiSkills.finishJixiIfDone(g);
        g.touch();
    }

    /** 拿走 / 弃置一张牌的收尾（顺手牵羊进使用者手牌，过河拆桥进弃牌堆） */
    static void settleGuohe(Game g, Player p, Player target, Card taken, boolean steal,
                            boolean fromHand) {
        settleGuohe(g, p, target, taken, steal, fromHand, "过河拆桥");
    }

    static void settleGuohe(Game g, Player p, Player target, Card taken, boolean steal,
                            boolean fromHand, String action) {
        if (taken == null) {
            g.log("但对方没有可拿的牌");
            return;
        }
        if (fromHand) {
            SkillEngine.fenjiTrigger(g, target, p, steal ? "获得" : "弃置");
        }
        if (steal) {
            // 判定区的牌可能是「方块牌当乐不思蜀」这类转化牌，拿到手里要还原成原牌
            taken.setAsType(null);
            p.getHand().add(taken);
            g.log("顺手牵羊：获得【" + target.getName() + "】的 " + taken.getType().getCn());
        } else {
            toDiscard(g, taken);
            g.log(action + "：弃置【" + target.getName() + "】的 "
                    + taken.getType().getCn() + "（" + taken.getLabel() + "）");
        }
    }

    static Card takeHandRandom(Player target) {
        if (target.getHand().isEmpty()) return null;
        return target.getHand().remove(RND.nextInt(target.getHand().size()));
    }

    /** 从目标的装备 / 判定区取走指定牌（按 id），并清理对应槽位 */
    static Card takeVisibleCard(Game g, Player target, int cardId) {
        Card c = target.getAllEquips().stream()
                .filter(x -> x.getId() == cardId).findFirst().orElse(null);
        if (c != null) {
            boolean treasureGone = target.getTreasure() != null
                    && target.getTreasure().getId() == cardId;
            if (target.getWeapon() != null && target.getWeapon().getId() == cardId) target.setWeapon(null);
            else if (target.getArmor() != null && target.getArmor().getId() == cardId) target.setArmor(null);
            else if (target.getPlusHorse() != null && target.getPlusHorse().getId() == cardId) target.setPlusHorse(null);
            else if (target.getMinusHorse() != null && target.getMinusHorse().getId() == cardId) target.setMinusHorse(null);
            else if (treasureGone) target.setTreasure(null);
            // 宝物离开装备区：它下面的粮不再有人保管，全部进弃牌堆
            if (treasureGone && !target.getLiang().isEmpty()) {
                List<Card> dump = new ArrayList<>(target.getLiang());
                target.getLiang().clear();
                dump.forEach(x -> toDiscard(g, x));
                g.log("【" + target.getName() + "】的宝物被拿走，"
                        + dump.size() + " 张粮随之进入弃牌堆：" + cardList(dump));
            }
            onLoseEquip(g, target, c);
            return c;
        }
        for (int i = 0; i < target.getJudges().size(); i++) {
            if (target.getJudges().get(i).getId() == cardId) {
                return target.getJudges().remove(i);
            }
        }
        return null;
    }

    static void doJuedou(Game g, Player p, Card card, List<Integer> targets) {
        Player target = g.playerAt(targets.get(0));
        if (target == null || !target.isAlive()) return;
        // 孙策【激昂】：使用 / 成为【决斗】目标后摸 1 张
        if (p.hasSkill(Skill.JIANG)) SunCeSkills.jiangOnUse(g, p);
        if (target.hasSkill(Skill.JIANG)) SunCeSkills.jiangOnTarget(g, target, "【决斗】");
        List<Integer> shaIds = respOptions(g, target, CardType.SHA);
        Pending pd = new Pending();
        pd.setType(Pending.Type.JUEDOU);
        pd.setSeat(target.getSeat());
        pd.setSourceSeat(p.getSeat());
        pd.setSourceCard(card);
        pd.setOptions(shaIds);
        // 无双：只要有一方有【无双】，双方每次响应都要连续打出 2 张【杀】
        if (p.hasSkill(Skill.WUSHUANG) || target.hasSkill(Skill.WUSHUANG)) {
            pd.setRespEach(2);
            pd.setRespLeft(2);
        }
        pd.setPrompt("【" + p.getName() + "】对你使用【决斗】"
                + (pd.getRespEach() > 1 ? "（【无双】：每次需连续打出 2 张【杀】）" : "")
                + "，请出【杀】或受到 1 点伤害");
        g.setPending(pd);
    }

    static void doGroupSha(Game g, Player p, Card card) {
        List<Integer> queue = YanYanSkills.filterBlocked(g, p, otherAliveSeats(g, p.getSeat()));
        if (queue.isEmpty()) return;
        SkillEngine.startQueue(g, Pending.Type.SHA_RESP, queue, p.getSeat(), card,
                "南蛮入侵：请出【杀】或受到 1 点伤害");
    }

    static void doGroupShan(Game g, Player p, Card card) {
        List<Integer> queue = YanYanSkills.filterBlocked(g, p, otherAliveSeats(g, p.getSeat()));
        if (queue.isEmpty()) return;
        SkillEngine.startQueue(g, Pending.Type.SHAN_RESP, queue, p.getSeat(), card,
                "万箭齐发：请出【闪】或受到 1 点伤害");
    }

    static void doDelayed(Game g, Player p, Card card, CardType type,
                                  List<Integer> targets) {
        if (card == null) {
            int id = 9000 + g.getCardSeq();
            g.setCardSeq(g.getCardSeq() + 1);
            card = new Card(id, Suit.SPADE, 1, type);
        }
        if (card.getType() != type) card.setAsType(type);   // 国色：方块牌当乐不思蜀
        if (type.isSelfDelayed()) {
            if (p.isJudgeDisabled()) {
                throw new IllegalArgumentException("【雄乱】：你的判定区已废除，不能放置延时锦囊");
            }
            p.getJudges().add(card);
            g.log(type.getCn() + "进入【" + p.getName() + "】的判定区");
        } else {
            Player target = g.playerAt(targets.get(0));
            if (target == null) {
                toDiscard(g, card);
                return;
            }
            target.getJudges().add(card);
            g.log(type.getCn() + "进入【" + target.getName() + "】的判定区");
        }
    }

}
