<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import Highcharts from 'highcharts'
import { deviceApi, type DeviceThingModelChild, type DeviceThingModelGraphNode } from '@/api'
import { Button, Segmented } from '@/components/ui'
import { toastError } from '@/composables/toast'
import { formatByStep } from '@/utils/precision'

const props = defineProps<{ device: DeviceThingModelGraphNode; modelId?: number | null }>()
const emit = defineEmits<{ close: [] }>()
const tab = ref<'real' | 'history'>('real')
const values = ref<Record<string, { value: number; time: number }>>({})
const loading = ref(false)
const error = ref(false)
const historyLoading = ref(false)
const historyError = ref(false)
const historyPoints = ref<Array<{ code: string; value: number; time: number }>>([])
const selectedCode = ref<string | null>(null)
const chartElement = ref<HTMLElement | null>(null)
const endTime = ref(Date.now())
const startTime = ref(endTime.value - 24 * 60 * 60 * 1000)
let request = 0
let historyRequest = 0
let chart: Highcharts.Chart | null = null
const models = computed(() => {
  const result: Array<{ id: number; name: string; code: string; sensorCode: string; dataType: 'number' | 'struct'; sourceType: 'report' | 'fixed' | 'calculated'; formula: string | null; unit: string | null; stepValue: number | null }> = []
  function add(node: DeviceThingModelChild, prefix = '') {
    const sensorCode = prefix ? `${prefix}_${node.code}` : node.code
    result.push({ ...node, sensorCode })
    node.children?.forEach(child => add(child, sensorCode))
  }
  props.device.thingModels.filter(model => props.modelId == null || model.id === props.modelId).forEach(model => {
    add({ ...model, children: model.children?.[0]?.children ?? [] })
  })
  return result
})
const numericModels = computed(() => models.value.filter(model => model.dataType === 'number'))
const hasVisibleHistory = computed(() => historyPoints.value.some(point => numericModels.value.some(model =>
  model.sensorCode === point.code && (!selectedCode.value || selectedCode.value === point.code))))
const colors = ['--cat-1-ink', '--cat-2-ink', '--cat-3-ink', '--cat-4-ink', '--cat-5-ink']
const dateInput = (time: number) => {
  const date = new Date(time - new Date(time).getTimezoneOffset() * 60_000)
  return date.toISOString().slice(0, 16)
}
const startInput = computed({ get: () => dateInput(startTime.value), set: (value: string) => { startTime.value = new Date(value).getTime() } })
const endInput = computed({ get: () => dateInput(endTime.value), set: (value: string) => { endTime.value = new Date(value).getTime() } })

function drawChart() {
  chart?.destroy()
  chart = null
  if (!chartElement.value || !historyPoints.value.length) return
  const styles = getComputedStyle(chartElement.value)
  const ink = styles.getPropertyValue('--ink-soft').trim()
  const line = styles.getPropertyValue('--line-strong').trim()
  const surface = styles.getPropertyValue('--surface-solid').trim()
  const series = numericModels.value.filter(model => !selectedCode.value || model.sensorCode === selectedCode.value)
    .map((model, index) => ({
      type: 'line' as const,
      name: `${model.name}${model.unit ? ` (${model.unit})` : ''}`,
      color: styles.getPropertyValue(colors[index % colors.length]!).trim(),
      data: historyPoints.value.filter(point => point.code === model.sensorCode)
        .map(point => [point.time, point.value] as [number, number]).sort((a, b) => a[0] - b[0]),
    })).filter(item => item.data.length)
  chart = Highcharts.chart(chartElement.value, {
    chart: { backgroundColor: 'transparent', height: 420, spacing: [18, 12, 12, 6], style: { fontFamily: 'inherit' } },
    title: { text: undefined }, credits: { enabled: false },
    xAxis: { type: 'datetime', title: { text: undefined }, labels: { style: { color: ink } }, lineColor: line, tickColor: line },
    yAxis: { title: { text: undefined }, labels: { style: { color: ink } }, gridLineColor: line, gridLineDashStyle: 'Dash' },
    tooltip: { shared: true, xDateFormat: '%Y-%m-%d %H:%M:%S', backgroundColor: surface, style: { color: ink } },
    plotOptions: { line: { marker: { enabled: false }, lineWidth: 2 } },
    legend: { enabled: series.length > 1, itemStyle: { color: ink } }, series,
  })
}

async function loadHistory() {
  const current = ++historyRequest
  historyError.value = false
  historyPoints.value = []
  chart?.destroy(); chart = null
  if (!Number.isFinite(startTime.value) || !Number.isFinite(endTime.value) || endTime.value <= startTime.value) {
    historyError.value = true
    return
  }
  historyLoading.value = true
  try {
    const sensorCode = selectedCode.value ?? (props.modelId != null && numericModels.value.length === 1 ? numericModels.value[0]!.sensorCode : undefined)
    const points = await deviceApi.history(props.device.id, startTime.value, endTime.value, sensorCode)
    if (current !== historyRequest) return
    historyPoints.value = points
    historyLoading.value = false
    await nextTick()
    if (current === historyRequest && tab.value === 'history') drawChart()
  } catch (cause) {
    if (current === historyRequest) { historyError.value = true; toastError(cause, '历史数据加载失败') }
  } finally {
    if (current === historyRequest) historyLoading.value = false
  }
}

function openHistory(code: string) { selectedCode.value = code; tab.value = 'history' }
function showAllHistory() { selectedCode.value = null; void loadHistory() }

async function refresh() {
  const current = ++request
  loading.value = true
  error.value = false
  values.value = {}
  try {
    const result = await deviceApi.realTimeData(props.device.id)
    if (current === request) values.value = result
  } catch (cause) {
    if (current === request) {
      error.value = true
      toastError(cause, '实时数据加载失败')
    }
  } finally {
    if (current === request) loading.value = false
  }
}

watch(() => props.device.id, () => {
  ++historyRequest; chart?.destroy(); chart = null
  values.value = {}; historyPoints.value = []; selectedCode.value = null
  if (tab.value === 'real') void refresh()
  else tab.value = 'real'
}, { immediate: true })
watch(() => props.modelId, () => {
  selectedCode.value = null
  if (tab.value === 'history') void loadHistory()
})
watch(tab, value => {
  if (value === 'history') void loadHistory()
  else { ++historyRequest; historyLoading.value = false; chart?.destroy(); chart = null; void refresh() }
})
onBeforeUnmount(() => { ++historyRequest; chart?.destroy() })
</script>

<template>
  <section class="device-data-panel m-surface" :aria-label="`${device.deviceName}数据`">
    <header class="device-data-head">
      <div><strong>{{ device.deviceName }}<template v-if="modelId != null"> · {{ device.thingModels.find(model => model.id === modelId)?.name }}</template></strong><span>{{ device.deviceCode }}</span></div>
      <Button icon="x" variant="ghost" size="sm" aria-label="关闭数据栏" @click="emit('close')" />
    </header>
    <div class="device-data-toolbar">
      <Segmented v-model="tab" label="数据视图" :options="[{ label: '实时数据', value: 'real' }, { label: '历史数据', value: 'history' }]" />
      <Button v-if="tab === 'real'" icon="refresh" variant="ghost" size="sm" :disabled="loading" @click="refresh">刷新</Button>
    </div>
    <template v-if="tab === 'real'">
      <p v-if="error" class="device-data-message">数据加载失败，请刷新重试。</p>
      <p v-else-if="!models.length" class="device-data-message">该设备尚未配置物模型。</p>
      <div v-else class="device-data-grid">
        <button v-for="(model, index) in models" :key="model.id" type="button" :disabled="model.dataType === 'struct'" :class="['device-data-tile', `cat-${index % 5 + 1}`]" :aria-label="`${model.name}，查看历史过程线`" @click="openHistory(model.sensorCode)">
          <strong>{{ model.name }}</strong>
          <code>{{ model.code }}</code>
          <div class="device-data-value">{{ model.dataType === 'struct' ? '—' : loading ? '加载中' : formatByStep(values[model.sensorCode]?.value, model.stepValue) }} <small>{{ model.unit || '' }}</small></div>
          <time v-if="model.dataType !== 'struct' && values[model.sensorCode] && !loading" :datetime="new Date(values[model.sensorCode]!.time).toISOString()">{{ new Date(values[model.sensorCode]!.time).toLocaleString('zh-CN', { hour12: false }) }}</time>
          <span v-else class="device-data-time">{{ model.dataType === 'struct' ? '结构节点' : loading ? '正在查询' : '暂无上报数据' }}</span>
          <span class="device-data-type">{{ model.dataType === 'struct' ? '结构体' : '数字' }} · {{ model.sourceType === 'fixed' ? '固定值' : model.sourceType === 'calculated' ? '计算值' : '设备上报' }} · 单位 {{ model.unit || '无' }}</span>
          <span v-if="model.sourceType === 'calculated' && model.formula" class="device-data-formula" :title="model.formula">公式 {{ model.formula }}</span>
        </button>
      </div>
    </template>
    <div v-else class="device-history">
      <div class="device-history-controls">
        <label>开始时间<input v-model="startInput" type="datetime-local" /></label>
        <label>结束时间<input v-model="endInput" type="datetime-local" /></label>
        <Button icon="search" size="sm" @click="loadHistory">查询</Button>
      </div>
      <div v-if="selectedCode" class="device-history-focus">
        <strong>{{ numericModels.find(model => model.sensorCode === selectedCode)?.name ?? selectedCode }}</strong>
        <Button variant="ghost" size="sm" @click="showAllHistory">查看全部</Button>
      </div>
      <p v-if="historyLoading" class="device-data-message">正在查询历史数据</p>
      <p v-else-if="historyError" class="device-data-message">查询失败或时间范围无效，请检查起止时间后重试。</p>
      <p v-else-if="!numericModels.length" class="device-data-message">该设备尚未配置数值物模型。</p>
      <p v-else-if="!hasVisibleHistory" class="device-data-message">所选时间范围内暂无上报数据。</p>
      <div ref="chartElement" class="device-history-chart" :hidden="historyLoading || historyError || !hasVisibleHistory" />
    </div>
  </section>
</template>

<style scoped>
.device-data-panel { min-width:0; min-height:0; height:100%; overflow:auto; padding:16px; border-radius:var(--r-md); }
.device-data-head { display:flex; align-items:start; justify-content:space-between; gap:12px; padding-bottom:14px; border-bottom:1px solid var(--line); }
.device-data-head div { display:grid; gap:4px; min-width:0; }
.device-data-head strong { overflow-wrap:anywhere; color:var(--ink); font-size:14px; }
.device-data-head span { color:var(--ink-soft); font:11px var(--font-mono); }
.device-data-toolbar { display:flex; align-items:center; justify-content:space-between; gap:8px; margin:14px 0; }
.device-data-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(min(100%,180px),1fr)); gap:10px; }
.device-data-tile { position:relative; display:flex; flex-direction:column; gap:7px; min-width:0; min-height:150px; padding:15px 13px 13px; overflow:hidden; border:1px solid color-mix(in srgb,var(--cat-ink) 18%,var(--line)); border-radius:var(--r-sm); background:linear-gradient(155deg,color-mix(in srgb,var(--cat-bg) 38%,var(--surface-solid)),var(--surface-solid) 75%); text-align:left; font:inherit; cursor:pointer; transition:transform .22s ease,border-color .22s ease,box-shadow .22s ease; }
.device-data-tile:disabled { cursor:default; }
.device-data-tile:focus-visible { outline:2px solid var(--focus); outline-offset:2px; }
.device-data-tile::before { content:''; position:absolute; inset:0 0 auto; height:3px; background:var(--cat-ink); opacity:.68; transition:opacity .22s ease,height .22s ease; }
.device-data-tile:hover { transform:translateY(-3px); border-color:color-mix(in srgb,var(--cat-ink) 52%,var(--line)); box-shadow:var(--e2); }
.device-data-tile:hover::before { height:4px; opacity:1; }
.device-data-tile strong { overflow-wrap:anywhere; color:var(--ink); font-size:13px; }
.device-data-tile code { overflow-wrap:anywhere; color:var(--ink-soft); font:11px var(--font-mono); }
.device-data-value { margin-top:auto; color:var(--ink); font:24px var(--font-mono); overflow-wrap:anywhere; }
.device-data-value small { color:var(--ink-soft); font:12px var(--font-mono); }
.device-data-tile time,.device-data-time,.device-data-type { color:var(--ink-soft); font-size:11px; }
.device-data-type { color:var(--ink-faint); }
.device-data-formula { max-width:100%; overflow:hidden; color:var(--blue); font:10px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.device-data-message { margin:30px 0; color:var(--ink-soft); font-size:13px; text-align:center; }
.device-history-controls { display:flex; flex-wrap:wrap; align-items:end; gap:10px; margin:8px 0 16px; }
.device-history-controls label { display:grid; gap:5px; color:var(--ink-soft); font-size:11px; }
.device-history-controls input { max-width:190px; min-height:34px; padding:5px 8px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink); font:12px var(--font-mono); }
.device-history-focus { display:flex; align-items:center; justify-content:space-between; gap:8px; margin-bottom:8px; color:var(--ink); font-size:13px; }
.device-history-chart { min-width:0; width:100%; height:420px; }
@media (prefers-reduced-motion:reduce) { .device-data-tile,.device-data-tile::before { transition:none; } .device-data-tile:hover { transform:none; } }
</style>
