import type { ArchiveSnapshot, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import type { buildFields } from './fields'
import { same, selectionFor, type Material } from './materials'

/** Only the already resolved, authorized, applicable files of the selected snapshot are candidates. */
export function fieldMaterials(archive: RegistrationArchive, snapshot: ArchiveSnapshot,
  data: ReturnType<typeof buildFields>, current: Material[]) {
  const fields: Record<string, Material[]> = {}
  const number: Material[] = []
  const selected = selectionFor(archive, snapshot.id)
  for (const file of current) {
    const source = file.source
    if (!file.applicable || !same(source.archive.version.id, archive.version.id)) continue
    if (data.type === 'FDA') {
      if (selected?.kpNumber && selected.kpNumber === data.number &&
        selected.parts.some(part => same(part.fileId, file.id) && same(part.sourceSnapshotId, source.snapshot.id))) {
        number.push(file)
        if (file.fileKind === 'FDA_SE_LETTER' || file.fileKind === 'REGISTRATION_CERTIFICATE') {
          (fields.approvalLetterStatus ??= []).push(file)
        }
      }
      continue
    }
    if (file.section === '主件' && data.number && (source.facts.certificateNo === data.number ||
        (data.type === 'CE' && source.facts.ceCertificates?.some(c => c.certificateNo === data.number)))) {
      number.push(file)
    }
    if (data.type !== 'DOMESTIC') continue
    // A change comparison belongs to the specific changed item, not every file of that application.
    const change = source.change
    const kinds = change
      ? { modelSpecification: 'CHANGE_MODEL_SPECIFICATION', technicalRequirements: 'CHANGE_TECHNICAL_REQUIREMENTS' }
      : { modelSpecification: 'DOMESTIC_MODEL_SPECIFICATION', technicalRequirements: 'DOMESTIC_TECHNICAL_REQUIREMENTS' }
    for (const key of ['modelSpecification', 'technicalRequirements'] as const) {
      if (kinds[key] !== file.fileKind || !snapshot[key]?.trim() || snapshot[key] !== source.snapshot[key]) continue
      if (change && !archive.changeItems.some(item => same(item.changeId, change.id) &&
        item.itemType === (key === 'modelSpecification' ? 'MODEL_SPECIFICATION' : 'TECHNICAL_REQUIREMENTS'))) continue
      const associated = fields[key] ??= []
      associated.push(file)
    }
  }
  return { fields, number }
}
