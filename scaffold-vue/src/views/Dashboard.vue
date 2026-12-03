<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import SectionLabel from '@/components/ui/SectionLabel.vue'
import Odometer from '@/components/ui/Odometer.vue'
import CategoryBarChart from '@/components/charts/CategoryBarChart.vue'
import TickRing from '@/components/charts/TickRing.vue'
import { portalApi, type DashboardSummary } from '@/api'
import { currentUser, navGroups, pathOf } from '@/composables/auth'
import { menuClickCounts, recordMenuClick } from '@/composables/menuUsage'
import { toastError } from '@/composables/toast'
import { useDeviceStatus } from '@/composables/deviceStatus'

const router = useRouter()
const summary = ref<DashboardSummary | null>(null)
const loading = ref(false)
const now = ref(new Date())
let clockTimer: ReturnType<typeof setInterval> | null = null
let summaryRequest = 0
const overview = computed(() => summary.value?.deviceOverview)
const categories = computed(() => summary.value?.deviceCategories ?? [])
const thingModels = computed(() => summary.value?.topThingModels ?? [])
const connectedRate = computed(() => overview.value?.total ? Math.round(overview.value.connected / overview.value.total * 100) : 0)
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

async function load() {
  const request = ++summaryRequest
  loading.value = true
  try {
    const result = await portalApi.dashboard.summary()
    if (request === summaryRequest) summary.value = result
  } catch (error) {
    if (request === summaryRequest) toastError(error, '工作台数据加载失败')
  } finally {
    if (request === summaryRequest) loading.value = false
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
  <div class="page dashboard dashboard-screen">
    <header class="page-head reveal dashboard-heading">
      <div class="page-head-main"><h1 class="page-title">{{ greeting }}，{{ currentUser?.nickname || currentUser?.username }}</h1><p class="page-desc">设备运行概况</p></div>
      <div class="dashboard-head-side"><time class="dashboard-clock">{{ dateText }} {{ timeText }}</time><button type="button" class="pill-btn" :disabled="loading" title="刷新数据" aria-label="刷新数据" @click="load"><Icon name="refresh" :size="14" /></button></div>
    </header>
    <div class="dashboard-layout">
      <section class="dashboard-overview reveal" aria-label="设备统计">
        <div class="dashboard-stat"><span>设备总数</span><strong><Odometer :value="overview?.total" /></strong><small>全部在册</small></div>
        <div class="dashboard-stat"><span>已连接</span><strong><Odometer :value="overview?.connected" /></strong><small>通信正常</small></div>
        <div class="dashboard-stat"><span>未连接</span><strong><Odometer :value="overview?.disconnected" /></strong><small>连接异常</small></div>
        <div class="dashboard-stat"><span>未激活</span><strong><Odometer :value="overview?.inactive" /></strong><small>等待接入</small></div>
        <div class="dashboard-stat"><span>已启用</span><strong><Odometer :value="overview?.enabled" /></strong><small>配置状态</small></div>
      </section>
      <section class="bento dashboard-panel dashboard-panel-main">
        <div class="bento-head"><SectionLabel title="设备连接状态" /><span class="bento-meta">当前概览</span><button v-if="devicePath" type="button" class="dashboard-mobile-device-link dashboard-panel-link" @click="router.push(devicePath)">查看设备 <Icon name="arrowRight" :size="14" /></button></div>
        <div class="dashboard-connection">
          <TickRing :value="overview ? connectedRate : null" label="连接率" :size="176" :decimals="0" />
          <div class="dashboard-connection-detail">
            <span class="dashboard-connection-caption">按设备通信状态统计</span>
            <div class="dashboard-stack" role="img" :aria-label="`已连接 ${overview?.connected ?? 0}，未连接 ${overview?.disconnected ?? 0}，未激活 ${overview?.inactive ?? 0}`">
              <i :style="{ flex: overview?.connected || 0 }" /><i :style="{ flex: overview?.disconnected || 0 }" /><i :style="{ flex: overview?.inactive || 0 }" />
            </div>
            <div class="dashboard-legend"><span>已连接 {{ overview?.connected ?? 0 }}</span><span>未连接 {{ overview?.disconnected ?? 0 }}</span><span>未激活 {{ overview?.inactive ?? 0 }}</span></div>
            <button v-if="devicePath" type="button" class="pill-btn" @click="router.push(devicePath)">查看设备 <Icon name="arrowRight" :size="14" /></button>
          </div>
        </div>
      </section>
      <section class="bento dashboard-panel dashboard-panel-chart">
        <div class="bento-head"><SectionLabel title="设备类型分布" /><span class="bento-meta">前 {{ categories.length }} 类</span></div>
        <CategoryBarChart v-if="categories.length" :items="categories" />
        <p v-else class="dashboard-empty">暂无设备类型数据</p>
      </section>
      <section class="bento dashboard-panel dashboard-panel-shortcuts">
        <div class="bento-head"><SectionLabel title="常用入口" /></div>
        <div v-if="shortcuts.length" class="dashboard-shortcut-grid">
          <button v-for="item in shortcuts" :key="item.key" type="button" class="dashboard-shortcut" @click="openShortcut(item.path)"><Icon :name="item.icon" :size="17" /><span>{{ item.label }}</span><Icon name="arrowRight" :size="14" /></button>
        </div>
        <p v-else class="dashboard-empty">暂无可用入口</p>
      </section>
      <section class="bento dashboard-panel dashboard-panel-models">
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
