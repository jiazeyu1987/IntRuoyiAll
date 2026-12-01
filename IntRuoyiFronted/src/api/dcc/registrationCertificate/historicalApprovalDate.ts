import request from '@/config/axios'
export interface HistoricalApprovalDateSupplementRequest {
  targetVersionId: number | string
  expectedSnapshotRevision: number
  approvalDate: string
  reason: string
  evidenceFileId: number | string
}
export const submitHistoricalApprovalDateSupplement = (certificateId: number | string, data: HistoricalApprovalDateSupplementRequest, key: string): Promise<number> =>
  request.post({ url: `/dcc/registration-certificates/${certificateId}/historical-approval-date-supplements`, data, headers: { 'Idempotency-Key': key } })
