import { getRegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { getRegistrationCertificateHistory, type DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import { isFiling, isStandardClassification, parseFacts, type CertificateFacts } from '../shared/facts'
import type { MaterialChanges } from './modifyMaterials'
export async function loadRenewalDecisions(detail:DccRegistrationCertificateDetailVO):Promise<Array<{id:string,label:string}>> {
 const facts=parseFacts(detail.factsJson)
 if(facts.certificateType!=='DOMESTIC'||isFiling(facts))return []
 const rows=await getRegistrationCertificateHistory(detail.certificateId,detail.versionId)
 const ids=new Set((facts.domesticChangeIds??[]).map(String))
 const result=new Map<string,string>()
 if(ids.size){
  const archive=await getRegistrationArchive(detail.certificateId,detail.versionId)
  const decisions=archive.domesticDecisions.filter(row=>ids.has(String(row.changeId)))
  if(new Set(decisions.map(row=>String(row.changeId))).size!==ids.size)throw new Error('沿用批件记录不完整，请刷新注册证后重试')
  const originals=new Map(archive.files.filter(file=>file.ownerType==='CHANGE'&&file.fileKind==='CHANGE_APPROVAL'&&file.fileStatus==='BOUND'&&String(file.accessVersionId)===String(detail.versionId)).map(file=>[String(file.ownerId),file.originalName]))
  const visible=new Set(archive.relatedVersionIds.map(String))
  const active=decisions.filter(row=>row.status==='APPLIED')
  const histories=(await Promise.all([...new Set(active.map(row=>String(row.sourceVersionId)).filter(id=>visible.has(id)))].map(id=>getRegistrationCertificateHistory(detail.certificateId,id)))).flat()
  for(const row of active){const id=String(row.changeId);result.set(id,`批件 #${id} · ${originals.get(id)??histories.find(item=>String(item.changeId)===id&&item.changeStatus==='APPLIED')?.originalFileName??'沿用批件，原版本文件名不可见'}`)}
 }
 for(const row of rows)if(row.changeId!=null&&row.changeStatus==='APPLIED')result.set(String(row.changeId),`批件 #${row.changeId} · ${row.originalFileName??'未记录文件名'}`)
 return [...result].map(([id,label])=>({id,label}))
}
const same=(a:unknown,b:unknown)=>JSON.stringify(a??null)===JSON.stringify(b??null)
const date=(value:unknown,label:string)=>{
 if(typeof value!=='string'||!/^\d{4}-\d{2}-\d{2}$/.test(value)||Number.isNaN(Date.parse(value))||new Date(value).toISOString().slice(0,10)!==value)throw new Error(`请填写有效的${label}`)
 return value
}
export function buildRenewalPayload(detail:DccRegistrationCertificateDetailVO,before:CertificateFacts,after:CertificateFacts,uploads:MaterialChanges,voidOriginal:boolean,voidIds:string[]):FormData {
 if(before.certificateType==='FDA'||isFiling(before)||isFiling(after))throw new Error('FDA及第一类备案凭证不支持延续')
 if(uploads.renewalFile?.length!==1||!uploads.renewalFile[0].raw)throw new Error('请提供一份明确的延续新证原件')
 const ce=before.certificateType==='CE'
 const allowed=new Set(['approvalDate','expiryDate','classification',...(ce?['ceCertificates']:['effectiveDate','certificateNo'])])
 for(const key of new Set([...Object.keys(before),...Object.keys(after)]))if(!same(before[key],after[key])&&!allowed.has(key))throw new Error(`延续接口无法保存 ${key} 的变化，请勿混合提交`)
 const approval=date(after.approvalDate,'批准日期'),expiry=date(after.expiryDate,'有效期至')
 const now=new Date(),today=`${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,'0')}-${String(now.getDate()).padStart(2,'0')}`
 if(approval>today)throw new Error('批准日期不能晚于当前日期')
 const effective=ce?approval:date(after.effectiveDate,'生效日期')
 if(approval>effective||effective>=expiry)throw new Error('注册证日期顺序不正确')
 const categoryChanged=before.classification!==after.classification
 if((ce||categoryChanged)&&!isStandardClassification(after.certificateType,after.classification))throw new Error('请选择有效产品分类')
 let number=after.certificateNo
 if(ce){
  const oldRows=before.ceCertificates??[],newRows=after.ceCertificates??[]
  if(!newRows.length||newRows.length!==oldRows.length||!same(oldRows.slice(0,-1),newRows.slice(0,-1))||!same(oldRows.at(-1)?.revision,newRows.at(-1)?.revision)||!same(oldRows.at(-1)?.issueDate,newRows.at(-1)?.issueDate))throw new Error('CE延续仅支持当前证书编号和批准日期；不能变更多条Rev.或历史记录')
  number=newRows.at(-1)?.certificateNo
 }
 if((ce||categoryChanged)&&!number?.trim())throw new Error('请填写延续后的注册证号')
 if(!ce&&!categoryChanged&&!same(before.certificateNo,after.certificateNo))throw new Error('未变更分类时，延续接口不能变更证号')
 if(ce&&(voidOriginal||voidIds.length))throw new Error('CE延续不支持作废国内原证或批件')
 const data=new FormData()
 data.append('approvalDate',approval);data.append('expiryDate',expiry)
 data.append('expectedRowVersion',String(detail.rowVersion));data.append('currentVersionId',String(detail.versionId))
 if(!ce){data.append('effectiveDate',effective);data.append('categoryChanged',String(categoryChanged));data.append('voidOriginalCertificate',String(voidOriginal));[...new Set(voidIds)].forEach(id=>data.append('voidChangeIds',id))}
 if(ce||categoryChanged){data.append('certificateNo',number!.trim());data.append('classification',after.classification!.trim())}
 data.append('file',uploads.renewalFile[0].raw)
 const keys=ce?['ceProductProofFiles','ceDocFiles','ceIfuFiles','ceOtherFiles']:['domesticModelFiles','domesticTechnicalFiles','domesticOtherFiles']
 for(const [key,files]of Object.entries(uploads)){if(key==='renewalFile')continue;if(files.length&&!keys.includes(key))throw new Error(`延续接口不支持材料 ${key}`);for(const file of files){if(!file.raw)throw new Error('文件内容丢失，请重新选择');data.append(key,file.raw)}}
 return data
}
