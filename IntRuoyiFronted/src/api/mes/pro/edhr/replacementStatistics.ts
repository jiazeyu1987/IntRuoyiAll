import request from '@/config/axios'

export type OrderNode = 'JOINED' | 'COMPLETED' | 'PRODUCTION' | 'MARKET'
export type StatisticsBasis = OrderNode | 'BILL'

export interface ReferenceOrder {
  id: string
  code: string
  joined: string
  completed?: string
  production?: string
  market?: string
}

export interface MaterialLine {
  orderCode: string
  includedAt: string
  bill: string
  date?: string
  lot?: string
  number?: string
  supplement: boolean
  quantity?: string
  shared: boolean
  preview: boolean
}

export interface MaterialSummary {
  process: string
  input: string
  inputName?: string
  actual: string
  actualName?: string
  unit?: string
  orderCount: number
  lotCount: number
  picked?: string
  supplied?: string
  lines: MaterialLine[]
}

export interface StatisticsResult {
  orders: number
  sources: number
  rows: MaterialSummary[]
}

const url = '/mes/pro/edhr-batch-execution/replacement-statistics'

export const getReferenceOrders = () =>
  request.get<ReferenceOrder[]>({ url: url + '/orders', ignoreErrorMessage: true })

export const getMaterialStatistics = (start: string, basis: StatisticsBasis) =>
  request.get<StatisticsResult>({ url, params: { start, basis }, ignoreErrorMessage: true })
