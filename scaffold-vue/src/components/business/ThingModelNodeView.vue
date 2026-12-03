<script setup lang="ts">
import { Tag } from '@/components/ui'
import type { ThingModelNode } from '@/api'

defineOptions({ name: 'ThingModelNodeView' })
defineProps<{ node: ThingModelNode; full?: boolean }>()
</script>

<template>
  <div class="thing-node-view">
    <div class="thing-view-main">
      <div><strong>{{ node.name }}</strong><span class="code-chip">{{ node.code }}</span></div>
      <Tag :tone="node.dataType === 'struct' ? 'info' : 'ok'">{{ node.dataType === 'struct' ? '结构体' : '数字' }}</Tag>
    </div>
    <p v-if="node.dataType === 'number'" class="thing-view-meta">
      {{ node.numberType }} · {{ node.sourceType === 'fixed' ? `固定值 ${node.fixedValue}` : node.sourceType === 'calculated' ? '计算值' : '设备上报' }}
      <span v-if="node.unit"> · {{ node.unit }}</span>
    </p>
    <p v-if="node.sourceType === 'calculated' && node.formula" class="thing-view-formula" :title="node.formula">
      <span>公式</span>{{ node.formula }}
    </p>
    <dl v-if="full" class="thing-view-specs">
      <div><dt>读写模式</dt><dd>{{ node.accessMode === 'rw' ? '读写' : '只读' }}</dd></div>
      <div><dt>必填</dt><dd>{{ node.required ? '是' : '否' }}</dd></div>
      <div><dt>排序</dt><dd>{{ node.sort }}</dd></div>
      <template v-if="node.dataType === 'number'">
        <div><dt>数值类型</dt><dd>{{ node.numberType || '—' }}</dd></div>
        <div><dt>数据来源</dt><dd>{{ node.sourceType === 'fixed' ? '固定值' : node.sourceType === 'calculated' ? '计算值' : '设备上报' }}</dd></div>
        <div v-if="node.sourceType === 'fixed'"><dt>固定值</dt><dd>{{ node.fixedValue ?? '—' }}</dd></div>
        <div v-if="node.sourceType === 'calculated'" class="thing-view-formula-spec"><dt>计算公式</dt><dd>{{ node.formula || '—' }}</dd></div>
        <div><dt>单位</dt><dd>{{ node.unitName || node.unit || '—' }}<span v-if="node.unitName && node.unit">（{{ node.unit }}）</span></dd></div>
        <div><dt>最小值</dt><dd>{{ node.minValue ?? '—' }}</dd></div>
        <div><dt>最大值</dt><dd>{{ node.maxValue ?? '—' }}</dd></div>
        <div><dt>步长</dt><dd>{{ node.stepValue ?? '—' }}</dd></div>
      </template>
      <div v-if="node.remark" class="thing-view-remark"><dt>说明</dt><dd>{{ node.remark }}</dd></div>
    </dl>
    <ThingModelNodeView v-for="child in node.children" :key="child.id ?? child.code" :node="child" :full="full" />
  </div>
</template>

<style scoped>
.thing-view-formula { display:-webkit-box; margin:0 0 9px 12px; overflow:hidden; color:var(--ink-soft); font:11px var(--font-mono); line-height:1.7; -webkit-box-orient:vertical; -webkit-line-clamp:2; }
.thing-view-formula > span { margin-right:7px; color:var(--blue); font-family:inherit; font-weight:600; }
.thing-view-formula-spec { grid-column:1 / -1; }
.thing-view-formula-spec dd { max-height:4.8em; overflow:auto; font-family:var(--font-mono); }
</style>
