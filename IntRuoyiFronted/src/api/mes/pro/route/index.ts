import request from '@/config/axios'

export type MesRouteId = number | string
type RouteRequestOptions = { ignoreErrorMessage?: boolean }

export interface RouteProjectOption {
  id: number
  projectCode: string
  projectName: string
  status: string
  occupied: boolean
  routeIds: number[]
}

export const getRouteProjectOptions = (keyword = ''): Promise<RouteProjectOption[]> =>
  request.get({ url: '/mes/pro/route/dcc-project-options', params: { keyword } })

export interface ProRouteCreateReqVO {
  dccProjectCodeId: number
  workshopId: number
  name: string
  remark?: string
  processIds: number[]
}

// MES 工艺路线 VO
export interface ProRouteVO {
  parentId?: MesRouteId
  nodeType?: 'FLOW' | 'GROUP'
  id?: number // 编号
  code: string // 工艺路线编码
  name: string // 工艺路线名称
  description?: string // 工艺路线说明
  ownerName?: string // 负责人
  keyProcessName?: string // 关键工序
  status?: number // 状态
  remark?: string // 备注
  lastProcessName?: string // 末道工序
  productCodes?: string // 关联产品编号
  productCount?: number // 正式关联产品数量
  dccProjectCode?: string // 正式关联项目代码
  flowGraphConfigured?: boolean // 关系图是否已设置
  activeRouteVersionId?: number // 当前激活路线版本编号
  activeRouteVersionNo?: string // 当前激活路线版本号
  pendingRouteVersionId?: number // 待发布路线版本编号
  pendingRouteVersionNo?: string // 待发布路线版本号
  pendingRouteVersionStatus?: ProRouteVersionLifecycleStatus // 待发布路线版本状态
  pendingRouteVersionCount?: number // 待发布候选版本数量
  scheduleRouteEnabled?: boolean // 工艺流程排产配置是否启用
  batchRouteEnabled?: boolean // 工艺流程批记录配置是否启用
  createTime?: Date // 创建时间
}

export interface ProRouteResourceCapacityBlockingIssueVO {
  code: string
  message?: string
  routeProcessId?: number
  workstationId?: number
  workstationCode?: string
  machineryId?: number
  machineryCode?: string
}

export interface ProRouteResourceCapacityMachineRowVO {
  workstationMachineId?: number
  machineryId?: number
  machineryCode?: string
  machineryName?: string
  quantity?: number
  standardHourlyCapacity?: number
  hourlyCapacity?: number
}

export interface ProRouteResourceCapacityWorkstationRowVO {
  workstationId?: number
  workstationCode?: string
  workstationName?: string
  productionLineId?: number
  productionLineName?: string
  shiftHours?: number
  resourceType?: 'MACHINE' | 'WORKER' | 'UNCONFIGURED' | string
  hourlyCapacity?: number
  workerQuantity?: number
  singleStandardHourlyCapacity?: number
  machineRows?: ProRouteResourceCapacityMachineRowVO[]
  blockingIssues?: ProRouteResourceCapacityBlockingIssueVO[]
}

export interface ProRouteResourceCapacityPreviewVO {
  routeProcessId: number
  processId?: number
  resourceCapacityHourly?: number
  capacitySource?: 'MACHINE' | 'WORKER' | 'UNCONFIGURED' | string
  workstationRows: ProRouteResourceCapacityWorkstationRowVO[]
  blockingIssues: ProRouteResourceCapacityBlockingIssueVO[]
}
export interface ProRouteCopyReqVO {
  dccProjectCodeId: number
  sourceRouteId: number
  sourceRouteVersionId: number
  targetCode: string
  targetName: string
}

export interface RouteDccProjectBindingVO {
  routeId: number
  dccProjectCodeId?: number | null
  version: number
  bound: boolean
  projectLocked: boolean
}

export interface RouteDccProjectBindingSaveReqVO {
  routeId: number
  routeVersionId?: MesRouteId
  dccProjectCodeId: number
  expectedVersion?: number
  confirmedProductItemIds: number[]
}

export interface ProRouteScheduleConfigVO {
  id?: number
  routeVersionId: MesRouteId
  routeProcessId: MesRouteId
  capacityMode: 'RESOURCE_CALCULATED' | 'MANUAL_OVERRIDE' | 'FINITE_HOURLY' | 'INFINITE_FORMULA'
  hourlyCapacity?: number
  shiftHours?: number
  standardShiftCapacity?: number
  infiniteDurationQuantityFactor?: number
  infiniteDurationBaseMinutes?: number
  nightShiftEnabled?: boolean
  calendarRuleId?: number
  configVersion?: string
  remark?: string
}

export type ProRouteVersionLifecycleStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'READY_TO_PUBLISH'
  | 'ACTIVE'
  | 'SUPERSEDED'
  | 'REJECTED'
  | 'CANCELLED'
  | string

export interface ProRouteVersionVO {
  id: number
  routeId: number
  versionNo: string
  active: boolean
  lifecycleStatus: ProRouteVersionLifecycleStatus
  legacyProductionConfigMissing?: boolean
  routeSnapshotSha256?: string
  sourceRouteVersionId?: number
  lastSavedBy?: number
  lastSavedUserName?: string
  submittedBy?: number
  submittedTime?: string
  approvalProcessInstanceId?: string
  publishedBy?: number
  publishedTime?: string
  remark?: string
}

export interface RouteVersionEditContext {
  routeVersionId: MesRouteId
  versionNo: string
  lifecycleStatus: ProRouteVersionLifecycleStatus
}

export interface RouteVersionNameVO {
  routeVersionId: MesRouteId
  routeId: MesRouteId
  name: string
  routeSnapshotSha256: string
}

export interface ProRouteVersionCreateReqVO {
  routeId: MesRouteId
  sourceRouteVersionId?: MesRouteId
  changeReason?: string
  migrateLegacyProductionConfig?: boolean
  missingOveragePercent?: number
}

export interface ProRouteVersionSubmitPublishReqVO {
  id: MesRouteId
}

export interface ProRouteVersionBlockerVO {
  routeVersionId: number
  publishable: boolean
  blockers: string[]
}

export type InternalProcessMapping = { mode: 'TIME' } | { mode: 'PIECE'; names: string[] }

export interface ProRouteProductionProcessConfigVO {
  internalProcessMapping?: InternalProcessMapping
  craftId?: number
  craftCode?: string
  craftFingerprint?: string
  craftDeviceIds?: number[]
  additionalCraftBindings?: Array<{
    craftId: number
    craftCode: string
    craftFingerprint: string
    craftDeviceIds: number[]
  }>
  routeProcessId: MesRouteId
  processId: number
  processCode?: string | null
  processName?: string | null
  sort?: number | null
  overagePercent?: number | null
  lossReasons?: Array<Record<string, unknown>>
  deviceSelectionGroups?: Array<Record<string, unknown>>
  parameterRules?: Array<Record<string, unknown>>
}

export interface ProRouteProductionProcessConfigSnapshotVO {
  routeVersionId: MesRouteId
  routeSnapshotSha256: string
  schemaVersion: number
  productionProcessConfigs: ProRouteProductionProcessConfigVO[]
}

export interface ProRouteProductionProcessConfigSaveReqVO {
  routeVersionId: MesRouteId
  expectedRouteSnapshotSha256: string
  schemaVersion: number
  productionProcessConfigs: ProRouteProductionProcessConfigVO[]
}

// MES 工艺路线导入结果
export interface ProRouteImportResultVO {
  routeCount: number
  processCreatedCount: number
  processReusedCount: number
  routeProcessCount: number
  routeCodes: string[]
}

// MES 工艺路线多 Sheet Excel 导入结果
export interface ProRouteWorkbookImportResultVO {
  routeCount: number
  routeProcessCount: number
  routeProductCount: number
  routeProductBomCount: number
  routeCodes: string[]
}

export type ProRouteProcessTemplateImportMode = 'REBUILD' | 'UPGRADE'

export interface ProRouteProcessTemplateImportResultVO {
  routeId: MesRouteId
  routeCode: string
  routeName: string
  importMode: ProRouteProcessTemplateImportMode
  routeVersionId?: MesRouteId
  routeVersionNo?: string
  routeProcessCount: number
  processNames: string[]
}

export interface RouteFlowNodeVO {
  routeProcessId: MesRouteId
  processId: number
  processCode?: string
  processName?: string
  sopFileUrl?: string | null
  routeProcessWorkstationId?: MesRouteId
  workstationId?: MesRouteId
  workstationCode?: string
  workstationName?: string
  sort?: number
  x?: number
  y?: number
  linkType?: number
  prepareTime?: number
  waitTime?: number
  colorCode?: string
  keyFlag?: boolean
  checkFlag?: boolean
  resourceStatus?: string
}

export interface RouteFlowEdgeVO {
  id?: number
  sourceRouteProcessId: MesRouteId
  targetRouteProcessId: MesRouteId
  relationType?: 'NORMAL'
}

export type RouteFlowBoundaryType = 'START' | 'END'

export interface RouteFlowBoundaryEdgeVO {
  boundaryType: RouteFlowBoundaryType
  routeProcessId: MesRouteId
  sort?: number
}

export interface RouteFlowLayoutVO {
  routeProcessId: MesRouteId
  x: number
  y: number
  width?: number
  height?: number
}

export interface RouteFlowValidationMessageVO {
  level: 'ERROR' | 'WARN' | string
  code: string
  message: string
  routeProcessIds?: MesRouteId[]
  edgeIds?: number[]
}

export interface RouteFlowValidationVO {
  valid: boolean
  validationStatus: 'EMPTY_PROCESS' | 'UNINITIALIZED' | 'INVALID' | 'VALID' | string
  graphVersion: number
  validationMessages: RouteFlowValidationMessageVO[]
  cyclePaths?: MesRouteId[][]
  invalidRouteProcessIds?: MesRouteId[]
  invalidEdgeIds?: number[]
  routeProcessIdMap?: Record<string, MesRouteId>
}

import type { VersionFile } from '@/api/mes/versionFile'

export interface RouteFlowGraphVO extends RouteFlowValidationVO {
  productionRecord?: VersionFile
  routeId: number
  nodes: RouteFlowNodeVO[]
  edges: RouteFlowEdgeVO[]
  boundaryEdges: RouteFlowBoundaryEdgeVO[]
}

export interface RouteFlowGraphSaveReqVO {
  productionRecord?: VersionFile
  routeId: MesRouteId
  routeVersionId?: MesRouteId
  graphVersion: number
  productionProcessConfig?: ProRouteProductionProcessConfigSaveReqVO
  edges: RouteFlowEdgeVO[]
  boundaryEdges: RouteFlowBoundaryEdgeVO[]
  layouts: RouteFlowLayoutVO[]
  routeProcessCreates?: RouteFlowRouteProcessCreateReqVO[]
  routeProcessUpdates?: RouteFlowRouteProcessUpdateReqVO[]
  routeProcessDeletes?: MesRouteId[]
  sopBindings?: Array<{ routeProcessId: MesRouteId; processId: number; sopFileUrl: string | null; deletedSopFileUrl?: string; deleteReason?: string }>
}

export interface RouteFlowRouteProcessCreateReqVO {
  clientRouteProcessId: MesRouteId
  routeId: MesRouteId
  processId: number
  sort: number
  linkType?: number
  prepareTime?: number
  waitTime?: number
  colorCode?: string
  keyFlag?: boolean
  checkFlag?: boolean
  remark?: string
}

export interface RouteFlowRouteProcessUpdateReqVO {
  id: MesRouteId
  routeId: MesRouteId
  processId: number
  sort: number
  workstationId?: MesRouteId
  keyFlag?: boolean
  checkFlag?: boolean
}

export const PRO_ROUTE_IMPORT_INTGY_MD_URL = '/mes/pro/route/import-intgy-md'
export const PRO_ROUTE_IMPORT_SHEET1_XLSX_URL = '/mes/pro/route/import-sheet1-xlsx'
export const PRO_ROUTE_IMPORT_WORKBOOK_XLSX_URL = '/mes/pro/route/import-workbook-xlsx'
export const PRO_ROUTE_EXPORT_PROCESS_TEMPLATE_XLSX_URL =
  '/mes/pro/route/export-process-template-xlsx'
export const PRO_ROUTE_IMPORT_PROCESS_TEMPLATE_XLSX_URL =
  '/mes/pro/route/import-process-template-xlsx'
export const PRO_ROUTE_VERSION_BASE_URL = '/mes/pro/route-version'

// MES 工艺路线 API
export interface RouteFullFlowReadinessVO {
  routeId: MesRouteId
  routeVersionId?: MesRouteId
  versionNo?: string
  checkedAt: string
  overallStatus: 'BLOCKED' | 'PASS'
  items: Array<{
    stage: string
    name: string
    status: 'PASS' | 'BLOCKED'
    detail: string
    action: string
  }>
}

export interface RouteReleaseOwnerVO {
  role: { id: number; name: string }
  users: Array<{ id: number; username: string; nickname: string; status: number }>
}

export const ProRouteApi = {
  getReleaseOwner: async (code: string) => {
    return await request.get<RouteReleaseOwnerVO>({
      url: '/mes/pro/route/release-owner',
      params: { code },
      ignoreErrorMessage: true
    })
  },
  // 查询工艺路线分页
  getRoutePage: async (params: any) => {
    return await request.get({ url: `/mes/pro/route/page`, params })
  },

  // 查询工艺路线精简列表
  getRouteSimpleList: async () => {
    return await request.get({ url: `/mes/pro/route/simple-list` })
  },

  // 查询产品侧工艺路线绑定选择列表
  getRouteItemBindingList: async () => {
    return await request.get({ url: `/mes/pro/route/item-binding-list` })
  },

  // 查询工艺路线详情
  getRoute: async (id: MesRouteId, options?: RouteRequestOptions) => {
    return await request.get({ ...options, url: `/mes/pro/route/get?id=` + id })
  },

  // 新增工艺路线
  createRoute: async (data: ProRouteCreateReqVO, options: Record<string, unknown> = {}) => {
    return await request.post({ url: `/mes/pro/route/create`, data, ...options })
  },

  // 复制基础工艺路线并继承排产/批记录子配置
  copyRoute: async (data: ProRouteCopyReqVO, options: Record<string, unknown> = {}) => {
    return await request.post<number>({ url: `/mes/pro/route/copy`, data, ...options })
  },

  // 修改工艺路线
  updateRoute: async (data: ProRouteVO) => {
    return await request.put({ url: `/mes/pro/route/update`, data })
  },

  // 修改工艺路线状态
  updateRouteStatus: async (id: number, status: number) => {
    return await request.put({ url: `/mes/pro/route/update-status?id=` + id + `&status=` + status })
  },

  // 删除工艺路线
  deleteRoute: async (id: number) => {
    return await request.delete({ url: `/mes/pro/route/delete?id=` + id })
  },

  // 查询工艺路线 DCC 项目代码关系
  getRouteDccProjectBinding: async (routeId: MesRouteId) => {
    return await request.get<RouteDccProjectBindingVO>({
      url: `/mes/pro/route/dcc-project-binding`,
      params: { routeId }
    })
  },

  // 保存工艺路线 DCC 项目代码关系
  saveRouteDccProjectBinding: async (data: RouteDccProjectBindingSaveReqVO) => {
    return await request.put<RouteDccProjectBindingVO>({
      url: `/mes/pro/route/dcc-project-binding`,
      data
    })
  },

  // 解除工艺路线 DCC 项目代码关系
  deleteRouteDccProjectBinding: async (routeId: MesRouteId, expectedVersion?: number) => {
    return await request.delete<RouteDccProjectBindingVO>({
      url: `/mes/pro/route/dcc-project-binding`,
      params: { routeId, expectedVersion }
    })
  },

  // 导出工艺路线 Excel
  exportRoute: async (params: any) => {
    return await request.download({ url: `/mes/pro/route/export-excel`, params })
  },

  // 导出可导入的多 Sheet 工艺路线 Excel
  exportRouteImportWorkbook: async (params: any = {}) => {
    return await request.download({ url: `/mes/pro/route/export-import-xlsx`, params })
  },

  // 导出员工工序模板
  exportRouteProcessTemplate: async (routeId: MesRouteId) => {
    return await request.download({
      url: PRO_ROUTE_EXPORT_PROCESS_TEMPLATE_XLSX_URL,
      params: { routeId }
    })
  },

  // 导入 IntGY Markdown 工艺路线
  importIntGyMarkdown: async (data: FormData) => {
    const result = await request.upload<{ data: ProRouteImportResultVO }>({
      url: PRO_ROUTE_IMPORT_INTGY_MD_URL,
      data
    })
    return result.data
  },

  // 导入 Sheet1 Excel 工艺路线
  importSheet1Excel: async (data: FormData) => {
    const result = await request.upload<{ data: ProRouteImportResultVO }>({
      url: PRO_ROUTE_IMPORT_SHEET1_XLSX_URL,
      data
    })
    return result.data
  },

  // 导入多 Sheet 工艺路线 Excel
  importRouteWorkbookExcel: async (data: FormData) => {
    const result = await request.upload<{ data: ProRouteWorkbookImportResultVO }>({
      url: PRO_ROUTE_IMPORT_WORKBOOK_XLSX_URL,
      data
    })
    return result.data
  },

  // 导入员工工序模板
  importRouteProcessTemplate: async (data: FormData) => {
    const result = await request.upload<{ data: ProRouteProcessTemplateImportResultVO }>({
      url: PRO_ROUTE_IMPORT_PROCESS_TEMPLATE_XLSX_URL,
      data
    })
    return result.data
  },

  // 查询路线排产配置
  getScheduleConfigListByRouteVersion: async (routeVersionId: MesRouteId) => {
    return await request.get<ProRouteScheduleConfigVO[]>({
      url: `/mes/pro/route-schedule-config/list-by-route-version?routeVersionId=${routeVersionId}`
    })
  },

  // 预览路线工序资源计算产能
  getScheduleResourcePreview: async (routeProcessId: number) => {
    return await request.get<ProRouteResourceCapacityPreviewVO>({
      url: `/mes/pro/route-schedule-config/resource-preview`,
      params: { routeProcessId }
    })
  },
  // 保存路线排产配置
  saveScheduleConfig: async (
    data: ProRouteScheduleConfigVO,
    options: Record<string, unknown> = {}
  ) => {
    return await request.post({ url: `/mes/pro/route-schedule-config/save`, data, ...options })
  },

  checkRouteFullFlowReadiness: async (routeId: MesRouteId, routeVersionId?: MesRouteId) => {
    return await request.get<RouteFullFlowReadinessVO>({
      url: '/mes/pro/route-process-flow/full-flow-readiness',
      params: { routeId, routeVersionId },
      ignoreErrorMessage: true
    })
  },

  // 查询工艺路线工序流转关系图
  getRouteProcessFlowGraph: async (routeId: MesRouteId, routeVersionId?: MesRouteId) => {
    return await request.get<RouteFlowGraphVO>({
      url: `/mes/pro/route-process-flow/get`,
      params: { routeId, routeVersionId }
    })
  },

  // 校验工艺路线工序流转关系图
  validateRouteProcessFlowGraph: async (
    data: RouteFlowGraphSaveReqVO,
    options: Record<string, unknown> = {}
  ) => {
    return await request.post<RouteFlowValidationVO>({
      url: `/mes/pro/route-process-flow/validate`,
      data,
      ...options
    })
  },

  // 保存工艺路线工序流转关系图
  saveRouteProcessFlowGraph: async (
    data: RouteFlowGraphSaveReqVO,
    options: Record<string, unknown> = {}
  ) => {
    return await request.post<RouteFlowValidationVO>({
      url: `/mes/pro/route-process-flow/save`,
      data,
      ...options
    })
  },

  // 查询工艺路线版本列表
  getRouteVersionList: async (routeId: MesRouteId, options?: RouteRequestOptions) => {
    return await request.get<ProRouteVersionVO[]>({
      ...options,
      url: `${PRO_ROUTE_VERSION_BASE_URL}/list-by-route`,
      params: { routeId }
    })
  },

  // 查询工艺路线版本详情
  getRouteVersion: async (id: MesRouteId) => {
    return await request.get<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/get`,
      params: { id }
    })
  },

  migrateProductionConfig: async (data: {
    routeVersionId: MesRouteId
    expectedRouteSnapshotSha256: string
    missingOveragePercent?: number
  }) => request.post<ProRouteVersionVO>({
    url: `${PRO_ROUTE_VERSION_BASE_URL}/production-process-config/migrate`,
    data
  }),

  getRouteLossCoefficient: async (id: MesRouteId) => request.get<{
    routeVersionId: MesRouteId
    routeSnapshotSha256: string
    lossCoefficient: number
  }>({ url: `${PRO_ROUTE_VERSION_BASE_URL}/loss-coefficient`, params: { id } }),

  saveRouteLossCoefficient: async (data: {
    routeVersionId: MesRouteId
    expectedRouteSnapshotSha256: string
    lossCoefficient: number
  }) => request.post<boolean>({ url: `${PRO_ROUTE_VERSION_BASE_URL}/loss-coefficient/save`, data }),

  // 查询工艺路线版本生产工序配置
  getRouteProductionProcessConfig: async (id: MesRouteId) => {
    return await request.get<ProRouteProductionProcessConfigSnapshotVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/production-process-config`,
      params: { id }
    })
  },

  // 创建工艺路线候选版本
  createRouteCandidateVersion: async (data: ProRouteVersionCreateReqVO, options?: RouteRequestOptions) => {
    return await request.post<ProRouteVersionVO>({
      ...options,
      url: `${PRO_ROUTE_VERSION_BASE_URL}/create-candidate`,
      data
    })
  },

  // 保存工艺路线候选版本生产工序配置
  saveRouteProductionProcessConfig: async (data: ProRouteProductionProcessConfigSaveReqVO) => {
    return await request.post<boolean>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/production-process-config/save`,
      data
    })
  },

  getRouteVersionName: async (id: MesRouteId) => {
    return await request.get<RouteVersionNameVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/name`,
      params: { id }
    })
  },

  saveRouteVersionName: async (data: {
    routeVersionId: MesRouteId
    name: string
    expectedRouteSnapshotSha256: string
  }) => {
    return await request.post<{ previousRouteSnapshotSha256: string; routeSnapshotSha256: string }>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/name/save`,
      data
    })
  },

  // 查询候选版本发布阻断项
  getRouteVersionBlockers: async (id: MesRouteId) => {
    return await request.get<ProRouteVersionBlockerVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/blockers`,
      params: { id }
    })
  },

  // 提交工艺路线候选版本发布审批
  submitRouteCandidateVersion: async (id: MesRouteId) => {
    return await request.post<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/submit?id=${id}`
    })
  },

  // 撤回工艺路线候选版本审核
  withdrawRouteCandidateVersion: async (id: MesRouteId) => {
    return await request.post<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/withdraw?id=${id}`
    })
  },

  // 重新打开已驳回工艺路线候选版本
  reopenRouteCandidateVersion: async (id: MesRouteId) => {
    return await request.post<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/reopen?id=${id}`
    })
  },

  // 取消工艺路线候选版本
  cancelRouteCandidateVersion: async (id: MesRouteId, discardUnsavedOnly = false) => {
    return await request.post<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/cancel?id=${id}`,
      params: { discardUnsavedOnly }
    })
  },

  // 提交工艺路线候选版本并按发布策略执行
  submitAndPublishRouteCandidateVersion: async (data: ProRouteVersionSubmitPublishReqVO) => {
    return await request.post<ProRouteVersionVO>({
      url: `${PRO_ROUTE_VERSION_BASE_URL}/submit-publish?id=${data.id}`
    })
  }
}
