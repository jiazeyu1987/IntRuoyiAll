<template>
  <el-dialog v-model="dialogVisible" data-testid="registration-certificate-upload-dialog" class="certificate-creation-dialog" modal-class="certificate-creation-overlay" top="6vh" append-to-body destroy-on-close :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="false" :title="requestId ? '驳回申请修改重提' : '新建注册证'" width="980px" @closed="handleClosed">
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
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>产品与归属</h2><span class="certificate-section-subtitle">填写所属公司和系统项目代码</span></div><span class="certificate-ownership-badge">{{ facts.ownProduct ? '瑛泰产品' : '其他产品' }}</span></div>
          <div class="certificate-field-grid columns-3">
            <div class="field-wrap"><label for="creation-ownership"><span class="required-mark">*</span>产品归属</label><select id="creation-ownership" v-model="facts.ownProduct" class="form-control"><option :value="true">瑛泰产品</option><option :value="false">其他</option></select></div>
            <div class="field-wrap"><label for="creation-company"><span class="required-mark">*</span>数据所属公司</label><el-select id="creation-company" data-testid="registration-certificate-upload-owner-company" v-model="companyId" filterable remote :remote-method="searchOwnerCompanies" :loading="companyLoading"><el-option v-for="item in companies" :key="item.id" :label="item.name" :value="item.id"/></el-select></div>
            <div class="field-wrap"><label for="creation-project"><span class="required-mark">*</span>系统项目代码</label><el-select id="creation-project" ref="projectSelect" v-model="projectCodeIds" aria-required="true" multiple filterable remote clearable :remote-method="searchProjectCodes" :loading="projectLoading"><el-option v-for="item in projects" :key="item.id" :label="[item.projectCode,item.projectName].filter(Boolean).join(' - ')" :value="String(item.id)" ><span>{{ [item.projectCode,item.projectName].filter(Boolean).join(' - ') }}</span></el-option></el-select></div>
          </div>
          <div class="certificate-product-readout" :class="{ 'is-external': !facts.ownProduct }">
            <div v-if="facts.certificateType !== 'DOMESTIC'" class="certificate-product-name"><label for="creation-product-name-en"><span v-if="facts.certificateType === 'CE'" class="required-mark">*</span>产品英文名称</label><input id="creation-product-name-en" :aria-required="facts.certificateType === 'CE'" v-model="facts.productNameEn" placeholder="请输入证载产品英文名称" maxlength="4096" class="form-control" /></div>
            <div class="certificate-product-name"><label for="creation-product-name"><span class="required-mark">*</span>{{ facts.certificateType === 'DOMESTIC' ? '产品中文名称' : '产品名称备注' }}</label><input id="creation-product-name" v-model="productName" :placeholder="facts.certificateType === 'DOMESTIC' ? '请输入证载产品中文名称' : '请输入产品名称备注'" maxlength="255" class="form-control"/></div>
          </div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '产品分类与生产方式' : '主体与产品属性' }}</h2><span v-if="!filing" class="certificate-section-subtitle">{{ facts.certificateType === 'DOMESTIC' ? '持证主体与生产模式' : facts.certificateType === 'CE' ? '英文名称、商品名及生产模式' : '英文名称、Product Code 与持证关系' }}</span></div></div>
          <CreationFactsFields v-model="facts" section="attributes"/>
          <div v-if="facts.certificateType !== 'FDA'" class="certificate-field-grid columns-2 certificate-production-row">
            <div class="field-wrap"><label><span class="required-mark">*</span>是否委托生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否委托生产"><button v-for="value in [true, false]" :key="String(value)" type="button" role="radio" :aria-checked="entrustedProduction === value" :class="{ 'is-selected': entrustedProduction === value }" @click="entrustedProduction=value;onProductionChange()"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
            <div class="field-wrap"><label><span class="required-mark">*</span>是否自行生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否自行生产"><button v-for="value in [true, false]" :key="String(value)" type="button" role="radio" :aria-checked="selfProduction === value" :class="{ 'is-selected': selfProduction === value }" @click="selfProduction=value"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
          </div>
          <div v-if="entrustedProduction && facts.certificateType !== 'FDA'" class="field-wrap certificate-entrusted-enterprise"><label for="creation-enterprise"><span class="required-mark">*</span>受托企业名称</label><el-select id="creation-enterprise" v-model="entrustedEnterpriseIds" multiple filterable remote :remote-method="searchEnterprises"><el-option v-for="item in enterprises" :key="item.id" :label="item.name" :value="item.id"/></el-select></div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '备案凭证信息' : facts.certificateType === 'FDA' ? 'FDA 法规审批与登记信息' : '证件核心信息' }}</h2><span v-if="!filing && facts.certificateType !== 'FDA'" class="certificate-section-subtitle">{{ facts.certificateType === 'DOMESTIC' ? '注册证编号、状态与有效期' : '公告机构、有效期与版本修订记录' }}</span></div></div>
          <CreationFactsFields v-model="facts" section="certificate"/>
        </section>
        <section v-if="!filing" class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>上传材料</h2></div></div>
          <div :key="facts.certificateType" class="upload-material-grid" :class="{ 'is-fda': facts.certificateType === 'FDA' }">
            <template v-if="facts.certificateType === 'FDA'">
              <UploadMaterialSlot v-model="files" prototype :title="is510k(facts) ? 'Substantially Equivalent (SE) Letter' : '批准信函'" required hint="选择文件" :error-message="primaryMaterialError"/>
              <div class="upload-category"><div class="upload-category__heading">产品描述文件 <span class="upload-category__hint">支持多选或拖拽</span></div><div class="upload-category__rows">
                <UploadMaterialSlot v-model="fdaSummaryFiles" prototype grouped :title="is510k(facts) ? '510(k) Summary' : 'Summary'" required hint="选择文件" :error-message="summaryMaterialError"/>
                <UploadMaterialSlot v-if="is510k(facts)" v-model="fdaIndicationsFiles" prototype grouped title="Indications for Use" required hint="选择文件" :error-message="indicationsMaterialError"/>
                <UploadMaterialSlot v-else v-model="fdaLabelingFiles" prototype grouped title="Labeling" required hint="选择文件" :error-message="labelingMaterialError"/>
                <UploadMaterialSlot v-model="fdaOtherFiles" prototype grouped title="其他文件" hint="选择文件"/>
              </div></div>
            </template>
            <template v-else-if="facts.certificateType === 'CE'">
              <UploadMaterialSlot v-model="files" prototype title="证书" required hint="选择文件" :error-message="primaryMaterialError"/>
              <OptionalCeMaterials v-model:doc="ceDocFiles" v-model:ifu="ceIfuFiles" v-model:other="ceOtherFiles">
                <UploadMaterialSlot v-model="ceProductListProofFiles" grouped title="产品清单证明信" hint="选传，支持多个文件"/>
              </OptionalCeMaterials>

            </template>
            <template v-else>
              <UploadMaterialSlot v-model="files" prototype title="注册证" required hint="选择文件" :error-message="primaryMaterialError"/>
              <div class="upload-category">
                <div class="upload-category__heading">补充材料 <span class="upload-category__hint">支持多选或拖拽</span></div>
                <div class="upload-category__rows">
                  <UploadMaterialSlot grouped v-model="domesticModelFiles" title="型号规格表"/>
                  <UploadMaterialSlot grouped v-model="domesticTechnicalFiles" title="技术要求" required :error-message="domesticTechnicalError"/>
                  <UploadMaterialSlot grouped v-model="domesticInstructionFiles" title="说明书" required :error-message="domesticInstructionError"/>
                  <UploadMaterialSlot grouped v-model="domesticOtherFiles" title="其他"/>
                </div>
              </div>
            </template>
          </div>
          <div v-if="retainedFiles.length" class="field-wrap certificate-retained-files"><label>原申请文件</label><div v-for="file in retainedFiles" :key="file.id"><el-checkbox v-model="file.retained">{{file.originalName}}（{{certificateMaterialLabel(facts, file.fileKind)}}）</el-checkbox></div><small>勾选保留原文件；替换注册证时上传新文件即可。</small></div>
        </section>
        <section v-if="!filing" class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>补充信息</h2></div></div><CreationFactsFields v-model="facts" section="supplement"/>
        </section>
        <el-alert v-if="error" :title="error" type="error" :closable="false"/>
      </form>
    </div>
    <template #footer>
      <div class="certificate-footer">
        <div class="certificate-completion" :class="{ 'is-complete': readyForApproval }"><span class="certificate-progress-dot"></span><span>必填项进度</span><strong>{{completion.completed}} / {{completion.total}}</strong><div class="certificate-progress-track" role="progressbar" :aria-valuenow="completion.completed" :aria-valuemax="completion.total" aria-valuemin="0" aria-label="必填项完成进度"><span :style="{ width: `${completion.completed / completion.total * 100}%` }"></span></div><span class="certificate-progress-badge">{{ completionHint }}</span></div>
        <div class="certificate-footer-actions"><button type="button" class="certificate-button" :disabled="saving" @click="dialogVisible=false">取消</button><button type="button" class="certificate-button is-primary" :disabled="saving || hydrating || projectLoading || !!prefillError" @click="submit"><svg v-if="!saving" viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M5 13l4 4L19 7"/></svg>{{ saving ? '正在提交...' : '确认提交审批' }}</button></div>
      </div>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { UploadUserFile } from 'element-plus'
import { getMyRegistrationCertificateUpload, getUploadEntrustedEnterprises, getUploadOwnerCompanies, getUploadProjectCodes, submitRegistrationCertificateUpload,
 type DccRegistrationCertificateUploadCompanyRespVO, type DccRegistrationCertificateUploadEntrustedEnterpriseRespVO, type DccRegistrationCertificateUploadProjectCodeRespVO } from '@/api/dcc/registrationCertificate'
import { systemProjectIds } from '../shared/systemProjects'
import { createSubmissionKey } from '../shared/submissionKey'
const submissionKey = createSubmissionKey('DCC-REG-CERT-UPLOAD')
import CreationFactsFields from './CreationFactsFields.vue'
import UploadMaterialSlot from '../shared/UploadMaterialSlot.vue'
import OptionalCeMaterials from '../shared/OptionalCeMaterials.vue'
import { ceBodyCodes, hasCeCertificateRows, certificateMaterialLabel, isFiling, filingFacts, emptyFacts, parseFacts, validateCreationFacts, dateOrderError, requiredFactFieldsFor, requiresKpNumber, is510k, type CertificateFacts } from '../shared/facts'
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
// 原申请的勾选只在相同证件、相同 FDA 材料规则下生效，切回时保留原选择。
const materialScope = (facts: CertificateFacts) =>
  facts.certificateType === 'FDA' ? (is510k(facts) ? '510K' : facts.submissionType) : facts.certificateType
let originalMaterials: { scope: string; files: typeof retainedFiles.value } | undefined
const restoreRetainedFiles = () => {
 if (originalMaterials) retainedFiles.value = originalMaterials.scope === materialScope(facts.value) ? originalMaterials.files : []
}
const projectSelect = ref<{ focus: () => void }>()
const facts=ref(emptyFacts()), productName=ref(''), companyId=ref<number|string>(), projectCodeIds=ref<Array<number|string>>([])
const filing = computed(() => isFiling(facts.value))
const entrustedProduction=ref<boolean>(),selfProduction=ref<boolean>(),entrustedEnterpriseIds=ref<Array<number|string>>([])
const companies=ref<DccRegistrationCertificateUploadCompanyRespVO[]>([]),projects=ref<DccRegistrationCertificateUploadProjectCodeRespVO[]>([]),enterprises=ref<DccRegistrationCertificateUploadEntrustedEnterpriseRespVO[]>([])
const companyLoading=ref(false), projectLoading=ref(false),saving=ref(false),error=ref('')
const hydrating=ref(false), prefillError=ref('')
const originalTaskProjectId = ref<string>()
const taskProjectId = computed(() => props.taskProject?.id ?? originalTaskProjectId.value)
const files=ref<UploadUserFile[]>([]),attachments=ref<UploadUserFile[]>([]),ceProductListProofFiles=ref<UploadUserFile[]>([]),ceProductProofFiles=ref<UploadUserFile[]>([]),ceDocFiles=ref<UploadUserFile[]>([]),ceIfuFiles=ref<UploadUserFile[]>([]),ceOtherFiles=ref<UploadUserFile[]>([]),descriptions=ref<UploadUserFile[]>([]),fdaSummaryFiles=ref<UploadUserFile[]>([]),fdaLabelingFiles=ref<UploadUserFile[]>([]),fdaOtherFiles=ref<UploadUserFile[]>([])
const domesticModelFiles=ref<UploadUserFile[]>([]),domesticTechnicalFiles=ref<UploadUserFile[]>([]),domesticInstructionFiles=ref<UploadUserFile[]>([]),domesticOtherFiles=ref<UploadUserFile[]>([]),fdaIndicationsFiles=ref<UploadUserFile[]>([])
const materialValidationAttempted=ref(false)
const primaryMaterialError=computed(()=>materialValidationAttempted.value&&!files.value.length&&!retainedFiles.value.some(f=>f.retained&&f.fileKind==='REGISTRATION_CERTIFICATE')?(facts.value.certificateType==='FDA'?'请上传 FDA 批准信函':'请上传正式注册证文件'):'')
const hasRetained=(kind:string)=>retainedFiles.value.some(f=>f.retained&&f.fileKind===kind)
const summaryMaterialError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='FDA'&&!fdaSummaryFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_SUMMARY')?'请上传Summary':'')
const labelingMaterialError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='FDA'&&!fdaLabelingFiles.value.length&&!hasRetained('FDA_PRODUCT_DESCRIPTION_LABELING')?'请上传Labeling':'')

const domesticTechnicalError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='DOMESTIC'&&!domesticTechnicalFiles.value.length&&!hasRetained('DOMESTIC_TECHNICAL_REQUIREMENTS')?'请上传技术要求':'')
const domesticInstructionError=computed(()=>materialValidationAttempted.value&&facts.value.certificateType==='DOMESTIC'&&!domesticInstructionFiles.value.length&&!hasRetained('DOMESTIC_INSTRUCTIONS')?'请上传说明书':'')
const indicationsMaterialError=computed(()=>materialValidationAttempted.value&&is510k(facts.value)&&!fdaIndicationsFiles.value.length&&!hasRetained('FDA_INDICATIONS_FOR_USE')?'请上传Indications for Use':'')
const missingMaterial = computed(() => {
  if (filing.value) return ''
  const missing = primaryMaterialError.value || domesticTechnicalError.value ||
    domesticInstructionError.value || indicationsMaterialError.value
  if (missing) return missing
  if (summaryMaterialError.value) return 'FDA产品描述文件缺少Summary'
  if (!is510k(facts.value) && labelingMaterialError.value) return 'FDA产品描述文件缺少Labeling'
  return ''
})
// 仅同步当前缺件提示，保留其他字段和服务端的报错。
watch(missingMaterial, (message, previous) => {
  if (previous && error.value === previous) error.value = message
})
const hasSelectedProjects = computed(() =>
 projectCodeIds.value.length > 0 && projectCodeIds.value.every(id => id != null && !!String(id).trim())
)
const completion = computed(() => {
 const present = (value: unknown) => value !== undefined && value !== null && (typeof value === 'string' ? !!value.trim() : true)
 const checks = [present(facts.value.certificateType), present(facts.value.ownProduct), present(companyId.value), hasSelectedProjects.value, !!productName.value.trim(), ...requiredFactFieldsFor(facts.value.certificateType, facts.value.classification).map(field => present(facts.value[field]))]
 if (facts.value.certificateType === 'CE') {
  const rows = facts.value.ceCertificates ?? []
  checks.push(present(facts.value.productNameEn), ceBodyCodes.includes(facts.value.notifiedBodyCode))
  checks.push(hasCeCertificateRows(facts.value) && rows.every(row => present(row.revision) && present(row.certificateNo)))
 }
 if (requiresKpNumber(facts.value)) checks.push(!!facts.value.kpNumber?.trim())
 if (facts.value.certificateType !== 'FDA') {
  checks.push(present(entrustedProduction.value), present(selfProduction.value))
  if (entrustedProduction.value) checks.push(!!entrustedEnterpriseIds.value.length)
 }
 if (!filing.value) checks.push(!!files.value.length || retainedFiles.value.some(file => file.retained && file.fileKind === 'REGISTRATION_CERTIFICATE'))
 if (facts.value.certificateType === 'FDA') checks.push(!!fdaSummaryFiles.value.length || hasRetained('FDA_PRODUCT_DESCRIPTION_SUMMARY'), is510k(facts.value) ? !!fdaIndicationsFiles.value.length || hasRetained('FDA_INDICATIONS_FOR_USE') : !!fdaLabelingFiles.value.length || hasRetained('FDA_PRODUCT_DESCRIPTION_LABELING'))
 if(facts.value.certificateType==='FDA'&&facts.value.submissionType!=='EXEMPT')checks.push(present(facts.value.approvalLetterStatus))
 if(facts.value.certificateType==='FDA'&&facts.value.customerHeld===true)checks.push(present(facts.value.customerName),present(facts.value.certificateHolder))
 if(!filing.value&&facts.value.certificateType==='DOMESTIC')checks.push(!!domesticTechnicalFiles.value.length||hasRetained('DOMESTIC_TECHNICAL_REQUIREMENTS'),!!domesticInstructionFiles.value.length||hasRetained('DOMESTIC_INSTRUCTIONS'))
 return { completed: checks.filter(Boolean).length, total: checks.length }
})

const invalidDates = computed(() => dateOrderError(facts.value, true))
const readyForApproval = computed(() => !projectLoading.value && completion.value.completed === completion.value.total && !invalidDates.value && !error.value && !prefillError.value && !hydrating.value)
const completionHint = computed(() => {
  if (hydrating.value) return '正在加载'
  const left = completion.value.total - completion.value.completed
  if (left) return `还差 ${left} 项`
  if (invalidDates.value) return '请核对日期'
  return readyForApproval.value ? '可提交审批' : '请核对提示'
})

const message=useMessage()
let generation = 0
const searchOwnerCompanies = async (keyword = '') => {
 const current = generation
 companyLoading.value = true
 try {
  const found = await getUploadOwnerCompanies({ keyword })
  if (current === generation) companies.value = found
 } finally {
  if (current === generation) companyLoading.value = false
 }
}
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
const revalidateProjects = async (restoring = false) => {
 const version = ++projectSearchVersion
 projectLoading.value = true
 try {
  const rows = restoring ? [...projects.value] : await getUploadProjectCodes({ sourceRequestId: props.requestId })
  if (restoring) {
   // 重提时保留初次查询的候选。未命中的原项目须按 ID 重新鉴权，不能从产品快照拼出名称。
   const listed = new Set(rows.map(row => String(row.id)))
   const missing = projectCodeIds.value.filter(id => !listed.has(String(id)))
   // selectedProjectCandidates 每次最多校验 100 个项目。
   for (let i = 0; i < missing.length; i += 100) {
    const selected = await getUploadProjectCodes({ sourceRequestId: props.requestId, ids: missing.slice(i, i + 100) })
    if (version !== projectSearchVersion) return
    rows.unshift(...selected)
   }
  }
  if (version !== projectSearchVersion) return
  const available = new Set(rows.map(item => String(item.id)))
  if (props.taskProject && !available.has(String(props.taskProject.id))) {
   rows.unshift(props.taskProject)
   available.add(String(props.taskProject.id))
  }
  projects.value = rows
  const kept = projectCodeIds.value.filter(id => available.has(String(id)))
  if (kept.length !== projectCodeIds.value.length) {
   projectCodeIds.value = kept
   error.value = localValidationError.value = '原项目已失效或无权选择，请重新选择系统项目代码'
  }
 } catch (cause) {
  if (version !== projectSearchVersion) return
  // 驳回重提时，首轮已授权的可选项目仍可用于重新选择。
  if (!restoring) projects.value = []
  projectCodeIds.value = []
  const reason = cause instanceof Error ? cause.message : String(cause)
  error.value = localValidationError.value = '系统项目代码核验失败，请重新选择。' + reason
 } finally {
  if (version === projectSearchVersion) projectLoading.value = false
 }
}
watch(companyId, (value, previous) => {
 if (!hydrating.value && dialogVisible.value && value !== previous && (previous != null || projectCodeIds.value.length)) {
  void revalidateProjects()
 }
})
const searchEnterprises = async (keyword = '') => {
 const current = generation
 const found = await getUploadEntrustedEnterprises({ keyword })
 if (current === generation) enterprises.value = found
}
const onProductionChange=async()=>{if(!entrustedProduction.value) entrustedEnterpriseIds.value=[];else await searchEnterprises()}
const resetForm=()=>{submissionKey.clear();originalMaterials=undefined;companies.value=[];enterprises.value=[];companyLoading.value=false;originalTaskProjectId.value=undefined;++projectSearchVersion;projects.value=[];projectLoading.value=false;materialValidationAttempted.value=false;retainedFiles.value=[];facts.value=emptyFacts();productName.value='';companyId.value=undefined;projectCodeIds.value=[];entrustedProduction.value=undefined;selfProduction.value=undefined;entrustedEnterpriseIds.value=[];files.value=[];attachments.value=[];ceProductListProofFiles.value=[];ceProductProofFiles.value=[];ceDocFiles.value=[];ceIfuFiles.value=[];ceOtherFiles.value=[];descriptions.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaOtherFiles.value=[];fdaIndicationsFiles.value=[];domesticModelFiles.value=[];domesticTechnicalFiles.value=[];domesticInstructionFiles.value=[];domesticOtherFiles.value=[];error.value=''}
const appendFiles=(payload:FormData,key:string,list:UploadUserFile[])=>{for(const file of list){if(!file.raw)throw new Error('上传文件内容丢失，请重新选择');payload.append(key,file.raw)}}
// A corrected field clears a local form error only. Errors from approval submission must stay visible.
const localValidationError = ref('')
watch([companyId, productName, () => projectCodeIds.value.join(','), () => facts.value.certificateNo, () => facts.value.approvalDate,
  () => facts.value.productNameEn, () => facts.value.notifiedBodyCode, () => JSON.stringify(facts.value.ceCertificates),
  () => facts.value.firstObtainedDate, () => facts.value.effectiveDate, () => facts.value.expiryDate,
  () => facts.value.customerHeld, () => facts.value.customerName, () => facts.value.certificateHolder,
  () => facts.value.ownProduct, entrustedProduction, selfProduction, () => entrustedEnterpriseIds.value.join(',')], () => {
  // 回填生产方式等字段时，不能清掉前一步的项目核验错误。
  if (hydrating.value || !localValidationError.value || error.value !== localValidationError.value) return
  localValidationError.value = invalidDates.value
  error.value = localValidationError.value
}, { flush: 'sync' })
const submit=async()=>{
 if(saving.value || projectLoading.value)return
 if(hydrating.value){error.value='申请内容正在加载，请等待加载完成后提交。';return}
 if(prefillError.value){error.value=prefillError.value;return}
 materialValidationAttempted.value=true
 error.value=''
 try{
  if (!hasSelectedProjects.value) {
    projectSelect.value?.focus()
    document.getElementById('creation-project')?.scrollIntoView({ block: 'center' })
    throw new Error('请选择系统项目代码')
  }
  validateCreationFacts(facts.value)
  // 后端用首项目绑定办理任务，申请中的项目顺序和 multipart 主项目必须一致。
  const selectedProjects = [...projectCodeIds.value]
  if (taskProjectId.value != null) {
    const index = selectedProjects.findIndex(id => String(id) === String(taskProjectId.value))
    if (index < 0) throw new Error('必须保留任务所属项目')
    if (index > 0) selectedProjects.unshift(...selectedProjects.splice(index, 1))
  }
  if(productName.value.trim().length>255)throw new Error(facts.value.certificateType === 'DOMESTIC' ? '产品中文名称不能超过255个字符' : '产品名称备注不能超过255个字符')
  if(!companyId.value || !productName.value.trim())throw new Error(facts.value.certificateType === 'DOMESTIC' ? '请填写数据所属公司和产品中文名称' : '请填写数据所属公司和产品名称备注')
  if(facts.value.certificateType!=='FDA'&&(entrustedProduction.value===undefined||selfProduction.value===undefined))throw new Error('请选择是否委托生产和是否自行生产')
  if(entrustedProduction.value&&!entrustedEnterpriseIds.value.length)throw new Error('委托生产为是时必须填写受托企业')
  if (missingMaterial.value) throw new Error(missingMaterial.value)
  const payload=new FormData();if(props.handlingTaskId)payload.append('handlingTaskId',String(props.handlingTaskId));if(props.requestId){payload.append('sourceRequestId',String(props.requestId));if(!filing.value)retainedFiles.value.filter(f=>f.retained).forEach(f=>payload.append('retainedFileIds',String(f.id)))}payload.append('companyId',String(companyId.value));payload.append('productName',productName.value.trim());payload.append('projectCodeId',String(selectedProjects[0]))
  const submittedFacts: CertificateFacts = { ...(filing.value ? filingFacts(facts.value) : facts.value), projectCodeIds: selectedProjects }
  delete submittedFacts.catalogDetailIds
  delete submittedFacts.projectProduct
  delete submittedFacts.projectProducts
  delete submittedFacts.projectCode
  if (submittedFacts.certificateType !== 'FDA' && ['VALID', 'EXPIRED'].includes(submittedFacts.certificateStatus ?? '')) {
    delete submittedFacts.certificateStatus
  }
  payload.append('factsJson',JSON.stringify(submittedFacts));payload.append('classification',facts.value.classification)
  for (const field of ['certificateNo','firstObtainedDate','effectiveDate','expiryDate','remark']) if (submittedFacts[field]) payload.append(field, submittedFacts[field])
  payload.append('entrustedProduction',String(facts.value.certificateType==='FDA'?false:entrustedProduction.value));payload.append('selfProduction',String(facts.value.certificateType==='FDA'?false:selfProduction.value))
  if(facts.value.certificateType!=='FDA')entrustedEnterpriseIds.value.forEach(id=>payload.append('entrustedEnterpriseIds',String(id)))
  if (!filing.value) {
      for(const [key,list] of [['domesticModelFiles',domesticModelFiles.value],['domesticTechnicalFiles',domesticTechnicalFiles.value],['domesticInstructionFiles',domesticInstructionFiles.value],['domesticOtherFiles',domesticOtherFiles.value],['fdaIndicationsFiles',fdaIndicationsFiles.value]] as const)appendFiles(payload,key,list)
      appendFiles(payload,'file',files.value.slice(0,1));appendFiles(payload,'additionalPrimaryFiles',files.value.slice(1));appendFiles(payload,'attachments',attachments.value);if(facts.value.certificateType==='CE'){appendFiles(payload,'ceProductListProofFiles',ceProductListProofFiles.value);appendFiles(payload,'ceProductProofFiles',ceProductProofFiles.value);appendFiles(payload,'ceDocFiles',ceDocFiles.value);appendFiles(payload,'ceIfuFiles',ceIfuFiles.value);appendFiles(payload,'ceOtherFiles',ceOtherFiles.value)}if(facts.value.certificateType==='FDA'){appendFiles(payload,'fdaSummaryFiles',fdaSummaryFiles.value);appendFiles(payload,'fdaLabelingFiles',fdaLabelingFiles.value);appendFiles(payload,'fdaOtherFiles',fdaOtherFiles.value)}
  }
  saving.value=true;await submitRegistrationCertificateUpload(payload,submissionKey.get());submissionKey.clear();message.success('已提交审批');submitted=true;dialogVisible.value=false
 }catch(e){
   error.value=e instanceof Error?e.message:String(e)
   localValidationError.value = !saving.value ? error.value : ''
   message.error(error.value)
 }finally{saving.value=false}
}
watch(filing, (current, previous) => {
  if (hydrating.value || current === previous || facts.value.certificateType !== 'DOMESTIC') return
  const { certificateType, ownProduct, classification } = facts.value
  facts.value = { certificateType, ownProduct, classification }
  for (const group of [files, attachments, domesticModelFiles, domesticTechnicalFiles, domesticInstructionFiles, domesticOtherFiles]) {
    group.value = []
  }
  retainedFiles.value = []
  originalMaterials = undefined
  submissionKey.clear()
  materialValidationAttempted.value = false
  error.value = ''
})
watch(()=>facts.value.submissionType,(type,previous)=>{if(!previous||type===previous||hydrating.value)return;restoreRetainedFiles();files.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaIndicationsFiles.value=[];fdaOtherFiles.value=[];materialValidationAttempted.value=false;error.value=''})
watch(()=>facts.value.certificateType,(type,previous)=>{
 if(!previous||type===previous||hydrating.value)return
 restoreRetainedFiles()
 materialValidationAttempted.value=false
 error.value=''
 facts.value={certificateType:type,ownProduct:facts.value.ownProduct,classification:'',...(type==='CE'?{ceCertificates:[]}:{})}
 localValidationError.value=''
 projectCodeIds.value=taskProjectId.value != null ? [String(taskProjectId.value)] : [];productName.value=''
 entrustedProduction.value=undefined;selfProduction.value=undefined;entrustedEnterpriseIds.value=[];files.value=[];attachments.value=[];ceProductListProofFiles.value=[];ceProductProofFiles.value=[];ceDocFiles.value=[];ceIfuFiles.value=[];ceOtherFiles.value=[];descriptions.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaOtherFiles.value=[];fdaIndicationsFiles.value=[];domesticModelFiles.value=[];domesticTechnicalFiles.value=[];domesticInstructionFiles.value=[];domesticOtherFiles.value=[]
})

watch([() => props.modelValue, () => props.requestId], async ([visible, requestId]) => {
 const current = ++generation
 if (!visible) { ++projectSearchVersion; return }
 resetForm()
 prefillError.value = ''
 hydrating.value = true
 try {
  await searchOwnerCompanies()
  if (current !== generation) return
  if (props.taskProject) {
   facts.value.ownProduct = true
   projectCodeIds.value = [String(props.taskProject.id)]
   projects.value = [props.taskProject]
  } else {
   await searchProjectCodes()
   if (current !== generation) return
  }
  if (!requestId) return
  const result = await getMyRegistrationCertificateUpload(requestId)
  if (current !== generation) return
  let frozen;try{frozen=JSON.parse(result.request.detailJson)}catch(cause){console.error('注册证重提内容解析失败',{errorType:cause instanceof Error?cause.name:typeof cause});throw new Error('原申请内容格式有误，无法重提，请联系管理员核对。')}const draft=frozen.draft
 if(!draft||!frozen.factsJson)throw new Error('该申请未保留完整提交内容，不能自动回填，请联系注册部核对')
 try{facts.value=parseFacts(frozen.factsJson)}catch(cause){console.error('注册证重提事实解析失败',{errorType:cause instanceof Error?cause.name:typeof cause});throw new Error('原申请注册证信息格式有误，无法重提，请联系管理员核对。')};
 if(!filing.value && facts.value.certificateType==='DOMESTIC')delete facts.value.approvalDate
 if (frozen.handlingTaskId != null) {
  if (draft.projectCodeId == null || (props.taskProject && String(props.taskProject.id) !== String(draft.projectCodeId))) {
   throw new Error('原申请办理任务与项目不一致，请联系注册部核对')
  }
  originalTaskProjectId.value = String(draft.projectCodeId)
 }
 productName.value = draft.productName
 companyId.value = draft.ownerCompanyId
 projectCodeIds.value = systemProjectIds(facts.value, draft.projectCodeId)
 if (projectCodeIds.value.length) {
  await revalidateProjects(true)
  if (current !== generation) return
 }
 if(!companies.value.some(c=>String(c.id)===String(companyId.value)))companies.value.push({id:companyId.value!,name:frozen.ownerCompanyName})
 entrustedProduction.value=draft.entrustedProduction;selfProduction.value=draft.selfProduction;entrustedEnterpriseIds.value=draft.entrustedEnterpriseIds??[]
 if (entrustedProduction.value) {
  await searchEnterprises()
  if (current !== generation) return
 }
 retainedFiles.value = filing.value ? [] : result.files.map(file => ({ ...file, retained: true }))
 originalMaterials = { scope: materialScope(facts.value), files: retainedFiles.value }
 } catch (e) {
  if (current !== generation) return
  error.value = e instanceof Error ? e.message : String(e)
  if (requestId) prefillError.value = error.value
 } finally {
  await nextTick()
  if (current === generation) hydrating.value = false
 }
})
</script>
<style src="./creationForm.css"></style>
