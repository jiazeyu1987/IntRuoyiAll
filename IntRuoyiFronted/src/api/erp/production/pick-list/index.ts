import request from '@/config/axios'
import type {
  ProductionMaterialDocumentCreateRequest,
  ProductionMaterialDocumentUpdateRequest,
  ProductionMaterialDocumentEditDetail
} from '../material-document'

export interface ErpProductionPickListItemVO {
  id: number
  sourceEntryId: string
  materialNumber: string
  materialName: string
  materialSpecification?: string
  unitName?: string
  requestedQuantity: number
  actualQuantity: number
  baseActualQuantity?: number
  warehouseNumber?: string
  warehouseName?: string
  stockLocationNumber?: string
  stockLocationName?: string
  lotNumber?: string
  productionOrderNo?: string
  productionOrderLineNo?: number
  productionMaterialListNo?: string
  productionMaterialListLineNo?: number
  workshopNumber?: string
  workshopName?: string
  stockStatusNumber?: string
  stockStatusName?: string
}

export interface ErpProductionPickListVO {
  id: number
  sourceFormId: string
  sourceFid: string
  sourceBillNo: string
  billDate?: string
  documentStatus?: string
  stockOrgNumber?: string
  stockOrgName?: string
  productionOrgNumber?: string
  productionOrgName?: string
  ownerNumber?: string
  ownerName?: string
  departmentNumber?: string
  departmentName?: string
  description?: string
  sourceModifyTime?: string
  lastSyncTime?: string
  createTime?: string
  productionOrderNos?: string
  materialNames?: string
  items?: ErpProductionPickListItemVO[]
}

export const ErpProductionPickListApi = {
  delete: async (id: string | number): Promise<boolean> => {
    return await request.delete({ url: '/erp/production-pick-list/delete', params: { id } })
  },
  get: async (id: number): Promise<ProductionMaterialDocumentEditDetail> => {
    return await request.get({ url: '/erp/production-pick-list/get', params: { id } })
  },
  update: async (data: ProductionMaterialDocumentUpdateRequest): Promise<boolean> => {
    return await request.put({ url: '/erp/production-pick-list/update', data })
  },
  create: async (data: ProductionMaterialDocumentCreateRequest): Promise<number> => {
    return await request.post({ url: '/erp/production-pick-list/create', data })
  },
  getPage: async (params: PageParam) => {
    return await request.get({ url: '/erp/production-pick-list/page', params })
  }
}
