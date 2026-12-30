import request from '@/config/axios'

// ERP 生产用料清单 VO
export interface ErpProductionMaterialListVO {
  id: number
  sourceFormId: string
  sourceBillNo: string
  sourceEntryId: string
  productCode: string
  productionOrderNo: string
  productionOrderLineNo: number
  productionOrderStatus: string
  childMaterialCode: string
  childMaterialName: string
  childMaterialSpecification: string
  childMaterialType: string
  numerator: number
  denominator: number
  childUnitName: string
  drawingNumber: string
  requiredQuantity: number
  issueMethod: string
  demandTime: string
  workOrderId: number
  workOrderCode: string
  workOrderBomId: number
  productId: number
  childMaterialId: number
  sourceModifyTime: string
  sourceCreateTime?: string
  lastSyncTime: string
  createTime: string
}

export interface ErpProductionMaterialListGroupVO {
  sourceBillNo: string
  lineCount: number
  sourceModifyTime: string
  lastSyncTime: string
  productionOrderCount: number
  productionOrderSummary: string
}

export interface ErpProductionMaterialListDetailVO {
  sourceFormId: string
  childMaterialCode: string
  childMaterialName: string
  childMaterialSpecification: string
  childMaterialType: string
  numerator: number
  denominator: number
  childUnitName: string
  drawingNumber: string
  requiredQuantity: number
  demandTime: string
  issueMethod: string
  productionOrderNo: string
  workOrderId: number
  workOrderCode: string
}

export interface MaterialListCreateDetail {
  childMaterialCode: string
  requiredQuantity: number | undefined
  numerator: number | undefined
  denominator: number | undefined
  demandTime: string
  drawingNumber: string
}

export interface MaterialListCreateRequest {
  productionOrderNo: string
  productionOrderLineNo: number | undefined
  details: MaterialListCreateDetail[]
}

export interface MaterialListUpdateDetail {
  id: number
  requiredQuantity: number | undefined
  numerator: number | null | undefined
  denominator: number | null | undefined
  demandTime: string | number | null
  drawingNumber: string | null
}

export interface MaterialListEditDetail extends MaterialListUpdateDetail {
  productionOrderNo: string
  productionOrderLineNo: number
  childMaterialCode: string
  childMaterialName: string
  childUnitName: string
}

export interface MaterialListUpdateRequest {
  sourceBillNo: string
  details: MaterialListUpdateDetail[]
}

// ERP 生产用料清单 API
export const ErpProductionMaterialListApi = {
  delete: async (sourceBillNo: string): Promise<boolean> => {
    return await request.delete({ url: '/erp/production-material-list/delete', params: { sourceBillNo } })
  },
  getEditDetails: async (sourceBillNo: string): Promise<MaterialListEditDetail[]> => {
    return await request.get({ url: '/erp/production-material-list/edit-detail-list', params: { sourceBillNo } })
  },
  update: async (data: MaterialListUpdateRequest): Promise<boolean> => {
    return await request.post({ url: '/erp/production-material-list/update', data })
  },
  create: async (data: MaterialListCreateRequest): Promise<string> => {
    return await request.post({ url: '/erp/production-material-list/create', data })
  },
  refreshWorkOrderLinks: async (): Promise<number> => {
    return await request.post({ url: '/erp/production-material-list/refresh-work-order-links', timeout: 600000 })
  },
  // 查询 ERP 生产用料清单分页
  getPage: async (params: any, options: { ignoreErrorMessage?: boolean } = {}) => {
    return await request.get({
      url: `/erp/production-material-list/page`,
      params,
      ignoreErrorMessage: options.ignoreErrorMessage
    })
  },

  // 查询 ERP 生产用料清单单据汇总分页
  getGroupPage: async (params: any) => {
    return await request.get({ url: `/erp/production-material-list/group-page`, params })
  },

  // 查询 ERP 生产用料清单单据明细
  getDetailList: async (sourceBillNo: string) => {
    return await request.get({ url: `/erp/production-material-list/detail-list`, params: { sourceBillNo } })
  }
}
