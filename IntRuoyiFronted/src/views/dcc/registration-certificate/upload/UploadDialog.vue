<template>
  <el-dialog v-model="dialogVisible" class="certificate-creation-dialog" modal-class="certificate-creation-overlay" top="6vh" append-to-body destroy-on-close :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="false" :title="requestId ? '驳回申请修改重提' : '新建注册证'" width="980px" @closed="handleClosed">
    <template #header>
      <div class="certificate-creation-heading">
        <div class="certificate-creation-title"><h1>{{ requestId ? '驳回申请修改重提' : '新建注册证' }}</h1><span class="certificate-creation-badge">{{ facts.certificateType === 'DOMESTIC' ? '国内 · NMPA' : facts.certificateType === 'CE' ? 'CE · EU CE' : 'FDA · US FDA' }}</span></div>
        <button type="button" class="certificate-close" aria-label="关闭" :disabled="saving" @click="dialogVisible=false"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12"/></svg></button>
      </div>
      <div class="certificate-type-bar"><span class="certificate-type-label"><span class="required-mark">*</span>注册证类型</span>
        <div class="certificate-type-tabs" role="tablist" aria-label="注册证类型">
          <button type="button" role="tab" :disabled="saving || hydrating" :aria-selected="facts.certificateType === 'DOMESTIC'" :class="{ 'is-active': facts.certificateType === 'DOMESTIC' }" @click="facts.certificateType='DOMESTIC'"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z"/></svg><span>国内</span><small>NMPA</small></button>
          <button type="button" role="tab" :disabled="saving || hydrating" :aria-selected="facts.certificateType === 'CE'" :class="{ 'is-active': facts.certificateType === 'CE' }" @click="facts.certificateType='CE'"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M3.055 11H5a2 2 0 012 2v1a2 2 0 002 2 2 2 0 012 2v2.945M8 3.935V5.5A2.5 2.5 0 0010.5 8h.5a2 2 0 012 2 2 2 0 104 0 2 2 0 012-2h1.064M15 20.488V18a2 2 0 012-2h3.064M21 12a9 9 0 11-18 0 9 9 0 0118 0z"/></svg><span>CE</span><small>EU CE</small></button>
          <button type="button" role="tab" :disabled="saving || hydrating" :aria-selected="facts.certificateType === 'FDA'" :class="{ 'is-active': facts.certificateType === 'FDA' }" @click="facts.certificateType='FDA'"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M19 21V5a2 2 0 00-2-2H7a2 2 0 00-2 2v16m14 0h2m-2 0h-5m-9 0H3m2 0h5M9 7h1m-1 4h1m4-4h1m-1 4h1m-5 10v-5a1 1 0 011-1h2a1 1 0 011 1v5m-4 0h4"/></svg><span>FDA</span><small>US FDA</small></button>
        </div>
      </div>
    </template>
    <div v-loading="hydrating" class="registration-certificate-upload-body">
      <form novalidate @submit.prevent="submit">
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>产品与归属</h2><span class="certificate-section-subtitle">三类共用基础关联信息</span></div><span class="certificate-ownership-badge">{{ facts.ownProduct ? '瑛泰产品' : '其他产品' }}</span></div>
          <div class="certificate-field-grid columns-3">
            <div class="field-wrap"><label for="creation-ownership"><span class="required-mark">*</span>产品归属</label><select id="creation-ownership" v-model="facts.ownProduct" class="form-control"><option :value="true">瑛泰产品</option><option :value="false">其他</option></select></div>
            <div class="field-wrap"><label for="creation-company"><span class="required-mark">*</span>数据所属公司</label><el-select id="creation-company" v-model="companyId" filterable remote :remote-method="searchOwnerCompanies" :loading="companyLoading"><el-option v-for="item in companies" :key="item.id" :label="item.name" :value="item.id"/></el-select></div>
            <div class="field-wrap"><label for="creation-project">系统项目代码（选填）</label><el-select id="creation-project" v-model="projectCodeIds" multiple filterable remote clearable :remote-method="searchProjectCodes" :loading="projectLoading"><el-option v-for="item in projects" :key="item.id" :label="[item.projectCode,item.projectName].filter(Boolean).join(' - ')" :value="String(item.id)" :disabled="item.disabled"><span>{{ [item.projectCode,item.projectName].filter(Boolean).join(' - ') }}</span><small v-if="item.bindingMessage">（{{ item.bindingMessage }}）</small></el-option></el-select></div>
          </div>
          <div class="certificate-product-readout" :class="{ 'is-external': !facts.ownProduct }">
            <div class="certificate-product-name"><label for="creation-product-name"><span class="required-mark">*</span>产品中文名称</label><input id="creation-product-name" v-model="productName" placeholder="请输入证载产品中文名称" maxlength="255" class="form-control"/></div>
          </div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>主体与产品属性</h2><span class="certificate-section-subtitle">{{ facts.certificateType === 'DOMESTIC' ? '持证主体与生产模式' : facts.certificateType === 'CE' ? '英文名称、商品名及生产模式' : '英文名称、Product Code 与持证关系' }}</span></div></div>
          <CreationFactsFields v-model="facts" section="attributes"/>
          <div v-if="facts.certificateType !== 'FDA'" class="certificate-field-grid columns-2 certificate-production-row">
            <div class="field-wrap"><label><span class="required-mark">*</span>是否委托生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否委托生产"><button v-for="value in [true, false]" :key="String(value)" type="button" role="radio" :aria-checked="entrustedProduction === value" :class="{ 'is-selected': entrustedProduction === value }" @click="entrustedProduction=value;onProductionChange()"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
            <div class="field-wrap"><label><span class="required-mark">*</span>是否自行生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否自行生产"><button v-for="value in [true, false]" :key="String(value)" type="button" role="radio" :aria-checked="selfProduction === value" :class="{ 'is-selected': selfProduction === value }" @click="selfProduction=value"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
          </div>
          <div v-if="entrustedProduction && facts.certificateType !== 'FDA'" class="field-wrap certificate-entrusted-enterprise"><label for="creation-enterprise"><span class="required-mark">*</span>受托企业名称</label><el-select id="creation-enterprise" v-model="entrustedEnterpriseIds" multiple filterable remote :remote-method="searchEnterprises"><el-option v-for="item in enterprises" :key="item.id" :label="item.name" :value="item.id"/></el-select></div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ facts.certificateType === 'FDA' ? 'FDA 法规审批与登记信息' : '证件核心信息' }}</h2><span v-if="facts.certificateType !== 'FDA'" class="certificate-section-subtitle">{{ facts.certificateType === 'DOMESTIC' ? '注册证编号、状态与有效期' : '公告机构、有效期与版本修订记录' }}</span></div></div>
          <CreationFactsFields v-model="facts" section="certificate"/>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>上传材料</h2></div></div>
          <div :key="facts.certificateType" class="upload-material-grid" :class="{ 'is-fda': facts.certificateType === 'FDA' }">
            <template v-if="facts.certificateType === 'FDA'">
              <UploadMaterialSlot v-model="files" prototype @update:model-value="error=''" title="批准信函" required hint="选择文件" :error-message="primaryMaterialError"/>
              <div class="upload-category"><div class="upload-category__heading">产品描述文件</div><div class="upload-category__rows is-columns">
                <UploadMaterialSlot v-model="fdaSummaryFiles" prototype grouped stacked title="Summary" required hint="选择文件" :error-message="summaryMaterialError"/>
                <UploadMaterialSlot v-model="fdaLabelingFiles" prototype grouped stacked title="Labeling" required hint="选择文件" :error-message="labelingMaterialError"/>
                <UploadMaterialSlot v-model="fdaOtherFiles" prototype grouped stacked title="其他文件" hint="选择文件"/>
              </div></div>
            </template>
            <template v-else-if="facts.certificateType === 'CE'">
              <UploadMaterialSlot v-model="files" prototype @update:model-value="error=''" title="证书" required hint="选择文件" :error-message="primaryMaterialError"/>
              <UploadMaterialSlot v-model="ceProductProofFiles" prototype title="证书附件-产品证明信" hint="选择文件"/>
              <div class="upload-category"><div class="upload-category__heading">其他上传文件</div><div class="upload-category__rows is-columns">
                <UploadMaterialSlot v-model="ceDocFiles" prototype grouped stacked title="DoC（符合性声明）" hint="选择文件"/>
                <UploadMaterialSlot v-model="ceIfuFiles" prototype grouped stacked title="IFU（使用说明书）" hint="选择文件"/>
                <UploadMaterialSlot v-model="ceOtherFiles" prototype grouped stacked title="其他文件" hint="选择文件"/>
              </div></div>
            </template>
            <template v-else>
              <UploadMaterialSlot v-model="files" prototype @update:model-value="error=''" title="注册证" required hint="选择文件" :error-message="primaryMaterialError"/>
              <UploadMaterialSlot v-if="facts.certificateType === 'DOMESTIC'" v-model="attachments" prototype title="证件附件" hint="选择文件"/>
            </template>
          </div>
          <div v-if="retainedFiles.length" class="field-wrap certificate-retained-files"><label>原申请文件</label><div v-for="file in retainedFiles" :key="file.id"><el-checkbox v-model="file.retained">{{file.originalName}}（{{file.fileKind}}）</el-checkbox></div><small>勾选保留原文件；替换注册证时上传新文件即可。</small></div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>补充信息</h2></div></div><CreationFactsFields v-model="facts" section="supplement"/>
        </section>
        <el-alert v-if="error" :title="error" type="error" :closable="false"/>
      </form>
    </div>
    <template #footer>
      <div class="certificate-footer">
        <div class="certificate-completion" :class="{ 'is-complete': completion.completed === completion.total }"><span class="certificate-progress-dot"></span><span>必填项已完成</span><strong>{{completion.completed}} / {{completion.total}}</strong><div class="certificate-progress-track" role="progressbar" :aria-valuenow="completion.completed" :aria-valuemax="completion.total" aria-valuemin="0" aria-label="必填项完成进度"><span :style="{ width: `${completion.completed / completion.total * 100}%` }"></span></div><span class="certificate-progress-badge">{{ completion.completed === completion.total ? '可提交审批' : `还差 ${completion.total - completion.completed} 项` }}</span></div>
        <div class="certificate-footer-actions"><button type="button" class="certificate-button" :disabled="saving" @click="dialogVisible=false">取消</button><button type="button" class="certificate-button is-primary" :disabled="saving || hydrating || !!prefillError" @click="submit"><svg v-if="!saving" viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M5 13l4 4L19 7"/></svg>{{ saving ? '正在提交...' : '确认提交审批' }}</button></div>
      </div>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { UploadUserFile } from 'element-plus'
import { getMyRegistrationCertificateUpload, getUploadEntrustedEnterprises, getUploadOwnerCompanies, getUploadProjectCodes, submitRegistrationCertificateUpload,
 type DccRegistrationCertificateUploadCompanyRespVO, type DccRegistrationCertificateUploadEntrustedEnterpriseRespVO, type DccRegistrationCertificateUploadProjectCodeRespVO } from '@/api/dcc/registrationCertificate'
import { createSubmissionKey } from '../shared/submissionKey'
const submissionKey = createSubmissionKey('DCC-REG-CERT-UPLOAD')
import CreationFactsFields from './CreationFactsFields.vue'
import UploadMaterialSlot from '../shared/UploadMaterialSlot.vue'
import { emptyFacts, validateCreationFacts, requiredFactFieldsFor, requiresKpNumber } from '../shared/facts'
const props = defineProps<{modelValue:boolean;requestId?:number|string;handlingTaskId?:number|string;taskProject?:{id:string;projectCode:string;projectName:string}}>()
const emit = defineEmits<{'update:modelValue':[boolean]; saved:[]}>()
let submitted = false
const handleClosed = () => {
 const notifySaved = submitted
 submitted = false
 resetForm()
 if (notifySaved) emit('saved')
}
const dialogVisible=computed({get:()=>props.modelValue,set:(value:boolean)=>emit('update:modelValue',value)})
const retainedFiles=ref<Array<{id:number|string;fileKind:string;originalName:string;retained:boolean}>>([])
const facts=ref(emptyFacts()), productName=ref(''), companyId=ref<number|string>(), projectCodeIds=ref<Array<number|string>>([])
const entrustedProduction=ref<boolean>(),selfProduction=ref<boolean>(),entrustedEnterpriseIds=ref<Array<number|string>>([])
const companies=ref<DccRegistrationCertificateUploadCompanyRespVO[]>([]),projects=ref<DccRegistrationCertificateUploadProjectCodeRespVO[]>([]),enterprises=ref<DccRegistrationCertificateUploadEntrustedEnterpriseRespVO[]>([])
const companyLoading=ref(false), projectLoading=ref(false),saving=ref(false),error=ref('')
const hydrating=ref(false), prefillError=ref('')
const files=ref<UploadUserFile[]>([]),attachments=ref<UploadUserFile[]>([]),ceProductProofFiles=ref<UploadUserFile[]>([]),ceDocFiles=ref<UploadUserFile[]>([]),ceIfuFiles=ref<UploadUserFile[]>([]),ceOtherFiles=ref<UploadUserFile[]>([]),descriptions=ref<UploadUserFile[]>([]),fdaSummaryFiles=ref<UploadUserFile[]>([]),fdaLabelingFiles=ref<UploadUserFile[]>([]),fdaOtherFiles=ref<UploadUserFile[]>([])
const materialValidationAttempted=ref(false)
const primaryMaterialError=computed(()=>materialValidationAttempted.value&&!files.value.length&&!retainedFiles.value.some(f=>f.retained&&f.fileKind==='REGISTRATION_CERTIFICATE')?(facts.value.certificateType==='FDA'?'请上传 FDA 批准信函':'请上传正式注册证文件'):'')
const hasRetained=(kind:string)=>retainedFiles.value.some(f=>f.retained&&f.fileKind===kind)
const summaryMaterialError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='FDA'&&!fdaSummaryFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_SUMMARY')?'请上传Summary':'')
const labelingMaterialError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='FDA'&&!fdaLabelingFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_LABELING')?'请上传Labeling':'')

const completion = computed(() => {
 const present = (value: unknown) => value !== undefined && value !== null && (typeof value === 'string' ? !!value.trim() : true)
 const checks = [present(companyId.value), !!productName.value.trim(), ...requiredFactFieldsFor(facts.value.certificateType).map(field => present(facts.value[field]))]
 if (requiresKpNumber(facts.value)) checks.push(!!facts.value.kpNumber?.trim())
 if (facts.value.certificateType !== 'FDA') {
  const productionValid = entrustedProduction.value === true || selfProduction.value === true
  checks.push(present(entrustedProduction.value) && productionValid, present(selfProduction.value) && productionValid)
  if (entrustedProduction.value) checks.push(!!entrustedEnterpriseIds.value.length)
 }
 checks.push(!!files.value.length || retainedFiles.value.some(file => file.retained && file.fileKind === 'REGISTRATION_CERTIFICATE'))
 if (facts.value.certificateType === 'FDA') checks.push(!!fdaSummaryFiles.value.length || hasRetained('FDA_PRODUCT_DESCRIPTION_SUMMARY'), !!fdaLabelingFiles.value.length || hasRetained('FDA_PRODUCT_DESCRIPTION_LABELING'))
 return { completed: checks.filter(Boolean).length, total: checks.length }
})

const message=useMessage()
const searchOwnerCompanies=async(keyword='')=>{companyLoading.value=true;try{companies.value=await getUploadOwnerCompanies({keyword})}finally{companyLoading.value=false}}
let projectSearchVersion=0
const searchProjectCodes=async(keyword='')=>{
 const version=++projectSearchVersion
 projectLoading.value=true
 try{
  const found=await getUploadProjectCodes({keyword,sourceRequestId:props.requestId})
  if(version!==projectSearchVersion)return
  const incoming=new Set(found.map(p=>String(p.id)))
  const chosen=new Set(projectCodeIds.value.map(String))
  projects.value=[...found,...projects.value.filter(p=>chosen.has(String(p.id))&&!incoming.has(String(p.id)))]
 }finally{
  if(version===projectSearchVersion)projectLoading.value=false
 }
}
const searchEnterprises=async(keyword='')=>{enterprises.value=await getUploadEntrustedEnterprises({keyword})}
const onProductionChange=async()=>{if(!entrustedProduction.value) entrustedEnterpriseIds.value=[];else await searchEnterprises()}
const resetForm=()=>{submissionKey.clear();++projectSearchVersion;projects.value=[];projectLoading.value=false;materialValidationAttempted.value=false;retainedFiles.value=[];facts.value=emptyFacts();productName.value='';companyId.value=undefined;projectCodeIds.value=[];entrustedProduction.value=undefined;selfProduction.value=undefined;entrustedEnterpriseIds.value=[];files.value=[];attachments.value=[];ceProductProofFiles.value=[];ceDocFiles.value=[];ceIfuFiles.value=[];ceOtherFiles.value=[];descriptions.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaOtherFiles.value=[];error.value=''}
const appendFiles=(payload:FormData,key:string,list:UploadUserFile[])=>{for(const file of list){if(!file.raw)throw new Error('上传文件内容丢失，请重新选择');payload.append(key,file.raw)}}
const submit=async()=>{
 if(saving.value)return
 if(hydrating.value){error.value='申请内容正在加载，请等待加载完成后提交。';return}
 if(prefillError.value){error.value=prefillError.value;return}
 materialValidationAttempted.value=true
 error.value=''
 try{
  validateCreationFacts(facts.value)
  if(props.taskProject&&!projectCodeIds.value.some(id=>String(id)===String(props.taskProject!.id)))throw new Error('必须保留任务所属项目')
  if(productName.value.length>255)throw new Error('关联产品名称总长度不能超过255个字符')
  if(!companyId.value||!productName.value.trim())throw new Error('请填写数据所属公司和产品中文名称')
  if(facts.value.certificateType!=='FDA'&&(entrustedProduction.value===undefined||selfProduction.value===undefined||(!entrustedProduction.value&&!selfProduction.value)))throw new Error('请选择生产方式，两项不能同时为否')
  if(entrustedProduction.value&&!entrustedEnterpriseIds.value.length)throw new Error('委托生产为是时必须填写受托企业')
  if(primaryMaterialError.value)throw new Error(primaryMaterialError.value)
  if(facts.value.certificateType==='FDA'&&(!fdaSummaryFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_SUMMARY')))throw new Error('FDA产品描述文件缺少Summary')
  if(facts.value.certificateType==='FDA'&&(!fdaLabelingFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_LABELING')))throw new Error('FDA产品描述文件缺少Labeling')
  const payload=new FormData();if(props.handlingTaskId)payload.append('handlingTaskId',String(props.handlingTaskId));if(props.requestId){payload.append('sourceRequestId',String(props.requestId));retainedFiles.value.filter(f=>f.retained).forEach(f=>payload.append('retainedFileIds',String(f.id)))}payload.append('companyId',String(companyId.value));payload.append('productName',productName.value.trim());if(projectCodeIds.value.length)payload.append('projectCodeId',String(projectCodeIds.value[0]))
  facts.value.projectCodeIds=[...projectCodeIds.value];delete facts.value.projectProduct;delete facts.value.projectProducts;delete facts.value.projectCode
  payload.append('factsJson',JSON.stringify(facts.value));payload.append('classification',facts.value.classification)
  for(const field of ['certificateNo','firstObtainedDate','effectiveDate','expiryDate','remark'])if(facts.value[field])payload.append(field,facts.value[field])
  payload.append('entrustedProduction',String(facts.value.certificateType==='FDA'?false:entrustedProduction.value));payload.append('selfProduction',String(facts.value.certificateType==='FDA'?false:selfProduction.value))
  if(facts.value.certificateType!=='FDA')entrustedEnterpriseIds.value.forEach(id=>payload.append('entrustedEnterpriseIds',String(id)))
  appendFiles(payload,'file',files.value.slice(0,1));appendFiles(payload,'additionalPrimaryFiles',files.value.slice(1));appendFiles(payload,'attachments',attachments.value);if(facts.value.certificateType==='CE'){appendFiles(payload,'ceProductProofFiles',ceProductProofFiles.value);appendFiles(payload,'ceDocFiles',ceDocFiles.value);appendFiles(payload,'ceIfuFiles',ceIfuFiles.value);appendFiles(payload,'ceOtherFiles',ceOtherFiles.value)}if(facts.value.certificateType==='FDA'){appendFiles(payload,'fdaSummaryFiles',fdaSummaryFiles.value);appendFiles(payload,'fdaLabelingFiles',fdaLabelingFiles.value);appendFiles(payload,'fdaOtherFiles',fdaOtherFiles.value)}
  saving.value=true;await submitRegistrationCertificateUpload(payload,submissionKey.get());submissionKey.clear();message.success('已提交审批');submitted=true;dialogVisible.value=false
 }catch(e){error.value=e instanceof Error?e.message:String(e);message.error(error.value)}finally{saving.value=false}
}
watch(()=>facts.value.certificateType,(type,previous)=>{
 if(!previous||type===previous||props.requestId||hydrating.value)return
 materialValidationAttempted.value=false
 error.value=''
 const old=facts.value
 facts.value={certificateType:type,ownProduct:old.ownProduct,classification:old.classification,certificateHolder:old.certificateHolder,registrationLink:old.registrationLink,remark:old.remark,...(type==='FDA'?{}:{certificateStatus:'VALID'}),...(type==='CE'?{ceCertificates:[]}:{})}
 projectCodeIds.value=[];productName.value=''
 entrustedProduction.value=undefined;selfProduction.value=undefined;entrustedEnterpriseIds.value=[];files.value=[];attachments.value=[];ceProductProofFiles.value=[];ceDocFiles.value=[];ceIfuFiles.value=[];ceOtherFiles.value=[];descriptions.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaOtherFiles.value=[]
})

watch(()=>props.modelValue,async visible=>{if(!visible)return;resetForm();prefillError.value='';hydrating.value=true;try{await searchOwnerCompanies();if(props.taskProject){facts.value.ownProduct=true;projectCodeIds.value=[String(props.taskProject.id)];projects.value=[props.taskProject]}else await searchProjectCodes();if(props.requestId){
 const result=await getMyRegistrationCertificateUpload(props.requestId);let frozen;try{frozen=JSON.parse(result.request.detailJson)}catch(cause){console.error('注册证重提内容解析失败',{errorType:cause instanceof Error?cause.name:typeof cause});throw new Error('原申请内容格式有误，无法重提，请联系管理员核对。')}const draft=frozen.draft
 if(!draft||!frozen.factsJson)throw new Error('该申请未保留完整提交内容，不能自动回填，请联系注册部核对')
 try{facts.value=JSON.parse(frozen.factsJson)}catch(cause){console.error('注册证重提事实解析失败',{errorType:cause instanceof Error?cause.name:typeof cause});throw new Error('原申请注册证信息格式有误，无法重提，请联系管理员核对。')};
 if(facts.value.certificateType==='DOMESTIC')delete facts.value.approvalDate
 productName.value=draft.productName;companyId.value=draft.ownerCompanyId;projectCodeIds.value=[...new Set([...(facts.value.projectCodeIds??[]),...(facts.value.projectProducts??[]).map(p=>p.projectCodeId)].map(String))]
 if(projectCodeIds.value.length){
  const selected=await getUploadProjectCodes({ids:projectCodeIds.value,sourceRequestId:props.requestId})
  const selectedIds=new Set(selected.map(project=>String(project.id)))
  if(projectCodeIds.value.some(id=>!selectedIds.has(String(id))))throw new Error('原申请项目资料不完整，请联系注册部核对')
  projects.value=[...selected,...projects.value.filter(project=>!selectedIds.has(String(project.id)))]
 }
 if(!companies.value.some(c=>String(c.id)===String(companyId.value)))companies.value.push({id:companyId.value!,name:frozen.ownerCompanyName})
 entrustedProduction.value=draft.entrustedProduction;selfProduction.value=draft.selfProduction;entrustedEnterpriseIds.value=draft.entrustedEnterpriseIds??[]
 if(entrustedProduction.value)await searchEnterprises()
 retainedFiles.value=result.files.map(file=>({...file,retained:true}))
}}catch(e){error.value=e instanceof Error?e.message:String(e);if(props.requestId)prefillError.value=error.value}finally{await nextTick();hydrating.value=false}})
</script>
<style src="./creationForm.css"></style>
