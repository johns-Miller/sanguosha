<template>
  <div class="lobby">
    <div class="backdrop"></div>

    <div class="content">
      <div class="brand">
        <p class="sub">身 份 局 · 同 桌 对 战</p>
        <p class="desc">2-5 人 · 主公 / 忠臣 / 反贼 / 内奸</p>
      </div>

      <div class="panel">
        <el-input
          v-model="nickname"
          placeholder="输入你的昵称"
          maxlength="12"
          size="large"
          class="input"
        />
        <div class="mode-row">
          <span class="mode-label">对局模式</span>
          <el-radio-group v-model="gameMode" size="small">
            <el-radio-button value="IDENTITY">身份局</el-radio-button>
            <el-radio-button value="DRAGON_TIGER">龙虎斗 2v2</el-radio-button>
          </el-radio-group>
        </div>
        <p v-if="gameMode === 'DRAGON_TIGER'" class="mode-tip">
          固定 4 人：1 号位与 4 号位为【龙】，2 号位与 3 号位为【虎】；队友分坐两端，一方两人全部阵亡即败
        </p>
        <div class="mode-row">
          <span class="mode-label">武将池</span>
          <el-radio-group v-model="generalPool" size="small">
            <el-radio-button value="CLASSIC">经典</el-radio-button>
            <el-radio-button value="STANDARD">标准</el-radio-button>
            <el-radio-button value="GODS">诸神之战</el-radio-button>
          </el-radio-group>
        </div>
        <p class="mode-tip">{{ poolTips[generalPool] }}</p>
        <el-button type="primary" size="large" class="block" :loading="busy" @click="doCreate">
          创建房间
        </el-button>

        <div class="bot-box">
          <div class="bot-head">
            <span class="bot-title">人机对战</span>
            <span class="bot-tip">电脑自动出牌，随时开局</span>
          </div>
          <div class="bot-row">
            <el-select v-model="botTotal" size="large" class="bot-select" :disabled="gameMode === 'DRAGON_TIGER'">
              <el-option
                v-if="gameMode === 'DRAGON_TIGER'"
                :value="4"
                label="4 人局 · 你 + 3 个电脑（龙虎斗）"
              />
              <el-option
                v-for="n in [2, 3, 4, 5]"
                v-else
                :key="n"
                :value="n"
                :label="`${n} 人局 · 你 + ${n - 1} 个电脑`"
              />
            </el-select>
            <el-button type="success" size="large" class="bot-btn" :loading="busy" @click="doRobot">
              开始
            </el-button>
          </div>
          <el-checkbox v-model="freeMode" class="bot-free">
            自由模式：全部武将任选（测试武将用）
          </el-checkbox>
        </div>

        <div class="divider"><span>或</span></div>

        <div class="join-row">
          <el-input
            v-model="joinId"
            placeholder="房间号"
            maxlength="6"
            size="large"
            @keyup.enter="doJoin"
          />
          <el-button size="large" :loading="busy" @click="doJoin">加入</el-button>
        </div>
      </div>

      <div class="rooms">
        <div class="rooms-head">
          <span>房间列表</span>
          <el-button link type="primary" @click="refresh">刷新</el-button>
        </div>
        <div v-if="rooms.length === 0" class="empty">暂无房间，先创建一个吧</div>
        <div
          v-for="r in rooms"
          :key="r.roomId"
          class="room"
          @click="joinId = r.roomId"
        >
          <span class="rid">{{ r.roomId }}</span>
          <span class="host">房主 {{ r.host }}</span>
          <span class="cnt">{{ r.playerCount }}/{{ r.maxPlayers }} 人<em v-if="r.robotCount"> · 电脑{{ r.robotCount }}</em></span>
          <span v-if="r.dragonTiger" class="free-tag mode-tag">龙虎斗</span>
          <span v-if="r.generalPool && r.generalPool !== 'CLASSIC'" class="free-tag mode-tag">{{ r.generalPoolCn }}</span>
          <span v-if="r.freeMode" class="free-tag">自由</span>
          <span class="st" :class="r.status">{{ r.statusCn }}</span>
          <el-button link type="primary" class="watch-btn" @click.stop="doWatch(r.roomId)">观战</el-button>
        </div>
      </div>

      <div class="rules">
        基本牌：杀 / 闪 / 桃　｜　锦囊：决斗、过河拆桥、顺手牵羊、无中生有、南蛮入侵、万箭齐发、桃园结义、五谷丰登
        <br />
        延时锦囊：乐不思蜀、兵粮寸断、闪电　｜　装备：武器 / 防具 / ±1 坐骑
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createRoom, joinRoom, listRooms } from '../api/game'
import { getPlayerId, getSavedName, saveName } from '../utils/player'

const router = useRouter()
const playerId = getPlayerId()

const nickname = ref(getSavedName())
const joinId = ref('')
const rooms = ref([])
const busy = ref(false)
const botTotal = ref(3)
/** 对局模式：IDENTITY 身份局 / DRAGON_TIGER 龙虎斗 2v2 */
const gameMode = ref('IDENTITY')
/** 自由模式：全部武将任选，方便逐个试技能 */
const freeMode = ref(false)
/** 武将池：CLASSIC 经典（稀有按概率混入）/ STANDARD 标准（只有普通将）/ GODS 诸神之战（只有稀有将） */
const generalPool = ref('CLASSIC')
const poolTips = {
  CLASSIC: '经典：普通武将为主，神 / 乐 / 界 / 妖按各自概率出现（界·徐盛 50%、卧龙诸葛 15%、妖·周泰 10%、神将 5%、神姜维与武陆逊 1%）',
  STANDARD: '标准：本局只随机普通概率武将，不会出现神 / 乐 / 界 / 妖',
  GODS: '诸神之战：只从神 / 乐 / 界 / 妖这些特殊武将里等概率随机，每人发 3 个候选、可整组重随一次',
}
let timer = null

function nameOrWarn() {
  const n = (nickname.value || '').trim()
  if (!n) {
    ElMessage.warning('请先输入昵称')
    return null
  }
  saveName(n)
  return n
}

function doWatch(roomId) {
  router.push(`/watch/${roomId}`)
}

async function doCreate() {
  const n = nameOrWarn()
  if (!n) return
  busy.value = true
  try {
    const res = await createRoom({
      playerId,
      nickname: n,
      mode: gameMode.value,
      generalPool: generalPool.value,
    })
    if (res.data.code !== 0) throw new Error(res.data.message)
    router.push(`/room/${res.data.data.roomId}`)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    busy.value = false
  }
}

/** 人机对战：建房时直接带上 N 个电脑玩家 */
async function doRobot() {
  const n = nameOrWarn()
  if (!n) return
  busy.value = true
  try {
    const res = await createRoom({
      playerId,
      nickname: n,
      robots: gameMode.value === 'DRAGON_TIGER' ? 3 : Math.max(1, botTotal.value - 1),
      freeMode: freeMode.value,
      mode: gameMode.value,
      generalPool: generalPool.value,
    })
    if (res.data.code !== 0) throw new Error(res.data.message)
    router.push(`/room/${res.data.data.roomId}`)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    busy.value = false
  }
}

async function doJoin() {
  const n = nameOrWarn()
  if (!n) return
  const id = (joinId.value || '').trim()
  if (!/^\d{4,8}$/.test(id)) {
    ElMessage.warning('请输入正确的房间号')
    return
  }
  busy.value = true
  try {
    const res = await joinRoom(id, { playerId, nickname: n })
    if (res.data.code !== 0) throw new Error(res.data.message)
    router.push(`/room/${id}`)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    busy.value = false
  }
}

async function refresh() {
  try {
    const res = await listRooms()
    if (res.data.code === 0) rooms.value = res.data.data
  } catch (e) {
    /* 静默 */
  }
}

onMounted(() => {
  refresh()
  timer = setInterval(refresh, 5000)
})

onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.lobby {
  position: relative;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 16px;
  overflow: hidden;
}

.backdrop {
  position: fixed;
  inset: 0;
  background: #ffffff;
  z-index: 0;
}

.content {
  position: relative;
  z-index: 1;
  width: 100%;
  max-width: 480px;
}

.brand {
  text-align: center;
  margin-bottom: 26px;
}

.sub {
  margin: 0;
  font-size: 20px;
  letter-spacing: 6px;
  color: #1a1a1a;
  font-weight: 700;
}

.desc {
  margin: 6px 0 0;
  font-size: 12px;
  color: #555;
}

.panel {
  padding: 22px;
  border-radius: 14px;
  background: #ffffff;
  border: 1px solid #e0e0e0;
  box-shadow: 0 8px 28px rgba(0, 0, 0, 0.06);
}

.input { margin-bottom: 14px; }

.block { width: 100%; }

.bot-box {
  margin-top: 12px;
  padding: 12px 14px 14px;
  border-radius: 12px;
  background: #fffaf5;
  border: 1px dashed #f0c9a8;
}

.bot-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 10px;
}

.bot-title {
  font-size: 13px;
  font-weight: 700;
  color: #b25b18;
}

.bot-free {
  margin-top: 6px;
  font-size: 12px;
  color: #5c6b7a;
}

.mode-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.mode-label {
  font-size: 12px;
  color: #7b8794;
  white-space: nowrap;
}

.mode-tip {
  margin: -2px 0 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #8a6d3b;
  background: #fff8e6;
  border: 1px solid #f0dfae;
  border-radius: 8px;
  padding: 6px 10px;
}

.mode-tag {
  background: #fff3e0;
  border-color: #efb26b;
  color: #b35c00;
}

.free-tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 9px;
  background: #e8f5e9;
  border: 1px solid #9ccc9f;
  color: #2e7d32;
  font-weight: 700;
}

.bot-tip {
  font-size: 11px;
  color: #9a7b63;
}

.bot-row {
  display: flex;
  gap: 10px;
}

.bot-select { flex: 1; }

.bot-btn { min-width: 88px; }

.divider {
  position: relative;
  text-align: center;
  margin: 16px 0;
  color: #888;
  font-size: 12px;
}

.divider::before,
.divider::after {
  content: '';
  position: absolute;
  top: 50%;
  width: 40%;
  height: 1px;
  background: #e0e0e0;
}

.divider::before { left: 0; }
.divider::after { right: 0; }

.join-row {
  display: flex;
  gap: 10px;
}

.rooms {
  margin-top: 22px;
  padding: 14px 18px;
  border-radius: 12px;
  background: #ffffff;
  border: 1px solid #e0e0e0;
}

.rooms-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  color: #333;
  margin-bottom: 8px;
}

.empty {
  font-size: 12px;
  color: #555;
  padding: 10px 0;
  text-align: center;
}

.room {
  display: grid;
  grid-template-columns: 70px 1fr 104px 62px 42px;
  align-items: center;
  gap: 8px;
  padding: 8px 6px;
  border-radius: 8px;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.15s;
}

.room:hover { background: #f5f5f5; }

.rid {
  font-weight: 700;
  color: #b71c1c;
  letter-spacing: 1px;
}

.host { color: #333; text-align: left; }
.cnt { color: #666; }

.cnt em {
  font-style: normal;
  color: #455a64;
}

.watch-btn {
  margin: 0;
  padding: 0;
  height: auto;
  font-size: 12px;
  justify-self: end;
}

.st {
  text-align: center;
  padding: 1px 6px;
  border-radius: 4px;
  background: #e8f5e9;
  color: #2e7d32;
}

.st.PLAYING { background: #fff3e0; color: #e65100; }
.st.FINISHED { background: #f5f5f5; color: #757575; }

.rules {
  margin-top: 18px;
  font-size: 11px;
  line-height: 1.9;
  color: #555;
  text-align: center;
}

/* 小窗口：收紧留白，避免内容被挤出屏幕 */
@media (max-width: 520px) {
  .lobby { padding: 20px 10px; align-items: flex-start; padding-top: 32px; }
  .content { max-width: 100%; }
  .panel { padding: 16px 14px; }
  .sub { font-size: 17px; letter-spacing: 4px; }
}

@media (max-height: 620px) {
  .lobby { align-items: flex-start; padding-top: 18px; }
  .brand { margin-bottom: 14px; }
  .panel { padding: 14px 16px; }
}
</style>
