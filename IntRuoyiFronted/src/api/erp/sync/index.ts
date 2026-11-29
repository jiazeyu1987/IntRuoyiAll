import request from '@/config/axios'

export interface ErpKingdeeSyncRunVO {
  id: number
  syncType: string
  triggerType: string
  targetCode?: string
  status: number
  windowStartTime?: string
  windowEndTime?: string
  startedAt?: string
  endedAt?: string
  createdCount?: number
  updatedCount?: number
  skippedCount?: number
  failedCount?: number
  failureMessage?: string
  resumeAvailable: boolean
  pauseAvailable: boolean
  resumeUnavailableReason?: string
  resumeCount: number
}

export interface ErpKingdeeSyncWatermarkVO {
  syncType: string
  lastSuccessTime?: string
}

export interface ErpKingdeeProductionOrderCreateReqVO {
  billNo: string
  materialNumber: string
  unitNumber: string
  quantity: number
  plannedStartDate: number
  plannedFinishDate: number
  sourceBillNo?: string
  batchNumber: string
}

export interface ErpKingdeeProductionOrderCreateRespVO {
  erpFid: string
  erpBillNo: string
  saved: boolean
  submitted: boolean
}

export interface ErpKingdeeProductionMaterialListSyncRespVO {
  createdCount: number
  updatedCount: number
  createdIds: number[]
  updatedIds: number[]
}

export interface ErpKingdeeFullSyncRespVO {
  syncType: string
  handlerName: string
  jobId: number
  message: string
}

export interface ErpKingdeeSyncFailureVO {
  id: number
  runId: number
  sourceId?: string
  sourceCode?: string
  stage: string
  reason: string
}

export const ErpKingdeeSyncApi = {
  pauseRun: async (runId: number, syncType: string): Promise<boolean> =>
    request.post({ url: '/erp/kingdee-sync/run/pause', data: { runId, syncType } }),
  resumeRun: async (runId: number, syncType: string): Promise<ErpKingdeeFullSyncRespVO> => {
    return await request.post({ url: '/erp/kingdee-sync/run/resume', data: { runId, syncType } })
  },
  getFailurePage: async (params: PageParam & { runId: number }): Promise<{ list: ErpKingdeeSyncFailureVO[]; total: number }> => {
    return await request.get({ url: '/erp/kingdee-sync/failure/page', params })
  },
  getRun: async (id: number): Promise<ErpKingdeeSyncRunVO | null> => {
    return await request.get({ url: '/erp/kingdee-sync/run/get', params: { id } })
  },
  deleteRun: async (id: number): Promise<boolean> => {
    return await request.delete({ url: '/erp/kingdee-sync/run/delete', params: { id } })
  },
  recoverRun: async (id: number): Promise<boolean> => {
    return await request.post({ url: '/erp/kingdee-sync/run/recover', params: { id } })
  },

  getRunPage: async (params: PageParam) => {
    return await request.get({ url: '/erp/kingdee-sync/run/page', params })
  },

  getWatermarkList: async (): Promise<ErpKingdeeSyncWatermarkVO[]> => {
    return await request.get({ url: '/erp/kingdee-sync/watermark/list' })
  },

  createProductionOrder: async (
    data: ErpKingdeeProductionOrderCreateReqVO
  ): Promise<ErpKingdeeProductionOrderCreateRespVO> => {
    return await request.post({ url: '/erp/kingdee-sync/production-order/create', data })
  },

  runIncrementalSync: async (syncType: string): Promise<ErpKingdeeFullSyncRespVO> => {
    return await request.post({
      url: '/erp/kingdee-sync/incremental-sync',
      data: { syncType }
    })
  },

  runRecentFullSync: async (syncType: string, days: number, clickedAt: number): Promise<ErpKingdeeFullSyncRespVO> => {
    return await request.post({
      url: '/erp/kingdee-sync/full-sync-recent',
      data: { syncType, days, clickedAt }
    })
  },

  runFullSync: async (syncType: string): Promise<ErpKingdeeFullSyncRespVO> => {
    return await request.post({
      url: '/erp/kingdee-sync/full-sync',
      data: { syncType }
    })
  }
}
