<template>
 <div><el-button @click="load">刷新申请</el-button><el-alert v-if="error" :title="error" type="error" :closable="false"/>
 <el-table :data="requests" v-loading="loading" border class="mt-12px">
  <!-- Element Plus probes column slots with an empty row and $index=-1 before rendering data. -->
  <el-table-column prop="id" label="申请编号" width="100"/><el-table-column label="产品"><template #default="{row,$index}"><span v-if="$index>=0">{{applicationNames(row)}}</span></template></el-table-column>
  <el-table-column label="证件类型"><template #default="{row,$index}"><span v-if="$index>=0">{{certificateTypeLabel(row)}}</span></template></el-table-column>
  <el-table-column prop="status" label="审批状态"><template #default="{row}">{{formatRegistrationCertificateWorkflowStatus(row.status)}}</template></el-table-column>
  <el-table-column prop="requestedAt" label="提交时间（北京时间）" min-width="185"><template #default="{row}">{{formatApplicationSubmittedAt(row.requestedAt)}}</template></el-table-column><el-table-column prop="rejectReason" label="驳回原因"/>
  <el-table-column label="操作"><template #default="{row,$index}"><el-button link @click="show(row)">申请内容</el-button><el-button v-if="$index>=0 && summary(row).operation==='MODIFY_CERTIFICATE_ATTRIBUTES' && ['SUBMITTED','BPM_BOUND'].includes(row.status)" link type="warning" @click="withdraw(row)">撤回</el-button><el-button v-if="$index>=0 && row.status==='REJECTED' && canRetry(row)" link type="primary" @click="retry(row)">{{summary(row).operation==='RENEWAL_CERTIFICATE'?'重新发起续证':'修改后重提'}}</el-button></template></el-table-column>
 </el-table>
 <el-dialog v-model="showDetail" title="本次申请留档" width="900px"><el-descriptions v-if="selectedModification" :column="1" border><el-descriptions-item label="修改原因">{{ selectedModification.input.reason }}</el-descriptions-item></el-descriptions><AttributeComparison
v-if="selectedModification" :before="selectedModification.before" :after="selectedModification.after"
      :facts="selectedFacts" :submission="selectedModification" />
    <el-descriptions v-if="disposition" :column="1" border class="mt-12px">
      <el-descriptions-item label="延续生效规则">{{ disposition }}</el-descriptions-item>
    </el-descriptions>
    <el-descriptions v-if="selectedFacts && isFiling(selectedFacts)" :column="2" border class="mt-12px">
      <el-descriptions-item v-for="field in filingSubmissionFields(selectedFacts, selectedSubmission)" :key="field.key" :label="field.label">{{ field.value || '—' }}</el-descriptions-item>
    </el-descriptions>
    <el-form v-else-if="selectedFacts" label-width="140px">
      <el-form-item v-if="selectedName" :label="selectedFacts.certificateType === 'DOMESTIC' ? '产品中文名称' : '产品名称备注'">{{ selectedName }}</el-form-item>
      <FactsFields v-model="selectedFacts" readonly approval-readonly :approval-operation="selectedSubmission.operation"/>
    </el-form>
    <el-table v-if="!isFiling(selectedFacts) || selectedFiles.length" :data="selectedFiles"><el-table-column label="材料类型"><template #default="{row}">{{certificateMaterialLabel(selectedFacts, row.fileKind)}}</template></el-table-column><el-table-column prop="originalName" label="提交文件"/><el-table-column prop="status" label="本次审批结果"><template #default="{row}">{{formatApplicationFileReview(row.status)}}</template></el-table-column></el-table></el-dialog>
 <ModifyDialog v-model="modifying" :request-id="sourceId" @saved="load"/>
 <UploadDialog v-model="editing" :request-id="sourceId" @saved="load"/>
 <RenewalDialog v-model="renewing" :certificate="renewalCertificate" :retry="renewalRetry" @saved="load"/>
 <ChangeDialog v-model="changing" :request-id="sourceId" @saved="load"/>
 </div>
</template>
<script setup lang="ts">
import ModifyDialog from '../modify/ModifyDialog.vue'
import AttributeComparison from '../modify/AttributeComparison.vue'
import {computed,onMounted,ref}from 'vue'
import {checkPermi} from '@/utils/permission'
import RenewalDialog from '../renewal/RenewalDialog.vue'
import type {DccRegistrationCertificateDetailVO} from '@/api/dcc/registrationCertificate'
import {withdrawCertificateAttributes,getMyRegistrationCertificateUploads,getMyRegistrationCertificateUpload,getRegistrationCertificateDetail}from '@/api/dcc/registrationCertificate'
import FactsFields from '../shared/FactsFields.vue'
import UploadDialog from './UploadDialog.vue'
import ChangeDialog from '../change/ChangeDialog.vue'
import { isFiling, certificateMaterialLabel, parseFacts, type CertificateFacts } from '../shared/facts'
import { filingSubmissionFields, renewalDisposition } from '../approval/fields'
const selectedSubmission = ref<any>()
import {formatRegistrationCertificateWorkflowStatus} from '../shared/state'
import {formatApplicationCertificateType,formatApplicationFileReview,formatApplicationSubmittedAt} from '../shared/applicationDisplay'
const modifying=ref(false),selectedModification=ref<any>()
const renewing=ref(false),renewalCertificate=ref<DccRegistrationCertificateDetailVO>()
const renewalRetry=ref<{ id: number | string; approvalDate: string; effectiveDate?: string; expiryDate: string;
  categoryChanged?: boolean; classification?: string; certificateNo?: string; originalName?: string; ceCertificatesJson?: string }>()
const requests=ref<any[]>([]),loading=ref(false),error=ref(''),editing=ref(false),changing=ref(false),sourceId=ref<number|string>(),showDetail=ref(false),selectedFacts=ref<CertificateFacts>(),selectedFiles=ref<any[]>([])
const disposition = computed(() => renewalDisposition(selectedFacts.value, selectedSubmission.value))
const parseApplicationContent=(text:string,label:string)=>{
 try{return JSON.parse(text)}catch(cause){
  console.error(`注册证申请${label}解析失败`,cause)
  throw new Error(`注册证申请${label}格式错误，无法读取，请联系注册部核对申请留档`)
 }
}
const summary=(row:any)=>parseApplicationContent(row.detailJson,'内容')
const selectedName = computed(() => {
 const name = (selectedSubmission.value?.draft?.productName ?? selectedSubmission.value?.productName)?.trim()
 return selectedFacts.value?.certificateType === 'DOMESTIC' || name !== selectedFacts.value?.productNameEn?.trim() ? name : ''
})
const applicationNames = (row: any) => {
 const frozen = summary(row)
 const facts = frozen.factsJson ? parseFacts(frozen.factsJson) : undefined
 const name = (frozen.draft?.productName ?? frozen.productName)?.trim()
 const english = facts?.certificateType !== 'DOMESTIC' ? facts?.productNameEn?.trim() : undefined
 return [...new Set([english, name].filter(Boolean))].join(' / ') || facts?.kpNumber || '—'
}
const canRetry = (row: any) => {
  const frozen = summary(row)
  return frozen.operation !== 'RENEWAL_CERTIFICATE' || !frozen.factsJson || !isFiling(parseFacts(frozen.factsJson))
}
const certificateTypeLabel=(row:any)=>{const detail=summary(row);return detail.factsJson?formatApplicationCertificateType(parseApplicationContent(detail.factsJson,'完整字段').certificateType):'历史申请（完整字段迁移前）'}
const load=async()=>{loading.value=true;error.value='';try{requests.value=await getMyRegistrationCertificateUploads()}catch(e){error.value=e instanceof Error?e.message:String(e)}finally{loading.value=false}}
const retry=async(row:any)=>{error.value='';try{const frozen=summary(row);sourceId.value=row.id;if(frozen.operation==='MODIFY_CERTIFICATE_ATTRIBUTES')modifying.value=true;else if(frozen.operation==='CHANGE_CERTIFICATE')changing.value=true;else if(frozen.operation==='UPLOAD_CERTIFICATE'&&frozen.draft)editing.value=true;else if(frozen.operation==='RENEWAL_CERTIFICATE'){if(!row.certificateId)throw new Error('续证申请缺少关联注册证，请联系注册部核对');const current=await getRegistrationCertificateDetail(row.certificateId);if(isFiling(parseFacts(current.factsJson)))throw new Error('备案凭证不办理延续');if(current.status!=='CURRENT')throw new Error('该注册证已不是当前有效证件，不能重新发起续证');if(!checkPermi(['dcc:registration-certificate:renewal:upload']))throw new Error('没有发起续证的权限');if(current.hasPendingRenewal)throw new Error('该注册证已有待审批或待生效的延续，请勿重复提交');if(frozen.currentVersionId != null && String(frozen.currentVersionId)!==String(current.versionId))throw new Error('原申请对应的证件已换版，请从现行版本重新办理')
renewalRetry.value={...frozen,id:row.id}
renewalCertificate.value=current;renewing.value=true}else throw new Error('该历史申请未保存可重提内容，请联系注册部核对')}catch(e){error.value=e instanceof Error?e.message:String(e)}}
const show=async(row:any)=>{try{const data=await getMyRegistrationCertificateUpload(row.id);const frozen=parseApplicationContent(data.request.detailJson,'内容');if(!frozen.factsJson)throw new Error('该历史申请未保存完整字段，请查看原审批归档');selectedModification.value=frozen.operation==='MODIFY_CERTIFICATE_ATTRIBUTES'?frozen:undefined;selectedSubmission.value=frozen;selectedFacts.value=parseFacts(frozen.factsJson);selectedFiles.value=data.files;showDetail.value=true}catch(e){error.value=e instanceof Error?e.message:String(e)}}
const withdraw=async(row:any)=>{try{const result=await useMessage().prompt('请填写撤回原因','撤回修改申请');if(!result.value?.trim())throw new Error('请填写撤回原因');await withdrawCertificateAttributes(row.id,result.value.trim());await load()}catch(e){if(e!=='cancel'&&e!=='close')error.value=e instanceof Error?e.message:String(e)}}
onMounted(load)
</script>
