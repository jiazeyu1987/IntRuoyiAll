import request from '@/config/axios'

export interface RetryOutcome { id: number; status: string; reason: string }
const url = '/erp/kingdee-sync/failure/retry'
export const retryFailure = (runId: number, failureId: number): Promise<RetryOutcome> =>
  request.post({ url, params: { runId, failureId } })
export const retryHistory = (runId: number, failureId: number): Promise<RetryOutcome[]> =>
  request.get({ url, params: { runId, failureId } })
