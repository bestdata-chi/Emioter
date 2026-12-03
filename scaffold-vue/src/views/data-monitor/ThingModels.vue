<script setup lang="ts">
import { ref, watch } from 'vue'
import { Field, Modal, Segmented, Select, TextInput, type Column } from '@/components/ui'
import { FormDialog, ListPage, PermissionButton, ThingModelNodeEditor, ThingModelNodeView } from '@/components/business'
import ThingModelStarMap from '@/components/business/ThingModelStarMap.vue'
import { thingModelApi, type CalculationOption, type ThingModelNode, type ThingModelRow } from '@/api'
import { useListPage } from '@/composables/list'
import { useViewMode } from '@/composables/view'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'

const list = useListPage<ThingModelRow, { keyword: string; dataType: string }>({
  query: { keyword: '', dataType: '' },
  fetch: params => thingModelApi.list(params),
  exporter: params => thingModelApi.export(params),
  exportName: '物模型列表.csv',
})
const columns: Column[] = [
  { key: 'name', title: '名称', minWidth: 190 },
  { key: 'code', title: '编码', minWidth: 160 },
  { key: 'dataType', title: '数据类型', width: 100 },
  { key: 'sourceType', title: '来源', width: 100 },
  { key: 'unit', title: '单位', width: 90 },
  { key: 'childCount', title: '子节点', width: 90, align: 'right' },
  { key: 'createTime', title: '创建时间', minWidth: 150 },
  { key: 'actions', title: '操作', width: 140, className: 'col-actions' },
]

const view = useViewMode('thing-models', 'star', ['star', 'table'] as const, 'table')
const views = [{ label: '星图', value: 'star' as const }, { label: '表格', value: 'table' as const }]

const formOpen = ref(false)
const saving = ref(false)
const loadingDetail = ref(false)
const formId = ref<number | null>(null)
const form = ref<ThingModelNode>(emptyNode())
const formError = ref('')
const calculationOptions = ref<CalculationOption[]>([])
const calculationOptionsLoading = ref(false)
const detail = ref<ThingModelNode | null>(null)
const starDetail = ref<ThingModelNode | null>(null)
const starLoading = ref(false)
const starRows = ref<ThingModelRow[]>([])
const starRowsLoading = ref(false)
let starRequest = 0
let starListRequest = 0
let calculationOptionsRequest = 0

async function loadCalculationOptions() {
  const request = ++calculationOptionsRequest
  calculationOptionsLoading.value = true
  try {
    const options = await thingModelApi.calculationOptions()
    if (request === calculationOptionsRequest) calculationOptions.value = options
  } catch (error) {
    if (request === calculationOptionsRequest) toastError(error, '可计算物模型加载失败')
  } finally {
    if (request === calculationOptionsRequest) calculationOptionsLoading.value = false
  }
}

async function loadStarRows() {
  const request = ++starListRequest
  starRowsLoading.value = true
  try {
    const rows: ThingModelRow[] = []
    let page = 1
    let total = 0
    do {
      const result = await thingModelApi.list({ pageNum: page, pageSize: 100 })
      if (request !== starListRequest) return
      rows.push(...result.rows)
      total = result.total
      page++
    } while (rows.length < total)
    starRows.value = rows
  } catch (error) {
    if (request === starListRequest) toastError(error, '物模型星图加载失败')
  } finally {
    if (request === starListRequest) starRowsLoading.value = false
  }
}
watch(view, mode => {
  if (mode === 'star') loadStarRows()
  else { starRequest++; starListRequest++; starDetail.value = null; starLoading.value = false; starRowsLoading.value = false }
}, { immediate: true })

async function selectStar(row: ThingModelRow) {
  const request = ++starRequest
  starDetail.value = null
  starLoading.value = true
  try {
    const result = await thingModelApi.detail(row.id)
    if (request === starRequest) starDetail.value = result
  } catch (error) {
    if (request === starRequest) toastError(error, '物模型详情加载失败')
  } finally {
    if (request === starRequest) starLoading.value = false
  }
}

function emptyNode(): ThingModelNode {
  return { code: '', name: '', dataType: 'number', numberType: 'double', sourceType: 'report',
    fixedValue: null, formula: null, unit: null, unitName: null, minValue: null, maxValue: null, stepValue: null,
    accessMode: 'r', required: false, sort: 0, remark: null, children: [] }
}

function openCreate() {
  formId.value = null
  form.value = emptyNode()
  formError.value = ''
  formOpen.value = true
  void loadCalculationOptions()
}

async function loadDetail(row: ThingModelRow, edit: boolean) {
  if (loadingDetail.value) return
  loadingDetail.value = true
  try {
    const result = await thingModelApi.detail(row.id)
    if (edit) {
      formId.value = row.id
      form.value = result
      formError.value = ''
      formOpen.value = true
      void loadCalculationOptions()
    } else {
      detail.value = result
    }
  } catch (error) {
    toastError(error, '物模型详情加载失败')
  } finally {
    loadingDetail.value = false
  }
}

function validateNode(node: ThingModelNode, depth = 1): string | null {
  if (depth > 8) return '最多支持 8 层物模型'
  if (!/^[A-Za-z][A-Za-z0-9_]{0,49}$/.test(node.code.trim())) return '编码须以字母开头，且只含字母、数字、下划线，最多 50 字符'
  if (['set', 'get', 'post', 'property', 'event', 'time', 'value'].includes(node.code.trim().toLowerCase())) return '编码是物模型保留字'
  if (!node.name.trim()) return '请填写属性名称'
  if (node.dataType === 'struct') {
    if (!node.children.length) return `结构体「${node.name}」至少需要一个数字叶子节点`
    const codes = new Set<string>()
    for (const child of node.children) {
      const code = child.code.trim().toLowerCase()
      if (codes.has(code)) return `结构体「${node.name}」下存在重复编码`
      codes.add(code)
      const error = validateNode(child, depth + 1)
      if (error) return error
    }
  } else {
    if (node.children.length) return `数字属性「${node.name}」不能包含子节点`
    if (node.sourceType === 'fixed' && node.fixedValue == null) return `请填写「${node.name}」的固定值`
    if (node.sourceType === 'calculated' && !node.formula?.trim()) return `请配置「${node.name}」的计算公式`
    if (node.minValue != null && node.maxValue != null && node.minValue > node.maxValue) return `「${node.name}」的最小值不能大于最大值`
    if (node.stepValue != null && node.stepValue <= 0) return `「${node.name}」的步长必须大于零`
    if (node.fixedValue != null && ((node.minValue != null && node.fixedValue < node.minValue) || (node.maxValue != null && node.fixedValue > node.maxValue))) return `「${node.name}」的固定值超出范围`
    if (node.numberType === 'int32' && [node.fixedValue, node.minValue, node.maxValue, node.stepValue].some(value => value != null && (!Number.isInteger(value) || value < -2147483648 || value > 2147483647))) return `「${node.name}」的 int32 规格须为 32 位整数`
  }
  return null
}

function countNodes(node: ThingModelNode): number {
  return 1 + node.children.reduce((sum, child) => sum + countNodes(child), 0)
}

async function submit() {
  formError.value = validateNode(form.value) || (countNodes(form.value) > 500 ? '物模型节点不能超过 500 个' : '')
  if (formError.value) return
  saving.value = true
  try {
    if (formId.value != null) {
      await thingModelApi.update(formId.value, form.value)
      pushToast('物模型已更新')
    } else {
      await thingModelApi.create(form.value)
      pushToast('物模型已新增')
    }
    formOpen.value = false
    await list.load()
    if (view.value === 'star') await loadStarRows()
    if (view.value === 'star' && formId.value != null && starDetail.value?.id === formId.value) {
      const updated = await thingModelApi.detail(formId.value)
      starDetail.value = updated
    }
  } catch (error) {
    toastError(error, '物模型保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: ThingModelRow) {
  if (!await confirm({ title: '删除物模型', message: `确认删除「${row.name}」及其所有子属性吗？`, confirmText: '删除', danger: true })) return
  try {
    await thingModelApi.remove(row.id)
    pushToast('物模型已删除')
    await list.load()
    if (view.value === 'star') await loadStarRows()
    if (starDetail.value?.id === row.id) starDetail.value = null
  } catch (error) {
    toastError(error, '物模型删除失败')
  }
}

async function batchRemove(ids: (string | number)[]) {
  if (!await confirm({ title: '批量删除物模型', message: `确认删除选中的 ${ids.length} 个物模型及其子属性吗？`, confirmText: '删除', danger: true })) return
  try {
    await Promise.all(ids.map(id => thingModelApi.remove(Number(id))))
    pushToast(`已删除 ${ids.length} 个物模型`)
  } catch (error) {
    toastError(error, '批量删除失败')
  } finally {
    await list.load()
    if (view.value === 'star') await loadStarRows()
  }
}
</script>

<template>
  <ListPage title="物模型"  table-title="物模型列表" :list="list" :columns="columns" selectable :min-width="1040" :alt-view="view === 'star'">
    <template #actions><Segmented v-model="view" label="物模型视图" :options="views" /><PermissionButton perm="data:thing-model:add" variant="primary" icon="plus" @click="openCreate">新增物模型</PermissionButton></template>
    <template #alt>
      <ThingModelStarMap :models="starRows" :loading="starRowsLoading" :detail="starDetail" :detail-loading="starLoading" @select="selectStar" @edit="loadDetail($event, true)" @remove="remove" />
    </template>
    <template #search>
      <Field label="关键词" wide><TextInput v-model="list.query.keyword" icon="search" placeholder="编码 / 名称" clearable @enter="list.search()" /></Field>
      <Field label="数据类型"><Select v-model="list.query.dataType" :options="[{ label: '全部类型', value: '' }, { label: '数字', value: 'number' }, { label: '结构体', value: 'struct' }]" /></Field>
    </template>
    <template #batch="{ ids }"><PermissionButton perm="data:thing-model:remove" variant="text" size="sm" danger @click="batchRemove(ids)">删除</PermissionButton></template>
    <template #cell-name="{ row }"><span class="cell-title">{{ row.name }}</span></template>
    <template #cell-code="{ row }"><span class="code-chip">{{ row.code }}</span></template>
    <template #cell-dataType="{ row }">{{ row.dataType === 'struct' ? '结构体' : '数字' }}</template>
    <template #cell-sourceType="{ row }">{{ row.dataType === 'struct' ? '—' : row.sourceType === 'fixed' ? '固定值' : row.sourceType === 'calculated' ? '计算值' : '设备上报' }}</template>
    <template #cell-unit="{ row }">{{ row.unit || '—' }}</template>
    <template #cell-childCount="{ row }"><span class="tnum">{{ row.childCount }}</span></template>
    <template #cell-createTime="{ row }"><span class="tnum soft">{{ row.createTime }}</span></template>
    <template #cell-actions="{ row }"><div class="row-actions">
      <PermissionButton perm="data:thing-model:list" icon-only icon="eye" label="查看结构" @click="loadDetail(row, false)" />
      <PermissionButton perm="data:thing-model:edit" icon-only icon="edit" label="编辑" @click="loadDetail(row, true)" />
      <PermissionButton perm="data:thing-model:remove" icon-only icon="trash" label="删除" danger @click="remove(row)" />
    </div></template>

    <FormDialog :open="formOpen" :title="formId == null ? '新增物模型' : '编辑物模型'" :width="1080" :saving="saving" @close="formOpen = false" @submit="submit">
      <ThingModelNodeEditor :node="form" :depth="1" root :calculation-options="calculationOptions"
        :calculation-options-loading="calculationOptionsLoading" />
      <p v-if="formError" class="thing-form-error" role="alert">{{ formError }}</p>
    </FormDialog>

    <Modal :open="!!detail" :title="detail?.name" sub="物模型结构" :width="700" @close="detail = null">
      <ThingModelNodeView v-if="detail" :node="detail" />
    </Modal>
  </ListPage>
</template>
