import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import request from '@/config/axios'
import { requireExactJavaLong } from '@/utils/exactJavaLong'
import type { ErpProductionMaterialListVO } from '@/api/erp/production/material-list'
import type {
  ProcessPoolTimelineDetailVO,
  ProcessPoolTimelineEventVO,
  ProcessPoolTimelinePageReqVO
} from '@/api/mes/pro/processpool'

export type TeamLeaderType = 'PRODUCTION' | 'PQC'
export type SubmissionReviewStatus = 'APPROVED' | 'REJECTED'
export type DeviceParameterValueType =
  | 'INTEGER'
  | 'DECIMAL'
  | 'TEXT_STANDARD'
  | 'SELECT'
  | 'BOOLEAN'

const STAGE1_SIMULATION_REQUEST_TIMEOUT = 120000

export interface LeaderEntrySetting {
  productionRequired: boolean
  packagingRequired: boolean
}

export interface LeaderEntryPolicy {
  packagingLeader: boolean
  signatureRequired: boolean
}

const entryUrl = '/mes/pro/process-pool/team-leader/production-entry'

export const getLeaderEntrySetting = () =>
  request.get<LeaderEntrySetting>({ url: `${entryUrl}/setting`, ignoreErrorMessage: true })

export const updateLeaderEntrySetting = (data: LeaderEntrySetting) =>
  request.put<boolean>({ url: `${entryUrl}/setting`, data, ignoreErrorMessage: true })

export const getLeaderEntryPolicy = () =>
  request.get<LeaderEntryPolicy>({ url: `${entryUrl}/policy`, ignoreErrorMessage: true })

export const verifyProductionLeaderEntry = (signaturePassword: string) =>
  request.post<boolean>({
    url: `${entryUrl}/verify`,
    data: { signaturePassword },
    ignoreErrorMessage: true
  })

export interface TeamLeaderSubmissionPageReqVO extends ProcessPoolTimelinePageReqVO {
  listFilters?: string
  leaderType: TeamLeaderType
  activeOrderId?: number
  pqcFormView?: 'CURRENT' | 'HISTORY'
}

export interface TeamLeaderSubmissionReviewReqVO {
  expectedReview?: import('@/api/mes/pro/processpool').SubmissionReviewExpectedContext
  expectedReviews?: import('@/api/mes/pro/processpool').SubmissionReviewExpectedContext[]
  eventId: number
  leaderType: TeamLeaderType
  reviewStatus: SubmissionReviewStatus
  reviewRemark?: string
  signaturePassword: string
}

export interface WorkOrderAbnormalReportReqVO {
  activeOrderId: number
  abnormalDescription: string
}

export interface TeamDefectReasonSaveReqVO {
  routeProcessId?: number
  processId?: number
  reasonType: string
  reasonCode: string
  reasonName: string
}

export interface TeamLeaderLossReasonVO {
  id: number
  reasonCode: string
  reasonName: string
  enabled: boolean
}

export interface TeamLeaderProcessConfigParameterVO {
  ruleId?: number
  parameterCode: string
  parameterName?: string
  unit?: string
  valueType: DeviceParameterValueType
  standardText: string
  lowerLimit?: number | string | null
  targetValue?: number | string | null
  upperLimit?: number | string | null
  optionValues?: string[]
  defaultText?: string | null
  decimalScale?: number | null
  enabled?: boolean
  actualAverage?: number | null
  sampleCount: number
  statisticsStartTime?: string | number
  statisticsEndTime?: string | number
  statisticsWindowDays: number
}

export interface TeamLeaderProcessConfigDeviceVO {
  bindingId?: number
  deviceId: number
  deviceCode?: string
  deviceName?: string
  deviceStatus?: string
  mapped?: boolean
  parameters: TeamLeaderProcessConfigParameterVO[]
}

export interface TeamLeaderProcessConfigRowRespVO {
  routeId: number
  routeCode?: string
  routeName?: string
  routeProcessId: number
  processId: number
  processCode?: string
  processName?: string
  sort?: number
  overagePercent?: number | string | null
  lossReasons: TeamLeaderLossReasonVO[]
  devices: TeamLeaderProcessConfigDeviceVO[]
}

export interface TeamLeaderProcessOverageLimitSaveReqVO {
  routeProcessId: number
  processId: number
  overagePercent: number | string
}

export interface TeamLeaderResponsibleRouteRespVO {
  routeId: number
  routeCode?: string
  routeName: string
}

export interface TeamLeaderProcessConfigListReqVO {
  routeKeyword?: string
  processKeyword?: string
  lossReasonKeyword?: string
  deviceKeyword?: string
  parameterKeyword?: string
}

export interface TeamLeaderLossReasonSaveReqVO {
  routeProcessId: number
  reasonName: string
}

export interface TeamLeaderLossReasonUpdateReqVO {
  reasonName: string
  enabled?: boolean
  remark?: string
}
export interface TeamDeviceParameterRuleSaveReqVO {
  routeProcessId: number
  deviceId: number
  parameterCode: string
  parameterName?: string
  unit?: string
  standardText: string
  lowerLimit?: number | string | null
  upperLimit?: number | string | null
  targetValue?: number | string | null
  valueType: DeviceParameterValueType
  optionValues?: string[]
  defaultText?: string | null
  decimalScale?: number | null
}

export interface TeamLeaderActiveOrderAddReqVO {
  materialSelections?: Record<string, string>
  workOrderId: number | string
}

export type TeamLeaderActiveOrderCandidateState = 'ADDABLE' | 'REUSABLE' | 'RECOVERABLE' | 'BLOCKED'

export interface TeamLeaderActiveOrderCandidateRespVO {
  materialChoices?: { key: string; label: string; options: Record<string, string> }[]
  workOrderId: number | string
  workOrderCode: string
  projectCode?: string
  productName?: string
  candidateState: TeamLeaderActiveOrderCandidateState
  eligible: boolean
  ineligibleReason?: string
}

export type TeamLeaderActiveOrderCommitAction = 'ADD' | 'REUSE' | 'RECOVER'

export interface TeamLeaderActiveOrderAddRespVO {
  activeOrderId: number
  action: TeamLeaderActiveOrderCommitAction
  workOrderId: string
}

export interface TeamLeaderActiveOrderRemoveReqVO {
  activeOrderId: number
}

export interface TeamLeaderActiveOrderMoveReqVO {
  activeOrderId: number
  direction: 'UP' | 'DOWN'
}

export interface TeamLeaderActiveOrderRebuildReqVO {
  activeOrderId: number
  confirmDeleteHistoricalRuntimeData?: boolean
}

export interface TeamLeaderActiveOrderRebuildPreviewRespVO {
  activeOrderId: number
  hasHistoricalRuntimeData: boolean
  productionReportCount: number
  productionProgressCount: number
  pqcInspectionResultCount: number
  processSnapshotCount: number
  pqcTaskCount: number
  releaseApplicationCount: number
  eventCount: number
}

export interface TeamLeaderActiveOrderRebuildResultRespVO {
  activeOrderId: number
  historicalRuntimeDataDeleted: boolean
  deletedProductionReportCount: number
  deletedProductionProgressCount: number
  deletedPqcInspectionResultCount: number
  deletedProcessSnapshotCount: number
  deletedPqcTaskCount: number
  rebuiltProcessSnapshotCount: number
  rebuiltPqcTaskCount: number
}

export interface TeamLeaderActiveOrderVersionUpgradeVersionLineVO {
  objectType: string
  objectName?: string
  objectId?: number
  currentVersionId?: number
  currentVersionNo?: string
  targetVersionId?: number
  targetVersionNo?: string
  changed?: boolean
}

export interface TeamLeaderActiveOrderVersionUpgradePreviewRespVO {
  activeOrderId: number
  workOrderId?: number
  workOrderCode?: string
  allLatestFormalVersions: boolean
  perVersionSelectionAllowed: false
  submittable: boolean
  blockers: string[]
  currentVersions: TeamLeaderActiveOrderVersionUpgradeVersionLineVO[]
  targetVersions: TeamLeaderActiveOrderVersionUpgradeVersionLineVO[]
}

export interface TeamLeaderActiveOrderVersionUpgradeSubmitReqVO {
  activeOrderId: number
  idempotencyKey: string
  upgradeReason: string
  confirmRestartFromBeginning: boolean
}

export interface TeamLeaderActiveOrderVersionUpgradeSubmitRespVO {
  activeOrderId: number
  requestCode?: string
  approvalStatus?: string
  freezeStatus?: string
}

export interface TeamLeaderActiveOrderSimulationReqVO {
  activeOrderId: number
}

export interface TeamLeaderActiveOrderSimulationRespVO {
  activeOrderId: number
  productionSubmitCount: number
  productionReviewCount: number
  pqcSubmitCount: number
  pqcReviewCount: number
  productionProgressPercent: number | string
  inspectionProgressPercent: number | string
}

export interface TeamLeaderActiveOrderSimulationCopyReqVO {
  sourceActiveOrderId: number
  simulationRunId: string
}

export interface TeamLeaderActiveOrderSimulationCopyRespVO {
  activeOrderId: number | string
  workOrderId: number
  workOrderCode: string
  workOrderName: string
  routeId: number
  routeVersionId: number
  routeVersionNo: string
  qaRegulationVersionId: number
  simulationRunId: string
}

export interface TeamLeaderActiveOrderTestResetRespVO {
  workOrderCode: string
  workOrderId: number
  previousActiveOrderCount: number
  activeOrderId: number
  action: TeamLeaderActiveOrderCommitAction
  deletedEventCount: number
  deletedBatchExecutionCount: number
  deletedRecordExecutionCount: number
}

export interface TeamLeaderDataCleanupPreviewRespVO {
  leaderUserId: number | string
  orderIds: Array<number | string>
  orderVersions: number[]
  workOrderIds: Array<number | string>
  batchExecutionIds: Array<number | string>
  activeOrderCount: number
  reportEventCount: number
  batchExecutionCount: number
  releaseApplicationCount: number
  releaseTransactionCount: number
}

export interface TeamLeaderDataCleanupResultRespVO {
  activeOrderCount: number
  reportEventCount: number
  batchExecutionCount: number
  batchRecordExecutionCount: number
  releaseApplicationCount: number
  releaseTransactionCount: number
}

export interface Stage2_5BackfillBatchExecutionSimulationReqVO {
  simulationLossReviewKey?: string
  simulationRunId: string
  activeOrderId: number | string
  expectedVersion: number
}

export interface Stage2_5BackfillBatchExecutionSimulationRespVO {
  simulationRunId: string
  cleanedSimulationRunId?: string
  batchExecutionId: number
  batchExecutionCode?: string
  completionReceiptId?: number
  detailPath: string
  batchExecutionSnapshot: Record<string, unknown>
  blockers?: string[]
}

export interface Stage6IdiSimulationReqVO {
  simulationRunId: string
  stage5SimulationRunId: string
  batchExecutionId: number
}

export interface Stage6IdiSimulationRespVO {
  simulationRunId: string
  cleanedSimulationRunId?: string
  workOrderId?: number
  workOrderCode?: string
  activeOrderId?: number
  completionReceiptId?: number
  completionStatus?: string
  productionSubmitCount?: number
  productionReviewCount?: number
  pqcSubmitCount?: number
  pqcReviewCount?: number
  releasePreparationStatus?: string
  traceEntryPath: string
  batchExecutionId?: number
  executionId?: number
  releaseTransactionId?: number
  releaseDecisionId?: number
  releaseReceiptId?: string
  releaseSnapshot?: Record<string, unknown>
  traceabilitySnapshot?: Record<string, unknown>
}

export interface Stage1ActiveOrderCompleteSimulationReqVO {
  simulationRunId: string
  activeOrderId: number
}

export interface Stage1ActiveOrderCompleteSimulationRespVO {
  simulationRunId: string
  cleanedSimulationRunId?: string
  activeOrderId: number
  workOrderId: number
  pickListId: number | null
  pickListIds: number[]
  productionSubmitCount: number
  productionReviewCount: number
  pqcSubmitCount: number
  pqcReviewCount: number
  productionProgressPercent: number | string
  inspectionProgressPercent: number | string
  productionProgress100: boolean
  inspectionProgress100: boolean
  completionButtonEnabled: boolean
  activeOrderCompleteSnapshot: Record<string, unknown>
}

export interface TeamLeaderActiveOrderListRequestOptions {
  ignoreErrorMessage?: boolean
  isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean
}

export interface TeamLeaderVoidedActiveOrderPageReqVO extends PageParam {
  workOrderCode?: string
  productName?: string
  batchCode?: string
}

export interface TeamProductionPersonnelListReqVO {
  enabled?: boolean
}

export interface TeamPqcPersonnelListReqVO {
  enabled?: boolean
}

export interface TeamPqcPersonnelRespVO {
  scopeId: number
  systemUserId: number
  displayName: string
  username: string
  enabled: boolean
}

export interface TeamPqcPersonnelLinkReqVO {
  systemUserId: number
}

export interface TeamPqcPersonnelStatusUpdateReqVO {
  scopeId: number
  enabled: boolean
}

export interface TeamProductionEmployeeRespVO {
  id: number
  systemUserId?: number
  employeeCode?: string
  employeeName?: string
  displayName?: string
  employeeType?: string
  enabled?: boolean
  disabledAt?: string | number
  signaturePasswordManagedBy?: string
}

export interface TeamFormalEmployeeCandidateRespVO {
  systemUserId: number
  displayName: string
  disabled?: boolean
  disabledReason?: string
  occupiedByOtherPqcLeader?: boolean
  occupiedLeaderUserId?: number
}

export interface TeamTemporaryEmployeeCreateReqVO {
  displayName: string
  signaturePassword: string
}

export interface TeamFormalEmployeeLinkReqVO {
  systemUserId: number
  displayName?: string
}

export interface TeamEmployeeDisplayNameUpdateReqVO {
  employeeProfileId: number
  displayName: string
}

export interface TeamEmployeeStatusUpdateReqVO {
  employeeProfileId: number
  enabled: boolean
}

export interface TeamTemporarySignaturePasswordResetReqVO {
  employeeProfileId: number
  signaturePassword: string
}

export interface TeamEmployeeAuditRespVO {
  id: number
  operatorUserId?: number
  actionType?: string
  targetType?: string
  targetId?: number
  resultStatus?: string
  changeSummary?: string
  auditTime?: string | number
}

export interface TeamEmployeeProfileSaveReqVO {
  systemUserId?: number
  employeeCode: string
  employeeName: string
  employeeType: string
}

export interface TeamDeviceSaveReqVO {
  deviceCode: string
  deviceName: string
  deviceStatus: 'ENABLED' | 'REPAIRING' | 'DISABLED'
}

export interface TeamDeviceStatusUpdateReqVO {
  deviceId: number
  deviceStatus: 'ENABLED' | 'REPAIRING' | 'DISABLED'
}

export interface TeamProcessDeviceBindingSaveReqVO {
  routeProcessId: number
  deviceId: number
}

export interface TeamProcessDefectReasonSaveReqVO extends TeamDefectReasonSaveReqVO {}

export type TeamLeaderActiveOrderReleaseApplicationStatus =
  | 'PQC_RELEASE_PENDING'
  | 'PQC_RELEASE_REJECTED'
  | 'REPORT_UPLOAD_PENDING'
  | 'MANAGER_RELEASE_PENDING'
  | 'RELEASED'
  | 'NONCONFORMANCE_VOID'
  | 'NONCONFORMANCE_REWORK'

export interface TeamLeaderActiveOrderProcessRemainingQuantity {
  routeProcessId?: number
  processId?: number
  plannedQuantity?: number | string
  upperQuantity?: number | string
  allocatedQuantity?: number | string
  remainingQuantity?: number | string
  quantityConflict?: boolean
  overageQuantity?: number | string
}

export interface TeamLeaderActiveOrderSubmissionDeviceDetailRespVO {
  deviceId?: number
  deviceCode?: string
  deviceName?: string
  inMeteringValidityPeriod?: boolean
}

export interface ReleasedParameterEntry {
  revision: number
  beforeValue?: string
  afterValue: string
  reason: string
  actorName: string
  signedAt: string | number
  completedAt: string | number
  signatureId: number | string
}

export interface TeamLeaderActiveOrderSubmissionDeviceParameterRespVO extends DeviceParameterRanges {
  correctionKey?: string
  correctionBlockedReason?: string
  correctionHistory?: ReleasedParameterEntry[]
  deviceId?: number
  deviceCode?: string
  deviceName?: string
  parameterCode: string
  parameterName?: string
  unit?: string
  value?: number | string
  textValue?: string
  lowerLimit?: number | string
  upperLimit?: number | string
  parameterStatus?: string
}

export interface TeamLeaderActiveOrderClearanceConfirmationRespVO {
  key: string
  label: string
  confirmed?: boolean
  description?: string
}

export interface TeamLeaderActiveOrderSignatureDetailRespVO {
  signatureId?: number
  signerName?: string
  signedAt?: string | number | null
  completedAt?: string | number | null
  role: string
  signerNameStatus?: 'VERIFIED_SNAPSHOT' | 'NOT_RECORDED' | 'UNVERIFIED_SNAPSHOT'
  verification?: import('../edhr/activeOrderSignature').ActiveOrderSignatureEvidence['verification']
}

export interface TeamLeaderActiveOrderPqcProductionReleaseSummaryRespVO {
  status: string
  statusLabel: string
  signature?: TeamLeaderActiveOrderSignatureDetailRespVO
}

export interface TeamLeaderActiveOrderStatusSummaryRespVO {
  status: string
  statusLabel: string
}

export interface TeamLeaderActiveOrderSubmissionMaterialDetailRespVO {
  materialId: number
  materialCode: string
  materialName: string
  materialSpecification?: string
  outputQuantity: number | string
  lossQuantity: number | string
  lossDetails?: TeamLeaderActiveOrderLossDetail[]
  devices: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO[]
  deviceParameters: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO[]
  clearanceConfirmations?: TeamLeaderActiveOrderClearanceConfirmationRespVO[]
}

export interface TeamLeaderActiveOrderLossDetail {
  reasonId: number | string
  reasonCode: string
  reasonName: string
  quantity: number | string
}
export interface TeamLeaderActiveOrderSubmissionDetailRespVO {
  inputLossReasons?: Array<{ reasonId: string | number; reasonName: string }>
  inputLosses?: Array<{
    materialId: string | number
    materialCode: string
    materialName: string
    balanceClass: string
    unitName: string
    reasonName?: string
    quantity: string | number
  }>
  reviewStatus?: string
  lossDetails?: TeamLeaderActiveOrderLossDetail[]
  eventId: number | string
  originalBusinessIdentityJson?: string
  /** 当前订单分配数量，用于进度；不等于事件原始生产数量。 */
  submittedQuantity: number | string
  currentOutputQuantity?: number | string | null
  currentLossQuantity?: number | string | null
  originalOutputQuantity: number | string
  originalLossQuantity: number | string
  /** 已签冻结配置明确为产品报工时的产品损耗单位。 */
  productLossQuantityUnit?: string
  submitterName: string
  reviewerName?: string
  submittedAt: string | number
  submitterSignature?: TeamLeaderActiveOrderSignatureDetailRespVO
  reviewerSignature?: TeamLeaderActiveOrderSignatureDetailRespVO
  quantityConflict?: boolean
  devices: TeamLeaderActiveOrderSubmissionDeviceDetailRespVO[]
  deviceParameters: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO[]
  clearanceConfirmations: TeamLeaderActiveOrderClearanceConfirmationRespVO[]
  materials: TeamLeaderActiveOrderSubmissionMaterialDetailRespVO[]
}

export interface TeamLeaderActiveOrderInputMaterialDetailRespVO {
  registrationRequirements?: string[]
  replacements?: Array<{
    registrationRequirement?: string
    materialCode: string
    perSet?: string | number
    unit?: string
    shared: boolean
    picks: Array<{
      materialCode: string
      materialName?: string
      lotNumber?: string
      mappedLotNumber?: string
      quantity: number | string
      unit?: string
      billNo: string
      lineKey: string
      documentId: string | number
      itemId: string | number
    }>
  }>
  mappedSupplements?: Array<{
    documentStatus?: string
    materialCode: string
    billNo: string
    lot?: string
    mappedLotNumber?: string
    quantity?: number | string
    documentId: string | number
    itemId: string | number
  }>
  balanceClass?: string
  balanceUnit?: string
  bomQuantity?: string | number
  materialId: number
  materialCode: string
  materialName: string
  materialSpecification?: string
  unitName?: string
  unitConflict?: boolean
  batchCodes: string[]
  requestedQuantity?: number | string
  actualQuantity?: number | string
  baseActualQuantity?: number | string
  sourcePickListIds: (number | string)[]
  sourcePickListNos: string[]
  sourcePickListItemIds: (number | string)[]
  sourcePickListDocuments: TeamLeaderActiveOrderPickListDocumentRespVO[]
  sourceSnapshotHash?: string
  sourceMatchWarning?: string
  routeOutputProcessNames?: string[]
}

export interface ReviewPickTrace {
  source: 'COMPLETION' | 'BOUND' | 'MANUAL' | 'ERP_CURRENT' | 'UNAVAILABLE'
  note: string
  lines: Array<{
    pickListId: string
    billNo: string
    materialCode?: string
    materialName?: string
    actualQuantity?: number | string
    unit?: string
    lotNumber?: string
    missingReason?: string
  }>
}

export interface TeamLeaderActiveOrderPickListDocumentRespVO {
  id: number | string
  billNo: string
  documentStatus: string
  billDate: string
  productionOrderNos: string[]
  sourcePickListItemIds: (number | string)[]
  batchCodes: string[]
  actualQuantity: number | string
}

export interface TeamLeaderActiveOrderSupplementMaterialDetailRespVO {
  documentStatus?: string
  materialId?: number
  materialCode: string
  materialName: string
  materialSpecification?: string
  batchCodes: string[]
  requestedQuantity?: number | string
  actualQuantity?: number | string
  baseActualQuantity?: number | string
  sourceReplenishmentListIds: number[]
  sourceReplenishmentListNos: string[]
  sourceReplenishmentListItemIds: number[]
}

export interface TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO {
  aggregateDetailId: number
  sampleNo?: number
  itemCode?: string
  itemName?: string
  inspectionMethod?: string
  standardText?: string
  measuredValue?: string
  itemResult?: string
  judgement?: string
  selectedEquipmentName?: string
  selectedEquipmentNumber?: string
}

export interface TeamLeaderActiveOrderPqcSubmissionDetailRespVO {
  pqcTaskId: number
  pqcTaskIds?: number[]
  submittedEventId?: number
  submittedEventIds?: number[]
  originalBusinessIdentities?: string[]
  productionEventId?: number | string
  productionEventIds?: Array<number | string>
  productionSubmitterSignatures?: TeamLeaderActiveOrderSignatureDetailRespVO[]
  qaProcessId?: number
  qaProcessCode?: string
  qaProcessName?: string
  qaProcessSort?: number
  qaItemCode?: string
  inspectionRuleKey?: string
  inspectionType?: string
  businessDate?: string
  inspectionDate?: string
  shiftCode?: string
  roundNo?: number
  reviewStatuses?: string[]
  qaConcessionClosed?: boolean
  qaClosedDisposition?: 'concession_release' | 'rework' | 'void'
  inspectionGroupNo?: number
  actualInspectionQuantity?: number
  scrapQuantity?: number
  submittedInspectionQuantity: number
  submittedScrapQuantity: number
  taskStatus?: string
  submitterName?: string
  reviewerName?: string
  submitterSignatures?: TeamLeaderActiveOrderSignatureDetailRespVO[]
  reviewerSignatures?: TeamLeaderActiveOrderSignatureDetailRespVO[]
  submittedItems: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
  processInspectionItems: TeamLeaderActiveOrderPqcSubmissionItemDetailRespVO[]
}

export interface TeamLeaderActiveOrderProcessDetailRespVO {
  routeProcessId: number
  processId: number
  processCode?: string
  processName: string
  keyFlag?: boolean
  requiredQuantity: number | string
  submittedQuantity: number | string
  submissionCount: number
  inputMaterials: TeamLeaderActiveOrderInputMaterialDetailRespVO[]
  supplementMaterials?: TeamLeaderActiveOrderSupplementMaterialDetailRespVO[]
  submissions: TeamLeaderActiveOrderSubmissionDetailRespVO[]
  internalSubmissions?: Array<{
    eventId: number | string
    feedbackId: number | string
    sequence: number
    name: string
    lastStep: boolean
    outputQuantity: number | string
    lossQuantity: number | string
    lossDetails?: Array<{ reasonName: string; quantity: number | string }>
    inputLosses: NonNullable<TeamLeaderActiveOrderSubmissionDetailRespVO['inputLosses']>
    inputLossReasons: NonNullable<TeamLeaderActiveOrderSubmissionDetailRespVO['inputLossReasons']>
    submittedAt: string
    signedAt?: string | number
    reviewStatus?: 'PENDING' | 'APPROVED'
    reviewId?: number | string
    reviewSignatureId?: number | string
    employeeId: number | string
    signerName: string
    signatureId: number | string
  }>
  pqcSubmissions: TeamLeaderActiveOrderPqcSubmissionDetailRespVO[]
  quantityConflict?: boolean
  overageQuantity?: number | string
}

export interface TeamLeaderInternalSubmissionRespVO {
  workOrderCode: string
  batchCode: string
  processName: string
  submission: NonNullable<TeamLeaderActiveOrderProcessDetailRespVO['internalSubmissions']>[number]
}

export interface FormalProductionLossSummary {
  determinationMode: string
  status: 'VERIFIED' | 'PENDING' | 'INVALID' | 'FROZEN' | 'HISTORICAL_FROZEN'
  lossQuantity: number | string | null
  sources: Array<{
    routeProcessId: number
    processId: number
    eventId: number | string
    feedbackId: string
    reviewId: string
    lossQuantity: number | string
    lossDetails: Array<{ reasonId: number | string; reasonCode: string; reasonName: string; quantity: number | string }>
  }>
  blockers: Array<{
    blockerType: string
    routeProcessId?: number | string
    processId?: number | string
    reason: string
    suggestion?: string
    objectCode?: string
  }>
}

export interface FormalLossMaterialUnit {
  materialCode: string
  unitName?: string | null
  unitConflict: boolean
}
export interface FormalLossMaterialUnitSource {
  source: 'CURRENT_PICK' | 'COMPLETION_FROZEN' | 'UNVERIFIED'
  status: 'AVAILABLE' | 'UNVERIFIED'
  message: string
  units: FormalLossMaterialUnit[]
}

export interface TeamLeaderActiveOrderDetailRespVO {
  previousLossCycles?: Array<{
    activeOrderId: number
    processes: TeamLeaderActiveOrderDetailRespVO['processes']
    formalLossSummary: TeamLeaderActiveOrderDetailRespVO['formalLossSummary']
  }>
  materialLossUnitSource?: FormalLossMaterialUnitSource
  formalLossSummary?: FormalProductionLossSummary
  activeOrderId: number
  version: number
  workOrderId: number
  workOrderCode: string
  batchCode?: string
  demandBillNo?: string
  productSpecification?: string
  workOrderQuantity?: number | string
  drawingNumber?: string
  productCode?: string
  productName?: string
  erpCreateTime?: string | number
  routeName: string
  completionPickSnapshotPresent: boolean
  inputMaterialUsages?: TeamLeaderActiveOrderInputMaterialDetailRespVO[]
  reviewPickTrace?: ReviewPickTrace
  processes: TeamLeaderActiveOrderProcessDetailRespVO[]
  pqcSubmissions: TeamLeaderActiveOrderPqcSubmissionDetailRespVO[]
  activeOrderStatus?: TeamLeaderActiveOrderStatusSummaryRespVO
  pqcProductionRelease?: TeamLeaderActiveOrderPqcProductionReleaseSummaryRespVO
  operationFacts?: TeamLeaderActiveOrderOperationFactRespVO[]
  reworkSource?: TeamLeaderActiveOrderReworkSourceRespVO
}

export interface TeamLeaderActiveOrderReworkSourceRespVO {
  currentActiveOrderId: number | string
  sourceActiveOrderId: number | string
  sourceBusinessStatus: 'REWORKED'
  reviewId: number | string
  reviewCode: string
  nonconformanceReason: string
  reviewOpinion: string
  qaUserId: number | string
  disposedAt: string | number
  qaSignature: TeamLeaderActiveOrderSignatureDetailRespVO
  qaSignatureEvidence: import('../edhr/activeOrderSignature').ActiveOrderSignatureEvidence['evidence']
  qaSignatureVerification: import('../edhr/activeOrderSignature').ActiveOrderSignatureEvidence['verification']
}

export interface TeamLeaderActiveOrderOperationFactRespVO {
  handoverFromName?: string
  handoverToName?: string
  handoverReason?: string
  id: number
  operationType: string
  operationName?: string
  sourceType: string
  sourceId: string
  actorUserId: number
  actorName: string
  signatureId?: number
  signedAt?: string | number
  completedAt?: string | number
  nonconformanceReason?: string
  reviewMaterialUrl?: string
  reviewMaterialFileId?: number
  reviewMaterialsJson?: string
  reviewOpinion?: string
  disposition?: string
  qaSignature?: string
  qaUserId?: number
  resultStatus: string
  occurredAt: string | number
  sourceSnapshotHash: string
}

export interface ActiveOrderDossierFileItemVO {
  attachmentId: number
  fileId: number
  fileName: string
  fileUrl?: string
  contentType?: string
  fileSize?: number
  sha256?: string
  operatorId?: number
  operatorName?: string
  operatedAt?: string | number
}

export interface ActiveOrderDossierFileCategoryVO {
  key: string
  label: string
  files: ActiveOrderDossierFileItemVO[]
}

export interface ActiveOrderDossierFilesRespVO {
  activeOrderId: number
  applicationId?: number
  categories: ActiveOrderDossierFileCategoryVO[]
  uploadTasks?: { workTaskId: string; categoryKey: string; label: string }[]
}

export interface ActiveOrderDossierFilesReqVO {
  activeOrderId: number
  applicationId?: number | string
}

export interface ActiveOrderDossierFileUploadReqVO extends ActiveOrderDossierFilesReqVO {
  categoryKey: string
  file: File | Blob
  workTaskId?: number | string
}

export interface ActiveOrderDossierFileDeleteReqVO extends ActiveOrderDossierFilesReqVO {
  categoryKey: string
  attachmentId: number | string
}

export interface TeamLeaderActiveOrderRespVO {
  temporaryFrozen?: boolean
  leaderUserId: number | string
  readBlocked?: boolean
  readBlockReason?: string

  id: number | string
  workOrderId: number
  workOrderCode?: string
  productName?: string
  productCode?: string
  batchCode?: string
  quantity?: number | string
  routeId: number
  routeName: string
  routeVersionId: number
  routeVersionNo: string
  erpFixedQuantitySnapshot?: number | string
  processRemainingQuantities?: TeamLeaderActiveOrderProcessRemainingQuantity[]
  productionCoefficient?: number | string
  reportedProductionProgressPercent?: number | string | null
  productionProgressPercent?: number | string | null
  inspectionProgressPercent?: number | string | null
  formalProductionReviewComplete?: boolean
  releaseApplyBlockReason?: string
  activeStatus: string
  businessStatus?: string
  pendingNonconformanceReviews?: {
    reviewId: string
    reviewCode: string
    qaReviewerUserId: string | null
    qaReviewerName: string | null
  }[]
  joinedAt?: number
  removedAt?: number
  version?: number
  abnormal: boolean
  abnormalReason?: string
  abnormalReportedAt?: number
  releaseApplicationId?: string
  pqcReleaseWorkTaskId?: string
  releaseApplicationStatus?: TeamLeaderActiveOrderReleaseApplicationStatus
  completionWithdrawable?: boolean
  releaseCorrectionReceivable?: boolean
  releaseSourceSnapshotHash?: string
  releaseApplicationVersion?: number
  quantityConflict?: boolean
  hasQuantityConflict?: boolean
  hasParameterAbnormal?: boolean
  quantityConflictProcessCount?: number
  overageQuantity?: number | string
  simulated?: boolean
  simulationStage?: string
  simulationRunId?: string
  stage1GeneratedActiveOrderId?: string | number
  stage1GeneratedWorkOrderCode?: string
}

export interface TeamLeaderActiveOrderCompletionExceptionsRespVO {
  productionBlockers: Array<{ code: string; message: string }>
  lossBlockers?: Array<{ code: string; message: string }>
  simulationLossReviewKey?: string
  orderExceptions: Array<{ code: string; message: string }>
  completedAt?: string | number
  completedBy?: number
}

export interface TeamLeaderActiveOrderReleaseApplyReqVO {
  activeOrderId: number | string
  idempotencyKey: string
  applyRemark?: string
  confirmNoReplenishmentInfo?: boolean
  confirmIncompleteProgress?: boolean
  simulationLossReviewKey?: string
}

export interface TeamLeaderActiveOrderReleaseBlockerRespVO {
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

export interface TeamLeaderActiveOrderReleaseFailureRespVO {
  stage?: string
  currentStatus?: TeamLeaderActiveOrderReleaseApplicationStatus
  blockers: TeamLeaderActiveOrderReleaseBlockerRespVO[]
}

export interface TeamLeaderActiveOrderReleaseApplyRespVO {
  applicationId: string
  requestIdempotencyKey?: string | null
  activeOrderId: string
  workOrderId: string
  workOrderCode?: string | null
  batchCode?: string | null
  routeId: string
  routeVersionId: string
  batchExecutionId: string
  pqcReleaseWorkTaskId: string
  status: TeamLeaderActiveOrderReleaseApplicationStatus
  sourceSnapshotHash: string
  version: number
  appliedAt: string | number
}

export interface TeamDeviceRespVO {
  deviceId: number
  deviceCode: string
  deviceName: string
  deviceStatus: 'ENABLED' | 'REPAIRING' | 'DISABLED'
  enabled: boolean
}

export interface PqcItemEquipmentItemVO {
  itemCode: string
  itemName?: string
  inspectionMethod?: string
  standardText?: string
  samplingPlanText?: string
}

export interface PqcItemEquipmentNumberConfigVO {
  id?: number
  equipmentNumber: string
  enabled?: boolean
  sort?: number
}

export interface PqcItemEquipmentGroupConfigVO {
  id?: number
  equipmentId: number
  equipmentCode?: string
  equipmentName?: string
  enabled?: boolean
  defaultFlag?: boolean
  sort?: number
  equipmentNumbers: PqcItemEquipmentNumberConfigVO[]
}

export interface PqcItemEquipmentConfigVO {
  itemCode: string
  itemName?: string
  equipmentGroups: PqcItemEquipmentGroupConfigVO[]
}

export interface PqcItemEquipmentConfigSaveReqVO {
  itemCode: string
  itemNameSnapshot?: string
  equipmentGroups: PqcItemEquipmentGroupConfigVO[]
}

export interface TeamLeaderActiveOrderTransferTraceRespVO {
  id: number
  activeOrderId: number
  workOrderId: number
  routeId: number
  routeVersionId: number
  sourceType: string
  direction?: string
  transferId?: number
  transferLineId?: number
  transferDetailId?: number
  materialStockId?: number
  batchId?: number
  itemId?: number
  quantity: number | string
  sourceObjectType?: string
  sourceObjectId?: string
  sourceObjectCode?: string
  sourceStatus?: string
  sourceOccurredAt?: number
  idempotencyKey: string
  sourceSnapshotJson?: string
}

export interface TeamLeaderReportAllocationLine {
  allocationId?: number
  activeOrderId: number
  workOrderId?: number
  workOrderCode?: string
  routeProcessId?: number
  processId?: number
  allocatedQuantity: number | string
  allocationMode?: 'FIFO' | 'MANUAL'
  remainingQuantityBeforeAllocation?: number | string
  overageQuantity?: number | string
  needsAdjustment?: boolean
  released?: boolean
  editable?: boolean
}

export interface TeamLeaderReportAllocationSnapshotRespVO {
  eventId?: number
  version?: number
  poolQuantity: number | string
  releasedAllocatedQuantity?: number | string
  editableAllocatedQuantity?: number | string
  totalAllocatedQuantity: number | string
  unallocatedQuantity: number | string
  lines: TeamLeaderReportAllocationLine[]
}

export interface TeamLeaderReportAllocationAuditRespVO {
  id: number
  eventId: number
  allocationVersion: number
  sourceAllocationId?: number
  activeOrderId: number
  workOrderId: number
  routeProcessId: number
  processId: number
  beforeQuantity: number
  afterQuantity: number
  deltaQuantity: number
  actorUserId: number
  adjustmentReason: string
  allocationMode: 'FIFO' | 'MANUAL' | 'SYSTEM'
  changeSource:
    | 'INITIAL_BASELINE'
    | 'FIFO'
    | 'MANUAL'
    | 'ORDER_CHANGE'
    | 'SUBMISSION_REJECTED'
    | 'QUANTITY_CORRECTION'
    | 'REPORT_CORRECTION'
  occurredAt: string
}

export interface TeamLeaderProductionReportApproveReqVO {
  expectedReview: import('@/api/mes/pro/processpool').SubmissionReviewExpectedContext
  eventId: number
  leaderType: TeamLeaderType
  expectedVersion: number
  idempotencyKey?: string
  reviewRemark?: string
  signaturePassword: string
}

const requireReviewSignaturePayload = (
  data: Pick<TeamLeaderSubmissionReviewReqVO, 'signaturePassword'>
) => {
  if (!data.signaturePassword?.trim()) {
    throw new Error('请输入所选签名方式的六位 PIN 码或密码')
  }
}

export const deleteTeamLeaderOrphanSubmission = async (id: number) => {
  return await request.delete({ url: '/mes/pro/process-pool/team-leader/submission/delete-orphan', params: { id } })
}

export const getTeamLeaderSubmissionPage = async (params: TeamLeaderSubmissionPageReqVO) => {
  return await request.get<PageResult<ProcessPoolTimelineEventVO[]>>({
    url: '/mes/pro/process-pool/team-leader/submission/page',
    params,
    ignoreErrorMessage: true
  })
}

export type InternalSubmissionView = 'DETAIL' | 'EMPLOYEE' | 'STEP' | 'EMPLOYEE_STEP' | 'DAY' | 'MONTH'

export interface InternalSubmissionSummary {
  employeeKey?: string
  stepName?: string
  period?: string
  reportCount: number
  outputQuantity: number | string
  lossQuantity: number | string
}

export interface InternalSubmissionOption {
  employeeKey: string
  signerName: string
  stepName: string
}

export interface InternalSubmissionPage extends PageResult<TeamLeaderInternalSubmissionRespVO[]> {
  summary: InternalSubmissionSummary
  groups: InternalSubmissionSummary[]
  options?: InternalSubmissionOption[]
}

export const getTeamLeaderInternalSubmissionPage = async (params: {
  pageNo: number
  pageSize: number
  startDate?: string
  endDate?: string
  employees: string[]
  steps: string[]
  view: InternalSubmissionView
  includeOptions: boolean
}) => {
  return await request.get<InternalSubmissionPage>({
    url: '/mes/pro/process-pool/team-leader/submission/internal-page',
    params,
    ignoreErrorMessage: true
  })
}

export const getTeamLeaderPqcProcessDetail = async (id: number, history: boolean) => {
  const result = await request.get<ProcessPoolTimelineDetailVO>({
    url: '/mes/pro/process-pool/team-leader/submission/pqc-process-detail',
    params: { id, history }
  })
  if (String(result.id) !== String(id) ||
      !result.pqcProcessSubmissions?.some(row => String(row.id) === String(id))) {
    throw new Error('工序详情缺少所选检验记录，请刷新列表后重试')
  }
  return result
}

export const getTeamLeaderSubmissionDetail = async (id: number, leaderType: TeamLeaderType) => {
  return await request.get<ProcessPoolTimelineDetailVO>({
    url: '/mes/pro/process-pool/team-leader/submission/detail',
    params: { id, leaderType }
  })
}

export const closeWrongEmployeeReturn = async (data: {
  eventId: number
  expectedReview: import('@/api/mes/pro/processpool').SubmissionReviewExpectedContext
  signaturePassword: string
}) => {
  requireReviewSignaturePayload(data)
  return await request.post<boolean>({
    url: '/mes/pro/process-pool/team-leader/submission/close-wrong-employee-return',
    data,
    ignoreErrorMessage: true
  })
}

export const reviewTeamLeaderSubmission = async (
  data: TeamLeaderSubmissionReviewReqVO,
  options?: { ignoreErrorMessage?: boolean }
) => {
  requireReviewSignaturePayload(data)
  const reviewId = await request.post<number | string>({
    url: '/mes/pro/process-pool/team-leader/submission/review',
    data,
    ignoreErrorMessage: options?.ignoreErrorMessage
  })
  return requireExactJavaLong(reviewId, '复核回执编号')
}

export interface WorkOrderAbnormalDisposition {
  activeOrderId: string
  workOrderCode: string
  batchCode?: string
  abnormalId: string
  abnormalDescription: string
  reportedAt: string | number
  expectedVersion: string
}

export const getWorkOrderAbnormalDisposition = (activeOrderId: string) =>
  request.get<WorkOrderAbnormalDisposition>({
    url: '/mes/pro/process-pool/team-leader/work-order/abnormal/disposition',
    params: { activeOrderId },
    ignoreErrorMessage: true
  })

export const closeWorkOrderAbnormal = (data: {
  activeOrderId: string
  abnormalId: string
  expectedVersion: string
  closeRemark: string
  signaturePassword: string
}) => request.post<boolean>({
  url: '/mes/pro/process-pool/team-leader/work-order/abnormal/close',
  data,
  ignoreErrorMessage: true
})

export const markAndReportWorkOrderAbnormal = async (data: WorkOrderAbnormalReportReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/work-order/abnormal/report',
    data
  })
}

export const createTeamDefectReason = async (data: TeamDefectReasonSaveReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/defect-reason/create',
    data
  })
}

export const createTeamLeaderLossReason = async (data: TeamLeaderLossReasonSaveReqVO) => {
  void data
  throw new Error('损耗原因已迁移到工艺路线候选版本维护')
}

export const updateTeamLeaderLossReason = async (
  id: number,
  data: TeamLeaderLossReasonUpdateReqVO
) => {
  void id
  void data
  throw new Error('损耗原因已迁移到工艺路线候选版本维护')
}

export const deleteTeamLeaderLossReason = async (id: number) => {
  void id
  throw new Error('损耗原因已迁移到工艺路线候选版本维护')
}

export const getTeamLeaderProcessConfigList = async (
  params: TeamLeaderProcessConfigListReqVO = {}
) => {
  void params
  throw new Error('工序配置已迁移到工艺路线候选版本维护')
}

export const saveTeamLeaderProcessOverageLimit = async (
  data: TeamLeaderProcessOverageLimitSaveReqVO
) => {
  void data
  throw new Error('允许超量比例已迁移到工艺路线候选版本维护')
}

export const getTeamLeaderResponsibleRouteList = async () => {
  return await request.get<TeamLeaderResponsibleRouteRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/responsible-routes'
  })
}

export const getTeamLeaderActiveOrderPage = async (
  params: { pageNo: number; pageSize: number; activeOrderId?: string },
  options: TeamLeaderActiveOrderListRequestOptions = {}
) => {
  return await request.get<PageResult<TeamLeaderActiveOrderRespVO[]>>({
    url: '/mes/pro/process-pool/team-leader/active-order/page',
    params,
    ignoreErrorMessage: options.ignoreErrorMessage,
    isRequestContextCurrent: options.isRequestContextCurrent
  })
}

export const getTeamLeaderActiveOrderList = async (
  options: TeamLeaderActiveOrderListRequestOptions = {}
) => {
  return await request.get<TeamLeaderActiveOrderRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/active-order/list',
    ignoreErrorMessage: options.ignoreErrorMessage,
    isRequestContextCurrent: options.isRequestContextCurrent
  })
}

export const getTeamLeaderVoidedActiveOrderPage = async (
  params: TeamLeaderVoidedActiveOrderPageReqVO
) => {
  return await request.get<PageResult<TeamLeaderActiveOrderRespVO[]>>({
    url: '/mes/pro/process-pool/team-leader/active-order/voided-page',
    params
  })
}

export const getTeamLeaderActiveOrderDetail = async (activeOrderId: number | string, options?: { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<TeamLeaderActiveOrderDetailRespVO>({
    ignoreErrorMessage: options?.ignoreErrorMessage,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    url: '/mes/pro/process-pool/team-leader/active-order/detail',
    params: { activeOrderId }
  })
}

export const getTeamLeaderActiveOrderProductionMaterialLists = async (
  activeOrderId: number | string
) => {
  return await request.get<ErpProductionMaterialListVO[]>({
    url: '/mes/pro/process-pool/team-leader/active-order/production-material-lists',
    params: { activeOrderId },
    ignoreErrorMessage: true
  })
}

export const getActiveOrderDossierFiles = async (params: ActiveOrderDossierFilesReqVO) => {
  return await request.get<ActiveOrderDossierFilesRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/dossier-files',
    params,
    ignoreErrorMessage: true
  })
}

interface ActiveOrderDossierFileUploadApiResp {
  data: ActiveOrderDossierFileItemVO
}

export const uploadActiveOrderDossierFile = async (
  data: ActiveOrderDossierFileUploadReqVO,
  onUploadProgress?: Function
) => {
  const formData = new FormData()
  formData.append('activeOrderId', String(data.activeOrderId))
  if (data.applicationId !== undefined && data.applicationId !== null && String(data.applicationId)) {
    formData.append('applicationId', String(data.applicationId))
  }
  formData.append('categoryKey', data.categoryKey)
  if (data.workTaskId !== undefined) formData.append('workTaskId', String(data.workTaskId))
  formData.append('file', data.file)
  const response = await request.upload<ActiveOrderDossierFileUploadApiResp>({
    url: '/mes/pro/process-pool/team-leader/active-order/dossier-files/upload',
    data: formData,
    timeout: 180000,
    onUploadProgress
  })
  if (!response.data) {
    throw new Error('资料文件上传响应缺少 data，不能确认文件已入账。')
  }
  return response.data
}

export const deleteActiveOrderDossierFile = async (data: ActiveOrderDossierFileDeleteReqVO) => {
  return await request.post<boolean>({
    url: '/mes/pro/process-pool/team-leader/active-order/dossier-files/delete',
    data,
    ignoreErrorMessage: true
  })
}

export const getTeamLeaderActiveOrderCompletionExceptions = async (
  activeOrderId: number | string,
  options?: { isRequestContextCurrent?: () => boolean }
) => {
  const result = await request.get<TeamLeaderActiveOrderCompletionExceptionsRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/completion-exceptions',
    params: { activeOrderId },
    isRequestContextCurrent: options?.isRequestContextCurrent,
    ignoreErrorMessage: true
  })
  if (
    !Array.isArray(result?.orderExceptions) ||
    result.orderExceptions.some(item =>
      typeof item?.code !== 'string' || !item.code.trim() ||
      typeof item.message !== 'string' || !item.message.trim()
    )
  ) {
    throw new Error('完工异常清单缺失或格式错误')
  }
  if (!Array.isArray(result.productionBlockers) || result.productionBlockers.some(item =>
    typeof item?.code !== 'string' || !item.code.trim() || typeof item.message !== 'string' || !item.message.trim()
  )) throw new Error('生产完工阻断清单缺失或格式错误，请重新预览')
  if (result.lossBlockers != null && (!Array.isArray(result.lossBlockers) || result.lossBlockers.some(item =>
    typeof item?.code !== 'string' || !item.code.trim() || typeof item.message !== 'string' || !item.message.trim()
  ))) throw new Error('损耗来源检查结果格式错误')
  const simulationWarning = result.orderExceptions.some(item => item.code === 'STAGE1_SIMULATION_ZERO_REVIEW')
  if (result.completedAt == null && result.completedBy == null && (
    simulationWarning !== (result.simulationLossReviewKey != null) ||
    (simulationWarning && (typeof result.simulationLossReviewKey !== 'string' || !/^[a-f0-9]{64}$/.test(result.simulationLossReviewKey)))
  )) throw new Error('模拟损耗核对信息不完整，请刷新后重新预览')
  return result
}

export const applyTeamLeaderActiveOrderRelease = async (
  data: TeamLeaderActiveOrderReleaseApplyReqVO,
  options?: { isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }
) => {
  return await request.post<TeamLeaderActiveOrderReleaseApplyRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/release/apply',
    data,
    timeout: 180000,
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    ignoreErrorMessage: true
  })
}

export const withdrawTeamLeaderActiveOrderRelease = (
  data: { activeOrderId: string; applicationId: string; expectedVersion: number },
  options: { isRequestContextCurrent: () => boolean; isSuccessReceiptContextCurrent: () => boolean }
) => request.post<boolean>({
  url: '/mes/pro/process-pool/team-leader/active-order/release/withdraw',
  data,
  ...options,
  ignoreErrorMessage: true
})

export const getTeamLeaderActiveOrderRelease = async (activeOrderId: number | string, options?: { isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
  return await request.get<TeamLeaderActiveOrderReleaseApplyRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/release/get',
    params: { activeOrderId },
    isRequestContextCurrent: options?.isRequestContextCurrent,
    isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent,
    ignoreErrorMessage: true
  })
}

export const getTeamLeaderActiveOrderTransferTrace = async (activeOrderId: number) => {
  return await request.get<TeamLeaderActiveOrderTransferTraceRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/active-order/transfer-trace',
    params: { activeOrderId }
  })
}

export const searchTeamLeaderActiveOrderCandidates = async (keyword: string) => {
  return await request.get<TeamLeaderActiveOrderCandidateRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/active-order/candidates',
    ignoreErrorMessage: true,
    params: { keyword }
  })
}

export const syncTeamLeaderProductionOrder = async (code: string) => {
  return await request.post<{ code: string; syncedCount: number }>({
    url: '/mes/erp-code-sync/production-order',
    data: { code },
    timeout: 180000,
    ignoreErrorMessage: true,
    skipAuthRefreshReplay: true
  })
}

export const addTeamLeaderActiveOrder = async (
  data: TeamLeaderActiveOrderAddReqVO,
  options?: { ignoreErrorMessage?: boolean }
) => {
  return await request.post<TeamLeaderActiveOrderAddRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/add',
    data,
    ignoreErrorMessage: options?.ignoreErrorMessage
  })
}

export const moveTeamLeaderActiveOrder = async (data: TeamLeaderActiveOrderMoveReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/active-order/move',
    data
  })
}

export interface ActiveOrderUpdateScope {
  activeOrderId: string
  expectedVersion: number
  route: boolean
  qa: boolean
  materialSelections: Record<string, string>
}

export interface ActiveOrderUpdatePreview {
  routeFrom: string
  routeTo: string
  qaFrom: string
  qaTo: string
  materialChoices: { key: string; label: string; options: Record<string, string> }[]
  changes: { subject: string; action: string; impact: string }[]
  previewHash: string | null
}

export const previewActiveOrderUpdate = (data: ActiveOrderUpdateScope) =>
  request.post<ActiveOrderUpdatePreview>({
    url: '/mes/pro/process-pool/team-leader/active-order/update/preview',
    data,
    ignoreErrorMessage: true
  })

export const updateActiveOrder = (
  data: ActiveOrderUpdateScope & { previewHash: string; reason: string; confirmed: true }
) => request.post<boolean>({
  url: '/mes/pro/process-pool/team-leader/active-order/update',
  data,
  ignoreErrorMessage: true
})

export const recalculateTeamLeaderOutputRules = async (activeOrderId: string, expectedVersion: number) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/active-order/recalculate-output-rules',
    params: { activeOrderId, expectedVersion },
    ignoreErrorMessage: true
  })
}

export const removeTeamLeaderActiveOrder = async (data: TeamLeaderActiveOrderRemoveReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/active-order/remove',
    data
  })
}

export const previewTeamLeaderActiveOrderRebuild = async (activeOrderId: number) => {
  return await request.get<TeamLeaderActiveOrderRebuildPreviewRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/rebuild/preview',
    params: { activeOrderId },
    ignoreErrorMessage: true
  })
}

export const rebuildTeamLeaderActiveOrder = async (
  data: TeamLeaderActiveOrderRebuildReqVO
) => {
  return await request.post<TeamLeaderActiveOrderRebuildResultRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/rebuild',
    data,
    ignoreErrorMessage: true
  })
}

export const previewTeamLeaderActiveOrderVersionUpgrade = async (activeOrderId: number) => {
  return await request.get<TeamLeaderActiveOrderVersionUpgradePreviewRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/version-upgrade/preview',
    params: { activeOrderId },
    ignoreErrorMessage: true
  })
}

export const submitTeamLeaderActiveOrderVersionUpgrade = async (
  data: TeamLeaderActiveOrderVersionUpgradeSubmitReqVO
) => {
  return await request.post<TeamLeaderActiveOrderVersionUpgradeSubmitRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/version-upgrade/submit',
    data,
    ignoreErrorMessage: true
  })
}

export const simulateTeamLeaderActiveOrderCompletion = async (
  data: TeamLeaderActiveOrderSimulationReqVO
) => {
  return await request.post<TeamLeaderActiveOrderSimulationRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulate-completion',
    data,
    ignoreErrorMessage: true
  })
}

export const simulateStage2_5BackfillBatchExecution = async (
  data: Stage2_5BackfillBatchExecutionSimulationReqVO
) => {
  return await request.post<Stage2_5BackfillBatchExecutionSimulationRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/stage2-5',
    data,
    timeout: 180000,
    ignoreErrorMessage: true
  })
}

export const simulateStage6IdiData = async (data: Stage6IdiSimulationReqVO) => {
  return await request.post<Stage6IdiSimulationRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/stage6-idpr',
    data,
    ignoreErrorMessage: true
  })
}

export const simulateStage1ActiveOrderCompletion = async (
  data: Stage1ActiveOrderCompleteSimulationReqVO
) => {
  return await request.post<Stage1ActiveOrderCompleteSimulationRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/stage1',
    data,
    timeout: STAGE1_SIMULATION_REQUEST_TIMEOUT,
    ignoreErrorMessage: true
  })
}

export const copyLatestTeamLeaderSimulationActiveOrder = async (
  data: TeamLeaderActiveOrderSimulationCopyReqVO
) => {
  return await request.post<TeamLeaderActiveOrderSimulationCopyRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/copy-latest',
    data,
    ignoreErrorMessage: true
  })
}

export const cleanupLatestTeamLeaderSimulationActiveOrder = async (activeOrderId: number) => {
  return await request.post<boolean>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/copy-latest/cleanup',
    data: { activeOrderId },
    ignoreErrorMessage: true
  })
}

export const pushGeneratedTeamLeaderActiveOrderRelease = async (
  data: TeamLeaderActiveOrderReleaseApplyReqVO
) => {
  return await request.post<TeamLeaderActiveOrderReleaseApplyRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/release/push-generated',
    data,
    ignoreErrorMessage: true
  })
}

export interface TeamLeaderTestDataRespVO {
  workOrderCode: string
  productionMaterialListNo: string
  documents: Array<{ name: string; createdCount: number; deletedCount: number; skippedCount: number; repairedCount: number; preservedReferenceCount: number }>
}

export const prepareFixedTestOrderData = async () => {
  return await request.post<TeamLeaderTestDataRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/test-data',
    timeout: 150000,
    ignoreErrorMessage: true
  })
}

export const prepareSecondFixedTestOrderData = async () => {
  return await request.post<TeamLeaderTestDataRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/test-data-2',
    timeout: 150000,
    ignoreErrorMessage: true
  })
}

export const resetFixedSimulationActiveOrder = async () => {
  return await request.post<TeamLeaderActiveOrderTestResetRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/simulation/test-reset',
    // Formal writes may exceed the default 30s; do not retry automatically.
    timeout: 150000,
    ignoreErrorMessage: true
  })
}

export const previewTeamLeaderDataCleanup = async () => {
  return await request.get<TeamLeaderDataCleanupPreviewRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/data-cleanup/preview',
    ignoreErrorMessage: true
  })
}

export const executeTeamLeaderDataCleanup = async (data: {
  orderIds: Array<number | string>
  orderVersions: number[]
  confirm: boolean
}) => {
  return await request.post<TeamLeaderDataCleanupResultRespVO>({
    url: '/mes/pro/process-pool/team-leader/active-order/data-cleanup/execute',
    data,
    ignoreErrorMessage: true
  })
}

export const getProductionPersonnelList = async (params?: TeamProductionPersonnelListReqVO) => {
  return await request.get<TeamProductionEmployeeRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/list',
    params
  })
}

export const deleteTeamProductionEmployee = async (employeeProfileId: number) => {
  return await request.delete<boolean>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/delete',
    params: { employeeProfileId }
  })
}

export const getPqcPersonnelList = async (params?: TeamPqcPersonnelListReqVO) => {
  return await request.get<TeamPqcPersonnelRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/pqc-personnel/list',
    params
  })
}

export const searchPqcFormalEmployeeCandidates = async (keyword: string) => {
  return await request.get<TeamFormalEmployeeCandidateRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/pqc-personnel/formal-candidates',
    params: { keyword }
  })
}

export const linkPqcFormalEmployee = async (data: TeamPqcPersonnelLinkReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/pqc-personnel/formal/link',
    data
  })
}

export const updatePqcPersonnelStatus = async (data: TeamPqcPersonnelStatusUpdateReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/pqc-personnel/status/update',
    data
  })
}

export const searchTeamFormalEmployeeCandidates = async (keyword: string) => {
  return await request.get<TeamFormalEmployeeCandidateRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/formal-candidates',
    params: { keyword }
  })
}

export const createTemporaryTeamEmployee = async (data: TeamTemporaryEmployeeCreateReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/temporary/create',
    data
  })
}

export const linkFormalTeamEmployee = async (data: TeamFormalEmployeeLinkReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/formal/link',
    data
  })
}

export const updateTeamEmployeeDisplayName = async (data: TeamEmployeeDisplayNameUpdateReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/display-name/update',
    data
  })
}

export const updateTeamEmployeeStatus = async (data: TeamEmployeeStatusUpdateReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/status/update',
    data
  })
}

export const resetTemporaryTeamEmployeeSignaturePin = async (data: {
  employeeProfileId: number
  signaturePin: string
}) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/temp-signature-pin/reset',
    data
  })
}

export const resetTemporaryTeamEmployeeSignaturePassword = async (
  data: TeamTemporarySignaturePasswordResetReqVO
) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/temp-signature-password/reset',
    data
  })
}

export const getTeamEmployeeAuditList = async (params?: { employeeProfileId?: number }) => {
  return await request.get<TeamEmployeeAuditRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/audit/list',
    params
  })
}

export const createTeamEmployeeProfile = async (data: TeamEmployeeProfileSaveReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/employee-profile/create',
    data
  })
}

export const createTeamDevice = async (data: TeamDeviceSaveReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/team-device/create',
    data
  })
}

export const getTeamDeviceList = async (enabled?: boolean) => {
  return await request.get<TeamDeviceRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/team-device/list',
    params: { enabled }
  })
}

export const getPqcItemEquipmentItems = async () => {
  return await request.get<PqcItemEquipmentItemVO[]>({
    url: '/mes/pqc/item-equipment/items'
  })
}

export const getPqcItemEquipmentConfig = async (itemCode: string) => {
  return await request.get<PqcItemEquipmentConfigVO>({
    url: '/mes/pqc/item-equipment/config',
    params: { itemCode }
  })
}

export const savePqcItemEquipmentConfig = async (data: PqcItemEquipmentConfigSaveReqVO) => {
  return await request.post<PqcItemEquipmentConfigVO>({
    url: '/mes/pqc/item-equipment/config',
    data
  })
}

export const updateTeamDeviceStatus = async (data: TeamDeviceStatusUpdateReqVO) => {
  return await request.put<boolean>({
    url: '/mes/pro/process-pool/team-leader/team-device/status/update',
    data
  })
}

export const saveTeamProcessConfigDeviceBinding = async (
  data: TeamProcessDeviceBindingSaveReqVO
) => {
  void data
  throw new Error('设备映射已迁移到工艺路线候选版本维护')
}

export const saveTeamProcessConfigDeviceParameterRule = async (
  data: TeamDeviceParameterRuleSaveReqVO
) => {
  void data
  throw new Error('设备参数标准已迁移到工艺路线候选版本维护')
}

export const saveTeamProcessDefectReason = async (data: TeamProcessDefectReasonSaveReqVO) => {
  return await request.post<number>({
    url: '/mes/pro/process-pool/team-leader/process-defect-reason/save',
    data
  })
}

export const approveTeamLeaderProductionReport = async (
  data: TeamLeaderProductionReportApproveReqVO
) => {
  requireReviewSignaturePayload(data)
  const approved = await request.post<boolean>({
    url: '/mes/pro/process-pool/team-leader/submission/approve',
    data,
    ignoreErrorMessage: true
  })
  if (approved !== true) throw new Error('未收到有效的生产报工批准回执，请刷新核对')
  return approved
}

export const getCurrentTeamLeaderReportAllocation = async (
  eventId: number,
  leaderType: TeamLeaderType
) => {
  return await request.get<TeamLeaderReportAllocationSnapshotRespVO>({
    url: '/mes/pro/process-pool/team-leader/submission/allocation/current',
    params: { eventId, leaderType }
  })
}

export const getTeamLeaderReportAllocationAudit = async (
  eventId: number,
  leaderType: TeamLeaderType
) => {
  return await request.get<TeamLeaderReportAllocationAuditRespVO[]>({
    url: '/mes/pro/process-pool/team-leader/submission/allocation/audit',
    params: { eventId, leaderType }
  })
}

export const getReviewDossierFiles = async (reviewId: number | string): Promise<ActiveOrderDossierFilesRespVO> => request.get({ url: '/mes/pro/process-pool/team-leader/active-order/dossier-files/ncr-review', params: { reviewId } })
