// 只格式化展示文本。接口可能用字符串传递高精度数量，避免先转 Number 丢失整数位。
const formatDecimal = new Intl.NumberFormat('zh-CN', {
  useGrouping: false,
  maximumFractionDigits: 2
}).format as (value: number | string) => string

export const displayDecimal = (value: unknown): string => {
  if (value == null) return ''
  const text = String(value)
  const longDecimal = /^[+-]?\d*\.\d{3,}$/.test(text)
  const scientific = /^[+-]?(?:\d+\.?\d*|\.\d+)[eE][+-]?\d+$/.test(text)
  if (!longDecimal && !scientific) return text
  const rounded = formatDecimal(text)
  return rounded === '-0' ? '0' : rounded
}

export const decimalColumn = (_row: unknown, _column: unknown, value: unknown) =>
  displayDecimal(value)
