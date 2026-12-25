import type { CertificateFacts } from '../shared/facts'
import { is510k, isFiling, filingFacts, isFdaExempt, clearInactiveFdaFields } from '../shared/facts'
import type { UploadUserFile } from 'element-plus'
export type MaterialUpload = UploadUserFile
export type MaterialChanges = Record<string, MaterialUpload[]>
export function materialSlots(facts: CertificateFacts) {
  if (isFiling(facts)) return []
  if (isFdaExempt(facts)) return [{key:'fdaListingFiles',label:'列名截图'}]
  if (facts.certificateType === 'FDA' && is510k(facts)) return [
    {key:'file',label:'SE Letter'}, {key:'fdaSummaryFiles',label:'510(k) Summary'},
    {key:'fdaIndicationsFiles',label:'Indications for Use'}, {key:'fdaOtherFiles',label:'其他'}]
  if (facts.certificateType === 'CE') return [{key:'file',label:'证书'}, {key:'ceDocFiles',label:'DoC'}, {key:'ceIfuFiles',label:'IFU'}, {key:'ceOtherFiles',label:'其他'}]
  if (facts.certificateType === 'DOMESTIC') return [{key:'file',label:'变更批件'}, {key:'modelSpecificationFiles',label:'型号规格变更对比表'}, {key:'technicalRequirementFiles',label:'技术要求变更对比表'}, {key:'otherChangeFiles',label:'其他'}]
  return [{key:'file',label:'批准文件'},{key:'fdaSummaryFiles',label:'Summary'},{key:'fdaLabelingFiles',label:'Labeling'},{key:'fdaOtherFiles',label:'其他'}]
}
/** 日期变化不代表延续；普通材料替换缺少办理依据时明确阻断。 */
export function appendModifyMaterials(data: FormData, before: CertificateFacts, after: CertificateFacts, uploads: MaterialChanges) {
  const changed=Object.values(uploads).some(files=>files.length)
  const newK=is510k(after) && (!is510k(before) || before.kpNumber!==after.kpNumber)
  if (!changed && !newK) return false
  if (isFiling(after)) throw new Error('第一类备案凭证不支持新增附件')
  if (!is510k(after) && !isFdaExempt(after) && !uploads.file?.length)
    throw new Error(after.certificateType === 'FDA' ? '该提交类型的材料变更须随批准信函提交' : '缺少本次批准原件，无法确定材料对应的批件或新证，未提交')
  if (newK && ['file','fdaSummaryFiles','fdaIndicationsFiles'].some(key=>!uploads[key]?.length)) throw new Error('更换 K 号须重新上传 SE Letter、510(k) Summary、Indications for Use')
  const slots=materialSlots(after)
  for(const [key,files] of Object.entries(uploads)) if(files.length&&!slots.some(slot=>slot.key===key)) throw new Error(`本次变更不支持材料 ${key}，请取消后重试`)
  if(after.certificateType==='FDA'&&after.submissionType==='PMA'&&['fdaSummaryFiles','fdaLabelingFiles'].some(key=>!uploads[key]?.length))throw new Error('PMA本次申请须上传 Summary 和 Labeling，不能沿用当前版本材料')
  for (const slot of slots) for(const [index,file] of (uploads[slot.key]??[]).entries()) {
    if(!file.raw) throw new Error(`${slot.label}文件内容丢失，请重新选择`)
    data.append(slot.key==='file'&&index>0?'additionalPrimaryFiles':slot.key,file.raw)
  }
  return true
}

const changeKeys: Record<string, string> = {
  productName: 'PRODUCT_NAME', registrantName: 'REGISTRANT_NAME', modelSpecification: 'MODEL_SPECIFICATION',
  structureComposition: 'STRUCTURE_COMPOSITION', technicalRequirements: 'TECHNICAL_REQUIREMENTS',
  intendedUse: 'INTENDED_USE', residenceAddress: 'RESIDENCE_ADDRESS', productionAddress: 'PRODUCTION_ADDRESS'
}

export function changePayload(before: CertificateFacts, after: CertificateFacts, factsChanged: boolean,
  snapshot: Record<string, any>, current: Record<string, any>, uploads: MaterialChanges, approval: string) {
  const data = new FormData()
  const withFiles = appendModifyMaterials(data, before, after, uploads)
  if (!isFiling(after) && !is510k(after) && !isFdaExempt(after) && !withFiles) throw new Error('本次变更需要对应的批准原件，未提交')
  const changes: Record<string,string> = {}
  if (factsChanged || withFiles) {
    const payload = isFiling(after) ? filingFacts(after) : {...after}
    if (['VALID','EXPIRED'].includes(payload.certificateStatus ?? '')) delete payload.certificateStatus
    clearInactiveFdaFields(payload)
    delete payload.catalogDetailIds
    delete payload.projectProduct
    delete payload.projectProducts
    changes.CERTIFICATE_INFORMATION = JSON.stringify(payload)
  }
  for (const [key, value] of Object.entries(snapshot)) {
    if (!changeKeys[key] && !['entrustedProduction','selfProduction','entrustedEnterprisesJson'].includes(key)) throw new Error(`变更接口不支持字段 ${key}，未提交`)
    if (changeKeys[key]) {
      if (!String(value).trim() && (key !== 'productName' || after.certificateType === 'DOMESTIC')) throw new Error('证载变更内容不能为空')
      changes[changeKeys[key]] = String(value).trim()
    }
  }
  const production = ['entrustedProduction','selfProduction','entrustedEnterprisesJson'].some(key => key in snapshot)
  if (production || changes.PRODUCTION_ADDRESS) {
    if (production) changes.PRODUCTION_RELATION = '生产关系'
    const merged = {...current, ...snapshot}
    if (merged.entrustedProduction == null || merged.selfProduction == null) throw new Error('请填写生产方式')
    data.append('entrustedProduction', String(merged.entrustedProduction))
    data.append('selfProduction', String(merged.selfProduction))
    data.append('entrustedEnterprisesJson', merged.entrustedProduction ? merged.entrustedEnterprisesJson : '[]')
  }
  if (!isFiling(after) && after.certificateType !== 'FDA') {
    if (!approval) throw new Error('请填写本次批件批准日期')
    data.append('approvalDate', approval)
  }
  for (const [key, value] of Object.entries(changes)) {
    data.append('changeTypes', key)
    data.append('structuredValues['+key+']', value)
  }
  data.append('expectedRowVersion', String(current.rowVersion))
  return data
}
