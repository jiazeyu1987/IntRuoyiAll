import type { DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'
import request from '@/config/axios'

export interface CraftParameter extends DeviceParameterRanges {
  parameterCode: string
  parameterName: string
  valueType: string
  unit?: string | null
  standardText: string
  lowerLimit?: number | null
  upperLimit?: number | null
  defaultValue?: number | null
  optionValuesJson?: string | null
  defaultText?: string | null
  decimalScale?: number | null
  sort?: number | null
}
export interface Craft {
  id: number
  code: string
  name: string
  processId: number
  parametersJson: string
  fingerprint: string
}
export interface CraftSave {
  id?: number
  name: string
  processId?: number
  parameters: CraftParameter[]
  expectedFingerprint?: string
  impactToken?: string
  requestId?: string
  reason: string
}
export interface CraftImpact {
  impactToken: string
  blockers: string[]
  warnings?: string[]
  newCraftCount?: number
  existingCraftCount?: number
  routes?: Array<{ routeId: number; routeName: string; routeCode: string; versionNo: string; nextVersionNo: string; nodes: Array<{ routeProcessId: number | string; processName?: string; processId: number | string; workshopName?: string }> }>
  sources?: Array<{
    routeId: number
    routeName: string
    routeProcessId: number | string
    processName: string
    parameters: CraftParameter[]
    schemeNo: number
    parameterCount: number
  }>
  before?: CraftParameter[]
  after?: CraftParameter[]
  beforeName?: string
  afterName?: string
  emptyNodeCount?: number
}
export interface CraftChange {
  id: number
  approvalScope?: 'ROUTE' | 'BATCH'
  approvalRequestId?: number
  craftId?: number
  changeType: string
  status: string
  reason: string
  beforeJson?: string
  afterJson?: string
  candidateIdsJson: string
  createTime: string
}
export interface CraftRegroupRequest {
  requestId: string
  mode: 'MERGE' | 'SPLIT'
  sourceIds: number[]
  targetIds: number[]
  reason: string
  assignments: Record<string, number>
  impactToken?: string
}
export interface CraftRegroupImpact {
  sources: Craft[]
  targets: Craft[]
  rows: Array<{key: string; route: string; version: string; node: string; device: string; sourceId: number; targetId?: number}>
  blockers: string[]
  complete: boolean
  impactToken: string
}
export const CraftApi = {
  regroupPreview: (data: CraftRegroupRequest): Promise<CraftRegroupImpact> =>
    request.post({ url: '/mes/pro/craft/regroup-preview', data }),
  regroup: (data: CraftRegroupRequest): Promise<CraftChange> =>
    request.post({ url: '/mes/pro/craft/regroup', data }),
  list: (processId?: number | string): Promise<Craft[]> =>
    request.get({ url: '/mes/pro/craft/list', params: { processId } }),
  create: (data: CraftSave): Promise<Craft> => request.post({ url: '/mes/pro/craft/create', data }),
  preview: (data: CraftSave): Promise<CraftImpact> =>
    request.post({ url: '/mes/pro/craft/preview', data }),
  updateAll: (data: CraftSave): Promise<CraftChange> =>
    request.post({ url: '/mes/pro/craft/update-all', data }),
  initializationPreview: (): Promise<CraftImpact> =>
    request.get({ url: '/mes/pro/craft/initialization-preview' }),
  initialize: (impactToken: string): Promise<CraftChange> =>
    request.post({ url: '/mes/pro/craft/initialize', params: { impactToken } }),
  changes: (): Promise<CraftChange[]> => request.get({ url: '/mes/pro/craft/changes' }),
  changeRoutes: (id: number): Promise<Array<{routeId: number | string; routeCode: string; routeName: string; versionNo: string; nextVersionNo: string; status: string}>> =>
    request.get({ url: '/mes/pro/craft/change-routes', params: { id } }),
  cancelChange: (id: number) =>
    request.post({ url: '/mes/pro/craft/cancel-change', params: { id } }),
  bind: (data: {
    routeVersionId: number | string
    routeProcessId: number | string
    bindings: Array<{ craftId: number; deviceIds: number[] }>
    expectedRouteSnapshotSha256: string
  }) => request.post({ url: '/mes/pro/craft/bind', data }),
  bindExisting: (data: {
    routeVersionId: number | string
    routeProcessId: number | string
    expectedRouteSnapshotSha256: string
  }) => request.post({ url: '/mes/pro/craft/bind-existing', data })
}
