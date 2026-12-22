import { http } from './http'

export const createRoom = (data) => http.post('/game/rooms', data)
export const joinRoom = (roomId, data) => http.post(`/game/rooms/${roomId}/join`, data)
/** 等待开局阶段，房主补一名电脑玩家进房 */
export const addBot = (roomId, data) => http.post(`/game/rooms/${roomId}/add-bot`, data)
/** 房主切换「自由模式」（全部武将任选，测试武将用） */
export const setFreeMode = (roomId, data) => http.post(`/game/rooms/${roomId}/free-mode`, data)
export const listRooms = () => http.get('/game/rooms')
export const startGame = (roomId, data) => http.post(`/game/rooms/${roomId}/start`, data)
export const sendChat = (roomId, data) => http.post(`/game/rooms/${roomId}/chat`, data)
export const chooseGeneral = (roomId, data) => http.post(`/game/rooms/${roomId}/choose`, data)
/** 取消选将，回到候选列表重新选择 */
export const unchooseGeneral = (roomId, data) => http.post(`/game/rooms/${roomId}/unchoose`, data)
export const interact = (roomId, data) => http.post(`/game/rooms/${roomId}/interact`, data)
export const pickCard = (roomId, data) => http.post(`/game/rooms/${roomId}/pick-card`, data)
export const getState = (roomId, playerId) =>
  http.get(`/game/rooms/${roomId}/state`, { params: { playerId } })
export const playCard = (roomId, data) => http.post(`/game/rooms/${roomId}/play`, data)
export const useSkill = (roomId, data) => http.post(`/game/rooms/${roomId}/skill`, data)
export const respondCard = (roomId, data) => http.post(`/game/rooms/${roomId}/respond`, data)
export const endPlay = (roomId, data) => http.post(`/game/rooms/${roomId}/end-play`, data)
/** 神·诸葛亮【七星】起始选牌 / 摸牌阶段替换 */
export const qixingInit = (roomId, data) => http.post(`/game/rooms/${roomId}/qixing/init`, data)
export const qixingReplace = (roomId, data) => http.post(`/game/rooms/${roomId}/qixing/replace`, data)
/** 神·吕蒙【涉猎】 / 【攻心】 */
export const shelie = (roomId, data) => http.post(`/game/rooms/${roomId}/shelie`, data)
export const gongxin = (roomId, data) => http.post(`/game/rooms/${roomId}/gongxin`, data)
/** 郭嘉【遗计】：cardId / targetSeat 为空表示放弃剩余牌 */
export const tuxi = (roomId, data) => http.post(`/game/rooms/${roomId}/tuxi`, data)
export const ganglie = (roomId, data) => http.post(`/game/rooms/${roomId}/ganglie`, data)
export const ganglieChoice = (roomId, data) =>
  http.post(`/game/rooms/${roomId}/ganglie-choice`, data)
export const lieren = (roomId, data) => http.post(`/game/rooms/${roomId}/lieren`, data)
export const luoyi = (roomId, data) => http.post(`/game/rooms/${roomId}/luoyi`, data)

/** 斗地主地主【飞扬】：cardIds 为空表示放弃 */
export const feiyang = (roomId, data) => http.post(`/game/rooms/${roomId}/feiyang`, data)

// ---- 鲁肃 / 张郃 / 邓艾 ----
export const haoshi = (roomId, data) => http.post(`/game/rooms/${roomId}/haoshi`, data)
export const haoshiGive = (roomId, data) => http.post(`/game/rooms/${roomId}/haoshi-give`, data)
export const dimeng = (roomId, data) => http.post(`/game/rooms/${roomId}/dimeng`, data)
export const qiaobian = (roomId, data) => http.post(`/game/rooms/${roomId}/qiaobian`, data)
export const qiaobianTake = (roomId, data) => http.post(`/game/rooms/${roomId}/qiaobian-take`, data)
export const qiaobianMove = (roomId, data) => http.post(`/game/rooms/${roomId}/qiaobian-move`, data)
export const tuntian = (roomId, data) => http.post(`/game/rooms/${roomId}/tuntian`, data)
export const jixi = (roomId, data) => http.post(`/game/rooms/${roomId}/jixi`, data)
export const lianying = (roomId, data) => http.post(`/game/rooms/${roomId}/lianying`, data)
/** 张角【鬼道】：cardId 为空表示不替换 */
export const guidao = (roomId, data) => http.post(`/game/rooms/${roomId}/guidao`, data)
/** 张角【雷击】：targetSeat 为空表示放弃 */
export const leiji = (roomId, data) => http.post(`/game/rooms/${roomId}/leiji`, data)
/** 张角【黄天】：把一张【闪】/【闪电】交给张角 */
export const huangtian = (roomId, data) => http.post(`/game/rooms/${roomId}/huangtian`, data)
/** 周瑜【反间】：目标选择花色 */
export const fanjianSuit = (roomId, data) => http.post(`/game/rooms/${roomId}/fanjian-suit`, data)
export const guanxing = (roomId, data) => http.post(`/game/rooms/${roomId}/guanxing`, data)
export const liuli = (roomId, data) => http.post(`/game/rooms/${roomId}/liuli`, data)
export const tianxiang = (roomId, data) => http.post(`/game/rooms/${roomId}/tianxiang`, data)
export const tianxiangChoice = (roomId, data) =>
  http.post(`/game/rooms/${roomId}/tianxiang-choice`, data)
/** 神·华佗【滤心】：1=令目标摸 X 张牌，2=令目标随机弃置 X 张手牌 */
export const lvxinChoice = (roomId, data) =>
  http.post(`/game/rooms/${roomId}/lvxin-choice`, data)
/** 华雄【耀武】：1=回复 1 点体力，2=摸 1 张牌 */
export const yaowu = (roomId, data) => http.post(`/game/rooms/${roomId}/yaowu`, data)
/** 开局换牌：active=true 换全部初始手牌，false 保留 */
export const mulligan = (roomId, data) => http.post(`/game/rooms/${roomId}/mulligan`, data)
/** 斗地主【叫分抢地主】：score=0 不叫，1/2/3 叫分 */
export const bidDizhu = (roomId, data) => http.post(`/game/rooms/${roomId}/bid`, data)
/** 夏侯渊【神速】 */
export const shensu = (roomId, data) => http.post(`/game/rooms/${roomId}/shensu`, data)
export const shensuTarget = (roomId, data) => http.post(`/game/rooms/${roomId}/shensu-target`, data)
/** 妖·周泰【断脉】：targetSeat 为空表示放弃 */
export const duanmai = (roomId, data) => http.post(`/game/rooms/${roomId}/duanmai`, data)
/** 张绣【从谏】：cardId / targetSeat 为空表示放弃 */
export const congjian = (roomId, data) => http.post(`/game/rooms/${roomId}/congjian`, data)
/** 界·魏延【狂骨】：1=回复 1 点体力，2=摸一张牌 */
export const kuanggu = (roomId, data) => http.post(`/game/rooms/${roomId}/kuanggu`, data)
/** 周泰【奋激】：active=true 失去 1 点体力令目标摸两张牌 */
export const fenji = (roomId, data) => http.post(`/game/rooms/${roomId}/fenji`, data)
/** 界·徐盛【破军】：cardIds 为空表示不发动 */
export const pojun = (roomId, data) => http.post(`/game/rooms/${roomId}/pojun`, data)
/** 曹仁【据守】/【解围】 */
export const jushou = (roomId, data) => http.post(`/game/rooms/${roomId}/jushou`, data)
export const jushouChoice = (roomId, data) => http.post(`/game/rooms/${roomId}/jushou-choice`, data)
export const jiewei = (roomId, data) => http.post(`/game/rooms/${roomId}/jiewei`, data)
/** 于吉【蛊惑】 / 荀彧【驱虎】【节命】 / 庞统【涅槃】 / 太史慈【天义】 */
export const guhuo = (roomId, data) => http.post(`/game/rooms/${roomId}/guhuo`, data)
export const guhuoAsk = (roomId, data) => http.post(`/game/rooms/${roomId}/guhuo-ask`, data)
export const quhu = (roomId, data) => http.post(`/game/rooms/${roomId}/quhu`, data)
export const quhuResp = (roomId, data) => http.post(`/game/rooms/${roomId}/quhu-resp`, data)
export const quhuDamage = (roomId, data) => http.post(`/game/rooms/${roomId}/quhu-damage`, data)
export const jieming = (roomId, data) => http.post(`/game/rooms/${roomId}/jieming`, data)
export const nieyu = (roomId, data) => http.post(`/game/rooms/${roomId}/nieyu`, data)
export const tianyi = (roomId, data) => http.post(`/game/rooms/${roomId}/tianyi`, data)
export const tianyiResp = (roomId, data) => http.post(`/game/rooms/${roomId}/tianyi-resp`, data)
/** 颜良文丑【双雄】 / 董卓【崩坏】【暴虐】 */
export const shuangxiong = (roomId, data) => http.post(`/game/rooms/${roomId}/shuangxiong`, data)
export const bengkui = (roomId, data) => http.post(`/game/rooms/${roomId}/bengkui`, data)
export const baonue = (roomId, data) => http.post(`/game/rooms/${roomId}/baonue`, data)
/** 姜维【志继】 */
export const zhiji = (roomId, data) => http.post(`/game/rooms/${roomId}/zhiji`, data)
export const xiangle = (roomId, data) => http.post(`/game/rooms/${roomId}/xiangle`, data)
export const fangquan = (roomId, data) => http.post(`/game/rooms/${roomId}/fangquan`, data)
export const fangquanEnd = (roomId, data) => http.post(`/game/rooms/${roomId}/fangquan-end`, data)
export const jijiang = (roomId, data) => http.post(`/game/rooms/${roomId}/jijiang`, data)
export const zhibaa = (roomId, data) => http.post(`/game/rooms/${roomId}/zhibaa`, data)
export const zhibaaAccept = (roomId, data) => http.post(`/game/rooms/${roomId}/zhibaa-accept`, data)
export const zhibaaResp = (roomId, data) => http.post(`/game/rooms/${roomId}/zhibaa-resp`, data)
export const shiTuntian = (roomId, data) => http.post(`/game/rooms/${roomId}/shi-tuntian`, data)
export const shiJixi = (roomId, data) => http.post(`/game/rooms/${roomId}/shi-jixi`, data)
export const zhijian = (roomId, data) => http.post(`/game/rooms/${roomId}/zhijian`, data)
export const guzheng = (roomId, data) => http.post(`/game/rooms/${roomId}/guzheng`, data)
export const huashen = (roomId, data) => http.post(`/game/rooms/${roomId}/huashen`, data)
export const xinsheng = (roomId, data) => http.post(`/game/rooms/${roomId}/xinsheng`, data)
export const farmerReward = (roomId, data) => http.post(`/game/rooms/${roomId}/farmer-reward`, data)
export const juzhan = (roomId, data) => http.post(`/game/rooms/${roomId}/juzhan`, data)
export const sanshao = (roomId, data) => http.post(`/game/rooms/${roomId}/sanshao`, data)
export const sijun = (roomId, data) => http.post(`/game/rooms/${roomId}/sijun`, data)
export const tianjie = (roomId, data) => http.post(`/game/rooms/${roomId}/tianjie`, data)
export const lieshi = (roomId, data) => http.post(`/game/rooms/${roomId}/lieshi`, data)
export const lieshiOther = (roomId, data) => http.post(`/game/rooms/${roomId}/lieshi-other`, data)
export const daojie = (roomId, data) => http.post(`/game/rooms/${roomId}/daojie`, data)
export const guangu = (roomId, data) => http.post(`/game/rooms/${roomId}/guangu`, data)
export const guanguChoose = (roomId, data) => http.post(`/game/rooms/${roomId}/guangu-choose`, data)
export const baozu = (roomId, data) => http.post(`/game/rooms/${roomId}/baozu`, data)
export const shenjun = (roomId, data) => http.post(`/game/rooms/${roomId}/shenjun`, data)
export const bolong = (roomId, data) => http.post(`/game/rooms/${roomId}/bolong`, data)
export const bolongChoice = (roomId, data) => http.post(`/game/rooms/${roomId}/bolong-choice`, data)
export const bolongGive = (roomId, data) => http.post(`/game/rooms/${roomId}/bolong-give`, data)
export const bolongTake = (roomId, data) => http.post(`/game/rooms/${roomId}/bolong-take`, data)
/** 曹丕【行殇】【放逐】【颂威】 */
export const xingshang = (roomId, data) => http.post(`/game/rooms/${roomId}/xingshang`, data)
export const fangzhu = (roomId, data) => http.post(`/game/rooms/${roomId}/fangzhu`, data)
export const songwei = (roomId, data) => http.post(`/game/rooms/${roomId}/songwei`, data)
// 孙坚【英魂】：active=false 放弃；mode=1 摸 X 弃 1，mode=2 摸 1 弃 X
export const yinghun = (roomId, data) => http.post(`/game/rooms/${roomId}/yinghun`, data)
// 孟获【再起】：是否放弃摸牌改为亮牌回血
export const zaiqi = (roomId, data) => http.post(`/game/rooms/${roomId}/zaiqi`, data)
// 庞德【鞬出】：弃置目标的一张牌，cardId 为空表示不发动
export const jiandu = (roomId, data) => http.post(`/game/rooms/${roomId}/jiandu`, data)
// 贾诩【乱武】：对距离最近的角色使用一张【杀】，否则失去 1 点体力
export const luanwu = (roomId, data) => http.post(`/game/rooms/${roomId}/luanwu`, data)
export const xiongmStart = (roomId, data) => http.post(`/game/rooms/${roomId}/xiongm-start`, data)
export const xiongmPut = (roomId, data) => http.post(`/game/rooms/${roomId}/xiongm-put`, data)
export const jiufaStart = (roomId, data) => http.post(`/game/rooms/${roomId}/jiufa-start`, data)
export const jiufaPick = (roomId, data) => http.post(`/game/rooms/${roomId}/jiufa-pick`, data)
export const yiji = (roomId, data) => http.post(`/game/rooms/${roomId}/yiji`, data)
/** 神·诸葛亮结束阶段：结束回合 */
export const endPhase = (roomId, data) => http.post(`/game/rooms/${roomId}/end-phase`, data)
export const discardCards = (roomId, data) => http.post(`/game/rooms/${roomId}/discard`, data)
export const recastCard = (roomId, data) => http.post(`/game/rooms/${roomId}/recast`, data)
/** 木牛流马补粮：cardId 要扣置的手牌；toSeat 有效时转移整张宝物及全部粮 */
export const sendLiang = (roomId, data) => http.post(`/game/rooms/${roomId}/liang`, data)
export const dissolveRoom = (roomId, playerId) =>
  http.delete(`/game/rooms/${roomId}`, { params: { playerId } })
export const leaveRoom = (roomId, playerId) =>
  http.post(`/game/rooms/${roomId}/leave`, { playerId })

/** 投降：发起投票（队友全票同意才生效） */
export const surrender = (roomId, playerId) =>
  http.post(`/game/rooms/${roomId}/surrender`, { playerId })
/** 投降表决：agree=true 同意投降 */
export const surrenderVote = (roomId, playerId, agree) =>
  http.post(`/game/rooms/${roomId}/surrender-vote`, { playerId, agree })
/** 发起人撤回投降投票 */
export const surrenderWithdraw = (roomId, playerId) =>
  http.post(`/game/rooms/${roomId}/surrender-withdraw`, { playerId })

// 开局选将：整组重随一次（重随后上一批仍可选）
export const reroll = (roomId, playerId) =>
  http.post(`/game/rooms/${roomId}/reroll`, { playerId })

// 房主切换武将池：CLASSIC 经典 / STANDARD 标准 / GODS 诸神之战
export const setGeneralPool = (roomId, playerId, generalPool) =>
  http.post(`/game/rooms/${roomId}/general-pool`, { playerId, generalPool })

export default http