import type { ProcessPoolTimelineEventVO } from '@/api/mes/pro/processpool'

// 只核对展示范围，原始摘要留在 expectedReview 中交给服务端校验。
export function internalReviewProblem(row: ProcessPoolTimelineEventVO) {
  const hash = row.expectedReviews?.[0]?.internalReviewHash
  const items = row.internalReviewItems
  if (hash == null && (items == null || (Array.isArray(items) && !items.length))) return ''
  if (typeof hash !== 'string' || !hash.trim() || !Array.isArray(items) || !items.length ||
      items.some(item => !item || item.lastStep !== false || item.eventId == null ||
        !item.name?.trim() || !item.signerName?.trim() || !item.signatureId || item.signedAt == null ||
        item.outputQuantity == null || item.lossQuantity == null)) {
    return `报工 ${row.id} 的内部工序复核信息不完整，请刷新后重新核对`
  }
  return ''
}
