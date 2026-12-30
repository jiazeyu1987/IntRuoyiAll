import request from '@/config/axios'

export const editPermissions = {
  product: 'erp:product:update',
  stock: 'erp:data-stock:operate',
  bom: 'erp:data-bom:operate',
  material: 'erp:data-material:operate',
  pick: 'erp:data-pick:operate',
  replenish: 'erp:data-replenishment:operate',
  inventory: 'erp:data-inventory:operate',
  workorder: 'mes:pro-work-order:update'
} as const

export type EditResource = keyof typeof editPermissions

export interface EditHistoryEntry {
  id: string
  operatorId: string
  operatorName?: string
  createTime: string | number
  changes: {
    detailId?: string
    field: string
    before?: string | null
    after?: string | null
  }[]
}

export const getEditHistoryPage = (params: {
  resource: EditResource
  recordId: string | number
  pageNo: number
  pageSize: number
}): Promise<{ list: EditHistoryEntry[]; total: number }> =>
  request.get({ url: '/system/data-sync-edit-history/page', params })
