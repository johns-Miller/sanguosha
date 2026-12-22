<template>
  <div
    class="card"
    :class="{
      red: card.red,
      fire: card.type === 'HUOSHA',
      thunder: card.type === 'LEISHA' || card.type === 'DASHANDIAN',
      treasure: card.type === 'MUNIU',
      liang: liang,
      jiu: card.type === 'JIU',
      selected: selected,
      disabled: disabled,
      glow: glow,
      small: small,
      back: back
    }"
    :title="card.desc"
    @click="onClick"
    @dblclick="$emit('dblclick', card)"
    @touchstart="onTouchStart"
    @touchmove="onTouchMove"
    @touchend="onTouchEnd"
    @touchcancel="onTouchEnd"
  >
    <template v-if="!back">
      <div class="corner">
        <span class="su">{{ suitCn }}</span>
        <span class="pt">{{ card.point }}</span>
      </div>
      <div class="name">{{ card.typeCn }}</div>
      <span v-if="card.type === 'HUOSHA'" class="elem fire">火</span>
      <span v-else-if="card.type === 'LEISHA'" class="elem thunder">雷</span>
      <span v-else-if="card.type === 'DASHANDIAN'" class="elem thunder">雷</span>
      <span v-else-if="card.type === 'MUNIU'" class="elem treasure">宝</span>
      <span v-if="liang" class="liang-ribbon">粮</span>
      <span v-if="card.hujia" class="hujia-ribbon"
            title="胡笳：不计入手牌上限，其他角色与此牌持有者的距离 +1/张（最多 +5）">笳</span>
    </template>
    <div v-else class="back-inner">杀</div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  card: { type: Object, default: () => ({}) },
  selected: Boolean,
  disabled: Boolean,
  glow: Boolean,
  small: Boolean,
  back: Boolean,
  /** 木牛流马下的粮：加一条「粮」飘带，区别于真正的手牌 */
  liang: Boolean
})
const emit = defineEmits(['click', 'dblclick', 'detail'])

/** 花色用文字展示，不用 ♠♥♣♦ 符号 */
const SUIT_CN = { '♠': '黑桃', '♥': '红桃', '♣': '梅花', '♦': '方块' }
const suitCn = computed(() => props.card?.suitCn || SUIT_CN[props.card?.suit] || '')

/* 长按查看卡牌详情（桌面悬停 title 的触屏等价交互）：
   与 点击(选牌) / 双击(出牌) 不冲突——长按只弹详情，并吞掉紧随的那次点击。 */
let pressTimer = null
let longPressed = false
function onTouchStart() {
  longPressed = false
  clearTimeout(pressTimer)
  pressTimer = setTimeout(() => {
    longPressed = true
    emit('detail', props.card)
  }, 500)
}
function onTouchMove() {
  clearTimeout(pressTimer)
}
function onTouchEnd() {
  clearTimeout(pressTimer)
}
function onClick() {
  if (longPressed) {
    longPressed = false
    return
  }
  emit('click', props.card)
}
</script>

<style scoped>
.card {
  position: relative;
  width: 78px;
  height: 110px;
  background: linear-gradient(160deg, #fffdf6 0%, #f3e9d2 100%);
  border: 2px solid #2c2418;
  border-radius: 7px;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.18);
  color: #1a1a1a;
  cursor: pointer;
  transition: transform 0.12s ease, box-shadow 0.12s ease;
  user-select: none;
  -webkit-user-select: none;
  -webkit-touch-callout: none;
  flex: 0 0 auto;
}

.card:hover {
  transform: translateY(-10px);
  box-shadow: 0 8px 16px rgba(0, 0, 0, 0.22);
}

.card.red { color: #b32020; }

/* 火杀：暖色底 + 火标记 */
.card.fire {
  background: linear-gradient(160deg, #fff8f0 0%, #ffd9b0 100%);
  border-color: #b45309;
}

.card.thunder {
  background: linear-gradient(160deg, #f7f3ff 0%, #ddd0ff 100%);
  border-color: #5b21b6;
}

.card.jiu {
  background: linear-gradient(160deg, #fffdf0 0%, #f0e2b0 100%);
  border-color: #a16207;
}

.elem {
  position: absolute;
  top: 3px;
  right: 4px;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  font-size: 9px;
  line-height: 15px;
  text-align: center;
  font-weight: 700;
  color: #fff;
}

.elem.fire { background: #d9480f; }
.elem.thunder { background: #6741d9; }
.elem.treasure { background: #a9781f; }

/* 木牛流马：木色宝物牌 */
.card.treasure {
  background: linear-gradient(160deg, #fffdf2 0%, #e6c98a 100%);
  border-color: #7a5c17;
}

/* 粮：右上角斜飘带 */
.card.liang {
  border-color: #8d6e1f;
  box-shadow: 0 2px 5px rgba(141, 110, 31, 0.35);
}

.liang-ribbon {
  position: absolute;
  top: 21px;
  right: 3px;
  padding: 0 3px;
  font-size: 9px;
  line-height: 13px;
  font-weight: 700;
  color: #fff;
  background: #8d6e1f;
  border-radius: 3px;
}

.hujia-ribbon {
  position: absolute;
  top: 21px;
  left: 3px;
  padding: 0 3px;
  font-size: 9px;
  line-height: 13px;
  font-weight: 700;
  color: #fff;
  background: #2f7d7a;
  border-radius: 3px;
}

.card.small .hujia-ribbon {
  top: 13px;
  left: 1px;
  font-size: 7px;
  line-height: 10px;
  padding: 0 2px;
}

.card.small .liang-ribbon {
  top: 13px;
  right: 1px;
  font-size: 7px;
  line-height: 10px;
  padding: 0 2px;
}

.card.small .elem {
  width: 11px;
  height: 11px;
  font-size: 7px;
  line-height: 11px;
  top: 2px;
  right: 2px;
}

.card.selected {
  transform: translateY(-16px);
  box-shadow: 0 0 0 3px #c9a227, 0 10px 20px rgba(0, 0, 0, 0.25);
}

.card.disabled {
  filter: grayscale(0.75) brightness(0.75);
  cursor: not-allowed;
}

/* 轮到我响应时可以打出的牌：金边慢闪，提示「这张现在能出」 */
.card.glow {
  box-shadow: 0 0 0 2px #d9a520, 0 0 14px rgba(217, 165, 32, 0.55);
  animation: cardGlow 1.5s ease-in-out infinite;
}

@keyframes cardGlow {
  0%, 100% { box-shadow: 0 0 0 2px #d9a520, 0 0 8px rgba(217, 165, 32, 0.35); }
  50% { box-shadow: 0 0 0 3px #f0c14b, 0 0 20px rgba(240, 193, 75, 0.75); }
}

.card.disabled:hover {
  transform: none;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.18);
}

.card.small {
  width: 54px;
  height: 76px;
  border-radius: 5px;
}

.card.small .name { font-size: 12px; }
.card.small .su { font-size: 8px; }
.card.small .pt { font-size: 11px; }

.corner {
  position: absolute;
  top: 4px;
  left: 5px;
  display: flex;
  align-items: baseline;
  gap: 2px;
  line-height: 1;
  font-weight: 700;
  white-space: nowrap;
}

.su { font-size: 10px; }
.pt { font-size: 14px; }

.name {
  position: absolute;
  top: calc(50% + 5px);
  left: 50%;
  transform: translate(-50%, -50%);
  width: calc(100% - 10px);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.15;
  text-align: center;
  word-break: break-all;
}

.card.back {
  background: repeating-linear-gradient(
      45deg,
      #6d1b1b,
      #6d1b1b 6px,
      #8c2626 6px,
      #8c2626 12px
    );
  border-color: #2c1010;
}

.back-inner {
  position: absolute;
  inset: 8px;
  border: 1px solid rgba(255, 220, 160, 0.55);
  border-radius: 4px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #f0d9a0;
  font-size: 22px;
  font-weight: 700;
}
</style>