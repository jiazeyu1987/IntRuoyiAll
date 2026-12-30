import request from '@/config/axios'
import type { SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import type { ErpProductionMaterialListVO } from '@/api/erp/production/material-list'
import { downloadByData } from '@/utils/filt'
import type { TableQuickFilterValue } from '@/hooks/web/useTableQuickFilter'
import type { FormRecognizedFieldVO } from '@/api/form-center/template'
import type {
  ActiveOrderDossierFilesRespVO,
  TeamLeaderActiveOrderDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

export const EDHR_BATCH_ARCHIVE_ARTIFACT_FINAL_PDF = 'BATCH_FINAL_PDF'
export const EDHR_BATCH_STATUS_CREATED = 0
export const EDHR_BATCH_STATUS_IN_PROGRESS = 10
export const EDHR_BATCH_STATUS_FROZEN = 15
export const EDHR_BATCH_STATUS_READY_TO_CLOSE = 20
export const EDHR_BATCH_STATUS_REWORK_REQUIRED = 25
export const EDHR_BATCH_STATUS_CLOSED = 30
export const EDHR_BATCH_STATUS_ARCHIVED = 40
export const EDHR_BATCH_STATUS_REJECTED = 50
export const EDHR_BATCH_STATUS_VOIDED = 60
export const EDHR_BATCH_TASK_STATUS_WAITING = 0
export const EDHR_BATCH_TASK_STATUS_DRAFT = 10
export const EDHR_BATCH_TASK_STATUS_SUBMITTED = 20
export const EDHR_BATCH_TASK_STATUS_REJECTED = 30
export const EDHR_BATCH_TASK_STATUS_REWORK_REQUIRED = 35
export const EDHR_BATCH_TASK_STATUS_APPROVED = 40
export const EDHR_BATCH_TASK_STATUS_SKIPPED = 45
export const EDHR_BATCH_TASK_STATUS_BLOCKED = 50

export const EDHR_BATCH_NODE_ROUTE_FORM = 'ROUTE_FORM'
export const EDHR_BATCH_NODE_INCOMING_INSPECTION_REPORT = 'INCOMING_INSPECTION_REPORT'
export const EDHR_BATCH_NODE_STERILIZATION_REPORT = 'STERILIZATION_REPORT'
export const EDHR_BATCH_NODE_FINISHED_PRODUCT_INSPECTION_REPORT =
  'FINISHED_PRODUCT_INSPECTION_REPORT'
export const EDHR_BATCH_NODE_FINISHED_PRODUCT_INSPECTION_RECORD =
  'FINISHED_PRODUCT_INSPECTION_RECORD'

export type EdhrRouteId = string | number
export type EdhrRecordCategory = 'BATCH_RECORD' | 'INTERNAL_RECORD'
export type EdhrValidationProfile = 'CONTROLLED_BATCH' | 'INTERNAL_TRACE'
export type EdhrBatchFormSlotType =
  | 'MAIN'
  | 'PROCESS_INSPECTION'
  | 'LOSS_REPORT'
  | 'PARAMETER_RECORD'
  | 'OTHER_INTERNAL'
export type EdhrBatchRequiredPolicy =
  | 'REQUIRED'
  | 'CONDITIONAL_REQUIRED'
  | 'OPTIONAL'
  | 'SKIPPABLE_CONTROLLED'
export type EdhrBatchOwnerRoleKey = 'PRODUCTION' | 'QUALITY' | 'EQUIPMENT' | 'QA' | 'ARCHIVE'
export type EdhrBatchArchiveVisibility =
  | 'FINAL_DHR'
  | 'INTERNAL_REVIEW'
  | 'AUDIT_ONLY'
  | 'ATTACHMENT_REFERENCE'

export interface EdhrBatchExecutionPageReqVO extends PageParam {
  listFilters?: string
  /** Omit task details, current fillers and close/archive capabilities from list rows. */
  summaryOnly?: boolean
  includeReleaseRehearsals?: boolean
  batchExecutionIds?: number[]
  batchExecutionCode?: string
  workOrderCode?: string
  batchCode?: string
  productCode?: string
  productName?: string
  routeCode?: string
  status?: number
  excludeStatuses?: number[]
  excludeReleased?: boolean
  releasedOnly?: boolean
  completedTraceOnly?: boolean
  tracePerson?: string
  traceEquipment?: string
  traceMaterial?: string
  materialSpecification?: string
  orderQuantity?: string | number
  exactBatchCode?: string
  exactMaterialLot?: string
  traceMaterialLot?: string
  traceBusinessTime?: string[]
  createTime?: string[]
  releaseApprovedTime?: string[]
  joinedDateRange?: string[]
  quickFilter?: TableQuickFilterValue
}

export interface EdhrBatchExecutionOpenOrCreateReqVO {
  workOrderId: number
  batchCode: string
  routeId?: number
  remark?: string
}

export interface EdhrBatchExecutionRouteOptionRespVO {
  routeId: number
  routeCode?: string
  routeName?: string
  batchRouteEnabled?: boolean
}

export type EdhrLocalStateSampleState =
  | 'CLOSE'
  | 'PRECHECK'
  | 'RELEASE_APPROVAL'
  | 'ARCHIVE'
  | 'ARCHIVED'
  | 'QUALITY_TERMINAL'

export interface EdhrLocalStateSampleReqVO {
  state: EdhrLocalStateSampleState
}

export interface EdhrLocalStateSampleRespVO {
  batchExecutionId: number
  batchExecutionCode?: string
  sampleState: EdhrLocalStateSampleState
  detailPath?: string
  routeQuery?: Record<string, string>
}

export interface EdhrStage4DossierUploadSimulationRespVO {
  simulationRunId: string
  inputMode: string
  cleanedSimulationRunId?: string
  batchExecutionId: string
  batchExecutionCode?: string
  detailPath?: string
  completeBatchExecutionSnapshot: Record<string, unknown>
  batchExecutionSnapshot: Record<string, unknown>
  batchExecutionDossierSnapshot: Record<string, unknown>
  dossierReadyForRelease: boolean
  blockers?: string[]
}

export interface EdhrStage5FinalReleaseSimulationRespVO {
  simulationRunId: string
  cleanedSimulationRunId?: string
  batchExecutionId: string
  batchExecutionCode?: string
  releaseApplicationId: string
  releaseTransactionId: string
  managerReleaseWorkTaskId: string
  managerSignoffEvidenceHash: string
  managerCandidateSnapshotHash: string
  reportSnapshotHash: string
  sourceDossierHash: string
  releaseStatus: string
  applicationStatus: string
  managerWorkTaskPath: string
  finalReleaseReady: boolean
  batchExecutionDossierSnapshot: Record<string, unknown>
  managerReleaseContext: Record<string, unknown>
 precheckResult: Record<string, unknown>
  runManifest?: Record<string, unknown>
  releaseSnapshot?: Record<string, unknown> | null
 blockers?: string[]
}

export interface EdhrRehearsalReadinessReqVO {
  routeId: number
  executorUserId: number
  approverUserId: number
  archiverUserId: number
}

export interface EdhrRehearsalReadinessItem {
  code?: string
  status?: 'PASS' | 'BLOCKER' | string
  severity?: 'INFO' | 'BLOCKER' | string
  roleKey?: string
  subjectId?: number
  message?: string
  suggestion?: string
}

export interface EdhrRehearsalReadinessResult {
  overallStatus?: 'PASS' | 'BLOCKED' | string
  items?: EdhrRehearsalReadinessItem[]
}

export interface EdhrBatchExecutionTaskOpenReqVO {
  batchExecutionId: EdhrRouteId
  taskId: EdhrRouteId
  workTaskId?: EdhrRouteId
  assistUserId?: EdhrRouteId
}

export interface EdhrBatchExecutionSpecialNodeSkipReqVO {
  taskId: number
  reason: string
  password: string
  attachments?: EdhrBatchSpecialNodeAttachment[]
}

export interface EdhrBatchExecutionSpecialNodeCompleteReqVO {
  taskId: number
  expectedVersion?: number
  idempotencyKey?: string
  sterilizationBatchNo?: string
  attachments?: EdhrBatchSpecialNodeAttachment[]
}

export interface EdhrBatchExecutionSpecialNodeAttachmentDeletePendingReqVO {
  taskId: number
  attachment: EdhrBatchSpecialNodeAttachment
  reason: string
}

export interface EdhrBatchExecutionSpecialNodeAttachmentSavePendingReqVO {
  batchExecutionId: EdhrRouteId
  reason: string
}

export interface EdhrBatchSpecialNodeAttachment {
  uploadToken: string
  fileId: EdhrRouteId
  fileUrl: string
  storageConfigId: EdhrRouteId
  storagePath: string
  fileName: string
  contentType: string
  fileSize: number
  sha256: string
  storageRetentionJson: string
  storageRetentionHash: string
}

export interface EdhrBatchSpecialNodeAttachmentPrepareUploadReqVO {
  taskId: number
  file: File | Blob
}

export interface EdhrProductionReleaseReportAttachmentPrepareUploadReqVO {
  taskId: string
  expectedVersion: number
  idempotencyKey: string
  file: File | Blob
}

export interface EdhrProductionReleaseReportAttachmentPrepareRespVO
  extends EdhrBatchSpecialNodeAttachment {
  version: number
}

export interface MesProductionReleaseReportNodeCompleteRespVO {
  batchExecutionId: string
  batchTaskId: string
  workTaskId: string
  nodeType: string
  nodeStatus: string
  activeAttachmentVersion: number
  attachmentIds: string[]
  attachmentHashes: string[]
  reportUploadStatus: string
  reportSnapshotHash?: string
  releaseTransactionId?: string
  managerReleaseWorkTaskId?: string
  version: number
}

export interface EdhrProductionReleaseReportNodeCompleteReqVO {
  taskId: string
  expectedVersion: number
  idempotencyKey: string
  sterilizationBatchNo?: string
  attachments: EdhrBatchSpecialNodeAttachment[]
}

export interface EdhrBatchExecutionTaskOpenRespVO {
  taskId: EdhrRouteId
  executionId?: EdhrRouteId
  workTaskId?: EdhrRouteId
  assistUserId?: number
  routeProcessId?: number
  batchRecordReportId?: string
  formBindingKey?: string
  formTemplateId?: number
  formTemplateName?: string
  formTemplateVersionId?: number
  formTemplateVersionNo?: string
  formTemplateJimuSchemaJson?: string
  formTemplateRecognizedFields?: FormRecognizedFieldVO[]
  formCenterInstanceId?: number
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  permissionScopeId?: number | null
  routeBindingId?: number
  routeBindingSnapshotHash?: string
  recordbookEnabled?: boolean | null
  batchRecordSort?: number
  instanceScope?: 'PROCESS' | 'BATCH_SHARED' | string
  sharedFormKey?: string
  fillableScopeJson?: string
  executionMode?: 'SEQUENTIAL' | 'PARALLEL'
  status?: number
  executionPageQuery?: Record<string, unknown>
}

export interface EdhrBatchExecutionTaskFillableUserRespVO {
  userId: number
  displayName?: string
}

export interface EdhrBatchExecutionCurrentProcessFillerRespVO {
  userId: number
  displayName?: string
}

export interface EdhrBatchExecutionQualityRejectReqVO extends SignatureFields {
  id: EdhrRouteId
  reason: string
  password: string
}

export interface EdhrBatchExecutionReexecuteReqVO {
  sourceRejectedBatchExecutionId: EdhrRouteId
  reason: string
  remark?: string
}

export interface EdhrBatchExecutionArchiveGenerateReqVO extends SignatureFields {
  batchExecutionId: EdhrRouteId
  artifactType: string
  workTaskId: number
}

export interface EdhrBatchExecutionArchiveRespVO {
  id: number
  batchExecutionId: number
  artifactType?: string
  archiveVersion?: number
  archiveStatus?: string
  fileName?: string
  fileSize?: number
  contentHash?: string
  pdfaProfile?: string
  pdfaValidationStatus?: string
  pdfaValidatedAt?: string
  sourceManifestJson?: string
  generatedAt?: string
  canDownloadArchive?: boolean
  failureReason?: string
}

export interface EdhrBatchExecutionTaskRespVO {
  id: number
  batchExecutionId?: number
  nodeType?: string
  routeProcessId?: number
  routeProcessSort?: number
  processCode?: string
  processName?: string
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  batchRecordVersionNo?: string
  formSlotType?: EdhrBatchFormSlotType
  formBindingKey?: string
  formTemplateId?: number
  formTemplateName?: string
  formTemplateVersionId?: number
  formTemplateVersionNo?: string
  formCenterInstanceId?: number
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrBatchRequiredPolicy
  ownerRoleKey?: EdhrBatchOwnerRoleKey
  archiveVisibility?: EdhrBatchArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  slotBlockerMessage?: string | null
  routeBindingId?: number
  routeBindingSnapshotHash?: string
  recordbookEnabled?: boolean | null
  batchRecordSort?: number
  instanceScope?: 'PROCESS' | 'BATCH_SHARED' | string
  sharedFormKey?: string
  fillableScopeJson?: string
  executionMode?: 'SEQUENTIAL' | 'PARALLEL'
  available?: boolean
  gateMessage?: string
  currentUserRole?: string
  allowedActions?: string[]
  disabledReason?: string
  activeWorkTaskId?: number
  activeWorkTaskType?: string
  activeWorkTaskActionUrl?: string
  executionId?: number
  executionCode?: string
  status?: number
  requiredFlag?: boolean
  signatureStatus?: string
  approvalStatus?: string
  auditChainStatus?: string
  blockerCode?: string
  blockerMessage?: string
  canOpen?: boolean
  canViewSignature?: boolean
  canViewAudit?: boolean
  canViewApproval?: boolean
  canViewArchive?: boolean
  skippedBy?: number
  skippedAt?: string
  specialPayloadJson?: string
  pendingSpecialNodeAttachments?: EdhrBatchSpecialNodeAttachment[]
  fillableUsers?: EdhrBatchExecutionTaskFillableUserRespVO[]
}

export interface EdhrBatchExecutionRespVO {
  releaseRehearsal?: import('../productionRelease/rehearsal').RehearsalItem
  marketReleaseAccess?: import('./marketReleaseHandover').MarketReleaseAccess
  id: number
  batchExecutionCode?: string
  workOrderId?: number
  workOrderCode?: string
  activeOrderId?: number
  batchCode?: string
  attemptNo?: number
  sourceRejectedBatchExecutionId?: number
  supersededByBatchExecutionId?: number
  reexecutedByChangeEventId?: number
  productId?: number
  productCode?: string
  productName?: string
  routeId?: number
  routeVersionId?: number
  routeVersionNo?: string
  routeCode?: string
  routeName?: string
  currentProcessRouteProcessId?: number
  currentProcessCode?: string
  currentProcessName?: string
  currentProcessProductionFillers?: EdhrBatchExecutionCurrentProcessFillerRespVO[]
  currentProcessEquipmentFillers?: EdhrBatchExecutionCurrentProcessFillerRespVO[]
  currentProcessQualityFillers?: EdhrBatchExecutionCurrentProcessFillerRespVO[]
  status?: number
  taskTotal?: number
  taskApprovedCount?: number
  blockedCount?: number
  mainStage?: string
  mainStageLabel?: string
  stageOwnerRole?: string
  stageBlockers?: string[]
  canClose?: boolean
  canArchive?: boolean
  closeBlockers?: string[]
  releaseActionLocked?: boolean
  releaseActionLockReason?: string
  productionActionLocked?: boolean
  productionActionLockReason?: string
  pendingVoidChangeEventId?: number
  pendingVoidChangeCode?: string
  pendingVoidChangeStatus?: string
  pendingVoidProcessInstanceId?: string
  pendingVoidRequestedBy?: number
  pendingVoidRequestedAt?: string
  canWithdrawVoidRequest?: boolean
  closedBy?: number
  closedAt?: string
  closeSignatureId?: number
  rejectSignatureId?: number
  rejectedBy?: number
  rejectedAt?: string
  rejectReason?: string
  aggregateHash?: string
  releaseTransactionId?: number
  releaseStatus?: string
  releaseApprovedBy?: number
  releaseApprovedAt?: string
  createTime?: string
  updateTime?: string
  tasks?: EdhrBatchExecutionTaskRespVO[]
}

export interface EdhrBatchWorkbenchRespVO {
  batchExecutionId: number
  batchExecutionCode?: string
  workOrderCode?: string
  batchCode?: string
  productName?: string
  productCode?: string
  routeName?: string
  routeCode?: string
  batchStatus?: number
  mainStage?: string
  mainStageLabel?: string
  stageOwnerRole?: string
  requiredProgress?: number
  blockedCount?: number
  stageBlockers?: string[]
  taskSummary?: {
    totalCount?: number
    approvedCount?: number
    submittedCount?: number
    reworkCount?: number
    blockedCount?: number
  }
  releaseSummary?: {
    releaseTransactionId?: string
    releaseStatus?: string
    releaseStatusLabel?: string
    blockingCheckCount?: number
    failedCheckCount?: number
    precheckSummary?: string
    lastPrecheckAt?: string
    releaseOwnerConfigured?: boolean
    releaseOwnerSourceType?: string
    releaseOwnerLabel?: string
  }
  auditSummary?: {
    latestOperationAuditId?: number
    latestOperationAt?: string
    fieldAuditBatchCount?: number
    latestFieldAuditAt?: string
    latestDomainTraceAt?: string | null
  }
}

export interface EdhrBatchReviewTimelineRespVO {
  batchExecutionId: number
  batchEvents?: EdhrBatchExecutionReviewBatchEvent[]
  taskEvents?: EdhrBatchExecutionReviewTaskEvent[]
  signatureRecords?: EdhrBatchExecutionReviewSignatureRecord[]
  approvalRecords?: EdhrBatchExecutionReviewApprovalRecord[]
  flowEvents?: EdhrBatchExecutionReviewFlowEvent[]
  releaseEvents?: EdhrBatchExecutionReviewReleaseEvent[]
  archiveVersions?: EdhrBatchExecutionArchiveRespVO[]
  dossierItems?: EdhrBatchExecutionDossierItemRespVO[]
  executionReviews?: EdhrBatchExecutionReviewExecutionRespVO[]
  [key: string]: unknown
}

export interface EdhrBatchExecutionReviewBatchEvent {
  batchExecutionId?: number
  batchExecutionCode?: string
  status?: number
  aggregateHash?: string
  closedBy?: number
  closedAt?: string | number
  closeSignatureId?: number
  rejectSignatureId?: number
  rejectedBy?: number
  rejectedAt?: string | number
  rejectReason?: string
  createTime?: string | number
}

export interface EdhrBatchExecutionReviewTaskEvent {
  taskId?: number
  routeProcessSort?: number
  processCode?: string
  processName?: string
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrBatchFormSlotType
  formBindingKey?: string
  formTemplateId?: number
  formTemplateName?: string
  formTemplateVersionId?: number
  formTemplateVersionNo?: string
  formCenterInstanceId?: number
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrBatchRequiredPolicy
  ownerRoleKey?: EdhrBatchOwnerRoleKey
  archiveVisibility?: EdhrBatchArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  slotBlockerMessage?: string | null
  executionId?: number
  status?: number
  closedAt?: string | number
  blockerCode?: string
  blockerMessage?: string
  skippedBy?: number
  skippedAt?: string
  specialPayloadJson?: string
  openedAt?: string
  submittedAt?: string
  approvedAt?: string
}

export interface EdhrBatchExecutionReviewFlowEvent {
  id?: number
  interventionId?: number
  taskId?: string
  nodeKey?: string
  eventType?: string
  action?: string
  fromStatus?: string
  toStatus?: string
  actorUserId?: number
  targetUserId?: number
  permissionCode?: string
  permissionDecision?: string
  reason?: string
  signoffEvidenceHash?: string
  integrityCheckResult?: string
  eventSnapshotJson?: string
  evidenceHash?: string
  occurredAt?: string
}

export interface EdhrBatchExecutionReviewReleaseEvent {
  id?: number
  eventType?: string
  fromStatus?: string
  toStatus?: string
  actorUserId?: number
  actorName?: string
  reason?: string
  opinion?: string
  signoffEvidenceHash?: string
  evidenceHash?: string
  occurredAt?: string | number
}

export interface EdhrBatchExecutionDossierItemRespVO {
  id?: number
  itemType?: string
  itemKey?: string
  itemName?: string
  requiredFlag?: boolean
  itemStatus?: string
  sourceDocType?: string
  sourceDocId?: number
  sourceDocCode?: string
  sourceDocStatus?: string
  sourceDocResult?: string
  sourceDocHash?: string
  completedAt?: string
  verifiedAt?: string
}

export interface EdhrBatchExecutionReviewSignatureRecord {
  signatureCellKey?: string
  signatureRowIndex?: number
  signatureColumnIndex?: number
  fieldAuditRevision?: number
  fieldAuditHeadHash?: string
  id?: number
  executionId?: number
  executionCode?: string
  actorId?: number
  actorName?: string
  actionType?: string
  signatureMode?: string
  passwordVerified?: boolean
  comment?: string
  aggregateHash?: string
  signedAt?: string
  businessOccurredAt?: string | number
  selectedSignedAt?: string
  signatureDisplayAt?: string
  signatureTimeMode?: string
  selectedTimeZone?: string
  selectedTimeReason?: string
  selectedTimePolicyVersion?: string
  selectedTimeAuditHash?: string
}

export interface EdhrSignatureCellMarker {
  signatureCellKey?: string
  rowIndex: number
  columnIndex: number
  enabled?: boolean
  actionType?: string
  label?: string
  displayFormat?: string
  reviewSourceType?: 'POST' | 'ROLE' | 'USER' | 'DEPT' | 'ROLES' | 'USERS' | 'DEPTS'
  reviewSourceId?: number
  reviewSourceIds?: number[]
  reviewSourceName?: string
}

export interface EdhrBatchExecutionReviewFormViewModel {
  fieldAuditRevision?: number
  fieldAuditHeadHash?: string
  sheetLayoutJson?: string
  metaJson?: string
  executionSnapshotJson?: string
  cellValuesJson?: string
  remark?: string
  signatureCellMarkers?: EdhrSignatureCellMarker[]
}

export interface EdhrBatchExecutionTaskPreviewRespVO {
  batchExecutionId?: number
  taskId?: number
  executionId?: number
  taskStatus?: number
  executionCreated?: boolean
  formViewModel?: EdhrBatchExecutionReviewFormViewModel
  completionSourceMaterialization?: EdhrCompletionSourceMaterialization
}

export interface EdhrCompletionSourceMaterialization {
  status: 'APPLIED' | 'PENDING' | 'CONFIGURATION_MISSING'
  message?: string
  receiptId?: string
  executionId?: string
  auditBatchId?: string
  executionStatus?: number
  sourceSnapshotHash?: string
  mappingHash?: string
  fieldAuditHeadHash?: string
  appliedFieldCount?: number
}

export interface EdhrBatchExecutionReviewFieldAuditSummary {
  batchCount?: number
  revision?: number
  lastBatchId?: number
  headHash?: string
}

export interface EdhrBatchExecutionReviewSignatureSummary {
  totalCount?: number
  fieldChangeCount?: number
  formReviewCount?: number
  submitCount?: number
  approveCount?: number
  lastSignedAt?: string
}

export interface EdhrBatchExecutionReviewApprovalRecord {
  signatureId?: number
  businessOccurredAt?: string | number
  executionId?: number
  executionCode?: string
  processCode?: string
  processName?: string
  actorName?: string
  comment?: string
  bpmTaskId?: string
  bpmTaskName?: string
  approvalResult?: string
  signedAt?: string
}

export interface EdhrBatchExecutionReviewApprovalSummary {
  processInstanceId?: string
  approvalSnapshotStatus?: string
  currentBpmTaskId?: string
  approvedRecord?: EdhrBatchExecutionReviewApprovalRecord
}

export interface EdhrBatchExecutionReviewDomainTraceSummary {
  snapshotId?: number
  status?: string
  snapshotHash?: string
  verifiedAt?: string
}

export interface EdhrBatchExecutionReviewAttachmentSummary {
  id?: number
  executionId?: number
  batchTaskId?: number
  workTaskId?: number
  rowIndex?: number
  columnIndex?: number
  fieldKey?: string
  fieldPath?: string
  fieldLabel?: string
  attachmentType?: string
  attachmentGroupKey?: string
  attachmentAction?: string
  versionNo?: number
  fileId?: number
  fileUrl?: string
  storageConfigId?: number
  storagePath?: string
  fileName?: string
  contentType?: string
  fileSize?: number
  sha256?: string
  storageRetentionHash?: string
  auditBatchId?: number
  signatureId?: number
  attachmentHash?: string
  operatorId?: number
  operatorName?: string
  operatedAt?: string
}

export interface EdhrBatchExecutionReviewExecutionRespVO {
  taskId: number
  routeProcessId?: number
  routeProcessSort?: number
  processCode?: string
  processName?: string
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrBatchFormSlotType
  formBindingKey?: string
  formTemplateId?: number
  formTemplateName?: string
  formTemplateVersionId?: number
  formTemplateVersionNo?: string
  formCenterInstanceId?: number
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrBatchRequiredPolicy
  ownerRoleKey?: EdhrBatchOwnerRoleKey
  archiveVisibility?: EdhrBatchArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  slotBlockerMessage?: string | null
  executionId?: number
  executionCode?: string
  status?: number
  submittedAt?: string
  approvedAt?: string
  closedAt?: string
  formViewModel?: EdhrBatchExecutionReviewFormViewModel
  fieldAuditSummary?: EdhrBatchExecutionReviewFieldAuditSummary
  signatureSummary?: EdhrBatchExecutionReviewSignatureSummary
  signatureRecords?: EdhrBatchExecutionReviewSignatureRecord[]
  approvalSummary?: EdhrBatchExecutionReviewApprovalSummary
  domainTraceSummary?: EdhrBatchExecutionReviewDomainTraceSummary
  attachmentCount?: number
  attachmentSummaries?: EdhrBatchExecutionReviewAttachmentSummary[]
}

const BATCH_EXECUTION_BASE_URL = '/mes/pro/edhr-batch-execution'
const BATCH_ARCHIVE_BASE_URL = '/mes/pro/edhr-batch-execution-archive'

const resolveBatchArchiveDownloadName = (
  batchExecutionId: number,
  fallbackFileName?: string,
  artifactType?: string
) => {
  const fileName = fallbackFileName?.trim()
  if (fileName) return fileName
  const suffix = (artifactType || '').toUpperCase().includes('PDF') ? 'pdf' : 'bin'
  return `edhr-batch-archive-${batchExecutionId}.${suffix}`
}

export interface EdhrBatchHistoryRowRespVO {
  flowProductionAt?: string | number
  flowMarketAt?: string | number
  id: number
  activeOrderId?: EdhrRouteId
  recordCode?: string
  batchExecutionCode: string
  workOrderCode: string
  batchCode: string
  productName: string
  materialSpecification?: string
  orderQuantity?: number
  status: number
  startedAt?: string
  pqcReleasedAt?: string
  createTime?: string
  updateTime?: string
  releaseTransactionId?: number
  releaseStatus?: string
  releaseApprovedAt?: string
}

export const getEdhrVoidedOrderHistoryPage = async (params: EdhrBatchExecutionPageReqVO) => {
  return await request.get<PageResult<EdhrBatchHistoryRowRespVO[]>>({
    url: `${BATCH_EXECUTION_BASE_URL}/voided-order-history-page`,
    params
  })
}

export const getEdhrBatchHistoryPage = async (params: EdhrBatchExecutionPageReqVO) => {
  return await request.get<PageResult<EdhrBatchHistoryRowRespVO[]>>({
    url: `${BATCH_EXECUTION_BASE_URL}/history-page`,
    params
  })
}

export const getEdhrBatchExecutionPage = async (
  params: EdhrBatchExecutionPageReqVO,
  options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean }
) => {
  return await request.get<PageResult<EdhrBatchExecutionRespVO[]>>({
    url: `${BATCH_EXECUTION_BASE_URL}/page`,
    params,
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent
  })
}

export const getEdhrBatchExecution = async (id: EdhrRouteId, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<EdhrBatchExecutionRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_EXECUTION_BASE_URL}/get?id=${id}`
  })
}

export const getEdhrBatchActiveOrderProductionMaterialLists = async (params: {
  batchExecutionId?: EdhrRouteId
  activeOrderId?: EdhrRouteId
}) => {
  return await request.get<ErpProductionMaterialListVO[]>({
    url: `${BATCH_EXECUTION_BASE_URL}/active-order-production-material-lists`,
    params,
    ignoreErrorMessage: true
  })
}

export const correctReleasedParameter = (data: {
  batchId: string; fieldKey: string; revision: number; value: string; reason: string; password: string
}) => request.post<boolean>({ url: `${BATCH_EXECUTION_BASE_URL}/released-parameter`, data })

export const getEdhrBatchActiveOrderDetail = async (params: {
  batchExecutionId?: EdhrRouteId
  activeOrderId?: EdhrRouteId
}, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<TeamLeaderActiveOrderDetailRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_EXECUTION_BASE_URL}/active-order-detail`,
    params
  })
}

export type EdhrBatchActiveOrderDossierQuery =
  | { batchExecutionId: EdhrRouteId; activeOrderId?: undefined }
  | { activeOrderId: EdhrRouteId; batchExecutionId?: undefined }

export const getEdhrBatchActiveOrderDossierFiles = async (
  params: EdhrBatchActiveOrderDossierQuery
) => {
  return await request.get<ActiveOrderDossierFilesRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/active-order-dossier-files`,
    params
  })
}

export const getEdhrBatchWorkbench = async (id: EdhrRouteId, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<EdhrBatchWorkbenchRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_EXECUTION_BASE_URL}/workbench`,
    params: { id }
  })
}

export const getEdhrBatchExecutionRouteOptions = async (workOrderId: number) => {
  return await request.get<EdhrBatchExecutionRouteOptionRespVO[]>({
    url: `${BATCH_EXECUTION_BASE_URL}/work-order-route-options`,
    params: { workOrderId }
  })
}

export const openOrCreateEdhrBatchExecution = async (
  data: EdhrBatchExecutionOpenOrCreateReqVO
) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/open-or-create`,
    data
  })
}

export const createEdhrLocalStateSample = async (data: EdhrLocalStateSampleReqVO) => {
  return await request.post<EdhrLocalStateSampleRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/local-state-sample`,
    data
  })
}

export const simulateEdhrStage4DossierUpload = async (
  simulationRunId: string,
  batchExecutionId: string | number | undefined,
  stage2_5SimulationRunId: string | undefined,
  inputMode: string
) => {
  return await request.post<EdhrStage4DossierUploadSimulationRespVO>({
    url: BATCH_EXECUTION_BASE_URL + '/simulation/stage4/dossier-upload',
    data: { simulationRunId, batchExecutionId, stage2_5SimulationRunId, inputMode }
  })
}

export const simulateEdhrStage5FinalRelease = async (
  simulationRunId: string,
  batchExecutionId: string | number,
  stage4SimulationRunId: string,
  previousSimulationRunId?: string
) => {
  return await request.post<EdhrStage5FinalReleaseSimulationRespVO>({
    url: BATCH_EXECUTION_BASE_URL + '/simulation/stage5/final-release',
    data: { simulationRunId, batchExecutionId, stage4SimulationRunId, previousSimulationRunId }
  })
}

export const getEdhrStage5ReleaseSnapshot = async (
  simulationRunId: string,
  batchExecutionId?: string,
  options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }
) => {
  return await request.get<Record<string, unknown>>({
    url: BATCH_EXECUTION_BASE_URL + '/simulation/stage5/release-snapshot',
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    params: { simulationRunId, batchExecutionId }
  })
}

export const getEdhrRehearsalReadiness = async (params: EdhrRehearsalReadinessReqVO) => {
  return await request.get<EdhrRehearsalReadinessResult>({
    url: `${BATCH_EXECUTION_BASE_URL}/rehearsal-readiness`,
    params
  })
}

export const openEdhrBatchTask = async (data: EdhrBatchExecutionTaskOpenReqVO) => {
  return await request.post<EdhrBatchExecutionTaskOpenRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/open`,
    data
  })
}

export const getEdhrBatchTaskPreview = async (
  batchExecutionId: EdhrRouteId,
  taskId: EdhrRouteId, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<EdhrBatchExecutionTaskPreviewRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_EXECUTION_BASE_URL}/task/preview`,
    params: { batchExecutionId, taskId }
  })
}

export const skipEdhrBatchSpecialNode = async (
  data: EdhrBatchExecutionSpecialNodeSkipReqVO
) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/skip`,
    data
  })
}

export const completeEdhrBatchSpecialNode = async (
  data: EdhrBatchExecutionSpecialNodeCompleteReqVO
) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/complete`,
    data
  })
}

interface EdhrBatchSpecialNodeAttachmentPrepareUploadApiResp {
  data: EdhrBatchSpecialNodeAttachment
}

export const prepareEdhrBatchSpecialNodeAttachmentUpload = async (
  data: EdhrBatchSpecialNodeAttachmentPrepareUploadReqVO,
  onUploadProgress?: Function
) => {
  const formData = new FormData()
  formData.append('taskId', String(data.taskId))
  formData.append('file', data.file)
  const response = await request.upload<EdhrBatchSpecialNodeAttachmentPrepareUploadApiResp>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/attachment/prepare-upload`,
    data: formData,
    onUploadProgress
  })
  if (!response.data) {
    throw new Error('特殊节点附件预登记响应缺少 data，不能写入批次归档。')
  }
  return response.data
}

interface EdhrProductionReleaseReportAttachmentPrepareUploadApiResp {
  data: EdhrProductionReleaseReportAttachmentPrepareRespVO
}

export const prepareEdhrProductionReleaseReportAttachmentUpload = async (
  data: EdhrProductionReleaseReportAttachmentPrepareUploadReqVO,
  onUploadProgress?: Function
) => {
  const formData = new FormData()
  formData.append('taskId', String(data.taskId))
  formData.append('expectedVersion', String(data.expectedVersion))
  formData.append('idempotencyKey', data.idempotencyKey)
  formData.append('file', data.file)
  const response = await request.upload<EdhrProductionReleaseReportAttachmentPrepareUploadApiResp>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/attachment/prepare-upload`,
    data: formData,
    onUploadProgress
  })
  if (!response.data) {
    throw new Error('生产放行报告附件预登记响应缺少 data，不能继续完成报告。')
  }
  return response.data
}

export const completeEdhrProductionReleaseReportNode = async (
  data: EdhrProductionReleaseReportNodeCompleteReqVO
) => {
  return await request.post<MesProductionReleaseReportNodeCompleteRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/complete`,
    data
  })
}

export const deleteEdhrBatchSpecialNodePendingAttachment = async (
  data: EdhrBatchExecutionSpecialNodeAttachmentDeletePendingReqVO
) => {
  return await request.post<boolean>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/attachment/delete-pending`,
    data
  })
}

export const savePendingEdhrBatchSpecialNodeAttachments = async (
  data: EdhrBatchExecutionSpecialNodeAttachmentSavePendingReqVO
) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/task/special-node/attachment/save-pending`,
    data
  })
}

export const syncEdhrBatchExecutionStatus = async (id: EdhrRouteId) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/sync-status?id=${id}`
  })
}

export const qualityRejectEdhrBatchExecution = async (data: EdhrBatchExecutionQualityRejectReqVO) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/quality-reject`,
    data
  })
}

export const reexecuteRejectedEdhrBatchExecution = async (data: EdhrBatchExecutionReexecuteReqVO) => {
  return await request.post<EdhrBatchExecutionRespVO>({
    url: `${BATCH_EXECUTION_BASE_URL}/reexecute-rejected-batch`,
    data
  })
}

export const getEdhrBatchReviewTimeline = async (id: EdhrRouteId, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<EdhrBatchReviewTimelineRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_EXECUTION_BASE_URL}/review-timeline`,
    params: { id }
  })
}

export const generateEdhrBatchArchive = async (data: EdhrBatchExecutionArchiveGenerateReqVO) => {
  return await request.post<EdhrBatchExecutionArchiveRespVO>({
    url: `${BATCH_ARCHIVE_BASE_URL}/generate`,
    data
  })
}

const renderEdhrBatchPrintPdf = async (batchExecutionId: EdhrRouteId) => {
  return await request.download<Blob>({
    method: 'POST',
    url: `${BATCH_ARCHIVE_BASE_URL}/print-pdf`,
    // A cold render validates the frozen records, signatures and PDF/A before returning the file.
    timeout: 120000,
    data: { batchExecutionId }
  })
}

export const downloadEdhrBatchPrintPdf = async (batchExecutionId: EdhrRouteId, fileName: string) => {
  const blob = await renderEdhrBatchPrintPdf(batchExecutionId)
  downloadByData(blob, fileName, 'application/pdf')
}

export const printEdhrBatchPrintPdf = async (batchExecutionId: EdhrRouteId) => {
  const printWindow = window.open('', '_blank')
  if (!printWindow) {
    throw new Error('正式记录PDF打印窗口打开失败。')
  }
  let objectUrl: string | undefined
  try {
    const blob = await renderEdhrBatchPrintPdf(batchExecutionId)
    objectUrl = URL.createObjectURL(blob)
    const pdfUrl = objectUrl
    printWindow.addEventListener('load', () => {
      printWindow.focus()
      printWindow.print()
      URL.revokeObjectURL(pdfUrl)
    }, { once: true })
    printWindow.location.href = objectUrl
  } catch (error) {
    printWindow.close()
    if (objectUrl) URL.revokeObjectURL(objectUrl)
    throw error
  }
}

export const getLatestEdhrBatchArchive = async (batchExecutionId: EdhrRouteId, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<EdhrBatchExecutionArchiveRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: `${BATCH_ARCHIVE_BASE_URL}/latest`,
    params: { batchExecutionId }
  })
}

export const downloadEdhrBatchArchive = async (
  archiveId: number,
  fallbackFileName?: string,
  artifactType?: string,
  contentType?: string
) => {
  const blob = await request.download<Blob>({
    url: `${BATCH_ARCHIVE_BASE_URL}/download?id=${archiveId}`
  })
  downloadByData(
    blob,
    resolveBatchArchiveDownloadName(archiveId, fallbackFileName, artifactType),
    contentType || blob.type || 'application/octet-stream'
  )
}

export const printEdhrBatchArchive = async (archiveId: number, fallbackFileName?: string) => {
  const blob = await request.download<Blob>({
    url: `${BATCH_ARCHIVE_BASE_URL}/download?id=${archiveId}`
  })
  const objectUrl = URL.createObjectURL(blob)
  const printWindow = window.open(objectUrl, '_blank')
  if (!printWindow) {
    URL.revokeObjectURL(objectUrl)
    throw new Error(`${fallbackFileName || '批次最终归档'} 打印窗口打开失败。`)
  }
  printWindow.addEventListener('load', () => {
    printWindow.focus()
    printWindow.print()
    URL.revokeObjectURL(objectUrl)
  })
}
