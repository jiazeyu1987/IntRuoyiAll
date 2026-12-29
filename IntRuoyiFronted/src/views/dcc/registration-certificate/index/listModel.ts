import { isFdaExempt, isFiling, productionLabel, productionModes, classificationLabel, classificationOptions, factOptions, parseFacts, systemProjectText } from '../shared/facts'
import { formatRegistrationCertificateDate } from '../shared/state'
export const certificateTypes = ['DOMESTIC', 'CE', 'FDA']
export const classificationFilterOptions = (type?: string) =>
  Array.from(new Set((type ? [type] : certificateTypes).flatMap(classificationOptions)))
    .map(value => ({ value, label: value }))
export const typeNames: Record<string, string> = { DOMESTIC: '国内', CE: 'CE', FDA: 'FDA' }
export const labels: Record<string, string> = {
  certificateType: '注册证类型',
  status: '版本状态',
  certificateStatus: '证件状态',
  productNameEn: '产品英文名称',
  productName: '产品名称',
  displayNumber: '证书编号',
  catalogProductCode: '产品编码',
  projectCode: '项目代码',
  submissionType: '注册提交类型',
  certificateNo: '注册证号',
  ceCertificateNo: '证书编号',
  kpNumber: 'K/P号',
  productCode: '产品代码',
  classification: '分类',
  firstApprovalDate: '首次批准日期',
  approvalDate: '批准日期',
  effectiveDate: '生效日期',
  expiryDate: '有效期至',
  entrustedProduction: '委托生产情况',
  productionMode: '生产方式',
  notifiedBodyCode: '公告机构代码',
  listingNumber: '列名编号',
  listingDate: '列名日期',
  customerHeld: '是否客户持证',
  customerName: '客户名称',
  factoryRegistrationStatus: '工厂登记状态',
  ownerCompanyName: '所属公司',
  ownerCompanyId: '所属公司',
  reminder: '提醒状态',
  firstObtainedDate: '首次获证日期'
}
export const typeColumns: Record<string, string[]> = {
  DOMESTIC: [
    'productName',
    'projectCode',
    'certificateNo',
    'classification',
    'productionMode',
    'approvalDate',
    'effectiveDate',
    'expiryDate',
    'entrustedProduction'
  ],
  CE: [
    'productName',
    'productNameEn',
    'projectCode',
    'ceCertificateNo',
    'classification',
    'firstApprovalDate',
    'effectiveDate',
    'expiryDate',
    'entrustedProduction',
    'notifiedBodyCode'
  ],
  FDA: [
    'productName',
    'productNameEn',
    'projectCode',
    'submissionType',
    'kpNumber',
    'productCode',
    'classification',
    'approvalDate',
    'listingNumber',
    'listingDate',
    'customerHeld',
    'customerName',
    'factoryRegistrationStatus'
  ]
}
const common = ['certificateType', 'certificateStatus', 'productName', 'displayNumber', 'catalogProductCode']
export const mergedKey = (key: string) =>
  ['certificateNo', 'ceCertificateNo', 'kpNumber'].includes(key) ? 'displayNumber'
    : key === 'productNameEn' ? 'productName' : key === 'status' ? 'certificateStatus' : key
export const orderedColumns = [...common, ...Object.keys(labels).filter(key =>
  mergedKey(key) === key && !common.includes(key) && !['ownerCompanyId', 'firstObtainedDate'].includes(key)
)]
export const selectedTypes = (filters?: Record<string, string[]>) =>
  filters?.certificateType?.length
    ? certificateTypes.filter((type) => filters.certificateType.includes(type))
    : certificateTypes
type ListScope = 'mixed' | 'filing' | 'domesticRegistration'
export const listScope = (filters?: Record<string, string[]>): ListScope => {
  const classes = filters?.classification
  if (classes?.length === 1 && classes[0] === 'DOMESTIC|第一类') return 'filing'
  if (classes?.length && classes.every(value => ['DOMESTIC|第二类', 'DOMESTIC|第三类'].includes(value)))
    return 'domesticRegistration'
  return 'mixed'
}
const registrationKeys = typeColumns.DOMESTIC.filter(key => key !== 'productionMode')
const filingKeys = ['certificateType', 'classification', 'productName', 'certificateNo', 'productionMode', 'approvalDate', 'projectCode', 'status']
export const defaultKeys = (types: string[], scope: ListScope = 'mixed') =>
  orderedColumns.filter(key => common.includes(key) ||
    (scope === 'filing' ? filingKeys.includes(key) : scope === 'domesticRegistration'
      ? registrationKeys.includes(key) : types.some(type => typeColumns[type].includes(key))))
export const applicable = (key: string, types: string[], scope: ListScope = 'mixed') => {
  if (common.includes(key)) return true
  if (scope === 'domesticRegistration')
    return registrationKeys.includes(key) || ['certificateType', 'status', 'ownerCompanyId', 'ownerCompanyName', 'firstObtainedDate', 'reminder'].includes(key)
  if (scope === 'filing') return filingKeys.includes(key) || ['ownerCompanyId', 'ownerCompanyName'].includes(key)
  if (
    [
      'certificateType',
      'ownerCompanyName',
      'ownerCompanyId',
      'classification',
      'status',
      'productName'
    ].includes(key)
  )
    return true
  if (key === 'firstObtainedDate') return types.includes('DOMESTIC')
  if (key === 'reminder') return types.some((type) => type !== 'FDA')
  return types.some((type) => typeColumns[type].includes(key))
}
export const fieldLabel = (key: string, types: string[], scope: ListScope = 'mixed') =>
  key === 'certificateNo' && types.includes('DOMESTIC')
    ? ({ filing: '备案编号', domesticRegistration: '注册证号', mixed: '注册证号 / 备案编号' })[scope]
    : scope !== 'mixed' && key === 'productName' ? '产品名称'
    : types.length === 1 && types[0] === 'DOMESTIC' && key === 'productName'
    ? '产品名称'
    : types.length === 1 && types[0] === 'FDA' && key === 'classification'
      ? '产品分类'
      : labels[key]
export const productNames = (row: { productName?: string; factsJson?: string }) => {
  const facts = parseFacts(row.factsJson)
  return [
    { language: 'en', value: ['CE', 'FDA'].includes(facts.certificateType) ? facts.productNameEn?.trim() : undefined },
    { language: 'zh', value: row.productName?.trim() }
  ].filter((name, index, names) => name.value && names.findIndex(item => item.value === name.value) === index)
}
export const rowKey = (row: { certificateId: string | number; versionId: string | number; productCatalogId?: number | string }) =>
  [row.certificateId, row.versionId, row.productCatalogId ?? ''].join(':')
export const cellValue = (row: any, key: string) => {
  const facts = parseFacts(row.factsJson)
  const filing = isFiling(facts)
  if (key === 'certificateStatus') {
    if (filing || isFdaExempt(facts)) return ''
    const field = facts.certificateType === 'FDA' ? 'approvalLetterStatus' : 'certificateStatus'
    const value = facts[field]
    if (!value) return ''
    const label = factOptions(field, facts.certificateType).find(option => option.value === value)?.label ?? '未识别状态'
    return field === 'approvalLetterStatus' ? '批准信函' + label : label
  }
  if (key === 'productName') return productNames(row).map(item => item.value).join('\n')
  if (key === 'projectCode') return systemProjectText(facts, row.projectCode)
  if (key === 'catalogProductCode') return row.catalogProductCode ?? ''
  if (key === 'displayNumber') {
    if (facts.certificateType === 'FDA')
      return facts.submissionType === 'EXEMPT' ? '豁免' : (facts.kpNumber ?? '')
    if (facts.certificateType === 'DOMESTIC') return facts.certificateNo ?? ''
    if (facts.certificateType !== 'CE') return ''
    key = 'ceCertificateNo'
  }
  if (!applicable(key, [facts.certificateType], filing ? 'filing' : 'mixed')) return ''
  if (key === 'productionMode') return filing ? productionLabel(row.entrustedProduction, row.selfProduction) : ''
  if (key === 'certificateType') return typeNames[facts.certificateType]
  if (key === 'classification') return classificationLabel(facts.certificateType, row.classification)
  if (key === 'ceCertificateNo')
    return (facts.ceCertificates ?? [])
      .map((item) => item.certificateNo)
      .filter(Boolean)
      .join('、')
  const value = [
    'productName',
    'ownerCompanyName',
    'reminder',
    'entrustedProduction'
  ].includes(key)
    ? row[key]
    : facts[key === 'firstApprovalDate' ? 'firstObtainedDate' : key]
  if (value === undefined || value === null || value === '') return ''
  if (dateFields.includes(key)) return formatRegistrationCertificateDate(value)
  return (
    factOptions(key, facts.certificateType).find((option) => String(option.value) === String(value))
      ?.label ?? (Array.isArray(value) ? value.join('-') : String(value))
  )
}
export const filterFields = [
  'certificateType',
  'ownerCompanyId',
  'catalogProductCode',
  'classification',
  'status',
  'productName',
  'productNameEn',
  'projectCode',
  'reminder',
  'certificateNo',
  'ceCertificateNo',
  'kpNumber',
  'entrustedProduction',
  'productionMode',
  'notifiedBodyCode',
  'submissionType',
  'productCode',
  'listingNumber',
  'customerHeld',
  'customerName',
  'factoryRegistrationStatus'
]
export const dateFields = [
  'firstObtainedDate',
  'firstApprovalDate',
  'approvalDate',
  'effectiveDate',
  'expiryDate',
  'listingDate'
]
export const enumOptions = (key: string) =>
  key === 'productionMode' ? productionModes : key === 'certificateType'
    ? certificateTypes.map((value) => ({ value, label: typeNames[value] }))
    : factOptions(key, key === 'notifiedBodyCode' ? 'CE' : 'FDA').map((item) => ({
        ...item,
        value: String(item.value)
      }))
