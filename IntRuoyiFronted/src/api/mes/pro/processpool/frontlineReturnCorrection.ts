import request from '@/config/axios'
import type {
  ProcessPoolProductionReportCorrectionReqVO,
  ProcessPoolPqcInspectionCorrectionReqVO
} from './eventRevision'

type RequestContextOptions = { ignoreErrorMessage?: boolean; isRequestContextCurrent?: () => boolean; isSuccessReceiptContextCurrent?: () => boolean }

export type ReturnLeaderType = 'PRODUCTION' | 'PQC'
export interface OwnReturnRow {
  approvalWithdrawn: boolean
  returnTaskId: string
  eventId: number
  activeOrderId: number
  workOrderId: number
  routeId: number
  routeProcessId: number
  processId: number
  actualEmployeeId: number
  rejectedReviewId: number
  expectedRevisionId: number
  workOrderCode: string
  formName: string
  rejectionReason: string
  rejectedAt: string | number
}
export interface OwnReturnPqcItem {
  itemCode: string
  itemName: string
  resultType: string
  standardText: string
  lowerLimit?: number
  upperLimit?: number
  unit?: string
  precision?: number
  selectedEquipmentId?: number
  selectedEquipmentNumber?: string
  sampleValues: string[]
}
export interface RecordedReturnObjectName {
  name?: string
  code?: string
}
export interface OwnReturnProductionDisplayNames {
  materials: Record<string, RecordedReturnObjectName>
  lossReasons: Record<string, RecordedReturnObjectName>
  devices: Record<string, RecordedReturnObjectName>
  parameters: Record<string, RecordedReturnObjectName>
}
export interface OwnReturnDetail {
  row: OwnReturnRow
  rejectedByName?: string
  productionDisplayNames?: OwnReturnProductionDisplayNames
  outputMaterialFactors?: Record<string, number>
  newMaterialLossReasons?: { reasonId: number | string; reasonName: string }[]
  production?: Pick<
    ProcessPoolProductionReportCorrectionReqVO,
    'outputQuantity' | 'materialDetails' | 'lossDetails' | 'deviceParameterReadings'
  >
  pqc?: { actualInspectionQuantity: number; scrapQuantity: number; items: OwnReturnPqcItem[] }
}
export interface OwnReturnCorrectionResult {
  eventId: number
  revisionId: number
  changes: { fieldName: string; beforeValue: string; afterValue: string }[]
}
export const listOwnReturns = (leaderType: ReturnLeaderType, options?: RequestContextOptions) =>
  request.get<OwnReturnRow[]>({
    ...options,
    url: '/mes/pro/frontline-return-correction/list',
    params: { leaderType }
  })
export const getOwnReturnDetail = (row: OwnReturnRow, leaderType: ReturnLeaderType, options?: RequestContextOptions) =>
  request.get<OwnReturnDetail>({
    ...options,
    url: '/mes/pro/frontline-return-correction/detail',
    params: {
      eventId: row.eventId,
      activeOrderId: row.activeOrderId,
      rejectedReviewId: row.rejectedReviewId,
      expectedRevisionId: row.expectedRevisionId,
      leaderType
    }
  })
type OwnReturnContext = Pick<
  OwnReturnRow,
  'activeOrderId' | 'rejectedReviewId' | 'expectedRevisionId'
>
export const resubmitOwnProduction = (
  data: OwnReturnContext & { correction: Omit<ProcessPoolProductionReportCorrectionReqVO, 'expectedRevisionId' | 'expectedPayloadHash'> },
  options?: RequestContextOptions
) =>
  request.post<OwnReturnCorrectionResult>({
    ...options,
    url: '/mes/pro/frontline-return-correction/production/resubmit',
    data
  })
export const resubmitOwnPqc = (
  data: OwnReturnContext & { correction: Omit<ProcessPoolPqcInspectionCorrectionReqVO, 'expectedRevisionId' | 'expectedPayloadHash'> },
  options?: RequestContextOptions
) =>
  request.post<OwnReturnCorrectionResult>({
    ...options,
    url: '/mes/pro/frontline-return-correction/pqc/resubmit',
    data
  })
