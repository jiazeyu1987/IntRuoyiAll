import request from '@/config/axios'

export interface ErpInventoryListVO {
  id: number
  sourceFormId: string
  editVersion?: string
  quantityText?: string
  materialNumber: string
  materialName: string
  materialSpecification: string | null
  warehouseNumber: string
  warehouseName: string
  lotNumber: string
  unitName: string | null
  quantity: number
  stockOrgNumber: string
  stockOrgName: string
  sourceModifyTime: string
  lastSyncTime: string
}

export type ErpInventoryListCreateReq = Pick<ErpInventoryListVO,
  'materialNumber' | 'materialName' | 'materialSpecification' | 'warehouseNumber' |
  'warehouseName' | 'lotNumber' | 'unitName' | 'stockOrgNumber' | 'stockOrgName'> & { quantity: string }

export interface ErpInventoryListUpdateReq {
  id: number
  editVersion: string
  materialName: string
  materialSpecification: string | null
  warehouseName: string
  unitName: string | null
  quantity: string
  stockOrgName: string
}

export const ErpInventoryListApi = {
  get: async (id: number): Promise<ErpInventoryListVO & { editVersion: string; quantityText: string }> => {
    return await request.get({ url: `/erp/inventory-list/get`, params: { id } })
  },
  delete: async (id: number) => {
    return await request.delete({ url: `/erp/inventory-list/delete`, params: { id } })
  },
  update: async (data: ErpInventoryListUpdateReq) => {
    return await request.put({ url: `/erp/inventory-list/update`, data })
  },
  create: async (data: ErpInventoryListCreateReq) => {
    return await request.post({ url: `/erp/inventory-list/create`, data })
  },
  getPage: async (params: any) => {
    return await request.get({ url: `/erp/inventory-list/page`, params })
  }
}
