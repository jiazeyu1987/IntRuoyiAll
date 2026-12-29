import request from '@/config/axios'
import type { EdhrRouteId } from './batchExecution'

export type EdhrSignatureActionType =
  | 'FIELD_CHANGE'
  | 'FORM_REVIEW'
  | 'SUBMIT'
  | 'RECORD_CHANGE_REQUEST'
  | 'REVIEW_APPROVE'
  | 'APPROVE'
  | 'REJECT'
  | 'ARCHIVE_SEAL'

export interface EdhrSignaturePageReqVO extends PageParam {
  listFilters?: string
  executionId?: EdhrRouteId
  executionCode?: string
  actionType?: EdhrSignatureActionType
  actorId?: number
  actorName?: string
  processInstanceId?: string
  bpmTaskId?: string
  signedAtStart?: string
  signedAtEnd?: string
}

export interface EdhrSignatureSummaryVO {
  id: number
  executionId: number
  executionCode: string
  actorId: number
  actorName: string
  actorNickname?: string
  actorUsernameSnapshot?: string
  actorNicknameSnapshot?: string
  actorDeptIdSnapshot?: number
  actorDeptNameSnapshot?: string
  actorPostNamesSnapshot?: string
  actorRoleNamesSnapshot?: string
  actionType: EdhrSignatureActionType
  signatureMode: 'PASSWORD' | 'PIN'
  passwordVerified: boolean
  comment?: string
  signedAt: string
  businessOccurredAt?: string | number
  selectedSignedAt?: string
  signatureDisplayAt?: string
  signatureTimeMode?: 'SERVER_TIME' | 'USER_SELECTED'
  selectedTimeZone?: string
  selectedTimeReason?: string
  selectedTimePolicyVersion?: string
  selectedTimeAuditHash?: string
  processInstanceId?: string
  bpmTaskId?: string
  bpmTaskDefinitionKey?: string
  taskDefinitionKey?: string
  bpmTaskName?: string
  fieldAuditRevision?: number
  fieldAuditHeadHash?: string
  signatureCellKey?: string
  signatureRowIndex?: number
  signatureColumnIndex?: number
  reviewSourceType?: string
  reviewSourceId?: number
  reviewSourceName?: string
  approvalResult?: 'REVIEW_APPROVE' | 'APPROVE' | 'REJECT'
  reason?: string
  meaningText?: string
  signaturePurpose?: string
  authorizationBasis?: string
  authenticationMethod?: string
  recordVersionSnapshot?: string
  recordHashSnapshot?: string
  clientIpSnapshot?: string
  userAgentSnapshot?: string
  snapshotStatus?: string
}

export const getEdhrExecutionSignaturePage = async (params: EdhrSignaturePageReqVO, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean }) => {
  return await request.get<PageResult<EdhrSignatureSummaryVO[]>>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    url: '/mes/pro/batch-record-execution/signature-page',
    params
  })
}
