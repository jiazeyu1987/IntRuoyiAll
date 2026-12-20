import request from '@/config/axios'
import type { TableQuickFilterValue } from '@/hooks/web/useTableQuickFilter'

interface ProWorkOrderRequestOptions {
  ignoreErrorMessage?: boolean
}

export interface LocalTestApprovedProductVO {
  requestId: string
  projectId: string
  catalogId: string
  relationId: string
  mesProductId: string | null
  productCode: string
  productName: string
  projectCode: string
}

export interface LocalTestOrderInput {
  slot: 'A' | 'B'
  quantity: number
  batchCode: string
  includeReplenishment: boolean
}

export interface LocalTestDataRequest {
  source: 'LOCAL_TEST_RUN'
  runId: string
  requestId: string
  projectId: string
  catalogId: string
  relationId: string
  mesProductId: string | null
  orders: LocalTestOrderInput[]
}

export interface LocalTestPreparedOrderVO {
  slot: 'A' | 'B'
  manifestId: string | null
  workOrderId: string | null
  workOrderCode: string | null
  status: string | number | null
  reused: boolean
}

export interface LocalTestPreflightVO {
  ready: boolean
  checks: { code: string; message: string; path: string; ready: boolean }[]
  missing: { code: string; message: string; path: string }[]
  orders: LocalTestPreparedOrderVO[]
}

export interface LocalTestDataResultVO {
  source: 'LOCAL_TEST_RUN'
  runId: string
  orders: LocalTestPreparedOrderVO[]
}

export interface ProWorkOrderVO {
  id: number
  code: string
  name: string
  type: number
  orderSourceType: number
  orderSourceCode: string
  demandBillNo: string
  productId: number
  productName: string
  productCode: string
  productSpecification: string
  unitMeasureName: string
  quantity: number
  quantityProduced?: number | string | null
  readonly outputAccountingStatus?: 'RECORDED' | 'PENDING'
  readonly outputAccountingReason?: string
  readonly outputConfirmationDecisionId?: string
  readonly batchCodeSupplementable?: boolean
  quantityChanged: number
  quantityScheduled: number
  clientId: number
  clientCode: string
  clientName: string
  vendorId: number
  vendorName: string
  vendorCode: string
  batchCode: string
  workshopName: string
  bomVersion: string
  pickMode: string
  auxiliaryCode: string
  businessStatus: string
  drawingNumber: string
  refNo: string
  scheduleStatus: string
  plannedStartTime: Date
  plannedEndTime: Date
  requestDate: Date
  parentId: number
  parentCode: string
  finishDate: Date
  cancelDate: Date
  status: number
  temporaryFrozen: boolean
  remark: string
  productionMaterialListCount: number
  productionMaterialListSummary: string
  createTime?: string | number | Date
}

export interface ProWorkOrderTemporaryFreezeStatusVO {
  enabled: boolean
  totalWorkOrderCount: number
  frozenWorkOrderCount: number
  unfrozenWorkOrderCount: number
  clearedTaskCount: number
}

export interface KingdeeProductionOrderSyncRespVO {
  createdCount: number
  updatedCount: number
  skippedCount: number
  createdWorkOrderIds: number[]
  updatedWorkOrderIds: number[]
  skippedSourceKeys: string[]
}

export interface KingdeeWorkOrderBomSyncRespVO {
  workOrderId: number
  erpBomVersion: string
  syncedBomCount: number
}

export interface KingdeeProductionOrderCreateRespVO {
  workOrderId: number
  erpFid: string
  erpBillNo: string
  saved: boolean
  submitted: boolean
}

export interface DeterministicAiE2eProductionOrderCreateReqVO {
  runId: string
  slot: string
  quantity: number
  batchNumber: string
}

export interface ProWorkOrderKingdeeSyncStatusVO {
  syncType: string
  autoSyncConfigured: boolean
  autoSyncEnabled?: boolean
  autoSyncJobId?: number
  autoSyncJobName?: string
  autoSyncCronExpression?: string
  latestStatus: string
  latestRunTime?: string
  latestFinishedTime?: string
  latestTriggerType?: string
  latestCreatedCount?: number
  latestUpdatedCount?: number
  latestSkippedCount?: number
  latestFailedCount?: number
  latestFailureMessage?: string
  lastSuccessTime?: string
}

export interface ProWorkOrderPageReqVO extends PageParam {
  code?: string
  demandBillNo?: string
  productNameKeyword?: string
  productCodeKeyword?: string
  requestDate?: string[]
  quickFilter?: TableQuickFilterValue
}

export interface ConfirmWorkOrderOutputReqVO {
  id: ProWorkOrderVO['id']
  releaseDecisionId: string
  quantity: string
  evidence: string
}

// 详情会回填编辑表单，计量结果和放行决定只由服务端维护。
const workOrderWriteData = ({
  outputAccountingStatus: _status,
  outputAccountingReason: _reason,
  outputConfirmationDecisionId: _decisionId,
  batchCodeSupplementable: _batchCodeSupplementable,
  ...data
}: ProWorkOrderVO) => data

export const ProWorkOrderApi = {
  simulateLocalTestUpstreamVoid: async (runId: string, workOrderId: string) => {
    return await request.post({ url: '/mes/pro/work-order/local-test-data/simulate-upstream-void', params: { runId, workOrderId } })
  },
  simulateLocalTestUpstreamFinish: async (runId: string, workOrderId: string) => {
    return await request.post({ url: '/mes/pro/work-order/local-test-data/simulate-upstream-finish', params: { runId, workOrderId } })
  },
  getLocalTestApprovedProducts: async (): Promise<LocalTestApprovedProductVO[]> => {
    return await request.get({ url: '/mes/pro/work-order/local-test-data/approved-products' })
  },
  preflightLocalTestData: async (data: LocalTestDataRequest): Promise<LocalTestPreflightVO> => {
    return await request.post({ url: '/mes/pro/work-order/local-test-data/preflight', data })
  },
  prepareLocalTestData: async (data: LocalTestDataRequest): Promise<LocalTestDataResultVO> => {
    return await request.post({ url: '/mes/pro/work-order/local-test-data/prepare', data })
  },
  getWorkOrderPage: async (
    params: ProWorkOrderPageReqVO,
    options: ProWorkOrderRequestOptions = {}
  ) => {
    return await request.get({ url: `/mes/pro/work-order/page`, params, ...options })
  },

  getWorkOrderProductNameOptions: async (keyword?: string): Promise<string[]> => {
    return await request.get({ url: `/mes/pro/work-order/product-name-options`, params: { keyword } })
  },

  getWorkOrder: async (id: number | string) => {
    return await request.get({ url: `/mes/pro/work-order/get?id=` + id })
  },

  createWorkOrder: async (data: ProWorkOrderVO) => {
    return await request.post({ url: `/mes/pro/work-order/create`, data: workOrderWriteData(data) })
  },

  updateWorkOrder: async (data: ProWorkOrderVO) => {
    return await request.put({ url: `/mes/pro/work-order/update`, data: workOrderWriteData(data) })
  },

  supplementBatchCode: (id: ProWorkOrderVO['id'], batchCode: string) =>
    request.put<boolean>({
      url: '/mes/pro/work-order/supplement-batch-code',
      data: { id, batchCode },
      ignoreErrorMessage: true,
      skipAuthRefreshReplay: true
    }),

  confirmOutput: (data: ConfirmWorkOrderOutputReqVO) =>
    request.put<boolean>({
      url: '/mes/pro/work-order/confirm-output',
      data,
      ignoreErrorMessage: true,
      skipAuthRefreshReplay: true
    }),

  deleteWorkOrder: async (id: number) => {
    return await request.delete({ url: `/mes/pro/work-order/delete?id=` + id })
  },

  exportWorkOrder: async (params: any) => {
    return await request.download({ url: `/mes/pro/work-order/export-excel`, params })
  },

  finishWorkOrder: async (id: number) => {
    return await request.put({ url: `/mes/pro/work-order/finish?id=` + id })
  },

  cancelWorkOrder: async (id: number) => {
    return await request.put({ url: `/mes/pro/work-order/cancel?id=` + id })
  },

  confirmWorkOrder: async (id: number) => {
    return await request.put({ url: `/mes/pro/work-order/confirm?id=` + id })
  },

  syncKingdeeWorkOrders: async (): Promise<KingdeeProductionOrderSyncRespVO> => {
    return await request.post({ url: `/mes/pro/work-order/sync-kingdee` })
  },

  getKingdeeSyncStatus: async (): Promise<ProWorkOrderKingdeeSyncStatusVO> => {
    return await request.get({ url: `/mes/pro/work-order/sync-status` })
  },

  createKingdeeProductionOrder: async (
    workOrderId: number
  ): Promise<KingdeeProductionOrderCreateRespVO> => {
    return await request.post({
      url: `/mes/pro/work-order/${workOrderId}/create-kingdee-production-order`
    })
  },

  createAiE2eProductionOrder: async (
    data: DeterministicAiE2eProductionOrderCreateReqVO
  ): Promise<KingdeeProductionOrderCreateRespVO> => {
    return await request.post({
      url: `/mes/pro/work-order/create-ai-e2e-production-order`,
      data
    })
  },

  syncErpBom: async (workOrderId: number): Promise<KingdeeWorkOrderBomSyncRespVO> => {
    return await request.post({ url: `/mes/pro/work-order/${workOrderId}/sync-erp-bom` })
  },

  getTemporaryFreezeStatus: async () => {
    return await request.get<ProWorkOrderTemporaryFreezeStatusVO>({
      url: `/mes/pro/work-order/temporary-freeze-status`
    })
  },

  updateTemporaryFreeze: async (data: { enabled: boolean }) => {
    return await request.put<ProWorkOrderTemporaryFreezeStatusVO>({
      url: `/mes/pro/work-order/temporary-freeze`,
      data
    })
  },

  updateWorkOrderTemporaryFrozen: async (data: { id: number; temporaryFrozen: boolean }) => {
    return await request.put({
      url: `/mes/pro/work-order/update-temporary-frozen`,
      data
    })
  }
}
