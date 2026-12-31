import request from '@/config/axios'
export interface ReleasedSamples {
  items: Record<string, (string | number)[]>
  scrapQuantity: number
}
export interface ReleasedFileValue {
  attachmentVersionId?: number
  fileId?: number
  fileName?: string
  sha256?: string
}
export interface ReleasedProduction {
  outputQuantity: number
  lossDetails: { reasonId: number | string; reasonName?: string; quantity: number }[]
  materials: { materialId: number | string; outputQuantity: number; lossQuantity: number }[]
}
export type ReleasedValue =
  | string
  | number
  | boolean
  | ReleasedSamples
  | ReleasedProduction
  | ReleasedFileValue
  | null
export interface ReleasedCorrectionHistory {
  revision: number
  beforeValue: ReleasedValue
  afterValue: ReleasedValue
  reason: string
  actorName: string
  signedAt: string | number
  completedAt: string | number
  signatureId: number | string
}
export interface ReleasedCorrectionField {
  identity: string
  fieldKey: string
  group: string
  label: string
  type: 'number' | 'text' | 'boolean' | 'select' | 'file' | 'pqc_samples' | 'production_quantities'
  originalValue: ReleasedValue
  currentValue: ReleasedValue
  revision: number
  options: { value: string | number | boolean; label: string }[]
  history: ReleasedCorrectionHistory[]
  reviewRequired: boolean
  reviewReason?: string
  blockedReason?: string
}
const url = '/mes/pro/edhr-batch-execution/released-corrections'
export const getReleasedCorrections = (batchId: string) =>
  request.get<ReleasedCorrectionField[]>({ url, params: { batchId } })
export const saveReleasedCorrection = (data: {
  batchId: string
  fieldKey: string
  revision: number
  value: ReleasedValue
  reason: string
  password: string
}) => request.post({ url, data })
export const uploadReleasedAttachment = (data: FormData, signatureFields: import('@/components/SignatureCredentialInput/signatureTime').SignatureFields) =>
  request.upload({ url: '/mes/pro/edhr/released-record-corrections/attachment-upload', data, signatureFields })
export interface ReleasedAttachmentVersion {
  id: number
  fileId: number
  fileName: string
  categoryKey: string
  sourceAttachmentId: number
  sha256: string
}
export const getReleasedAttachmentVersions = (batchId: string) =>
  request.get<ReleasedAttachmentVersion[]>({
    url: '/mes/pro/edhr/released-record-corrections/attachment-versions',
    params: { batchId }
  })
