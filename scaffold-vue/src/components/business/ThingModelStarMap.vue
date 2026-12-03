<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import RelationGraph, { type GraphNode } from '@/components/charts/RelationGraph.vue'
import Icon from '@/components/Icon.vue'
import { IconButton, TextInput } from '@/components/ui'
import type { ThingModelNode, ThingModelRow } from '@/api'
import PermissionButton from './PermissionButton.vue'
import ThingModelNodeView from './ThingModelNodeView.vue'

const props = defineProps<{ models: ThingModelRow[]; loading?: boolean; detail: ThingModelNode | null; detailLoading?: boolean }>()
const emit = defineEmits<{
  (e: 'select', row: ThingModelRow): void
  (e: 'edit', row: ThingModelRow): void
  (e: 'remove', row: ThingModelRow): void
}>()
const selectedId = ref<number | null>(null)
const selected = computed(() => props.models.find(row => row.id === selectedId.value) ?? null)
const size = ref({ w: 0, h: 0 })
const query = ref('')
const offsets = reactive<Record<number, { x: number; y: number }>>({})
const visible = computed(() => {
  const keyword = query.value.trim().toLocaleLowerCase()
  return keyword ? props.models.filter(row => row.name.toLocaleLowerCase().includes(keyword) || row.code.toLocaleLowerCase().includes(keyword)) : props.models
})
watch(() => props.models, rows => {
  if (selectedId.value != null && !rows.some(row => row.id === selectedId.value)) selectedId.value = null
})
const nodes = computed<GraphNode[]>(() => {
  const { w, h } = size.value
  if (!w || !h) return []
  const slots: Array<[number, number]> = []
  for (let ring = 1; slots.length < visible.value.length; ring++) {
    slots.push([ring, 0], [-ring, 0], [0, -ring], [0, ring])
    for (let offset = 1; offset < ring; offset++) {
      slots.push([ring, -offset], [-ring, -offset], [ring, offset], [-ring, offset],
        [offset, -ring], [-offset, -ring], [offset, ring], [-offset, ring])
    }
    slots.push([ring, -ring], [-ring, -ring], [ring, ring], [-ring, ring])
  }
  return visible.value.map((row, index) => {
    const [column, line] = slots[index]!
    const moved = offsets[row.id]
    return {
      id: `model:${row.id}`, x: w / 2 + column * 200 + (moved?.x ?? 0),
      y: h / 2 + line * 145 + (moved?.y ?? 0),
      kind: 'hub', size: row.dataType === 'struct' ? 78 : 70, icon: row.dataType === 'struct' ? 'layers' : 'activity',
      label: row.name, sub: row.code, count: row.dataType === 'struct' ? row.childCount : undefined,
      cat: (index % 5) + 1, delay: Math.min(index * 0.035, 0.7),
    }
  })
})
function select(node: GraphNode) {
  const row = props.models.find(item => item.id === Number(node.id.slice(6)))
  if (row) { selectedId.value = row.id; emit('select', row) }
}
function moveNode(id: string, dx: number, dy: number) {
  const modelId = Number(id.slice(6))
  const offset = offsets[modelId] ?? { x: 0, y: 0 }
  offsets[modelId] = { x: offset.x + dx, y: offset.y + dy }
}
</script>

<template>
  <section :class="['thing-star-layout', { 'is-focused': selected }]" aria-label="物模型星图">
    <RelationGraph
      v-model:size="size"
      class="thing-star-stage"
      variant="stage"
      label="物模型星图"
      :nodes="nodes"
      :links="[]"
      :active-id="selectedId === null ? null : `model:${selectedId}`"
      :pannable="!!visible.length"
      draggable-nodes
      @select="select"
      @node-drag="moveNode"
    >
      <template #tl><div class="thing-star-meta m-float"><span>物模型</span><b class="tnum">{{ models.length }}</b></div></template>
      <div v-if="!loading && !models.length" class="device-star-empty"><Icon name="layers" :size="24" /><strong>暂无物模型</strong></div>
      <div v-else-if="!loading && !visible.length" class="device-star-empty"><Icon name="search" :size="24" /><strong>未找到匹配物模型</strong></div>
      <p v-else class="device-star-hint">拖动画布查看周围物模型</p>
      <label class="device-star-search m-float">
        <span class="sr-only">查询物模型</span>
        <TextInput v-model="query" icon="search" placeholder="物模型名称 / 编码" clearable />
      </label>
    </RelationGraph>

    <aside v-if="selected" class="thing-star-detail m-surface" aria-label="物模型详情" :aria-busy="detailLoading">
      <header class="thing-star-detail-head">
        <div><span>物模型详情</span><h3>{{ selected.name }}</h3></div>
        <IconButton name="x" label="关闭详情" small @click="selectedId = null" />
      </header>
      <div class="thing-star-detail-content">
        <div class="thing-star-detail-summary"><span class="code-chip">{{ selected.code }}</span><span>{{ selected.dataType === 'struct' ? '结构体' : '数字属性' }}</span></div>
        <div v-if="detailLoading || !detail || detail.id !== selected.id" class="thing-star-detail-state">{{ detailLoading ? '正在加载详情' : '详情暂不可用' }}</div>
        <div v-else class="thing-star-detail-body"><ThingModelNodeView :node="detail" full /></div>
        <div class="thing-star-actions">
          <PermissionButton perm="data:thing-model:edit" icon="edit" @click="emit('edit', selected)">编辑</PermissionButton>
          <PermissionButton perm="data:thing-model:remove" variant="text" icon="trash" danger @click="emit('remove', selected)">删除</PermissionButton>
        </div>
      </div>
    </aside>
  </section>
</template>

<style scoped>
.thing-star-layout { display: grid; grid-template-columns: minmax(0, 1fr); gap: 14px; align-items: stretch; height: var(--stage-h); min-height: 0; }
.thing-star-layout.is-focused { grid-template-columns: minmax(0, 1fr) minmax(300px, 370px); }
.thing-star-stage { height: 100%; min-width: 0; min-height: 0; }
.thing-star-stage :deep(.rg-node.is-hub) { touch-action: none; }
.thing-star-stage :deep(.rg-node.is-hub .rg-text) { max-width: 186px; }
.thing-star-stage :deep(.rg-node.is-hub .rg-label),
.thing-star-stage :deep(.rg-node.is-hub .rg-sub) { max-width: 170px; }
.thing-star-meta { display: flex; align-items: baseline; gap: 9px; padding: 9px 12px; border-radius: var(--r-sm); color: var(--ink-muted); font-size: 12px; }
.thing-star-meta b { color: var(--ink); font-size: 16px; }
.device-star-hint { position: absolute; z-index: 1; left: 16px; bottom: 72px; max-width: calc(100% - 32px); margin: 0; color: var(--ink-soft); font-size: 12px; pointer-events: none; }
.device-star-search { position: absolute; z-index: 6; left: 16px; bottom: 16px; width: min(420px, calc(100% - 32px)); padding: 5px; border-radius: var(--r-sm); }
.device-star-search :deep(.input-shell) { width: 100%; }
.device-star-empty { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px; color: var(--ink-soft); pointer-events: none; }
.device-star-empty strong { color: var(--ink); font-size: 14px; }
.thing-star-detail { display: flex; flex-direction: column; min-width: 0; min-height: 0; height: 100%; border: 1px solid var(--line); border-radius: var(--r-lg); }
.thing-star-detail-head { display: flex; justify-content: space-between; gap: 12px; padding: 20px; border-bottom: 1px solid var(--line); }
.thing-star-detail-head span { color: var(--ink-soft); font-size: 12px; }
.thing-star-detail-head h3 { margin: 6px 0 0; overflow-wrap: anywhere; color: var(--ink); font-size: 18px; }
.thing-star-detail-content { display: flex; flex: 1; flex-direction: column; min-height: 0; }
.thing-star-detail-summary { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 14px 20px; color: var(--ink-muted); font-size: 12px; }
.thing-star-detail-body { flex: 1; min-height: 0; padding: 0 20px 20px; overflow: auto; }
.thing-star-detail-body :deep(.thing-node-view) { min-width: 0; }
.thing-star-detail-body :deep(.thing-view-main) { align-items: flex-start; }
.thing-star-detail-state { margin: auto; padding: 24px; color: var(--ink-muted); font-size: 13px; text-align: center; }
.thing-star-actions { display: flex; justify-content: flex-end; gap: 8px; padding: 14px 20px; border-top: 1px solid var(--line); }
@media (max-width: 900px) { .thing-star-layout.is-focused { grid-template-columns: minmax(0, 1fr); grid-template-rows: minmax(0, 1fr) minmax(0, 1fr); } }
</style>
