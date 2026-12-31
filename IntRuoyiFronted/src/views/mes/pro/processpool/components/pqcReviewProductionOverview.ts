import type {
  TeamLeaderActiveOrderProcessDetailRespVO,
  TeamLeaderActiveOrderSignatureDetailRespVO,
  TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
} from '@/api/mes/pro/processpool/teamLeader'

// 进度只计算本订单分配量。未达标时不向上舍入到 100%，超量由数量核对单列显示。
export function productionProgress(process: Pick<TeamLeaderActiveOrderProcessDetailRespVO,
  'submittedQuantity' | 'requiredQuantity'>): number {
  const submitted = Number(process.submittedQuantity)
  const required = Number(process.requiredQuantity)
  if (process.submittedQuantity == null || String(process.submittedQuantity).trim() === '' ||
    !Number.isFinite(submitted) || submitted < 0 || !Number.isFinite(required) || required <= 0) {
    throw new Error('工序分配量或目标数量无效，无法计算报工进度')
  }
  if (submitted >= required) return 100
  return Math.min(99.9, Math.floor(submitted * 1000 / required) / 10)
}

export interface PqcReviewProductionParameter extends TeamLeaderActiveOrderSubmissionDeviceParameterRespVO {
  eventId: number | string
  submittedAt: string | number
  submitterName: string
  submitterSignature?: TeamLeaderActiveOrderSignatureDetailRespVO
  materialCode?: string
  materialName?: string
}

// 同一设备参数可能按产品或按物料报工，保留正式记录的来源和每次实际值。
export const productionParameters = (
  process: TeamLeaderActiveOrderProcessDetailRespVO
): PqcReviewProductionParameter[] => process.submissions.flatMap(submission => [
  ...submission.deviceParameters.map(parameter => ({
    ...parameter,
    eventId: submission.eventId,
    submittedAt: submission.submittedAt,
    submitterName: submission.submitterName,
    submitterSignature: submission.submitterSignature
  })),
  ...submission.materials.flatMap(material => material.deviceParameters.map(parameter => ({
    ...parameter,
    eventId: submission.eventId,
    submittedAt: submission.submittedAt,
    submitterName: submission.submitterName,
    submitterSignature: submission.submitterSignature,
    materialCode: material.materialCode,
    materialName: material.materialName
  })))
])

export const productionParameterValue = (
  parameter: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO
): string => {
  if (parameter.textValue != null && parameter.textValue !== '') return parameter.textValue
  if (parameter.value != null && parameter.value !== '') return String(parameter.value)
  return '未记录'
}
