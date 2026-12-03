import test from 'node:test'
import assert from 'node:assert/strict'
import { decimalsOfStep, formatByStep } from '../precision.ts'

test('decimalsOfStep 由步长推导小数位', () => {
  assert.equal(decimalsOfStep(0.01), 2)
  assert.equal(decimalsOfStep(0.1), 1)
  assert.equal(decimalsOfStep(1), 0)
  assert.equal(decimalsOfStep(0.001), 3)
  assert.equal(decimalsOfStep(0.05), 2)
  assert.equal(decimalsOfStep(2.5), 1)
  assert.equal(decimalsOfStep(10), 0)
})

test('decimalsOfStep 未配置或非法步长回退 2 位', () => {
  assert.equal(decimalsOfStep(null), 2)
  assert.equal(decimalsOfStep(undefined), 2)
  assert.equal(decimalsOfStep(0), 2)
  assert.equal(decimalsOfStep(-1), 2)
})

test('decimalsOfStep 接受输入框传来的字符串', () => {
  assert.equal(decimalsOfStep('0.001'), 3)
})

test('formatByStep 保留尾零', () => {
  assert.equal(formatByStep(624, 0.01), '624.00')
  assert.equal(formatByStep(624.0004, 0.1), '624.0')
  assert.equal(formatByStep(24.98, 0.01), '24.98')
  assert.equal(formatByStep(3, 1), '3')
})

test('formatByStep 空值显示占位符', () => {
  assert.equal(formatByStep(null, 0.01), '—')
  assert.equal(formatByStep(undefined, 0.01), '—')
})
