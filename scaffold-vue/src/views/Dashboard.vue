<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import SectionLabel from '@/components/ui/SectionLabel.vue'
import Odometer from '@/components/ui/Odometer.vue'
import TickRing from '@/components/charts/TickRing.vue'
import TrendChart from '@/components/charts/TrendChart.vue'
import ThingModel3dCard from '@/components/business/ThingModel3dCard.vue'
import { deviceApi, portalApi, type DashboardSummary, type WorkbenchRow } from '@/api'
import { currentUser, navGroups, pathOf } from '@/composables/auth'
import { menuClickCounts, recordMenuClick } from '@/composables/menuUsage'
import { toastError } from '@/composables/toast'
import { useDeviceStatus } from '@/composables/deviceStatus'

const STATE_TEXT = { ok: '正常', warn: '预警', bad: '报警', off: '未连接' } as const
const router = useRouter()
const summary = ref<DashboardSummary | null>(null)
const rows = ref<WorkbenchRow[]>([])
const loading = ref(false)
const selected = ref(0)
const trendValues = ref<number[]>([])
const trendLabels = ref<string[]>([])
const trendLimit = ref<number[]>([])
const now = ref(new Date())
let clockTimer: ReturnType<typeof setInterval> | null = null
let requestSeq = 0

const overview = computed(() => summary.value?.deviceOverview)
const categories = computed(() => summary.value?.deviceCategories ?? [])
const thingModels = computed(() => (summary.value?.topThingModels ?? []).slice(0, 4))
const connectedRate = computed(() => overview.value?.total ? Math.round(overview.value.connected / overview.value.total * 100) : 0)
const current = computed(() => rows.value[selected.value] ?? null)
const attention = computed(() => rows.value.filter(row => row.field.state === 'bad' || row.field.state === 'warn').slice(0, 3))
const attributes = computed(() => {
  const row = current.value
  if (!row) return []
  const own = rows.value.filter(item => item.deviceId === row.deviceId)
  const ordered = [row, ...own.filter(item => item !== row)]
  return ordered.slice(0, 4).map(item => ({
    label: item.field.name,
    value: item.field.value === null ? '—' : String(item.field.value),
    unit: item.field.unit,
    state: item.field.state,
  }))
})
const greeting = computed(() => {
  const hour = now.value.getHours()
  return hour < 6 ? '夜深了' : hour < 12 ? '上午好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'
})
const dateText = computed(() => new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' }).format(now.value))
const timeText = computed(() => new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false }).format(now.value))
const shortcuts = computed(() => navGroups.value
  .filter(group => !group.single)
  .flatMap(group => group.items.map(item => ({ ...item, group: group.label })))
  .filter(item => !/^\/(data-monitor|system)(\/|$)/.test(item.path))
  .sort((a, b) => (menuClickCounts.value[b.path] ?? 0) - (menuClickCounts.value[a.path] ?? 0))
  .slice(0, 4))
const devicePath = computed(() => pathOf('data-monitor/device/index'))
const thingModelPath = computed(() => pathOf('data-monitor/thing-model/index'))
const historyPath = computed(() => pathOf('data-monitor/history/index'))

function timeOf(stamp: number | null) {
  if (!stamp) return '—'
  return new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date(stamp))
}
function rangeOf(row: WorkbenchRow) {
  const min = row.field.minValue
  const max = row.field.maxValue
  if (min === null && max === null) return '未配置'
  if (min === null) return `≤ ${max}`
  if (max === null) return `≥ ${min}`
  return `${min} ~ ${max}${row.field.unit ? ` ${row.field.unit}` : ''}`
}
function select(index: number) {
  selected.value = index
  requestSeq += 1
  void loadTrend()
}

async function loadTrend() {
  const row = current.value
  const request = requestSeq
  if (!row) {
    trendValues.value = []
    trendLabels.value = []
    trendLimit.value = []
    return
  }
  const end = Date.now()
  try {
    const points = await deviceApi.history(row.deviceId, end - 24 * 3600 * 1000, end, row.field.code)
    if (request !== requestSeq) return
    trendValues.value = points.map(point => Number(point.value))
    trendLabels.value = points.map(point => timeOf(point.time))
    trendLimit.value = row.field.maxValue === null ? [] : points.map(() => row.field.maxValue as number)
  } catch (error) {
    if (request === requestSeq) toastError(error, '测点趋势加载失败')
  }
}

async function load() {
  const request = ++requestSeq
  loading.value = true
  try {
    const [overviewResult, readings] = await Promise.all([
      portalApi.dashboard.summary(),
      portalApi.dashboard.measurements(),
    ])
    if (request !== requestSeq) return
    summary.value = overviewResult
    rows.value = readings.rows
    if (selected.value >= rows.value.length) selected.value = 0
    await loadTrend()
  } catch (error) {
    if (request === requestSeq) {
      rows.value = []
      toastError(error, '工作台数据加载失败')
    }
  } finally {
    if (request === requestSeq) loading.value = false
  }
}

function openShortcut(path: string) {
  void router.push(path).then(failure => { if (!failure) recordMenuClick(path) })
}

useDeviceStatus(() => { void load() })
onMounted(() => {
  void load()
  clockTimer = setInterval(() => { now.value = new Date() }, 30000)
})
onUnmounted(() => { if (clockTimer) clearInterval(clockTimer) })
</script>

<template>
  <div class="page dashboard-workbench">
    <header class="page-head reveal dashboard-heading">
      <div class="page-head-main"><h1 class="page-title">{{ greeting }}，{{ currentUser?.nickname || currentUser?.username }}</h1></div>
      <div class="dashboard-head-side"><time class="dashboard-clock">{{ dateText }} {{ timeText }}</time><button type="button" class="pill-btn" :disabled="loading" title="刷新数据" aria-label="刷新数据" @click="load"><Icon name="refresh" :size="14" /></button></div>
    </header>

    <section class="wb-overview reveal" aria-label="设备统计">
      <div class="dashboard-stat"><span>设备总数</span><strong><Odometer :value="overview?.total" /></strong><small>全部在册</small></div>
      <div class="dashboard-stat"><span>已连接</span><strong><Odometer :value="overview?.connected" /></strong><small>通信正常</small></div>
      <div class="dashboard-stat"><span>未连接</span><strong><Odometer :value="overview?.disconnected" /></strong><small>连接异常</small></div>
      <div class="dashboard-stat"><span>未激活</span><strong><Odometer :value="overview?.inactive" /></strong><small>等待接入</small></div>
      <div class="dashboard-stat"><span>已启用</span><strong><Odometer :value="overview?.enabled" /></strong><small>配置状态</small></div>
    </section>

    <div class="wb-main">
      <div class="wb-data">
        <section class="bento wb-panel" aria-label="实时监测读数">
          <div class="bento-head"><SectionLabel title="实时监测" /><span class="bento-meta">物模型测点 · 时序库最新值</span><span class="wb-spacer" /><span class="bento-meta">点击行联动右侧物模型</span></div>
          <div class="wb-table-wrap">
            <table class="wb-table">
              <thead><tr><th>设备 / 测点</th><th class="wb-col-type">类型</th><th>当前读数</th><th class="wb-col-range">参考范围</th><th>状态</th><th class="wb-col-time">更新</th></tr></thead>
              <tbody>
                <tr v-for="(row, index) in rows" :key="`${row.deviceId}-${row.field.code}`" :class="{ sel: index === selected }" tabindex="0" @click="select(index)" @keydown.enter.prevent="select(index)" @keydown.space.prevent="select(index)">
                  <td><div class="wb-cell-name">{{ row.field.name }}</div><div class="wb-cell-code">{{ row.deviceName }} · {{ row.location || row.groupName || row.deviceCode }}</div></td>
                  <td class="wb-col-type"><span class="wb-chip">{{ row.category || '未分类' }}</span></td>
                  <td><span class="wb-value" :class="row.field.state">{{ row.field.value ?? '—' }}</span> <span class="wb-unit">{{ row.field.unit }}</span></td>
                  <td class="wb-mono wb-col-range">{{ rangeOf(row) }}</td>
                  <td><span class="wb-tag" :class="row.field.state"><i />{{ STATE_TEXT[row.field.state] }}</span></td>
                  <td class="wb-col-time wb-faint">{{ timeOf(row.field.time) }}</td>
                </tr>
              </tbody>
            </table>
            <p v-if="!rows.length" class="dashboard-empty">暂无设备测点数据；请先在设备管理绑定物模型并接入上报。</p>
          </div>
        </section>

        <section class="bento wb-panel" aria-label="监测趋势">
          <div class="bento-head"><SectionLabel title="监测趋势" /><span class="bento-meta">选中测点 · 近 24 小时 · 虚线为参考上限</span></div>
          <div class="wb-trend">
            <div class="wb-trend-head"><b>{{ current?.field.name || '未选择测点' }}</b><span class="wb-trend-now">{{ trendValues[trendValues.length - 1] ?? '—' }}</span><span class="wb-faint">{{ current?.field.unit }}</span></div>
            <TrendChart v-if="trendValues.length" :values="trendValues" :labels="trendLabels" :secondary="trendLimit" secondary-label="参考上限" :primary-label="current?.field.name || '测值'" :unit="current?.field.unit || ''" :height="150" />
            <div v-else class="dashboard-empty">该测点暂无可展示的趋势数据。<button v-if="historyPath" type="button" class="dashboard-panel-link" @click="router.push(historyPath)">打开历史数据 <Icon name="arrowRight" :size="14" /></button></div>
          </div>
        </section>
      </div>

      <div class="wb-side">
        <section class="bento wb-panel" aria-label="设备物模型三维实时数据">
          <div class="bento-head"><SectionLabel title="设备物模型" /><span class="wb-spacer" /><span class="bento-meta">3D 实时 · 随表格切换</span></div>
          <ThingModel3dCard :row="current" :attributes="attributes" />
        </section>

        <section class="bento wb-panel" aria-label="连接状态">
          <div class="bento-head"><SectionLabel title="连接状态" /><span class="wb-spacer" /><span class="bento-meta">当前概览</span></div>
          <div class="wb-ring">
            <TickRing :value="overview ? connectedRate : null" label="连接率" :size="118" :decimals="0" />
            <div class="wb-ring-detail">
              <span class="wb-faint">按设备通信状态统计</span>
              <div class="dashboard-stack" role="img" :aria-label="`已连接 ${overview?.connected ?? 0}，未连接 ${overview?.disconnected ?? 0}，未激活 ${overview?.inactive ?? 0}`">
                <i :style="{ flex: overview?.connected || 0 }" /><i :style="{ flex: overview?.disconnected || 0 }" /><i :style="{ flex: overview?.inactive || 0 }" />
              </div>
              <div class="dashboard-legend"><span>已连接 {{ overview?.connected ?? 0 }}</span><span>未连接 {{ overview?.disconnected ?? 0 }}</span><span>未激活 {{ overview?.inactive ?? 0 }}</span></div>
              <button v-if="devicePath" type="button" class="pill-btn" @click="router.push(devicePath)">查看设备 <Icon name="arrowRight" :size="14" /></button>
            </div>
          </div>
        </section>

        <section class="bento wb-panel" aria-label="异常聚焦">
          <div class="bento-head"><SectionLabel title="异常聚焦" /><span class="wb-spacer" /><span class="bento-meta">接近或超出参考范围</span></div>
          <div class="wb-focus">
            <div v-for="item in attention" :key="`${item.deviceId}-${item.field.code}`" class="wb-focus-item" :class="item.field.state" tabindex="0" @click="select(rows.indexOf(item))" @keydown.enter.prevent="select(rows.indexOf(item))">
              <span class="wb-focus-dot" />
              <div class="wb-focus-main"><b>{{ item.field.name }}</b><span>{{ item.deviceName }} · {{ rangeOf(item) }}</span></div>
              <span class="wb-focus-value">{{ item.field.value ?? '—' }} {{ item.field.unit }}</span>
            </div>
            <p v-if="!attention.length" class="dashboard-empty">当前没有接近或超出参考范围的测点。</p>
          </div>
        </section>
      </div>
    </div>

    <div class="wb-bottom">
      <section class="bento wb-panel" aria-label="常用入口">
        <div class="bento-head"><SectionLabel title="常用入口" /></div>
        <div v-if="shortcuts.length" class="dashboard-shortcut-grid">
          <button v-for="item in shortcuts" :key="item.key" type="button" class="dashboard-shortcut" @click="openShortcut(item.path)"><Icon :name="item.icon" :size="17" /><span>{{ item.label }}</span><Icon name="arrowRight" :size="14" /></button>
        </div>
        <p v-else class="dashboard-empty">暂无可用入口</p>
      </section>
      <section class="bento wb-panel" aria-label="常用物模型">
        <div class="bento-head"><SectionLabel title="常用物模型" /><button v-if="thingModelPath" type="button" class="dashboard-panel-link" @click="router.push(thingModelPath)">查看全部 <Icon name="arrowRight" :size="14" /></button></div>
        <div v-if="thingModels.length" class="dashboard-model-grid">
          <div v-for="item in thingModels" :key="item.id" class="dashboard-model-item" :title="`${item.name} (${item.code})；绑定 ${item.deviceCount} 台设备；${item.childCount} 项属性${item.unit ? `；单位 ${item.unit}` : ''}`">
            <div class="dashboard-model-top"><span class="dashboard-model-name">{{ item.name }}</span><strong>{{ item.deviceCount }}</strong></div>
            <code>{{ item.code }}</code>
            <div class="dashboard-model-meta"><span>{{ item.dataType === 'struct' ? '结构体' : '数值' }} · {{ item.sourceType === 'fixed' ? '固定值' : item.sourceType === 'calculated' ? '计算值' : '设备上报' }}</span><span>{{ item.childCount }} 项属性</span></div>
          </div>
        </div>
        <p v-else class="dashboard-empty">暂无物模型</p>
      </section>
    </div>
  </div>
</template>
