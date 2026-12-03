<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import RelationGraph, { type GraphLink, type GraphNode } from '@/components/charts/RelationGraph.vue'
import Icon from '@/components/Icon.vue'
import { IconButton, StatusTag, TextInput } from '@/components/ui'
import PermissionButton from './PermissionButton.vue'
import { splitStatusKeyword } from '@/utils/search'
import type { DeviceRow, ForwardRuleRow, ForwardTargetRow } from '@/api'

/* 星图两层：全景看规则，点规则看目标，点目标反查引用它的规则。
   节点上的名称就是全部信息，编码只在右侧详情里出现。 */
const props = defineProps<{ rules: ForwardRuleRow[]; targets: ForwardTargetRow[]; devices?: DeviceRow[]; loading?: boolean }>()
const emit = defineEmits<{
  (e: 'edit', row: ForwardRuleRow): void
  (e: 'config', row: ForwardRuleRow): void
}>()

type Focus = { kind: 'rule'; id: string } | { kind: 'target'; id: number }
const focus = ref<Focus | null>(null)
const trail = ref<Array<Focus | null>>([])
const query = ref('')
const detailTab = ref<'targets' | 'devices'>('targets')
const size = ref({ w: 0, h: 0 })
const offsets = reactive<Record<string, { x: number; y: number }>>({})

const targetMap = computed(() => new Map(props.targets.map(target => [target.id, target])))
/* 状态词写在查询框里（输入「启用 / 停用」即按状态筛选），与列表视图同一套解析 */
const visible = computed(() => {
  const { keyword: text, enabled } = splitStatusKeyword(query.value)
  const keyword = text.toLocaleLowerCase()
  return props.rules.filter(rule => (!keyword || `${rule.name} ${rule.code}`.toLocaleLowerCase().includes(keyword))
    && (enabled === '' || rule.enabled === Number(enabled)))
})
const focusRule = computed(() => {
  const current = focus.value
  return current?.kind === 'rule' ? props.rules.find(rule => rule.id === current.id) ?? null : null
})
const focusTarget = computed(() => {
  const current = focus.value
  return current?.kind === 'target' ? targetMap.value.get(current.id) ?? null : null
})
const ruleTargets = computed(() => (focusRule.value?.targetIds ?? [])
  .map(id => targetMap.value.get(id)).filter((target): target is ForwardTargetRow => Boolean(target)))
const targetRules = computed(() => {
  const target = focusTarget.value
  return target ? props.rules.filter(rule => rule.targetIds.includes(target.id)) : []
})
const ruleDeviceIds = computed(() => focusRule.value?.deviceIds ?? [])
const ruleDevices = computed(() => {
  const map = new Map((props.devices ?? []).map(device => [device.id, device]))
  return ruleDeviceIds.value.map(id => ({ id, device: map.get(id) ?? null }))
})
const activeId = computed(() => {
  const current = focus.value
  return current ? `${current.kind}:${current.id}` : null
})
const meta = computed(() => focusRule.value ? { label: '转发目标', count: ruleTargets.value.length }
  : focusTarget.value ? { label: '关联规则', count: targetRules.value.length }
    : { label: '转发规则', count: visible.value.length })
const hint = computed(() => focusRule.value ? '点击目标可反查引用它的转发规则'
  : focusTarget.value ? '点击规则可查看该规则的转发目标'
    : '点击规则查看转发目标，可拖动节点与画布')

function go(next: Focus) {
  if (focus.value?.kind === next.kind && focus.value.id === next.id) return
  trail.value = [...trail.value, focus.value].slice(-12)
  focus.value = next
}
function back() {
  focus.value = trail.value.length ? trail.value[trail.value.length - 1]! : null
  trail.value = trail.value.slice(0, -1)
}
function reset() {
  focus.value = null
  trail.value = []
}

watch(() => props.rules, rows => {
  const current = focus.value
  if (current?.kind === 'rule' && !rows.some(rule => rule.id === current.id)) reset()
})
watch(() => props.targets, rows => {
  const current = focus.value
  if (current?.kind === 'target' && !rows.some(target => target.id === current.id)) reset()
})
watch(visible, rows => {
  const current = focus.value
  if (current?.kind === 'rule' && !rows.some(rule => rule.id === current.id)) reset()
})
watch(() => focusRule.value?.id, () => { detailTab.value = 'targets' })

function protocolCat(target: ForwardTargetRow) {
  return target.protocol === 'http' ? 2 : target.protocol === 'tcp' ? 3 : 5
}
function fanY(index: number, count: number, height: number) {
  return height * 0.5 + (index - (count - 1) / 2) * Math.min(112, height * 0.65 / Math.max(1, count))
}

const nodes = computed<GraphNode[]>(() => {
  const { w, h } = size.value
  if (!w || !h) return []
  const rule = focusRule.value
  if (rule) {
    const hub: GraphNode = {
      id: `rule:${rule.id}`, x: w * 0.27, y: h * 0.48, kind: 'hub', size: 82, icon: 'upload',
      label: rule.name, count: ruleTargets.value.length, cat: 2, tone: rule.enabled === 1 ? undefined : 'off',
    }
    const targets = ruleTargets.value.map((target, index) => ({
      id: `target:${target.id}`, x: w * 0.73, y: fanY(index, ruleTargets.value.length, h),
      kind: 'item' as const, label: target.name, sub: address(target), from: hub.id,
      cat: protocolCat(target), tone: target.status === 1 ? undefined : 'off' as const, delay: index * 0.06,
    }))
    return [hub, ...targets]
  }
  const target = focusTarget.value
  if (target) {
    const hub: GraphNode = {
      id: `target:${target.id}`, x: w * 0.27, y: h * 0.48, kind: 'hub', size: 82, icon: 'monitor',
      label: target.name, sub: address(target), count: targetRules.value.length, cat: protocolCat(target),
      tone: target.status === 1 ? undefined : 'off',
    }
    return [hub, ...targetRules.value.map((rule, index) => ({
      id: `rule:${rule.id}`, x: w * 0.73, y: fanY(index, targetRules.value.length, h),
      kind: 'item' as const, label: rule.name, from: hub.id, cat: 2,
      tone: rule.enabled === 1 ? undefined : 'off' as const, delay: index * 0.06,
    }))]
  }
  const slots: Array<[number, number]> = []
  for (let ring = 1; slots.length < visible.value.length; ring++) {
    slots.push([ring, 0], [-ring, 0], [0, -ring], [0, ring])
    for (let offset = 1; offset < ring; offset++) {
      slots.push([ring, -offset], [-ring, -offset], [ring, offset], [-ring, offset],
        [offset, -ring], [-offset, -ring], [offset, ring], [-offset, ring])
    }
    slots.push([ring, -ring], [-ring, -ring], [ring, ring], [-ring, ring])
  }
  return visible.value.map((rule, index) => {
    const [column, line] = slots[index]!
    const moved = offsets[rule.id]
    return {
      id: `rule:${rule.id}`, x: w / 2 + column * 220 + (moved?.x ?? 0), y: h / 2 + line * 150 + (moved?.y ?? 0),
      kind: 'hub' as const, size: 74, icon: 'upload', label: rule.name,
      count: rule.targetIds.length, cat: (index % 5) + 1, tone: rule.enabled === 1 ? undefined : 'off' as const,
      delay: Math.min(index * 0.04, 0.6),
    }
  })
})
const links = computed<GraphLink[]>(() => {
  const rule = focusRule.value
  if (rule) return ruleTargets.value.map(target => ({
    a: `rule:${rule.id}`, b: `target:${target.id}`, flow: 'forward', cat: protocolCat(target),
    tone: target.status === 1 ? 'accent' : undefined, dashed: target.status !== 1,
  }))
  const target = focusTarget.value
  if (!target) return []
  return targetRules.value.map(rule => ({
    a: `rule:${rule.id}`, b: `target:${target.id}`, flow: 'forward', cat: protocolCat(target),
    tone: rule.enabled === 1 ? 'accent' : undefined, dashed: rule.enabled !== 1,
  }))
})

function address(target: ForwardTargetRow) {
  return target.protocol === 'http' ? target.apiUrl ?? '' : `${target.ip ?? ''}:${target.port ?? ''}`
}
function select(node: GraphNode) {
  if (node.id.startsWith('rule:')) {
    const id = node.id.slice(5)
    if (props.rules.some(rule => rule.id === id)) go({ kind: 'rule', id })
  } else if (node.id.startsWith('target:')) {
    const id = Number(node.id.slice(7))
    if (targetMap.value.has(id)) go({ kind: 'target', id })
  }
}
function moveNode(id: string, dx: number, dy: number) {
  if (focus.value || !id.startsWith('rule:')) return
  const ruleId = id.slice(5)
  const offset = offsets[ruleId] ?? { x: 0, y: 0 }
  offsets[ruleId] = { x: offset.x + dx, y: offset.y + dy }
}
</script>

<template>
  <section :class="['forward-star-layout', { 'is-focused': activeId }]" aria-label="转发规则星图">
    <RelationGraph
      v-model:size="size" class="forward-star-stage" variant="stage" label="转发规则星图"
      :nodes="nodes" :links="links" :active-id="activeId"
      :pannable="!focus && !!visible.length" :draggable-nodes="!focus"
      @select="select" @node-drag="moveNode" @back="back"
    >
      <template #tl><div class="forward-star-meta m-float"><span>{{ meta.label }}</span><b class="tnum">{{ meta.count }}</b></div></template>
      <div v-if="!loading && !rules.length" class="forward-star-empty"><Icon name="upload" :size="24"/><strong>暂无转发规则</strong></div>
      <div v-else-if="!loading && !visible.length" class="forward-star-empty"><Icon name="search" :size="24"/><strong>未找到匹配规则</strong></div>
      <div v-else-if="!loading && focusTarget && !targetRules.length" class="forward-star-empty"><Icon name="upload" :size="24"/><strong>该目标暂无关联规则</strong></div>
      <p v-else class="forward-star-hint">{{ hint }}</p>
      <div class="forward-star-search m-float">
        <TextInput v-model="query" icon="search" placeholder="转发名称 / 编码 / 状态（启用、停用）" clearable aria-label="查询转发规则" />
      </div>
    </RelationGraph>

    <aside v-if="focusRule" class="forward-star-detail m-surface" aria-label="规则及目标详情">
      <header class="forward-star-detail-head">
        <div><span>转发规则</span><h3>{{ focusRule.name }}</h3></div>
        <IconButton name="x" label="返回上一层" small @click="back" />
      </header>
      <div class="forward-star-detail-body">
        <div class="forward-rule-state"><StatusTag :status="focusRule.enabled" on="启用" off="停用"/><code>{{ focusRule.code }}</code></div>
        <p class="forward-rule-remark">{{ focusRule.remark || '未填写备注' }}</p>
        <div class="forward-detail-tabs" role="tablist" aria-label="规则详情切换">
          <button type="button" role="tab" :aria-selected="detailTab === 'targets'"
            :class="['forward-detail-tab', { 'is-active': detailTab === 'targets' }]"
            :style="{ '--stat-bg': 'var(--cat-2-bg)', '--stat-ink': 'var(--cat-2-ink)' }"
            @click="detailTab = 'targets'">
            <span class="forward-detail-tab-ico"><Icon name="upload" :size="15"/></span>
            <span class="forward-detail-tab-label">转发目标</span>
            <b class="tnum">{{ ruleTargets.length }}</b>
          </button>
          <button type="button" role="tab" :aria-selected="detailTab === 'devices'"
            :class="['forward-detail-tab', { 'is-active': detailTab === 'devices' }]"
            :style="{ '--stat-bg': 'var(--cat-3-bg)', '--stat-ink': 'var(--cat-3-ink)' }"
            @click="detailTab = 'devices'">
            <span class="forward-detail-tab-ico"><Icon name="monitor" :size="15"/></span>
            <span class="forward-detail-tab-label">已绑定设备</span>
            <b class="tnum">{{ ruleDeviceIds.length }}</b>
          </button>
        </div>
        <div v-if="detailTab === 'targets'" class="forward-detail-list">
          <button v-for="(target, index) in ruleTargets" :key="target.id" type="button" class="forward-detail-row" :style="{ '--i': index }" @click="go({ kind: 'target', id: target.id })">
            <span class="forward-target-protocol">{{ target.protocol.toUpperCase() }}</span>
            <span class="forward-detail-main"><strong>{{ target.name }}</strong><code>{{ address(target) }}</code></span>
            <StatusTag :status="target.status" on="启用" off="停用"/>
            <Icon name="chevronRight" :size="14" class="forward-detail-go"/>
          </button>
          <p v-if="!ruleTargets.length" class="forward-no-target">尚未绑定可用目标，请在“转发目标”中配置。</p>
        </div>
        <div v-else class="forward-detail-list">
          <article v-for="(item, index) in ruleDevices" :key="item.id" class="forward-detail-row is-static" :style="{ '--i': index }">
            <span class="forward-detail-kind">设备</span>
            <span class="forward-detail-main">
              <strong>{{ item.device?.deviceName ?? `设备 #${item.id}` }}</strong>
              <code>{{ item.device?.deviceCode ?? '设备已删除或不可见' }}</code>
            </span>
            <StatusTag v-if="item.device" :status="item.device.status" on="正常" off="停用"/>
          </article>
          <p v-if="!ruleDeviceIds.length" class="forward-no-target">尚未绑定设备，可在下方“配置设备”中选择。</p>
          <p v-else-if="!devices?.length" class="forward-no-target">正在读取设备…</p>
        </div>
      </div>
      <footer class="forward-star-actions">
        <PermissionButton perm="data:forward:config" icon="sliders" @click="emit('config', focusRule)">配置设备</PermissionButton>
        <PermissionButton perm="data:forward:edit" icon="edit" @click="emit('edit', focusRule)">编辑规则</PermissionButton>
      </footer>
    </aside>

    <aside v-else-if="focusTarget" class="forward-star-detail m-surface" aria-label="目标及规则详情">
      <header class="forward-star-detail-head">
        <div><span>转发目标</span><h3>{{ focusTarget.name }}</h3></div>
        <IconButton name="x" label="返回上一层" small @click="back" />
      </header>
      <div class="forward-star-detail-body">
        <div class="forward-rule-state">
          <span class="forward-target-protocol">{{ focusTarget.protocol.toUpperCase() }}</span>
          <StatusTag :status="focusTarget.status" on="启用" off="停用"/>
          <code>{{ address(focusTarget) }}</code>
        </div>
        <dl class="forward-target-facts">
          <div><dt>单位名称</dt><dd>{{ focusTarget.organization || '—' }}</dd></div>
          <div><dt>负责人</dt><dd>{{ focusTarget.contactPerson || '—' }}</dd></div>
          <div><dt>联系方式</dt><dd>{{ focusTarget.contactPhone || '—' }}</dd></div>
        </dl>
        <p class="forward-detail-title">关联转发规则 <b class="tnum">{{ targetRules.length }}</b></p>
        <div class="forward-detail-list">
          <button v-for="(rule, index) in targetRules" :key="rule.id" type="button" class="forward-detail-row" :style="{ '--i': index }" @click="go({ kind: 'rule', id: rule.id })">
            <span class="forward-detail-kind">规则</span>
            <span class="forward-detail-main"><strong>{{ rule.name }}</strong><code>{{ rule.deviceIds.length }} 台设备 · {{ rule.targetIds.length }} 个目标</code></span>
            <StatusTag :status="rule.enabled" on="启用" off="停用"/>
            <Icon name="chevronRight" :size="14" class="forward-detail-go"/>
          </button>
          <p v-if="!targetRules.length" class="forward-no-target">该目标尚未被任何转发规则引用。</p>
        </div>
      </div>
    </aside>
  </section>
</template>

<style scoped>
.forward-star-layout { display:grid; grid-template-columns:minmax(0,1fr); gap:14px; height:var(--stage-h); min-height:0; }
.forward-star-layout.is-focused { grid-template-columns:minmax(0,1fr) minmax(310px,380px); }
.forward-star-stage { height:100%; min-width:0; min-height:0; }
.forward-star-stage :deep(.rg-node.is-hub .rg-label) { max-width:178px; }
.forward-star-meta { display:flex; align-items:baseline; gap:9px; padding:9px 12px; border-radius:var(--r-sm); color:var(--ink-muted); font-size:12px; }
.forward-star-meta b { color:var(--ink); font-size:16px; }
.forward-star-hint { position:absolute; z-index:1; left:16px; bottom:82px; margin:0; color:var(--ink-soft); font-size:12px; pointer-events:none; }
/* 搜索框只保留一个输入框，宽度与设备星图一致；状态词直接写在框里 */
.forward-star-search { position:absolute; z-index:6; left:16px; bottom:16px; width:min(420px,calc(100% - 32px)); padding:6px; border-radius:var(--r-sm); }
.forward-star-empty { position:absolute; inset:0; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:10px; color:var(--ink-soft); pointer-events:none; }
.forward-star-empty strong { color:var(--ink); font-size:14px; }
.forward-star-detail { display:flex; flex-direction:column; min-width:0; min-height:0; border:1px solid var(--line); border-radius:var(--r-lg); }
.forward-star-detail-head { display:flex; justify-content:space-between; gap:12px; padding:20px; border-bottom:1px solid var(--line); }
.forward-star-detail-head span { color:var(--ink-soft); font-size:12px; }
.forward-star-detail-head h3 { margin:6px 0 0; overflow-wrap:anywhere; color:var(--ink); font-size:18px; }
.forward-star-detail-body { flex:1; min-height:0; padding:18px 20px; overflow:auto; }
.forward-rule-state { display:flex; align-items:center; flex-wrap:wrap; gap:10px; }
.forward-rule-state code { overflow-wrap:anywhere; color:var(--ink-soft); font:11px var(--font-mono); }
.forward-rule-remark { margin:14px 0; color:var(--ink-muted); font-size:13px; line-height:1.7; }
/* 两张统计卡：分类色块 + 底部色条 + 激活时数字弹入 */
.forward-detail-tabs { display:grid; grid-template-columns:1fr 1fr; gap:8px; margin-bottom:16px; }
.forward-detail-tab { position:relative; display:grid; grid-template-columns:auto minmax(0,1fr) auto; align-items:center; gap:9px; padding:11px 12px; overflow:hidden; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface-solid); color:var(--ink-soft); font:inherit; font-size:12px; text-align:left; cursor:pointer; transition:border-color .25s var(--ease-premium), background-color .25s var(--ease-premium), box-shadow .25s var(--ease-premium), translate .25s var(--ease-premium); }
.forward-detail-tab::after { content:''; position:absolute; right:0; bottom:0; left:0; height:2px; background:var(--stat-ink); opacity:0; transform:scaleX(.35); transform-origin:left; transition:opacity .25s var(--ease-premium), transform .4s var(--ease-premium); }
.forward-detail-tab-ico { display:grid; place-items:center; width:28px; height:28px; border-radius:9px; background:var(--stat-bg); color:var(--stat-ink); transition:background-color .25s var(--ease-premium), color .25s var(--ease-premium), transform .35s var(--ease-premium); }
.forward-detail-tab-label { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.forward-detail-tab b { color:var(--ink); font:650 20px var(--font-mono); letter-spacing:-.02em; }
.forward-detail-tab:hover { border-color:color-mix(in srgb,var(--stat-ink) 30%,var(--line)); translate:0 -1px; box-shadow:var(--e1); }
.forward-detail-tab.is-active { border-color:color-mix(in srgb,var(--stat-ink) 42%,var(--line)); background:linear-gradient(155deg,color-mix(in srgb,var(--stat-bg) 62%,var(--surface-solid)),var(--surface-solid) 72%); box-shadow:var(--e1); }
.forward-detail-tab.is-active .forward-detail-tab-ico { background:var(--stat-ink); color:var(--surface-solid); transform:scale(1.05); }
.forward-detail-tab.is-active::after { opacity:1; transform:scaleX(1); }
.forward-detail-tab.is-active b { color:var(--stat-ink); animation:statPop .38s var(--ease-premium) both; }
@keyframes statPop { from { opacity:.35; transform:scale(.86); } to { opacity:1; transform:scale(1); } }
.forward-detail-tab:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.forward-detail-list { display:flex; flex-direction:column; gap:8px; }
.forward-detail-row { display:flex; align-items:center; gap:10px; width:100%; padding:11px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); font:inherit; text-align:left; animation:detailRowIn .34s var(--ease-premium) both; animation-delay:calc(var(--i, 0) * 34ms); }
@keyframes detailRowIn { from { opacity:0; transform:translateY(6px); } to { opacity:1; transform:none; } }
button.forward-detail-row { cursor:pointer; transition:border-color .2s var(--ease-premium), box-shadow .2s var(--ease-premium), translate .2s var(--ease-premium); }
button.forward-detail-row:hover { border-color:color-mix(in srgb,var(--blue) 35%,var(--line)); box-shadow:var(--e1); translate:0 -1px; }
button.forward-detail-row:hover .forward-detail-go { opacity:1; transform:translateX(2px); }
button.forward-detail-row:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.forward-detail-main { display:flex; flex:1; flex-direction:column; min-width:0; gap:4px; }
.forward-detail-main strong { overflow:hidden; color:var(--ink); font-size:13px; text-overflow:ellipsis; white-space:nowrap; }
.forward-detail-main code { overflow:hidden; color:var(--ink-soft); font:10px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.forward-detail-go { flex:none; color:var(--ink-faint); opacity:.5; transition:opacity .2s var(--ease-premium), transform .2s var(--ease-premium); }
.forward-target-protocol { flex:none; color:var(--blue); font:600 10px var(--font-mono); }
.forward-detail-kind { flex:none; color:var(--ink-faint); font:600 10px var(--font-mono); letter-spacing:.04em; }
.forward-target-facts { display:flex; flex-direction:column; margin:16px 0; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); }
.forward-target-facts div { display:flex; align-items:baseline; justify-content:space-between; gap:12px; padding:10px 12px; }
.forward-target-facts div + div { border-top:1px solid var(--line); }
.forward-target-facts dt { flex:none; color:var(--ink-soft); font-size:12px; }
.forward-target-facts dd { margin:0; overflow-wrap:anywhere; color:var(--ink); font-size:13px; text-align:right; }
.forward-detail-title { display:flex; align-items:baseline; gap:8px; margin:0 0 10px; color:var(--ink-soft); font-size:12px; }
.forward-detail-title b { color:var(--ink); font:600 15px var(--font-mono); }
.forward-no-target { padding:24px 0; color:var(--ink-soft); font-size:13px; text-align:center; }
.forward-star-actions { display:flex; justify-content:flex-end; gap:8px; padding:14px 20px; border-top:1px solid var(--line); }
@media (max-width:900px) { .forward-star-layout.is-focused { grid-template-columns:minmax(0,1fr); grid-template-rows:minmax(0,1.15fr) minmax(0,1fr); } }
@media (max-width:560px) { .forward-star-hint { display:none; } }
</style>
