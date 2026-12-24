import request from '@/config/axios'
import type { MesPqcProductionReleasePageItemRespVO, ReleaseOrderException } from './index'

type RehearsalStage = 'pqc' | 'market'
export interface RehearsalItem {
  applicationId: number | string
  pqcReleaseWorkTaskId: string
  batchExecutionId: string
  workOrderCode: string
  batchCode: string
  version: number
  exceptions: ReleaseOrderException[]
  productionSignatureId?: string
  marketSignatureId?: string
}

const base = '/mes/pro/production-release/rehearsal'
const validId = (id: unknown) => /^[1-9]\d*$/.test(String(id))

const requireItem = (item: RehearsalItem) => {
  if (
    !item ||
    !validId(item.applicationId) ||
    !validId(item.pqcReleaseWorkTaskId) ||
    !validId(item.batchExecutionId) ||
    !item.workOrderCode ||
    !item.batchCode ||
    !Number.isInteger(item.version) ||
    item.version < 1 ||
    !Array.isArray(item.exceptions) ||
    (item.productionSignatureId != null && !validId(item.productionSignatureId)) ||
    (item.marketSignatureId != null &&
      (!validId(item.marketSignatureId) || !item.productionSignatureId))
  ) {
    throw new Error('签名记录不完整，请刷新核对。')
  }
}

const sameSubject = (
  item: RehearsalItem,
  row: RehearsalItem | MesPqcProductionReleasePageItemRespVO
) =>
  String(item.applicationId) === String(row.applicationId) &&
  item.pqcReleaseWorkTaskId === String(row.pqcReleaseWorkTaskId) &&
  item.batchExecutionId === String(row.batchExecutionId) &&
  item.workOrderCode === row.workOrderCode &&
  item.batchCode === row.batchCode &&
  item.version === row.version

export const getRehearsals = async (stage: RehearsalStage, isCurrent: () => boolean) => {
  const items = await request.get<RehearsalItem[]>({
    url: base + '/' + stage,
    isRequestContextCurrent: isCurrent,
    ignoreErrorMessage: true
  })
  if (!Array.isArray(items)) throw new Error('未能核对放行设置，请刷新。')
  items.forEach(requireItem)
  return items
}

export const productionRehearsal = (
  items: RehearsalItem[],
  row: MesPqcProductionReleasePageItemRespVO
) => {
  const matches = items.filter((item) => String(item.applicationId) === String(row.applicationId))
  if (!matches.length) return
  requireItem(matches[0])
  if (matches.length !== 1 || !sameSubject(matches[0], row)) {
    throw new Error('生产申请或任务已变化，请刷新核对。')
  }
  return matches[0]
}

export const currentMarketRehearsal = async (item: RehearsalItem, isCurrent: () => boolean) => {
  const items = await getRehearsals('market', isCurrent)
  const current = items.find((candidate) => sameSubject(candidate, item))
  if (
    !current?.productionSignatureId ||
    current.productionSignatureId !== item.productionSignatureId ||
    current.marketSignatureId
  ) {
    throw new Error('上市签名状态或办理权限已变化，请刷新核对。')
  }
  return current
}

export const signRehearsal = async (
  stage: RehearsalStage,
  item: RehearsalItem,
  signaturePassword: string,
  approvalOpinion: string,
  isCurrent: () => boolean,
  fields: import('@/components/SignatureCredentialInput/signatureTime').SignatureFields
) => {
  requireItem(item)
  if (item.marketSignatureId || (stage === 'pqc') === !!item.productionSignatureId) {
    throw new Error('签名阶段已变化，请刷新核对。')
  }
  const { applicationId, pqcReleaseWorkTaskId, batchExecutionId, version } = item
  const receipt = await request.post<RehearsalItem>({
    url: base + '/' + stage,
    data: { applicationId, pqcReleaseWorkTaskId, batchExecutionId, version, ...fields, signaturePassword, approvalOpinion },
    skipAuthRefreshReplay: true,
    ignoreErrorMessage: true,
    isRequestContextCurrent: isCurrent
  })
  requireItem(receipt)
  if (
    !sameSubject(receipt, item) ||
    !receipt.productionSignatureId ||
    (stage === 'pqc'
      ? !!receipt.marketSignatureId
      : !receipt.marketSignatureId || receipt.productionSignatureId !== item.productionSignatureId)
  ) {
    throw new Error('未收到匹配的签名回执，请刷新核对。')
  }
  return receipt
}
