<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { deviceApi, type DeviceRow, type DeviceThingModelOption } from '@/api'
import { Button, EmptyState, Field, IconButton, Modal, TextInput } from '@/components/ui'
import { gsap, EASE, motionSkipped } from '@/composables/motion'
import { pushToast, toastError } from '@/composables/toast'

const props = defineProps<{ open: boolean; device: Pick<DeviceRow, 'id' | 'deviceCode' | 'deviceName'> | null }>()
const emit = defineEmits<{ (event: 'close'): void; (event: 'saved'): void }>()

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const pool = ref<DeviceThingModelOption[]>([])
const selected = ref<DeviceThingModelOption[]>([])
const dropZone = ref<HTMLElement | null>(null)
const rowEls = new Map<number, HTMLElement>()
const dragActive = ref(false)
let loadVersion = 0

const available = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase()
  return pool.value.filter(item => !selected.value.some(bound => bound.id === item.id)
    && (!query || `${item.name} ${item.code}`.toLocaleLowerCase().includes(query)))
})

watch(() => [props.open, props.device?.id] as const, async ([open, id]) => {
  const version = ++loadVersion
  if (!open || !id) return
  keyword.value = ''
  loading.value = true
  try {
    const result = await deviceApi.thingModelConfig(id)
    if (version !== loadVersion || !props.open || props.device?.id !== id) return
    pool.value = result.pool
    selected.value = [...result.bound]
  } catch (error) {
    if (version !== loadVersion) return
    toastError(error, '物模型配置加载失败')
    emit('close')
  } finally {
    if (version === loadVersion) loading.value = false
  }
}, { immediate: true })

function setRowRef(id: number, el: unknown) {
  if (el instanceof HTMLElement) rowEls.set(id, el)
  else rowEls.delete(id)
}

async function addModel(id: number) {
  if (selected.value.some(item => item.id === id)) return
  const model = pool.value.find(item => item.id === id)
  if (!model) return
  selected.value.push(model)
  await nextTick()
  const row = rowEls.get(id)
  if (row && !motionSkipped()) gsap.fromTo(row, { x: 18, opacity: 0.35 }, { x: 0, opacity: 1, duration: 0.38, ease: EASE.settle, clearProps: 'transform,opacity' })
}

function removeModel(id: number) {
  selected.value = selected.value.filter(item => item.id !== id)
}

function onDragStart(event: DragEvent, id: number) {
  event.dataTransfer?.setData('text/plain', String(id))
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'copy'
}

function onDrop(event: DragEvent) {
  event.preventDefault()
  dragActive.value = false
  const id = Number(event.dataTransfer?.getData('text/plain'))
  if (!Number.isSafeInteger(id) || id <= 0) return
  void addModel(id)
  if (dropZone.value && !motionSkipped()) {
    gsap.fromTo(dropZone.value, { '--drop-pulse': 0 }, {
      '--drop-pulse': 1, duration: 0.34, ease: EASE.settle,
      onComplete: () => gsap.to(dropZone.value, { '--drop-pulse': 0, duration: 0.6, ease: EASE.glide }),
    })
  }
}

function onDragLeave(event: DragEvent) {
  const target = event.currentTarget as HTMLElement
  if (!target.contains(event.relatedTarget as Node | null)) dragActive.value = false
}

function moveModel(index: number, direction: -1 | 1) {
  const target = index + direction
  if (target < 0 || target >= selected.value.length) return
  const next = [...selected.value]
  ;[next[index], next[target]] = [next[target], next[index]]
  selected.value = next
}

async function save() {
  if (!props.device || saving.value) return
  saving.value = true
  try {
    await deviceApi.saveThingModelConfig(props.device.id, selected.value.map(item => item.id))
    pushToast('物模型配置已保存')
    emit('saved')
    emit('close')
  } catch (error) {
    toastError(error, '物模型配置保存失败')
  } finally {
    saving.value = false
  }
}

onBeforeUnmount(() => {
  gsap.killTweensOf(dropZone.value)
  gsap.killTweensOf([...rowEls.values()])
})
</script>

<template>
  <Modal :open="open" :title="`配置物模型${device ? ` · ${device.deviceName}` : ''}`" sub="将已创建的顶级物模型绑定到设备，可拖入右侧调整顺序；计算值依赖的物模型也需一并绑定。" :width="1120" @close="emit('close')">
    <div class="thing-config-meta">
      <span>设备编号 <code>{{ device?.deviceCode || '—' }}</code></span>
      <span class="thing-config-count">已配置 <b>{{ selected.length }}</b> 项</span>
    </div>

    <div class="thing-config-workspace" :aria-busy="loading || saving">
      <section class="thing-config-source m-surface" aria-label="可用物模型">
        <header class="thing-config-heading">
          <div><h3>未绑定物模型</h3><p>当前可用于该设备的顶级模型</p></div>
          <span class="thing-config-total">{{ available.length }}</span>
        </header>
        <Field label="筛选物模型"><TextInput v-model="keyword" icon="search" placeholder="编码 / 名称" clearable /></Field>
        <div v-if="loading" class="thing-config-loading" role="status">正在读取物模型…</div>
        <div v-else-if="available.length" class="thing-config-list">
          <article v-for="item in available" :key="item.id" class="thing-model-source lift" draggable="true" @dragstart="onDragStart($event, item.id)">
            <span class="thing-model-grip" aria-hidden="true">⋮⋮</span>
            <div class="thing-model-copy">
              <strong>{{ item.name }}</strong><code>{{ item.code }}</code>
              <span v-if="item.sourceType === 'calculated' && item.formula" class="thing-model-formula" :title="item.formula">公式 {{ item.formula }}</span>
            </div>
            <span class="thing-model-type">{{ item.dataType === 'struct' ? `结构体 · ${item.childCount} 项` : item.sourceType === 'calculated' ? '计算值' : '数字' }}</span>
            <Button size="sm" variant="ghost" icon="plus" :aria-label="`添加${item.name}`" @click="addModel(item.id)">添加</Button>
          </article>
        </div>
        <EmptyState v-else title="没有可添加的物模型" :desc="keyword ? '没有匹配的物模型。' : '请先创建顶级物模型。'" icon="layers" />
      </section>

      <div class="thing-config-conduit" aria-hidden="true"><span class="conduit-line" /><span class="conduit-node">+</span><span class="conduit-caption">绑定</span></div>

      <section ref="dropZone" class="thing-config-target m-surface" :class="{ 'is-drag-active': dragActive }" aria-label="设备已绑定物模型" @dragenter.prevent="dragActive = true" @dragover.prevent @dragleave="onDragLeave" @drop="onDrop">
        <header class="thing-config-heading">
          <div><h3>设备已绑定</h3><p>物模型在设备中的展示顺序</p></div>
          <span class="thing-config-total is-bound">{{ selected.length }}</span>
        </header>
        <div v-if="selected.length" class="thing-config-list thing-config-bound">
          <article v-for="(item, index) in selected" :key="item.id" :ref="el => setRowRef(item.id, el)" class="thing-model-bound">
            <span class="thing-model-order">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="thing-model-copy">
              <strong>{{ item.name }}</strong><code>{{ item.code }}</code>
              <span v-if="item.sourceType === 'calculated' && item.formula" class="thing-model-formula" :title="item.formula">公式 {{ item.formula }}</span>
            </div>
            <span class="thing-model-type">{{ item.dataType === 'struct' ? `结构体 · ${item.childCount} 项` : item.sourceType === 'calculated' ? '计算值' : item.unit || '数字' }}</span>
            <div class="thing-model-actions">
              <IconButton class="thing-model-move is-up" name="chevronDown" small :disabled="index === 0" :label="`上移${item.name}`" @click="moveModel(index, -1)" />
              <IconButton class="thing-model-move" name="chevronDown" small :disabled="index === selected.length - 1" :label="`下移${item.name}`" @click="moveModel(index, 1)" />
              <IconButton class="thing-model-remove" name="x" small :label="`移除${item.name}`" @click="removeModel(item.id)" />
            </div>
          </article>
        </div>
        <EmptyState v-else title="尚未绑定物模型" desc="该设备暂无物模型。" icon="layers" />
      </section>
    </div>
    <template #footer>
      <Button variant="ghost" :disabled="saving" @click="emit('close')">取消</Button>
      <Button variant="primary" icon="check" :loading="saving" :disabled="loading || !device" @click="save">保存配置</Button>
    </template>
  </Modal>
</template>

<style scoped>
.thing-config-meta { display:flex; align-items:center; justify-content:space-between; gap:16px; margin:0 0 14px; color:var(--ink-muted); font-size:13px; }
.thing-config-meta code,.thing-model-copy code { color:var(--ink-soft); font:12px var(--font-mono); }
.thing-config-meta b { color:var(--ink); font:600 15px var(--font-mono); }
.thing-config-meta > span:first-child { display:flex; align-items:center; gap:8px; }
.thing-config-workspace { display:grid; grid-template-columns:minmax(0,1fr) 68px minmax(0,1fr); min-height:420px; max-height:min(66vh,680px); }
.thing-config-source,.thing-config-target { min-width:0; display:flex; flex-direction:column; padding:16px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface); }
.thing-config-source :deep(.field) { margin:12px 0; }
.thing-config-heading { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.thing-config-heading h3 { margin:0; color:var(--ink); font-size:15px; font-weight:650; }
.thing-config-heading p { margin:4px 0 0; color:var(--ink-soft); font-size:12px; }
.thing-config-total { display:grid; place-items:center; width:30px; height:30px; border-radius:var(--r-sm); background:var(--groove-bg); color:var(--ink-muted); font:600 12px var(--font-mono); }
.thing-config-total.is-bound { background:var(--lime-soft); color:var(--leaf-text); }
.thing-config-list { display:flex; flex:1; flex-direction:column; gap:8px; min-height:0; overflow:auto; padding:2px; }
.thing-model-source,.thing-model-bound { display:flex; align-items:center; gap:10px; min-width:0; min-height:58px; padding:9px 10px; border:1px solid var(--line); border-radius:var(--r-sm); background:var(--surface-solid); }
.thing-model-source { cursor:grab; }
.thing-model-source:active { cursor:grabbing; }
.thing-model-grip { color:var(--ink-faint); font-size:15px; line-height:1; letter-spacing:0; }
.thing-model-copy { display:flex; flex:1; flex-direction:column; min-width:0; gap:4px; }
.thing-model-copy strong { overflow:hidden; color:var(--ink); font-size:13px; font-weight:600; text-overflow:ellipsis; white-space:nowrap; }
.thing-model-copy code { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.thing-model-formula { overflow:hidden; color:var(--blue); font:10px var(--font-mono); text-overflow:ellipsis; white-space:nowrap; }
.thing-model-type { flex:none; color:var(--ink-soft); font-size:11px; }
.thing-model-bound { border-color:color-mix(in srgb,var(--blue) 24%,var(--line)); }
.thing-model-order { display:grid; flex:none; place-items:center; width:26px; height:26px; border-radius:var(--r-xs); background:var(--blue-soft); color:var(--blue); font:600 11px var(--font-mono); }
.thing-model-actions { display:flex; align-items:center; gap:2px; }
.thing-model-move.is-up :deep(svg) { transform:rotate(180deg); }
.thing-model-move,.thing-model-remove { display:grid; place-items:center; width:27px; height:27px; border:0; border-radius:var(--r-xs); background:transparent; color:var(--ink-muted); font:inherit; font-size:16px; line-height:1; cursor:pointer; }
.thing-model-move:hover:not(:disabled) { background:var(--groove-bg); color:var(--ink); }
.thing-model-remove:hover { background:var(--red-soft); color:var(--red-text); }
.thing-model-move:disabled { opacity:.35; cursor:not-allowed; }
.thing-model-move:focus-visible,.thing-model-remove:focus-visible { outline:2px solid var(--blue); outline-offset:2px; }
.thing-config-conduit { display:flex; flex-direction:column; align-items:center; justify-content:center; color:var(--ink-faint); }
.conduit-line { width:1px; flex:1; background:linear-gradient(transparent,var(--line-strong),transparent); }
.conduit-node { display:grid; place-items:center; width:30px; height:30px; margin:8px 0; border:1px solid var(--line-strong); border-radius:50%; background:var(--surface); color:var(--blue); font-size:18px; }
.conduit-caption { font-size:11px; }
.thing-config-target { --drop-pulse:0; box-shadow:0 0 calc(var(--drop-pulse)*22px) color-mix(in srgb,var(--blue) calc(var(--drop-pulse)*28%),transparent); transition:border-color .18s ease; }
.thing-config-target.is-drag-active { border-color:var(--blue); background:color-mix(in srgb,var(--blue-soft) 55%,var(--surface)); }
.thing-config-loading { display:grid; flex:1; place-items:center; color:var(--ink-muted); font-size:13px; }
@media (max-width:820px) {
  .thing-config-workspace { grid-template-columns:minmax(0,1fr); gap:10px; max-height:65vh; overflow:auto; }
  .thing-config-source,.thing-config-target { min-height:220px; }
  .thing-config-conduit { display:none; }
  .thing-model-source,.thing-model-bound { flex-wrap:wrap; }
  .thing-model-type { margin-left:auto; }
}
@media (prefers-reduced-motion:reduce) {
  .thing-config-target { transition:none; }
}
</style>
