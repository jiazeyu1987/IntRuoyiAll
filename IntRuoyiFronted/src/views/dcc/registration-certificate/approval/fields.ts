import { formatEntrustedEnterpriseNames } from '../shared/state'
import { productionLabel, isFiling, creationFieldsFor, fieldsFor, type CertificateFacts } from '../shared/facts'

// Match the fields on UploadDialog / ChangeDialog, including their conditional FDA fields.
export const approvalFactFields = (facts: CertificateFacts, operation: string): string[] => {
  if (isFiling(facts)) return ['classification', 'certificateNo', 'approvalDate']
  if (!['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE'].includes(operation)) return fieldsFor(facts.certificateType)
  return [
    ...creationFieldsFor(facts.certificateType),
    ...(facts.certificateType === 'FDA' && facts.customerHeld === true ? ['customerName'] : []),
    ...(operation === 'CHANGE_CERTIFICATE' ? ['changeDescription', 'otherContentDescription'] : [])
  ].filter(field => !(facts.certificateType === 'FDA' && facts.submissionType === 'EXEMPT' && ['kpNumber', 'approvalDate', 'approvalLetterStatus'].includes(field)))
}

export const approvalSnapshotFields = (facts: CertificateFacts, operation: string, entrustedProduction?: boolean): string[] => {
  if (!['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE'].includes(operation)) return []
  const fields = ['productName']
  if (facts.certificateType === 'FDA') return fields
  if (!isFiling(facts) && operation === 'CHANGE_CERTIFICATE') fields.push(...(facts.certificateType === 'CE'
    ? ['intendedUse', 'structureComposition', 'residenceAddress', 'productionAddress', 'registrantName']
    : ['modelSpecification', 'structureComposition', 'intendedUse', 'residenceAddress', 'productionAddress', 'registrantName']))
  return [...fields, 'selfProduction', 'entrustedProduction', ...(entrustedProduction === true ? ['entrustedEnterprisesJson'] : [])]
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
