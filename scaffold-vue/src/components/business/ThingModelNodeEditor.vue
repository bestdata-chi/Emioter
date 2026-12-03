<script setup lang="ts">
import { computed, ref } from 'vue'
import { Button, Field, Select, Switch, TextInput } from '@/components/ui'
import ThingModelFormulaDialog from './ThingModelFormulaDialog.vue'
import { formulaTokenClass, tokenizeFormula } from '@/utils/formula'
import { decimalsOfStep } from '@/utils/precision'
import type { CalculationOption, ThingDataType, ThingModelNode } from '@/api'

defineOptions({ name: 'ThingModelNodeEditor' })
const props = defineProps<{
  node: ThingModelNode
  depth: number
  root?: boolean
  calculationOptions: CalculationOption[]
  calculationOptionsLoading?: boolean
}>()
const emit = defineEmits<{ (e: 'remove'): void }>()

const formulaOpen = ref(false)
const formula = computed(() => (props.node.formula ?? '').trim())
const previewTokens = computed(() => tokenizeFormula(props.node.formula ?? '', props.calculationOptions))
const stepHint = computed(() => `决定入库与展示精度，当前保留 ${decimalsOfStep(props.node.stepValue)} 位小数`)

function makeNode(type: ThingDataType): ThingModelNode {
  return { code: '', name: '', dataType: type, numberType: type === 'number' ? 'double' : null,
    sourceType: 'report', fixedValue: null, formula: null, unit: null, unitName: null, minValue: null, maxValue: null,
    stepValue: null, accessMode: 'r', required: false, sort: props.node.children.length + 1,
    remark: null, children: [] }
}

function changeType(value: string | number | null | undefined) {
  props.node.dataType = value === 'struct' ? 'struct' : 'number'
  props.node.numberType = props.node.dataType === 'number' ? 'double' : null
  props.node.sourceType = 'report'
  props.node.fixedValue = null
  props.node.formula = null
  props.node.unit = null
  props.node.unitName = null
  props.node.minValue = null
  props.node.maxValue = null
  props.node.stepValue = null
  props.node.children = []
}

function changeSource(value: string | number | null | undefined) {
  props.node.sourceType = value === 'fixed' || value === 'calculated' ? value : 'report'
  if (props.node.sourceType !== 'fixed') props.node.fixedValue = null
  if (props.node.sourceType !== 'calculated') props.node.formula = null
  else if (!props.node.formula) props.node.formula = ''
}

function applyFormula(value: string) {
  props.node.formula = value
  formulaOpen.value = false
}
</script>

<template>
  <section class="thing-node-editor" :class="{ 'is-root': root }">
    <header class="thing-node-head">
      <div><strong>{{ node.name || (root ? '顶级属性' : '子属性') }}</strong><span v-if="node.code">{{ node.code }}</span></div>
      <Button v-if="!root" variant="text" size="sm" icon="trash" danger @click="emit('remove')">删除</Button>
    </header>
    <div class="thing-node-fields">
      <Field label="编码" required><TextInput v-model="node.code" :maxlength="50" placeholder="如：temperature" /></Field>
      <Field label="名称" required><TextInput v-model="node.name" :maxlength="100" placeholder="如：温度" /></Field>
      <Field label="数据类型"><Select :model-value="node.dataType" :options="[{ label: '数字', value: 'number' }, { label: '结构体', value: 'struct' }]" @update:model-value="changeType" /></Field>
      <Field label="排序"><TextInput v-model="node.sort" type="number" /></Field>
      <template v-if="node.dataType === 'number'">
        <Field label="数字类型"><Select :model-value="node.numberType" :options="[{ label: 'int32 整数', value: 'int32' }, { label: 'float 单精度', value: 'float' }, { label: 'double 双精度', value: 'double' }]" @update:model-value="node.numberType = $event as typeof node.numberType" /></Field>
        <Field label="数据来源"><Select :model-value="node.sourceType" :options="[{ label: '设备上报', value: 'report' }, { label: '固定值', value: 'fixed' }, { label: '计算值', value: 'calculated' }]" @update:model-value="changeSource" /></Field>
        <Field v-if="node.sourceType === 'fixed'" label="固定值" required><TextInput v-model="node.fixedValue" type="number" /></Field>
        <Field label="单位符号"><TextInput v-model="node.unit" :maxlength="32" placeholder="如：℃" /></Field>
        <Field label="单位名称"><TextInput v-model="node.unitName" :maxlength="64" placeholder="如：摄氏度" /></Field>
        <Field label="最小值"><TextInput v-model="node.minValue" type="number" /></Field>
        <Field label="最大值"><TextInput v-model="node.maxValue" type="number" /></Field>
        <Field label="步长" :hint="stepHint"><TextInput v-model="node.stepValue" type="number" placeholder="如：0.01" /></Field>
        <div v-if="node.sourceType === 'calculated'" class="thing-formula">
          <div class="thing-formula-head">
            <span class="thing-formula-title">计算公式</span>
            <Button size="sm" variant="ghost" icon="edit" @click="formulaOpen = true">{{ formula ? '编辑公式' : '配置公式' }}</Button>
          </div>
          <p v-if="!formula" class="thing-formula-empty">尚未配置。点「配置公式」，从已创建的设备上报 / 固定值物模型中引用。</p>
          <p v-else class="thing-formula-preview" :title="formula"><span
            v-for="(token, index) in previewTokens" :key="index" :class="formulaTokenClass(token)">{{ token.text }}</span></p>
        </div>
      </template>
      <Field label="读写模式"><Select :model-value="node.accessMode" :options="[{ label: '只读', value: 'r' }, { label: '读写', value: 'rw' }]" @update:model-value="node.accessMode = $event === 'rw' ? 'rw' : 'r'" /></Field>
      <Field label="必填" group><Switch :model-value="Boolean(node.required)" :label="node.required ? '是' : '否'" @update:model-value="node.required = $event" /></Field>
      <Field label="说明" span><TextInput v-model="node.remark" multiline :rows="2" :maxlength="500" /></Field>
    </div>
    <div v-if="node.dataType === 'struct'" class="thing-node-children">
      <div class="thing-children-head">
        <span>子属性 <b>{{ node.children.length }}</b></span>
        <div v-if="depth < 8" class="thing-children-actions">
          <Button size="sm" icon="plus" @click="node.children.push(makeNode('number'))">数字</Button>
          <Button size="sm" icon="plus" @click="node.children.push(makeNode('struct'))">结构体</Button>
        </div>
      </div>
      <p v-if="!node.children.length" class="thing-children-empty">请添加数字子属性；结构体也可继续包含结构体。</p>
      <ThingModelNodeEditor v-for="(child, index) in node.children" :key="child.id ?? index" :node="child"
        :depth="depth + 1" :calculation-options="calculationOptions"
        :calculation-options-loading="calculationOptionsLoading" @remove="node.children.splice(index, 1)" />
    </div>

    <ThingModelFormulaDialog :open="formulaOpen" :node="node" :options="calculationOptions"
      :loading="calculationOptionsLoading" @close="formulaOpen = false" @save="applyFormula" />
  </section>
</template>
