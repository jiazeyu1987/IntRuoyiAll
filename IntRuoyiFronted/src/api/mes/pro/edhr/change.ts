import request from '@/config/axios'
import type { EdhrRouteId } from './batchExecution'

export const EDHR_CHANGE_TYPE_VOID = 'VOID'
export const EDHR_CHANGE_TYPE_REOPEN = 'REOPEN'
export const EDHR_CHANGE_TYPE_SUPPLEMENT = 'SUPPLEMENT'

export const EDHR_CHANGE_STATUS_DRAFT = 'DRAFT'
export const EDHR_CHANGE_STATUS_SUBMITTED = 'SUBMITTED'
export const EDHR_CHANGE_STATUS_APPROVED = 'APPROVED'
export const EDHR_CHANGE_STATUS_REJECTED = 'REJECTED'
export const EDHR_CHANGE_STATUS_EFFECTIVE = 'EFFECTIVE'

export interface EdhrRecordChangePageReqVO extends PageParam {
  listFilters?: string
  changeType?: string
  targetScope?: string
  batchExecutionId?: EdhrRouteId
  executionId?: EdhrRouteId
  changeStatus?: string
}

export interface EdhrRecordChangeRequestReqVO {
  batchExecutionId?: EdhrRouteId
  executionId?: EdhrRouteId
  sourceArchiveId?: number
  reasonCategory?: string
  reasonText?: string
  password?: string
  comment?: string
  approverUserId?: EdhrRouteId
  startUserSelectAssignees?: Record<string, number[]>
}

export interface EdhrRecordChangeApproveReqVO {
  changeEventId: EdhrRouteId
  approverUserId?: EdhrRouteId
  password?: string
  comment?: string
}

export interface EdhrRecordChangeRespVO {
  id: EdhrRouteId
  changeCode?: string
  changeType?: string
  targetScope?: string
  batchExecutionId?: EdhrRouteId
  executionId?: EdhrRouteId
  sourceExecutionId?: number
  newExecutionId?: EdhrRouteId
  changeStatus?: string
  reasonCategory?: string
  reasonText?: string
  requestedBy?: EdhrRouteId
  approverUserId?: EdhrRouteId
  approvalWorkTaskId?: number
  canApprove?: boolean
  canResubmit?: boolean
  correctionWorkTaskId?: EdhrRouteId
  previousChangeEventId?: EdhrRouteId
  decisionReason?: string
  remark?: string
  approvalComment?: string
  revisionWorkTaskId?: EdhrRouteId
  revisionActionUrl?: string
  requestSignatureId?: number
  approvalSignatureId?: number
  previousStatus?: string
  newStatus?: string
  previousHeadHash?: string
  newHeadHash?: string
  previousArchiveHash?: string
  newArchiveHash?: string
  requestedAt?: string
  approvedAt?: string
  effectiveAt?: string
  bpmProcessInstanceId?: string
  bpmTaskId?: string
}

export interface EdhrBatchVoidApprovalResolutionReqVO {
  batchExecutionId: number
}

export interface EdhrBatchVoidApprovalResolutionRespVO {
  policyId: number
  policyMode: 'BPM_REQUIRED' | 'SIGNATURE_REQUIRED' | 'DIRECT'
  requiresBpm: boolean
  bpmProcessKey?: string
  effectExecutorCode?: string
}

export const requestVoidExecution = async (data: EdhrRecordChangeRequestReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/void-execution/request', data })

export const approveVoidExecution = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/void-execution/approve', data })

export const requestVoidBatchExecution = async (data: EdhrRecordChangeRequestReqVO) =>
  request.post<EdhrRecordChangeRespVO>({
    url: '/mes/pro/edhr-change/void-batch-execution/request',
    data
  })

export const resolveVoidBatchExecutionApproval = async (
  data: EdhrBatchVoidApprovalResolutionReqVO
) =>
  request.post<EdhrBatchVoidApprovalResolutionRespVO>({
    url: '/mes/pro/edhr-change/void-batch-execution/approval-resolution',
    data
  })

export const withdrawVoidBatchExecution = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({
    url: '/mes/pro/edhr-change/void-batch-execution/withdraw',
    data
  })

export const requestReopenBatch = async (data: EdhrRecordChangeRequestReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/reopen-batch/request', data })

export const approveReopenBatch = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/reopen-batch/approve', data })

export const requestReopenExecution = async (data: EdhrRecordChangeRequestReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/reopen-execution/request', data })

export const approveReopenExecution = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/reopen-execution/approve', data })

export const requestSupplement = async (data: EdhrRecordChangeRequestReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/supplement/request', data })

export type EdhrSupplementDraftReqVO = Pick<
  EdhrRecordChangeRequestReqVO,
  'batchExecutionId' | 'executionId' | 'reasonCategory' | 'reasonText' | 'comment'
>

export const saveSupplementDraft = async (data: EdhrSupplementDraftReqVO) =>
  request.put<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/supplement/save-draft', data })

export const submitSupplement = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/supplement/submit', data })

export const approveSupplement = async (data: EdhrRecordChangeApproveReqVO) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/supplement/approve', data })

export const getEdhrRecordChangePage = async (params: EdhrRecordChangePageReqVO) =>
  request.get<PageResult<EdhrRecordChangeRespVO[]>>({ url: '/mes/pro/edhr-change/page', params })

export const getEdhrRecordChange = async (id: EdhrRouteId) =>
  request.get<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/get', params: { id } })

export const getEdhrRecordChangeApprovers = async () =>
  request.get<Array<{ id: EdhrRouteId; nickname: string; username: string }>>({ url: '/mes/pro/edhr-change/approvers' })

export const decideEdhrRecordChange = async (data: { changeEventId: EdhrRouteId; decision: 'REJECTED' | 'RETURNED'; reason: string; comment?: string; password: string }) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/decide', data })

export const resubmitEdhrRecordChange = async (data: EdhrRecordChangeRequestReqVO & { changeEventId: EdhrRouteId }) =>
  request.post<EdhrRecordChangeRespVO>({ url: '/mes/pro/edhr-change/resubmit', data })
