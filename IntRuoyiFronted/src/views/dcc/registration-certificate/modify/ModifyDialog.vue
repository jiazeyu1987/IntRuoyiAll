<template>
  <el-dialog v-model="visible" :title="filing ? '修改备案凭证属性' : '修改注册证属性'" width="860px" :close-on-click-modal="!saving" :show-close="!saving" destroy-on-close>
    <div v-loading="loading">
      <el-alert :title="filing ? '由注册部经理审批，通过前保留原备案信息。生产方式调整请使用变更。' : '提交后由注册部经理审批，通过后生效；审批前原注册证数据保持不变。'" type="info" :closable="false" />
      <el-form v-if="detail" label-width="130px" class="mt-16px">
        <el-form-item label="数据所属公司" required>
          <el-select v-model="companyId" filterable remote :remote-method="searchCompanies" class="w-full">
            <el-option v-for="item in companies" :key="item.id" :value="String(item.id)" :label="item.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品归属" required><el-radio-group v-model="ownProduct"><el-radio :value="true">瑛泰产品</el-radio><el-radio :value="false">其他产品</el-radio></el-radio-group></el-form-item>
        <el-form-item v-if="ownProduct || filing" label="系统项目代码" :required="!filing">
          <el-select v-model="projectIds" multiple filterable remote :remote-method="searchProjects" class="w-full">
            <el-option v-for="item in projects" :key="item.id" :value="String(item.id)" :label="[item.projectCode,item.projectName].filter(Boolean).join(' - ')" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="实际项目代码" required><el-input v-model="projectCode" maxlength="128" /></el-form-item>
        <el-form-item label="选择修改字段">
          <el-select v-model="selectedFactFields" multiple filterable class="w-full" :placeholder="filing ? '选择需要纠正的备案字段' : '选择一个或多个注册证字段'">
            <el-option v-for="field in editableFacts" :key="field" :value="field" :label="labelFor(field)" />
          </el-select>
        </el-form-item>
        <template v-for="field in selectedFactFields" :key="field">
          <el-form-item :label="labelFor(field)">
            <el-select v-if="optionsFor(field).length" v-model="factsChanges[field]" class="w-full" clearable>
              <el-option v-for="option in optionsFor(field)" :key="String(option.value)" :label="option.label" :value="option.value" />
            </el-select>
            <div v-else-if="field === 'ceCertificates'" class="w-full" data-testid="modify-ce-certificates">
              <div v-for="(row, index) in factsChanges.ceCertificates" :key="index" class="ce-certificate-row">
                <el-input v-model="row.revision" aria-label="Rev.版本" placeholder="Rev.版本（必填）" />
                <el-input v-model="row.certificateNo" aria-label="证书编号" placeholder="证书编号" maxlength="128" />
                <el-date-picker v-model="row.issueDate" type="date" aria-label="签发日期" placeholder="签发日期" value-format="YYYY-MM-DD" />
                <el-button type="danger" text @click="factsChanges.ceCertificates.splice(index,1)">删除</el-button>
              </div>
              <el-button @click="factsChanges.ceCertificates.push({revision:''})">添加 Rev. 记录</el-button>
            </div>
            <div v-else-if="field === 'modelSpecifications'" class="w-full" data-testid="modify-ce-models">
              <div v-for="(_, index) in factsChanges.modelSpecifications" :key="index" class="flex gap-8px mb-8px">
                <el-input v-model="factsChanges.modelSpecifications[index]" aria-label="型号规格" placeholder="填写一种型号规格" />
                <el-button type="danger" text @click="factsChanges.modelSpecifications.splice(index,1)">删除</el-button>
              </div>
              <el-button @click="factsChanges.modelSpecifications.push('')">添加型号</el-button>
            </div>
            <el-date-picker v-else-if="field.endsWith('Date')" v-model="factsChanges[field]" type="date" value-format="YYYY-MM-DD" format="YYYY-MM-DD" class="w-full" />
            <el-input v-else-if="field === 'remark' || field === 'changeDescription' || field === 'otherContentDescription'" v-model="factsChanges[field]" type="textarea" maxlength="1024" />
            <el-input v-else v-model="factsChanges[field]" :maxlength="field === 'certificateNo' ? 128 : 4096" />
          </el-form-item>
          <div class="modify-field-diff">
            <div><span>修改前</span>{{ formatAttributeValue(beforeFacts[field],field) }}</div>
            <div><span>修改后</span>{{ formatAttributeValue(factsChanges[field],field) }}</div>
          </div>
        </template>
        <el-form-item label="选择录入字段">
          <el-select v-model="selectedSnapshotFields" multiple filterable class="w-full" placeholder="选择一个或多个原录入字段">
          <el-option v-for="item in snapshotFieldOptions.filter((candidate) => filing ? candidate.key === 'productName' : !candidate.types || candidate.types.includes(certificateType))" :key="item.key" :value="item.key" :label="item.label" />
          </el-select>
        </el-form-item>
        <template v-for="item in selectedSnapshotFields" :key="item">
          <el-form-item :label="snapshotFieldLabel(item)">
            <el-select v-if="item === 'entrustedProduction' || item === 'selfProduction'" v-model="snapshotChanges[item]" class="w-full"><el-option label="是" :value="true"/><el-option label="否" :value="false"/></el-select>
            <el-input v-else v-model="snapshotChanges[item]" :type="['structureComposition','technicalRequirements','intendedUse','entrustedEnterprisesJson'].includes(item) ? 'textarea' : 'text'" :rows="3" maxlength="4096" />
          </el-form-item>
          <div class="modify-field-diff">
            <div><span>修改前</span>{{ formatAttributeValue((detail as any)?.[item],item) }}</div>
            <div><span>修改后</span>{{ formatAttributeValue(snapshotChanges[item],item) }}</div>
          </div>
        </template>
        <el-form-item label="修改原因" required><el-input v-model="reason" type="textarea" maxlength="1024" show-word-limit /></el-form-item>
        <AttributeComparison :before="before" :after="after" />
      </el-form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-16px" />
    </div>
    <template #footer><el-button :disabled="saving" @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" :disabled="loading || resolving || !detail" @click="submit">提交经理审批</el-button></template>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getRegistrationCertificateDetail, getMyRegistrationCertificateUpload, getAttributeCompanies, getAttributeProjects, getAttributeProjectProduct, submitCertificateAttributes, type DccRegistrationCertificateDetailVO, type DccRegistrationCertificateProjectProduct } from '@/api/dcc/registrationCertificate'
import { type CertificateFacts, isFiling, validateFacts, validateCustomerHolder, formatAttributeValue, factLabels, factOptions, fieldsFor, parseFacts } from '../shared/facts'
import { createSubmissionKey } from '../shared/submissionKey'
import AttributeComparison from './AttributeComparison.vue'
const props=defineProps<{modelValue:boolean;certificateId?:number|string;requestId?:number|string}>()
const emit=defineEmits<{ 'update:modelValue':[boolean];saved:[] }>()
const visible=computed({get:()=>props.modelValue,set:(value)=>emit('update:modelValue',value)})
const loading=ref(false),saving=ref(false),resolving=ref(false),error=ref('')
const detail=ref<DccRegistrationCertificateDetailVO>(),companyId=ref(''),ownProduct=ref(true),projectIds=ref<string[]>([]),projectCode=ref(''),reason=ref('')
const companies=ref<any[]>([]),projects=ref<any[]>([]),products=ref<DccRegistrationCertificateProjectProduct[]>([]),before=ref<any>()
const certificateType=ref<'DOMESTIC'|'CE'|'FDA'>('DOMESTIC'),beforeFacts=ref<Record<string,any>>({}),selectedFactFields=ref<string[]>([]),factsChanges=ref<Record<string,any>>({})
const selectedSnapshotFields=ref<string[]>([]),snapshotChanges=ref<Record<string,string>>({})
const snapshotFieldOptions=[{key:'productName',label:'产品中文名称'},{key:'registrantName',label:'注册人名称'},{key:'modelSpecification',label:'型号规格'},{key:'structureComposition',label:'结构组成'},{key:'intendedUse',label:'适用范围 / 预期用途'},{key:'technicalRequirements',label:'产品技术要求'},{key:'residenceAddress',label:'住所 / 持证人地址'},{key:'productionAddress',label:'生产地址'},{key:'entrustedProduction',label:'是否委托生产',types:['DOMESTIC','CE']},{key:'selfProduction',label:'是否自行生产',types:['DOMESTIC','CE']},{key:'entrustedEnterprisesJson',label:'受托企业信息',types:['DOMESTIC','CE']}]
const snapshotFieldLabel=(key:string)=>snapshotFieldOptions.find(item=>item.key===key)?.label??key
const filing = computed(() => isFiling(beforeFacts.value))
const labelFor = (field: string) => filing.value && field === 'certificateNo' ? '备案编号' : factLabels[field] || field
const optionsFor = (field: string) => factOptions(field, certificateType.value)
  .filter(option => field !== 'classification' || option.value !== '第一类')
const customerHeld = computed(() => certificateType.value === 'FDA' &&
  (selectedFactFields.value.includes('customerHeld') ? factsChanges.value.customerHeld : beforeFacts.value.customerHeld) === true)
const editableFacts = computed(() => {
  if (filing.value) return ['certificateNo', 'approvalDate']
  const fields = fieldsFor(certificateType.value)
  if (certificateType.value === 'CE') fields.push('ceCertificates', 'modelSpecifications')
  if (certificateType.value !== 'FDA') return fields
  if (customerHeld.value) fields.push('customerName')
  return fields.filter(field => field !== 'kpNumber' && (field !== 'certificateHolder' || customerHeld.value))
})
watch(selectedFactFields, fields => {
  for (const key of fields) {
    if (Object.prototype.hasOwnProperty.call(factsChanges.value, key)) continue
    const original = beforeFacts.value[key]
    if (key === 'ceCertificates') factsChanges.value[key] = (original ?? []).map((row: object) => ({...row}))
    else if (key === 'modelSpecifications') factsChanges.value[key] = [...(original ?? [])]
    else factsChanges.value[key] = original
  }
})
watch(customerHeld, held => {
  if (held || loading.value || certificateType.value !== 'FDA') return
  selectedFactFields.value = selectedFactFields.value.filter(field => !['customerName', 'certificateHolder'].includes(field))
  delete factsChanges.value.customerName
  delete factsChanges.value.certificateHolder
})
const submissionKey=createSubmissionKey('DCC-REG-CERT-MODIFY')
const after=computed(()=>({ownerCompanyName:companies.value.find(c=>String(c.id)===companyId.value)?.name,ownProduct:ownProduct.value,projectCodeIds:filing.value||ownProduct.value?projectIds.value:[],projectCode:filing.value||ownProduct.value?undefined:projectCode.value,products:filing.value||ownProduct.value?products.value:[],projectLabels:projects.value.filter(p=>projectIds.value.includes(String(p.id))).map(p=>p.projectCode).join('、')}))
const searchCompanies=async(keyword='')=>{try{const rows=await getAttributeCompanies(keyword);companies.value=[...new Map([...companies.value.filter(c=>String(c.id)===companyId.value),...rows].map(c=>[String(c.id),c])).values()]}catch(e){error.value=String(e)}}
const searchProjects=async(keyword='')=>{try{const rows=await getAttributeProjects({keyword});projects.value=[...new Map([...projects.value.filter(p=>projectIds.value.includes(String(p.id))),...rows].map(p=>[String(p.id),p])).values()]}catch(e){error.value=String(e)}}
let generation=0,productGeneration=0
watch([projectIds,ownProduct],async()=>{
 const run=++productGeneration;products.value=[];resolving.value=true
 try{if(!filing.value && !ownProduct.value)return;const rows=await Promise.all(projectIds.value.map(getAttributeProjectProduct));if(run!==productGeneration)return;const bound=rows.filter((p):p is DccRegistrationCertificateProjectProduct=>p!==null);if(new Set(bound.map(p=>String(p.productCatalogId))).size!==bound.length)throw new Error('多个项目指向同一产品，请仅保留一个项目');products.value=bound}
 catch(e){if(run===productGeneration)error.value=e instanceof Error?e.message:String(e)}finally{if(run===productGeneration)resolving.value=false}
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
  certificateType.value=facts.certificateType;beforeFacts.value={...facts};
  const savedChanges=frozen?.input?.factsChanges??{};selectedFactFields.value=Object.keys(savedChanges);factsChanges.value={...savedChanges}
  const savedSnapshotChanges=frozen?.input?.snapshotChanges??{};selectedSnapshotFields.value=Object.keys(savedSnapshotChanges);snapshotChanges.value={...savedSnapshotChanges}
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
const hasRequiredInfo = computed(() => !!companyId.value && !!reason.value.trim() &&
  (filing.value || (ownProduct.value ? projectIds.value.length > 0 : !!projectCode.value.trim())))
watch(hasRequiredInfo, complete => {
  if (complete && ['请填写公司和修改原因','请填写公司、项目代码和修改原因'].includes(error.value)) error.value = ''
}, { flush: 'sync' })
const submit=async()=>{
 error.value='';if(!detail.value)return
 try{
  if (!hasRequiredInfo.value) throw new Error(filing.value ? '请填写公司和修改原因' : '请填写公司、项目代码和修改原因')
  saving.value=true
  const factsChangesPayload=Object.fromEntries(selectedFactFields.value.map(field=>[field,factsChanges.value[field] ?? null]))
  if (certificateType.value === 'FDA') {
    validateCustomerHolder({ ...beforeFacts.value, ...factsChangesPayload })
    if (factsChangesPayload.customerHeld === false) {
      factsChangesPayload.customerName = null
      factsChangesPayload.certificateHolder = null
    }
  }
  if (certificateType.value === 'CE' && ('ceCertificates' in factsChangesPayload || 'modelSpecifications' in factsChangesPayload)) {
    const next: CertificateFacts = { ...beforeFacts.value, ...factsChangesPayload, certificateType: certificateType.value, ownProduct: ownProduct.value }
    validateFacts(next)
    if ('modelSpecifications' in factsChangesPayload) factsChangesPayload.modelSpecifications = next.modelSpecifications
  }
  const snapshotChangesPayload=Object.fromEntries(selectedSnapshotFields.value.map((field)=>[field,snapshotChanges.value[field]??'']))
  if (filing.value) {
    if (factsChangesPayload.certificateNo != null) factsChangesPayload.certificateNo = factsChangesPayload.certificateNo.trim()
    validateFacts({ ...beforeFacts.value, ...factsChangesPayload, certificateType: certificateType.value, ownProduct: ownProduct.value })
    if ('productName' in snapshotChangesPayload) snapshotChangesPayload.productName = snapshotChangesPayload.productName.trim()
    if ('productName' in snapshotChangesPayload && (!snapshotChangesPayload.productName.trim() || snapshotChangesPayload.productName.trim().length > 255))
      throw new Error('请填写不超过255个字符的产品名称')
  }
  await submitCertificateAttributes(detail.value.certificateId,{expectedRowVersion:detail.value.rowVersion,ownerCompanyId:companyId.value,ownProduct:ownProduct.value,projectCodeIds:filing.value||ownProduct.value?projectIds.value:[],projectCode:filing.value||ownProduct.value?undefined:projectCode.value.trim(),reason:reason.value.trim(),sourceRequestId:props.requestId,factsChanges:factsChangesPayload,snapshotChanges:snapshotChangesPayload},submissionKey.get())
  submissionKey.clear()
  useMessage().success('已提交注册部经理审批');visible.value=false;emit('saved')
 }catch(e){error.value=e instanceof Error?e.message:String(e)}finally{saving.value=false}
}
</script>
<style scoped>
.ce-certificate-row {
  display: grid;
  grid-template-columns: 124px minmax(0, 1fr) 170px auto;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.ce-certificate-row :deep(.el-date-editor.el-input) { width: 100%; }
.modify-field-diff {
  display: grid;
  gap: 6px;
  margin: -10px 0 18px 130px;
  padding: 8px 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-size: 13px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.modify-field-diff > div { display: grid; grid-template-columns: 54px minmax(0, 1fr); }
.modify-field-diff span { color: var(--el-text-color-secondary); }
.modify-field-diff > div:last-child { color: var(--el-color-primary); }
@media (max-width: 760px) {
  .ce-certificate-row { grid-template-columns: 1fr 1fr; }
  .modify-field-diff { margin-left: 0; }
}
</style>
