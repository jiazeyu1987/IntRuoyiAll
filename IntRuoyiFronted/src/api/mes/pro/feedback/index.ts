import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import request from '@/config/axios'
import type { SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import type { OwnReturnDetail } from '../processpool/frontlineReturnCorrection'
import { restoreReturnedPqcProcesses } from './pqcReturnedSubmission'
import type { DeviceParameterValueType } from '@/api/mes/pro/processpool/teamLeader'
import {
  projectFrontlinePqcProcesses,
  type FrontlinePqcProcessResponseVO
} from './pqcProjection'
import type {
  EdhrBatchArchiveVisibility,
  EdhrBatchExecutionTaskRespVO,
  EdhrBatchFormSlotType,
  EdhrBatchOwnerRoleKey,
  EdhrBatchRequiredPolicy,
  EdhrRecordCategory,
  EdhrRouteId,
  EdhrValidationProfile
} from '../edhr/batchExecution'

export type EdhrExecutionFormSlotType = EdhrBatchFormSlotType
export type EdhrExecutionRequiredPolicy = EdhrBatchRequiredPolicy
export type EdhrExecutionOwnerRoleKey = EdhrBatchOwnerRoleKey
export type EdhrExecutionArchiveVisibility = EdhrBatchArchiveVisibility

// MES 生产报工 VO
export interface ProFeedbackVO {
  id: number // 编号
  code: string // 报工单编号
  type: number // 报工类型
  channel: string // 报工途径
  feedbackTime: Date // 报工时间
  excelProductCode?: string
  excelProductName?: string
  excelProcessCode?: string
  excelProcessName?: string
  excelDepartment?: string
  excelEmployeeNo?: string
  excelEmployeeName?: string
  excelSectionLeader?: string
  excelFeedbackTime?: string | number | Date
  workstationId: number // 工作站编号
  workstationCode: string // 工作站编码
  workstationName: string // 工作站名称
  routeId: number // 工艺路线编号
  routeCode: string // 工艺路线编码
  processId: number // 工序编号
  processCode: string // 工序编码
  processName: string // 工序名称
  checkFlag: boolean // 是否需要检验
  workOrderId: number // 生产订单编号
  workOrderCode: string // 工单编码
  workOrderName: string // 工单名称
  batchCode?: string // 批次号
  taskId: number // 生产任务编号
  taskCode: string // 任务编码
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  itemId: number // 产品物料编号
  itemCode: string // 物料编码
  itemName: string // 物料名称
  itemSpecification: string // 规格型号
  unitMeasureId: number // 单位编号
  unitMeasureName: string // 单位名称
  expireDate: Date // 过期日期
  scheduledQuantity: number // 排产数量
  feedbackQuantity: number // 本次报工数量
  qualifiedQuantity: number // 合格品数量
  unqualifiedQuantity: number // 不良品数量
  uncheckQuantity: number // 待检测数量
  laborScrapQuantity: number // 工废数量
  materialScrapQuantity: number // 料废数量
  otherScrapQuantity: number // 其他废品数量
  lossReasonNameSnapshot?: string
  feedbackUserId: number // 报工用户编号
  feedbackUserNickname: string // 报工人昵称
  approveUserId: number // 审核用户编号
  approveUserNickname: string // 审核人昵称
  status: number // 状态
  remark: string // 备注
  sourceImportRecordId?: number
  sourceImportFileName?: string
  sourceImportSheetName?: string
  sourceImportRowNo?: number
  sourceImportAttributionTime?: string | number | Date
  approvalImpactText?: string
}

export interface ProFrontlineLossDetailReqVO {
  reasonId: number | string
  reasonCode?: string
  reasonName?: string
  quantity: number
}

export interface ProFrontlineSelectedDeviceReqVO {
  deviceId: number | string
  deviceCode?: string
  deviceName?: string
  inMeteringValidityPeriod?: boolean
}

export type ProFrontlineParameterStatus = 'NORMAL' | 'BELOW_LOWER' | 'ABOVE_UPPER' | 'OUT_OF_RANGE'
export type FrontlinePqcInspectionRuleKey = 'FIRST' | 'PATROL' | 'FINAL'
export type FrontlinePqcResultType = 'BOOLEAN' | 'NUMERIC' | 'TEXT'
export type FrontlinePqcTaskStatus = 'PENDING' | 'SUBMITTED' | 'CONFIRMED' | 'CANCELLED'
export type FrontlinePqcTaskSummaryState =
  | 'NOT_CREATED'
  | 'PENDING'
  | 'SUBMITTED'
  | 'CONFIRMED'
  | 'CANCELLED'
  | 'MIXED'
export type FrontlinePqcInspectionType = 'FIRST' | 'PATROL' | 'FINAL'
export type FrontlinePqcRegulationSourceType = 'PRODUCT_QA' | 'COMMON_PACKAGING'

export interface ProFrontlineDeviceParameterReadingReqVO {
  deviceId?: number | string
  deviceCode?: string
  deviceName?: string
  parameterCode?: string
  parameterName?: string
  unit?: string
  value?: number
  textValue?: string
  lowerLimit?: number | string
  upperLimit?: number | string
  parameterStatus?: ProFrontlineParameterStatus
}

export interface ProFrontlineFeedbackPayloadReqVO {
  code?: string
  type?: number
  workstationId: number
  routeId: number
  processId: number
  workOrderId?: number
  taskId?: number
  activeOrderProcessSnapshotId?: number
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  itemId?: number
  expireDate?: string | number | Date
  scheduledQuantity?: number
  outputQuantity: number
  lossQuantity: number
  laborScrapQuantity?: number
  materialScrapQuantity?: number
  otherScrapQuantity?: number
  lossReasonId?: number
  lossDetails?: ProFrontlineLossDetailReqVO[]
  selectedDevices?: ProFrontlineSelectedDeviceReqVO[]
  deviceParameterReadings?: ProFrontlineDeviceParameterReadingReqVO[]
  approveUserId: number
  remark?: string
}

export interface ProFrontlineFeedbackMaterialReqVO {
  materialId: number
  materialCode?: string
  materialName?: string
  materialSpecification?: string
  outputQuantity: number
  lossQuantity: number
  lossDetails?: ProFrontlineLossDetailReqVO[]
  selectedDevices?: ProFrontlineSelectedDeviceReqVO[]
  deviceParameterReadings?: ProFrontlineDeviceParameterReadingReqVO[]
}

export interface ProFrontlineRecordbookPayloadReqVO {
  recordbookId: number
  entryTitle: string
  entryContent: Record<string, unknown>
  equipmentParameters: Record<string, unknown>
  tagCodes?: string[]
  idempotencyKey: string
  remark?: string
}

export interface ProFrontlineProcessPoolContextReqVO {
  activeOrderId: number
  workOrderId?: number
  taskId?: number
  routeId: number
  routeProcessId: number
  processId: number
  workstationId: number
  deviceId?: number | string
  deviceAccountUserId: number
  templateType: string
}

export interface ProFrontlineFeedbackSubmitReqVO {
  internalProcessSequence?: number
  quantityDraftId?: number
  materialDetails: ProFrontlineFeedbackMaterialReqVO[]
  feedbackPayload: ProFrontlineFeedbackPayloadReqVO
  recordbookPayload?: ProFrontlineRecordbookPayloadReqVO
  processPoolContext: ProFrontlineProcessPoolContextReqVO
  processPoolSubmissionIdempotencyKey: string
  actualEmployeeId: number
  signatureId?: number
  signatureEmployeeId: number
  signatureIdentityDomain: 'SYSTEM_USER' | 'MES_EMPLOYEE_PROFILE'
  signaturePassword: string
  frontlineSessionSnapshotId: string
  frontlineSessionSnapshotHash: string
  rawPayload: Record<string, unknown>
}

export interface ProFrontlineFeedbackSubmitRespVO {
  submissionStatus: 'SUBMITTED' | 'QUANTITY_BLOCKED'
  quantityDraftId?: number
  quantityBlockMessage?: string
  quantityWarningMessage?: string
  feedbackId: number
  recordbookEntryId?: number
  recordbookEventId?: number
  processPoolEventId: number
  parameterAuditStatus: 'RESOLVED' | 'UNRESOLVED'
  parameterAuditTotalCount: number
  parameterAuditResolvedCount: number
  parameterAuditUnresolvedCount: number
  auditItems: ProFrontlineParameterAuditItemVO[]
}

export interface ProFrontlineParameterAuditItemVO extends DeviceParameterRanges {
  readingIndex: number
  materialId?: number
  materialName?: string
  deviceId?: number | string
  parameterCode?: string
  parameterName?: string
  unit?: string
  value?: number
  textValue?: string
  lowerLimit?: number
  upperLimit?: number
  parameterStatus?: ProFrontlineParameterStatus
  resolutionStatus: 'RESOLVED' | 'UNRESOLVED'
  reasonCode?: string
  snapshotSource: 'FROZEN' | 'MISSING_LEGACY' | 'CURRENT_ROUTE_PROCESS_AT_SUBMIT'
}

export interface FrontlineProductionProgress {
  routeProcessId: number
  processName: string
  submittedQuantity: number
  targetQuantity: number
  totalLossQuantity: number
}

export interface FrontlineDeviceRouteProcessVO {
  activeOrderId?: number
  routeVersionId: number
  routeId: number
  routeCode?: string
  routeName?: string
  routeProcessId: number
  processId: number
  processCode?: string
  processName?: string
  sort?: number
  deviceId?: number | string | null
  deviceCode?: string
  deviceName?: string
  workstationId?: number | null
  workstationCode?: string
  workstationName?: string
  submittedQuantity: number
  lastSubmittedQuantity?: number | null
  totalLossQuantity: number
  outputSubmittedQuantities: Record<string, number>
  lastOutputQuantities: Record<string, number>
  reportAnyOutput: boolean
  targetQuantity?: number
  lossCoefficient?: number
  productionSubmitCandidates?: FrontlinePqcProductionSubmitCandidateVO[]
}

export interface FrontlineProcessSopVO {
  processId: number
  fileUrl?: string | null
}

export interface FrontlinePqcInspectionTypeRuleVO {
  key: FrontlinePqcInspectionRuleKey
  inspectionType: FrontlinePqcInspectionType
  label: string
  roundLabel: string
  required: boolean
  fixedQuantity?: number
  notApplicableReason?: string
  taskRule: string
  releaseGate: string
}

export interface FrontlinePqcTaskSummaryVO {
  state: FrontlinePqcTaskSummaryState
  totalCount: number
  pendingCount: number
  submittedCount: number
  confirmedCount: number
  cancelledCount: number
}

export interface FrontlinePqcProcessVO {
  internalReportingEnabled?: boolean
  productionDays?: { date: string; quantity: number; evidence: string }[]
  productionProblem?: string
  batchRangeName?: string
  routeId: number
  routeCode?: string
  routeName?: string
  dccProjectCodeId: number
  regulationId: number
  regulationCode?: string
  regulationName?: string
  regulationSourceType?: FrontlinePqcRegulationSourceType
  regulationVersionId: number
  qaProcessId: number
  qaProcessCode: string
  qaProcessName: string
  qaProcessSort: number
  activeOrderId: number
  finalInspectionApplicable?: boolean
  inspectionTypeRules: FrontlinePqcInspectionTypeRuleVO[]
  inspectionItems: FrontlinePqcInspectionItemVO[]
  taskSummary: FrontlinePqcTaskSummaryVO
  pqcTaskOptions: FrontlinePqcTaskOptionVO[]
  productionSubmitCandidates: FrontlinePqcProductionSubmitCandidateVO[]
}

export interface FrontlinePqcReviewHistoryVO {
  reviewId: number
  eventId: number
  reviewStatus: 'APPROVED' | 'REJECTED'
  reviewRemark?: string
  reviewedAt: string | number
  reviewerUserId: number
  reviewerName?: string
  reviewSignatureName: string
  reviewSignedAt: string | number
  reviewBusinessOccurredAt?: string | number | null
  reviewRound: number
  revisionId?: number
}

export interface PqcDailyInspectionRequest {
  activeOrderId: number
  sourceTaskId: number
  sourceDate: string
  expectedDailyQuantity?: number | null
  productionDate: string
  quantity: number
  add: boolean
  initialDate?: string
  initialQuantity?: number
}

export interface FrontlinePqcTaskOptionVO {
  dailyProductionQuantity?: number | null
  productionTimeWarning?: boolean
  productionNotice?: string
  inspectionGroupNo: number
  pqcTaskId: number
  routeProcessId?: number | null
  processId?: number | null
  productionProcessName: string | null
  regulationVersionId: number
  qaProcessId: number
  qaItemCode?: string | null
  inspectionRuleKey: FrontlinePqcInspectionRuleKey
  taskStatus: FrontlinePqcTaskStatus
  cancelReason?: string
  submittedEventId?: number
  submittedContentHash?: string
  reviewHistory?: FrontlinePqcReviewHistoryVO[]
  currentReviewStatus?: 'PENDING' | 'APPROVED' | 'REJECTED'
  returnedSubmission?: OwnReturnDetail
  inspectionTotal?: number
  reportedDailyQuantity?: number
  productionEvidence?: string
  quantitySourceEventId?: number
  submittedDate?: string
  submittedByName?: string
  submittedById?: number
  submittedAt?: string | number
  businessOccurredAt?: string | null
  signedAt?: string | number
  submittedInspection?: {
    actualInspectionQuantity: number
    scrapQuantity: number
    items: { itemCode: string; selectedEquipmentNumber?: string; sampleValues: string[] }[]
  }
  draftInspectionItemQuantities?: Record<string, number>
  finalInspectionApplicable?: boolean
  inspectionType: FrontlinePqcInspectionType
  businessDate: string
  shiftCode: string
  roundNo: number
  createTime: string | number
  plannedInspectionQuantity: number
  ruleSort: number
  inspectionTypeRule: FrontlinePqcInspectionTypeRuleVO
  inspectionItems: FrontlinePqcInspectionItemVO[]
}

export interface FrontlinePqcProductionSubmitCandidateVO {
  eventId: number
  serverSubmitTime: string | number
  activeOrderId: number
  routeProcessId: number
  processId: number
}

export interface FrontlinePqcEquipmentOptionVO {
  equipmentId: number
  equipmentCode?: string
  equipmentName?: string
  equipmentNumber: string
  defaultFlag?: boolean
  sort?: number
  parameters?: FrontlinePqcDeviceParameterVO[]
}

export interface FrontlinePqcDeviceParameterVO {
  parameterCode: string
  parameterName?: string
  unit?: string
  lowerLimit?: number | string
  upperLimit?: number | string
  defaultValue?: number | string
  valueType?: string
  standardText?: string
  optionValues?: string[]
  defaultText?: string
  decimalScale?: number
}

export interface FrontlinePqcInspectionItemVO {
  samplingEvidence?: { standard: string; totalQuantity: number; inspectionLevel: string;
    aql: number; sampleCode?: string; nominalSampleSize?: number; adjustedSampleCode?: string;
    adjustedSampleSize?: number; aqlArrow: 'UP' | 'DOWN' | 'NONE';
    inspectionQuantity: number; fullInspection: boolean }
  plannedInspectionQuantity?: number
  itemSort: number
  itemCode: string
  itemName: string
  inspectionMethod: string
  standardText: string
  inspectionTool: string | null
  samplingPlanText: string | null
  resultType: FrontlinePqcResultType
  standardLowerLimit?: number | string
  standardUpperLimit?: number | string
  standardUnit?: string
  standardPrecision?: number
  equipmentRequired?: boolean
  equipmentOptions?: FrontlinePqcEquipmentOptionVO[]
  applicableInspectionTypes: FrontlinePqcInspectionType[]
  firstInspectionQuantity?: number
  finalInspectionQuantity?: number
  inspectionLevel?: string
  aql?: number | string
  critical: boolean
  failureRule?: string
  sourceNote?: string
  sourceOriginalPage?: number
  sourceOriginalItem?: string
  sourceOriginalExcerpt?: string
  sourceOriginalMethod?: string
  lastSelectedEquipmentId?: number
  lastSelectedEquipmentNumber?: string
}

export interface FrontlineActiveOrderVO {
  reworkReviewId?: number
  reworkReviewCode?: string
  reworkSourceActiveOrderId?: number
  productionProgressPercent?: number | null
  inspectionProgressPercent?: number | null
  readBlocked?: boolean
  readBlockReason?: string

  activeOrderId: number
  routeVersionId: number
  workOrderId: number
  workOrderCode?: string
  workOrderName?: string
  dccProjectCode: string | null
  productSpecification: string | null
  productId: number | string
  productCode?: string
  productName: string
  batchCode?: string
  quantity: number
  routeId: number
  routeCode?: string
  routeName?: string
  latestSubmitTime?: string
}

export interface FrontlineEmployeeCandidateVO {
  userId: number
  username?: string
  nickname?: string
  employeeProfileId?: number
  systemUserId?: number
  employeeCode?: string
  employeeName?: string
  displayName?: string
  employeeType?: string
}

export interface FrontlineTemplateVO {
  templateNo: string
  templateType?: string
  routeProcessId: number
  processId: number
  actualEmployeeId: number
}

export interface FrontlinePqcTemplateVO {
  templateNo: string
  templateType?: string
  qaProcessId: number
  actualEmployeeId: number
}

export interface FrontlineSwitchActualEmployeeReqVO {
  identityDomain: 'SYSTEM_USER' | 'MES_EMPLOYEE_PROFILE'
  activeOrderId: number
  routeId: number
  routeProcessId: number
  processId: number
  actualEmployeeId: number
}

export interface FrontlinePqcSwitchActualEmployeeReqVO {
  activeOrderId: number
  regulationVersionId: number
  qaProcessId: number
  pqcTaskId: number
  actualEmployeeId: number
}

export interface FrontlinePqcItemResultSubmitReqVO {
  itemCode: string
  selectedEquipmentId?: number
  selectedEquipmentNumber?: string
  sampleValues: string[]
}

export interface FrontlinePqcInspectionSubmitReqVO {
  inspectionTotal?: number
  reportedDailyQuantity?: number
  productionEvidence?: string
  quantitySourceEventId?: number
  activeOrderId: number
  pqcTaskId: number
  regulationVersionId: number
  qaProcessId: number
  actualEmployeeId: number
  workOrderId?: number
  routeId?: number
  inspectionType?: string
  businessDate?: string
  shiftCode?: string
  roundNo?: number
  actualInspectionQuantity: number
  scrapQuantity: number
  signaturePassword: string
  itemResults?: FrontlinePqcItemResultSubmitReqVO[]
  rawPayload?: Record<string, unknown>
  clientSubmitTime?: string
}

export interface FrontlinePqcInspectionSubmitRespVO {
  pqcTaskId: number
  pqcEventId: number
  pqcRecordId: number
  signatureId: number
  inspectionResult: 'SUCCESS' | 'FAILURE'
  serverSubmitTime: string | number
}

export interface FrontlineSwitchActualEmployeeRespVO {
  identityDomain: 'SYSTEM_USER' | 'MES_EMPLOYEE_PROFILE'
  loginUserId: number
  actualEmployeeId: number
  routeId: number
  routeProcessId: number
  processId: number
  extraVerificationRequired: boolean
  template: FrontlineTemplateVO
}

export interface FrontlinePqcSwitchActualEmployeeRespVO {
  loginUserId: number
  actualEmployeeId: number
  routeId: number
  dccProjectCodeId: number
  regulationVersionId: number
  qaProcessId: number
  extraVerificationRequired: boolean
  template: FrontlinePqcTemplateVO
}

export interface FrontlineRuntimeEmployeeVO {
  employeeProfileId: number
  systemUserId?: number
  employeeCode?: string
  employeeName?: string
  displayName?: string
  employeeType?: string
}

export interface FrontlineRuntimeDeviceParameterVO extends DeviceParameterRanges {
  parameterCode: string
  parameterName?: string
  unit?: string
  standardText: string
  lowerLimit?: number | string | null
  upperLimit?: number | string | null
  defaultValue?: number | string | null
  valueType?: DeviceParameterValueType
  optionValues?: string[]
  defaultText?: string | null
  decimalScale?: number | null
}

export interface FrontlineRuntimeDeviceVO {
  deviceId: number | string
  deviceCode?: string
  deviceName?: string
  deviceStatus?: string
  deviceGroupKey: string
  selectionMode: 'SINGLE' | 'MULTIPLE'
  parameters: FrontlineRuntimeDeviceParameterVO[]
}

export interface FrontlineRuntimeDefectReasonVO {
  reasonId: number | string
  reasonType?: string
  reasonCode: string
  reasonName: string
}

export interface FrontlineRuntimeMaterialVO {
  unitName?: string
  balanceClass?: string
  materialId: number
  materialCode: string
  materialName: string
  materialSpecification?: string
  bomQuantity?: number | null
  batchCodes: string[]
  materialRole: 'INPUT' | 'OUTPUT'
  quantityFactor?: number | null
  plannedQuantity?: number | null
  requestedQuantity?: number | null
  actualQuantity?: number | null
  baseActualQuantity?: number | null
  sourcePickListIds?: number[]
  sourcePickListItemIds?: number[]
  sourceSnapshotHash?: string
}

export interface FrontlineProductionSubmitContextVO {
  workOrderId?: number
  workOrderCode?: string
  workOrderName?: string
  taskId?: number
  routeId: number
  routeProcessId: number
  processId: number
  workstationId: number
  itemId?: number
  approveUserId: number
  recordbookId?: number
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  scheduledQuantity?: number
  expireDate?: string | number | Date
  activeOrderProcessSnapshotId?: number
  parameterSnapshotSha256?: string
  parameterSnapshotState: 'FROZEN' | 'MISSING_LEGACY' | 'CURRENT_ROUTE_PROCESS_AT_SUBMIT'
  deviceSelectionSnapshotJson?: string
  deviceSelectionSnapshotSha256?: string
  productionConfigSnapshotJson?: string
  productionConfigSnapshotSha256?: string
}

export interface FrontlineRuntimeConfigVO {
  internalReportingEnabled?: boolean
  routeId: number
  routeProcessId: number
  processId: number
  employees: FrontlineRuntimeEmployeeVO[]
  devices: FrontlineRuntimeDeviceVO[]
  defectReasons: FrontlineRuntimeDefectReasonVO[]
  materials: FrontlineRuntimeMaterialVO[]
  inputMaterials: FrontlineRuntimeMaterialVO[]
  productionSubmitContext: FrontlineProductionSubmitContextVO
  employeeSwitchSnapshots: FrontlineSwitchActualEmployeeRespVO[]
  frontlineSessionSnapshotId: string
  frontlineSessionSnapshotHash: string
}

export interface ThirdPartyFeedbackImportResultVO {
  sheetCount: number
  importedCount: number
  pendingCount: number
  submittedCount: number
  skippedRows?: number
  feedbackCodes: string[]
  importRecordIds: number[]
  directWorkReportDetails?: DirectWorkReportImportDetailVO[]
  directWorkReportSkipWarnings?: DirectWorkReportSkipWarningVO[]
}

export interface DirectWorkReportImportDetailVO {
  sheetName?: string
  rowNo?: number
  attributionStatus?: string
  workOrderCode: string
  scheduleOrderCode: string
  productCode: string
  productName: string
  workstationCode: string
  workstationName: string
  processCode: string
  processName: string
  feedbackUserCode?: string
  feedbackUserName?: string
  approverName?: string
  feedbackQuantity: number
  beforeReportedQuantity: number
  afterReportedQuantity: number
  reportedQuantityDelta: number
  beforeProgressPercent: number
  afterProgressPercent: number
  progressDeltaPercent: number
  feedbackCode?: string
  resultCode?: string
  resultMessage?: string
  importRecordId: number
  remark?: string
}

export interface DirectWorkReportSkipWarningVO {
  sheetName?: string
  rowNo?: number
  workOrderCode: string
  scheduleOrderCode?: string
  productCode?: string
  productName?: string
  processCode: string
  processName?: string
  feedbackUserCode?: string
  feedbackUserName?: string
  approverName?: string
  feedbackQuantity?: number
  reportedQuantity?: number
  remainingQuantity?: number
  progressPercent?: number
  reasonCode?: string
  reason?: string
}

export interface ProFeedbackImportRecordVO {
  id: number
  attributionStatus: string
  attributionTargetType?: string
  sourceFileName?: string
  sheetName?: string
  rowNo?: number
  taskCode?: string
  workOrderCode?: string
  itemCode?: string
  itemName?: string
  specification?: string
  processCode?: string
  processName?: string
  feedbackQuantity?: number
  feedbackTime?: string | number | Date
  feedbackUserCode?: string
  feedbackUserName?: string
  approverName?: string
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  feedbackId?: number
  attributionTime?: string | number | Date
  candidateCount?: number
  surplusPoolQuantity?: number
  canModifyAttribution?: boolean
  modifyBlockedReason?: string
  linkedFeedbackCount?: number
  feedbackUserId?: number
  feedbackUserNickname?: string
  approveUserId?: number
  approveUserNickname?: string
  remark?: string
  generatedFeedbackDraft?: boolean
  linkedFeedbackStatus?: number
}

export interface ProFeedbackImportBatchSummaryVO {
  sourceFileName?: string
  totalCount: number
  pendingCount: number
  attributedCount: number
  confirmableCount: number
  skippedOtherOrderCount: number
}

export interface ProFeedbackImportConfirmBatchRowReqVO {
  importRecordId: number
  feedbackUserId: number
  feedbackTime: string | number | Date
  approveUserId: number
  remark?: string
}

export interface ProFeedbackImportConfirmBatchReqVO {
  importRecordIds: number[]
  rows: ProFeedbackImportConfirmBatchRowReqVO[]
}

export interface ProFeedbackImportRecordPageReqVO {
  pageNo?: number
  pageSize?: number
  id?: number
  importRecordIds?: number[]
  feedbackId?: number
  attributionStatus?: string
}

export interface ProFeedbackImportCandidateVO {
  targetType?: 'CURRENT_ORDER' | 'EXTERNAL_OTHER_ORDER'
  scheduleOrderId?: number
  scheduleOrderCode: string
  scheduleOrderProcessId: number
  workOrderId?: number
  targetOrderLabel?: string
  externalOtherOrder?: boolean
  workOrderCode: string
  productId?: number
  itemCode?: string
  itemName?: string
  specification?: string
  processId: number
  processCode?: string
  processName?: string
  plannedQuantity?: number
  reportedQuantity?: number
  remainingQuantity?: number
  taskId?: number
  taskCode?: string
  exactWorkOrderMatch?: boolean
  targetProductLabel?: string
  overproduceQuantity?: number
  surplusPoolQuantity?: number
  availableFeedbackQuantity?: number
  selectedQuantity?: number
}

export interface ProFeedbackImportAttributeReqVO {
  importRecordId: number
  targetType?: 'CURRENT_ORDER' | 'EXTERNAL_OTHER_ORDER'
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  feedbackQuantity?: number
  allocations?: ProFeedbackImportAttributeAllocationReqVO[]
}

export interface ProFeedbackImportAttributeAllocationReqVO {
  targetType: 'CURRENT_ORDER' | 'EXTERNAL_OTHER_ORDER'
  scheduleOrderId?: number
  scheduleOrderProcessId?: number
  feedbackQuantity: number
}

export interface ProFeedbackEdhrEntryContextReqVO {
  workOrderId: number
  taskId: number
  routeId: number
  processId: number
  workstationId: number
  batchCode: string
  routeProcessId?: number
}

export interface ProFeedbackEdhrEntryContextVO {
  workOrderId?: number
  taskId?: number
  routeId?: number
  routeCode?: string
  routeName?: string
  processId?: number
  processCode?: string
  processName?: string
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  batchCode?: string
  routeProcessId?: number
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrExecutionFormSlotType
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  recordbookEnabled?: boolean | null
  requiredPolicy?: EdhrExecutionRequiredPolicy
  ownerRoleKey?: EdhrExecutionOwnerRoleKey
  archiveVisibility?: EdhrExecutionArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  canOpen?: boolean
  bindingResolved?: boolean
  activeContextKey?: string
}

export interface ProFeedbackEdhrOpenOrCreateReqVO extends ProFeedbackEdhrEntryContextReqVO {
  batchRecordReportId: string
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  permissionScopeId?: number | null
}

export interface ProFeedbackEdhrOpenOrCreateRespVO {
  id: number
  executionCode?: string
  workOrderId?: number
  taskId?: number
  routeId?: number
  routeCode?: string
  routeName?: string
  processId?: number
  processCode?: string
  processName?: string
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  batchCode?: string
  routeProcessId?: number
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrExecutionFormSlotType
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrExecutionRequiredPolicy
  ownerRoleKey?: EdhrExecutionOwnerRoleKey
  archiveVisibility?: EdhrExecutionArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  routeBindingId?: number
  routeBindingSnapshotHash?: string
  recordbookEnabled?: boolean | null
  canOpen?: boolean
  bindingResolved?: boolean
  created?: boolean
  activeContextKey?: string
  status?: number
}

export interface ProFeedbackEdhrExecutionCellValueVO {
  rowIndex: number
  columnIndex: number
  value: string | number | boolean | null
  valueType?: 'STRING' | 'NUMBER' | 'BOOLEAN' | 'DATE' | 'DATETIME' | 'SIGNATURE' | 'JSON' | 'NULL'
  valueDisplay?: string
  valueHash?: string
  unit?: string
}

export interface ProFeedbackEdhrSnapshotFieldVO {
  rowIndex?: number
  columnIndex?: number
  fieldKey?: string
  fieldPath?: string
  valueType?: string
  label?: string
  name?: string
  title?: string
  placeholder?: string
  helpText?: string
  required?: boolean
  readonly?: boolean
  disabled?: boolean
  inputType?: string
  componentType?: string
  fieldType?: string
  componentKind?: string
  component?: string
  componentFlag?: string
  type?: string
  dataType?: string
  value?: unknown
  defaultValue?: unknown
  constraints?: Record<string, unknown>
  attachmentRule?: Record<string, unknown>
  unit?: string
  options?: Array<Record<string, unknown> | string | number | boolean>
  fillForm?: Record<string, unknown>
  edhrCellRule?: Record<string, unknown>
  [key: string]: unknown
}

export interface ProFeedbackEdhrAssistRowFieldVO {
  rowIndex: number
  columnIndex: number
}

export interface ProFeedbackEdhrAssistRowVO {
  rowKey: string
  description: string
  sort: number
  fields: ProFeedbackEdhrAssistRowFieldVO[]
}

export interface ProFeedbackEdhrExecutionSnapshotVO {
  fields?: ProFeedbackEdhrSnapshotFieldVO[]
  assistRows?: ProFeedbackEdhrAssistRowVO[]
  [key: string]: unknown
}

export interface ProFeedbackEdhrExecutionAttachmentSummaryVO {
  id?: number
  auditBatchId?: number
  signatureId?: number
  executionId?: number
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
  previousAttachmentHash?: string
  attachmentHash?: string
  operatorId?: number
  operatorName?: string
  operatedAt?: string | number | Date
  reasonCategory?: string
  reasonText?: string
}

export interface ProFeedbackEdhrReviewCandidateUserVO {
  userId: number
  userName?: string
}

export interface ProFeedbackEdhrReviewAssigneeOptionVO {
  signatureCellKey: string
  signatureRowIndex?: number
  signatureColumnIndex?: number
  reviewSourceType?: string
  reviewSourceId?: number
  reviewSourceIds?: number[]
  reviewSourceName?: string
  candidates: ProFeedbackEdhrReviewCandidateUserVO[]
}

export interface ProFeedbackEdhrReviewAssigneeSelectionVO {
  signatureCellKey: string
  selectedUserId: number
}

export interface ProFeedbackEdhrExecutionVO {
  id: number
  executionCode?: string
  templateId?: number
  templateCode?: string
  templateName?: string
  workOrderId?: number
  workOrderCode?: string
  routeId?: number
  routeCode?: string
  routeName?: string
  processId?: number
  processCode?: string
  processName?: string
  batchCode?: string
  status?: number
  revisionRootExecutionId?: number
  revisionNo?: number
  sourceRejectedExecutionId?: number
  supersededByExecutionId?: number
  revisionReason?: string
  revisionParentHash?: string
  activeRevisionFlag?: boolean
  routeProcessId?: number
  taskId?: number
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrExecutionFormSlotType
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrExecutionRequiredPolicy
  ownerRoleKey?: EdhrExecutionOwnerRoleKey
  archiveVisibility?: EdhrExecutionArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  routeBindingId?: number
  routeBindingSnapshotHash?: string
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  sheetLayoutJson?: string
  metaJson?: string
  executionSnapshotJson?: string
  cellValues?: ProFeedbackEdhrExecutionCellValueVO[]
  canOpen?: boolean
  canGenerateArchive?: boolean
  canDownloadArchive?: boolean
  preReleaseEditable?: boolean
  preReleaseEditReason?: string
  bindingResolved?: boolean
  created?: boolean
  activeContextKey?: string
  processInstanceId?: string
  submittedBy?: number
  submittedAt?: string | number | Date
  approvedBy?: number
  approvedAt?: string | number | Date
  rejectedBy?: number
  rejectedAt?: string | number | Date
  rejectReason?: string
  approvalSnapshotStatus?: 'SUBMITTED' | 'APPROVED' | 'REJECTED'
  cellValuesHash?: string
  fieldAuditRevision?: number
  fieldAuditHeadHash?: string
  fieldAuditLastBatchId?: number
  reviewAssigneeOptions?: ProFeedbackEdhrReviewAssigneeOptionVO[]
  reviewAssigneeOptionError?: string
  attachmentSummaries?: ProFeedbackEdhrExecutionAttachmentSummaryVO[]
  assistSwitchTasks?: EdhrBatchExecutionTaskRespVO[]
  closedAt?: string
  remark?: string
  creator?: string
  createTime?: string | number | Date
  updateTime?: string | number | Date
  [key: string]: unknown
}

export interface ProFeedbackEdhrExecutionPageReqVO extends PageParam {
  templateId?: number
  workOrderId?: number
  batchCode?: string
  status?: number
  taskId?: number
  routeProcessId?: number
  activeContextKey?: string
}

export interface ProFeedbackEdhrExecutionRowVO {
  id: number
  executionCode?: string
  templateId?: number
  templateCode?: string
  templateName?: string
  workOrderId?: number
  workOrderCode?: string
  routeId?: number
  routeCode?: string
  routeName?: string
  processId?: number
  processCode?: string
  processName?: string
  routeProcessId?: number
  taskId?: number
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  batchRecordReportId?: string
  batchRecordReportCode?: string
  batchRecordReportName?: string
  formSlotType?: EdhrExecutionFormSlotType
  recordCategory?: EdhrRecordCategory
  validationProfile?: EdhrValidationProfile
  requiredPolicy?: EdhrExecutionRequiredPolicy
  ownerRoleKey?: EdhrExecutionOwnerRoleKey
  archiveVisibility?: EdhrExecutionArchiveVisibility
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  routeBindingId?: number
  routeBindingSnapshotHash?: string
  batchCode?: string
  status?: number
  revisionRootExecutionId?: number
  revisionNo?: number
  sourceRejectedExecutionId?: number
  supersededByExecutionId?: number
  revisionReason?: string
  revisionParentHash?: string
  activeRevisionFlag?: boolean
  canGenerateArchive?: boolean
  canDownloadArchive?: boolean
  processInstanceId?: string
  approvalSnapshotStatus?: 'SUBMITTED' | 'APPROVED' | 'REJECTED'
  closedAt?: string
  canOpen?: boolean
  bindingResolved?: boolean
  created?: boolean
  activeContextKey?: string
  creator?: string
  createTime?: string | number | Date
  updateTime?: string | number | Date
}

export interface ProFeedbackEdhrSaveDraftReqVO {
  id: number
  cellValues: ProFeedbackEdhrExecutionCellValueVO[]
  remark?: string
}

export interface ProFeedbackEdhrSubmitReqVO extends SignatureFields {
  id: number
  workTaskId: EdhrRouteId
  password: string
  comment?: string
  reviewAssigneeSelections?: ProFeedbackEdhrReviewAssigneeSelectionVO[]
}

export interface ProFeedbackEdhrFormReviewSignReqVO extends SignatureFields {
  executionId: number
  workTaskId: EdhrRouteId
  password: string
  comment?: string
}

export interface ProFeedbackEdhrFormReviewSignRespVO {
  executionId: number
  status: number
  signatureId: number
  actionType: 'FORM_REVIEW'
  meaningText: string
  cellValuesHash?: string
  fieldAuditRevision?: number
  fieldAuditHeadHash?: string
}

export const PRO_FEEDBACK_IMPORT_THIRD_PARTY_XLSX_URL = '/mes/pro/feedback/import-third-party-xlsx'
export const PRO_FEEDBACK_IMPORT_DIRECT_WORK_REPORT_XLSX_URL =
  '/mes/pro/feedback/import-direct-work-report-xlsx'
export const PRO_FEEDBACK_SIMULATE_THIRD_PARTY_XLSX_URL =
  '/mes/pro/feedback/simulate-import-third-party-xlsx'

// MES 生产报工 API
export const ProFeedbackApi = {
  // 分页查询生产报工
  getFeedbackPage: async (params: any) => {
    return await request.get({ url: `/mes/pro/feedback/page`, params })
  },
  // 查询生产报工详情
  getFeedback: async (id: number) => {
    return await request.get({ url: `/mes/pro/feedback/get?id=` + id })
  },
  // 新增生产报工
  createFeedback: async (data: ProFeedbackVO) => {
    return await request.post({ url: `/mes/pro/feedback/create`, data })
  },
  // 一线报工与记录本一体提交
  getFrontlineSubmitReceipt: (data: Pick<ProFrontlineFeedbackSubmitReqVO,
    'processPoolContext' | 'processPoolSubmissionIdempotencyKey' | 'actualEmployeeId' | 'signatureIdentityDomain'>,
    isRequestContextCurrent: () => boolean) =>
    request.post<ProFrontlineFeedbackSubmitRespVO | null>({
      url: '/mes/pro/feedback/frontline/submit-receipt', data, ignoreErrorMessage: true, isRequestContextCurrent
    }),
  frontlineSubmit: async (data: ProFrontlineFeedbackSubmitReqVO, options?: { signatureFields?: SignatureFields; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
    return await request.post<ProFrontlineFeedbackSubmitRespVO>({
      url: `/mes/pro/feedback/frontline/submit`,
      // Allow the formal transaction and its acknowledgement to finish; never auto-retry.
      timeout: 150000,
      signatureFields: options?.signatureFields,
      data,
      ignoreErrorMessage: true,
      isRequestContextCurrent: options?.isRequestContextCurrent,
      isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent
    })
  },
  // 修改生产报工
  updateFeedback: async (data: ProFeedbackVO) => {
    return await request.put({ url: `/mes/pro/feedback/update`, data })
  },
  // 删除生产报工
  deleteFeedback: async (id: number) => {
    return await request.delete({ url: `/mes/pro/feedback/delete?id=` + id })
  },
  // 导出生产报工 Excel
  exportFeedback: async (params: any) => {
    return await request.download({ url: `/mes/pro/feedback/export-excel`, params })
  },
  // 提交报工
  submitFeedback: async (id: number) => {
    return await request.put({ url: `/mes/pro/feedback/submit?id=` + id })
  },
  // 驳回报工
  rejectFeedback: async (id: number) => {
    return await request.put({ url: `/mes/pro/feedback/reject?id=` + id })
  },
  // 审批报工并返回审批后的状态
  approveFeedback: async (id: number) => {
    return await request.put({ url: `/mes/pro/feedback/approve?id=` + id })
  },
  // 获取 eDHR 执行入口上下文
  getEdhrEntryContext: async (params: ProFeedbackEdhrEntryContextReqVO) => {
    return await request.get<ProFeedbackEdhrEntryContextVO>({
      url: `/mes/pro/batch-record-execution/entry-context`,
      params
    })
  },
  // 按上下文打开或创建 eDHR 执行实例
  openOrCreateEdhrByContext: async (data: ProFeedbackEdhrOpenOrCreateReqVO) => {
    return await request.post<ProFeedbackEdhrOpenOrCreateRespVO>({
      url: `/mes/pro/batch-record-execution/open-or-create-by-context`,
      data
    })
  },
  // 获取 eDHR 执行记录
  getEdhrExecution: async (id: EdhrRouteId, workTaskId?: EdhrRouteId) => {
    return await request.get<ProFeedbackEdhrExecutionVO>({
      url: `/mes/pro/batch-record-execution/get`,
      params: { id, workTaskId }
    })
  },
  // 获取 eDHR 执行分页
  getEdhrExecutionPage: async (params: ProFeedbackEdhrExecutionPageReqVO) => {
    return await request.get<PageResult<ProFeedbackEdhrExecutionRowVO[]>>({
      url: `/mes/pro/batch-record-execution/page`,
      params
    })
  },
  // 保存 eDHR 执行草稿
  saveEdhrExecutionDraft: async (data: ProFeedbackEdhrSaveDraftReqVO) => {
    return await request.put({
      url: `/mes/pro/batch-record-execution/save-draft`,
      data
    })
  },
  // 提交 eDHR 执行记录
  submitEdhrExecution: async (data: ProFeedbackEdhrSubmitReqVO) => {
    return await request.put({
      url: `/mes/pro/batch-record-execution/submit`,
      data,
      ignoreErrorMessage: true, // 执行页统一展示本次提交结果。
      headers: { 'Content-Type': 'application/json' }
    })
  },
  // 复核签名 eDHR 执行记录
  cosignEdhrExecution: async (data: ProFeedbackEdhrFormReviewSignReqVO) => {
    return await request.put<ProFeedbackEdhrFormReviewSignRespVO>({
      url: `/mes/pro/batch-record-execution/cosign`,
      data
    })
  },
  // 获取设备账号可切换工序
  getFrontlineDeviceAccountProcesses: async () => {
    return await request.get<FrontlineDeviceRouteProcessVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/processes`,
      ignoreErrorMessage: true
    })
  },
  // 获取当前生产组长维护的一线生产活跃订单
  getFrontlineProductionActiveOrders: async () => {
    return await request.get<FrontlineActiveOrderVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/active-orders`,
      ignoreErrorMessage: true
    })
  },
  // 获取一线生产活跃订单冻结工序
  getFrontlineProductionActiveOrderProcesses: async (
    activeOrderId: number,
    options?: { isRequestContextCurrent?: () => boolean }
  ) => {
    return await request.get<FrontlineDeviceRouteProcessVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/active-order/processes`,
      params: { activeOrderId },
      isRequestContextCurrent: options?.isRequestContextCurrent,
      ignoreErrorMessage: true
    })
  },
  // 读取当前活跃订单范围内工序的 SOP 文件绑定
  getFrontlineProductionProcessSop: async (params: {
    activeOrderId: number
    routeId: number
    routeProcessId: number
    processId: number
  }) => {
    return await request.get<FrontlineProcessSopVO>({
      url: `/mes/pro/feedback/frontline/device-account/process-sop`,
      params,
      ignoreErrorMessage: true
    })
  },
  savePqcDailyInspection: (data: PqcDailyInspectionRequest) =>
    request.post<boolean>({
      url: '/mes/pro/feedback/frontline/device-account/pqc/daily-inspection',
      data,
      ignoreErrorMessage: true
    }),
  getPqcProductionProgress: (activeOrderId: number) =>
    request.get<FrontlineProductionProgress[]>({
      url: '/mes/pro/feedback/frontline/device-account/pqc/active-order/production-progress',
      params: { activeOrderId },
      ignoreErrorMessage: true
    }),
  // 获取 PQC 当前活跃订单
  getFrontlinePqcActiveOrders: async () => {
    return await request.get<FrontlineActiveOrderVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/active-orders`,
      ignoreErrorMessage: true
    })
  },
  previewInspectionSampling: (taskId: number, total: number) =>
    request.get<Record<string, NonNullable<FrontlinePqcInspectionItemVO['samplingEvidence']>>>({
      url: '/mes/pro/feedback/frontline/device-account/pqc/sampling-preview', params: { taskId, total }, ignoreErrorMessage: true
    }),
  saveFrontlinePqcPatrolItemQuantityDraft: (data: {
    activeOrderId: number; pqcTaskId: number; itemCode: string; quantity: number
    returnSource?: { eventId: number; rejectedReviewId: number; expectedRevisionId: number }
  }) => request.post<Record<string, number>>({
    url: '/mes/pro/feedback/frontline/device-account/pqc/patrol-item-quantity/draft', data, ignoreErrorMessage: true
  }),
  cancelFrontlinePqcPatrolRound: async (data: { activeOrderId: number; businessDate: string; roundNo: number }) =>
    request.post<boolean>({ url: '/mes/pro/feedback/frontline/device-account/pqc/patrol-round/cancel', data, ignoreErrorMessage: true }),
  restoreFrontlinePqcPatrolRound: async (data: { activeOrderId: number; businessDate: string; roundNo: number }) =>
    request.post<boolean>({ url: '/mes/pro/feedback/frontline/device-account/pqc/patrol-round/restore', data, ignoreErrorMessage: true }),
  correctFrontlinePqcPatrolRound: async (data: {
    sourceTaskId: number; targetTaskId: number; expectedSubmittedEventId: number;
    expectedContentHash: string; signaturePassword: string
  }, signatureFields: SignatureFields) =>
    request.post<number>({
      url: '/mes/pro/feedback/frontline/device-account/pqc/patrol-round/correct',
      data, signatureFields, ignoreErrorMessage: true
    }),
  // 获取 PQC 活跃订单对应 QA 规程工序
  getPqcProcesses: async (activeOrderId: number, actualEmployeeId?: number) => {
    const processes = await request.get<FrontlinePqcProcessResponseVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/active-order/processes`,
      params: { activeOrderId, actualEmployeeId },
      ignoreErrorMessage: true
    })
    const projected = projectFrontlinePqcProcesses(processes)
    await restoreReturnedPqcProcesses(projected, activeOrderId)
    return projected
  },
  // 获取当前工序可切换员工
  getFrontlineEmployeeCandidates: async (params: {
    activeOrderId?: number
    routeId: number
    routeProcessId: number
    processId: number
  }) => {
    return await request.get<FrontlineEmployeeCandidateVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/employee-candidates`,
      params,
      ignoreErrorMessage: true
    })
  },
  // 获取生产组长维护的员工填报运行态配置
  getFrontlineRuntimeConfig: async (params: {
    activeOrderId: number
    routeId: number
    routeProcessId: number
    processId: number
  }) => {
    if (!params.activeOrderId) {
      throw new Error('当前工序缺少活跃订单身份，无法加载运行配置')
    }
    return await request.get<FrontlineRuntimeConfigVO>({
      url: `/mes/pro/feedback/frontline/device-account/runtime-config`,
      params,
      ignoreErrorMessage: true
    })
  },
  // 获取 PQC 员工 + PQC 组长
  getFrontlinePqcEmployeeCandidates: async () => {
    return await request.get<FrontlineEmployeeCandidateVO[]>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/personnel`,
      ignoreErrorMessage: true
    })
  },
  // 切换实际填写员工并重新加载当前模板
  switchFrontlineActualEmployee: async (data: FrontlineSwitchActualEmployeeReqVO) => {
    return await request.post<FrontlineSwitchActualEmployeeRespVO>({
      url: `/mes/pro/feedback/frontline/device-account/switch-employee`,
      data,
      ignoreErrorMessage: true
    })
  },
  // PQC 切换实际填写员工并重新加载当前模板
  switchFrontlinePqcActualEmployee: async (data: FrontlinePqcSwitchActualEmployeeReqVO) => {
    return await request.post<FrontlinePqcSwitchActualEmployeeRespVO>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/switch-employee`,
      data,
      ignoreErrorMessage: true
    })
  },
  // PQC 检验提交到工序池
  submitFrontlinePqcInspection: async (data: FrontlinePqcInspectionSubmitReqVO, options?: { signatureFields?: SignatureFields; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
    return await request.post<FrontlinePqcInspectionSubmitRespVO>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/submit`,
      signatureFields: options?.signatureFields,
      timeout: 180000,
      data,
      ignoreErrorMessage: true,
      isRequestContextCurrent: options?.isRequestContextCurrent,
      isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent
    })
  },
  submitFrontlinePqcProcess: async (
    data: FrontlinePqcInspectionSubmitReqVO[],
    options: { signatureFields?: SignatureFields; isRequestContextCurrent: () => boolean; isSuccessReceiptContextCurrent: () => boolean }
  ) => request.post<FrontlinePqcInspectionSubmitRespVO[]>({
    url: '/mes/pro/feedback/frontline/device-account/pqc/submit-process',
    timeout: 180000,
    data,
    ignoreErrorMessage: true,
    ...options
  }),
  // 只读确认 PQC 正式提交回执
  getFrontlinePqcSubmitReceipt: async (params: { pqcTaskId: number }, options?: { isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }) => {
    return await request.get<FrontlinePqcInspectionSubmitRespVO | null>({
      url: `/mes/pro/feedback/frontline/device-account/pqc/submit-receipt`,
      params,
      ignoreErrorMessage: true,
      isRequestContextCurrent: options?.isRequestContextCurrent,
      isSuccessReceiptContextCurrent: options?.isSuccessReceiptContextCurrent
    })
  },
  // 导入第三方生产报工 Excel
  importThirdPartyXlsx: async (data: FormData) => {
    const result = await request.upload<{ data: ThirdPartyFeedbackImportResultVO }>({
      url: PRO_FEEDBACK_IMPORT_THIRD_PARTY_XLSX_URL,
      data
    })
    return result.data
  },
  importDirectWorkReportXlsx: async (data: FormData) => {
    const result = await request.upload<{ data: ThirdPartyFeedbackImportResultVO }>({
      url: PRO_FEEDBACK_IMPORT_DIRECT_WORK_REPORT_XLSX_URL,
      data
    })
    return result.data
  },
  simulateThirdPartyXlsxImport: async (processCount: number) => {
    return await request.post<ThirdPartyFeedbackImportResultVO>({
      url: PRO_FEEDBACK_SIMULATE_THIRD_PARTY_XLSX_URL,
      params: { processCount }
    })
  },
  getImportRecordPage: async (params: ProFeedbackImportRecordPageReqVO) => {
    return await request.get<PageResult<ProFeedbackImportRecordVO[]>>({
      url: `/mes/pro/feedback/import-record/page`,
      params
    })
  },
  getImportRecordBatchSummary: async (importRecordIds: number[]) => {
    return await request.get<ProFeedbackImportBatchSummaryVO>({
      url: `/mes/pro/feedback/import-record/batch-summary`,
      params: { importRecordIds: importRecordIds.join(',') }
    })
  },
  getImportRecordCandidates: async (importRecordId: number) => {
    return await request.get<ProFeedbackImportCandidateVO[]>({
      url: `/mes/pro/feedback/import-record/candidates`,
      params: { importRecordId }
    })
  },
  attributeImportRecord: async (data: ProFeedbackImportAttributeReqVO) => {
    return await request.post<number>({
      url: `/mes/pro/feedback/import-record/attribute`,
      data
    })
  },
  reattributeImportRecord: async (data: ProFeedbackImportAttributeReqVO) => {
    return await request.post<number>({
      url: `/mes/pro/feedback/import-record/reattribute`,
      data
    })
  },
  confirmImportRecordBatch: async (data: ProFeedbackImportConfirmBatchReqVO) => {
    return await request.post({
      url: `/mes/pro/feedback/import-record/confirm-batch`,
      data
    })
  }
}
