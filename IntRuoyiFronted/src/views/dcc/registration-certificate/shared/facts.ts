import type { DccRegistrationCertificateProjectProduct } from '@/api/dcc/registrationCertificate'

export type CertificateType = 'DOMESTIC' | 'CE' | 'FDA'
const domestic = ['第一类', '第二类', '第三类'] as const
const ce = ['Class I', 'Class Is', 'Class Im', 'Class Ir', 'Class IIa', 'Class IIb', 'Class III'] as const
const fda = ['Class I', 'Class II', 'Class III'] as const

export function classificationOptions(type?: string): readonly string[] {
  switch (type) {
    case 'DOMESTIC': return domestic
    case 'CE': return ce
    case 'FDA': return fda
    default: return []
  }
}

export function isStandardClassification(type: string | undefined, value: unknown): boolean {
  return typeof value === 'string' && classificationOptions(type).includes(value)
}

// Only resolve unambiguous historical spellings within the original certificate type.
export function classificationLabel(type: string | undefined, value: unknown): string {
  const original = String(value ?? '').trim()
  const key = original.toUpperCase().replaceAll(' ', '')
    .replaceAll('Ⅲ', 'III').replaceAll('Ⅱ', 'II').replaceAll('Ⅰ', 'I')
  if (type === 'DOMESTIC') {
    if (['第一类', '一类', 'I类', 'I'].includes(key)) return domestic[0]
    if (['第二类', '二类', 'II类', 'II'].includes(key)) return domestic[1]
    if (['第三类', '三类', 'III类', 'III'].includes(key)) return domestic[2]
  } else if (type === 'CE' || type === 'FDA') {
    const suffix = key.replace(/^CLASS/, '')
    return classificationOptions(type).find(label => label.slice(6).toUpperCase() === suffix) ?? original
  }
  return original
}

export interface CertificateFacts {
  certificateType: CertificateType
  ownProduct: boolean
  productCompanyId?: number | string
  productCompanyName?: string
  catalogDetailIds?: Array<number | string>
  projectCodeIds?: Array<number | string>
  noProjectCode?: boolean
  projectProducts?: DccRegistrationCertificateProjectProduct[]
  projectProduct?: DccRegistrationCertificateProjectProduct
  certificateStatus?: string
  modelSpecifications?: string[]
  ceCertificates?: Array<{ certificateType?: 'EU_QMS' | 'EU_TD'; revision: string; certificateNo?: string; issueDate?: string }>
  [field: string]: any
}
export const isDomesticRegistration = (facts: { certificateType?: string; classification?: unknown }) =>
  facts.certificateType === 'DOMESTIC' && ['第二类', '第三类'].includes(classificationLabel(facts.certificateType, facts.classification))

export const isFiling = (facts?: { certificateType?: string; classification?: unknown }) =>
  facts?.certificateType === 'DOMESTIC' && classificationLabel(facts.certificateType, facts.classification) === '第一类'

// Keep project bindings and historical fields on the server when changing a filing.
export const filingFacts = (facts: CertificateFacts): CertificateFacts => ({
  certificateType: facts.certificateType,
  classification: classificationLabel(facts.certificateType, facts.classification),
  ownProduct: facts.ownProduct,
  productCompanyId: facts.productCompanyId,
  productCompanyName: facts.productCompanyName,
  certificateNo: facts.certificateNo?.trim(),
  approvalDate: facts.approvalDate
})
export const productionModes = [
  { value: '10', label: '委托生产' },
  { value: '01', label: '自行生产' },
  { value: '11', label: '委托生产、自行生产' },
  { value: '00', label: '委托生产否、自行生产否' }
]
export const productionLabel = (entrusted?: boolean | number, self?: boolean | number) => {
  if (entrusted == null || self == null) return '—'
  return productionModes.find(item => item.value === String(+entrusted) + String(+self))!.label
}
export const hasFactValue = (value: unknown): boolean => {
  if (value == null) return false
  if (typeof value === 'string') return value.trim().length > 0
  if (Array.isArray(value)) return value.some(hasFactValue)
  if (typeof value === 'object') return Object.values(value).some(hasFactValue)
  return true
}
// 仅明确选择“无”的证书显示该文案，历史空值和已有项目关联保持原样。
export const systemProjectText = (facts?: CertificateFacts, code?: string | null) =>
  code || (facts?.noProjectCode === true && !facts.projectCodeIds?.length ? '无' : '')

export const productOwnershipLabel = (facts: CertificateFacts) =>
  facts.ownProduct === false ? '其他' : facts.productCompanyName || '待确认'

export function setProductCompany(facts: CertificateFacts, company: { id: number | string; name: string } | null) {
  facts.ownProduct = company !== null
  facts.productCompanyId = company?.id
  facts.productCompanyName = company?.name
}

export const emptyFacts = (): CertificateFacts => ({ certificateType: 'DOMESTIC', ownProduct: true, classification: '', ceCertificates: [] })
export const parseFacts = (json?: string): CertificateFacts => {
  if (!json) throw new Error('注册证完整信息缺失，请联系管理员补全后重新打开。')
  let facts: CertificateFacts
  try { facts = JSON.parse(json) } catch (cause) {
    console.error('注册证完整信息解析失败', { errorType: cause instanceof Error ? cause.name : typeof cause })
    throw new Error('注册证完整信息格式有误，无法读取，请联系管理员核对后重新打开。')
  }
  if (!facts || !['DOMESTIC', 'CE', 'FDA'].includes(facts.certificateType)) throw new Error('注册证类型无效')
  if (facts.classification != null) facts.classification = classificationLabel(facts.certificateType, facts.classification)
  return facts
}
export const submissionTypes = [
  { value: 'EXEMPT', label: '豁免' }, { value: 'PMA', label: 'PMA' },
  { value: 'TRADITIONAL_510K', label: 'Traditional 510(k)' }, { value: 'SPECIAL_510K', label: 'Special 510(k)' },
  { value: 'ABBREVIATED_510K', label: 'Abbreviated 510(k)' }
]
export const factLabels: Record<string, string> = {
  ceCertificates: 'CE 证书记录（Rev.、证书编号、签发日期）', modelSpecifications: '型号规格列表', entrustedEnterprisesJson: '受托企业信息',
  projectCode:'项目代码',ownProduct:'是否瑛泰产品', ceRevision:'首条证书Rev.',ceCertificateNo:'首条证书编号',ceIssueDate:'首条证书签发日期',entrustedProduction:'是否委托生产',selfProduction:'是否自行生产',entrustedEnterpriseName:'受托企业',structureComposition:'结构组成',intendedUse:'适用范围／预期用途',technicalRequirements:'产品技术要求',residenceAddress:'住所／持证人地址',registrantName:'注册人名称',modelSpecification:'型号规格',productionAddress:'生产地址',certificateHolder: '证件持证主体', certificateType: '注册证类型', certificateStatus: '证件状态', registrationLink: '注册证链接', classification: '产品分类',
  catalogDetailIds: '关联产品明细 ID', productName: '产品中文名称', productNameEn: '产品英文名称', productCode: '产品代码', tradeName: '商品名', notifiedBodyCode: '公告机构代码',
  submissionType: '注册提交类型', kpNumber: 'K/P号', regulationCode: '法规监管代码', approvalDate: '批准日期',
  listingNumber: '列名编号', listingDate: '列名日期', customerHeld: '是否客户持证', customerName: '客户名称',
  customerTradeName: '客户商品名', approvalLetterRevocationDate: '撤销日期',
  approvalLetterStatus: '批准信函状态', factoryRegistrationStatus: '工厂登记状态', certificateNo: '注册证号',
  firstObtainedDate: '首次获证日期', effectiveDate: '生效日期', expiryDate: '有效期至', remark: '备注', otherContentDescription: '其他内容说明', changeDescription: '变更描述'
}
export const fieldsFor = (type: CertificateType) => [
  'classification', 'certificateHolder', 'registrationLink',
  ...(type === 'DOMESTIC' ? ['certificateNo', 'firstObtainedDate', 'approvalDate', 'effectiveDate', 'expiryDate'] : []),
  ...(type === 'CE' ? ['firstObtainedDate', 'approvalDate', 'expiryDate', 'productNameEn', 'tradeName', 'notifiedBodyCode'] : []),
  ...(type === 'FDA' ? ['productNameEn', 'tradeName', 'customerTradeName', 'submissionType', 'kpNumber', 'regulationCode', 'productCode', 'approvalDate', 'listingNumber', 'listingDate', 'customerHeld', 'approvalLetterStatus', 'approvalLetterRevocationDate', 'factoryRegistrationStatus'] : ['certificateStatus']),
  'remark', 'changeDescription', 'otherContentDescription'
]
export const creationFieldsFor = (type: CertificateType) => [
  'classification', 'certificateHolder', 'registrationLink',
  ...(type === 'DOMESTIC' ? ['certificateNo', 'approvalDate', 'firstObtainedDate', 'effectiveDate', 'expiryDate'] : []),
  ...(type === 'CE' ? ['firstObtainedDate', 'approvalDate', 'expiryDate', 'productNameEn', 'tradeName', 'notifiedBodyCode'] : []),
  ...(type === 'DOMESTIC' || type === 'CE' ? ['certificateStatus'] : []),
  ...(type === 'FDA' ? ['productNameEn', 'tradeName', 'customerTradeName', 'submissionType', 'kpNumber', 'regulationCode', 'productCode', 'approvalDate', 'listingNumber', 'listingDate', 'customerHeld', 'approvalLetterStatus', 'approvalLetterRevocationDate', 'factoryRegistrationStatus'] : []),
  'remark'
]
export const isFdaExempt = (facts: CertificateFacts) =>
  facts.certificateType === 'FDA' && facts.submissionType === 'EXEMPT'
export const requiresEnglishName = (facts: CertificateFacts) =>
  facts.certificateType === 'CE' || is510k(facts) || isFdaExempt(facts)
export const isCustomer510k = (facts: CertificateFacts) => is510k(facts) && facts.customerHeld === true
export const hasRevokedLetter = (facts: CertificateFacts) =>
  is510k(facts) && facts.approvalLetterStatus === 'REVOKED'

export function hiddenFdaFields(facts: CertificateFacts): string[] {
  if (facts.certificateType !== 'FDA') return []
  return [
    ...(isFdaExempt(facts) ? ['kpNumber', 'approvalDate', 'approvalLetterStatus', 'customerHeld'] : []),
    ...(!hasRevokedLetter(facts) ? ['approvalLetterRevocationDate'] : []),
    ...(!isCustomer510k(facts) ? ['customerTradeName'] : []),
    ...(facts.submissionType !== 'PMA' || facts.customerHeld !== true ? ['customerName'] : []),
    ...(isFdaExempt(facts) || facts.customerHeld !== true ? ['certificateHolder'] : [])
  ]
}
// 已批准旧快照可能同时保留客户名称和持证主体，两者从不互相补值。
export const displayFactFields = (facts: CertificateFacts, fields: string[]) => {
  if (facts.certificateType !== 'FDA') return fields
  const hidden = hiddenFdaFields(facts)
  const showCustomerName = !isFdaExempt(facts) && facts.customerHeld === true &&
    (hasFactValue(facts.customerName) || facts.submissionType === 'PMA')
  return [...fields.filter(key => !hidden.includes(key)), ...(showCustomerName ? ['customerName'] : [])]
}
export function clearInactiveFdaFields(facts: CertificateFacts) {
  for (const key of hiddenFdaFields(facts)) delete facts[key]
}

export const requiredFactFieldsFor = (type: CertificateType, classification?: string, facts?: CertificateFacts): string[] => {
  if (isFiling({ certificateType: type, classification })) return ['classification', 'certificateNo', 'approvalDate']
  if (type === 'DOMESTIC') return ['classification', 'certificateNo', 'approvalDate', 'firstObtainedDate', 'effectiveDate', 'expiryDate']
  if (type === 'CE') return ['classification', 'approvalDate', 'expiryDate', 'productNameEn', 'notifiedBodyCode']
  const required = ['classification', 'submissionType', 'regulationCode', 'listingNumber', 'listingDate', 'factoryRegistrationStatus']
  if (!facts) return required
  if (is510k(facts) || isFdaExempt(facts)) required.push('productNameEn', 'productCode')
  if (isFdaExempt(facts)) return required
  required.push('customerHeld', 'approvalLetterStatus')
  if (requiresKpNumber(facts)) required.push('kpNumber')
  if (!isCustomer510k(facts)) required.push('tradeName')
  if (facts.customerHeld === true) {
    required.push('certificateHolder')
    if (is510k(facts)) required.push('customerTradeName')
    if (facts.submissionType === 'PMA') required.push('customerName')
  }
  if (is510k(facts)) required.push('approvalDate')
  if (hasRevokedLetter(facts)) required.push('approvalLetterRevocationDate')
  return required
}
export const requiredFields = (facts: CertificateFacts) =>
  requiredFactFieldsFor(facts.certificateType, facts.classification, facts)
export const certificateFactLabel = (facts: CertificateFacts, field: string) => {
  if (facts.certificateType === 'FDA' && field === 'certificateHolder') return '510(k) / PMA Holder（持证主体）'
  if (isCustomer510k(facts) && field === 'tradeName') return '内部商品名'
  if (field === 'productName' && facts.certificateType !== 'DOMESTIC') return '产品名称备注'
  if (field === 'productCode' && facts.certificateType === 'FDA') return 'FDA 产品代码'
  if (field === 'customerName' && facts.certificateType === 'FDA' && facts.submissionType !== 'PMA') return '客户名称（历史记录）'
  return factLabels[field] ?? field
}

export const dateOrderError = (facts: CertificateFacts, creation = false) => {
  if (isFiling(facts)) return ''
  if (creation && facts.certificateType === 'CE' && facts.approvalDate && facts.expiryDate && facts.approvalDate >= facts.expiryDate) return '批准日期必须早于有效期至'
  if (facts.effectiveDate && facts.expiryDate && facts.effectiveDate >= facts.expiryDate) return '生效日期必须早于有效期至'
  if (facts.firstObtainedDate && facts.effectiveDate && facts.firstObtainedDate > facts.effectiveDate) return '首次获证日期不能晚于生效日期'
  return ''
}

export const ceBodyCodes = ['0123', '2797', '2764']
export const ceDualTypes = ['EU_QMS', 'EU_TD'] as const

export function hasCeCertificateRows(facts: CertificateFacts) {
  const rows = facts.ceCertificates ?? []
  return facts.classification === 'Class III'
    ? rows.every(row => row.certificateType && ceDualTypes.includes(row.certificateType)) &&
      ceDualTypes.every(type => rows.some(row => row.certificateType === type))
    : rows.length > 0 && rows.every(row => !row.certificateType)
}

// A certificate can have several revisions. QMS and TD have separate revision histories.
export function ceRecordError(facts: CertificateFacts, before?: CertificateFacts): string {
  if (!hasCeCertificateRows(facts)) {
    return facts.classification === 'Class III'
      ? 'Class III 的 EU QMS 和 EU TD 证书各需至少一条记录'
      : '请填写至少一条CE证书记录，单证分类不能使用 EU QMS 或 EU TD 类别'
  }
  const seen = new Map<string, number>()
  for (const [index, row] of (facts.ceCertificates ?? []).entries()) {
    const revision = row.revision?.trim()
    if (!revision) return `请填写第${index + 1}条CE证书Rev.`
    if (!row.certificateNo?.trim()) return `请填写第${index + 1}条CE证书编号`
    const key = (row.certificateType ?? '') + ':' + revision
    const count = (seen.get(key) ?? 0) + 1
    seen.set(key, count)
    // Old snapshots may already contain duplicates. Editing their numbers must remain possible.
    if (count > 1 && count > (before?.ceCertificates ?? []).filter(old =>
      (old.certificateType ?? '') === (row.certificateType ?? '') && old.revision?.trim() === revision).length) {
      return `第${index + 1}条${ceCertificateLabel(row.certificateType) || 'CE'}证书的 Rev. 重复，请填写不同版本`
    }
  }
  return ''
}

// An edit must not clear required data. Unchanged historical gaps may stay as they are.
export function validateCeFields(facts: CertificateFacts, before?: CertificateFacts) {
  if (facts.certificateType !== 'CE') return
  if ((!before || facts.productNameEn !== before.productNameEn) && !facts.productNameEn?.trim())
    throw new Error('请填写产品英文名称')
  if ((!before || facts.notifiedBodyCode !== before.notifiedBodyCode) && !ceBodyCodes.includes(facts.notifiedBodyCode))
    throw new Error('请选择公告机构代码')
  if (before) {
    const rows = facts.ceCertificates ?? []
    const original = before.ceCertificates ?? []
    const standard = isStandardClassification('CE', facts.classification)
    if (facts.classification !== before.classification && !standard)
      throw new Error('请选择当前注册证类型对应的产品分类')
    if ((facts.classification === 'Class III') === (before.classification === 'Class III')) {
      if (!standard || JSON.stringify(rows) === JSON.stringify(original)) return
    }
  }
  const message = ceRecordError(facts, before)
  if (message) throw new Error(message)
}

export const validateCreationFacts = (facts: CertificateFacts) => {
  if (isFiling(facts)) return validateFacts(facts)
  const removed = ['changeDescription', ...(facts.certificateType === 'CE' ? ['modelSpecifications', 'productCode'] : [])]
  for (const field of removed) {
    if (facts[field] != null) throw new Error(`新建${facts.certificateType === 'DOMESTIC' ? '国内' : facts.certificateType}注册证不支持${field === 'modelSpecifications' ? '型号规格' : factLabels[field]}字段`)
  }
  if (facts.certificateType === 'CE') {
    validateCeFields(facts)
    if (!facts.approvalDate) throw new Error('请填写批准日期')
    const message = dateOrderError(facts, true)
    if (message) throw new Error(message)
  }
  validateFacts(facts)
}
export const factOptions = (field: string, type: CertificateType): Array<{label: string; value: any}> => {
  if (field === 'notifiedBodyCode' && type === 'CE') return ceBodyCodes.map(value => ({ label: value, value }))
  if (field === 'classification') return classificationOptions(type).map(value => ({ label: value, value }))
  if (field === 'certificateStatus') return [{value:'VALID',label:'有效'}, {value:'EXPIRED',label:'失效'}, ...(type === 'CE' ? [{value:'SUSPENDED',label:'暂停'}] : []), {value:'REVOKED',label:'撤销'}]
  if (field === 'submissionType') return submissionTypes
  if (field === 'approvalLetterStatus') return [{value:'VALID',label:'有效'},{value:'REVOKED',label:'撤销'}]
  if (field === 'factoryRegistrationStatus') return [{value:'ACTIVE',label:'Active 激活'},{value:'INACTIVE',label:'Inactive 非激活'}]
  if (['ownProduct','entrustedProduction','selfProduction'].includes(field)) return [{value:true,label:'是'},{value:false,label:'否'}]
  if (field === 'customerHeld') return [{value:true,label:'是'},{value:false,label:'否'}]
  return []
}
const pmaLabels: Record<string, string> = {
  REGISTRATION_CERTIFICATE: '批准信函',
  CHANGE_APPROVAL: '批准信函',
  FDA_PRODUCT_DESCRIPTION_SUMMARY: 'Summary',
  FDA_PRODUCT_DESCRIPTION_LABELING: 'Labeling'
}
export const pmaMaterialLabel = (facts: CertificateFacts | undefined, kind: string): string | undefined =>
  facts?.certificateType === 'FDA' && facts.submissionType === 'PMA' ? pmaLabels[kind] : undefined

export const is510k = (facts: CertificateFacts) => facts.certificateType === 'FDA' && ['TRADITIONAL_510K', 'SPECIAL_510K', 'ABBREVIATED_510K'].includes(facts.submissionType)
const fileLabels: Record<string, string> = {
  REGISTRATION_CERTIFICATE: '注册证',
  CHANGE_APPROVAL: '变更批件',
  CERTIFICATE_ATTACHMENT: '附件',
  FDA_LISTING_SCREENSHOT: '列名截图',
  FDA_PRODUCT_DESCRIPTION: 'FDA产品描述（历史）',
  FDA_PRODUCT_DESCRIPTION_SUMMARY: 'FDA产品描述 · Summary',
  FDA_PRODUCT_DESCRIPTION_LABELING: 'FDA产品描述 · Labeling',
  FDA_PRODUCT_DESCRIPTION_OTHER: 'FDA产品描述 · 其他文件',
  CE_PRODUCT_LIST_PROOF: 'CE证书附件 · 产品清单证明信',
  CE_PRODUCT_PROOF_LETTER: 'CE证书附件 · 产品证明信',
  CE_DOC: 'CE其他文件 · DoC',
  CE_IFU: 'CE其他文件 · IFU',
  CE_OTHER_FILE: 'CE其他文件 · 其他文件',
  CE_RENEWAL_CONTRACT: 'CE延续合同',
  CE_RENEWAL_QUOTATION: 'CE延续报价',
  RENEWAL_ACCEPTANCE_RECEIPT: '续证受理回执',
  RENEWAL_SUPPLEMENT_NOTICE: '续证补充回执',
  DOMESTIC_MODEL_SPECIFICATION: '型号规格表',
  DOMESTIC_TECHNICAL_REQUIREMENTS: '技术要求',
  DOMESTIC_INSTRUCTIONS: '说明书',
  DOMESTIC_OTHER_FILE: '其他',
  CHANGE_MODEL_SPECIFICATION: '型号规格变更对比表',
  CHANGE_TECHNICAL_REQUIREMENTS: '技术要求变更对比表',
  CHANGE_OTHER_FILE: '其他',
  FDA_SE_LETTER: 'Substantially Equivalent (SE) Letter',
  FDA_INDICATIONS_FOR_USE: 'Indications for Use'
}
export const certificateMaterialLabel = (facts: CertificateFacts | undefined, kind: string) => {
  if (facts && is510k(facts)) {
    if (['REGISTRATION_CERTIFICATE', 'CHANGE_APPROVAL', 'FDA_SE_LETTER'].includes(kind)) return 'SE Letter'
    if (kind === 'FDA_PRODUCT_DESCRIPTION_SUMMARY') return '510(k) Summary'
  }
  return pmaMaterialLabel(facts, kind) || fileLabels[kind] || kind
}
export const requiresKpNumber = (facts: CertificateFacts) => facts.certificateType === 'FDA' && !!facts.submissionType && facts.submissionType !== 'EXEMPT'
export const ceCertificateLabel = (type?: string) =>
  type === 'EU_QMS' ? 'EU QMS' : type === 'EU_TD' ? 'EU TD' : ''

export function formatAttributeValue(value: unknown, field: string): string {
  if (value == null || value === '') return '（空）'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (Array.isArray(value)) {
    if (field === 'ceCertificates') {
      return value.map(row => [ceCertificateLabel(row.certificateType), row.revision || '未填版本', row.certificateNo || '未填编号', row.issueDate || '未填签发日期'].filter(Boolean).join(' / ')).join('；') || '（空）'
    }
    return value.join('；') || '（空）'
  }
  return String(value)
}

export function validateCustomerHolder(facts: CertificateFacts) {
  if (isFdaExempt(facts) || facts.customerHeld !== true) return
  if (is510k(facts) && !facts.customerTradeName?.trim()) throw new Error('客户持证时请填写客户商品名')
  if (facts.submissionType === 'PMA' && !facts.customerName?.trim()) throw new Error('客户持证时请填写客户名称')
  if (!facts.certificateHolder?.trim()) throw new Error('客户持证时请填写 510(k) / PMA Holder（持证主体）')
}

export const validateFacts = (facts: CertificateFacts) => {
  if (isFiling(facts)) {
    if (typeof facts.ownProduct !== 'boolean') throw new Error('请选择产品归属')
    if (!facts.certificateNo?.trim()) throw new Error('请填写备案编号')
    if (facts.certificateNo.trim().length > 128) throw new Error('备案编号长度不能超过128个字符')
    if (!facts.approvalDate) throw new Error('请填写批准日期')
    if (facts.approvalDate > new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(Date.now())) throw new Error('批准日期不能晚于当前日期')
    return
  }
  for (const [field, max] of [['certificateNo', 128], ['classification', 64], ['remark', 1024]] as const) {
    if (facts[field]?.length > max) throw new Error(`${factLabels[field]}长度不能超过${max}个字符`)
  }
  if (facts.certificateType === 'CE') {
    facts.ceCertificates?.forEach((row, index) => {
      if (!row.revision?.trim()) throw new Error(`请填写第${index + 1}条CE证书Rev.`)
      if (row.certificateNo && row.certificateNo.length > 128) throw new Error(`第${index + 1}条CE证书编号长度不能超过128个字符`)
    })
  }
  if (facts.certificateType === 'FDA') {
    if (!submissionTypes.some(option => option.value === facts.submissionType)) throw new Error('请选择注册提交类型')
    clearInactiveFdaFields(facts)
    if (!isFdaExempt(facts) && typeof facts.customerHeld !== 'boolean') throw new Error('请选择是否客户持证')
    validateCustomerHolder(facts)
    if (!isFdaExempt(facts) && !['VALID', 'REVOKED'].includes(facts.approvalLetterStatus))
      throw new Error('请填写FDA批准信函状态')
    if (!['ACTIVE', 'INACTIVE'].includes(facts.factoryRegistrationStatus)) throw new Error('请填写FDA工厂登记状态')
  }
  for (const field of requiredFields(facts)) {
    // CE 旧证允许保留原有历史字段，新增及修改的英文名和机构代码由 validateCeFields 独立核验。
    if (facts.certificateType === 'CE' && ['productNameEn', 'notifiedBodyCode'].includes(field)) continue
    if (!hasFactValue(facts[field])) throw new Error('请填写' + certificateFactLabel(facts, field))
  }
  if (!isStandardClassification(facts.certificateType, facts.classification)) throw new Error('请选择当前注册证类型对应的产品分类')
  if (facts.certificateType === 'CE' && facts.modelSpecifications) {
    const models = facts.modelSpecifications.map(model => model.trim())
    if (models.some(model => !model) || new Set(models).size !== models.length) throw new Error('型号规格须填写且不能重复')
    facts.modelSpecifications = models
  }

  const message = dateOrderError(facts)
  if (message) throw new Error(message)
}

export const validateChangeFacts = (facts: CertificateFacts, before: CertificateFacts, newProductDescriptions = false) => {
  if (isFiling(before) !== isFiling(facts)) throw new Error('已批准的备案凭证和注册证不能互转')
  if (typeof facts.ownProduct !== 'boolean') throw new Error('请在产品与归属中选择产品归属')
  if (facts.certificateType === 'CE' && facts.productCode !== before.productCode) throw new Error('CE注册证不支持产品代码字段')
  validateCeFields(facts, before)
  validateFacts(facts)
  const modelsChanged = facts.certificateType === 'CE' && JSON.stringify(facts.modelSpecifications) !== JSON.stringify(before.modelSpecifications)
  const approvalChanged = facts.certificateType === 'FDA' && (newProductDescriptions || ['submissionType', 'kpNumber', 'regulationCode', 'productCode', 'approvalDate', 'listingNumber', 'listingDate'].some(key => facts[key] !== before[key]))
  if ((modelsChanged || approvalChanged) && (!facts.changeDescription?.trim() || facts.changeDescription.trim() === before.changeDescription?.trim())) throw new Error(modelsChanged ? 'CE型号调整必须填写本次调整说明' : '新增或替代FDA批准信息必须填写本次变更描述')
}

export function initializeCeCertificates(facts: CertificateFacts): void {
  if (facts.certificateType !== 'CE') return
  const rows = facts.ceCertificates ?? []
  if (facts.classification === 'Class III') {
    const dual = rows.filter(row => row.certificateType && ceDualTypes.includes(row.certificateType))
    for (const certificateType of ceDualTypes) {
      if (!dual.some(row => row.certificateType === certificateType)) dual.push({ certificateType, revision: 'Rev.00' })
    }
    facts.ceCertificates = dual
  } else if (!rows.length || rows.some(row => row.certificateType)) {
    facts.ceCertificates = [{ revision: 'Rev.00' }]
  }
}

// Keep single and dual drafts separate. Only the visible rows belong to the submitted facts.
export function createCeClassificationSwitch() {
  let otherRows: CertificateFacts['ceCertificates']
  return (facts: CertificateFacts, previous: string) => {
    if ((facts.classification === 'Class III') === (previous === 'Class III')) return
    const current = facts.ceCertificates
    facts.ceCertificates = otherRows
    otherRows = current
    if (!facts.ceCertificates) initializeCeCertificates(facts)
  }
}
