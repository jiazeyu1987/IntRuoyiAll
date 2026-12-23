import type { RegistrationDownloadOption } from '@/api/dcc/registrationCertificate'
import type { RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { ceRecords } from '../detail/fields'
import { materialView, operationLabel, same, selectionFor, snapshotFor } from '../detail/materials'
import { is510k, parseFacts } from '../shared/facts'
import type { DownloadFile } from './types'

function identity(archive: RegistrationArchive, snapshot = snapshotFor(archive, archive.snapshotId)) {
  const facts = parseFacts(snapshot.factsJson)
  const type = facts.certificateType
  const records = ceRecords(archive, facts)
  const number = type === 'FDA' ? facts.submissionType === 'EXEMPT' ? facts.listingNumber : facts.kpNumber
    : records.length ? records[records.length - 1].certificateNo : facts.certificateNo
  const label = type === 'DOMESTIC' ? '注册证号' : type === 'CE' ? '证书编号'
    : is510k(facts) ? 'K 号' : facts.submissionType === 'EXEMPT' ? '列名号' : 'K/P 号'
  return { facts, number, label, snapshot }
}

// Use the entire authorized archive even when the user entered from an earlier snapshot.
export function downloadCatalog(archives: RegistrationArchive[]) {
  const currentVersions = archives.filter(a => a.version.status === 'CURRENT')
  if (currentVersions.length > 1) throw new Error('读取期间证件版本发生变化，请重新加载材料')
  const current = currentVersions[0]
  const anchor = current ?? archives[0]
  const { snapshot, facts, number, label } = identity(anchor)
  const view = materialView(archives, anchor, snapshot, false)
  const rows = new Map([...view.all, ...view.current].map(row => [String(row.id), row]))
  const selection = current && is510k(facts) && selectionFor(current, snapshot.id)
  const files = [...rows.values()].map((row): DownloadFile => {
    const { archive, snapshot: sourceSnapshot, operation, date } = row.source
    const source = identity(archive, sourceSnapshot)
    const historical = !current || !row.applicable
    const isFda = facts.certificateType === 'FDA'
    const original = [source.label, source.number || '未记录'].join(' ')
    const groupName = row.status === '待生效' ? '待生效材料 · ' + original : historical ? '历史材料 · ' + original
      : '当前适用材料' + (isFda && number ? ' · ' + number : '')
    const groupId = historical ? [archive.version.id, source.number ? original : sourceSnapshot.id].join('/') : 'current'
    const currentFdaTrio = !historical && !!selection && selection.kpNumber === facts.kpNumber &&
      selection.parts.some(part => same(part.fileId, row.id) && same(part.sourceSnapshotId, sourceSnapshot.id) &&
        ['FDA_SE_LETTER', 'FDA_PRODUCT_DESCRIPTION_SUMMARY', 'FDA_INDICATIONS_FOR_USE'].includes(part.category))
    const inherited = row.treatment === '沿用'
    return {
      id: row.id, fileKind: row.fileKind, originalName: row.originalName, materialLabel: row.label,
      source: row.accessVersionId != null ? '延续 · 沿用 · 变更批件 #' + row.ownerId
        : [operationLabel[operation], inherited ? '沿用' : '', inherited || historical ? original : ''].filter(Boolean).join(' · '),
      date, historical, groupId, groupName, currentFdaTrio,
      materialStatus: historical ? row.status : inherited ? '当前适用 · 沿用' : '当前适用',
      status: 'BLOCKED',
      reason: row.status === '待生效' ? '该版本尚未生效' : row.status === '已作废' ? '材料已作废'
        : '文件状态或访问条件不满足，请核对版本、有效期和查看权限'
    }
  })
  return {
    productName: facts.certificateType === 'DOMESTIC' ? snapshot.productName : facts.productNameEn || snapshot.productName,
    certificateType: facts.certificateType, certificateNo: number || '未记录', certificateNumberLabel: label,
    files: files.sort((a, b) => Number(a.historical) - Number(b.historical))
  }
}

export function applyOptions(files: DownloadFile[], options: RegistrationDownloadOption[]) {
  const byId = new Map(options.map(item => [String(item.businessFileId), item]))
  const revisions = new Map<string, string>()
  const updated = files.map(file => {
    const item = byId.get(String(file.id))
    if (!item) return file
    if (item.revision) revisions.set(String(file.id), item.revision)
    else if (item.status !== 'PENDING' && item.status !== 'AUTHORIZED') throw new Error('材料缺少版本信息，请刷新后重试')
    return { ...file, status: item.status, rejectReason: item.rejectReason, reason: undefined }
  })
  return { files: updated, revisions }
}
