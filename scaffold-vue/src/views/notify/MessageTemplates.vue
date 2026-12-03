<script setup lang="ts">
import {computed, reactive, ref, watch} from 'vue'
import {type Column, Field, Select, StatusTag, TextInput} from '@/components/ui'
import {FormDialog, ListPage, PermissionButton} from '@/components/business'
import {notifyApi, type NotifyTemplateParam, type NotifyTemplatePlatform, type NotifyTemplateRow, type NotifyTemplateType} from '@/api'
import {useListPage} from '@/composables/list'
import {confirm} from '@/composables/confirm'
import {pushToast, toastError} from '@/composables/toast'

/** 平台元信息：label 展示名、color 品牌色，用于表格徽标与表单选择卡 */
const PLATFORM_META: Record<string, { label: string; color: string }> = {
  aliyun: {label: '阿里云短信', color: '#FF6A00'},
  tencent: {label: '腾讯云短信', color: '#0052D9'},
  mail_163: {label: '网易163邮箱', color: '#D43C33'},
  mail_qq: {label: 'QQ邮箱', color: '#12B7F5'},
}
const SMS_PLATFORMS = ['aliyun', 'tencent'] as const
const MAIL_PLATFORMS = ['mail_163', 'mail_qq'] as const

type TemplateForm = {
  id?: number
  name: string
  type: NotifyTemplateType
  platform: NotifyTemplatePlatform
  templateId: string
  signName: string
  subject: string
  content: string
  status: number
  remark: string
}
const blank = (): TemplateForm => ({
  name: '', type: 1, platform: 'aliyun', templateId: '', signName: '', subject: '', content: '', status: 1, remark: '',
})

const list = useListPage<NotifyTemplateRow, { keyword: string; type: string; platform: string; status: string }>({
  query: {keyword: '', type: '', platform: '', status: ''},
  fetch: params => notifyApi.list(params),
  exporter: params => notifyApi.export(params),
  exportName: '消息模板列表.csv',
})
const columns: Column[] = [
  {key: 'name', title: '模板名称', minWidth: 150},
  {key: 'type', title: '类型', width: 80},
  {key: 'platform', title: '发送平台', width: 150},
  {key: 'target', title: '签名 / 模板 ID / 主题', minWidth: 180},
  {key: 'content', title: '模板内容', minWidth: 220, className: 'col-content'},
  {key: 'status', title: '状态', width: 90},
  {key: 'createTime', title: '创建时间', width: 140},
  {key: 'actions', title: '操作', width: 110, className: 'col-actions'},
]

const open = ref(false)
const saving = ref(false)
const form = reactive<TemplateForm>(blank())
const formError = ref('')
const paramRows = ref<NotifyTemplateParam[]>([])
const typeOptions = [{label: '短信', value: 1}, {label: '邮件', value: 2}]
const platformOptions = computed(() => (form.type === 1 ? SMS_PLATFORMS : MAIL_PLATFORMS).map(value => ({
  value, ...PLATFORM_META[value],
})))

// 测试发送：真实向收件人发送一条消息，参数值按模板参数说明逐项填写
const testOpen = ref(false)
const testSaving = ref(false)
const testTemplate = ref<NotifyTemplateRow | null>(null)
const testRecipient = ref('')
const testVars = reactive<Record<string, string>>({})
const testResult = ref('')
const testError = ref('')

function openTest(row: NotifyTemplateRow) {
  testTemplate.value = row
  testRecipient.value = ''
  testResult.value = ''
  testError.value = ''
  const declared: NotifyTemplateParam[] = row.params ? safeParseParams(row.params) : []
  for (const key of Object.keys(testVars)) delete testVars[key]
  for (const param of declared) testVars[param.key] = ''
  testOpen.value = true
}

function safeParseParams(params: string): NotifyTemplateParam[] {
  try {
    const parsed: unknown = JSON.parse(params)
    return Array.isArray(parsed) ? parsed.map(item => ({
      key: String(item.key ?? ''), label: String(item.label ?? ''), example: String(item.example ?? ''),
    })) : []
  } catch {
    return []
  }
}

async function submitTest() {
  if (!testTemplate.value) return
  testError.value = ''
  testResult.value = ''
  if (!testRecipient.value.trim()) {
    testError.value = testTemplate.value.type === 1 ? '请填写测试手机号' : '请填写测试邮箱'
    return
  }
  testSaving.value = true
  try {
    const result = await notifyApi.testSend(testTemplate.value.id, {recipient: testRecipient.value.trim(), params: {...testVars}})
    testResult.value = result.message
    if (result.ok) pushToast('测试消息已发送')
  } catch (error) {
    toastError(error, '测试发送失败')
  } finally {
    testSaving.value = false
  }
}

// 切换模板类型时，当前平台不属于该类型则回落到第一个可选项
watch(() => form.type, type => {
  if (!platformOptions.value.some(option => option.value === form.platform)) form.platform = type === 1 ? 'aliyun' : 'mail_163'
})

const platformLabel = (platform: string) => PLATFORM_META[platform]?.label ?? platform
const colorOf = (platform: string) => PLATFORM_META[platform]?.color ?? 'var(--ink-muted)'
const shortMark = (platform: string) => platform === 'mail_163' ? '163' : platform === 'mail_qq' ? 'QQ' : ''
const placeholderKeys = (content: string) => new Set([...content.matchAll(/\$\{([A-Za-z0-9_]+)\}/g)].map(match => match[1]))

function openCreate() {
  Object.assign(form, blank())
  paramRows.value = []
  formError.value = ''
  open.value = true
}

function openEdit(row: NotifyTemplateRow) {
  Object.assign(form, blank(), {
    id: row.id, name: row.name, type: row.type, platform: row.platform,
    templateId: row.templateId ?? '', signName: row.signName ?? '', subject: row.subject ?? '',
    content: row.content, status: row.status, remark: row.remark ?? '',
  })
  paramRows.value = safeParseParams(row.params ?? '')
  formError.value = ''
  open.value = true
}

function addParam() {
  paramRows.value.push({key: '', label: '', example: ''})
}

function serializeParams(): string | null {
  const rows = paramRows.value.filter(row => row.key.trim() || row.label.trim() || row.example.trim())
  const keys = new Set<string>()
  for (const row of rows) {
    const key = row.key.trim()
    if (!/^[A-Za-z0-9_]{1,64}$/.test(key)) {
      formError.value = '参数键须为 1-64 位字母、数字或下划线：' + (key || '（空）')
      return null
    }
    if (keys.has(key)) {
      formError.value = '参数键重复：' + key
      return null
    }
    keys.add(key)
  }
  const contentKeys = placeholderKeys(form.content)
  for (const key of contentKeys) {
    if (!keys.has(key)) {
      formError.value = '模板内容使用了未声明的占位符 ${' + key + '}，请补充参数说明'
      return null
    }
  }
  if (!rows.length) {
    if (contentKeys.size) formError.value = '模板内容使用了占位符，请补充参数说明'
    return null
  }
  return JSON.stringify(rows.map(row => ({key: row.key.trim(), label: row.label.trim(), example: row.example.trim()})))
}

async function submit() {
  formError.value = ''
  if (!form.name.trim()) {
    formError.value = '请填写模板名称'
    return
  }
  if (!form.content.trim()) {
    formError.value = '请填写模板内容'
    return
  }
  if (form.type === 1 && (!form.templateId.trim() || !form.signName.trim())) {
    formError.value = '请填写平台模板 ID 和短信签名'
    return
  }
  if (form.type === 2 && !form.subject.trim()) {
    formError.value = '请填写邮件主题'
    return
  }
  const params = serializeParams()
  if (params === null) return
  const request = {
    name: form.name.trim(), type: form.type, platform: form.platform,
    templateId: form.type === 1 ? form.templateId.trim() : null,
    signName: form.type === 1 ? form.signName.trim() : null,
    subject: form.type === 2 ? form.subject.trim() : null,
    content: form.content.trim(), params, status: form.status, remark: form.remark.trim() || null,
  }
  saving.value = true
  try {
    if (form.id == null) await notifyApi.create(request)
    else await notifyApi.update(form.id, request)
    pushToast(form.id == null ? '模板已新增' : '模板已更新')
    open.value = false
    await list.load()
  } catch (error) {
    toastError(error, '模板保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: NotifyTemplateRow) {
  if (!await confirm({title: '删除模板', message: '确认删除「' + row.name + '」吗？删除后引用该模板的通知将无法发送。', confirmText: '删除', danger: true})) return
  try {
    await notifyApi.remove(row.id)
    pushToast('模板已删除')
    await list.load()
  } catch (error) {
    toastError(error, '模板删除失败')
  }
}
</script>

<template>
  <ListPage title="消息模板" desc="配置场景联动通知使用的短信与邮件模板，内容通过 ${key} 占位符引用参数。" table-title="消息模板列表" :list="list" :columns="columns" :min-width="980">
    <template #actions>
      <PermissionButton perm="notify:template:add" variant="primary" icon="plus" @click="openCreate">新增模板</PermissionButton>
    </template>
    <template #search>
      <Field label="模板名称" wide>
        <TextInput v-model="list.query.keyword" icon="search" placeholder="输入名称或模板 ID 查询" clearable @enter="list.search()"/>
      </Field>
      <Field label="模板类型"><Select v-model="list.query.type" :options="[{label: '全部类型', value: ''}, ...typeOptions]"/></Field>
      <Field label="发送平台">
        <Select v-model="list.query.platform" :options="[{label: '全部平台', value: ''}, ...Object.entries(PLATFORM_META).map(([value, meta]) => ({label: meta.label, value}))]"/>
      </Field>
      <Field label="状态"><Select v-model="list.query.status" :options="[{label: '全部状态', value: ''}, {label: '启用', value: '1'}, {label: '停用', value: '0'}]"/></Field>
    </template>
    <template #cell-name="{ row }"><span class="cell-title">{{ row.name }}</span></template>
    <template #cell-type="{ row }">{{ row.type === 1 ? '短信' : '邮件' }}</template>
    <template #cell-platform="{ row }">
      <span class="platform-badge">
        <span class="platform-icon" :style="{ background: colorOf(row.platform) }" aria-hidden="true">
          <svg v-if="row.platform === 'aliyun'" viewBox="0 0 24 24"><path fill="#fff" d="M6.8 19a4.8 4.8 0 0 1-.9-9.5 6.5 6.5 0 0 1 12.6 1.6A4.2 4.2 0 0 1 17.8 19H6.8z"/></svg>
          <svg v-else-if="row.platform === 'tencent'" viewBox="0 0 24 24"><path fill="#fff" d="M13.2 2 4.6 13.6h6.2L9.4 22 19.4 10h-6.4l.2-8z"/></svg>
          <template v-else>{{ shortMark(row.platform) }}</template>
        </span>
        {{ platformLabel(row.platform) }}
      </span>
    </template>
    <template #cell-target="{ row }">
      <template v-if="row.type === 1">
        <span class="cell-title">【{{ row.signName }}】{{ row.templateId }}</span>
      </template>
      <span v-else class="cell-title">{{ row.subject }}</span>
    </template>
    <template #cell-content="{ row }"><span class="content-preview" :title="row.content">{{ row.content }}</span></template>
    <template #cell-status="{ row }"><StatusTag :status="row.status" on="启用" off="停用"/></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="notify:template:test" icon-only icon="play" label="测试发送" @click="openTest(row)"/>
        <PermissionButton perm="notify:template:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)"/>
        <PermissionButton perm="notify:template:remove" icon-only icon="trash" label="删除" danger @click="remove(row)"/>
      </div>
    </template>
    <FormDialog :open="open" :title="form.id == null ? '新增消息模板' : '编辑消息模板'" :saving="saving" @close="open = false" @submit="submit">
      <Field label="模板名称" required>
        <TextInput v-model="form.name" :maxlength="100" placeholder="如：设备离线告警通知"/>
      </Field>
      <Field label="模板类型" required><Select v-model="form.type" :options="typeOptions"/></Field>
      <Field label="发送平台" required>
        <div class="platform-picker" role="radiogroup" aria-label="发送平台">
          <button v-for="option in platformOptions" :key="option.value" type="button" class="platform-option" :class="{active: form.platform === option.value}" role="radio" :aria-checked="form.platform === option.value" @click="form.platform = option.value">
            <span class="platform-icon" :style="{ background: option.color }" aria-hidden="true">
              <svg v-if="option.value === 'aliyun'" viewBox="0 0 24 24"><path fill="#fff" d="M6.8 19a4.8 4.8 0 0 1-.9-9.5 6.5 6.5 0 0 1 12.6 1.6A4.2 4.2 0 0 1 17.8 19H6.8z"/></svg>
              <svg v-else-if="option.value === 'tencent'" viewBox="0 0 24 24"><path fill="#fff" d="M13.2 2 4.6 13.6h6.2L9.4 22 19.4 10h-6.4l.2-8z"/></svg>
              <template v-else>{{ shortMark(option.value) }}</template>
            </span>
            <span class="platform-option-name">{{ option.label }}</span>
          </button>
        </div>
      </Field>
      <template v-if="form.type === 1">
        <Field label="平台模板 ID" required>
          <TextInput v-model="form.templateId" :maxlength="100" placeholder="阿里云如 SMS_123456，腾讯云为数字模板 ID"/>
        </Field>
        <Field label="短信签名" required>
          <TextInput v-model="form.signName" :maxlength="100" placeholder="如：数据监测平台"/>
        </Field>
      </template>
      <Field v-else label="邮件主题" required>
        <TextInput v-model="form.subject" :maxlength="200" placeholder="如：设备离线告警"/>
      </Field>
      <Field label="模板内容" required span>
        <TextInput v-model="form.content" multiline :rows="4" :maxlength="2000" placeholder="支持 ${key} 占位符，如：设备 ${deviceName} 已离线，请及时处理。"/>
      </Field>
      <Field label="参数说明" span hint="内容中每个 ${key} 占位符都需要在此声明参数键。">
        <div class="param-rows">
          <div v-for="(param, index) in paramRows" :key="index" class="param-row">
            <TextInput v-model="param.key" :maxlength="64" placeholder="参数键 code"/>
            <TextInput v-model="param.label" :maxlength="64" placeholder="说明 验证码"/>
            <TextInput v-model="param.example" :maxlength="100" placeholder="示例 123456"/>
            <button type="button" class="param-remove" aria-label="删除参数" @click="paramRows.splice(index, 1)">删除</button>
          </div>
          <button type="button" class="param-add" @click="addParam">+ 添加参数</button>
        </div>
      </Field>
      <Field label="状态"><Select v-model="form.status" :options="[{label: '启用', value: 1}, {label: '停用', value: 0}]"/></Field>
      <Field label="备注" span>
        <TextInput v-model="form.remark" multiline :rows="2" :maxlength="500"/>
      </Field>
      <p v-if="formError" class="template-form-error" role="alert">{{ formError }}</p>
    </FormDialog>
    <FormDialog :open="testOpen" :title="`测试发送：${testTemplate?.name ?? ''}`" sub="将使用下方收件人真实发送一条消息。" :saving="testSaving" submit-text="发送" @close="testOpen = false" @submit="submitTest">
      <Field :label="testTemplate?.type === 1 ? '测试手机号' : '测试邮箱'" required>
        <TextInput v-model="testRecipient" :maxlength="100" :placeholder="testTemplate?.type === 1 ? '11 位手机号' : '收件邮箱地址'"/>
      </Field>
      <Field v-for="param in Object.keys(testVars)" :key="param" :label="param" :hint="testTemplate?.params ? safeParseParams(testTemplate.params).find(item => item.key === param)?.example : ''">
        <TextInput v-model="testVars[param]" :maxlength="200" :placeholder="`参数 ${param} 的值`"/>
      </Field>
      <p v-if="testResult" class="template-test-result" :class="{fail: testResult && testResult !== '发送成功'}" role="status">{{ testResult }}</p>
      <p v-if="testError" class="template-form-error" role="alert">{{ testError }}</p>
    </FormDialog>
  </ListPage>
</template>

<style scoped>
.platform-badge { display: inline-flex; align-items: center; gap: 8px; }
.platform-icon { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 20px; border-radius: 6px; color: #fff; font-size: 9px; font-weight: 700; letter-spacing: .02em; flex: none; }
.platform-icon svg { width: 13px; height: 13px; }
.content-preview { display: block; max-width: 240px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--ink-muted); }
.platform-picker { display: flex; flex-wrap: wrap; gap: 10px; }
.platform-option { display: inline-flex; align-items: center; gap: 8px; padding: 9px 14px; border: 1px solid var(--line); border-radius: 10px; background: var(--input-bg); color: var(--ink); font: inherit; cursor: pointer; }
.platform-option:hover { border-color: var(--blue); }
.platform-option.active { border-color: var(--blue); box-shadow: inset 0 0 0 1px var(--blue); background: var(--blue-soft); }
.platform-option:focus-visible { outline: 2px solid var(--focus); outline-offset: 2px; }
.platform-option-name { font-size: 13px; }
.param-rows { display: flex; flex-direction: column; gap: 8px; }
.param-row { display: grid; grid-template-columns: 1fr 1fr 1fr auto; gap: 8px; }
.param-remove, .param-add { border: 1px solid var(--line); border-radius: 8px; background: var(--input-bg); color: var(--ink-muted); font: inherit; padding: 6px 12px; cursor: pointer; }
.param-remove:hover { color: var(--red-text); border-color: var(--red-text); }
.param-add { align-self: flex-start; }
.param-add:hover, .param-remove:hover, .param-add:focus-visible, .param-remove:focus-visible { outline: none; border-color: var(--blue); color: var(--blue); }
.template-form-error { margin: 4px 0 0; color: var(--red-text); font-size: 13px; }
.template-test-result { margin: 4px 0 0; color: var(--ok, var(--blue)); font-size: 13px; }
.template-test-result.fail { color: var(--red-text); }
@media (max-width: 720px) { .param-row { grid-template-columns: 1fr; } }
</style>
