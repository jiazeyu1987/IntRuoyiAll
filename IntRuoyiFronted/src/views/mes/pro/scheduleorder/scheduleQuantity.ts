// 仅限制显示位数，整件排程仍使用原始需求量向上取整。
const quantityText = new Intl.NumberFormat('zh-CN', { useGrouping: false, maximumFractionDigits: 2 })
export const formatQuantity = (value?: number | null) => {
  if (value == null) return '—'
  const quantity = Number(value)
  return Number.isFinite(quantity) ? quantityText.format(quantity) : '—'
}

export const wholePieceScheduleHint = (remainingQuantity?: number | null) => {
  if (remainingQuantity == null) return ''
  const quantity = Number(remainingQuantity)
  return Number.isFinite(quantity) && quantity > 0 && !Number.isInteger(quantity)
    ? `剩余按 ${Math.ceil(quantity)} 个排程`
    : ''
}
