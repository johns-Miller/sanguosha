<template>
  <el-tooltip placement="top" :show-after="110" popper-class="gd-popper" :teleported="true">
    <template #content>
      <div class="gd-body">{{ text }}</div>
    </template>
    <span class="gd-link" @click.stop="$emit('detail', text)">详情</span>
  </el-tooltip>
</template>

<script setup>
defineProps({
  text: { type: String, default: '' }
})
defineEmits(['detail'])
</script>

<style>
/* tooltip 会 teleport 到 body，样式不能 scoped */
.gd-popper.el-popper {
  max-width: 320px;
}
.gd-body {
  max-width: 292px;
  font-size: 12px;
  line-height: 1.7;
  text-align: justify;
}
.gd-link {
  display: inline-block;
  font-size: 11px;
  line-height: 1.4;
  color: #b71c1c;
  border-bottom: 1px dashed #d08b8b;
  cursor: pointer;
  white-space: nowrap;
}
.gd-link:hover { color: #8e0000; border-bottom-color: #8e0000; }
</style>
