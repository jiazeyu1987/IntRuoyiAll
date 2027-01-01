import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import type { TeamLeaderActiveOrderInputMaterialDetailRespVO as OrderInput } from '@/api/mes/pro/processpool/teamLeader'
import request from '@/config/axios'
import type { MesRouteId } from '@/api/mes/pro/route'
import type {
  EdhrProcessFormCandidateSourceType,
  EdhrProcessFormPermissionRuleRespVO
} from '@/api/mes/pro/edhr/processFormPermissionRule'

export type ProRouteFlowConfigType = 'SCHEDULE' | 'BATCH'
export type ProRouteFlowExecutionMode = 'SEQUENTIAL' | 'PARALLEL'
export type ProRouteFlowFormSlotType =
  | 'MAIN'
  | 'PROCESS_INSPECTION'
  | 'LOSS_REPORT'
  | 'PARAMETER_RECORD'
export type ProRouteFlowRecordCategory = 'BATCH_RECORD' | 'INTERNAL_RECORD'
export type ProRouteFlowValidationProfile = 'CONTROLLED_BATCH' | 'INTERNAL_TRACE'
export type ProRouteFlowRequiredPolicy =
  | 'REQUIRED'
  | 'CONDITIONAL_REQUIRED'
  | 'OPTIONAL'
  | 'SKIPPABLE_CONTROLLED'
export type ProRouteFlowOwnerRoleKey = 'PRODUCTION' | 'QUALITY' | 'EQUIPMENT' | 'QA' | 'ARCHIVE'
export type ProRouteFlowArchiveVisibility =
  | 'FINAL_DHR'
  | 'INTERNAL_REVIEW'
  | 'AUDIT_ONLY'
  | 'ATTACHMENT_REFERENCE'
export type ProRouteDeviceParameterValueType =
  | 'INTEGER'
  | 'DECIMAL'
  | 'TEXT_STANDARD'
  | 'SELECT'
  | 'BOOLEAN'

export interface ProRouteBatchRecordAttachmentOwnerVO {
  attachmentCode: string
  attachmentName: string
  defaultRoleCode: string
  defaultRoleName: string
  candidateSourceType: EdhrProcessFormCandidateSourceType
  candidateSourceIds: number[]
  candidateSourceNames?: string[]
  assignedUserIds?: number[]
  assignedUserNames?: string[]
  sort: number
  remark?: string | null
}

export interface ProRouteBatchRecordAttachmentOwnerItemSaveVO {
  attachmentCode: string
  candidateSourceType: EdhrProcessFormCandidateSourceType
  candidateSourceIds: number[]
  candidateSourceNames?: string[]
  remark?: string | null
}

export interface ProRouteBatchRecordAttachmentOwnerSaveVO {
  routeId: MesRouteId
  routeVersionId: MesRouteId
  items: ProRouteBatchRecordAttachmentOwnerItemSaveVO[]
}

export interface ProRouteBatchRecordAttachmentOwnerInitVO {
  routeId: MesRouteId
  routeVersionId: MesRouteId
}

export interface ProRouteStartProductionLeaderVO {
  productionLineId: MesRouteId
  productionLineCode?: string | null
  productionLineName?: string | null
  candidateSourceType: EdhrProcessFormCandidateSourceType
  candidateSourceIds: number[]
  candidateSourceNames?: string[]
  sort?: number | null
  remark?: string | null
}

export interface ProRouteStartProductionLeaderItemSaveVO {
  productionLineId: MesRouteId
  candidateSourceType: EdhrProcessFormCandidateSourceType
  candidateSourceIds: number[]
  candidateSourceNames?: string[]
  remark?: string | null
}

export interface ProRouteStartProductionLeaderSaveVO {
  routeId: MesRouteId
  routeVersionId: MesRouteId
  items: ProRouteStartProductionLeaderItemSaveVO[]
}

export interface ProRouteStartProductionLeaderProductionLineVO {
  productionLineId: MesRouteId
  productionLineCode?: string | null
  productionLineName?: string | null
  routeProcessIds?: MesRouteId[]
  processNames?: string[]
}

export interface ProRouteFlowFormBindingVO {
  formBindingKey?: string | null
  globalSyncKey?: string | null
  formSlotType?: ProRouteFlowFormSlotType | null
  formTemplateId: number
  formTemplateName?: string | null
  formTemplateNameSnapshot?: string | null
  lastPublishedTemplateVersionId?: number | null
  lastPublishedTemplateVersionNo?: string | null
  instanceScope?: 'PROCESS' | 'BATCH_SHARED' | string
  sharedFormKey?: string | null
  fillableScopeJson?: string | null
  recordCategory?: ProRouteFlowRecordCategory | null
  validationProfile?: ProRouteFlowValidationProfile | null
  recordbookEnabled?: boolean | null
  requiredPolicy?: ProRouteFlowRequiredPolicy | null
  requiredConditionJson?: string | null
  ownerRoleKey?: ProRouteFlowOwnerRoleKey | null
  archiveVisibility?: ProRouteFlowArchiveVisibility | null
  permissionScopeId?: number | null
  slotConfigSnapshotHash?: string | null
  permissionRule?: EdhrProcessFormPermissionRuleRespVO | null
  candidateSourceType?: EdhrProcessFormCandidateSourceType | null
  candidateSourceIds?: number[]
  candidateSourceNames?: string[]
  reportSort: number
  remark?: string | null
}

export interface ProRouteFlowBatchRecordVO {
  batchRecordReportId: string
  batchRecordReportCode?: string | null
  batchRecordReportName?: string | null
  batchRecordDefinitionId?: number | null
  batchRecordVersionId?: number | null
  formSlotType?: ProRouteFlowFormSlotType | null
  instanceScope?: 'PROCESS' | 'BATCH_SHARED' | string
  sharedFormKey?: string | null
  fillableScopeJson?: string | null
  recordCategory?: ProRouteFlowRecordCategory | null
  validationProfile?: ProRouteFlowValidationProfile | null
  recordbookEnabled?: boolean | null
  permissionScopeId?: number | null
  requiredPolicy?: ProRouteFlowRequiredPolicy | null
  requiredConditionJson?: string | null
  ownerRoleKey?: ProRouteFlowOwnerRoleKey | null
  archiveVisibility?: ProRouteFlowArchiveVisibility | null
  slotConfigSnapshotHash?: string | null
  reportSort?: number | null
  remark?: string | null
}

export interface ProRouteFlowFormBindingSaveVO {
  formBindingKey?: string | null
  globalSyncKey?: string | null
  formSlotType?: ProRouteFlowFormSlotType | null
  formTemplateId: number
  formTemplateName?: string | null
  instanceScope?: 'PROCESS' | 'BATCH_SHARED' | string
  sharedFormKey?: string | null
  fillableScopeJson?: string | null
  recordCategory?: ProRouteFlowRecordCategory | null
  validationProfile?: ProRouteFlowValidationProfile | null
  recordbookEnabled?: boolean | null
  requiredPolicy?: ProRouteFlowRequiredPolicy | null
  requiredConditionJson?: string | null
  ownerRoleKey?: ProRouteFlowOwnerRoleKey | null
  archiveVisibility?: ProRouteFlowArchiveVisibility | null
  permissionScopeId?: number | null
  candidateSourceType?: EdhrProcessFormCandidateSourceType | null
  candidateSourceIds?: number[]
  candidateSourceNames?: string[]
  reportSort: number
  remark?: string | null
}

export interface RouteMaterialGroup {
  mode: 'ALL' | 'ANY' | 'ORDER_LIST' | 'MODEL'
  materialIds: Array<string | number>
  modelByMaterialId?: Record<string, string>
}

export interface ProRouteFlowProcessConfigVO {
  routeProcessId: MesRouteId
  sort: number
  processCode: string
  processName: string
  useType: ProRouteFlowConfigType
  enabled: boolean
  routeConfigEnabled?: boolean | null
  keyFlag?: boolean | null
  executionMode?: ProRouteFlowExecutionMode | null
  productionQuantityFactor?: number | null
  inputMaterialIds?: Array<number | string>
  outputMaterialIds?: Array<number | string>
  inputMaterialGroups?: RouteMaterialGroup[]
  outputMaterialGroups?: RouteMaterialGroup[]
  outputCompletionMode?: 'ALL' | 'ANY' | 'REPORT_ANY'
  inputBalanceClasses?: Record<string, string>
  inputReplacementEnabled: boolean
  inputReplacements?: InputReplacement[]
  outputMaterialQuantityFactors?: Record<string, number>
  batchRecordReports?: ProRouteFlowBatchRecordVO[]
  formBindings?: ProRouteFlowFormBindingVO[]
  routeScheduleConfigId?: number | null
  scheduleConfigVersion?: string | null
  capacityMode?: 'RESOURCE_CALCULATED' | 'MANUAL_OVERRIDE' | 'FINITE_HOURLY' | 'INFINITE_FORMULA' | null
  processHourlyCapacityTotal?: number
  hourlyCapacity?: number | null
  shiftHours?: number
  standardShiftCapacity?: number
  formulaQuantityFactorHours?: number | null
  formulaBaseHours?: number | null
  nightShiftEnabled?: boolean | null
  calendarRuleId?: number | null
  remark?: string | null
}

export interface ProRouteFlowProcessConfigSaveVO {
  routeProcessId: MesRouteId
  enabled: boolean
  executionMode?: ProRouteFlowExecutionMode | null
  productionQuantityFactor?: number | null
  inputMaterialIds?: Array<number | string>
  outputMaterialIds?: Array<number | string>
  inputMaterialGroups?: RouteMaterialGroup[]
  outputMaterialGroups?: RouteMaterialGroup[]
  outputCompletionMode?: 'ALL' | 'ANY' | 'REPORT_ANY'
  inputBalanceClasses?: Record<string, string>
  inputReplacements?: InputReplacement[]
  outputMaterialQuantityFactors?: Record<string, number>
  batchRecordReports?: ProRouteFlowBatchRecordVO[]
  formBindings?: ProRouteFlowFormBindingSaveVO[]
  remark?: string | null
}

export interface ProRouteDeviceParameterVO extends DeviceParameterRanges {
  ruleId?: number | null
  parameterCode: string
  parameterName?: string | null
  unit?: string | null
  valueType: ProRouteDeviceParameterValueType
  standardText: string
  lowerLimit?: number | null
  targetValue?: number | null
  upperLimit?: number | null
  optionValues?: string[]
  defaultText?: string | null
  decimalScale?: number | null
}

export interface ProRouteProcessDeviceParameterDeviceVO {
  deviceId: MesRouteId
  deviceCode?: string | null
  deviceName?: string | null
  deviceStatus?: string | null
  parameters?: ProRouteDeviceParameterVO[]
}

export interface ProRouteCraftBindingVO {
  craftId: number
  craftCode: string
  craftDeviceIds: number[]
}

export interface ProRouteProcessDeviceParameterConfigVO {
  craftId?: number
  craftCode?: string
  craftBindings: ProRouteCraftBindingVO[]
  routeVersionId: MesRouteId
  routeSnapshotSha256: string
  routeProcessId: MesRouteId
  processId?: number | null
  processName?: string | null
  devices?: ProRouteProcessDeviceParameterDeviceVO[]
}

export interface ProRouteDeviceParameterRuleSaveVO extends DeviceParameterRanges {
  routeVersionId: MesRouteId
  expectedRouteSnapshotSha256: string
  routeProcessId: MesRouteId
  deviceId: MesRouteId
  parameterCode: string
  originalParameterCode?: string | null
  parameterName?: string | null
  unit?: string | null
  standardText: string
  lowerLimit?: number | null
  upperLimit?: number | null
  targetValue?: number | null
  valueType: ProRouteDeviceParameterValueType
  optionValues?: string[]
  defaultText?: string | null
  decimalScale?: number | null
}

export interface ProRouteDeviceParameterRuleDeleteVO {
  routeVersionId: MesRouteId
  expectedRouteSnapshotSha256: string
  routeProcessId: MesRouteId
  deviceId: MesRouteId
  parameterCode: string
}

export interface ProRouteFlowConfigSaveVO {
  materialsAndBindingsOnly?: boolean
  inputReplacementEnabled?: boolean
  routeId: MesRouteId
  routeVersionId: MesRouteId
  useType?: ProRouteFlowConfigType
  configVersion?: string | null
  remark?: string | null
  processConfigs: ProRouteFlowProcessConfigSaveVO[]
}

export interface InputReplacementPreview {
  warnings: string[]
  productCode: string
  inputs: Array<{
    inputId: string
    demands: Array<{ code: string; billNo: string; entryId: string; quantity?: number; unit?: string }>
    evidence: {
      materials: NonNullable<OrderInput['replacements']>
      supplements: NonNullable<OrderInput['mappedSupplements']>
      registrationRequirements: string[]
      warning?: string
    }
  }>
}

export const ProRouteFlowConfigApi = {
  previewReplacements: (data: {
    orderCode: string
    inputReplacementEnabled: boolean
    routeVersionId: MesRouteId
    currentProcessId: MesRouteId
    processes: Array<{
      routeProcessId: MesRouteId
      inputMaterialIds: string[]
      inputMaterialGroups?: RouteMaterialGroup[]
      inputReplacements: InputReplacement[]
    }>
  }) => request.post<InputReplacementPreview>({ url: '/mes/pro/route/flow-config/input-replacements/preview', data }),

  getProcessConfigList: async (
    routeId: MesRouteId,
    useType: ProRouteFlowConfigType,
    routeVersionId?: MesRouteId
  ) => {
    return await request.get<ProRouteFlowProcessConfigVO[]>({
      url: '/mes/pro/route/flow-config',
      params: { routeId, useType, routeVersionId }
    })
  },

  saveScheduleConfig: async (
    data: ProRouteFlowConfigSaveVO,
    options: Record<string, unknown> = {}
  ) => {
    return await request.post({
      url: '/mes/pro/route/flow-config/schedule/save',
      data,
      ...options
    })
  },

  saveBatchRecordConfig: async (
    data: ProRouteFlowConfigSaveVO,
    options: Record<string, unknown> = {}
  ) => {
    return await request.post({
      url: '/mes/pro/route/flow-config/batch-record/save',
      data,
      ...options
    })
  },

  getRouteDeviceOptions: async () => {
    return await request.get<ProRouteProcessDeviceParameterDeviceVO[]>({
      url: '/mes/pro/route/flow-config/device-options'
    })
  },

  getRouteProcessDeviceParameterConfig: async (
    routeVersionId: MesRouteId,
    routeProcessId: MesRouteId
  ) => {
    return await request.get<ProRouteProcessDeviceParameterConfigVO>({
      url: '/mes/pro/route/flow-config/process-device-parameters',
      params: { routeVersionId, routeProcessId }
    })
  },

  saveRouteProcessDeviceParameterRule: async (data: ProRouteDeviceParameterRuleSaveVO) => {
    return await request.post<ProRouteProcessDeviceParameterConfigVO>({
      url: '/mes/pro/route/flow-config/process-device-parameter-rule/save',
      data
    })
  },

  deleteRouteProcessDeviceParameterRule: async (
    data: ProRouteDeviceParameterRuleDeleteVO
  ) => {
    return await request.delete<ProRouteProcessDeviceParameterConfigVO>({
      url: '/mes/pro/route/flow-config/process-device-parameter-rule/delete',
      data
    })
  },

  getBatchRecordAttachmentOwners: async (routeId: MesRouteId, routeVersionId?: MesRouteId) => {
    return await request.get<ProRouteBatchRecordAttachmentOwnerVO[]>({
      url: '/mes/pro/route/flow-config/batch-record-attachment-owners',
      params: { routeId, routeVersionId }
    })
  },

  initBatchRecordAttachmentOwners: async (data: ProRouteBatchRecordAttachmentOwnerInitVO) => {
    return await request.post<ProRouteBatchRecordAttachmentOwnerVO[]>({
      url: '/mes/pro/route/flow-config/batch-record-attachment-owners/init-defaults',
      data
    })
  },

  saveBatchRecordAttachmentOwners: async (data: ProRouteBatchRecordAttachmentOwnerSaveVO) => {
    return await request.post({
      url: '/mes/pro/route/flow-config/batch-record-attachment-owners/save',
      data
    })
  },

  getRouteStartProductionLeaderProductionLines: async (
    routeId: MesRouteId,
    routeVersionId?: MesRouteId
  ) => {
    return await request.get<ProRouteStartProductionLeaderProductionLineVO[]>({
      url: '/mes/pro/route/flow-config/route-start-production-leader-production-lines',
      params: { routeId, routeVersionId }
    })
  },

  getRouteStartProductionLeaders: async (routeId: MesRouteId, routeVersionId?: MesRouteId) => {
    return await request.get<ProRouteStartProductionLeaderVO[]>({
      url: '/mes/pro/route/flow-config/route-start-production-leaders',
      params: { routeId, routeVersionId }
    })
  },

  saveRouteStartProductionLeaders: async (data: ProRouteStartProductionLeaderSaveVO) => {
    return await request.post({
      url: '/mes/pro/route/flow-config/route-start-production-leaders/save',
      data
    })
  }
}

export interface InputReplacement {
  enabled?: boolean
  productCode: string
  inputIds: string[]
  registrationRequirements?: Record<string, string>
  materialCode: string
  plan?: string
  quantity?: number
  unit?: string
}
