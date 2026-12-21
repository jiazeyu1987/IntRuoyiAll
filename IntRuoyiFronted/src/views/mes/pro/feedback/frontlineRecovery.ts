import type { ProFrontlineFeedbackSubmitReqVO } from '@/api/mes/pro/feedback'

export type ProductionReceiptQuery = Pick<ProFrontlineFeedbackSubmitReqVO,
  'processPoolContext' | 'processPoolSubmissionIdempotencyKey' | 'actualEmployeeId' | 'signatureIdentityDomain'>

// 仅保存定位回执的字段，不在客户端保留签署密码、会话快照和正式表单。
export function receiptQuery(input: ProductionReceiptQuery): ProductionReceiptQuery {
  const { processPoolContext, processPoolSubmissionIdempotencyKey, actualEmployeeId, signatureIdentityDomain } = input
  return { processPoolContext, processPoolSubmissionIdempotencyKey, actualEmployeeId, signatureIdentityDomain }
}

export function beginProductionWrite(storage: Storage, key: string, query: ProductionReceiptQuery) {
  if (storage.getItem(key) !== null) throw new Error('有待核实的报工，请先核对原回执。')
  storage.setItem(key, JSON.stringify(receiptQuery(query)))
}

export function finishProductionWrite(storage: Storage, key: string, submissionId: string) {
  const raw = storage.getItem(key)
  if (raw !== null && JSON.parse(raw).processPoolSubmissionIdempotencyKey === submissionId) storage.removeItem(key)
}

export function isUncertainWrite(error: unknown) {
  if (!error || typeof error !== 'object') return false
  const { code, isAxiosError, response } = error as { code?: unknown; isAxiosError?: boolean; response?: { status: number } }
  if (isAxiosError) return !response || response.status >= 500 || response.status === 408
  return (Number(code) >= 500 && Number(code) < 600) || Number(code) === 408 ||
    code === 'INVALID_RECEIPT' || code === 'REQUEST_CONTEXT_EXPIRED'
}

export function batchInterruption(total: number, confirmed: number, group: number, uncertain: boolean) {
  return `本次共 ${total} 项，已确认提交 ${confirmed} 项，${uncertain ? '结果待核实' : '提交失败'} ${group} 项，尚未提交 ${total - confirmed - group} 项。` +
    (uncertain ? '请先核对，不要重复签署。' : '请处理后仅选择未签项目继续。')
}

export type ResultDraft = {
  values: string[]
  selectedEquipmentId?: number
  selectedEquipmentNumber?: string
}

type InspectionDraft = { scrapQuantity: number; items: Record<string, ResultDraft> }

function readInspectionDraft(storage: Storage, key: string) {
  const raw = storage.getItem(key)
  if (raw === null) return
  const draft = JSON.parse(raw) as InspectionDraft
  if (!Number.isSafeInteger(draft?.scrapQuantity) || draft.scrapQuantity < 0 ||
      !draft.items || typeof draft.items !== 'object' || Array.isArray(draft.items)) {
    throw new Error('本机检验草稿格式错误，请核对。')
  }
  return draft
}

// 损耗是任务级字段，与该任务的各项样本一起写入，不能按表格的恢复顺序互相覆盖。
export function writeResultDraft(storage: Storage, key: string, item: string, result: ResultDraft, scrapQuantity: number) {
  const previous = readInspectionDraft(storage, key)
  storage.setItem(key, JSON.stringify({ scrapQuantity, items: { ...previous?.items, [item]: result } }))
}

export function readResultDraft(storage: Storage, key: string, item: string, quantity: number, valid: (value: string) => boolean) {
  const saved = readInspectionDraft(storage, key)
  if (!saved || !Object.prototype.hasOwnProperty.call(saved.items, item)) return
  const draft = saved.items[item]
  if (!Array.isArray(draft?.values) || draft.values.length !== quantity ||
      !draft.values.every(value => typeof value === 'string' && valid(value)) ||
      (draft.selectedEquipmentNumber !== undefined && typeof draft.selectedEquipmentNumber !== 'string') ||
      (draft.selectedEquipmentId !== undefined && !/^[1-9]\d*$/.test(String(draft.selectedEquipmentId)))) {
    throw new Error('本机检验草稿与当前样本数量或项目要求不符，请核对后重新填写并保存。')
  }
  return { ...draft, scrapQuantity: saved.scrapQuantity }
}
