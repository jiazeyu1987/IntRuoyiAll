import request from '@/config/axios'
import type { ControlledFileVO } from './workflow'
import type { DccFileTypeTaxonomyVO } from './fileTypeTaxonomies'
import { loadAllListPages } from '@/hooks/web/useListColumnFilter'

export const DCC_PROJECT_CODE_STATUS_ENABLE = 'ENABLE'
export const DCC_PROJECT_CODE_STATUS_DISABLE = 'DISABLE'

export interface DccProjectCodePageReqVO extends PageParam {
  listFilters?: string
  productMasterId?: number | string
  keyword?: string
  projectName?: string
  projectCode?: string
  productCode?: string
  projectLeader?: string
  category?: string
  priority?: string
  status?: string
  routeConfigured?: boolean
  mainBatchRecordConfigured?: boolean
  qaRegulationConfigured?: boolean
  requireDccProductCode?: boolean
  fileCountSort?: 'asc' | 'desc'
  routeStatusSort?: 'asc' | 'desc'
  qaRegulationStatusSort?: 'asc' | 'desc'
}

export interface DccProjectCodeRespVO {
  canReadProjectFiles?: boolean
  id: number
  productMasterId?: number | null
  docControlNo?: string | null
  projectName: string
  projectCode: string
  category?: string | null
  commissionedProduction?: string | null
  projectLeader?: string | null
  projectEngineer?: string | null
  storageLocation?: string | null
  priority?: string | null
  status: string
  associatedFileCount?: number | null
  batchRecordTotalRecognitionJson?: string | null
  createTime?: number
  updateTime?: number
  projectLeaderUserId?: number | null
  defaultAttributesJson?: string | null
}

export interface DccProjectCodeSaveReqVO {
  productMasterId?: number | null
  docControlNo?: string | null
  projectName: string
  projectCode?: string
  category?: string | null
  commissionedProduction?: string | null
  projectLeader?: string | null
  projectEngineer?: string | null
  storageLocation?: string | null
  priority?: string | null
  status: string
}

export interface DccProjectCodeUpdateReqVO extends DccProjectCodeSaveReqVO {
  id: number
}

export interface DccProjectAccessRuleRespVO {
  id?: number
  dccProjectCodeId?: number
  subjectType: string
  subjectId: number
  accessLevel: string
  active: boolean
  validFrom?: string | null
  expireTime?: string | null
  changeReason?: string | null
}

export interface DccProjectAccessRuleSaveReqVO {
  subjectType: string
  subjectId: number
  accessLevel: string
  active: boolean
  validFrom?: string | null
  expireTime?: string | null
  changeReason?: string | null
}

export interface DccProjectAccessRuleBatchSaveReqVO {
  rules: DccProjectAccessRuleSaveReqVO[]
}

export interface DccProjectCodeControlledFilePageReqVO extends PageParam {
  keyword?: string
  status?: string
}

export interface DccProjectFileTemplateItemRespVO {
  id: number
  projectCodeId: number
  fileTypeTaxonomyId?: number | null
  stageTaxonomyId: number
  stageName: string
  fileTypeNodeId: number
  fileTypeName: string
  taxonomyPath: string
  fileName: string
  sortOrder: number
  valid: boolean
  validationCode?: number | null
  validationMessage?: string | null
}

export interface DccProjectFileTemplateRespVO {
  projectCodeId: number
  taxonomyOptions: DccFileTypeTaxonomyVO[]
  items: DccProjectFileTemplateItemRespVO[]
}

export interface DccProjectFileTemplateItemSaveReqVO {
  fileTypeTaxonomyId?: number | null
  fileName: string
  sortOrder: number
}

export interface DccProjectFileTemplateSaveReqVO {
  items: DccProjectFileTemplateItemSaveReqVO[]
}

export interface DccProjectCodeAssociatedFileAiCategoryRespVO {
  fileId: number
  fileName?: string | null
  currentStage?: string | null
  currentFileType?: string | null
  targetStage?: string | null
  targetFileType?: string | null
  matched: boolean
  classificationStatus?: 'MATCHED' | 'UNCLASSIFIED' | 'AMBIGUOUS'
  classificationMessage?: string | null
}

export interface DccProjectCodeImportRowRespVO {
  rowNo: number
  docControlNo?: string | null
  projectName?: string | null
  projectCode?: string | null
  category?: string | null
  commissionedProduction?: string | null
  projectLeader?: string | null
  projectEngineer?: string | null
  storageLocation?: string | null
  priority?: string | null
  currentStatus?: string | null
  importAction: string
  failureReason?: string | null
}

export interface DccProjectCodeImportPreviewRespVO {
  batchId: number
  status: string
  totalCount: number
  createCount: number
  updateCount: number
  disableCount: number
  unchangedCount: number
  failureCount: number
  rows: DccProjectCodeImportRowRespVO[]
}

export interface DccProductOnboardingCreateReqVO {
  productMasterId?: number | null
  productCode?: string | null
  dccProductCode?: string | null
  productNameCn?: string | null
  productNameEn?: string | null
  modelSpecification?: string | null
  productCategory?: string | null
  docControlNo?: string | null
  projectName: string
  projectCode: string
  category?: string | null
  commissionedProduction?: string | null
  projectLeader?: string | null
  projectEngineer?: string | null
  storageLocation?: string | null
  priority?: string | null
}

export interface DccProductOnboardingRespVO extends DccProductOnboardingCreateReqVO {
  id: number
  status: string
  applicantUserId?: number | null
  approverUserId?: number | null
  approvedTime?: number | null
  generatedProjectCodeId?: number | null
  rejectReason?: string | null
  createTime?: number
  updateTime?: number
}

interface UploadCommonResult<T> {
  data: T
}

export const getProjectCodePage = async (
  params: DccProjectCodePageReqVO
): Promise<PageResult<DccProjectCodeRespVO[]>> => {
  return await request.get({ url: '/dcc/project-codes/page', params })
}

/** Dropdowns need every authorized match, including projects beyond the first page. */
export const getProjectCodeOptions = async (
  params: Omit<DccProjectCodePageReqVO, 'pageNo' | 'pageSize'> = {}
): Promise<DccProjectCodeRespVO[]> =>
  loadAllListPages<DccProjectCodeRespVO>((pagination) => getProjectCodePage({ ...params, ...pagination }))

export const getProjectCode = async (id: number | string): Promise<DccProjectCodeRespVO> => {
  return await request.get({ url: `/dcc/project-codes/${id}` })
}

export const createProjectCode = async (data: DccProjectCodeSaveReqVO): Promise<number> => {
  return await request.post({ url: '/dcc/project-codes/create', data })
}

export const updateProjectCode = async (data: DccProjectCodeUpdateReqVO): Promise<boolean> => {
  return await request.put({ url: '/dcc/project-codes/update', data })
}

export const deleteProjectCode = async (id: number): Promise<boolean> => {
  return await request.delete({ url: `/dcc/project-codes/delete?id=${id}` })
}

export const getProjectCodeAccessRules = async (
  projectCodeId: number | string
): Promise<DccProjectAccessRuleRespVO[]> => {
  return await request.get({ url: `/dcc/project-codes/${projectCodeId}/access-rules` })
}

export const replaceProjectCodeAccessRules = async (
  projectCodeId: number | string,
  data: DccProjectAccessRuleBatchSaveReqVO
): Promise<DccProjectAccessRuleRespVO[]> => {
  return await request.put({ url: `/dcc/project-codes/${projectCodeId}/access-rules`, data })
}

/** Read-only project navigation metadata; never requires taxonomy maintenance authority. */
export const getProjectCodeFileTaxonomies = async (id: number | string): Promise<DccFileTypeTaxonomyVO[]> => {
  return await request.get({ url: `/dcc/project-codes/${id}/file-taxonomies` })
}

export const getProjectCodeControlledFilesPage = async (
  id: number | string,
  params: DccProjectCodeControlledFilePageReqVO
): Promise<PageResult<ControlledFileVO[]>> => {
  return await request.get({ url: `/dcc/project-codes/${id}/controlled-files/page`, params })
}

export const getProjectCodeFileTemplate = async (
  projectCodeId: number | string
): Promise<DccProjectFileTemplateRespVO> => {
  const result = await request.get<DccProjectFileTemplateRespVO>({ url: `/dcc/project-codes/${projectCodeId}/file-template` })
  if (!Array.isArray(result.items) || result.items.some(item =>
    typeof item.valid !== 'boolean' || (!item.valid && !item.validationMessage?.trim())
  )) {
    throw new Error('项目文件模板缺少有效性或失效原因，无法安全使用')
  }
  return result
}

export const replaceProjectCodeFileTemplate = async (
  projectCodeId: number | string,
  data: DccProjectFileTemplateSaveReqVO
): Promise<DccProjectFileTemplateRespVO> => {
  return await request.put({ url: `/dcc/project-codes/${projectCodeId}/file-template`, data })
}

export const getProjectCodeAssociatedFileAiCategoryCandidates = async (
  id: number | string
): Promise<DccProjectCodeAssociatedFileAiCategoryRespVO[]> => {
  return await request.get({
    url: `/dcc/project-codes/${id}/associated-files/ai-category-candidates`
  })
}

export const classifyProjectCodeAssociatedFileByAi = async (
  id: number | string,
  fileId: number | string
): Promise<DccProjectCodeAssociatedFileAiCategoryRespVO> => {
  return await request.post({
    url: `/dcc/project-codes/${id}/associated-files/${fileId}/ai-category`
  })
}

export const exportProjectCodeExcel = async (params: DccProjectCodePageReqVO) => {
  return await request.download({ url: '/dcc/project-codes/export-excel', params })
}

export const getProjectCodeImportTemplate = async () => {
  return await request.download({ url: '/dcc/project-codes/import-template' })
}

export const importProjectCodePreview = async (
  file: File
): Promise<DccProjectCodeImportPreviewRespVO> => {
  const data = new FormData()
  data.append('file', file)
  const result = await request.upload<UploadCommonResult<DccProjectCodeImportPreviewRespVO>>({
    url: '/dcc/project-codes/import-preview',
    data
  })
  return result.data
}

export const importProjectCodeConfirm = async (
  batchId: number
): Promise<DccProjectCodeImportPreviewRespVO> => {
  return await request.post({ url: '/dcc/project-codes/import-confirm', data: { batchId } })
}

export const createProductOnboardingRequest = async (
  data: DccProductOnboardingCreateReqVO
): Promise<number> => {
  return await request.post({ url: '/dcc/product-onboarding-requests/create', data })
}

export const getPendingProductOnboardingRequests = async (): Promise<DccProductOnboardingRespVO[]> => {
  return await request.get({ url: '/dcc/product-onboarding-requests/pending' })
}

export const approveProductOnboardingRequest = async (
  id: number | string
): Promise<DccProductOnboardingRespVO> => {
  return await request.post({ url: `/dcc/product-onboarding-requests/${id}/approve` })
}
