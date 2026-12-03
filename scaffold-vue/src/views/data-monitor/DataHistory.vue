<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Highcharts from 'highcharts'
import Icon from '@/components/Icon.vue'
import { deviceApi, type DeviceThingModelChild, type DeviceThingModelGraphNode } from '@/api'
import { Button, DataTable, PageHeader, Pagination, TextInput, type Column } from '@/components/ui'
import { toastError } from '@/composables/toast'
import { downloadCsv, type CsvColumn } from '@/utils/csv'

type Model = { code: string; name: string; unit: string | null }
type Point = { code: string; value: number; time: number }
type HistoryRow = { time: number; timeLabel: string; [code: string]: number | string }

const devices = ref<DeviceThingModelGraphNode[]>([])
const loadingDevices = ref(true)
const selectedDevice = ref<DeviceThingModelGraphNode | null>(null)
const selectedCode = ref<string | null>(null)
const expandedDevices = ref(new Set<number>())
const keyword = ref('')
const points = ref<Point[]>([])
const loading = ref(false)
const error = ref('')
const page = ref(1)
const pageSize = ref(20)
const chartElement = ref<HTMLElement | null>(null)
const tableDragging = ref(false)
const resultView = ref<'both' | 'table' | 'chart'>('both')
const endTime = ref(Date.now())
const startTime = ref(endTime.value - 7 * 24 * 60 * 60 * 1000)
let requestId = 0
let chart: Highcharts.Chart | null = null
let tableDrag: { element: HTMLElement; pointerId: number; startX: number; scrollLeft: number } | null = null

function startTableDrag(event: PointerEvent) {
  if (event.pointerType !== 'mouse' || event.button !== 0) return
  const element = (event.target as Element).closest<HTMLElement>('.table-wrap')
  if (!element || element.scrollWidth <= element.clientWidth) return
  tableDrag = { element, pointerId: event.pointerId, startX: event.clientX, scrollLeft: element.scrollLeft }
  element.setPointerCapture(event.pointerId)
  tableDragging.value = true
  event.preventDefault()
}

function moveTableDrag(event: PointerEvent) {
  if (!tableDrag || tableDrag.pointerId !== event.pointerId) return
  tableDrag.element.scrollLeft = tableDrag.scrollLeft - (event.clientX - tableDrag.startX)
}

function stopTableDrag(event: PointerEvent) {
  if (!tableDrag || tableDrag.pointerId !== event.pointerId) return
  if (tableDrag.element.hasPointerCapture(event.pointerId)) tableDrag.element.releasePointerCapture(event.pointerId)
  tableDrag = null
  tableDragging.value = false
}

function inputDate(time: number) {
  return new Date(time - new Date(time).getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}

function exportTime(time: number) {
  const d = new Date(time)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}
const startInput = computed({ get: () => inputDate(startTime.value), set: value => { startTime.value = new Date(value).getTime() } })
const endInput = computed({ get: () => inputDate(endTime.value), set: value => { endTime.value = new Date(value).getTime() } })

function resetTime() {
  endTime.value = Date.now()
  startTime.value = endTime.value - 7 * 24 * 60 * 60 * 1000
  error.value = ''
  void query()
}

function exportData() {
  if (!selectedDevice.value || !rows.value.length) return
  const columns: CsvColumn<HistoryRow>[] = [
    { title: '时间', value: row => exportTime(Number(row.time)) },
    ...visibleModels.value.map(model => ({
      title: `${model.name}${model.unit ? ` (${model.unit})` : ''}`,
      key: model.code,
      value: (row: HistoryRow) => row[model.code] ?? '',
    })),
  ]
  const date = new Date().toISOString().slice(0, 10)
  downloadCsv(`历史数据_${selectedDevice.value.deviceName}_${date}.csv`, columns, rows.value)
}

function modelsOf(device: DeviceThingModelGraphNode): Model[] {
  const result: Model[] = []
  function visit(node: DeviceThingModelChild, parent = '') {
    const code = parent ? `${parent}_${node.code}` : node.code
    if (node.dataType === 'number') result.push({ code, name: node.name, unit: node.unit })
    node.children?.forEach(child => visit(child, code))
  }
  device.thingModels.forEach(root => visit({ ...root, children: root.children?.[0]?.children ?? [] }))
  return result
}
const models = computed(() => selectedDevice.value ? modelsOf(selectedDevice.value) : [])
const visibleModels = computed(() => selectedCode.value ? models.value.filter(model => model.code === selectedCode.value) : models.value)
const filteredDevices = computed(() => devices.value.filter(device =>
  `${device.deviceName} ${device.deviceCode}`.toLowerCase().includes(keyword.value.trim().toLowerCase())))
const columns = computed<Column[]>(() => [
  { key: 'timeLabel', title: '时间', minWidth: 168 },
  ...visibleModels.value.map(model => ({ key: model.code, title: `${model.name}${model.unit ? ` (${model.unit})` : ''}`, minWidth: 110 })),
])
const rows = computed<HistoryRow[]>(() => {
  const byTime = new Map<number, HistoryRow>()
  const allowed = new Set(visibleModels.value.map(model => model.code))
  for (const point of points.value) {
    if (!allowed.has(point.code)) continue
    let row = byTime.get(point.time)
    if (!row) {
      row = { time: point.time, timeLabel: new Date(point.time).toLocaleString('zh-CN', { hour12: false }) }
      byTime.set(point.time, row)
    }
    row[point.code] = point.value
  }
  return [...byTime.values()].sort((a, b) => b.time - a.time)
})
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
watch(pageSize, () => { page.value = 1 })

async function drawChart() {
  await nextTick()
  chart?.destroy()
  chart = null
  if (!chartElement.value || !rows.value.length) return
  const style = getComputedStyle(chartElement.value)
  const ink = style.getPropertyValue('--ink-soft').trim()
  const line = style.getPropertyValue('--line-strong').trim()
  const colors = ['--cat-1-ink', '--cat-2-ink', '--cat-3-ink', '--cat-4-ink', '--cat-5-ink']
  const series = visibleModels.value.map((model, index) => ({
    type: 'line' as const,
    name: `${model.name}${model.unit ? ` (${model.unit})` : ''}`,
    color: style.getPropertyValue(colors[index % colors.length]!).trim(),
    data: points.value.filter(point => point.code === model.code)
      .map(point => [point.time, point.value] as [number, number]).sort((a, b) => a[0] - b[0]),
  })).filter(item => item.data.length)
  chart = Highcharts.chart(chartElement.value, {
    chart: { backgroundColor: 'transparent', height: null, style: { fontFamily: 'inherit' } },
    title: { text: undefined }, credits: { enabled: false },
    xAxis: { type: 'datetime', labels: { style: { color: ink } }, lineColor: line },
    yAxis: { title: { text: undefined }, labels: { style: { color: ink } }, gridLineColor: line },
    tooltip: { shared: true, xDateFormat: '%Y-%m-%d %H:%M:%S' },
    plotOptions: { line: { marker: { enabled: false }, lineWidth: 2 } },
    legend: { enabled: series.length > 1 }, series,
  })
}

function togglePanel(panel: 'table' | 'chart') {
  resultView.value = resultView.value === panel ? 'both' : panel
  if (resultView.value !== 'table') void nextTick(() => chart?.reflow())
}

async function query() {
  const id = ++requestId
  points.value = []
  chart?.destroy()
  chart = null
  page.value = 1
  error.value = ''
  if (!selectedDevice.value) return
  if (!Number.isFinite(startTime.value) || !Number.isFinite(endTime.value) || startTime.value <= 0 || endTime.value <= startTime.value) {
    error.value = '请设置有效的起止时间，结束时间须晚于开始时间。'
    return
  }
  loading.value = true
  try {
    const result = await deviceApi.history(selectedDevice.value.id, startTime.value, endTime.value, selectedCode.value ?? undefined)
    if (id !== requestId) return
    points.value = result
    await drawChart()
  } catch (cause) {
    if (id === requestId) { error.value = '历史数据加载失败，请重试。'; toastError(cause, '历史数据加载失败') }
  } finally {
    if (id === requestId) loading.value = false
  }
}

function select(device: DeviceThingModelGraphNode, code: string | null = null) {
  selectedDevice.value = device
  selectedCode.value = code
  void query()
}

function toggleDevice(deviceId: number) {
  const next = new Set(expandedDevices.value)
  if (next.has(deviceId)) next.delete(deviceId)
  else next.add(deviceId)
  expandedDevices.value = next
}

onMounted(async () => {
  try {
    devices.value = (await deviceApi.thingModelGraph()).filter(device => device.thingModels.length > 0)
    if (devices.value.length) select(devices.value[0]!)
  } catch (cause) { toastError(cause, '设备列表加载失败') }
  finally { loadingDevices.value = false }
})
onBeforeUnmount(() => { ++requestId; chart?.destroy() })
</script>

<template>
  <div class="page data-monitor-history">
    <PageHeader title="数据监测"  />
    <div class="history-layout">
      <aside class="history-devices m-surface" aria-label="设备与物模型">
        <div class="history-devices-head">
          <h2>设备与物模型</h2>
          <TextInput v-model="keyword" icon="search" placeholder="搜索设备名称或编号" clearable />
        </div>
        <div class="history-devices-list">
          <p v-if="loadingDevices" class="history-message">正在加载设备…</p>
          <p v-else-if="!filteredDevices.length" class="history-message">{{ keyword ? '没有匹配的设备' : '暂无已配置物模型的设备' }}</p>
          <div v-for="device in filteredDevices" :key="device.id" class="history-device">
            <div class="history-device-row">
              <button type="button" :class="['history-tree-item', 'is-device', selectedDevice?.id === device.id && !selectedCode && 'is-active']" @click="select(device)">
                <strong>{{ device.deviceName }}</strong><small>{{ device.deviceCode }}</small>
              </button>
              <button type="button" class="history-expand-button" :aria-label="expandedDevices.has(device.id) ? `收起${device.deviceName}的物模型` : `展开${device.deviceName}的物模型`" :aria-expanded="expandedDevices.has(device.id)" :aria-controls="`history-models-${device.id}`" @click="toggleDevice(device.id)">
                <Icon name="chevronRight" :size="15" class="history-device-arrow" :class="{ 'is-open': expandedDevices.has(device.id) }" />
              </button>
            </div>
            <div v-show="expandedDevices.has(device.id)" :id="`history-models-${device.id}`">
              <button v-for="model in modelsOf(device)" :key="model.code" type="button" :class="['history-tree-item', 'is-model', selectedDevice?.id === device.id && selectedCode === model.code && 'is-active']" @click="select(device, model.code)">
                {{ model.name }}<small>{{ model.code }}</small>
              </button>
            </div>
          </div>
        </div>
      </aside>
      <main class="history-content">
        <div class="history-controls search-form m-surface">
          <div class="history-current"><h2>{{ selectedDevice?.deviceName ?? '请选择设备' }}</h2><p>{{ selectedCode ? visibleModels[0]?.name : '全部物模型' }}</p></div>
          <div class="history-dates">
            <label>开始时间<input v-model="startInput" type="datetime-local" /></label>
            <label>结束时间<input v-model="endInput" type="datetime-local" /></label>
            <Button icon="search" :disabled="!selectedDevice || loading" @click="query">查询</Button>
            <Button icon="refresh" @click="resetTime">重置</Button>
            <Button icon="download" :disabled="!rows.length" @click="exportData">数据导出</Button>
          </div>
        </div>
        <p v-if="error" class="history-message" role="alert">{{ error }}</p>
        <div class="history-results" :class="`view-${resultView}`">
          <section v-show="resultView !== 'chart'" class="history-table" :class="{ 'is-dragging': tableDragging }" aria-label="历史数据表格" @pointerdown="startTableDrag" @pointermove="moveTableDrag" @pointerup="stopTableDrag" @pointercancel="stopTableDrag">
            <div class="history-panel-head"><h3>历史数据 <span>{{ rows.length }} 个时间点</span></h3><button type="button" class="history-panel-toggle" :aria-label="resultView === 'table' ? '恢复双栏' : '展开历史数据'" :title="resultView === 'table' ? '恢复双栏' : '展开历史数据'" @click="togglePanel('table')"><Icon :name="resultView === 'table' ? 'chevronLeft' : 'chevronRight'" :size="16" /></button></div>
            <DataTable :columns="columns" :data="pagedRows" row-key="time" :loading="loading" :empty-text="models.length ? '所选时间范围内暂无数据' : '该设备尚未配置数值物模型'">
              <template v-for="model in visibleModels" :key="model.code" #[`cell-${model.code}`]="{ row }">{{ row[model.code] ?? '-' }}</template>
            </DataTable>
            <Pagination v-model:page="page" v-model:page-size="pageSize" :total="rows.length" />
          </section>
          <section v-show="resultView !== 'table'" class="history-chart" aria-label="历史趋势图">
            <div class="history-panel-head"><h3>历史趋势</h3><button type="button" class="history-panel-toggle" :aria-label="resultView === 'chart' ? '恢复双栏' : '展开历史趋势'" :title="resultView === 'chart' ? '恢复双栏' : '展开历史趋势'" @click="togglePanel('chart')"><Icon :name="resultView === 'chart' ? 'chevronRight' : 'chevronLeft'" :size="16" /></button></div>
            <p v-if="!rows.length" class="history-message">{{ loading ? '正在查询历史数据…' : '所选时间范围内暂无数据' }}</p>
            <div ref="chartElement" class="history-chart-canvas" />
          </section>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.data-monitor-history { display:flex; flex-direction:column; gap:16px; }
.data-monitor-history :deep(.page-head) { margin-bottom:4px; }
.data-monitor-history :global(.content:has(.data-monitor-history)) { scrollbar-width:none; }
.data-monitor-history :global(.content:has(.data-monitor-history)::-webkit-scrollbar) { display:none; }
.history-layout { display:grid; grid-template-columns:240px minmax(0,1fr); gap:18px; align-items:stretch; }
.history-devices { display:flex; flex-direction:column; min-width:0; height:700px; padding:20px 18px; border-radius:var(--r-lg); }
.history-devices-head { flex:none; padding-bottom:12px; border-bottom:1px solid var(--line); }
.history-devices-list { flex:1; min-height:0; overflow:auto; scrollbar-width:none; }
.history-devices-list::-webkit-scrollbar,.history-table :deep(.table-wrap)::-webkit-scrollbar { display:none; }
.history-devices h2 { margin:0 6px 14px; color:var(--ink); font-size:15px; }
.history-device { margin-top:12px; padding-top:8px; border-top:1px solid var(--line); }
.history-tree-item { display:flex; width:100%; min-width:0; flex-direction:column; align-items:flex-start; gap:3px; padding:9px 10px; border:0; border-radius:var(--r-xs); background:transparent; color:var(--ink); text-align:left; font:inherit; font-size:13px; cursor:pointer; overflow-wrap:anywhere; }
.history-tree-item:hover,.history-tree-item.is-active { background:var(--blue-soft); }
.history-tree-item.is-active { color:var(--blue); }
.history-device-row { display:flex; align-items:center; }
.history-tree-item.is-device { flex:1; width:auto; }
.history-expand-button { display:grid; place-items:center; flex:none; width:30px; height:36px; border:0; border-radius:var(--r-xs); background:transparent; color:var(--ink-muted); cursor:pointer; }
.history-expand-button:hover { background:var(--blue-soft); color:var(--blue); }
.history-expand-button:focus-visible { outline:2px solid var(--focus); outline-offset:2px; }
.history-device-arrow { transition:transform .18s ease; }
.history-device-arrow.is-open { transform:rotate(90deg); }
.history-tree-item.is-model { padding-left:24px; font-size:12px; }
.history-tree-item small { color:var(--ink-soft); font:11px var(--font-mono); overflow-wrap:anywhere; }
.history-tree-item:focus-visible { outline:2px solid var(--focus); outline-offset:2px; }
.history-content { display:flex; flex-direction:column; gap:16px; min-width:0; height:700px; }
.history-controls { display:flex; align-items:end; justify-content:space-between; flex-wrap:wrap; gap:16px; }
.history-current h2 { margin:0; color:var(--ink); font-size:16px; }
.history-current p { margin:4px 0 0; color:var(--ink-soft); font-size:12px; }
.history-dates { display:flex; align-items:end; flex-wrap:wrap; gap:10px; }
.history-dates label { display:grid; gap:5px; color:var(--ink-soft); font-size:12px; }
.history-dates input { min-height:36px; padding:5px 8px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink); font:12px var(--font-mono); }
.history-results { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1fr); gap:18px; flex:1; min-height:0; }
.history-results.view-table,.history-results.view-chart { grid-template-columns:minmax(0,1fr); }
.history-table,.history-chart { display:flex; flex-direction:column; min-width:0; min-height:0; padding:16px; border:1px solid var(--line); border-radius:var(--r-lg); background:var(--surface); }
.history-table :deep(.table-wrap) { flex:1; min-height:0; overflow:auto; scrollbar-width:none; }
.history-table :deep(.table-wrap) { cursor:grab; }
.history-table.is-dragging :deep(.table-wrap) { cursor:grabbing; user-select:none; }
.history-table :deep(.pager) { flex:none; }
.history-chart { background:var(--surface-solid); }
.history-panel-head { display:flex; align-items:center; justify-content:space-between; gap:12px; margin-bottom:12px; }
.history-panel-toggle { display:grid; place-items:center; flex:none; width:30px; height:30px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink-muted); cursor:pointer; }
.history-panel-toggle:hover { color:var(--blue); background:var(--blue-soft); }
.history-panel-toggle:focus-visible { outline:2px solid var(--focus); outline-offset:2px; }
.history-results h3 { margin:0; color:var(--ink); font-size:14px; }
.history-results h3 span { margin-left:8px; color:var(--ink-soft); font-size:12px; font-weight:400; }
.history-chart-canvas { flex:1; min-height:0; width:100%; background:var(--surface-solid); }
.history-message { padding:24px 8px; color:var(--ink-soft); font-size:13px; text-align:center; }
@media (max-width:1250px) { .history-layout { grid-template-columns:220px minmax(0,1fr); } .history-content { height:auto; } .history-results { grid-template-columns:minmax(0,1fr); } .history-table,.history-chart { height:700px; } }
@media (max-width:760px) { .history-layout { grid-template-columns:minmax(0,1fr); } .history-results { gap:12px; } }
@media (prefers-reduced-motion:reduce) { .history-device-arrow { transition:none; } }
</style>
