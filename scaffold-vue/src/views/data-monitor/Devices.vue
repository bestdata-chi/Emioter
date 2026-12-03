<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { Field, Modal, Segmented, StatusTag, Switch, TextInput, Button, Select, type Column } from '@/components/ui'
import { CommunicationStatusTag, DictSelect, FormDialog, ListPage, PermissionButton, QrCode } from '@/components/business'
import { deviceApi, deviceGroupApi, networkApi, type DeviceGroupOption, type DeviceRow, type DeviceThingModelGraphNode, type DeviceWriteRequest, type NetworkOption } from '@/api'
import { useDeviceStatus } from '@/composables/deviceStatus'
import { useListPage } from '@/composables/list'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'
import { required, validate } from '@/utils/validate'
import DeviceThingModelDialog from '@/components/business/DeviceThingModelDialog.vue'
import DeviceStarMap from '@/components/business/DeviceStarMap.vue'
import DeviceDataPanel from '@/components/business/DeviceDataPanel.vue'
import { useViewMode } from '@/composables/view'

type DeviceForm = Omit<DeviceWriteRequest, 'groupId'> & { id?: number; groupId: number | '' | null }
const emptyForm = (): DeviceForm => ({ deviceCode: '', deviceName: '', category: '', model: '', manufacturer: '', serialNumber: '', location: '', installDate: null, status: 1, remark: '', networkId: null, groupId: '' })
const list = useListPage<DeviceRow, { keyword: string; category: string; status: string; groupId: string }>({
  query: { keyword: '', category: '', status: '', groupId: '' },
  fetch: params => deviceApi.list(params),
  exporter: params => deviceApi.export(params),
  exportName: '设备列表.csv',
})
const view = useViewMode('devices', 'star', ['star', 'table'] as const)
const views = [{ label: '星图', value: 'star' as const }, { label: '列表', value: 'table' as const }]
const graphDevices = ref<DeviceThingModelGraphNode[]>([])
const graphLoading = ref(false)
const graphError = ref('')
useDeviceStatus(() => {
  void list.load()
  if (view.value === 'star') void loadGraph()
})
const columns: Column[] = [
  { key: 'deviceCode', title: '设备编号', minWidth: 150 },
  { key: 'deviceName', title: '设备名称', minWidth: 170 },
  { key: 'category', title: '设备类型', minWidth: 120 },
  { key: 'networkName', title: '网络组件', minWidth: 150 },
  { key: 'model', title: '型号', minWidth: 130 },
  { key: 'location', title: '安装位置', minWidth: 160 },
  { key: 'groupName', title: '分组', minWidth: 120 },
  { key: 'status', title: '状态', width: 90 },
  { key: 'communicationStatus', title: '通信状态', width: 110 },
  { key: 'createTime', title: '创建时间', minWidth: 150 },
  { key: 'actions', title: '操作', width: 216, className: 'col-actions' },
]

const dialog = ref(false)
const saving = ref(false)
const form = reactive<DeviceForm>(emptyForm())
const errors = ref<Partial<Record<keyof DeviceForm, string>>>({})
const qrDevice = ref<DeviceRow | null>(null)
const configuringDevice = ref<Pick<DeviceRow, 'id' | 'deviceCode' | 'deviceName'> | null>(null)
const dataDevice = ref<DeviceThingModelGraphNode | null>(null)
const deviceSaving = ref(false)
const qr = ref<{ image: string } | null>(null)
const publicOrigin = String(import.meta.env.VITE_PUBLIC_APP_ORIGIN || window.location.origin).replace(/\/$/, '')
const networkOptions = ref<NetworkOption[]>([])
const networkSelectOptions = computed(() => networkOptions.value.map(item => ({ label: item.name + ' · ' + item.type.toUpperCase(), value: item.id })))
async function loadNetworkOptions() {
  try { networkOptions.value = await networkApi.options() }
  catch (error) { toastError(error, '网络组件选项加载失败') }
}
void loadNetworkOptions()
const groupOptions = ref<DeviceGroupOption[]>([])
const groupSelectOptions = computed(() => groupOptions.value.map(item => ({ label: item.name, value: item.id })))
const groupFilterOptions = computed(() => [{ label: '全部分组', value: '' }, ...groupOptions.value.map(item => ({ label: item.name, value: String(item.id) }))])
async function loadGroupOptions() {
  try { groupOptions.value = await deviceGroupApi.options() }
  catch (error) { toastError(error, '设备分组选项加载失败') }
}
void loadGroupOptions()
const qrUrl = computed(() => qrDevice.value ? `${publicOrigin}/device/view/${encodeURIComponent(qrDevice.value.qrToken)}` : '')

async function loadGraph() {
  graphLoading.value = true
  graphError.value = ''
  try {
    graphDevices.value = await deviceApi.thingModelGraph()
  } catch (error) {
    graphError.value = '请确认后端已启动，且已执行 V5__device_thing_model.sql。'
    toastError(error, '设备关系加载失败')
  } finally {
    graphLoading.value = false
  }
}

async function openData(row: DeviceRow) {
  try {
    const devices = await deviceApi.thingModelGraph()
    dataDevice.value = devices.find(device => device.id === row.id) ?? null
    if (!dataDevice.value) pushToast('设备不存在或已删除')
  } catch (error) { toastError(error, '设备数据加载失败') }
}

async function saveDeviceInline(id: number, body: DeviceWriteRequest) {
  deviceSaving.value = true
  try {
    await deviceApi.update(id, body)
    pushToast('设备已更新')
    await loadGraph()
  } catch (error) {
    toastError(error, '设备保存失败')
    throw error
  } finally {
    deviceSaving.value = false
  }
}

async function removeDeviceFromGraph(device: DeviceThingModelGraphNode) {
  if (!await confirm({ title: '删除设备', message: `确认删除设备「${device.deviceName}」吗？删除后原二维码将失效。`, confirmText: '删除', danger: true })) return
  try {
    await deviceApi.remove(device.id)
    pushToast('设备已删除')
    await Promise.all([list.load(), loadGraph()])
  } catch (error) {
    toastError(error, '设备删除失败')
  }
}

watch(view, (mode) => { if (mode === 'star') void loadGraph() }, { immediate: true })

function openCreate() {
  Object.assign(form, emptyForm(), { id: undefined })
  errors.value = {}
  dialog.value = true
}

function openEdit(row: DeviceRow) {
  Object.assign(form, { ...row, model: row.model ?? '', manufacturer: row.manufacturer ?? '', serialNumber: row.serialNumber ?? '', location: row.location ?? '', installDate: row.installDate ?? null, remark: row.remark ?? '', networkId: row.networkId, groupId: row.groupId ?? '' })
  errors.value = {}
  dialog.value = true
}

async function submit() {
  errors.value = validate(form, {
    deviceCode: [required('请输入设备编号')],
    deviceName: [required('请输入设备名称')],
    category: [required('请输入设备类型')],
    networkId: [required('请选择网络组件')],
  })
  if (Object.keys(errors.value).length) return
  const payload: DeviceWriteRequest = {
    deviceCode: form.deviceCode.trim(), deviceName: form.deviceName.trim(), category: form.category.trim(),
    model: form.model?.trim() || null, manufacturer: form.manufacturer?.trim() || null,
    serialNumber: form.serialNumber?.trim() || null, location: form.location?.trim() || null,
    installDate: form.installDate || null, status: form.status, remark: form.remark?.trim() || null, networkId: Number(form.networkId),
    groupId: form.groupId === '' || form.groupId == null ? null : Number(form.groupId),
  }
  saving.value = true
  try {
    if (form.id) {
      await deviceApi.update(form.id, payload)
      pushToast('设备已更新')
    } else {
      await deviceApi.create(payload)
      pushToast('设备已新增')
    }
    dialog.value = false
    await Promise.all([list.load(), loadGraph()])
  } catch (error) {
    toastError(error, '设备保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: DeviceRow) {
  if (!await confirm({ title: '删除设备', message: `确认删除设备「${row.deviceName}」吗？删除后原二维码将失效。`, confirmText: '删除', danger: true })) return
  try {
    await deviceApi.remove(row.id)
    pushToast('设备已删除')
    await list.load()
  } catch (error) {
    toastError(error, '设备删除失败')
  }
}

async function batchRemove(ids: (string | number)[]) {
  if (!await confirm({ title: '批量删除设备', message: `确认删除选中的 ${ids.length} 台设备吗？`, confirmText: '删除', danger: true })) return
  try {
    await Promise.all(ids.map(id => deviceApi.remove(Number(id))))
    pushToast(`已删除 ${ids.length} 台设备`)
    await list.load()
  } catch (error) {
    toastError(error, '批量删除失败')
    await list.load()
  }
}

function downloadQr() {
  if (!qrDevice.value || !qr.value?.image) return
  const link = document.createElement('a')
  link.href = qr.value.image
  link.download = `${qrDevice.value.deviceCode}-二维码.png`
  link.click()
}
</script>

<template>
  <ListPage title="设备管理"  table-title="设备列表" :list="list" :columns="columns" selectable :min-width="1100" :alt-view="view === 'star'">
    <template #actions>
      <Segmented v-model="view" label="设备视图" :options="views" />
      <PermissionButton perm="data:device:add" variant="primary" icon="plus" @click="openCreate">新增设备</PermissionButton>
    </template>
    <template #alt>
      <DeviceStarMap
        :devices="graphDevices"
        :network-options="networkOptions"
        :loading="graphLoading"
        :error="graphError"
        :saving="deviceSaving"
        :save-device="saveDeviceInline"
        @remove="removeDeviceFromGraph"
        @configure="configuringDevice = $event"
      />
    </template>
    <template #search>
      <Field label="关键词" wide><TextInput v-model="list.query.keyword" icon="search" placeholder="设备编号 / 名称 / 序列号" clearable @enter="list.search()" /></Field>
      <Field label="设备类型"><TextInput v-model="list.query.category" placeholder="全部类型" clearable @enter="list.search()" /></Field>
      <Field label="分组"><Select v-model="list.query.groupId" :options="groupFilterOptions" /></Field>
      <Field label="状态"><DictSelect v-model="list.query.status" type="sys_normal_disable" all-label="全部状态" /></Field>
    </template>
    <template #batch="{ ids }"><PermissionButton perm="data:device:remove" variant="text" size="sm" danger @click="batchRemove(ids)">删除</PermissionButton></template>
    <template #cell-deviceCode="{ row }"><span class="code-chip">{{ row.deviceCode }}</span></template>
    <template #cell-deviceName="{ row }"><span class="cell-title">{{ row.deviceName }}</span></template>
    <template #cell-model="{ row }"><span class="muted">{{ row.model || '—' }}</span></template>
    <template #cell-networkName="{ row }"><span class="muted">{{ row.networkName || '未关联' }}</span></template>
    <template #cell-location="{ row }"><span class="muted">{{ row.location || '—' }}</span></template>
    <template #cell-groupName="{ row }"><span class="muted">{{ row.groupName || '未分组' }}</span></template>
    <template #cell-status="{ row }"><StatusTag :status="row.status" /></template>
    <template #cell-communicationStatus="{ row }"><CommunicationStatusTag v-if="row.status === 1 && row.networkType === 'tcp'" :status="row.communicationStatus" /></template>
    <template #cell-createTime="{ row }"><span class="tnum soft">{{ row.createTime }}</span></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="data:device:list" icon-only icon="monitor" label="查看数据" @click="openData(row)" />
        <PermissionButton perm="data:device:list" icon-only icon="grid" label="查看二维码" @click="qrDevice = row" />
        <PermissionButton perm="data:device:thing-model:config" icon-only icon="layers" label="配置物模型" @click="configuringDevice = row" />
        <PermissionButton perm="data:device:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)" />
        <PermissionButton perm="data:device:remove" icon-only icon="trash" label="删除" danger @click="remove(row)" />
      </div>
    </template>

    <FormDialog :open="dialog" :title="form.id ? '编辑设备' : '新增设备'" :saving="saving" @close="dialog = false" @submit="submit">
      <Field label="设备编号" required :error="errors.deviceCode"><TextInput v-model="form.deviceCode" :invalid="!!errors.deviceCode" :maxlength="64" placeholder="如：DEV-001" /></Field>
      <Field label="设备名称" required :error="errors.deviceName"><TextInput v-model="form.deviceName" :invalid="!!errors.deviceName" :maxlength="100" placeholder="如：一号温湿度传感器" /></Field>
      <Field label="设备类型" required :error="errors.category"><TextInput v-model="form.category" :invalid="!!errors.category" :maxlength="64" placeholder="如：温湿度传感器" /></Field>
      <Field label="网络组件" required :error="errors.networkId"><Select v-model="form.networkId" :options="networkSelectOptions" placeholder="请选择网络组件" :invalid="!!errors.networkId" /></Field>
      <Field label="设备分组"><Select v-model="form.groupId" :options="[{ label: '未分组', value: '' }, ...groupSelectOptions]" /></Field>
      <Field label="设备型号"><TextInput v-model="form.model" :maxlength="100" /></Field>
      <Field label="生产厂商"><TextInput v-model="form.manufacturer" :maxlength="100" /></Field>
      <Field label="出厂序列号"><TextInput v-model="form.serialNumber" :maxlength="100" /></Field>
      <Field label="安装位置"><TextInput v-model="form.location" :maxlength="200" /></Field>
      <Field label="安装日期"><TextInput v-model="form.installDate" type="date" /></Field>
      <Field label="设备状态" group><Switch :model-value="form.status === 1" :label="form.status === 1 ? '正常' : '停用'" @update:model-value="form.status = $event ? 1 : 0" /></Field>
      <Field label="备注" span><TextInput v-model="form.remark" multiline :rows="2" :maxlength="500" /></Field>
    </FormDialog>

    <Modal :open="!!qrDevice" :title="qrDevice?.deviceName" sub="扫码查看设备详情" :width="440" @close="qrDevice = null">
      <div class="device-qr-content">
        <QrCode v-if="qrDevice" ref="qr" :value="qrUrl" :size="240" />
        <span class="code-chip">{{ qrDevice?.deviceCode }}</span>
        <a :href="qrUrl" target="_blank" rel="noopener noreferrer" class="device-qr-link">{{ qrUrl }}</a>
      </div>
      <template #footer><Button variant="ghost" @click="qrDevice = null">关闭</Button><Button icon="download" variant="primary" :disabled="!qr?.image" @click="downloadQr">下载二维码</Button></template>
    </Modal>
    <DeviceThingModelDialog :open="!!configuringDevice" :device="configuringDevice" @close="configuringDevice = null" @saved="loadGraph" />
    <Modal :open="!!dataDevice" :title="`${dataDevice?.deviceName ?? ''}数据`" :width="960" bare @close="dataDevice = null">
      <DeviceDataPanel v-if="dataDevice" :device="dataDevice" @close="dataDevice = null" />
    </Modal>
  </ListPage>
</template>
