import { requireExactJavaLong } from '@/utils/exactJavaLong'

type SignatureOrderRecord = {
  id?: number | string
  signedAt?: string
}

export const selectLatestSignature = <T extends SignatureOrderRecord>(
  records: T[],
  signedAtMillis: (record: T) => number
) => {
  records.forEach((record) => {
    requireExactJavaLong(record.id, '签名记录编号')
    const signedAt = signedAtMillis(record)
    if (!Number.isFinite(signedAt)) {
      throw new Error('签名记录缺少有效服务器签署时间，无法确定最新签名。')
    }
  })
  return records.reduce<T | undefined>((latest, candidate) => {
    if (!latest) return candidate
    const timeDifference = signedAtMillis(candidate) - signedAtMillis(latest)
    if (timeDifference !== 0) return timeDifference > 0 ? candidate : latest
    return BigInt(candidate.id!) > BigInt(latest.id!) ? candidate : latest
  }, undefined)
}

type FieldVersion = { fieldAuditRevision?: number; fieldAuditHeadHash?: string }
type SignaturePosition = {
  actionType?: string
  signatureCellKey?: string
  rowIndex?: number
  columnIndex?: number
}

// An approval belongs to a specific cell. A field-change signature covers the changed
// form revision, so it has no cell coordinates and must match the current audit chain.
export const matchesSignatureCell = (
  marker: SignaturePosition,
  record: FieldVersion & {
    actionType?: string
    signatureCellKey?: string
    signatureRowIndex?: number
    signatureColumnIndex?: number
  },
  current?: FieldVersion
) => {
  if (!marker.actionType || marker.actionType !== record.actionType) return false
  if (marker.actionType === 'FIELD_CHANGE' &&
      (current?.fieldAuditRevision == null || !current.fieldAuditHeadHash ||
       current.fieldAuditRevision !== record.fieldAuditRevision ||
       current.fieldAuditHeadHash !== record.fieldAuditHeadHash)) return false
  if (current?.fieldAuditRevision != null && record.fieldAuditRevision != null &&
      current.fieldAuditRevision !== record.fieldAuditRevision) return false
  if (current?.fieldAuditHeadHash && record.fieldAuditHeadHash &&
      current.fieldAuditHeadHash !== record.fieldAuditHeadHash) return false
  if (record.signatureCellKey && marker.signatureCellKey && record.signatureCellKey !== marker.signatureCellKey) {
    return false
  }
  if (record.signatureRowIndex != null || record.signatureColumnIndex != null) {
    return record.signatureRowIndex != null && record.signatureColumnIndex != null &&
      marker.rowIndex === record.signatureRowIndex && marker.columnIndex === record.signatureColumnIndex
  }
  if (record.signatureCellKey) return record.signatureCellKey === marker.signatureCellKey
  return ['FIELD_CHANGE', 'SUBMIT', 'FORM_REVIEW', 'ARCHIVE_SEAL'].includes(marker.actionType)
}
