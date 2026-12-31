import type { SubmissionReviewExpectedContext, ProcessPoolTimelineDetailVO } from '@/api/mes/pro/processpool'
import { parseExactIntegerJson } from '@/utils/exactIntegerJson'

export interface PqcReviewItem {
  key: string
  groupKey: string
  eventId: string
  processName: string
  itemName: string
  inspectionType: string
  roundNo?: number
  businessDate?: string | number[]
  signature?: {
    signatureId: number | string
    signer?: string
    signedAt: string | number
    completedAt?: string | number
  }
  submissionReviewStatus?: string
  standardLowerLimit?: number | string
  standardUpperLimit?: number | string
  standardPrecision?: number
  inspectionTool?: string
  samplingPlanText?: string
  selectedEquipmentCode?: string
  standardText?: string
  inspectionMethod?: string
  standardUnit?: string
  selectedEquipmentName?: string
  selectedEquipmentNumber?: string
  inspectionTotal?: number | string
  lossQuantity?: number | string
  sampleValues: string[]
  choice: boolean
  judgement?: string
  inSignature: boolean
}
const record = (value: unknown): value is Record<string, any> => value !== null && typeof value === 'object' && !Array.isArray(value)

export function buildPqcReviewItems(detail: ProcessPoolTimelineDetailVO): { rows: PqcReviewItem[]; error?: string } {
  try {
    const scope = new Set(detail.expectedReviews?.map(context => String(context.eventId)) || [])
    const submissions = detail.pqcProcessSubmissions
    if (!submissions?.length) throw new Error('缺少正式检验记录明细，无法完成全项复核')
    const visible = new Set(submissions.map(submission => String(submission.id)))
    if ([...scope].some(id => !visible.has(id))) throw new Error('本次签名组的部分检验记录不可见，禁止签名')
    const rows: PqcReviewItem[] = []
    for (const submission of submissions) {
      if (!submission.originalPayloadJson) throw new Error(`检验记录 ${submission.id} 缺少正式快照`)
      const payload = parseExactIntegerJson(submission.originalPayloadJson)
      if (!record(payload)) throw new Error(`检验记录 ${submission.id} 快照格式无效`)
      const snapshot = payload.rawPayload === undefined ? payload : payload.rawPayload
      if (!record(snapshot) || !Array.isArray(snapshot.pqcItemDetails) || !snapshot.pqcItemDetails.length) {
        throw new Error(`检验记录 ${submission.id} 缺少正式项目明细`)
      }
      const { signatureId, signerName, signedAt, completedAt } = submission
      const signature = signatureId != null && signedAt != null
        ? { signatureId, signer: signerName, signedAt, completedAt } : undefined
      for (const [index, item] of snapshot.pqcItemDetails.entries()) {
        if (!record(item) || !item.itemCode || !item.itemName || !Array.isArray(item.sampleValues) ||
            !item.sampleValues.length || item.sampleValues.some((value: unknown) => value == null || String(value).trim() === '')) {
          throw new Error(`检验记录 ${submission.id} 的第 ${index + 1} 项缺少完整项目或样本数据`)
        }
        const processId = submission.qaProcessId
        const processName = submission.qaProcessName
        if (processId == null || !processName) throw new Error(`检验记录 ${submission.id} 缺少正式检验工序`)
        const configured = Array.isArray(snapshot.selectedProcess?.inspectionItems)
          ? snapshot.selectedProcess.inspectionItems.find((candidate: Record<string, unknown>) => candidate.itemCode === item.itemCode) : undefined
        rows.push({
          key: JSON.stringify([String(submission.id), index, item.itemCode]),
          groupKey: JSON.stringify([String(processId), item.itemCode, item.itemName, item.inspectionMethod,
            item.standardText, item.standardLowerLimit, item.standardUpperLimit, item.standardUnit, item.resultType,
            item.standardPrecision, configured?.inspectionTool, configured?.samplingPlanText]),
          eventId: String(submission.id), processName, itemName: item.itemName,
          inspectionType: submission.inspectionType || '', roundNo: submission.roundNo,
          businessDate: snapshot.businessDate, signature,
          submissionReviewStatus: submission.submissionReviewStatus,
          standardText: item.standardText, inspectionMethod: item.inspectionMethod, standardUnit: item.standardUnit,
          standardLowerLimit: item.standardLowerLimit, standardUpperLimit: item.standardUpperLimit,
          standardPrecision: item.standardPrecision, inspectionTool: configured?.inspectionTool,
          samplingPlanText: configured?.samplingPlanText, selectedEquipmentCode: item.selectedEquipmentCode,
          selectedEquipmentName: item.selectedEquipmentName, selectedEquipmentNumber: item.selectedEquipmentNumber,
          inspectionTotal: snapshot.inspectionTotal, lossQuantity: snapshot.scrapQuantity, sampleValues: item.sampleValues.map(String),
          choice: item.resultType === 'BOOLEAN', judgement: item.judgement || item.itemResult,
          inSignature: scope.has(String(submission.id))
        })
      }
    }
    // 每组仍保留每次提交和每个样本，合并只影响重复项目的显示。
    const groups = new Map<string, PqcReviewItem[]>()
    for (const row of rows) {
      if (!groups.has(row.groupKey)) groups.set(row.groupKey, [])
      groups.get(row.groupKey)!.push(row)
    }
    return { rows: [...groups.values()].flat() }
  } catch (error) {
    return { rows: [], error: error instanceof Error ? error.message : String(error) }
  }
}

export function isPqcReviewComplete(rows: PqcReviewItem[], checked: string[], expectedIds: string[]): boolean {
  if (!expectedIds.length) return false
  const selected = new Set(checked)
  return expectedIds.every(id => {
    const items = rows.filter(row => row.inSignature && row.eventId === id)
    return items.length > 0 && items.every(item => selected.has(item.key))
  })
}

export const pqcReviewContextKey = (contexts?: SubmissionReviewExpectedContext[]) => JSON.stringify(
  contexts?.map(context => [String(context.eventId), context.payloadHash, String(context.revisionId),
    String(context.reviewId), String(context.reviewRound)]).sort((left, right) => left[0].localeCompare(right[0]))
)

export const formatPqcReviewStandard = (detail: Pick<PqcReviewItem, 'standardLowerLimit' | 'standardUpperLimit' | 'standardUnit' | 'standardText'>) => {
  const lower = detail.standardLowerLimit
  const upper = detail.standardUpperLimit
  const unit = detail.standardUnit || ''
  const hasLower = lower !== undefined && lower !== null && String(lower).trim() !== ''
  const hasUpper = upper !== undefined && upper !== null && String(upper).trim() !== ''
  const range = hasLower && hasUpper ? `${lower} ~ ${upper}${unit}`
    : hasLower ? `≥ ${lower}${unit}` : hasUpper ? `≤ ${upper}${unit}` : ''
  return [detail.standardText, range].filter(Boolean).join('；') || '无'
}
export const formatPqcReviewJudgement = (value?: string) => {
  if (!value) return '尚无判定'
  const labels: Record<string, string> = {
    SUCCESS: '合格', PASS: '合格', DETECTION_SUCCESS: '合格',
    FAILURE: '不合格', FAIL: '不合格', DETECTION_FAILURE: '不合格', PENDING: '待判定'
  }
  return labels[value] || (/^[A-Z_]+$/.test(value) ? '判定未识别，请核对记录' : value)
}
