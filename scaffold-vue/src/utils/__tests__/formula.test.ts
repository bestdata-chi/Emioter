import test from 'node:test'
import assert from 'node:assert/strict'
import {
  formulaReferences,
  formulaWireMap,
  hasBalancedParentheses,
  removeReference,
  tokenizeFormula,
  unknownReferences,
  type FormulaOption,
} from '../formula.ts'

const options: FormulaOption[] = [
  { key: 'weather.rain', pathName: '气象 / 雨量', rootId: 7, sourceType: 'report', fixedValue: null, unit: 'mm' },
  { key: 'weather.offset', pathName: '气象 / 修正', rootId: 7, sourceType: 'fixed', fixedValue: 2.5, unit: null },
  { key: 'device.flow', pathName: '流量计 / 流量', rootId: 3, sourceType: 'report', fixedValue: null, unit: 'm³/h' },
]

test('每个可引用物模型各自分配一种线缆色', () => {
  const wires = formulaWireMap(options)
  assert.equal(new Set(wires.values()).size, 3)
  assert.equal(wires.get('weather.rain'), 1)
  assert.equal(wires.get('weather.offset'), 2)
  assert.equal(wires.get('device.flow'), 3)
})

test('公式分词区分引用、函数、运算符、数字与未知标识符', () => {
  const tokens = tokenizeFormula('square(weather.rain) + 2 * flow', options)
  assert.equal(tokens.filter(token => token.type === 'reference').length, 1)
  assert.equal(tokens.find(token => token.text === 'square')?.type, 'function')
  assert.equal(tokens.find(token => token.text === '2')?.type, 'number')
  assert.equal(tokens.find(token => token.text === '*')?.type, 'operator')
  assert.deepEqual(unknownReferences(tokens), ['flow'])
  assert.equal(tokens.find(token => token.text === 'weather.rain')?.wire, 1)
})

test('引用去重保持出现顺序，括号检查能识别不完整公式', () => {
  const tokens = tokenizeFormula('weather.rain + weather.rain * device.flow', options)
  assert.deepEqual(formulaReferences(tokens), ['weather.rain', 'device.flow'])
  assert.equal(hasBalancedParentheses('sqrt(weather.rain)'), true)
  assert.equal(hasBalancedParentheses('sqrt(weather.rain'), false)
  assert.equal(hasBalancedParentheses('weather.rain)'), false)
})

test('移除引用时清理悬空运算符和多余空格', () => {
  assert.equal(removeReference('weather.rain + device.flow', 'weather.rain'), 'device.flow')
  assert.equal(removeReference('weather.rain + device.flow', 'device.flow'), 'weather.rain')
  assert.equal(removeReference('sqrt(weather.rain) * 2 + device.flow', 'device.flow'), 'sqrt(weather.rain) * 2')
})
