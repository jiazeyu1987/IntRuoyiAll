import request from '@/config/axios'

export interface StockVO {
  productBarCode: string
  id: number
  productId: number
  warehouseId: number
  count: number
  productName?: string
  warehouseName?: string
}

export interface KingdeeStockSyncRespVO {
  syncedCount: number
}

export interface StockUpdateVO {
  id: number
  productId: number
  warehouseId: number
  expectedCount: number
  count: number
}

export const StockApi = {
  deleteStock: async (id: number) => {
    return await request.delete<boolean>({ url: `/erp/stock/delete`, params: { id } })
  },

  updateStock: async (data: StockUpdateVO) => {
    return await request.put<boolean>({ url: `/erp/stock/update`, data })
  },

  createStock: async (data: { productId: number; warehouseId: number; count: number }) => {
    return await request.post<number>({ url: `/erp/stock/create`, data })
  },

  getStockPage: async (params: any) => {
    return await request.get({ url: `/erp/stock/page`, params })
  },

  getStock: async (id: number) => {
    return await request.get<StockVO>({ url: `/erp/stock/get?id=` + id })
  },

  getStock2: async (productId: number, warehouseId: number) => {
    return await request.get({ url: `/erp/stock/get`, params: { productId, warehouseId } })
  },

  getStockCount: async (productId: number) => {
    return await request.get({ url: `/erp/stock/get-count`, params: { productId } })
  },

  exportStock: async (params: any) => {
    return await request.download({ url: `/erp/stock/export-excel`, params })
  },

  syncKingdeeStocks: async (): Promise<KingdeeStockSyncRespVO> => {
    return await request.post({ url: `/erp/stock/sync-kingdee` })
  }
}
