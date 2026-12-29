import type {
  Application, ArchiveFile, ArchiveSnapshot, Change, FdaSelection, Id, RegistrationArchive, Time
} from '@/api/dcc/registrationCertificate/archive'
import { is510k, isFiling, isFdaExempt, parseFacts, type CertificateFacts } from '../shared/facts'
import { formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'
import { formatRegistrationCertificateDate } from '../shared/state'

export const fileIconKind = (fileName?: string) => {
  const ext = /\.([^.]+)$/.exec(fileName?.trim() || '')?.[1]?.toLowerCase()
  if (ext === 'doc' || ext === 'docx') return 'word'
  if (ext === 'xls' || ext === 'xlsx') return 'excel'
  if (ext === 'pdf') return 'pdf'
  if (ext === 'txt') return 'text'
  return 'generic'
}
export const same = (a?: Id, b?: Id) => a != null && b != null && String(a) === String(b)
export const operationLabel = { initial: '新建', change: '变更', renewal: '延续', support: '支持材料', supplement: '历史补录', modification: '管理员修改' }
type Operation = keyof typeof operationLabel
export type Scope = 'current' | 'initial' | 'change' | 'renewal' | 'history' | 'modification'
export type Treatment = '本次上传' | '沿用' | '已替换' | '退出关联' | '已作废' | '历史留档'
export interface Entry {
  key: string
  operation: Operation
  archive: RegistrationArchive
  snapshot: ArchiveSnapshot
  facts: CertificateFacts
  change?: Change
  request?: Application
  at?: Time
  date: string
  files: ArchiveFile[]
}
export const sharedSnapshot = (entry: Entry) => !!entry.change &&
  same(entry.change.sourceSnapshotId, entry.change.resultingSnapshotId)
export interface Material extends ArchiveFile {
  source: Entry
  label: string
  section: '主件' | '批件' | '附件'
  treatment: Treatment
  applicable: boolean
  status: string
  order: number
}
export interface MaterialGroup {
  entry: Entry
  rows: Material[]
}
export interface MaterialView {
  groups: MaterialGroup[]
  current: Material[]
  all: Material[]
  notices: string[]
}

const fdaKinds = ['FDA_SE_LETTER', 'FDA_PRODUCT_DESCRIPTION_SUMMARY', 'FDA_INDICATIONS_FOR_USE']
const labels: Record<string, string> = {
  DOMESTIC_MODEL_SPECIFICATION: '型号规格表', DOMESTIC_TECHNICAL_REQUIREMENTS: '技术要求',
  DOMESTIC_INSTRUCTIONS: '说明书', DOMESTIC_OTHER_FILE: '其他',
  CHANGE_MODEL_SPECIFICATION: '型号规格变更对比表', CHANGE_TECHNICAL_REQUIREMENTS: '技术要求变更对比表',
  CHANGE_OTHER_FILE: '其他', CE_DOC: 'DOC', CE_IFU: '说明书', CE_OTHER_FILE: '其他',
  CE_PRODUCT_PROOF_LETTER: '产品证明信', CE_PRODUCT_LIST_PROOF: '产品清单证明信', CE_RENEWAL_CONTRACT: 'CE延续合同', CE_RENEWAL_QUOTATION: 'CE延续报价',
  FDA_SE_LETTER: 'Substantially Equivalent (SE) Letter', FDA_PRODUCT_DESCRIPTION_SUMMARY: '510(k) Summary',
  FDA_INDICATIONS_FOR_USE: 'Indications for Use', FDA_PRODUCT_DESCRIPTION_LABELING: 'Labeling',
  FDA_LISTING_SCREENSHOT: '列名截图', FDA_PRODUCT_DESCRIPTION_OTHER: '其他', FDA_PRODUCT_DESCRIPTION: '产品描述',
  RENEWAL_ACCEPTANCE_RECEIPT: '延续受理单', RENEWAL_SUPPLEMENT_NOTICE: '立卷发补单',
  CERTIFICATE_ATTACHMENT: '历史附件'
}
export const selectionProblems = (selection: FdaSelection, number?: string) => {
  const messages = [...selection.errors]
  if (!number || selection.kpNumber !== number) messages.push('材料 K 号与当前快照不一致，不能合并')
  const missing = fdaKinds.filter(kind => !selection.parts.some(p => p.category === kind))
  if (missing.length) messages.unshift('所选快照缺少 ' + missing.map(kind => labels[kind]).join('、'))
  if (new Set(selection.parts.map(p => String(p.fileId))).size !== selection.parts.length) {
    messages.push('指定材料文件重复，不能合并')
  }
  return messages
}
const domestic = ['DOMESTIC_INSTRUCTIONS', 'DOMESTIC_MODEL_SPECIFICATION', 'DOMESTIC_TECHNICAL_REQUIREMENTS', 'DOMESTIC_OTHER_FILE']
const changeKinds = ['CHANGE_MODEL_SPECIFICATION', 'CHANGE_TECHNICAL_REQUIREMENTS', 'CHANGE_OTHER_FILE']
const ce = ['CE_PRODUCT_LIST_PROOF', 'CE_DOC', 'CE_IFU', 'CE_OTHER_FILE']
const isRenewal = (a: RegistrationArchive) => a.version.versionType === 'RENEWAL_CERTIFICATE'
export const snapshotFor = (archive: RegistrationArchive, id: Id) => {
  const snapshot = archive.snapshots.find(s => same(s.id, id) && same(s.versionId, archive.version.id))
  if (!snapshot) throw new Error('记录缺少对应的字段快照，无法确认当时材料。')
  return snapshot
}
export const selectionFor = (a: RegistrationArchive, id: Id) => a.fdaSelections.find(s => same(s.snapshotId, id))
const toDate = (at?: Time) => formatRegistrationCertificateDateTime(at, '—').slice(0, 10)
const byId = <T extends { id: Id }>(files: T[]) => Array.from(new Map(files.map(f => [String(f.id), f])).values())
export const appData = (app?: Application) => app?.detailJson ? JSON.parse(app.detailJson) : {}
export const versionRequest = (a: RegistrationArchive) => {
  const initial = parseFacts(versionSnapshot(a).factsJson)
  const fileOptional = !isRenewal(a) && (isFiling(initial) || isFdaExempt(initial))
  const candidates = a.applications.filter(app => app.status === 'APPROVED' &&
    ((fileOptional && !app.files.length) || app.files.some(file => file.ownerType === 'VERSION' && same(file.ownerId, a.version.id) &&
      a.files.some(f => same(f.id, file.id)))) &&
    appData(app).operation === (isRenewal(a) ? 'RENEWAL_CERTIFICATE' : 'UPLOAD_CERTIFICATE'))
  if (candidates.length > 1) throw new Error('同一版本对应多次正式建档申请，无法确认材料来源。')
  return candidates[0]
}
export const versionSnapshot = (a: RegistrationArchive) => {
  if (a.renewal) return snapshotFor(a, a.renewal.targetSnapshotId)
  const first = a.snapshots.reduce((before, after) => before.revisionNo < after.revisionNo ? before : after)
  return snapshotFor(a, first.id)
}
export function entriesFor(a: RegistrationArchive): Entry[] {
  const snapshot = versionSnapshot(a)
  const request = versionRequest(a)
  const base = a.files.filter(f => f.fileStatus === 'BOUND')
  const modifications = a.modifications.filter(m => JSON.parse(m.detailJson).mode === 'DIRECT')
  const modifiedSnapshots = new Set(modifications.map(m => String(m.snapshotId)))
  const at = request?.requestedAt ?? a.version.formalizedAt
  const entry: Entry = {
    key: 'version-' + a.version.id, operation: isRenewal(a) ? 'renewal' : 'initial', archive: a,
    snapshot, facts: parseFacts(snapshot.factsJson), request, at, date: toDate(at),
    files: base.filter(f => f.ownerType === 'VERSION' && same(f.ownerId, a.version.id) &&
      (f.sourceSnapshotId == null || !modifiedSnapshots.has(String(f.sourceSnapshotId))))
  }
  const entries = [entry]
  for (const modification of modifications) {
    const modified = snapshotFor(a, modification.snapshotId)
    const changes = JSON.parse(modification.detailJson).fileChanges ?? []
    const ids = new Set(changes.flatMap((change: {replacement: Array<{id: Id}>}) => change.replacement.map(file => String(file.id))))
    const files = base.filter(file => ids.has(String(file.id)) && same(file.sourceSnapshotId, modified.id))
    entries.push({ ...entry, key: 'modification-' + modified.id, operation: 'modification', snapshot: modified,
      facts: parseFacts(modified.factsJson), request: undefined, at: modification.occurredAt,
      date: toDate(modification.occurredAt), files })
  }
  for (const change of a.changes) {
    // A late approval that was voided before activation has no effective snapshot.
    if (change.resultingSnapshotId == null) continue
    const snapshot = snapshotFor(a, change.resultingSnapshotId)
    const request = a.applications.find(r => same(r.id, change.requestId))
    const files = base.filter(f => f.ownerType === 'CHANGE' && same(f.ownerId, change.id))
    const at = change.appliedAt ?? request?.completedAt
    entries.push({
      key: 'change-' + change.id, operation: change.historicalSupplement ? 'supplement' : 'change',
      archive: a, snapshot, facts: parseFacts(snapshot.factsJson), change, request, at,
      date: change.approvalDate ? formatRegistrationCertificateDate(change.approvalDate) : toDate(at), files
    })
  }
  for (const file of base.filter(f => f.ownerType === 'SUPPORTING_DOCUMENT')) {
    entries.push({ ...entry, key: 'support-' + file.id, operation: 'support', request: undefined,
      at: file.boundAt, date: toDate(file.boundAt), files: [file] })
  }
  return entries
}

export function classify(entry: Entry, file: ArchiveFile) {
  const { operation, facts } = entry
  const type = facts.certificateType
  const kind = file.fileKind
  const isChange = operation === 'change'
  const isRegistration = kind === 'REGISTRATION_CERTIFICATE'
  const category = is510k(facts) && isRegistration && (operation === 'initial' || operation === 'modification') ? 'FDA_SE_LETTER' : kind
  let label = labels[category] ?? kind
  let section: Material['section'] = '附件'
  let upload = false
  if (type === 'FDA') {
    if (is510k(facts)) {
      upload = (category === 'FDA_SE_LETTER' ? (isRegistration && (operation === 'initial' || operation === 'modification')) || isChange
        : fdaKinds.includes(category)) || kind === 'FDA_PRODUCT_DESCRIPTION_OTHER'
    } else {
      if (isRegistration || kind === 'CHANGE_APPROVAL') {
        label = '批准信函'
        section = '主件'
      }
      if (kind === 'FDA_PRODUCT_DESCRIPTION_SUMMARY') label = 'Summary'
      upload = facts.submissionType === 'EXEMPT' ? kind === 'FDA_LISTING_SCREENSHOT' :
        section === '主件' || ['FDA_PRODUCT_DESCRIPTION_SUMMARY', 'FDA_PRODUCT_DESCRIPTION_LABELING', 'FDA_PRODUCT_DESCRIPTION_OTHER'].includes(kind)
    }
  } else if (isChange && kind === 'CHANGE_APPROVAL') {
    section = '批件'
    label = type === 'CE' ? '变更批件文件' : '变更批件'
    upload = type === 'DOMESTIC'
  } else if (isRegistration && (!isChange || type === 'CE')) {
    section = '主件'
    label = type === 'CE'
      ? isChange ? '变更注册证文件' : operation === 'renewal' ? '延续注册证文件' : '注册证文件'
      : operation === 'renewal' ? '延续注册证主件' : '注册证主件'
    upload = true
  } else if (type === 'CE') {
    upload = ce.includes(kind)
  } else {
    upload = isChange ? changeKinds.includes(kind) || kind === 'DOMESTIC_INSTRUCTIONS'
      : domestic.includes(kind)
  }
  let treatment: Treatment = upload ? '本次上传' : '历史留档'
  if (operation === 'support' || operation === 'supplement') treatment = '历史留档'
  if (operation === 'renewal' && type === 'CE' && kind === 'CERTIFICATE_ATTACHMENT' &&
    entry.request && !entry.request.files.some(f => same(f.id, file.id))) treatment = '沿用'
  if (operation === 'renewal' && type === 'DOMESTIC' && kind === 'DOMESTIC_INSTRUCTIONS' &&
    entry.request && !entry.request.files.some(f => same(f.id, file.id))) treatment = '沿用'
  const order = is510k(facts) && fdaKinds.includes(category) ? fdaKinds.indexOf(category) : 10
  return { section, label, category, treatment, order }
}

const groupSort = (a: MaterialGroup, b: MaterialGroup) =>
  (a.entry.date === '—' ? '' : a.entry.date).localeCompare(b.entry.date === '—' ? '' : b.entry.date) * -1 ||
  b.entry.snapshot.revisionNo - a.entry.snapshot.revisionNo
const sortedRows = (items: Material[]) => byId(items).sort((a, b) => a.order - b.order)
const earlierSnapshot = (a: RegistrationArchive, id: Id) =>
  a.snapshots.find(s => same(s.id, id))
export const beforeActivation = (a: RegistrationArchive, s: ArchiveSnapshot) => {
  const activatedId = a.renewal?.activatedSnapshotId
  return a.version.status === 'PENDING_EFFECTIVE' ||
    (activatedId != null && s.revisionNo < snapshotFor(a, activatedId).revisionNo)
}
const withTreatment = (file: Material, treatment: Treatment): Material => ({ ...file, treatment })
const atTime = (archive: RegistrationArchive, snapshot: ArchiveSnapshot) =>
  beforeActivation(archive, snapshot) ? '待生效'
    : archive.version.status === 'OLD' || !same(snapshot.id, archive.snapshotId) ? '当时适用' : '当前适用'

// Every record keeps its own references. Only the flat current view deduplicates business IDs.
export function materialView(archives: RegistrationArchive[], selected: RegistrationArchive,
  snapshot: ArchiveSnapshot, historical: boolean): MaterialView {
  const facts = parseFacts(snapshot.factsJson)
  const isSame = (a: RegistrationArchive) => same(a.version.id, selected.version.id)
  const allEntries = archives.flatMap(entriesFor)
  const pending = beforeActivation(selected, snapshot)
  const visible = allEntries.filter(e => {
    if (!historical) return !pending || isSame(e.archive)
    if (!isSame(e.archive) || e.snapshot.revisionNo > snapshot.revisionNo) return false
    if (selected.version.status === 'OLD' && same(snapshot.id, selected.snapshotId)) return true
    if (e.operation === 'support') return false
    // An operation that reused a field snapshot occurred after that snapshot was created.
    return !same(e.snapshot.id, snapshot.id) || !sharedSnapshot(e)
  })
  const relationIds = pending ? [] : [...new Set<string>((facts.domesticChangeIds ?? []).map(String))]
  const linked = (entry: Entry) => facts.certificateType === 'DOMESTIC' && !!entry.change &&
    (historical || entry.change.status === 'APPLIED') && !entry.change.historicalSupplement &&
    !isSame(entry.archive) && relationIds.includes(String(entry.change.id))
  const relevant = allEntries.filter(e => visible.includes(e) || linked(e))
  // Ordinary attachments accumulate; only instructions supersede earlier instructions.
  // Administrator replacements use the exact audited IDs, never a category/name guess.
  const replacementKinds = new Set(['DOMESTIC_INSTRUCTIONS', 'CE_IFU'])
  const candidates = relevant.filter(entry => isSame(entry.archive) && entry.snapshot.revisionNo <= snapshot.revisionNo &&
    entry.operation !== 'supplement' && entry.operation !== 'support' && (historical || entry.change?.status !== 'VOIDED'))
  const latest = new Map<string, number>()
  for (const entry of candidates) for (const file of entry.files) if (replacementKinds.has(file.fileKind)) {
    latest.set(file.fileKind, Math.max(latest.get(file.fileKind) ?? -1, entry.snapshot.revisionNo))
  }
  const replacedIds = new Set<string>()
  for (const modification of selected.modifications) {
    if (snapshotFor(selected, modification.snapshotId).revisionNo > snapshot.revisionNo) continue
    const data = JSON.parse(modification.detailJson)
    if (data.mode !== 'DIRECT') continue
    for (const change of data.fileChanges ?? []) for (const file of change.previous ?? []) replacedIds.add(String(file.id))
  }
  // A → B → A is a new filing for A. Even optional attachments must come from
  // the uninterrupted K-number history ending at the selected snapshot.
  // 只在连续的同一提交类型内沿用材料。切出豁免再切回不能自动取回旧截图。
  const lastFdaSwitch = facts.certificateType === 'FDA' && !is510k(facts) ? selected.snapshots.reduce((latest, s) => {
    if (s.revisionNo >= snapshot.revisionNo || s.revisionNo <= latest) return latest
    return parseFacts(s.factsJson).submissionType === facts.submissionType ? latest : s.revisionNo
  }, -1) : -1
  const lastOtherSubmission = is510k(facts) ? selected.snapshots.reduce((latest, s) => {
    if (s.revisionNo >= snapshot.revisionNo || s.revisionNo <= latest) return latest
    const prior = parseFacts(s.factsJson)
    return is510k(prior) && prior.kpNumber === facts.kpNumber ? latest : s.revisionNo
  }, -1) : -1
  const selectedFiles = selectionFor(selected, snapshot.id)
  const notices = selectedFiles ? selectionProblems(selectedFiles, facts.kpNumber) : []
  const statusAtTime = atTime(selected, snapshot)
  const baseRows: Material[] = []
  const rowsByEntry = new Map<Entry, Material[]>()
  // A renewal may start from a changed CE certificate, not the initial VERSION file.
  const ceMainAt = (at: ArchiveSnapshot) => {
    const candidates = relevant.filter(e => same(e.archive.version.id, at.versionId) &&
      e.snapshot.revisionNo <= at.revisionNo && e.facts.certificateType === 'CE' &&
      e.files.some(f => f.fileKind === 'REGISTRATION_CERTIFICATE') &&
      (historical || e.change?.status !== 'VOIDED') && e.operation !== 'supplement')
      .sort((a, b) => b.snapshot.revisionNo - a.snapshot.revisionNo || Number(sharedSnapshot(b)) - Number(sharedSnapshot(a)))
    const first = candidates[0]
    if (first && candidates.slice(1).some(e => same(e.snapshot.id, first.snapshot.id) &&
        sharedSnapshot(e) === sharedSnapshot(first))) {
      notices.push('同一字段快照下有多次 CE 主件变更，无法确认适用原件，请按业务记录查看。')
      return undefined
    }
    return first
  }
  const ceMain = facts.certificateType === 'CE' ? ceMainAt(snapshot) : undefined

  for (const entry of relevant) {
    const ownVersion = isSame(entry.archive)
    const recorded = entry.snapshot.revisionNo <= snapshot.revisionNo
    const applicableChange = !entry.change || entry.change.status === 'APPLIED' || historical
    const isCandidate = (ownVersion && recorded && applicableChange) || linked(entry)
    const rows: Material[] = []
    for (const file of entry.files) {
      const { label, section, category, order, treatment } = classify(entry, file)
      let applicable = isCandidate && treatment !== '历史留档'
      let status = entry.archive.version.status === 'PENDING_EFFECTIVE' ? '待生效' : '历史留档'
      if (!historical && entry.change?.status === 'VOIDED') status = '已作废'
      if (!historical && section === '主件' && entry.archive.version.status === 'OLD' &&
          entry.change?.status !== 'VOIDED') status = '已替换'
      if (entry.facts.certificateType === 'CE' && section === '主件' && ownVersion && ceMain !== entry) {
        applicable = false
        if (ceMain && recorded && status !== '已作废') status = '已替换'
      }
      if (isCandidate && entry.snapshot.revisionNo <= lastFdaSwitch) {
        applicable = false
        if (treatment === '本次上传') status = '退出关联'
      }
      if (isCandidate && (is510k(entry.facts) || is510k(facts))) {
        if (!is510k(facts) || !is510k(entry.facts) || !facts.kpNumber ||
            facts.kpNumber !== entry.facts.kpNumber || entry.snapshot.revisionNo <= lastOtherSubmission) {
          applicable = false
          if (treatment === '本次上传') status = '退出关联'
        } else if (fdaKinds.includes(category)) {
          const part = selectedFiles?.parts.find(p => p.category === category)
          applicable = selectedFiles?.kpNumber === facts.kpNumber && !!part && same(part.fileId, file.id)
          if (part && !applicable) status = '已替换'
        } else if (file.fileKind === 'FDA_PRODUCT_DESCRIPTION_OTHER' && facts.fdaFileReferences?.[file.fileKind]) {
          applicable = facts.fdaFileReferences[file.fileKind].some((id: Id) => same(id, file.id))
          if (!applicable) status = '退出关联'
        }
      }
      if (isCandidate && ((ownVersion && replacementKinds.has(file.fileKind) &&
          entry.snapshot.revisionNo < (latest.get(file.fileKind) ?? entry.snapshot.revisionNo)) || replacedIds.has(String(file.id)))) {
        applicable = false
        status = '已替换'
      }
      if (applicable) status = statusAtTime
      const row: Material = { ...file, source: entry, label, section, treatment, applicable, status, order }
      rows.push(row)
      baseRows.push(row)
    }
    rowsByEntry.set(entry, rows)
  }
  const byFile = (id: Id) => baseRows.find(f => same(id, f.id))
  const groups = visible.map(entry => {
    const rows = [...(rowsByEntry.get(entry) ?? [])]
    const a = entry.archive
    if (entry.change && is510k(entry.facts)) {
      const now = selectionFor(a, entry.snapshot.id)
      const before = selectionFor(a, entry.change.sourceSnapshotId)
      for (const part of now?.parts ?? []) {
        const file = byFile(part.fileId)
        if (file && file.source !== entry) rows.push(withTreatment(file, '沿用'))
      }
      for (const part of before?.parts ?? []) {
        const file = byFile(part.fileId)
        if (!file || now?.parts.some(p => same(p.fileId, file.id))) continue
        if (before?.kpNumber !== now?.kpNumber) rows.push(withTreatment(file, '退出关联'))
        else if (now?.parts.some(p => p.category === part.category)) rows.push(withTreatment(file, '已替换'))
      }
    }
    if (entry.operation === 'renewal' && a.renewal) {
      const relation = a.renewal
      const activated = !(isSame(a) && pending) && relation.activatedSnapshotId && earlierSnapshot(a, relation.activatedSnapshotId)
      const retained = activated ? (parseFacts(activated.factsJson).domesticChangeIds ?? []).map(String) : []
      const voids = (relation.voidChangeIds ?? []).map(String)
      // A retained approval belongs to its original change. When the source archive is not
      // visible, attach only the originals released with this renewal to its existing record.
      if (activated && entry.facts.certificateType === 'DOMESTIC' && a.version.status === 'CURRENT') {
        for (const file of a.files) {
          if (file.ownerType !== 'CHANGE' || file.fileStatus !== 'BOUND' || !same(file.accessVersionId, a.version.id) ||
              file.sourceSnapshotId == null || !retained.includes(String(file.ownerId)) || byFile(file.id)) continue
          const decision = a.domesticDecisions.find(d => same(d.changeId, file.ownerId))
          if (decision?.status !== 'APPLIED' || voids.includes(String(file.ownerId))) continue
          const applicable = isSame(a) && relationIds.includes(String(file.ownerId))
          const { label, section, order } = classify({ ...entry, operation: 'change' }, file)
          const row: Material = { ...file, source: entry, label, section, order, applicable, treatment: '沿用',
            status: applicable ? statusAtTime : '历史留档' }
          baseRows.push(row)
          rows.push(row)
        }
      }
      const ceRenewal = entry.facts.certificateType === 'CE'
      const source = ceRenewal && archives.find(item => same(item.version.id, relation.sourceVersionId))
      const origin = source && earlierSnapshot(source, relation.sourceSnapshotId)
      const originalMain = origin && ceMainAt(origin)
      for (const row of baseRows) {
        if (same(row.source.archive.version.id, relation.sourceVersionId) && row.section === '主件' &&
            (ceRenewal ? row.source === originalMain : !row.source.change)) {
          const action = !activated ? '历史留档' : relation.sourceStatus === 'VOIDED' ? '已作废' : '已替换'
          rows.push(withTreatment(row, action))
        }
        if (!row.source.change || entry.facts.certificateType !== 'DOMESTIC') continue
        const changeId = String(row.source.change.id)
        if (activated && voids.includes(changeId) && row.source.change.status === 'VOIDED') rows.push(withTreatment(row, '已作废'))
        if (activated && retained.includes(changeId)) rows.push(withTreatment(row, '沿用'))
      }
    }
    return { entry, rows: sortedRows(rows) }
  }).sort(groupSort)
  if (relationIds.length && !pending) {
    const missing = relationIds.filter(id => !archives.some(a => a.changes.some(change => same(change.id, id) && change.instructionsOnly) || a.changeItems.some(item => same(item.changeId,id) && item.itemType === 'INSTRUCTIONS_ONLY')) && !baseRows.some(r => r.ownerType === 'CHANGE' && same(r.ownerId, id) && r.section === '批件'))
    if (missing.length) {
      notices.push('有 ' + missing.length + ' 项沿用批件未返回可查看原件，请核对批件状态和文件绑定。')
      for (const id of missing) {
        const decision = selected.domesticDecisions.find(d => same(d.changeId, id))
        if (!decision) continue
        const disposition = !historical && decision.status === 'VOIDED' ? '后续已作废' : '生效时沿用'
        notices.push(['变更批件', formatRegistrationCertificateDate(decision.approvalDate),
          decision.replayed ? '待生效期间新增' : '', disposition].filter(Boolean).join(' · '))
      }
    }
  }
  const current = sortedRows(baseRows.filter(row => row.applicable).map(row => {
    const inherited = linked(row.source) || (is510k(facts) && row.order < 10 && !same(row.source.snapshot.id, snapshot.id))
    return inherited ? withTreatment(row, '沿用') : row
  }))
  return { groups, current, all: byId(baseRows), notices }
}

// Forms and the read-only detail must use the same set of applicable originals.
export function approvedVersionFiles(archive: RegistrationArchive, versionId: Id, snapshotId: Id) {
  if (!same(archive.version.id, versionId) || !same(archive.snapshotId, snapshotId) ||
      !['CURRENT', 'PENDING_EFFECTIVE'].includes(archive.version.status)) {
    throw new Error('注册证版本或快照已变化，请重新打开办理页面')
  }
  const view = materialView([archive], archive, snapshotFor(archive, snapshotId), false)
  const applicable = new Set(view.current.map(file => String(file.id)))
  return archive.files.filter(file => applicable.has(String(file.id)))
}

export function filterGroups(view: MaterialView, scope: Scope, focus: string, keyword: string, category: string, kpNumber = '') {
  const search = keyword.trim().toLowerCase()
  const match = (row: Material) => (!category || row.label === category) &&
    (!kpNumber || is510k(row.source.facts) && row.source.facts.kpNumber === kpNumber) &&
    [row.originalName, row.label, row.source.date, row.source.facts.kpNumber].some(v => v?.toLowerCase().includes(search))
  const result: MaterialGroup[] = []
  if (!focus && scope === 'current') {
    // A retained approval can belong to an earlier version outside the historical timeline.
    const current = new Map<string, MaterialGroup>()
    for (const row of view.current.filter(match)) {
      const entry = row.source
      if (!current.has(entry.key)) current.set(entry.key, { entry, rows: [] })
      current.get(entry.key)!.rows.push(row)
    }
    return [...current.values()]
  }
  for (const group of view.groups) {
    const { entry } = group
    let rows: Material[]
    if (focus) {
      if (entry.key !== focus) continue
      rows = group.rows
    } else if (scope === 'history') {
      rows = group.rows.filter(f => !f.applicable && f.source.key === entry.key && f.status !== '待生效')
    } else {
      if (scope !== entry.operation) continue
      rows = group.rows.filter(f => f.treatment === '本次上传')
    }
    rows = rows.filter(match)
    if (rows.length) result.push({ entry, rows })
  }
  return result
}

/** Counts business treatments separately, preserving explicitly recorded relationships. */
export function materialCounts(rows: Material[]): Record<Treatment, number> {
  const counts: Record<Treatment, number> = { 本次上传: 0, 沿用: 0, 已替换: 0, 退出关联: 0, 已作废: 0, 历史留档: 0 }
  for (const row of rows) counts[row.treatment]++
  return counts
}
export function materialCountText(rows: Material[]): string {
  return Object.entries(materialCounts(rows)).filter(([, count]) => count > 0)
    .map(([label, count]) => `${label} ${count} 份`).join(' · ')
}

export const materialGroupTitle = (row: Material) => {
  const number = row.source.facts.kpNumber
  return row.section === '附件'
      ? number ? number + ' · 附件' : row.treatment === '沿用' ? '沿用附件（非本次上传）' : '附件'
      : row.source.facts.certificateType === 'DOMESTIC' ? '证件主件与批件' : '注册证主件'
}
