import request from '@/config/axios'
import type { MesRouteId } from './index'

export interface CheckVersion {
  id: string
  number: string
  draft: boolean
}
export interface RecordCheckChoices {
  project: string
  routes: CheckVersion[]
  regulations: CheckVersion[]
}
export interface RecordDifference {
  id: number
  category: string
  process: string
  field: string
  status: string
  location: string
  original: string
  document: string
  current: string
  reason: string
  action: string
}
export interface CheckReport {
  project: string
  route: string
  regulation: string
  fingerprint: string
  productionHash: string
  inspectionHash: string
  rows: RecordDifference[]
}
export interface CheckReceipt {
  routeDraft?: string
  regulationDraft?: string
  count: number
}
const base = '/mes/pro/route-record-check'
export const getCheckChoices = (routeId: MesRouteId): Promise<RecordCheckChoices> =>
  request.get({ url: `${base}/choices`, params: { routeId } })
export const inspectRecords = async (data: FormData) =>
  (await request.upload<{ data: CheckReport }>({ url: `${base}/preview`, data, timeout: 90000 }))
    .data
export const saveRecordChanges = async (data: FormData) =>
  (await request.upload<{ data: CheckReceipt }>({ url: `${base}/draft`, data, timeout: 90000 }))
    .data
