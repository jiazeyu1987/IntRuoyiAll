import request from '@/config/axios'

export interface DccRegistrationCertificateHistoricalImportPageReqVO extends PageParam {
  sourceHash?: string
}

export interface DccRegistrationCertificateHistoricalImportRespVO {
  id: number
  sourceHash: string
  sourceRow: number
  payloadHash: string
  outcomeCertificateId?: number
  outcomeVersionId?: number
  outcomeSnapshotId?: number
  restrictedReasons: string[]
  ownerCompanyId?: number
  ownerCompanyCode?: string
  ownerCompanyName?: string
  certificateId?: number
  certificateNo?: string
  versionNo?: number
  productName?: string
  actorId?: number
  result: string
  resultCode?: string
  requestTraceId: string
  occurredAt: string
}

export const getHistoricalImportPage = async (
  params: DccRegistrationCertificateHistoricalImportPageReqVO
): Promise<PageResult<DccRegistrationCertificateHistoricalImportRespVO[]>> => {
  return await request.get({ url: '/dcc/registration-certificates/historical-import/page', params })
}

export interface WorkbookImportResult {
  sheetCounts: Record<string, number>
  inserted: number
  existing: number
  restored: number
  companyInserted: number
  companyExisting: number
}

export interface WorkbookCompanyDocument {
  id: number
  sourceFilename: string
  sourceHash: string
  sourceRow: number
  values: Record<string, string>
}

export const getWorkbookCompanyDocuments = (pageNo: number, pageSize: number) =>
  request.get<{ list: WorkbookCompanyDocument[]; total: number }>({
    url: '/dcc/registration-certificates/historical-import/workbook/company-documents',
    params: { pageNo, pageSize }
  })

export const importRegistrationWorkbook = async (file: File) => {
  const data = new FormData()
  data.append('file', file)
  return request.post<WorkbookImportResult>({
    url: '/dcc/registration-certificates/historical-import/workbook',
    data,
    headersType: 'multipart/form-data',
    timeout: 120000
  })
}
