import { isFiling } from '../shared/facts'
import type { Application, Id, RegistrationArchive, Time } from '@/api/dcc/registrationCertificate/archive'
import { parseFacts } from '../shared/facts'
import { formatRegistrationCertificateChangeType, formatRegistrationCertificateChangeValue } from '../shared/changeDisplay'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { formatRegistrationCertificateDate as date } from '../shared/state'
import { compareValues, yesNo, type Comparison } from './fields'
import { appData, beforeActivation, operationLabel, same, snapshotFor, type Entry, type Material, type MaterialView } from './materials'

interface RecordRow {
  key: string
  title: string
  time?: Time
  date: string
  archive: RegistrationArchive
  snapshotId?: Id
  changeStatus?: string
  fields: Array<{ label: string; value: string }>
  reason?: string
  changes: Comparison[]
  relations: string[]
  request?: Application
  materials: Material[]
  entry?: Entry
}
const value = (label: string, v: string | undefined) => ({ label, value: v || '—' })

export function renewalDecisions(a: RegistrationArchive, archives: RegistrationArchive[]) {
  const relation = a.renewal
  if (!relation) return ['未记录延续与原证的关联。']
  const active = relation.activatedSnapshotId != null
  const retained: Id[] = active ? parseFacts(snapshotFor(a, relation.activatedSnapshotId!).factsJson).domesticChangeIds ?? [] : []
  const voided = relation.voidChangeIds ?? []
  const original = archives.find(item => same(item.version.id, relation.sourceVersionId))
  const source = original?.snapshots.find(s => same(s.id, relation.sourceSnapshotId))
  const originalNumber = source ? parseFacts(source.factsJson).certificateNo : undefined
  const originalResult = active
    ? relation.sourceStatus === 'VOIDED' ? '已作废' : relation.sourceStatus === 'OLD' ? '已替换，保留历史记录' : '生效结果待核对'
    : relation.voidOriginalCertificate == null ? '未记录作废选择' : relation.voidOriginalCertificate ? '生效时拟作废' : '待生效，尚未作废'
  const rows = [['原证', originalNumber, originalResult].filter(Boolean).join(' · ')]
  const ids = new Set([...voided, ...retained].map(String))
  if (!active && original) {
    const current = parseFacts(snapshotFor(original, original.snapshotId).factsJson)
    for (const id of current.domesticChangeIds ?? []) ids.add(String(id))
    for (const c of original.changes) {
      if (c.status === 'APPLIED' && !c.historicalSupplement) ids.add(String(c.id))
    }
  }
  for (const id of ids) {
    const decision = a.domesticDecisions.find(c => same(c.changeId, id))
    const prior = archives.find(item => item.changes.some(c => same(c.id, id)))
    const change = prior?.changes.find(c => same(c.id, id))
    const names = (prior ?? a).files.filter(f => f.ownerType === 'CHANGE' && same(f.ownerId, id) && f.fileKind === 'CHANGE_APPROVAL')
      .map(f => f.originalName).join('、')
    const removed = voided.some(v => same(v, id))
    const state = decision?.status ?? change?.status
    const status = !active ? removed ? '拟作废，当前仍适用' : '待生效，仍适用'
      : removed ? state === 'VOIDED' ? '已作废' : '作废结果未核实'
        : retained.some(v => same(v, id)) ? '生效时沿用' : '未记录处理结果'
    const when = date(decision?.approvalDate ?? change?.approvalDate)
    rows.push(['变更批件', when, names || (removed && state === 'VOIDED' ? '原件已作废' : '未返回可查看原件'), active && decision?.replayed ? '待生效期间新增' : '', status]
      .filter(Boolean).join(' · '))
  }
  return rows
}

function formatChangeStatus(status: string) {
  if (status === 'APPLIED') return '已变更'
  if (status === 'PENDING_APPROVAL') return '待审批'
  if (status === 'REJECTED') return '已驳回'
  if (status === 'VOIDED') return '已作废'
  throw new Error('未识别的变更状态：' + status)
}

function differences(archive: RegistrationArchive, changeId: Id, facts: Entry['facts']): Comparison[] {
  const rows: Comparison[] = []
  for (const item of archive.changeItems.filter(i => same(i.changeId, changeId))) {
    if (item.itemType === 'CERTIFICATE_INFORMATION') {
      const before = JSON.parse(item.beforeValueJson)?.value
      const after = JSON.parse(item.afterValueJson)?.value
      if (before && after) {
        rows.push(...compareValues(parseFacts(before), parseFacts(after), facts))
        continue
      }
    }
    rows.push({ label: isFiling(facts) && item.itemType === 'PRODUCTION_RELATION' ? '生产方式' : formatRegistrationCertificateChangeType(item.itemType),
      before: formatRegistrationCertificateChangeValue(item.itemType, item.beforeValueJson),
      after: formatRegistrationCertificateChangeValue(item.itemType, item.afterValueJson) })
  }
  return rows
}
function changesForModification(a: RegistrationArchive, m: RegistrationArchive['modifications'][number]) {
  const details = JSON.parse(m.detailJson)
  const snapshot = snapshotFor(a, m.snapshotId)
  const after = parseFacts(snapshot.factsJson)
  const append = m.eventType === 'PRODUCT_BINDING_ADD'
  const before = append ? a.snapshots.find(s => s.revisionNo === snapshot.revisionNo - 1)
    : a.snapshots.find(s => same(s.id, details.snapshotId))
  const rows = append ? [] : compareValues(details.before ?? {}, details.after ?? {}, after)
  if (before) {
    const changes = [...compareValues(parseFacts(before.factsJson), after, after), ...compareValues(before, snapshot, after)]
    for (const row of changes) if (!rows.some(r => r.label === row.label)) rows.push(row)
  }
  return { reason: details.input?.reason, rows }
}
export function buildRecords(view: MaterialView, archives: RegistrationArchive[], historicalSnapshotId?: Id): RecordRow[] {
  const records: RecordRow[] = []
  for (const { entry, rows } of view.groups) {
    const { change, archive, facts, request, operation } = entry
    if (operation === 'initial' || operation === 'support') continue
    const fields: RecordRow['fields'] = []
    let relations: string[] = []
    const renewal = operation === 'renewal'
    const pending = renewal && (archive.version.status === 'PENDING_EFFECTIVE' || (historicalSnapshotId != null &&
      beforeActivation(archive, snapshotFor(archive, historicalSnapshotId))))
    if (renewal && (isFiling(facts) || facts.certificateType === 'FDA')) continue
    if (renewal) {
      const v = archive.version
      if (facts.certificateType === 'DOMESTIC') {
        fields.push(value('产品分类是否变更', yesNo(v.categoryChanged)))
        if (v.categoryChanged === true) {
          fields.push(value('变更后注册证号', facts.certificateNo), value('变更后类别', facts.classification))
        }
      } else {
        fields.push(value('证书编号', facts.certificateNo), value('产品分类', facts.classification))
      }
      fields.push(value('批准日期', date(v.approvalDate)),
        value('生效日期', date(v.effectiveDate)), value('有效期至', date(v.expiryDate)),
        value('实际生效时间', pending ? '—' : dateTime(archive.renewal?.activatedAt, '—')))
      if (facts.certificateType === 'DOMESTIC') relations = renewalDecisions(pending && archive.renewal
        ? { ...archive, renewal: { ...archive.renewal, activatedSnapshotId: undefined } } : archive, archives)
    } else if (change) {
      if (!isFiling(facts) && facts.certificateType !== 'FDA') fields.push(value('本次批准日期', date(change.approvalDate)))
      if (change.sourceKpNumber || change.targetKpNumber) fields.push(value('原 K 号', change.sourceKpNumber), value('本次 K 号', change.targetKpNumber))
      fields.push(value('变更生效时间', dateTime(change.appliedAt, '—')))
    }
    const note = appData(request)
    records.push({
      entry, archive, key: entry.key, time: entry.at, date: entry.date, snapshotId: entry.snapshot.id,
      title: operationLabel[operation] + (pending ? ' · 待生效' : ''),
      changeStatus: change && operation === 'change'
        ? formatChangeStatus(historicalSnapshotId != null && change.status === 'VOIDED' ? 'APPLIED' : change.status) : undefined,
      fields, request, relations, materials: rows, changes: change ? differences(archive, change.id, facts) : [],
      reason: change?.otherDescription || note.otherDescription || (note.structuredValues?.CERTIFICATE_INFORMATION
        ? parseFacts(note.structuredValues.CERTIFICATE_INFORMATION).changeDescription : undefined)
    })
  }
  // A proposal is one history row, never an effective material group or a link to a new snapshot.
  for (const a of archives) {
    if (historicalSnapshotId != null || !view.groups.some(g => same(g.entry.archive.version.id, a.version.id))) continue
    for (const change of a.unapprovedChanges) {
      const request = a.applications.find(r => same(r.id, change.requestId))
      const note = appData(request)
      const facts = parseFacts(snapshotFor(a, change.sourceSnapshotId).factsJson)
      const time = request?.requestedAt
      const fields: RecordRow['fields'] = []
      if (!isFiling(facts) && facts.certificateType !== 'FDA') fields.push(value('本次批准日期', date(change.approvalDate)))
      if (request?.rejectReason) fields.push(value('驳回原因', request.rejectReason))
      records.push({
        key: 'change-' + change.id, title: note.historicalApprovalDateSupplement ? '历史补录' : '变更',
        changeStatus: formatChangeStatus(change.status), archive: a, request, fields, time,
        date: dateTime(time, '—').slice(0, 10), reason: note.otherDescription,
        changes: differences(a, change.id, facts), materials: [], relations: []
      })
    }
  }
  for (const a of archives) for (const m of a.modifications) {
    if (!view.groups.some(g => same(g.entry.archive.version.id, a.version.id))) continue
    const { reason, rows } = changesForModification(a, m)
    records.push({
      key: 'modification-' + m.snapshotId, title: m.eventType === 'PRODUCT_BINDING_ADD' ? '产品绑定变更' : '普通修改',
      archive: a, time: m.occurredAt, date: dateTime(m.occurredAt, '—').slice(0, 10), snapshotId: m.snapshotId,
      reason, fields: [], changes: rows, relations: [], request: a.applications.find(r => same(r.id, m.requestId)), materials: []
    })
  }
  return records.sort((a, b) => (b.date === '—' ? '' : b.date).localeCompare(a.date === '—' ? '' : a.date) ||
    dateTime(b.time, '').localeCompare(dateTime(a.time, '')))
}
