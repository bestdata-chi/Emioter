<script setup lang="ts">
import { reactive, ref } from 'vue'
import { Field, Select, StatusTag, TextInput, type Column } from '@/components/ui'
import { FormDialog, ListPage, PermissionButton } from '@/components/business'
import { deviceGroupApi, type DeviceGroupRow, type DeviceGroupWriteRequest } from '@/api'
import { useListPage } from '@/composables/list'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'
import { required, validate } from '@/utils/validate'

type GroupForm = DeviceGroupWriteRequest & { id?: number }
const emptyForm = (): GroupForm => ({ name: '', status: 1, remark: '' })
const list = useListPage<DeviceGroupRow, { keyword: string; status: string }>({
  query: { keyword: '', status: '' },
  fetch: params => deviceGroupApi.list(params),
  exporter: params => deviceGroupApi.export(params),
  exportName: '设备分组列表.csv',
})
const columns: Column[] = [
  { key: 'name', title: '分组名称', minWidth: 200 },
  { key: 'status', title: '状态', width: 100 },
  { key: 'remark', title: '备注', minWidth: 220 },
  { key: 'createTime', title: '创建时间', minWidth: 160 },
  { key: 'actions', title: '操作', width: 120, className: 'col-actions' },
]
const dialog = ref(false)
const saving = ref(false)
const form = reactive<GroupForm>(emptyForm())
const errors = ref<Partial<Record<keyof GroupForm, string>>>({})

function openCreate() {
  Object.assign(form, emptyForm(), { id: undefined })
  errors.value = {}
  dialog.value = true
}

function openEdit(row: DeviceGroupRow) {
  Object.assign(form, { id: row.id, name: row.name, status: row.status, remark: row.remark ?? '' })
  errors.value = {}
  dialog.value = true
}

async function submit() {
  errors.value = validate(form, { name: [required('请输入分组名称')] })
  if (Object.keys(errors.value).length) return
  const payload: DeviceGroupWriteRequest = {
    name: form.name.trim(), status: form.status, remark: form.remark?.trim() || null,
  }
  saving.value = true
  try {
    if (form.id) {
      await deviceGroupApi.update(form.id, payload)
      pushToast('分组已更新')
    } else {
      await deviceGroupApi.create(payload)
      pushToast('分组已新增')
    }
    dialog.value = false
    await list.load()
  } catch (error) {
    toastError(error, '分组保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: DeviceGroupRow) {
  if (!await confirm({ title: '删除分组', message: `确认删除分组「${row.name}」吗？分组下有设备时需先调整设备归属。`, confirmText: '删除', danger: true })) return
  try {
    await deviceGroupApi.remove(row.id)
    pushToast('分组已删除')
    await list.load()
  } catch (error) {
    toastError(error, '分组删除失败')
  }
}
</script>

<template>
  <ListPage title="设备分组" desc="" table-title="设备分组列表" :list="list" :columns="columns" :min-width="760">
    <template #actions>
      <PermissionButton perm="data:device-group:add" variant="primary" icon="plus" @click="openCreate">新增分组</PermissionButton>
    </template>
    <template #search>
      <Field label="分组名称" wide><TextInput v-model="list.query.keyword" icon="search" placeholder="输入名称查询" clearable @enter="list.search()" /></Field>
      <Field label="状态"><Select v-model="list.query.status" :options="[{ label: '全部状态', value: '' }, { label: '启用', value: '1' }, { label: '停用', value: '0' }]" /></Field>
    </template>
    <template #cell-name="{ row }"><span class="cell-title">{{ row.name }}</span></template>
    <template #cell-status="{ row }"><StatusTag :status="row.status" /></template>
    <template #cell-remark="{ row }"><span class="muted">{{ row.remark || '—' }}</span></template>
    <template #cell-createTime="{ row }"><span class="tnum soft">{{ row.createTime }}</span></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="data:device-group:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)" />
        <PermissionButton perm="data:device-group:remove" icon-only icon="trash" label="删除" danger @click="remove(row)" />
      </div>
    </template>
    <FormDialog :open="dialog" :title="form.id ? '编辑分组' : '新增分组'" :saving="saving" @close="dialog = false" @submit="submit">
      <Field label="分组名称" required :error="errors.name"><TextInput v-model="form.name" :invalid="!!errors.name" :maxlength="100" placeholder="如：一号厂房" /></Field>
      <Field label="状态"><Select v-model="form.status" :options="[{ label: '启用', value: 1 }, { label: '停用', value: 0 }]" /></Field>
      <Field label="备注" span><TextInput v-model="form.remark" multiline :rows="2" :maxlength="500" /></Field>
    </FormDialog>
  </ListPage>
</template>
