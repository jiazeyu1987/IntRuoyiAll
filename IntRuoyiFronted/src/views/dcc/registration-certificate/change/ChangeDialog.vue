<template>
  <ChangeFormFrame
    :embedded="embedded"
    v-model="visible" data-testid="registration-certificate-change-dialog"
    :title="requestId ? '变更驳回修改重提' : filing ? '备案凭证变更' : '注册证变更'"
    :certificate-type="facts.certificateType" :ready="!!detail && !loading" :loading="loading" :saving="saving"
  >
      <form v-if="detail" data-testid="registration-certificate-change-form" novalidate @submit.prevent="submit">
        <section v-if="!filing && ['DOMESTIC','CE'].includes(facts.certificateType)" class="certificate-section">
          <div class="certificate-section-heading">
            <div><span class="certificate-section-mark"></span><h2>本次变更内容</h2></div>
          </div>
          <el-radio-group v-model="instructionsOnly" :disabled="!!requestId || saving" aria-label="本次变更内容" @change="error = ''">
            <el-radio-button :value="false">正式变更</el-radio-button>
            <el-radio-button :value="true">仅更新说明书</el-radio-button>
          </el-radio-group>
          <p v-if="instructionsOnly">审批通过后只更新说明书，其他材料和证件信息保持不变。</p>
        </section>
        <template v-if="!instructionsOnly">
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>产品与归属</h2></div><span class="certificate-ownership-badge">{{ productOwnershipLabel(facts) }}</span></div>
          <div class="certificate-field-grid columns-3">
            <div class="field-wrap"><label for="change-ownership">产品归属</label><input v-if="!ownershipMissing" id="change-ownership" class="form-control" :value="productOwnershipLabel(facts)" readonly/><select v-else id="change-ownership" class="form-control" v-model="facts.ownProduct" :disabled="!ownershipMissing || saving"><option v-if="ownershipMissing" :value="null" disabled>请选择产品归属</option><option :value="true">瑛泰产品</option><option :value="false">其他</option></select><small v-if="ownershipMissing">原记录缺少产品归属，请按证件实际情况补选；审批通过后生效。</small></div>
            <div class="field-wrap"><label>数据所属公司</label><input class="form-control" :value="detail.ownerCompanyName" readonly/></div>
            <div v-if="filing || facts.ownProduct || facts.noProjectCode" class="field-wrap"><label>系统项目代码</label><input class="form-control" :value="systemProjectText(facts, detail.projectCode)" readonly/></div>
          </div>
          <div class="certificate-product-readout" :class="{ 'is-external': !facts.ownProduct }">
            <div v-if="!filing && facts.ownProduct" class="certificate-product-code"><span>DCC产品编码</span><strong>{{ (facts.projectProducts ?? (facts.projectProduct ? [facts.projectProduct] : [])).map(p=>p.productCode).join('、') }}</strong></div>
            <div v-if="facts.certificateType !== 'DOMESTIC'" class="certificate-product-name"><label for="change-product-name-en"><span v-if="requiresEnglishName(facts)" class="required-mark">*</span>产品英文名称</label><input id="change-product-name-en" v-model="facts.productNameEn" maxlength="4096" class="form-control" /></div>
            <div class="certificate-product-name"><label for="change-product-name"><span v-if="facts.certificateType === 'DOMESTIC'" class="required-mark">*</span>{{ facts.certificateType === 'DOMESTIC' ? '产品中文名称' : '产品名称备注' }}</label><input id="change-product-name" :placeholder="facts.certificateType === 'DOMESTIC' ? '' : '请输入产品名称备注'" v-model="values.PRODUCT_NAME" maxlength="255" class="form-control"/></div>
          </div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '产品分类与生产方式' : '主体与产品属性' }}</h2></div></div>
          <CreationFactsFields v-model="facts" section="attributes" approved :locked-fields="lockedFields"/>
          <div class="certificate-field-grid columns-2 certificate-production-row">
            <div class="field-wrap"><label><span v-if="facts.certificateType !== 'FDA'" class="required-mark">*</span>是否委托生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否委托生产"><button v-for="value in [true,false]" :key="String(value)" type="button" role="radio" :aria-checked="entrusted === value" :class="{ 'is-selected': entrusted === value }" @click="entrusted=value; if (!value) enterpriseIds=[]; else searchEnterprises()"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
            <div class="field-wrap"><label><span v-if="facts.certificateType !== 'FDA'" class="required-mark">*</span>是否自行生产</label><div class="certificate-pill-group" role="radiogroup" aria-label="是否自行生产"><button v-for="value in [true,false]" :key="String(value)" type="button" role="radio" :aria-checked="self === value" :class="{ 'is-selected': self === value }" @click="self=value"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button></div></div>
          </div>
          <div v-if="entrusted" class="field-wrap certificate-entrusted-enterprise"><label><span class="required-mark">*</span>受托企业名称</label><el-select v-model="enterpriseIds" multiple filterable allow-create default-first-option :reserve-keyword="false" remote :remote-method="searchEnterprises" placeholder="搜索或输入企业全称，按回车添加"><el-option v-for="item in enterprises" :key="item.id" :label="item.name" :value="String(item.id)"/></el-select></div>
        </section>
        <section class="certificate-section">
          <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '备案凭证信息' : facts.certificateType === 'FDA' ? 'FDA 法规审批与登记信息' : '证件核心信息' }}</h2></div></div>
          <CreationFactsFields v-model="facts" section="certificate" :approved="facts.certificateType === 'DOMESTIC'" :locked-fields="domesticCertificateLocks"/>
        </section>
        </template>
   <section v-if="!filing" class="certificate-section">
    <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ newKNumber ? '新 K 号材料要求' : '当前已批准材料' }}</h2></div></div>
    <template v-if="is510k(facts)">
      <el-alert
v-if="newKNumber" type="warning" :closable="false" show-icon
        title="更换 K 号后，原材料仅留作历史查询。新 K 号须重新上传 SE Letter、510(k) Summary 和 Indications for Use。"
        :description="kFileError ? kFileError + '。可先保存本机草稿。' : '三类材料已选齐，可提交审核。'" />
      <el-alert
v-else-if="missingApprovedKinds.length" type="warning" :closable="false" show-icon
        :title="'当前 K 号无可沿用的材料：' + missingApprovedKinds.map(kind => fileLabels[kind]).join('、')"
        description="同号变更可仅上传有变化的材料。三类材料不完整时无法合并下载。" />
      <p v-else class="k-note">同一 K 号仅需上传发生变化的材料。移除替换文件后沿用原件。</p>
    </template>
   <el-form-item v-if="!newKNumber"><el-table :data="currentFiles" border empty-text="当前版本没有材料"><el-table-column label="材料类型" width="160"><template #default="{row}"><span :title="changeAttachmentLabels[row.fileKind]">{{ materialName(row.fileKind) }}</span></template></el-table-column><el-table-column prop="originalName" label="文件名"/><el-table-column label="查看" width="100"><template #default="{row}"><el-button link type="primary" @click="previewFile(row.id)">在线查看</el-button></template></el-table-column></el-table></el-form-item>
   </section>
   <section v-if="!filing" class="certificate-section">
    <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>上传材料</h2></div></div>
    <template v-if="instructionsOnly">
      <div class="field-wrap mb-16px">
        <label><span class="required-mark">*</span>本次获批日期</label>
        <el-date-picker v-model="instructionDate" type="date" value-format="YYYY-MM-DD" format="YYYY-MM-DD" />
      </div>
      <UploadMaterialSlot
        v-model="instructionFiles" data-testid="registration-certificate-change-instructions"
        prototype required title="说明书" :hint="facts.certificateType === 'CE' ? '支持多份 PDF' : '支持多份 Word 或 PDF'" />
    </template>
   <div v-else class="upload-material-grid" :class="{ 'is-fda': facts.certificateType === 'FDA' && !isFdaExempt(facts), 'is-domestic': facts.certificateType === 'DOMESTIC' }">
    <UploadMaterialSlot v-if="!isFdaExempt(facts)" data-testid="registration-certificate-change-approval-file" prototype v-model="files" :title="is510k(facts) ? 'Substantially Equivalent (SE) Letter' : facts.certificateType==='DOMESTIC'?'变更批件':facts.certificateType==='CE'?'证书':materialName('CHANGE_APPROVAL')" :required="!is510k(facts) || newKNumber" :hint="is510k(facts) ? kHint('FDA_SE_LETTER') : '选择文件'" :error-message="primaryMaterialError || kSlotError('FDA_SE_LETTER')" />
    <UploadMaterialSlot v-if="isFdaExempt(facts)" prototype v-model="fdaListingFiles" title="列名截图" hint="选择文件（选传）"/>
    <template v-else-if="facts.certificateType==='FDA'"><div class="upload-category"><div class="upload-category__heading">产品描述文件 <span class="upload-category__hint">支持多选或拖拽</span></div><div class="upload-category__rows"><UploadMaterialSlot prototype grouped v-model="fdaSummaryFiles" :title="is510k(facts) ? '510(k) Summary' : 'Summary'" :required="!is510k(facts) || newKNumber" :hint="is510k(facts) ? kHint('FDA_PRODUCT_DESCRIPTION_SUMMARY') : descriptionHint" :error-message="is510k(facts) ? kSlotError('FDA_PRODUCT_DESCRIPTION_SUMMARY') : summaryError" />
     <UploadMaterialSlot v-if="is510k(facts)" prototype grouped v-model="fdaIndicationsFiles" title="Indications for Use" :required="newKNumber" :hint="kHint('FDA_INDICATIONS_FOR_USE')" :error-message="kSlotError('FDA_INDICATIONS_FOR_USE')"/><UploadMaterialSlot v-else prototype grouped v-model="fdaLabelingFiles" title="Labeling" required :hint="descriptionHint" :error-message="labelingError"/><UploadMaterialSlot prototype grouped v-model="fdaOtherFiles" title="其他" hint="选择文件"/></div></div></template>
    <template v-else-if="facts.certificateType==='CE'"><OptionalCeMaterials v-model:doc="ceDocFiles" v-model:ifu="ceIfuFiles" v-model:other="ceOtherFiles"/></template>
    <template v-else-if="facts.certificateType==='DOMESTIC'"><div class="upload-category"><div class="upload-category__heading">变更附件 <span class="upload-category__hint">均非必传 · 各分类支持多文件</span></div><div class="upload-category__rows"><UploadMaterialSlot prototype grouped v-model="modelSpecificationFiles" title="型号规格变更对比表" hint="选择文件"/><UploadMaterialSlot prototype grouped v-model="technicalRequirementFiles" title="技术要求变更对比表" hint="选择文件"/><UploadMaterialSlot prototype grouped v-model="otherChangeFiles" title="其他" hint="选择文件"/></div></div></template>
    <UploadMaterialSlot v-else prototype v-model="attachments" title="变更附件" hint="选择文件" />
   </div>
   <el-form-item v-if="reusableFiles.length" label="原申请文件"><div><div v-for="file in reusableFiles" :key="file.id"><el-checkbox v-model="file.retained">{{file.originalName}}（{{changeAttachmentLabels[file.fileKind] || materialName(file.fileKind)}}）</el-checkbox></div></div></el-form-item>

   </section>
<section v-if="!filing && !instructionsOnly" class="certificate-section"><div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>补充信息</h2></div></div><CreationFactsFields v-model="facts" section="supplement"/></section>
<section v-if="!filing && !instructionsOnly" class="certificate-section"><div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>本次变更补充信息</h2></div></div>    <div v-if="facts.certificateType !== 'FDA'" class="field-wrap mb-16px"><label><span class="required-mark">*</span>本次批准日期</label><el-config-provider :locale="zhCn"><el-date-picker v-model="approvalDate" type="date" value-format="YYYY-MM-DD" format="YYYY-MM-DD"/></el-config-provider></div>
   <div v-if="facts.certificateType==='CE'" class="ce-model-change">
    <div class="field-wrap"><label>型号规格</label></div>
    <div v-for="(_model,index) in facts.modelSpecifications" :key="index" class="ce-model-change-row"><input class="form-control" v-model="facts.modelSpecifications![index]" :placeholder="`型号规格 ${index+1}`"/><el-button type="danger" plain @click="facts.modelSpecifications?.splice(index,1)">删除</el-button></div>
    <el-button plain @click="facts.modelSpecifications ??= []; facts.modelSpecifications.push('')">添加型号规格</el-button>
   </div>
   <div class="certificate-field-grid columns-2">
     <div v-for="field in changeFields.filter(f=>!['PRODUCT_NAME','CE_MODELS','CE_NOTIFIED_BODY'].includes(f.key))" :key="field.key" class="field-wrap"><label>{{ field.label }}</label><textarea v-model="values[field.key]" class="form-control" rows="2" maxlength="4096" :placeholder="`变更后的${field.label}`"></textarea></div>
     <div class="field-wrap"><label>变更描述</label><textarea v-model="facts.changeDescription" class="form-control" rows="3" maxlength="4096"></textarea></div>
     <div class="field-wrap"><label>其他变更说明</label><textarea v-model="other" class="form-control" rows="3" maxlength="4096" placeholder="选填，填写其他变更内容"></textarea></div>
   </div>
</section>
      </form>
    <el-dialog v-model="previewOpen" title="当前已批准材料" width="90%" append-to-body destroy-on-close><ProtectedPdfViewer v-if="previewSource" :preview-source="previewSource"/></el-dialog>
    <template #footer>
      <el-alert v-if="error" data-testid="registration-certificate-change-action-error" :title="error" type="error" :closable="false" class="mb-12px"/>
      <div class="certificate-footer">
        <FdaChangeDraftBar
v-if="detail && is510k(facts)" ref="draftBar"
          :detail="detail" :request-id="requestId" :disabled="saving || loading"
          :collect="collectDraft" :apply="restoreDraft" @busy="draftBusy = $event" />
        <span v-else class="certificate-footer-hint"><span class="required-mark">*</span> 为必填项，请核对变更信息{{ filing ? '' : '及材料' }}后提交</span><div class="certificate-footer-actions"><button type="button" class="certificate-button" :disabled="saving" @click="embedded ? emit('cancel') : visible=false">取消</button><el-button v-if="recovery.uncertain.value" :loading="recovery.checking.value" type="primary" @click="recovery.verify">{{ recovery.state.value === 'UPLOADING' ? '上传中，正在核实' : '核实上传结果' }}</el-button><button v-else type="button" class="certificate-button is-primary" :disabled="saving||!detail||loading||draftBusy" @click="submit">{{ saving ? '正在提交...' : '提交审核' }}</button></div></div>
    </template>
  </ChangeFormFrame>
</template>
<script setup lang="ts">
import { productOwnershipLabel } from '../shared/facts'
import { trackDraft, type DraftState } from '../shared/draftState'
import ChangeFormFrame from './ChangeFormFrame.vue'
const parseChangeData = (text: string, label: string) => {
 try { return JSON.parse(text) } catch (cause) {
  console.error('注册证变更数据解析失败', { label, errorType: cause instanceof Error ? cause.name : typeof cause })
  throw new Error(`${label}格式有误，无法加载变更内容，请联系管理员核对后重新打开。`)
 }
}
import { computed, reactive, ref, watch } from 'vue'
import type { UploadUserFile } from 'element-plus'
import { getUploadEntrustedEnterprises, getRegistrationCertificateDetail, getMyRegistrationCertificateUpload, submitRegistrationCertificateChange, type DccRegistrationCertificateDetailVO, type DccRegistrationCertificatePageItemVO } from '@/api/dcc/registrationCertificate'
import { getApprovedMaterials } from '../shared/approvedMaterials'
import { getRegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import FdaChangeDraftBar from './FdaChangeDraft.vue'
import type { FdaChangeDraft } from './fdaChangeDraft'
import { approvedFdaFiles, clearInactiveFdaFields, kMaterialKinds, type KMaterialKind } from './fdaChange'
import { useInterruptedSubmission } from '../shared/interruptedSubmission'
import { createSubmissionKey } from '../shared/submissionKey'
const submissionKey = createSubmissionKey('DCC-REG-CERT-CHANGE')
import CreationFactsFields from '../upload/CreationFactsFields.vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import UploadMaterialSlot from '../shared/UploadMaterialSlot.vue'
import OptionalCeMaterials from '../shared/OptionalCeMaterials.vue'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import { buildDccRegistrationCertificatePreviewSource, type OnlineFilePreviewSource } from '@/api/common/filePreview'
const previewOpen=ref(false),previewSource=ref<OnlineFilePreviewSource>()
const previewFile=(id:number|string)=>{previewSource.value=buildDccRegistrationCertificatePreviewSource(id);previewOpen.value=true}
import { filingFacts, isFiling, emptyFacts, classificationLabel, parseFacts, validateChangeFacts, is510k, isFdaExempt, requiresEnglishName, pmaMaterialLabel, systemProjectText } from '../shared/facts'
const props=defineProps<{modelValue:boolean;embedded?:boolean;certificate?:Pick<DccRegistrationCertificatePageItemVO,'certificateId'|'versionId'>;requestId?:number|string}>()
const emit=defineEmits<{'update:modelValue':[boolean];saved:[];cancel:[];draftState:[DraftState]}>()
const visible=computed({get:()=>props.modelValue,set:(v:boolean)=>emit('update:modelValue',v)})
const detail=ref<DccRegistrationCertificateDetailVO>(),facts=ref(emptyFacts()),loading=ref(false),saving=ref(false),error=ref('')
const filing = computed(() => isFiling(facts.value))
const domesticFields=[{key:'PRODUCT_NAME',prop:'productName',label:'产品中文名称'},{key:'MODEL_SPECIFICATION',prop:'modelSpecification',label:'型号规格'},{key:'STRUCTURE_COMPOSITION',prop:'structureComposition',label:'结构组成'},{key:'INTENDED_USE',prop:'intendedUse',label:'适用范围'},{key:'TECHNICAL_REQUIREMENTS',prop:'technicalRequirements',label:'产品技术要求'},{key:'RESIDENCE_ADDRESS',prop:'residenceAddress',label:'住所'},{key:'PRODUCTION_ADDRESS',prop:'productionAddress',label:'生产地址'}]
const foreignName={...domesticFields[0],label:'产品名称备注'}
const fields=computed(()=>facts.value.certificateType==='FDA'?[foreignName]:facts.value.certificateType==='CE'?[foreignName,{key:'INTENDED_USE',prop:'intendedUse',label:'预期用途'},domesticFields[2],{key:'RESIDENCE_ADDRESS',prop:'residenceAddress',label:'持证人地址'},domesticFields[6],{key:'CE_NOTIFIED_BODY',prop:'notifiedBodyCode',label:'公告机构代码'}]:[domesticFields[0],domesticFields[1],domesticFields[2],domesticFields[3],{key:'RESIDENCE_ADDRESS',prop:'residenceAddress',label:'住所'},{key:'PRODUCTION_ADDRESS',prop:'productionAddress',label:'生产地址'}])
const registrantField={key:'REGISTRANT_NAME',prop:'registrantName',label:'注册人名称'}
const changeFields=computed(()=>filing.value?[domesticFields[0]]:facts.value.certificateType==='FDA'?fields.value:[...fields.value,domesticFields[4],registrantField])
const lockedFields=computed(()=>[...(facts.value.certificateType === 'DOMESTIC' ? ['classification'] : []),'certificateType','ownProduct','projectProduct','projectCode'])
// Formal changes add their own approval date; they never rewrite the main certificate's dates.
const domesticCertificateLocks = computed(() => facts.value.certificateType === 'DOMESTIC' && !filing.value
  ? ['approvalDate', 'firstObtainedDate', 'effectiveDate', 'expiryDate'] : [])
const instructionsOnly = ref(false)
const instructionDate = ref('')
const instructionFiles = ref<UploadUserFile[]>([])
const values=reactive<Record<string,string>>({}),entrusted=ref<boolean>(),self=ref<boolean>(),approvalDate=ref(''),other=ref(''),files=ref<UploadUserFile[]>([]),attachments=ref<UploadUserFile[]>([]),modelSpecificationFiles=ref<UploadUserFile[]>([]),technicalRequirementFiles=ref<UploadUserFile[]>([]),otherChangeFiles=ref<UploadUserFile[]>([]),ceProductProofFiles=ref<UploadUserFile[]>([]),ceDocFiles=ref<UploadUserFile[]>([]),ceIfuFiles=ref<UploadUserFile[]>([]),ceOtherFiles=ref<UploadUserFile[]>([]),descriptions=ref<UploadUserFile[]>([]),fdaSummaryFiles=ref<UploadUserFile[]>([]),fdaLabelingFiles=ref<UploadUserFile[]>([]),fdaOtherFiles=ref<UploadUserFile[]>([])
const retainedFiles=ref<Array<{id:number|string;fileKind:string;originalName:string;retained:boolean}>>([])
const approvedFiles=ref<Array<{id:number|string;fileKind:string;originalName:string}>>([])
const approvedFacts=ref(emptyFacts())
const draftBar = ref<InstanceType<typeof FdaChangeDraftBar>>()
const draftBusy = ref(false)
const rejectedK=ref<string>()
const newKNumber = computed(() => is510k(facts.value) &&
  (!is510k(approvedFacts.value) || facts.value.kpNumber !== approvedFacts.value.kpNumber))
const currentFiles = computed(() => newKNumber.value ? [] : approvedFiles.value)
const reusableFiles = computed(() => {
  if (isFdaExempt(facts.value)) return retainedFiles.value.filter(file => file.fileKind === 'FDA_LISTING_SCREENSHOT')
  if (!is510k(facts.value)) return retainedFiles.value.filter(file => file.fileKind !== 'FDA_LISTING_SCREENSHOT')
  if (!rejectedK.value || rejectedK.value !== facts.value.kpNumber) return []
  return retainedFiles.value.filter(file => file.fileKind === 'FDA_PRODUCT_DESCRIPTION_OTHER' ||
    kMaterialKinds.some(kind => kind === file.fileKind))
})
const selectedRetained = computed(() => reusableFiles.value.filter(file => file.retained))
const fdaIndicationsFiles=ref<UploadUserFile[]>([])
const fdaListingFiles=ref<UploadUserFile[]>([])
const slots = {
  FDA_SE_LETTER: files,
  FDA_PRODUCT_DESCRIPTION_SUMMARY: fdaSummaryFiles,
  FDA_INDICATIONS_FOR_USE: fdaIndicationsFiles
}
const missingApprovedKinds = computed(() => kMaterialKinds.filter(kind =>
  !approvedFiles.value.some(file => file.fileKind === kind ||
    (kind === 'FDA_SE_LETTER' && file.fileKind === 'REGISTRATION_CERTIFICATE'))))
const missingKFiles = computed(() => newKNumber.value ? kMaterialKinds.filter(kind =>
  !slots[kind].value.some(file => file.raw?.size) &&
  !selectedRetained.value.some(file => file.fileKind === kind)) : [])
const kFileError = computed(() => missingKFiles.value.length
  ? '更换 K 号需重新上传：' + missingKFiles.value.map(kind => fileLabels[kind]).join('、') : '')
const kHint = (kind: KMaterialKind) => {
  if (newKNumber.value) return '选择新 K 号文件'
  return missingApprovedKinds.value.includes(kind)
    ? '当前无可沿用文件，可补传' : '默认沿用，选择新文件后替换'
}
const kSlotError = (kind: KMaterialKind) =>
  materialValidationAttempted.value && missingKFiles.value.includes(kind) ? '请上传' + fileLabels[kind] : ''
const materialValidationAttempted=ref(false)
const hasApprovalMaterial = computed(() => !!files.value[0]?.raw || selectedRetained.value.some(file =>
  file.fileKind === 'CHANGE_APPROVAL' ||
  (facts.value.certificateType === 'CE' && file.fileKind === 'REGISTRATION_CERTIFICATE')
))
const primaryMaterialError = computed(() => {
  if (filing.value || !materialValidationAttempted.value || is510k(facts.value) || isFdaExempt(facts.value) || hasApprovalMaterial.value) return ''
  const ce = facts.value.certificateType === 'CE'
  if (facts.value.certificateType === 'FDA' && facts.value.submissionType === 'PMA') return '请上传批准信函'
  return ce ? '请上传证书文件' : '请上传变更批件文件'
})
const descriptionHint = computed(() => facts.value.submissionType === 'PMA'
  ? (props.requestId ? '请上传或勾选保留本次驳回的文件' : '本次变更须上传')
  : '选择文件')
const descriptionError = (kind: string, label: string, uploads: UploadUserFile[]) => {
  if (!materialValidationAttempted.value || facts.value.certificateType !== 'FDA' || is510k(facts.value) || isFdaExempt(facts.value)) return ''
  if (uploads.some(file => file.raw?.size) || selectedRetained.value.some(file => file.fileKind === kind)) return ''
  if (facts.value.submissionType !== 'PMA' && currentFiles.value.some(file => file.fileKind === kind)) return ''
  return 'FDA产品描述文件缺少' + label
}
const summaryError = computed(() => descriptionError('FDA_PRODUCT_DESCRIPTION_SUMMARY', 'Summary', fdaSummaryFiles.value))
const labelingError = computed(() => descriptionError('FDA_PRODUCT_DESCRIPTION_LABELING', 'Labeling', fdaLabelingFiles.value))
const missingDescription = computed(() => summaryError.value || labelingError.value)
const missingMaterial = computed(() => (materialValidationAttempted.value && kFileError.value) || missingDescription.value || primaryMaterialError.value)
// 仅同步当前缺件提示，保留其他字段和服务端的报错。
watch(missingMaterial, (message, previous) => {
  if (previous && error.value === previous) error.value = message
})
const fileLabels: Record<string, string> = {
  REGISTRATION_CERTIFICATE: '注册证',
  CERTIFICATE_ATTACHMENT: '附件',
  FDA_PRODUCT_DESCRIPTION: 'FDA产品描述（历史）',
  FDA_LISTING_SCREENSHOT: '列名截图',
  FDA_SE_LETTER: 'Substantially Equivalent (SE) Letter',
  FDA_INDICATIONS_FOR_USE: 'Indications for Use',
  FDA_PRODUCT_DESCRIPTION_SUMMARY: '510(k) Summary',
  FDA_PRODUCT_DESCRIPTION_LABELING: 'FDA产品描述 · Labeling',
  FDA_PRODUCT_DESCRIPTION_OTHER: 'FDA产品描述 · 其他文件',
  CE_PRODUCT_LIST_PROOF: 'CE证书附件 · 产品清单证明信',
  CE_PRODUCT_PROOF_LETTER: 'CE证书附件 · 产品证明信',
  CE_DOC: 'CE其他文件 · DoC',
  CE_IFU: 'CE其他文件 · IFU',
  CE_OTHER_FILE: 'CE其他文件 · 其他文件',
  CHANGE_MODEL_SPECIFICATION: '型号规格变更对比表',
  CHANGE_TECHNICAL_REQUIREMENTS: '技术要求变更对比表',
  CHANGE_OTHER_FILE: '其他',
  CE_RENEWAL_CONTRACT: 'CE延续合同',
  CE_RENEWAL_QUOTATION: 'CE延续报价',
  CHANGE_APPROVAL: '变更批件',
  DOMESTIC_MODEL_SPECIFICATION: '型号规格表',
  DOMESTIC_TECHNICAL_REQUIREMENTS: '技术要求',
  DOMESTIC_INSTRUCTIONS: '说明书',
  DOMESTIC_OTHER_FILE: '其他'
}
// 原申请文件和当前材料可同时包含主证与变更附件，保留变更分组以区分同名类别。
const changeAttachmentLabels: Record<string, string> = {
  CHANGE_MODEL_SPECIFICATION: '变更附件 · 型号规格',
  CHANGE_TECHNICAL_REQUIREMENTS: '变更附件 · 产品技术要求',
  CHANGE_OTHER_FILE: '变更附件 · 其他文件'
}
const materialName = (kind: string) => {
  const pmaName = pmaMaterialLabel(facts.value, kind)
  if (pmaName) return pmaName
  if (kind === 'REGISTRATION_CERTIFICATE' && facts.value.certificateType === 'FDA') {
    return is510k(facts.value) ? 'Substantially Equivalent (SE) Letter' : '批准信函'
  }
  return fileLabels[kind] || kind
}
const enterpriseIds=ref<string[]>([]),enterprises=ref<Array<{id:number|string;name:string}>>([])
let enterpriseSearchVersion = 0
const searchEnterprises = async (keyword = '') => {
  const current = generation
  const search = ++enterpriseSearchVersion
  const results = await getUploadEntrustedEnterprises({ keyword, certificateType: facts.value.certificateType })
  if (current !== generation || search !== enterpriseSearchVersion) return
  const selected = enterprises.value.filter(item => enterpriseIds.value.includes(String(item.id)))
  const candidates = results.filter(item => !selected.some(value => value.name === item.name))
    .map(item => ({ id: item.name, name: item.name }))
  enterprises.value = [...selected, ...candidates]
}
const enterpriseOptionsFromSnapshot = (rows: Array<{ enterpriseId?: number|string; enterpriseName: string }>) => {
  enterprises.value = rows.map(item => ({ id: item.enterpriseId ?? item.enterpriseName, name: item.enterpriseName }))
  enterpriseIds.value = enterprises.value.map(item => String(item.id))
}
const enterpriseRows = () => enterpriseIds.value.map(id => ({
  enterpriseName: enterprises.value.find(item => String(item.id) === id)?.name ?? id.trim()
}))
let initialFacts='',initialRelation=''
const ownershipMissing=computed(()=>detail.value != null && JSON.parse(initialFacts).ownProduct == null)
let generation=0
const relation = () => JSON.stringify([entrusted.value, self.value,
  entrusted.value ? enterpriseRows().map(row => row.enterpriseName).sort() : []])
watch(()=>props.modelValue,async show=>{const current=++generation;if(!show)return;submissionKey.clear();draftBusy.value=false;detail.value=undefined;materialValidationAttempted.value=false;error.value='';loading.value=true;previewOpen.value=false;previewSource.value=undefined;approvedFiles.value=[];approvedFacts.value=emptyFacts();rejectedK.value=undefined;files.value=[];attachments.value=[];modelSpecificationFiles.value=[];technicalRequirementFiles.value=[];otherChangeFiles.value=[];ceProductProofFiles.value=[];ceDocFiles.value=[];ceIfuFiles.value=[];ceOtherFiles.value=[];descriptions.value=[];fdaSummaryFiles.value=[];fdaLabelingFiles.value=[];fdaOtherFiles.value=[];fdaIndicationsFiles.value=[];fdaListingFiles.value=[];retainedFiles.value=[];approvalDate.value='';other.value='';
 instructionsOnly.value=false;instructionFiles.value=[];instructionDate.value=''
 try{
 const source=props.requestId?await getMyRegistrationCertificateUpload(props.requestId):undefined
 if(current!==generation)return
 let frozen:any
 if(source){
  frozen=parseChangeData(source.request.detailJson, '原变更申请内容')
  if(source.request.status!=='REJECTED'||frozen.operation!=='CHANGE_CERTIFICATE')throw new Error('该申请不是可重提的驳回变更申请')
  if(frozen.historicalApprovalDateSupplement===true)throw new Error('历史批准日期补录不能作为普通变更重提，请在原证详情中选择“补录旧版批准日期”')
  if(!frozen.factsJson||!frozen.draft||!source.request.certificateId)throw new Error('该申请未保存完整变更内容，不能自动回填')
 }
 const certificateId=source?.request.certificateId??props.certificate?.certificateId
 if(!certificateId)throw new Error('未选择注册证')
 const data=await getRegistrationCertificateDetail(certificateId, props.certificate?.versionId)
 if(current!==generation)return
 facts.value=parseFacts(data.factsJson);initialFacts=JSON.stringify(facts.value);approvedFacts.value=JSON.parse(initialFacts);other.value=facts.value.otherContentDescription??''
 for(const field of changeFields.value)values[field.key]=String((data as any)[field.prop]??'')
 entrusted.value = data.entrustedProduction ?? (facts.value.certificateType === 'FDA' ? false : undefined)
 self.value = data.selfProduction ?? (facts.value.certificateType === 'FDA' ? false : undefined)
 const enterprises=parseChangeData(data.entrustedEnterprisesJson||'[]', '注册证受托企业信息');if(!Array.isArray(enterprises))throw new Error('受托企业数据格式无效')
 enterpriseOptionsFromSnapshot(enterprises)
 if (entrusted.value) {
   await searchEnterprises()
   if (current !== generation) return
 }
 initialRelation=relation()
 if(frozen){
  facts.value=parseFacts(frozen.factsJson)
  if (is510k(facts.value)) {
    if (frozen.targetKpNumber != null && frozen.targetKpNumber !== facts.value.kpNumber) {
      throw new Error('原申请的 K 号与材料关联不一致，请核对后重试')
    }
    rejectedK.value = facts.value.kpNumber
  }
  // 重提时以当前已批准的引用为准，不能把驳回草稿当作已归档材料。
  if (facts.value.certificateType === 'FDA') facts.value.fdaFileReferences = approvedFacts.value.fdaFileReferences
  for(const field of changeFields.value)values[field.key]=String(frozen.draft[field.prop]??'')
  entrusted.value=frozen.draft.entrustedProduction;self.value=frozen.draft.selfProduction
  const names=parseChangeData(frozen.draft.entrustedEnterprisesJson, '原申请受托企业信息');if(!Array.isArray(names))throw new Error('原申请受托企业数据无效');enterpriseOptionsFromSnapshot(names)
  instructionsOnly.value=frozen.instructionsOnly===true
  if (instructionsOnly.value) instructionDate.value=frozen.approvalDate||''
  else approvalDate.value=frozen.approvalDate||''
  other.value=frozen.otherDescription||''
  retainedFiles.value=filing.value ? [] : source.files.map(file=>({...file,retained:true}))
 }
 const approved = approvedFacts.value
 if (approved.certificateType === 'FDA') {
   const archive = await getRegistrationArchive(certificateId, data.versionId)
   if (current !== generation) return
   approvedFiles.value = approvedFdaFiles(archive, data, approved)
 } else if (!isFiling(approved)) {
   const files = await getApprovedMaterials(certificateId, data.versionId, data.snapshotId)
   if (current !== generation) return
   approvedFiles.value = files
 }
 detail.value=data
 await recovery.restore(({ fields, ...draft }) => {
   Object.assign(values, fields)
   Object.assign(changeInputs, draft)
 })
}catch(e){if(current===generation)error.value=e instanceof Error?e.message:String(e)}finally{if(current===generation)loading.value=false}})
watch(() => facts.value.submissionType, (type, previous) => {
 if (type === previous || loading.value) return
 files.value = []
 fdaSummaryFiles.value = []
 fdaLabelingFiles.value = []
 fdaIndicationsFiles.value = []
 fdaOtherFiles.value = []
 fdaListingFiles.value = []
 retainedFiles.value = []
 materialValidationAttempted.value = false
 error.value = ''
}, { flush: 'sync' })
// Local files belong to the number for which they were selected.
watch(() => facts.value.kpNumber, () => {
  if (loading.value || !is510k(facts.value)) return
  files.value = []
  fdaSummaryFiles.value = []
  fdaIndicationsFiles.value = []
  fdaOtherFiles.value = []
}, { flush: 'sync' })
const uploadFiles = (rows: UploadUserFile[]) => rows.map(file => {
  if (!file.raw) throw new Error('文件内容丢失，请重新选择')
  return file.raw
})
const collectDraft = (): FdaChangeDraft => ({
  facts: JSON.parse(JSON.stringify(facts.value, (name, value) => name === 'fdaFileReferences' ? undefined : value)),
  productName: values.PRODUCT_NAME,
  other: other.value,
  retainedIds: selectedRetained.value.map(file => String(file.id)),
  letter: uploadFiles(files.value),
  summary: uploadFiles(fdaSummaryFiles.value),
  indications: uploadFiles(fdaIndicationsFiles.value),
  otherFiles: uploadFiles(fdaOtherFiles.value)
})
const restoreDraft = (draft: FdaChangeDraft) => {
  if (!is510k(draft.facts) || draft.retainedIds.some(id =>
    !retainedFiles.value.some(file => String(file.id) === id) || rejectedK.value !== draft.facts.kpNumber)) {
    throw new Error('草稿与当前申请不一致，请核对 K 号和原申请文件')
  }
  const restoreFiles = (rows: File[]): UploadUserFile[] => rows.map(raw => {
    if (!(raw instanceof File)) throw new Error('草稿文件无法读取，请重新选择')
    return { name: raw.name, size: raw.size, raw: raw as UploadUserFile['raw'] }
  })
  const [se, summary, indications, extras] = [draft.letter, draft.summary, draft.indications, draft.otherFiles].map(restoreFiles)
  // Restore user inputs only. Approved file references are server-managed.
  facts.value = { ...draft.facts, classification: classificationLabel(draft.facts.certificateType, draft.facts.classification), fdaFileReferences: approvedFacts.value.fdaFileReferences }
  values.PRODUCT_NAME = draft.productName
  other.value = draft.other
  for (const file of retainedFiles.value) file.retained = draft.retainedIds.includes(String(file.id))
  files.value = se
  fdaSummaryFiles.value = summary
  fdaIndicationsFiles.value = indications
  fdaOtherFiles.value = extras
  materialValidationAttempted.value = false
  error.value = ''
}
const validateChangeTextValues = (changes: Record<string, string>) => {
 for (const [field, label] of [['PRODUCT_NAME', '产品名称'], ['REGISTRANT_NAME', '注册人名称']]) {
  if (changes[field]?.trim().length > 255) throw new Error(`${label}长度不能超过255个字符`)
 }
}
const localValidationError = ref('')
watch([() => values.PRODUCT_NAME, () => facts.value.certificateNo, () => facts.value.approvalDate,
  () => facts.value.customerHeld, () => facts.value.customerName, () => facts.value.certificateHolder,
  () => facts.value.customerTradeName, () => facts.value.approvalLetterStatus, () => facts.value.approvalLetterRevocationDate,
  () => facts.value.tradeName, () => facts.value.productCode, () => facts.value.productNameEn,
  entrusted, self, () => enterpriseIds.value.join(',')], () => {
  if (localValidationError.value && error.value === localValidationError.value) error.value = ''
  localValidationError.value = ''
}, { flush: 'sync' })
const changeInputs = reactive({ facts, entrusted, self, enterpriseIds, enterprises, approvalDate,
  other, files, attachments, modelSpecificationFiles, technicalRequirementFiles, otherChangeFiles,
  ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, descriptions, fdaSummaryFiles,
  fdaLabelingFiles, fdaOtherFiles, fdaIndicationsFiles, fdaListingFiles, instructionsOnly, instructionFiles, instructionDate, retainedFiles })
const recovery = useInterruptedSubmission(submissionKey, () => props.modelValue && !!detail.value,
  () => ['change', props.requestId, detail.value?.certificateId, detail.value?.versionId, detail.value?.rowVersion],
  () => ({ ...changeInputs, fields: values }),
  () => { visible.value = false; emit('saved') })
const submit=async()=>{
 if (saving.value || loading.value || draftBusy.value) return
 const current = generation
 materialValidationAttempted.value=true;error.value='';try{
 if(!detail.value)throw new Error('当前正式信息未加载')
 const certificateId = detail.value.certificateId
 if(instructionsOnly.value){
   if (filing.value || !['DOMESTIC','CE'].includes(facts.value.certificateType)) throw new Error('该类型不支持单独更新说明书')
   if (!instructionFiles.value.length && !selectedRetained.value.length) throw new Error('请上传本次说明书')
   if(facts.value.certificateType==='CE' && instructionFiles.value.some(file=>!file.name.toLowerCase().endsWith('.pdf')))throw new Error('CE说明书仅支持PDF')
   if (!instructionDate.value) throw new Error('请填写本次获批日期')
   const data = new FormData()
   data.append('changeTypes','INSTRUCTIONS_ONLY')
   data.append('approvalDate',instructionDate.value)
   if (props.requestId) {
     data.append('sourceRequestId', String(props.requestId))
     selectedRetained.value.forEach(file => data.append('retainedFileIds', String(file.id)))
   }
   data.append('expectedRowVersion',String(detail.value.rowVersion))
   for(const file of instructionFiles.value){if(!file.raw)throw new Error('说明书内容丢失，请重新选择');data.append(facts.value.certificateType==='CE'?'ceIfuFiles':'domesticInstructionFiles',file.raw)}
   saving.value=true
   await recovery.send((id, attempt) => submitRegistrationCertificateChange(certificateId, data, id, attempt))
   submissionKey.clear();visible.value=false;emit('saved');return
 }

 const retainedKinds = new Set(selectedRetained.value.map(file=>file.fileKind))
 const hasDescriptionFiles = [descriptions,fdaIndicationsFiles,fdaSummaryFiles,fdaLabelingFiles,fdaOtherFiles].some(list=>list.value.length>0)
   || ['FDA_PRODUCT_DESCRIPTION','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING',
     'FDA_PRODUCT_DESCRIPTION_OTHER','FDA_INDICATIONS_FOR_USE'].some(kind=>retainedKinds.has(kind))
 validateChangeFacts(facts.value,JSON.parse(initialFacts),hasDescriptionFiles)
 if (filing.value) {
   values.PRODUCT_NAME = values.PRODUCT_NAME?.trim()
   if (!values.PRODUCT_NAME) throw new Error('请填写产品中文名称')
   if (entrusted.value == null || self.value == null) throw new Error('请选择是否委托生产和是否自行生产')
   if (entrusted.value && !enterpriseIds.value.length) throw new Error('委托生产为是时必须填写受托企业')
 }
 validateChangeTextValues(values)
 if (kFileError.value) throw new Error(kFileError.value)
 if (missingDescription.value) throw new Error(missingDescription.value)
 for(const field of changeFields.value)if(!field.key.startsWith('CE_')&&values[field.key]!==String((detail.value as any)[field.prop]??'')&&!values[field.key]?.trim()&&(field.key!=='PRODUCT_NAME'||facts.value.certificateType==='DOMESTIC'))throw new Error(`请填写${field.label}变更值`)
 if(primaryMaterialError.value)throw new Error(primaryMaterialError.value)
 if(facts.value.certificateType==='CE'&&facts.value.notifiedBodyCode!==JSON.parse(initialFacts).notifiedBodyCode&&!facts.value.notifiedBodyCode?.trim())throw new Error('请填写公告机构代码')
 if(facts.value.certificateType==='CE'&&JSON.stringify(facts.value.modelSpecifications)!==JSON.stringify(JSON.parse(initialFacts).modelSpecifications)&&Array.isArray(facts.value.modelSpecifications)){const models=facts.value.modelSpecifications;if(!Array.isArray(models)||!models.length||models.some(m=>!m.trim())||new Set(models.map(m=>m.trim())).size!==models.length)throw new Error('型号必须非空且不能重复');facts.value.modelSpecifications=models.map(m=>m.trim())}
 const data=new FormData(),changes:Record<string,string>={}
 const originalFacts = filing.value ? filingFacts(approvedFacts.value) : JSON.parse(initialFacts)
 const submittedFacts = filing.value ? filingFacts(facts.value) : JSON.parse(JSON.stringify(facts.value))
 // 当前有效性来自详情查询，过期或跨日不构成人工变更。
 for (const row of [originalFacts, submittedFacts]) {
  clearInactiveFdaFields(row)
  delete row.catalogDetailIds
  delete row.projectProduct
  delete row.projectProducts
   if (row.certificateType !== 'FDA' && ['VALID', 'EXPIRED'].includes(row.certificateStatus)) delete row.certificateStatus
 }
 const otherChanged=!filing.value && other.value.trim()!==(originalFacts.otherContentDescription??'').trim()
 if(otherChanged)submittedFacts.otherContentDescription=other.value.trim()

 if(JSON.stringify(originalFacts)!==JSON.stringify(submittedFacts))changes.CERTIFICATE_INFORMATION=JSON.stringify(submittedFacts)
 for(const field of changeFields.value)if(!field.key.startsWith('CE_')&&values[field.key]!==String((detail.value as any)[field.prop]??'')){if(!values[field.key].trim()&&(field.key!=='PRODUCT_NAME'||facts.value.certificateType==='DOMESTIC'))throw new Error(`${field.label}变更值不能为空`);changes[field.key]=values[field.key].trim()}
 if(relation()!==initialRelation){if(entrusted.value===undefined||self.value===undefined)throw new Error('请选择是否委托生产和是否自行生产');const names=entrusted.value ? enterpriseRows() : [];if(entrusted.value&&!names.length)throw new Error('请填写受托企业');changes.PRODUCTION_RELATION='生产关系';data.append('entrustedProduction',String(entrusted.value));data.append('selfProduction',String(self.value));data.append('entrustedEnterprisesJson',JSON.stringify(entrusted.value?names:[]))}
 // 只提交批件的申请被驳回后，该批件尚未归档。重提可沿用或替换，不能把已批准原件算作新变更。
 const hasSupportingFiles = hasDescriptionFiles || !!fdaListingFiles.value.length || retainedKinds.has('FDA_LISTING_SCREENSHOT')
   || (!!props.requestId && !filing.value && !is510k(facts.value) && hasApprovalMaterial.value)
   || (is510k(facts.value) && (files.value.length > 0 || retainedKinds.has('FDA_SE_LETTER')))
   || [attachments,modelSpecificationFiles,technicalRequirementFiles,otherChangeFiles,
     ceProductProofFiles,ceDocFiles,ceIfuFiles,ceOtherFiles].some(list=>list.value.length>0)
   || ['CERTIFICATE_ATTACHMENT','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS',
     'CHANGE_OTHER_FILE','CE_PRODUCT_PROOF_LETTER','CE_DOC','CE_IFU','CE_OTHER_FILE'].some(kind=>retainedKinds.has(kind))
 if(!Object.keys(changes).length&&!otherChanged&&!hasSupportingFiles)throw new Error('请至少修改一项内容')
 // Address and production relation have separate audit entries.
 if(changes.PRODUCTION_ADDRESS&&!changes.PRODUCTION_RELATION){data.append('entrustedProduction',String(entrusted.value));data.append('selfProduction',String(self.value));data.append('entrustedEnterprisesJson',JSON.stringify(entrusted.value?enterpriseRows():[]))}
 if(!Object.keys(changes).length&&hasSupportingFiles){changes.CERTIFICATE_INFORMATION=JSON.stringify(submittedFacts)}
 for(const [key,value]of Object.entries(changes)){data.append('changeTypes',key);data.append(`structuredValues[${key}]`,value)}
 if(otherChanged&&other.value.trim()){data.append('changeTypes','OTHER_CONTENT');data.append('otherDescription',other.value.trim())}
 data.append('expectedRowVersion',String(detail.value.rowVersion))
 if(!filing.value && facts.value.certificateType !== 'FDA'){
  if(!approvalDate.value)throw new Error('请填写变更批件批准日期')
  data.append('approvalDate',approvalDate.value)
 }
 if(files.value[0]?.raw)data.append('file',files.value[0].raw);for(const file of files.value.slice(1)){if(!file.raw)throw new Error('文件内容丢失，请重新选择');data.append('additionalPrimaryFiles',file.raw)}
 if(props.requestId){data.append('sourceRequestId',String(props.requestId));selectedRetained.value.forEach(f=>data.append('retainedFileIds',String(f.id)))}
 for(const [key,list]of [['attachments',attachments.value],['modelSpecificationFiles',modelSpecificationFiles.value],['technicalRequirementFiles',technicalRequirementFiles.value],['otherChangeFiles',otherChangeFiles.value],['fdaListingFiles',fdaListingFiles.value],['fdaIndicationsFiles',fdaIndicationsFiles.value],['fdaSummaryFiles',fdaSummaryFiles.value],['fdaLabelingFiles',fdaLabelingFiles.value],['fdaOtherFiles',fdaOtherFiles.value],['ceProductProofFiles',ceProductProofFiles.value],['ceDocFiles',ceDocFiles.value],['ceIfuFiles',ceIfuFiles.value],['ceOtherFiles',ceOtherFiles.value]] as const)for(const file of list){if(!file.raw)throw new Error('文件内容丢失，请重新选择');data.append(key,file.raw)}
 saving.value=true
 await recovery.send((id, attempt) => submitRegistrationCertificateChange(certificateId, data, id, attempt))
 if (current !== generation) return
 try {
   await draftBar.value?.clear()
 } catch (reason) {
   useMessage().warning('变更已提交，但本机草稿未能清除：' + (reason instanceof Error ? reason.message : String(reason)))
 }
 if (current !== generation) return
 submissionKey.clear();useMessage().success('变更已提交审核');visible.value=false;emit('saved')
 } catch (e) {
   if (current === generation) {
     error.value = e instanceof Error ? e.message : String(e)
     localValidationError.value = !saving.value ? error.value : ''
   }
 } finally {
   saving.value = false
 }
}
trackDraft(() => visible.value && !loading.value && !!detail.value, () => saving.value || loading.value || draftBusy.value, () => ({facts:facts.value,values,entrusted:entrusted.value,self:self.value,enterpriseIds:enterpriseIds.value,approvalDate:approvalDate.value,other:other.value,instructionsOnly:instructionsOnly.value,instructionDate:instructionDate.value,instructionFiles:instructionFiles.value,files:files.value,attachments:attachments.value,modelSpecificationFiles:modelSpecificationFiles.value,technicalRequirementFiles:technicalRequirementFiles.value,otherChangeFiles:otherChangeFiles.value,ceProductProofFiles:ceProductProofFiles.value,ceDocFiles:ceDocFiles.value,ceIfuFiles:ceIfuFiles.value,ceOtherFiles:ceOtherFiles.value,fdaSummaryFiles:fdaSummaryFiles.value,fdaLabelingFiles:fdaLabelingFiles.value,fdaIndicationsFiles:fdaIndicationsFiles.value,fdaOtherFiles:fdaOtherFiles.value,fdaListingFiles:fdaListingFiles.value,retainedFiles:retainedFiles.value}), state => emit('draftState', state))
</script>
<style scoped>
.k-note { color: var(--el-text-color-secondary); font-size: 13px; margin: 0 0 10px; }
.ce-model-change { margin-bottom: 18px; }
.ce-model-change-title { margin-bottom: 8px; color: var(--el-text-color-regular); }
.ce-model-change-row { display: flex; gap: 8px; margin-bottom: 8px; }
</style>
