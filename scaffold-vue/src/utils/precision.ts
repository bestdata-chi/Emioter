/** 物模型步长 → 小数位换算，与后端 MeasurementPrecision 保持一致：0.01 → 2 位、0.1 → 1 位、1 → 0 位。 */
export const DEFAULT_DECIMALS = 2

export function decimalsOfStep(step?: number | string | null): number {
  const value = typeof step === 'string' ? Number(step) : step
  if (value == null || !Number.isFinite(value) || value <= 0) return DEFAULT_DECIMALS
  let decimals = 0
  let scaled = value
  while (decimals < 6 && Math.abs(scaled - Math.round(scaled)) > 1e-9) {
    scaled *= 10
    decimals += 1
  }
  return decimals
}

/** 按步长格式化为固定小数位，补足尾零（624 → 624.00），用于实时值等需要“看得出精度”的位置。 */
export function formatByStep(value: number | string | null | undefined, step?: number | string | null): string {
  if (value == null || value === '') return '—'
  const number = Number(value)
  if (!Number.isFinite(number)) return String(value)
  return number.toFixed(decimalsOfStep(step))
}
