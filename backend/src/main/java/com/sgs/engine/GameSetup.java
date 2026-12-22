package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.PlayEngine.*;

/**
 * 建房后的初始化：身份 / 候选分配、选将、正式发牌、开局换牌与七星起始选牌。
 */
final class GameSetup {

    private GameSetup() {}


    /** 直接开局：自动为每人选中第一个候选武将（供内部/测试使用） */
    static void startGame(Game g) {
        prepareGame(g);
        int i = 0;
        for (Player p : g.getPlayers()) {
            String general = g.isFreeMode()
                    ? ALL_GENERALS.get(i % ALL_GENERALS.size())
                    : p.getCandidates().get(0);
            i++;
            pickGeneral(g, p.getPlayerId(), general);
        }
    }

    /** 进入选将阶段：分配身份、算体力上限、每人发 2 个候选武将（全局限不重复） */
    /** 斗地主：3 名玩家先都按【农民】发牌，叫分结束后再把地主改成【地主】 */
    private static List<Role> buildDouDizhuRoles(int n) {
        List<Role> roles = new ArrayList<>();
        for (int i = 0; i < n; i++) roles.add(Role.FARMER);
        return roles;
    }

    /** 斗地主：开始叫分（0 不叫 / 1 / 2 / 3 分，必须高于当前最高分，叫 3 分立即结束） */
    static void startBidding(Game g) {
        g.setBids(new int[g.getPlayers().size()]);
        g.setBidQueue(new ArrayList<>(aliveSeatsFrom(g, 0)));
        g.setBidHigh(0);
        g.setBidHighSeat(-1);
        g.setDizhuSeat(-1);
        g.setBaseScore(1);
        g.log("【叫分抢地主】3 人依次叫分：0 不叫 / 1 / 2 / 3 分（叫 3 分立即成为地主），"
                + "最高分者当地主，底分即叫分");
        askBid(g);
    }

    /** 逐个询问叫分；队列走完后确定地主 */
    static void askBid(Game g) {
        while (!g.getBidQueue().isEmpty()) {
            int seat = g.getBidQueue().remove(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive()) continue;
            List<Integer> options = new ArrayList<>();
            options.add(0);
            for (int s = g.getBidHigh() + 1; s <= 3; s++) options.add(s);
            Pending pd = new Pending();
            pd.setType(Pending.Type.DIZHU_BID);
            pd.setSeat(seat);
            pd.setSourceSeat(seat);
            pd.setNeed(1);
            pd.setMinNeed(1);
            pd.setMaxNeed(1);
            pd.setOptions(options);
            String high = g.getBidHighSeat() < 0 ? "尚无人叫分"
                    : "当前最高 " + g.getBidHigh() + " 分（" + nameOf(g, g.getBidHighSeat()) + "）";
            pd.setPrompt("【叫分抢地主】" + high + "，请叫分（0 不叫）：");
            g.setPending(pd);
            g.touch();
            return;
        }
        finishBidding(g);
    }

    /** 叫分：score=0 表示不叫 */
    static void bid(Game g, int seat, int score) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.DIZHU_BID || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是你的叫分回合");
        }
        if (!pd.getOptions().contains(score)) {
            throw new IllegalArgumentException("只能叫 " + pd.getOptions() + " 分");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");
        int[] bids = g.getBids();
        if (bids == null || bids.length < g.getPlayers().size()) {
            bids = new int[g.getPlayers().size()];
        }
        bids[seat] = score;
        g.setBids(bids);
        g.setPending(null);

        if (score > g.getBidHigh()) {
            g.setBidHigh(score);
            g.setBidHighSeat(seat);
            g.log("【叫分】" + p.getName() + " 叫 " + score + " 分");
        } else {
            g.log("【叫分】" + p.getName() + " 不叫");
        }

        if (score == 3) {
            finishBidding(g);
            g.touch();
            return;
        }
        askBid(g);
        g.touch();
    }

    /** 叫分结束：定地主、地主 +1 体力上限并多摸 1 张，然后进入首个回合 */
    static void finishBidding(Game g) {
        int dizhu = g.getBidHighSeat();
        int base = g.getBidHigh();
        if (dizhu < 0) {
            // 三人都不叫：随机指定地主，底分按 1 算（避免无限重发）
            List<Integer> alive = aliveSeatsFrom(g, 0);
            if (alive.isEmpty()) {
                g.setPending(null);
                g.touch();
                return;
            }
            dizhu = alive.get(RND.nextInt(alive.size()));
            base = 1;
            g.log("【叫分抢地主】三人都不叫，随机指定地主，底分按 1 分计算");
        }
        g.setDizhuSeat(dizhu);
        g.setBaseScore(Math.max(1, base));
        for (Player p : g.getPlayers()) {
            if (!p.isAlive()) continue;
            p.setRole(p.getSeat() == dizhu ? Role.LANDLORD : Role.FARMER);
        }
        Player lord = g.playerAt(dizhu);
        if (lord != null) {
            lord.setMaxHp(lord.getMaxHp() + 1);
            lord.setHp(lord.getHp() + 1);
            drawCards(g, lord, 1);
            // 地主专属场景技：飞扬 / 跋扈
            if (!lord.hasSkill(Skill.FEIYANG)) lord.getSkills().add(Skill.FEIYANG);
            if (!lord.hasSkill(Skill.BAYU)) lord.getSkills().add(Skill.BAYU);
            lord.setShaExtraLimit(1);
            g.log("【斗地主】" + lord.getName() + " 成为地主（" + g.getBaseScore()
                    + " 分场）：体力上限 +1、多摸 1 张牌，并获得【飞扬】【跋扈】，由地主先手");
        }
        g.setCurrent(dizhu);
        g.setRoundAnchorSeat(dizhu);
        g.setPending(null);
        finishGameStart(g);
    }

    private static String nameOf(Game g, int seat) {
        Player p = g.playerAt(seat);
        return p == null ? ("座位" + seat) : p.getName();
    }

    static void prepareGame(Game g) {
        int n = g.getPlayers().size();
        boolean dragonTiger = g.isDragonTiger();
        // 龙虎斗：1/4 号位【龙】、2/3 号位【虎】，座位固定不洗牌；身份局仍然全员洗牌
        // 斗地主：先全员按农民发牌，叫分结束后再把地主改成【地主】
        List<Role> roles = dragonTiger ? buildDragonTigerRoles()
                : g.isDouDizhu() ? buildDouDizhuRoles(n) : buildRoles(n);
        if (!dragonTiger) {
            Collections.shuffle(roles);
        }

        // 普通武将池全局限不重复：洗牌后按座位依次切分，每人 CANDIDATE_COUNT 个
        List<String> pool = new ArrayList<>(Arrays.asList(GENERALS));
        Collections.shuffle(pool);
        boolean free = g.isFreeMode();
        String poolMode = poolModeOf(g);

        for (int i = 0; i < n; i++) {
            Player p = g.getPlayers().get(i);
            p.setRole(roles.get(i));
            p.setGeneral(null);
            p.setSkill(null);
            p.setSkills(new ArrayList<>());
            p.setSkillUsed(false);
            p.setTiaoxinUsed(false);
            p.setZhijiUsed(false);
            p.getCandidates().clear();
            p.getCandidatesOld().clear();
            if (free) {
                // 自由模式：候选 = 全部 50 名武将，随便点一个即可（可与其他玩家重复），也就不需要重随
                p.getCandidates().addAll(ALL_GENERALS);
                p.setRerollLeft(0);
            } else if (POOL_GODS.equals(poolMode)) {
                // 诸神之战：每人独立从特殊概率武将（神 / 乐 / 界 / 妖）里等概率随机，不同玩家可能重复
                p.getCandidates().addAll(pickDistinct(RARE_GENERALS, CANDIDATE_COUNT, null));
                p.setRerollLeft(1);
            } else {
                // 经典 / 标准：普通池全局不重复切分；标准模式之后不再掷稀有概率
                for (int k = 0; k < CANDIDATE_COUNT; k++) {
                    p.getCandidates().add(pool.get(i * CANDIDATE_COUNT + k));
                }
                p.setRerollLeft(1);
            }
            p.setGeneralPicked(false);
            p.setMaxHp(p.getRole() == Role.LORD ? 5 : 4);
            p.setHp(p.getMaxHp());
            p.setAlive(true);
            p.getHand().clear();
            p.getJudges().clear();
            p.setWeapon(null);
            p.setArmor(null);
            p.setPlusHorse(null);
            p.setMinusHorse(null);
            p.setTreasure(null);
            p.getLiang().clear();
            p.setLiangUsed(false);
            p.setShaUsed(0);
            p.setSkipPlay(false);
            p.setSkipDraw(false);
            p.setSkipJudge(false);
            p.setSkipDiscard(false);
            p.setShensuSkipPlay(false);
            p.setFlipped(false);
            p.setChained(false);
            p.getStars().clear();
            p.setNightmareMarks(0);
            p.setYijiPending(0);
            p.getGanglieQueue().clear();
            g.getTianxiangQueue().clear();
            g.setTianxiangAsk(null);
            p.getLierenQueue().clear();
            p.setHujiaSeen(new ArrayList<>());
            p.setHandEmptied(false);
            p.setLianyingPending(0);
            p.setFireDamageBonus(0);
            p.setFireBonusOwnerSeat(-1);
            p.setNonThunderImmune(false);
            p.setFogOwnerSeat(-1);
            p.setKuangfengUsed(false);
            p.setDawuUsed(false);
            p.setLvxinHpDelta(null);
            p.setTianrenMarks(0);
            p.setJiufaNames(new java.util.LinkedHashSet<>());
            p.setJiufaPending(false);
            p.setHandLimitByMaxHp(false);
            p.setPingxiangUsed(false);
            p.setXiongmRound(0);
            p.setXiongmDamaged(false);
            p.setRuxianActive(false);
            p.setRuxianUsed(false);
            p.setLastUsedPoint(0);
            p.getPojunCards().clear();
            p.getChuangCards().clear();
            p.setDuanmaiUsedTurnKey(-1);
            p.setDuanmaiArmed(false);
            p.setDuanmaiActive(false);
            p.setXiongluanUsed(false);
            p.setXiongluanTargetSeat(-1);
            p.setXiongluanTargetRound(-1);
            p.setHandLockedBySeat(-1);
            p.setHandLockedRound(-1);
            p.setJudgeDisabled(false);
            p.setEquipDisabled(false);
            p.setQimouUsed(false);
            p.setQimouX(0);
            p.setQimouRound(-1);
        }
        g.getJiufaCards().clear();
        g.getPingxiangQueue().clear();
        g.setPingxiangDone(0);
        g.getXiongmQueue().clear();
        g.getMulliganQueue().clear();
        g.setRoundStartSeat(-1);
        g.setShensuActive(false);
        g.setShensuRemaining(0);
        g.setShensuTotal(0);
        g.setSkipTurnAfterJiewei(false);

        // 稀有武将（神将 / 乐将）各自独立 5%：每命中一位，顶替一名玩家（尽量不覆盖已有稀有武将）的一个候选位。
        // 多位稀有武将可以同时出现，甚至可以落在同一名玩家的三个候选位上。
        // 自由模式下稀有武将本来就都在候选里，不再掷概率。
        for (String rare : (free || !POOL_CLASSIC.equals(poolMode)) ? List.<String>of() : RARE_GENERALS) {
            double chance = RARE_CHANCES.getOrDefault(rare, SHEN_CHANCE);
            if (RND.nextDouble() >= chance) continue;
            List<int[]> slots = new ArrayList<>();
            for (int pi = 0; pi < g.getPlayers().size(); pi++) {
                List<String> cands = g.getPlayers().get(pi).getCandidates();
                for (int ci = 0; ci < cands.size(); ci++) {
                    if (!RARE_GENERALS.contains(cands.get(ci))) slots.add(new int[]{pi, ci});
                }
            }
            if (slots.isEmpty()) slots.add(new int[]{
                    RND.nextInt(n), RND.nextInt(CANDIDATE_COUNT)});
            int[] slot = slots.get(RND.nextInt(slots.size()));
            g.getPlayers().get(slot[0]).getCandidates().set(slot[1], rare);
        }

        g.getDeck().clear();
        g.getDiscard().clear();
        g.getInteractions().clear();
        g.setInteractionSeq(0);
        g.setArrows(null);
        g.setArrowSeq(0);
        g.getLastInteract().clear();
        g.getLogs().clear();
        g.setStatus(GameStatus.CHOOSING);
        g.setCurrent(0);
        // 选将阶段记作第 0 轮（前端显示为「准备阶段」），正式开局后从第 1 轮算起
        g.setRound(0);
        g.setRoundAnchorSeat(-1);
        g.setWinner(null);
        g.setPending(null);
        g.setResumePending(null);
        g.setNullify(null);
        g.setShaQueue(null);
        g.setJudgeResume(null);
        g.setJudgePendingCard(null);
        g.setLeijiState(null);
        g.getDyingQueue().clear();
        g.setWuguCards(new ArrayList<>());
        g.setWuguQueue(new ArrayList<>());
        g.getJingyuRounds().clear();
        g.getYaowuQueue().clear();
        g.getDuanmaiQueue().clear();
        g.getFenjiQueue().clear();
        g.getFenjiDrawQueue().clear();
        g.getQiangxiQueue().clear();
        g.getCongjianQueue().clear();
        g.getKuangguQueue().clear();
        g.setCongjianAwaitingNullify(false);
        g.setSurrender(null);
        g.setSurrenderSeq(0);
        g.getSurrenderCooldown().clear();
        g.getSurrenderDeathSeats().clear();
        g.log(free
                ? "开始选将【自由模式】：每人可从全部 " + ALL_GENERALS.size() + " 名武将中任选一个"
                : "开始选将【" + poolCn(poolModeOf(g)) + "】：每人从三个随机武将中三选一，还可以整组重随一次");
        g.touch();
    }

    /** 玩家三选一（重随后上一批也仍然可选）；全部选完后正式开局 */
    static void pickGeneral(Game g, String playerId, String general) {
        if (g.getStatus() != GameStatus.CHOOSING) {
            throw new IllegalArgumentException("当前不是选将阶段");
        }
        Player p = g.getPlayers().stream()
                .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
        Player lord = lordOf(g);
        // 身份局：主公先选，主公选定并展示后其他玩家才能开始选
        if (lord != null && lord != p && !lord.isGeneralPicked()) {
            throw new IllegalArgumentException("请等待主公先选择武将");
        }
        // 主公一旦公开选将、其他人已经开始选，就不能再改选，避免别人看到的武将又变
        if (lord == p && p.isGeneralPicked() && othersPicked(g, lord)
                && !java.util.Objects.equals(p.getGeneral(), general)) {
            throw new IllegalArgumentException("其他玩家已经开始选择，主公不能改选武将");
        }
        boolean free = g.isFreeMode();
        // 所有模式都允许在全部选完前反悔改选 / 取消重选
        if (free) {
            if (!ALL_GENERALS.contains(general)) {
                throw new IllegalArgumentException("没有这名武将：" + general);
            }
        } else if (!p.getCandidates().contains(general) && !p.getCandidatesOld().contains(general)) {
            throw new IllegalArgumentException("只能从自己的候选武将中选择");
        }
        p.setGeneral(general);
        p.setGender(genderOf(general));
        // 体力上限按标准版武将设定，主公 +1；董卓固定 8 血（其主公技已按 8 血设计）
        int maxHp = GeneralInfo.baseHp(general);
        if (p.getRole() == Role.LORD && !"董卓".equals(general)) maxHp += 1;
        p.setMaxHp(maxHp);
        p.setHp(p.getMaxHp());
        p.setSkills(new ArrayList<>(Skill.allOfGeneral(general)));
        p.setSkill(Skill.ofGeneral(general));
        // 左慈的主动技能来自亮出的化身牌，选将阶段先不显示主动技按钮
        if ("左慈".equals(general)) p.setSkill(null);
        p.setGeneralPicked(true);
        g.log("【" + p.getName() + "】选择了【" + general + "】");

        boolean all = g.getPlayers().stream()
                .filter(Player::isAlive)
                .allMatch(Player::isGeneralPicked);
        if (all) beginGame(g);
        g.touch();
    }

    /** 取消选将：清空已选武将，回到候选列表重新选择（仅选将阶段可用） */
    static void unpickGeneral(Game g, String playerId) {
        if (g.getStatus() != GameStatus.CHOOSING) {
            throw new IllegalArgumentException("当前不是选将阶段");
        }
        Player p = g.getPlayers().stream()
                .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
        if (!p.isGeneralPicked()) {
            throw new IllegalArgumentException("你还没有选择武将");
        }
        Player lord = lordOf(g);
        // 主公公开选将后，其他人可能已经据此选将；此时不允许主公取消重选
        if (p.getRole() == Role.LORD && othersPicked(g, p)) {
            throw new IllegalArgumentException("其他玩家已经开始选择，主公不能取消重选");
        }
        String old = p.getGeneral();
        p.setGeneral(null);
        p.setGender(null);
        p.setGeneralPicked(false);
        p.setSkills(new ArrayList<>());
        p.setSkill(null);
        p.setHuashenCards(new ArrayList<>());
        p.setHuashenRevealed(null);
        p.setHuashenSkill(null);
        // 回到未选将时的默认体力，避免选将界面显示 0/0
        int base = p.getRole() == Role.LORD ? 5 : 4;
        p.setMaxHp(base);
        p.setHp(base);
        g.log("【" + p.getName() + "】取消了【" + old + "】，重新选择武将");
        g.touch();
    }

    /** 身份局的主公；龙虎斗 / 斗地主 / 2 人局没有主公，返回 null */
    private static Player lordOf(Game g) {
        return g.getPlayers().stream()
                .filter(x -> x.getRole() == Role.LORD)
                .findFirst().orElse(null);
    }

    /** 除主公外是否已经有人选好武将 */
    private static boolean othersPicked(Game g, Player lord) {
        return g.getPlayers().stream()
                .anyMatch(x -> x != lord && x.isAlive() && x.isGeneralPicked());
    }

    /** 选将完成：先打乱位次，再发牌并进入主公回合（2 人局无主公则从打乱后的 1 号位开始） */
    static void beginGame(Game g) {
        long n = g.getPlayers().stream().filter(Player::isAlive).count();
        Player lord = g.getPlayers().stream()
                .filter(p -> p.getRole() == Role.LORD).findFirst().orElse(null);
        g.setDeck(CardLibrary.buildDeck());
        CardLibrary.shuffle(g.getDeck());
        g.getDiscard().clear();
        g.setStatus(GameStatus.PLAYING);
        g.setRound(1);
        // 位次打乱：座位顺序与加入房间的先后无关，正式开局才随机重排（日志归入第 1 轮）
        // 龙虎斗的座位固定（1/4 号位为龙、2/3 号位为虎），不能重排
        if (!g.isDragonTiger()) {
            shuffleSeats(g);
        }
        List<Integer> alive = aliveSeatsFrom(g, 0);
        g.setCurrent(lord != null ? lord.getSeat() : (alive.isEmpty() ? 0 : alive.get(0)));
        // 轮次锚点 = 开局首位行动的玩家（身份局即主公），再次轮到他才算下一轮
        g.setRoundAnchorSeat(g.getCurrent());
        g.setWinner(null);
        g.setPending(null);
        g.setResumePending(null);
        g.setNullify(null);
        g.setShaQueue(null);
        g.getDyingQueue().clear();

        for (Player p : g.getPlayers()) {
            if (!p.isAlive()) continue;
            int count = !g.isDouDizhu() && p.hasSkill(Skill.QIXING) ? 11 : 4;
            // 龙虎斗：4 号位（座位 3）最后出牌且两侧都是敌人，多给 1 张起手
            if (g.isDragonTiger() && !p.hasSkill(Skill.QIXING) && p.getSeat() == 3) {
                count = 5;
            }
            drawCards(g, p, count);
            if (count == 11) {
                g.log("【七星】" + p.getName() + " 起始共发 11 张牌，选择 4 张作为手牌");
            }
        }

        if (g.isDragonTiger()) {
            g.log("游戏开始：4 人【龙虎斗】，1/4 号位为【龙】、2/3 号位为【虎】；"
                    + "4 号位起手 5 张，1 号位首个摸牌阶段只摸 1 张");
        } else if (g.isDouDizhu()) {
            g.log("游戏开始：" + n + " 人【斗地主】");
        } else if (lord == null) {
            g.log("游戏开始：" + n + " 人局，忠臣与反贼单挑");
        } else {
            g.log("游戏开始：" + n + " 人局，主公【" + lord.getName() + "】");
        }

        // 控制台打印本局全部身份（开局复盘 / 调试用）
        StringBuilder roleLine = new StringBuilder("[身份] 房间 ").append(g.getRoomId()).append(" 开局：");
        for (Player p : g.getPlayers()) {
            if (!p.isAlive()) continue;
            roleLine.append("座位").append(p.getSeat()).append(' ').append(p.getName())
                    .append("（").append(p.getGeneral() == null ? "?" : p.getGeneral()).append('/')
                    .append(p.getRole() == null ? "?" : p.getRole().getCn()).append("） ");
        }
        System.out.println(roleLine.toString().trim());

        // 斗地主：先叫分抢地主（地主确定后 +1 体力上限、多摸 1 张，然后才开始第一回合）
        if (g.isDouDizhu()) {
            startBidding(g);
            g.touch();
            return;
        }

        // 开局换牌：先让每名角色决定是否把整副起始手牌换成等量随机新牌
        if (g.isMulliganEnabled()) {
            g.getMulliganQueue().clear();
            g.getMulliganQueue().addAll(aliveSeatsFrom(g, g.getCurrent()));
            g.log("开局换牌阶段：每人可选择是否将全部初始手牌换成等量随机新牌");
            askMulligan(g);
            g.touch();
            return;
        }
        finishGameStart(g);
        g.touch();
    }

    /** 开局换牌队列走到尽头后，处理依赖最终初始手牌的技能并正式开始 */
    static void finishGameStart(Game g) {
        // 势邓艾【屯田】：以最终起始手牌建立「失去非伤害牌」快照
        ShiDengAiSkills.initSnapshot(g);
        // 左慈【化身】：开局随机获得两张化身牌并亮出一张
        HuaShenSkills.init(g);
        // 神·张角【异兆】：建立起始牌张快照
        ZhangJiaoGodSkills.initSnapshot(g);
        // 族荀淑【八龙】：记录初始体力
        ZuXunShuSkills.init(g);
        // 乐·蔡文姬【霜笳】：初始手牌获得「胡笳」标记（不计入手牌上限，并给其他角色 +1 距离/张）
        for (Player p : g.getPlayers()) {
            if (!p.isAlive() || !p.hasSkill(Skill.SHANGJIA)) continue;
            for (Card c : p.getHand()) c.setHujia(true);
            p.setHujiaSeen(p.getHand().stream().filter(Card::isHujia).map(Card::getId)
                    .collect(Collectors.toList()));
            g.log("【霜笳】" + p.getName() + " 的 " + p.getHujiaCount()
                    + " 张初始手牌获得「胡笳」标记（不计入手牌上限，其他角色与其距离 +1/张，最多 +5）");
        }

        // 起始手牌中的【七星】：先让神·诸葛亮选 4 张，其余置为【星】
        Player qixing = g.getPlayers().stream()
                .filter(p -> p.isAlive() && !g.isDouDizhu() && p.hasSkill(Skill.QIXING)
                        && p.getHand().size() > 4)
                .findFirst().orElse(null);
        if (qixing != null) {
            Pending pd = new Pending();
            pd.setType(Pending.Type.QIXING_INIT);
            pd.setSeat(qixing.getSeat());
            pd.setNeed(4);
            pd.setMinNeed(4);
            pd.setMaxNeed(4);
            pd.setOptions(qixing.getHand().stream().map(Card::getId).collect(Collectors.toList()));
            pd.setPrompt("【七星】：从 11 张起始手牌中选择 4 张作为手牌，其余 "
                    + (qixing.getHand().size() - 4) + " 张置于武将牌旁成为【星】");
            g.setPending(pd);
        } else {
            beginTurn(g);
        }
        g.touch();
    }

    /** 每名玩家的候选武将数量 */
    static final int CANDIDATE_COUNT = 3;
    /** 武将池模式：经典（普通池 + 稀有按概率顶替） */
    public static final String POOL_CLASSIC = "CLASSIC";
    /** 武将池模式：标准（只有普通概率武将） */
    public static final String POOL_STANDARD = "STANDARD";
    /** 武将池模式：诸神之战（只有神 / 乐 / 界 / 妖等特殊概率武将） */
    public static final String POOL_GODS = "GODS";

    /** 归一化武将池模式：为空或无法识别时一律按经典处理 */
    static String poolModeOf(Game g) {
        String v = g == null ? null : g.getGeneralPool();
        if (POOL_STANDARD.equalsIgnoreCase(v)) return POOL_STANDARD;
        if (POOL_GODS.equalsIgnoreCase(v)) return POOL_GODS;
        return POOL_CLASSIC;
    }

    /** 武将池模式的中文名 */
    static String poolCn(String mode) {
        if (POOL_STANDARD.equals(mode)) return "标准";
        if (POOL_GODS.equals(mode)) return "诸神之战";
        return "经典";
    }

    /** 等概率取 k 个互不相同的武将，避开 exclude 里的；不够时自动放宽 */
    private static List<String> pickDistinct(List<String> src, int k, Collection<String> exclude) {
        List<String> cand = new ArrayList<>(src);
        if (exclude != null) cand.removeAll(exclude);
        if (cand.size() < k) cand = new ArrayList<>(src);
        Collections.shuffle(cand, RND);
        return new ArrayList<>(cand.subList(0, Math.min(k, cand.size())));
    }

    /** 按武将池模式随机一批候选；exclude 里的武将尽量避开 */
    private static List<String> rollBatch(Game g, Collection<String> exclude, Player self) {
        if (POOL_GODS.equals(poolModeOf(g))) {
            // 诸神之战：只避开自己已经见过的稀有将，不同玩家之间允许重复
            Set<String> avoid = new HashSet<>(self.getCandidates());
            return pickDistinct(RARE_GENERALS, CANDIDATE_COUNT, avoid);
        }
        List<String> base = new ArrayList<>(Arrays.asList(GENERALS));
        List<String> avail = new ArrayList<>(base);
        if (exclude != null) avail.removeAll(exclude);
        if (avail.size() < CANDIDATE_COUNT) avail = base;
        List<String> fresh = pickDistinct(avail, CANDIDATE_COUNT, null);
        if (POOL_CLASSIC.equals(poolModeOf(g))) {
            // 经典：重随的这一批同样按各自概率掷一次稀有武将顶替
            for (String rare : RARE_GENERALS) {
                if (exclude != null && exclude.contains(rare)) continue;
                if (fresh.contains(rare)) continue;
                if (RND.nextDouble() >= RARE_CHANCES.getOrDefault(rare, SHEN_CHANCE)) continue;
                fresh.set(RND.nextInt(fresh.size()), rare);
            }
        }
        return fresh;
    }

    /** 整组重随一次：当前这批候选转入「上一批」，另发一批新的，两批都能选 */
    static void reroll(Game g, String playerId) {
        if (g.getStatus() != GameStatus.CHOOSING) {
            throw new IllegalArgumentException("当前不是选将阶段");
        }
        Player p = g.getPlayers().stream()
                .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
        if (g.isFreeMode()) {
            throw new IllegalArgumentException("自由模式全部武将任选，不需要重随");
        }
        if (p.isGeneralPicked()) throw new IllegalArgumentException("你已经选定武将，不能重随");
        if (p.getRerollLeft() <= 0) throw new IllegalArgumentException("你已经用过这次重随了");

        Set<String> used = new HashSet<>();
        for (Player x : g.getPlayers()) {
            used.addAll(x.getCandidates());
            used.addAll(x.getCandidatesOld());
        }
        List<String> fresh = rollBatch(g, used, p);
        p.getCandidatesOld().clear();
        p.getCandidatesOld().addAll(p.getCandidates());
        p.getCandidates().clear();
        p.getCandidates().addAll(fresh);
        p.setRerollLeft(p.getRerollLeft() - 1);
        g.log("【" + p.getName() + "】重随候选武将：" + String.join("、", fresh)
                + "（上一批 " + String.join("、", p.getCandidatesOld()) + " 仍然可以选择）");
        g.touch();
    }

    /** 按开局队列逐个询问【换牌】；队尾处理完后进入技能初始化与首个回合 */
    static void askMulligan(Game g) {
        while (!g.getMulliganQueue().isEmpty()) {
            int seat = g.getMulliganQueue().remove(0);
            Player p = g.playerAt(seat);
            if (p == null || !p.isAlive() || p.getHand().isEmpty()) continue;
            Pending pd = new Pending();
            pd.setType(Pending.Type.MULLIGAN);
            pd.setSeat(seat);
            pd.setSourceSeat(seat);
            pd.setNeed(p.getHand().size());
            pd.setMinNeed(p.getHand().size());
            pd.setMaxNeed(p.getHand().size());
            pd.setOptions(new ArrayList<>(List.of(1, 0)));
            pd.setPrompt("开局换牌：是否放弃当前 " + p.getHand().size()
                    + " 张初始手牌，重新随机获得等量手牌？换下的旧牌会洗回牌堆，不会进入弃牌堆。");
            g.setPending(pd);
            g.touch();
            return;
        }
        g.setPending(null);
        finishGameStart(g);
    }

    /** 开局换牌：active=true 时整批改换等量新牌，换下的旧牌洗回牌堆；不影响牌数、身份与体力 */
    static void mulligan(Game g, int seat, boolean active) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null || pd.getType() != Pending.Type.MULLIGAN || pd.getSeat() != seat) {
            throw new IllegalArgumentException("当前不是开局换牌询问");
        }
        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        g.setPending(null);
        if (!active) {
            g.log("【开局换牌】" + p.getName() + " 保留当前 " + p.getHand().size() + " 张初始手牌");
            askMulligan(g);
            g.touch();
            return;
        }

        List<Card> old = new ArrayList<>(p.getHand());
        boolean handEmptied = p.isHandEmptied();
        p.setHand(new ArrayList<>());
        List<String> oldLabels = new ArrayList<>();
        for (Card c : old) {
            oldLabels.add(c.getType().getCn() + c.getLabel());
            c.setAsType(null);
            c.setHujia(false);
            c.setNoHandLimit(false);
            c.setUsedByPlay(false);
        }
        // 先摸足等量新牌，再把换下的旧牌随机插回牌堆：
        // 这样自己不会立刻又摸到刚换掉的牌，而这些牌仍然留在牌堆里、后续可以被任何人摸到
        int n = old.size();
        drawCards(g, p, n);
        shuffleBackIntoDeck(g, old);
        p.setHandEmptied(handEmptied);
        g.log("【开局换牌】" + p.getName() + " 换掉 " + oldLabels.size() + " 张初始手牌（"
                + String.join("、", oldLabels) + "）洗回牌堆，重新随机获得 " + n + " 张手牌");
        askMulligan(g);
        g.touch();
    }

    /** 把若干张牌随机插回牌堆：其余牌的相对顺序保持不变，摸牌时照常能从牌堆顶摸到它们 */
    static void shuffleBackIntoDeck(Game g, List<Card> cards) {
        if (cards == null || cards.isEmpty()) return;
        List<Card> deck = new ArrayList<>(g.getDeck());
        for (Card c : cards) {
            deck.add(RND.nextInt(deck.size() + 1), c);
        }
        g.setDeck(deck);
    }

    /**
     * 正式开局时打乱位次：把座位随机重排（players 列表顺序与 seat 一一对应，
     * 回合推进和座位距离都按新座位计算），房主标记、聊天与互动里的座位引用同步改写。
     */
    static void shuffleSeats(Game g) {
        Player host = g.playerAt(g.getHostSeat());
        String hostId = host == null ? null : host.getPlayerId();

        List<Player> order = new ArrayList<>(g.getPlayers());
        Collections.shuffle(order, RND);
        g.getPlayers().clear();
        g.getPlayers().addAll(order);
        for (int i = 0; i < order.size(); i++) {
            order.get(i).setSeat(i);
        }

        if (hostId != null) {
            g.getPlayers().stream()
                    .filter(p -> Objects.equals(hostId, p.getPlayerId()))
                    .findFirst().ifPresent(p -> g.setHostSeat(p.getSeat()));
        } else {
            g.setHostSeat(0);
        }

        // 聊天消息带的是发送时的座位，位次变了要按昵称（房间内唯一）改写
        for (ChatMessage m : g.getChat()) {
            if (m.getSeat() < 0) continue;
            g.getPlayers().stream()
                    .filter(p -> Objects.equals(p.getName(), m.getName()))
                    .findFirst().ifPresent(p -> m.setSeat(p.getSeat()));
        }

        // 大厅阶段的互动动画不带入正式对局
        g.getInteractions().clear();
        g.setInteractionSeq(0);

        g.log("位次已打乱：" + g.getPlayers().stream()
                .map(p -> p.getName() + "（" + (p.getSeat() + 1) + "号位）")
                .collect(Collectors.joining("、")));
    }

    /** 身份池：2 人局为忠臣 + 反贼（单挑不设主公）；3 人以上含主公，数量 = 总人数 */
    /** 龙虎斗固定阵营：座位 0/3 为龙，座位 1/2 为虎（与洗牌无关） */
    static List<Role> buildDragonTigerRoles() {
        return new ArrayList<>(List.of(Role.DRAGON, Role.TIGER, Role.TIGER, Role.DRAGON));
    }

    static List<Role> buildRoles(int n) {
        List<Role> roles = new ArrayList<>();
        switch (n) {
            case 2 -> { roles.add(Role.LOYAL); roles.add(Role.REBEL); }
            case 3 -> { roles.add(Role.LORD); roles.add(Role.REBEL); roles.add(Role.SPY); }
            case 4 -> { roles.add(Role.LORD); roles.add(Role.REBEL); roles.add(Role.REBEL); roles.add(Role.SPY); }
            default -> {
                roles.add(Role.LORD);
                roles.add(Role.LOYAL);
                roles.add(Role.REBEL);
                roles.add(Role.REBEL);
                roles.add(Role.SPY);
            }
        }
        return roles;
    }

    static String genderOf(String general) {
        return FEMALE.contains(general) ? "F" : "M";
    }

}
