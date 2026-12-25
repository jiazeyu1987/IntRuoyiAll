import request from '@/config/axios'
import { generateUUID } from '@/utils'
import { registrationCertificateDownloadResult, type DccRegistrationCertificateLocalDateValue as LocalDate } from './index'

export type Id = number | string
export type Time = string | number
export interface ArchiveFile {
  id: Id
  ownerType: 'VERSION' | 'CHANGE' | 'SUPPORTING_DOCUMENT'
  ownerId: Id
  originalName: string
  fileKind: string
  fileStatus: string
  status?: string
  boundAt?: Time
  // 续证沿用的变更原件保留真实来源快照，只在该续证的权限范围内提供。
  sourceSnapshotId?: Id
  accessVersionId?: Id
}
export interface ArchiveSnapshot {
  id: Id
  versionId: Id
  revisionNo: number
  factsJson: string
  productName: string
  registrantName?: string
  modelSpecification?: string
  structureComposition?: string
  intendedUse?: string
  technicalRequirements?: string
  residenceAddress?: string
  productionAddress?: string
  entrustedProduction?: boolean | number
  selfProduction?: boolean | number
  enterpriseNames: string[]
  entrustedEnterprisesJson?: string
  recordedAt?: Time
  effectiveAt?: Time
  historicalImport?: number | boolean
}
export interface Application {
  id: Id
  detailJson: string
  status: string
  requestedAt?: Time
  completedAt?: Time
  requesterName?: string
  reviewerName?: string
  rejectReason?: string
  files: ArchiveFile[]
}
export interface Change {
  id: Id
  sourceSnapshotId: Id
  resultingSnapshotId: Id
  requestId?: Id
  approvalDate?: LocalDate
  appliedAt?: Time
  status: 'APPLIED' | 'VOIDED'
  sourceKpNumber?: string
  targetKpNumber?: string
  references?: Record<string, Id[]>
  historicalSupplement: boolean
  instructionsOnly?: boolean
  sourceVersionId?: Id
  otherDescription?: string
}
export interface FdaSelection {
  snapshotId: Id
  kpNumber: string
  parts: Array<{ category: string; fileId: Id; sourceSnapshotId: Id; ownerType: string; ownerId: Id; fileKind: string }>
  errors: string[]
}
export interface RegistrationArchive {
  version: {
    id: Id
    versionType: 'INITIAL_CERTIFICATE' | 'RENEWAL_CERTIFICATE'
    status: 'CURRENT' | 'PENDING_EFFECTIVE' | 'OLD'
    baseSnapshotId?: Id
    categoryChanged?: boolean
    approvalDate?: LocalDate
    effectiveDate?: LocalDate
    expiryDate?: LocalDate
    formalizedAt?: Time
  }
  snapshotId: Id
  relatedVersionIds: Id[]
  snapshots: ArchiveSnapshot[]
  files: ArchiveFile[]
  applications: Application[]
  changes: Change[]
  unapprovedChanges: Array<Pick<Change, 'id' | 'sourceSnapshotId' | 'requestId' | 'approvalDate'> & {
    status: 'PENDING_APPROVAL' | 'REJECTED' | 'WITHDRAWN'
  }>
  changeItems: Array<{ changeId: Id; itemType: string; beforeValueJson: string; afterValueJson: string }>
  modifications: Array<{ snapshotId: Id; eventType: string; occurredAt: Time; detailJson: string; requestId?: Id }>
  renewal?: {
    sourceVersionId: Id
    sourceSnapshotId: Id
    targetSnapshotId: Id
    submittedAt: Time
    voidOriginalCertificate?: boolean
    voidChangeIds?: Id[]
    sourceStatus: string
    activatedSnapshotId?: Id
    activatedAt?: Time
  }
  domesticDecisions: Array<{
    changeId: Id; sourceVersionId: Id; approvalDate?: LocalDate; status: string; replayed: boolean
  }>
  fdaSelections: FdaSelection[]
}
export const getRegistrationArchive = (certificateId: Id, versionId: Id) =>
  request.get<RegistrationArchive>({
    url: '/dcc/registration-certificates/' + certificateId + '/archive',
    params: { versionId }
  })

export interface FileSource { certificateId: Id; versionId: Id; sourceSnapshotId: Id }
export const downloadRegistrationSource = async (businessFileId: Id, params: FileSource) => {
  const response = await request.downloadOriginal<any>({
    url: '/dcc/registration-certificates/files/' + businessFileId + '/source-download',
    params,
    headers: { 'X-DCC-Download-Attempt-Key': 'DCC-REG-CERT-SOURCE-' + generateUUID() }
  })
  return registrationCertificateDownloadResult(response)
}

export const downloadRegistrationZip = async (
  certificateId: Id, files: { businessFileId: Id; versionId: Id; sourceSnapshotId?: Id }[]
) => {
  const response = await request.downloadOriginal<any>({
    url: '/dcc/registration-certificates/files/download-zip',
    method: 'POST',
    data: { certificateId, files },
    headers: { 'X-DCC-Download-Attempt-Key': 'DCC-REG-CERT-ZIP-' + generateUUID() }
  })
  const file = registrationCertificateDownloadResult(response)
  if (!(file.blob instanceof Blob) || file.blob.type.split(';')[0] !== 'application/zip' ||
    (await file.blob.slice(0, 4).text()) !== 'PK\x03\x04') throw new Error('批量下载响应不是有效的 ZIP，已停止保存。')
  return file
}

export const downloadFdaMergedPdf = async (params: { certificateId: Id; versionId: Id; snapshotId: Id; historical: boolean }) => {
  const response = await request.downloadOriginal<any>({
    url: '/dcc/registration-certificates/files/fda-510k/merged-pdf',
    params,
    headers: { 'X-DCC-Download-Attempt-Key': 'DCC-REG-CERT-PDF-' + generateUUID() }
  })
  const file = registrationCertificateDownloadResult(response)
  if (!(file.blob instanceof Blob) || file.blob.type.split(';')[0] !== 'application/pdf' ||
    (await file.blob.slice(0, 5).text()) !== '%PDF-') throw new Error('合并响应不是有效的 PDF，已停止保存。')
  return file
}
