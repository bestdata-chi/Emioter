/**
 * 计算公式的展示分词：把纯文本公式拆成可着色的片段。
 * 每个可引用节点分配一种线缆色，公式、引用清单与物模型库共用同一色号。
 */

export interface FormulaOption {
  key: string
  pathName: string
  rootId: number
  sourceType: string
  fixedValue: number | null
  unit: string | null
}

export type FormulaTokenType = 'reference' | 'function' | 'unknown' | 'number' | 'operator' | 'space' | 'text'

export interface FormulaToken {
  text: string
  type: FormulaTokenType
  key?: string
  wire?: number
}

export const FORMULA_FUNCTIONS = [
  'square', 'sqrt', 'pow', 'sin', 'cos', 'tan', 'asin', 'acos', 'atan',
  'abs', 'ln', 'log10', 'exp', 'floor', 'ceil', 'round', 'min', 'max',
] as const

const FUNCTION_SET = new Set<string>(FORMULA_FUNCTIONS)
const TOKEN_PATTERN = /([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)*)|(\d+(?:\.\d+)?)|([+\-*/%^(),])|(\s+)/g

/** 可引用节点 → 线缆色号（1–10）。按后端返回顺序分配，同一节点颜色稳定。 */
export function formulaWireMap(options: FormulaOption[]): Map<string, number> {
  return new Map(options.map((option, index) => [option.key, (index % 10) + 1]))
}

export function tokenizeFormula(text: string, options: FormulaOption[] = []): FormulaToken[] {
  const byKey = new Map(options.map(option => [option.key, option]))
  const wires = formulaWireMap(options)
  const tokens: FormulaToken[] = []
  let cursor = 0
  for (const match of text.matchAll(TOKEN_PATTERN)) {
    const index = match.index ?? 0
    if (index > cursor) tokens.push({ text: text.slice(cursor, index), type: 'text' })
    const word = match[0]
    if (match[1]) {
      const option = byKey.get(word)
      if (option) tokens.push({ text: word, type: 'reference', key: word, wire: wires.get(word) })
      else if (FUNCTION_SET.has(word.toLowerCase())) tokens.push({ text: word, type: 'function' })
      else tokens.push({ text: word, type: 'unknown' })
    } else if (match[2]) tokens.push({ text: word, type: 'number' })
    else if (match[3]) tokens.push({ text: word, type: 'operator' })
    else tokens.push({ text: word, type: 'space' })
    cursor = index + word.length
  }
  if (cursor < text.length) tokens.push({ text: text.slice(cursor), type: 'text' })
  return tokens
}

/** 片段的展示类名：引用带线缆色，函数、数字、运算符与未知标识符各自区分。 */
export function formulaTokenClass(token: FormulaToken): string {
  switch (token.type) {
    case 'reference': return `fx-reference wire-${token.wire ?? 1}`
    case 'function': return 'fx-function'
    case 'number': return 'fx-number'
    case 'operator': return 'fx-operator'
    case 'unknown': return 'fx-unknown'
    default: return ''
  }
}

/** 公式里真正引用到、且已配置的物模型键，按出现顺序去重。 */
export function formulaReferences(tokens: FormulaToken[]): string[] {
  const seen = new Set<string>()
  const keys: string[] = []
  for (const token of tokens) {
    if (token.type !== 'reference' || !token.key || seen.has(token.key)) continue
    seen.add(token.key)
    keys.push(token.key)
  }
  return keys
}

/** 不是函数、也不在可引用列表里的标识符，保存前提示用户。 */
export function unknownReferences(tokens: FormulaToken[]): string[] {
  return [...new Set(tokens.filter(token => token.type === 'unknown').map(token => token.text))]
}

/** 括号必须成对，提前拦截明显不完整的公式。 */
export function hasBalancedParentheses(text: string): boolean {
  let depth = 0
  for (const char of text) {
    if (char === '(') depth += 1
    else if (char === ')') {
      depth -= 1
      if (depth < 0) return false
    }
  }
  return depth === 0
}

/** 移除某个引用，并清理因此悬空的运算符与多余空格。 */
export function removeReference(text: string, key: string): string {
  let result = tokenizeFormula(text)
    .filter(token => !(token.text === key && (token.type === 'unknown' || token.type === 'reference')))
    .map(token => token.text)
    .join('')
  result = result.replace(/\s*([+\-*/%^])\s*([+\-*/%^])\s*/g, ' $2 ')
  result = result.replace(/^\s*[+\-*/%^]\s*/, '').replace(/\s*[+\-*/%^]\s*$/, '')
  return result.replace(/\s{2,}/g, ' ').trim()
}
