import request from '@/config/axios'
import { downloadByData } from '@/utils/filt'

export type SignatureGovernanceRecordSourceCode =
  | 'FILE'
  | 'BATCH_RECORD'
  | 'MES'
  | 'SHOWROOM'
  | 'BPM'
  | 'MES_WORK_ORDER'

export interface SignatureGovernanceRecordPageReqVO extends PageParam {
  sourceCodes?: SignatureGovernanceRecordSourceCode[]
  keyword?: string
  signatureId?: string
  signerUserId?: number
  signerKeyword?: string
  actionCode?: string
  evidenceHash?: string
  signedAt?: string[]
  businessOccurredAt?: string[]
}

export interface SignatureGovernanceRecordRespVO {
  globalId: string
  sourceCode: SignatureGovernanceRecordSourceCode
  sourceLabel: string
  sourceTable: string
  sourceRecordId: number
  businessRecordId?: number
  businessRecordCode?: string
  businessRecordName?: string
  signerUserId?: number
  signerName?: string
  actorUsernameSnapshot?: string
  actorNicknameSnapshot?: string
  actorDeptNameSnapshot?: string
  actorPostNamesSnapshot?: string
  actorRoleNamesSnapshot?: string
  actionCode?: string
  actionLabel?: string
  meaningCode?: string
  meaningLabel?: string
  comment?: string
  signedAt?: number
  businessOccurredAt?: number
  evidenceHash?: string
  evidenceStatus?: string
  signatureImageId?: number | string
  detailRouteName?: string
  detailPath?: string
}

export interface SignatureGovernanceRecordPdfArtifact {
  blob: Blob
  fileName: string
}

export interface SignatureGovernanceEvidenceDetail {
  globalId: string
  businessOccurredAt?: number
  evidence: {
    id: number | string
    actorId: number | string
    actorDisplayName?: string
    actionCode: string
    subjectType: string
    subjectId: string
    subjectVersion?: string
    meaningLabel?: string
    reason?: string
    signedAt?: string | number
    canonicalContentJson: string
    contentHash?: string
    evidenceHash?: string
  }
  verification: {
    signatureId: number | string
    verificationStatus: string
    digestStatus: string
    timeConsistencyStatus: string
    auditBindingStatus: string
    timeSource: string
    timeTrustStatus: string
    verificationScope: string
    evidenceFormatVersion: string
    reasonCodes: string[]
  }
}

export const getSignatureGovernanceRecordEvidence = (globalId: string): Promise<SignatureGovernanceEvidenceDetail> =>
  request.get({
    url: `/signature-governance/signature-records/${encodeURIComponent(globalId)}/evidence`,
    ignoreErrorMessage: true // 证据弹窗会持续展示本次读取的错误
  })

export const getSignatureGovernanceRecordPage = async (
  params: SignatureGovernanceRecordPageReqVO
): Promise<PageResult<SignatureGovernanceRecordRespVO[]>> => {
  return await request.get({ url: '/signature-governance/signature-records/page', params })
}

export const getMySignatureGovernanceRecordPage = async (
  params: SignatureGovernanceRecordPageReqVO
): Promise<PageResult<SignatureGovernanceRecordRespVO[]>> => {
  return await request.get({ url: '/signature-governance/my-signature-records/page', params })
}

const sanitizeSignatureRecordFileNameSegment = (value: string) => {
  const text = value.trim()
  if (!text) {
    throw new Error('签名记录信息不完整，无法获取签名文件，请刷新后核对')
  }
  return text.replace(/[\\/:*?"<>|\s]+/g, '_')
}

const assertSignatureGovernanceRecordPdfArtifact = (blob: Blob, fileName: string) => {
  if (!fileName.toLowerCase().endsWith('.pdf')) {
    throw new Error('电子签名记录 PDF 响应文件名无效')
  }
  if (blob.type && blob.type !== 'application/pdf') {
    throw new Error('电子签名记录 PDF 响应不是 PDF 文件')
  }
}

export const fetchSignatureGovernanceRecordPdfArtifact = async (
  globalId: number | string
): Promise<SignatureGovernanceRecordPdfArtifact> => {
  const normalizedGlobalId = String(globalId ?? '').trim()
  const fileName = `electronic-signature-${sanitizeSignatureRecordFileNameSegment(normalizedGlobalId)}.pdf`
  const blob = await request.download<Blob>({
    url: `/signature-governance/signature-records/${encodeURIComponent(String(normalizedGlobalId))}/pdf`,
    responseType: 'blob'
  })
  assertSignatureGovernanceRecordPdfArtifact(blob, fileName)
  return { blob, fileName }
}

export const downloadSignatureGovernanceRecordPdf = async (
  globalId: number | string
): Promise<SignatureGovernanceRecordPdfArtifact> => {
  const artifact = await fetchSignatureGovernanceRecordPdfArtifact(globalId)
  const { blob, fileName } = artifact
  downloadByData(blob, fileName, 'application/pdf')
  return artifact
}
