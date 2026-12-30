import type { DccRegistrationCertificateDetailVO as Detail } from '@/api/dcc/registrationCertificate'
import type { ArchiveSnapshot, RegistrationArchive, Id } from '@/api/dcc/registrationCertificate/archive'
import { ceCertificateLabel, certificateFactLabel, hasRevokedLetter, isFiling, factLabels, factOptions, hasFactValue, is510k, parseFacts, type CertificateFacts, systemProjectText } from '../shared/facts'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { formatEntrustedEnterpriseNames, formatRegistrationCertificateDate as date, formatRegistrationCertificateStatus } from '../shared/state'
import { appData, beforeActivation, same, snapshotFor, versionRequest, versionSnapshot } from './materials'

export interface Field {
  key: string
  label: string
  text: string
  link?: string
}
export interface Group {
  title: string
  fields: Field[]
  revisions?: CertificateFacts['ceCertificates']
}
export const yesNo = (value?: boolean | number) =>
  value === true || value === 1 ? '是' : value === false || value === 0 ? '否' : '—'
const states: Record<string, string> = { VALID: '有效', EXPIRED: '已过期', REVOKED: '撤销', SUSPENDED: '暂停' }
export function fieldText(key: string, value: unknown, facts: CertificateFacts): string {
  if (!hasFactValue(value)) return '—'
  if (key === 'certificateStatus') return states[String(value)] ?? String(value)
  if (key.endsWith('Date')) return date(value as Parameters<typeof date>[0])
  if (typeof value === 'boolean') return yesNo(value)
  if (Array.isArray(value)) return value.map(v => {
    if (typeof v !== 'object') return String(v)
    if (v.productCode || v.productName) return [v.productCode, v.productName].filter(Boolean).join(' · ')
    if (v.enterpriseName) return v.enterpriseName
    if (v.revision != null || v.issueDate || v.certificateNo)
      return [ceCertificateLabel(v.certificateType), v.revision || '—', v.certificateNo || '—', date(v.issueDate)].filter(Boolean).join(' / ')
    return '未记录名称'
  }).join('\n')
  return factOptions(key, facts.certificateType).find(option => option.value === value)?.label ?? String(value)
}
// Detail fields omit blank placeholders. Comparisons still need the explicit empty side.
const clean = (value: unknown) => {
  const text = String(value ?? '').trim()
  return /^[-—–－]+$/.test(text) ? '' : text
}
const visible = (item: Field) => !!item.text
const joined = (values?: string[]) => values?.map(clean).filter(Boolean).join('、')
type CeRecord = NonNullable<Group['revisions']>[number]
const ceColumns: { key: keyof CeRecord; label: string; text: (row: CeRecord) => string }[] = [
  { key: 'certificateType', label: '证书类别', text: row => ceCertificateLabel(row.certificateType) },
  { key: 'revision', label: 'Rev.', text: row => clean(row.revision) },
  { key: 'certificateNo', label: '证书编号', text: row => clean(row.certificateNo) },
  { key: 'issueDate', label: '签发日期', text: row => clean(date(row.issueDate)) }
]
function snapshotEnterpriseNames(snapshot: ArchiveSnapshot) {
  if (snapshot.enterpriseNames?.length) return joined(snapshot.enterpriseNames)
  const raw = clean(snapshot.entrustedEnterprisesJson)
  if (!raw) return ''
  const entries: unknown = JSON.parse(raw)
  if (!Array.isArray(entries)) throw new Error('注册证受托生产企业数据格式无效。')
  // Some older snapshots recorded the production mode without recording a name.
  return joined(entries.map(item => {
    if (!item || typeof item !== 'object' || Array.isArray(item) ||
      (item.enterpriseName != null && typeof item.enterpriseName !== 'string')) {
      throw new Error('注册证受托生产企业数据格式无效。')
    }
    return item.enterpriseName
  }))
}
const safeLink = (text: string) => {
  if (!/^https?:\/\/[^\s/]/i.test(text) || /\s/.test(text)) return false
  try {
    return !!new URL(text).hostname
  } catch (error) {
    if (error instanceof TypeError) return false
    throw error
  }
}
const field = (facts: CertificateFacts, key: string, value: unknown, label?: string): Field => {
  const text = clean(fieldText(key, value, facts))
  return { key, label: label ?? certificateFactLabel(facts,key), text,
    link: key === 'registrationLink' && safeLink(text) ? text : undefined }
}
const knownChanges = (a: RegistrationArchive, target: ArchiveSnapshot) => a.modifications
  .filter(m => m.eventType === 'MODIFY_CERTIFICATE_ATTRIBUTES')
  .map(m => ({ data: JSON.parse(m.detailJson), revision: snapshotFor(a, m.snapshotId).revisionNo }))
  .filter(m => m.revision <= target.revisionNo).sort((x, y) => y.revision - x.revision)
// Match boundProjectCodeIds on the server. An explicit empty selection supersedes older product bindings.
function snapshotProjectIds(f: CertificateFacts) {
  const ids = f.projectCodeIds ?? [...(f.projectProducts ?? []), f.projectProduct]
    .map(product => product?.projectCodeId).filter(id => id != null)
  return [...new Set(ids.map(String))]
}
function frozenNames(a: RegistrationArchive, s: ArchiveSnapshot, f: CertificateFacts) {
  const change = a.changes.find(c => same(c.resultingSnapshotId, s.id) && !same(c.sourceSnapshotId, s.id))
  const exact = a.applications.find(app => same(app.id, change?.requestId))
  const modification = knownChanges(a, s)[0]?.data
  const creation = appData(versionRequest(a))
  const projectIds = snapshotProjectIds(f)
  const matchingIds = (ids: Id[] = []) => ids.length === projectIds.length &&
    ids.every((id, index) => String(id) === projectIds[index])
  const original = a.modifications.filter(m => m.eventType === 'MODIFY_CERTIFICATE_ATTRIBUTES')
    .map(m => JSON.parse(m.detailJson)).find(m => same(m.snapshotId, s.id))?.before
  const selection = original ?? modification?.after
  const submitted = appData(exact)
  let projectCode = clean(f.projectCode)
  if (!projectCode && f.projectCodeIds?.length !== 0) {
    if (submitted.projectCodes) projectCode = joined(submitted.projectCodes) ?? ''
    else if (selection) {
      if (matchingIds(selection.projectCodeIds)) projectCode = joined(selection.projectCodes) ?? ''
    } else if (creation.projectCodes && matchingIds(snapshotProjectIds(parseFacts(versionSnapshot(a).factsJson)))) {
      projectCode = joined(creation.projectCodes) ?? ''
    }
  }
  return {
    ownerCompanyName: submitted.ownerCompanyName ?? (selection ? selection.ownerCompanyName : creation.ownerCompanyName),
    projectCode
  }
}
export function ceRecords(a: RegistrationArchive, f: CertificateFacts) {
  if (f.certificateType !== 'CE') return []
  if (a.version.versionType === 'RENEWAL_CERTIFICATE') {
    const initial = parseFacts(versionSnapshot(a).factsJson)
    // Renewal copies the old array and substitutes the last number. Its old dates are not new issue dates.
    if (JSON.stringify(initial.ceCertificates) === JSON.stringify(f.ceCertificates)) return []
  }
  return f.ceCertificates ?? []
}

export function buildFields(detail: Detail, a: RegistrationArchive, s: ArchiveSnapshot, historical: boolean) {
  const active = !historical && same(detail.versionId, a.version.id) && same(detail.snapshotId, s.id)
  const facts = parseFacts(active ? detail.factsJson : s.factsJson)
  const type = facts.certificateType
  const ce = type === 'CE'
  const fda = type === 'FDA'
  const filing = isFiling(facts)
  const exempt = fda && facts.submissionType === 'EXEMPT'
  const customerHeld = fda && !exempt && facts.customerHeld === true
  const revisionRows = ceRecords(a, facts).filter(row => clean(row.revision) || clean(row.certificateNo) || clean(row.issueDate))
  const revisionColumns = ceColumns.filter(column => revisionRows.some(row => column.text(row)))
  const number = clean(fda ? exempt ? undefined : facts.kpNumber
    : ce && revisionRows.length ? revisionRows[revisionRows.length - 1].certificateNo : facts.certificateNo) || undefined
  // Imported workbooks can preserve a number without specifying the submission type.
  const fdaLabel = is510k(facts) ? 'K 号' : facts.submissionType === 'PMA' ? 'P 号' : factLabels.kpNumber
  const numberLabel = filing ? '备案编号' : fda ? fdaLabel : ce ? '证书编号' : '注册证号'
  const english = type === 'DOMESTIC' ? '' : clean(facts.productNameEn)
  const title = english || clean(s.productName)
  const subtitle = english && english !== clean(s.productName) ? clean(s.productName) : ''
  const names = active ? detail : frozenNames(a, s, facts)
  const unrecordedProjects = !active && !clean(names.projectCode) && snapshotProjectIds(facts).length > 0
  const fact = (key: string, label?: string) => field(facts, key, facts[key], label)
  const snapshot = (key: keyof ArchiveSnapshot, label?: string) => field(facts, key, s[key], label)

  const typeName = filing ? '国内备案凭证' : ce ? 'CE 注册证' : fda ? 'FDA' : '国内注册证'
  const first = [field(facts, 'certificateType', typeName, '证照类型'), fact('classification', '分级')]
  if (!filing && (!fda || customerHeld)) first.push(fact('certificateHolder', '持证人'))
  if (!filing && !fda) first.push(fact('firstObtainedDate'), fact('effectiveDate'), fact('expiryDate'))
  if (yesNo(s.entrustedProduction) === '是') {
    const enterprises = snapshotEnterpriseNames(s)
    first.push(field(facts, 'entrustedProduction', '是'), field(facts, 'entrustedEnterpriseName', enterprises, '受托企业名称'))
  }
  const second = [field(facts, 'projectCode', systemProjectText(facts, names.projectCode), '系统项目代码')]
  if (fda) second.push(fact('productCode'))
  if (!filing) {
    const link = fact('registrationLink')
    if (link.link) second.push(link)
  }
  const summaryRows = [first.filter(visible), second.filter(visible)]

  const certificate: Field[] = []
  if (ce) certificate.push(fact('notifiedBodyCode'))
  if (fda) certificate.push(fact('submissionType'), fact('regulationCode'))
  if (!exempt) certificate.push(fact('approvalDate'))
  if (fda) {
    if (!exempt) certificate.push(fact('approvalLetterStatus'))
    if (hasRevokedLetter(facts)) certificate.push(fact('approvalLetterRevocationDate'))
    certificate.push(fact('listingNumber'), fact('listingDate'), fact('factoryRegistrationStatus'))
    if (!exempt) certificate.push(fact('customerHeld'))
    if (customerHeld && hasFactValue(facts.customerName)) certificate.push(fact('customerName'))
  }

  const supplement: Field[] = []
  if (!filing) supplement.push(fact('tradeName'))
  if (customerHeld && is510k(facts)) supplement.push(fact('customerTradeName'))
  if (!filing && !fda) {
    const models = ce ? facts.modelSpecifications?.map(clean).filter(Boolean).join('\n') : ''
    if (models) supplement.push(field(facts, 'modelSpecifications', models, '型号规格'))
    if (!models || clean(s.modelSpecification) !== models) {
      supplement.push(snapshot('modelSpecification', models ? '型号规格文字' : '型号规格'))
    }
    supplement.push(snapshot('structureComposition'), snapshot('intendedUse', ce ? '预期用途' : '适用范围'),
      snapshot('technicalRequirements'), snapshot('registrantName', ce ? '持证人名称' : '注册人名称'),
      snapshot('residenceAddress', ce ? '持证人地址' : '住所'))
  }
  if (!fda || yesNo(s.entrustedProduction) === '是' || yesNo(s.selfProduction) === '是') supplement.push(field(facts, 'selfProduction', yesNo(s.selfProduction)))
  if (!fda && !filing) supplement.push(snapshot('productionAddress'))
  const ownership = yesNo(facts.ownProduct) === '是' ? facts.productCompanyName || '待确认' : yesNo(facts.ownProduct) === '否' ? '其他' : ''
  supplement.push(field(facts, 'ownProduct', ownership, '产品归属'),
    field(facts, 'ownerCompanyName', names.ownerCompanyName, '数据所属公司'))
  if (!filing) supplement.push(fact('changeDescription'), fact('otherContentDescription'), fact('remark'))

  const groups: Group[] = [
    { title: '证件信息', fields: certificate.filter(visible), revisions: revisionRows },
    { title: '补充说明', fields: supplement.filter(visible) }
  ].filter(group => group.fields.length || group.revisions?.length)
  const status = filing ? (historical ? '历史快照' : formatRegistrationCertificateStatus(a.version.status))
    : beforeActivation(a, s) ? '待生效' : historical
    ? facts.certificateStatus ? fieldText('certificateStatus', facts.certificateStatus, facts) : '当时状态未记录'
    : (facts.certificateStatus === 'SUSPENDED' || facts.certificateStatus === 'REVOKED')
      ? states[facts.certificateStatus]
      : formatRegistrationCertificateStatus(a.version.status, active ? detail.visualState : undefined,
        !fda && clean(facts.expiryDate) ? facts.expiryDate : undefined)
  const heading = [
    { key: 'title', label: english ? '产品英文名称' : type === 'DOMESTIC' ? '产品中文名称' : '产品名称备注', text: title },
    { key: 'subtitle', label: '产品名称备注', text: subtitle },
    { key: 'number', label: numberLabel, text: number ?? '' },
    { key: 'status', label: '证件状态', text: status }
  ].filter(visible)
  return { title, subtitle, type, number, numberLabel, status, facts, heading, summaryRows, groups, revisionRows, revisionColumns, unrecordedProjects }
}

// The current detail carries the initial audit, including after renewal. For an
// earlier point use only the authorized initial archive, never a change or renewal reviewer.
export function archiveFields(detail: Detail, archives: RegistrationArchive[], historical: boolean): Field[] {
  const initial = historical ? archives.find(a => a.version.versionType === 'INITIAL_CERTIFICATE') : undefined
  const request = initial && versionRequest(initial)
  const uploaded = historical ? request?.requestedAt : detail.uploadedAt
  const formalized = historical ? initial?.version.formalizedAt : detail.uploadApprovedAt
  return [
    { key: 'uploader', label: '上传人', text: clean(historical ? request?.requesterName : detail.uploadOperatorName) },
    { key: 'uploadedAt', label: '上传时间（北京时间）', text: clean(uploaded) ? dateTime(uploaded, '') : '' },
    { key: 'approver', label: '上传审批人', text: clean(historical ? request?.reviewerName : detail.uploadApproverName) },
    { key: 'formalizedAt', label: '首次正式建档时间（北京时间）', text: clean(formalized) ? dateTime(formalized, '') : '' }
  ].filter(visible)
}

export interface Comparison { label: string; before: string; after: string }
export function compareValues(before: Record<string, any>, after: Record<string, any>, f: CertificateFacts) {
  const labels = { ...factLabels, ceCertificates: 'CE 证书记录', modelSpecifications: '型号规格',
    ownerCompanyName: '所属公司', projectCodes: '项目代码', products: '关联产品', projectProducts: '关联产品',
    entrustedEnterprisesJson: '受托企业' }
  const rows: Comparison[] = []
  for (const key of new Set([...Object.keys(before), ...Object.keys(after)])) {
    if (!(key in labels)) continue
    if (isFiling(f) && !['productName', 'certificateNo', 'approvalDate', 'ownProduct', 'ownerCompanyName',
      'projectCode', 'projectCodes', 'products', 'projectProducts', 'entrustedProduction', 'selfProduction',
      'entrustedEnterprisesJson'].includes(key)) continue
    const show = (v: any) => key === 'entrustedEnterprisesJson' ? formatEntrustedEnterpriseNames(v) : fieldText(key, v, f)
    const previous = show(before[key])
    const current = show(after[key])
    const label = isFiling(f) && key === 'certificateNo' ? '备案编号' :
      ['tradeName', 'customerName', 'productName', 'productCode', 'certificateHolder'].includes(key)
        ? certificateFactLabel(f, key) : labels[key]
    if (previous !== current && !rows.some(r => r.label === label && r.before === previous && r.after === current)) {
      rows.push({ label, before: previous, after: current })
    }
  }
  return rows
}
