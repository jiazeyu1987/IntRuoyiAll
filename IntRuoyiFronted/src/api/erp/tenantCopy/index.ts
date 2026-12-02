import request from '@/config/axios'

export interface ErpTenantCopyRequest {
  sourceTenantId: number
  targetTenantId: number
}

export interface ErpTenantCopyResult extends ErpTenantCopyRequest {
  sourceTenantName: string
  targetTenantName: string
  tables: { table: string; label: string; count: number }[]
  total: number
  copied: boolean
}

export const previewErpTenantCopy = (data: ErpTenantCopyRequest) =>
  request.post<ErpTenantCopyResult>({ url: '/erp/tenant-copy/preview', data })

export const executeErpTenantCopy = (data: ErpTenantCopyRequest) =>
  request.post<ErpTenantCopyResult>({ url: '/erp/tenant-copy/execute', data, timeout: 3720000 })
