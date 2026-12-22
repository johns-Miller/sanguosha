# 三国杀 · 接口文档

- Base URL：`http://localhost:8080`
- 统一响应格式：

```json
{ "code": 0, "message": "ok", "data": { } }
```

`code != 0` 表示业务错误，`message` 为可直接展示给用户的中文提示。

---

## 1. 创建房间

```
POST /api/game/rooms
```

请求：

```json
{ "playerId": "p_abc123", "nickname": "刘备", "robots": 2 }
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `playerId` | 是 | 前端生成的玩家标识 |
| `nickname` | 是 | 昵称，同房间内唯一 |
| `robots` | 否 | **人机对战**：建房时直接补几名电脑玩家（1-4，龙虎斗最多 3，斗地主最多 2）。带此参数时创建者仍是座位 0，电脑依次坐 1..N（昵称「电脑1」…、`playerId` 为 `bot-{roomId}-{i}`），房间跳过等待阶段直接进入选将；不传或传 0 为普通房间 |
| `generalPool` | 否 | **武将池**：`CLASSIC` 经典（默认，稀有武将按概率混入）/ `STANDARD` 标准（只出普通概率武将，绝无神 / 乐 / 界 / 妖）/ `GODS` 诸神之战（只从 12 名稀有武将里等概率随机）。不传或传错值按经典处理；建好的等待房还能用 `/general-pool` 改 |
| `mode` | 否 | 对局模式：`DRAGON_TIGER` = **龙虎斗 2v2**（固定 4 人，1/4 号位为龙、2/3 号位为虎，无主公）；`DOU_DIZHU` = **斗地主**（固定 3 人，需登录 + 欢乐豆 ≥ 1000，见「12. 斗地主」）；不传 / 其他值为身份局。自由模式 `freeMode` 可与它同时使用（斗地主不启用） |

响应 `data` 为完整房间状态（见「状态结构」），其中 `rooms[].roomId` 为 6 位房间号。
创建者在**大厅 / 选将阶段**坐 1 号位（座位 0），主公身份随机、与座位无关；**正式开局那一刻位次会随机重排**，所有人的座位号重新分配（见「状态结构」里的 `players[].seat`）。龙虎斗不洗座位：1/4 号位固定为【龙】、2/3 号位固定为【虎】，创建者坐 1 号位。普通房间建成后由房主在等待区补电脑的接口见「2.1 添加电脑玩家」。

---

## 2. 加入房间

```
POST /api/game/rooms/{roomId}/join
```

```json
{ "playerId": "p_def456", "nickname": "曹操" }
```

幂等：同一 `playerId` 重复调用直接返回当前状态。
游戏已开始时加入会返回错误「游戏已开始，无法加入」。
同一房间内**昵称不能重复**（按 trim 后、截断到 12 字的结果比对），重名返回错误「昵称「X」已被占用，请换一个昵称」；昵称为空时自动取「玩家N」，同样参与查重。

---

## 2.1 添加电脑玩家（房主）

```
POST /api/game/rooms/{roomId}/add-bot
```

```json
{ "playerId": "p_abc123" }
```

等待开局阶段由房主补入一名电脑玩家，多人房也能用（2 个真人可补成 3-5 人身份局）。

- 仅房主可调用，非房主返回「只有房主可以添加电脑」
- 仅 `WAITING` 状态可调用，已开局返回「游戏已经开始，无法添加电脑」
- 人数上限 5，满员返回「房间已满（最多 5 人）」；龙虎斗上限 4（「房间已满（最多 4 人）」）
- 电脑昵称按房内顺序「电脑1」「电脑2」…，若与真人昵称重复会自动顺延；`playerId` 形如 `bot-{roomId}-{n}`
- 添加后房间仍停在 `WAITING`，不会自动开局，需房主再调用「开始游戏」

响应同「加入房间」，为完整房间状态。

---

## 3. 房间列表

```
GET /api/game/rooms
```

```json
{
  "code": 0,
  "data": [
    { "roomId": "861181", "playerCount": 3, "robotCount": 1, "maxPlayers": 5,
      "status": "WAITING", "statusCn": "等待加入", "host": "刘备",
      "dragonTiger": false, "freeMode": false,
      "generalPool": "GODS", "generalPoolCn": "诸神之战" }
  ]
}
```

`generalPool` / `generalPoolCn` 标明这局用的武将池（`CLASSIC` / `STANDARD` / `GODS`），前端据此在房间列表打「标准」「诸神之战」标签。`robotCount` 为房内电脑玩家数量。列表规则：1 名真人 + 电脑的单人人机房不展示；2 名及以上真人的房间即使补了电脑也会展示，方便其他真人加入。

---

## 4. 开始游戏

```
POST /api/game/rooms/{roomId}/start
```

```json
{ "playerId": "p_abc123" }
```

仅房主可调用；人数需在 2-5 之间。**龙虎斗必须正好 4 人**，否则返回「龙虎斗需要正好 4 名玩家（2v2）」。

调用后房间进入 `CHOOSING`（选将中）状态，不会立刻发牌，需每名玩家完成选将。身份局（有主公）是**主公先选**：主公选定后其武将会立即公开，其他人才能调用 `/choose`；龙虎斗、斗地主与无主公的 2 人局仍是所有人同时选。

龙虎斗开局后：座位不重排（1/4 号位为龙、2/3 号位为虎），1、2、3 号位各 4 张起手、4 号位 5 张；1 号位先手，其第一个摸牌阶段只摸 1 张；一方两人全部阵亡时另一方获胜。

---

## 4.1 选将

```
POST /api/game/rooms/{roomId}/choose
```

```json
{ "playerId": "p_abc123", "general": "关羽" }
```

- 开局时每名玩家会分到 **3 个随机候选武将**，66 名常规武将的池子全局共享、互不重复（5 人局共发出 15 个）；12 位稀有武将（7 位神将、乐·蔡文姬、卧龙诸葛 15%、神·姜维 1%、武·陆逊 1%、界·徐盛 50%、妖·周泰 10%，其余 5%）各自独立掷概率，命中后顶替普通候选位，因此候选里可能出现稀有武将
- **武将池**由建房参数 `generalPool` 决定（见 §1 创建房间），只影响候选怎么随机，身份、体力、技能结算一概不变：
  | 池 | 候选来源 |
  |---|---|
  | `CLASSIC` 经典（默认） | 66 常规 + 12 稀有按概率混入 |
  | `STANDARD` 标准 | 只有 66 常规，**不会**出现神 / 乐 / 界 / 妖 |
  | `GODS` 诸神之战 | 只有 12 稀有，**等概率**随机、不做概率检定；每人独立抽自己的 3 个（同一人不重复，不同人之间可能撞将） |
- **整组重随一次**（见 4.1.1）：选将阶段每人有 1 次机会把当前 3 个候选整组换掉；**上一批会保留在 `candidatesOld` 里仍然可以选**，所以重随不会丢牌
- 自由模式（`freeMode=true`）下候选改为**全部 78 名武将**（66 常规 + 12 稀有），不再掷稀有概率；`/choose` 可传任意武将名，也允许不同玩家选同一个武将，且在自己未定稿前可以重复调用改选
- `general` 必须是自己的候选之一（当前批 `candidates` 或重随前的 `candidatesOld`）；全部玩家选完前可以重复调用改选，也可以先调用 `/unchoose` 清空后重选
- **主公优先**：身份局主公未选时，其他玩家调用返回「请等待主公先选择武将」；主公选定后其他人才能选。主公公开后若已有其他玩家选将，主公再改选返回「其他玩家已经开始选择，主公不能改选武将」
- 全部玩家选完后，房间自动从 `CHOOSING` 变为 `PLAYING`，发 4 张起始手牌并进入主公回合
- 候选武将只有本人能看到：`players[i].candidates`（含技能名、技能描述、性别、**体力上限 `hp`**），其他玩家该字段为空
- **选将阶段别人选了谁是隐藏的（主公除外）**：`status=CHOOSING` 时，除本人与「已选定的主公」外，`players[].general` / `gender` / `kingdom` / `skills` / `generalDesc` 一律为 `null` / 空（`generalPicked` 仍保留，前端据此显示「已选择」）；主公一旦选定就立即公开，供其他人选将时参考；其余人开局后才公开
- `players[i].generalPicked` 表示该玩家是否已完成选将

### 4.1.1 整组重随候选（每人一局一次）

```
POST /api/game/rooms/{roomId}/reroll
```

```json
{ "playerId": "p_abc123" }
```

- 仅 `status=CHOOSING` 可用；调用后当前 3 个候选整体搬进 `players[i].candidatesOld`，再发 3 个新候选到 `candidates`，`rerollLeft` 归 0
- 新旧两批互不重复，且都会避开本局其他人已经拿到过的候选；经典模式的重随仍然按概率重新掷稀有顶替，诸神之战的重随只会从 12 名稀有武将里等概率再抽
- **重随前后都可以选**：`/choose` 接受 `candidates` ∪ `candidatesOld` 里的任意武将
- 失败情形：`当前不是选将阶段`、`你不在这个房间里`、`自由模式全部武将任选，不需要重随`、`你已经选定武将，不能重随`、`你已经用过这次重随了`
- 自由模式不提供重随（本来就能任选全部武将）；机器人不会重随，机会留给人

### 4.1.2 切换武将池（房主）

```
POST /api/game/rooms/{roomId}/general-pool
```

```json
{ "playerId": "p_abc123", "generalPool": "GODS" }
```

- 只有**房主**能调，且限 `WAITING`（等待开局）或 `CHOOSING`（选将阶段）；切换后按新池子**重发全部人的候选**，已选定的武将也会被清空重选
- `generalPool` 只能是 `CLASSIC` / `STANDARD` / `GODS`（大小写不敏感），其他值返回 `未知武将池，只能选 CLASSIC / STANDARD / GODS`
- 失败情形：`对局已开始，无法切换武将池`、`只有房主可以切换武将池`、`未知武将池…`

### 4.2 取消选将

```
POST /api/game/rooms/{roomId}/unchoose
```

```json
{ "playerId": "p_abc123" }
```

- 仅 `CHOOSING` 阶段、且本人已经选过武将时可用；清空 `general` / `skills`，恢复默认体力，回到候选列表
- 所有模式（普通二选一、自由模式、龙虎斗）都支持；取消后可重新调用 `/choose`
- 身份局主公一旦有人开始选将后不能取消，返回「其他玩家已经开始选择，主公不能取消重选」
- 全部玩家已选完、房间进入 `PLAYING` 后返回「当前不是选将阶段」

状态流转：`WAITING` →（房主开始）→ `CHOOSING` →（全员选完）→ 逐名角色开局换牌 → `PLAYING` → `FINISHED`

---

## 5. 轮询游戏状态

```
GET /api/game/rooms/{roomId}/state?playerId=p_abc123
```

建议 1-1.5 秒轮询一次。`playerId` 可省略（观战视角），此时看不到任何人的手牌与身份。

### 状态结构

```json
{
  "roomId": "861181",
  "status": "PLAYING",
  "statusCn": "进行中",
  "phase": "PLAY",
  "phaseCn": "出牌阶段",
  "round": 3,
  "currentSeat": 2,
  "winner": null,
  "mySeat": 0,
  "myRole": "LORD",
  "myRoleCn": "主公",
  "douDizhu": false,
  "dizhuSeat": -1,
  "baseScore": 1,
  "bids": [],
  "deckCount": 78,
  "discardCount": 12,
  "playerCount": 5,
  "hostSeat": 0,
  "canSurrender": true,
  "surrenderCooldown": 0,
  "surrender": null,
  "stats": {
    "round": 3,
    "aliveCount": 4,
    "totalPlayers": 5,
    "totalDamage": 7,
    "totalKills": 1
  },
  "updatedAt": 1733300000000,
  "log": ["[21:03:12] 游戏开始：5 人局，主公【刘备】", "..."],
  "logs": [
    { "round": 0, "time": "21:02:58", "text": "开始选将【经典】：每人从三个随机武将中三选一，还可以整组重随一次" },
    { "round": 1, "time": "21:03:11", "text": "位次已打乱：刘备（1号位）、曹操（2号位）、..." },
    { "round": 1, "time": "21:03:12", "text": "游戏开始：5 人局，主公【刘备】" }
  ],
  "players": [
    {
      "seat": 0,
      "name": "刘备",
      "general": "刘备",
      "role": "LORD",
      "roleCn": "主公",
      "hp": 5,
      "maxHp": 5,
      "handCount": 4,
      "alive": true,
      "quit": false,
      "damageDealt": 3,
      "damageTaken": 2,
      "kills": 1,
      "current": true,
      "you": true,
      "robot": false,
      "chained": false,
      "flipped": false,
      "distance": -1,
      "inAttackRange": false,
      "liangCount": 0,
      "equips": [
        { "id": 88, "typeCn": "青龙偃月刀", "category": "WEAPON", "range": 3, "desc": "攻击范围 3" }
      ],
      "judges": [],
      "tianrenMarks": 0,
      "jiufaCount": 0,
      "jiufaPending": false,
      "handLimitByMaxHp": false,
      "ruxianActive": false,
      "lastUsedPoint": 0,
      "pojunCount": 0,
      "chuangCount": 0,
      "chuangCards": [],
      "duanmaiArmed": false,
      "duanmaiActive": false
    }
  ],
  "canLiang": false,
  "liang": [],
  "hand": [
    {
      "id": 26,
      "suit": "♥",
      "suitCn": "红桃",
      "red": true,
      "point": "K",
      "label": "红桃K",
      "type": "SHA",
      "typeCn": "杀",
      "category": "BASIC",
      "categoryCn": "基本牌",
      "range": 0,
      "desc": "出牌阶段，对攻击范围内一名角色使用，造成 1 点伤害"
    }
  ],
  "pending": {
    "uid": 107,
    "type": "SHAN",
    "seat": 1,
    "prompt": "【刘备】对你使用【杀】，请出【闪】或放弃",
    "need": 0,
    "options": [12, 15],
    "sourceSeat": 0,
    "targetSeat": -1,
    "yours": false
  }
}
```

字段说明：

| 字段 | 说明 |
|---|---|
| `hand` | **只包含自己的手牌**；其他人的牌只知道 `handCount` |
| `liang` | **只包含自己**在【木牛流马】下的粮（牌面对象同 `hand`）；别人的粮只看 `players[].liangCount` |
| `hand[].hujia` | 自己手牌是否带「胡笳」标记（乐·蔡文姬【霜笳】），前端在牌面左上角标 `笳`；别人手里的胡笳只能通过 `players[].hujiaCount` 看到数量 |
| `canLiang` | 现在能不能补粮：自己的回合 + 出牌阶段 + 已装备【木牛流马】+ 本回合没补过 + 粮未满 5 张 + 手里有牌 |
| `canHuangtian` | 现在能不能发动【黄天】：自己是群势力 + 出牌阶段 + 本回合没交过 + 场上有当主公的张角（自己不是张角）+ 手里有【闪】或【闪电】 |
| `huangtianSeat` | 【黄天】的接收者座位（当主公的张角），没有则 `-1` |
| `players[].kingdom` | 势力：`魏` / `蜀` / `吴` / `群` / `神`，前端按势力配色显示徽标；【救援】【黄天】依赖该字段 |
| `candidates[].kingdom` | 候选武将的势力，同上 |
| `players[].candidates[].hp` | 候选武将的体力上限（未计主公 +1），前端在选将卡上展示「体力 N」 |
| `players[].candidatesOld` | **只有本人有值**：整组重随前的上一批候选（结构同 `candidates`）。没重随过、或本局重随机会没用（自由模式）时为空；`/choose` 仍可以从这里面选 |
| `players[].rerollLeft` | 本人的重随剩余次数（选将阶段初始为 `1`，重随后为 `0`；自由模式恒为 `0`）。别人的该字段固定为 `0`，不外泄 |
| `players[].liangCount` | 该角色名下的粮数量（人人可见）；宝物类装备在 `equips` 里 `category=TREASURE` |
| `interactions` | 互动道具记录，前端按 `id` 增量播放动画，见 §10.3 |
| `arrows` | 最近一次攻击指向：`{ id, fromSeat, toSeats[], cardCn }`，前端按 `id` 去重后画箭头，约 3 秒淡出；没有指向时为 `null` |
| `players[].role` | 身份可见性：自己 / 阵亡者 / 主公 / 龙虎斗全员 / 对局结束 → 有值，否则为 `null`（2 人局无主公，只有自己与阵亡者公开）。取值为 `LORD` / `LOYAL` / `REBEL` / `SPY` / `DRAGON`（龙）/ `TIGER`（虎）。人机对战中电脑同样只能利用这些公开身份和战况日志推断其他玩家立场，不会读取存活玩家的隐藏身份 |
| `players[].starCount` | 神·诸葛亮【七星】置于武将牌旁的【星】数量，所有人可见 |
| `players[].stars` | **只包含自己**的【星】明细；别人只能看到 `starCount` |
| `players[].nightmareMarks` | 神·关羽【武魂】「梦魇」标记数量，所有人可见 |
| `players[].luoyiActive` | 许褚【裸衣】本回合是否已发动（伤害 +1 生效中），所有人可见；交回合自动变回 `false` |
| `players[].xiongluanUsed` | 张绣【雄乱】是否已发动（限定技，整局一次），所有人可见 |
| `players[].judgeDisabled` / `equipDisabled` | 张绣发动【雄乱】后判定区 / 装备区是否已废除，永久生效且所有人可见 |
| `players[].handLocked` | 该角色当前是否被张绣【雄乱】封锁手牌（不能使用或打出手牌），所有人可见；仅在张绣本回合内为 `true` |
| `players[].qimouUsed` | 界·魏延【奇谋】是否已发动（限定技，整局一次），所有人可见 |
| `players[].qimouX` | 界·魏延本回合【奇谋】选择的 X（只在发动者本回合内为真实值，其余时候为 `0`），所有人可见 |
| `players[].dimengUsed` | 鲁肃【缔盟】本出牌阶段是否已发动，所有人可见；新回合重置 |
| `players[].tianCount` | 邓艾【屯田】置于武将牌上的【田】数量，所有人可见 |
| `players[].tian` | **只包含自己**的【田】明细（牌面），别人只能看到 `tianCount` |
| `players[].tiaoxinUsed` | 姜维【挑衅】本出牌阶段是否已发动，所有人可见 |
| `players[].tiaoxinInRange` | 该角色的攻击范围内是否含有当前视角玩家（姜维【挑衅】选目标用），所有人可见 |
| `players[].fangquanSkipped` | 刘禅【放权】本回合是否已跳过出牌阶段，所有人可见 |
| `players[].ruoyuUsed` | 刘禅【若愚】觉醒技是否已发动 |
| `players[].hunziUsed` | 孙策【魂姿】觉醒技是否已发动（制霸拒绝拼点的依据） |
| `players[].zhibaaUsed` | 该吴势力角色本出牌阶段是否已发动【制霸】 |
| `players[].shiCharge` / `shiChargeMax` | 势邓艾【屯田】当前蓄力点 / 蓄力点上限 |
| `players[].shiTuntianUsed` | 势邓艾本出牌阶段是否已发动【屯田】 |
| `players[].huashenCount` | 左慈【化身】牌数量（人人可见） |
| `players[].huashenRevealed` / `huashenSkill` | 左慈当前亮出的化身牌 / 获得的技能名（人人可见） |
| `players[].huashenCards` | **只包含自己**的化身牌列表（武将名） |
| `players[].juzhanYang` | 严颜【拒战】当前面：`true` 阳 / `false` 阴 |
| `players[].huangMarks` | 神·张角【异兆】当前「黄」标记数量，所有人可见 |
| `players[].lieshiUsed` | 族荀采【烈誓】本出牌阶段是否已发动，所有人可见 |
| `players[].daojieUsed` | 族荀采【蹈节】本回合是否已发动，所有人可见 |
| `players[].guanguUsed` / `guanguYang` / `guanguViewed` | 族钟琰【观骨】本阶段是否已发动 / 当前阴阳 / 上次观看牌数 |
| `players[].usedNameLengths` | 族钟琰【啸咏】展示：本回合已使用过的牌名字数集合（1~4 字等）；仅在该玩家自己的回合下发，其他时刻为空数组 |
| `players[].baozuUsed` | 族钟琰【保族】限定技是否已发动 |
| `players[].shenjunCount` / `shenjunNames` / `shenjunUsed` | 族荀淑【神君】标记数量 / 已标记牌名 / 本阶段是否已使用 |
| `players[].bolongUsed` | 族王淩【驳龙】本出牌阶段是否已发动 |
| `players[].hujiaCount` | 乐·蔡文姬【霜笳】当前的「胡笳」数量（人人可见）；胡笳不计入手牌数，其他角色与她的距离 +1/张（最多 +5） |
| `players[].fireDamageBonus` | 当前【狂风】造成的火焰伤害加成，所有人可见 |
| `players[].nonThunderImmune` | 当前是否受【大雾】保护（防止非雷电伤害），所有人可见 |
| `freeMode` | 是否「自由模式」：全部武将（含稀有）任选，用于测试武将 |
| `generalPool` | 本局武将池：`CLASSIC` 经典 / `STANDARD` 标准（无稀有武将）/ `GODS` 诸神之战（只有稀有武将）；建房后可由房主用 `/general-pool` 切换 |
| `generalPoolCn` | 上述池子的中文名（经典 / 标准 / 诸神之战），前端直接展示 |
| `canReroll` | 当前玩家此刻能不能整组重随（`status=CHOOSING` 且非自由模式且本人未选定武将且 `rerollLeft>0`）。观战者恒为 `false` |
| `dragonTiger` | 是否**龙虎斗 2v2**：固定 4 人、无主公，1/4 号位为【龙】、2/3 号位为【虎】，阵营开局公开（`players[].role` 为 `DRAGON` / `TIGER`） |
| `canSurrender` | 当前玩家现在能否发起投降（对局进行中、存活未退出、无进行中的投票、本阵营不在冷却期） |
| `surrenderCooldown` | 本阵营投降被否决后的剩余冷却轮数，`0` 表示没有冷却 |
| `surrenderPending` | `true` 表示投降已全票通过、阵亡正在等待当前结算收尾（此时不能再次发起，提示「上一次投降正在结算，请稍候」） |
| `surrender` | 进行中的投降投票（`SurrenderVO`），没有投票时为 `null`；字段见 [11.1 投降](#111-投降阵营全票表决) |
| `endPhaseWaiting` | 当前是否处于结束阶段主动技询问；为 `true` 时调用 `/end-phase` 逐个确认 |
| `endPhaseSkills` | 结束阶段可发动技能列表，元素为 `{ name, cn, desc, kind, starCount }` |
| `players[].distance` | 自己到该玩家的距离，自己或阵亡者为 `-1`；阵亡玩家不占据座位圈，距离只按剩余存活玩家重新计算 |
| `pending.uid` | 本次询问窗口的递增编号：同一个人、同一种询问被连续问两次（例如你先放弃了无懈，别人又顶上一张无懈）时 `uid` 不同，前端据此重新弹「轮到你响应」 |
| `pending.minNeed` / `pending.maxNeed` | 【七星】替换时允许选择的手牌/星数量范围：`minNeed=1`，`maxNeed=min(手牌数, 星数)` |
| `pending.starOptions` | 神·诸葛亮【七星】选星/替换时可供选择的【星】牌 id；普通询问为空数组 |
| `pending.revealedCards` | 神·吕蒙【涉猎】亮出的牌堆顶 5 张、【攻心】暂时看到的目标手牌，或【五谷丰登】当前亮出的牌；只返回给 `pending.yours=true` 的响应者，其他玩家和观战者为空数组 |
| `pending.options` | 当前可打出的牌 id 列表（前端据此高亮手牌） |
| `pending.seatOptions` | 允许选择的目标座位列表：大乔【流离】、小乔【天香】的转移目标，夏侯渊【神速】的虚拟【杀】目标等；其他询问为空数组 |
| `pending.yours` | 是否轮到自己响应 |
| `hostSeat` | 房主座位，房主中途退出后自动转让给下一位存活玩家 |
| `roleList` | 仅在 `status=PLAYING` / `FINISHED` 时填充：`["座位0 张三（刘备）主公", ...]`，供前端在浏览器 Console 打印本局全部身份，便于复盘；界面渲染仍按规则隐藏他人身份，不要用它显示身份 |
| `stats` | 战况汇总：轮次、存活人数、开局总人数、累计伤害、阵亡+退出人数 |
| `players[].quit` | 是否中途退出（退出者同时 `alive=false`） |
| `players[].robot` | 是否电脑玩家（人机对战）；`true` 时该座位由后端自动操作 |
| `players[].chained` | 是否处于【铁索连环】横置状态；横置者受到火 / 雷属性伤害会把伤害传导给其他横置角色并解锁 |
| `players[].flipped` | 翻面：`true` = 背面朝上，下次回合开始会翻回正面并跳过该回合；曹仁【解围】在翻回正面时触发 |
| `players[].damageDealt/damageTaken/kills` | 战况统计：造成伤害 / 承受伤害 / 击杀数 |
| `players[].skills` | 该武将的全部技能，元素为 `{ name, cn, desc, kind }`（`kind` = `ACTIVE` / `CONVERT` / `PASSIVE`）。普通武将通常有 1 个，孙尚香（枭姬 + 结姻）、貂蝉（离间 + 闭月）、神·赵云（绝境 + 龙魂）、曹仁（据守 + 解围）、荀彧（驱虎 + 节命）、庞统（连环 + 涅槃）有 2 个，董卓有 4 个（酒池 / 肉林 / 崩坏 / 暴虐）；`skill / skillCn / skillDesc / skillKind` 仍然保留，指向可主动发动的那个技能 |
| `players[].gender` | 武将性别，公开信息：`M` 男 / `F` 女（孙尚香【结姻】需要选择男性角色） |
| `players[].generalDesc` | 武将称号（前端「详情」悬浮），没有资料时为空串 |
| `players[].candidates[].skills` | 候选武将的技能列表，结构同 `players[].skills` |
| `players[].candidates[].generalDesc` | 候选武将的称号 |
| `log` | 战况日志纯文本视图，每条以 `[HH:mm:ss]` 时间戳开头（Asia/Shanghai） |
| `round` | 当前轮次：选将阶段为 `0`（前端显示「准备阶段」），正式开局为 `1`。**只有再次轮到轮次锚点才 +1**——锚点即开局首位行动的玩家（身份局是主公，2 人局是打乱后的 1 号位），因此绕过座位 0 不会提前进入下一轮；锚点阵亡 / 退出后顺延给接下来行动的玩家并从那里重新计轮 |
| `currentSeat` | 当前回合玩家的座位（位次）；开局即锚点座位 |
| `players[].seat` | 位次（从 0 起）。大厅与选将阶段按加入顺序编号，**全员选完武将正式开局的那一刻随机重排**（`players` 数组顺序与座位号同步改写），所以准备阶段看到的位次和对局中的位次不同；房主标记 `hostSeat`、聊天消息 `chat[].seat` 会一起跟着人改写，玩家始终用 `playerId` / `mySeat` 认人 |
| `logs` | 战况日志结构化视图，元素含 `round`（第几轮，`0` 为选将准备阶段）、`time`（`HH:mm:ss`）、`text`（正文）；前端据此把本轮与历史轮分开渲染 |

### pending.type 取值

| type | 含义 | 可用接口 |
|---|---|---|
| `SHAN` | 被杀指定，需出闪 | `/respond` |
| `SHA_RESP` | 南蛮入侵，需出杀 | `/respond` |
| `SHAN_RESP` | 万箭齐发，需出闪 | `/respond` |
| `JUEDOU` | 决斗，需出杀 | `/respond` |
| `TAO` | 濒死求桃 | `/respond` |
| `DISCARD` | 手牌超出上限，需弃牌 | `/discard` |
| `NULLIFY` | 有锦囊正在结算（或延时锦囊进入判定阶段生效前），询问是否打出无懈可击 | `/respond` |
| `JIEDA` | 被【借刀杀人】指定：对 `targetSeat` 出【杀】，否则交出武器 | `/respond` |
| `LONGDAO` | 青龙偃月刀：杀被闪避后，询问是否追加一张杀（问的是**攻击方**） | `/respond` |
| `GUANSHI` | 贯石斧：杀被闪避后，询问是否弃 2 张牌强制命中（问的是**攻击方**）；强制命中仍按原【杀】结算，`shaType` / `shaBonus`（火杀属性、酒加成）一并保留 | `/respond`（传 `cardIds`） |
| `DIZHU_BID` | 斗地主叫分：`options` 是本次可叫的分数（`0` 不叫，其余必须高于当前最高分） | `/bid` |
| `FARMER_REWARD` | 斗地主：一名农民阵亡后，存活农民选择摸两张牌或回复 1 点体力 | `/farmer-reward`（`draw`） |
| `FEIYANG` | 斗地主地主【飞扬】：判定阶段开始时，判定区有牌且手牌 ≥2，询问是否弃 2 张手牌跳过**一种**判定；`options` 是判定区各张牌的 id | `/feiyang`（传 `judgeCardId` + `cardIds`，`cardIds=[]` 表示放弃） |
| `HAOSHI` | 鲁肃【好施】：摸牌阶段开始询问是否多摸两张 | `/haoshi`（`active`） |
| `HAOSHI_GIVE` | 鲁肃【好施】：摸完手牌 >5，选择 `need` 张手牌交给 `seatOptions` 中手牌最少的角色 | `/haoshi-give`（`cardIds` + `targetSeat`） |
| `DIMENG` | 鲁肃【缔盟】：选择两名角色后，弃 `need` 张手牌；`options` 是这两名角色的座位 | `/dimeng`（`cardIds`） |
| `QIAOBIAN` | 张郃【巧变】：当前阶段开始，询问是否弃 1 张手牌跳过；`cardIds=[]` 放弃 | `/qiaobian` |
| `QIAOBIAN_TAKE` | 张郃【巧变】：跳过摸牌后，选择 1-2 名有手牌角色各获得一张手牌；`options` 是可选座位 | `/qiaobian-take`（`targetSeats`，空数组放弃） |
| `QIAOBIAN_MOVE` | 张郃【巧变】：跳过出牌后移牌；`options` 是可移动的场上牌 id，`seatOptions` 是目标座位 | `/qiaobian-move`（`moveCardId` + `targetSeat`，均空表示放弃） |
| `TUNTIAN` | 邓艾【屯田】：回合外失去牌后询问是否判定 | `/tuntian`（`active`） |
| `TIAOXIN` | 姜维【挑衅】：目标选择对姜维使用一张【杀】或放弃；`options` 是可用的【杀】 | `/respond`（传 `cardId`，空表示放弃） |
| `ZHIJI` | 姜维【志继】觉醒：选择回复 1 点体力或摸两张牌 | `/zhiji`（`option=1/2`） |
| `XIANGLE` | 刘禅【享乐】：杀的使用者选择弃一张基本牌，否则此【杀】对刘禅无效 | `/xiangle`（`cardId`，空表示不弃） |
| `FANGQUAN` | 刘禅【放权】：出牌阶段开始时是否跳过出牌阶段 | `/fangquan`（`skip`） |
| `FANGQUAN_END` | 刘禅【放权】：结束阶段弃一张手牌，选一名其他角色获得额外回合 | `/fangquan-end`（`cardId` + `targetSeat`，均空表示放弃） |
| `JIJIANG` | 主公技【激将】：蜀势力角色选择是否打出一张【杀】 | `/jijiang`（`cardId`，空表示不出） |
| `ZHIBAA_ACCEPT` | 孙策【制霸】：已觉醒的孙策选择是否拒绝拼点 | `/zhibaa-accept`（`accept`） |
| `ZHIBAA_RESP` | 孙策【制霸】：孙策选择拼点牌 | `/zhibaa-resp`（`cardId`） |
| `SHI_JIXI` | 势邓艾【急袭】：弃当前回合角色一张牌并选择虚拟【顺手牵羊】目标 | `/shi-jixi`（`costCardId`，`-1` 随机手牌；`targets`） |
| `GUZHENG` | 张昭张纮【固政】：选择返还给当前回合角色的一张弃牌 | `/guzheng`（`cardId`，空表示放弃） |
| `HUASHEN` | 左慈【化身】：回合开始 / 结束时选择更换亮出的化身牌及其技能；`generalOptions` 可选武将，`generalSkillOptions` 为每个武将可选技能，`currentGeneral` 当前亮出 | `/huashen`（`general`、`skill`；`general=null` 保持） |
| `XINSHENG` | 左慈【新生】：受到伤害后是否将游戏外武将牌置入化身牌堆 | `/xinsheng`（`active`） |
| `JUZHAN_YANG` | 严颜【拒战·阳】：成为其他角色【杀】目标后是否与其各摸一张并封锁 | `/juzhan`（`active`） |
| `JUZHAN_YIN` | 严颜【拒战·阴】：使用【杀】指定目标后是否获得其一张牌并封锁 | `/juzhan`（`active`） |
| `SANSHAO` | 神·张角【三首】：受到伤害时亮出牌堆顶三张，若含本回合未使用的牌类型则防止伤害 | `/sanshao`（`active`） |
| `SIJUN` | 神·张角【肆军】：准备阶段是否移去所有「黄」并获得总和 36 的牌 | `/sijun`（`active`） |
| `TIANJIE` | 神·张角【天劫】：选择至多 3 名其他角色承受雷电伤害 | `/tianjie`（`targets`，空数组表示放弃） |
| `LIESHI_OTHER` | 族荀采【烈誓】：被指定角色选择另一项执行 | `/lieshi-other`（`option=1/2/3`） |
| `DAOJIE` | 族荀采 / 族荀淑【蹈节】：失去体力 / 锁定技，令同族角色获得锦囊牌 | `/daojie`（`loseSkill`，空为失去 1 点体力；`targetSeat`） |
| `GUANGU` | 族钟琰【观骨】：从观看的牌堆顶 / 手牌中选一张 | `/guangu-choose`（`cardId`，空为放弃） |
| `SHENJUN` | 族荀淑【神君】：选择一种已标记牌名并使用所有神君牌；选择【杀】时 X 张神君牌逐张当 X 张【杀】使用，不计入出杀次数 | `/shenjun`（`name`、`targetSeat`） |
| `BAOZU` | 族钟琰【保族】：是否令同族濒死角色横置并回复 1 点体力 | `/baozu`（`active`） |
| `BOLONG` | 族王淩【驳龙】：目标选择第 1 / 2 项 | `/bolong-choice`（`option`） |
| `BOLONG_GIVE` | 族王淩【驳龙】：发动者选择交给目标的一张牌 | `/bolong-give`（`cardId`） |
| `BOLONG_TAKE` | 族王淩【驳龙】：目标选择交给发动者的牌 | `/bolong-take`（`cardIds`） |
| `QIXING_INIT` | 神·诸葛亮【七星】起始选牌：从 11 张候选中选 4 张作为手牌 | `/qixing/init` |
| `QIXING_REPLACE` | 神·诸葛亮【七星】摸牌阶段结束：用至少 1 张手牌替换等量【星】 | `/qixing/replace` 或 `/respond` 跳过 |
| `SHELIE` | 神·吕蒙【涉猎】：牌堆顶 5 张已亮出，每种花色至多选 1 张 | `/shelie`；`cardIds=[]` 表示不发动 |
| `GONGXIN` | 神·吕蒙【攻心】：观看一名其他角色的手牌，并处置其中一张红桃 | `/gongxin` |
| `YIJI` | 郭嘉【遗计】：牌堆顶 2 张已亮出，逐张交给任意角色（可以是自己） | `/yiji`；`cardId` / `targetSeat` 传 `null` 表示放弃剩余亮牌 |
| `LUOYI` | 许褚【裸衣】摸牌阶段询问：是否少摸一张牌换本回合杀 / 决斗伤害 +1 | `/luoyi`；`active=true` 发动（摸 1 张），`false` 不发动（摸 2 张） |
| `LIEREN` | 祝融【烈刃】：用【杀】造成伤害后询问是否与目标拼点 | `/lieren`；`cardId` 为选中的手牌，传 `null` 表示放弃 |
| `LIEREN_RESP` | 祝融【烈刃】：被拼点的一方选牌 | `/lieren`；`cardId` 必填，`revealedCards` 为对方亮出的拼点牌 |
| `TUXI` | 张辽【突袭】：摸牌阶段开始时选择 1-2 名有手牌的其他角色 | `/tuxi`；`targetSeats` 为座位数组，空数组表示放弃突袭 |
| `GANGLIE` | 夏侯惇【刚烈】：受到伤害后询问是否进行判定 | `/ganglie`；`active=true` 判定，`false` 放弃 |
| `GANGLIE_CHOICE` | 夏侯惇【刚烈】：判定不为红桃后，伤害来源二选一 | `/ganglie-choice`；`choice=1` 弃两张手牌，`2` 受 1 点伤害；`options` 里没有 1 表示手牌不足两张 |
| `LIANYING` | 陆逊【连营】：失去最后的手牌后询问是否摸一张 | `/lianying`；`active=true` 摸一张，`false` 放弃 |
| `FANJIAN_SUIT` | 周瑜【反间】：令目标选择一种花色（`sourceSeat` 是周瑜，`sourceCard` 是已选中的那张手牌） | `/fanjian-suit` |
| `GUIDAO` | 张角【鬼道】/ 司马懿【鬼才】：判定牌已亮出，询问是否打出一张牌替换（`options` 为可打出的手牌：鬼道只有黑色牌，鬼才全部手牌，`sourceCard` 是原判定牌，`targetSeat` 是判定归属者） | `/guidao`；`cardId` 传 `null` 表示不替换 |
| `GUANXING` | 诸葛亮【观星】：准备阶段亮出牌堆顶 X 张牌（`revealedCards` 按牌堆顺序），等待调整顺序 | `/guanxing` |
| `LIULI` | 大乔【流离】：成为【杀】目标，询问是否弃牌转移（`options` 为可弃置的手牌 + 装备，`seatOptions` 为可转移到的座位，`sourceCard` 是这张【杀】） | `/liuli`；`cardId` 传 `null` 表示不发动 |
| `TIANXIANG` | 小乔【天香】：受到伤害（伤害已寄存，体力未扣），询问是否弃红桃手牌转移（`options` 为可弃的红桃手牌，含红颜下的黑桃；`seatOptions` 为可转移到的座位；`sourceSeat` 为伤害来源） | `/tianxiang`；`cardId` 传 `null` 表示放弃，寄存的伤害照常结算 |
| `TIANXIANG_CHOICE` | 小乔【天香】第二步：已选定目标，二选一（`targetSeat` 为目标座位，`causeCard` 为弃置的那张红桃牌） | `/tianxiang-choice`；`option` 传 `1` 或 `2` |
| `LVXIN_CHOICE` | 神·华佗【滤心】第二步：牌已交给目标，二选一（`targetSeat` 为目标座位，`need` 为 X＝当前轮数且最多 5，`options` 固定 `[1,2]`） | `/lvxin-choice`；`option` 传 `1`（令其摸 X 张）或 `2`（令其随机弃 X 张） |
| `YAOWU` | 华雄【耀武】：红色【杀】对华雄造成伤害后，询问**伤害来源**（`seat`/`yours` 都是来源，`targetSeat` 为华雄） | `/yaowu`；`option` 传 `1`（回复 1 点体力）或 `2`（摸 1 张牌）；未受伤时 `options` 只有 `[2]` |
| `LEIJI` | 张角【雷击】：使用 / 打出【闪】后询问是否令一名其他角色判定 | `/leiji`；`targetSeat` 传 `null` 表示放弃 |
| `WUGU_PICK` | 五谷丰登：从亮出的牌里选 1 张（`revealedCards` 为亮出的牌，`options` 为可选的牌 id）；使用者先选，之后按座位顺序轮流，每人 1 张 | `/pick-card` |
| `MULLIGAN` | 开局换牌：询问当前玩家是否重抽全部初始手牌（`options=[1,0]`，`need` 为手牌数） | `/mulligan`；`active=true/false` |
| `SHENSU` | 夏侯渊【神速】：回合开始选择至多三项（`options=[1,2,3]`，`seatOptions` 为合法目标座位，`yours=true`） | `/shensu`；`choices` 为 1/2/3 的子集，选第 2 项时 `equipCardId` 传要弃置的装备牌 id |
| `SHENSU_TARGET` | 夏侯渊【神速】：为一张虚拟【杀】选择目标（`seatOptions` 为可选的存活角色） | `/shensu-target`；`targetSeat` |
| `JUSHOU` | 曹仁【据守】：结束阶段询问是否翻面摸四张（`options=[1,0]`） | `/jushou`；`active=true/false` |
| `JUSHOU_CHOICE` | 曹仁【据守】：摸牌后二选一，`options` 为当前可用的 1/2（1=弃非装备牌，2=使用装备牌） | `/jushou-choice`；`option` + 对应手牌 `cardId` |
| `JIEWEI` | 曹仁【解围】：从背面翻至正面，`options` 为可弃置的手牌 / 装备 id；可移动的场上牌与目标座位由前端从 `players` 的装备区 / 判定区计算 | `/jiewei`；`cardId` 为弃牌（传 `null` 放弃），`moveCardId` 为场上要移动的牌，`targetSeat` 为落点 |
| `POJUN` | 界·徐盛【破军】：使用【杀】指定目标后，`options` 为目标手牌 + 装备区牌 id（手牌在前、装备在后），`maxNeed` 为至多扣置张数，`targetSeat` 为目标座位 | `/pojun`；`cardIds=[]` 表示不发动 |
| `DUANMAI` | 妖·周泰【断脉】：成为非【杀】伤害牌目标后，`seatOptions` 为可指定的存活角色座位（`all=true`，含自己） | `/duanmai`；`targetSeat=null` 表示放弃 |
| `FENJI` | 周泰【奋激】：某角色手牌被其他角色弃置 / 获得后，询问是否失去 1 点体力令其摸两张（`targetSeat` 为受益角色，`sourceSeat` 为造成失去的角色） | `/fenji`；`active=true/false` |
| `CONGJIAN` | 张绣【从谏】：成为多目标锦囊的目标后，`options` 为可交出的手牌 + 装备牌 id，`seatOptions` 为其他目标座位 | `/congjian`；`cardId` + `targetSeat`，两者都为空表示不发动 |
| `KUANGGU` | 界·魏延【狂骨】：对距离 1 以内角色造成 1 点伤害后，`options` 为 `[1,2]`（满血时只有 `[2]`） | `/kuanggu`；`option=1` 回复体力，`option=2` 摸牌 |
| `GUHUO_ASK` | 于吉【蛊惑】：已扣置一张手牌并声明牌名，询问一名其他角色是否质疑（`sourceSeat` 为于吉，`hiddenCardId` 为扣置牌，`declaredType` 为声明牌名，`seatOptions` 为此牌目标） | `/guhuo-ask`；`doubt=true` 质疑 / `false` 不质疑 |
| `QUHU_RESP` | 荀彧【驱虎】：被拼点角色选择拼点牌（`sourceSeat` 为荀彧，`targetSeat` 为荀彧，`revealedCards` 为荀彧亮出的牌，`options` 为目标手牌） | `/quhu-resp`；`cardId` |
| `QUHU_DAMAGE` | 荀彧【驱虎】：拼点赢后选择伤害目标（`sourceSeat` 为被拼点角色，`seatOptions` 为其攻击范围内角色） | `/quhu-damage`；`targetSeat` |
| `JIEMING` | 荀彧【节命】：选择一名角色摸至其体力上限（至多 5 张，`targetSeat` 为荀彧自己，`seatOptions` 为合法角色） | `/jieming`；`targetSeat=null` 放弃 |
| `NIEYU` | 庞统【涅槃】：濒死时询问是否发动限定技（`seat` 为庞统，`sourceSeat` 为伤害来源） | `/nieyu`；`use=true/false` |
| `TIANYI_RESP` | 太史慈【天义】：被拼点角色选择拼点牌（`sourceSeat` 为太史慈，`targetSeat` 为太史慈，`revealedCards` 为太史慈亮出的牌，`options` 为目标手牌） | `/tianyi-resp`；`cardId` |
| `XIONGMU_START` | 武·陆逊【雄幕】：每轮开始时询问是否发动（`options=[1,0]`） | `/xiongm-start`；`active=true/false` |
| `XIONGMU_PUT` | 武·陆逊【雄幕】：选择任意张手牌随机置入牌堆（`options` 为手牌 id，`minNeed=0`） | `/xiongm-put`；`cardIds=[]` 跳过 |
| `JIUFA_START` | 神·姜维【九伐】：已凑满 9 个不同牌名，询问是否亮出牌堆顶九张（`options=[1,0]`） | `/jiufa-start`；`active=true/false` |
| `JIUFA_PICK` | 神·姜维【九伐】：亮出的牌中可获得的重复点数牌 id 在 `options`，`revealedCards` 为全部亮牌 | `/jiufa-pick`；`cardId=null` 放弃剩余选牌 |

---

## 6. 出牌

```
POST /api/game/rooms/{roomId}/play
```

```json
{ "playerId": "p_abc123", "cardId": 26, "targets": [3] }
```

- `targets` 为目标座位号数组
- 需要目标的牌：杀、决斗、过河拆桥、顺手牵羊、乐不思蜀、兵粮寸断、火攻（均 1 个目标）、**铁索连环（1-2 个目标）**
- 不需要目标的牌：桃、无中生有、南蛮入侵、万箭齐发、桃园结义、五谷丰登、闪电、所有装备（传 `[]`）
- **借刀杀人**：`targets` 必须传 **2 个座位**，顺序为 `[持刀者, 被【杀】的目标]`；持刀者装备区里必须有武器且不能是自己，目标必须在持刀者的攻击范围内（可以是自己，但不能与持刀者同一人），目标空城（无手牌）时拒绝
- **铁索连环**：`targets` 传 1-2 个座位，**无距离限制且可以包含自己**；命中后切换目标的横置状态；也可直接弃置换 1 张牌，见 §9.1 重铸
- **方天画戟**：当这张杀是你最后一张手牌时，`targets` 最多可传 3 个座位
- **丈八蛇矛**：额外传 `extraCardId`，表示把两张手牌当一张杀打出
- **朱雀羽扇**：装备后传 `"asFire": true`，可把一张普通【杀】当火【杀】使用；不传或 `false` 则按普通杀结算

```json
{
  "playerId": "p_abc123",
  "cardId": 26,
  "extraCardId": 41,
  "targets": [2, 3, 4]
}
```

常见错误提示：

| 提示 | 原因 |
|---|---|
| 还没轮到你 | 不是自己的回合 |
| 当前不是出牌阶段 | 阶段不对 |
| 请先完成当前响应 | 有 pending 未处理 |
| 锦囊结算中，请先完成无懈可击询问 | 有人正在决定是否出无懈 |
| 【X】不在攻击范围内：与其距离 N，当前武器【…】攻击范围 M（【诸葛连弩】只加出杀次数、攻击范围仍是 1…） | 距离 > 武器范围 |
| 本回合已出过【杀】：手里的【诸葛连弩】要先「使用」装备到武器栏… | 连弩在手牌里没装备 |
| 本回合已出过【杀】（把【诸葛连弩】装备上、或张飞【咆哮】…） | 杀次数限制 |
| 【X】空城：没有手牌不能被杀指定 | 目标为无手牌的诸葛亮 |
| 杀只能指定 1 个目标（方天画戟用最后一张手牌时可指定至多 3 个） | 目标数超限 |
| 只有装备丈八蛇矛才能将两张手牌当【杀】使用 | 没装丈八却传了 extraCardId |
| 只有装备【朱雀羽扇】才能把普通【杀】当火【杀】使用 | 没装朱雀却传了 `asFire: true` |
| 只有普通【杀】可以通过【朱雀羽扇】当火【杀】使用 | 对火杀 / 雷杀传了 `asFire: true` |
| 铁索连环需要指定 1-2 名角色 | 目标数为 0 或超过 2 |
| 不能重复指定同一名角色 | 铁索连环 targets 里有重复座位 |
| 借刀杀人需要指定 2 名角色：先选持刀者，再选被【杀】的目标 | 借刀杀人 targets 不是 2 个 |
| 装备区里没有武器牌，不能成为借刀杀人的目标 | 持刀者没有武器 |
| 不在【X】的攻击范围内（距离 n，武器范围 m） | 被【杀】的目标超出持刀者攻击范围 |
| 体力已满，不能使用桃 | 满血吃桃 |
| 闪只能用于响应，不能主动打出 | 主动出闪 |
| 无懈可击只能在锦囊结算时使用 | 主动出无懈 |

---

### 6.1 无懈可击链的询问文案

`pending.type = NULLIFY` 时 `prompt` 会随链条层数变化，前端直接展示即可（`options` 是该玩家手里的无懈可击 id 列表）。

> **防作弊**：无懈询问只把「问的是谁」告诉被问的人。其他人拿到的 `pending.seat = -1`、`options = []`、`prompt = 等待有无懈可击的玩家行动`，因此无法从状态里推断谁手里有无懈可击；被问到自己时 `yours=true`，才返回真实座位、选项与具体文案。

**询问时机**：普通锦囊在「使用后、结算前」询问；延时锦囊（乐不思蜀 / 兵粮寸断 / 闪电 / 大闪电）在使用时不问，等进入判定阶段、**判定生效前**才询问，被抵消则不进行判定、直接进弃牌堆。

| 链条状态 | prompt 示例 |
|---|---|
| 第 0 张（还没人打无懈） | `是否对【顺手牵羊】使用【无懈可击】？` |
| 第 1 张（锦囊已被抵消） | `【乙】的【无懈可击】已经把【顺手牵羊】抵消了，再打一张【无懈可击】可以让【顺手牵羊】重新生效（当前第 1 张）` |
| 第 2 张（上一张无懈被抵消，锦囊将生效） | `【丙】的【无懈可击】抵消了上一张【无懈可击】，【顺手牵羊】即将生效，可再打一张【无懈可击】把它抵消（当前第 2 张）` |

- 层数奇偶决定锦囊最终是否生效：奇数 = 抵消，偶数 = 生效
- 每打出一张无懈，就从他的下家重新开一轮询问，只跳过刚打出这张无懈的人；已经放弃过的人仍会被再次问到
- 手里没有【无懈可击】的角色直接跳过，不产生 pending
- 前端约定：链上（存在 `NULLIFY` 待响应）时轮询间隔降到 250ms；每个询问窗口带独立 `uid`，同一个人第二次被问也会重新弹「轮到你响应」；提示框 2.5s 自动收起，可打出的手牌金边高亮
- 前端在非本人响应时统一显示「等待有无懈可击的玩家行动……」，不再显示具体座位

### 6.2 五谷丰登选牌

`pending.type = WUGU_PICK` 时，用 `POST /pick-card` 传 `{ playerId, cardId }` 选走一张：

- 亮出牌数 = 当前存活人数；**使用者先选**，之后从使用者的下家开始按座位顺序轮流，每人各选 1 张
- `pending.revealedCards` 是当前还没被选走的牌，`pending.options` 是这些牌的 id
- 选完最后一人后 `pending` 自动消失，亮出的牌全部进各人手牌；若中途有人退出导致没人可选，剩余的牌进弃牌堆

---

## 7. 响应

```
POST /api/game/rooms/{roomId}/respond
```

出牌响应：

```json
{ "playerId": "p_def456", "cardId": 12, "giveUp": false }
```

贯石斧弃两张牌（仅 `pending.type = GUANSHI` 时使用）：

```json
{ "playerId": "p_abc123", "cardIds": [7, 19], "giveUp": false }
```

放弃：

```json
{ "playerId": "p_def456", "cardId": null, "giveUp": true }
```

- `cardId` 必须来自 `pending.options`，否则提示「这张牌不能用于本次响应」
- `GUANSHI` 类型改用 `cardIds`（长度必须为 2），传 `giveUp: true` 表示放弃发动
- **技能面板类询问**（`TIANXIANG` / `TIANXIANG_CHOICE` / `LVXIN_CHOICE` / `YAOWU` / `LIULI` / `GUANXING` / `GUIDAO` / `LEIJI` / `LIANYING` / `GANGLIE` / `GANGLIE_CHOICE` / `LIEREN` / `LIEREN_RESP` / `TUXI` / `SHELIE` / `GONGXIN` / `YIJI` / `LUOYI` / `QIXING_INIT` / `QIXING_REPLACE` / `FANJIAN_SUIT` / `PICK_CARD`）有各自的接口，不接受在这里直接打牌：
  - `cardId` 传 `null`（即点「放弃 / 不发动」）时按**不发动该技能**处理，流程照常继续——例如 `TIANXIANG` 时视为放弃天香，寄存的那次伤害照常结算；`GUANXING` 时按原顺序确认放回牌堆顶
  - 传了 `cardId` 或 `cardIds` 时不执行，返回明确指引（如「这是【天香】询问：请在面板里选一张红桃手牌并选择转移目标后点『天香』」），不会再报「未知的响应类型」
  - 需要玩家给出无法推断的输入（天香二选一、刚烈二选一、反间花色、烈刃拼点牌、七星起始选牌、顺手/拆牌选牌）时，一律返回指引文案
- `pending.type = JIEDA` 时可传 `"asFire": true`：装备【朱雀羽扇】时把普通【杀】当火【杀】打出；没装备会报「只有装备【朱雀羽扇】才能把普通【杀】当火【杀】打出」

---

## 8. 结束出牌阶段

```
POST /api/game/rooms/{roomId}/end-play
```

```json
{ "playerId": "p_abc123" }
```

若手牌数 > 体力值，会返回 `pending.type = DISCARD`；否则直接进入下家回合。

---

## 9. 弃牌

```
POST /api/game/rooms/{roomId}/discard
```

```json
{ "playerId": "p_abc123", "cardIds": [3, 8, 15] }
```

`cardIds` 数量必须 ≥ `pending.need`，否则提示还需弃几张。

---

## 9.1 重铸【铁索连环】

```
POST /api/game/rooms/{roomId}/recast
```

```json
{ "playerId": "p_abc123", "cardId": 68 }
```

把 `cardId` 指定的【铁索连环】弃置并立刻摸 1 张牌（手牌数不变）。

- 仅能重铸铁索连环，其他牌返回错误「只有【铁索连环】可以重铸」
- 必须自己的回合、出牌阶段、且当前无待响应
- **不算使用牌**：不触发黄月英「集智」，也不能被【无懈可击】响应

---

## 9.2 补粮【木牛流马】

```
POST /api/game/rooms/{roomId}/liang
```

```json
{ "playerId": "p_abc123", "cardId": 68 }
```

```json
{ "playerId": "p_abc123", "cardId": 68, "toSeat": 2 }
```

把 `cardId` 指定的一张**手牌**扣置到自己场上的【木牛流马】下当作「粮」；带 `toSeat` 时，先把这张手牌扣为粮，再把整张【木牛流马】和其中全部粮一起转入目标角色的宝物栏。

- 只能在自己回合的出牌阶段、当前没有待响应 / 无懈询问时调用，且**每回合限一次**
- 自己场上必须有【木牛流马】（`category=TREASURE` 的宝物牌），粮最多 5 张
- 只能扣**手牌**：粮不能再扣成粮，返回「只能把手牌扣为粮」
- 收件人必须：存活、不是自己、宝物栏为空且没有残留粮牌；转移后原玩家失去【木牛流马】和全部粮
- 粮**不计入手牌数**，不参与弃牌阶段，也不会被【过河拆桥】/【顺手牵羊】选中；但可以像手牌一样使用或打出（出杀 / 闪 / 桃 / 酒 / 锦囊 / 无懈 / 濒死求桃 / 青龙偃月刀追加）
- 木牛流马被替换、被拆、被顺、主人阵亡或退出时，其下的粮全部进入弃牌堆

返回最新的 `GameStateVO`（同 §5）。

---

## 9.2.1 开局换牌

```
POST /api/game/rooms/{roomId}/mulligan
```

```json
{ "playerId": "p_abc123", "active": false }
```

仅当 `pending.type=MULLIGAN` 时调用：

- `active=false`：保留全部初始手牌
- `active=true`：先从牌堆重新随机摸回等量手牌，再把换下的旧牌**随机插回牌堆**（不进弃牌堆，之后仍可能被人摸到）
- 全员依次答完后才处理霜笳、七星等初始手牌技能并进入首个回合
- 换牌不会改变身份、体力、座位和手牌数量；换下的牌不进入弃牌堆，弃牌堆数量不因换牌而变化

返回最新的 `GameStateVO`（同 §5）。

---

## 9.2.2 夏侯渊【神速】

```
POST /api/game/rooms/{roomId}/shensu
```

```json
{ "playerId": "p_abc123", "choices": [1, 3], "equipCardId": null }
```

仅当 `pending.type=SHENSU` 且 `pending.yours=true` 时调用：

- `choices` 是 `1`、`2`、`3` 的子集，传 `[]` 表示不发动
- 选 `1`：跳过判定阶段和摸牌阶段
- 选 `2`：跳过出牌阶段并弃置一张装备牌，此时必须传 `equipCardId`（手牌或装备区里的装备牌 id）
- 选 `3`：跳过弃牌阶段并翻面
- 每选一项，依次进入 `pending.type=SHENSU_TARGET`，为该虚拟【杀】选择目标：

```
POST /api/game/rooms/{roomId}/shensu-target
```

```json
{ "playerId": "p_abc123", "targetSeat": 2 }
```

虚拟【杀】无距离限制、不消耗手牌；全部结算完后才进入准备阶段。

---

## 9.2.3 曹仁【据守】

```
POST /api/game/rooms/{roomId}/jushou
```

```json
{ "playerId": "p_abc123", "active": true }
```

仅当 `pending.type=JUSHOU` 时调用。`active=true` 翻面并摸四张，随后返回 `pending.type=JUSHOU_CHOICE`：

```
POST /api/game/rooms/{roomId}/jushou-choice
```

```json
{ "playerId": "p_abc123", "option": 1, "cardId": 26 }
```

- `option=1`：弃置 `cardId` 指定的一张非装备手牌
- `option=2`：使用 `cardId` 指定的一张装备手牌
- `pending.options` 只包含当前可用的选项；没有对应手牌时该选项不可选

---

## 9.2.4 曹仁【解围】

```
POST /api/game/rooms/{roomId}/jiewei
```

```json
{ "playerId": "p_abc123", "cardId": 26, "moveCardId": 88, "targetSeat": 2 }
```

仅当 `pending.type=JIEWEI` 时调用：

- `cardId`：自己手牌 / 装备区里要弃置的牌 id；传 `null` 表示放弃整个解围
- `moveCardId`：场上任意角色装备区 / 判定区里要移动的牌 id
- `targetSeat`：移动到的目标座位（不能是原持有者；装备槽必须为空，判定区不能已有同名牌）
- 解围只能在曹仁从背面翻至正面时触发；结算完跳过本回合

---

## 9.2.5 界·徐盛【破军】

```
POST /api/game/rooms/{roomId}/pojun
```

```json
{ "playerId": "p_abc123", "cardIds": [26, 88] }
```

仅当 `pending.type=POJUN` 且 `pending.yours=true` 时调用：

- `cardIds`：从 `pending.options` 中选择要扣置的牌，最多 `pending.maxNeed` 张；传 `[]` 表示不发动
- 目标手牌在 `options` 中只暴露 id，前端以背面展示；装备区牌可按 id 对应到 `players[].equips`
- 扣置的牌在**当前回合结束后**自动回到目标手牌，期间不计入手牌上限，也不能被目标使用
- 选择完成后继续原【杀】的【闪】/ 防具结算；`cardIds=[]` 同样继续结算

---

## 9.2.6 妖·周泰【断脉】

```
POST /api/game/rooms/{roomId}/duanmai
```

```json
{ "playerId": "p_abc123", "targetSeat": 2 }
```

仅当 `pending.type=DUANMAI` 且 `pending.yours=true` 时调用：

- 触发时机：妖·周泰成为除【杀】以外的伤害牌（决斗 / 南蛮入侵 / 万箭齐发 / 火攻）的目标后，且本回合尚未发动
- `targetSeat`：从 `pending.seatOptions` 中选一名存活角色（含自己）；传 `null` 表示放弃发动
- 被指定者获得「断脉·待发」；到其**下一个回合开始时**自动转为「断脉·封桃」，该回合内不能成为【桃】或【桃园结义】的目标，濒死时也不能用【桃】自救（【酒】仍可用），回合结束自动清除
- 每回合限一次（以 `round * 100 + 当前行动座位` 为键），放弃后本回合不能再发动

---

## 9.2.7 典韦【强袭】

```
POST /api/game/rooms/{roomId}/skill
```

```json
{ "playerId": "p_abc123", "skill": "QIANGXI", "cardIds": [], "targets": [2] }
```

出牌阶段限一次：

- `cardIds=[]`：失去 1 点体力作为代价；也可传 1 张武器牌（手牌或装备区的牌 id）弃置作为代价
- `targets`：恰好 1 名其他存活角色，且必须在自己攻击范围内；不满足返回对应错误
- 代价结算后对目标造成 1 点伤害（来源为典韦）；若失去体力导致自己进入濒死，先完成求桃，救回后再结算伤害
- 重复调用返回「本回合已发动过【强袭】」

---

## 9.2.8 张绣【从谏】

```
POST /api/game/rooms/{roomId}/congjian
```

```json
{ "playerId": "p_abc123", "cardId": 31, "targetSeat": 2 }
```

仅当 `pending.type=CONGJIAN` 且 `pending.yours=true` 时调用：

- 触发时机：张绣成为目标数大于 1 的锦囊牌目标，且还有其他目标
- `cardId`：从 `pending.options` 中选择一张手牌或装备牌；`targetSeat`：从 `pending.seatOptions` 选择一名其他目标角色
- 交出后摸 1 张；若交出的是装备牌，改为摸 2 张；交出装备会正常触发失去装备效果（如白银狮子回血）
- `cardId` 与 `targetSeat` 都传 `null` 表示不发动；全部从谏询问完成后才继续无懈 / 牌效果结算

---

## 9.2.9 界·魏延【狂骨】

```
POST /api/game/rooms/{roomId}/kuanggu
```

```json
{ "playerId": "p_abc123", "option": 1 }
```

仅当 `pending.type=KUANGGU` 且 `pending.yours=true` 时调用：

- 触发时机：界·魏延对距离 1 以内的角色造成 1 点伤害后；一次 2 点伤害会连续询问两次
- `option=1`：回复 1 点体力（满血时不在 `pending.options` 中）；`option=2`：摸 1 张牌
- 普通魏延仍为自动回复 1 点体力，不产生此询问

---

## 10. 发动武将技能

```
POST /api/game/rooms/{roomId}/skill
```

```json
{
  "playerId": "p_abc123",
  "skill": "RENDE",
  "cardIds": [3, 8],
  "targets": [1]
}
```

孙尚香发动【结姻】：

```json
{
  "playerId": "p_abc123",
  "skill": "JIEYIN",
  "cardIds": [21, 47],
  "targets": [1]
}
```

- `skill`：技能枚举名，目前可主动发动的有 `RENDE`（仁德）、`ZHIENG`（制衡）、`LIJIAN`（离间）、`JIEYIN`（结姻）、`WUSHENG`（武圣）、`GUOSE`（国色）、`LONGDAN`（龙胆）、`KUROU`（苦肉）、`QIXI`（奇袭）、`WUSHEN`（武神）、`KUANGFENG`（狂风）、`DAWU`（大雾）、`GONGXIN`（攻心）、`QINGNANG`（青囊）、`LVXIN`（滤心，见 10.2.21）、`LIMU`（立牧，见 10.2.25）、`LIANHUAN`（连环，见 10.2.29）、`PINGXIANG`（平襄）、`RUXIAN`（儒贤）、`HUOJI`（火计）、`QIANGXI`（强袭，见 9.2.7）、`XIONGLUAN`（雄乱）、`QIMOU`（奇谋，需额外传 `amount` 作为 X）、`JIUCHI`（酒池，见 10.2.32）、`SHUANGXIONG`（双雄转化，见 10.2.32）、`DIMENG`（缔盟，2 个其他目标，见 10.2.43）、`TIAOXIN`（挑衅，1 个目标，见 10.2.44）
- `KUROU` 不需要选牌和选目标，`cardIds` / `targets` 传空数组；`QIXI` 需 1 张黑色手牌 + 1 个目标
- `QINGGUO`（倾国）是纯响应技能，不需要主动发动：甄姬手牌里的黑牌会自动进入「需要出【闪】」的 `pending.options`，调本接口会返回提示
- `BIYUE`（闭月）、`JIANXIONG`（奸雄）、`FANKUI`（反馈）、`HONGYAN`（红颜）、`QICAI`（奇才）、`GUICAI`（鬼才）是自动触发 / 锁定技能，不需要也不允许调用本接口；`GANGLIE`（刚烈）改用 `/ganglie` 与 `/ganglie-choice` 两个接口（见 10.2.10）；`LIANYING`（连营）改用 `/lianying`（见 10.2.11）；`GUANXING`（观星）改用 `/guanxing`（见 10.2.17）；`LIULI`（流离）改用 `/liuli`（见 10.2.18）；`LUOSHEN`（洛神）由后端自动结算，不产生询问；`TIANXIANG`（天香）改用 `/tianxiang` 与 `/tianxiang-choice` 两个接口（见 10.2.19 / 10.2.20）
- `cardIds`：参与技能的手牌；`RENDE` / `ZHIENG` 可传多张，`JIEYIN` 固定传 2 张，其余通常只能 1 张；`XIONGLUAN` / `QIMOU` 传空数组
- `amount`：【奇谋】专用，失去的体力 X（1 到当前体力）；其他技能可省略
- `targets`：`RENDE` 1 人、`DIMENG` 2 名其他角色、`LIJIAN` 2 人（必须都是男性）、`JIEYIN` 1 人（必须已受伤的男性）、`QINGNANG` 1 人（必须已受伤，**可以选自己**，座位号传自己的座位即可）、`LVXIN` 1 人（必须是其他角色）、`LIMU` 不传（只能对自己使用，见 10.2.25）、`LIANHUAN` 0-2 人（空数组为重铸）、`PINGXIANG` 1 名其他角色、`RUXIAN` 不传、`HUOJI` 1 名有手牌的其他角色、`WUSHENG` / `GUOSE` / `LONGDAN` / `GONGXIN` / `QIANGXI` 1 人、`ZHIENG` 不传
- `ZHIENG`（制衡）把**全部手牌**都弃置时，摸牌数为弃置张数 + 1，日志会注明额外摸的那 1 张
- 只有轮到自己、处于出牌阶段、没有待响应时才能调用
- `RENDE` / `ZHIENG` / `LIJIAN` / `JIEYIN` / `GONGXIN` / `QINGNANG` / `LVXIN` 每回合只能发动一次（`LIMU` 不限次数，但判定区已有【乐不思蜀】时不能再次发动），重复调用返回「本回合已发动过」
- 发动后返回最新的完整状态，用法与 `/play` 一致

`LONGDAN`（龙胆）只能传 1 张 **【闪】**，把它当【杀】打出（照样受每回合 1 张杀的限制、走「问闪」流程）；传出非【闪】返回「【龙胆】只能将【闪】当【杀】使用」。

`WUSHEN`（武神）传 1 张红桃手牌和 1 个目标，将其当无距离限制的【杀】使用；红桃【杀】走普通 `/play`，同样享受武神无距离限制。`WUHUN`（武魂）是锁定技，不需要主动调用。

`KUANGFENG`（狂风）和 `DAWU`（大雾）属于结束阶段技能：`cardIds` 传要弃置的【星】，`targets` 传等量角色；也可不调用而在 `/end-phase` 中确认跳过。

`WUSHENG` / `GUOSE` / `LONGDAN` 会把牌当【杀】/【乐不思蜀】/【杀】打出，因此同样会经过「问闪」「无懈可击询问」等流程，前端按 `pending` 继续响应即可。

---

## 10.1 神·诸葛亮：七星与结束阶段

### 起始选七星

```
POST /api/game/rooms/{roomId}/qixing/init
```

```json
{
  "playerId": "p_abc123",
  "cardIds": [12, 25, 38, 40]
}
```

- 仅在 `pending.type=QIXING_INIT` 时调用；`cardIds` 是从 11 张初始牌中选作手牌的 4 张
- 未选中的牌按原顺序成为武将牌旁的【星】

### 摸牌阶段结束替换

```
POST /api/game/rooms/{roomId}/qixing/replace
```

```json
{
  "playerId": "p_abc123",
  "cardIds": [51, 52],
  "starIds": [61, 62]
}
```

- 仅在 `pending.type=QIXING_REPLACE` 时调用；两组数量必须相等且至少 1 张
- 不想替换时调用 `/respond`，请求体只传 `playerId`（或 `skip=true`）

### 结束阶段主动技

```
POST /api/game/rooms/{roomId}/end-phase
```

```json
{ "playerId": "p_abc123" }
```

- 神·诸葛亮的回合进入结束阶段后 `endPhaseWaiting=true`
- 每次调用确认一个结束阶段技能；可先调用 `/skill` 发动 `KUANGFENG` / `DAWU`，再调用本接口确认是否结束阶段
- 无结束阶段技能时调用本接口直接推进到弃牌阶段

---

## 10.2 神·吕蒙：涉猎与攻心

### 涉猎选牌

神·吕蒙的摸牌阶段会返回：

```json
{
  "type": "SHELIE",
  "seat": 0,
  "maxNeed": 4,
  "options": [12, 15, 19, 24, 31],
  "revealedCards": [
    { "id": 12, "suit": "♠", "point": 7, "name": "杀" }
  ],
  "yours": true
}
```

```
POST /api/game/rooms/{roomId}/shelie
```

```json
{ "playerId": "p_abc123", "cardIds": [12, 15] }
```

- 每种花色最多选择 1 张；重复花色返回「每种花色最多选择 1 张」
- 选中的牌从牌堆顶进入手牌，未选中的已亮牌进入弃牌堆
- `cardIds: []` 表示放弃发动，改为正常摸 2 张
- `revealedCards` 只下发给本次询问的响应者

### 攻心处置

先调用技能接口，只选择 1 名其他角色，不需要传手牌：

```
POST /api/game/rooms/{roomId}/skill
```

```json
{ "playerId": "p_abc123", "skill": "GONGXIN", "cardIds": [], "targets": [1] }
```

返回 `pending.type=GONGXIN`：

- `targetSeat`：被观看手牌的角色
- `revealedCards`：目标当前全部手牌，仅攻心者可见
- `options`：其中可处置的红桃牌 id；没有其他角色或没有红桃时可为空

```
POST /api/game/rooms/{roomId}/gongxin
```

弃置：

```json
{ "playerId": "p_abc123", "cardId": 21, "choice": "DISCARD" }
```

置于牌堆顶：

```json
{ "playerId": "p_abc123", "cardId": 21, "choice": "TOP" }
```

放弃处置：

```json
{ "playerId": "p_abc123", "cardId": null, "choice": "GIVE_UP" }
```

- 出牌阶段限一次；再次调用 `/skill` 返回「本回合已发动过」
- 只能处置 `options` 中的红桃牌
- `TOP` 会把该牌放到 `deck[0]`

### 10.2.5 华佗【青囊】

出牌阶段限一次，弃 1 张手牌让一名**已受伤**角色（可以是自己）回复 1 点体力：

```
POST /api/game/rooms/{roomId}/skill
```

```json
{ "playerId": "p_abc123", "skill": "QINGNANG", "cardIds": [21], "targets": [0] }
```

- `cardIds` 必须恰好 1 张手牌，`targets` 必须恰好 1 名角色且 `hp < maxHp`
- 目标座位可以是自己的座位（`targets` 里不排除自己）
- 目标满血、手牌为空或本回合已发动过都会返回错误提示
- 华佗的【急救】是响应型转化技，不出现在 `/skill` 里：濒死求桃时 `pending.type=TAO` 的 `options` 会包含自己手里的红色牌（自己濒死时同样可用）

### 10.2.6 郭嘉【遗计】

郭嘉每受到 1 点伤害就排队 1 次结算，全部伤害 / 濒死 / 判定连锁结束后返回：

```json
"pending": {
  "type": "YIJI",
  "seat": 2,
  "yours": true,
  "revealedCards": [
    { "id": 31, "suit": "♠", "point": "7", "typeCn": "杀", "red": false },
    { "id": 32, "suit": "♥", "point": "9", "typeCn": "闪", "red": true }
  ]
}
```

- `revealedCards`：牌堆顶 2 张，**只有郭嘉本人可见**；面板打开时这 2 张已从牌堆移出
- 逐张交付，每次从剩余亮牌里选 1 张 + 1 名角色（可以是自己）：

```
POST /api/game/rooms/{roomId}/yiji
```

```json
{ "playerId": "p_abc123", "cardId": 31, "targetSeat": 0 }
```

- 交互完 1 张后：还有剩余亮牌则重新返回 `pending.type=YIJI`，否则 pending 清空
- 放弃剩余亮牌（进入弃牌堆）：

```json
{ "playerId": "p_abc123", "cardId": null, "targetSeat": null }
```

- 受到 2 点伤害会排 2 次，依次弹面板；伤害结算过程中不会打断濒死求桃与其他 pendings
- 郭嘉本人被【闪电】等判定牌命中时，【天妒】先把判定牌收入手牌再继续结算，无需接口调用

---

### 10.2.7 许褚【裸衣】

许褚进入摸牌阶段时（未被【兵粮寸断】跳过摸牌），先返回一次询问，此时还没有摸牌：

```json
"pending": {
  "type": "LUOYI",
  "seat": 2,
  "yours": true,
  "prompt": "【裸衣】：是否少摸一张牌？若发动，本回合你使用【杀】或【决斗】造成的伤害 +1"
}
```

```
POST /api/game/rooms/{roomId}/luoyi
```

```json
{ "playerId": "p_abc123", "active": true }
```

- `active=true`：本回合 `luoyiActive=true`，只摸 1 张牌；本回合内自己使用【杀】或【决斗】对目标造成伤害时，该次伤害 +1（与【酒】、火【杀】、【藤甲】等加成叠加）
- `active=false`：正常摸 2 张，不获得加成
- 加成只在许褚自己的回合内有效：交出回合（`nextTurn`）即清空，回合外的【决斗】造成的伤害不再 +1
- 无论是否发动，接口调用后都继续走摸牌阶段收尾（七星等）并进入出牌阶段

### 10.2.8 祝融【巨象】【烈刃】

**巨象**是锁定技，不需要调用接口：

- 其他角色使用【南蛮入侵】时，排队询问到祝融直接跳过（不询问【杀】、不受伤），日志输出「【巨象】X 不受【南蛮入侵】影响」
- 这张南蛮结算完毕（所有目标响应完，或被【无懈可击】抵消）时，祝融把它从弃牌堆取回手牌；自己使用的南蛮不会被自己收走，若弃牌堆里这张牌已被别人技能拿走则不再获得
- 反制方式：对祝融使用【南蛮入侵】不产生收益，但也不亏牌（南蛮最终会进祝融手里）

**烈刃**在祝融用【杀】对目标角色造成伤害后触发，先返回一次询问：

```json
"pending": {
  "type": "LIEREN",
  "seat": 2,
  "yours": true,
  "targetSeat": 4,
  "options": [1024, 1027],
  "prompt": "【烈刃】：是否与【P5】拼点？选一张手牌拼点，赢了获得其一张牌；也可以放弃"
}
```

```
POST /api/game/rooms/{roomId}/lieren
```

```json
{ "playerId": "p_abc123", "cardId": 1024 }
```

- `cardId=null`：放弃拼点，直接结束本次询问
- `cardId` 必须是祝融手牌中的一张：牌从手牌移出，随后目标收到第二次询问

```json
"pending": {
  "type": "LIEREN_RESP",
  "seat": 4,
  "yours": false,
  "sourceSeat": 2,
  "targetSeat": 2,
  "revealedCards": [ { "id": 1024, "suit": "红桃", "point": "K", "typeCn": "杀" } ],
  "options": [2001, 2003],
  "prompt": "【烈刃】P3 亮出【♥K】杀（13 点），请选一张手牌拼点"
}
```

- 被拼点方必须从手牌选一张（`cardId` 必填），两张拼点牌随即进入弃牌堆
- 点数按 A=1 … K=13 比较：祝融点数大则随机获得目标一张牌（优先手牌，没有手牌则拿装备区，日志输出获得的牌名与花色点数），否则不获得牌，平局双方都不获得
- 触发条件限定「祝融本人使用【杀】对**其他角色**造成伤害」：【决斗】【南蛮入侵】【万箭齐发】等伤害不触发；询问会排在濒死、判定、无懈等结算之后，目标阵亡或任一方无手牌时直接跳过

### 10.2.9 张辽【突袭】

张辽进入摸牌阶段（未被兵粮寸断跳过）时，还没摸牌就先返回一次询问：

```json
"pending": {
  "type": "TUXI",
  "seat": 1,
  "yours": true,
  "options": [0, 2],
  "minNeed": 1,
  "maxNeed": 2,
  "prompt": "【突袭】：是否放弃摸牌，改为选择一至两名角色各获得其一张手牌？可选 2 名角色"
}
```

```
POST /api/game/rooms/{roomId}/tuxi
```

```json
{ "playerId": "p_abc123", "targetSeats": [0, 2] }
```

- `targetSeats` 为空数组：放弃突袭，正常摸 2 张
- 1-2 个座位，必须是 `options` 里的角色（其他存活且有手牌的角色），重复座位自动去重；超过 2 个返回「【突袭】最多选择两名角色」
- 选好后从每个目标**随机获得一张手牌**（不碰装备区），张辽本回合**不摸牌**，直接进入出牌阶段；日志只记录「获得【A、B】各一张手牌」，不公开牌面
- 其他角色都没有手牌时不会弹询问，自动正常摸牌

### 10.2.10 夏侯惇【刚烈】

夏侯惇每受到一次伤害（不论点数）都会先弹一次询问：

```json
"pending": {
  "type": "GANGLIE",
  "seat": 3,
  "yours": true,
  "sourceSeat": 1,
  "prompt": "【刚烈】：是否进行判定？判定结果不为红桃时，【P2】须选择弃置两张手牌或受到你造成的 1 点伤害"
}
```

```
POST /api/game/rooms/{roomId}/ganglie
```

```json
{ "playerId": "p_abc123", "active": true }
```

- `active=false`：放弃判定，不消耗牌堆，也不产生后续询问
- `active=true`：立即判定（判定牌展示后按天妒 / 弃牌堆规则处理）。判定为**红桃**则刚烈不生效，日志输出「判定为红桃，刚烈不生效」；判定为其他花色（含方块）则继续询问伤害来源：

```json
"pending": {
  "type": "GANGLIE_CHOICE",
  "seat": 1,
  "yours": false,
  "sourceSeat": 3,
  "targetSeat": 3,
  "options": [1, 2],
  "prompt": "【刚烈】判定为方块9，请选择：1. 弃置两张手牌；2. 受到【P3】造成的 1 点伤害"
}
```

```
POST /api/game/rooms/{roomId}/ganglie-choice
```

```json
{ "playerId": "p_def456", "choice": 1 }
```

- `choice=1`：随机弃置两张手牌（`options` 不含 1 时调用会报「手牌不足两张，无法弃置两张手牌」）
- `choice=2`：受到夏侯惇造成的 1 点伤害，这次伤害的来源是夏侯惇，可正常触发狂骨、奸雄等受伤 / 造成伤害技能
- 询问排在濒死、判定、无懈等结算之后；夏侯惇若在这次伤害中阵亡则不再询问

### 10.2.11 陆逊【谦逊】/【连营】

【谦逊】是锁定技，不做询问，直接在目标校验里生效：

```
POST /api/game/rooms/{roomId}/play
```

```json
{ "playerId": "p_abc123", "cardId": 41, "targets": [2] }
```

- 目标里有陆逊且这张牌是【顺手牵羊】或【乐不思蜀】（含大乔【国色】把方块牌当【乐不思蜀】）时返回错误：`【谦逊】P3 不能成为【顺手牵羊】的目标`，牌不会被打出
- 兵粮寸断、过河拆桥、决斗、火攻等其余指向性锦囊不受影响

【连营】在陆逊失去最后一张手牌后弹一次询问（出牌、响应、被拆、弃牌阶段丢光都算）：

```json
"pending": {
  "type": "LIANYING",
  "seat": 1,
  "yours": true,
  "prompt": "【连营】：你失去了最后的手牌，是否摸一张牌？"
}
```

```
POST /api/game/rooms/{roomId}/lianying
```

```json
{ "playerId": "p_abc123", "active": true }
```

- `active=true`：摸一张牌；`active=false`：放弃摸牌
- 询问排在濒死、判定、无懈等结算之后；同一操作里丢光手牌只问一次，本来就没手牌不会触发
- 最后一张是【无中生有】时同样会问：牌离手即触发，之后摸到的两张不影响这条询问

### 10.2.12 自由模式

房主切换「自由模式」（仅 `WAITING` / `CHOOSING` 阶段，`CHOOSING` 阶段切换会重新分配身份与候选）：

```
POST /api/game/rooms/{roomId}/free-mode
```

```json
{ "playerId": "p_abc123", "freeMode": true }
```

- 只有房主可以切换，其他玩家返回「只有房主可以切换自由模式」
- 对局开始后（`PLAYING` / `FINISHED`）返回「游戏已经开始，无法切换自由模式」
- 建房时也可以直接开启：`POST /rooms` 的 body 增加 `"freeMode": true`（可与 `robots` 同时使用，例如 `{"playerId":"p1","nickname":"测试员","robots":4,"freeMode":true}`）
- 房间列表 `GET /rooms` 每行多一个 `freeMode` 布尔字段，前端据此显示「自由」标签
- 自由模式只影响「候选武将 / 可选范围」，其余出牌、判定、体力、身份规则一致

---

### 10.2.13 周瑜【反间】：目标选择花色

```
POST /api/game/rooms/{roomId}/fanjian-suit
```

```json
{ "playerId": "p_abc123", "suit": "HEART" }
```

- 只由 `pending.type=FANJIAN_SUIT` 的 `seat`（被反间的目标）调用，其他人返回「当前不是【反间】的花色选择询问」
- `suit` 取值 `SPADE` / `HEART` / `CLUB` / `DIAMOND`，其他值报「请选择一种花色」
- 结算顺序：这张手牌先从周瑜手里移到目标手里 → 公开展示 → 花色与所选不同则周瑜对目标造成 1 点伤害（来源算周瑜，可触发刚烈、遗计、天香等）；花色相同只是不造成伤害，牌仍归目标
- 发起方的调用仍走 `/skill`（`skill=FANJIAN`，`cardIds` 传 1 张手牌，`targets` 传 1 个座位）；发动时标记周瑜本回合已用

### 10.2.14 张角【鬼道】/ 司马懿【鬼才】：替换判定牌

```
POST /api/game/rooms/{roomId}/guidao
```

```json
{ "playerId": "p_abc123", "cardId": 77 }
```

- 只由 `pending.type=GUIDAO` 的 `seat`（张角 / 司马懿）调用；`cardId` 传 `null` 表示不替换，原判定牌照常生效
- `cardId` 必须是 `pending.options` 里的手牌：张角【鬼道】只接受黑色牌，否则报「【鬼道】只能打出黑色牌」；司马懿【鬼才】任意手牌都可以。报错文案会随技能名变化
- 替换后：原判定牌进弃牌堆，打出的黑色牌作为最终判定结果继续**原来的结算**（延时锦囊判定、铁骑、八卦阵、刚烈、雷击都能接着跑），判定牌最终按常规进弃牌堆（郭嘉【天妒】则收进手里）
- 一场里同时有张角和司马懿时，按**当前回合角色**起的座位顺序轮流询问，两人各问一次；先接受的人替换后重新从头询问，全部放弃才让判定牌生效
- 张角手里没有黑色牌时不会给张角弹这条询问（司马懿有手牌就一定会问）；神·关羽【武魂】的死亡判定刻意不接鬼道 / 鬼才

### 10.2.15 张角【雷击】：选择判定目标

```
POST /api/game/rooms/{roomId}/leiji
```

```json
{ "playerId": "p_abc123", "targetSeat": 2 }
```

- 只由 `pending.type=LEIJI` 的 `seat`（张角）调用；`targetSeat` 传 `null` 表示放弃发动
- 目标必须是**其他存活角色**，否则报「请选择一名其他存活角色」
- 判定结果：黑桃 → 对目标造成 **2 点雷电伤害**；梅花 → 张角回复 1 点体力，然后对目标造成 **1 点雷电伤害**；其余花色不生效
- 雷击结算完会回到原来的流程：普通【杀】的闪避、万箭齐发的下一个人、八卦阵判红后的继续结算；雷击伤害把目标打进濒死时，等求桃结束再续跑

### 10.2.16 张角【黄天】：群势力角色交牌

```
POST /api/game/rooms/{roomId}/huangtian
```

```json
{ "playerId": "p_abc123", "cardId": 96 }
```

- 自己的出牌阶段调用；`canHuangtian=true` 时才合法，否则报「【黄天】只能在你的出牌阶段发动」等具体原因
- `cardId` 必须是手里的【闪】或【闪电】，其他牌报「【黄天】只能交出【闪】或【闪电】」
- 交出的牌直接进当主公的张角手里；每名群势力角色各自每回合限一次（`players[].huangtianUsed` 与出牌阶段主动技的 `skillUsed` 分开计数）

### 10.2.17 诸葛亮【观星】：调整牌堆顶顺序

```
POST /api/game/rooms/{roomId}/guanxing
```

```json
{ "playerId": "p_abc123", "topOrder": [402, 401], "bottomOrder": [400] }
```

- 只由 `pending.type=GUANXING` 的 `seat`（诸葛亮）调用
- `topOrder` + `bottomOrder` 必须是 `pending.revealedCards` 的**完整排列**（不重不漏），否则报「【观星】提交的牌不完整」
- `topOrder` 从前往后 = 牌堆顶从上到下；`bottomOrder` 从前往后 = 放到牌堆最下面时的相对顺序（第一张在其余置底牌之上）
- 结算完直接进入判定阶段（判定区的乐不思蜀 / 兵粮寸断 / 闪电），再进入摸牌阶段；亮牌只有观星者能看到

### 10.2.18 大乔【流离】：弃牌转移【杀】

```
POST /api/game/rooms/{roomId}/liuli
```

```json
{ "playerId": "p_abc123", "cardId": 77, "targetSeat": 2 }
```

- 只由 `pending.type=LIULI` 的 `seat`（大乔）调用；`cardId` 传 `null` 表示不发动，正常出【闪】或受伤
- `cardId` 必须是 `pending.options` 里的手牌或装备；`targetSeat` 必须是 `pending.seatOptions` 里的座位（存活、不是自己、不是此【杀】的使用者、在自己攻击范围内）
- 转移后：弃置的牌进弃牌堆（装备被弃置会触发枭姬、白银狮子等），这张【杀】改由新目标响应，伤害来源仍是原使用者；新目标进入濒死同样先求桃再续跑

### 10.2.19 小乔【天香】第一步：弃红桃并选转移目标

```
POST /api/game/rooms/{roomId}/tianxiang
```

```json
{ "playerId": "p_abc123", "cardId": 88, "targetSeat": 0 }
```

- 只由 `pending.type=TIANXIANG` 的 `seat`（小乔）调用；`cardId` 传 `null` 表示放弃【天香】，寄存的那次伤害照常结算（小乔正常掉血）
- `cardId` 必须在 `pending.options` 里（红桃手牌，红颜会把黑桃手牌算作红桃）；`targetSeat` 必须在 `pending.seatOptions` 里（存活、不是小乔自己）
- 小乔受到伤害时引擎先把这次伤害**寄存**（`Game.tianxiangQueue`）并挂起结算，所以询问出现期间小乔的体力不会变化；没有红桃手牌 / 没有可转移目标 / 伤害没有来源（闪电这类）时不会弹询问，伤害直接结算
- 提交合法后立刻转成 `TIANXIANG_CHOICE` 二选一询问

### 10.2.20 小乔【天香】第二步：二选一

```
POST /api/game/rooms/{roomId}/tianxiang-choice
```

```json
{ "playerId": "p_abc123", "option": 1 }
```

- `option=1`：目标受到 1 点伤害（归属仍是原伤害来源，可被【反馈】【悲愤】等受伤后效果认领），然后摸 X 张牌，X = 其已损失体力值且至多为 5；弃置的红桃牌进弃牌堆
- `option=2`：目标失去 1 点体力（不算伤害，不触发受伤后效果），然后其获得小乔弃置的那张牌
- 两种走法都可能把目标打进濒死，先走求桃；结算完引擎继续恢复被打断的流程（多目标【杀】链、范围锦囊队列、下一次天香询问）

### 10.2.21 神·华佗【滤心】第二步：摸牌 / 随机弃牌

```
POST /api/game/rooms/{roomId}/lvxin-choice
```

```json
{ "playerId": "p_abc123", "option": 1 }
```

- 第一步用通用技能接口 `POST /api/game/rooms/{roomId}/skill`：`{"playerId":"p_abc123","skill":"LVXIN","cardIds":[手牌 id],"targets":[目标座位]}`，牌会立即进入目标手牌，并返回 `LVXIN_CHOICE` 询问
- `option=1`：目标摸 X 张牌（X = `pending.need`，即当前轮数且最多 5）；`option=2`：目标随机弃置 X 张手牌（不足则全弃）
- 结算时逐张比对牌名：摸到 / 弃置了与华佗交出的牌同名的牌，则给目标挂上「下次发动技能时回复 1 点 / 失去 1 点体力」，在目标下一次发动技能时结算（技能本身先结算完，再回血 / 掉血；掉到 0 及以下进入濒死）
- 滤心本回合只能发动一次（`skillUsed`），本轮再次尝试会返回 400

### 10.2.22 华雄【耀武】：伤害来源二选一

```
POST /api/game/rooms/{roomId}/yaowu
```

```json
{ "playerId": "p_abc123", "option": 1 }
```

- 触发条件：有角色使用**红色**【杀】对华雄造成伤害（伤害实际扣血后才触发，被【大雾】等防止的伤害不触发）
- 询问对象是**伤害来源**：`option=1` 回复 1 点体力（已满血时该选项不出现，`options` 只有 `[2]`）；`option=2` 摸 1 张牌
- 伤害来源是机器人时，机器人受伤就选回血、满血选摸牌

### 10.2.23 武·陆逊【雄幕】：轮开始摸牌 + 8 点牌交换

```
POST /api/game/rooms/{roomId}/xiongm-start
POST /api/game/rooms/{roomId}/xiongm-put
```

```json
{ "playerId": "p_abc123", "active": true }
{ "playerId": "p_abc123", "cardIds": [手牌 id] }
```

- 每轮开始时先于任何角色的准备阶段询问；`active=true` 先将手牌摸至体力上限，再返回 `XIONGMU_PUT`
- `xiongm-put` 的 `cardIds` 可以为空（跳过交换）；选中的牌会从手牌移除并**随机插入牌堆**，然后从弃牌堆、牌堆中依次找等量点数为 8 的牌加入手牌，并标记为不计入手牌上限。状态里的 `tianrenMarks` / `jiufaCount` / `jiufaPending` / `handLimitByMaxHp` / `ruxianActive` 分别是天任标记数、九伐已累计牌名数、九伐是否待询问、手牌上限是否改为体力上限、儒贤是否生效；`jiufaNames`（自己的牌名明细）只在本人视角返回
- 每回合第一次受到伤害时，若手牌数 ≤ 体力值，该伤害 -1，无需接口调用

### 10.2.24 神·姜维【九伐】：亮九张选重复点数牌

```
POST /api/game/rooms/{roomId}/jiufa-start
POST /api/game/rooms/{roomId}/jiufa-pick
```

```json
{ "playerId": "p_abc123", "active": true }
{ "playerId": "p_abc123", "cardId": 123 }
```

- 使用 / 打出 9 个不同牌名后进入 `JIUFA_START`；`active=true` 亮出牌堆顶 9 张并返回 `JIUFA_PICK`
- `options` 只包含点数重复的牌；每选 1 张，获得该牌、同点数其余牌置入弃牌堆，若还有其他重复点数会继续询问；`cardId=null` 放弃剩余选牌并将其余亮牌置入弃牌堆
- 放弃发动时牌名计数清零，重新开始累计

### 10.2.25 刘焉【立牧】：把方块当【乐不思蜀】贴自己

```
POST /api/game/rooms/{roomId}/skill
```

```json
{ "playerId": "p_abc123", "skill": "LIMU", "cardIds": [手牌 id], "targets": [] }
```

- `cardIds` 必须是 **1 张方块手牌**，`targets` 留空：这张牌会当【乐不思蜀】贴到**自己**的判定区（使用时不问无懈，进入判定阶段生效前才询问；被无懈抵消则不进行判定、直接进弃牌堆，也不回血）
- 结算成功后回复 1 点体力（满血即不回复，不会超上限）
- 判定区已经有【乐不思蜀】时不能再发动（返回 400）；【立牧】不占 `skillUsed`，本回合发动过一次、判定区的【乐不思蜀】被拆掉后仍可再次发动
- 【图射】是锁定技：使用非装备牌指定目标后，若手里没有基本牌，自动摸 X 张（X = 此牌目标数），无需接口调用
- 【立牧】的第二个效果同样自动生效：判定区有牌时出【杀】不受次数限制，对**攻击范围内**的其他角色用牌不受距离限制（例如攻击范围 2 的武器可以顺手牵羊距离 2 的目标）

### 10.2.26 于吉【蛊惑】：扣置手牌并声明牌名

```
POST /api/game/rooms/{roomId}/guhuo
```

```json
{ "playerId": "p_abc123", "cardId": 85, "declaredType": "WUZHONG",
  "questionSeat": 1, "targets": [] }
```

仅当轮到于吉出牌阶段、`guhuoUsed=false` 时调用：

- `cardId`：一张手牌；`declaredType` 为 `CardType` 枚举名（如 `SHA` / `HUOSHA` / `TAO` / `WUZHONG`）
- 不能声明【闪】【酒】、延时锦囊或【无懈可击】
- `targets` 按声明牌的正常目标规则校验：杀/桃/决斗/过河/顺手/借刀/火攻/铁索等；无需目标的锦囊传 `[]`
- `questionSeat`：一名其他存活角色，且没有「缠怨」标记
- 扣置的牌仍留在于吉手里，但不可被响应；质疑者由 `/guhuo-ask` 决定：

```
POST /api/game/rooms/{roomId}/guhuo-ask
```

```json
{ "playerId": "p_abc123", "doubt": true }
```

- 无人质疑：按声明牌正常结算
- 质疑且声明为真：质疑者获得「缠怨」（不能质疑蛊惑；体力为 1 时其其他技能无效），此牌继续结算
- 质疑且声明为假：此牌作废
- 蛊惑牌结算时沿用正常牌的响应链（【杀】可被【闪】响应、锦囊可被【无懈】响应）

### 10.2.27 荀彧【驱虎】：拼点并转移伤害

```
POST /api/game/rooms/{roomId}/quhu
```

```json
{ "playerId": "p_abc123", "cardId": 37, "targetSeat": 2 }
```

- 目标必须是体力值严格大于荀彧的其他存活角色，且手里有牌
- `cardId` 为荀彧的拼点手牌；目标在 `pending.type=QUHU_RESP` 时通过 `/quhu-resp` 选牌：

```
POST /api/game/rooms/{roomId}/quhu-resp
```

```json
{ "playerId": "p_target", "cardId": 51 }
```

- 双方拼点牌进入弃牌堆；荀彧赢时进入 `pending.type=QUHU_DAMAGE`，选择一个目标攻击范围内的角色（可以是荀彧或目标自己）：

```
POST /api/game/rooms/{roomId}/quhu-damage
```

```json
{ "playerId": "p_abc123", "targetSeat": 3 }
```

- 由被拼点角色对该目标造成 1 点伤害；荀彧没赢（含平局）则由被拼点角色对荀彧造成 1 点伤害
- 伤害结算后会继续处理【节命】等伤害后技能

### 10.2.28 荀彧【节命】：摸至体力上限

```
POST /api/game/rooms/{roomId}/jieming
```

```json
{ "playerId": "p_abc123", "targetSeat": 0 }
```

- 仅当 `pending.type=JIEMING` 时调用；`seatOptions` 为所有手牌数小于 `min(5, 体力上限)` 的存活角色（含荀彧）
- 目标摸牌至 `min(5, maxHp)`；`targetSeat=null` 表示放弃
- 每受到 1 点伤害排一次队，一次伤害结算完成后依次询问；没有合法目标时不弹窗

### 10.2.29 庞统【连环】：梅花当铁索 / 重铸

```
POST /api/game/rooms/{roomId}/skill
```

```json
{ "playerId": "p_abc123", "skill": "LIANHUAN", "cardIds": [132], "targets": [0, 1] }
```

- `cardIds` 必须是 1 张梅花手牌
- `targets` 为 1-2 名角色：当作【铁索连环】使用，横置或重置目标
- `targets=[]`：重铸，弃置此牌并摸 1 张
- 与普通【铁索连环】共用无懈、传导和重铸逻辑

### 10.2.30 庞统【涅槃】：濒死限定技

```
POST /api/game/rooms/{roomId}/nieyu
```

```json
{ "playerId": "p_abc123", "use": true }
```

- 仅当 `pending.type=NIEYU` 时调用；庞统每次濒死都会先于求桃询问
- `use=true`：弃置手牌、装备区、判定区和粮，复原武将牌（翻回正面并重置横置），摸 3 张，体力回复至 3（不超过上限）；本局不能再发动
- `use=false`：进入正常求桃；若放弃后阵亡，本局也不能再发动
- 涅槃回复后不会再次询问求桃

### 10.2.31 太史慈【天义】：拼点强化杀

```
POST /api/game/rooms/{roomId}/tianyi
```

```json
{ "playerId": "p_abc123", "cardId": 37, "targetSeat": 2 }
```

- 目标为另一名有手牌的存活角色；目标通过 `/tianyi-resp` 选拼点牌：

```
POST /api/game/rooms/{roomId}/tianyi-resp
```

```json
{ "playerId": "p_target", "cardId": 51 }
```

- 太史慈赢：本回合使用【杀】无距离限制，且【杀】使用次数上限 +1（可与【酒】、方天画戟叠加）
- 没赢（含平局）：本回合不能再使用【杀】
- 双方拼点牌进入弃牌堆；`tianyiUsed` 每出牌阶段限一次

### 10.2.32 颜良文丑【双雄】/ 董卓【酒池】

摸牌阶段开始时，服务器下发 `Pending.Type.SHUANGXIONG`：

```
POST /api/game/rooms/{roomId}/shuangxiong
```

```json
{ "playerId": "p_abc123", "active": true }
```

- `active=true`：放弃摸牌并进行判定；判定牌生效后加入手牌（不进入弃牌堆），记录判定牌颜色，本回合可将颜色不同的手牌当【决斗】。
- `active=false`：正常摸 2 张牌。
- 判定阶段仍可被【鬼道】/【鬼才】改判；改判后的牌才是最终颜色来源。
- 出牌阶段把颜色不同的手牌当【决斗】：

```
POST /api/game/rooms/{roomId}/skill
{ "playerId": "p_abc123", "skill": "SHUANGXIONG", "cardIds": [手牌id], "targets": [目标座位] }
```

- 只能在本回合已经发动过双雄、且目标合法时使用；牌的颜色必须与判定牌不同，转换后按【决斗】结算。
- 【酒池】同样走 `/skill`：`skill=JIUCHI`，`cardIds` 必须是 1 张黑桃手牌，`targets` 为空；按【酒】结算。

### 10.2.33 董卓【崩坏】

结束阶段若有体力值严格小于董卓的存活角色，服务器下发 `Pending.Type.BENGKUI`，`options=[1,2]`：

```
POST /api/game/rooms/{roomId}/bengkui
```

```json
{ "playerId": "p_abc123", "option": 2 }
```

- `option=1`：失去 1 点体力；可进入濒死，救回后继续结束阶段，未救回则死亡并结束其回合。
- `option=2`：减 1 点体力上限（最低 1），当前体力若超过新上限则压低到新上限。
- 每回合只询问一次；没有更小体力角色时不产生该 `Pending`。

### 10.2.34 董卓【暴虐】（主公技）

其他群势力角色造成伤害后，若董卓是主公且存活，服务器下发 `Pending.Type.BAONUE`：

```
POST /api/game/rooms/{roomId}/baonue
```

```json
{ "playerId": "p_source", "active": true }
```

- `active=true`：伤害来源进行判定；黑桃则董卓回复 1 点体力（已满血不回复），可被鬼道/鬼才改判。
- `active=false`：不判定，直接继续后续结算。
- 只有伤害来源能回应；同一伤害只入队一次，多个暴虐场景按队列依次结算。

### 10.2.35 袁绍【乱击】 / 徐晃【断粮】

两个转化技都走 `/skill`（出牌阶段）：

```
POST /api/game/rooms/{roomId}/skill
{ "playerId": "p_abc123", "skill": "LUANJI", "cardIds": [手牌id1, 手牌id2], "targets": [] }
```

- 【乱击】：`cardIds` 必须是 2 张花色相同的手牌（不能是同一张），副牌先进入弃牌堆，主牌按【万箭齐发】打向所有其他角色，逐个询问【无懈可击】与【闪】。

```
{ "playerId": "p_abc123", "skill": "DUANLIANG", "cardIds": [手牌id], "targets": [目标座位] }
```

- 【断粮】：`cardIds` 必须是 1 张黑色基本牌或装备牌，按【兵粮寸断】结算；目标判定区已有【兵粮寸断】、目标判定区已废除（【雄乱】）都会被拒绝。
- 距离规则：默认仍是距离 1 以内；当目标手牌数 ≥ 徐晃手牌数时不受距离限制（与【奇才】【立牧】的无距离限制叠加）。

### 10.2.36 曹丕【行殇】

其他角色阵亡时，服务器先把其手牌 / 装备区 / 判定区 / 木牛流马的粮收进队列（这些牌不会先被弃置），等这次死亡结算结束（濒死、武魂、奖惩、胜负判定都处理完）再向曹丕下发 `Pending.Type.XINGSHANG`，`need` 为牌数：

```
POST /api/game/rooms/{roomId}/xingshang
```

```json
{ "playerId": "p_caopi", "active": true }
```

- `active=true`：获得全部牌（进入手牌）；`active=false`：全部进入弃牌堆。
- 场上没有存活的曹丕时不会询问，直接按原流程弃置。

### 10.2.37 曹丕【放逐】

曹丕每次受到伤害后（按伤害事件，2 点伤害也只问一次），服务器下发 `Pending.Type.FANGZHU`，`seatOptions` 为除曹丕外的存活角色，`need` 为已损失的体力值：

```
POST /api/game/rooms/{roomId}/fangzhu
```

```json
{ "playerId": "p_caopi", "targetSeat": 3 }
```

- `targetSeat` 必须是 `seatOptions` 之一：目标摸 `need` 张牌，然后翻面（背面朝上，将跳过下一个回合）。
- `targetSeat` 传 `null` 表示不发动。
- 已损失体力为 0（满血）或没有其他角色时不询问。

### 10.2.38 曹丕【颂威】（主公技）

其他魏势力角色的黑色判定牌生效后（判定牌已确定为黑桃或梅花，含被【鬼道】/【鬼才】改判后的结果），服务器向该判定者下发 `Pending.Type.SONGWEI`，`targetSeat` 为主公曹丕的座位：

```
POST /api/game/rooms/{roomId}/songwei
```

```json
{ "playerId": "p_weijudge", "active": true }
```

- `active=true`：主公曹丕摸 1 张牌；`active=false`：不发动。
- 曹丕自己判定、判定牌为红色、判定者不是魏势力时都不询问。

### 10.2.39 孙坚【英魂】

准备阶段开始时，若孙坚已受伤，服务器下发 `Pending.Type.YINGHUN`（`need` = X = 已损失体力值，`seatOptions` = 其他存活角色）：

```
POST /api/game/rooms/{roomId}/yinghun
```

```json
{ "playerId": "p_sunjian", "active": true, "mode": 1, "targetSeat": 2 }
```

- `mode=1`：目标摸 X 张牌，然后弃置 1 张牌；`mode=2`：目标摸 1 张牌，然后弃置 X 张牌。
- `active=false` 表示不发动，继续准备阶段。
- 目标弃牌由服务器在该角色区域内随机挑选（优先手牌，手牌不足时弃装备），前端只收到「弃置了 X 张牌」的日志，不展示牌面；因此这条路径不会下发二次询问。
- 未受伤、没有其他存活角色时不询问。

### 10.2.40 孟获【再起】

摸牌阶段开始时，若孟获已受伤，服务器下发 `Pending.Type.ZAIQI`（`need` = 已损失体力值）：

```
POST /api/game/rooms/{roomId}/zaiqi
```

```json
{ "playerId": "p_menghuo", "active": true }
```

- `active=true`：放弃本回合的正常摸牌，亮出牌堆顶 X 张牌（随状态里的 `revealedCards` 返回），回复等同于其中红桃牌数量的体力（不超过上限），红桃牌进弃牌堆，其余牌进手牌。
- `active=false`：照常摸 2 张牌。
- 未受伤时不询问（直接正常摸牌）。

### 10.2.41 庞德【鞬出】

庞德使用【杀】指定目标后，若目标区域内有牌，服务器下发 `Pending.Type.JIANDU`：

```
POST /api/game/rooms/{roomId}/jiandu
```

```json
{ "playerId": "p_pangde", "cardId": 1402 }
```

- `options` 只列出目标**装备区**的牌（手牌不公开，也不能被指定），`need` 为目标手牌数，表示「也可以盲弃 1 张手牌」。
- `cardId` 传装备牌 id：弃置该装备，此【杀】不可被【闪】响应（直接结算伤害，不问【闪】）。
- `cardId=-1`：从目标手牌里随机弃 1 张，此【杀】不因鞬出获得「不可闪」效果，且**该角色获得此【杀】**（【杀】进目标手牌，仍会正常询问【闪】）。
- `cardId=null`：不发动，正常询问【闪】。
- 目标没有牌（手牌 0、装备区空）时不询问。

### 10.2.42 贾诩【乱武】（限定技）

出牌阶段发动，每个其他存活角色依次收到 `Pending.Type.LUANWU`（`options` = 其手中可用的【杀】）：

```
POST /api/game/rooms/{roomId}/luanwu
```

```json
{ "playerId": "p_jiaxu", "cardId": 2401, "targetSeat": 2 }
```

- 该接口同时承担**贾诩发动限定技**与**被点名的角色应答**两种语义：`playerId` 是当前被询问的座位，`cardId`/`targetSeat` 为空表示「不出【杀】」（失去 1 点体力）。
- 出【杀】时目标必须在**其攻击范围内**、且不是【不屈】/【空城】等不能被指定为【杀】目标的角色；以此法使用的【杀】**不占用**该角色本回合的出【杀】次数，也不需要该角色处于自己的回合。
- 没有可用【杀】、或攻击范围内没有任何其他角色时，服务器直接结算「失去 1 点体力」并推进队列，不会卡住。
- 一局只能发动一次，重复发动返回 `【乱武】本局已发动过`；限定状态见 `PlayerVO.luanwuUsed`。

### 10.2.43 鲁肃【好施】/【缔盟】、张郃【巧变】、邓艾【屯田】/【凿险】/【急袭】

**好施**（摸牌阶段）

```
POST /api/game/rooms/{roomId}/haoshi
{ "playerId": "p_lusu", "active": true }
```

- `active=true`：本摸牌阶段共摸 4 张；摸完后若手牌 >5，返回 `Pending.Type.HAOSHI_GIVE`（`need` = 手牌数 / 2 向下取整，`seatOptions` = 手牌最少的其他角色）。
- `active=false`：正常摸 2 张。

```
POST /api/game/rooms/{roomId}/haoshi-give
{ "playerId": "p_lusu", "cardIds": [12, 34, 56, 78], "targetSeat": 2 }
```

- `cardIds` 必须正好 `need` 张且都在自己手里；`targetSeat` 必须是 `seatOptions` 之一。

**缔盟**（出牌阶段限一次，走 `/skill`）

```
POST /api/game/rooms/{roomId}/skill
{ "playerId": "p_lusu", "skill": "DIMENG", "cardIds": [], "targets": [1, 2] }
```

- `targets` 必须是两名其他存活角色；X = 两人手牌数之差，自己手牌不足 X 时直接报错。
- X=0 时立即交换、无待响应；X>0 时返回 `Pending.Type.DIMENG`（`need`=X，`options`=两人座位）：

```
POST /api/game/rooms/{roomId}/dimeng
{ "playerId": "p_lusu", "cardIds": [12, 34] }
```

- 弃完 X 张后两人交换全部手牌；`PlayerVO.dimengUsed=true` 表示本出牌阶段已发动。

**巧变**（判定 / 摸牌 / 出牌 / 弃牌阶段开始时各一次）

```
POST /api/game/rooms/{roomId}/qiaobian
{ "playerId": "p_zhanghe", "cardIds": [12] }
```

- 弃 1 张手牌跳过当前阶段；`cardIds=[]` 表示放弃。每个「回合 + 阶段」只询问一次。
- 跳过摸牌后若场上有有手牌的其他角色，返回 `QIAOBIAN_TAKE`（`options`=座位，`minNeed=1`、`maxNeed=2`）：

```
POST /api/game/rooms/{roomId}/qiaobian-take
{ "playerId": "p_zhanghe", "targetSeats": [1, 3] }
```

- 跳过出牌后若场上有可移动的判定 / 装备牌，返回 `QIAOBIAN_MOVE`：

```
POST /api/game/rooms/{roomId}/qiaobian-move
{ "playerId": "p_zhanghe", "moveCardId": 88, "targetSeat": 2 }
```

- `moveCardId` + `targetSeat` 都传 `null` 表示放弃移牌；目标区域必须为空且未废除。

**屯田**（回合外失去牌）

```
POST /api/game/rooms/{roomId}/tuntian
{ "playerId": "p_dengai", "active": true }
```

- `active=true` 进行判定：红桃 → 判定牌进弃牌堆；非红桃 → 置于武将牌上成为【田】。
- 一次失去多张牌会排队多次询问；判定可被【鬼道】/【鬼才】改判。
- `PlayerVO.tianCount` / `tian` 是【田】的数量与牌面；锁定距离 -X 已计入 `distance`。

**凿险**（觉醒技，自动）

准备阶段开始时【田】≥3 自动结算：减 1 点体力上限、获得【急袭】，`PlayerVO.skills` 与 `skill` 切换为 `JIXI`。

**急袭**（出牌阶段）

```
POST /api/game/rooms/{roomId}/jixi
{ "playerId": "p_dengai", "tianCardId": 501, "targetSeat": 2 }
```

- `tianCardId` 必须是自己的【田】；把该牌当【顺手牵羊】使用（距离 1 以内），之后照常进入无懈 / 选牌流程。

### 10.2.44 姜维【挑衅】/【志继】

**挑衅**（出牌阶段限一次，走 `/skill`）

```
POST /api/game/rooms/{roomId}/skill
{ "playerId": "p_jiangwei", "skill": "TIAOXIN", "cardIds": [], "targets": [2] }
```

- `targets` 只能选一名**攻击范围内包含姜维**的其他角色（`PlayerVO.tiaoxinInRange=true`）；没有合法目标时前端置灰。
- 目标收到 `Pending.Type.TIAOXIN`，`options` 是其可使用 / 打出的【杀】；目标用 `/respond` 传 `cardId` 出杀，或传空放弃。
- 出【杀】：走正常【杀】结算，姜维需出【闪】，否则受到 1 点伤害；该【杀】不占用目标本回合的出【杀】次数。
- 放弃：姜维弃置目标一张牌；目标有装备 / 判定牌时返回 `PICK_CARD` 由姜维选，只有手牌时随机弃置一张。
- 发动后 `PlayerVO.tiaoxinUsed=true`，本出牌阶段不能再次发动。

**志继**（觉醒技，一局一次）

准备阶段开始时若姜维没有手牌，服务器自动下发 `Pending.Type.ZHIJI`：

```
POST /api/game/rooms/{roomId}/zhiji
{ "playerId": "p_jiangwei", "option": 1 }
```

- `option=1`：回复 1 点体力；`option=2`：摸两张牌。
- 结算后减 1 点体力上限（最低 1，当前体力超过新上限会压低），获得【观星】并立即进入【观星】准备阶段流程。
- `PlayerVO.skills` 会增加 `GUANXING`；`zhijiUsed` 为本局是否已觉醒。

### 10.2.45 刘禅【享乐】/【放权】/【若愚】、孙策【激昂】/【魂姿】/【制霸】

**享乐**（锁定技）

其他角色使用【杀】指定刘禅后，若其手牌有基本牌，返回 `Pending.Type.XIANGLE`（`options` 为基本牌）：

```
POST /api/game/rooms/{roomId}/xiangle
{ "playerId": "p_source", "cardId": 123 }
```

- `cardId` 为空表示不弃基本牌，此【杀】对刘禅无效；弃置后继续正常【闪】/伤害流程。
- 手牌没有基本牌时服务器直接判定此【杀】无效，不产生 pending。

**放权**

出牌阶段开始时返回 `Pending.Type.FANGQUAN`：

```
POST /api/game/rooms/{roomId}/fangquan
{ "playerId": "p_liushan", "skip": true }
```

- `skip=true` 跳过出牌阶段，直接进入弃牌 / 结束阶段；`false` 正常出牌。
- 跳过出牌阶段后，结束阶段若手里有手牌，返回 `FANGQUAN_END`（`options`=手牌，`seatOptions`=其他存活角色）：

```
POST /api/game/rooms/{roomId}/fangquan-end
{ "playerId": "p_liushan", "cardId": 123, "targetSeat": 2 }
```

- 弃置一张手牌后目标获得额外回合；`cardId`/`targetSeat` 为空表示放弃。额外回合结束从刘禅的下家继续，不推进轮次。

**若愚**（主公技·觉醒技，自动）

准备阶段开始时若刘禅是存活角色中体力值最低者（或之一）：体力上限 +1、回复 1 点体力、获得 `JIJIANG`，`PlayerVO.ruoyuUsed=true`。非主公不触发。

**激将**（主公技）

- 响应【杀】（`SHA_RESP` / `JUEDOU` / `JIEDA`）时调用 `/jijiang`（只传 `playerId`）向其他蜀势力角色求助；有角色打出【杀】则视为刘禅打出，继续原响应。
- 出牌阶段调用 `/jijiang` 并传 `targets`，令蜀势力角色打出的【杀】视为刘禅使用：

```
POST /api/game/rooms/{roomId}/jijiang
{ "playerId": "p_liushan", "targets": [2] }
```

- 蜀势力角色收到 `Pending.Type.JIJIANG`，用同一接口传 `cardId` 打出【杀】，或传空拒绝。

**激昂**（自动）

孙策使用【决斗】/红色【杀】指定目标后，或成为【决斗】/红色【杀】目标后，自动摸 1 张牌并写日志；同一张多目标【杀】按成为目标的次数分别触发。

**魂姿**（觉醒技，自动）

准备阶段开始时若孙策体力值为 1：体力上限 -1，获得 `YINGZI` 和 `YINGHUN`，`PlayerVO.hunziUsed=true`；英姿同时把手牌上限改为体力上限，英魂按原孙坚【英魂】流程在同一准备阶段询问。

**制霸**（主公技）

其他吴势力角色的出牌阶段限一次，可向主公孙策发起拼点：

```
POST /api/game/rooms/{roomId}/zhibaa
{ "playerId": "p_wu", "cardId": 123 }
```

- 孙策未发动【魂姿】：直接返回 `ZHIBAA_RESP`（`options`=孙策手牌）。
- 孙策已发动【魂姿】：先返回 `ZHIBAA_ACCEPT`，孙策可拒绝：

```
POST /api/game/rooms/{roomId}/zhibaa-accept
{ "playerId": "p_sunce", "accept": false }
```

- 接受后选拼点牌：

```
POST /api/game/rooms/{roomId}/zhibaa-resp
{ "playerId": "p_sunce", "cardId": 456 }
```

- 吴势力角色点数不大于孙策（没赢）时，孙策获得两张拼点牌；赢了则两张牌进弃牌堆。`PlayerVO.zhibaaUsed` 标记该吴角色本阶段是否已发动。

### 10.2.46 势邓艾【屯田】/【凿险】/【急袭】、张昭张纮【直谏】/【固政】

**屯田（消耗蓄力）**

出牌阶段限一次，消耗任意点蓄力，令至多等量名角色各获得一张红桃牌：

```
POST /api/game/rooms/{roomId}/shi-tuntian
{ "playerId": "p_dengai", "consumed": 3, "targets": [1, 2] }
```

- `consumed` 必须为 1..当前蓄力点；`targets` 可空（只触发凿险），长度不得超过 `consumed`；
- 目标可以是自己；红桃牌优先从弃牌堆取，弃牌堆没有再从牌堆取；
- 一次性消耗 ≥3 / ≥5 / ≥7 时，锁定技【凿险】依次从弃牌堆获得【无中生有】/【无懈可击】/【五谷丰登】；
- 任意角色回合开始时，若 `shiCharge == shiChargeMax`，自动摸 1 张并令 `shiChargeMax + 1`（初始 0/0 也会触发）。

**急袭**

`Pending.Type.SHI_JIXI` 的 `options` / `revealedCards` 是当前回合角色的明牌（装备 / 判定），`seatOptions` 是本回合势邓艾使用过牌指定过的其他角色：

```
POST /api/game/rooms/{roomId}/shi-jixi
{ "playerId": "p_dengai", "costCardId": 123, "targets": [1, 2] }
```

- `costCardId=-1`：随机弃置当前回合角色一张手牌；`null` + 空 `targets`：放弃发动；
- `targets` 必须来自 `seatOptions`，可多选；
- 服务器使用一张虚拟【顺手牵羊】，无视距离，逐个目标结算；目标只有手牌时随机拿一张。

**直谏**

```
POST /api/game/rooms/{roomId}/zhijian
{ "playerId": "p_zhangzhao", "cardId": 123, "targetSeat": 2 }
```

- `cardId` 必须是手牌中的装备牌；目标必须为其他存活角色；
- 目标同栏原有装备进入弃牌堆并触发失去装备效果，然后张昭张纮摸 1 张；
- 出牌阶段可反复发动。

**固政**

其他角色的弃牌阶段结束时，若有本阶段弃置的手牌，返回 `Pending.Type.GUZHENG`（`options` / `revealedCards` 为本阶段弃置的手牌，`sourceSeat` 为弃牌角色）：

```
POST /api/game/rooms/{roomId}/guzheng
{ "playerId": "p_zhangzhao", "cardId": 123 }
```

- 选中的牌由当前回合角色收回；其余本阶段弃置的牌由张昭张纮获得；
- `cardId=null` 表示放弃，所有牌留在弃牌堆。

### 10.2.47 左慈【化身】/【新生】、严颜【拒战】

**化身**

开局自动从游戏外武将牌随机获得 2 张化身牌并亮出其中一张，开局技能随机；之后更换化身牌时由玩家自主选择该武将的一个技能。同时把左慈的性别、势力改为与该化身牌相同。每名角色回合开始时 / 结束后，若左慈手中有至少 2 张化身牌，返回 `Pending.Type.HUASHEN`：

```json
{
  "type": "HUASHEN",
  "seat": 0,
  "generalOptions": ["关羽", "张飞"],
  "generalSkillOptions": {
    "关羽": ["武圣"],
    "张飞": ["咆哮"]
  },
  "currentGeneral": "关羽",
  "prompt": "【化身】回合开始：你可以更改亮出的化身牌（当前：关羽）"
}
```

```
POST /api/game/rooms/{roomId}/huashen
{ "playerId": "p_zuoci", "general": "张飞", "skill": "咆哮" }
```

- `general` 必须是 `generalOptions` 中的一张；传 `null` 表示保持当前化身牌；
- `skill` 从该武将的 `generalSkillOptions[general]` 中选择，玩家自主决定获得哪个技能；不传时保留旧版随机行为（兼容旧客户端）；
- 更换后，旧化身技能从 `players[].skills` 移除，选择的新技能加入；若新技能是主动 / 转化技，会更新 `players[].skill` / `skillCn`；
- 性别、势力同步变化，`players[].gender` / `kingdom` 按新化身牌返回。

**新生**

左慈每受到 1 点伤害后，在安全结算点返回 `Pending.Type.XINSHENG`：

```
POST /api/game/rooms/{roomId}/xinsheng
{ "playerId": "p_zuoci", "active": true }
```

- `active=true`：从游戏外武将牌随机取 1 张加入 `players[].huashenCards`；不会立即亮出，之后回合开始 / 结束更换化身时可选；
- `active=false`：放弃；
- 没有可用游戏外武将牌时只写日志，不弹询问。

**拒战（严颜，转换技）**

- 阳面：严颜成为其他角色使用【杀】的目标后，返回 `Pending.Type.JUZHAN_YANG`；发动则双方各摸 1 张，并在当前回合记录「来源不能使用牌指定严颜」，然后转为阴面；
- 阴面：严颜使用【杀】指定一名角色为目标后，返回 `Pending.Type.JUZHAN_YIN`；发动则先转为阳面并记录「严颜本回合不能使用牌指定该目标」，然后返回 `PICK_CARD` 选牌（`options` 为装备 / 判定明牌，`-1` 为随机手牌），获得该牌后继续原来的【杀】结算；
- 放弃询问不转换面；
- 两个方向都通过 `POST /api/game/rooms/{roomId}/juzhan` 回答：

```json
{ "playerId": "p_yanyan", "active": true }
```

- 锁定限制对【杀】、单体锦囊、群体锦囊及【桃园结义】/【五谷丰登】等目标检查；被封锁目标不会出现在可指定的目标列表中，强行传入返回「【拒战】你本回合不能再对…使用牌」。

### 10.2.48 神·张角【异兆】/【三首】/【肆军】/【天劫】、族荀采【烈誓】/【点盏】/【还阴】/【蹈节】

**异兆**（锁定技，不弹询问）

- 神·张角使用 / 打出一张牌时，按牌面点数增加 `players[].huangMarks`；自己的手牌、装备区、判定区里的牌因弃置进入弃牌堆时，也按点数增加；
- 每次「黄」的十位数（点数 / 10 取整）变化时，从牌堆随机获得一张点数等于新十位数的牌（例如 9 → 10 时获得 1 点牌，19 → 20 时获得 2 点牌）；
- 使用后进入弃牌堆的同一张牌不会重复计数；`huangMarks` 对所有人可见。

**三首**

受到伤害时，在伤害实际结算前返回 `Pending.Type.SANSHAO`。`revealedCards` 是牌堆顶三张牌，`damageAmount` / `damageElement` 是本次伤害信息。发动后若三张牌中有本回合尚未被使用过的牌类型（基本牌 / 锦囊牌 / 装备牌），则防止此次伤害，否则照常结算；亮出的牌不离开牌堆。

```
POST /api/game/rooms/{roomId}/sanshao
{ "playerId": "p_zhangjiao", "active": true }
```

**肆军**

准备阶段若 `huangMarks > 牌堆牌数`，返回 `Pending.Type.SIJUN`。发动后移去所有「黄」，从牌堆随机取若干张点数之和为 36 的牌加入手牌，洗牌并标记本回合牌堆洗过牌；凑不出 36 时只移去「黄」并洗牌。

```
POST /api/game/rooms/{roomId}/sijun
{ "playerId": "p_zhangjiao", "active": true }
```

**天劫**

每名角色回合结束时，若本回合牌堆洗过牌，返回 `Pending.Type.TIANJIE`。`seatOptions` 为其他存活角色；选择至多 3 名，按顺序各造成 X 点雷电伤害，X 为目标手牌中【闪】的数量且至少为 1。空数组表示放弃。

```
POST /api/game/rooms/{roomId}/tianjie
{ "playerId": "p_zhangjiao", "targets": [1, 2] }
```

**烈誓**

出牌阶段限一次，主动选择一项并指定一名角色：

```
POST /api/game/rooms/{roomId}/lieshi
{ "playerId": "p_zuxuncai", "option": 2, "targetSeat": 1 }
```

- `option=1`：废除自己的判定区并受到 1 点火焰伤害；
- `option=2`：弃置所有【闪】；
- `option=3`：弃置所有【杀】；
- 结算后目标角色返回 `Pending.Type.LIESHI_OTHER`，`options` 为另外两项的编号，通过 `/lieshi-other` 回答：

```
POST /api/game/rooms/{roomId}/lieshi-other
{ "playerId": "p_target", "option": 3 }
```

**点盏**（锁定技，不弹询问）

每轮每种花色首次被族荀采使用后触发：若此牌只有一个目标，横置该目标；重铸（弃置并摸回）自己所有同花色手牌；横置或重铸完成任意一项即额外摸 1 张。触发状态记录在服务端，不单独返回 pending。

**还阴**（锁定技，不弹询问）

族荀采进入濒死状态时，先把 `players[].handCount` 摸至 4（不少于 4 则不摸），然后进入求桃流程。

**蹈节**

每回合首次使用非伤害类锦囊牌后返回 `Pending.Type.DAOJIE`。`skillOptions` 为族荀采当前可失去的锁定技名，`seatOptions` 为同族角色：

```
POST /api/game/rooms/{roomId}/daojie
{ "playerId": "p_zuxuncai", "loseSkill": null, "targetSeat": 1 }
```

- `loseSkill=null` 表示失去 1 点体力；传 `DIANZHAN` / `HUANYIN` / `DAOJIE` 等表示失去对应锁定技；
- 选择同族角色后，该角色获得此锦囊牌；没有同族角色或牌已不在弃牌堆时不触发。

---

### 10.2.49 族钟琰【观骨】/【啸咏】/【保族】、族荀淑【神君】/【八龙】/【蹈节】、族王淩【驳龙】/【中流】

**观骨**

出牌阶段限一次，主动选择阳 / 阴与观看张数（1~4）：

```
POST /api/game/rooms/{roomId}/guangu
{ "playerId": "p_zuzhongyan", "targetSeat": 1, "viewCount": 2 }
```

- `viewCount`：选择观看的张数（1~4，缺省 4）；越界返回错误「【观骨】观看张数须为 1~4 张」；
- 阳：`targetSeat` 可省略，服务端返回 `Pending.Type.GUANGU`，`revealedCards` 为牌堆顶 `viewCount` 张（牌堆不足时按实际数）；
- 阴：必须传 `targetSeat`（可为自己），`revealedCards` 为目标至多 `viewCount` 张手牌（按目标手牌数封顶）；
- 通过 `/guangu-choose` 选择一张，选中的牌进入族钟琰手牌（带观骨获得标记：打出【杀】无次数限制且不计入出杀次数，进入弃牌堆即清除），之后可按正常规则使用；`cardId=null` 表示放弃选择：

```
POST /api/game/rooms/{roomId}/guangu-choose
{ "playerId": "p_zuzhongyan", "cardId": 123 }
```

- 本次观看张数记录为 `guanguViewed`；发动后阴阳翻转；
- 【啸咏】在她本回合首次使用牌名字数等于 `guanguViewed` 的牌时把 `guanguUsed` 重置为 `false`，本回合只触发一次。

**保族**

同族角色进入濒死时返回 `Pending.Type.BAOZU`，`seat` 为族钟琰，`targetSeat` 为濒死角色：

```
POST /api/game/rooms/{roomId}/baozu
{ "playerId": "p_zuzhongyan", "active": true }
```

- 发动：濒死角色横置并回复 1 点体力，`baozuUsed=true`；回复后仍未脱离濒死则继续求桃；
- 放弃：`baozuUsed` 不变，继续普通求桃流程；
- 宗族：钟氏 / 荀氏 / 王氏（按「族」后第一个字判定）。

**神君**

当任意角色使用【杀】或普通锦囊牌时，族荀淑把所有同名手牌记为神君；当前出牌阶段结束时（即使族荀淑不是当前角色）返回 `Pending.Type.SHENJUN`，`skillOptions` 为已标记牌名，`revealedCards` 为神君牌：

```
POST /api/game/rooms/{roomId}/shenjun
{ "playerId": "p_zuxunshu", "name": "杀", "targetSeat": 1 }
```

- `name=null` 表示放弃；
- 发动时消耗所有神君牌，把它们当作 `name` 指定牌名使用；需要目标的牌型必须传 `targetSeat`；
- 若 `name` 是【杀】/【火杀】/【雷杀】，X 张神君牌会逐张当 X 张【杀】使用，**不计入本回合出杀次数**；每张仍正常询问目标【闪】并结算伤害；
- 本阶段未使用则阶段结束清空标记。

**八龙**（锁定技，不弹询问）

每回合体力值首次变化后，统计手牌中基本牌 / 锦囊牌 / 装备牌；若锦囊牌为唯一最多，展示手牌并摸至存活角色数。

**蹈节**

族荀淑与族荀采共用 `/daojie`：每回合首次使用非伤害锦囊后，选择失去 1 点体力 / 一个锁定技，令一名同族角色（荀氏）获得此牌。

**驳龙**

出牌阶段限一次：

```
POST /api/game/rooms/{roomId}/bolong
{ "playerId": "p_zuwangling", "targetSeat": 2 }
```

目标返回 `Pending.Type.BOLONG`，通过 `/bolong-choice` 选择：

```
POST /api/game/rooms/{roomId}/bolong-choice
{ "playerId": "p_target", "option": 1 }
```

- 选项 1：发动者通过 `Pending.Type.BOLONG_GIVE` 选择一张手牌交给目标（`/bolong-give`，`cardId`），随后视为发动者对其使用一张雷【杀】；
- 选项 2：目标通过 `Pending.Type.BOLONG_TAKE` 选择交给发动者的牌（`/bolong-take`，`cardIds`，至多发动者手牌数），随后发动者获得【酒】效果（下一张【杀】伤害 +1）。

**中流**（锁定技，不弹询问）

族王淩使用不是同族角色手牌的牌（例如技能虚拟牌）时，重置【驳龙】的已发动标记。

---

## 10.3 局内聊天

```
POST /api/game/rooms/{roomId}/chat
```

```json
{ "playerId": "p_abc123", "text": "大家好" }
```

观战者发言（playerId 传 null）：

```json
{ "playerId": null, "nickname": "观众", "text": "路过" }
```

- 玩家发言用座位昵称，观战者用 `nickname`（缺省为「观众」）
- 文本 1-50 字，超出截断；空消息报「消息不能为空」
- 消息写入 `state.chat`（最多保留最近 100 条），结构：`{ id, name, seat, kind, text, time }`
  - `seat`：发言者座位号，观战者为 -1
  - `kind`：`PLAYER` / `WATCHER`
- 玩家与观战者共用同一个聊天频道，消息随状态轮询下发
- 前端输入框上方内置 5 条快捷语：`快点儿吧，等到我花儿都谢了！`、`你这波操作，我看不懂但大受震撼`、`稳住，我们能赢！`、`牌不错，可惜马上就是我的了～`、`主公莫慌，我来护驾！`；点击后直接调用本接口发送，不需要手动输入；前端快捷语区域支持「收起 / 展开」，折叠状态保存在浏览器本地（`sgs-chat-presets-collapsed`）

---

## 10.4 互动道具（臭鸡蛋 / 番茄 / 送花）

```
POST /api/game/rooms/{roomId}/interact
```

```json
{ "playerId": "p_abc123", "targetSeat": 1, "item": "EGG" }
```

- `item`：`EGG`（臭鸡蛋）/ `TOMATO`（番茄）/ `FLOWER`（鲜花），其它值报「道具不存在」
- 只能对房间内的**其他**玩家使用：目标不存在 / 目标是自己 / 自己不在房间 / 已阵亡或已退出 都会被拒绝
- 同一 `playerId` 1 秒内只能扔一次，否则报「手速太快了，歇一下再扔」
- 记录写入 `state.interactions`（最多保留最近 60 条），结构：
  `{ id, fromSeat, fromName, toSeat, toName, item, itemCn, text, time }`
  - `id` 单调递增，前端按 `id` 增量播放抛掷动画，不会重复播放
  - `text` 为展示文案：臭鸡蛋 / 番茄是「甲 向 乙 扔了臭鸡蛋」，送花是「甲 向 乙 献上鲜花」
- 同时写入局内对话 `state.chat`：`kind = "SYSTEM"`、`seat = -1`、`text` 带道具图标（`🌹 甲 向 乙 献上鲜花` / `🥚 甲 向 丙 扔了臭鸡蛋` / `🍅 …`），与玩家发言共用 100 条上限
- 纯娱乐，不改手牌 / 体力 / 回合；观战者只读（可看到记录与动画，但不能扔）
- 仅在 `PLAYING` / `CHOOSING` 阶段可用，其余状态返回「对局还没开始或已结束，不能互动」
- 新开一局时清空

---

## 10.5 顺手牵羊 / 过河拆桥选牌

目标身上有明牌（装备区 / 判定区）时，锦囊结算前会先让**使用者**挑一张：

```
POST /api/game/rooms/{roomId}/pick-card
```

```json
{ "playerId": "p_abc123", "cardId": 57 }
```

- 触发条件：`state.pending.type === "PICK_CARD"`，此时 `pending` 字段为
  - `seat`：使用者座位（`yours` 表示该你选）
  - `sourceSeat`：目标座位
  - `options`：可选的**明牌** id 列表（装备区 + 判定区）
  - `prompt`：如「【顺手牵羊】请选择要获得【乙】的哪张牌」
  - `need`：`1` = 顺手牵羊（拿走），`0` = 过河拆桥（弃置）
- `cardId`：`-1` 表示从目标**手牌随机**抽一张（手牌不可见，这是唯一方式）；其它值必须是 `options` 里的 id，否则报「这张牌不在可选的范围内」
- 只有 `pending.seat` 本人能调用，否则报「还没轮到你选牌」
- 结算：顺手牵羊把牌放进使用者手牌；过河拆桥把牌丢进弃牌堆。拿走装备会清空对应装备槽并触发【枭姬】
- 判定区的延时锦囊多是「某牌当乐不思蜀 / 兵粮寸断」，被顺走或拆掉后一律还原成原牌（`asType` 清空），不会带着「当 XX 使用」的状态进手牌
- 目标身上**只有手牌**时不弹选牌，直接随机抽一张结算；目标完全没有牌时锦囊在打出阶段就被拒绝（「目标没有可拿的牌」）

---

## 11. 离开 / 解散

```
POST   /api/game/rooms/{roomId}/leave     { "playerId": "..." }
DELETE /api/game/rooms/{roomId}?playerId=...
```

- `leave`：等待开局时房主离开 = 解散房间、其他人离开 = 退出房间；**对局中（`CHOOSING` / `PLAYING`）退出视为阵亡**——弃置所有牌、`alive=false`、`quit=true`，本局继续，房主退出则房主转让给下一位存活玩家
- 选将阶段房主退出同样等于解散；`FINISHED` 状态调用不做处理（前端直接回大厅）
- `dissolve`：仅房主（`hostSeat`）可调用，游戏中也可强制解散

---

## 11.1 投降（阵营全票表决）

```
POST /api/game/rooms/{roomId}/surrender          { "playerId": "..." }
POST /api/game/rooms/{roomId}/surrender-vote     { "playerId": "...", "agree": true }
POST /api/game/rooms/{roomId}/surrender-withdraw  { "playerId": "..." }
```

三个接口都返回最新的完整状态（同 `/state`），前端直接覆盖本地状态即可。

**规则**

- 阵营：身份局【主公 + 忠臣】= `LOYAL_SIDE`（主忠方）、【反贼】= `REBEL`（反贼方）、【内奸】= `SPY`（内奸）；无主公的局忠臣为 `LOYAL`（忠臣方）；龙虎斗按 `DRAGON`（龙队）/ `TIGER`（虎队）
- 发起投降后发起人自动记为同意，其余**每名存活队友各有一票**；没有其余队友时发起即生效
- **全部同意才通过**：该阵营全员阵亡（不计击杀、不给摸牌 / 弃牌奖惩、不触发死亡技），**对局继续**并按原有胜负规则判定
- 任何一人反对即失败，该阵营冷却 **2 轮**（`surrenderCooldown` 为剩余轮数）才能再次发起，其它阵营不受影响
- 只有发起人可以 `surrender-withdraw` 撤回，撤回不进冷却
- 投票中队友阵亡 / 退出会自动退出表决，发起人阵亡 / 退出则本次投票作废
- 电脑队友一律投同意，电脑自己不会发起投降
- 阵亡在「安全点」执行：**只属于投降者自己的询问**（开局换牌、打出响应、弃牌、用药等）会被替他放弃并立刻阵亡；若同一次结算里还有**存活者**欠着行动（群体响应链、拼点、濒死求桃），则等该结算收尾，期间 `surrenderPending = true`
- 服务端每 0.65 秒（机器人节奏）会自动补一次投降结算，排队中的阵亡不会因无人操作而悬空

**`surrender` 字段（`SurrenderVO`）**

| 字段 | 说明 |
|---|---|
| `id` | 投票序号（递增），前端据此识别「新的一次投票」并提醒 |
| `faction` / `factionCn` | 阵营标识与中文名：`LOYAL_SIDE`/主忠方、`REBEL`/反贼方、`SPY`/内奸、`LOYAL`/忠臣方、`DRAGON`/龙队、`TIGER`/虎队、`SOLO`/本方 |
| `proposerSeat` / `proposerName` | 发起人座位与昵称 |
| `startRound` | 发起时所处轮数 |
| `agreeSeats` / `waitSeats` / `refuseSeats` | 已同意（发起人排第一）/ 待表决 / 已反对的座位数组 |
| `total` | 应到票数 = 三者之和 |
| `canVote` | 当前查询者是否还需要表决 |
| `voted` | 当前查询者是否已表态（含发起人自动同意） |
| `mine` | 当前查询者是否属于这次投票的阵营 |

```json
{
  "surrender": {
    "id": 2, "faction": "REBEL", "factionCn": "反贼方",
    "proposerSeat": 2, "proposerName": "曹操", "startRound": 3,
    "agreeSeats": [2], "waitSeats": [3], "refuseSeats": [],
    "total": 2, "canVote": true, "voted": false, "mine": true
  },
  "canSurrender": false, "surrenderCooldown": 0, "surrenderPending": false
}
```

**常见拒绝提示**：`对局进行中才能发起投降`、`你已经阵亡，不能发起投降`、`你已经退出对局，不能发起投降`、`已经有投降投票正在进行中`、`上次投降被否决，还需 N 轮才能再次发起投降`、`当前没有进行中的投降投票`、`你没有需要表决的投降投票`、`只有发起投降的人可以撤回`、`上一次投降正在结算，请稍候`

---

## 12. 斗地主：叫分抢地主

```
POST /api/game/rooms/{roomId}/bid
```

请求：

```json
{ "playerId": "p_abc123", "score": 3 }
```

| 字段 | 说明 |
|---|---|
| `score` | `0` = 不叫；`1` / `2` / `3` = 叫分，**必须高于当前最高分**，且必须出现在该次 `pending.options` 里；叫 `3` 分立即成为地主 |

叫分流程：3 名玩家从座位 0 起依次叫分（`pending.type = DIZHU_BID`，`options` 随当前最高分收窄，例如最高 1 分时只能叫 `[0,2,3]`）；叫到 3 分立即结束；三人都叫完则最高分者当地主；**三人都不叫**时随机指定地主、底分按 1 分算。

地主确定后引擎自动：`dizhuSeat` 置为该座位、`baseScore` = 最高叫分、**地主 `maxHp +1` 且回复等量体力、额外摸 1 张**，并获得地主专属技能：

- **【跋扈】**（锁定技，先结算）：判定阶段开始时先摸 1 张牌；出牌阶段使用【杀】的次数上限 +1。
- **【飞扬】**（后结算）：判定阶段开始时，若判定区有牌，可弃置两张手牌跳过其中**一种**判定（被跳过的牌置入弃牌堆），其余判定照常结算（`pending.type = FEIYANG`，`/feiyang`）。

然后由地主开始第一回合。

**【飞扬】接口**：

```
POST /api/game/rooms/{roomId}/feiyang
```

```json
{ "playerId": "p_abc123", "judgeCardId": 88, "cardIds": [12, 34] }
```

| 字段 | 说明 |
|---|---|
| `judgeCardId` | 要跳过的那张判定牌 id，必须在该次 `pending.options` / 自己判定区里 |
| `cardIds` | 要弃置的 **2 张手牌**；`judgeCardId=null` 且 `cardIds=[]` 表示放弃发动，按正常流程结算判定区的牌 |
| 返回 | 最新 `GameStateVO`；发动后该判定牌置入弃牌堆，其余判定继续结算，然后进入摸牌阶段 |

判定区已废除（张绣【雄乱】）的角色不会被【闪电】/【大闪电】传递选中，对应牌会直接置入弃牌堆；【解围】也不能把牌移入已废除的判定区 / 装备区。

**【农民阵亡奖励】**：

一名农民阵亡、且另一名农民仍存活时，存活农民返回 `Pending.Type.FARMER_REWARD`，可选择摸两张牌或回复 1 点体力：

```
POST /api/game/rooms/{roomId}/farmer-reward
{ "playerId": "p_farmer", "draw": true }
```

| 字段 | 说明 |
|---|---|
| `draw` | `true` = 摸两张牌；`false` = 回复 1 点体力（不超过体力上限） |

若阵亡的是当前回合角色，奖励结算后自动推进到下一位；地主阵亡或两名农民均已阵亡时游戏直接结束，不再询问。

状态里的斗地主字段：

| 字段 | 说明 |
|---|---|
| `douDizhu` | 是否斗地主模式 |
| `dizhuSeat` | 地主座位，叫分结束前为 -1 |
| `baseScore` | 底分 1~3（结算倍数） |
| `bids` | 叫分记录数组，按座位下标，未叫为 0 |

**常见拒绝提示**：`当前不是你的叫分回合`、`只能叫 [0, 2, 3] 分`、`游戏未在进行中`

---

## 13. 账号与欢乐豆

所有账号接口都在请求头携带令牌（注册 / 登录返回）：

```
X-Sgs-Token: 1.1797579304.xxxxx.yyyyy
```

| 接口 | 说明 |
|---|---|
| `POST /api/auth/register` | 请求 `{username, password, nickname?}`；用户名 3-20 位（中文 / 字母 / 数字 / 下划线），密码 6-64 位；成功返回 `{token, user}`，并赠送 10000 欢乐豆 |
| `POST /api/auth/login` | 请求 `{username, password}`；成功返回 `{token, user}` |
| `GET /api/auth/me` | 返回当前账号（含最新 `beans`，负数为欠豆） |
| `POST /api/user/relief` | 破产救济：`beans < 1000` 时每天可领 1000，返回最新账号 |
| `GET /api/user/records?limit=20` | 斗地主战绩：`room_id` / `role`（地主/农民）/ `result`（WIN/LOSE）/ `base_score` / `delta` / `created_at` |
| `GET /api/user/bean-logs?limit=30` | 欢乐豆流水：`delta` / `balance_after` / `reason` / `room_id` / `created_at` |

账号对象：

```json
{ "id": 1, "username": "smoke_u1", "nickname": "冒烟", "beans": 10000,
  "wins": 0, "losses": 0, "createdAt": "2026-12-11 15:39:25", "lastReliefDate": null }
```

**结算规则**（对局结束时由服务端自动执行，前端只展示）：

| 情形 | 地主 | 每名农民 |
|---|---|---|
| 地主胜（两名农民全部阵亡） | `+1000 × 底分` | `-1000 × 底分` |
| 农民胜（地主阵亡） | `-1000 × 底分` | `+1000 × 底分` |

地主一人进出两份，两名农民合计恰好抵消。**允许负豆**：余额不足时按实际差额记成负数（如 500 输 6000 → -5500），不再截断到 0；余额字段是 64 位整数（`long` / SQLite `INTEGER`），不存在 32 位溢出。电脑玩家不参与结算，只有带账号的真人玩家结算。

**常见拒绝提示**：`请先登录后再玩斗地主`、`登录已失效，请重新登录`、`用户名已被注册`、`用户名或密码错误`、`欢乐豆不足 1000（当前 -5500），无法进入斗地主（可领取破产救济）`、`欢乐豆足够一手底注，无需救济`、`今天已经领过救济了，明天再来`

---

## 14. 异常约定

| 场景 | code | message |
|---|---|---|
| 参数/规则校验失败 | 500 | 具体中文提示 |
| 房间不存在 | 500 | 房间不存在或已解散：xxxxxx |
| 你不在这个房间 | 500 | 你不在这个房间里 |
| 未捕获异常 | 500 | 服务器内部错误：xxx |