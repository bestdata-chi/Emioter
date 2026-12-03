<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { Button, DataTable, PageHeader, Pagination, Select, type Column } from '@/components/ui'
import { PermissionButton } from '@/components/business'
import { deviceApi, reportApi, type DeviceThingModelGraphNode, type ReportResult, type ReportRow } from '@/api'
import { downloadBlob } from '@/utils/download'
import { pushToast, toastError } from '@/composables/toast'

type Granularity = 'day' | 'month'
const devices = ref<DeviceThingModelGraphNode[]>([])
const deviceId = ref<number | null>(null)
const granularity = ref<Granularity>('day')
const defaultTimes = () => { const end = Date.now(); return { start: end - 30 * 24 * 60 * 60 * 1000, end } }
const initialTimes = defaultTimes()
const startTime = ref(initialTimes.start)
const endTime = ref(initialTimes.end)
const report = ref<ReportResult | null>(null)
const loading = ref(false)
const exporting = ref(false)
const page = ref(1)
const pageSize = ref(20)
let pollTimer: number | null = null

const deviceOptions = computed(() => devices.value.map(device => ({
  label: `${device.deviceName}（${device.deviceCode}）`, value: device.id })))
const columns = computed<Column[]>(() => [
  { key: 'period', title: '统计周期', minWidth: 120 },
  { key: 'deviceName', title: '设备名称', minWidth: 140 },
  { key: 'code', title: '测点编码', minWidth: 150 },
  { key: 'name', title: '物模型名称', minWidth: 140 },
  { key: 'unit', title: '单位', width: 80 },
  { key: 'max', title: '最大值', minWidth: 110 },
  { key: 'min', title: '最小值', minWidth: 110 },
  { key: 'avg', title: '平均值', minWidth: 110 },
  { key: 'source', title: '来源', width: 110 },
])
const pagedRows = computed(() => (report.value?.rows ?? [])
  .slice((page.value - 1) * pageSize.value, page.value * pageSize.value)
  .map(row => ({ ...row, rowKey: `${row.deviceId}|${row.period}|${row.code}` })))

function inputDate(time: number) {
  return new Date(time - new Date(time).getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}
const startInput = computed({ get: () => inputDate(startTime.value), set: v => { startTime.value = new Date(v).getTime() } })
const endInput = computed({ get: () => inputDate(endTime.value), set: v => { endTime.value = new Date(v).getTime() } })

async function loadDevices() {
  try { devices.value = await deviceApi.thingModelGraph() }
  catch (error) { toastError(error, '设备列表加载失败') }
}
void loadDevices()
// 默认展示全部设备的近 30 天汇总
void query()

async function query() {
  if (startTime.value <= 0 || endTime.value <= startTime.value) { pushToast('结束时间须晚于开始时间', 'info'); return }
  loading.value = true
  try {
    report.value = await reportApi.query(deviceId.value, startTime.value, endTime.value, granularity.value)
    page.value = 1
  } catch (error) { toastError(error, '报表查询失败') }
  finally { loading.value = false }
}

function reset() {
  const times = defaultTimes()
  deviceId.value = null
  granularity.value = 'day'
  startTime.value = times.start
  endTime.value = times.end
  report.value = null
  page.value = 1
}

async function exportReport() {
  if (startTime.value <= 0 || endTime.value <= startTime.value) { pushToast('结束时间须晚于开始时间', 'info'); return }
  exporting.value = true
  try {
    const task = await reportApi.submitExport(deviceId.value, startTime.value, endTime.value, granularity.value)
    pushToast('报表导出已提交，正在后台生成', 'ok')
    pollTask(task.taskId)
  } catch (error) { toastError(error, '导出提交失败'); exporting.value = false }
}

function pollTask(taskId: string) {
  let attempts = 0
  const tick = async () => {
    try {
      const status = await reportApi.status(taskId)
      if (status.status === 'DONE') {
        const blob = await reportApi.download(taskId)
        downloadBlob(blob, '历史报表.xlsx')
        pushToast('报表已导出', 'ok')
        exporting.value = false
        return
      }
      if (status.status === 'FAILED') {
        pushToast(status.error || '报表生成失败', 'danger')
        exporting.value = false
        return
      }
      if (++attempts > 120) {
        pushToast('导出超时，请稍后重试', 'danger')
        exporting.value = false
        return
      }
      pollTimer = window.setTimeout(tick, 1000)
    } catch (error) { toastError(error, '查询导出状态失败'); exporting.value = false }
  }
  void tick()
}

onBeforeUnmount(() => { if (pollTimer != null) window.clearTimeout(pollTimer) })
</script>

<template>
  <div class="page data-monitor-report">
    <PageHeader title="历史报表" desc="" />

    <div class="report-search m-surface">
      <div class="report-field"><label>设备</label><Select v-model="deviceId" :options="deviceOptions" placeholder="全部设备" filterable clearable /></div>
      <div class="report-field"><label>粒度</label><Select v-model="granularity" :options="[{ label: '按日', value: 'day' }, { label: '按月', value: 'month' }]" /></div>
      <div class="report-field"><label>开始时间</label><input v-model="startInput" type="datetime-local" /></div>
      <div class="report-field"><label>结束时间</label><input v-model="endInput" type="datetime-local" /></div>
      <PermissionButton permission="data:report:query" icon="search" :loading="loading" @click="query">查询</PermissionButton>
      <Button icon="refresh" @click="reset">重置</Button>
      <PermissionButton permission="data:report:export" icon="download" :loading="exporting" @click="exportReport">导出报表</PermissionButton>
    </div>

    <div class="report-summary m-surface" v-if="report">
      <span class="summary-text">共 {{ report.rows.length }} 条汇总</span>
      <span v-if="report.calculated.length" class="summary-text">含计算值测点 {{ report.calculated.length }} 项</span>
    </div>

    <div class="report-table m-surface">
      <DataTable :columns="columns" :data="pagedRows" row-key="rowKey" :loading="loading" empty-text="暂无汇总数据，请调整条件后查询">
        <template #cell-period="{ row }"><span class="mono">{{ row.period }}</span></template>
        <template #cell-unit="{ row }"><span class="muted">{{ row.unit || '—' }}</span></template>
      </DataTable>
      <Pagination v-model:page="page" v-model:page-size="pageSize" :total="report?.rows.length ?? 0" />
    </div>
  </div>
</template>

<style scoped>
.data-monitor-report { display:flex; flex-direction:column; gap:16px; }
.report-search { display:flex; align-items:end; flex-wrap:wrap; gap:14px; padding:16px 18px; border-radius:var(--r-lg); }
.report-field { display:grid; gap:6px; min-width:180px; }
.report-field label { color:var(--ink-soft); font-size:12px; }
.report-field input { min-height:36px; padding:5px 8px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink); font:12px var(--font-mono); }
.report-summary { display:flex; gap:12px; padding:12px 18px; border-radius:var(--r-lg); }
.summary-text { color:var(--ink-soft); font-size:12px; }
.report-table { padding:16px 18px; border-radius:var(--r-lg); }
.mono { font-family:var(--font-mono); }
.muted { color:var(--ink-soft); }
</style>
