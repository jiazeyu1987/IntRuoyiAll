import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import request from '@/config/axios'

export interface ProcessPoolTimelinePageReqVO {
  pageNo?: number
  pageSize?: number
  submitDate?: string
  employeeUserId?: number
  processId?: number
  deviceId?: number
  templateType?: string
  workOrderId?: number
  workOrderCode?: string
  productId?: number
  productKeyword?: string
  inspectionType?: string
  roundNo?: number
  submissionReviewStatus?: string
  allocationView?: 'WORKBENCH' | 'HISTORY'
  pqcFormView?: 'CURRENT' | 'HISTORY'
}

export interface ProcessPoolTimelineReadonlyActionsVO {
  canModifyOriginalRecord: boolean
  canGenerateAuditCopy: boolean
  canExecuteFifoAllocation: boolean
}

export interface ProcessPoolTimelineLossDetailVO {
  reasonId?: number | string
  reasonCode?: string
  reasonName?: string
  quantity?: number
}

export interface ProcessPoolTimelineMaterialDetailVO {
  materialId?: number | string
  materialCode?: string
  materialName?: string
  outputQuantity?: number | string
  lossQuantity?: number | string
  lossDetails?: ProcessPoolTimelineLossDetailVO[]
  selectedDevice?: ProcessPoolTimelineSelectedDeviceVO
  selectedDevices?: ProcessPoolTimelineSelectedDeviceVO[]
  deviceParameterReadings?: ProcessPoolTimelineDeviceParameterReadingVO[]
}

export interface ProcessPoolTimelineSelectedDeviceVO {
  deviceId?: number | string
  deviceCode?: string
  deviceName?: string
  inMeteringValidityPeriod?: boolean
}

export interface ProcessPoolTimelineDeviceParameterReadingVO extends DeviceParameterRanges {
  decimalScale?: number
  deviceId?: number | string
  deviceCode?: string
  deviceName?: string
  parameterCode?: string
  parameterName?: string
  unit?: string
  value?: number | string | boolean
  textValue?: string
  valueType?: string
  optionValues?: string[]
  displayConfig?: Record<string, unknown>
  lowerLimit?: number | string
  upperLimit?: number | string
  parameterStatus?: 'NORMAL' | 'BELOW_LOWER' | 'ABOVE_UPPER' | 'OUT_OF_RANGE'
}

export interface ProcessPoolTimelineReportAllocationVO {
  allocationId: number
  activeOrderId: number
  workOrderId: number
  workOrderCode?: string
  allocatedQuantity: number
  overageQuantity: number
  needsAdjustment: boolean
  released: boolean
  editable: boolean
}

export interface SubmissionReviewExpectedContext {
  eventId: number
  payloadHash: string
  internalReviewHash?: string
  revisionId: number
  reviewId: number
  reviewRound: number
  reviewStatus?: string
  allocationVersion?: number
}

export interface TimelineReviewEvidence {
  eventId: string; reviewId: string; revisionId: string; reviewRound: number;
  status: string; leaderType: string; actorId: string; reason: string;
  signatureId: string; signatureActorId: string; signatureAction: string; signatureReason: string;
  verification: string; contentHash: string; evidenceHash: string; signatureContent: string; reviewSnapshot: string; rawPayloadHash: string; signaturePayloadHash: string;
}

export interface ProcessPoolTimelineSignatureVO {
  signatureId: number | string
  signerName?: string
  signedAt: string | number
  completedAt: string | number
}

export interface ProcessPoolTimelineEventVO {
  internalReviewItems?: NonNullable<import('./teamLeader').TeamLeaderActiveOrderProcessDetailRespVO['internalSubmissions']>
  submissionSignatures?: ProcessPoolTimelineSignatureVO[]
  reviewSignatures?: ProcessPoolTimelineSignatureVO[]
  batchRangeName?: string
  displayedReviewEvidence?: TimelineReviewEvidence[]
  displayedRevisionId?: number
  displayedPayloadHash?: string
  expectedReviews?: SubmissionReviewExpectedContext[]
  id: number
  processPoolEventId?: number
  processPoolId?: number
  submittedAt?: string | number | Date
  initialSubmittedAt?: string | number | Date
  loginUserId?: number
  loginUserName?: string
  actualEmployeeUserId?: number
  actualEmployeeUserName?: string
  signatureEmployeeUserId?: number
  signatureEmployeeUserName?: string
  electronicSignatureId?: number
  deviceId?: number | string
  deviceCode?: string
  deviceName?: string
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  routeId?: number
  routeCode?: string
  routeProcessId?: number
  processId?: number
  processCode?: string
  processName?: string
  templateType?: string
  templateTypeName?: string
  workOrderId?: number
  workOrderCode?: string
  workOrderName?: string
  nonconformanceReviewPending?: boolean
  temporaryFrozen?: boolean
  productId?: number
  productCode?: string
  productName?: string
  activeOrderId?: number
  batchExecutionId?: number
  released?: boolean
  productionReportLocked?: boolean
  pqcTaskId?: number
  inspectionType?: string
  pqcBusinessDate?: string
  pqcShiftCode?: string
  roundNo?: number
  pqcSubmissionGroupId?: string
  groupedEventIds?: number[]
  groupedOriginalPayloadJsons?: string[]
  submittedEventId?: number
  submittedEventIds?: number[]
  sourceFeedbackId?: number
  sourceRecordbookEntryId?: number
  sourceRecordbookEventId?: number
  outputQuantity?: number
  workOrderQuantity?: number
  processReportedQuantity?: number
  lossQuantity?: number
  reportAllocations: ProcessPoolTimelineReportAllocationVO[]
  reportAllocatedQuantity?: number
  reportUnallocatedQuantity?: number
  lossDetails?: ProcessPoolTimelineLossDetailVO[]
  materialDetails?: ProcessPoolTimelineMaterialDetailVO[]
  selectedDevice?: ProcessPoolTimelineSelectedDeviceVO
  selectedDevices?: ProcessPoolTimelineSelectedDeviceVO[]
  deviceParameterReadings?: ProcessPoolTimelineDeviceParameterReadingVO[]
  submittedSummary?: string
  originalPayloadJson?: string
  pqcResult?: string
  pqcSummary?: string
  processInspectionAggregationStatus?: string
  processInspectionReviewId?: number
  processInspectionAggregatedAt?: string | number | Date
  fifoAllocationStatus?: string
  fifoAllocationSummary?: string
  auditCopyStatus?: string
  auditCopySummary?: string
  submissionReviewStatus?: string
  submissionReviewRemark?: string
  submissionReviewLeaderUserId?: number
  submissionReviewLeaderUserName?: string
  submissionReviewedAt?: string | number | Date
  modificationHistorySummary?: string
}

export interface PqcInspectionFileLink {
  taskId: string
  versionNo?: string
  common: boolean
  fileName?: string
  status: 'AVAILABLE' | 'NOT_UPLOADED' | 'INVALID_VERSION'
}

export interface ProcessPoolTimelineDetailVO extends ProcessPoolTimelineEventVO {
  inspectionFiles?: PqcInspectionFileLink[]
  readonlyActions?: ProcessPoolTimelineReadonlyActionsVO
  pqcOrderContext?: Pick<import('./teamLeader').TeamLeaderActiveOrderDetailRespVO,
    'workOrderQuantity' | 'batchCode' | 'productSpecification' | 'processes'>
  pqcProcessSubmissions?: Array<{
    qaProcessId?: number | string
    qaProcessName?: string
    signatureId?: number | string
    signerName?: string
    signedAt?: string | number
    completedAt?: string | number
  } & Pick<ProcessPoolTimelineEventVO,
    'id' | 'submittedAt' | 'initialSubmittedAt' | 'actualEmployeeUserName' | 'inspectionType' | 'roundNo' |
    'submissionReviewStatus' | 'originalPayloadJson'>>
}

export interface ProductionExecutionTraceBlockerVO {
  code: string
  message: string
  missingObjectType?: string
  resolutionHint?: string
}

export interface ProductionExecutionTraceSourceIdsVO {
  processPoolEventId?: number
  productionSubmitEventId?: number
  pqcEventId?: number
  reviewId?: number
  allocationId?: number
  orderProcessId?: number
  batchRecordExecutionId?: number
  fieldAuditBatchId?: number
}

export interface ProductionExecutionTraceSectionVO {
  status: 'READY' | 'BLOCKED' | 'SKIPPED'
  sourceIds: ProductionExecutionTraceSourceIdsVO
  blockers: ProductionExecutionTraceBlockerVO[]
  lastUpdatedAt?: string | number | Date
}

export interface ProductionExecutionReadOnlyVerificationEntryVO {
  verificationKey: string
  method: string
  path: string
  params: Record<string, unknown>
}

export interface ProductionExecutionEvidenceAnswerVO {
  answerKey: string
  value?: unknown
  section?: string
  sameSource?: boolean
  sourceIds: Record<string, unknown>
  readOnlyVerificationEntries: ProductionExecutionReadOnlyVerificationEntryVO[]
  blockers: ProductionExecutionTraceBlockerVO[]
}

export interface ProductionExecutionSameSourceCheckVO {
  checkKey: string
  passed?: boolean
  sourceIds: Record<string, unknown>
  message?: string
}

export interface ProductionExecutionClosureEvidenceVO {
  processPoolEventId: number
  complete?: boolean
  answers: Record<string, ProductionExecutionEvidenceAnswerVO>
  sameSourceChecks: ProductionExecutionSameSourceCheckVO[]
  blockers: ProductionExecutionTraceBlockerVO[]
}

export interface ProductionExecutionTraceVO {
  processPoolEventId: number
  complete: boolean
  submit: ProductionExecutionTraceSectionVO
  quality: ProductionExecutionTraceSectionVO
  review: ProductionExecutionTraceSectionVO
  allocation: ProductionExecutionTraceSectionVO
  completion: ProductionExecutionTraceSectionVO
  batchRecord: ProductionExecutionTraceSectionVO
  blockers: ProductionExecutionTraceBlockerVO[]
  candidateEvents?: ProcessPoolTimelineEventVO[]
  closureEvidence?: ProductionExecutionClosureEvidenceVO
}

export const getProcessPoolTimelinePage = async (params: ProcessPoolTimelinePageReqVO) => {
  return await request.get<PageResult<ProcessPoolTimelineEventVO[]>>({
    url: '/mes/pro/process-pool/timeline/page',
    params
  })
}

export const getProcessPoolTimelineDetail = async (id: number) => {
  return await request.get<ProcessPoolTimelineDetailVO>({
    url: '/mes/pro/process-pool/timeline/detail',
    params: { id }
  })
}

export const getProductionExecutionTrace = async (processPoolEventId: number) => {
  return await request.get<ProductionExecutionTraceVO>({
    url: '/mes/pro/process-pool/team-leader/production-execution/trace',
    params: { processPoolEventId }
  })
}
