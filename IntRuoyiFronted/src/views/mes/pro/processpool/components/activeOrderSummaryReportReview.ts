import type { TeamLeaderActiveOrderProcessDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'

// 分配量为 DECIMAL(24,6)，按最小单位核对，不能逐笔取整后再相加。
const allocationUnits = (value: number | string) => {
  if (typeof value === 'number' && value > Number.MAX_SAFE_INTEGER) return undefined
  const match = /^(\d+)(?:\.(\d{1,6}))?$/.exec(String(value).trim())
  return match ? BigInt(match[1] + (match[2] ?? '').padEnd(6, '0')) : undefined
}

const quantityText = (units: bigint) => {
  const digits = String(units).padStart(7, '0')
  return `${digits.slice(0, -6)}.${digits.slice(-6)}`.replace(/\.?0+$/, '')
}

// 详情只提供报工的最新复核状态，不能重建完工时的有效复核及物料折算结果。
export function summaryReportReviewLines({
  submittedQuantity,
  submissions,
  submissionCount
}: Pick<TeamLeaderActiveOrderProcessDetailRespVO, 'submittedQuantity' | 'submissions' | 'submissionCount'>): string[] {
  const total = allocationUnits(submittedQuantity)
  if (total === undefined) return ['报工总量无效']
  if (!Array.isArray(submissions) || submissions.length !== submissionCount) return ['报工明细不完整']

  const amounts = { pending: 0n, rejected: 0n, missing: 0n, unknown: 0n }
  let sum = 0n
  for (const submission of submissions) {
    const units = allocationUnits(submission.submittedQuantity)
    if (units === 0n && allocationUnits(submission.originalOutputQuantity) === 0n
      && allocationUnits(submission.originalLossQuantity)) continue
    if (!units) return ['报工分配量无效']
    sum += units
    const status = submission.reviewStatus
    if (status === 'APPROVED') continue
    if (status === 'PENDING' || status === 'PENDING_REVIEW') amounts.pending += units
    else if (status === 'REJECTED') amounts.rejected += units
    else if (!status) amounts.missing += units
    else amounts.unknown += units
  }
  if (sum !== total) return ['报工明细与总量不符']

  const lines: string[] = []
  if (total % 1000000n !== 0n) lines.push(`取整前 ${quantityText(total)}`)
  if (amounts.pending) lines.push(`待复核 ${quantityText(amounts.pending)}`)
  if (amounts.rejected) lines.push(`已驳回 ${quantityText(amounts.rejected)}`)
  if (amounts.missing) lines.push(`未见批准记录 ${quantityText(amounts.missing)}`)
  if (amounts.unknown) lines.push(`复核状态未知 ${quantityText(amounts.unknown)}`)
  return lines
}
