<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {type Column, Button, Field, Modal, Segmented, Select, StatusTag, TextInput} from '@/components/ui'
import Icon from '@/components/Icon.vue'
import {ListPage, PermissionButton} from '@/components/business'
import {
  deviceApi, notifyApi, sceneApi,
  type DeviceThingModelOption, type NotifyTemplateRow, type SceneAction, type SceneActionType,
  type SceneCondition, type SceneConditionType, type SceneOperator, type SceneRow, type SceneTriggerMode,
} from '@/api'
import {useListPage} from '@/composables/list'
import {confirm} from '@/composables/confirm'
import {pushToast, toastError} from '@/composables/toast'

/** 条件类型元信息：label 展示名、icon 卡片图标 */
const CONDITION_META: Record<SceneConditionType, { label: string; icon: string }> = {
  DEVICE_ONLINE: {label: '设备上线', icon: 'play'},
  DEVICE_OFFLINE: {label: '设备离线', icon: 'power'},
  PROPERTY_REPORT: {label: '物模型上报', icon: 'upload'},
  PROPERTY_VALUE: {label: '测值比较', icon: 'sliders'},
  TIMER: {label: '定时触发', icon: 'clock'},
}
/** 动作类型元信息 */
const ACTION_META: Record<SceneActionType, { label: string; icon: string }> = {
  NOTIFY_SMS: {label: '发短信', icon: 'phone'},
  NOTIFY_EMAIL: {label: '发邮件', icon: 'mail'},
  NOTIFY_WS: {label: '站内推送', icon: 'bell'},
  CREATE_ALARM: {label: '产生告警', icon: 'bell'},
  DEVICE_DOWNLINK: {label: '设备下行', icon: 'download'},
}
const OPERATOR_LABELS: Record<SceneOperator, string> = {
  gt: '大于', gte: '大于等于', lt: '小于', lte: '小于等于', eq: '等于', ne: '不等于', between: '在区间内', between_out: '在区间外',
}
const conditionTypeOptions = (Object.keys(CONDITION_META) as SceneConditionType[]).map(value => ({label: CONDITION_META[value].label, value}))
const operatorOptions = (Object.keys(OPERATOR_LABELS) as SceneOperator[]).map(value => ({label: OPERATOR_LABELS[value], value}))
const actionTypeOptions = (Object.keys(ACTION_META) as SceneActionType[]).map(value => ({label: ACTION_META[value].label, value}))
const triggerModeOptions = [{label: '任一条件满足', value: 'any' as SceneTriggerMode}, {label: '全部条件满足', value: 'all' as SceneTriggerMode}]

const blankCondition = (type: SceneConditionType = 'DEVICE_ONLINE'): SceneCondition => ({
  conditionType: type, deviceId: null, thingModelId: null, operator: null,
  thresholdValue: null, thresholdValue2: null, durationSeconds: null, timerCron: null, sort: 0,
})
const blankAction = (type: SceneActionType = 'NOTIFY_SMS'): SceneAction => ({
  actionType: type, delaySeconds: 0, templateId: null, recipient: null, contentVars: {},
  deviceId: null, commandPayload: null, alarmLevel: 2, content: null, sort: 0,
})

const list = useListPage<SceneRow, { keyword: string; enabled: string }>({
  query: {keyword: '', enabled: ''},
  fetch: params => sceneApi.list(params),
  exporter: params => sceneApi.export(params),
  exportName: '场景列表.csv',
})
const columns: Column[] = [
  {key: 'name', title: '场景名称', minWidth: 160},
  {key: 'triggerMode', title: '触发逻辑', width: 110},
  {key: 'conditionCount', title: '条件', width: 70},
  {key: 'actionCount', title: '动作', width: 70},
  {key: 'effective', title: '生效时段', width: 110},
  {key: 'silentSeconds', title: '静默期', width: 90},
  {key: 'lastTriggeredAt', title: '最近触发', width: 150},
  {key: 'status', title: '状态', width: 90},
  {key: 'actions', title: '操作', width: 150, className: 'col-actions'},
]

// 引用选项：设备、启用中的短信/邮件模板；物模型按设备绑定关系懒加载
const deviceOptions = ref<{ label: string; value: number }[]>([])
const smsTemplates = ref<NotifyTemplateRow[]>([])
const mailTemplates = ref<NotifyTemplateRow[]>([])
const boundModels = ref<Record<number, DeviceThingModelOption[]>>({})

onMounted(() => { void loadOptions() })

async function loadOptions() {
  try {
    const [devices, sms, mail] = await Promise.all([
      deviceApi.list({pageNum: 1, pageSize: 500, status: 1}),
      notifyApi.list({pageNum: 1, pageSize: 100, status: '1', type: '1'}),
      notifyApi.list({pageNum: 1, pageSize: 100, status: '1', type: '2'}),
    ])
    deviceOptions.value = devices.rows.map(device => ({label: `${device.deviceName}（${device.deviceCode}）`, value: device.id}))
    smsTemplates.value = sms.rows
    mailTemplates.value = mail.rows
  } catch (error) {
    toastError(error, '引用选项读取失败')
  }
}

async function boundModelsOf(deviceId: number | null): Promise<DeviceThingModelOption[]> {
  if (deviceId == null) return []
  if (boundModels.value[deviceId]) return boundModels.value[deviceId]
  try {
    const config = await deviceApi.thingModelConfig(deviceId)
    boundModels.value[deviceId] = config.bound
    return config.bound
  } catch {
    return []
  }
}

// 编辑器状态：米家式「当 → 就执行」卡片流
const editorOpen = ref(false)
const editorSaving = ref(false)
const editorError = ref('')
const editor = reactive<{
  id?: number
  name: string
  description: string
  triggerMode: SceneTriggerMode
  effectiveStartTime: string
  effectiveEndTime: string
  silentSeconds: number
  conditions: SceneCondition[]
  actions: SceneAction[]
  enabled: number
}>({name: '', description: '', triggerMode: 'any', effectiveStartTime: '', effectiveEndTime: '', silentSeconds: 0, conditions: [], actions: [], enabled: 0})

function openCreate() {
  Object.assign(editor, {id: undefined, name: '', description: '', triggerMode: 'any', effectiveStartTime: '', effectiveEndTime: '', silentSeconds: 0, conditions: [blankCondition()], actions: [blankAction()], enabled: 0})
  editorError.value = ''
  editorOpen.value = true
}

async function openEdit(row: SceneRow) {
  try {
    const detail = await sceneApi.detail(row.id)
    Object.assign(editor, {
      id: detail.id, name: detail.name, description: detail.description ?? '', triggerMode: detail.triggerMode,
      effectiveStartTime: detail.effectiveStartTime ?? '', effectiveEndTime: detail.effectiveEndTime ?? '',
      silentSeconds: detail.silentSeconds, enabled: detail.enabled,
      conditions: detail.conditions.map(item => ({...blankCondition(item.conditionType), ...item})),
      actions: detail.actions.map(item => ({...blankAction(item.actionType), ...item, contentVars: item.contentVars ?? {}})),
    })
    editorError.value = ''
    editorOpen.value = true
    for (const condition of editor.conditions) if (condition.deviceId) void boundModelsOf(condition.deviceId)
    for (const action of editor.actions) if (action.deviceId) void boundModelsOf(action.deviceId)
  } catch (error) {
    toastError(error, '场景详情读取失败')
  }
}

function addCondition() {
  editor.conditions.push(blankCondition())
}

function addAction() {
  editor.actions.push(blankAction())
}

// 拖拽排序：按手柄拖动，落点高亮；键盘可用上下方向键在手柄上调整
type FlowList = 'conditions' | 'actions'
const drag = reactive<{ list: FlowList | null; index: number; over: number | null }>({list: null, index: -1, over: null})

function moveBetween<T>(rows: T[], from: number, to: number) {
  const [moved] = rows.splice(from, 1)
  rows.splice(to, 0, moved)
}

function onDragStart(list: FlowList, index: number, event: DragEvent) {
  drag.list = list
  drag.index = index
  drag.over = index
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', String(index))
  }
}

function onDragOver(list: FlowList, index: number, event: DragEvent) {
  if (drag.list !== list) return
  event.preventDefault()
  drag.over = index
}

function onDrop(list: FlowList, index: number) {
  if (drag.list === list && drag.index !== index) {
    if (list === 'conditions') moveBetween(editor.conditions, drag.index, index)
    else moveBetween(editor.actions, drag.index, index)
  }
  resetDrag()
}

function resetDrag() {
  drag.list = null
  drag.index = -1
  drag.over = null
}

function moveRow(list: FlowList, index: number, delta: number) {
  const length = list === 'conditions' ? editor.conditions.length : editor.actions.length
  const target = index + delta
  if (target < 0 || target >= length) return
  if (list === 'conditions') moveBetween(editor.conditions, index, target)
  else moveBetween(editor.actions, index, target)
}

/** 条件类型切换时清空不适用字段，避免残留脏数据 */
function onConditionTypeChange(condition: SceneCondition) {
  if (condition.conditionType !== 'PROPERTY_REPORT' && condition.conditionType !== 'PROPERTY_VALUE') condition.thingModelId = null
  if (condition.conditionType === 'TIMER') condition.deviceId = null
  if (condition.conditionType !== 'PROPERTY_VALUE') {
    condition.operator = null
    condition.thresholdValue = null
    condition.thresholdValue2 = null
  }
  if (condition.conditionType !== 'TIMER') condition.timerCron = null
}

function onActionTypeChange(action: SceneAction) {
  action.templateId = null
  action.recipient = null
  action.contentVars = {}
  action.deviceId = null
  action.commandPayload = null
  action.content = null
  action.alarmLevel = action.actionType === 'CREATE_ALARM' ? 2 : null
}

function templateOptions(action: SceneAction) {
  const rows = action.actionType === 'NOTIFY_EMAIL' ? mailTemplates.value : smsTemplates.value
  return rows.map(row => ({label: row.name, value: row.id}))
}

function templateOf(action: SceneAction): NotifyTemplateRow | null {
  const rows = action.actionType === 'NOTIFY_EMAIL' ? mailTemplates.value : smsTemplates.value
  return rows.find(row => row.id === action.templateId) ?? null
}

function parseTemplateParams(row: NotifyTemplateRow | null): Array<{ key: string; label: string }> {
  if (!row?.params) return []
  try {
    const parsed: unknown = JSON.parse(row.params)
    return Array.isArray(parsed) ? parsed.map(item => ({key: String(item.key ?? ''), label: String(item.label ?? '')})) : []
  } catch {
    return []
  }
}

/** 选择模板后按参数说明生成变量表单 */
function onTemplateChange(action: SceneAction) {
  const keys = parseTemplateParams(templateOf(action)).map(item => item.key)
  const next: Record<string, string> = {}
  for (const key of keys) next[key] = action.contentVars[key] ?? ''
  action.contentVars = next
}

function loadBoundModels(condition: SceneCondition) {
  void boundModelsOf(condition.deviceId)
}

const modelOptionsFor = (deviceId: number | null) => (boundModels.value[deviceId ?? -1] ?? []).map(model => ({label: `${model.name}（${model.code}）`, value: model.id}))
const numericModelOptionsFor = (deviceId: number | null) => (boundModels.value[deviceId ?? -1] ?? [])
  .filter(model => model.dataType === 'number')
  .map(model => ({label: `${model.name}（${model.code}）`, value: model.id}))

function validateEditor(): string | null {
  if (!editor.name.trim()) return '请填写场景名称'
  if (!editor.conditions.length) return '请至少添加一个触发条件'
  if (!editor.actions.length) return '请至少添加一个执行动作'
  for (const [index, condition] of editor.conditions.entries()) {
    const label = `条件 ${index + 1}`
    if (condition.conditionType === 'DEVICE_ONLINE' || condition.conditionType === 'DEVICE_OFFLINE') {
      if (condition.deviceId == null) return `${label}：请选择设备`
    } else if (condition.conditionType === 'PROPERTY_REPORT' || condition.conditionType === 'PROPERTY_VALUE') {
      if (condition.deviceId == null) return `${label}：请选择设备`
      if (condition.thingModelId == null) return `${label}：请选择物模型`
      if (condition.conditionType === 'PROPERTY_VALUE') {
        if (condition.operator == null) return `${label}：请选择比较操作符`
        if (condition.thresholdValue == null) return `${label}：请填写比较阈值`
        if ((condition.operator === 'between' || condition.operator === 'between_out') && condition.thresholdValue2 == null) return `${label}：请填写区间上限`
      }
    } else if (condition.conditionType === 'TIMER') {
      if (!condition.timerCron?.trim()) return `${label}：请填写定时表达式`
    }
  }
  for (const [index, action] of editor.actions.entries()) {
    const label = `动作 ${index + 1}`
    if (action.actionType === 'NOTIFY_SMS' || action.actionType === 'NOTIFY_EMAIL') {
      if (action.templateId == null) return `${label}：请选择消息模板`
      if (!action.recipient?.trim()) return `${label}：请填写收件人`
    } else if (action.actionType === 'NOTIFY_WS' || action.actionType === 'CREATE_ALARM') {
      if (!action.content?.trim()) return `${label}：请填写内容`
    } else if (action.actionType === 'DEVICE_DOWNLINK') {
      if (action.deviceId == null) return `${label}：请选择下行设备`
      if (!action.commandPayload?.trim()) return `${label}：请填写命令内容`
    }
  }
  return null
}

async function submitEditor() {
  editorError.value = validateEditor() ?? ''
  if (editorError.value) return
  const request = {
    name: editor.name.trim(),
    description: editor.description.trim() || null,
    triggerMode: editor.triggerMode,
    enabled: editor.enabled,
    effectiveStartTime: editor.effectiveStartTime.trim() || null,
    effectiveEndTime: editor.effectiveEndTime.trim() || null,
    silentSeconds: Number(editor.silentSeconds) || 0,
    conditions: editor.conditions.map((condition, sort) => ({...condition, sort})),
    actions: editor.actions.map((action, sort) => ({...action, sort, delaySeconds: Number(action.delaySeconds) || 0})),
  }
  editorSaving.value = true
  try {
    if (editor.id == null) await sceneApi.create(request)
    else await sceneApi.update(editor.id, request)
    pushToast(editor.id == null ? '场景已新增' : '场景已更新')
    editorOpen.value = false
    await list.load()
  } catch (error) {
    toastError(error, '场景保存失败')
  } finally {
    editorSaving.value = false
  }
}

async function toggle(row: SceneRow) {
  try {
    await sceneApi.toggle(row.id, row.enabled === 1 ? 0 : 1)
    pushToast(row.enabled === 1 ? '场景已停用' : '场景已启用')
    await list.load()
  } catch (error) {
    toastError(error, '场景启停失败')
  }
}

async function remove(row: SceneRow) {
  if (!await confirm({title: '删除场景', message: '确认删除「' + row.name + '」吗？启用的场景会先停止触发。', confirmText: '删除', danger: true})) return
  try {
    await sceneApi.remove(row.id)
    pushToast('场景已删除')
    await list.load()
  } catch (error) {
    toastError(error, '场景删除失败')
  }
}

const logicWord = computed(() => editor.triggerMode === 'all' ? '且' : '或')
const logicHint = computed(() => editor.triggerMode === 'all' ? '所有条件同时满足才执行动作' : '任意一个条件满足即执行动作')
</script>

<template>
  <ListPage title="场景联动" desc="像配置自动化一样组合触发条件与执行动作；启用后由触发引擎按条件评估执行。" table-title="场景列表" :list="list" :columns="columns" :min-width="980">
    <template #actions>
      <PermissionButton perm="data:scene:add" variant="primary" icon="plus" @click="openCreate">新增场景</PermissionButton>
    </template>
    <template #search>
      <Field label="场景名称" wide>
        <TextInput v-model="list.query.keyword" icon="search" placeholder="输入名称或描述查询" clearable @enter="list.search()"/>
      </Field>
      <Field label="状态"><Select v-model="list.query.enabled" :options="[{label: '全部状态', value: ''}, {label: '启用', value: '1'}, {label: '停用', value: '0'}]"/></Field>
    </template>
    <template #cell-name="{ row }">
      <span class="cell-title">{{ row.name }}</span>
      <span v-if="row.description" class="scene-desc">{{ row.description }}</span>
    </template>
    <template #cell-triggerMode="{ row }">
      <span class="logic-tag" :class="row.triggerMode === 'all' ? 'is-all' : 'is-any'">{{ row.triggerMode === 'all' ? '全部满足' : '任一满足' }}</span>
    </template>
    <template #cell-conditionCount="{ row }"><span class="tnum">{{ row.conditionCount }} 项</span></template>
    <template #cell-actionCount="{ row }"><span class="tnum">{{ row.actionCount }} 项</span></template>
    <template #cell-effective="{ row }">{{ row.effectiveStartTime ? `${row.effectiveStartTime}-${row.effectiveEndTime}` : '全天' }}</template>
    <template #cell-silentSeconds="{ row }">{{ row.silentSeconds ? `${row.silentSeconds}s` : '无' }}</template>
    <template #cell-lastTriggeredAt="{ row }">{{ row.lastTriggeredAt ?? '从未触发' }}</template>
    <template #cell-status="{ row }"><StatusTag :status="row.enabled" on="启用" off="停用"/></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="data:scene:enable" icon-only icon="power" :label="row.enabled === 1 ? '停用' : '启用'" @click="toggle(row)"/>
        <PermissionButton perm="data:scene:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)"/>
        <PermissionButton perm="data:scene:remove" icon-only icon="trash" label="删除" danger @click="remove(row)"/>
      </div>
    </template>

    <Modal :open="editorOpen" :title="editor.id == null ? '新增场景' : '编辑场景'" :width="1080" @close="editorOpen = false">
      <div class="editor-body" @dragend="resetDrag">
        <section class="flow-block basic-block">
          <header class="flow-head">
            <span class="flow-badge is-base">基础</span>
            <span class="block-title">基本信息</span>
            <span class="flow-hint">场景名称、生效时段与触发静默期</span>
          </header>
          <div class="editor-grid">
            <Field label="场景名称" required>
              <TextInput v-model="editor.name" :maxlength="100" placeholder="如：水泵离线告警"/>
            </Field>
            <Field label="静默期（秒）" hint="触发后该时长内不再重复触发">
              <TextInput v-model="editor.silentSeconds" type="number" min="0" max="86400" placeholder="0 表示不静默"/>
            </Field>
            <Field label="生效开始">
              <TextInput v-model="editor.effectiveStartTime" placeholder="HH:mm，留空为全天"/>
            </Field>
            <Field label="生效结束">
              <TextInput v-model="editor.effectiveEndTime" placeholder="HH:mm，留空为全天"/>
            </Field>
            <Field label="描述" span>
              <TextInput v-model="editor.description" multiline :rows="2" :maxlength="500" placeholder="这个场景要解决什么问题"/>
            </Field>
          </div>
        </section>

        <section class="flow-block cond-block">
          <header class="flow-head">
            <span class="flow-badge">当</span>
            <Segmented v-model="editor.triggerMode" :options="triggerModeOptions"/>
            <span class="flow-hint">{{ logicHint }}</span>
            <button type="button" class="flow-add" @click="addCondition">＋ 添加条件</button>
          </header>

          <p v-if="!editor.conditions.length" class="flow-empty">还没有条件，点击右上角添加</p>
          <template v-for="(condition, index) in editor.conditions" :key="index">
            <article
              class="flow-card"
              :class="{
                dragging: drag.list === 'conditions' && drag.index === index,
                'drop-target': drag.list === 'conditions' && drag.over === index && drag.index !== index,
              }"
              @dragover="onDragOver('conditions', index, $event)"
              @drop.prevent="onDrop('conditions', index)"
            >
              <button
                type="button"
                class="flow-grip"
                draggable="true"
                :aria-label="`拖动排序条件 ${index + 1}，或按上下方向键移动`"
                @dragstart="onDragStart('conditions', index, $event)"
                @dragend="resetDrag"
                @keydown.up.prevent="moveRow('conditions', index, -1)"
                @keydown.down.prevent="moveRow('conditions', index, 1)"
              ><i v-for="dot in 6" :key="dot"/></button>
              <div class="flow-card-main">
                <div class="flow-card-row">
                  <span class="flow-index">{{ index + 1 }}</span>
                  <span class="flow-icon"><Icon :name="CONDITION_META[condition.conditionType].icon" :size="14"/></span>
                  <Select class="flow-type" v-model="condition.conditionType" :options="conditionTypeOptions" @update:model-value="onConditionTypeChange(condition)"/>
                  <button type="button" class="flow-remove" aria-label="移除条件" @click="editor.conditions.splice(index, 1)"><Icon name="trash" :size="14"/></button>
                </div>
                <div class="flow-fields">
                  <template v-if="condition.conditionType !== 'TIMER'">
                    <Field label="设备" required>
                      <Select v-model="condition.deviceId" :options="deviceOptions" placeholder="选择设备" @update:model-value="loadBoundModels(condition)"/>
                    </Field>
                    <Field v-if="condition.conditionType === 'PROPERTY_REPORT' || condition.conditionType === 'PROPERTY_VALUE'" label="物模型" required>
                      <Select v-model="condition.thingModelId" :options="condition.conditionType === 'PROPERTY_VALUE' ? numericModelOptionsFor(condition.deviceId) : modelOptionsFor(condition.deviceId)" placeholder="该设备绑定的物模型"/>
                    </Field>
                  </template>
                  <template v-if="condition.conditionType === 'PROPERTY_VALUE'">
                    <Field label="操作符" required><Select v-model="condition.operator" :options="operatorOptions"/></Field>
                    <Field :label="condition.operator === 'between' || condition.operator === 'between_out' ? '区间下限' : '阈值'" required>
                      <TextInput v-model="condition.thresholdValue" type="number" placeholder="数值"/>
                    </Field>
                    <Field v-if="condition.operator === 'between' || condition.operator === 'between_out'" label="区间上限" required>
                      <TextInput v-model="condition.thresholdValue2" type="number" placeholder="须大于下限"/>
                    </Field>
                  </template>
                  <Field v-if="condition.conditionType === 'TIMER'" label="cron 表达式" required span>
                    <TextInput v-model="condition.timerCron" :maxlength="64" placeholder="如 0 0 8 * * ?（每天 8 点）"/>
                  </Field>
                </div>
              </div>
            </article>
            <div v-if="index < editor.conditions.length - 1" class="flow-connector" aria-hidden="true"><span>{{ logicWord }}</span></div>
          </template>
        </section>

        <section class="flow-block act-block">
          <header class="flow-head">
            <span class="flow-badge is-act">就执行</span>
            <span class="flow-hint">按顺序执行；可拖拽调整顺序</span>
            <button type="button" class="flow-add" @click="addAction">＋ 添加动作</button>
          </header>

          <p v-if="!editor.actions.length" class="flow-empty">还没有动作，点击右上角添加</p>
          <article
            v-for="(action, index) in editor.actions"
            :key="index"
            class="flow-card"
            :class="{
              dragging: drag.list === 'actions' && drag.index === index,
              'drop-target': drag.list === 'actions' && drag.over === index && drag.index !== index,
            }"
            @dragover="onDragOver('actions', index, $event)"
            @drop.prevent="onDrop('actions', index)"
          >
            <button
              type="button"
              class="flow-grip"
              draggable="true"
              :aria-label="`拖动排序动作 ${index + 1}，或按上下方向键移动`"
              @dragstart="onDragStart('actions', index, $event)"
              @dragend="resetDrag"
              @keydown.up.prevent="moveRow('actions', index, -1)"
              @keydown.down.prevent="moveRow('actions', index, 1)"
            ><i v-for="dot in 6" :key="dot"/></button>
            <div class="flow-card-main">
              <div class="flow-card-row">
                <span class="flow-index">{{ index + 1 }}</span>
                <span class="flow-icon is-act"><Icon :name="ACTION_META[action.actionType].icon" :size="14"/></span>
                <Select class="flow-type" v-model="action.actionType" :options="actionTypeOptions" @update:model-value="onActionTypeChange(action)"/>
                <span class="flow-delay">延时</span>
                <TextInput class="flow-delay-input" v-model="action.delaySeconds" type="number" min="0" max="86400"/>
                <span class="flow-delay">秒后执行</span>
                <button type="button" class="flow-remove" aria-label="移除动作" @click="editor.actions.splice(index, 1)"><Icon name="trash" :size="14"/></button>
              </div>
              <div class="flow-fields">
                <template v-if="action.actionType === 'NOTIFY_SMS' || action.actionType === 'NOTIFY_EMAIL'">
                  <Field label="消息模板" required>
                    <Select v-model="action.templateId" :options="templateOptions(action)" placeholder="选择启用中的模板" @update:model-value="onTemplateChange(action)"/>
                  </Field>
                  <Field label="收件人" required>
                    <TextInput v-model="action.recipient" :maxlength="200" :placeholder="action.actionType === 'NOTIFY_SMS' ? '11 位手机号' : '邮箱地址'"/>
                  </Field>
                  <Field v-for="key in Object.keys(action.contentVars)" :key="key" :label="`参数 ${key}`">
                    <TextInput v-model="action.contentVars[key]" :maxlength="200" :placeholder="`参数 ${key} 的值`"/>
                  </Field>
                </template>
                <template v-else-if="action.actionType === 'NOTIFY_WS'">
                  <Field label="推送内容" required span>
                    <TextInput v-model="action.content" multiline :rows="2" :maxlength="500" placeholder="支持 ${key} 占位符"/>
                  </Field>
                </template>
                <template v-else-if="action.actionType === 'CREATE_ALARM'">
                  <Field label="告警等级" required>
                    <Select v-model="action.alarmLevel" :options="[{label: '提示', value: 1}, {label: '一般', value: 2}, {label: '重要', value: 3}]"/>
                  </Field>
                  <Field label="告警内容" required span>
                    <TextInput v-model="action.content" multiline :rows="2" :maxlength="500" placeholder="支持 ${key} 占位符，如：设备 ${deviceName} 测值超限"/>
                  </Field>
                </template>
                <template v-else-if="action.actionType === 'DEVICE_DOWNLINK'">
                  <Field label="下行设备" required>
                    <Select v-model="action.deviceId" :options="deviceOptions" placeholder="选择设备"/>
                  </Field>
                  <Field label="命令内容" required span>
                    <TextInput v-model="action.commandPayload" multiline :rows="2" :maxlength="1000" placeholder="下行命令内容，发送通道将在后续版本实现"/>
                  </Field>
                </template>
              </div>
            </div>
          </article>
        </section>

        <p v-if="editorError" class="editor-error" role="alert">{{ editorError }}</p>
      </div>
      <template #footer>
        <div class="editor-footer">
          <button type="button" class="editor-cancel" @click="editorOpen = false">取消</button>
          <Button variant="primary" :disabled="editorSaving" @click="submitEditor">{{ editorSaving ? '保存中…' : '保存' }}</Button>
        </div>
      </template>
    </Modal>
  </ListPage>
</template>

<style scoped>
.scene-desc { display: block; font-size: 12px; color: var(--ink-muted); margin-top: 2px; }
.logic-tag { display: inline-flex; align-items: center; padding: 2px 8px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.logic-tag.is-any { color: var(--blue); background: var(--blue-soft); }
.logic-tag.is-all { color: var(--leaf-text); background: var(--lime-soft); }

.editor-body { max-height: 70vh; overflow: auto; padding-right: 6px; }
.editor-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 18px; }
.editor-grid :deep(.field.span-2) { grid-column: 1 / -1; }

/* 逻辑区块：基础 / 当 / 就执行 */
.basic-block { margin-top: 0; }
.block-title { font-size: 13.5px; font-weight: 650; letter-spacing: -.01em; color: var(--ink); }
.flow-block { margin-top: 14px; padding: 14px 16px 16px; border-radius: var(--r-md); background: var(--canvas); border: 1px solid var(--line-strong); }
.flow-head { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 10px; }
.flow-badge { display: inline-flex; align-items: center; justify-content: center; min-width: 34px; height: 26px; padding: 0 10px; border-radius: 999px; background: var(--blue); color: #fff; font-size: 12.5px; font-weight: 700; letter-spacing: .06em; box-shadow: var(--e-accent); }
.flow-badge.is-act { background: #6a9a1f; box-shadow: none; }
.flow-badge.is-base { background: var(--ink); color: var(--surface-solid); box-shadow: none; }
.flow-hint { font-size: 12px; color: var(--ink-soft); }
.flow-add { margin-left: auto; border: 1px dashed var(--line-strong); border-radius: var(--r-xs); background: none; color: var(--blue); font: inherit; font-size: 13px; padding: 6px 14px; cursor: pointer; }
.flow-add:hover, .flow-add:focus-visible { outline: none; border-color: var(--blue); background: var(--blue-soft); }
.flow-empty { margin: 6px 0; padding: 18px; text-align: center; font-size: 13px; color: var(--ink-faint); border: 1px dashed var(--line-strong); border-radius: var(--r-sm); }

/* 卡片 */
.flow-card { display: flex; gap: 10px; padding: 12px 14px 12px 10px; border-radius: var(--r-sm); background: var(--input-bg); border: 1px solid var(--line-strong); box-shadow: var(--edge); transition: box-shadow .18s ease, border-color .18s ease, opacity .18s ease; }
.flow-card.dragging { opacity: .45; }
.flow-card.drop-target { border-color: var(--blue); box-shadow: 0 0 0 2px var(--blue-soft); }
.flow-card-main { flex: 1; min-width: 0; }
.flow-card-row { display: flex; align-items: center; gap: 8px; }
.flow-index { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 20px; border-radius: 999px; background: var(--blue-soft); color: var(--blue); font-size: 11.5px; font-weight: 700; flex: none; }
.flow-icon { display: inline-flex; align-items: center; justify-content: center; width: 24px; height: 24px; border-radius: var(--r-xs); background: var(--blue-soft); color: var(--blue); flex: none; }
.flow-icon.is-act { background: var(--lime-soft); color: var(--leaf-text); }
.flow-type { width: 160px; flex: none; }
.flow-remove { margin-left: auto; display: inline-flex; align-items: center; justify-content: center; width: 28px; height: 28px; border: 0; border-radius: var(--r-xs); background: none; color: var(--ink-soft); cursor: pointer; }
.flow-remove:hover, .flow-remove:focus-visible { outline: none; color: var(--red-text); background: var(--red-soft); }
.flow-delay { font-size: 12px; color: var(--ink-soft); flex: none; }
.flow-delay-input { width: 84px; flex: none; }
.flow-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 8px 16px; margin-top: 10px; }
.flow-fields :deep(.field.span-2) { grid-column: 1 / -1; }

/* 拖拽手柄：6 点 */
.flow-grip { display: grid; grid-template-columns: repeat(2, 3px); grid-template-rows: repeat(3, 3px); gap: 3px; align-content: center; justify-content: center; width: 22px; padding: 0; border: 0; background: none; cursor: grab; flex: none; }
.flow-grip i { display: block; width: 3px; height: 3px; border-radius: 50%; background: var(--ink-faint); }
.flow-grip:hover i, .flow-grip:focus-visible i { background: var(--blue); }
.flow-grip:active { cursor: grabbing; }
.flow-grip:focus-visible { outline: 2px solid var(--focus); outline-offset: 2px; border-radius: 4px; }

/* 条件之间的逻辑连接 */
.flow-connector { display: flex; align-items: center; justify-content: center; height: 26px; position: relative; }
.flow-connector::before { content: ''; position: absolute; left: 50%; top: 0; bottom: 0; width: 1px; background: var(--line-strong); }
.flow-connector span { position: relative; z-index: 1; min-width: 22px; height: 20px; padding: 0 6px; border-radius: 999px; background: var(--surface-solid); border: 1px solid var(--line-strong); color: var(--ink-muted); font-size: 11.5px; display: inline-flex; align-items: center; justify-content: center; }

.editor-error { margin: 12px 2px 0; color: var(--red-text); font-size: 13px; }
.editor-footer { display: flex; justify-content: flex-end; gap: 10px; }
.editor-cancel { border: 1px solid var(--line-strong); border-radius: var(--r-sm); background: var(--input-bg); color: var(--ink); font: inherit; padding: 8px 18px; cursor: pointer; }
.editor-cancel:hover { border-color: var(--blue); color: var(--blue); }
.editor-cancel:focus-visible { outline: 2px solid var(--focus); outline-offset: 2px; }
@media (max-width: 760px) {
  .editor-grid, .flow-fields { grid-template-columns: 1fr; }
  .flow-type { width: 120px; }
}
</style>
