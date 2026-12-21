import request from '@/config/axios'
import type { ReleaseOrderException } from './index'

export type RehearsalStage = 'pqc' | 'market'
export interface RehearsalItem {
  applicationId: number
  workOrderCode: string
  batchCode: string
  version: number
  exceptions: ReleaseOrderException[]
  productionSignatureId?: string
  marketSignatureId?: string
}

const base = '/mes/pro/production-release/rehearsal'
export const rehearsalEnabled = () => request.get<boolean>({ url: `${base}/enabled` })
export const getRehearsals = (stage: RehearsalStage) =>
  request.get<RehearsalItem[]>({ url: `${base}/${stage}` })
export const signRehearsal = (
  stage: RehearsalStage,
  item: RehearsalItem,
  signaturePassword: string
) =>
  request.post<RehearsalItem>({
    url: `${base}/${stage}`,
    data: { applicationId: item.applicationId, version: item.version, signaturePassword }
  })
