import {
  getEdhrBatchHistoryPage,
  getEdhrVoidedOrderHistoryPage,
  type EdhrBatchHistoryRowRespVO
} from '@/api/mes/pro/edhr/batchExecution'
import { type HistorySource } from './historyPagination'

export interface HistoryRow {
  key: string
  id: string | number
  activeOrderId?: string | number
  recordCode?: string
  batchExecutionId?: number
  batchExecutionCode?: string
  releaseTransactionId?: number
  workOrderCode?: string
  batchCode?: string
  productName?: string
  materialSpecification?: string
  orderQuantity?: string | number
  startedAt?: string | number
  pqcReleasedAt?: string | number
  releaseApprovedAt?: string | number
  statusLabel?: string
}
export interface HistoryFilters {
  workOrderCode?: string
  batchCode?: string
  productName?: string
  materialSpecification?: string
  orderQuantity?: string | number
  exactBatchCode?: string
  exactMaterialLot?: string
  releaseApprovedTime?: string[]
  joinedDateRange?: string[]
  tracePerson?: string
  traceEquipment?: string
  traceMaterial?: string
  traceMaterialLot?: string
}
export function buildHistorySources(
  filters: HistoryFilters,
  hasPermission: (permissions: string[]) => boolean
): HistorySource<HistoryRow>[] {
  if (!hasPermission(['mes:pro-edhr-batch-execution:query'])) {
    throw new Error('没有历史追溯记录的查询权限。')
  }
  return [
    {
      load: async (pageNo, pageSize) => {
        const data = await getEdhrBatchHistoryPage({
          pageNo,
          pageSize,
          completedTraceOnly: true,
          includeReleaseRehearsals: true,
          excludeStatuses: [50],
          releasedOnly: filters.releaseApprovedTime?.length ? true : undefined,
          joinedDateRange: filters.joinedDateRange,
          workOrderCode: filters.workOrderCode?.trim() || undefined,
          productName: filters.productName?.trim() || undefined,
          materialSpecification: filters.materialSpecification?.trim() || undefined,
          orderQuantity: filters.orderQuantity === '' ? undefined : filters.orderQuantity,
          exactBatchCode: filters.exactBatchCode?.trim() || undefined,
          exactMaterialLot: filters.exactMaterialLot?.trim() || undefined,
          batchCode: filters.batchCode?.trim() || undefined,
          releaseApprovedTime: filters.releaseApprovedTime?.map((value, index) =>
            /^\d{4}-\d{2}-\d{2}$/.test(value)
              ? `${value} ${index === 0 ? '00:00:00' : '23:59:59'}`
              : value
          ),
          tracePerson: filters.tracePerson?.trim() || undefined,
          traceEquipment: filters.traceEquipment?.trim() || undefined,
          traceMaterial: filters.traceMaterial?.trim() || undefined,
          traceMaterialLot: filters.traceMaterialLot?.trim() || undefined
        })
        return {
          total: data.total,
          list: data.list.map((row: EdhrBatchHistoryRowRespVO): HistoryRow => {
            const status = Number(row.status)
            if (row.releaseStatus === 'SIGNATURE_FLOW_COMPLETED') {
              if (!row.flowProductionAt || !row.flowMarketAt || row.releaseTransactionId != null ||
                row.releaseApprovedAt != null || ![0, 10, 20, 30].includes(status)) {
                throw new Error('历史签名流程与批次状态不一致。')
              }
              return {
                ...row, key: 'signature-flow:' + row.id, batchExecutionId: row.id,
                recordCode: row.batchExecutionCode, statusLabel: '流程结束（不可出货）',
                pqcReleasedAt: row.flowProductionAt, releaseApprovedAt: row.flowMarketAt
              }
            }
            if (
              status === 50 ||
              (status !== 40 && status !== 60 && row.releaseStatus !== 'RELEASED')
            ) {
              throw new Error('历史追溯接口返回了非已放行或已作废的批记录。')
            }
            return {
              ...row,
              key: 'history:' + row.id,
              batchExecutionId: row.id,
              recordCode: row.batchExecutionCode,
              statusLabel: status === 60 ? '已作废' : '已放行'
            }
          })
        }
      }
    },
    {
      load: async (pageNo, pageSize) => {
        const data = await getEdhrVoidedOrderHistoryPage({
          ...filters,
          pageNo,
          pageSize,
          releaseApprovedTime: filters.releaseApprovedTime?.map((value, index) =>
            /^\d{4}-\d{2}-\d{2}$/.test(value)
              ? `${value} ${index === 0 ? '00:00:00' : '23:59:59'}`
              : value
          )
        })
        return {
          total: data.total,
          list: data.list.map((row: EdhrBatchHistoryRowRespVO): HistoryRow => {
            if (Number(row.status) !== 60 || !row.activeOrderId || !row.recordCode) {
              throw new Error('作废订单历史记录缺少正式来源。')
            }
            return {
              ...row,
              key: 'voided-order:' + row.id,
              batchExecutionId: undefined,
              batchExecutionCode: '未申请',
              statusLabel: '已作废'
            }
          })
        }
      }
    }
  ]
}
