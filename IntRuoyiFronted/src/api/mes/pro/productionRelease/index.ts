import request from '@/config/axios'
import type { TeamLeaderActiveOrderDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'
import type { ErpProductionMaterialListVO } from '@/api/erp/production/material-list'

export interface ReleaseOrderException {
  code: string
  message: string
}

export const getPqcProductionReleaseOrderDetail = async (applicationId: string, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<{
    orderExceptions?: ReleaseOrderException[]
    inspectionRegulations: { taskId: string; processNames: string[]; available: boolean }[]
    processSops: { eventId: string | null; processNames: string[]; available: boolean; missingReason: string | null }[]
    detail: TeamLeaderActiveOrderDetailRespVO
    productionMaterialLists: ErpProductionMaterialListVO[]
  }>({ ignoreErrorMessage: options?.ignoreErrorMessage, isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent, url: '/mes/pro/production-release/pqc/order-detail', params: { applicationId } })
}

export const PQC_RELEASE_VIEW_PENDING = 'PENDING' as const
export const PQC_RELEASE_VIEW_COMPLETED = 'COMPLETED' as const
export const PQC_RELEASE_VIEW_PRODUCTION_RELEASED = 'PRODUCTION_RELEASED' as const
export const PQC_RELEASE_VIEW_RELEASED = 'RELEASED' as const
export const PQC_RELEASE_VIEW_VOIDED = 'VOIDED' as const
export const PQC_RELEASE_VIEW_REWORKED = 'REWORKED' as const
export const PQC_RELEASE_VIEW_CONCESSION_RELEASED = 'CONCESSION_RELEASED' as const

export type MesPqcProductionReleaseViewStatus =
  | typeof PQC_RELEASE_VIEW_PENDING
  | typeof PQC_RELEASE_VIEW_RELEASED
  | typeof PQC_RELEASE_VIEW_VOIDED
  | typeof PQC_RELEASE_VIEW_REWORKED
  | typeof PQC_RELEASE_VIEW_CONCESSION_RELEASED

export type MesProductionReleaseApplicationStatus =
  | 'PQC_RELEASE_PENDING'
  | 'PQC_RELEASE_WITHDRAWN'
  | 'PQC_APPROVAL_REVOKED'
  | 'PQC_RELEASE_REJECTED'
  | 'REPORT_UPLOAD_PENDING'
  | 'MANAGER_RELEASE_PENDING'
  | 'RELEASED'

export interface MesProductionReleaseBlockerRespVO {
  blockerType: string
  objectType: string
  objectId?: string
  objectCode?: string
  reason: string
  suggestion: string
  routeProcessId?: string
  processId?: string
  fieldCode?: string
  cellKey?: string
}

export interface MesProductionReleaseFailureRespVO {
  stage?: string
  currentStatus?: MesProductionReleaseApplicationStatus
  blockers: MesProductionReleaseBlockerRespVO[]
}

export interface MesPqcProductionReleaseApproveReqVO {
  applicationId: string
  pqcReleaseWorkTaskId: string
  expectedVersion: number
  idempotencyKey: string
  signaturePassword: string
  approvalOpinion?: string
}

export interface MesPqcProductionReleaseRejectReqVO {
  applicationId: string
  pqcReleaseWorkTaskId: string
  expectedVersion: number
  idempotencyKey: string
  rejectReason: string
}

export interface MesPqcProductionReleaseDecisionRespVO {
  orderExceptions?: ReleaseOrderException[]
  applicationId: string
  pqcReleaseWorkTaskId: string
  decision?: 'APPROVE' | 'REJECT' | 'NONCONFORMANCE_REWORK' | 'NONCONFORMANCE_VOID'
  status: MesProductionReleaseApplicationStatus
  rejectReason?: string
  batchExecutionId?: string
  signatureId?: string
  batchRecordEvidenceIds: string[]
  processInspectionEvidenceIds: string[]
  lossReportEvidenceIds: string[]
  lossReportFormCenterInstanceIds: string[]
  lossReportFieldAuditIds: string[]
  lossReportFieldAuditHeadHashes: string[]
  sourceSnapshotHash: string
  reportSnapshotHash?: string
  version: number
  decidedBy?: string
  decidedAt?: string | number
  decisionIdempotencyKey?: string | null
  decisionPayloadHash?: string | null
}

export interface MesPqcProductionReleasePageReqVO extends PageParam {
  includeReleaseRehearsals?: boolean
  listFilters?: string
  viewStatus: MesPqcProductionReleaseViewStatus | typeof PQC_RELEASE_VIEW_COMPLETED | typeof PQC_RELEASE_VIEW_PRODUCTION_RELEASED
  applicationId?: string
  pqcReleaseWorkTaskId?: string
  workOrderCode?: string
  batchCode?: string
}

export interface MesPqcProductionReleasePageItemRespVO {
  signatureFlow?: import('./rehearsal').RehearsalItem
  applicationId: string
  pqcReleaseWorkTaskId: string
  version: number
  viewStatus: MesPqcProductionReleaseViewStatus | 'SIGNATURE_FLOW_COMPLETED' | 'PQC_APPROVAL_REVOKED'
  applicationStatus: MesProductionReleaseApplicationStatus
  activeOrderId?: string
  workOrderId?: string
  workOrderCode?: string
  batchCode?: string
  projectCode?: string | null
  regulationFileName?: string | null
  inspectionFiles: import('../processpool').PqcInspectionFileLink[]
  productId?: string
  batchExecutionId?: string
  appliedAt?: string | number
  appliedBy?: string
  decidedAt?: string | number
  decidedBy?: string
  underReview?: boolean
  nonconformanceReviewId?: string
  nonconformanceDisposition?: string
  nonconformanceReason?: string
  nonconformanceClosedAt?: string | number
  approvalReady?: boolean
  approvalBlockerReason?: string
  approvalBlockerSuggestion?: string
}

export const approvePqcProductionRelease = async (data: MesPqcProductionReleaseApproveReqVO, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.post<MesPqcProductionReleaseDecisionRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: '/mes/pro/production-release/pqc/approve',
    data
  })
}

export const revokePqcProductionRelease = (
  data: { applicationId: string; pqcReleaseWorkTaskId: string; expectedVersion: number },
  isRequestContextCurrent: () => boolean
) => request.post<string | number>({
  url: '/mes/pro/production-release/pqc/revoke',
  data,
  isRequestContextCurrent,
  ignoreErrorMessage: true
})

export const rejectPqcProductionRelease = async (data: MesPqcProductionReleaseRejectReqVO, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.post<MesPqcProductionReleaseDecisionRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: '/mes/pro/production-release/pqc/reject',
    data
  })
}

export const getPqcProductionRelease = async (applicationId: string, options?: { prepareWorkTaskId?: string; ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  if (options?.prepareWorkTaskId) {
    return await request.post<MesPqcProductionReleaseDecisionRespVO>({
      ignoreErrorMessage: options.ignoreErrorMessage,
      isRequestContextCurrent: options.isRequestContextCurrent,
      url: '/mes/pro/production-release/pqc/prepare',
      params: { applicationId, pqcReleaseWorkTaskId: options.prepareWorkTaskId }
    })
  }
  return await request.get<MesPqcProductionReleaseDecisionRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: '/mes/pro/production-release/get',
    params: { applicationId }
  })
}

export const getPqcProductionReleasePage = async (params: MesPqcProductionReleasePageReqVO, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<PageResult<MesPqcProductionReleasePageItemRespVO[]>>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: '/mes/pro/production-release/pqc/page',
    params
  })
}
