<script setup lang="ts">
/* 页面头：只显示大标题；右侧放规格铭牌（#spec）与主操作（默认插槽）。位置信息由顶栏面包屑承担，不再放英文眉标。
   desc prop 保留仅为兼容既有调用方，页面约定不显示说明文字。 */
defineProps<{
  title: string
  desc?: string
}>()
</script>

<template>
  <header class="page-head reveal">
    <div class="page-head-main">
      <h1 class="page-title">{{ title }}</h1>
    </div>
    <div v-if="$slots.spec || $slots.default" class="page-head-side">
      <slot name="spec" />
      <div v-if="$slots.default" class="page-actions"><slot /></div>
    </div>
  </header>
</template>
