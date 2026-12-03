import type { DccProjectReviewerConfiguration, DccProjectProductCreateRespVO } from '@/api/dcc/controlledFile/projectProductRequests'

export const projectRequestStatusLabel = (status: string | null | undefined): string => {
  switch (status) {
    case 'PENDING_REVIEW': return '待审核'
    case 'PENDING_APPROVAL': return '待批准'
    case 'REJECTED': return '已驳回'
    case 'WRITING': return '写入中'
    case 'COMPLETED': return '已完成'
    case 'WRITE_FAILED': return '写入失败'
    case null:
    case undefined:
    case '': return '--'
    default: return '未配置中文状态'
  }
}

const validIdentity = (value: unknown): value is string | number => {
  if (typeof value !== 'string' && typeof value !== 'number') return false
  if (typeof value === 'number' && !Number.isSafeInteger(value)) return false
  return /^[1-9][0-9]*$/.test(String(value)) && BigInt(value) <= 9223372036854775807n
}

export const reviewerIdentity = (value: unknown): string => {
  if (!validIdentity(value)) throw new Error('审核账号关联信息无效，请重新选择审核账号。')
  return String(value)
}

export const parseReviewerConfiguration = (value: DccProjectReviewerConfiguration): DccProjectReviewerConfiguration => {
  if (!value || typeof value.configured !== 'boolean' || typeof value.enabled !== 'boolean')
    throw new Error('审核人配置响应不完整')
  if (!value.configured) {
    if (value.enabled || value.reviewerUserId !== null || value.reviewerUsername !== null || value.reviewerNickname !== null)
      throw new Error('审核人配置状态不一致')
    return { ...value }
  }
  if (typeof value.reviewerUsername !== 'string' || !value.reviewerUsername.trim() ||
      typeof value.reviewerNickname !== 'string' || !value.reviewerNickname.trim())
    throw new Error('审核人配置缺少正式账号信息')
  return { ...value, reviewerUserId: reviewerIdentity(value.reviewerUserId) }
}

export const requireConfiguredReviewer = (value: DccProjectReviewerConfiguration): DccProjectReviewerConfiguration => {
  const result = parseReviewerConfiguration(value)
  if (!result.configured) throw new Error('请先配置项目及产品创建审核人')
  if (!result.enabled) throw new Error('配置的审核人账号未启用，请重新配置')
  return result
}

export const canReviewProjectProduct = (
  row: { status: string; configuredReviewerUserId?: string | number | null },
  actorId: unknown
): boolean => row.status === 'PENDING_REVIEW' && validIdentity(actorId) &&
  validIdentity(row.configuredReviewerUserId) && String(actorId) === String(row.configuredReviewerUserId)

export const projectRequestContract = (row: Pick<DccProjectProductCreateRespVO,
  'reviewContract' | 'reviewerRoleId' | 'reviewerRoleCode' | 'configuredReviewerUserId'
  | 'configuredReviewerUsername' | 'configuredReviewerNickname' | 'canReview' | 'status'>): 'DIRECT_CREATE_V1' | 'ROLE_SINGLE_REVIEW_V1' | 'LEGACY' => {
  if (row.reviewContract === 'DIRECT_CREATE_V1') {
    if (row.status !== 'COMPLETED' || row.canReview === true || row.reviewerRoleId != null || row.reviewerRoleCode != null
      || row.configuredReviewerUserId != null || row.configuredReviewerUsername != null || row.configuredReviewerNickname != null)
      throw new Error('直接创建记录状态或审核字段不一致')
    return 'DIRECT_CREATE_V1'
  }
  if (row.reviewContract == null) {
    if (row.reviewerRoleId != null || row.reviewerRoleCode != null) throw new Error('历史项目申请的角色审核规则不完整，请联系管理员检查审核配置。')
    return 'LEGACY'
  }
  if (row.reviewContract !== 'ROLE_SINGLE_REVIEW_V1' || row.reviewerRoleCode !== 'dcc_project_reviewer'
    || typeof row.reviewerRoleId !== 'string' || !validIdentity(row.reviewerRoleId) || typeof row.canReview !== 'boolean'
    || row.configuredReviewerUserId != null || row.configuredReviewerUsername != null || row.configuredReviewerNickname != null
    || !['PENDING_REVIEW', 'WRITING', 'COMPLETED', 'REJECTED'].includes(row.status)
    || (row.status !== 'PENDING_REVIEW' && row.canReview)) throw new Error('项目申请的角色审核规则缺失或不一致，请联系管理员检查审核配置。')
  return 'ROLE_SINGLE_REVIEW_V1'
}

export interface ProjectRequestAccess { query: boolean; review: boolean; update: boolean; admin: boolean }
export const canHandleProjectRequest = (row: DccProjectProductCreateRespVO, actor: unknown,
  action: 'review' | 'approve' | 'retry', access: ProjectRequestAccess): boolean => {
  if (!row || !validIdentity(row.id) || !validIdentity(actor) || !access.query) return false
  try {
    if (projectRequestContract(row) === 'DIRECT_CREATE_V1') return false
    if (projectRequestContract(row) === 'ROLE_SINGLE_REVIEW_V1')
      return action === 'review' && row.status === 'PENDING_REVIEW' && row.canReview === true && access.review
    if (!access.update) return false
    if (action === 'review') return canReviewProjectProduct(row, actor)
    return access.admin && (action === 'approve' ? row.status === 'PENDING_APPROVAL' : row.status === 'WRITE_FAILED')
  } catch { return false }
}
