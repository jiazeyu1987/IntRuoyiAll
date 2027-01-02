import type { OwnReturnRow } from '@/api/mes/pro/processpool/frontlineReturnCorrection'
import type { HandoffTask } from '@/api/mes/pro/handoff'
import type { FrontlineSignatureScope } from '@/api/mes/pro/employeeSignatureCredential'
import type {
  ProcessPoolTimelineEventVO, ProcessPoolTimelineDeviceParameterReadingVO,
  ProcessPoolTimelineLossDetailVO, ProcessPoolTimelineSelectedDeviceVO
} from '@/api/mes/pro/processpool'
import type { ProcessPoolProductionReportCorrectionReqVO } from '@/api/mes/pro/processpool/eventRevision'
import { toDateTimeValue } from '@/utils/formatTime'
import { requireExactJavaLong } from '@/utils/exactJavaLong'

export type ReturnedMaterialProgress = (
  details: { materialId: string | number; outputQuantity: number }[],
  factors: Record<string, number | null | undefined> | undefined,
  returnedLossOnly?: boolean
) => { quantity: number; error?: undefined } | { error: string; quantity?: undefined }

export type ProductionReturnScope = FrontlineSignatureScope & { workOrderId: number; leaderId: number }
export type ProductionReturnLookupScope = Pick<ProductionReturnScope,
  'activeOrderId' | 'routeId' | 'routeProcessId' | 'processId' | 'workOrderId' | 'leaderId'
>
export interface ProductionReturn {
  task: HandoffTask
  event: ProcessPoolTimelineEventVO
  snapshot: ProductionSnapshot
  scope: ProductionReturnScope
}
interface ProductionSnapshot {
  activeOrderId: number
  signatureIdentityDomain: FrontlineSignatureScope['identityDomain']
  clearanceConfirmations?: { key: string; label: string; confirmed: boolean; description: string }[]
  deviceMeteringValidity?: { deviceId: string | number; inMeteringValidityPeriod: boolean }[]
  equipmentParameterRules?: Record<string, ProcessPoolTimelineDeviceParameterReadingVO[]>
}

const same = (a: unknown, b: unknown) => a != null && b != null && String(a) === String(b)

export type PendingProductionReturn = { leader: ProductionReturn } | { own: OwnReturnRow }

// 只展示当前签名人的第一笔。时间相同时按原待办编号排序，不把长编号转成 JS 数字。
export function firstProductionReturn(scope: ProductionReturnScope, records: ProductionReturn[], rows: OwnReturnRow[]) {
  const pending: { record: PendingProductionReturn; time: number; id: string }[] = []
  const add = (record: PendingProductionReturn, at: string | number | Date | undefined, id: string) => {
    const time = toDateTimeValue(at)?.getTime()
    if (time === undefined) throw new Error('报工驳回时间无效，请联系班长核对。')
    pending.push({ record, time, id })
  }
  for (const leader of records) add({ leader }, leader.event.submissionReviewedAt, String(leader.task.id))
  for (const own of rows) {
    if (scope.identityDomain !== 'SYSTEM_USER' || !same(own.actualEmployeeId, scope.actualEmployeeId) ||
        !same(own.activeOrderId, scope.activeOrderId) || !same(own.routeProcessId, scope.routeProcessId)) continue
    if (!same(own.workOrderId, scope.workOrderId) || !same(own.routeId, scope.routeId) || !same(own.processId, scope.processId)) {
      throw new Error('退回报工与当前订单或工序不一致，请联系班长核对。')
    }
    add({ own }, own.rejectedAt, own.returnTaskId)
  }
  pending.sort((a, b) => a.time - b.time || a.id.length - b.id.length || a.id.localeCompare(b.id))
  return pending[0]?.record
}

export const isProductionReturnTask = (task: HandoffTask, scope: ProductionReturnLookupScope) =>
  task.taskType === 'PRODUCTION_REVIEW' && task.sourceType === 'PROCESS_POOL_EVENT_REJECTED_REVIEW' &&
  task.status === 'TODO' && !task.notificationOnly && same(task.activeOrderId, scope.activeOrderId) &&
  same(task.workOrderId, scope.workOrderId) && same(task.routeProcessId, scope.routeProcessId)

// 生产报工的周期来自签名时的原始记录；时间线顶层的 activeOrderId 属于 PQC。
export const matchProductionReturn = (
  task: HandoffTask, event: ProcessPoolTimelineEventVO, scope: ProductionReturnScope
): ProductionReturn | undefined => {
  if (!isProductionReturnTask(task, scope)) return
  const employeeIdentity = requireExactJavaLong(event.actualEmployeeUserId, '原报工员工编号')
  const actualEmployeeId = Number(employeeIdentity)
  if (!Number.isSafeInteger(actualEmployeeId) || String(actualEmployeeId) !== employeeIdentity) {
    throw new Error('原报工员工编号不是精确标识，请联系生产班长。')
  }
  if (actualEmployeeId !== scope.actualEmployeeId) return
  if (!event.originalPayloadJson) throw new Error('驳回报工缺少原始提交记录，请联系生产班长。')
  const snapshot: ProductionSnapshot = JSON.parse(event.originalPayloadJson)
  if (!['SYSTEM_USER', 'MES_EMPLOYEE_PROFILE'].includes(snapshot.signatureIdentityDomain)) {
    throw new Error('驳回报工缺少有效的原签名身份，请联系生产班长。')
  }
  if (snapshot.signatureIdentityDomain !== scope.identityDomain) return
  const reviews = event.expectedReviews?.filter(review => same(review.eventId, task.sourceId) &&
    review.reviewStatus === 'REJECTED' && same(review.reviewId, task.roundId))
  if (!same(event.id, task.sourceId) || !same(snapshot.activeOrderId, scope.activeOrderId) ||
      !same(event.workOrderId, scope.workOrderId) || !same(event.routeId, scope.routeId) ||
      !same(event.routeProcessId, scope.routeProcessId) || !same(event.processId, scope.processId) ||
      !same(event.submissionReviewLeaderUserId, scope.leaderId) ||
      event.submissionReviewStatus !== 'REJECTED' || reviews?.length !== 1) {
    throw new Error('驳回任务与当前报工或复核轮次不一致，请刷新待办。')
  }
  if (event.released || event.reportAllocations?.some(item => item.released) ||
      event.temporaryFrozen || event.nonconformanceReviewPending) {
    throw new Error('该报工已放行或冻结，不能在生产作业页更正。')
  }
  return { task, event, snapshot, scope }
}

const nonnegative = (value: unknown, label: string) => {
  if (value == null || String(value).trim() === '' || !Number.isFinite(Number(value)) || Number(value) < 0) {
    throw new Error(label + '不能为空或小于 0。')
  }
  return Number(value)
}
const asLoss = (item: ProcessPoolTimelineLossDetailVO) => ({
  reasonId: String(item.reasonId) === '-1' ? '-1' : requireExactJavaLong(item.reasonId, '损耗原因'),
  name: item.reasonName,
  quantity: nonnegative(item.quantity, '损耗数量')
})
const deviceId = (item: ProcessPoolTimelineSelectedDeviceVO) => requireExactJavaLong(item.deviceId, '设备编号')
const readingKey = (item: ProcessPoolTimelineDeviceParameterReadingVO) => deviceId(item) + ':' + item.parameterCode
const roundLoss = (value: number) => Number(value.toFixed(3))

export function createReturnDraft(record: ProductionReturn, reasons: { key: string; label: string }[]) {
  const { event, snapshot } = record
  const devices = (event.selectedDevices || []).map(device => ({
    ...device, deviceId: deviceId(device),
    metering: snapshot.deviceMeteringValidity?.find(row => same(row.deviceId, device.deviceId))?.inMeteringValidityPeriod
  }))
  const parameters = new Map<string, ProcessPoolTimelineDeviceParameterReadingVO>()
  const register = (item: ProcessPoolTimelineDeviceParameterReadingVO) => {
    const key = readingKey(item)
    const previous = parameters.get(key)
    if (previous && (previous.value !== item.value || previous.textValue !== item.textValue)) {
      throw new Error('原报工中同一设备的参数值不一致，请由班长核查。')
    }
    if (!previous) {
      const rules = item.deviceCode && snapshot.equipmentParameterRules?.[item.deviceCode]
      const rule = rules && rules.find(row => row.parameterCode === item.parameterCode)
      parameters.set(key, { ...rule, ...item })
    }
    return key
  }
  const reportKeys = (event.deviceParameterReadings || []).map(register)
  const reportLoss = new Map<string, ReturnType<typeof asLoss>>()
  for (const item of event.lossDetails || []) {
    const row = asLoss(item)
    const existing = reportLoss.get(row.reasonId)
    if (existing) existing.quantity = roundLoss(existing.quantity + row.quantity)
    else reportLoss.set(row.reasonId, row)
  }
  // 报工合计已含物料明细；只把差额列为单独的报工损耗。
  const materials = (event.materialDetails || []).map(material => {
    const losses = (material.lossDetails || []).map(asLoss)
    for (const loss of losses) {
      const total = reportLoss.get(loss.reasonId)
      if (!total || total.quantity < loss.quantity) throw new Error('原报工的物料损耗与合计不一致。')
      total.quantity = roundLoss(total.quantity - loss.quantity)
    }
    return {
      materialId: requireExactJavaLong(material.materialId, '物料编号'), name: material.materialName,
      outputQuantity: nonnegative(material.outputQuantity, '物料完成数量'), losses,
      lossQuantity: nonnegative(material.lossQuantity, '物料损耗数量'),
      selectedDevice: material.selectedDevice && { deviceId: deviceId(material.selectedDevice) },
      selectedDevices: material.selectedDevices?.map(item => ({ deviceId: deviceId(item) })),
      parameterKeys: (material.deviceParameterReadings || []).map(register)
    }
  })
  const losses = [...reportLoss.values()].filter(item => !materials.length || item.quantity > 0)
  for (const group of materials.length ? materials.map(item => item.losses) : [losses]) {
    for (const reason of reasons) {
      if (!group.some(item => item.reasonId === reason.key)) {
        group.push({ reasonId: reason.key, name: reason.label, quantity: 0 })
      }
    }
  }
  return { outputQuantity: nonnegative(event.outputQuantity, '报工数量'), losses, materials, devices, parameters, reportKeys }
}
export type ProductionReturnDraft = ReturnType<typeof createReturnDraft>

export function buildReturnRequest(
  { event, task }: ProductionReturn, draft: ProductionReturnDraft, reason: string, password: string
): ProcessPoolProductionReportCorrectionReqVO {
  const revision = event.displayedRevisionId
  if (revision == null || !Number.isSafeInteger(revision) || revision < 0 || !event.displayedPayloadHash) {
    throw new Error('缺少报工原版本，请刷新后重新打开。')
  }
  if (!reason.trim() || !password) throw new Error('请填写更正原因并完成签名。')
  const returnedLossOnly = event.outputQuantity === 0 && Number(event.lossQuantity) > 0
  if (!Number.isFinite(draft.outputQuantity) || draft.outputQuantity < 0 ||
      (draft.outputQuantity === 0 && !returnedLossOnly)) throw new Error('报工数量必须大于 0。')
  const reading = (key: string) => {
    const row = draft.parameters.get(key)
    if (!row?.parameterCode) throw new Error('原报工缺少设备参数编号。')
    const ids = { deviceId: deviceId(row), parameterCode: row.parameterCode }
    if (row.textValue != null) {
      if (!row.textValue.trim()) throw new Error('工艺参数不能为空。')
      return { ...ids, textValue: row.textValue.trim() }
    }
    if (row.value == null || row.value === '' || !Number.isFinite(Number(row.value))) throw new Error('请填写有效工艺参数。')
    return { ...ids, value: Number(row.value) }
  }
  const total = new Map<string, number>()
  const collect = (rows: ProductionReturnDraft['losses']) => rows.flatMap(row => {
    const quantity = nonnegative(row.quantity, '损耗数量')
    if (!quantity) return []
    total.set(row.reasonId, roundLoss((total.get(row.reasonId) ?? 0) + quantity))
    return [{ reasonId: row.reasonId, quantity }]
  })
  collect(draft.losses)
  const materialDetails = draft.materials.map(material => {
    const lossDetails = collect(material.losses)
    return {
      materialId: material.materialId, outputQuantity: nonnegative(material.outputQuantity, '物料完成数量'),
      lossQuantity: roundLoss(lossDetails.reduce((sum, item) => sum + item.quantity, 0)), lossDetails,
      selectedDevice: material.selectedDevice, selectedDevices: material.selectedDevices,
      deviceParameterReadings: material.parameterKeys.map(reading)
    }
  })
  if (draft.outputQuantity === 0 && (!total.size || !materialDetails.length ||
      materialDetails.some(item => item.outputQuantity !== 0))) throw new Error('请核对单独报损的产量和损耗数量。')
  return {
    eventId: event.id, expectedRejectedReviewId: requireExactJavaLong(task.roundId, '原驳回轮次'),
    expectedRevisionId: revision, expectedPayloadHash: event.displayedPayloadHash,
    changeReason: reason.trim(), signaturePassword: password,
    outputQuantity: draft.outputQuantity, materialDetails,
    lossDetails: Array.from(total, ([reasonId, quantity]) => ({ reasonId, quantity })),
    deviceParameterReadings: draft.reportKeys.map(reading)
  }
}
