<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Button, EmptyState, Field, IconButton, Modal, Select, TextInput } from '@/components/ui'
import Icon from '@/components/Icon.vue'
import { pointTypeTemplateApi, type PointTypeTemplateBase, type PointTypeTemplateRow, type PointTypeTemplateWriteRequest } from '@/api'
import { MENU_ICON_OPTIONS } from '@/data/icons'
import { toastError } from '@/composables/toast'

type PickedBase = {
  baseId: string
  templateId: string
  pointTypeName: string
  icon: string | null
  original: { pointTypeName: string; icon: string | null }
}

const props = defineProps<{ open: boolean; bases: PointTypeTemplateBase[] }>()
const emit = defineEmits<{ (e: 'close'): void; (e: 'custom'): void; (e: 'saved'): void }>()

const sourceOpen = ref(false)
const pickerOpen = ref(false)
const keyword = ref('')
const picked = ref<PickedBase[]>([])
const saving = ref(false)
const dropActive = ref(false)
const error = ref('')
const iconOptions = MENU_ICON_OPTIONS.map(name => ({ label: name, value: name, icon: name }))

const available = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase()
  return props.bases.filter(base => !picked.value.some(item => item.baseId === base.id)
    && (!query || base.pointTypeName.toLocaleLowerCase().includes(query)))
})

watch(() => props.open, open => {
  if (!open) {
    sourceOpen.value = false
    pickerOpen.value = false
    return
  }
  keyword.value = ''
  picked.value = []
  error.value = ''
  sourceOpen.value = true
})

function close() {
  sourceOpen.value = false
  pickerOpen.value = false
  emit('close')
}

function chooseCustom() {
  sourceOpen.value = false
  emit('custom')
}

function toPicked(baseId: string, row?: PointTypeTemplateRow): PickedBase {
  const base = props.bases.find(item => item.id === baseId)
  const pointTypeName = row?.pointTypeName ?? base?.pointTypeName ?? ''
  const icon = row?.icon ?? base?.icon ?? null
  return { baseId, templateId: row?.id ?? '', pointTypeName, icon, original: { pointTypeName, icon } }
}

async function chooseBase() {
  sourceOpen.value = false
  pickerOpen.value = true
  error.value = ''
  // 基础表没存 base_template_id，只能按原始名称反查已生成的基础模版
  try {
    const page = await pointTypeTemplateApi.list({ pageNum: 1, pageSize: 100 })
    picked.value = props.bases.flatMap(base => {
      const row = page.rows.find(item => item.isBaseTemplate === 1 && item.pointTypeOldName === base.pointTypeName)
      return row ? [toPicked(base.id, row)] : []
    })
  } catch (cause) {
    picked.value = []
    toastError(cause, '已生成模版加载失败')
  }
}

function add(base: PointTypeTemplateBase) {
  if (picked.value.some(item => item.baseId === base.id)) return
  picked.value.push(toPicked(base.id))
  error.value = ''
}

function onDragStart(event: DragEvent, id: string) {
  event.dataTransfer?.setData('text/plain', id)
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'copy'
}

function onDrop(event: DragEvent) {
  event.preventDefault()
  dropActive.value = false
  const base = props.bases.find(item => item.id === event.dataTransfer?.getData('text/plain'))
  if (base) add(base)
}

function onDragLeave(event: DragEvent) {
  const target = event.currentTarget as HTMLElement
  if (!target.contains(event.relatedTarget as Node | null)) dropActive.value = false
}

async function save() {
  const names = picked.value.map(item => item.pointTypeName.trim())
  if (!names.length) { error.value = '请至少选择一个基础模版'; return }
  if (names.some(name => !name)) { error.value = '请填写测点类型名称'; return }
  if (new Set(names).size !== names.length) { error.value = '本次新增的测点类型名称不能重复'; return }
  saving.value = true
  error.value = ''
  const payload = (item: PickedBase, name: string): PointTypeTemplateWriteRequest => ({
    pointTypeName: name, pointTypeOldName: null, icon: item.icon, baseTemplateId: item.baseId,
  })
  try {
    // 已生成的回显项改了才更新，新选项整批新增；原记录 id 保留，不会重复建行
    for (const [index, item] of picked.value.entries()) {
      if (item.templateId && (item.pointTypeName.trim() !== item.original.pointTypeName || item.icon !== item.original.icon)) {
        await pointTypeTemplateApi.update(item.templateId, payload(item, names[index]))
      }
    }
    const fresh = picked.value
      .map((item, index) => (item.templateId ? null : payload(item, names[index])))
      .filter((body): body is PointTypeTemplateWriteRequest => !!body)
    if (fresh.length) await pointTypeTemplateApi.createBatch(fresh)
    emit('saved')
    emit('close')
  } catch (cause) {
    toastError(cause, '测点模版保存失败')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <Modal :open="sourceOpen" title="新增测点模版" sub="选择创建方式" :width="520" @close="close">
    <div class="source-grid">
      <button type="button" class="source-card m-surface" @click="chooseBase">
        <span class="source-icon is-base"><Icon name="layers" :size="22" /></span>
        <strong>从基础模版中选</strong>
        <span class="source-desc">挑选基础测点类型，名称与图标可在右侧调整，一次生成多项。</span>
        <span class="source-go">选择 <Icon name="chevronRight" :size="14" /></span>
      </button>
      <button type="button" class="source-card m-surface" @click="chooseCustom">
        <span class="source-icon is-custom"><Icon name="plus" :size="22" /></span>
        <strong>自定义</strong>
        <span class="source-desc">从零填写一个测点类型，不关联基础模版。</span>
        <span class="source-go">选择 <Icon name="chevronRight" :size="14" /></span>
      </button>
    </div>
  </Modal>

  <Modal :open="pickerOpen" title="基础模版" sub="已生成的在右侧回显，选过的不再出现在左侧" :width="1080" @close="close">
    <div class="picker-workspace">
      <section class="picker-col m-surface" aria-label="基础模版列表">
        <header class="picker-heading">
          <div><h3>基础模版</h3><p>可拖到右侧，也可点击添加</p></div>
          <span class="picker-total">{{ available.length }}</span>
        </header>
        <Field label="筛选基础模版"><TextInput v-model="keyword" icon="search" placeholder="名称" clearable /></Field>
        <div v-if="available.length" class="picker-list">
          <article v-for="base in available" :key="base.id" class="picker-row" draggable="true" @dragstart="onDragStart($event, base.id)">
            <span class="picker-grip" aria-hidden="true">⋮⋮</span>
            <span v-if="base.icon" class="picker-row-icon"><Icon :name="base.icon" :size="15" /></span>
            <span class="picker-name">{{ base.pointTypeName }}</span>
            <Button size="sm" variant="ghost" icon="plus" :aria-label="`添加${base.pointTypeName}`" @click="add(base)">添加</Button>
          </article>
        </div>
        <EmptyState v-else title="没有可选基础模版" :desc="keyword ? '没有匹配的基础模版。' : '基础模版已全部加入右侧。'" icon="layers" />
      </section>

      <div class="picker-conduit" aria-hidden="true"><span class="conduit-line" /><span class="conduit-node">+</span><span class="conduit-caption">生成</span></div>

      <section
        class="picker-col m-surface is-target"
        :class="{ 'is-drag-active': dropActive }"
        aria-label="本次生成的测点模版"
        @dragenter.prevent="dropActive = true"
        @dragover.prevent
        @dragleave="onDragLeave"
        @drop="onDrop"
      >
        <header class="picker-heading">
          <div><h3>本项目基础模版</h3><p>已有的可改名与图标，新选的会一并生成</p></div>
          <span class="picker-total is-bound">{{ picked.length }}</span>
        </header>
        <div v-if="picked.length" class="picker-list">
          <article v-for="(item, index) in picked" :key="item.baseId" class="picker-edit">
            <span class="picker-order">{{ String(index + 1).padStart(2, '0') }}</span>
            <TextInput v-model="item.pointTypeName" :maxlength="255" placeholder="测点类型名称" />
            <Select v-model="item.icon" :options="iconOptions" placeholder="图标" clearable />
            <IconButton v-if="!item.templateId" name="x" small :label="`移除${item.pointTypeName}`" @click="picked.splice(index, 1)" />
          </article>
        </div>
        <EmptyState v-else title="拖入基础模版" desc="从左侧拖入，或点击左侧的添加。" icon="layers" />
      </section>
    </div>
    <p v-if="error" class="picker-error" role="alert">{{ error }}</p>
    <template #footer>
      <Button variant="ghost" :disabled="saving" @click="close">取消</Button>
      <Button variant="primary" icon="check" :loading="saving" :disabled="!picked.length" @click="save">保存 {{ picked.length }} 项</Button>
    </template>
  </Modal>
</template>

<style scoped>
.source-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; }
.source-card { display:flex; flex-direction:column; align-items:flex-start; gap:8px; min-height:158px; padding:18px; text-align:left; font:inherit; color:inherit; cursor:pointer; transition:border-color .18s ease,transform .18s ease; }
.source-card:hover { border-color:var(--blue); transform:translateY(-2px); }
.source-card:focus-visible { outline:2px solid var(--blue); outline-offset:2px; }
.source-icon { display:grid; place-items:center; width:38px; height:38px; border-radius:var(--r-sm); background:var(--blue-soft); color:var(--blue); }
.source-icon.is-custom { background:var(--lime-soft); color:var(--leaf-text); }
.source-card strong { color:var(--ink); font-size:14px; font-weight:650; }
.source-desc { color:var(--ink-muted); font-size:12px; line-height:1.6; }
.source-go { display:inline-flex; align-items:center; gap:4px; margin-top:auto; color:var(--blue); font-size:12px; font-weight:600; }

.picker-workspace { display:grid; grid-template-columns:minmax(0,1fr) 68px minmax(0,1fr); min-height:420px; max-height:min(66vh,680px); }
.picker-col { display:flex; flex-direction:column; min-width:0; padding:16px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface); }
.picker-col :deep(.field) { margin:12px 0; }
.picker-heading { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.picker-heading h3 { margin:0; color:var(--ink); font-size:15px; font-weight:650; }
.picker-heading p { margin:4px 0 0; color:var(--ink-soft); font-size:12px; }
.picker-total { display:grid; place-items:center; width:30px; height:30px; border-radius:var(--r-sm); background:var(--groove-bg); color:var(--ink-muted); font:600 12px var(--font-mono); }
.picker-total.is-bound { background:var(--lime-soft); color:var(--leaf-text); }
.picker-list { display:flex; flex:1; flex-direction:column; gap:8px; min-height:0; overflow:auto; padding:2px; }
.picker-row,.picker-edit { display:flex; align-items:center; gap:10px; min-width:0; min-height:56px; padding:8px 10px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); }
.picker-row { cursor:grab; }
.picker-row:active { cursor:grabbing; }
.picker-grip { color:var(--ink-faint); font-size:15px; line-height:1; }
.picker-row-icon { display:grid; flex:none; place-items:center; width:26px; height:26px; border-radius:var(--r-xs); background:var(--blue-soft); color:var(--blue); }
.picker-name { flex:1; overflow:hidden; color:var(--ink); font-size:13px; font-weight:600; text-overflow:ellipsis; white-space:nowrap; }
.picker-edit { border-color:color-mix(in srgb,var(--blue) 24%,var(--line)); }
/* Select 是多根节点组件，拿不到父级 scoped 属性，需 :deep 才能命中 */
.picker-edit > :deep(.input-shell) { flex:1; min-width:0; }
.picker-edit > :deep(.select-trigger) { width:112px; flex:none; }
.picker-order { display:grid; flex:none; place-items:center; width:26px; height:26px; border-radius:var(--r-xs); background:var(--blue-soft); color:var(--blue); font:600 11px var(--font-mono); }
.picker-conduit { display:flex; flex-direction:column; align-items:center; justify-content:center; color:var(--ink-faint); }
.conduit-line { width:1px; flex:1; background:linear-gradient(transparent,var(--line-strong),transparent); }
.conduit-node { display:grid; place-items:center; width:30px; height:30px; margin:8px 0; border:1px solid var(--line-strong); border-radius:50%; background:var(--surface); color:var(--blue); font-size:18px; }
.conduit-caption { font-size:11px; }
.picker-col.is-target { border-color:var(--line); transition:border-color .18s ease,background-color .18s ease; }
.picker-col.is-target.is-drag-active { border-color:var(--blue); background:color-mix(in srgb,var(--blue-soft) 55%,var(--surface)); }
.picker-error { margin:12px 0 0; color:var(--red-text); font-size:12px; }
@media (max-width:820px) {
  .source-grid { grid-template-columns:minmax(0,1fr); }
  .picker-workspace { grid-template-columns:minmax(0,1fr); gap:10px; max-height:65vh; overflow:auto; }
  .picker-col { min-height:220px; }
  .picker-conduit { display:none; }
  .picker-edit { flex-wrap:wrap; }
}
@media (prefers-reduced-motion:reduce) {
  .source-card,.picker-col.is-target { transition:none; }
}
</style>
