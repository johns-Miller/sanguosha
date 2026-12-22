package com.sgs.service;

import com.sgs.dto.*;
import com.sgs.engine.GameEngine;
import com.sgs.model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class RoomService {

    private final Map<String, Game> rooms = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    @Value("${game.min-players:2}")
    private int minPlayers;

    @Value("${game.max-players:5}")
    private int maxPlayers;

    @Value("${game.room-idle-minutes:120}")
    private int idleMinutes;

    // ==================== 房间 ====================

    public Game create(String nickname, String playerId) {
        return create(nickname, playerId, 0, false);
    }

    /**
     * @param robots 人机对战：建房时直接补几名电脑玩家；0 / null 为普通房间（等待真人加入）
     */
    public Game create(String nickname, String playerId, Integer robots) {
        return create(nickname, playerId, robots, false);
    }

    /**
     * @param freeMode 自由模式：全部武将（含稀有武将）任选，用于测试武将
     */
    public Game create(String nickname, String playerId, Integer robots, boolean freeMode) {
        return create(nickname, playerId, robots, freeMode, false);
    }

    /**
     * @param dragonTiger 龙虎斗 2v2：固定 4 人，1/4 号位【龙】、2/3 号位【虎】，无主公
     */
    public Game create(String nickname, String playerId, Integer robots, boolean freeMode,
                       boolean dragonTiger) {
        return create(nickname, playerId, robots, freeMode, dragonTiger, null);
    }

    /**
     * @param generalPool 武将池模式：CLASSIC 经典（默认）/ STANDARD 标准（无稀有武将）/
     *                    GODS 诸神之战（只有神、乐、界、妖等特殊概率武将）
     */
    public Game create(String nickname, String playerId, Integer robots, boolean freeMode,
                       boolean dragonTiger, String generalPool) {
        return create(nickname, playerId, robots, freeMode, dragonTiger, generalPool, false, null);
    }

    /**
     * @param douDizhu   斗地主：固定 3 人（地主 1 人 vs 农民 2 人，叫分抢地主）
     * @param hostUserId 房主账号 id（斗地主必填，用于欢乐豆结算；其他模式可为 null）
     */
    public Game create(String nickname, String playerId, Integer robots, boolean freeMode,
                       boolean dragonTiger, String generalPool, boolean douDizhu, Long hostUserId) {
        if (playerId == null || playerId.isBlank()) throw new IllegalArgumentException("缺少 playerId");
        String roomId = genRoomId();
        Game g = new Game();
        g.setRoomId(roomId);
        g.setFreeMode(freeMode);
        g.setDragonTiger(dragonTiger);
        g.setDouDizhu(douDizhu);
        g.setGeneralPool(normalizePool(generalPool));
        g.setMulliganEnabled(true);

        Player p = new Player();
        p.setSeat(0);
        p.setPlayerId(playerId);
        p.setUserId(hostUserId);
        p.setName(safeName(nickname, 0));
        g.getPlayers().add(p);
        g.log("房间 " + roomId + " 创建成功，等待其他玩家加入");

        int botCap = dragonTiger ? 3 : douDizhu ? 2 : maxPlayers - 1;
        int botCount = robots == null ? 0 : Math.max(0, Math.min(botCap, robots));
        for (int i = 0; i < botCount; i++) {
            g.getPlayers().add(newBot(g));
        }

        rooms.put(roomId, g);

        if (freeMode) {
            g.log("【自由模式】已开启：可从全部 " + GameEngine.ALL_GENERALS.size() + " 名武将中任选，用于测试武将");
        }

        if (dragonTiger) {
            g.log("【龙虎斗】2v2：固定 4 人，1/4 号位为【龙】、2/3 号位为【虎】，双方的队友就是彼此的对手");
        }

        if (douDizhu) {
            g.log("【斗地主】3 人局：叫分抢地主，地主 vs 2 名农民；每局底注 "
                    + com.sgs.account.AuthService.BASE_STAKE + " 欢乐豆，叫分即倍数");
        }

        if (!"CLASSIC".equals(g.getGeneralPool())) {
            g.log("【" + GameEngine.poolCn(GameEngine.poolModeOf(g)) + "】武将池已切换：" + poolDesc(g));
        }

        if (botCount > 0) {
            g.log("【人机对战】" + botCount + " 名电脑玩家加入");
            boolean enough = dragonTiger ? g.getPlayers().size() == 4
                    : douDizhu ? g.getPlayers().size() == 3
                    : g.getPlayers().size() >= minPlayers;
            if (enough) {
                GameEngine.prepareGame(g);
            }
        }
        return g;
    }

    /** 新建一名电脑玩家：座位接在末尾，昵称「电脑N」/ ID「bot-房间号-N」都不与现有玩家重复 */
    private Player newBot(Game g) {
        int seq = 1;
        while (true) {
            String pid = "bot-" + g.getRoomId() + "-" + seq;
            String name = "电脑" + seq;
            boolean used = g.getPlayers().stream()
                    .anyMatch(x -> pid.equals(x.getPlayerId()) || name.equals(x.getName()));
            if (!used) break;
            seq++;
        }
        Player bot = new Player();
        bot.setSeat(g.getPlayers().size());
        bot.setPlayerId("bot-" + g.getRoomId() + "-" + seq);
        bot.setName("电脑" + seq);
        bot.setRobot(true);
        return bot;
    }

    /** 房主切换「自由模式」：只在等待开局阶段有效，切换后会重新分配候选武将 */
    public Game setFreeMode(String roomId, String playerId, boolean freeMode) {
        Game g = mustGet(roomId);
        synchronized (g) {
            if (g.getStatus() != GameStatus.WAITING && g.getStatus() != GameStatus.CHOOSING) {
                throw new IllegalArgumentException("游戏已经开始，无法切换自由模式");
            }
            Player host = g.playerAt(g.getHostSeat());
            if (host == null || !Objects.equals(playerId, host.getPlayerId())) {
                throw new IllegalArgumentException("只有房主可以切换自由模式");
            }
            if (g.isFreeMode() == freeMode) return g;
            g.setFreeMode(freeMode);
            if (g.getStatus() == GameStatus.CHOOSING) {
                // 还在选将阶段：重新分配身份与候选武将（已选的武将作废）
                GameEngine.prepareGame(g);
            }
            // prepareGame 会清空日志，所以这条提示放在它之后
            g.log(freeMode
                    ? "【自由模式】已开启：全部 " + GameEngine.ALL_GENERALS.size() + " 名武将任选"
                    : "【自由模式】已关闭：恢复每人三个随机候选武将（可整组重随一次）");
            g.touch();
            return g;
        }
    }

    /** 归一化武将池模式：空值与无法识别的值一律按经典（CLASSIC） */
    private static String normalizePool(String v) {
        if ("STANDARD".equalsIgnoreCase(v)) return "STANDARD";
        if ("GODS".equalsIgnoreCase(v)) return "GODS";
        return "CLASSIC";
    }

    /** 武将池模式的说明文案 */
    private static String poolDesc(Game g) {
        return switch (GameEngine.poolModeOf(g)) {
            case "STANDARD" -> "只随机普通概率武将，本局不会出现神 / 乐 / 界 / 妖";
            case "GODS" -> "只随机神 / 乐 / 界 / 妖这些特殊概率武将";
            default -> "普通武将池，神 / 乐 / 界 / 妖按各自概率出现";
        };
    }

    /** 房主切换武将池模式：等待开局或选将阶段可用（选将阶段会重发候选武将） */
    public Game setGeneralPool(String roomId, String playerId, String generalPool) {
        Game g = mustGet(roomId);
        synchronized (g) {
            if (g.getStatus() != GameStatus.WAITING && g.getStatus() != GameStatus.CHOOSING) {
                throw new IllegalArgumentException("对局已开始，无法切换武将池");
            }
            Player host = g.playerAt(g.getHostSeat());
            if (host == null || !Objects.equals(playerId, host.getPlayerId())) {
                throw new IllegalArgumentException("只有房主可以切换武将池");
            }
            String mode = generalPool == null ? "" : generalPool.trim().toUpperCase();
            if (!mode.equals("CLASSIC") && !mode.equals("STANDARD") && !mode.equals("GODS")) {
                throw new IllegalArgumentException("未知武将池，只能选 CLASSIC / STANDARD / GODS");
            }
            if (mode.equals(GameEngine.poolModeOf(g))) return g;
            g.setGeneralPool(mode);
            if (g.getStatus() == GameStatus.CHOOSING) {
                GameEngine.prepareGame(g);
            }
            g.log("【" + GameEngine.poolCn(mode) + "】武将池已切换：" + poolDesc(g));
            g.touch();
            return g;
        }
    }

    /** 整组重随一次候选武将（每人一局一次，重随后上一批仍可选） */
    public Game reroll(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.reroll(g, playerId);
            return g;
        }
    }

    /**
     * 等待开局阶段由房主补入一名电脑玩家。
     * 多人房（已有 2 名及以上真人）也能加电脑凑人数，2 人局可补成 3-5 人完整身份局。
     */
    public Game addBot(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            if (g.getStatus() != GameStatus.WAITING) throw new IllegalArgumentException("游戏已经开始，无法添加电脑");
            Player host = g.playerAt(g.getHostSeat());
            if (host == null || !Objects.equals(playerId, host.getPlayerId())) {
                throw new IllegalArgumentException("只有房主可以添加电脑");
            }
            int cap = g.isDragonTiger() ? 4 : g.isDouDizhu() ? 3 : maxPlayers;
            if (g.getPlayers().size() >= cap) {
                throw new IllegalArgumentException("房间已满（最多 " + cap + " 人）");
            }
            Player bot = newBot(g);
            g.getPlayers().add(bot);
            g.log("【" + bot.getName() + "】加入房间（房主添加）");
            g.touch();
            return g;
        }
    }

    public Game join(String roomId, String playerId, String nickname) {
        return join(roomId, playerId, nickname, null);
    }

    /** @param userId 登录账号 id（斗地主必填，用于欢乐豆结算） */
    public Game join(String roomId, String playerId, String nickname, Long userId) {
        Game g = mustGet(roomId);
        if (playerId == null || playerId.isBlank()) throw new IllegalArgumentException("缺少 playerId");
        synchronized (g) {
            for (Player p : g.getPlayers()) {
                if (playerId.equals(p.getPlayerId())) {
                    if (userId != null) p.setUserId(userId);
                    return g;
                }
            }
            if (g.getStatus() != GameStatus.WAITING) throw new IllegalArgumentException("游戏已开始，无法加入");
            int cap = g.isDragonTiger() ? 4 : g.isDouDizhu() ? 3 : maxPlayers;
            if (g.getPlayers().size() >= cap) throw new IllegalArgumentException("房间已满（最多 " + cap + " 人）");

            // 同一房间内昵称不能重复
            String name = safeName(nickname, g.getPlayers().size());
            if (g.getPlayers().stream().anyMatch(q -> name.equals(q.getName()))) {
                throw new IllegalArgumentException("昵称「" + name + "」已被占用，请换一个昵称");
            }

            Player p = new Player();
            p.setSeat(g.getPlayers().size());
            p.setPlayerId(playerId);
            p.setUserId(userId);
            p.setName(name);
            g.getPlayers().add(p);
            g.log("【" + p.getName() + "】加入房间");
            g.touch();
            return g;
        }
    }

    public void start(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            if (g.getStatus() != GameStatus.WAITING) throw new IllegalArgumentException("游戏已经开始");
            Player host = g.playerAt(g.getHostSeat());
            if (host == null || !playerId.equals(host.getPlayerId())) {
                throw new IllegalArgumentException("只有房主可以开始游戏");
            }
            int n = g.getPlayers().size();
            if (g.isDragonTiger()) {
                if (n != 4) throw new IllegalArgumentException("龙虎斗需要正好 4 名玩家（2v2），当前 " + n + " 人");
            } else if (g.isDouDizhu()) {
                if (n != 3) throw new IllegalArgumentException("斗地主需要正好 3 名玩家（地主 vs 2 农民），当前 " + n + " 人");
            } else {
                if (n < minPlayers) throw new IllegalArgumentException("至少需要 " + minPlayers + " 名玩家，当前 " + n + " 人");
                if (n > maxPlayers) throw new IllegalArgumentException("人数超出上限");
            }
            GameEngine.prepareGame(g);
        }
    }

    /** 局内聊天：玩家用座位昵称，观战者用自填昵称 */
    public void chat(String roomId, String playerId, String nickname, String text) {
        Game g = mustGet(roomId);
        synchronized (g) {
            String t = text == null ? "" : text.trim();
            if (t.isEmpty()) throw new IllegalArgumentException("消息不能为空");
            if (t.length() > 50) t = t.substring(0, 50);

            Player p = g.getPlayers().stream()
                    .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                    .findFirst().orElse(null);

            ChatMessage m = new ChatMessage();
            g.setChatSeq(g.getChatSeq() + 1);
            m.setId(g.getChatSeq());
            m.setSeat(p != null ? p.getSeat() : -1);
            m.setKind(p != null ? "PLAYER" : "WATCHER");
            m.setName(p != null ? p.getName() : (nickname == null || nickname.isBlank() ? "观众" : nickname.trim()));
            m.setText(t);
            m.setTime(System.currentTimeMillis());
            g.getChat().add(m);
            if (g.getChat().size() > 100) g.getChat().remove(0);
            g.touch();
        }
    }

    /** 选将：每名玩家从自己的候选武将（当前批 + 重随前的上一批）中选一个，全部选完自动开局 */
    public void chooseGeneral(String roomId, String playerId, String general) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.pickGeneral(g, playerId, general);
        }
    }

    /** 取消选将：清空已选武将，回到候选列表重新选择 */
    public void unchooseGeneral(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.unpickGeneral(g, playerId);
        }
    }

    /** 发起投降投票：同阵营队友全票同意才生效 */
    public void surrender(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.surrender(g, playerId);
        }
    }

    /** 投降表决 */
    public void surrenderVote(String roomId, String playerId, boolean agree) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.surrenderVote(g, playerId, agree);
        }
    }

    /** 发起人撤回投降投票 */
    public void surrenderWithdraw(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.surrenderWithdraw(g, playerId);
        }
    }

    /** 离开房间：等待中直接离开（房主退出则解散）；对局中退出视为阵亡，游戏继续 */
    public void leave(String roomId, String playerId) {
        Game g = rooms.get(roomId);
        if (g == null) return;
        synchronized (g) {
            Player p = g.getPlayers().stream()
                    .filter(x -> java.util.Objects.equals(x.getPlayerId(), playerId))
                    .findFirst().orElse(null);
            if (p == null) return;

            // 等待开局：房主退出即解散，其他人退出后重排座位
            if (g.getStatus() == GameStatus.WAITING) {
                if (p.getSeat() == g.getHostSeat()) {
                    rooms.remove(roomId);
                    return;
                }
                g.getPlayers().remove(p);
                for (int i = 0; i < g.getPlayers().size(); i++) {
                    g.getPlayers().get(i).setSeat(i);
                }
                g.setHostSeat(0);
                g.log("【" + p.getName() + "】离开房间");
                g.touch();
                return;
            }

            if (g.getStatus() == GameStatus.FINISHED) return;

            // 选将阶段房主退出（主公未定局）直接解散，其余玩家退回大厅
            if (g.getStatus() == GameStatus.CHOOSING && p.getSeat() == g.getHostSeat()) {
                rooms.remove(roomId);
                return;
            }

            GameEngine.quit(g, playerId);
            transferHost(g);

            // 所有人都退出了，房间直接销毁
            boolean anyLeft = g.getPlayers().stream().anyMatch(x -> x.isAlive() && !x.isQuit());
            if (!anyLeft) rooms.remove(roomId);
        }
    }

    /** 房主退出后把房主转给下一位存活玩家 */
    private void transferHost(Game g) {
        Player host = g.playerAt(g.getHostSeat());
        if (host != null && host.isAlive() && !host.isQuit()) return;
        g.getPlayers().stream()
                .filter(x -> x.isAlive() && !x.isQuit())
                .min(java.util.Comparator.comparingInt(Player::getSeat))
                .ifPresent(x -> g.setHostSeat(x.getSeat()));
    }

    public void dissolve(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            Player host = g.playerAt(g.getHostSeat());
            if (host != null && !playerId.equals(host.getPlayerId())) {
                throw new IllegalArgumentException("只有房主可以解散房间");
            }
            rooms.remove(roomId);
        }
    }

    public List<Map<String, Object>> listRooms() {
        return rooms.values().stream()
                // 单人的人机对战房不打扰大厅；多人房补了电脑仍然展示，方便其他人加入
                .filter(g -> {
                    long humans = g.getPlayers().stream().filter(x -> !x.isRobot() && !x.isQuit()).count();
                    boolean hasRobot = g.getPlayers().stream().anyMatch(Player::isRobot);
                    return !(hasRobot && humans <= 1);
                })
                .map(g -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("roomId", g.getRoomId());
                    m.put("playerCount", (int) g.getPlayers().stream().filter(x -> !x.isQuit()).count());
                    m.put("robotCount", (int) g.getPlayers().stream().filter(Player::isRobot).count());
                    m.put("maxPlayers", g.isDragonTiger() ? 4 : g.isDouDizhu() ? 3 : maxPlayers);
                    m.put("dragonTiger", g.isDragonTiger());
                    m.put("douDizhu", g.isDouDizhu());
                    m.put("status", g.getStatus().name());
                    m.put("statusCn", g.getStatus().getCn());
                    Player h = g.playerAt(g.getHostSeat());
                    m.put("host", h == null ? "" : h.getName());
                    m.put("freeMode", g.isFreeMode());
                    m.put("generalPool", GameEngine.poolModeOf(g));
                    m.put("generalPoolCn", GameEngine.poolCn(GameEngine.poolModeOf(g)));
                    return m;
                }).collect(Collectors.toList());
    }

    // ==================== 操作 ====================

    /** 供机器人驱动遍历房间（返回实时视图） */
    public java.util.Collection<Game> activeGames() {
        return rooms.values();
    }

    public void play(String roomId, String playerId, Integer cardId, Integer extraCardId,
                     List<Integer> targets) {
        play(roomId, playerId, cardId, extraCardId, targets, false);
    }

    public void play(String roomId, String playerId, Integer cardId, Integer extraCardId,
                     List<Integer> targets, boolean asFire) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.playCard(g, seatOf(g, playerId), cardId, extraCardId, targets, asFire);
        }
    }

    public void respond(String roomId, String playerId, Integer cardId, List<Integer> cardIds) {
        respond(roomId, playerId, cardId, cardIds, false);
    }

    public void respond(String roomId, String playerId, Integer cardId, List<Integer> cardIds,
                        boolean asFire) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.respond(g, seatOf(g, playerId), cardId, cardIds, asFire);
        }
    }

    /** 顺手牵羊 / 过河拆桥：提交挑选的牌 */
    public void pickCard(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            if (cardId == null) throw new IllegalArgumentException("请选择一张牌");
            GameEngine.pickCard(g, seatOf(g, playerId), cardId);
        }
    }

    public void useSkill(String roomId, String playerId, String skill,
                         List<Integer> cardIds, List<Integer> targets, Integer amount) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.useSkill(g, seatOf(g, playerId), skill, cardIds, targets, amount);
        }
    }

    public void endPlay(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.endPlayPhase(g, seatOf(g, playerId));
        }
    }

    /** 重铸【铁索连环】：弃置该牌并摸一张 */
    public void recast(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.recast(g, seatOf(g, playerId), cardId);
        }
    }

    /** 【木牛流马】补粮：cardId 为要扣置的手牌；toSeat 不为空时转移整张宝物及全部粮 */
    public void liang(String roomId, String playerId, Integer cardId, Integer toSeat) {
        if (cardId == null) throw new IllegalArgumentException("请选择要扣置的手牌");
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.liang(g, seatOf(g, playerId), cardId, toSeat);
        }
    }

    public void discard(String roomId, String playerId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.discardCards(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 神·诸葛亮【七星】起始选牌 */
    public void qixingInit(String roomId, String playerId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.qixingInit(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 神·诸葛亮【七星】摸牌阶段替换 */
    public void qixingReplace(String roomId, String playerId,
                              List<Integer> cardIds, List<Integer> starIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.qixingReplace(g, seatOf(g, playerId), cardIds, starIds);
        }
    }

    /** 神·吕蒙【涉猎】：选择亮出的牌；空集合表示不发动 */
    public void shelie(String roomId, String playerId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shelie(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 神·吕蒙【攻心】：处置展示的红桃牌 */
    public void gongxin(String roomId, String playerId, Integer cardId, String choice) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.gongxin(g, seatOf(g, playerId), cardId, choice);
        }
    }

    /** 祝融【烈刃】：拼点选牌；cardId=null 表示放弃 */
    public void lieren(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.lieren(g, seatOf(g, playerId), cardId);
        }
    }

    /** 张辽【突袭】：targetSeats 为空表示放弃突袭、正常摸牌 */
    public void congjian(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.congjian(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    public void kuanggu(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.kuanggu(g, seatOf(g, playerId), option);
        }
    }

    public void tuxi(String roomId, String playerId, List<Integer> targetSeats) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tuxi(g, seatOf(g, playerId), targetSeats);
        }
    }

    /** 夏侯惇【刚烈】：active=true 进行判定 */
    public void ganglie(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.ganglie(g, seatOf(g, playerId), active);
        }
    }

    /** 夏侯惇【刚烈】：伤害来源选择 1=弃两张手牌 / 2=受 1 点伤害 */
    public void ganglieChoice(String roomId, String playerId, Integer choice) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.ganglieChoice(g, seatOf(g, playerId), choice);
        }
    }

    /** 神·华佗【滤心】：1=令目标摸 X 张牌，2=令目标随机弃 X 张手牌 */
    public void lvxinChoice(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.lvxinChoice(g, seatOf(g, playerId), option);
        }
    }

    /** 华雄【耀武】：伤害来源选择 1=回复 1 点体力 / 2=摸 1 张牌 */
    public void yaowu(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.yaowu(g, seatOf(g, playerId), option);
        }
    }

    /** 陆逊【连营】：active=true 失去最后的手牌后摸一张 */
    public void lianying(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.lianying(g, seatOf(g, playerId), active);
        }
    }

    /** 张角【鬼道】：打出一张黑色牌替换判定牌（cardId 为空表示放弃） */
    public void guidao(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guidao(g, seatOf(g, playerId), cardId);
        }
    }

    /** 诸葛亮【观星】：调整牌堆顶 X 张牌 */
    public void guanxing(String roomId, String playerId, java.util.List<Integer> topOrder,
                         java.util.List<Integer> bottomOrder) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guanxing(g, seatOf(g, playerId), topOrder, bottomOrder);
        }
    }

    /** 大乔【流离】：弃牌并转移【杀】（cardId 为空表示放弃） */
    public void liuli(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.liuli(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 小乔【天香】第一步：弃红桃牌并选转移目标（cardId 为空表示放弃，伤害照常结算） */
    public void tianxiang(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tianxiang(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 小乔【天香】第二步：选项一 / 选项二 */
    public void tianxiangChoice(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tianxiangChoice(g, seatOf(g, playerId), option);
        }
    }

    /** 张角【雷击】：选择判定目标（targetSeat 为空表示放弃） */
    public void leiji(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.leiji(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 张角【黄天】：群势力角色把一张【闪】/【闪电】交给张角 */
    public void huangtian(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.huangtian(g, seatOf(g, playerId), cardId);
        }
    }

    /** 周瑜【反间】：目标选择一种花色 */
    public void fanjianSuit(String roomId, String playerId, String suit) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.fanjianSuit(g, seatOf(g, playerId), suit);
        }
    }

    /** 许褚【裸衣】：active=true 少摸一张并让本回合杀 / 决斗伤害 +1 */
    public void luoyi(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.luoyi(g, seatOf(g, playerId), active);
        }
    }

    /** 斗地主地主【飞扬】：弃两张手牌，跳过一种判定（judgeCardId 为空表示放弃） */
    public void feiyang(String roomId, String playerId, Integer judgeCardId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.feiyang(g, seatOf(g, playerId), judgeCardId, cardIds);
        }
    }

    /** 鲁肃【好施】：是否多摸两张 */
    public void haoshi(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.haoshi(g, seatOf(g, playerId), active);
        }
    }

    /** 鲁肃【好施】：交出 N 张手牌给手牌最少的角色 */
    public void haoshiGive(String roomId, String playerId, List<Integer> cardIds, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.haoshiGive(g, seatOf(g, playerId), cardIds, targetSeat);
        }
    }

    /** 鲁肃【缔盟】：弃 X 张牌后交换两名角色的手牌 */
    public void dimeng(String roomId, String playerId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.dimeng(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 张郃【巧变】：弃一张手牌跳过当前阶段 */
    public void qiaobian(String roomId, String playerId, List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.qiaobian(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 张郃【巧变】：跳过摸牌后拿 1-2 名角色各一张手牌 */
    public void qiaobianTake(String roomId, String playerId, List<Integer> targetSeats) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.qiaobianTake(g, seatOf(g, playerId), targetSeats);
        }
    }

    /** 张郃【巧变】：跳过出牌后移动场上一张牌 */
    public void qiaobianMove(String roomId, String playerId, Integer moveCardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.qiaobianMove(g, seatOf(g, playerId), moveCardId, targetSeat);
        }
    }

    /** 邓艾【屯田】：是否判定 */
    public void tuntian(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tuntian(g, seatOf(g, playerId), active);
        }
    }

    /** 邓艾【急袭】：把一张【田】当【顺手牵羊】使用 */
    public void jixi(String roomId, String playerId, Integer tianCardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jixi(g, seatOf(g, playerId), tianCardId, targetSeat);
        }
    }

    /** 开局换牌：是否弃掉全部初始手牌并重新摸等量牌 */
    public void mulligan(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.mulligan(g, seatOf(g, playerId), active);
        }
    }

    /** 斗地主【叫分抢地主】：score=0 不叫，1/2/3 叫分（必须高于当前最高分） */
    public void bid(String roomId, String playerId, Integer score) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bid(g, seatOf(g, playerId), score == null ? 0 : score);
        }
    }

    /** 按房间号取房间（登录校验用） */
    public Game room(String roomId) {
        return mustGet(roomId);
    }

    /** 夏侯渊【神速】：选择至多三项，并给出第 2 项要弃置的装备牌 */
    public void shensu(String roomId, String playerId, java.util.List<Integer> choices,
                       Integer equipCardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shensu(g, seatOf(g, playerId), choices, equipCardId);
        }
    }

    /** 夏侯渊【神速】：为一张虚拟【杀】选择目标 */
    public void shensuTarget(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shensuTarget(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 曹仁【据守】：是否翻面摸四张牌 */
    public void jushou(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jushou(g, seatOf(g, playerId), active);
        }
    }

    /** 曹仁【据守】：弃非装备牌 / 使用装备牌 */
    public void jushouChoice(String roomId, String playerId, Integer option, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jushouChoice(g, seatOf(g, playerId), option, cardId);
        }
    }

    /** 曹仁【解围】：弃一张牌并移动场上的一张牌；cardId 为空表示放弃 */
    public void jiewei(String roomId, String playerId, Integer cardId,
                       Integer moveCardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jiewei(g, seatOf(g, playerId), cardId, moveCardId, targetSeat);
        }
    }

    /** 界·徐盛【破军】：选择扣置的牌；空列表表示不发动 */
    public void pojun(String roomId, String playerId, java.util.List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.pojun(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 于吉【蛊惑】：扣置一张手牌并声明牌名，令一名其他角色质疑 */
    public void guhuo(String roomId, String playerId, Integer cardId, String declaredType,
                      Integer questionSeat, java.util.List<Integer> targets) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guhuo(g, seatOf(g, playerId), cardId, declaredType, questionSeat, targets);
        }
    }

    /** 于吉【蛊惑】：质疑者选择是否质疑 */
    public void guhuoAsk(String roomId, String playerId, boolean doubt) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guhuoAsk(g, seatOf(g, playerId), doubt);
        }
    }

    /** 荀彧【驱虎】：与一名体力值大于自己的角色拼点 */
    public void quhu(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.quhu(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 荀彧【驱虎】：被拼点角色选牌 */
    public void quhuResp(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.quhuResp(g, seatOf(g, playerId), cardId);
        }
    }

    /** 荀彧【驱虎】：拼点赢后选择伤害目标 */
    public void quhuDamage(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.quhuDamage(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 荀彧【节命】：选择摸牌角色 */
    public void jieming(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jieming(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 庞统【涅槃】：是否发动限定技 */
    public void nieyu(String roomId, String playerId, boolean use) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.nieyu(g, seatOf(g, playerId), use);
        }
    }

    /** 太史慈【天义】：与一名角色拼点 */
    public void tianyi(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tianyi(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 太史慈【天义】：被拼点角色选牌 */
    public void tianyiResp(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tianyiResp(g, seatOf(g, playerId), cardId);
        }
    }

    /** 颜良文丑【双雄】：是否放弃摸牌并判定 */
    public void shuangxiong(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shuangxiong(g, seatOf(g, playerId), active);
        }
    }

    /** 董卓【崩坏】：失去 1 点体力或减 1 点体力上限 */
    public void bengkui(String roomId, String playerId, Integer option) {
        if (option == null) throw new IllegalArgumentException("【崩坏】请选择一项");
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bengkui(g, seatOf(g, playerId), option);
        }
    }

    /** 董卓【暴虐】：是否进行判定 */
    public void baonue(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.baonue(g, seatOf(g, playerId), active);
        }
    }

    /** 刘禅【享乐】：弃一张基本牌，否则此【杀】无效 */
    public void xiangle(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.xiangle(g, seatOf(g, playerId), cardId);
        }
    }

    /** 刘禅【放权】：是否跳过出牌阶段 */
    public void fangquan(String roomId, String playerId, Boolean skip) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.fangquan(g, seatOf(g, playerId), Boolean.TRUE.equals(skip));
        }
    }

    /** 刘禅【放权】：结束阶段弃牌并指定额外回合目标 */
    public void fangquanEnd(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.fangquanEnd(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 主公技【激将】：发起 / 蜀势力角色响应 */
    public void jijiang(String roomId, String playerId, Integer cardId, List<Integer> targets) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jijiang(g, seatOf(g, playerId), cardId, targets);
        }
    }

    /** 孙策【制霸】：吴势力角色发起拼点 */
    public void zhibaa(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zhibaa(g, seatOf(g, playerId), cardId);
        }
    }

    /** 孙策【制霸】：是否拒绝拼点 */
    public void zhibaaAccept(String roomId, String playerId, Boolean accept) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zhibaaAccept(g, seatOf(g, playerId), Boolean.TRUE.equals(accept));
        }
    }

    /** 孙策【制霸】：孙策选择拼点牌 */
    public void zhibaaResp(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zhibaaResp(g, seatOf(g, playerId), cardId);
        }
    }

    /** 势邓艾【屯田】：消耗蓄力点并让目标获得红桃牌 */
    public void shiTuntian(String roomId, String playerId, Integer consumed, List<Integer> targets) {
        if (consumed == null) throw new IllegalArgumentException("请选择消耗的蓄力点");
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shiTuntian(g, seatOf(g, playerId), consumed, targets);
        }
    }

    /** 势邓艾【急袭】：弃当前回合角色一张牌并使用虚拟【顺手牵羊】 */
    public void shiJixi(String roomId, String playerId, Integer costCardId, List<Integer> targets) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shiJixi(g, seatOf(g, playerId), costCardId, targets);
        }
    }

    /** 张昭张纮【直谏】：装备牌置入其他角色装备区 */
    public void zhijian(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zhijian(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 张昭张纮【固政】：选择返还的牌 */
    public void guzheng(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guzheng(g, seatOf(g, playerId), cardId);
        }
    }

    /** 左慈【化身】：选择 / 保持亮出的化身牌 */
    public void huashen(String roomId, String playerId, String general) {
        huashen(roomId, playerId, general, null);
    }

    public void huashen(String roomId, String playerId, String general, String skill) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.huashen(g, seatOf(g, playerId), general, skill);
        }
    }

    /** 斗地主：农民阵亡奖励 */
    public void farmerReward(String roomId, String playerId, Boolean draw) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.farmerReward(g, seatOf(g, playerId), Boolean.TRUE.equals(draw));
        }
    }

    /** 左慈【新生】：是否将游戏外武将牌置入化身牌堆 */
    public void xinsheng(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.xinsheng(g, seatOf(g, playerId), Boolean.TRUE.equals(active));
        }
    }

    /** 严颜【拒战】：回答阳 / 阴询问 */
    public void juzhan(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.juzhan(g, seatOf(g, playerId), Boolean.TRUE.equals(active));
        }
    }

    /** 神·张角【三首】：是否亮牌防止伤害 */
    public void sanshao(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.sanshao(g, seatOf(g, playerId), Boolean.TRUE.equals(active));
        }
    }

    /** 神·张角【肆军】：准备阶段是否发动 */
    public void sijun(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.sijun(g, seatOf(g, playerId), Boolean.TRUE.equals(active));
        }
    }

    /** 神·张角【天劫】：选择至多三名角色 */
    public void tianjie(String roomId, String playerId, java.util.List<Integer> targets) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.tianjie(g, seatOf(g, playerId), targets);
        }
    }

    /** 族荀采【烈誓】：主动选择一项并指定目标 */
    public void lieshi(String roomId, String playerId, Integer option, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.lieshi(g, seatOf(g, playerId), option == null ? 0 : option, targetSeat);
        }
    }

    /** 族荀采【烈誓】：被指定角色选择另一项 */
    public void lieshiOther(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.lieshiOther(g, seatOf(g, playerId), option == null ? 0 : option);
        }
    }

    /** 族荀采【蹈节】：失去体力 / 锁定技，令同族角色获得此牌 */
    public void daojie(String roomId, String playerId, String loseSkill, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.daojie(g, seatOf(g, playerId), loseSkill, targetSeat);
        }
    }

    /** 族钟琰【观骨】：开始观看（viewCount 为选择观看的张数，1~4） */
    public void guangu(String roomId, String playerId, Integer targetSeat, Integer viewCount) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guangu(g, seatOf(g, playerId), targetSeat, viewCount);
        }
    }

    /** 族钟琰【观骨】：选择一张观看牌 */
    public void guanguChoose(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.guanguChoose(g, seatOf(g, playerId), cardId);
        }
    }

    /** 族钟琰【保族】：是否发动 */
    public void baozu(String roomId, String playerId, Boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.baozu(g, seatOf(g, playerId), Boolean.TRUE.equals(active));
        }
    }

    /** 族荀淑【神君】：选择牌名和目标 */
    public void shenjun(String roomId, String playerId, String name, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.shenjun(g, seatOf(g, playerId), name, targetSeat);
        }
    }

    /** 族王淩【驳龙】：开始 */
    public void bolong(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bolong(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 族王淩【驳龙】：目标选择 */
    public void bolongChoice(String roomId, String playerId, Integer option) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bolongChoice(g, seatOf(g, playerId), option);
        }
    }

    /** 族王淩【驳龙】：发动者交牌 */
    public void bolongGive(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bolongGive(g, seatOf(g, playerId), cardId);
        }
    }

    /** 族王淩【驳龙】：目标交牌 */
    public void bolongTake(String roomId, String playerId, java.util.List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.bolongTake(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 姜维【志继】：选择回复体力或摸牌，然后减体力上限并获得观星 */
    public void zhiji(String roomId, String playerId, Integer option) {
        if (option == null) throw new IllegalArgumentException("【志继】请选择一项");
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zhiji(g, seatOf(g, playerId), option);
        }
    }

    /** 曹丕【行殇】：是否获得阵亡角色的所有牌 */
    public void xingshang(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.xingshang(g, seatOf(g, playerId), active);
        }
    }

    /** 曹丕【放逐】：令一名其他角色摸牌并翻面；targetSeat 为空表示不发动 */
    public void fangzhu(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.fangzhu(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 曹丕【颂威】：是否令主公摸一张牌 */
    public void songwei(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.songwei(g, seatOf(g, playerId), active);
        }
    }

    /** 孙坚【英魂】：active=false 放弃；mode=1 令其摸 X 弃 1，mode=2 令其摸 1 弃 X */
    public void yinghun(String roomId, String playerId, boolean active,
                        Integer mode, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.yinghun(g, seatOf(g, playerId), active, mode, targetSeat);
        }
    }

    /** 孟获【再起】：是否放弃摸牌改为亮牌回血 */
    public void zaiqi(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.zaiqi(g, seatOf(g, playerId), active);
        }
    }

    /** 庞德【鞬出】：弃置目标的一张牌；cardId 为空表示不发动 */
    public void jiandu(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jiandu(g, seatOf(g, playerId), cardId);
        }
    }

    /** 贾诩【乱武】：cardId / targetSeat 为空表示失去 1 点体力 */
    public void luanwu(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.luanwu(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 妖·周泰【断脉】：指定一名角色；targetSeat 为空表示不发动 */
    public void duanmai(String roomId, String playerId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.duanmai(g, seatOf(g, playerId), targetSeat);
        }
    }

    /** 周泰【奋激】：是否发动 */
    public void fenji(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.fenji(g, seatOf(g, playerId), active);
        }
    }

    /** 武·陆逊【雄幕】：是否发动 */
    public void xiongmStart(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.xiongmStart(g, seatOf(g, playerId), active);
        }
    }

    /** 武·陆逊【雄幕】：把选中的手牌随机置入牌堆并换取等量 8 点牌 */
    public void xiongmPut(String roomId, String playerId, java.util.List<Integer> cardIds) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.xiongmPut(g, seatOf(g, playerId), cardIds);
        }
    }

    /** 神·姜维【九伐】：是否发动 */
    public void jiufaStart(String roomId, String playerId, boolean active) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jiufaStart(g, seatOf(g, playerId), active);
        }
    }

    /** 神·姜维【九伐】：选择获得的牌；cardId 为空表示放弃剩余选牌 */
    public void jiufaPick(String roomId, String playerId, Integer cardId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.jiufaPick(g, seatOf(g, playerId), cardId);
        }
    }

    /** 郭嘉【遗计】：把亮出的一张牌交给指定座位；cardId / targetSeat 为空表示放弃 */
    public void yiji(String roomId, String playerId, Integer cardId, Integer targetSeat) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.yiji(g, seatOf(g, playerId), cardId, targetSeat);
        }
    }

    /** 神·诸葛亮结束阶段：结束回合（放弃剩余狂风 / 大雾） */
    public void endPhase(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            GameEngine.endPhaseTurn(g, seatOf(g, playerId));
        }
    }

    // ==================== 状态 ====================

    public GameStateVO state(String roomId, String playerId) {
        Game g = mustGet(roomId);
        synchronized (g) {
            return buildState(g, playerId);
        }
    }

    private GameStateVO buildState(Game g, String playerId) {
        GameStateVO vo = new GameStateVO();
        vo.setRoomId(g.getRoomId());
        vo.setStatus(g.getStatus().name());
        vo.setStatusCn(g.getStatus().getCn());
        vo.setPhase(g.getPhase().name());
        vo.setPhaseCn(g.getPhase().getCn());
        vo.setRound(g.getRound());
        vo.setCurrentSeat(g.getCurrent());
        vo.setWinner(g.getWinner());
        vo.setDeckCount(g.getDeck().size());
        vo.setDiscardCount(g.getDiscard().size());
        vo.setPlayerCount((int) g.getPlayers().stream().filter(x -> !x.isQuit()).count());
        vo.setHostSeat(g.getHostSeat());
        vo.setFreeMode(g.isFreeMode());
        vo.setGeneralTotal(GameEngine.ALL_GENERALS.size());
        vo.setGeneralPool(GameEngine.poolModeOf(g));
        vo.setGeneralPoolCn(GameEngine.poolCn(GameEngine.poolModeOf(g)));
        vo.setDragonTiger(g.isDragonTiger());
        vo.setDouDizhu(g.isDouDizhu());
        vo.setDizhuSeat(g.getDizhuSeat());
        vo.setBaseScore(g.getBaseScore());
        vo.setBids(g.getBids() == null ? new int[0] : g.getBids().clone());
        vo.setUpdatedAt(g.getUpdatedAt());

        StatsVO stats = new StatsVO();
        stats.setRound(g.getRound());
        stats.setTotalPlayers(g.getPlayers().size());
        stats.setAliveCount((int) g.getPlayers().stream().filter(x -> x.isAlive() && !x.isQuit()).count());
        stats.setTotalDamage(g.getPlayers().stream().mapToInt(Player::getDamageDealt).sum());
        stats.setTotalKills((int) g.getPlayers().stream().filter(x -> !x.isAlive()).count());
        vo.setStats(stats);
        vo.setLog(new ArrayList<>(g.getLog()));
        vo.setLogs(new ArrayList<>(g.getLogs()));
        vo.setInteractions(new ArrayList<>(g.getInteractions()));
        vo.setChat(new ArrayList<>(g.getChat()));
        vo.setArrows(g.getArrows());

        Player me = g.getPlayers().stream()
                .filter(p -> Objects.equals(p.getPlayerId(), playerId))
                .findFirst().orElse(null);
        if (me != null) {
            vo.setMySeat(me.getSeat());
            vo.setMyRole(me.getRole() == null ? null : me.getRole().name());
            vo.setMyRoleCn(me.getRole() == null ? null : me.getRole().getCn());
            vo.setHand(me.getHand().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));
            // 自己的粮：可以像手牌一样使用 / 打出
            vo.setLiang(me.getLiang().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));
            vo.setCanHuangtian(GameEngine.canHuangtian(g, me));
            Player ht = GameEngine.huangtianTarget(g);
            vo.setHuangtianSeat(ht == null ? -1 : ht.getSeat());
            vo.setCanSurrender(GameEngine.canSurrender(g, me));
            vo.setSurrenderCooldown(GameEngine.surrenderCooldown(g, me));
            vo.setSurrenderPending(!g.getSurrenderDeathSeats().isEmpty());
            vo.setCanReroll(g.getStatus() == GameStatus.CHOOSING
                    && !g.isFreeMode()
                    && !me.isGeneralPicked()
                    && me.isAlive()
                    && me.getRerollLeft() > 0);
            vo.setCanLiang(me.isAlive()
                    && me.getTreasure() != null
                    && me.getTreasure().getType() == CardType.MUNIU
                    && !me.isLiangUsed()
                    && g.getStatus() == GameStatus.PLAYING
                    && g.getCurrent() == me.getSeat()
                    && g.getPhase() == Phase.PLAY
                    && !me.isSkipPlay()
                    && !me.getHand().isEmpty());
        }

        com.sgs.model.SurrenderVote sv = g.getSurrender();
        if (sv != null) {
            com.sgs.dto.SurrenderVO svo = new com.sgs.dto.SurrenderVO();
            svo.setId(sv.getId());
            svo.setFaction(sv.getFaction());
            svo.setFactionCn(GameEngine.surrenderFactionCn(g, sv.getFaction()));
            svo.setProposerSeat(sv.getProposerSeat());
            svo.setProposerName(sv.getProposerName());
            svo.setStartRound(sv.getStartRound());
            svo.getAgreeSeats().addAll(sv.getAgreeSeats());
            svo.getWaitSeats().addAll(sv.getWaitSeats());
            svo.getRefuseSeats().addAll(sv.getRefuseSeats());
            svo.setTotal(sv.getAgreeSeats().size()
                    + sv.getWaitSeats().size()
                    + sv.getRefuseSeats().size());
            if (me != null) {
                boolean onSide = me.getSeat() == sv.getProposerSeat()
                        || sv.getAgreeSeats().contains(me.getSeat())
                        || sv.getWaitSeats().contains(me.getSeat())
                        || sv.getRefuseSeats().contains(me.getSeat());
                svo.setMine(onSide);
                svo.setCanVote(sv.getWaitSeats().contains(me.getSeat()));
                svo.setVoted(onSide && !sv.getWaitSeats().contains(me.getSeat()));
            }
            vo.setSurrender(svo);
        }

        boolean revealAll = g.getStatus() == GameStatus.FINISHED;
        boolean choosing = g.getStatus() == GameStatus.CHOOSING;
        for (Player p : g.getPlayers()) {
            PlayerVO pv = new PlayerVO();
            pv.setSeat(p.getSeat());
            pv.setName(p.getName());
            boolean selfSeat = me != null && me.getSeat() == p.getSeat();
            // 选将阶段：主公选定后立即向所有人展示（其他人据此再选），其余人开局前仍隐藏
            boolean lordRevealed = choosing && p.getRole() == Role.LORD && p.isGeneralPicked();
            boolean hideGeneral = choosing && !selfSeat && !lordRevealed;
            if (!hideGeneral) {
                pv.setGeneral(p.getGeneral());
                pv.setGender(p.getGender());
                pv.setKingdom(GeneralInfo.kingdomOf(p));
            }
            pv.setGeneralPicked(p.isGeneralPicked());
            // 候选武将只给本人看
            if (selfSeat) {
                pv.setCandidates(p.getCandidates().stream()
                        .map(RoomService::toCandidateVO).collect(Collectors.toList()));
                pv.setCandidatesOld(p.getCandidatesOld().stream()
                        .map(RoomService::toCandidateVO).collect(Collectors.toList()));
                pv.setRerollLeft(p.getRerollLeft());
            }
            if (!hideGeneral && p.getSkill() != null) {
                pv.setSkill(p.getSkill().name());
                pv.setSkillCn(p.getSkill().getCn());
                pv.setSkillDesc(p.getSkill().getDesc());
                pv.setSkillKind(p.getSkill().getKind().name());
                pv.setSkillUsed(p.isSkillUsed());
            }
            if (!hideGeneral && p.getGeneral() != null) {
                // 以玩家当前实际拥有的技能为准：平襄 / 儒贤会永久失去对应技能
                List<Skill> ownSkills = p.getSkills().isEmpty()
                        ? Skill.allOfGeneral(p.getGeneral()) : p.getSkills();
                pv.setSkills(ownSkills.stream()
                        .map(x -> new SkillVO(x.name(), x.getCn(), x.getDesc(), x.getKind().name()))
                        .collect(Collectors.toList()));
                pv.setGeneralDesc(GeneralInfo.titleOf(p.getGeneral()));
            }
            pv.setHp(p.getHp());
            pv.setMaxHp(p.getMaxHp());
            pv.setHandCount(p.getHand().size());
            pv.setAlive(p.isAlive());
            pv.setQuit(p.isQuit());
            pv.setDamageDealt(p.getDamageDealt());
            pv.setDamageTaken(p.getDamageTaken());
            pv.setKills(p.getKills());
            pv.setCurrent(p.getSeat() == g.getCurrent());
            pv.setYou(me != null && me.getSeat() == p.getSeat());
            pv.setRobot(p.isRobot());
            pv.setChained(p.isChained());
            pv.setFlipped(p.isFlipped());
            // 星的数量人人可见，具体星牌只有本人可见
            pv.setStarCount(p.getStars().size());
            if (me != null && me.getSeat() == p.getSeat()) {
                pv.setStars(p.getStars().stream().map(VoMapper::toCardVO)
                        .collect(Collectors.toList()));
            }
            pv.setNightmareMarks(p.getNightmareMarks());
            pv.setTianrenMarks(p.getTianrenMarks());
            pv.setJiufaCount(p.getJiufaNames().size());
            pv.setJiufaPending(p.isJiufaPending());
            if (me != null && me.getSeat() == p.getSeat()) {
                pv.setJiufaNames(new ArrayList<>(p.getJiufaNames()));
            }
            pv.setHandLimitByMaxHp(p.isHandLimitByMaxHp());
            pv.setRuxianActive(p.isRuxianActive());
            pv.setLuoyiActive(p.isLuoyiActive());
            pv.setHujiaCount(p.getHujiaCount());
            pv.setLastUsedPoint(p.getLastUsedPoint());
            pv.setPojunCount(p.getPojunCount());
            pv.setChuangCount(p.getChuangCount());
            pv.setChuangCards(p.getChuangCards().stream()
                    .map(VoMapper::toCardVO).collect(Collectors.toList()));
            pv.setDuanmaiArmed(p.isDuanmaiArmed());
            pv.setDuanmaiActive(p.isDuanmaiActive());
            pv.setXiongluanUsed(p.isXiongluanUsed());
            pv.setLuanwuUsed(p.isLuanwuUsed());
            pv.setXiongluanTargetSeat(p.getXiongluanTargetSeat());
            Player lockOwner = p.getHandLockedBySeat() >= 0 ? g.playerAt(p.getHandLockedBySeat()) : null;
            pv.setHandLocked(lockOwner != null && lockOwner.isAlive()
                    && p.getHandLockedRound() == g.getRound()
                    && g.getCurrent() == p.getHandLockedBySeat());
            pv.setJudgeDisabled(p.isJudgeDisabled());
            pv.setDimengUsed(p.isDimengUsed());
            pv.setTianCount(p.getTianCards().size());
            pv.setTian(p.getTianCards().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));
            pv.setEquipDisabled(p.isEquipDisabled());
            pv.setQimouUsed(p.isQimouUsed());
            pv.setQuhuUsed(p.isQuhuUsed());
            pv.setTianyiUsed(p.isTianyiUsed());
            pv.setTianyiWin(p.isTianyiWin());
            pv.setTianyiFailed(p.isTianyiFailed());
            pv.setNieyuUsed(p.isNieyuUsed());
            pv.setShuangxiongActive(p.isShuangxiongActive());
            pv.setShuangxiongRed(p.isShuangxiongRed());
            pv.setShuangxiongUsed(p.isShuangxiongUsed());
            pv.setTiaoxinUsed(p.isTiaoxinUsed());
            pv.setTiaoxinInRange(me != null && me.isAlive() && p.isAlive()
                    && GameEngine.inAttackRange(g, p, me));
            pv.setFangquanSkipped(p.isFangquanSkipped());
            pv.setRuoyuUsed(p.isRuoyuUsed());
            pv.setHunziUsed(p.isHunziUsed());
            pv.setZhibaaUsed(p.isZhibaaUsed());
            pv.setShiCharge(p.getShiCharge());
            pv.setShiChargeMax(p.getShiChargeMax());
            pv.setShiTuntianUsed(p.isShiTuntianUsed());
            // 左慈：亮出的化身牌与获得的技能公开；具体化身牌列表只有本人可见
            pv.setHuashenCount(p.getHuashenCards().size());
            pv.setHuashenRevealed(p.getHuashenRevealed());
            pv.setHuashenSkill(p.getHuashenSkill() == null ? null : p.getHuashenSkill().getCn());
            if (me != null && me.getSeat() == p.getSeat()) {
                pv.setHuashenCards(new ArrayList<>(p.getHuashenCards()));
            }
            pv.setJuzhanYang(p.isJuzhanYang());
            pv.setHuangMarks(p.getHuangMarks());
            pv.setLieshiUsed(p.isLieshiUsed());
            pv.setDaojieUsed(p.isDaojieUsed());
            pv.setGuanguUsed(p.isGuanguUsed());
            pv.setGuanguYang(p.isGuanguYang());
            pv.setGuanguViewed(p.getGuanguViewed());
            // 啸咏「首出」展示：仅自己的回合下发首出字数（与奇谋同口径），其他时刻为空
            pv.setUsedNameLengths(g.getCurrent() == p.getSeat()
                    ? new ArrayList<>(p.getUsedNameLengths()) : new ArrayList<>());
            pv.setBaozuUsed(p.isBaozuUsed());
            pv.setShenjunCount(p.getShenjunCards().size());
            pv.setShenjunNames(new ArrayList<>(p.getShenjunNames()));
            pv.setShenjunUsed(p.isShenjunUsed());
            pv.setBolongUsed(p.isBolongUsed());
            // 奇谋的距离/出杀加成只在发动当回合、且仍是自己回合时生效
            pv.setQimouX(p.getQimouRound() == g.getRound() && g.getCurrent() == p.getSeat()
                    ? p.getQimouX() : 0);
            pv.setFireDamageBonus(p.getFireDamageBonus());
            pv.setNonThunderImmune(p.isNonThunderImmune());
            pv.setEquips(p.getAllEquips().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));
            // 粮的数量人人可见，具体是什么牌只有本人可见
            pv.setLiangCount(p.getLiang().size());
            if (me != null && me.getSeat() == p.getSeat()) {
                pv.setLiang(p.getLiang().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));
            }
            pv.setJudges(p.getJudges().stream().map(VoMapper::toCardVO).collect(Collectors.toList()));

            boolean showRole = revealAll || !p.isAlive()
                    || (me != null && me.getSeat() == p.getSeat())
                    || p.getRole() == Role.LORD || g.getStatus() == GameStatus.WAITING
                    || g.isDragonTiger(); // 龙虎斗阵营公开
            if (showRole && p.getRole() != null) {
                pv.setRole(p.getRole().name());
                pv.setRoleCn(p.getRole().getCn());
            }

            if (me != null && me.isAlive() && p.isAlive() && me.getSeat() != p.getSeat()) {
                pv.setDistance(GameEngine.distance(g, me, p));
                pv.setInAttackRange(GameEngine.inAttackRange(g, me, p));
            }
            vo.getPlayers().add(pv);
        }

        // 身份清单：只在开局后填充，前端仅用于在浏览器控制台打印（界面不展示）
        if (g.getStatus() == GameStatus.PLAYING || g.getStatus() == GameStatus.FINISHED) {
            for (Player p : g.getPlayers()) {
                vo.getRoleList().add("座位" + p.getSeat() + " " + p.getName()
                        + "（" + (p.getGeneral() == null ? "?" : p.getGeneral()) + "）"
                        + (p.getRole() == null ? "?" : p.getRole().getCn()));
            }
        }

        Pending pd = g.getPending();
        if (pd != null) {
            PendingVO pv = new PendingVO();
            boolean askSelf = me != null && me.getSeat() == pd.getSeat();
            // 无懈询问不暴露正在问谁，也不暴露对方手里有几张无懈（否则等于公开情报）
            boolean hideNullify = pd.getType() == Pending.Type.NULLIFY && !askSelf;
            pv.setUid(pd.getUid());
            pv.setType(pd.getType().name());
            pv.setSeat(hideNullify ? -1 : pd.getSeat());
            pv.setPrompt(hideNullify ? "等待有无懈可击的玩家行动" : pd.getPrompt());
            pv.setNeed(pd.getNeed());
            pv.setMinNeed(pd.getMinNeed());
            pv.setMaxNeed(pd.getMaxNeed());
            pv.setOptions(hideNullify ? new ArrayList<>() : new ArrayList<>(pd.getOptions()));
            pv.setStarOptions(new ArrayList<>(pd.getStarOptions()));
            pv.setSeatOptions(new ArrayList<>(pd.getSeatOptions()));
            pv.setGeneralOptions(new ArrayList<>(pd.getGeneralOptions()));
            pv.setCurrentGeneral(pd.getCurrentGeneral());
            pv.setGeneralSkillOptions(new java.util.LinkedHashMap<>(pd.getGeneralSkillOptions()));
            pv.setDamageAmount(pd.getDamageAmount());
            pv.setDamageElement(pd.getDamageElement());
            pv.setSkillOptions(new ArrayList<>(pd.getSkillOptions()));
            pv.setSourceSeat(pd.getSourceSeat());
            pv.setTargetSeat(pd.getTargetSeat());
            pv.setDeclaredType(pd.getDeclaredType());
            pv.setYours(askSelf);
            // 攻心、涉猎的临时公开信息只返回给本次询问的响应者
            if (me != null && me.getSeat() == pd.getSeat()) {
                pv.setRevealedCards(pd.getRevealedCards().stream()
                        .map(VoMapper::toCardVO).collect(Collectors.toList()));
            }
            vo.setPending(pv);
        }

        vo.setEndPhaseWaiting(g.isEndPhaseWaiting());
        Player cur = g.currentPlayer();
        if (g.isEndPhaseWaiting() && me != null && cur != null && cur.getSeat() == me.getSeat()
                && me.hasSkill(com.sgs.model.Skill.QIXING) && !me.getStars().isEmpty()) {
            if (!me.isKuangfengUsed()) vo.getEndPhaseSkills().add("KUANGFENG");
            if (!me.isDawuUsed()) vo.getEndPhaseSkills().add("DAWU");
        }
        return vo;
    }

    // ==================== 内部 ====================

    private static CandidateVO toCandidateVO(String general) {
        CandidateVO c = new CandidateVO();
        c.setGeneral(general);
        String gender = GameEngine.genderOf(general);
        c.setGender(gender);
        c.setKingdom(GeneralInfo.kingdomOf(general));
        c.setGenderCn("F".equals(gender) ? "女" : "男");
        c.setHp(GeneralInfo.baseHp(general));
        Skill sk = Skill.ofGeneral(general);
        if (sk != null) {
            c.setSkill(sk.name());
            c.setSkillCn(sk.getCn());
            c.setSkillDesc(sk.getDesc());
            c.setSkillKind(sk.getKind().name());
        }
        c.setSkills(Skill.allOfGeneral(general).stream()
                .map(x -> new SkillVO(x.name(), x.getCn(), x.getDesc(), x.getKind().name()))
                .collect(Collectors.toList()));
        c.setGeneralDesc(GeneralInfo.titleOf(general));
        return c;
    }

    /** 互动道具最小间隔（毫秒） */
    private static final long INTERACT_CD = 1000L;
    private static final java.time.ZoneId ZONE = java.time.ZoneId.of("Asia/Shanghai");
    private static final java.time.format.DateTimeFormatter LOG_TIME =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss");

    /** 向其他玩家扔道具（臭鸡蛋 / 番茄），仅娱乐，不影响牌局 */
    public void interact(String roomId, String playerId, Integer targetSeat, String item) {
        Game g = mustGet(roomId);
        synchronized (g) {
            Player me = g.getPlayers().stream()
                    .filter(x -> Objects.equals(x.getPlayerId(), playerId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
            if (g.getStatus() != com.sgs.model.GameStatus.PLAYING
                    && g.getStatus() != com.sgs.model.GameStatus.CHOOSING) {
                throw new IllegalArgumentException("对局还没开始或已结束，不能互动");
            }
            if (!me.isAlive() || me.isQuit()) {
                throw new IllegalArgumentException("已阵亡或已退出，不能再互动");
            }
            if (targetSeat == null) throw new IllegalArgumentException("请选择要互动的玩家");
            if (targetSeat == me.getSeat()) throw new IllegalArgumentException("不能对自己使用道具");
            Player target = g.getPlayers().stream()
                    .filter(x -> x.getSeat() == targetSeat)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("目标玩家不存在"));

            String cn = Interaction.cnOf(item);
            if (cn == null) throw new IllegalArgumentException("道具不存在：" + item);

            long now = System.currentTimeMillis();
            Long last = g.getLastInteract().get(playerId);
            if (last != null && now - last < INTERACT_CD) {
                throw new IllegalArgumentException("手速太快了，歇一下再扔");
            }
            g.getLastInteract().put(playerId, now);

            Interaction it = new Interaction();
            it.setId(g.getInteractionSeq() + 1);
            g.setInteractionSeq(it.getId());
            it.setFromSeat(me.getSeat());
            it.setFromName(me.getName());
            it.setToSeat(target.getSeat());
            it.setToName(target.getName());
            it.setItem(item);
            it.setItemCn(cn);
            it.setText(me.getName() + " 向 " + target.getName()
                    + (Interaction.isGift(item) ? " 献上" : " 扔了") + cn);
            it.setTime(java.time.LocalTime.now(ZONE).format(LOG_TIME));
            g.getInteractions().add(it);
            if (g.getInteractions().size() > 60) g.getInteractions().remove(0);

            // 同时在局内对话里留一条系统消息，方便回看谁给谁送过什么
            String icon = switch (item) {
                case "FLOWER" -> "🌹 ";
                case "TOMATO" -> "🍅 ";
                default -> "🥚 ";
            };
            ChatMessage m = new ChatMessage();
            g.setChatSeq(g.getChatSeq() + 1);
            m.setId(g.getChatSeq());
            m.setSeat(-1);
            m.setKind("SYSTEM");
            m.setName("系统");
            m.setText(icon + it.getText());
            m.setTime(now);
            g.getChat().add(m);
            if (g.getChat().size() > 100) g.getChat().remove(0);

            g.touch();
        }
    }

    private Game mustGet(String roomId) {
        Game g = rooms.get(roomId);
        if (g == null) throw new IllegalArgumentException("房间不存在或已解散：" + roomId);
        return g;
    }

    private int seatOf(Game g, String playerId) {
        return g.getPlayers().stream()
                .filter(p -> Objects.equals(p.getPlayerId(), playerId))
                .map(Player::getSeat)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("你不在这个房间里"));
    }

    private String safeName(String nickname, int seat) {
        String n = nickname == null ? "" : nickname.trim();
        if (n.isEmpty()) n = "玩家" + (seat + 1);
        if (n.length() > 12) n = n.substring(0, 12);
        return n;
    }

    private String genRoomId() {
        for (int i = 0; i < 50; i++) {
            String id = String.valueOf(100000 + random.nextInt(900000));
            if (!rooms.containsKey(id)) return id;
        }
        return String.valueOf(System.currentTimeMillis() % 1000000);
    }

    /** 每 10 分钟清理长时间无活动的房间 */
    @Scheduled(fixedDelay = 600_000L)
    public void cleanIdleRooms() {
        long deadline = System.currentTimeMillis() - idleMinutes * 60_000L;
        rooms.entrySet().removeIf(e -> e.getValue().getUpdatedAt() < deadline);
    }
}