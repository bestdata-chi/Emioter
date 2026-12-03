<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ApiError, thingModelApi, type CalculationOption, type ThingModelNode } from '@/api'
import { Button, Modal, TextInput } from '@/components/ui'
import {
  formulaReferences, formulaTokenClass, formulaWireMap,
  hasBalancedParentheses, removeReference, tokenizeFormula, unknownReferences,
} from '@/utils/formula'
import { decimalsOfStep, formatByStep } from '@/utils/precision'

defineOptions({ name: 'ThingModelFormulaDialog' })
const props = defineProps<{
  open: boolean
  node: ThingModelNode
  options: CalculationOption[]
  loading?: boolean
}>()
const emit = defineEmits<{ (e: 'close'): void; (e: 'save', formula: string): void }>()

const draft = ref('')
const search = ref('')
const values = ref<Record<string, number | null>>({})
const result = ref<number | null>(null)
const error = ref('')
const testing = ref(false)
const focused = ref(false)
const inputEl = ref<HTMLTextAreaElement | null>(null)
const mirrorEl = ref<HTMLElement | null>(null)

const functionKeys = [
  { label: '平方', token: 'square(' }, { label: '开方', token: 'sqrt(' }, { label: '幂', token: 'pow(' },
  { label: '正弦', token: 'sin(' }, { label: '余弦', token: 'cos(' }, { label: '正切', token: 'tan(' },
  { label: '反正弦', token: 'asin(' }, { label: '反余弦', token: 'acos(' }, { label: '反正切', token: 'atan(' },
  { label: '绝对值', token: 'abs(' }, { label: '自然对数', token: 'ln(' }, { label: '常用对数', token: 'log10(' },
  { label: '指数', token: 'exp(' }, { label: '向下取整', token: 'floor(' }, { label: '向上取整', token: 'ceil(' },
  { label: '四舍五入', token: 'round(' }, { label: '最小值', token: 'min(' }, { label: '最大值', token: 'max(' },
]

const tokens = computed(() => tokenizeFormula(draft.value, props.options))
const wires = computed(() => formulaWireMap(props.options))
const referencedKeys = computed(() => formulaReferences(tokens.value))
const usedKeys = computed(() => new Set(referencedKeys.value))
const used = computed(() => referencedKeys.value
  .map(key => props.options.find(option => option.key === key))
  .filter((option): option is CalculationOption => Boolean(option)))
const reportDeps = computed(() => used.value.filter(option => option.sourceType === 'report'))
const groups = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  const matched = props.options.filter(option => !keyword
    || [option.pathName, option.key, option.unit ?? ''].some(text => text.toLowerCase().includes(keyword)))
  const grouped = new Map<number, { root: string; items: CalculationOption[] }>()
  for (const option of matched) {
    const root = option.pathName.split(' / ')[0] || option.key
    const group = grouped.get(option.rootId) ?? { root, items: [] }
    group.items.push(option)
    grouped.set(option.rootId, group)
  }
  return [...grouped.values()]
})
const resultText = computed(() => result.value == null ? ''
  : formatByStep(result.value, props.node.stepValue))
const resultHint = computed(() => props.node.stepValue
  ? `按步长 ${props.node.stepValue} 保留 ${decimalsOfStep(props.node.stepValue)} 位小数`
  : '未配置步长，按 2 位小数入库')

watch(() => props.open, open => {
  if (!open) return
  draft.value = props.node.formula ?? ''
  search.value = ''
  values.value = {}
  result.value = null
  error.value = ''
  nextTick(() => {
    const el = inputEl.value
    if (!el) return
    el.focus()
    el.setSelectionRange(draft.value.length, draft.value.length)
  })
})

watch(draft, () => {
  result.value = null
  error.value = ''
})

function leafName(option: CalculationOption) {
  const segments = option.pathName.split(' / ')
  return segments.length > 1 ? segments.slice(1).join(' / ') : segments[0]
}

function syncScroll() {
  if (!inputEl.value || !mirrorEl.value) return
  mirrorEl.value.scrollTop = inputEl.value.scrollTop
  mirrorEl.value.scrollLeft = inputEl.value.scrollLeft
}

function insert(token: string) {
  const el = inputEl.value
  const text = draft.value
  const start = el?.selectionStart ?? text.length
  const end = el?.selectionEnd ?? start
  const before = text.slice(0, start)
  const after = text.slice(end)
  const isParen = token === '(' || token === ')'
  const lead = !before || /[\s(,]$/.test(before) || isParen ? '' : ' '
  const trail = !after || /^[\s),]/.test(after) || token.endsWith('(') || token === ')' ? '' : ' '
  draft.value = `${before}${lead}${token}${trail}${after}`
  const caret = before.length + lead.length + token.length
  nextTick(() => {
    el?.focus()
    el?.setSelectionRange(caret, caret)
    syncScroll()
  })
}

function remove(key: string) {
  draft.value = removeReference(draft.value, key)
}

function randomValue(option: CalculationOption) {
  let low = option.minValue ?? 0
  let high = option.maxValue ?? (option.minValue == null ? 100 : low + 100)
  if (high < low) [low, high] = [high, low]
  const value = low === high ? low : low + Math.random() * (high - low)
  return Math.round(value * 1_000_000) / 1_000_000
}

function randomize() {
  const next = { ...values.value }
  for (const option of reportDeps.value) next[option.key] = randomValue(option)
  values.value = next
  result.value = null
  error.value = ''
}

async function test() {
  if (!draft.value.trim()) {
    error.value = '请先填写计算公式'
    return
  }
  const payload: Record<string, number> = {}
  for (const option of reportDeps.value) {
    const value = values.value[option.key]
    if (value == null || !Number.isFinite(Number(value))) {
      error.value = `请填写「${option.pathName}」的试算值`
      return
    }
    payload[option.key] = Number(value)
  }
  testing.value = true
  error.value = ''
  result.value = null
  try {
    const response = await thingModelApi.validateCalculation({
      formula: draft.value.trim(), values: payload, stepValue: props.node.stepValue,
    })
    result.value = response.result
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '公式校验失败，请检查引用和运算符'
  } finally {
    testing.value = false
  }
}

function save() {
  const text = draft.value.trim()
  if (!text) {
    error.value = '请配置计算公式'
    return
  }
  const unknown = unknownReferences(tokens.value)
  if (unknown.length) {
    error.value = `「${unknown.join('、')}」不在可引用物模型中，请从右侧物模型库选择`
    return
  }
  if (!hasBalancedParentheses(text)) {
    error.value = '公式中的括号不完整，请检查左右括号是否成对'
    return
  }
  emit('save', text)
}
</script>

<template>
  <Modal :open="open" title="配置计算公式" :width="1060"
    sub="公式引用已创建的设备上报 / 固定值物模型；固定系数请先建固定值物模型，公式内不能直接写数字。"
    @close="emit('close')">
    <div class="formula-dialog">
      <div class="formula-stage">
        <section class="formula-composer" aria-label="公式编辑">
          <div class="formula-bar">
            <span class="formula-bar-title">公式</span>
            <span class="formula-bar-meta">{{ used.length ? `${used.length} 个引用` : '尚未引用物模型' }}</span>
          </div>

          <div :class="['formula-input', focused && 'is-focused']">
            <pre ref="mirrorEl" class="formula-mirror" aria-hidden="true"><span
              v-for="(token, index) in tokens" :key="index" :class="formulaTokenClass(token)">{{ token.text }}</span></pre>
            <textarea ref="inputEl" v-model="draft" class="formula-textarea" rows="3" spellcheck="false"
              autocomplete="off" aria-label="计算公式" @scroll="syncScroll"
              @focus="focused = true" @blur="focused = false" @keydown.ctrl.enter="save" />
            <span v-if="!draft" class="formula-placeholder">从右侧点选物模型，或直接输入，例如 square(a) + b</span>
          </div>

          <div class="formula-tools">
            <div class="formula-tool-row">
              <span class="formula-tool-label">运算</span>
              <button v-for="operator in ['+', '-', '*', '/', '%', '^', '(', ')']" :key="operator" type="button"
                class="formula-key" :aria-label="`插入运算符 ${operator}`" @click="insert(operator)">{{ operator }}</button>
            </div>
            <div class="formula-tool-row">
              <span class="formula-tool-label">函数</span>
              <button v-for="item in functionKeys" :key="item.token" type="button" class="formula-key is-fn"
                :title="item.token" :aria-label="`插入函数 ${item.token}`" @click="insert(item.token)">{{ item.label }}</button>
            </div>
          </div>

          <div class="formula-used">
            <div class="formula-bar">
              <span class="formula-bar-title">已引用</span>
              <span class="formula-bar-meta">{{ used.length ? '点击标签可从公式移除' : '引用后在这里统一查看' }}</span>
            </div>
            <div v-if="used.length" class="formula-used-chips">
              <button v-for="option in used" :key="option.key" type="button"
                :class="['formula-used-chip', `wire-${wires.get(option.key) ?? 1}`]"
                :title="`${option.pathName}（${option.key}）· 点击移除`" @click="remove(option.key)">
                <i class="wire-dot" />
                <span class="formula-used-name">{{ leafName(option) }}</span>
                <em>{{ option.sourceType === 'fixed' ? `固定 ${option.fixedValue ?? '—'}` : '上报' }}</em>
                <i class="formula-used-x" aria-hidden="true">×</i>
              </button>
            </div>
            <p v-else class="formula-hint">公式里出现已配置的物模型后，这里会显示对应颜色。</p>
          </div>
        </section>

        <aside class="formula-pool" aria-label="可用物模型">
          <div class="formula-pool-head">
            <span class="formula-bar-title">可用物模型</span>
            <span class="formula-bar-meta">{{ options.length ? `${options.length} 项` : '暂无' }}</span>
          </div>
          <TextInput v-model="search" icon="search" placeholder="搜索名称、编码或单位" clearable />
          <div class="formula-pool-list">
            <p v-if="loading" class="formula-hint" role="status">正在读取可用物模型…</p>
            <p v-else-if="!options.length" class="formula-hint">
              还没有可引用物模型。请先创建来源为「设备上报」或「固定值」的数字物模型。
            </p>
            <p v-else-if="!groups.length" class="formula-hint">没有匹配的物模型。</p>
            <template v-else>
              <section v-for="group in groups" :key="group.root" class="formula-pool-group">
                <h4 class="formula-pool-title">{{ group.root }}<small>{{ group.items.length }}</small></h4>
                <button v-for="option in group.items" :key="option.key" type="button"
                  :class="['formula-pool-item', `wire-${wires.get(option.key) ?? 1}`, usedKeys.has(option.key) && 'is-used']"
                  :title="`${option.pathName}（${option.key}）`" @click="insert(option.key)">
                  <i class="wire-dot" />
                  <span class="formula-pool-name">{{ leafName(option) }}</span>
                  <span class="formula-pool-meta">
                    <em v-if="option.unit">{{ option.unit }}</em>
                    <b>{{ option.sourceType === 'fixed' ? `固定 ${option.fixedValue ?? '—'}` : '设备上报' }}</b>
                  </span>
                </button>
              </section>
            </template>
          </div>
        </aside>
      </div>

      <section class="formula-test" aria-label="试算校验">
        <div class="formula-bar">
          <span class="formula-bar-title">试算</span>
          <span class="formula-bar-meta">设备上报依赖可手填或随机生成，固定值读取物模型配置</span>
          <Button size="sm" variant="ghost" icon="refresh" :disabled="!reportDeps.length" @click="randomize">随机赋值</Button>
        </div>
        <div v-if="used.length" class="formula-test-inputs">
          <label v-for="option in used" :key="option.key">
            <span>{{ option.pathName }} <small v-if="option.unit">{{ option.unit }}</small></span>
            <input v-if="option.sourceType === 'report'" v-model.number="values[option.key]" type="number"
              step="any" :aria-label="`${option.pathName}试算值`" @input="result = null; error = ''" />
            <span v-else class="formula-fixed">{{ option.fixedValue ?? '—' }}</span>
          </label>
        </div>
        <p v-else class="formula-hint">公式填入引用后即可试算。</p>
        <div class="formula-test-actions">
          <Button size="sm" icon="check" :loading="testing" :disabled="!draft.trim()" @click="test">校验计算</Button>
          <span v-if="result != null" class="formula-result" role="status">试算结果 <b>{{ resultText }}</b> {{ node.unit || '' }}<small>{{ resultHint }}</small></span>
        </div>
        <p v-if="error" class="formula-error" role="alert">{{ error }}</p>
      </section>
    </div>

    <template #footer>
      <span class="formula-foot-hint">Ctrl + Enter 保存</span>
      <Button variant="ghost" @click="emit('close')">取消</Button>
      <Button variant="primary" icon="check" @click="save">保存公式</Button>
    </template>
  </Modal>
</template>

<style scoped>
.formula-dialog { display:grid; gap:16px; }
.formula-stage { display:grid; grid-template-columns:minmax(0,1fr) 320px; gap:14px; align-items:stretch; }
.formula-composer,.formula-pool { display:grid; align-content:start; gap:10px; min-width:0; padding:14px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface); }
.formula-pool { grid-template-rows:auto auto minmax(0,1fr); }
.formula-bar { display:flex; align-items:center; gap:10px; min-width:0; }
.formula-bar-title { color:var(--ink); font-size:12px; font-weight:700; }
.formula-bar-meta { flex:1; min-width:0; color:var(--ink-faint); font-size:11px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.formula-bar > .btn, .formula-bar > button { flex:none; }

.formula-input { position:relative; border:1px solid var(--line-strong); border-radius:var(--r-sm); background:var(--input-bg); transition:border-color .16s,box-shadow .16s; }
.formula-input.is-focused { border-color:color-mix(in srgb,var(--blue) 55%,var(--line-strong)); box-shadow:0 0 0 3px var(--blue-soft); }
.formula-mirror,.formula-textarea { display:block; width:100%; height:104px; margin:0; padding:12px 14px; border:0; font:500 14px/1.9 var(--font-mono); letter-spacing:0; white-space:pre-wrap; overflow-wrap:anywhere; word-break:break-word; scrollbar-gutter:stable; }
.formula-mirror { position:absolute; inset:0; overflow:hidden; color:var(--ink); pointer-events:none; }
.formula-textarea { position:relative; resize:none; background:transparent; color:transparent; caret-color:var(--ink); overflow:auto; scrollbar-width:thin; -webkit-text-fill-color:transparent; }
.formula-textarea::selection { background:color-mix(in srgb,var(--blue) 22%,transparent); }
.formula-textarea:focus { outline:none; }
.formula-placeholder { position:absolute; top:12px; left:14px; right:14px; color:var(--ink-faint); font:500 14px/1.9 var(--font-mono); pointer-events:none; }

.formula-tools { display:grid; gap:6px; }
.formula-tool-row { display:flex; align-items:center; flex-wrap:wrap; gap:4px; }
.formula-tool-label { min-width:30px; color:var(--ink-soft); font-size:11px; }
.formula-key { min-width:26px; height:26px; padding:0 7px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink); font:12px var(--font-mono); cursor:pointer; transition:border-color .14s,background .14s,color .14s; }
.formula-key:hover { border-color:color-mix(in srgb,var(--blue) 45%,var(--line-strong)); background:var(--blue-soft); color:var(--blue); }
.formula-key:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.formula-key.is-fn { padding:0 7px; border-color:transparent; background:transparent; color:var(--ink-muted); font-size:11px; }
.formula-key.is-fn:hover { border-color:color-mix(in srgb,var(--blue) 35%,transparent); background:var(--blue-soft); color:var(--blue); }

.formula-used { display:grid; gap:7px; padding-top:10px; border-top:1px dashed var(--line-strong); }
.formula-used-chips { display:flex; flex-wrap:wrap; gap:6px; }
.formula-used-chip { display:inline-flex; align-items:center; gap:6px; max-width:260px; padding:4px 7px; border:1px solid color-mix(in srgb,var(--wire) 34%,transparent); border-radius:999px; background:color-mix(in srgb,var(--wire) 11%,transparent); color:var(--ink); font-size:11px; cursor:pointer; transition:background .14s,border-color .14s; }
.formula-used-chip:hover { border-color:color-mix(in srgb,var(--wire) 62%,transparent); background:color-mix(in srgb,var(--wire) 18%,transparent); }
.formula-used-chip:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.formula-used-name { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.formula-used-chip em { flex:none; color:var(--ink-soft); font-size:10px; font-style:normal; }
.formula-used-x { flex:none; color:var(--ink-faint); font-size:12px; font-style:normal; }
.formula-used-chip:hover .formula-used-x { color:var(--red-text); }

.formula-pool-head { display:flex; align-items:baseline; justify-content:space-between; gap:8px; }
.formula-pool-list { display:grid; align-content:start; gap:12px; max-height:330px; min-height:200px; overflow:auto; padding-right:2px; }
.formula-pool-group { display:grid; gap:3px; }
.formula-pool-title { display:flex; align-items:baseline; gap:7px; margin:0 0 2px; color:var(--ink); font-size:11px; font-weight:600; }
.formula-pool-title small { margin-left:auto; color:var(--ink-faint); font-size:10px; font-weight:500; }
.formula-pool-item { display:flex; align-items:center; gap:8px; width:100%; padding:6px 8px; border:1px solid transparent; border-radius:var(--r-xs); background:transparent; color:var(--ink); font-size:12px; text-align:left; cursor:pointer; transition:background .14s,border-color .14s; }
.formula-pool-item:hover { border-color:color-mix(in srgb,var(--wire) 45%,transparent); background:color-mix(in srgb,var(--wire) 10%,transparent); }
.formula-pool-item:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.formula-pool-item.is-used { background:color-mix(in srgb,var(--wire) 7%,transparent); }
.formula-pool-name { flex:1; min-width:0; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.formula-pool-meta { flex:none; display:inline-flex; align-items:center; gap:6px; }
.formula-pool-meta em { color:var(--ink-faint); font-size:10px; font-style:normal; }
.formula-pool-meta b { padding:1px 5px; border-radius:4px; background:var(--groove-bg); color:var(--ink-soft); font-size:10px; font-weight:500; }
.formula-pool-item.is-used .formula-pool-meta b { background:color-mix(in srgb,var(--wire) 16%,transparent); color:var(--ink-muted); }

.formula-test { display:grid; gap:10px; padding:14px; border:1px solid var(--line); border-radius:var(--r-md); background:var(--surface); }
.formula-test-inputs { display:grid; grid-template-columns:repeat(auto-fit,minmax(180px,1fr)); gap:8px 14px; }
.formula-test-inputs label { display:grid; gap:4px; color:var(--ink-soft); font-size:11px; }
.formula-test-inputs small { color:var(--ink-faint); }
.formula-test-inputs input { min-height:32px; padding:5px 8px; border:1px solid var(--line-strong); border-radius:var(--r-xs); background:var(--surface-solid); color:var(--ink); font:12px var(--font-mono); }
.formula-test-inputs input:focus-visible { outline:2px solid var(--focus); outline-offset:1px; }
.formula-fixed { display:flex; align-items:center; min-height:32px; padding:5px 8px; border:1px dashed var(--line-strong); border-radius:var(--r-xs); color:var(--ink); font:12px var(--font-mono); }
.formula-test-actions { display:flex; align-items:center; gap:12px; }
.formula-result { color:var(--ink-soft); font-size:12px; }
.formula-result b { color:var(--ink); font:600 16px var(--font-mono); }
.formula-result small { margin-left:8px; color:var(--ink-faint); font-size:11px; }
.formula-hint { margin:0; color:var(--ink-faint); font-size:11px; line-height:1.6; }
.formula-error { margin:0; color:var(--red-text); font-size:12px; }
.formula-foot-hint { margin-right:auto; color:var(--ink-faint); font-size:11px; }

@media (max-width:900px) {
  .formula-stage { grid-template-columns:minmax(0,1fr); }
  .formula-pool-list { max-height:240px; }
  .formula-foot-hint { display:none; }
}
</style>
