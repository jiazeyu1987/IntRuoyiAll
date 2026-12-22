import type { DccRegistrationCertificateDetailVO as Detail } from '@/api/dcc/registrationCertificate'
import type { ArchiveSnapshot, RegistrationArchive, Id } from '@/api/dcc/registrationCertificate/archive'
import { isFiling, productionLabel, factLabels, factOptions, hasFactValue, is510k, parseFacts, type CertificateFacts } from '../shared/facts'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { formatEntrustedEnterpriseNames, formatRegistrationCertificateDate as date, formatRegistrationCertificateStatus } from '../shared/state'
import { appData, beforeActivation, same, snapshotFor, versionRequest, versionSnapshot } from './materials'

export interface Field {
  key: string
  label: string
  text: string
  link?: string
}
export interface Group { title: string; fields: Field[] }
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
      return ['Rev. ' + (v.revision || '—'), v.certificateNo || '—', date(v.issueDate)].join(' / ')
    return '未记录名称'
  }).join('\n')
  return factOptions(key, facts.certificateType).find(option => option.value === value)?.label ?? String(value)
}
const field = (facts: CertificateFacts, key: string, value: unknown, label?: string): Field => {
  const text = fieldText(key, value, facts)
  return { key, label: label ?? factLabels[key] ?? key, text,
    link: key === 'registrationLink' && /^https?:\/\/[^\s]+$/i.test(text) ? text : undefined }
}
const knownChanges = (a: RegistrationArchive, target: ArchiveSnapshot) => a.modifications
  .filter(m => m.eventType === 'MODIFY_CERTIFICATE_ATTRIBUTES')
  .map(m => ({ data: JSON.parse(m.detailJson), revision: snapshotFor(a, m.snapshotId).revisionNo }))
  .filter(m => m.revision <= target.revisionNo).sort((x, y) => y.revision - x.revision)
function frozenNames(a: RegistrationArchive, s: ArchiveSnapshot, f: CertificateFacts) {
  const change = a.changes.find(c => same(c.resultingSnapshotId, s.id))
  const exact = a.applications.find(app => same(app.id, change?.requestId))
  const modification = knownChanges(a, s)[0]?.data
  const creation = appData(versionRequest(a))
  const matchingIds = (ids: Id[] = []) => ids.map(String).join(',') === (f.projectCodeIds ?? []).map(String).join(',')
  const original = a.modifications.filter(m => m.eventType === 'MODIFY_CERTIFICATE_ATTRIBUTES')
    .map(m => JSON.parse(m.detailJson)).find(m => same(m.snapshotId, s.id))?.before
  const selection = original ?? modification?.after
  return {
    ownerCompanyName: appData(exact).ownerCompanyName ?? selection?.ownerCompanyName ?? creation.ownerCompanyName,
    projectCode: f.projectCode || appData(exact).projectCodes?.join('、') || (selection && matchingIds(selection.projectCodeIds)
      ? selection.projectCodes?.join('、') || selection.projectCode : !selection ? creation.projectCodes?.join('、') : undefined)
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
  const exempt = fda && facts.submissionType === 'EXEMPT'
  const revisionRows = ceRecords(a, facts)
  const number = fda ? exempt ? undefined : facts.kpNumber
    : ce && revisionRows.length ? revisionRows[revisionRows.length - 1].certificateNo : facts.certificateNo
  const title = type === 'DOMESTIC' ? s.productName : facts.productNameEn || s.productName
  const subtitle = type !== 'DOMESTIC' && facts.productNameEn ? s.productName : ''
  const names = active ? detail : frozenNames(a, s, facts)
  const unrecordedProjects = !active && !names.projectCode && !!(facts.projectCodeIds?.length ||
    facts.projectProduct?.projectCodeId || facts.projectProducts?.some(p => p.projectCodeId))
  const group = (title: string, fields: Field[]) => ({ title, fields })
  const fact = (key: string, label?: string) => field(facts, key, facts[key], label)
  const primary = [fact('classification')]
  const other = [field(facts, 'ownerCompanyName', names.ownerCompanyName, '所属公司'), fact('ownProduct')]
  const production: Field[] = []
  const product: Field[] = []
  if (type !== 'DOMESTIC') product.push(fact('tradeName'))
  const domesticFiling = isFiling(facts)
  if (domesticFiling) {
    primary.push(fact('approvalDate'), field(facts, 'productionMode',
      productionLabel(s.entrustedProduction, s.selfProduction), '生产方式'))
    other.push(field(facts, 'projectCode', names.projectCode, '系统项目代码'))
    if (yesNo(s.entrustedProduction) === '是') production.push(field(facts, 'entrustedEnterpriseName',
      s.enterpriseNames?.length ? s.enterpriseNames.join('、') : formatEntrustedEnterpriseNames(s.entrustedEnterprisesJson)))
  } else if (fda) {
    primary.unshift(fact('submissionType'), fact('productCode'))
    if (!exempt) primary.push(fact('approvalDate'))
    primary.push(fact('listingNumber'), fact('listingDate'), fact('customerHeld'), fact('factoryRegistrationStatus'))
    other.push(field(facts, 'projectCode', names.projectCode), fact('regulationCode'))
    if (!exempt) other.push(fact('approvalLetterStatus'))
    if (facts.customerHeld === true) {
      other.push(fact('customerName'))
      if (is510k(facts) || facts.submissionType === 'PMA') {
        other.push(fact('certificateHolder', is510k(facts) ? '510(k) Holder' : 'PMA Holder'))
      }
    }
  } else {
    primary.unshift(field(facts, 'projectCode', names.projectCode))
    primary.push(fact('effectiveDate'), fact('expiryDate', historical ? '原有效期至' : undefined))
    if (ce) primary.push(fact('notifiedBodyCode'))
    primary.push(field(facts, 'entrustedProduction', yesNo(s.entrustedProduction)))
    if (!ce || !hasFactValue(facts.firstObtainedDate)) other.push(fact('firstObtainedDate', ce ? '首次批准日期' : '首次获证日期'))
    if (ce || hasFactValue(facts.approvalDate) || a.version.versionType === 'RENEWAL_CERTIFICATE') other.push(fact('approvalDate'))
    other.push(fact('certificateHolder'), field(facts, 'registrantName', s.registrantName, ce ? '持证人名称' : '注册人名称'),
      field(facts, 'residenceAddress', s.residenceAddress, ce ? '持证人地址' : '住所'))
    if (ce && hasFactValue(facts.modelSpecifications)) product.push(fact('modelSpecifications', '型号规格'))
    if (!ce || !hasFactValue(facts.modelSpecifications) || (hasFactValue(s.modelSpecification) &&
        s.modelSpecification !== facts.modelSpecifications?.join('\n'))) {
      product.push(field(facts, 'modelSpecification', s.modelSpecification, ce && hasFactValue(facts.modelSpecifications) ? '型号规格文字' : '型号规格'))
    }
    product.push(field(facts, 'structureComposition', s.structureComposition),
      field(facts, 'intendedUse', s.intendedUse, ce ? '预期用途' : '适用范围'))
    if (hasFactValue(s.technicalRequirements)) product.push(field(facts, 'technicalRequirements', s.technicalRequirements))
    production.push(field(facts, 'selfProduction', yesNo(s.selfProduction)), field(facts, 'productionAddress', s.productionAddress))
    if (yesNo(s.entrustedProduction) === '是') production.push(field(facts, 'entrustedEnterpriseName',
      s.enterpriseNames?.length ? s.enterpriseNames.join('、') : formatEntrustedEnterpriseNames(s.entrustedEnterprisesJson)))
  }

  if (!domesticFiling) other.push(fact('registrationLink'))
  const notes = domesticFiling ? [] : [fact('otherContentDescription'), fact('remark')]
  if (!domesticFiling && hasFactValue(facts.changeDescription)) notes.unshift(fact('changeDescription'))
  const filing = [
    field(facts, 'uploader', detail.uploadOperatorName, domesticFiling ? '提交人' : '上传人'),
    field(facts, 'uploadedAt', dateTime(detail.uploadedAt, '—'), domesticFiling ? '提交时间（北京时间）' : '上传时间（北京时间）'),
    field(facts, 'approver', detail.uploadApproverName, domesticFiling ? '审批人' : '上传审批人'),
    field(facts, 'formalizedAt', dateTime(detail.uploadApprovedAt, '—'), '首次正式建档时间（北京时间）')
  ]
  const groups = [group('证件信息', other), group('产品信息', product), group('生产信息', production),
    group('其他说明与备注', notes), group('上传与建档', filing)].filter(g => g.fields.length)
  const status = domesticFiling ? (historical ? '历史快照' : formatRegistrationCertificateStatus(a.version.status))
    : beforeActivation(a, s) ? '待生效' : historical
    ? facts.certificateStatus ? fieldText('certificateStatus', facts.certificateStatus, facts) : '当时状态未记录'
    : (facts.certificateStatus === 'SUSPENDED' || facts.certificateStatus === 'REVOKED')
      ? states[facts.certificateStatus]
      : formatRegistrationCertificateStatus(a.version.status, active ? detail.visualState : undefined, facts.expiryDate)
  return { title, subtitle, type, number, numberLabel: domesticFiling ? '备案编号' : fda ? (is510k(facts) ? 'K 号' : 'P 号') : ce ? '证书编号' : '注册证号',
    exempt, status, facts, primary, groups, revisionRows, unrecordedProjects,
    products: facts.projectProducts ?? (facts.projectProduct ? [facts.projectProduct] : []) }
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
    const label = isFiling(f) && key === 'certificateNo' ? '备案编号' : key === 'firstObtainedDate' && f.certificateType === 'CE' ? '首次批准日期' : labels[key]
    if (previous !== current && !rows.some(r => r.label === label && r.before === previous && r.after === current)) {
      rows.push({ label, before: previous, after: current })
    }
  }
  return rows
}
