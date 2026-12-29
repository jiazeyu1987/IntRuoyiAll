import request from '@/config/axios'
import qs from 'qs'
import { generateUUID } from '@/utils'

const REGISTRATION_CERTIFICATE_UPLOAD_REQUEST_ID_HEADER = 'X-DCC-Request-Id'
const REGISTRATION_MATERIAL_SUBMIT_TIMEOUT_MS = 120_000

export type DccRegistrationCertificateStatus =
  | 'DRAFT'
  | 'PENDING_EFFECTIVE'
  | 'CURRENT'
  | 'OLD'
  | 'VOIDED'

export type DccRegistrationCertificateReminderVisualState =
  | 'EXPIRED'
  | 'NONE'
  | 'CLEARED'
  | 'T_30'
  | 'T_8'
  | 'T_2'
  | 'T_1'
  | 'CE_T_18'
  | 'CE_T_12'
  | 'CE_T_3'

export type DccRegistrationCertificateReminderFilterState =
  | 'EXPIRED'
  | 'NORMAL'
  | 'T_30'
  | 'T_8'
  | 'T_2'
  | 'T_1'
  | 'CE_T_18'
  | 'CE_T_12'
  | 'CE_T_3'

export type RegistrationCertificateSortField =
  | 'catalogProductCode' | 'displayNumber'
  | 'firstApprovalDate'
  | 'certificateHolder' | 'registrationLink' | 'tradeName' | 'notifiedBodyCode' | 'regulationCode' | 'listingNumber' | 'customerHeld' | 'customerName' | 'ownProduct' | 'changeDescription' | 'firstObtainedDate' | 'approvalDate' | 'effectiveDate' | 'expiryDate' | 'remark' | 'ceRevision' | 'ceCertificateNo' | 'ceIssueDate' | 'registrantName' | 'modelSpecification' | 'structureComposition' | 'intendedUse' | 'technicalRequirements' | 'residenceAddress' | 'productionAddress' | 'entrustedProduction' | 'selfProduction' | 'entrustedEnterpriseName'
  | 'certificateType' | 'certificateStatus' | 'productNameEn' | 'productCode' | 'kpNumber' | 'submissionType' | 'approvalLetterStatus' | 'factoryRegistrationStatus' | 'listingDate'
  | 'certificateNo'
  | 'ownerCompanyName'
  | 'productName'
  | 'classification'
  | 'projectCode'
  | 'versionNo'
  | 'status'
  | 'hasProjectCode'
  | 'hasRegistrationFile'
  | 'approvalDate'
  | 'effectiveDate'
  | 'expiryDate'
  | 'reminder'
  | 'remark'

export type DccRegistrationCertificateLocalDateValue = string | [number, number, number]

export interface DccRegistrationCertificatePageReqVO extends PageParam {
  directoryId?: number
  directoryAncestors?: number[]
  keyword?: string
  combinedFilters?: Record<string, string[]>
  certificateType?: string
  fieldFilters?: Record<string,string>
  ceCertificateNo?: string
  ceRevision?: string
  ceIssueStart?: string
  ceIssueEnd?: string
  listingStart?: string
  listingEnd?: string
  ownerCompanyId?: number | string
  productMasterId?: number | string
  projectCodeId?: number | string
  status?: DccRegistrationCertificateStatus
  certificateNo?: string
  ownerCompanyName?: string
  productName?: string
  classification?: string
  registrantName?: string
  modelSpecification?: string
  productionAddress?: string
  entrustedEnterpriseName?: string
  projectCode?: string
  missingProjectCode?: boolean
  missingFile?: boolean
  reminderState?: DccRegistrationCertificateReminderFilterState
  firstObtainedStart?: string
  firstObtainedEnd?: string
  approvalStart?: string
  approvalEnd?: string
  effectiveStart?: string
  effectiveEnd?: string
  expiryStart?: string
  expiryEnd?: string
  sortField?: RegistrationCertificateSortField
  sortOrder?: 'asc' | 'desc'
}

export interface DccRegistrationCertificatePageItemVO {
  productCatalogId?: number | string
  catalogProductCode?: string
  entrustedProduction?: boolean
  selfProduction?: boolean
  historicalImport?: boolean
  factsJson?: string
  certificateId: number | string
  rowVersion: number
  versionId: number | string
  snapshotId?: number | string
  ownerCompanyId: number | string
  ownerCompanyName: string
  productMasterId: number | string
  productName: string
  projectCodeId?: number | string
  projectCode?: string
  certificateNo: string
  versionNo: number
  status: DccRegistrationCertificateStatus
  classification: string
  remark?: string
  hasPendingChange: boolean
  hasProjectCode: boolean
  hasRegistrationFile: boolean
  hasPendingRenewal: boolean
  reminderColor: string
  visualState: DccRegistrationCertificateReminderVisualState
  firstObtainedDate?: DccRegistrationCertificateLocalDateValue
  approvalDate?: DccRegistrationCertificateLocalDateValue
  effectiveDate?: DccRegistrationCertificateLocalDateValue
  expiryDate?: DccRegistrationCertificateLocalDateValue
  expired?: boolean
}

export interface DccRegistrationCertificateOldIndexItemVO {
  certificateType: string
  certificateId: number | string
  versionId: number | string
  ownerCompanyId: number | string
  ownerCompanyName: string
  productMasterId: number | string
  productName: string
  projectCodeId?: number | string
  projectCode?: string
  certificateNo: string
  versionNo: number
  classification: string
  expiryDate?: DccRegistrationCertificateLocalDateValue
  status: DccRegistrationCertificateStatus
}

export interface RegistrationCatalogDetail {
  id: number | string
  source: string
  categoryOne: string
  categoryTwo: string
  sequence?: string
  name: string
  productCode?: string
}

export interface DccRegistrationCertificateDetailVO {
  catalogDetailIds?: Array<number | string>
  catalogDetails?: RegistrationCatalogDetail[]
  hasPendingChange?: boolean
  hasPendingRenewal?: boolean
  factsJson?: string
  certificateId: number | string
  rowVersion: number
  versionId: number | string
  snapshotId: number | string
  snapshotRevision: number
  ownerCompanyId: number | string
  ownerCompanyName: string
  productMasterId: number | string
  productName: string
  projectCodeId?: number | string
  projectCode?: string
  certificateNo: string
  versionNo: number
  status: DccRegistrationCertificateStatus
  firstObtainedDate?: DccRegistrationCertificateLocalDateValue
  approvalDate?: DccRegistrationCertificateLocalDateValue
  effectiveDate?: DccRegistrationCertificateLocalDateValue
  expiryDate?: DccRegistrationCertificateLocalDateValue
  classification: string
  remark?: string
  registrantName: string
  modelSpecification: string
  structureComposition: string
  intendedUse: string
  technicalRequirements: string
  residenceAddress: string
  productionAddress: string
  entrustedProduction: boolean
  selfProduction: boolean
  entrustedEnterprisesJson?: string
  registrationFileId?: number | string
  registrationFileName?: string
  uploadOperatorName?: string
  uploadedAt?: string | number
  uploadApproverName?: string
  /** 首次版本正式建档时间，不是 BPM 审批任务结束时间。 */
  uploadApprovedAt?: string | number
  hasRegistrationFile: boolean
  reminderColor: string
  visualState: DccRegistrationCertificateReminderVisualState
}

export interface DccRegistrationCertificateHistoryItemVO {
  eventType: string
  itemType: string
  beforeValueJson?: string
  afterValueJson?: string
  actorId?: number | string
  businessFileId?: number | string
  fileKind?: string
  targetVersionId?: number | string
  versionNo?: number
  approvalDate?: DccRegistrationCertificateLocalDateValue
  effectiveDate?: DccRegistrationCertificateLocalDateValue
  expiryDate?: DccRegistrationCertificateLocalDateValue
  categoryChanged?: boolean
  certificateNo?: string
  classification?: string
  originalFileName?: string
  fileStatus?: string
  occurredAt?: string | number
  eventId?: number | string
  changeId?: number | string
  approvalRequestId?: number | string
  changeStatus?: string
  submittedBy?: number | string
  submittedAt?: string | number
  reviewedBy?: number | string
  reviewedAt?: string | number
  submittedByName?: string
  reviewedByName?: string
  renewalOperatorName?: string
  renewalOperatedAt?: string | number
  renewalApproverName?: string
  /** 延续版本正式建档时间，不是 BPM 审批任务结束时间。 */
  renewalApprovedAt?: string | number
}

export interface DccRegistrationCertificateDraftReqVO {
  ownerCompanyId: number | string
  productMasterId: number | string
  projectCodeId?: number | string
  firstObtainedDate: string
  certificateNo: string
  approvalDate?: string
  effectiveDate: string
  expiryDate: string
  expired?: boolean
  classification: string
  registrantName?: string
  modelSpecification?: string
  structureComposition?: string
  intendedUse?: string
  technicalRequirements?: string
  residenceAddress?: string
  productionAddress?: string
  entrustedProduction?: boolean
  selfProduction?: boolean
  entrustedEnterpriseIds?: Array<number | string>
  remark?: string
}

export interface DccRegistrationCertificateUpdateDraftReqVO
  extends DccRegistrationCertificateDraftReqVO {
  expectedRowVersion: number
  expectedSnapshotRevision: number
}

export interface DccRegistrationCertificateFormalizeReqVO {
  expectedRowVersion: number
  expectedSnapshotRevision: number
  businessFileId?: number | string
}

export interface DccRegistrationCertificateRenewalVoidReqVO {
  expectedRowVersion: number
  voidReason: string
}

export interface DccRegistrationCertificateVoidReqVO {
  signaturePin: string
  expectedRowVersion: number
  approvalDate: string
  voidReason: string
}

export interface DccRegistrationCertificateUploadSubmitReqVO {
  companyId: number | string
  productName: string
  projectCodeId?: number | string
  certificateNo: string
  firstObtainedDate: string
  effectiveDate: string
  expiryDate: string
  classification: string
  entrustedProduction: boolean
  selfProduction: boolean
  entrustedEnterpriseIds: Array<number | string>
  remark?: string
}

export interface DccRegistrationCertificateUploadEntrustedEnterpriseRespVO {
  id: number | string
  enterpriseCode?: string
  name: string
}

export interface DccRegistrationCertificateUploadCompanyRespVO {
  id: number | string
  enterpriseCode?: string
  name: string
}

export interface DccRegistrationCertificateUploadProjectCodeRespVO {
  disabled?: boolean
  bindingMessage?: string
  id: number | string
  projectCode?: string
  projectName?: string
}

export interface DccRegistrationCertificateProjectProduct {
  projectCodeId: number | string
  productCatalogId: number | string
  productCode: string
  productName: string
  bindings: Array<{ source: string; relationId: number | string }>
}

export const getUploadProjectProduct = async (projectCodeId: number | string) => {
  return await request.get<DccRegistrationCertificateProjectProduct>({
    url: '/dcc/registration-certificates/uploads/project-product', params: { projectCodeId }
  })
}

export interface DccRegistrationCertificateAccessRequestSubmitReqVO {
  certificateId: number | string
  requestType: 'VIEW_OLD_CERTIFICATE' | 'DOWNLOAD_FILE'
  purpose: string
  projectCodeId?: number | string
  businessFileIds?: Array<number | string>
  fileRevisions?: Record<string, string>
}

export interface RegistrationDownloadOption {
  businessFileId: number | string
  revision?: string
  status: 'AVAILABLE' | 'PENDING' | 'AUTHORIZED' | 'REJECTED' | 'WITHDRAWN'
  rejectReason?: string
}

export const getRegistrationDownloadOptions = (certificateId: number | string, businessFileIds: Array<number | string>) =>
  request.post<RegistrationDownloadOption[]>({
    url: '/dcc/registration-certificates/access-requests/download-options',
    params: { certificateId }, data: businessFileIds
  })

export const findRegistrationDownloadSubmission = (key: string) =>
  request.get<{ requestId?: number | string; status?: string }>({
    url: '/dcc/registration-certificates/access-requests/download-submission',
    headers: { 'Idempotency-Key': key }
  })

export interface DccRegistrationCertificateAccessReasonReqVO {
  reason: string
}

export interface DccRegistrationCertificateGrantStatusVO {
  grantId: number | string
  requestFileId?: number | string
  businessFileId?: number | string
  grantType: string
  status: string
  grantedAt?: string
  expiresAt?: string | null
  revokedAt?: string
  revokeReason?: string
}

export interface DccRegistrationCertificateFileDownloadGrantStatusVO {
  businessFileId: number | string
  canDownload: boolean
  pendingRequestId?: number | string
}

export interface DccRegistrationCertificateAccessRequestStatusVO {
  requestId: number | string
  certificateId: number | string
  ownerCompanyId: number | string
  requesterUserId: number | string
  requestType: string
  purpose: string
  projectCodeId?: number | string
  requestStatus: string
  bpmProcessInstanceId?: string
  bpmBindingStatus?: string
  requestedAt?: string
  completedAt?: string
  withdrawnAt?: string
  withdrawReason?: string
  rejectReason?: string
  grants: DccRegistrationCertificateGrantStatusVO[]
}

export interface DccRegistrationCertificateApprovalResultVO {
  requestId: number | string
  businessKey: string
  processInstanceId?: string
  status: string
  grantIds: Array<number | string>
}

export interface DccRegistrationCertificatePreviewMetadataVO {
  previewKind?: string
  onlyofficeBaseUrl?: string
  onlyofficeDocumentUrl?: string
  viewerToken?: string
  accessEventCode?: string
  watermarkTraceCode?: string
  viewerTokenId?: string
  viewerTokenNonce?: string
}

export interface DccRegistrationCertificateBusinessTimeSimulationReqVO {
  businessDate: string
}

export interface DccRegistrationCertificateBusinessTimeSimulationRespVO {
  tenantId: number | string
  businessDate: DccRegistrationCertificateLocalDateValue
  simulatedAt: string
  jobResult: string
}

export const getRegistrationCertificatePage = async (
  params: DccRegistrationCertificatePageReqVO
) => {
  return await request.get<PageResult<DccRegistrationCertificatePageItemVO[]>>({
    url: '/dcc/registration-certificates/page',
    params,
    paramsSerializer: (query: DccRegistrationCertificatePageReqVO) => qs.stringify(query, { allowDots: false })
  })
}

export const simulateRegistrationCertificateBusinessTimeDailyRun = async (
  data: DccRegistrationCertificateBusinessTimeSimulationReqVO
) => {
  return await request.post<DccRegistrationCertificateBusinessTimeSimulationRespVO>({
    url: '/dcc/registration-certificates/business-time/simulate-daily-run',
    data
  })
}

export const getRegistrationCertificateOldIndexPage = async (
  params: DccRegistrationCertificatePageReqVO
) => {
  return await request.get<PageResult<DccRegistrationCertificateOldIndexItemVO[]>>({
    url: '/dcc/registration-certificates/old-index/page',
    params,
    paramsSerializer: (query: DccRegistrationCertificatePageReqVO) => qs.stringify(query, { allowDots: false })
  })
}

export const getRegistrationCertificateDetail = async (
  id: number | string,
  versionId?: number | string
) => {
  return await request.get<DccRegistrationCertificateDetailVO>({
    url: `/dcc/registration-certificates/${id}`,
    params: versionId ? { versionId } : undefined
  })
}

export const getRegistrationCertificateHistory = async (id: number | string, versionId?: number | string) => {
  return await request.get<DccRegistrationCertificateHistoryItemVO[]>({
    url: `/dcc/registration-certificates/${id}/history`, params: {versionId}
  })
}

export const createRegistrationCertificateDraft = async (
  data: DccRegistrationCertificateDraftReqVO,
  idempotencyKey: string
) => {
  return await request.post<number | string>({
    url: '/dcc/registration-certificates/drafts',
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const updateRegistrationCertificateDraft = async (
  id: number | string,
  data: DccRegistrationCertificateUpdateDraftReqVO,
  idempotencyKey: string
) => {
  return await request.put<number | string>({
    url: `/dcc/registration-certificates/drafts/${id}`,
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const deleteRegistrationCertificateDraft = async (
  id: number | string,
  expectedRowVersion: number,
  expectedSnapshotRevision: number,
  idempotencyKey: string
) => {
  return await request.delete<number | string>({
    url: `/dcc/registration-certificates/drafts/${id}`,
    params: { expectedRowVersion, expectedSnapshotRevision },
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const deleteRegistrationCertificate = async (
  id: number | string,
  expectedRowVersion: number,
  idempotencyKey: string
) => {
  return await request.delete<number | string>({
    url: `/dcc/registration-certificates/${id}`,
    params: { expectedRowVersion },
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const formalizeRegistrationCertificate = async (
  id: number | string,
  data: DccRegistrationCertificateFormalizeReqVO,
  idempotencyKey: string
) => {
  return await request.post<number | string>({
    url: `/dcc/registration-certificates/${id}/formalize`,
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export interface UploadDraftSummary {
  id: string
  revision: number
  updatedAt: number | string
  certificateType: 'DOMESTIC' | 'CE' | 'FDA'
  classification?: string
  submissionType?: string
  number?: string
  productName?: string
  productNameEn?: string
}
export interface UploadDraftFile {
  id: number | string
  slot: string
  name: string
  type: string
  size: number
}
export interface UploadDraft<Facts> {
  id: string
  revision: number
  form: {
    companyId?: number | string
    productName?: string
    entrustedProduction?: boolean
    selfProduction?: boolean
    entrustedEnterpriseNames?: string[]
    handlingTaskId?: number | string
    facts: Facts
  }
  files: UploadDraftFile[]
}
const uploadDraftBase = '/dcc/registration-certificates/uploads/drafts'
export const getMyUploadDrafts = () => request.get<UploadDraftSummary[]>({ url: uploadDraftBase })
export const getUploadDraft = <Facts>(id: string) =>
  request.get<UploadDraft<Facts>>({ url: `${uploadDraftBase}/${id}` })
export const saveUploadDraft = async <Facts>(data: FormData) => {
  const response = await request.upload<{ data: UploadDraft<Facts> }>({
    url: uploadDraftBase, data, timeout: REGISTRATION_MATERIAL_SUBMIT_TIMEOUT_MS, ignoreErrorMessage: true
  })
  return response.data
}
export const downloadUploadDraftFile = async (id: string, fileId: string | number) =>
  registrationCertificateDownloadResult(await request.downloadOriginal({
    url: `${uploadDraftBase}/${id}/files/${fileId}`
  }))

export const submitRegistrationCertificateUpload = async (
  data: FormData,
  idempotencyKey: string,
  attempt: string
) => {
  return await request.upload({
    url: '/dcc/registration-certificates/uploads',
    data,
    timeout: REGISTRATION_MATERIAL_SUBMIT_TIMEOUT_MS,
    headers: {
      'Idempotency-Key': idempotencyKey, 'X-DCC-Upload-Attempt': attempt,
      [REGISTRATION_CERTIFICATE_UPLOAD_REQUEST_ID_HEADER]: idempotencyKey
    }
  })
}

export const getUploadEntrustedEnterprises = async (params?: {
  certificateType?: 'DOMESTIC' | 'CE' | 'FDA'
  keyword?: string
}) => {
  return await request.get<DccRegistrationCertificateUploadEntrustedEnterpriseRespVO[]>({
    url: '/dcc/registration-certificates/uploads/entrusted-enterprises',
    params
  })
}

export const getCertificateHolders = (certificateType: 'DOMESTIC' | 'CE' | 'FDA', keyword: string) =>
  request.get<Array<{ id: number | string; name: string }>>({
    url: '/dcc/registration-certificates/uploads/certificate-holders',
    params: { certificateType, keyword }
  })

export const getUploadOwnerCompanies = async (params?: { keyword?: string }) => {
  return await request.get<DccRegistrationCertificateUploadCompanyRespVO[]>({
    url: '/dcc/registration-certificates/uploads/owner-companies',
    params
  })
}

export const getUploadProjectCodes = async (params?: { keyword?: string; sourceRequestId?:number|string; ids?: (number|string)[] }) => {
  return await request.get<DccRegistrationCertificateUploadProjectCodeRespVO[]>({
    url: '/dcc/registration-certificates/uploads/project-codes',
    params: params ? { ...params, ids: params.ids?.map(String).join(',') } : undefined
  })
}

export const voidRegistrationCertificateRenewalCandidate = async (
  certificateId: number | string,
  pendingVersionId: number | string,
  data: DccRegistrationCertificateRenewalVoidReqVO,
  idempotencyKey: string
) => {
  return await request.post({
    url: `/dcc/registration-certificates/${certificateId}/renewals/${pendingVersionId}/void`,
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const submitRegistrationCertificateChange = async (
  certificateId: number | string,
  data: FormData,
  idempotencyKey: string,
  attempt: string
) => {
  return await request.upload({
    url: `/dcc/registration-certificates/${certificateId}/changes`,
    data,
    timeout: REGISTRATION_MATERIAL_SUBMIT_TIMEOUT_MS,
    headers: { 'Idempotency-Key': idempotencyKey, 'X-DCC-Upload-Attempt': attempt }
  })
}

export const voidRegistrationCertificate = async (
  certificateId: number | string,
  data: DccRegistrationCertificateVoidReqVO,
  idempotencyKey: string
) => {
  return await request.post({
    url: `/dcc/registration-certificates/${certificateId}/changes/void`,
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const submitRegistrationCertificateAccessRequest = async (
  data: DccRegistrationCertificateAccessRequestSubmitReqVO,
  idempotencyKey: string
) => {
  return await request.post<number | string>({
    url: '/dcc/registration-certificates/access-requests',
    data,
    headers: { 'Idempotency-Key': idempotencyKey }
  })
}

export const getRegistrationCertificateAccessRequestStatus = async (
  requestId: number | string
) => {
  return await request.get<DccRegistrationCertificateAccessRequestStatusVO>({
    url: `/dcc/registration-certificates/access-requests/${requestId}`
  })
}

export const withdrawRegistrationCertificateAccessRequest = async (
  requestId: number | string,
  data: DccRegistrationCertificateAccessReasonReqVO
) => {
  return await request.post<DccRegistrationCertificateApprovalResultVO>({
    url: `/dcc/registration-certificates/access-requests/${requestId}/withdraw`,
    data
  })
}

export const revokeRegistrationCertificateGrant = async (
  grantId: number | string,
  data: DccRegistrationCertificateAccessReasonReqVO
) => {
  return await request.post<boolean>({
    url: `/dcc/registration-certificates/grants/${grantId}/revoke`,
    data
  })
}

export const downloadRegistrationCertificateFile = async (
  businessFileId: number | string,
  attemptKey?: string
): Promise<{ blob: Blob; fileName: string }> => {
  const resolvedAttemptKey = attemptKey?.trim() || `DCC-REG-CERT-DOWNLOAD-${generateUUID()}`
  const response = await request.downloadOriginal<any>({
    url: `/dcc/registration-certificates/files/${businessFileId}/download`,
    headers: { 'X-DCC-Download-Attempt-Key': resolvedAttemptKey }
  })
  return registrationCertificateDownloadResult(response)
}

export const registrationCertificateDownloadResult = (response: { headers: Record<string, string>; data: Blob }) => {
  const disposition = response.headers?.['content-disposition'] || response.headers?.['Content-Disposition']
  if (!disposition) {
    throw new Error('下载响应缺少服务端文件名，已拒绝保存文件。')
  }
  const encodedName = /filename\*=UTF-8''([^;]+)/i.exec(disposition)?.[1]
  const plainName = /filename="([^"]+)"/i.exec(disposition)?.[1] ?? /filename=([^;]+)/i.exec(disposition)?.[1]
  const fileName = encodedName ? decodeURIComponent(encodedName) : plainName
  if (!fileName || !fileName.trim()) {
    throw new Error('下载响应文件名无效，已拒绝保存文件。')
  }
  return { blob: response.data, fileName }
}

export const getRegistrationCertificateFileDownloadGrantStatuses = async (
  businessFileIds: Array<number | string>
) => {
  return await request.get<DccRegistrationCertificateFileDownloadGrantStatusVO[]>({
    url: '/dcc/registration-certificates/files/download-grants',
    params: { businessFileIds: businessFileIds.map((id) => String(id)).join(',') }
  })
}

export const getRegistrationCertificateFilePreviewMetadata = async (
  businessFileId: number | string
) => {
  return await request.get<DccRegistrationCertificatePreviewMetadataVO>({
    url: `/dcc/registration-certificates/files/${businessFileId}/preview-metadata`
  })
}

export interface DccRegistrationCertificateRenewalUploadReqVO {
  expectedRowVersion: number
  currentVersionId: number | string
  categoryChanged: boolean
  certificateNo?: string
  classification?: string
  approvalDate: string
  effectiveDate: string
  expiryDate: string
}

export const submitRegistrationCertificateRenewal = async (
  certificateId: number | string,
  data: FormData,
  idempotencyKey: string,
  attempt: string
) => {
  return await request.upload<number | string>({
    url: `/dcc/registration-certificates/${certificateId}/renewals`,
    data,
    timeout: REGISTRATION_MATERIAL_SUBMIT_TIMEOUT_MS,
    ignoreErrorMessage: true,
    headers: { 'Idempotency-Key': idempotencyKey, 'X-DCC-Upload-Attempt': attempt }
  })
}

export const withdrawRegistrationCertificateApplication = (id: number | string, reason: string) =>
  request.post<DccRegistrationCertificateApprovalResultVO>({
    url: `/dcc/registration-certificates/uploads/my-requests/${id}/withdraw`,
    data: { reason }
  })

export const getMyRegistrationCertificateUploads = () => request.get<any[]>({url:'/dcc/registration-certificates/uploads/my-requests'})
export const getMyRegistrationCertificateUpload = (id:number|string) => request.get<any>({url:'/dcc/registration-certificates/uploads/my-request',params:{id}})
export const getPendingRegistrationCertificateApprovals = () => request.get<any[]>({url:'/dcc/registration-certificates/approval-detail/pending'})
export const decideRegistrationCertificateApproval = (id:number|string, approved:boolean, reason?:string) =>
  request.post<boolean>({url:`/dcc/registration-certificates/approval-detail/${id}/decision`,data:{approved,reason}})
export const getRegistrationCertificateEvidence = (id:number|string,versionId?:number|string) => request.get<any>({url:`/dcc/registration-certificates/${id}/evidence`,params:{versionId}})


export interface RegistrationCertificateAttributeInput {
  expectedRowVersion: number
  ownerCompanyId: number | string
  ownProduct: boolean
  projectCodeIds: Array<number | string>
  projectCode?: string
  reason: string
  sourceRequestId?: number | string
  factsChanges?: Record<string, unknown>
  snapshotChanges?: Record<string, unknown>
}
const attributeBase = '/dcc/registration-certificates/attribute-modifications'
export const submitCertificateAttributes = (id: number | string, data: RegistrationCertificateAttributeInput, key: string) =>
  request.post({ url: `${attributeBase}/${id}`, data, headers: { 'Idempotency-Key': key } })
export const getAttributeCompanies = (keyword = '') => request.get({ url: `${attributeBase}/companies`, params: { keyword } })
export const getAttributeProjects = (params: { keyword?: string; ids?: string }) => request.get<DccRegistrationCertificateUploadProjectCodeRespVO[]>({ url: `${attributeBase}/projects`, params })
export const getAttributeProjectProduct = (projectCodeId: number | string): Promise<DccRegistrationCertificateProjectProduct | null> =>
  request.get({ url: `${attributeBase}/project-product`, params: { projectCodeId } })

export const withdrawCertificateAttributes = (id: number | string, reason: string) =>
  request.post({url: `${attributeBase}/requests/${id}/withdraw`, data: {reason}})

export const getRegistrationCertificateFilterCompanies = (keyword = ''): Promise<Array<{ id: number | string; name: string }>> =>
  request.get({ url: '/dcc/registration-certificates/filter-companies', params: { keyword } })

export const getRegistrationCertificateFilterClassifications = (): Promise<Array<{ certificateType: string; classification: string }>> =>
  request.get({ url: '/dcc/registration-certificates/filter-classifications' })
