<template>
  <el-dialog v-model="visible" title="修改注册证属性" width="860px" :close-on-click-modal="!saving" :show-close="!saving" destroy-on-close>
    <div v-loading="loading">
      <el-alert title="提交后由注册部经理审批，通过后生效。产品中文名称保持不变。" type="info" :closable="false" />
      <el-form v-if="detail" label-width="130px" class="mt-16px">
        <el-form-item label="数据所属公司" required>
          <el-select v-model="companyId" filterable remote :remote-method="searchCompanies" class="w-full">
            <el-option v-for="item in companies" :key="item.id" :value="String(item.id)" :label="item.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品归属" required><el-radio-group v-model="ownProduct"><el-radio :value="true">瑛泰产品</el-radio><el-radio :value="false">其他产品</el-radio></el-radio-group></el-form-item>
        <el-form-item v-if="ownProduct" label="系统项目代码" required>
          <el-select v-model="projectIds" multiple filterable remote :remote-method="searchProjects" class="w-full">
            <el-option v-for="item in projects" :key="item.id" :value="String(item.id)" :label="[item.projectCode,item.projectName].filter(Boolean).join(' - ')" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="实际项目代码" required><el-input v-model="projectCode" maxlength="128" /></el-form-item>
        <el-form-item label="修改原因" required><el-input v-model="reason" type="textarea" maxlength="1024" show-word-limit /></el-form-item>
        <AttributeComparison :before="before" :after="after" />
      </el-form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-16px" />
      <el-alert v-if="productError" :title="productError" type="error" :closable="false" class="mt-16px" />
    </div>
    <template #footer><el-button :disabled="saving" @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" :disabled="loading || resolving || !detail || !!productError" @click="submit">提交经理审批</el-button></template>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getRegistrationCertificateDetail, getMyRegistrationCertificateUpload, getAttributeCompanies, getAttributeProjects, getAttributeProjectProduct, submitCertificateAttributes, type DccRegistrationCertificateDetailVO, type DccRegistrationCertificateProjectProduct } from '@/api/dcc/registrationCertificate'
import { parseFacts } from '../shared/facts'
import { createSubmissionKey } from '../shared/submissionKey'
import AttributeComparison from './AttributeComparison.vue'
const props=defineProps<{modelValue:boolean;certificateId?:number|string;requestId?:number|string}>()
const emit=defineEmits<{ 'update:modelValue':[boolean];saved:[] }>()
const visible=computed({get:()=>props.modelValue,set:(value)=>emit('update:modelValue',value)})
const loading=ref(false),saving=ref(false),resolving=ref(false),error=ref(''),productError=ref('')
const detail=ref<DccRegistrationCertificateDetailVO>(),companyId=ref(''),ownProduct=ref(true),projectIds=ref<string[]>([]),projectCode=ref(''),reason=ref('')
const companies=ref<any[]>([]),projects=ref<any[]>([]),products=ref<DccRegistrationCertificateProjectProduct[]>([]),before=ref<any>()
const submissionKey=createSubmissionKey('DCC-REG-CERT-MODIFY')
const after=computed(()=>({ownerCompanyName:companies.value.find(c=>String(c.id)===companyId.value)?.name,ownProduct:ownProduct.value,projectCodeIds:ownProduct.value?projectIds.value:[],projectCode:ownProduct.value?undefined:projectCode.value,products:ownProduct.value?products.value:[],projectLabels:projects.value.filter(p=>projectIds.value.includes(String(p.id))).map(p=>p.projectCode).join('、')}))
const searchCompanies=async(keyword='')=>{try{const rows=await getAttributeCompanies(keyword);companies.value=[...new Map([...companies.value.filter(c=>String(c.id)===companyId.value),...rows].map(c=>[String(c.id),c])).values()]}catch(e){error.value=String(e)}}
const searchProjects=async(keyword='')=>{try{const rows=await getAttributeProjects({keyword});projects.value=[...new Map([...projects.value.filter(p=>projectIds.value.includes(String(p.id))),...rows].map(p=>[String(p.id),p])).values()]}catch(e){error.value=String(e)}}
let generation=0,productGeneration=0
watch([projectIds,ownProduct],async()=>{
 const run=++productGeneration;productError.value='';products.value=[];resolving.value=true
 try{if(!ownProduct.value)return;const rows=await Promise.all(projectIds.value.map(getAttributeProjectProduct));if(run!==productGeneration)return;if(new Set(rows.map(p=>String(p.productCatalogId))).size!==rows.length)throw new Error('多个项目指向同一产品，请仅保留一个项目');products.value=rows}
 catch(e){if(run===productGeneration)productError.value=e instanceof Error?e.message:String(e)}finally{if(run===productGeneration)resolving.value=false}
})
watch(()=>props.modelValue,async(show)=>{
 const run=++generation;if(!show)return;loading.value=true;error.value='';detail.value=undefined;submissionKey.clear();reason.value=''
 try{
  const source=props.requestId?await getMyRegistrationCertificateUpload(props.requestId):undefined
  const frozen=source?JSON.parse(source.request.detailJson):undefined
  if(source&&(source.request.status!=='REJECTED'||frozen.operation!=='MODIFY_CERTIFICATE_ATTRIBUTES'))throw new Error('该申请不能重提')
  const id=source?.request.certificateId??props.certificateId;if(!id)throw new Error('未选择注册证')
  const current=await getRegistrationCertificateDetail(id);if(run!==generation)return
  if(current.status!=='CURRENT'||current.hasPendingChange||current.hasPendingRenewal)throw new Error('仅可修改没有待审批或待生效事项的现行注册证')
  const facts=parseFacts(current.factsJson)
  before.value={ownerCompanyName:current.ownerCompanyName,ownProduct:facts.ownProduct,projectCodeIds:facts.projectCodeIds??[],projectCode:facts.projectCode,products:facts.projectProducts??(facts.projectProduct?[facts.projectProduct]:[])}
  companyId.value=String(frozen?.input.ownerCompanyId??current.ownerCompanyId);ownProduct.value=frozen?.input.ownProduct??facts.ownProduct
  projectIds.value=(frozen?.input.projectCodeIds??facts.projectCodeIds??(facts.projectProduct?[facts.projectProduct.projectCodeId]:[])).map(String)
  projectCode.value=frozen?.input.projectCode??facts.projectCode??'';reason.value=frozen?.input.reason??''
  companies.value=[{id:current.ownerCompanyId,name:current.ownerCompanyName}];projects.value=[]
  await searchCompanies();await searchProjects()
  const allIds=[...new Set([...projectIds.value,...before.value.projectCodeIds.map(String)])]
  if(allIds.length){const selected=await getAttributeProjects({ids:allIds.join(',')});projects.value=[...new Map([...projects.value,...selected].map(p=>[String(p.id),p])).values()];before.value.projectLabels=selected.filter((p:any)=>before.value.projectCodeIds.map(String).includes(String(p.id))).map((p:any)=>p.projectCode).join('、')}
  if(run===generation)detail.value=current
 }catch(e){if(run===generation)error.value=e instanceof Error?e.message:String(e)}finally{if(run===generation)loading.value=false}
})
const submit=async()=>{
 error.value='';if(!detail.value)return
 try{
  if(!companyId.value||!reason.value.trim()||(ownProduct.value?!projectIds.value.length:!projectCode.value.trim()))throw new Error('请填写公司、项目代码和修改原因')
  saving.value=true
  await submitCertificateAttributes(detail.value.certificateId,{expectedRowVersion:detail.value.rowVersion,ownerCompanyId:companyId.value,ownProduct:ownProduct.value,projectCodeIds:ownProduct.value?projectIds.value:[],projectCode:ownProduct.value?undefined:projectCode.value.trim(),reason:reason.value.trim(),sourceRequestId:props.requestId},submissionKey.get())
  submissionKey.clear()
  useMessage().success('已提交注册部经理审批');visible.value=false;emit('saved')
 }catch(e){error.value=e instanceof Error?e.message:String(e)}finally{saving.value=false}
}
</script>
