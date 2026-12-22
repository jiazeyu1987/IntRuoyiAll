import { classificationLabel, classificationOptions, factOptions, parseFacts } from '../shared/facts'
import { formatRegistrationCertificateDate } from '../shared/state'
export const certificateTypes = ['DOMESTIC', 'CE', 'FDA']
export const classificationFilterOptions = (type?: string) =>
  Array.from(new Set((type ? [type] : certificateTypes).flatMap(classificationOptions)))
    .map(value => ({ value, label: value }))
export const typeNames: Record<string, string> = { DOMESTIC: '国内', CE: 'CE', FDA: 'FDA' }
export const labels: Record<string, string> = {
  certificateType: '注册证类型',
  status: '注册证状态',
  productNameEn: '产品名称（英文）',
  productName: '产品名称（中文）',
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
    'effectiveDate',
    'expiryDate',
    'entrustedProduction'
  ],
  CE: [
    'productNameEn',
    'productName',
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
    'productNameEn',
    'productName',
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
export const orderedColumns = Object.keys(labels).filter(
  (key) => !['ownerCompanyId', 'firstObtainedDate'].includes(key)
)
export const selectedTypes = (filters?: Record<string, string[]>) =>
  filters?.certificateType?.length
    ? certificateTypes.filter((type) => filters.certificateType.includes(type))
    : certificateTypes
export const defaultKeys = (types: string[]) =>
  types.length === 1
    ? [...typeColumns[types[0]], 'status']
    : orderedColumns.filter(
        (key) =>
          ['certificateType', 'status'].includes(key) ||
          types.some((type) => typeColumns[type].includes(key))
      )
export const applicable = (key: string, types: string[]) => {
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
export const fieldLabel = (key: string, types: string[]) =>
  types.length === 1 && types[0] === 'DOMESTIC' && key === 'productName'
    ? '产品名称'
    : types.length === 1 && types[0] === 'FDA' && key === 'classification'
      ? '产品分类'
      : labels[key]
export const cellValue = (row: any, key: string) => {
  const facts = parseFacts(row.factsJson)
  if (!applicable(key, [facts.certificateType])) return ''
  if (key === 'certificateType') return typeNames[facts.certificateType]
  if (key === 'classification') return classificationLabel(facts.certificateType, row.classification)
  if (key === 'ceCertificateNo')
    return (facts.ceCertificates ?? [])
      .map((item) => item.certificateNo)
      .filter(Boolean)
      .join('、')
  const value = [
    'productName',
    'projectCode',
    'ownerCompanyName',
    'status',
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
  key === 'certificateType'
    ? certificateTypes.map((value) => ({ value, label: typeNames[value] }))
    : factOptions(key, key === 'notifiedBodyCode' ? 'CE' : 'FDA').map((item) => ({
        ...item,
        value: String(item.value)
      }))
