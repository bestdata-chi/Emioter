<script setup lang="ts">
import {computed, onMounted, reactive, ref} from 'vue'
import {type Column, Field, Select, StatusTag, TextInput} from '@/components/ui'
import {FormDialog, ListPage, PermissionButton} from '@/components/business'
import {alarmApi, type AlarmHandleRequest, type AlarmRecordRow} from '@/api'
import {useListPage} from '@/composables/list'
import {confirm} from '@/composables/confirm'
import {pushToast, toastError} from '@/composables/toast'

const LEVELS = [
  {value: '3', label: '重要'},
  {value: '2', label: '一般'},
  {value: '1', label: '提示'},
]
const LEVEL_META: Record<number, {label: string; className: string}> = {
  1: {label: '提示', className: 'lv-1'},
  2: {label: '一般', className: 'lv-2'},
  3: {label: '重要', className: 'lv-3'},
}
/** 处理方法：覆盖常见的处置动作，允许按运维习惯调整 */
const HANDLE_METHODS = [
  {value: '现场处理', label: '现场处理'},
  {value: '远程复位', label: '远程复位'},
  {value: '远程配置调整', label: '远程配置调整'},
  {value: '通知责任人处理', label: '通知责任人处理'},
  {value: '误报忽略', label: '误报忽略'},
]

const list = useListPage<AlarmRecordRow, {
  keyword: string; alarmLevel: string; readStatus: string; status: string; startTime: string; endTime: string
}>({
  query: {keyword: '', alarmLevel: '', readStatus: '', status: '', startTime: '', endTime: ''},
  fetch: params => alarmApi.list(params),
  exporter: params => alarmApi.export(params),
  exportName: '告警记录.csv',
})

const columns: Column[] = [
  {key: 'alarmLevel', title: '等级', width: 84},
  {key: 'content', title: '告警内容', minWidth: 260},
  {key: 'sceneName', title: '来源场景', width: 150},
  {key: 'deviceName', title: '设备', width: 150},
  {key: 'readStatus', title: '阅读', width: 84},
  {key: 'status', title: '处理', width: 92},
  {key: 'handleInfo', title: '处理信息', minWidth: 200},
  {key: 'createTime', title: '告警时间', width: 158},
  {key: 'actions', title: '操作', width: 110, className: 'col-actions'},
]

const unread = ref(0)
async function refreshUnread() {
  try {
    unread.value = await alarmApi.unreadCount()
  } catch {
    unread.value = 0
  }
}
onMounted(refreshUnread)

const unreadHint = computed(() => (unread.value > 0 ? `${unread.value} 条未读` : '全部已读'))

async function markRead(row: AlarmRecordRow) {
  if (row.readStatus === 1) return
  try {
    await alarmApi.markRead(row.id)
    await list.load()
    await refreshUnread()
  } catch (error) {
    toastError(error, '标为已读失败')
  }
}

async function markAllRead() {
  if (unread.value === 0) {
    pushToast('没有未读告警')
    return
  }
  if (!await confirm({title: '全部标为已读', message: `确认把 ${unread.value} 条未读告警全部标为已读吗？`})) return
  try {
    const changed = await alarmApi.markAllRead()
    pushToast(changed > 0 ? `已把 ${changed} 条告警标为已读` : '没有未读告警')
    await list.load()
    await refreshUnread()
  } catch (error) {
    toastError(error, '批量已读失败')
  }
}

// 处理告警：填处理方法与处理意见，提交后自动置为已读
const handleOpen = ref(false)
const handleSaving = ref(false)
const handleError = ref('')
const handleTarget = ref<AlarmRecordRow | null>(null)
const handleForm = reactive<AlarmHandleRequest>({handleMethod: HANDLE_METHODS[0].value, handleRemark: ''})

function openHandle(row: AlarmRecordRow) {
  handleTarget.value = row
  handleForm.handleMethod = row.handleMethod || HANDLE_METHODS[0].value
  handleForm.handleRemark = row.handleRemark || ''
  handleError.value = ''
  handleOpen.value = true
  if (row.readStatus === 0) markRead(row)
}

async function submitHandle() {
  if (!handleTarget.value) return
  if (!handleForm.handleMethod) {
    handleError.value = '请选择处理方法'
    return
  }
  handleSaving.value = true
  handleError.value = ''
  try {
    await alarmApi.handle(handleTarget.value.id, {...handleForm})
    pushToast('告警已处理')
    handleOpen.value = false
    await list.load()
    await refreshUnread()
  } catch (error) {
    toastError(error, '处理失败')
  } finally {
    handleSaving.value = false
  }
}

async function remove(row: AlarmRecordRow) {
  if (!await confirm({title: '删除告警', message: `确认删除这条告警记录吗？删除后不可恢复。`, confirmText: '删除', danger: true})) return
  try {
    await alarmApi.remove(row.id)
    pushToast('告警记录已删除')
    await list.load()
    await refreshUnread()
  } catch (error) {
    toastError(error, '删除失败')
  }
}

function levelMeta(row: AlarmRecordRow) {
  return LEVEL_META[row.alarmLevel] ?? LEVEL_META[2]
}
</script>

<template>
  <ListPage title="告警记录" desc="场景条件命中后由引擎自动生成；在这里阅读、处理并留下处置痕迹。" table-title="告警列表" :list="list" :columns="columns" :min-width="1100">
    <template #actions>
      <span class="unread-chip" :class="{ 'is-clean': unread === 0 }">{{ unreadHint }}</span>
      <PermissionButton perm="notify:alarm:read" icon="check" :disabled="unread === 0" @click="markAllRead">全部标为已读</PermissionButton>
    </template>
    <template #search>
      <Field label="告警内容 / 场景 / 设备" wide>
        <TextInput v-model="list.query.keyword" icon="search" placeholder="输入关键词查询" clearable @enter="list.search()"/>
      </Field>
      <Field label="等级"><Select v-model="list.query.alarmLevel" :options="[{label: '全部等级', value: ''}, ...LEVELS]"/></Field>
      <Field label="阅读状态">
        <Select v-model="list.query.readStatus" :options="[{label: '全部', value: ''}, {label: '未读', value: '0'}, {label: '已读', value: '1'}]"/>
      </Field>
      <Field label="处理状态">
        <Select v-model="list.query.status" :options="[{label: '全部', value: ''}, {label: '未处理', value: '1'}, {label: '已处理', value: '2'}]"/>
      </Field>
      <Field label="开始日期"><TextInput v-model="list.query.startTime" type="date"/></Field>
      <Field label="结束日期"><TextInput v-model="list.query.endTime" type="date"/></Field>
    </template>

    <template #cell-alarmLevel="{ row }">
      <span class="level-tag" :class="levelMeta(row).className">{{ levelMeta(row).label }}</span>
    </template>
    <template #cell-content="{ row }">
      <div class="alarm-content" :class="{ 'is-unread': row.readStatus === 0 }">
        <span v-if="row.readStatus === 0" class="unread-dot" aria-label="未读"/>
        <span>{{ row.content }}</span>
      </div>
    </template>
    <template #cell-sceneName="{ row }">{{ row.sceneName ?? '—' }}</template>
    <template #cell-deviceName="{ row }">
      <span v-if="row.deviceName">{{ row.deviceName }}</span>
      <span v-else class="faint">—</span>
      <span v-if="row.deviceCode" class="device-code">{{ row.deviceCode }}</span>
    </template>
    <template #cell-readStatus="{ row }"><StatusTag :status="row.readStatus" on="已读" off="未读"/></template>
    <template #cell-status="{ row }"><StatusTag :status="row.status === 2 ? 1 : 0" on="已处理" off="未处理"/></template>
    <template #cell-handleInfo="{ row }">
      <div v-if="row.status === 2" class="handle-info">
        <span class="handle-method">{{ row.handleMethod || '未填方法' }}</span>
        <span class="handle-meta">{{ row.handleBy }} · {{ row.handleTime }}</span>
        <span v-if="row.handleRemark" class="handle-remark">{{ row.handleRemark }}</span>
      </div>
      <span v-else class="faint">待处理</span>
    </template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="notify:alarm:read" icon-only icon="eye" label="标为已读" :disabled="row.readStatus === 1" @click="markRead(row)"/>
        <PermissionButton perm="notify:alarm:handle" icon-only icon="check" label="处理" @click="openHandle(row)"/>
        <PermissionButton perm="notify:alarm:remove" icon-only icon="trash" label="删除" danger @click="remove(row)"/>
      </div>
    </template>

    <FormDialog :open="handleOpen" title="处理告警" :sub="handleTarget?.content ?? ''" :width="600" :saving="handleSaving" submit-text="提交处理" @close="handleOpen = false" @submit="submitHandle">
      <div class="alarm-brief">
        <div class="brief-row"><span class="brief-label">来源场景</span><span>{{ handleTarget?.sceneName ?? '—' }}</span></div>
        <div class="brief-row"><span class="brief-label">设备</span><span>{{ handleTarget?.deviceName ?? '—' }}<span v-if="handleTarget?.deviceCode" class="faint"> · {{ handleTarget.deviceCode }}</span></span></div>
        <div class="brief-row"><span class="brief-label">告警时间</span><span>{{ handleTarget?.createTime }}</span></div>
      </div>
      <Field label="处理方法" required span hint="用于统计处置手段，如现场处理、远程复位。">
        <Select v-model="handleForm.handleMethod" :options="HANDLE_METHODS" placeholder="选择处理方法"/>
      </Field>
      <Field label="处理意见" span hint="填写处置过程或结论，便于后续追溯。">
        <TextInput v-model="handleForm.handleRemark" multiline :rows="3" :maxlength="500" placeholder="例如：已远程重启采集器，数据恢复正常"/>
      </Field>
      <p v-if="handleError" class="handle-error" role="alert">{{ handleError }}</p>
    </FormDialog>
  </ListPage>
</template>

<style scoped>
.unread-chip { display: inline-flex; align-items: center; height: 30px; padding: 0 12px; border-radius: 999px; background: var(--red-soft); color: var(--red-text); font-size: 12.5px; font-weight: 600; }
.unread-chip.is-clean { background: var(--blue-soft); color: var(--blue); font-weight: 500; }

.level-tag { display: inline-flex; align-items: center; justify-content: center; min-width: 46px; height: 22px; padding: 0 8px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.level-tag.lv-1 { color: var(--ink-muted); background: rgba(var(--shade), .07); }
.level-tag.lv-2 { color: var(--blue); background: var(--blue-soft); }
.level-tag.lv-3 { color: var(--red-text); background: var(--red-soft); }

.alarm-content { display: flex; align-items: flex-start; gap: 6px; line-height: 1.5; }
.alarm-content.is-unread { color: var(--ink); font-weight: 600; }
.unread-dot { flex: none; width: 6px; height: 6px; margin-top: 7px; border-radius: 50%; background: var(--red); }

.device-code { display: block; font-size: 11.5px; color: var(--ink-faint); }

.handle-info { display: flex; flex-direction: column; gap: 1px; line-height: 1.45; }
.handle-method { font-size: 12.5px; font-weight: 600; color: var(--ink); }
.handle-meta { font-size: 11.5px; color: var(--ink-faint); }
.handle-remark { font-size: 12px; color: var(--ink-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 240px; }

.faint { color: var(--ink-faint); }

.alarm-brief { grid-column: 1 / -1; display: flex; flex-direction: column; gap: 4px; padding: 10px 12px; border-radius: var(--r-sm); background: var(--canvas); border: 1px solid var(--line); }
.brief-row { display: flex; gap: 10px; font-size: 12.5px; color: var(--ink); }
.brief-label { flex: none; width: 64px; color: var(--ink-soft); }

.handle-error { grid-column: 1 / -1; margin: 0; color: var(--red-text); font-size: 13px; }
</style>
