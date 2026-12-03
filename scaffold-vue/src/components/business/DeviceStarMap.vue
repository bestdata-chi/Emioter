<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import RelationGraph, { type GraphLink, type GraphNode } from '@/components/charts/RelationGraph.vue'
import Icon from '@/components/Icon.vue'
import IconButton from '@/components/ui/IconButton.vue'
import { Button, Field, Select, StatusTag, Switch, TextInput } from '@/components/ui'
import PermissionButton from './PermissionButton.vue'
import CommunicationStatusTag from './CommunicationStatusTag.vue'
import DeviceDataPanel from './DeviceDataPanel.vue'
import type { DeviceThingModelChild, DeviceThingModelGraphNode, DeviceWriteRequest, NetworkOption } from '@/api'
import type { NetworkData, NetLink, NetNode } from '@/composables/neural'
import { usePinnedPreview } from '@/composables/pinnedPreview'
import { placeGraphTooltip } from '@/utils/graphTooltip'

const props = defineProps<{
  devices: DeviceThingModelGraphNode[]
  networkOptions: NetworkOption[]
  loading?: boolean
  error?: string
  saving?: boolean
  saveDevice: (id: number, body: DeviceWriteRequest) => Promise<void>
}>()
const emit = defineEmits<{
  remove: [device: DeviceThingModelGraphNode]
  configure: [device: Pick<DeviceThingModelGraphNode, 'id' | 'deviceCode' | 'deviceName'>]
}>()
const size = ref({ w: 0, h: 0 })
const selectedId = ref<number | null>(null)
const deviceOffsets = reactive<Record<number, { x: number; y: number }>>({})
const query = ref('')
const showData = ref(false)
const selectedModelId = ref<number | null>(null)
const hoverGroup = ref<string | null>(null)
const modelPreview = usePinnedPreview()
const pinnedModelId = modelPreview.pinnedId
const activeModelId = modelPreview.activeId
const graph = ref<InstanceType<typeof RelationGraph> | null>(null)
const modelHoverCard = ref<HTMLElement | null>(null)
const modelHoverPosition = ref<{ left: number; top: number } | null>(null)
watch(() => size.value.w, (width, previous) => {
  if (previous && (width >= 620) !== (previous >= 620)) graph.value?.resetView(false)
})
const selectedDevice = computed(() => props.devices.find(device => device.id === selectedId.value) ?? null)
const matchesModelCode = (nodes: DeviceThingModelChild[], keyword: string): boolean => nodes.some(node =>
  node.code.toLocaleLowerCase().includes(keyword) || matchesModelCode(node.children ?? [], keyword))
const visibleDevices = computed(() => {
  const keyword = query.value.trim().toLocaleLowerCase()
  if (!keyword) return props.devices
  return props.devices.filter(device => [
    device.deviceName, device.deviceCode, device.status === 1 ? '正常' : '停用',
    communicationLabel(device) ?? '',
  ].some(value => value.toLocaleLowerCase().includes(keyword)) || device.thingModels.some(model =>
    model.code.toLocaleLowerCase().includes(keyword) || matchesModelCode(model.children, keyword)))
})
const hoveredModel = computed(() => selectedDevice.value?.thingModels.find(model => model.id === activeModelId.value) ?? null)
const hoveredModelChildren = computed(() => {
  const root = hoveredModel.value?.children?.[0]
  const result: Array<{ id: number; name: string; code: string; dataType: 'number' | 'struct'; unit: string | null; depth: number }> = []
  const visit = (nodes: NonNullable<typeof root>[], depth: number) => {
    nodes.forEach(node => {
      result.push({ id: node.id, name: node.name, code: node.code, dataType: node.dataType, unit: node.unit, depth })
      visit(node.children ?? [], depth + 1)
    })
  }
  visit(root?.children ?? [], 0)
  return result
})
const editing = ref(false)
const form = reactive<DeviceWriteRequest>({
  deviceCode: '', deviceName: '', category: '', model: '', manufacturer: '', serialNumber: '',
  location: '', installDate: null, status: 1, remark: '', networkId: null, groupId: null,
})
const networkSelectOptions = computed(() => props.networkOptions.map(item => ({ label: item.name + ' · ' + item.type.toUpperCase(), value: item.id })))
const countModels = (device: DeviceThingModelGraphNode) => device.thingModels.length
const communicationLabel = (device: DeviceThingModelGraphNode) => device.status === 1 && device.networkType === 'tcp'
  ? ['已连接', '未连接', '未激活'][device.communicationStatus - 1] : null
const communicationTone = (device: DeviceThingModelGraphNode) => device.status === 0 ? 'off' : device.networkType !== 'tcp'
  ? undefined
  : device.communicationStatus === 1 ? 'lime' : device.communicationStatus === 2 ? 'danger' : 'neutral'
const modelRowGap = 58
const modelVerticalInset = 130
const modelColumnGap = 280
const modelRowsPerColumn = (height: number) => Math.max(1, Math.floor((height - modelVerticalInset) / modelRowGap) + 1)

watch(selectedDevice, device => {
  editing.value = false
  Object.assign(form, {
    deviceCode: device?.deviceCode ?? '', deviceName: device?.deviceName ?? '', category: device?.category ?? '',
    model: device?.model ?? '', manufacturer: device?.manufacturer ?? '', serialNumber: device?.serialNumber ?? '',
    location: device?.location ?? '', installDate: device?.installDate ?? null, status: device?.status ?? 1,
    remark: device?.remark ?? '', networkId: device?.networkId ?? null, groupId: device?.groupId ?? null,
  })
}, { immediate: true })
watch(selectedId, id => { if (id !== null && !props.devices.some(device => device.id === id)) selectedId.value = null; showData.value = false; selectedModelId.value = null })
watch([activeModelId, size, hoveredModelChildren], async () => {
  modelHoverPosition.value = null
  if (!hoveredModel.value) return
  await nextTick()
  const bounds = graph.value?.getNodeBounds(`model:${activeModelId.value}`)
  const card = modelHoverCard.value
  if (bounds && card) modelHoverPosition.value = placeGraphTooltip(bounds.anchor, bounds.surface, { width: card.offsetWidth, height: card.offsetHeight })
})
function onDocumentClick(event: MouseEvent) {
  if (event.target instanceof Node && modelHoverCard.value?.contains(event.target)) return
  modelPreview.dismiss()
}
let outsideClickTimer = 0
watch(pinnedModelId, id => {
  window.clearTimeout(outsideClickTimer)
  document.removeEventListener('click', onDocumentClick)
  if (id !== null) outsideClickTimer = window.setTimeout(() => document.addEventListener('click', onDocumentClick))
})
onBeforeUnmount(() => {
  window.clearTimeout(outsideClickTimer)
  document.removeEventListener('click', onDocumentClick)
})

function beginEdit() { editing.value = true }
function cancelEdit() {
  const device = selectedDevice.value
  if (!device) return
  editing.value = false
  Object.assign(form, {
    deviceCode: device.deviceCode, deviceName: device.deviceName, category: device.category,
    model: device.model ?? '', manufacturer: device.manufacturer ?? '', serialNumber: device.serialNumber ?? '',
    location: device.location ?? '', installDate: device.installDate ?? null, status: device.status,
    remark: device.remark ?? '', networkId: device.networkId, groupId: device.groupId ?? null,
  })
}
async function saveEdit() {
  const device = selectedDevice.value
  if (!device || props.saving || !form.deviceCode.trim() || !form.deviceName.trim() || !form.category.trim() || !form.networkId) return
  const body: DeviceWriteRequest = {
    ...form,
    deviceCode: form.deviceCode.trim(), deviceName: form.deviceName.trim(), category: form.category.trim(),
    model: form.model?.trim() || null, manufacturer: form.manufacturer?.trim() || null,
    serialNumber: form.serialNumber?.trim() || null, location: form.location?.trim() || null,
    installDate: form.installDate || null, remark: form.remark?.trim() || null, networkId: Number(form.networkId),
  }
  try {
    await props.saveDevice(device.id, body)
    editing.value = false
  } catch {
    // Keep the inline editor open so the user can retry.
  }
}
const panorama = computed(() => {
  const { w, h } = size.value
  const count = visibleDevices.value.length
  const wide = w >= 620
  const stepX = 200
  const stepY = 190
  const slots: Array<[number, number]> = []
  const visibleRings = Math.max(1, Math.ceil(w / (2 * stepX)), Math.ceil(h / (2 * stepY)))
  for (let ring = 1; slots.length < count || ring <= visibleRings; ring += 1) {
    const cardinal: Array<[number, number]> = wide
      ? [[ring, 0], [-ring, 0], [0, -ring], [0, ring]]
      : [[0, -ring], [0, ring], [ring, 0], [-ring, 0]]
    slots.push(...cardinal)
    for (let offset = 1; offset < ring; offset += 1) {
      slots.push([ring, -offset], [-ring, -offset], [ring, offset], [-ring, offset],
        [offset, -ring], [-offset, -ring], [offset, ring], [-offset, ring])
    }
    slots.push([ring, -ring], [-ring, -ring], [ring, ring], [-ring, ring])
  }
  const offsets = visibleDevices.value.map(device => {
    const seed = device.id * 2.399963229728653
    return { x: Math.sin(seed) * 22, y: Math.cos(seed * 1.7) * 10 }
  })
  const assigned: Array<[number, number]> = []
  const outside: number[] = []
  visibleDevices.value.forEach((device, index) => {
    const marginX = Math.min(118, Math.max(45, device.deviceName.length * 7 + 8, device.deviceCode.length * 4 + 8))
    const offset = offsets[index]!
    const visibleIndex = slots.findIndex(([column, row]) => {
      const x = w / 2 + column * stepX + offset.x
      const y = h / 2 + row * stepY + (Math.abs(column) % 2 ? 30 : -30) + offset.y
      return x >= marginX && x <= w - marginX && y >= 90 && y <= h - 90
    })
    if (visibleIndex < 0) outside.push(index)
    else assigned[index] = slots.splice(visibleIndex, 1)[0]!
  })
  outside.forEach(index => { assigned[index] = slots.shift()! })
  return visibleDevices.value.map((device, index) => {
    const [column, row] = assigned[index]!
    const dx = column * stepX + offsets[index]!.x
    const dy = row * stepY + (Math.abs(column) % 2 ? 30 : -30) + offsets[index]!.y
    const angle = Math.atan2(dy, dx)
    const moved = deviceOffsets[device.id]
    const deviceX = w / 2 + dx + (moved?.x ?? 0)
    const deviceY = h / 2 + dy + (moved?.y ?? 0)
    const fan = Math.min(0.92, (Math.PI * 2 / count) * 0.82)
    const cat = (index % 5) + 1
    const group = `device:${device.id}`
    const models = device.thingModels.map((model, modelIndex) => {
      const ratio = (modelIndex + 1) / (device.thingModels.length + 1) - 0.5
      const modelAngle = angle + fan * ratio
      const distance = wide ? 145 : 120
      const modelX = deviceX + Math.cos(modelAngle) * distance
      const modelY = deviceY + Math.sin(modelAngle) * distance
      return {
        model,
        angle: modelAngle,
        x: modelX,
        y: modelY,
      }
    })
    return {
      device,
      index,
      angle,
      cat,
      group,
      x: deviceX,
      y: deviceY,
      models,
    }
  })
})
const canPan = computed(() => visibleDevices.value.length > 0 && !props.error)

const scene = computed(() => {
  const { w, h } = size.value
  const nodes: GraphNode[] = []
  const links: GraphLink[] = []
  if (!w || !h || props.error || !visibleDevices.value.length) return { nodes, links }

  if (selectedDevice.value) {
    const device = selectedDevice.value
    const cx = Math.min(150, w * 0.18)
    const cy = h / 2
    nodes.push({ id: 'device-root', x: cx, y: cy, size: 72, kind: 'core', icon: 'monitor', label: device.deviceName, sub: device.deviceCode, title: communicationLabel(device) ?? undefined, tone: communicationTone(device), float: true })
    const models = device.thingModels
    const columns = Math.max(1, Math.ceil(models.length / modelRowsPerColumn(h)))
    const rows = Math.ceil(models.length / columns)
    const gap = rows > 1 ? Math.min(modelRowGap, Math.max(0, (h - modelVerticalInset) / (rows - 1))) : 0
    const startY = cy - ((rows - 1) * gap) / 2
    const firstX = Math.min(w - 110, Math.max(cx + 170, w * 0.54))
    models.forEach((model, index) => {
      const col = Math.floor(index / rows)
      const row = index % rows
      const x = firstX + col * modelColumnGap
      const y = startY + row * gap
      const id = `model:${model.id}`
      nodes.push({ id, x, y, label: model.name, sub: `${model.code}${model.unit ? ` · ${model.unit}` : ''}`, kind: 'item', cat: (index % 5) + 1, from: models.length > modelRowsPerColumn(h) ? undefined : 'device-root', delay: 0.08 + index * 0.035 })
      links.push({ a: 'device-root', b: id, flow: device.status === 1 ? 'forward' : 'none', cat: (index % 5) + 1 })
    })
    return { nodes, links }
  }

  const cx = w / 2
  const cy = h / 2
  const totalModels = visibleDevices.value.reduce((total, device) => total + countModels(device), 0)
  nodes.push({ id: 'device-root', x: cx, y: cy, size: 78, kind: 'core', icon: 'grid', label: '设备中心', sub: `${visibleDevices.value.length} 台设备 · ${totalModels} 个物模型`, float: true, interactive: false })
  panorama.value.forEach(({ device, index, cat, group, x, y }) => {
    nodes.push({ id: group, x, y, size: 70, kind: 'hub', icon: 'monitor', label: device.deviceName, sub: device.deviceCode, title: communicationLabel(device) ?? undefined, count: countModels(device), cat, tone: communicationTone(device), tickAlpha: device.status === 1 && device.networkType === 'tcp' ? (device.communicationStatus === 3 ? 0.35 : 0.65) : undefined, from: visibleDevices.value.length > 6 ? undefined : 'device-root', delay: 0.08 + index * 0.035, float: true })
    links.push({ a: 'device-root', b: group, flow: device.status === 1 ? 'both' : 'none', cat })
  })
  return { nodes, links }
})

const network = computed<NetworkData | null>(() => {
  const { w, h } = size.value
  if (!w || !h || selectedDevice.value || props.error || !visibleDevices.value.length) return null
  const cx = w / 2
  const cy = h / 2
  const nodes: NetNode[] = []
  const links: NetLink[] = []
  panorama.value.forEach(({ device, cat, group, x, y, models }) => {
    nodes.push({ id: group, x, y, cat, group, tone: device.status === 1 ? undefined : 'off' })
    models.forEach(({ model, angle, x: modelX, y: modelY }) => {
      const modelId = `model:${device.id}:${model.id}`
      nodes.push({ id: modelId, x: modelX, y: modelY, cat, group, label: model.name, r: 2.1, depth: 2, angle, tone: device.status === 1 ? undefined : 'off' })
      links.push({ a: group, b: modelId, cat })
    })
  })
  return { nodes, links }
})

function select(node: GraphNode) {
  if (node.id === 'device-root' && selectedDevice.value) { selectedModelId.value = null; showData.value = true; return }
  if (node.id.startsWith('device:')) {
    modelPreview.dismiss()
    selectedId.value = Number(node.id.slice('device:'.length))
    graph.value?.resetView(false)
  }
  if (node.id.startsWith('model:')) {
    selectedModelId.value = Number(node.id.slice('model:'.length))
    modelPreview.dismiss()
    showData.value = true
  }
}
function back() { modelPreview.dismiss(); selectedId.value = null; selectedModelId.value = null; showData.value = false; graph.value?.resetView(false) }
function onHover(id: string | null) {
  hoverGroup.value = id?.startsWith('device:') ? id : null
  modelPreview.hover(id?.startsWith('model:') ? Number(id.slice('model:'.length)) : null)
}
function moveDevice(id: string, dx: number, dy: number) {
  const deviceId = Number(id.slice('device:'.length))
  const offset = deviceOffsets[deviceId] ?? { x: 0, y: 0 }
  deviceOffsets[deviceId] = { x: offset.x + dx, y: offset.y + dy }
}
</script>

<template>
  <div :class="['device-star-wrap', { 'is-focused': selectedDevice, 'is-data': selectedDevice && showData }]">
    <RelationGraph
      ref="graph"
      v-model:size="size"
      class="device-star-map"
      variant="stage"
      :pulse-interval-ms="selectedDevice ? 0 : 5000"
      :pannable="canPan"
      :draggable-nodes="!selectedDevice"
      label="设备与物模型关系星图"
      :active-id="pinnedModelId === null ? null : `model:${pinnedModelId}`"
      :nodes="scene.nodes"
      :links="scene.links"
      :network="network"
      :network-focus="hoverGroup"
      @select="select"
      @back="back"
      @hover="onHover"
      @node-drag="moveDevice"
    >
      <template #tl>
        <nav class="trace-crumbs m-float" aria-label="设备星图路径">
          <IconButton v-if="selectedDevice" name="chevronLeft" label="返回全部设备" small @click="back" />
          <button type="button" :class="['trace-crumb', { 'is-current': !selectedDevice }]" @click="back"><Icon name="monitor" :size="13" />设备中心</button>
          <template v-if="selectedDevice"><span class="trace-sep" aria-hidden="true">/</span><b class="trace-crumb is-current">{{ selectedDevice.deviceName }}</b></template>
        </nav>
      </template>
      <div v-if="error" class="device-star-empty">
        <Icon name="warning" :size="24" />
        <strong>关系数据暂不可用</strong>
        <span>{{ error }}</span>
      </div>
      <div v-else-if="!loading && !devices.length" class="device-star-empty">
        <Icon name="monitor" :size="24" />
        <strong>暂无设备</strong>
        <span>新增设备后，设备与物模型关系会显示在这里。</span>
      </div>
      <div v-else-if="!selectedDevice && !visibleDevices.length" class="device-star-empty">
        <Icon name="search" :size="24" />
        <strong>未找到匹配设备</strong>
        <span>请更换查询关键词。</span>
      </div>
      <p v-else-if="!selectedDevice" class="device-star-hint">悬浮设备查看物模型名称 · 点击设备展开<span v-if="canPan"> · 拖动画布查看周围设备</span></p>
      <p v-else-if="!selectedDevice.thingModels.length" class="device-star-hint">该设备尚未配置物模型</p>
      <p v-else-if="canPan" class="device-star-hint">点击设备图标查看数据 · 拖动画布查看物模型</p>
      <label v-if="!selectedDevice && !error" class="device-star-search m-float">
        <span class="sr-only">查询设备</span>
        <TextInput v-model="query" icon="search" placeholder="设备名称 / 状态 / 通信状态 / 编码" clearable />
      </label>
      <aside v-if="selectedDevice && hoveredModel" ref="modelHoverCard" :class="['model-hover-card', 'm-float', { 'is-pinned': pinnedModelId !== null }]" role="tooltip" :style="modelHoverPosition ? { left: `${modelHoverPosition.left}px`, top: `${modelHoverPosition.top}px` } : { visibility: 'hidden' }">
        <strong>{{ hoveredModel.name }}</strong>
        <dl>
          <div><dt>编码</dt><dd>{{ hoveredModel.code }}</dd></div>
          <div><dt>数据类型</dt><dd>{{ hoveredModel.dataType === 'struct' ? '结构体' : '数字' }}</dd></div>
          <div><dt>来源</dt><dd>{{ hoveredModel.sourceType === 'report' ? '设备上报' : hoveredModel.sourceType === 'calculated' ? '计算值' : '固定值' }}</dd></div>
          <div><dt>单位</dt><dd>{{ hoveredModel.unit || '无' }}</dd></div>
        </dl>
        <p v-if="hoveredModel.sourceType === 'calculated' && hoveredModel.formula" class="model-hover-formula" :title="hoveredModel.formula">
          公式 {{ hoveredModel.formula }}
        </p>
        <div v-if="hoveredModelChildren.length" class="model-hover-children">
          <span class="model-hover-children-title">子项结构 <b>{{ hoveredModelChildren.length }}</b></span>
          <div v-for="child in hoveredModelChildren" :key="child.id" class="model-hover-child" :style="{ paddingLeft: `${child.depth * 12}px` }">
            <span><i :class="['model-type-dot', child.dataType === 'struct' ? 'is-struct' : '']" />{{ child.name }}</span>
            <code>{{ child.code }}</code>
            <small>{{ child.dataType === 'struct' ? '结构体' : child.unit || '数字' }}</small>
          </div>
        </div>
      </aside>
    </RelationGraph>
    <DeviceDataPanel v-if="selectedDevice && showData" :device="selectedDevice" :model-id="selectedModelId" @close="showData = false; selectedModelId = null" />
    <aside v-else-if="selectedDevice" class="device-detail-panel m-surface" aria-label="设备详情">
      <header class="device-detail-head">
        <div class="device-detail-icon"><Icon name="monitor" :size="17" /></div>
        <div class="device-detail-title"><strong>{{ selectedDevice.deviceName }}</strong><span>{{ selectedDevice.deviceCode }}</span></div>
        <StatusTag :status="selectedDevice.status" />
      </header>
      <div v-if="editing" class="device-detail-fields">
        <Field label="设备编号" required><TextInput v-model="form.deviceCode" :maxlength="64" /></Field>
        <Field label="设备名称" required><TextInput v-model="form.deviceName" :maxlength="100" /></Field>
        <Field label="设备类型" required><TextInput v-model="form.category" :maxlength="64" /></Field>
        <Field label="网络组件" required><Select v-model="form.networkId" :options="networkSelectOptions" placeholder="请选择网络组件" /></Field>
        <Field label="型号"><TextInput v-model="form.model" :maxlength="100" /></Field>
        <Field label="生产厂商"><TextInput v-model="form.manufacturer" :maxlength="100" /></Field>
        <Field label="出厂序列号"><TextInput v-model="form.serialNumber" :maxlength="100" /></Field>
        <Field label="安装位置"><TextInput v-model="form.location" :maxlength="200" /></Field>
        <Field label="安装日期"><TextInput v-model="form.installDate" type="date" /></Field>
        <Field label="设备状态" group><Switch :model-value="form.status === 1" :label="form.status === 1 ? '正常' : '停用'" @update:model-value="form.status = $event ? 1 : 0" /></Field>
        <Field label="备注" class="device-detail-remark"><TextInput v-model="form.remark" multiline :rows="2" :maxlength="500" /></Field>
      </div>
      <dl v-else class="device-detail-values">
        <div><dt>设备类型</dt><dd>{{ selectedDevice.category }}</dd></div>
        <div><dt>网络组件</dt><dd>{{ selectedDevice.networkName || '未关联' }}</dd></div>
        <div v-if="selectedDevice.status === 1 && selectedDevice.networkType === 'tcp'"><dt>通信状态</dt><dd><CommunicationStatusTag :status="selectedDevice.communicationStatus" /></dd></div>
        <div><dt>型号</dt><dd>{{ selectedDevice.model || '—' }}</dd></div>
        <div><dt>生产厂商</dt><dd>{{ selectedDevice.manufacturer || '—' }}</dd></div>
        <div><dt>出厂序列号</dt><dd>{{ selectedDevice.serialNumber || '—' }}</dd></div>
        <div><dt>安装位置</dt><dd>{{ selectedDevice.location || '—' }}</dd></div>
        <div><dt>安装日期</dt><dd>{{ selectedDevice.installDate || '—' }}</dd></div>
        <div><dt>物模型</dt><dd>{{ selectedDevice.thingModels.length }} 项</dd></div>
        <div class="is-block"><dt>备注</dt><dd>{{ selectedDevice.remark || '—' }}</dd></div>
      </dl>
      <div class="device-detail-actions">
        <Button v-if="editing" variant="ghost" size="sm" icon="x" :disabled="saving" @click="cancelEdit">取消</Button>
        <PermissionButton perm="data:device:edit" variant="primary" size="sm" :icon="editing ? 'check' : 'edit'" :loading="saving" :disabled="editing && (!form.deviceCode.trim() || !form.deviceName.trim() || !form.category.trim() || !form.networkId)" @click="editing ? saveEdit() : beginEdit()">{{ editing ? '保存' : '编辑' }}</PermissionButton>
        <PermissionButton perm="data:device:remove" variant="danger" size="sm" icon="trash" :disabled="saving" @click="emit('remove', selectedDevice!)">删除</PermissionButton>
        <PermissionButton perm="data:device:thing-model:config" variant="secondary" size="sm" icon="layers" :disabled="saving" @click="emit('configure', selectedDevice!)">配置物模型</PermissionButton>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.device-star-wrap { display:grid; min-width:0; min-height:0; height:var(--stage-h); }
.device-star-wrap.is-focused { grid-template-columns:minmax(0,1fr) 340px; align-items:stretch; gap:14px; }
.device-star-wrap.is-data { grid-template-columns:minmax(0,1fr) minmax(0,1fr); }
.device-star-map { height:100%; min-height:0; }
.device-star-map :deep(.rg-node.is-hub) { touch-action: none; }
.device-star-map :deep(.rg.is-stage .rg-node.is-core .rg-dot) {
  display: grid;
  position: absolute;
  left: 50%;
  top: calc(var(--size, 96px) / -2 - 26px);
  width: 30px;
  height: 30px;
  transform: translate(-50%, -50%);
  border: 1px solid color-mix(in srgb, var(--ink) 20%, transparent);
  border-radius: 50%;
  background: color-mix(in srgb, var(--surface-solid) 64%, transparent);
  color: var(--ink);
}
.device-star-map :deep(.rg-node.tone-neutral) { --cat-ink: var(--ink-soft); }
.device-detail-panel { display:flex; flex-direction:column; min-width:0; min-height:0; overflow-y:auto; padding:16px; border-radius:var(--r-md); }
.device-detail-head { display:flex; align-items:center; gap:10px; padding-bottom:14px; border-bottom:1px solid var(--line); }
.device-detail-icon { display:grid; place-items:center; flex:none; width:34px; height:34px; border-radius:var(--r-sm); background:var(--blue-soft); color:var(--blue); }
.device-detail-title { display:flex; flex:1; flex-direction:column; gap:3px; min-width:0; }
.device-detail-title strong { overflow:hidden; color:var(--ink); font-size:14px; text-overflow:ellipsis; white-space:nowrap; }
.device-detail-title span { color:var(--ink-soft); font:11px var(--font-mono); }
.device-detail-values { display:grid; grid-template-columns:1fr 1fr; gap:0 14px; margin:4px 0 16px; }
.device-detail-values div { min-width:0; padding:10px 0; border-bottom:1px solid var(--line); }
.device-detail-values .is-block { grid-column:1/-1; }
.device-detail-values dt { margin-bottom:5px; color:var(--ink-faint); font-size:11px; }
.device-detail-values dd { overflow-wrap:anywhere; margin:0; color:var(--ink); font-size:12px; line-height:1.5; }
.device-detail-fields { display:grid; grid-template-columns:1fr 1fr; align-content:start; gap:10px 12px; padding:14px 0; }
.device-detail-fields :deep(.field) { min-width:0; }
.device-detail-fields :deep(.field-label) { font-size:11px; }
.device-detail-fields :deep(.input-shell) { min-height:34px; }
.device-detail-remark { grid-column:1/-1; }
.device-detail-actions { display:flex; flex-wrap:wrap; justify-content:flex-end; gap:7px; margin-top:auto; padding-top:14px; border-top:1px solid var(--line); }
.model-hover-card { position:absolute; z-index:8; width:min(260px, calc(100% - 32px)); padding:13px 15px; border:1px solid var(--line-strong); border-radius:var(--r-md); color:var(--ink); pointer-events:none; }
.model-hover-card.is-pinned { pointer-events:auto; }
.model-hover-card > strong { display:block; padding-bottom:9px; border-bottom:1px solid var(--line); font-size:13px; }
.model-hover-card dl { display:grid; grid-template-columns:1fr 1fr; gap:7px 12px; margin:10px 0 0; }
.model-hover-card dl div { min-width:0; }
.model-hover-card dt { margin-bottom:2px; color:var(--ink-faint); font-size:10px; }
.model-hover-card dd { overflow:hidden; margin:0; color:var(--ink); font-size:11px; text-overflow:ellipsis; white-space:nowrap; }
.model-hover-formula { overflow:hidden; margin:9px 0 0; color:var(--blue); font:10px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.model-hover-children { display:grid; gap:5px; margin-top:10px; padding-top:9px; border-top:1px solid var(--line); }
.model-hover-children-title { display:flex; align-items:center; justify-content:space-between; color:var(--ink-soft); font-size:10px; }
.model-hover-children-title b { color:var(--blue); font:11px var(--font-mono); }
.model-hover-child { display:grid; grid-template-columns:minmax(0,1fr) auto auto; align-items:center; gap:8px; min-width:0; color:var(--ink); font-size:10px; }
.model-hover-child > span { display:flex; align-items:center; gap:5px; min-width:0; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.model-hover-child code { color:var(--ink-soft); font:10px var(--font-mono); }
.model-hover-child small { color:var(--ink-faint); font-size:10px; }
.model-type-dot { width:5px; height:5px; flex:none; border-radius:50%; background:var(--blue); }
.model-type-dot.is-struct { background:var(--lime); }
.device-star-hint { position:absolute; left:16px; bottom:20px; width:max-content; max-width:calc(100% - 32px); margin:0; color:var(--ink-soft); font-size:12px; line-height:1.4; text-align:left; pointer-events:none; z-index:1; }
.device-star-wrap:not(.is-focused) .device-star-hint { bottom:72px; }
.device-star-search { position:absolute; z-index:6; left:16px; bottom:16px; width:min(420px,calc(100% - 32px)); padding:5px; border-radius:var(--r-sm); }
.device-star-search :deep(.input-shell) { width:100%; }
.device-star-empty { position:absolute; inset:0; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:10px; color:var(--ink-soft); text-align:center; pointer-events:none; }
.device-star-empty strong { color:var(--ink); font-size:14px; }
.device-star-empty span { font-size:12px; }
@media (max-width:900px) {
  .device-star-wrap.is-focused { grid-template-columns:minmax(0,1fr); grid-template-rows:minmax(0,1fr) minmax(0,1fr); }
}
</style>
