<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { deviceApi, type PublicDevice } from '@/api'
import { Button, EmptyState, StatusTag } from '@/components/ui'
import { formatByStep } from '@/utils/precision'

const route = useRoute()
const device = ref<PublicDevice | null>(null)
const loading = ref(true)
const error = ref(false)
const values = ref<Record<string, { value: number; time: number }>>({})
const dataLoading = ref(false)
const dataError = ref(false)
let requestId = 0
let detailRequestId = 0

async function refreshData(token: string) {
  const current = ++requestId
  dataLoading.value = true
  dataError.value = false
  try {
    const latest = await deviceApi.publicRealTimeData(token)
    if (current === requestId) values.value = latest
  } catch {
    if (current === requestId) dataError.value = true
  } finally {
    if (current === requestId) dataLoading.value = false
  }
}

watch(() => route.params.token, async token => {
  ++requestId
  const current = ++detailRequestId
  loading.value = true
  dataLoading.value = false
  dataError.value = false
  error.value = false
  device.value = null
  values.value = {}
  try {
    const currentToken = String(token)
    const detail = await deviceApi.publicDetail(currentToken)
    if (current !== detailRequestId) return
    device.value = detail
    if (detail.thingModels.length) void refreshData(currentToken)
  } catch {
    if (current === detailRequestId) error.value = true
  } finally {
    if (current === detailRequestId) loading.value = false
  }
}, { immediate: true })

const fields: Array<{ key: keyof PublicDevice; label: string }> = [
  { key: 'deviceCode', label: '设备编号' }, { key: 'category', label: '设备类型' },
  { key: 'model', label: '设备型号' }, { key: 'manufacturer', label: '生产厂商' },
  { key: 'serialNumber', label: '出厂序列号' }, { key: 'location', label: '安装位置' },
  { key: 'installDate', label: '安装日期' },
]
</script>

<template>
  <main class="device-public">
    <div class="device-public-inner">
      <header class="device-public-head"><span class="device-public-mark">数据监测系统</span><span>设备档案</span></header>
      <div v-if="loading" class="device-public-state">设备信息加载中…</div>
      <div v-else-if="error || !device" class="device-public-state"><EmptyState title="设备信息不可用" desc="二维码可能已失效，或设备已被删除。" icon="info" /></div>
      <template v-else>
        <div class="device-public-title"><div><p>设备详情</p><h1>{{ device.deviceName }}</h1></div><StatusTag :status="device.status" /></div>
        <dl class="device-public-fields"><div v-for="field in fields" :key="field.key"><dt>{{ field.label }}</dt><dd>{{ device[field.key] || '—' }}</dd></div></dl>
        <section class="device-public-data" aria-label="实时数据">
          <div class="device-public-data-head"><h2>实时数据</h2><Button icon="refresh" variant="ghost" size="sm" :disabled="dataLoading" @click="refreshData(String(route.params.token))">刷新</Button></div>
          <p v-if="dataError" class="device-public-data-state" role="status">数据加载失败，请刷新重试。</p>
          <p v-else-if="!device.thingModels.length" class="device-public-data-state">该设备尚未配置物模型。</p>
          <div v-else class="device-public-data-grid">
            <div v-for="(model, index) in device.thingModels" :key="model.sensorCode" :class="['device-public-data-item', `cat-${index % 5 + 1}`]">
              <strong>{{ model.name }}</strong><code>{{ model.sensorCode }}</code>
              <div class="device-public-data-value">{{ model.dataType === 'struct' ? '—' : dataLoading ? '加载中' : formatByStep(values[model.sensorCode]?.value, model.stepValue) }} <small>{{ model.unit }}</small></div>
              <time v-if="model.dataType === 'number' && values[model.sensorCode] && !dataLoading" :datetime="new Date(values[model.sensorCode]!.time).toISOString()">{{ new Date(values[model.sensorCode]!.time).toLocaleString('zh-CN', { hour12: false }) }}</time>
              <span v-else>{{ model.dataType === 'struct' ? '结构节点' : dataLoading ? '正在查询' : '暂无上报数据' }}</span>
              <span>{{ model.dataType === 'struct' ? '结构体' : '数字' }} · {{ model.sourceType === 'fixed' ? '固定值' : model.sourceType === 'calculated' ? '计算值' : '设备上报' }} · 单位 {{ model.unit || '无' }}</span>
              <span v-if="model.sourceType === 'calculated' && model.formula" class="device-public-formula" :title="model.formula">公式 {{ model.formula }}</span>
            </div>
          </div>
        </section>
      </template>
    </div>
  </main>
</template>
