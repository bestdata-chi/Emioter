<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { Button, Checkbox, DataTable, EmptyState, Field, IconButton, Modal, Pagination, Select, StatusTag, TextInput, type Column } from '@/components/ui'
import { FormDialog, ListPage, PermissionButton } from '@/components/business'
import Icon from '@/components/Icon.vue'
import { forwardApi, type ForwardProbeResult, type ForwardProtocol, type ForwardRecordRow, type ForwardRuleRow, type ForwardTargetRow, type ForwardTargetWriteRequest } from '@/api'
import { useListPage } from '@/composables/list'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'
import { revealRows } from '@/composables/motion'
import { hasPermission } from '@/directives/permission'

const list = useListPage<ForwardTargetRow, { keyword: string; protocol: string; status: string }>({
  query: { keyword: '', protocol: '', status: '' },
  fetch: params => forwardApi.targetList(params),
  exporter: params => forwardApi.targetExport(params),
  exportName: '转发目标列表.csv',
})
const protocolOptions = [{ label: 'TCP', value: 'tcp' }, { label: 'UDP', value: 'udp' }, { label: 'HTTP', value: 'http' }]
const suffixOptions = [
  { label: '不追加（原样发送）', value: '' },
  { label: '追加换行 LF（\\n）', value: 'lf' },
  { label: '追加回车换行 CRLF（\\r\\n）', value: 'crlf' },
]
function suffixLabel(suffix?: string | null) {
  return suffix === 'lf' ? '追加换行 LF' : suffix === 'crlf' ? '追加回车换行 CRLF' : '不追加'
}
const cardGrid = ref<HTMLElement | null>(null)
watch(() => list.rows.value, async () => {
  await nextTick()
  if (cardGrid.value) revealRows(cardGrid.value.querySelectorAll('.forward-target-card'))
})

function address(row: ForwardTargetRow) {
  return row.protocol === 'http' ? row.apiUrl ?? '' : `${row.ip ?? ''}:${row.port ?? ''}`
}
function protocolClass(protocol: ForwardProtocol) {
  return `is-${protocol}`
}
function protocolHint(protocol: ForwardProtocol) {
  return protocol === 'http' ? '接口推送' : protocol === 'tcp' ? '可靠传输' : '数据报传输'
}

/* ── 卡片详情：左侧目标档案，右侧该目标的转发日志 ── */
const selected = ref<ForwardTargetRow | null>(null)
const canViewLogs = computed(() => hasPermission('data:forward:list'))
const logs = useListPage<ForwardRecordRow, { keyword: string; status: string }>({
  query: { keyword: '', status: '' }, immediate: false, pageSize: 5,
  fetch: params => forwardApi.recordList({ ...params, targetId: selected.value?.id }),
  exporter: params => forwardApi.recordExport({ ...params, targetId: selected.value?.id }),
  exportName: '转发记录.csv',
})
const logColumns: Column[] = [
  { key: 'createTime', title: '转发时间', width: 148 },
  { key: 'deviceCode', title: '设备 / 所属规则', minWidth: 132 },
  { key: 'status', title: '状态', width: 74 },
  { key: 'durationMs', title: '耗时', width: 78 },
  { key: 'payload', title: '转发数据', minWidth: 150 },
]
function openDetail(row: ForwardTargetRow) {
  if (selected.value?.id === row.id) return
  selected.value = row
  probeResult.value = null
  logs.query.keyword = ''
  logs.query.status = ''
  if (canViewLogs.value) void logs.search()
}
function closeDetail() {
  selected.value = null
  probeResult.value = null
}

/* ── 连通性测试：用与转发完全相同的方式发一条带 probe 标记的报文 ── */
const probing = ref(false)
const probeResult = ref<ForwardProbeResult | null>(null)
async function runProbe(row: ForwardTargetRow) {
  if (probing.value) return
  probing.value = true
  try {
    const result = await forwardApi.probeTarget(row.id)
    probeResult.value = result
    if (result.ok) pushToast(result.message)
    else pushToast(result.message, 'danger')
  } catch (error) {
    probeResult.value = null
    toastError(error, '测试发送失败')
  } finally {
    probing.value = false
  }
}
/** 列表刷新后把详情指向新行；目标已不存在（被删）则退出详情 */
function syncSelected() {
  const current = selected.value
  if (!current) return
  selected.value = list.rows.value.find(row => row.id === current.id) ?? null
}
function onKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape' || !selected.value) return
  if (formOpen.value || bindingOpen.value) return
  closeDetail()
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))

const blank = () => ({
  id: null as number | null, name: '', organization: '', contactPerson: '', contactPhone: '',
  protocol: 'tcp' as ForwardProtocol, ip: '', port: null as number | null, apiUrl: '', suffix: '', status: 1, remark: '',
})
const form = reactive(blank())
const formOpen = ref(false)
const saving = ref(false)
const formError = ref('')
function openCreate() {
  Object.assign(form, blank())
  formError.value = ''
  formOpen.value = true
}
function openEdit(row: ForwardTargetRow) {
  Object.assign(form, blank(), {
    id: row.id, name: row.name, organization: row.organization, contactPerson: row.contactPerson,
    contactPhone: row.contactPhone, protocol: row.protocol, ip: row.ip ?? '', port: row.port,
    apiUrl: row.apiUrl ?? '', suffix: row.suffix ?? '', status: row.status, remark: row.remark ?? '',
  })
  formError.value = ''
  formOpen.value = true
}
function request(): ForwardTargetWriteRequest {
  return {
    name: form.name.trim(), organization: form.organization.trim(), contactPerson: form.contactPerson.trim(),
    contactPhone: form.contactPhone.trim(), protocol: form.protocol,
    ip: form.protocol === 'http' ? null : form.ip.trim(), port: form.protocol === 'http' ? null : Number(form.port),
    apiUrl: form.protocol === 'http' ? form.apiUrl.trim() : null,
    suffix: form.protocol === 'http' ? null : form.suffix || null,
    status: form.status, remark: form.remark.trim() || null,
  }
}
function validate(): string {
  if (!form.name.trim()) return '请填写目标名称'
  if (!form.organization.trim()) return '请填写单位名称'
  if (!form.contactPerson.trim()) return '请填写负责人'
  if (!form.contactPhone.trim()) return '请填写联系方式'
  if (form.protocol === 'http') {
    if (!/^https?:\/\/[^\s]+$/i.test(form.apiUrl.trim())) return '请填写完整的 HTTP/HTTPS API 地址'
  } else {
    if (!form.ip.trim()) return '请填写 IP 地址'
    if (!form.port || form.port < 1 || form.port > 65535) return '端口须为 1 至 65535'
  }
  return ''
}
async function submit() {
  formError.value = validate()
  if (formError.value) return
  saving.value = true
  try {
    if (form.id) {
      await forwardApi.updateTarget(form.id, request())
      pushToast('转发目标已更新')
      formOpen.value = false
      await list.load()
      syncSelected()
    } else {
      const result = await forwardApi.createTarget(request())
      pushToast('转发目标已创建，请选择转发规则')
      formOpen.value = false
      await list.load()
      const created = list.rows.value.find(row => row.id === result.id) ?? { ...request(), id: result.id, createTime: '' }
      await openBinding(created)
    }
  } catch (error) {
    toastError(error, '转发目标保存失败')
  } finally {
    saving.value = false
  }
}

const bindingOpen = ref(false)
const bindingSaving = ref(false)
const bindingLoading = ref(false)
const bindingTarget = ref<ForwardTargetRow | null>(null)
const rules = ref<ForwardRuleRow[]>([])
const selectedRuleIds = ref<string[]>([])
const ruleKeyword = ref('')
const visibleRules = computed(() => {
  const keyword = ruleKeyword.value.trim().toLocaleLowerCase()
  return rules.value.filter(rule => !keyword || `${rule.name} ${rule.code}`.toLocaleLowerCase().includes(keyword))
})
async function openBinding(row: ForwardTargetRow) {
  bindingTarget.value = row
  selectedRuleIds.value = []
  ruleKeyword.value = ''
  bindingOpen.value = true
  bindingLoading.value = true
  try {
    rules.value = await forwardApi.ruleOptions()
    selectedRuleIds.value = rules.value.filter(rule => rule.targetIds.includes(row.id)).map(rule => rule.id)
  } catch (error) {
    toastError(error, '转发规则读取失败')
  } finally {
    bindingLoading.value = false
  }
}
function setRule(id: string, checked: boolean) {
  selectedRuleIds.value = checked ? [...new Set([...selectedRuleIds.value, id])] : selectedRuleIds.value.filter(item => item !== id)
}
async function saveBinding() {
  if (!bindingTarget.value) return
  bindingSaving.value = true
  try {
    await forwardApi.bindTargetRules(bindingTarget.value.id, selectedRuleIds.value)
    pushToast('目标已绑定到所选转发规则')
    bindingOpen.value = false
    await list.load()
  } catch (error) {
    toastError(error, '规则绑定保存失败')
  } finally {
    bindingSaving.value = false
  }
}
async function remove(row: ForwardTargetRow) {
  if (!await confirm({ title: '删除转发目标', message: `确认删除「${row.name}」吗？系统会同时解除它在全部转发规则中的绑定。`, confirmText: '删除', danger: true })) return
  try {
    await forwardApi.removeTarget(row.id)
    pushToast('转发目标已删除')
    if (selected.value?.id === row.id) closeDetail()
    await list.load()
    syncSelected()
  } catch (error) {
    toastError(error, '转发目标删除失败')
  }
}
</script>

<template>
  <ListPage title="转发目标" desc="维护接收单位、负责人和连接配置；新增后选择规则即可完成绑定。" :table-title="selected ? '转发目标详情' : '转发目标卡片'" :hide-pagination="!!selected" :list="list" :columns="[]" card-view>
    <template #actions><PermissionButton perm="data:forward-target:add" variant="primary" icon="plus" @click="openCreate">新增目标</PermissionButton></template>
    <template #search>
      <Field label="目标信息" wide><TextInput v-model="list.query.keyword" icon="search" placeholder="目标 / 单位 / 负责人" clearable @enter="list.search()"/></Field>
      <Field label="转发方式"><Select v-model="list.query.protocol" :options="[{label: '全部方式', value: ''}, ...protocolOptions]"/></Field>
      <Field label="状态"><Select v-model="list.query.status" :options="[{label: '全部状态', value: ''}, {label: '启用', value: '1'}, {label: '停用', value: '0'}]"/></Field>
    </template>
    <template #cards>
      <div v-if="selected" class="forward-target-detail">
        <aside :class="['target-profile', protocolClass(selected.protocol)]" aria-label="转发目标详情">
          <div class="forward-target-rail" aria-hidden="true"><span/><span/><span/></div>
          <nav class="target-profile-crumbs" aria-label="返回路径">
            <IconButton name="chevronLeft" label="返回卡片列表" small @click="closeDetail"/>
            <button type="button" class="target-crumb" @click="closeDetail">转发目标</button>
            <span class="target-crumb-sep" aria-hidden="true">/</span>
            <b class="target-crumb is-current">{{ selected.name }}</b>
          </nav>
          <header class="forward-target-head">
            <span class="forward-target-icon"><Icon :name="selected.protocol === 'http' ? 'link' : 'upload'" :size="20"/></span>
            <div class="forward-target-protocol"><strong>{{ selected.protocol.toUpperCase() }}</strong><span>{{ protocolHint(selected.protocol) }}</span></div>
            <StatusTag :status="selected.status" on="启用" off="停用"/>
          </header>
          <h2 class="target-profile-name">{{ selected.name }}</h2>
          <p class="target-profile-org"><Icon name="dept" :size="13"/>{{ selected.organization }}</p>
          <code class="forward-target-address" :title="address(selected)">{{ address(selected) }}</code>
          <dl class="target-profile-facts">
            <div><dt>负责人</dt><dd>{{ selected.contactPerson }}</dd></div>
            <div><dt>联系方式</dt><dd>{{ selected.contactPhone }}</dd></div>
            <div><dt>转发方式</dt><dd>{{ selected.protocol.toUpperCase() }} · {{ protocolHint(selected.protocol) }}</dd></div>
            <div v-if="selected.protocol !== 'http'"><dt>报文结尾</dt><dd>{{ suffixLabel(selected.suffix) }}</dd></div>
            <div><dt>创建时间</dt><dd>{{ selected.createTime || '—' }}</dd></div>
            <div class="is-block"><dt>备注</dt><dd>{{ selected.remark || '未填写备注' }}</dd></div>
          </dl>
          <div class="target-profile-foot">
            <div v-if="probeResult" :class="['target-probe', probeResult.ok ? 'is-ok' : 'is-fail']">
              <span class="target-probe-status"><i aria-hidden="true"/>{{ probeResult.ok ? '测试报文已发出' : '测试发送失败' }}</span>
              <span class="target-probe-meta">{{ probeResult.bytes }} 字节 · {{ probeResult.durationMs }}ms</span>
              <code class="target-probe-payload" :title="probeResult.payload">{{ probeResult.message }}</code>
            </div>
            <footer class="target-profile-actions">
              <PermissionButton perm="data:forward-target:edit" size="sm" icon="link" @click="openBinding(selected)">绑定规则</PermissionButton>
              <PermissionButton perm="data:forward-target:edit" size="sm" variant="ghost" icon="play" :loading="probing" @click="runProbe(selected)">测试</PermissionButton>
              <PermissionButton perm="data:forward-target:edit" size="sm" variant="ghost" icon="edit" @click="openEdit(selected)">编辑</PermissionButton>
              <PermissionButton perm="data:forward-target:remove" size="sm" variant="text" icon-only icon="trash" label="删除目标" danger @click="remove(selected)"/>
            </footer>
          </div>
        </aside>

        <section class="target-logs" aria-label="转发记录日志">
          <header class="target-logs-head">
            <div class="target-logs-bar">
              <div class="target-logs-title">
                <h3>转发记录</h3>
                <span v-if="canViewLogs">共 <b class="tnum">{{ logs.total.value }}</b> 条 · 仅当前目标 <b class="tnum">{{ selected ? address(selected) : '' }}</b> · 按发送时间倒序</span>
                <span v-else>暂无查看权限</span>
              </div>
              <div class="target-logs-actions">
                <IconButton name="refresh" label="刷新转发记录" bordered :disabled="logs.loading.value" @click="logs.search()"/>
                <Button variant="ghost" icon="download" :loading="logs.exporting.value" @click="logs.exportData()">导出</Button>
              </div>
            </div>
            <div class="target-logs-tools">
              <div class="target-log-filter"><TextInput v-model="logs.query.keyword" icon="search" placeholder="设备编号 / 规则名称" clearable @enter="logs.search()"/></div>
              <div class="target-log-status"><Select v-model="logs.query.status" :options="[{ label: '全部状态', value: '' }, { label: '成功', value: '1' }, { label: '失败', value: '0' }]" @update:model-value="logs.search()"/></div>
            </div>
          </header>
          <p v-if="!canViewLogs" class="target-logs-hint">当前账号没有查看转发记录的权限（data:forward:list），请联系管理员开通。</p>
          <template v-else>
            <DataTable :columns="logColumns" :data="logs.rows.value" :loading="logs.loading.value" row-key="id" empty-text="该目标还没有转发记录">
              <template #cell-createTime="{ row }"><span class="tnum soft">{{ row.createTime }}</span></template>
              <template #cell-deviceCode="{ row }">
                <span class="target-log-device">{{ row.deviceCode }}</span>
                <span class="target-log-rule" :title="row.ruleCode">{{ row.ruleName }}</span>
              </template>
              <template #cell-status="{ row }"><StatusTag :status="row.status" on="成功" off="失败"/></template>
              <template #cell-durationMs="{ row }"><span class="tnum">{{ row.durationMs }} ms</span></template>
              <template #cell-payload="{ row }"><code class="target-log-payload" :title="row.errorMsg || row.payload">{{ row.errorMsg || row.payload }}</code></template>
            </DataTable>
            <Pagination :total="logs.total.value" :page="logs.page.value" :page-size="logs.pageSize.value" :sizes="[5, 10, 20, 50]" @update:page="logs.setPage($event)" @update:page-size="logs.setPageSize($event)"/>
          </template>
        </section>
      </div>

      <div v-else-if="list.loading.value" class="forward-target-state">正在读取转发目标…</div>
      <div v-else-if="list.rows.value.length" ref="cardGrid" class="forward-target-grid">
        <article
          v-for="row in list.rows.value" :key="row.id"
          :class="['forward-target-card', 'lift', protocolClass(row.protocol)]"
          role="button" tabindex="0"
          :aria-label="`查看${row.name}的详情与转发记录`"
          @click="openDetail(row)"
          @keydown.enter.prevent="openDetail(row)"
          @keydown.space.prevent="openDetail(row)"
        >
          <div class="forward-target-rail" aria-hidden="true"><span/><span/><span/></div>
          <header class="forward-target-head">
            <span class="forward-target-icon"><Icon :name="row.protocol === 'http' ? 'link' : 'upload'" :size="20"/></span>
            <div class="forward-target-protocol"><strong>{{ row.protocol.toUpperCase() }}</strong><span>{{ protocolHint(row.protocol) }}</span></div>
            <StatusTag :status="row.status" on="启用" off="停用"/>
          </header>
          <div class="forward-target-name"><h3>{{ row.name }}</h3><p>{{ row.organization }}</p></div>
          <code class="forward-target-address" :title="address(row)">{{ address(row) }}</code>
          <dl class="forward-target-contact">
            <div><dt>负责人</dt><dd>{{ row.contactPerson }}</dd></div>
            <div><dt>联系方式</dt><dd>{{ row.contactPhone }}</dd></div>
          </dl>
          <p class="forward-target-remark" :title="row.remark ?? ''">{{ row.remark || '未填写备注' }}</p>
          <footer class="forward-target-actions" @click.stop>
            <PermissionButton perm="data:forward-target:edit" size="sm" icon="link" @click="openBinding(row)">绑定规则</PermissionButton>
            <PermissionButton perm="data:forward-target:edit" size="sm" variant="ghost" icon="edit" @click="openEdit(row)">编辑</PermissionButton>
            <PermissionButton perm="data:forward-target:remove" size="sm" variant="text" icon-only icon="trash" label="删除目标" danger @click="remove(row)"/>
            <span class="forward-target-open" aria-hidden="true"><Icon name="chevronRight" :size="14"/></span>
          </footer>
        </article>
      </div>
      <EmptyState v-else title="暂无转发目标" desc="创建接收方并配置 TCP、UDP 或 HTTP 地址。" icon="link"/>
    </template>

    <FormDialog :open="formOpen" :title="form.id ? '编辑转发目标' : '新增转发目标'" :saving="saving" @close="formOpen = false" @submit="submit">
      <Field label="目标名称" required><TextInput v-model="form.name" :maxlength="100" placeholder="如：市水利局数据平台"/></Field>
      <Field label="单位名称" required><TextInput v-model="form.organization" :maxlength="200" placeholder="接收单位全称"/></Field>
      <Field label="负责人" required><TextInput v-model="form.contactPerson" :maxlength="64" placeholder="联系人姓名"/></Field>
      <Field label="联系方式" required><TextInput v-model="form.contactPhone" :maxlength="32" placeholder="手机号或座机"/></Field>
      <Field label="转发方式" required><Select v-model="form.protocol" :options="protocolOptions"/></Field>
      <Field label="状态"><Select v-model="form.status" :options="[{label: '启用', value: 1}, {label: '停用', value: 0}]"/></Field>
      <template v-if="form.protocol !== 'http'">
        <Field label="IP 地址" required><TextInput v-model="form.ip" :maxlength="100" placeholder="如：192.168.1.20"/></Field>
        <Field label="端口" required><TextInput v-model="form.port" type="number" min="1" max="65535" placeholder="1–65535"/></Field>
        <Field label="报文结尾" span>
          <Select v-model="form.suffix" :options="suffixOptions"/>
          <p class="suffix-hint">接收方按行解析（多数调试工具、逐行读的采集程序）时选换行；平台把整段报文当 JSON 解析时保持「不追加」。</p>
        </Field>
      </template>
      <Field v-else label="完整 API 地址" required span><TextInput v-model="form.apiUrl" :maxlength="1000" placeholder="https://example.com/api/device-data"/></Field>
      <Field label="备注" span><TextInput v-model="form.remark" multiline :rows="2" :maxlength="500" placeholder="接收范围或联调说明"/></Field>
      <p v-if="formError" class="thing-form-error" role="alert">{{ formError }}</p>
    </FormDialog>

    <Modal :open="bindingOpen" :title="`绑定转发规则${bindingTarget ? ` · ${bindingTarget.name}` : ''}`" sub="勾选的规则会把设备上数报文发送到当前目标；取消勾选即解除绑定。" :width="760" @close="bindingOpen = false">
      <Field label="筛选规则"><TextInput v-model="ruleKeyword" icon="search" placeholder="转发名称 / 编码" clearable/></Field>
      <div class="forward-binding-meta">已选择 <b>{{ selectedRuleIds.length }}</b> 条规则</div>
      <div v-if="bindingLoading" class="forward-target-state">正在读取转发规则…</div>
      <div v-else-if="visibleRules.length" class="forward-rule-options">
        <label v-for="rule in visibleRules" :key="rule.id" class="forward-rule-option" :class="{ 'is-selected': selectedRuleIds.includes(rule.id) }">
          <Checkbox :model-value="selectedRuleIds.includes(rule.id)" :label="`绑定${rule.name}`" @update:model-value="setRule(rule.id, $event)"/>
          <span><strong>{{ rule.name }}</strong><code>{{ rule.code }}</code></span>
          <StatusTag :status="rule.enabled" on="启用" off="停用"/>
        </label>
      </div>
      <EmptyState v-else title="没有可选规则" desc="请先在转发列表中创建规则。" icon="upload"/>
      <template #footer><Button variant="ghost" :disabled="bindingSaving" @click="bindingOpen = false">取消</Button><Button variant="primary" icon="check" :loading="bindingSaving" :disabled="bindingLoading" @click="saveBinding">保存绑定</Button></template>
    </Modal>
  </ListPage>
</template>

<style scoped>
.forward-target-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(255px,1fr)); gap:14px; }
.forward-target-card { --target-bg:var(--cat-2-bg); --target-ink:var(--cat-2-ink); position:relative; display:flex; flex-direction:column; min-width:0; min-height:310px; padding:18px; overflow:hidden; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface-solid); box-shadow:var(--e1); cursor:pointer; transition:border-color .22s var(--ease-premium), box-shadow .22s var(--ease-premium); }
.forward-target-card:hover { border-color:color-mix(in srgb,var(--target-ink) 34%,var(--line)); box-shadow:var(--e2); }
.forward-target-card:focus-visible { outline:2px solid var(--focus); outline-offset:2px; }
.forward-target-card.is-tcp, .target-profile.is-tcp { --target-bg:var(--cat-3-bg); --target-ink:var(--cat-3-ink); }
.forward-target-card.is-udp, .target-profile.is-udp { --target-bg:var(--cat-5-bg); --target-ink:var(--cat-5-ink); }
.forward-target-rail { position:absolute; top:0; right:18px; left:18px; display:grid; grid-template-columns:2fr 1fr 36px; gap:4px; height:3px; }
.forward-target-rail span { background:var(--target-ink); opacity:.72; }
.forward-target-rail span:nth-child(2) { opacity:.32; }
.forward-target-rail span:nth-child(3) { opacity:.14; }
.forward-target-head { display:flex; align-items:center; gap:11px; }
.forward-target-icon { display:grid; flex:none; place-items:center; width:42px; height:42px; border-radius:var(--r-sm); background:var(--target-bg); color:var(--target-ink); }
.forward-target-protocol { display:flex; flex:1; flex-direction:column; gap:2px; }
.forward-target-protocol strong { color:var(--target-ink); font:650 15px var(--font-mono); letter-spacing:.06em; }
.forward-target-protocol span { color:var(--ink-soft); font-size:11px; }
.forward-target-name { margin:20px 0 12px; }
.forward-target-name h3 { margin:0; overflow:hidden; color:var(--ink); font-size:18px; font-weight:650; text-overflow:ellipsis; white-space:nowrap; }
.forward-target-name p { margin:6px 0 0; overflow:hidden; color:var(--ink-muted); font-size:13px; text-overflow:ellipsis; white-space:nowrap; }
.forward-target-address { display:block; padding:11px 12px; overflow:hidden; border:1px solid var(--line); border-radius:var(--r-xs); background:var(--groove-bg); color:var(--ink); font:11px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.forward-target-contact { display:grid; grid-template-columns:1fr 1.3fr; gap:12px; margin:16px 0 0; }
.forward-target-contact div { min-width:0; }
.forward-target-contact dt { color:var(--ink-soft); font-size:11px; }
.forward-target-contact dd { margin:5px 0 0; overflow:hidden; color:var(--ink-muted); font-size:13px; text-overflow:ellipsis; white-space:nowrap; }
.forward-target-remark { flex:1; margin:14px 0; overflow:hidden; color:var(--ink-soft); font-size:12px; line-height:1.6; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; }
.forward-target-actions { display:flex; align-items:center; gap:6px; padding-top:12px; border-top:1px solid var(--line); }
.forward-target-open { display:inline-flex; align-items:center; margin-left:auto; color:var(--ink-faint); transition:color .2s var(--ease-premium), transform .2s var(--ease-premium); }
.forward-target-card:hover .forward-target-open { color:var(--target-ink); transform:translateX(1px); }
.forward-target-state { display:grid; min-height:260px; place-items:center; color:var(--ink-muted); }

/* ── 详情：左侧档案卡 + 右侧转发日志 ── */
.forward-target-detail { display:grid; grid-template-columns:minmax(280px,340px) minmax(0,1fr); gap:14px; align-items:stretch; }
.target-profile { --target-bg:var(--cat-2-bg); --target-ink:var(--cat-2-ink); position:relative; display:flex; flex-direction:column; min-width:0; padding:16px 18px 18px; overflow:hidden; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface-solid); box-shadow:var(--e1); }
.target-profile-crumbs { display:flex; align-items:center; gap:6px; margin:-2px 0 12px -4px; font-size:12px; }
.target-crumb { min-width:0; padding:3px 6px; border:0; border-radius:999px; background:none; color:var(--ink-muted); font:inherit; cursor:pointer; transition:color .2s var(--ease-premium); }
.target-crumb:hover { color:var(--blue); }
.target-crumb.is-current { overflow:hidden; color:var(--ink); font-weight:650; text-overflow:ellipsis; white-space:nowrap; cursor:default; }
.target-crumb-sep { color:var(--ink-faint); }
.target-profile-name { margin:16px 0 0; overflow:hidden; color:var(--ink); font-size:20px; font-weight:650; text-overflow:ellipsis; white-space:nowrap; }
.target-profile-org { display:flex; align-items:center; gap:6px; margin:7px 0 14px; overflow:hidden; color:var(--ink-muted); font-size:13px; text-overflow:ellipsis; white-space:nowrap; }
.target-profile-facts { display:grid; grid-template-columns:1fr 1fr; gap:0 14px; margin:16px 0 0; }
.target-profile-facts div { min-width:0; padding:9px 0; border-bottom:1px solid var(--line); }
.target-profile-facts .is-block { grid-column:1/-1; }
.target-profile-facts dt { margin-bottom:5px; color:var(--ink-soft); font-size:11px; }
.target-profile-facts dd { margin:0; overflow-wrap:anywhere; color:var(--ink); font-size:13px; line-height:1.55; }
.target-profile-foot { display:grid; gap:12px; margin-top:auto; padding-top:14px; border-top:1px solid var(--line); }
.target-profile-actions { display:flex; align-items:center; gap:6px; }
.target-probe { display:grid; gap:3px; min-width:0; margin:0; padding:9px 11px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); }
.target-probe-status { display:flex; align-items:center; gap:6px; font-size:12px; font-weight:620; }
.target-probe-status i { width:6px; height:6px; border-radius:999px; background:currentColor; }
.target-probe.is-ok .target-probe-status { color:var(--leaf-text); }
.target-probe.is-fail .target-probe-status { color:var(--red-text); }
.target-probe-meta { color:var(--ink-soft); font:11px var(--font-mono); }
.target-probe-payload { overflow:hidden; color:var(--ink-muted); font:11px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.suffix-hint { margin:6px 0 0; color:var(--ink-soft); font-size:12px; line-height:1.55; }

.target-logs { display:flex; flex-direction:column; min-width:0; padding:16px 18px 12px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface-solid); }
.target-logs-head { display:grid; gap:10px; margin-bottom:12px; }
.target-logs-bar { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.target-logs-title { display:flex; align-items:baseline; gap:10px; min-width:0; }
.target-logs-title h3 { margin:0; color:var(--ink); font-size:15px; font-weight:650; }
.target-logs-title span { color:var(--ink-soft); font-size:12px; }
.target-logs-title b { color:var(--ink); font-family:var(--font-mono); font-weight:600; }
.target-logs-actions { display:flex; flex:none; align-items:center; gap:6px; }
.target-logs-tools { display:flex; align-items:center; gap:8px; }
.target-log-filter { flex:1; min-width:0; }
.target-log-filter :deep(.input-shell) { width:100%; min-height:32px; }
.target-log-status { flex:none; width:124px; }
.target-log-status :deep(.input-shell) { width:100%; min-height:32px; }
.target-logs-hint { margin:0; padding:26px 0; color:var(--ink-soft); font-size:12.5px; text-align:center; }
/* 日志表按容器宽度等分列宽，长报文单行省略，不出现横向滚动 */
.target-logs :deep(.table) { table-layout:fixed; min-width:0; }
.target-log-device { display:block; overflow:hidden; color:var(--ink); font:11.5px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.target-log-rule { display:block; margin-top:3px; overflow:hidden; color:var(--ink-soft); font-size:11px; text-overflow:ellipsis; white-space:nowrap; }
.target-log-payload { display:block; overflow:hidden; color:var(--ink-muted); font:11px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
/* 分页贴齐表格左右边界，不再叠一层卡片内边距；卡片等高时分页沉到底部 */
.target-logs :deep(.pager) { margin-top:auto; padding:12px 0 2px; }
.forward-binding-meta { margin:14px 0 10px; color:var(--ink-soft); font-size:12px; }
.forward-binding-meta b { color:var(--blue); font:600 15px var(--font-mono); }
/* 同上：留出焦点环空间，避免首/末条与左右两侧被滚动容器裁切 */
.forward-rule-options { display:flex; flex-direction:column; gap:8px; max-height:430px; margin:-4px; padding:6px; overflow:auto; }
.forward-rule-option { display:flex; align-items:center; gap:10px; padding:12px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); cursor:pointer; }
.forward-rule-option.is-selected { border-color:color-mix(in srgb,var(--blue) 40%,var(--line)); background:var(--blue-soft); }
.forward-rule-option > span:nth-child(2) { display:flex; flex:1; flex-direction:column; min-width:0; gap:4px; }
.forward-rule-option strong { color:var(--ink); font-size:13px; }
.forward-rule-option code { overflow:hidden; color:var(--ink-soft); font:11px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.forward-rule-option:focus-within { outline:2px solid var(--focus); outline-offset:2px; }
@media (max-width:520px) { .forward-target-grid { grid-template-columns:1fr; } }
@media (max-width:1280px) { .forward-target-detail { grid-template-columns:1fr; } .target-profile-facts { grid-template-columns:1fr 1fr; } }
@media (prefers-reduced-motion:reduce) { .forward-target-card { scroll-behavior:auto; } .forward-target-card:hover .forward-target-open { transform:none; } }
</style>
