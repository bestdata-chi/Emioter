<script setup lang="ts">
import {computed, reactive, ref} from 'vue'
import {type Column, Field, Modal, Select, StatusTag, TextInput, DataTable, Pagination} from '@/components/ui'
import {FormDialog, ListPage, PermissionButton} from '@/components/business'
import {networkApi, type NetworkConnectionRow, type NetworkProtocol, type NetworkRow, type NetworkType, type NetworkWriteRequest} from '@/api'
import {useListPage} from '@/composables/list'
import {confirm} from '@/composables/confirm'
import {pushToast, toastError} from '@/composables/toast'
import {useDeviceStatus} from '@/composables/deviceStatus'

type NetworkForm = {
  id?: number;
  name: string;
  type: NetworkType;
  protocol: NetworkProtocol;
  port: number | null;
  status: number;
  remark: string;
  framingMode: string;
  delimiter: string;
  frameLength: number | null;
  lengthFieldOffset: number | null;
  lengthFieldLength: number | null;
  maxDatagramBytes: number | null;
  brokerHost: string;
  brokerPort: number | null;
  clientId: string
}
const blank = (): NetworkForm => ({
  name: '',
  type: 'tcp',
  protocol: 'json_passthrough',
  port: null,
  status: 1,
  remark: '',
  framingMode: 'none',
  delimiter: '',
  frameLength: null,
  lengthFieldOffset: 0,
  lengthFieldLength: 2,
  maxDatagramBytes: 65507,
  brokerHost: '',
  brokerPort: 1883,
  clientId: ''
})
const list = useListPage<NetworkRow, { keyword: string; type: string; status: string }>({
  query: {keyword: '', type: '', status: ''},
  fetch: params => networkApi.list(params),
  exporter: params => networkApi.export(params),
  exportName: '网络组件列表.csv',
})
useDeviceStatus(() => { void list.load() })
const columns: Column[] = [
  {key: 'name', title: '组件名称', minWidth: 180},
  {key: 'type', title: '传输类型', width: 100},
  {key: 'protocol', title: '协议', width: 120},
  {key: 'listenPort', title: '监听端口', width: 110},
  {key: 'status', title: '状态', width: 90},
  {key: 'connectionStatus', title: '连接状态', width: 110},
  {key: 'connectedCount', title: '已连接', width: 100},
  {key: 'createTime', title: '创建时间', minWidth: 150},
  {key: 'actions', title: '操作', width: 120, className: 'col-actions'},
]
const open = ref(false)
const saving = ref(false)
const form = reactive<NetworkForm>(blank())
const formError = ref('')
const credential = ref<{ username: string; password: string; clientId: string } | null>(null)
const typeOptions = [{label: 'TCP', value: 'tcp'}, {label: 'UDP', value: 'udp'}, {label: 'MQTT', value: 'mqtt'}]
const framingOptions = [{label: '不拆包', value: 'none'}, {label: '分隔符', value: 'delimiter'}, {label: '固定长度', value: 'fixed_length'}, {label: '长度字段', value: 'length_field'}]
const isListen = computed(() => form.type === 'tcp' || form.type === 'udp')
const selectedType = (type: string) => type === 'tcp' ? 'TCP' : type === 'udp' ? 'UDP' : 'MQTT'
const ledgerOpen = ref(false)
const ledgerNetwork = ref<NetworkRow | null>(null)
const ledgerRows = ref<NetworkConnectionRow[]>([])
const ledgerTotal = ref(0)
const ledgerPage = ref(1)
const ledgerIp = ref('')
const ledgerConnected = ref('1')
const ledgerColumns: Column[] = [
  {key: 'transportType', title: '类型', width: 80}, {key: 'remoteIp', title: '客户端 IP', minWidth: 130},
  {key: 'username', title: '用户名', minWidth: 110}, {key: 'clientId', title: 'Client ID', minWidth: 130},
  {key: 'connectedAt', title: '连接时间', minWidth: 150}, {key: 'disconnectedAt', title: '断开时间', minWidth: 150},
]

async function showLedger(row: NetworkRow, page = 1) {
  ledgerNetwork.value = row
  ledgerPage.value = page
  ledgerOpen.value = true
  try {
    const result = await networkApi.connections(row.id, {
      pageNum: page, pageSize: 10, ip: ledgerIp.value.trim(),
      connected: ledgerConnected.value === '' ? '' : Number(ledgerConnected.value),
    })
    ledgerRows.value = result.rows
    ledgerTotal.value = result.total
  } catch (error) { toastError(error, '连接记录读取失败') }
}

function openLedger(row: NetworkRow) {
  ledgerIp.value = ''
  ledgerConnected.value = '1'
  void showLedger(row)
}

function fromConfig(row: NetworkRow) {
  const config = typeof row.config === 'string' ? JSON.parse(row.config) : row.config
  const framing = (config.framing ?? {}) as Record<string, unknown>
  Object.assign(form, blank(), {
    id: row.id, name: row.name, type: row.type, protocol: row.protocol ?? 'json_passthrough', port: row.listenPort, status: row.status, remark: row.remark ?? '',
    framingMode: String(framing.mode ?? 'none'), delimiter: String(framing.delimiter ?? ''),
    frameLength: framing.frameLength == null ? null : Number(framing.frameLength),
    lengthFieldOffset: framing.lengthFieldOffset == null ? 0 : Number(framing.lengthFieldOffset),
    lengthFieldLength: framing.lengthFieldLength == null ? 2 : Number(framing.lengthFieldLength),
    maxDatagramBytes: config.maxDatagramBytes == null ? 65507 : Number(config.maxDatagramBytes),
    brokerHost: String(config.brokerHost ?? ''), brokerPort: Number(config.brokerPort ?? 1883), clientId: String(config.clientId ?? ''),
  })
}

function create() {
  Object.assign(form, blank());
  formError.value = '';
  open.value = true
}

function edit(row: NetworkRow) {
  fromConfig(row);
  formError.value = '';
  open.value = true
}

function request(): NetworkWriteRequest {
  let config: Record<string, unknown>
  if (form.type === 'tcp') {
    const framing: Record<string, unknown> = {mode: form.framingMode}
    if (form.framingMode === 'delimiter') framing.delimiter = form.delimiter
    if (form.framingMode === 'fixed_length') framing.frameLength = form.frameLength
    if (form.framingMode === 'length_field') {
      framing.lengthFieldOffset = form.lengthFieldOffset;
      framing.lengthFieldLength = form.lengthFieldLength
    }
    config = {port: Number(form.port), framing}
  } else if (form.type === 'udp') config = {port: Number(form.port), maxDatagramBytes: Number(form.maxDatagramBytes)}
  else config = {brokerHost: form.brokerHost.trim(), brokerPort: Number(form.brokerPort), clientId: form.clientId.trim()}
  return {name: form.name.trim(), type: form.type, protocol: form.protocol, config, status: form.status, remark: form.remark.trim() || null}
}

async function submit() {
  formError.value = ''
  if (!form.name.trim()) {
    formError.value = '请填写网络组件名称';
    return
  }
  if (isListen.value && (!form.port || form.port < 1 || form.port > 65535)) {
    formError.value = '监听端口须为 1 至 65535';
    return
  }
  if (form.type === 'tcp' && form.framingMode === 'delimiter' && !form.delimiter) {
    formError.value = '请填写拆包分隔符';
    return
  }
  if (form.type === 'tcp' && form.framingMode === 'fixed_length' && (!form.frameLength || form.frameLength < 1)) {
    formError.value = '固定包长须大于 0';
    return
  }
  if (form.type === 'mqtt' && (!form.brokerHost.trim() || !form.clientId.trim() || !form.brokerPort)) {
    formError.value = '请填写 MQTT 服务地址、端口和 Client ID';
    return
  }
  saving.value = true
  try {
    const result = form.id == null ? await networkApi.create(request()) : await networkApi.update(form.id, request())
    if (result.username && result.password && result.clientId) credential.value = {username: result.username, password: result.password, clientId: result.clientId}
    else pushToast(form.id == null ? '网络组件已新增' : '网络组件已更新')
    open.value = false
    await list.load()
  } catch (error) {
    toastError(error, '网络组件保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: NetworkRow) {
  if (!await confirm({title: '删除网络组件', message: '确认删除「' + row.name + '」吗？已被设备使用的组件不能删除。', confirmText: '删除', danger: true})) return
  try {
    await networkApi.remove(row.id);
    pushToast('网络组件已删除');
    await list.load()
  } catch (error) {
    toastError(error, '网络组件删除失败')
  }
}
</script>

<template>
  <ListPage title="网络组件" desc="管理设备接入使用的 TCP、UDP 与 MQTT 传输配置。" table-title="网络组件列表" :list="list" :columns="columns" :min-width="900">
    <template #actions>
      <PermissionButton perm="data:network:add" variant="primary" icon="plus" @click="create">新增网络组件</PermissionButton>
    </template>
    <template #search>
      <Field label="组件名称" wide>
        <TextInput v-model="list.query.keyword" icon="search" placeholder="输入名称查询" clearable @enter="list.search()"/>
      </Field>
      <Field label="传输类型"><Select v-model="list.query.type" :options="[{ label: '全部类型', value: '' }, ...typeOptions]"/></Field>
      <Field label="状态"><Select v-model="list.query.status" :options="[{ label: '全部状态', value: '' }, { label: '启用', value: '1' }, { label: '停用', value: '0' }]"/></Field>
    </template>
    <template #cell-name="{ row }"><span class="cell-title">{{ row.name }}</span></template>
    <template #cell-type="{ row }">{{ selectedType(row.type) }}</template>
    <template #cell-protocol="{ row }">{{ row.protocol === 'json_passthrough' ? 'JSON透传' : row.protocol === 'SL651' ? 'SL651水文协议' : row.protocol }}</template>
    <template #cell-listenPort="{ row }"><span class="tnum">{{ row.listenPort ?? '客户端' }}</span></template>
    <template #cell-status="{ row }">
      <StatusTag :status="row.status"/>
    </template>
    <template #cell-connectionStatus="{ row }">
      <StatusTag :status="row.connectionStatus" on="已连接" off="未连接" />
    </template>
    <template #cell-connectedCount="{ row }"><button class="network-count" type="button" :aria-label="`查看${row.name}连接记录`" @click="openLedger(row)">{{ row.connectedCount }} 个</button></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="data:network:edit" icon-only icon="edit" label="编辑" @click="edit(row)"/>
        <PermissionButton perm="data:network:remove" icon-only icon="trash" label="删除" danger @click="remove(row)"/>
      </div>
    </template>
    <FormDialog :open="open" :title="form.id == null ? '新增网络组件' : '编辑网络组件'" :saving="saving" @close="open = false" @submit="submit">
      <Field label="组件名称" required>
        <TextInput v-model="form.name" :maxlength="100" placeholder="如：一号采集网关"/>
      </Field>
      <Field label="传输类型" required><Select v-model="form.type" :options="typeOptions"/></Field>
      <Field label="协议" required><Select v-model="form.protocol" :options="[{ label: 'JSON透传', value: 'json_passthrough' },{ label: 'SL651水文协议', value: 'SL651' }]"/></Field>
      <Field v-if="isListen" label="监听端口" required>
        <TextInput v-model="form.port" type="number" min="1" max="65535" placeholder="1–65535"/>
      </Field>
      <template v-if="form.type === 'tcp'">
        <Field label="拆包方式"><Select v-model="form.framingMode" :options="framingOptions"/></Field>
        <Field v-if="form.framingMode === 'delimiter'" label="分隔符" required>
          <TextInput v-model="form.delimiter" :maxlength="32" placeholder="例如：换行符 \\n"/>
        </Field>
        <Field v-if="form.framingMode === 'fixed_length'" label="固定包长" required>
          <TextInput v-model="form.frameLength" type="number" min="1"/>
        </Field>
        <template v-if="form.framingMode === 'length_field'">
          <Field label="长度字段偏移">
            <TextInput v-model="form.lengthFieldOffset" type="number" min="0"/>
          </Field>
          <Field label="长度字段字节数">
            <TextInput v-model="form.lengthFieldLength" type="number" min="1" max="4"/>
          </Field>
        </template>
      </template>
      <Field v-if="form.type === 'udp'" label="最大数据报字节数">
        <TextInput v-model="form.maxDatagramBytes" type="number" min="1" max="65507"/>
      </Field>
      <template v-if="form.type === 'mqtt'">
        <Field label="MQTT 服务地址" required>
          <TextInput v-model="form.brokerHost" placeholder="localhost 或 broker 域名"/>
        </Field>
        <Field label="MQTT 服务端口" required>
          <TextInput v-model="form.brokerPort" type="number" min="1" max="65535"/>
        </Field>
        <Field label="Client ID" required>
          <TextInput v-model="form.clientId" :maxlength="128"/>
        </Field>
      </template>
      <Field label="状态"><Select v-model="form.status" :options="[{ label: '启用', value: 1 }, { label: '停用', value: 0 }]"/></Field>
      <Field label="备注" span>
        <TextInput v-model="form.remark" multiline :rows="2" :maxlength="500"/>
      </Field>
      <p v-if="formError" class="thing-form-error" role="alert">{{ formError }}</p>
    </FormDialog>
    <FormDialog :open="!!credential" title="MQTT 接入凭据" sub="密码仅在此显示一次，请立即保存到安全位置。" submit-text="我已保存" @close="credential = null" @submit="credential = null">
      <Field label="用户名">
        <TextInput :model-value="credential?.username" readonly/>
      </Field>
      <Field label="密码">
        <TextInput :model-value="credential?.password" readonly/>
      </Field>
      <Field label="Client ID">
        <TextInput :model-value="credential?.clientId" readonly/>
      </Field>
    </FormDialog>
    <Modal :open="ledgerOpen" :title="`${ledgerNetwork?.name ?? '网络组件'}连接记录`" sub="查看当前在线客户端与历史连接" :width="1180" @close="ledgerOpen = false">
      <div class="ledger-filters">
        <Field label="客户端 IP">
          <TextInput v-model="ledgerIp" placeholder="输入 IP 查询" clearable @enter="ledgerNetwork && showLedger(ledgerNetwork)" />
        </Field>
        <Field label="连接状态">
          <Select v-model="ledgerConnected" :options="[{label: '连接中', value: '1'}, {label: '已断开', value: '0'}, {label: '全部状态', value: ''}]" />
        </Field>
        <button class="ledger-search" type="button" @click="ledgerNetwork && showLedger(ledgerNetwork)">查询</button>
      </div>
      <DataTable :columns="ledgerColumns" :data="ledgerRows" row-key="id" empty-text="暂无连接记录">
        <template #cell-transportType="{ row }">{{ row.transportType.toUpperCase() }}</template>
        <template #cell-disconnectedAt="{ row }">{{ row.disconnectedAt ?? '连接中' }}</template>
      </DataTable>
      <Pagination v-if="ledgerTotal > 10" :page="ledgerPage" :page-size="10" :total="ledgerTotal" @update:page="showLedger(ledgerNetwork!, $event)" />
    </Modal>
  </ListPage>
</template>

<style scoped>
.network-count { border: 0; padding: 3px 8px; border-radius: 999px; background: var(--surface-raised); color: var(--accent); font: inherit; cursor: pointer; }
.network-count:hover { text-decoration: underline; }
.network-count:focus-visible { outline: 2px solid var(--focus-ring); outline-offset: 2px; }
.ledger-filters { display: flex; align-items: end; gap: 14px; margin-bottom: 18px; }
.ledger-filters :deep(.field) { min-width: 180px; }
.ledger-search { min-height: 38px; padding: 0 18px; border: 1px solid var(--line); border-radius: 10px; background: var(--surface-raised); color: var(--text); font: inherit; cursor: pointer; }
.ledger-search:hover { border-color: var(--accent); color: var(--accent); }
.ledger-search:focus-visible { outline: 2px solid var(--focus-ring); outline-offset: 2px; }
@media (max-width: 720px) { .ledger-filters { align-items: stretch; flex-direction: column; } }
</style>
