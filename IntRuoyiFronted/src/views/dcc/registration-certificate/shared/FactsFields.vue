<template>
  <el-collapse v-if="readonly && !approvalReadonly && !isFiling(model) && model.historicalSheet">
    <el-collapse-item :title="'历史导入 · ' + model.historicalSheet + ' 第 ' + model.historicalRow + ' 行'">
      <el-descriptions :column="2" border>
        <el-descriptions-item v-for="(value, label) in model.historicalValues" :key="label" :label="String(label)"><span style="white-space: pre-wrap">{{ value }}</span></el-descriptions-item>
      </el-descriptions>
    </el-collapse-item>
  </el-collapse>
  <el-row :gutter="24" class="certificate-facts-fields">
    <el-col v-if="!isFiling(model) && !approvalReadonly && (!hideEmpty || !readonly || hasFactValue(model.projectCode)) && (!creation || change) && model.ownProduct === false && (!creationSection || creationSection === 'attributes')" :span="12" :xs="24" :md="creationSection ? 8 : 12"><el-form-item label="实际项目代码"><el-input v-model="model.projectCode" :readonly="readonly || lockedFields?.includes('projectCode')" placeholder="填写证件对应的实际项目代码" maxlength="128"/></el-form-item></el-col>
    <el-col v-if="!creationSection" :span="12"><el-form-item label="注册证类型" required><span v-if="approvalReadonly">{{ model.certificateType === 'DOMESTIC' ? '国内' : model.certificateType }}</span><el-select v-else v-model="model.certificateType" @change="model.classification = ''" :disabled="readonly || lockType || lockedFields?.includes('certificateType')"><el-option label="国内" value="DOMESTIC"/><el-option label="CE" value="CE"/><el-option label="FDA" value="FDA"/></el-select></el-form-item></el-col>
    <el-col v-if="!creationSection && (!hideEmpty || !readonly || hasFactValue(model.ownProduct))" :span="12"><el-form-item label="产品归属" required><span v-if="approvalReadonly">{{ model.ownProduct == null ? '未填写' : model.ownProduct ? '瑛泰产品' : '其他' }}</span><el-select v-else v-model="model.ownProduct" :disabled="readonly || lockType || lockedFields?.includes('ownProduct')"><el-option label="瑛泰产品" :value="true"/><el-option label="其他" :value="false"/></el-select></el-form-item></el-col>
    <el-col v-for="field in visibleFields" :key="field" :span="['remark','changeDescription','registrationLink'].includes(field) ? 24 : 12" :xs="creationSection ? 24 : undefined" :sm="['remark','changeDescription','registrationLink'].includes(field) ? 24 : 12" :md="['remark','changeDescription','registrationLink'].includes(field) ? 24 : creationSection ? 8 : 12">
      <el-form-item :required="(['customerName', 'certificateHolder'].includes(field) && model.certificateType === 'FDA' && model.customerHeld === true) || (field === 'kpNumber' && requiresKpNumber(model))  || (!!creationSection && requiredCreationFields.includes(field))" :label="model.certificateType === 'FDA' && field === 'certificateHolder' ? '510(k) / PMA Holder（持证主体）' : field === 'certificateNo' && isFiling(model) ? '备案编号' : historicalRecord && field === 'certificateStatus' ? '证载状态（历史记录）' : readonly && field === 'certificateStatus' ? '证载状态（原记录）' : historicalRecord && field === 'expiryDate' ? '原有效期至' : model.certificateType === 'CE' && field === 'firstObtainedDate' ? 'Initial Issue Date（首次获证日期，可选）' : factLabels[field]">
        <span v-if="approvalReadonly" class="approval-value">{{ approvalDisplay(field) }}</span>
        <span v-else-if="readonly && field === 'certificateStatus'">{{ visualState === 'EXPIRED' ? `已过期（原记录：${certificateStatusLabel(model[field])}）` : certificateStatusLabel(model[field]) }}</span>
        <a v-else-if="readonly && field === 'registrationLink' && model[field]" :href="model[field]" target="_blank" rel="noopener noreferrer">{{ model[field] }}</a>
        <el-select v-else-if="factOptions(field,model.certificateType).length" v-model="model[field]" :disabled="readonly || lockedFields?.includes(field)" clearable><el-option v-for="option in factOptions(field,model.certificateType)" :key="String(option.value)" :label="option.label" :value="option.value"/></el-select>
        <el-date-picker v-else-if="field.endsWith('Date')" v-model="model[field]" :disabled="readonly || lockedFields?.includes(field)" type="date" value-format="YYYY-MM-DD" format="YYYY-MM-DD" clearable/>
        <el-input v-else v-model="model[field]" :readonly="readonly || lockedFields?.includes(field)" :type="['remark','changeDescription','otherContentDescription'].includes(field) ? 'textarea' : 'text'" :maxlength="field === 'remark' ? 1024 : 4096"/>
      </el-form-item>
    </el-col>
    <el-col v-if="model.certificateType === 'CE' && approvalOperation !== 'UPLOAD_CERTIFICATE' && !creation && !hideCeModels && (!hideEmpty || !readonly || hasFactValue(model.modelSpecifications))" :span="24">
      <el-form-item label="型号规格">
        <div class="w-full">
          <span v-if="approvalReadonly" class="approval-value">{{ model.modelSpecifications?.join('；') || '未填写' }}</span>
          <div v-for="(_item, index) in approvalReadonly ? [] : model.modelSpecifications" :key="index" class="flex gap-8px mb-8px">
            <el-input v-model="model.modelSpecifications![index]" :readonly="readonly || lockedFields?.includes('modelSpecifications')" />
            <el-button v-if="!readonly && !lockedFields?.includes('modelSpecifications')" type="danger" @click="model.modelSpecifications?.splice(index, 1)">删除</el-button>
          </div>
          <el-button v-if="!readonly && !lockedFields?.includes('modelSpecifications')" @click="addModelSpecification">添加型号</el-button>
        </div>
      </el-form-item>
    </el-col>
    <el-col v-if="model.certificateType === 'CE' && (!creationSection || creationSection === 'certificate') && (!hideEmpty || !readonly || hasFactValue(model.ceCertificates))" :span="24">
      <el-form-item label="证书Rev.记录">
        <div class="w-full"><el-table :data="model.ceCertificates ?? []" border>
          <el-table-column v-if="model.classification === 'Class III'" label="证书类别" min-width="100"><template #default="{ row }">{{ ceCertificateLabel(row.certificateType) || '未记录' }}</template></el-table-column>
          <el-table-column label="Rev." min-width="100"><template #default="{ row }"><span v-if="approvalReadonly">{{ row.revision || '未填写' }}</span><el-input v-else v-model="row.revision" :readonly="readonly || lockedFields?.includes('ceCertificates')"/></template></el-table-column>
          <el-table-column label="证书编号" min-width="160"><template #default="{ row }"><span v-if="approvalReadonly">{{ row.certificateNo || '未填写' }}</span><el-input v-else v-model="row.certificateNo" :readonly="readonly || lockedFields?.includes('ceCertificates')"/></template></el-table-column>
          <el-table-column label="签发日期（可留空）" min-width="180"><template #default="{ row }"><span v-if="approvalReadonly">{{ row.issueDate || '未填写' }}</span><el-date-picker v-else v-model="row.issueDate" :disabled="readonly || lockedFields?.includes('ceCertificates')" type="date" value-format="YYYY-MM-DD"/></template></el-table-column>
          <el-table-column v-if="!readonly && !lockedFields?.includes('ceCertificates')" label="操作" width="70"><template #default="{ $index }"><el-button link type="danger" @click="model.ceCertificates?.splice($index,1)">删除</el-button></template></el-table-column>
        </el-table><el-button v-if="!readonly && !lockedFields?.includes('ceCertificates')" class="mt-8px" @click="addRevision">添加Rev.记录</el-button></div>
      </el-form-item>
    </el-col>
  </el-row>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { approvalFactFields } from '../approval/fields'
import type { CertificateFacts } from './facts'
import { ceCertificateLabel, isFiling, fieldsFor, creationFieldsFor, factLabels, factOptions, requiresKpNumber, hasFactValue } from './facts'
const model = defineModel<CertificateFacts>({ required: true })
const props = defineProps<{ approvalReadonly?: boolean; approvalOperation?: string; creationSection?: 'attributes' | 'certificate' | 'supplement'; readonly?: boolean; lockType?: boolean; lockedFields?: string[]; historicalRecord?: boolean; creation?: boolean; change?: boolean; visualState?: string; hideCeModels?: boolean; hideNotes?: boolean; hiddenFields?: string[]; hideEmpty?: boolean }>()
const attributeFields = ['certificateHolder', 'classification', 'productNameEn', 'tradeName', 'productCode', 'customerHeld', 'customerName']
const visibleFields = computed(() => {
  if (props.approvalReadonly || isFiling(model.value)) return approvalFactFields(model.value, props.approvalOperation ?? '')
  const fields = [...(props.creation ? creationFieldsFor(model.value.certificateType) : fieldsFor(model.value.certificateType)), ...(model.value.certificateType === 'FDA' && model.value.customerHeld === true ? ['customerName'] : [])].filter(field => !props.change || (field !== 'otherContentDescription' && !(field === 'approvalDate' && model.value.certificateType !== 'FDA')))
  const displayedFields = fields.filter(field => !(field === 'certificateHolder' && model.value.certificateType === 'FDA' && model.value.customerHeld !== true) && !props.hiddenFields?.includes(field) && !(props.hideEmpty && props.readonly && !hasFactValue(model.value[field])) && !(props.hideNotes && ['remark', 'changeDescription', 'otherContentDescription'].includes(field)))
  if (!props.creationSection) return displayedFields
  return displayedFields.filter(field => props.creationSection === 'attributes' ? attributeFields.includes(field) : props.creationSection === 'supplement' ? field === 'remark' : !attributeFields.includes(field) && field !== 'remark')
})
const requiredCreationFields = computed(() => ['classification', ...(model.value.certificateType === 'DOMESTIC' ? ['certificateNo', 'firstObtainedDate', 'effectiveDate', 'expiryDate'] : []), ...(model.value.certificateType === 'CE' ? ['expiryDate'] : []), ...(model.value.certificateType === 'FDA' ? ['submissionType', 'customerHeld', 'approvalLetterStatus', 'factoryRegistrationStatus'] : ['certificateStatus'])])
const certificateStatusLabel = (value: unknown) => ({ VALID: '有效', EXPIRED: '失效', SUSPENDED: '暂停', REVOKED: '撤销' } as Record<string, string>)[String(value)] ?? factOptions('certificateStatus', model.value.certificateType).find(option => option.value === value)?.label ?? '未记录'
const approvalDisplay = (field: string): string => {
  const value = model.value[field]
  if (field === 'certificateStatus') return certificateStatusLabel(value)
  if (value == null || value === '') return '未填写'
  return factOptions(field, model.value.certificateType).find(option => option.value === value)?.label ?? String(value)
}
const addModelSpecification = () => { model.value.modelSpecifications ??= []; model.value.modelSpecifications.push('') }
const addRevision = () => { model.value.ceCertificates ??= []; model.value.ceCertificates.push({revision:'Rev.00'}) }
</script>

<style scoped>
.certificate-facts-fields :deep(.el-form-item__label) { line-height: 20px; align-items: center; }
.approval-value { white-space: pre-wrap; overflow-wrap: anywhere; }
.certificate-facts-fields :deep(.el-input), .certificate-facts-fields :deep(.el-select), .certificate-facts-fields :deep(.el-date-editor.el-input) { width: 100%; }
</style>
