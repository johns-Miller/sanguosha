<template>
  <button
    type="button"
    class="overlay-close"
    title="收起弹窗，查看牌桌"
    @click.stop="$emit('click')"
  >
    <span class="oc-text">收起弹窗</span>
  </button>
</template>

<script setup>
defineEmits(['click'])
</script>

<style scoped>
/* 放在每个操作弹窗的右上角，比原来底部浮动的小按钮更显眼 */
.overlay-close {
  position: absolute;
  top: 10px;
  right: 12px;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  padding: 6px 12px;
  border: 1px solid #8ec9e8;
  border-radius: 18px;
  background: linear-gradient(180deg, #eaf7ff 0%, #cbe8fa 100%);
  color: #145a86;
  font-size: 12px;
  font-weight: 700;
  line-height: 1;
  letter-spacing: 0.5px;
  cursor: pointer;
  box-shadow: 0 3px 10px rgba(53, 132, 182, 0.22);
  transition: background 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}

.overlay-close:hover {
  background: linear-gradient(180deg, #d9f0ff 0%, #b8dcf5 100%);
  transform: translateY(-1px);
  box-shadow: 0 5px 14px rgba(53, 132, 182, 0.28);
}

.overlay-close:active {
  transform: translateY(0);
}
</style>
