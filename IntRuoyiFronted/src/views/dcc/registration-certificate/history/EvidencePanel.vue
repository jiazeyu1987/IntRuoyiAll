<template>
 <div class="evidence-layout">
  <el-alert v-if="error" :title="error" type="error" :closable="false"/>
  <section v-if="evidence.applications.length" class="audit-section">
   <header class="panel-head"><h3>审批申请记录</h3><span>{{ evidence.applications.length }} 条</span></header>
   <el-table :data="evidence.applications" class="audit-table">
    <el-table-column label="业务事项" min-width="150" :formatter="requestTypeLabel"/>
    <el-table-column prop="requesterName" label="申请人" min-width="100"/>
    <el-table-column prop="requestedAt" label="提交时间（北京时间）" min-width="180" :formatter="registrationCertificateDateTimeFormatter"/>
    <el-table-column label="审批状态" min-width="110"><template #default="{row}">{{statusLabel(row.status)}}</template></el-table-column>
    <el-table-column prop="completedAt" label="审核时间（北京时间）" min-width="180" :formatter="registrationCertificateDateTimeFormatter"/>
    <el-table-column prop="rejectReason" label="驳回原因" min-width="130"/>
    <el-table-column label="操作" min-width="160"><template #default="{row}"><el-button link type="primary" @click="inspect(row)">查看本次申请与审核</el-button></template></el-table-column>
   </el-table>
  </section>
  <section v-if="evidence.snapshots.length" class="audit-section">
   <header class="panel-head"><h3>字段留档</h3><span>{{ evidence.snapshots.length }} 条</span></header>
   <p class="archive-note">记录当时的证件内容；导入记录不代表经过本系统审批。</p>
   <el-collapse class="snapshot-list">
    <el-collapse-item v-for="snapshot in evidence.snapshots" :key="snapshot.id">
     <template #title><div class="snapshot-heading"><strong>{{ snapshot.historicalImport === true || snapshot.historicalImport === 1 ? '导入记录' : '字段快照' }}</strong><span v-if="snapshot.recordedAt">记录时间 {{ formatRegistrationCertificateDateTime(snapshot.recordedAt) }}</span><span v-if="snapshot.effectiveAt">生效时间 {{ formatRegistrationCertificateDateTime(snapshot.effectiveAt) }}</span></div></template>
     <dl class="snapshot-fields"><div v-for="field in snapshotFields(snapshot)" :key="field.key"><dt>{{field.label}}</dt><dd>{{field.value}}</dd></div></dl>
    </el-collapse-item>
   </el-collapse>
  </section>
  <el-dialog v-model="showSubmission" title="本次申请与审核留档" class="registration-submission-dialog" width="min(920px, 94vw)" top="6vh">
   <template #header><div class="submission-title"><strong>本次申请与审核留档</strong><span>{{ requestTypeLabel(selected) }} · {{ formatRegistrationCertificateDateTime(selected?.requestedAt) }}</span></div></template>
   <div class="submission-content">
    <section class="submission-section">
     <header class="panel-head"><h3>申请与审核</h3><el-tag :type="selected?.status === 'APPROVED' ? 'success' : selected?.status === 'REJECTED' ? 'danger' : 'info'" size="small">{{ statusLabel(selected?.status) }}</el-tag></header>
     <dl class="submission-summary">
      <div><dt>申请人</dt><dd>{{ selected?.requesterName || '申请人姓名未记录' }}</dd></div>
      <div><dt>提交时间</dt><dd>{{ formatRegistrationCertificateDateTime(selected?.requestedAt) }}</dd></div>
      <div><dt>审批人</dt><dd>{{ selected?.reviewerName || approval.reviewerName || (approval.reviewerUserId ? '未记录审核人姓名' : '见原审批流程记录') }}</dd></div>
      <div><dt>审核时间</dt><dd>{{ formatRegistrationCertificateDateTime(selected?.completedAt) }}</dd></div>
      <div v-if="isFiling(submissionFacts) && approval.reviewComment && approval.reviewComment !== selected?.rejectReason" class="wide"><dt>审批意见</dt><dd>{{ approval.reviewComment }}</dd></div>
      <div v-if="hasFactValue(selected?.rejectReason)" class="wide"><dt>驳回原因</dt><dd>{{ selected.rejectReason }}</dd></div>
     </dl>
    </section>
    <section v-if="selected?.reviews?.length" class="submission-section">
     <header class="panel-head"><h3>审核节点与意见</h3><span>时间均为北京时间</span></header>
     <el-table :data="selected?.reviews || []" size="small"><el-table-column label="审核节点" min-width="140"><template #default="{row}">{{resolveProcessNodeDisplayName(row.taskDefinitionKey,row.taskName)}}</template></el-table-column><el-table-column label="审批人" min-width="100"><template #default="{row}">{{row.reviewerName || (row.reviewerUserId ? '未记录审核人姓名' : '系统审核')}}</template></el-table-column><el-table-column prop="completedAt" label="审核时间" min-width="165" :formatter="registrationCertificateDateTimeFormatter"/><el-table-column label="结果" width="75"><template #default="{row}">{{row.status===2?'通过':'驳回'}}</template></el-table-column><el-table-column label="审核意见" min-width="140"><template #default="{row}">{{row.reason===null || row.reason===undefined || row.reason===''?'未填写意见':row.reason}}</template></el-table-column></el-table>
    </section>
    <section class="submission-section">
     <header class="panel-head"><h3>当次申请字段</h3><span>留档内容，不代表当前证件信息</span></header>
     <dl v-if="submissionFacts" class="snapshot-fields submission-fields"><div v-for="field in isFiling(submissionFacts) ? filingSubmissionFields(submissionFacts, submission) : snapshotFields({ ...(submissionDraft ?? {}), factsJson: JSON.stringify(submissionFacts) })" :key="field.key" :class="{ wide: ['remark','changeDescription','otherContentDescription','historicalValues','ceCertificates','projectProducts','structureComposition','intendedUse','technicalRequirements'].includes(field.key) }"><dt>{{ field.label }}</dt><dd>{{ field.value }}</dd></div></dl>
     <template v-else><el-alert title="该历史申请未保存完整字段，按当次变更明细和原文件留档展示。" type="warning" :closable="false"/><dl v-if="submissionDraft" class="snapshot-fields submission-fields"><div v-for="field in supplemental.filter(field => hasFactValue(submissionDraft[field.key]))" :key="field.key"><dt>{{field.label}}</dt><dd>{{display(submissionDraft[field.key])}}</dd></div></dl></template>
     <dl v-if="hasFactValue(submission.otherDescription) || (showSubmissionApprovalDate)" class="submission-summary"><div v-if="showSubmissionApprovalDate"><dt>{{ operationOf(selected) === 'RENEWAL_CERTIFICATE' ? '\u6279\u51c6\u65e5\u671f' : operationOf(selected) === 'CHANGE_CERTIFICATE' ? '\u53d8\u66f4\u6279\u4ef6\u6279\u51c6\u65e5\u671f' : '\u6279\u51c6\u65e5\u671f' }}</dt><dd>{{submission.approvalDate}}</dd></div><div v-if="hasFactValue(submission.otherDescription)" class="wide"><dt>其他变更说明</dt><dd>{{submission.otherDescription}}</dd></div></dl>
    </section>
    <section v-if="submissionFacts && isFiling(submissionFacts) && submission.operation === 'MODIFY_CERTIFICATE_ATTRIBUTES'" class="submission-section">
      <header class="panel-head"><h3>修改前后对照</h3></header>
      <p>修改原因：{{ submission.input.reason }}</p>
      <AttributeComparison :before="submission.before" :after="submission.after" :filing-facts="submissionFacts" :submission="submission" />
    </section>
    <section v-if="selected?.changes?.length" class="submission-section">
     <header class="panel-head"><h3>本次变更内容</h3></header>
     <el-table :data="selected.changes" size="small"><el-table-column label="变更项目" width="135"><template #default="{row}">{{isFiling(submissionFacts) && row.itemType === 'CERTIFICATE_INFORMATION' ? '备案凭证信息' : isFiling(submissionFacts) && row.itemType === 'PRODUCTION_RELATION' ? '生产方式' : formatRegistrationCertificateChangeType(row.itemType)}}</template></el-table-column><el-table-column label="变更前" min-width="220"><template #default="{row}"><div class="whitespace-pre-wrap">{{formatRegistrationCertificateChangeValue(row.itemType,row.beforeValueJson)}}</div></template></el-table-column><el-table-column label="申请变更后" min-width="220"><template #default="{row}"><div class="whitespace-pre-wrap">{{formatRegistrationCertificateChangeValue(row.itemType,row.afterValueJson)}}</div></template></el-table-column></el-table>
    </section>
    <section v-if="selected?.files?.length || (!isFiling(submissionFacts) && selected?.bpmProcessInstanceId)" class="submission-section">
     <header class="panel-head"><h3>本次提交材料 <span v-if="selected?.files?.length">（{{ selected.files.length }}）</span></h3><el-button v-if="selected?.bpmProcessInstanceId" link type="primary" @click="showMaterials=true">查看本次审批材料</el-button></header>
     <el-table v-if="selected?.files?.length" :data="selected.files" size="small"><el-table-column label="文件名称" min-width="210"><template #default="{row}"><RegistrationFileIcon :file-name="row.originalName"/> {{row.originalName}}</template></el-table-column><el-table-column label="材料类型" min-width="150"><template #default="{row}">{{row.materialLabel || (row.fileKind==='REGISTRATION_CERTIFICATE' && submissionFacts ? submissionFacts.certificateType==='FDA'?'批准信函':submissionFacts.certificateType==='CE'?'CE证书':'注册证文件':fileLabel(row.fileKind))}}</template></el-table-column><el-table-column label="审核结果" width="105"><template #default="{row}">{{statusLabel(row.status)}}</template></el-table-column><el-table-column label="操作" width="130"><template #default="{row}"><el-button v-if="isAvailable(row)" link type="primary" @click="previewSubmissionFile(row)">在线查看</el-button><span v-if="isAvailable(row)"><el-button v-if="canDownload && authorizedFileIds.has(String(row.id))" link type="primary" :disabled="!!downloadingFileId" :loading="downloadingFileId===String(row.id)" @click="emit('download',row.id)">下载</el-button></span></template></el-table-column></el-table>
    </section>
   </div>
   <template #footer><span class="submission-time-note">时间均为北京时间</span><el-button @click="showSubmission=false">关闭</el-button></template>
  </el-dialog>
  <el-dialog v-model="showMaterials" title="本次审批材料" width="1000px" destroy-on-close><RequestDetailPanel v-if="selected?.bpmProcessInstanceId" :request-id="Number(selected.id)" :process-instance-id="selected.bpmProcessInstanceId"/></el-dialog>
 </div>
</template>
<script setup lang="ts">
import { productOwnershipLabel } from '../shared/facts'
import {computed,ref,watch} from 'vue'
import RegistrationFileIcon from '../detail/RegistrationFileIcon.vue'
import {resolveProcessNodeDisplayName} from '@/views/bpm/processInstance/detail/display-name'
import {registrationCertificateDateTimeFormatter,formatRegistrationCertificateDateTime} from '../shared/dateTimeDisplay'
import {getRegistrationCertificateEvidence} from '@/api/dcc/registrationCertificate'
import RequestDetailPanel from '../approval/RequestDetailPanel.vue'
import {formatRegistrationCertificateChangeType,formatRegistrationCertificateChangeValue} from '../shared/changeDisplay'
import AttributeComparison from '../modify/AttributeComparison.vue'
import { filingSubmissionFields } from '../approval/fields'
import {ceCertificateLabel,certificateFactLabel,formatAttributeValue,isFiling,parseFacts,hasFactValue,factLabels,factOptions,fieldsFor,type CertificateFacts} from '../shared/facts'
const props=defineProps<{certificateId:number|string;versionId:number|string;authorizedFileIds:Set<string>;canDownload:boolean;downloadingFileId?:string
  archive?: { files: any[]; snapshots: any[]; applications: any[] }
}>()
const emit=defineEmits<{preview:[number|string,string];download:[number|string];filesLoaded:[Array<number|string>];filesChanged:[Array<{id:number|string;originalName:string;fileKind:string;materialLabel:string}>];loadError:[string];applicationsLoaded:[number];historyLoaded:[number]}>()
const evidence=ref<any>({files:[],snapshots:[],applications:[]}),error=ref(''),showSubmission=ref(false),showMaterials=ref(false),submissionFacts=ref<CertificateFacts>(),submissionDraft=ref<any>(),submission=ref<any>({}),selected=ref<any>(),approval=ref<any>({})
const supplemental=[{key:'productName',label:'产品名称'},{key:'registrantName',label:'注册人'},{key:'modelSpecification',label:'型号规格'},{key:'structureComposition',label:'结构组成'},{key:'intendedUse',label:'适用范围'},{key:'technicalRequirements',label:'技术要求'},{key:'residenceAddress',label:'住所'},{key:'productionAddress',label:'生产地址'},{key:'entrustedProduction',label:'是否委托生产'},{key:'selfProduction',label:'是否自行生产'},{key:'entrustedEnterprisesJson',label:'受托企业'}]
const showSubmissionApprovalDate = computed(() => !isFiling(submissionFacts.value) && submissionFacts.value?.certificateType !== 'FDA' && hasFactValue(submission.value.approvalDate) && submissionFacts.value?.approvalDate !== submission.value.approvalDate)
const operationOf = (row: any): string => {
 return row ? String(parseHistoryDetail(row.detailJson, '历史申请记录')?.operation ?? '') : ''
}
const requestTypeLabel = (row: any) => {
 const operation = operationOf(row)
 const submitted = row?.detailJson && parseHistoryDetail(row.detailJson, '历史申请记录')
 if (submitted?.factsJson && isFiling(parseFacts(submitted.factsJson))) {
   if (operation === 'UPLOAD_CERTIFICATE') return '备案凭证新建申请'
   if (operation === 'CHANGE_CERTIFICATE') return '备案凭证变更申请'
   if (operation === 'MODIFY_CERTIFICATE_ATTRIBUTES') return '备案凭证修改申请'
 }
 if (row?.operationLabel) return row.operationLabel
 const operationLabels: Record<string,string> = { UPLOAD_CERTIFICATE: '\u6ce8\u518c\u8bc1\u4e0a\u4f20\u7533\u8bf7', CHANGE_CERTIFICATE: '\u6ce8\u518c\u8bc1\u53d8\u66f4\u7533\u8bf7', RENEWAL_CERTIFICATE: '\u6ce8\u518c\u8bc1\u5ef6\u7eed\u7533\u8bf7', MODIFY_CERTIFICATE_ATTRIBUTES: '\u6ce8\u518c\u8bc1\u5c5e\u6027\u4fee\u6539\u7533\u8bf7' }
 return operationLabels[operation] || (row?.requestType === 'UPLOAD_CERTIFICATE' ? '\u6ce8\u518c\u8bc1\u7533\u8bf7' : row?.requestType) || '\u4e1a\u52a1\u7c7b\u578b\u672a\u8bb0\u5f55'
}
const snapshotFields = (snapshot: any) => {
 const facts = parseFacts(snapshot.factsJson)
 if (isFiling(facts)) return filingSubmissionFields(facts, { ...snapshot, draft: snapshot })
 const labels: Record<string,string> = { ...factLabels, projectProducts:'关联产品', modelSpecifications:'型号规格', ceCertificates:'证书Rev.记录', historicalValues:'历史原始字段' }
 for (const key of ['productName', 'tradeName', 'customerName', 'productCode', 'certificateHolder']) labels[key] = certificateFactLabel(facts, key)
 const internalKeys = new Set(['versionNo','revisionNo','snapshotRevision','rowVersion'])
 const render = (value: any): string => {
  if (Array.isArray(value) && value === facts.ceCertificates) return formatAttributeValue(value, 'ceCertificates')
  if (Array.isArray(value)) return value.map(render).join('；')
  if (value && typeof value === 'object') return Object.entries(value).filter(([key,v])=>!internalKeys.has(key) && hasFactValue(v)).map(([key,v])=>`${labels[key] || ({revision:'Rev.',issueDate:'签发日期',enterpriseName:'企业名称'} as Record<string,string>)[key] || key}：${render(v)}`).join('；')
  return display(value)
 }
 const keys = [...new Set(['certificateType','ownProduct','projectCode','productName',...fieldsFor(facts.certificateType),'customerName',...(facts.certificateType==='CE'?['modelSpecifications','ceCertificates']:[]),'historicalValues'])]
 const result = keys.filter(key=>hasFactValue(facts[key])).map(key=>({key,label:key==='ownProduct'?'产品归属':labels[key] || key,value:key==='ownProduct'?productOwnershipLabel(facts):key==='certificateType' && facts[key]==='DOMESTIC'?'国内':factOptions(key,facts.certificateType).find(option=>option.value===facts[key])?.label || render(facts[key])})).filter(field=>hasFactValue(field.value))
 const products = facts.projectProducts?.length ? facts.projectProducts : facts.projectProduct ? [facts.projectProduct] : []
 const productNames = products.map(product=>[product.productName,product.productCode].filter(hasFactValue).join(' / ')).filter(hasFactValue)
 if(productNames.length) result.push({key:'projectProducts',label:'关联产品',value:productNames.join('；')})
 supplemental.filter(field=>!result.some(shown=>shown.key===field.key) && hasFactValue(snapshot[field.key]) && !(facts.certificateType==='CE' && field.key==='modelSpecification' && Array.isArray(facts.modelSpecifications) && (facts.modelSpecifications.join('；')===String(snapshot.modelSpecification) || facts.modelSpecifications.join('\n')===String(snapshot.modelSpecification)))).forEach(field=>result.push({key:field.key,label:field.key === 'productName' ? labels.productName : field.label,value:render(snapshot[field.key])}))
 return result
}
const fileLabel=(kind:string)=>({REGISTRATION_CERTIFICATE:'注册证／批准信函',CHANGE_APPROVAL:'变更批件',CHANGE_MODEL_SPECIFICATION:'变更附件 · 型号规格',CHANGE_TECHNICAL_REQUIREMENTS:'变更附件 · 产品技术要求',CHANGE_OTHER_FILE:'变更附件 · 其他文件',CERTIFICATE_ATTACHMENT:'附件',FDA_LISTING_SCREENSHOT:'列名截图',FDA_PRODUCT_DESCRIPTION:'FDA产品描述',FDA_PRODUCT_DESCRIPTION_SUMMARY:'FDA产品描述 · Summary',FDA_PRODUCT_DESCRIPTION_LABELING:'FDA产品描述 · Labeling',FDA_PRODUCT_DESCRIPTION_OTHER:'FDA产品描述 · 其他文件',CE_PRODUCT_PROOF_LETTER:'CE证书附件 · 产品证明信',CE_PRODUCT_LIST_PROOF:'CE证书附件 · 产品清单证明信',CE_DOC:'CE其他文件 · DoC',CE_IFU:'CE其他文件 · IFU',CE_OTHER_FILE:'CE其他文件 · 其他文件',RENEWAL_ACCEPTANCE_RECEIPT:'延续受理单',RENEWAL_SUPPLEMENT_NOTICE:'立卷发补单'}[kind] || kind)
const statusLabel=(status:string)=>({SUBMITTED:'待发起审核',BPM_BOUND:'审核中',REQUESTED:'待审核',APPROVED:'审核通过',REJECTED:'驳回',WITHDRAWN:'已撤回'}[status] || status)
const display=(value:any):string=>{if(value===undefined||value===null||value==='')return '未填写';if(typeof value==='boolean')return value?'是':'否';if(typeof value==='string'&&value.startsWith('[')){try{return display(JSON.parse(value))}catch(cause){console.error('审批历史字段解析失败',{errorType:cause instanceof Error?cause.name:typeof cause});return '审批历史字段格式有误，无法展示'}}if(Array.isArray(value))return value.map(v=>typeof v==='object'?(v.enterpriseName || [ceCertificateLabel(v.certificateType),v.revision,v.certificateNo,v.issueDate].filter(Boolean).join(' / ')):display(v)).join('；')||'无';return String(value)}
const parseHistoryDetail=(text:string,label:string)=>{try{return JSON.parse(text)}catch(cause){console.error('审批历史详情解析失败',{label,errorType:cause instanceof Error?cause.name:typeof cause});throw new Error(`${label}格式有误，无法读取，请联系管理员核对。`)}}
const inspect=(row:any)=>{error.value='';try{selected.value=row;submission.value=parseHistoryDetail(row.detailJson,'历史申请内容');approval.value=row.approvalDetailJson?parseHistoryDetail(row.approvalDetailJson,'历史审批记录'):{};submissionFacts.value=(submission.value.factsJson || submission.value.draft?.factsJson)?parseFacts(submission.value.factsJson || submission.value.draft?.factsJson):undefined;submissionDraft.value=submission.value.draft;showSubmission.value=true}catch(e){console.error('审批历史详情解析失败',{errorType:e instanceof Error?e.name:typeof e});error.value=e instanceof Error?e.message:String(e)}}
const previewSubmissionFile = (file: { id: number | string; originalName: string }) => { showSubmission.value=false; emit('preview',file.id,file.originalName) }
const isAvailable = (row: any) => row.status === 'APPROVED' &&
  evidence.value.files.some((file: any) => String(file.id) === String(row.id))
let loadSequence=0
watch(()=>[props.certificateId,props.versionId,props.archive],async()=>{
 const sequence=++loadSequence;error.value='';evidence.value={files:[],snapshots:[],applications:[]};showSubmission.value=false;showMaterials.value=false;selected.value=undefined;submissionFacts.value=undefined;submissionDraft.value=undefined;submission.value={};approval.value={}
 emit('filesChanged',[]);emit('loadError','');emit('applicationsLoaded',0)
 try{const data=props.archive ?? await getRegistrationCertificateEvidence(props.certificateId,props.versionId);if(sequence!==loadSequence)return
  data.applications.forEach(row=>operationOf(row))
  evidence.value=data;emit('filesLoaded',data.files.map(f=>f.id));emit('filesChanged',data.files.map(f=>({...f,materialLabel:fileLabel(f.fileKind)})));emit('applicationsLoaded',data.applications.length);emit('historyLoaded',data.snapshots.length)
 }catch(e){if(sequence===loadSequence){error.value=e instanceof Error?e.message:String(e);emit('loadError',error.value)}}
},{immediate:true})
</script>

<style scoped>
.evidence-layout { display:grid; gap:12px; }
.audit-section { border:1px solid #e0e7e5; border-radius:4px; overflow:hidden; background:#fff; }
.panel-head { display:flex; align-items:center; justify-content:space-between; padding:9px 12px; background:var(--el-fill-color-light); border-bottom:1px solid #e0e7e5; }
.panel-head h3 { margin:0; font-size:13px; color:var(--el-text-color-primary); border-left:3px solid var(--el-color-primary); padding-left:8px; font-weight:600; }
.panel-head > span,.archive-note { color:#74837e; font-size:12px; }
.archive-note { margin:14px 18px 8px; }
.snapshot-list { margin:0 18px; border-top:0; border-bottom:0; }
.snapshot-heading { display:flex; align-items:center; flex-wrap:wrap; gap:10px 20px; padding:10px 0; line-height:20px; }
.snapshot-heading strong { color:#354d45; font-size:13px; font-weight:500; }
.snapshot-heading span { color:#7a8781; font-size:12px; }
.snapshot-fields { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); margin:0; gap:0 28px; }
.snapshot-fields > div { display:grid; grid-template-columns:140px minmax(0,1fr); gap:12px; padding:12px 0; border-bottom:1px solid #eef1ef; }
.snapshot-fields dt { color:#7a8781; font-size:12px; }
.snapshot-fields dd { margin:0; color:#34483f; white-space:pre-wrap; overflow-wrap:anywhere; }
.audit-table :deep(th.el-table__cell) { background:#fafcfb; color:#718078; font-weight:500; font-size:12px; }
.audit-table :deep(.el-table__cell) { padding:12px 8px; }
@media(max-width:760px) { .snapshot-fields { grid-template-columns:1fr; } .snapshot-fields > div { grid-template-columns:110px minmax(0,1fr); } }

.submission-title { display:flex; flex-direction:column; gap:5px; padding-right:28px; }
.submission-title strong { font-size:16px; color:var(--el-text-color-primary); font-weight:600; }
.submission-title > span { font-size:12px; color:var(--el-text-color-secondary); }
.submission-content { max-height:calc(88dvh - 140px); overflow:auto; display:flex; flex-direction:column; gap:12px; padding-right:2px; }
.submission-section { border:1px solid var(--el-border-color-lighter); border-radius:4px; overflow:hidden; flex:none; }
.submission-summary { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); margin:0; }
.submission-summary > div,.submission-fields > div { display:grid; grid-template-columns:120px minmax(0,1fr); gap:10px; padding:9px 12px; border-bottom:1px solid var(--el-border-color-lighter); min-width:0; }
.submission-summary dt,.submission-fields dt { font-size:12px; color:var(--el-text-color-secondary); line-height:1.6; }
.submission-summary dd,.submission-fields dd { margin:0; font-size:13px; color:var(--el-text-color-primary); line-height:1.6; overflow-wrap:anywhere; white-space:pre-wrap; }
.submission-fields { gap:0; }
.submission-summary .wide,.submission-fields .wide { grid-column:1 / -1; }
.submission-section :deep(.el-table__cell) { padding:8px 0; font-size:13px; }
.submission-section :deep(th.el-table__cell) { background:var(--el-fill-color-lighter); color:var(--el-text-color-secondary); font-weight:500; }
.submission-time-note { float:left; color:var(--el-text-color-secondary); font-size:12px; line-height:32px; }
:global(.registration-submission-dialog .el-dialog__header) { padding-bottom:14px; margin-right:0; border-bottom:1px solid var(--el-border-color-lighter); }
:global(.registration-submission-dialog .el-dialog__body) { padding-top:12px; padding-bottom:12px; }
:global(.registration-submission-dialog .el-dialog__footer) { padding-top:10px; border-top:1px solid var(--el-border-color-lighter); }
@media(max-width:640px) { .submission-summary,.submission-fields { grid-template-columns:1fr; } .submission-summary > div,.submission-fields > div { grid-template-columns:110px minmax(0,1fr); } }
</style>
