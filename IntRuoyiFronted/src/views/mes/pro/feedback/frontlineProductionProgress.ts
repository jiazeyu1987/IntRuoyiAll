export type ProductionQuantityStatus = 'empty' | 'partial' | 'complete' | 'exceeded'

export function getProductionQuantityStatus(
  submittedQuantity: number,
  orderQuantity: number
): ProductionQuantityStatus {
  if (!Number.isFinite(submittedQuantity) || submittedQuantity < 0) {
    throw new Error('工序累计完成量无效，请刷新订单')
  }
  if (!Number.isFinite(orderQuantity) || orderQuantity <= 0) {
    throw new Error('订单数量无效，请刷新订单')
  }
  if (submittedQuantity === 0) return 'empty'
  if (submittedQuantity < orderQuantity) return 'partial'
  if (submittedQuantity === orderQuantity) return 'complete'
  return 'exceeded'
}
