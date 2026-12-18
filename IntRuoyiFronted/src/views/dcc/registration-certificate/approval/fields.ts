import { creationFieldsFor, fieldsFor, type CertificateFacts } from '../shared/facts'

// Match the fields on UploadDialog / ChangeDialog, including their conditional FDA fields.
export const approvalFactFields = (facts: CertificateFacts, operation: string): string[] => {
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
  if (operation === 'CHANGE_CERTIFICATE') fields.push(...(facts.certificateType === 'CE'
    ? ['intendedUse', 'structureComposition', 'residenceAddress', 'productionAddress', 'registrantName']
    : ['modelSpecification', 'structureComposition', 'intendedUse', 'residenceAddress', 'productionAddress', 'registrantName']))
  return [...fields, 'selfProduction', 'entrustedProduction', ...(entrustedProduction === true ? ['entrustedEnterprisesJson'] : [])]
}
