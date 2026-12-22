<template>
  <div
    class="pcard"
    :class="{
      current: player.current,
      dead: !player.alive,
      chained: player.chained,
      flipped: player.flipped,
      you: player.you,
      selectable,
      selected
    }"
    :title="player.name + ' · 造成伤害 ' + player.damageDealt + ' · 承受伤害 ' + player.damageTaken + ' · 击杀 ' + player.kills"
    @click="$emit('select', player.seat)"
  >
    <span v-if="player.current" class="pc-turn">行动中</span>

    <div class="pc-row pc-head">
      <span v-if="player.roleCn" class="pc-role" :class="'role-' + player.role">{{ player.roleCn }}</span>
      <span class="pc-name">{{ player.name }}</span>
      <span v-if="player.robot" class="pc-bot">电脑</span>
      <el-popover
        v-if="canInteract"
        v-model:visible="giftOpen"
        placement="bottom-start"
        :width="134"
        trigger="click"
        popper-class="gift-pop"
      >
        <template #reference>
          <span class="pc-gift" title="扔个道具" @click.stop>🎯</span>
        </template>
        <div class="gift-menu">
          <div class="gift-item" @click="pick('EGG')">🥚 臭鸡蛋</div>
          <div class="gift-item" @click="pick('TOMATO')">🍅 番茄</div>
          <div class="gift-item" @click="pick('FLOWER')">🌹 送花</div>
        </div>
      </el-popover>
      <span v-if="player.you" class="pc-you">你</span>
      <span class="pc-hp">
        <template v-if="player.maxHp <= 6">
          <span v-for="i in player.maxHp" :key="i" class="heart" :class="{ empty: i > player.hp }">♥</span>
        </template>
        <span v-else class="pc-hp-compact">♥×{{ player.hp }}（上限{{ player.maxHp }}）</span>
      </span>
      <!-- 窄屏用数字代替红心，避免一排心把标题行挤爆 -->
      <span class="pc-hp-num">{{ player.hp }}/{{ player.maxHp }}</span>
    </div>

    <div class="pc-row pc-sub">
      <span class="pc-general">{{ player.general || '待选武将' }}</span>
      <span v-if="player.kingdom" class="pc-kingdom" :class="'k-' + kClass(player.kingdom)">{{ player.kingdom }}</span>
      <span v-if="player.tianrenMarks" class="pc-mark" title="天任标记">天任{{ player.tianrenMarks }}</span>
      <span v-if="player.jiufaCount" class="pc-mark" title="九伐牌名进度">九伐{{ player.jiufaCount }}/9</span>
      <span v-if="player.ruxianActive" class="pc-mark" title="儒贤生效中">儒贤</span>
      <span v-if="hasXingtu" class="pc-mark pc-xingtu"
            title="行图：X 为上一张使用牌的点数；使用 X 的约数点数牌摸 1 张，使用 X 倍数的非转化【杀】无次数限制">
        行图{{ player.lastUsedPoint || '—' }}
      </span>
      <span v-if="hasGuangu" class="pc-mark"
            title="族钟琰【观骨】：当前阴阳；X 为上次观骨观看的张数，回合内首次使用牌名字数等于 X 的牌时【啸咏】视为未发动观骨">
        观骨·{{ player.guanguYang ? '阳' : '阴' }} X={{ player.guanguViewed || '—' }}
      </span>
      <span
        v-for="sk in skills"
        :key="sk.name"
        class="pc-skill"
        :class="{ used: (sk.name === player.skill && player.skillUsed)
          || (sk.name === 'XIONGLUAN' && player.xiongluanUsed)
          || (sk.name === 'QIMOU' && player.qimouUsed) }"
        :title="sk.desc"
        @click.stop="$emit('skill-detail', sk)"
      >{{ sk.cn }}</span>
      <GeneralDetail v-if="player.generalDesc" :text="player.generalDesc" @detail="(t) => $emit('general-detail', { general: player.general, text: t })" />
      <span class="pc-hand">手牌 {{ player.handCount }}</span>
    </div>

    <div class="pc-row pc-gear">
      <span
        v-if="player.chained"
        class="pc-chain"
        title="横置：受到火焰 / 雷电伤害时，伤害会传导给其他横置角色，随后解锁"
      >🔗 横置</span>
      <span
        v-if="player.flipped"
        class="pc-flip"
        title="背面朝上：下次回合开始翻回正面并跳过该回合；曹仁【解围】在翻回正面时触发"
      >背面</span>
      <span v-for="e in player.equips" :key="e.id" class="pc-equip" :title="e.desc">{{ e.typeCn }}</span>
      <span v-if="player.pojunCount" class="pc-pojun"
            title="破军：扣置在武将牌旁的牌，当前回合结束后归还">破军×{{ player.pojunCount }}</span>
      <span v-if="player.chuangCount" class="pc-chuang"
            title="不屈【创】：置于武将牌上的牌；有点数相同的【创】时不再触发不屈，手牌上限等于【创】数">创×{{ player.chuangCount }}</span>
      <span v-if="player.handLocked" class="pc-duanmai"
            title="雄乱：本回合不能使用或打出手牌">雄乱·封手</span>
      <span v-if="player.judgeDisabled" class="pc-duanmai"
            title="雄乱：判定区已废除">判定废除</span>
      <span v-if="player.equipDisabled" class="pc-duanmai"
            title="雄乱：装备区已废除">装备废除</span>
      <span v-if="player.qimouX" class="pc-luoyi"
            title="奇谋：本回合计算距离 -X，并可多用 X 张【杀】">奇谋{{ player.qimouX }}</span>
      <span v-if="player.duanmaiActive" class="pc-duanmai"
            title="断脉生效：本回合不能成为【桃】或【桃园结义】的目标">断脉·封桃</span>
      <span v-else-if="player.duanmaiArmed" class="pc-duanmai"
            title="断脉待发：其下回合开始时生效">断脉·待发</span>
      <span v-if="player.starCount" class="pc-star"
            title="【星】：置于武将牌旁，可用于狂风 / 大雾与七星替换">★{{ player.starCount }}</span>
      <span v-if="player.tianCount" class="pc-tian"
            title="屯田【田】：置于武将牌上，你与其他角色的距离 -【田】数；获得【急袭】后可将一张【田】当【顺手牵羊】">田×{{ player.tianCount }}</span>
      <span v-if="player.nightmareMarks" class="pc-nightmare"
            title="梦魇标记：神·关羽死亡时，标记最多的角色进行判定">梦魇×{{ player.nightmareMarks }}</span>
      <span v-if="player.hujiaCount" class="pc-hujia"
            title="胡笳：不计入手牌上限；其他角色与她的距离 +1/张（最多 +5）">笳×{{ player.hujiaCount }}</span>
      <span v-if="player.fireDamageBonus" class="pc-fire"
            title="狂风：受到的火焰伤害 +1，直到神·诸葛亮下回合开始">狂风</span>
      <span v-if="player.luoyiActive" class="pc-luoyi"
            title="裸衣：本回合使用【杀】或【决斗】造成的伤害 +1">裸衣</span>
      <span v-if="player.nonThunderImmune" class="pc-fog"
            title="大雾：受到的非雷电伤害被防止，直到神·诸葛亮下回合开始">大雾</span>
      <span
        v-if="player.liangCount"
        class="pc-liang"
        title="木牛流马下的粮：不计入手牌数、不参与弃牌阶段，能像手牌一样使用或打出；木牛流马离开装备区时粮进入弃牌堆"
      >粮×{{ player.liangCount }}</span>
      <span v-for="j in player.judges" :key="j.id" class="pc-judge" :title="j.desc">{{ j.typeCn }}</span>
      <span v-if="!hasGear && !player.chained" class="pc-gear-empty">无装备</span>
    </div>

    <div class="pc-row pc-foot">
      <span v-if="player.distance > 0" class="pc-dist" :class="{ out: !player.inAttackRange && !rangeFree }">
        距离 {{ player.distance }}<template v-if="!player.inAttackRange && !rangeFree"> · 打不到</template>
      </span>
      <span v-else class="pc-dist muted">距离 —</span>
      <span class="pc-kd">{{ player.damageDealt }}伤 / {{ player.kills }}杀</span>
    </div>

    <div class="pc-mask" :class="{ quit: player.quit }" v-if="!player.alive">
      {{ player.quit ? '已 退 出' : '阵 亡' }}
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import GeneralDetail from './GeneralDetail.vue'

const props = defineProps({
  player: { type: Object, required: true },
  selectable: Boolean,
  selected: Boolean,
  /** 当前选中的牌不受距离限制（如【决斗】）：不再显示「打不到」 */
  rangeFree: Boolean,
  /** 能否对这名玩家使用互动道具（非自己、存活、对局中、非观战） */
  canInteract: Boolean
})
const emit = defineEmits(['select', 'gift', 'skill-detail', 'general-detail'])

const giftOpen = ref(false)

/** 势力 → 配色 class（魏蓝、蜀红、吴绿、群褐、神金） */
const KINGDOM_CLASS = { 魏: 'wei', 蜀: 'shu', 吴: 'wu', 群: 'qun', 神: 'shen', 妖: 'yao' }
function kClass(k) {
  return KINGDOM_CLASS[k] || 'qun'
}

/** 武将技能：优先用后端给的 skills 数组，老数据兜底单技能 */
const skills = computed(() => {
  const list = props.player.skills
  if (list && list.length) return list
  return props.player.skillCn
    ? [{ name: props.player.skill, cn: props.player.skillCn, desc: props.player.skillDesc }]
    : []
})

const hasXingtu = computed(
  () => (props.player.skills || []).some((s) => s.name === 'XINGTU')
)

const hasGuangu = computed(
  () => (props.player.skills || []).some((s) => s.name === 'GUANGU')
)

function pick(item) {
  giftOpen.value = false
  emit('gift', { seat: props.player.seat, item })
}

const hasGear = computed(
  () =>
    (props.player.equips && props.player.equips.length) ||
    (props.player.judges && props.player.judges.length) ||
    props.player.liangCount ||
    props.player.starCount ||
    props.player.nightmareMarks ||
    props.player.hujiaCount ||
    props.player.pojunCount ||
    props.player.fireDamageBonus ||
    props.player.nonThunderImmune ||
    props.player.flipped ||
    props.player.handLocked ||
    props.player.judgeDisabled ||
    props.player.equipDisabled ||
    props.player.qimouX
)
</script>

<style scoped>
.pcard {
  position: relative;
  flex: 1 1 0;
  min-width: 0;
  height: 108px;
  padding: 9px 11px 8px;
  border-radius: 10px;
  background: #ffffff;
  border: 1px solid #d8d8d8;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow: hidden;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, transform 0.15s ease;
}

.pcard.you { border-color: #66bb6a; }

/* 当前行动者：金框 + 顶部金条 + 淡金底，辨识度优先 */
.pcard.current {
  border-color: #c9a227;
  background: #fffdf5;
  box-shadow: 0 0 0 2px rgba(201, 162, 39, 0.32), 0 3px 12px rgba(201, 162, 39, 0.22);
}

.pcard.current::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  height: 3px;
  background: linear-gradient(90deg, #d9ac1f, #f7dc86, #d9ac1f);
}

.pc-turn {
  position: absolute;
  right: 8px;
  top: 7px;
  font-size: 10px;
  line-height: 1;
  padding: 3px 6px;
  border-radius: 7px;
  background: #c9a227;
  color: #fff;
  font-weight: 700;
  letter-spacing: 1px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.18);
}

.pcard.selectable { cursor: crosshair; }

.pcard.selectable:hover {
  border-color: #ff7043;
  box-shadow: 0 0 0 2px rgba(255, 112, 67, 0.35);
  transform: translateY(-1px);
}

.pcard.selected {
  border-color: #ff5722;
  box-shadow: 0 0 0 3px rgba(255, 87, 34, 0.35);
}

.pcard.dead { filter: grayscale(0.85); opacity: 0.72; }

/* 被道具砸中：卡片抖动 */
.pcard.fx-hit { animation: pc-hit 0.42s ease; }

@keyframes pc-hit {
  0%, 100% { transform: translateX(0) rotate(0deg); }
  18% { transform: translateX(-7px) rotate(-1.2deg); }
  42% { transform: translateX(6px) rotate(1.2deg); }
  66% { transform: translateX(-4px) rotate(-0.6deg); }
  84% { transform: translateX(2px); }
}

.pc-gift {
  flex: 0 0 auto;
  width: 17px;
  height: 17px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #fff;
  border: 1px solid #dcdcdc;
  font-size: 10px;
  line-height: 1;
  cursor: pointer;
  opacity: 0.55;
  transition: opacity 0.15s ease, transform 0.15s ease, border-color 0.15s ease;
}

.pcard:hover .pc-gift { opacity: 1; }
.pc-gift:hover { transform: scale(1.12); border-color: #ff9800; opacity: 1; }

/* 被道具砸中：卡片抖动 */
.pcard.fx-hit { animation: pc-hit 0.42s ease; }

@keyframes pc-hit {
  0%, 100% { transform: translateX(0) rotate(0deg); }
  18% { transform: translateX(-7px) rotate(-1.2deg); }
  42% { transform: translateX(6px) rotate(1.2deg); }
  66% { transform: translateX(-4px) rotate(-0.6deg); }
  84% { transform: translateX(2px); }
}

.gift-menu { display: flex; flex-direction: column; gap: 2px; }

.gift-item {
  padding: 6px 8px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  line-height: 1.2;
}

.gift-item:hover { background: #fff3e0; }

.pc-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  white-space: nowrap;
}

.pc-head { padding-right: 4px; }

/* 当前行动者右上角挂「行动中」，标题行给它让位 */
.pcard.current .pc-head { padding-right: 54px; }

.pc-role {
  flex: 0 0 auto;
  font-size: 10px;
  line-height: 1;
  padding: 2px 5px;
  border-radius: 3px;
  border: 1px solid #b0b0b0;
  color: #333;
}

.pc-role.role-LORD { color: #b71c1c; border-color: #e57373; background: #fff5f5; }
.pc-role.role-LOYAL { color: #e65100; border-color: #ffb74d; background: #fff8ef; }
.pc-role.role-REBEL { color: #1b5e20; border-color: #81c784; background: #f4fbf4; }
.pc-role.role-SPY { color: #4a148c; border-color: #ba68c8; background: #faf5ff; }

.pc-name {
  flex: 0 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 14px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: #1a1a1a;
}

.pc-you {
  flex: 0 0 auto;
  font-size: 9px;
  padding: 0 3px;
  border-radius: 2px;
  background: #2e7d32;
  color: #fff;
}

.pc-bot {
  flex: 0 0 auto;
  font-size: 9px;
  padding: 0 3px;
  border-radius: 2px;
  background: #eceff1;
  color: #546e7a;
  border: 1px solid #cfd8dc;
}

.pc-hp {
  flex: 0 0 auto;
  margin-left: auto;
  font-size: 12px;
  letter-spacing: 0;
  color: #e53935;
}

.pc-hp .heart.empty { color: #d8d8d8; }
.pc-mark { font-size: 10px; padding: 0 4px; border-radius: 7px; background: #2f2a1e; color: #f4d58d; border: 1px solid #6b5a2e; }
.pc-hp-compact { font-size: 12px; font-weight: 700; color: #c0392b; white-space: nowrap; }

.pc-hp-num {
  display: none;
  flex: 0 0 auto;
  margin-left: auto;
  font-size: 11px;
  font-weight: 700;
  color: #e53935;
  font-variant-numeric: tabular-nums;
}

.pc-kingdom {
  flex: 0 0 auto;
  font-size: 9px;
  line-height: 14px;
  padding: 0 4px;
  border-radius: 7px;
  color: #fff;
  font-weight: 700;
}

.k-wei { background: #3b6fd4; }
.k-shu { background: #c0392b; }
.k-wu { background: #2fa15a; }
.k-qun { background: #7a6a55; }
.k-shen { background: #b8860b; }
.k-yao { background: #8e44ad; }

.pc-general {
  flex: 0 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 12px;
  color: #444;
}

.pc-skill {
  flex: 0 0 auto;
  font-size: 9px;
  padding: 0 4px;
  border-radius: 7px;
  background: #fff7e6;
  border: 1px solid #f0c36d;
  color: #8a6d1f;
  cursor: help;
}

.pc-skill.used { opacity: 0.45; text-decoration: line-through; }

.pc-hand {
  flex: 0 0 auto;
  margin-left: auto;
  font-size: 11px;
  color: #333;
  font-variant-numeric: tabular-nums;
}

.pc-gear {
  gap: 3px;
  overflow: hidden;
}

/* 铁索连环：横置状态 */
.pcard.chained { border-color: #0288d1; }

/* 翻面：背面朝上 */
.pcard.flipped { border-color: #8e7cc3; }
.pcard.flipped::after {
  content: '';
  position: absolute;
  left: 0; right: 0; top: 0;
  height: 3px;
  background: linear-gradient(90deg, #b39ddb, #7e57c2, #b39ddb);
}
.pc-flip {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  background: #ede7f6;
  border: 1px solid #b39ddb;
  color: #4527a0;
  font-weight: 700;
}
.pcard.chained::after {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: linear-gradient(180deg, #4fc3f7, #0277bd);
}

.pc-chain {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  background: #e1f5fe;
  border: 1px solid #81d4fa;
  color: #01579b;
  font-weight: 700;
}

.pc-equip {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  background: #fafafa;
  border: 1px solid #c0c0c0;
  color: #333;
}

.pc-liang {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  background: #fff5da;
  border: 1px solid #dcc07a;
  color: #7a5c17;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.pc-star,
.pc-nightmare,
.pc-hujia,
.pc-pojun,
.pc-chuang,
.pc-duanmai,
.pc-xingtu,
.pc-fire,
.pc-fog,
.pc-luoyi {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  font-weight: 700;
}
.pc-star { background: #eef4ff; border: 1px solid #9db8e8; color: #1d4f91; }
.pc-tian { background: #f0f7ea; border: 1px solid #8fb56a; color: #3f6b1f; }
.pc-pojun { background: #fff4e5; border: 1px solid #d9a55b; color: #8a4b00; }
.pc-chuang { background: #f7f2e8; border: 1px solid #b9a06a; color: #6b4d12; }
.pc-duanmai { background: #f5ebfa; border: 1px solid #b48ecb; color: #5d2b7a; }
.pc-xingtu { background: #f3f0ff; border: 1px solid #a99ae0; color: #4b2f9e; }
.pc-nightmare { background: #f6e9ff; border: 1px solid #b98bd8; color: #5b1b7a; }
.pc-hujia { background: #e9f6f5; border: 1px solid #7fbdb9; color: #215c59; }
.pc-fire { background: #fff0e6; border: 1px solid #e8a06a; color: #a63b00; }
.pc-fog { background: #eef7f4; border: 1px solid #8fc4b8; color: #236b5c; }
.pc-luoyi { background: #fff3f0; border: 1px solid #db8a72; color: #96331a; }

.pc-judge {
  flex: 0 0 auto;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 3px;
  background: #f3eafd;
  border: 1px solid #c9b3e8;
  color: #4a148c;
}

.pc-gear-empty { font-size: 10px; color: #b8b8b8; }

.pc-foot { margin-top: auto; }

.pc-dist {
  flex: 0 1 auto;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 11px;
  color: #555;
  font-variant-numeric: tabular-nums;
}

.pc-dist.out { color: #c62828; }
.pc-dist.muted { color: #b8b8b8; }

.pc-kd {
  flex: 0 0 auto;
  margin-left: auto;
  font-size: 11px;
  color: #888;
  font-variant-numeric: tabular-nums;
}

.pc-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.74);
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 4px;
  color: #555;
}

.pc-mask.quit { color: #8d6e63; font-size: 15px; letter-spacing: 2px; }
</style>