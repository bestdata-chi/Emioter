import test from 'node:test'
import assert from 'node:assert/strict'
import { splitStatusKeyword } from '../search.ts'

test('splitStatusKeyword 空查询不筛状态', () => {
  assert.deepEqual(splitStatusKeyword(''), { keyword: '', enabled: '' })
  assert.deepEqual(splitStatusKeyword('   '), { keyword: '', enabled: '' })
  assert.deepEqual(splitStatusKeyword(null), { keyword: '', enabled: '' })
})

test('splitStatusKeyword 整串是启用词时只筛启用', () => {
  assert.deepEqual(splitStatusKeyword('启用'), { keyword: '', enabled: '1' })
  assert.deepEqual(splitStatusKeyword(' 已启用 '), { keyword: '', enabled: '1' })
  assert.deepEqual(splitStatusKeyword('正常'), { keyword: '', enabled: '1' })
})

test('splitStatusKeyword 整串是停用词时只筛停用', () => {
  assert.deepEqual(splitStatusKeyword('停用'), { keyword: '', enabled: '0' })
  assert.deepEqual(splitStatusKeyword('禁用'), { keyword: '', enabled: '0' })
  assert.deepEqual(splitStatusKeyword('关闭'), { keyword: '', enabled: '0' })
})

test('splitStatusKeyword 名称里含状态词时仍按关键词搜索', () => {
  assert.deepEqual(splitStatusKeyword('启用后的转发'), { keyword: '启用后的转发', enabled: '' })
  assert.deepEqual(splitStatusKeyword('停用规则'), { keyword: '停用规则', enabled: '' })
})

test('splitStatusKeyword 普通关键词去首尾空白后原样返回', () => {
  assert.deepEqual(splitStatusKeyword(' 水文 '), { keyword: '水文', enabled: '' })
})

test('splitStatusKeyword 支持自定义状态词', () => {
  assert.deepEqual(splitStatusKeyword('在线', ['在线'], ['离线']), { keyword: '', enabled: '1' })
  assert.deepEqual(splitStatusKeyword('离线', ['在线'], ['离线']), { keyword: '', enabled: '0' })
})
