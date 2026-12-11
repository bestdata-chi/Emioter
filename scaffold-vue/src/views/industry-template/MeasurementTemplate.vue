<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { Button, Field, Select, Tag, TextInput, type Column } from '@/components/ui'
import { FormDialog, ListPage, PermissionButton } from '@/components/business'
import Icon from '@/components/Icon.vue'
import TemplateCreateDialog from './TemplateCreateDialog.vue'
import { pointTypeTemplateApi, type PointTypeTemplateBase, type PointTypeTemplateRow, type PointTypeTemplateWriteRequest } from '@/api'
import { MENU_ICON_OPTIONS } from '@/data/icons'
import { useListPage } from '@/composables/list'
import { confirm } from '@/composables/confirm'
import { pushToast, toastError } from '@/composables/toast'
import { required, validate } from '@/utils/validate'

type Form = PointTypeTemplateWriteRequest & { id?: string }
const emptyForm = (): Form => ({ pointTypeName: '', pointTypeOldName: null, icon: null, baseTemplateId: null, id: undefined })
const list = useListPage<PointTypeTemplateRow, { keyword: string }>({
  query: { keyword: '' },
  fetch: params => pointTypeTemplateApi.list(params),
  exporter: params => pointTypeTemplateApi.export(params),
  exportName: '测点模版列表.csv',
})
const columns: Column[] = [
  { key: 'pointTypeName', title: '测点类型名称', minWidth: 200 },
  { key: 'pointTypeOldName', title: '原始名称', minWidth: 160 },
  { key: 'icon', title: '图标', width: 90 },
  { key: 'isBaseTemplate', title: '来源', width: 120 },
  { key: 'actions', title: '操作', width: 120, className: 'col-actions' },
]
const bases = ref<PointTypeTemplateBase[]>([])
const iconOptions = MENU_ICON_OPTIONS.map(name => ({ label: name, value: name, icon: name }))
const createOpen = ref(false)
const dialog = ref(false)
const saving = ref(false)
const form = reactive<Form>(emptyForm())
const errors = ref<Partial<Record<keyof Form, string>>>({})

async function loadBases() {
  try {
    bases.value = await pointTypeTemplateApi.bases()
  } catch (error) {
    toastError(error, '基础模版加载失败')
  }
}

onMounted(loadBases)
// 基础表可能在页面打开后被改，每次新增都重新拉一次，保证弹窗回显最新图标
watch(createOpen, open => { if (open) void loadBases() })

function openCustom() {
  createOpen.value = false
  Object.assign(form, emptyForm())
  errors.value = {}
  dialog.value = true
}

function openEdit(row: PointTypeTemplateRow) {
  Object.assign(form, {
    id: row.id, pointTypeName: row.pointTypeName, pointTypeOldName: row.pointTypeOldName,
    icon: row.icon, baseTemplateId: null,
  })
  errors.value = {}
  dialog.value = true
}

async function submit() {
  errors.value = validate(form, { pointTypeName: [required('请输入测点类型名称')] })
  if (Object.keys(errors.value).length) return
  const payload: PointTypeTemplateWriteRequest = {
    pointTypeName: form.pointTypeName.trim(),
    pointTypeOldName: form.pointTypeOldName,
    icon: form.icon || null,
    baseTemplateId: null,
  }
  saving.value = true
  try {
    if (form.id) {
      await pointTypeTemplateApi.update(form.id, payload)
      pushToast('测点模版已更新')
    } else {
      await pointTypeTemplateApi.create(payload)
      pushToast('测点模版已新增')
    }
    dialog.value = false
    await list.load()
  } catch (error) {
    toastError(error, '测点模版保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: PointTypeTemplateRow) {
  if (!await confirm({ title: '删除测点模版', message: `确认删除「${row.pointTypeName}」吗？`, confirmText: '删除', danger: true })) return
  try {
    await pointTypeTemplateApi.remove(row.id)
    pushToast('测点模版已删除')
    await list.load()
  } catch (error) {
    toastError(error, '测点模版删除失败')
  }
}
</script>

<template>
  <ListPage title="测点模版" desc="" table-title="测点模版列表" :list="list" :columns="columns" :min-width="720">
    <template #search>
      <Field label="测点类型" wide>
        <TextInput v-model="list.query.keyword" icon="search" placeholder="输入名称查询" clearable @enter="list.search()" />
      </Field>
    </template>
    <template #search-actions>
      <Button variant="primary" icon="search" type="submit" :loading="list.loading.value">查询</Button>
      <Button variant="ghost" icon="refresh" @click="list.reset()">重置</Button>
      <PermissionButton perm="industry:measurement-template:add" variant="primary" icon="plus" @click="createOpen = true">新增测点类型</PermissionButton>
      <!-- 占位按钮：权限已建，授权弹窗与接口待接入 -->
      <PermissionButton perm="industry:measurement-template:grant" variant="secondary" icon="key">测点类型授权</PermissionButton>
    </template>
    <template #cell-pointTypeName="{ row }"><span class="cell-title">{{ row.pointTypeName }}</span></template>
    <template #cell-pointTypeOldName="{ row }"><span class="muted">{{ row.pointTypeOldName || '—' }}</span></template>
    <template #cell-icon="{ row }"><span v-if="row.icon" class="row-icon"><Icon :name="row.icon" :size="16" /></span><span v-else class="faint">—</span></template>
    <template #cell-isBaseTemplate="{ row }"><Tag :tone="row.isBaseTemplate === 1 ? 'info' : 'neutral'" dot>{{ row.isBaseTemplate === 1 ? '基础' : '自定义' }}</Tag></template>
    <template #cell-actions="{ row }">
      <div class="row-actions">
        <PermissionButton perm="industry:measurement-template:edit" icon-only icon="edit" label="编辑" @click="openEdit(row)" />
        <PermissionButton perm="industry:measurement-template:remove" icon-only icon="trash" label="删除" danger @click="remove(row)" />
      </div>
    </template>

    <!-- 弹窗走 Teleport，放进 ListPage 默认插槽以保持路由组件单根节点 -->
    <TemplateCreateDialog :open="createOpen" :bases="bases" @close="createOpen = false" @custom="openCustom" @saved="list.load()" />
    <FormDialog :open="dialog" :title="form.id ? '编辑测点模版' : '新增自定义模版'" :saving="saving" @close="dialog = false" @submit="submit">
      <Field label="测点类型名称" required :error="errors.pointTypeName">
        <TextInput v-model="form.pointTypeName" :invalid="!!errors.pointTypeName" :maxlength="255" placeholder="如：水位" />
      </Field>
      <Field label="图标编码">
        <Select v-model="form.icon" :options="iconOptions" placeholder="选择图标（可选）" clearable />
      </Field>
    </FormDialog>
  </ListPage>
</template>
