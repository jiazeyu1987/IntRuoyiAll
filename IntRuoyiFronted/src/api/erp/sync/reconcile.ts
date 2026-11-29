import request from '@/config/axios'
export interface MaterialCheckRow {
  key: string
  status: 'LOCAL_MISSING' | 'SOURCE_MISSING' | 'MATCH' | 'DUPLICATE' | 'DIFFERENT'
  sourceCount: number
  localCount: number
  fields: string[]
}
export interface MaterialReport { scope: string; rows: MaterialCheckRow[] }
export const reconcileMaterial = (keys: string[], scope?: string): Promise<MaterialReport> =>
  request.post({ url: '/erp/kingdee-sync/reconcile/material/' + (scope ? 'fill' : 'check'), data: { keys, scope } })
