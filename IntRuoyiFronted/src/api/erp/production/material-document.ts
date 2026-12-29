export interface ProductionMaterialDocumentItemCreateRequest {
  materialNumber: string
  materialName: string
  materialSpecification?: string
  unitName: string
  requestedQuantity: number
  actualQuantity: number
  warehouseName?: string
  stockLocationName?: string
  lotNumber?: string
  productionOrderNo?: string
  workshopName?: string
  stockStatusName?: string
}

export interface ProductionMaterialDocumentCreateRequest {
  sourceBillNo: string
  billDate: string
  stockOrgName?: string
  productionOrgName?: string
  departmentName?: string
  description?: string
  items: ProductionMaterialDocumentItemCreateRequest[]
}

export type ProductionMaterialDocumentEditItem = ProductionMaterialDocumentItemCreateRequest & {
  id: number
}
export type ProductionMaterialDocumentUpdateRequest = Omit<
  ProductionMaterialDocumentCreateRequest,
  'sourceBillNo' | 'items' | 'billDate'
> & {
  id: number
  billDate: string | null
  items: ProductionMaterialDocumentEditItem[]
}
export type ProductionMaterialDocumentEditDetail = Omit<
  ProductionMaterialDocumentCreateRequest,
  'items' | 'billDate'
> & {
  id: number
  billDate?: number | null
  items: ProductionMaterialDocumentEditItem[]
}
