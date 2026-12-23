import type { DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import type { Id, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { is510k, parseFacts, type CertificateFacts } from '../shared/facts'
import { materialView, snapshotFor } from '../detail/materials'

// 只处理本次提交的副本，用户切回原选项时仍可恢复未提交的草稿。
export function clearInactiveFdaFields(facts: CertificateFacts) {
  if (facts.certificateType !== 'FDA') return
  if (facts.submissionType === 'EXEMPT') {
    delete facts.kpNumber
    delete facts.approvalDate
    delete facts.approvalLetterStatus
  }
  if (facts.customerHeld === false) {
    delete facts.customerName
    delete facts.certificateHolder
  }
}

export const kMaterialKinds = [
  'FDA_SE_LETTER',
  'FDA_PRODUCT_DESCRIPTION_SUMMARY',
  'FDA_INDICATIONS_FOR_USE'
] as const

export type KMaterialKind = (typeof kMaterialKinds)[number]

const same = (a: Id, b: Id) => String(a) === String(b)

// Use the same effective selection as the detail view and merged PDF. Legacy
// snapshots may still contain raw references to files from a previous K number.
export function approvedFdaFiles(
  archive: RegistrationArchive,
  detail: DccRegistrationCertificateDetailVO,
  approved: CertificateFacts
) {
  const { version, snapshotId, fdaSelections, files } = archive
  if (version.status !== 'CURRENT' || !same(version.id, detail.versionId) ||
      !same(snapshotId, detail.snapshotId)) {
    throw new Error('注册证版本或快照已变化，请重新打开变更表单')
  }
  if (!is510k(approved)) {
    // The evidence endpoint also returns previous submissions, including retired 510(k) originals.
    const snapshot = snapshotFor(archive, snapshotId)
    const current = parseFacts(snapshot.factsJson)
    if (current.certificateType !== 'FDA' || current.submissionType !== approved.submissionType)
      throw new Error('当前快照与已批准的 FDA 提交类型不一致，请重新打开变更表单')
    const applicable = materialView([archive], archive, snapshot, false).current
    const ids = new Set(applicable.map(file => String(file.id)))
    return files.filter(file => ids.has(String(file.id)))
  }
  const selection = fdaSelections.find(item => same(item.snapshotId, snapshotId))
  if (!selection || selection.kpNumber !== approved.kpNumber) {
    throw new Error('当前快照与已批准的 K 号不一致，请重新打开变更表单')
  }
  const result = selection.parts.map(part => {
    const file = files.find(row => same(row.id, part.fileId) && row.fileStatus === 'BOUND' &&
      row.ownerType === part.ownerType && same(row.ownerId, part.ownerId) && row.fileKind === part.fileKind)
    if (!file) throw new Error('当前快照的材料关联已变化，请刷新后重试')
    return file
  })
  // “其他”不参与 PDF 合并。只在同一 K 号连续生效的快照中查找它的来源。
  const other = 'FDA_PRODUCT_DESCRIPTION_OTHER'
  const optional = files.filter(file => file.fileKind === other && file.fileStatus === 'BOUND')
  if (!optional.length) return result
  const snapshots = [...archive.snapshots].sort((a, b) => b.revisionNo - a.revisionNo)
  const valid = new Set<string>()
  for (const snapshot of snapshots) {
    const facts = parseFacts(snapshot.factsJson)
    if (!is510k(facts) || facts.kpNumber !== approved.kpNumber) break
    valid.add(String(snapshot.id))
  }
  const refs = approved.fdaFileReferences?.[other] as Id[] | undefined
  for (const file of optional) {
    if (refs && !refs.some(id => same(id, file.id))) continue
    const source = file.ownerType === 'VERSION' && same(file.ownerId, version.id)
      ? snapshots.at(-1)?.id
      : file.ownerType === 'CHANGE' && archive.changes.find(change =>
        change.status === 'APPLIED' && same(change.id, file.ownerId))?.resultingSnapshotId
    if (source && valid.has(String(source))) result.push(file)
  }
  return result
}
