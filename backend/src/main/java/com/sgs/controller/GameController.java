package com.sgs.controller;

import com.sgs.account.Account;
import com.sgs.account.AuthService;
import com.sgs.account.BeanService;
import com.sgs.common.ApiResult;
import com.sgs.dto.GameStateVO;
import com.sgs.dto.Requests;
import com.sgs.model.Game;
import com.sgs.service.RoomService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/game")
public class GameController {

    private final RoomService roomService;
    private final AuthService auth;
    private final BeanService beans;

    public GameController(RoomService roomService, AuthService auth, BeanService beans) {
        this.roomService = roomService;
        this.auth = auth;
        this.beans = beans;
    }

    /** 创建房间 */
    @PostMapping("/rooms")
    public ApiResult<GameStateVO> create(@RequestBody Requests.Create req,
                                         @RequestHeader(value = "X-Sgs-Token", required = false) String token) {
        boolean douDizhu = "DOU_DIZHU".equalsIgnoreCase(req.getMode());
        Long userId = null;
        if (douDizhu) {
            // 斗地主必须登录 + 欢乐豆够一手底注
            Account a = auth.require(token);
            beans.checkCanEnter(a);
            userId = a.getId();
        }
        var g = roomService.create(req.getNickname(), req.getPlayerId(), req.getRobots(),
                Boolean.TRUE.equals(req.getFreeMode()),
                "DRAGON_TIGER".equalsIgnoreCase(req.getMode()), req.getGeneralPool(),
                douDizhu, userId);
        return ApiResult.ok(roomService.state(g.getRoomId(), req.getPlayerId()));
    }

    /** 加入房间 */
    @PostMapping("/rooms/{roomId}/join")
    public ApiResult<GameStateVO> join(@PathVariable String roomId, @RequestBody Requests.Join req,
                                       @RequestHeader(value = "X-Sgs-Token", required = false) String token) {
        Game room = roomService.room(roomId);
        Long userId = null;
        if (room.isDouDizhu()) {
            Account a = auth.require(token);
            beans.checkCanEnter(a);
            userId = a.getId();
        }
        roomService.join(roomId, req.getPlayerId(), req.getNickname(), userId);
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 斗地主【叫分抢地主】：score=0 不叫，1/2/3 叫分 */
    @PostMapping("/rooms/{roomId}/bid")
    public ApiResult<GameStateVO> bid(@PathVariable String roomId, @RequestBody Requests.Bid req) {
        roomService.bid(roomId, req.getPlayerId(), req.getScore());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 房主切换「自由模式」：全部武将（含稀有武将）任选，用于测试武将 */
    @PostMapping("/rooms/{roomId}/free-mode")
    public ApiResult<GameStateVO> setFreeMode(@PathVariable String roomId, @RequestBody Requests.FreeMode req) {
        roomService.setFreeMode(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getFreeMode()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 房主添加一名电脑玩家（等待开局阶段，最多补到 5 人） */
    @PostMapping("/rooms/{roomId}/add-bot")
    public ApiResult<GameStateVO> addBot(@PathVariable String roomId, @RequestBody Requests.PlayerOnly req) {
        roomService.addBot(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 整组重随一次候选武将（选将阶段，每人一局一次；重随后上一批仍可选） */
    @PostMapping("/rooms/{roomId}/reroll")
    public ApiResult<GameStateVO> reroll(@PathVariable String roomId, @RequestBody Requests.PlayerOnly req) {
        roomService.reroll(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 房主切换武将池：CLASSIC 经典 / STANDARD 标准（无稀有）/ GODS 诸神之战（只有稀有） */
    @PostMapping("/rooms/{roomId}/general-pool")
    public ApiResult<GameStateVO> setGeneralPool(@PathVariable String roomId,
                                                 @RequestBody Requests.GeneralPool req) {
        roomService.setGeneralPool(roomId, req.getPlayerId(), req.getGeneralPool());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 局内聊天 */
    @PostMapping("/rooms/{roomId}/chat")
    public ApiResult<GameStateVO> chat(@PathVariable String roomId, @RequestBody Requests.Chat req) {
        roomService.chat(roomId, req.getPlayerId(), req.getNickname(), req.getText());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 互动道具：向其他玩家扔臭鸡蛋 / 番茄 */
    @PostMapping("/rooms/{roomId}/interact")
    public ApiResult<GameStateVO> interact(@PathVariable String roomId, @RequestBody Requests.Interact req) {
        roomService.interact(roomId, req.getPlayerId(), req.getTargetSeat(), req.getItem());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 选将（开局二选一） */
    @PostMapping("/rooms/{roomId}/choose")
    public ApiResult<GameStateVO> choose(@PathVariable String roomId, @RequestBody Requests.Choose req) {
        roomService.chooseGeneral(roomId, req.getPlayerId(), req.getGeneral());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 取消选将（重新选择） */
    @PostMapping("/rooms/{roomId}/unchoose")
    public ApiResult<GameStateVO> unchoose(@PathVariable String roomId,
                                           @RequestBody Requests.Unchoose req) {
        roomService.unchooseGeneral(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张绣【从谏】：交出一张牌给另一名目标角色（cardId / targetSeat 为空表示放弃） */
    @PostMapping("/rooms/{roomId}/congjian")
    public ApiResult<GameStateVO> congjian(@PathVariable String roomId,
                                           @RequestBody Requests.Congjian req) {
        roomService.congjian(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 界·魏延【狂骨】：1=回复 1 点体力，2=摸一张牌 */
    @PostMapping("/rooms/{roomId}/kuanggu")
    public ApiResult<GameStateVO> kuanggu(@PathVariable String roomId,
                                          @RequestBody Requests.Kuanggu req) {
        roomService.kuanggu(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 发起投降投票：同阵营队友全部同意才生效 */
    @PostMapping("/rooms/{roomId}/surrender")
    public ApiResult<GameStateVO> surrender(@PathVariable String roomId,
                                            @RequestBody Requests.Surrender req) {
        roomService.surrender(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 投降表决：agree=true 同意投降，false 反对 */
    @PostMapping("/rooms/{roomId}/surrender-vote")
    public ApiResult<GameStateVO> surrenderVote(@PathVariable String roomId,
                                                @RequestBody Requests.SurrenderVote req) {
        roomService.surrenderVote(roomId, req.getPlayerId(),
                Boolean.TRUE.equals(req.getAgree()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 发起人撤回投降投票 */
    @PostMapping("/rooms/{roomId}/surrender-withdraw")
    public ApiResult<GameStateVO> surrenderWithdraw(@PathVariable String roomId,
                                                    @RequestBody Requests.Surrender req) {
        roomService.surrenderWithdraw(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 房间列表 */
    @GetMapping("/rooms")
    public ApiResult<List<Map<String, Object>>> list() {
        return ApiResult.ok(roomService.listRooms());
    }

    /** 开始游戏（房主） */
    @PostMapping("/rooms/{roomId}/start")
    public ApiResult<GameStateVO> start(@PathVariable String roomId, @RequestBody Requests.PlayerOnly req) {
        roomService.start(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 轮询游戏状态 */
    @GetMapping("/rooms/{roomId}/state")
    public ApiResult<GameStateVO> state(@PathVariable String roomId,
                                        @RequestParam(required = false) String playerId) {
        return ApiResult.ok(roomService.state(roomId, playerId));
    }

    /** 出牌 */
    @PostMapping("/rooms/{roomId}/play")
    public ApiResult<GameStateVO> play(@PathVariable String roomId, @RequestBody Requests.Play req) {
        roomService.play(roomId, req.getPlayerId(), req.getCardId(),
                req.getExtraCardId(), req.getTargets(), Boolean.TRUE.equals(req.getAsFire()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 响应（出闪 / 出杀 / 出桃 / 无懈可击 / 弃牌发动贯石斧 / 放弃） */
    @PostMapping("/rooms/{roomId}/respond")
    public ApiResult<GameStateVO> respond(@PathVariable String roomId, @RequestBody Requests.Respond req) {
        Integer cardId = Boolean.TRUE.equals(req.getGiveUp()) ? null : req.getCardId();
        List<Integer> cardIds = Boolean.TRUE.equals(req.getGiveUp()) ? null : req.getCardIds();
        roomService.respond(roomId, req.getPlayerId(), cardId, cardIds,
                Boolean.TRUE.equals(req.getAsFire()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 结束出牌阶段 */
    @PostMapping("/rooms/{roomId}/end-play")
    public ApiResult<GameStateVO> endPlay(@PathVariable String roomId, @RequestBody Requests.PlayerOnly req) {
        roomService.endPlay(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 顺手牵羊 / 过河拆桥：提交挑选的牌 */
    @PostMapping("/rooms/{roomId}/pick-card")
    public ApiResult<GameStateVO> pickCard(@PathVariable String roomId, @RequestBody Requests.PickCard req) {
        roomService.pickCard(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 弃牌阶段提交 */
    @PostMapping("/rooms/{roomId}/discard")
    public ApiResult<GameStateVO> discard(@PathVariable String roomId, @RequestBody Requests.Discard req) {
        roomService.discard(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 重铸【铁索连环】 */
    @PostMapping("/rooms/{roomId}/recast")
    public ApiResult<GameStateVO> recast(@PathVariable String roomId, @RequestBody Requests.Recast req) {
        roomService.recast(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 【木牛流马】补粮：扣一张手牌为粮，也可把整张宝物及全部粮交给目标 */
    @PostMapping("/rooms/{roomId}/liang")
    public ApiResult<GameStateVO> liang(@PathVariable String roomId, @RequestBody Requests.Liang req) {
        roomService.liang(roomId, req.getPlayerId(), req.getCardId(), req.getToSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·诸葛亮【七星】起始选牌 */
    @PostMapping("/rooms/{roomId}/qixing/init")
    public ApiResult<GameStateVO> qixingInit(@PathVariable String roomId,
                                             @RequestBody Requests.Qixing req) {
        roomService.qixingInit(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·诸葛亮【七星】摸牌阶段替换 */
    @PostMapping("/rooms/{roomId}/qixing/replace")
    public ApiResult<GameStateVO> qixingReplace(@PathVariable String roomId,
                                               @RequestBody Requests.Qixing req) {
        roomService.qixingReplace(roomId, req.getPlayerId(), req.getCardIds(), req.getStarIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·吕蒙【涉猎】摸牌阶段选牌 */
    @PostMapping("/rooms/{roomId}/shelie")
    public ApiResult<GameStateVO> shelie(@PathVariable String roomId,
                                         @RequestBody Requests.Shelie req) {
        roomService.shelie(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·吕蒙【攻心】选择红桃牌及其处置方式 */
    @PostMapping("/rooms/{roomId}/gongxin")
    public ApiResult<GameStateVO> gongxin(@PathVariable String roomId,
                                          @RequestBody Requests.Gongxin req) {
        roomService.gongxin(roomId, req.getPlayerId(), req.getCardId(), req.getChoice());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 祝融【烈刃】拼点选牌（cardId=null 表示放弃） */
    @PostMapping("/rooms/{roomId}/lieren")
    public ApiResult<GameStateVO> lieren(@PathVariable String roomId,
                                         @RequestBody Requests.Lieren req) {
        roomService.lieren(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张辽【突袭】选择角色（空表示放弃突袭） */
    @PostMapping("/rooms/{roomId}/tuxi")
    public ApiResult<GameStateVO> tuxi(@PathVariable String roomId,
                                       @RequestBody Requests.Tuxi req) {
        roomService.tuxi(roomId, req.getPlayerId(), req.getTargetSeats());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 夏侯惇【刚烈】选择是否进行判定 */
    @PostMapping("/rooms/{roomId}/ganglie")
    public ApiResult<GameStateVO> ganglie(@PathVariable String roomId,
                                          @RequestBody Requests.Ganglie req) {
        roomService.ganglie(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 夏侯惇【刚烈】伤害来源二选一：1=弃两张手牌，2=受 1 点伤害 */
    @PostMapping("/rooms/{roomId}/ganglie-choice")
    public ApiResult<GameStateVO> ganglieChoice(@PathVariable String roomId,
                                                @RequestBody Requests.GanglieChoice req) {
        roomService.ganglieChoice(roomId, req.getPlayerId(), req.getChoice());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·华佗【滤心】二选一：1=令其摸 X 张牌，2=令其随机弃置 X 张手牌 */
    @PostMapping("/rooms/{roomId}/lvxin-choice")
    public ApiResult<GameStateVO> lvxinChoice(@PathVariable String roomId,
                                              @RequestBody Requests.LvxinChoice req) {
        roomService.lvxinChoice(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 华雄【耀武】二选一：1=回复 1 点体力，2=摸 1 张牌 */
    @PostMapping("/rooms/{roomId}/yaowu")
    public ApiResult<GameStateVO> yaowu(@PathVariable String roomId,
                                        @RequestBody Requests.Yaowu req) {
        roomService.yaowu(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 陆逊【连营】失去最后的手牌后选择是否摸一张 */
    @PostMapping("/rooms/{roomId}/lianying")
    public ApiResult<GameStateVO> lianying(@PathVariable String roomId,
                                           @RequestBody Requests.Lianying req) {
        roomService.lianying(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张角【鬼道】打出一张黑色牌替换判定牌 */
    @PostMapping("/rooms/{roomId}/guidao")
    public ApiResult<GameStateVO> guidao(@PathVariable String roomId,
                                         @RequestBody Requests.Guidao req) {
        roomService.guidao(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 诸葛亮【观星】：调整牌堆顶 X 张牌的顺序 */
    @PostMapping("/rooms/{roomId}/guanxing")
    public ApiResult<GameStateVO> guanxing(@PathVariable String roomId,
                                           @RequestBody Requests.Guanxing req) {
        roomService.guanxing(roomId, req.getPlayerId(), req.getTopOrder(), req.getBottomOrder());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 大乔【流离】：弃一张牌把【杀】转移给其他角色 */
    @PostMapping("/rooms/{roomId}/liuli")
    public ApiResult<GameStateVO> liuli(@PathVariable String roomId,
                                        @RequestBody Requests.Liuli req) {
        roomService.liuli(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 小乔【天香】第一步：弃红桃牌 + 选转移目标 */
    @PostMapping("/rooms/{roomId}/tianxiang")
    public ApiResult<GameStateVO> tianxiang(@PathVariable String roomId,
                                            @RequestBody Requests.Tianxiang req) {
        roomService.tianxiang(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 小乔【天香】第二步：二选一 */
    @PostMapping("/rooms/{roomId}/tianxiang-choice")
    public ApiResult<GameStateVO> tianxiangChoice(@PathVariable String roomId,
                                                 @RequestBody Requests.TianxiangChoice req) {
        roomService.tianxiangChoice(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张角【雷击】选择判定目标 */
    @PostMapping("/rooms/{roomId}/leiji")
    public ApiResult<GameStateVO> leiji(@PathVariable String roomId,
                                        @RequestBody Requests.Leiji req) {
        roomService.leiji(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张角【黄天】群势力角色交给张角一张【闪】/【闪电】 */
    @PostMapping("/rooms/{roomId}/huangtian")
    public ApiResult<GameStateVO> huangtian(@PathVariable String roomId,
                                            @RequestBody Requests.Huangtian req) {
        roomService.huangtian(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 周瑜【反间】目标选择一种花色 */
    @PostMapping("/rooms/{roomId}/fanjian-suit")
    public ApiResult<GameStateVO> fanjianSuit(@PathVariable String roomId,
                                              @RequestBody Requests.FanjianSuit req) {
        roomService.fanjianSuit(roomId, req.getPlayerId(), req.getSuit());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 许褚【裸衣】摸牌阶段选择是否发动 */
    @PostMapping("/rooms/{roomId}/luoyi")
    public ApiResult<GameStateVO> luoyi(@PathVariable String roomId,
                                        @RequestBody Requests.Luoyi req) {
        roomService.luoyi(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 开局换牌：是否放弃全部初始手牌并重新摸等量牌 */
    @PostMapping("/rooms/{roomId}/mulligan")
    public ApiResult<GameStateVO> mulligan(@PathVariable String roomId,
                                           @RequestBody Requests.Mulligan req) {
        roomService.mulligan(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 夏侯渊【神速】：选择至多三项 */
    @PostMapping("/rooms/{roomId}/shensu")
    public ApiResult<GameStateVO> shensu(@PathVariable String roomId,
                                         @RequestBody Requests.Shensu req) {
        roomService.shensu(roomId, req.getPlayerId(), req.getChoices(), req.getEquipCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 夏侯渊【神速】：为虚拟【杀】选择目标 */
    @PostMapping("/rooms/{roomId}/shensu-target")
    public ApiResult<GameStateVO> shensuTarget(@PathVariable String roomId,
                                               @RequestBody Requests.ShensuTarget req) {
        roomService.shensuTarget(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹仁【据守】：是否翻面摸四张牌 */
    @PostMapping("/rooms/{roomId}/jushou")
    public ApiResult<GameStateVO> jushou(@PathVariable String roomId,
                                         @RequestBody Requests.Jushou req) {
        roomService.jushou(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹仁【据守】：弃非装备牌 / 使用装备牌 */
    @PostMapping("/rooms/{roomId}/jushou-choice")
    public ApiResult<GameStateVO> jushouChoice(@PathVariable String roomId,
                                               @RequestBody Requests.JushouChoice req) {
        roomService.jushouChoice(roomId, req.getPlayerId(), req.getOption(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 斗地主地主【飞扬】：弃两张手牌，跳过一种判定 */
    @PostMapping("/rooms/{roomId}/feiyang")
    public ApiResult<GameStateVO> feiyang(@PathVariable String roomId,
                                          @RequestBody Requests.Feiyang req) {
        roomService.feiyang(roomId, req.getPlayerId(), req.getJudgeCardId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 鲁肃【好施】：是否多摸两张 */
    @PostMapping("/rooms/{roomId}/haoshi")
    public ApiResult<GameStateVO> haoshi(@PathVariable String roomId,
                                         @RequestBody Requests.Haoshi req) {
        roomService.haoshi(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 鲁肃【好施】：交出 N 张手牌 */
    @PostMapping("/rooms/{roomId}/haoshi-give")
    public ApiResult<GameStateVO> haoshiGive(@PathVariable String roomId,
                                             @RequestBody Requests.HaoshiGive req) {
        roomService.haoshiGive(roomId, req.getPlayerId(), req.getCardIds(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 鲁肃【缔盟】：弃 X 张手牌 */
    @PostMapping("/rooms/{roomId}/dimeng")
    public ApiResult<GameStateVO> dimeng(@PathVariable String roomId,
                                         @RequestBody Requests.Dimeng req) {
        roomService.dimeng(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张郃【巧变】：弃一张手牌跳过当前阶段 */
    @PostMapping("/rooms/{roomId}/qiaobian")
    public ApiResult<GameStateVO> qiaobian(@PathVariable String roomId,
                                           @RequestBody Requests.Qiaobian req) {
        roomService.qiaobian(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张郃【巧变】：跳过摸牌后拿牌 */
    @PostMapping("/rooms/{roomId}/qiaobian-take")
    public ApiResult<GameStateVO> qiaobianTake(@PathVariable String roomId,
                                               @RequestBody Requests.QiaobianTake req) {
        roomService.qiaobianTake(roomId, req.getPlayerId(), req.getTargetSeats());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张郃【巧变】：跳过出牌后移牌 */
    @PostMapping("/rooms/{roomId}/qiaobian-move")
    public ApiResult<GameStateVO> qiaobianMove(@PathVariable String roomId,
                                               @RequestBody Requests.QiaobianMove req) {
        roomService.qiaobianMove(roomId, req.getPlayerId(), req.getMoveCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 邓艾【屯田】：是否判定 */
    @PostMapping("/rooms/{roomId}/tuntian")
    public ApiResult<GameStateVO> tuntian(@PathVariable String roomId,
                                          @RequestBody Requests.Tuntian req) {
        roomService.tuntian(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 邓艾【急袭】：一张【田】当【顺手牵羊】 */
    @PostMapping("/rooms/{roomId}/jixi")
    public ApiResult<GameStateVO> jixi(@PathVariable String roomId,
                                       @RequestBody Requests.Jixi req) {
        roomService.jixi(roomId, req.getPlayerId(), req.getTianCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹仁【解围】：弃一张牌并移动场上的一张牌 */
    @PostMapping("/rooms/{roomId}/jiewei")
    public ApiResult<GameStateVO> jiewei(@PathVariable String roomId,
                                         @RequestBody Requests.Jiewei req) {
        roomService.jiewei(roomId, req.getPlayerId(), req.getCardId(),
                req.getMoveCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 界·徐盛【破军】：选择扣置在目标武将牌旁的牌 */
    @PostMapping("/rooms/{roomId}/pojun")
    public ApiResult<GameStateVO> pojun(@PathVariable String roomId,
                                        @RequestBody Requests.Pojun req) {
        roomService.pojun(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 妖·周泰【断脉】：指定一名角色 */
    @PostMapping("/rooms/{roomId}/duanmai")
    public ApiResult<GameStateVO> duanmai(@PathVariable String roomId,
                                          @RequestBody Requests.Duanmai req) {
        roomService.duanmai(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 周泰【奋激】：是否发动 */
    @PostMapping("/rooms/{roomId}/fenji")
    public ApiResult<GameStateVO> fenji(@PathVariable String roomId,
                                        @RequestBody Requests.Fenji req) {
        roomService.fenji(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 武·陆逊【雄幕】是否发动 */
    @PostMapping("/rooms/{roomId}/xiongm-start")
    public ApiResult<GameStateVO> xiongmStart(@PathVariable String roomId,
                                              @RequestBody Requests.XiongmStart req) {
        roomService.xiongmStart(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 武·陆逊【雄幕】换牌 */
    @PostMapping("/rooms/{roomId}/xiongm-put")
    public ApiResult<GameStateVO> xiongmPut(@PathVariable String roomId,
                                            @RequestBody Requests.XiongmPut req) {
        roomService.xiongmPut(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·姜维【九伐】是否发动 */
    @PostMapping("/rooms/{roomId}/jiufa-start")
    public ApiResult<GameStateVO> jiufaStart(@PathVariable String roomId,
                                             @RequestBody Requests.JiufaStart req) {
        roomService.jiufaStart(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·姜维【九伐】选牌 */
    @PostMapping("/rooms/{roomId}/jiufa-pick")
    public ApiResult<GameStateVO> jiufaPick(@PathVariable String roomId,
                                            @RequestBody Requests.JiufaPick req) {
        roomService.jiufaPick(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 郭嘉【遗计】分牌 */
    @PostMapping("/rooms/{roomId}/yiji")
    public ApiResult<GameStateVO> yiji(@PathVariable String roomId,
                                       @RequestBody Requests.Yiji req) {
        roomService.yiji(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·诸葛亮结束阶段：结束回合 */
    @PostMapping("/rooms/{roomId}/end-phase")
    public ApiResult<GameStateVO> endPhase(@PathVariable String roomId,
                                           @RequestBody Requests.PlayerOnly req) {
        roomService.endPhase(roomId, req.getPlayerId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 发动武将技能 */
    @PostMapping("/rooms/{roomId}/skill")
    public ApiResult<GameStateVO> skill(@PathVariable String roomId, @RequestBody Requests.UseSkill req) {
        roomService.useSkill(roomId, req.getPlayerId(), req.getSkill(),
                req.getCardIds(), req.getTargets(), req.getAmount());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 于吉【蛊惑】：扣置手牌、声明牌名并指定质疑者 */
    @PostMapping("/rooms/{roomId}/guhuo")
    public ApiResult<GameStateVO> guhuo(@PathVariable String roomId,
                                        @RequestBody Requests.Guhuo req) {
        roomService.guhuo(roomId, req.getPlayerId(), req.getCardId(),
                req.getDeclaredType(), req.getQuestionSeat(), req.getTargets());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 于吉【蛊惑】：质疑者选择是否质疑 */
    @PostMapping("/rooms/{roomId}/guhuo-ask")
    public ApiResult<GameStateVO> guhuoAsk(@PathVariable String roomId,
                                           @RequestBody Requests.GuhuoAsk req) {
        roomService.guhuoAsk(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getDoubt()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 荀彧【驱虎】：发起拼点 */
    @PostMapping("/rooms/{roomId}/quhu")
    public ApiResult<GameStateVO> quhu(@PathVariable String roomId,
                                       @RequestBody Requests.Quhu req) {
        roomService.quhu(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 荀彧【驱虎】：被拼点角色选牌 */
    @PostMapping("/rooms/{roomId}/quhu-resp")
    public ApiResult<GameStateVO> quhuResp(@PathVariable String roomId,
                                           @RequestBody Requests.QuhuResp req) {
        roomService.quhuResp(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 荀彧【驱虎】：拼点赢后选择伤害目标 */
    @PostMapping("/rooms/{roomId}/quhu-damage")
    public ApiResult<GameStateVO> quhuDamage(@PathVariable String roomId,
                                             @RequestBody Requests.QuhuDamage req) {
        roomService.quhuDamage(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 荀彧【节命】：选择摸牌角色 */
    @PostMapping("/rooms/{roomId}/jieming")
    public ApiResult<GameStateVO> jieming(@PathVariable String roomId,
                                          @RequestBody Requests.Jieming req) {
        roomService.jieming(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 庞统【涅槃】：是否发动 */
    @PostMapping("/rooms/{roomId}/nieyu")
    public ApiResult<GameStateVO> nieyu(@PathVariable String roomId,
                                        @RequestBody Requests.Nieyu req) {
        roomService.nieyu(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getUse()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 太史慈【天义】：发起拼点 */
    @PostMapping("/rooms/{roomId}/tianyi")
    public ApiResult<GameStateVO> tianyi(@PathVariable String roomId,
                                         @RequestBody Requests.Tianyi req) {
        roomService.tianyi(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 太史慈【天义】：被拼点角色选牌 */
    @PostMapping("/rooms/{roomId}/tianyi-resp")
    public ApiResult<GameStateVO> tianyiResp(@PathVariable String roomId,
                                             @RequestBody Requests.TianyiResp req) {
        roomService.tianyiResp(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 颜良文丑【双雄】：是否放弃摸牌并判定 */
    @PostMapping("/rooms/{roomId}/shuangxiong")
    public ApiResult<GameStateVO> shuangxiong(@PathVariable String roomId,
                                              @RequestBody Requests.Shuangxiong req) {
        roomService.shuangxiong(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 董卓【崩坏】：失去体力或减体力上限 */
    @PostMapping("/rooms/{roomId}/bengkui")
    public ApiResult<GameStateVO> bengkui(@PathVariable String roomId,
                                          @RequestBody Requests.Bengkui req) {
        roomService.bengkui(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 董卓【暴虐】：是否进行判定 */
    @PostMapping("/rooms/{roomId}/baonue")
    public ApiResult<GameStateVO> baonue(@PathVariable String roomId,
                                         @RequestBody Requests.Baonue req) {
        roomService.baonue(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 刘禅【享乐】：弃一张基本牌，否则此【杀】无效 */
    @PostMapping("/rooms/{roomId}/xiangle")
    public ApiResult<GameStateVO> xiangle(@PathVariable String roomId,
                                          @RequestBody Requests.Xiangle req) {
        roomService.xiangle(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 刘禅【放权】：是否跳过出牌阶段 */
    @PostMapping("/rooms/{roomId}/fangquan")
    public ApiResult<GameStateVO> fangquan(@PathVariable String roomId,
                                           @RequestBody Requests.Fangquan req) {
        roomService.fangquan(roomId, req.getPlayerId(), req.getSkip());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 刘禅【放权】：结束阶段弃牌并指定额外回合目标 */
    @PostMapping("/rooms/{roomId}/fangquan-end")
    public ApiResult<GameStateVO> fangquanEnd(@PathVariable String roomId,
                                              @RequestBody Requests.FangquanEnd req) {
        roomService.fangquanEnd(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 主公技【激将】 */
    @PostMapping("/rooms/{roomId}/jijiang")
    public ApiResult<GameStateVO> jijiang(@PathVariable String roomId,
                                          @RequestBody Requests.Jijiang req) {
        roomService.jijiang(roomId, req.getPlayerId(), req.getCardId(), req.getTargets());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 孙策【制霸】：吴势力角色发起拼点 */
    @PostMapping("/rooms/{roomId}/zhibaa")
    public ApiResult<GameStateVO> zhibaa(@PathVariable String roomId,
                                         @RequestBody Requests.Zhibaa req) {
        roomService.zhibaa(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 孙策【制霸】：是否拒绝拼点 */
    @PostMapping("/rooms/{roomId}/zhibaa-accept")
    public ApiResult<GameStateVO> zhibaaAccept(@PathVariable String roomId,
                                               @RequestBody Requests.ZhibaaAccept req) {
        roomService.zhibaaAccept(roomId, req.getPlayerId(), req.getAccept());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 孙策【制霸】：孙策选择拼点牌 */
    @PostMapping("/rooms/{roomId}/zhibaa-resp")
    public ApiResult<GameStateVO> zhibaaResp(@PathVariable String roomId,
                                             @RequestBody Requests.ZhibaaResp req) {
        roomService.zhibaaResp(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 势邓艾【屯田】：消耗蓄力点令角色获得红桃牌 */
    @PostMapping("/rooms/{roomId}/shi-tuntian")
    public ApiResult<GameStateVO> shiTuntian(@PathVariable String roomId,
                                             @RequestBody Requests.ShiTuntian req) {
        roomService.shiTuntian(roomId, req.getPlayerId(), req.getConsumed(), req.getTargets());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 势邓艾【急袭】：弃当前回合角色一张牌并使用虚拟【顺手牵羊】 */
    @PostMapping("/rooms/{roomId}/shi-jixi")
    public ApiResult<GameStateVO> shiJixi(@PathVariable String roomId,
                                          @RequestBody Requests.ShiJixi req) {
        roomService.shiJixi(roomId, req.getPlayerId(), req.getCostCardId(), req.getTargets());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张昭张纮【直谏】：装备牌置入其他角色装备区 */
    @PostMapping("/rooms/{roomId}/zhijian")
    public ApiResult<GameStateVO> zhijian(@PathVariable String roomId,
                                          @RequestBody Requests.Zhijian req) {
        roomService.zhijian(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 张昭张纮【固政】：选择返还的牌 */
    @PostMapping("/rooms/{roomId}/guzheng")
    public ApiResult<GameStateVO> guzheng(@PathVariable String roomId,
                                          @RequestBody Requests.Guzheng req) {
        roomService.guzheng(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 左慈【化身】：选择 / 保持亮出的化身牌 */
    @PostMapping("/rooms/{roomId}/huashen")
    public ApiResult<GameStateVO> huashen(@PathVariable String roomId,
                                          @RequestBody Requests.HuaShen req) {
        roomService.huashen(roomId, req.getPlayerId(), req.getGeneral(), req.getSkill());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 斗地主：农民阵亡奖励 */
    @PostMapping("/rooms/{roomId}/farmer-reward")
    public ApiResult<GameStateVO> farmerReward(@PathVariable String roomId,
                                               @RequestBody Requests.FarmerReward req) {
        roomService.farmerReward(roomId, req.getPlayerId(), req.getDraw());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 左慈【新生】：是否将游戏外武将牌置入化身牌堆 */
    @PostMapping("/rooms/{roomId}/xinsheng")
    public ApiResult<GameStateVO> xinsheng(@PathVariable String roomId,
                                           @RequestBody Requests.XinSheng req) {
        roomService.xinsheng(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 严颜【拒战】：回答阳 / 阴询问 */
    @PostMapping("/rooms/{roomId}/juzhan")
    public ApiResult<GameStateVO> juzhan(@PathVariable String roomId,
                                         @RequestBody Requests.Juzhan req) {
        roomService.juzhan(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·张角【三首】：是否亮牌防止伤害 */
    @PostMapping("/rooms/{roomId}/sanshao")
    public ApiResult<GameStateVO> sanshao(@PathVariable String roomId,
                                          @RequestBody Requests.Sanshao req) {
        roomService.sanshao(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·张角【肆军】：是否发动 */
    @PostMapping("/rooms/{roomId}/sijun")
    public ApiResult<GameStateVO> sijun(@PathVariable String roomId,
                                        @RequestBody Requests.Sijun req) {
        roomService.sijun(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 神·张角【天劫】：选择至多三名角色 */
    @PostMapping("/rooms/{roomId}/tianjie")
    public ApiResult<GameStateVO> tianjie(@PathVariable String roomId,
                                          @RequestBody Requests.Tianjie req) {
        roomService.tianjie(roomId, req.getPlayerId(), req.getTargets());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族荀采【烈誓】：主动选项 + 目标 */
    @PostMapping("/rooms/{roomId}/lieshi")
    public ApiResult<GameStateVO> lieshi(@PathVariable String roomId,
                                        @RequestBody Requests.Lieshi req) {
        roomService.lieshi(roomId, req.getPlayerId(), req.getOption(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族荀采【烈誓】：目标选择另一项 */
    @PostMapping("/rooms/{roomId}/lieshi-other")
    public ApiResult<GameStateVO> lieshiOther(@PathVariable String roomId,
                                              @RequestBody Requests.LieshiOther req) {
        roomService.lieshiOther(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族荀采【蹈节】：选择失去体力 / 锁定技并交付同族角色 */
    @PostMapping("/rooms/{roomId}/daojie")
    public ApiResult<GameStateVO> daojie(@PathVariable String roomId,
                                        @RequestBody Requests.Daojie req) {
        roomService.daojie(roomId, req.getPlayerId(), req.getLoseSkill(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族钟琰【观骨】：开始 */
    @PostMapping("/rooms/{roomId}/guangu")
    public ApiResult<GameStateVO> guangu(@PathVariable String roomId,
                                        @RequestBody Requests.Guangu req) {
        roomService.guangu(roomId, req.getPlayerId(), req.getTargetSeat(), req.getViewCount());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族钟琰【观骨】：选择观看牌 */
    @PostMapping("/rooms/{roomId}/guangu-choose")
    public ApiResult<GameStateVO> guanguChoose(@PathVariable String roomId,
                                              @RequestBody Requests.GuanguChoose req) {
        roomService.guanguChoose(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族钟琰【保族】：是否发动 */
    @PostMapping("/rooms/{roomId}/baozu")
    public ApiResult<GameStateVO> baozu(@PathVariable String roomId,
                                        @RequestBody Requests.Baozu req) {
        roomService.baozu(roomId, req.getPlayerId(), req.getActive());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族荀淑【神君】：选择牌名和目标 */
    @PostMapping("/rooms/{roomId}/shenjun")
    public ApiResult<GameStateVO> shenjun(@PathVariable String roomId,
                                          @RequestBody Requests.Shenjun req) {
        roomService.shenjun(roomId, req.getPlayerId(), req.getName(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族王淩【驳龙】：开始 */
    @PostMapping("/rooms/{roomId}/bolong")
    public ApiResult<GameStateVO> bolong(@PathVariable String roomId,
                                         @RequestBody Requests.Bolong req) {
        roomService.bolong(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族王淩【驳龙】：目标选择 */
    @PostMapping("/rooms/{roomId}/bolong-choice")
    public ApiResult<GameStateVO> bolongChoice(@PathVariable String roomId,
                                               @RequestBody Requests.BolongChoice req) {
        roomService.bolongChoice(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族王淩【驳龙】：发动者交牌 */
    @PostMapping("/rooms/{roomId}/bolong-give")
    public ApiResult<GameStateVO> bolongGive(@PathVariable String roomId,
                                             @RequestBody Requests.BolongGive req) {
        roomService.bolongGive(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 族王淩【驳龙】：目标交牌 */
    @PostMapping("/rooms/{roomId}/bolong-take")
    public ApiResult<GameStateVO> bolongTake(@PathVariable String roomId,
                                             @RequestBody Requests.BolongTake req) {
        roomService.bolongTake(roomId, req.getPlayerId(), req.getCardIds());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 姜维【志继】：回复体力或摸牌，然后减体力上限并获得观星 */
    @PostMapping("/rooms/{roomId}/zhiji")
    public ApiResult<GameStateVO> zhiji(@PathVariable String roomId,
                                        @RequestBody Requests.Zhiji req) {
        roomService.zhiji(roomId, req.getPlayerId(), req.getOption());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹丕【行殇】：是否获得阵亡角色的所有牌 */
    @PostMapping("/rooms/{roomId}/xingshang")
    public ApiResult<GameStateVO> xingshang(@PathVariable String roomId,
                                            @RequestBody Requests.Xingshang req) {
        roomService.xingshang(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹丕【放逐】：令一名其他角色摸牌并翻面 */
    @PostMapping("/rooms/{roomId}/fangzhu")
    public ApiResult<GameStateVO> fangzhu(@PathVariable String roomId,
                                          @RequestBody Requests.Fangzhu req) {
        roomService.fangzhu(roomId, req.getPlayerId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 曹丕【颂威】：是否令主公摸一张牌 */
    @PostMapping("/rooms/{roomId}/songwei")
    public ApiResult<GameStateVO> songwei(@PathVariable String roomId,
                                          @RequestBody Requests.Songwei req) {
        roomService.songwei(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 孙坚【英魂】：选择一项并指定一名其他角色 */
    @PostMapping("/rooms/{roomId}/yinghun")
    public ApiResult<GameStateVO> yinghun(@PathVariable String roomId,
                                          @RequestBody Requests.Yinghun req) {
        roomService.yinghun(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()),
                req.getMode(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 孟获【再起】：是否放弃摸牌改为亮牌回血 */
    @PostMapping("/rooms/{roomId}/zaiqi")
    public ApiResult<GameStateVO> zaiqi(@PathVariable String roomId,
                                        @RequestBody Requests.Zaiqi req) {
        roomService.zaiqi(roomId, req.getPlayerId(), Boolean.TRUE.equals(req.getActive()));
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 庞德【鞬出】：弃置目标的一张牌 */
    @PostMapping("/rooms/{roomId}/jiandu")
    public ApiResult<GameStateVO> jiandu(@PathVariable String roomId,
                                         @RequestBody Requests.Jiandu req) {
        roomService.jiandu(roomId, req.getPlayerId(), req.getCardId());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 贾诩【乱武】：对距离最近的角色使用一张【杀】，否则失去 1 点体力 */
    @PostMapping("/rooms/{roomId}/luanwu")
    public ApiResult<GameStateVO> luanwu(@PathVariable String roomId,
                                         @RequestBody Requests.Luanwu req) {
        roomService.luanwu(roomId, req.getPlayerId(), req.getCardId(), req.getTargetSeat());
        return ApiResult.ok(roomService.state(roomId, req.getPlayerId()));
    }

    /** 离开房间 */
    @PostMapping("/rooms/{roomId}/leave")
    public ApiResult<Void> leave(@PathVariable String roomId, @RequestBody Requests.PlayerOnly req) {
        roomService.leave(roomId, req.getPlayerId());
        return ApiResult.ok();
    }

    /** 解散房间（房主） */
    @DeleteMapping("/rooms/{roomId}")
    public ApiResult<Void> dissolve(@PathVariable String roomId,
                                    @RequestParam String playerId) {
        roomService.dissolve(roomId, playerId);
        return ApiResult.ok();
    }
}