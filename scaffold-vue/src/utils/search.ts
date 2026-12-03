/* ============================================================
   查询框内的状态筛选：状态不再单独占一个下拉，直接写进查询框。
   只有整串正好是状态词时才转成状态条件 —— 名称里带「启用」的记录
   仍然按关键词搜索，不会被误判。
   ============================================================ */

export interface StatusKeywordQuery {
  /** 去掉状态词后剩下的关键词 */
  keyword: string
  /** '' 不筛状态；'1' 启用；'0' 停用 */
  enabled: string
}

export const STATUS_ON_WORDS = ['启用', '已启用', '开启', '正常']
export const STATUS_OFF_WORDS = ['停用', '已停用', '禁用', '关闭']

export function splitStatusKeyword(
  value: string | null | undefined,
  onWords: string[] = STATUS_ON_WORDS,
  offWords: string[] = STATUS_OFF_WORDS,
): StatusKeywordQuery {
  const keyword = (value ?? '').trim()
  if (!keyword) return { keyword: '', enabled: '' }
  if (onWords.includes(keyword)) return { keyword: '', enabled: '1' }
  if (offWords.includes(keyword)) return { keyword: '', enabled: '0' }
  return { keyword, enabled: '' }
}
