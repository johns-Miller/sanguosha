package com.sgs.engine;

import com.sgs.model.*;

import java.util.*;
import java.util.stream.Collectors;

import static com.sgs.engine.GameEngine.luoyi;
import static com.sgs.engine.GameEngine.shelie;
import static com.sgs.engine.GameEngine.gongxin;
import static com.sgs.engine.GameEngine.tuxi;
import static com.sgs.engine.GameEngine.qixingReplace;
import static com.sgs.engine.GameEngine.mulligan;
import static com.sgs.engine.DrawPhaseEngine.*;
import static com.sgs.engine.EngineUtils.*;
import static com.sgs.engine.CombatEngine.*;
import static com.sgs.engine.PlayEngine.*;
import static com.sgs.engine.SkillEngine.*;
import static com.sgs.engine.NewGeneralSkills.*;

/**
 * 各类响应通道：出闪 / 出杀 / 桃 / 无懈 / 青龙 / 贯石斧 / 选牌 / 火攻等。
 */
final class ResponseEngine {

    private ResponseEngine() {}


    static void respond(Game g, int seat, Integer cardId) {
        respond(g, seat, cardId, null);
    }

    /**
     * @param cardIds 贯石斧弃两张牌时使用；其他情况传 null
     */
    static void respond(Game g, int seat, Integer cardId, List<Integer> cardIds) {
        respond(g, seat, cardId, cardIds, false);
    }

    /**
     * @param asFire 朱雀羽扇：响应【借刀杀人】时把普通【杀】当火【杀】打出
     */
    static void respond(Game g, int seat, Integer cardId, List<Integer> cardIds,
                               boolean asFire) {
        respondInternal(g, seat, cardId, cardIds, asFire);
        juejingSettle(g);
    }

    static void respondInternal(Game g, int seat, Integer cardId, List<Integer> cardIds,
                                        boolean asFire) {
        requirePlaying(g);
        Pending pd = g.getPending();
        if (pd == null) throw new IllegalArgumentException("当前没有需要响应的操作");
        if (pd.getSeat() != seat) throw new IllegalArgumentException("还没轮到你响应");
        if (pd.getType() == Pending.Type.DISCARD) {
            throw new IllegalArgumentException("请使用弃牌接口");
        }
        // 五谷丰登选牌也允许从 /respond 兜底：没给牌就自动拿第一张，避免对局卡死
        if (pd.getType() == Pending.Type.WUGU_PICK) {
            if (cardId == null) {
                if (pd.getOptions() == null || pd.getOptions().isEmpty()) {
                    throw new IllegalArgumentException("亮出的牌为空");
                }
                cardId = pd.getOptions().get(0);
            }
            pickWugu(g, seat, cardId, pd);
            return;
        }
        // 技能询问有各自的接口：这里只兜住「放弃」这一种语义（cardId / cardIds 都为空），
        // 需要选牌选目标的情况给出明确指引，避免旧版前端误调 /respond 时报「未知的响应类型」
        if (isSkillAsk(pd.getType())) {
            if (cardId == null && (cardIds == null || cardIds.isEmpty())) {
                declineSkillAsk(g, seat, pd);
                return;
            }
            throw new IllegalArgumentException(skillAskHint(pd));
        }

        Player p = g.playerAt(seat);
        if (p == null || !p.isAlive()) throw new IllegalArgumentException("玩家状态异常");

        // ---------- 贯石斧：弃 2 张牌强制命中 ----------
        if (pd.getType() == Pending.Type.GUANSHI) {
            if (cardIds == null || cardIds.isEmpty()) {
                g.setPending(null);
                g.log("【" + p.getName() + "】放弃发动贯石斧");
                g.touch();
                return;
            }
            if (cardIds.size() != 2) throw new IllegalArgumentException("贯石斧需要弃置 2 张牌");
            List<Card> picked = new ArrayList<>();
            for (Integer id : cardIds) {
                if (picked.stream().anyMatch(x -> x.getId() == id)) {
                    throw new IllegalArgumentException("不能重复选择同一张牌");
                }
                picked.add(findInHand(p, id));
            }
            p.getHand().removeAll(picked);
            picked.forEach(c -> toDiscard(g, c));
            g.log("【" + p.getName() + "】发动【贯石斧】，弃置 2 张牌："
                    + cardList(picked) + "，【杀】强制命中");
            Player target = g.playerAt(pd.getTargetSeat());
            g.setPending(null);
            if (target != null && target.isAlive()) {
                // 强制命中不改伤害属性：火杀仍是火焰伤害（藤甲 +1、狂风、铁索传导都照旧）
                shaDamage(g, pd, p, target);
            }
            g.touch();
            return;
        }

        Card played = null;
        boolean playedFromEquip = false;
        if (cardId != null) {
            played = p.findUsable(cardId);
            // 曹仁【解围】：装备区的牌可以当【无懈可击】打出
            if (played == null && pd.getType() == Pending.Type.NULLIFY
                    && p.hasSkill(Skill.JIEWEI)) {
                final int equipId = cardId;
                played = p.getAllEquips().stream().filter(c -> c.getId() == equipId)
                        .findFirst().orElse(null);
                playedFromEquip = played != null;
            }
            if (played == null) throw new IllegalArgumentException("手牌中没有这张牌");
            if (pd.getOptions() != null && !pd.getOptions().isEmpty()
                    && !pd.getOptions().contains(cardId)) {
                throw new IllegalArgumentException("这张牌不能用于本次响应");
            }
        }

        switch (pd.getType()) {
            case NULLIFY -> {
                NullifyState ns = g.getNullify();
                if (ns == null) throw new IllegalArgumentException("无懈可击状态异常");
                if (played != null) {
                    boolean converted = played.getType() != CardType.WUXIE;
                    String viaSkill = !converted ? ""
                            : playedFromEquip ? "【解围】"
                            : p.hasSkill(Skill.KANPO) && !played.isRed() ? "【看破】" : "【龙魂】";
                    if (playedFromEquip) {
                        Card used = takeVisibleCard(g, p, played.getId());
                        used.setAsType(CardType.WUXIE);
                        used.setUsedByPlay(false);
                        noteCardName(g, p, used);
                        zhangcaiTrigger(g, p, used);
                        toDiscard(g, used);
                        played = used;
                    } else {
                        if (converted) played.setAsType(CardType.WUXIE);
                        playFromHand(g, p, played);
                    }
                    ns.setLevel(ns.getLevel() + 1);
                    ns.setLastNullifier(seat);
                    g.log("【" + p.getName() + "】" + viaSkill
                            + "打出【无懈可击】" + played.getLabel()
                            + "，目标：" + (ns.getLevel() % 2 == 1 ? "抵消原锦囊" : "抵消上一张无懈"));
                    // 集智：无懈可击也是非延时类锦囊，打出同样摸 1 张
                    if (p.hasSkill(Skill.JIZHI)) {
                        drawCards(g, p, 1);
                        g.log("【集智】" + p.getName() + " 使用锦囊，摸 1 张牌");
                    }
                    g.setPending(null);
                    beginNullifyRound(g, ns, (seat + 1) % g.getPlayers().size());
                } else {
                    g.setPending(null);
                    nextNullifySeat(g, ns);
                }
            }
            case LONGDAO -> {
                if (played == null) {
                    g.setPending(null);
                    g.log("【" + p.getName() + "】放弃发动青龙偃月刀");
                    g.touch();
                    return;
                }
                playFromHand(g, p, played);
                Player target = g.playerAt(pd.getTargetSeat());
                g.setPending(null);
                CardType extraType = played.getType().isSha() ? played.getType() : CardType.SHA;
                g.log("【" + p.getName() + "】发动【青龙偃月刀】，追加一张【" + extraType.getCn() + "】"
                        + played.getLabel());
                if (target != null && target.isAlive()) {
                    askShan(g, p, target.getSeat(), played, new ArrayList<>(), extraType, 0);
                }
                g.touch();
            }
            case JIEDA -> {
                Player victim = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                Player user = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;
                if (played != null) {
                    CardType shaType;
                    String via = "";
                    if (asFire) {
                        if (p.getWeapon() == null || p.getWeapon().getType() != CardType.ZHUQUE) {
                            throw new IllegalArgumentException("只有装备【朱雀羽扇】才能把普通【杀】当火【杀】打出");
                        }
                        if (played.getType() != CardType.SHA) {
                            throw new IllegalArgumentException("只有普通【杀】可以通过【朱雀羽扇】当火【杀】打出");
                        }
                        shaType = CardType.HUOSHA;
                        via = "【朱雀羽扇】";
                    } else if (played.getType().isSha()) {
                        shaType = played.getType();
                    } else if (p.hasSkill(Skill.LONGHUN) && played.getSuit() == Suit.DIAMOND) {
                        shaType = CardType.HUOSHA;
                    } else {
                        shaType = CardType.SHA;
                    }
                    if (played.getType() != shaType) played.setAsType(shaType);
                    playFromHand(g, p, played);
                    g.log("【" + p.getName() + "】" + via + "响应【借刀杀人】，对【"
                            + (victim == null ? "?" : victim.getName()) + "】使用 【"
                            + shaType.getCn() + "】" + played.getLabel());
                    g.setPending(null);
                    if (victim != null && victim.isAlive()) {
                        askShan(g, p, victim.getSeat(), played, new ArrayList<>(), shaType, 0);
                    }
                } else {
                    g.setPending(null);
                    Card weapon = p.getWeapon();
                    if (weapon == null) {
                        g.log("【" + p.getName() + "】没有武器可交，【借刀杀人】效果结束");
                    } else if (user != null && user.isAlive()) {
                        p.setWeapon(null);
                        weapon.setAsType(null);
                        user.getHand().add(weapon);
                        g.log("【" + p.getName() + "】没有出【杀】，将武器【"
                                + weapon.getType().getCn() + "】" + weapon.getLabel()
                                + "交给【" + user.getName() + "】");
                    } else {
                        p.setWeapon(null);
                        weapon.setAsType(null);
                        toDiscard(g, weapon);
                        g.log("【" + p.getName() + "】没有出【杀】，武器【"
                                + weapon.getType().getCn() + "】进入弃牌堆");
                    }
                }
                g.touch();
                return;
            }
            case TIAOXIN -> {
                if (played != null) {
                    JiangWeiSkills.afterTiaoxinSha(g, pd, played);
                } else {
                    JiangWeiSkills.declineTiaoxin(g, pd);
                }
                return;
            }
            case SHAN -> {
                if (played != null) {
                    playFromHand(g, p, played);
                    CardType st = pd.getShaType() == null ? CardType.SHA : pd.getShaType();
                    // 无双：先连续打完 2 张【闪】才算抵消（打满之前不结算雷击）
                    if (pd.getRespLeft() > 1) {
                        String extra = shanExtraLabel(g, pd);
                        pd.setRespLeft(pd.getRespLeft() - 1);
                        pd.setOptions(respOptions(g, p, CardType.SHAN));
                        pd.setPrompt("【" + extra + "】：还需再打出 " + pd.getRespLeft()
                                + " 张【闪】才能抵消此【" + st.getCn() + "】");
                        g.setPending(pd);
                        g.log("【" + extra + "】" + p.getName() + " 打出 1 张【闪】，还需再打出 "
                                + pd.getRespLeft() + " 张");
                        g.touch();
                        return;
                    }
                    logResponse(g, p, played, CardType.SHAN, "抵消了" + st.getCn());
                    Player shaSrc = g.playerAt(pd.getSourceSeat());
                    if (maybeLeiji(g, p, leijiShaState(p, shaSrc, pd.getSourceCard(),
                            pd.getQueue(), pd.getShaType(), pd.getShaBonus(),
                            LeijiState.Kind.SHA))) {
                        return;
                    }
                    afterShan(g, pd, p);
                } else {
                    g.log("【" + p.getName() + "】放弃出闪");
                    shaHit(g, pd, p);
                }
            }
            case SHA_RESP -> {
                if (played != null) {
                    playFromHand(g, p, played);
                    logResponse(g, p, played, CardType.SHA, "抵消了南蛮入侵");
                    advanceQueue(g, pd);
                } else {
                    g.log("【" + p.getName() + "】没有出杀");
                    Pending group = pd;
                    g.setPending(null);
                    Player src = g.playerAt(pd.getSourceSeat());
                    // 祸首（锁定技）：其他角色使用的【南蛮入侵】造成伤害时，孟获成为伤害来源
                    if (group.getSourceCard() != null
                            && group.getSourceCard().getType() == CardType.NANMAN) {
                        Player huoshou = WarlordSkills.huoshouSource(g, pd.getSourceSeat());
                        if (huoshou != null) {
                            if (src == null || src.getSeat() != huoshou.getSeat()) {
                                g.log("【祸首】" + huoshou.getName()
                                        + " 成为此【南蛮入侵】造成伤害的来源");
                            }
                            src = huoshou;
                        }
                    }
                    damage(g, p, 1, src, true, null, false, group.getSourceCard());
                    afterGroupDamage(g, group);
                }
            }
            case SHAN_RESP -> {
                if (played != null) {
                    playFromHand(g, p, played);
                    logResponse(g, p, played, CardType.SHAN, "抵消了万箭齐发");
                    LeijiState ls = leijiShaState(p, g.playerAt(pd.getSourceSeat()),
                            pd.getSourceCard(), List.of(), null, 0, LeijiState.Kind.GROUP);
                    ls.setQueue(new ArrayList<>(pd.getQueue() == null ? List.of() : pd.getQueue()));
                    if (maybeLeiji(g, p, ls)) return;
                    advanceQueue(g, pd);
                } else {
                    g.log("【" + p.getName() + "】没有出闪");
                    Pending group = pd;
                    g.setPending(null);
                    damage(g, p, 1, g.playerAt(pd.getSourceSeat()), true, null, false,
                            group.getSourceCard());
                    afterGroupDamage(g, group);
                }
            }
            case JUEDOU -> {
                if (played != null) {
                    playFromHand(g, p, played);
                    logResponse(g, p, played, CardType.SHA, "回应决斗");
                    // 无双：还要再打出 1 张【杀】才算完成本次响应
                    if (pd.getRespLeft() > 1) {
                        pd.setRespLeft(pd.getRespLeft() - 1);
                        pd.setOptions(respOptions(g, p, CardType.SHA));
                        pd.setPrompt("【无双】：还需再打出 " + pd.getRespLeft()
                                + " 张【杀】，否则受到 1 点伤害");
                        g.setPending(pd);
                        g.log("【无双】" + p.getName() + " 打出 1 张【杀】，还需再打出 "
                                + pd.getRespLeft() + " 张");
                        g.touch();
                        return;
                    }
                    Player other = g.playerAt(pd.getSourceSeat());
                    g.setPending(null);
                    if (other == null || !other.isAlive()) return;
                    List<Integer> ids = respOptions(g, other, CardType.SHA);
                    Pending np = new Pending();
                    np.setType(Pending.Type.JUEDOU);
                    np.setSeat(other.getSeat());
                    np.setSourceSeat(p.getSeat());
                    np.setSourceCard(pd.getSourceCard());
                    np.setOptions(ids);
                    np.setRespEach(pd.getRespEach());
                    np.setRespLeft(pd.getRespEach());
                    np.setPrompt("【" + p.getName() + "】回应了【杀】"
                            + (pd.getRespEach() > 1 ? "（【无双】：每次需连续打出 2 张【杀】）" : "")
                            + "，请你也出【杀】或受到 1 点伤害");
                    g.setPending(np);
                } else {
                    g.log("【" + p.getName() + "】没能出杀");
                    Player other = g.playerAt(pd.getSourceSeat());
                    g.setPending(null);
                    damage(g, p, 1, other, true, null, false, pd.getSourceCard());
                }
                g.touch();
            }
            case TAO -> resolvePeach(g, pd, p, played);
            case HUOGONG_SHOW -> {
                if (played == null) throw new IllegalArgumentException("【火攻】必须展示一张手牌");
                final Card shown = played;
                Player user = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;
                g.log("【" + p.getName() + "】展示手牌 " + shown.getDisplayName()
                        + "（" + shown.getLabel() + "）");
                Suit shownSuit = suitOf(p, shown);
                List<Integer> same = user == null ? new ArrayList<>()
                        : user.getHand().stream()
                        .filter(c -> suitOf(user, c) == shownSuit)
                        .map(Card::getId).collect(Collectors.toList());
                if (same.isEmpty()) {
                    g.setPending(null);
                    g.log("【" + (user == null ? "?" : user.getName())
                            + "】没有 " + shownSuit.getCn() + " 花色的手牌，【火攻】未造成伤害");
                    g.touch();
                    return;
                }
                Pending np = new Pending();
                np.setType(Pending.Type.HUOGONG_DISCARD);
                np.setSeat(pd.getSourceSeat());
                np.setSourceSeat(pd.getSourceSeat());
                np.setTargetSeat(pd.getTargetSeat());
                np.setSourceCard(shown);
                np.setCauseCard(pd.getCauseCard());
                np.setOptions(same);
                np.setPrompt("目标展示了 " + shown.getLabel() + "，是否弃一张 "
                        + shownSuit.getCn() + " 手牌造成 1 点火焰伤害");
                g.setPending(np);
                g.touch();
                return;
            }
            case HUOGONG_DISCARD -> {
                Card shown = pd.getSourceCard();
                Player target = pd.getTargetSeat() >= 0 ? g.playerAt(pd.getTargetSeat()) : null;
                Player user = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;
                g.setPending(null);
                if (played != null && shown != null) {
                    if (suitOf(user, played) != suitOf(target, shown)) {
                        throw new IllegalArgumentException("只能弃置与展示牌同花色的手牌");
                    }
                    removeFromHand(p, played);
                    toDiscard(g, played);
                    g.log("【" + p.getName() + "】弃置 " + played.getDisplayName()
                            + "（" + played.getLabel() + "）发动【火攻】");
                    if (target != null && target.isAlive()) {
                        damage(g, target, 1, user, true, "火", false, pd.getCauseCard());
                    }
                } else {
                    g.log("【" + p.getName() + "】放弃弃牌，【火攻】未造成伤害");
                }
                g.touch();
                return;
            }
            default -> throw new IllegalArgumentException("未知的响应类型");
        }
        g.touch();
    }

    /** 这些询问必须走各自的技能接口，不能用 /respond 打牌 */
    static boolean isSkillAsk(Pending.Type t) {
        return switch (t) {
            case TIANXIANG, TIANXIANG_CHOICE, LIULI, GUANXING, GUIDAO, LEIJI, LIANYING, GANGLIE,
                    GANGLIE_CHOICE, LIEREN, LIEREN_RESP, TUXI, SHELIE, GONGXIN, YIJI, LUOYI,
                    QIXING_INIT, QIXING_REPLACE, FANJIAN_SUIT, PICK_CARD,
                    LVXIN_CHOICE, YAOWU, MULLIGAN, DIZHU_BID, FARMER_REWARD,
                    XIONGMU_START, XIONGMU_PUT, JIUFA_START, JIUFA_PICK,
                    SHENSU, SHENSU_TARGET, JUSHOU, JUSHOU_CHOICE, JIEWEI,
                    DUANMAI, FENJI, CONGJIAN, KUANGGU,
                    SHUANGXIONG, BENGKUI, BAONUE, FEIYANG, ZHIJI,
                    HAOSHI, QIAOBIAN, QIAOBIAN_TAKE, QIAOBIAN_MOVE, TUNTIAN,
                    YINGHUN, ZAIQI, JIANDU, LUANWU, SHI_JIXI, GUZHENG,
                    SANSHAO, SIJUN, TIANJIE, LIESHI_OTHER, DAOJIE,
                    GUANGU, SHENJUN, BAOZU, BOLONG, BOLONG_GIVE, BOLONG_TAKE -> true;
            default -> false;
        };
    }

    /** 旧客户端在本应走技能面板的时候点了「响应/放弃」：按「不发动」处理，保证流程能继续 */
    static void declineSkillAsk(Game g, int seat, Pending pd) {
        switch (pd.getType()) {
            case TIANXIANG -> tianxiang(g, seat, null, null);
            case LIULI -> liuli(g, seat, null, null);
            case GUIDAO -> guidao(g, seat, null);
            case LEIJI -> leiji(g, seat, null);
            case LIANYING -> lianying(g, seat, false);
            case GANGLIE -> GameEngine.ganglie(g, seat, false);
            case LIEREN -> lieren(g, seat, null);
            case LUOYI -> luoyi(g, seat, false);
            case SHELIE -> shelie(g, seat, List.of());
            case GONGXIN -> gongxin(g, seat, null, null);
            case YIJI -> GameEngine.yiji(g, seat, null, null);
            case TUXI -> tuxi(g, seat, List.of());
            case GUANXING -> guanxing(g, seat, pd.getOptions(), List.of());
            case QIXING_REPLACE -> qixingReplace(g, seat, List.of(), List.of());
            case LVXIN_CHOICE -> GameEngine.lvxinChoice(g, seat, 1);
            case YAOWU -> yaowu(g, seat, 2);
            case MULLIGAN -> mulligan(g, seat, false);
            case DIZHU_BID -> GameEngine.bid(g, seat, 0);
            case FARMER_REWARD -> GameEngine.farmerReward(g, seat, true);
            case JIUFA_START -> jiufaStart(g, seat, false);
            case JIUFA_PICK -> jiufaPick(g, seat, null);
            case XIONGMU_START -> xiongmStart(g, seat, false);
            case XIONGMU_PUT -> xiongmPut(g, seat, List.of());
            case SHENSU -> GameEngine.shensu(g, seat, List.of(), null);
            case SHENSU_TARGET -> GameEngine.shensuTarget(g, seat,
                    pd.getSeatOptions().isEmpty() ? null : pd.getSeatOptions().get(0));
            case JUSHOU -> GameEngine.jushou(g, seat, false);
            case JUSHOU_CHOICE -> {
                Player owner = g.playerAt(seat);
                int option = pd.getOptions().contains(1) ? 1 : 2;
                Card pick = owner == null ? null : owner.getHand().stream()
                        .filter(c -> option == 1 ? !isEquipmentCard(c) : isEquipmentCard(c))
                        .findFirst().orElse(null);
                if (pick == null) throw new IllegalArgumentException("【据守】没有可用的牌");
                GameEngine.jushouChoice(g, seat, option, pick.getId());
            }
            case JIEWEI -> GameEngine.jiewei(g, seat, null, null, null);
            case DUANMAI -> GameEngine.duanmai(g, seat, null);
            case FENJI -> GameEngine.fenji(g, seat, false);
            case CONGJIAN -> GameEngine.congjian(g, seat, null, null);
            case KUANGGU -> GameEngine.kuanggu(g, seat, 2);
            case YINGHUN -> GameEngine.yinghun(g, seat, false, 0, null);
            case ZAIQI -> GameEngine.zaiqi(g, seat, false);
            case JIANDU -> GameEngine.jiandu(g, seat, null);
            case LUANWU -> GameEngine.luanwu(g, seat, null, null);
            case SHUANGXIONG -> GameEngine.shuangxiong(g, seat, false);
            case BENGKUI -> GameEngine.bengkui(g, seat, 1);
            case BAONUE -> GameEngine.baonue(g, seat, false);
            case FEIYANG -> GameEngine.feiyang(g, seat, null, List.of());
            case ZHIJI -> GameEngine.zhiji(g, seat, 2);
            case HAOSHI -> GameEngine.haoshi(g, seat, false);
            case QIAOBIAN -> GameEngine.qiaobian(g, seat, List.of());
            case QIAOBIAN_TAKE -> GameEngine.qiaobianTake(g, seat, List.of());
            case QIAOBIAN_MOVE -> GameEngine.qiaobianMove(g, seat, null, null);
            case TUNTIAN -> GameEngine.tuntian(g, seat, false);
            case SHI_JIXI -> GameEngine.shiJixi(g, seat, null, null);
            case GUZHENG -> GameEngine.guzheng(g, seat, null);
            case SANSHAO -> GameEngine.sanshao(g, seat, false);
            case SIJUN -> GameEngine.sijun(g, seat, false);
            case TIANJIE -> GameEngine.tianjie(g, seat, java.util.List.of());
            case LIESHI_OTHER -> GameEngine.lieshiOther(g, seat, 1);
            case DAOJIE -> GameEngine.daojie(g, seat, null,
                    pd.getSeatOptions().isEmpty() ? null : pd.getSeatOptions().get(0));
            case GUANGU -> GameEngine.guanguChoose(g, seat, null);
            case SHENJUN -> GameEngine.shenjun(g, seat, null, null);
            case BAOZU -> GameEngine.baozu(g, seat, false);
            case BOLONG -> {
                Player src = g.playerAt(pd.getSourceSeat());
                GameEngine.bolongChoice(g, seat,
                        src == null || src.getHand().isEmpty() ? 2 : 1);
            }
            case BOLONG_GIVE -> {
                Player src = g.playerAt(seat);
                Card first = src == null || src.getHand().isEmpty() ? null
                        : src.getHand().get(0);
                GameEngine.bolongGive(g, seat, first == null ? null : first.getId());
            }
            case BOLONG_TAKE -> GameEngine.bolongTake(g, seat, java.util.List.of());
            default -> throw new IllegalArgumentException(skillAskHint(pd));
        }
    }

    static String skillAskHint(Pending pd) {
        return switch (pd.getType()) {
            case TIANXIANG -> "这是【天香】询问：请在面板里选一张红桃手牌并选择转移目标后点「天香」，"
                    + "或点「不发动」让伤害照常结算";
            case TIANXIANG_CHOICE -> "这是【天香】的二选一询问：请在面板里点「选项一」或「选项二」";
            case LIULI -> "这是【流离】询问：请在面板里选一张牌和一个目标后点「流离」";
            case GUANXING -> "这是【观星】询问：请在面板里排好顺序后点「确认」";
            case GUIDAO -> "这是【鬼道 / 鬼才】询问：请在面板里选一张牌替换判定，或点「放弃」";
            case GANGLIE_CHOICE -> "这是【刚烈】的二选一询问：请在面板里选「弃两张手牌」或「受到 1 点伤害」";
            case LIEREN_RESP -> "这是【烈刃】拼点询问：请在面板里选一张拼点牌";
            case FANJIAN_SUIT -> "这是【反间】询问：请在面板里选一种花色";
            case QIXING_INIT -> "这是【七星】起始选牌询问：请在面板里选 4 张";
            case PICK_CARD -> "这是【顺手牵羊 / 过河拆桥】的选牌询问：请在面板里点选要拿的牌";
            case LVXIN_CHOICE -> "这是【滤心】的选择询问：请在面板里选「令其摸牌」或「令其随机弃牌」";
            case YAOWU -> "这是【耀武】的选择询问：请在面板里选「回复 1 点体力」或「摸 1 张牌」";
            case MULLIGAN -> "这是开局换牌询问：请在面板里点「重新换牌」或「保留手牌」";
            case DIZHU_BID -> "这是斗地主【叫分抢地主】询问：请在面板里选择 0（不叫）/ 1 / 2 / 3 分";
            case FARMER_REWARD -> "这是斗地主农民阵亡奖励询问：请在面板里选择「摸两张牌」或「回复 1 点体力」";
            case JIUFA_START -> "这是【九伐】的发动询问：请在面板里点「发动九伐」或「放弃」";
            case JIUFA_PICK -> "这是【九伐】的选牌询问：请在面板里点选一张点数重复的牌";
            case XIONGMU_START -> "这是【雄幕】的发动询问：请在面板里点「发动雄幕」或「放弃」";
            case XIONGMU_PUT -> "这是【雄幕】的换牌询问：请在面板里选择任意张手牌置入牌堆";
            case SHENSU -> "这是【神速】的选项询问：请在面板里勾选至多三项后点「发动神速」";
            case SHENSU_TARGET -> "这是【神速】的选目标询问：请在面板里选择一名目标";
            case JUSHOU -> "这是【据守】的发动询问：请在面板里点「发动据守」或「放弃」";
            case JUSHOU_CHOICE -> "这是【据守】的二选一询问：请在面板里选择要弃置的非装备牌或要使用的装备牌";
            case JIEWEI -> "这是【解围】询问：请在面板里选择弃牌与要移动的场上牌，或点「放弃」";
            case DUANMAI -> "这是【断脉】询问：请在面板里选择一名角色，令其下回合不能成为【桃】/"
                    + "【桃园结义】的目标，或点「不发动」";
            case FENJI -> "这是【奋激】询问：请在面板里点「发动奋激」（失去 1 点体力，令其摸两张牌）"
                    + "或「不发动」";
            case CONGJIAN -> "这是【从谏】询问：请在面板里选一张牌和一名其他目标角色后点「交给」，"
                    + "或点「不发动」";
            case KUANGGU -> "这是【狂骨】询问：请在面板里选「回复 1 点体力」或「摸一张牌」";
            case SHUANGXIONG -> "这是【双雄】询问：请在面板里点「发动双雄」或「放弃摸牌」";
            case BENGKUI -> "这是【崩坏】询问：请在面板里选择「失去 1 点体力」或「减 1 点体力上限」";
            case BAONUE -> "这是【暴虐】询问：请在面板里点「判定」或「放弃」";
            case FEIYANG -> "这是斗地主【飞扬】询问：请在面板里选两张手牌后点「发动」，或点「放弃」";
            case ZHIJI -> "这是【志继】觉醒询问：请在面板里选择「回复1点体力」或「摸两张牌」";
            case HAOSHI -> "这是【好施】询问：请在面板里点「多摸两张」或「正常摸牌」";
            case HAOSHI_GIVE -> "这是【好施】交牌询问：请选择指定张数的手牌并选择手牌最少的角色";
            case DIMENG -> "这是【缔盟】询问：请选择指定张数的手牌弃置后交换两名角色的手牌";
            case QIAOBIAN -> "这是【巧变】询问：请选择一张手牌弃置跳过当前阶段，或点「放弃」";
            case QIAOBIAN_TAKE -> "这是【巧变】拿牌询问：请选择一至两名有手牌的角色";
            case QIAOBIAN_MOVE -> "这是【巧变】移牌询问：请选择场上一张牌和目标角色，或点「放弃」";
            case TUNTIAN -> "这是【屯田】询问：请在面板里点「判定」或「放弃」";
            default -> "这类询问有专属面板（页面若是旧版请按 Ctrl+Shift+R 强制刷新后再操作）";
        };
    }

    /** 杀被闪避后的处理：武器特效 or 下一个目标 */
    /** 【无双】/【肉林】都可能要求连续出两张【闪】，提示文字按实际技能显示 */
    private static String shanExtraLabel(Game g, Pending pd) {
        Player src = g.playerAt(pd.getSourceSeat());
        Player target = g.playerAt(pd.getSeat());
        if (src != null && target != null
                && ((src.hasSkill(Skill.ROULIN) && "F".equals(target.getGender()))
                    || (target.hasSkill(Skill.ROULIN) && "F".equals(src.getGender())))) {
            return "肉林";
        }
        return "无双";
    }

    static void afterShan(Game g, Pending pd, Player target) {
        Player src = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;

        if (src != null && src.isAlive()) {
            CardType wp = src.getWeapon() == null ? null : src.getWeapon().getType();

            if (wp == CardType.QINGLONG) {
                List<Integer> shaIds = src.getUsableCards().stream()
                        .filter(c -> c.getType().isSha()
                                || (src.hasSkill(Skill.LONGHUN) && c.getSuit() == Suit.DIAMOND))
                        .map(Card::getId).collect(Collectors.toList());
                if (!shaIds.isEmpty()) {
                    Pending np = new Pending();
                    np.setType(Pending.Type.LONGDAO);
                    np.setSeat(src.getSeat());
                    np.setSourceSeat(src.getSeat());
                    np.setTargetSeat(target.getSeat());
                    np.setOptions(shaIds);
                    np.setPrompt("【青龙偃月刀】是否追加一张【杀】给【" + target.getName() + "】？");
                    g.setPending(np);
                    return;
                }
            } else if (wp == CardType.GUANSHI && src.getHand().size() >= 2) {
                Pending np = new Pending();
                np.setType(Pending.Type.GUANSHI);
                np.setSeat(src.getSeat());
                np.setSourceSeat(src.getSeat());
                np.setTargetSeat(target.getSeat());
                np.setSourceCard(pd.getSourceCard());
                // 强制命中仍按原【杀】结算：把牌型（火杀 / 雷杀）与酒加成一起带过去，
                // 否则后续伤害会退化成普通伤害（藤甲的火焰 +1 失效）
                np.setShaType(pd.getShaType());
                np.setShaBonus(pd.getShaBonus());
                np.setNeed(2);
                np.setOptions(src.getHand().stream().map(Card::getId).collect(Collectors.toList()));
                np.setPrompt("【贯石斧】弃置 2 张牌，使【杀】强制命中【" + target.getName() + "】？");
                g.setPending(np);
                return;
            }
        }

        // 多目标杀继续问下一个
        List<Integer> rest = pd.getQueue() == null ? new ArrayList<>() : new ArrayList<>(pd.getQueue());
        if (!rest.isEmpty()) {
            g.setPending(null);
            nextShaTarget(g, src, pd.getSourceCard(), rest,
                    pd.getShaType(), pd.getShaBonus());
            return;
        }
        g.setPending(null);
    }

    /** 杀命中 */
    static void shaHit(Game g, Pending pd, Player target) {
        Player src = pd.getSourceSeat() >= 0 ? g.playerAt(pd.getSourceSeat()) : null;
        boolean qilin = src != null && src.getWeapon() != null
                && src.getWeapon().getType() == CardType.QILIN;

        CardType shaType = shaTypeOf(pd);
        List<Integer> rest = pd.getQueue() == null ? new ArrayList<>() : new ArrayList<>(pd.getQueue());
        if (!rest.isEmpty() && src != null) {
            g.setShaQueue(new ShaQueue(src.getSeat(), pd.getSourceCard(), shaType,
                    pd.getShaBonus(), rest));
        }
        g.setPending(null);

        shaDamage(g, pd, src, target);

        // 麒麟弓：伤害结算后弃置目标坐骑（先 +1 马）
        if (qilin && target.isAlive()) discardRide(g, target);

        // 目标没被打断（没进濒死）则继续多目标
        if (g.getPending() == null && g.getShaQueue() != null) {
            ShaQueue q = g.getShaQueue();
            g.setShaQueue(null);
            nextShaTarget(g, g.playerAt(q.getSourceSeat()), q.getShaCard(), q.getRest(),
                    q.getShaType(), q.getShaBonus());
        } else if (g.getPending() == null && src != null && src.isAlive()
                && src.isPingxiangUsed() && !g.getPingxiangQueue().isEmpty()) {
            // 平襄：这一张火【杀】命中后继续下一张（出闪的分支在 nextShaTarget 里续跑）
            int next = g.getPingxiangQueue().remove(0);
            startPingxiangSha(g, src, g.playerAt(next));
        }
    }

    /** 【杀】的牌型：优先取 pending 上记录的类型，缺省时回退到牌本身 */
    static CardType shaTypeOf(Pending pd) {
        return pd.getShaType() != null ? pd.getShaType()
                : (pd.getSourceCard() == null ? CardType.SHA : pd.getSourceCard().getType());
    }

    /**
     * 【杀】命中时的伤害结算：属性（火杀 / 雷杀）、酒加成、古锭刀、青釭剑统一在此计算。
     * 普通出闪失败命中与【贯石斧】弃牌强制命中都走这里，强制命中不会把火焰伤害降级成普通伤害。
     */
    static void shaDamage(Game g, Pending pd, Player src, Player target) {
        CardType shaType = shaTypeOf(pd);
        int amount = 1 + Math.max(0, pd.getShaBonus());
        // 古锭刀（锁定技）：使用【杀】造成伤害时，目标没有手牌则伤害 +1
        if (src != null && src.getWeapon() != null
                && src.getWeapon().getType() == CardType.GUDINGDAO && target.getHand().isEmpty()) {
            amount += 1;
            g.log("【古锭刀】锁定技：【" + target.getName() + "】没有手牌，此伤害 +1");
        }
        // 界·徐盛【破军】：目标手牌数与装备数均不大于徐盛时，此伤害 +1
        if (src != null && src.isAlive() && src.hasSkill(Skill.POJUN)
                && target.getHand().size() <= src.getHand().size()
                && target.getAllEquips().size() <= src.getAllEquips().size()) {
            amount += 1;
            g.log("【破军】" + target.getName() + " 的手牌数与装备数均不大于【"
                    + src.getName() + "】，此伤害 +1");
        }
        // 青釭剑：该次杀无视防具，藤甲火焰 +1 不生效
        boolean qinggang = src != null && src.getWeapon() != null
                && src.getWeapon().getType() == CardType.QINGGANG;
        int hpBefore = target.getHp();
        damage(g, target, amount, src, true, shaType.elementCn(), qinggang, pd.getSourceCard());

        // 耀武：红色【杀】对华雄造成伤害后，伤害来源二选一（回复 1 点体力 / 摸 1 张牌）
        if (src != null && src.isAlive() && target.hasSkill(Skill.YAOWU)
                && target.getHp() < hpBefore && isRedSha(src, pd.getSourceCard())) {
            g.getYaowuQueue().add(new YaowuCtx(src.getSeat(), target.getSeat()));
        }
    }

    /** 这张【杀】按牌面颜色是否为红色（红颜会把小乔的黑桃当红桃） */
    static boolean isRedSha(Player source, Card shaCard) {
        if (shaCard == null) return false;
        return suitOf(source, shaCard).isRed();
    }

    /** 麒麟弓：弃置坐骑，+1 马优先 */
    static void discardRide(Game g, Player target) {
        Card c = target.getPlusHorse() != null ? target.getPlusHorse() : target.getMinusHorse();
        if (c == null) return;
        if (target.getPlusHorse() != null && target.getPlusHorse().getId() == c.getId()) {
            target.setPlusHorse(null);
        } else {
            target.setMinusHorse(null);
        }
        toDiscard(g, c);
        g.log("【麒麟弓】弃置【" + target.getName() + "】的 " + c.getType().getCn());
        onLoseEquip(g, target, c);
    }

}
