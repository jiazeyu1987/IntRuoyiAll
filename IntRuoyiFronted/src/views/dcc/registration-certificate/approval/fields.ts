import { formatEntrustedEnterpriseNames } from '../shared/state'
import { productionLabel, isFiling, creationFieldsFor, fieldsFor, type CertificateFacts } from '../shared/facts'

// Match the fields on UploadDialog / ChangeDialog, including their conditional FDA fields.
export const approvalFactFields = (facts: CertificateFacts, operation: string): string[] => {
  if (isFiling(facts)) return ['classification', 'certificateNo', 'approvalDate']
  const visible = (field: string) => {
    if (facts.certificateType !== 'FDA') return true
    if (field === 'certificateHolder') return facts.customerHeld === true
    return facts.submissionType !== 'EXEMPT' || !['kpNumber', 'approvalDate', 'approvalLetterStatus'].includes(field)
  }
  const customerFields = facts.certificateType === 'FDA' && facts.customerHeld === true ? ['customerName'] : []
  if (!['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE'].includes(operation)) {
    return [...fieldsFor(facts.certificateType), ...customerFields].filter(visible)
  }
  return [
    ...creationFieldsFor(facts.certificateType),
    ...customerFields,
    ...(operation === 'CHANGE_CERTIFICATE' ? ['changeDescription', 'otherContentDescription'] : [])
  ].filter(visible)
}

export const approvalSnapshotFields = (facts: CertificateFacts, operation: string, entrustedProduction?: boolean): string[] => {
  if (!['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE'].includes(operation)) return []
  const fields = ['productName']
  if (facts.certificateType === 'FDA') return fields
  if (!isFiling(facts) && operation === 'CHANGE_CERTIFICATE') fields.push(...(facts.certificateType === 'CE'
    ? ['intendedUse', 'structureComposition', 'technicalRequirements', 'residenceAddress', 'productionAddress', 'registrantName']
    : ['modelSpecification', 'structureComposition', 'technicalRequirements', 'intendedUse', 'residenceAddress', 'productionAddress', 'registrantName']))
  return [...fields, 'selfProduction', 'entrustedProduction', ...(entrustedProduction === true ? ['entrustedEnterprisesJson'] : [])]
}

// Show the choices saved on this request. Today's archive may already reflect a later renewal.
export function renewalDisposition(facts: CertificateFacts | undefined, submission?: {
  operation?: string
  voidOriginalCertificate?: boolean
  voidChangeIds?: Array<string | number>
}): string {
  if (facts?.certificateType !== 'DOMESTIC' || isFiling(facts) || submission?.operation !== 'RENEWAL_CERTIFICATE') return ''
  const { voidOriginalCertificate, voidChangeIds } = submission
  if (typeof voidOriginalCertificate !== 'boolean' || !Array.isArray(voidChangeIds) ||
      voidChangeIds.some(id => typeof id === 'number' ? !Number.isSafeInteger(id) || id <= 0 :
        typeof id !== 'string' || !/^[1-9]\d*$/.test(id))) {
    return '本次申请的作废选择记录不完整，无法核对。'
  }
  const original = voidOriginalCertificate ? '作废原注册证' : '原注册证不作废'
  const changes = voidChangeIds.length ? '作废变更批件 ' + voidChangeIds.map(id => '#' + id).join('、') : '未选择作废变更批件'
  return `${original}，${changes}。未选作废的有效批件随新证沿用。`
}

// Frozen request values are also used by My Applications and the archive's approval history.
export function filingSubmissionFields(facts: CertificateFacts, submission: any) {
  const draft = submission.draft ?? submission.snapshotBefore ?? {}
  const projects = submission.projectCodes ?? submission.before?.projectCodes
  const rows = [
    { key: 'certificateType', label: '注册证类型', value: '国内' },
    { key: 'classification', label: '产品分类', value: facts.classification },
    { key: 'ownProduct', label: '产品归属', value: facts.ownProduct == null ? '—' : facts.ownProduct ? '瑛泰产品' : '其他产品' },
    { key: 'ownerCompanyName', label: '数据所属公司', value: submission.ownerCompanyName },
    { key: 'projectCode', label: '系统项目代码', value: projects?.join('、') || facts.projectCode || '—' },
    { key: 'productName', label: '产品名称', value: draft.productName ?? submission.productName },
    { key: 'certificateNo', label: '备案编号', value: facts.certificateNo },
    { key: 'approvalDate', label: '批准日期', value: facts.approvalDate },
    { key: 'productionMode', label: '生产方式', value: productionLabel(draft.entrustedProduction, draft.selfProduction) }
  ]
  if (draft.entrustedProduction) rows.push({ key: 'entrustedEnterprisesJson', label: '受托企业',
    value: formatEntrustedEnterpriseNames(draft.entrustedEnterprisesJson, '未记录企业名称') })
  return rows
}
