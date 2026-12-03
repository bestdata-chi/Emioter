<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Button, Checkbox, DataTable, Drawer, EmptyState, Field, Modal, Pagination, Segmented, Select, StatusTag, TextInput, type Column } from '@/components/ui'
import Icon from '@/components/Icon.vue'
import { FormDialog, ListPage, PermissionButton, SearchForm } from '@/components/business'
import ForwardRuleStarMap from '@/components/business/ForwardRuleStarMap.vue'
import { deviceApi, forwardApi, type DeviceRow, type ForwardRecordRow, type ForwardRuleRow, type ForwardRuleWriteRequest, type ForwardTargetRow } from '@/api'
import { useListPage } from '@/composables/list'
import { useViewMode } from '@/composables/view'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'
import { splitStatusKeyword } from '@/utils/search'

/* 状态不再单独占一个筛选项：查询框里输入「启用 / 停用」即按状态筛选，
   和星图共用同一套解析（utils/search）。 */
const list = useListPage<ForwardRuleRow, { keyword: string }>({
  query: { keyword: '' },
  toParams: query => {
    const { keyword, enabled } = splitStatusKeyword(query.keyword)
    return { keyword, enabled }
  },
  fetch: params => forwardApi.ruleList(params),
  exporter: params => forwardApi.ruleExport(params),
  exportName: '转发规则列表.csv',
})
const columns: Column[] = [
  { key: 'name', title: '转发名称', minWidth: 170 },
  { key: 'code', title: '转发编码', minWidth: 260 },
  { key: 'deviceCount', title: '设备', width: 80 },
  { key: 'targetCount', title: '目标', width: 80 },
  { key: 'lastForwardedAt', title: '最近转发', width: 170 },
  { key: 'enabled', title: '状态', width: 90 },
  { key: 'actions', title: '操作', width: 205, className: 'col-actions' },
]
const view = useViewMode('forward-rules', 'star', ['star', 'table'] as const, 'table')
const views = [{ label: '星图', value: 'star' as const }, { label: '表格', value: 'table' as const }]
const graphRules = ref<ForwardRuleRow[]>([])
const graphTargets = ref<ForwardTargetRow[]>([])
const graphLoading = ref(false)

async function loadGraph() {
  graphLoading.value = true
  try {
    const graph = await forwardApi.ruleGraph()
    graphRules.value = graph.rules
    graphTargets.value = graph.targets
  } catch (error) {
    toastError(error, '转发星图加载失败')
  } finally {
    graphLoading.value = false
  }
}
async function reload() {
  await list.load()
  if (view.value === 'star') await loadGraph()
}
watch(view, mode => { if (mode === 'star') void loadGraph() }, { immediate: true })

const formOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const form = reactive({ id: null as string | null, name: '', enabled: 0, remark: '', deviceIds: [] as number[], targetIds: [] as number[] })
function resetForm() {
  Object.assign(form, { id: null, name: '', enabled: 0, remark: '', deviceIds: [], targetIds: [] })
  formError.value = ''
}
function openEdit(row: ForwardRuleRow) {
  Object.assign(form, { id: row.id, name: row.name, enabled: row.enabled, remark: row.remark ?? '', deviceIds: [...row.deviceIds], targetIds: [...row.targetIds] })
  formError.value = ''
  formOpen.value = true
}
function ruleRequest(): ForwardRuleWriteRequest {
  return { name: form.name.trim(), enabled: form.enabled, remark: form.remark.trim() || null, deviceIds: form.deviceIds, targetIds: form.targetIds }
}
async function submitRule() {
  if (!form.id) return
  formError.value = form.name.trim() ? '' : '请填写转发名称'
  if (formError.value) return
  saving.value = true
  try {
    await forwardApi.updateRule(form.id, ruleRequest())
    pushToast('转发规则已更新')
    formOpen.value = false
    await reload()
  } catch (error) {
    toastError(error, '转发规则保存失败')
  } finally {
    saving.value = false
  }
}

/* 新增：三步向导（基本信息 → 设备 → 转发目标），一次提交绑定关系 */
const wizardSteps = [{ n: 1, label: '基本信息' }, { n: 2, label: '选择设备' }, { n: 3, label: '转发目标' }]
const wizardOpen = ref(false)
const wizardStep = ref(1)
const wizardError = ref('')
const wizardSaving = ref(false)
const wizardDeviceIds = ref<number[]>([])
const wizardTargetIds = ref<number[]>([])
const wizardTargetKeyword = ref('')

function openCreate() {
  resetForm()
  wizardDeviceIds.value = []
  wizardTargetIds.value = []
  wizardTargetKeyword.value = ''
  configKeyword.value = ''
  wizardError.value = ''
  wizardStep.value = 1
  wizardOpen.value = true
  void ensureDevices()
  void ensureTargets()
}
function nextIds(ids: number[], id: number, checked: boolean) {
  return checked ? [...new Set([...ids, id])] : ids.filter(item => item !== id)
}
function setWizardDevice(id: number, checked: boolean) {
  wizardDeviceIds.value = nextIds(wizardDeviceIds.value, id, checked)
}
function setWizardTarget(id: number, checked: boolean) {
  wizardTargetIds.value = nextIds(wizardTargetIds.value, id, checked)
}
function wizardNext() {
  if (wizardStep.value === 1 && !form.name.trim()) { wizardError.value = '请填写转发名称'; return }
  wizardError.value = ''
  wizardStep.value = Math.min(3, wizardStep.value + 1)
}
function wizardPrev() {
  wizardError.value = ''
  wizardStep.value = Math.max(1, wizardStep.value - 1)
}
async function submitWizard() {
  if (!form.name.trim()) { wizardStep.value = 1; wizardError.value = '请填写转发名称'; return }
  wizardSaving.value = true
  try {
    await forwardApi.createRule({
      name: form.name.trim(), enabled: form.enabled, remark: form.remark.trim() || null,
      deviceIds: wizardDeviceIds.value, targetIds: wizardTargetIds.value,
    })
    pushToast('转发规则已创建')
    wizardOpen.value = false
    await reload()
  } catch (error) {
    toastError(error, '转发规则创建失败')
  } finally {
    wizardSaving.value = false
  }
}
const visibleTargets = computed(() => {
  const keyword = wizardTargetKeyword.value.trim().toLocaleLowerCase()
  return targetRows.value.filter(row => !keyword || `${row.name} ${row.organization}`.toLocaleLowerCase().includes(keyword))
})
function targetAddress(row: ForwardTargetRow) {
  return row.protocol === 'http' ? row.apiUrl ?? '' : `${row.ip ?? ''}:${row.port ?? ''}`
}

const devices = ref<DeviceRow[]>([])
const devicesLoading = ref(false)
let devicesRequested = false
async function ensureDevices() {
  if (devicesRequested) return
  devicesRequested = true
  devicesLoading.value = true
  try {
    const rows: DeviceRow[] = []
    let page = 1
    let total = 0
    do {
      const result = await deviceApi.list({ pageNum: page, pageSize: 100 })
      rows.push(...result.rows)
      total = result.total
      page++
    } while (rows.length < total)
    devices.value = rows
  } catch (error) {
    devicesRequested = false
    toastError(error, '设备列表读取失败')
  } finally {
    devicesLoading.value = false
  }
}
onMounted(() => { void ensureDevices() })
const targetRows = ref<ForwardTargetRow[]>([])
const targetsLoading = ref(false)
let targetsRequested = false
async function ensureTargets() {
  if (targetsRequested) return
  targetsRequested = true
  targetsLoading.value = true
  try {
    const rows: ForwardTargetRow[] = []
    let page = 1
    let total = 0
    do {
      const result = await forwardApi.targetList({ pageNum: page, pageSize: 100 })
      rows.push(...result.rows)
      total = result.total
      page++
    } while (rows.length < total)
    targetRows.value = rows
  } catch (error) {
    targetsRequested = false
    toastError(error, '转发目标读取失败')
  } finally {
    targetsLoading.value = false
  }
}
const configOpen = ref(false)
const configSaving = ref(false)
const configRule = ref<ForwardRuleRow | null>(null)
const configDeviceIds = ref<number[]>([])
const configKeyword = ref('')
const visibleDevices = computed(() => {
  const keyword = configKeyword.value.trim().toLocaleLowerCase()
  return devices.value.filter(device => !keyword || `${device.deviceName} ${device.deviceCode}`.toLocaleLowerCase().includes(keyword))
})
function openConfig(row: ForwardRuleRow) {
  configRule.value = row
  configDeviceIds.value = [...row.deviceIds]
  configKeyword.value = ''
  configOpen.value = true
  void ensureDevices()
}
function setDevice(id: number, checked: boolean) {
  configDeviceIds.value = nextIds(configDeviceIds.value, id, checked)
}
async function saveDevices() {
  if (!configRule.value) return
  configSaving.value = true
  try {
    await forwardApi.configureDevices(configRule.value.id, configDeviceIds.value)
    pushToast('转发设备已保存')
    configOpen.value = false
    await reload()
  } catch (error) {
    toastError(error, '转发设备保存失败')
  } finally {
    configSaving.value = false
  }
}

async function toggle(row: ForwardRuleRow) {
  try {
    await forwardApi.toggleRule(row.id, row.enabled === 1 ? 0 : 1)
    pushToast(row.enabled === 1 ? '转发规则已停用' : '转发规则已启用')
    await reload()
  } catch (error) {
    toastError(error, '转发规则启停失败')
  }
}
async function remove(row: ForwardRuleRow) {
  if (!await confirm({ title: '删除转发规则', message: `确认删除「${row.name}」吗？删除后立即停止转发，历史记录保留。`, confirmText: '删除', danger: true })) return
  try {
    await forwardApi.removeRule(row.id)
    pushToast('转发规则已删除')
    await reload()
  } catch (error) {
    toastError(error, '转发规则删除失败')
  }
}

const recordOpen = ref(false)
const recordRule = ref<ForwardRuleRow | null>(null)
const records = useListPage<ForwardRecordRow, { keyword: string; status: string }>({
  query: { keyword: '', status: '' }, immediate: false,
  fetch: params => forwardApi.recordList({ ...params, ruleId: recordRule.value?.id }),
  exporter: params => forwardApi.recordExport({ ...params, ruleId: recordRule.value?.id }),
  exportName: '转发记录.csv',
})
const recordColumns: Column[] = [
  { key: 'createTime', title: '转发时间', width: 165 },
  { key: 'deviceCode', title: '设备编号', minWidth: 120 },
  { key: 'targetName', title: '转发目标', minWidth: 120 },
  { key: 'targetAddress', title: '目标地址', minWidth: 210 },
  { key: 'status', title: '状态', width: 80 },
  { key: 'durationMs', title: '耗时', width: 90 },
  { key: 'payload', title: '转发数据', minWidth: 220 },
]
function openRecords(row: ForwardRuleRow) {
  recordRule.value = row
  recordOpen.value = true
  Object.assign(records.query, { keyword: '', status: '' })
  void records.search()
}
</script>

<template>
  <ListPage title="转发列表" desc="" table-title="转发规则列表" :list="list" :columns="columns" :min-width="1120" :alt-view="view === 'star'">
    <template #actions><Segmented v-model="view" label="转发规则视图" :options="views"/><PermissionButton perm="data:forward:add" variant="primary" icon="plus" @click="openCreate">新增转发</PermissionButton></template>
    <template #alt><ForwardRuleStarMap :rules="graphRules" :targets="graphTargets" :devices="devices" :loading="graphLoading" @edit="openEdit" @config="openConfig"/></template>
    <template #search>
      <Field label="转发规则" wide><TextInput v-model="list.query.keyword" icon="search" placeholder="转发名称 / 编码 / 状态（启用、停用）" clearable @enter="list.search()"/></Field>
    </template>
    <template #cell-name="{ row }"><span class="cell-title">{{ row.name }}</span><span v-if="row.remark" class="forward-rule-desc">{{ row.remark }}</span></template>
    <template #cell-code="{ row }"><code class="forward-rule-code">{{ row.code }}</code></template>
    <template #cell-deviceCount="{ row }"><span class="tnum">{{ row.deviceCount }} 台</span></template>
    <template #cell-targetCount="{ row }"><span class="tnum">{{ row.targetCount }} 个</span></template>
    <template #cell-lastForwardedAt="{ row }">{{ row.lastForwardedAt || '从未转发' }}</template>
    <template #cell-enabled="{ row }"><StatusTag :status="row.enabled" on="启用" off="停用"/></template>
    <template #cell-actions="{ row }"><div class="row-actions">
      <PermissionButton perm="data:forward:list" icon-only icon="file" label="转发记录" @click="openRecords(row)"/>
      <PermissionButton perm="data:forward:config" icon-only icon="sliders" label="配置设备" @click="openConfig(row)"/>
      <PermissionButton perm="data:forward:enable" icon-only icon="power" :label="row.enabled === 1 ? '停用' : '启用'" @click="toggle(row)"/>
      <PermissionButton perm="data:forward:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)"/>
      <PermissionButton perm="data:forward:remove" icon-only icon="trash" label="删除" danger @click="remove(row)"/>
    </div></template>

    <FormDialog v-if="formOpen" :open="formOpen" title="编辑转发规则" :saving="saving" @close="formOpen = false" @submit="submitRule">
      <Field label="转发名称" required><TextInput v-model="form.name" :maxlength="100" placeholder="如：水文数据上报市平台"/></Field>
      <Field label="是否启用"><Select v-model="form.enabled" :options="[{label: '启用', value: 1}, {label: '停用', value: 0}]"/></Field>
      <Field label="备注" span><TextInput v-model="form.remark" multiline :rows="3" :maxlength="500" placeholder="说明数据来源与接收方"/></Field>
      <p class="forward-form-hint">设备与转发目标在列表中「配置设备」或「转发目标」页维护。</p>
      <p v-if="formError" class="thing-form-error" role="alert">{{ formError }}</p>
    </FormDialog>

    <Modal :open="wizardOpen" title="新增转发规则" sub="按步骤填写基本信息、绑定设备，最后选择要发往的转发目标。" :width="800" @close="wizardOpen = false">
      <ol class="forward-steps" aria-label="创建步骤">
        <li v-for="item in wizardSteps" :key="item.n" :class="{ 'is-on': wizardStep === item.n, 'is-done': wizardStep > item.n }" :aria-current="wizardStep === item.n ? 'step' : undefined">
          <span class="forward-step-n"><Icon v-if="wizardStep > item.n" name="check" :size="12" :stroke="2.4"/><template v-else>{{ item.n }}</template></span>
          <span class="forward-step-label">{{ item.label }}</span>
        </li>
      </ol>

      <div v-if="wizardStep === 1" class="forward-step-pane">
        <div class="form-grid">
          <Field label="转发名称" required><TextInput v-model="form.name" :maxlength="100" placeholder="如：水文数据上报市平台" @enter="wizardNext"/></Field>
          <Field label="是否启用"><Select v-model="form.enabled" :options="[{label: '启用', value: 1}, {label: '停用', value: 0}]"/></Field>
          <Field label="备注" span><TextInput v-model="form.remark" multiline :rows="3" :maxlength="500" placeholder="说明数据来源与接收方"/></Field>
          <p class="forward-form-hint">转发编码由系统生成；下一步选择需要转发的设备。</p>
        </div>
        <p class="forward-step-note"><Icon name="info" :size="14"/><span>创建后立即生效：所选设备的每条上数报文都会按目标配置异步发送，可随时在列表停用或调整绑定。</span></p>
      </div>

      <div v-else-if="wizardStep === 2" class="forward-step-pane">
        <div class="forward-step-tools">
          <TextInput v-model="configKeyword" icon="search" placeholder="设备名称 / 编号" clearable aria-label="筛选设备"/>
          <span class="forward-step-count">已选 <b>{{ wizardDeviceIds.length }}</b> 台</span>
        </div>
        <div v-if="devicesLoading" class="forward-device-state">正在读取设备…</div>
        <div v-else-if="visibleDevices.length" class="forward-device-grid">
          <label v-for="device in visibleDevices" :key="device.id" class="forward-device-option" :class="{ 'is-selected': wizardDeviceIds.includes(device.id) }">
            <Checkbox :model-value="wizardDeviceIds.includes(device.id)" :aria-label="`选择${device.deviceName}`" @update:model-value="setWizardDevice(device.id, $event)"/>
            <span><strong>{{ device.deviceName }}</strong><code>{{ device.deviceCode }}</code></span>
            <StatusTag :status="device.status" on="正常" off="停用"/>
          </label>
        </div>
        <div v-else class="forward-device-empty"><EmptyState title="没有匹配设备" :desc="configKeyword ? '请调整设备名称或编号。' : '请先在设备管理中创建设备。'" icon="upload"/></div>
      </div>

      <div v-else class="forward-step-pane">
        <div class="forward-step-tools">
          <TextInput v-model="wizardTargetKeyword" icon="search" placeholder="目标名称 / 单位" clearable aria-label="筛选转发目标"/>
          <span class="forward-step-count">已选 <b>{{ wizardTargetIds.length }}</b> 个</span>
        </div>
        <div v-if="targetsLoading" class="forward-device-state">正在读取转发目标…</div>
        <div v-else-if="visibleTargets.length" class="forward-target-pick">
          <label v-for="target in visibleTargets" :key="target.id" class="forward-target-option" :class="{ 'is-selected': wizardTargetIds.includes(target.id) }">
            <Checkbox :model-value="wizardTargetIds.includes(target.id)" :aria-label="`选择${target.name}`" @update:model-value="setWizardTarget(target.id, $event)"/>
            <span class="forward-target-pick-main"><strong>{{ target.name }}</strong><code>{{ target.protocol.toUpperCase() }} · {{ targetAddress(target) }}</code></span>
            <StatusTag :status="target.status" on="启用" off="停用"/>
          </label>
        </div>
        <div v-else class="forward-device-empty"><EmptyState title="没有可用转发目标" desc="请先在「转发目标」中创建接收方。" icon="upload"/></div>
      </div>

      <p v-if="wizardError" class="thing-form-error" role="alert">{{ wizardError }}</p>
      <template #footer>
        <span class="forward-step-progress">第 {{ wizardStep }} / 3 步</span>
        <Button variant="ghost" :disabled="wizardSaving" @click="wizardOpen = false">取消</Button>
        <Button v-if="wizardStep > 1" variant="ghost" icon="chevronLeft" :disabled="wizardSaving" @click="wizardPrev">上一步</Button>
        <Button v-if="wizardStep < 3" variant="primary" @click="wizardNext">下一步</Button>
        <Button v-else variant="primary" icon="check" :loading="wizardSaving" @click="submitWizard">创建规则</Button>
      </template>
    </Modal>

    <Modal :open="configOpen" :title="`配置转发设备${configRule ? ` · ${configRule.name}` : ''}`" sub="选择需要转发上数报文的已建设备，可重复绑定到不同规则。" :width="760" @close="configOpen = false">
      <Field label="筛选设备"><TextInput v-model="configKeyword" icon="search" placeholder="设备名称 / 编号" clearable/></Field>
      <div class="forward-device-meta"><span>已选择 <b>{{ configDeviceIds.length }}</b> 台设备</span><span>规则编码 {{ configRule?.code || '保存后生成' }}</span></div>
      <div v-if="devicesLoading" class="forward-device-state">正在读取设备…</div>
      <div v-else-if="visibleDevices.length" class="forward-device-grid">
        <label v-for="device in visibleDevices" :key="device.id" class="forward-device-option" :class="{ 'is-selected': configDeviceIds.includes(device.id) }">
          <Checkbox :model-value="configDeviceIds.includes(device.id)" :aria-label="`选择${device.deviceName}`" @update:model-value="setDevice(device.id, $event)"/>
          <span><strong>{{ device.deviceName }}</strong><code>{{ device.deviceCode }}</code></span>
          <StatusTag :status="device.status" on="正常" off="停用"/>
        </label>
      </div>
      <div v-else class="forward-device-empty"><EmptyState title="没有匹配设备" :desc="configKeyword ? '请调整设备名称或编号。' : '请先在设备管理中创建设备。'" icon="device"/></div>
      <template #footer><Button variant="ghost" :disabled="configSaving" @click="configOpen = false">取消</Button><Button variant="primary" icon="check" :loading="configSaving" :disabled="devicesLoading" @click="saveDevices">保存配置</Button></template>
    </Modal>

    <Drawer :open="recordOpen" :title="`转发记录${recordRule ? ` · ${recordRule.name}` : ''}`" sub="每条设备报文按目标分别记录发送结果" :width="1280" @close="recordOpen = false">
      <SearchForm :loading="records.loading.value" @search="records.search()" @reset="records.reset()">
        <Field label="记录关键词" wide><TextInput v-model="records.query.keyword" icon="search" placeholder="设备编号 / 目标名称" clearable @enter="records.search()"/></Field>
        <Field label="转发状态"><Select v-model="records.query.status" :options="[{label: '全部状态', value: ''}, {label: '成功', value: '1'}, {label: '失败', value: '0'}]"/></Field>
      </SearchForm>
      <div class="forward-record-tools"><span>共 {{ records.total.value }} 条记录</span><Button variant="ghost" icon="download" :loading="records.exporting.value" @click="records.exportData()">导出记录</Button></div>
      <DataTable :columns="recordColumns" :data="records.rows.value" :loading="records.loading.value" row-key="id" :min-width="1060" empty-text="暂无转发记录">
        <template #cell-targetAddress="{ row }"><code class="forward-record-address" :title="row.targetAddress">{{ row.targetAddress }}</code></template>
        <template #cell-status="{ row }"><StatusTag :status="row.status" on="成功" off="失败"/></template>
        <template #cell-durationMs="{ row }"><span class="tnum">{{ row.durationMs }} ms</span></template>
        <template #cell-payload="{ row }"><code class="forward-record-payload" :title="row.errorMsg || row.payload">{{ row.errorMsg || row.payload }}</code></template>
      </DataTable>
      <Pagination :total="records.total.value" :page="records.page.value" :page-size="records.pageSize.value" @update:page="records.setPage($event)" @update:page-size="records.setPageSize($event)"/>
    </Drawer>
  </ListPage>
</template>

<style scoped>
.forward-rule-desc { display:block; margin-top:4px; overflow:hidden; color:var(--ink-soft); font-size:12px; text-overflow:ellipsis; white-space:nowrap; }
.forward-rule-code { color:var(--ink-muted); font:11px var(--font-mono); letter-spacing:.02em; }
/* 新增向导：三步条 + 定高内容区，切换步骤时弹窗高度不跳 */
.forward-steps { display:grid; grid-template-columns:repeat(3,1fr); gap:6px; margin:0 0 18px; padding:5px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--groove-bg); list-style:none; }
.forward-steps li { display:flex; align-items:center; justify-content:center; gap:8px; padding:9px 8px; border-radius:var(--r-sm); color:var(--ink-soft); font-size:12.5px; transition:background-color .28s var(--ease-premium), color .28s var(--ease-premium), box-shadow .28s var(--ease-premium); }
.forward-step-n { display:grid; flex:none; place-items:center; width:20px; height:20px; border-radius:50%; background:var(--hover-bg); color:var(--ink-soft); font:600 11px var(--font-mono); transition:background-color .28s var(--ease-premium), color .28s var(--ease-premium), transform .32s var(--ease-premium); }
.forward-step-label { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.forward-steps li.is-done { color:var(--leaf-text); }
.forward-steps li.is-done .forward-step-n { background:var(--lime-soft); color:var(--leaf-text); }
.forward-steps li.is-on { background:var(--surface-solid); color:var(--ink); font-weight:650; box-shadow:var(--e1); }
.forward-steps li.is-on .forward-step-n { background:var(--blue); color:#fff; transform:scale(1.06); }
.forward-step-pane { display:flex; flex-direction:column; gap:12px; min-height:346px; }
.forward-step-tools { display:flex; align-items:center; gap:12px; }
.forward-step-tools > :first-child { flex:1; min-width:0; }
.forward-step-count { flex:none; color:var(--ink-soft); font-size:12px; }
.forward-step-count b { color:var(--blue); font:600 15px var(--font-mono); }
.forward-step-progress { margin-right:auto; color:var(--ink-soft); font-size:12px; }
.forward-step-note { display:flex; gap:10px; margin:auto 0 0; padding:12px 14px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--groove-bg); color:var(--ink-soft); font-size:12px; line-height:1.7; }
.forward-step-note svg { flex:none; margin-top:2px; color:var(--blue); }
.forward-form-hint { grid-column:1/-1; margin:0; color:var(--ink-soft); font-size:12px; }
.forward-device-meta { display:flex; justify-content:space-between; gap:12px; margin:14px 0 10px; color:var(--ink-soft); font-size:12px; }
.forward-device-meta b { color:var(--blue); font:600 15px var(--font-mono); }
/* 固定高度、三列；滚动条隐藏但可滚，焦点环预留 6px 不被裁切 */
.forward-device-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; height:300px; margin:-4px; padding:6px; overflow-y:auto; scrollbar-width:none; }
.forward-device-grid::-webkit-scrollbar { width:0; height:0; }
.forward-device-option { display:flex; align-items:center; gap:10px; min-width:0; padding:12px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); cursor:pointer; }
.forward-device-option.is-selected { border-color:color-mix(in srgb,var(--blue) 40%,var(--line)); background:var(--blue-soft); }
.forward-device-option > span:nth-child(2) { display:flex; flex:1; flex-direction:column; min-width:0; gap:4px; }
.forward-device-option strong,.forward-device-option code { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.forward-device-option strong { color:var(--ink); font-size:13px; }
.forward-device-option code { color:var(--ink-soft); font:11px var(--font-mono); }
.forward-device-option:focus-within { outline:2px solid var(--focus); outline-offset:2px; }
/* 与列表同一固定高度，筛不出结果时弹窗不跳动（负边距与列表对齐） */
.forward-device-empty { display:grid; height:300px; margin:-4px; place-items:center; }
.forward-device-state { min-height:300px; margin:-4px; padding:48px; color:var(--ink-muted); text-align:center; }
/* 第三步：转发目标双列勾选，尺寸与设备网格一致 */
.forward-target-pick { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); align-content:start; gap:8px; height:300px; margin:-4px; padding:6px; overflow-y:auto; scrollbar-width:none; }
.forward-target-pick::-webkit-scrollbar { width:0; height:0; }
.forward-target-option { display:flex; align-items:center; gap:10px; min-width:0; padding:12px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); cursor:pointer; }
.forward-target-option.is-selected { border-color:color-mix(in srgb,var(--blue) 40%,var(--line)); background:var(--blue-soft); }
.forward-target-option:focus-within { outline:2px solid var(--focus); outline-offset:2px; }
.forward-target-pick-main { display:flex; flex:1; flex-direction:column; min-width:0; gap:4px; }
.forward-target-pick-main strong,.forward-target-pick-main code { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.forward-target-pick-main strong { color:var(--ink); font-size:13px; }
.forward-target-pick-main code { color:var(--ink-soft); font:11px var(--font-mono); }
.forward-record-tools { display:flex; align-items:center; justify-content:space-between; margin:14px 0; color:var(--ink-muted); font-size:13px; }
.forward-record-address,.forward-record-payload { display:block; overflow:hidden; color:var(--ink-muted); font:11px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
@media (max-width:640px) { .forward-device-grid, .forward-target-pick { grid-template-columns:1fr; } .forward-device-meta { flex-direction:column; } .forward-steps li { gap:6px; padding:8px 4px; font-size:11.5px; } }
</style>
