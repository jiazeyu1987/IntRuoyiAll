import request from '@/config/axios'

const base = '/erp/tenant-copy/clone'

export interface CloneOption {
  code: string
  label: string
  group: string
  requires: string[]
}

export interface CloneTemplate {
  id: number
  name: string
  scopes: string[]
}

export interface CloneCatalog {
  options: CloneOption[]
  templates: CloneTemplate[]
  targets: { id: number; name: string }[]
}

export interface NewTenant {
  name: string
  packageId?: number
  contactName: string
  contactMobile: string
  username: string
  password: string
  accountCount: number
  expireTime: string
  status: 0
}

export interface CloneRequest {
  sourceTenantId: number
  targetTenantId?: number
  newTenant?: NewTenant
  scopes: string[]
}

export interface CloneResult {
  sourceTenantId: number
  sourceName: string
  targetTenantId?: number
  targetName: string
  tables: { table: string; label: string; count: number }[]
  total: number
  notices: string[]
  previewId?: string
  copied: boolean
}

export const getCloneCatalog = () => request.get<CloneCatalog>({ url: `${base}/catalog` })
export const saveCloneTemplate = (name: string, scopes: string[]) =>
  request.post<boolean>({ url: `${base}/template`, data: { name, scopes } })
export const deleteCloneTemplate = (id: number) =>
  request.delete<boolean>({ url: `${base}/template`, params: { id } })
export const previewClone = (data: CloneRequest) =>
  request.post<CloneResult>({ url: `${base}/preview`, data, timeout: 660000 })
export const executeClone = (data: CloneRequest & { previewId: string }) =>
  request.post<CloneResult>({ url: `${base}/execute`, data, timeout: 8160000 })
