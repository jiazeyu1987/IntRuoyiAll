import request from '@/config/axios'
import { ElMessage } from 'element-plus'

export interface ErpBomParentVO {
  parentMaterialCode: string
  parentMaterialName: string | null
  lineCount: number
}

export interface ErpBomListQuery {
  pageNo: number
  pageSize: number
  listFilters?: string
  bomNumber?: string
  parentMaterialCode?: string
  parentMaterialName?: string
  childMaterialCode?: string
  childMaterialName?: string
}

export interface ErpBomListVO {
  id: number
  historyKey: string
  sourceFormId: string
  bomNumber: string
  bomType: string
  documentStatus: string
  parentMaterialCode: string
  parentMaterialName: string
  parentMaterialSpecification: string
  parentQuantity: number
  lineNo: number
  childMaterialCode: string
  childMaterialName: string
  childMaterialSpecification: string
  childUnitName: string
  numerator: number
  denominator: number
  sourceModifyTime: string
  lastSyncTime: string
}

export const ErpBomListApi = {
  delete: async (id: number) => {
    return await request.delete({ url: '/erp/bom-list/delete', params: { id } })
  },
  get: async (id: number): Promise<ErpBomListVO> => {
    return await request.get({ url: '/erp/bom-list/get', params: { id } })
  },
  update: async (data: ErpBomListUpdateVO) => {
    return await request.put({ url: '/erp/bom-list/update', data })
  },
  create: async (data: ErpBomListCreateVO) => {
    return await request.post({ url: `/erp/bom-list/create`, data })
  },
  getPage: async (params: ErpBomListQuery) => {
    const page = await request.get<{ list: ErpBomParentVO[]; total: number }>({
      url: '/erp/bom-list/page',
      params
    })
    // 旧后端的分页单位是明细行，不能把它的总数显示为父项数量。
    if (page.list.some((row) => row.lineCount == null)) {
      const message = '物料清单未返回父项汇总，请确认后端已更新。'
      ElMessage.error(message)
      throw new Error(message)
    }
    return page
  },
  getDetails: (parentCode: string, filters: ErpBomListQuery) => {
    return request.get<ErpBomListVO[]>({
      url: '/erp/bom-list/details',
      params: { ...filters, parentCode }
    })
  }
}

export interface ErpBomListUpdateVO {
  id: number
  childMaterialCode: string
  childMaterialName: string
  childMaterialSpecification: string | null
  childUnitName: string
  numerator: number
  denominator: number
}

export interface ErpBomListCreateVO {
  bomNumber: string
  bomType: string
  parentMaterialCode: string
  parentMaterialName: string
  parentMaterialSpecification: string
  parentQuantity: number
  details: {
    childMaterialCode: string
    childMaterialName: string
    childMaterialSpecification: string
    childUnitName: string
    numerator: number
    denominator: number
  }[]
}
