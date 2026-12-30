<template>
  <component
    :is="embedded ? InlineFormFrame : ElDialog"
    v-model="dialogVisible"
    class="registration-certificate-renewal-dialog"
    data-testid="registration-certificate-renewal-dialog"
    destroy-on-close
    :close-on-click-modal="!saving"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    title="延续注册证"
    width="860px"
    @closed="handleClosed"
  >
    <el-descriptions v-if="certificate" :column="2" border class="mb-16px">
      <el-descriptions-item label="证件编号">{{ currentNumbers }}</el-descriptions-item>
      <el-descriptions-item label="产品">{{ currentProductName }}</el-descriptions-item>
      <el-descriptions-item v-if="projectText" label="系统项目代码" :span="2">{{ projectText }}</el-descriptions-item>
      <el-descriptions-item label="当前生效日">{{ formatRegistrationCertificateDate(certificate.effectiveDate) }}</el-descriptions-item>
      <el-descriptions-item label="当前有效期">{{ formatRegistrationCertificateDate(certificate.expiryDate) }}</el-descriptions-item>
    </el-descriptions>

    <el-alert
      v-if="retry" type="info" class="mb-16px" :closable="false"
      :title="'重提申请 ' + retry.id + '。请核对日期并重新选择本次材料。' + (retry.originalName ? '原主件为 ' + retry.originalName : '')" />
    <el-form
      ref="formRef"
      class="registration-certificate-renewal-dialog__form"
      :model="form"
      :rules="rules"
      label-width="128px"
      data-testid="registration-certificate-renewal-form"
      @submit.prevent
    >
      <el-row :gutter="24">
        <el-col :span="12" :xs="24">
          <el-form-item label="批准日期" prop="approvalDate">
            <el-date-picker
              v-model="form.approvalDate"
              clearable
              format="YYYY-MM-DD"
              placeholder="请选择日期"
              type="date"
              value-format="YYYY-MM-DD"
              @change="revalidateRenewalDateFields"
            />
          </el-form-item>
        </el-col>
        <el-col v-if="!isCeRenewal" :span="12" :xs="24">
          <el-form-item label="生效日期" prop="effectiveDate" class="is-required">
            <el-date-picker
              v-model="form.effectiveDate"
              clearable
              format="YYYY-MM-DD"
              placeholder="请选择日期"
              type="date"
              value-format="YYYY-MM-DD"
              @change="revalidateRenewalDateFields"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12" :xs="24">
          <el-form-item label="有效期至" prop="expiryDate">
            <el-date-picker
              v-model="form.expiryDate"
              :disabled="!isCeRenewal"
              clearable
              format="YYYY-MM-DD"
              placeholder="请选择日期"
              type="date"
              value-format="YYYY-MM-DD"
              @change="revalidateRenewalDateFields"
            />
          </el-form-item>
        </el-col>
        <el-col v-if="!isCeRenewal && nextEffective" :span="24" class="mb-16px">
          <el-alert
            :type="renewalDifference ? 'warning' : 'info'" :closable="false"
            :title="'原证到期次日为 ' + nextEffective + '，按原到期日加五年计算，新有效期至 ' + form.expiryDate + '。' + renewalDifference" />
        </el-col>
        <el-col v-if="!isCeRenewal" :span="12" :xs="24">
          <el-form-item label="产品分类是否变更" prop="categoryChanged">
            <el-select
              v-model="form.categoryChanged"
              placeholder="请选择"
              @change="handleCategoryChanged"
            >
              <el-option label="否" :value="false" />
              <el-option label="是" :value="true" />
            </el-select>
          </el-form-item>
        </el-col>
        <template v-if="!isCeRenewal && form.categoryChanged">
          <el-col :span="12" :xs="24">
            <el-form-item label="注册证号" prop="certificateNo" required>
              <el-input
                v-model="form.certificateNo"
                clearable
                maxlength="128"
                placeholder="请输入延续后的注册证号"
              />
            </el-form-item>
          </el-col>
        </template>
        <el-col :span="12" :xs="24">
          <el-form-item label="产品分类" prop="classification" required>
            <el-select
              v-model="form.classification"
              :disabled="!isCeRenewal && !form.categoryChanged"
              placeholder="请选择产品分类"
              data-testid="registration-certificate-renewal-classification"
            >
              <el-option
                v-for="option in classificationOptions(currentFacts?.certificateType).filter(item => item !== '第一类')"
                :key="option"
                :label="option"
                :value="option"
              />
            </el-select>
            <span v-if="form.classification && !isStandardClassification(currentFacts?.certificateType, form.classification)">
              原分类为“{{ form.classification }}”，请重新选择产品分类
            </span>
          </el-form-item>
        </el-col>
        <el-col :span="24" :xs="24">
          <div v-if="isCeRenewal" class="certificate-creation-dialog mb-20px">
            <CreationFactsFields v-model="ceFacts" section="certificate" ce-table-only approved />
          </div>
          <div class="upload-material-grid">
            <el-form-item class="renewal-primary" label="延续注册证文件" label-position="top" required>
              <el-upload
                class="renewal-primary__picker"
                v-model:file-list="fileList"
                action="#"
                :auto-upload="false"
                :limit="1"
                :on-change="handleFileChange"
                :on-remove="handleFileRemove"
                accept=".pdf,.doc,.docx,.png,.jpg,.jpeg"
                data-testid="registration-certificate-renewal-file"
              >
                <el-button>
                  <Icon icon="ep:upload" class="mr-5px" />选择文件
                </el-button>
              </el-upload>
            </el-form-item>
            <OptionalCeMaterials v-if="isCeRenewal" v-model:doc="ceDocFiles" v-model:ifu="ceIfuFiles" v-model:other="ceOtherFiles"/>
            <div v-else class="upload-category">
              <div class="upload-category__heading">补充材料 <span class="upload-category__hint">支持多选或拖拽</span></div>
              <div class="upload-category__rows">
                <UploadMaterialSlot grouped v-model="domesticModelFiles" title="型号规格表" hint="选传，支持多个文件"/>
                <UploadMaterialSlot grouped v-model="domesticTechnicalFiles" title="技术要求" hint="选传，支持多个文件"/>
                <UploadMaterialSlot grouped v-model="domesticInstructionFiles" title="说明书" hint="选传，支持多个文件"/>
                <UploadMaterialSlot grouped v-model="domesticOtherFiles" title="其他" hint="选传，支持多个文件"/>
              </div>
            </div>
          </div>
        </el-col>
        <el-col v-if="!isCeRenewal" :span="24"><el-alert title="生效日期决定换证时间；延续获批日期之前的历史批件在换证时失效，同日及之后仍有效的批件继续使用。" type="info" :closable="false" /></el-col>
      </el-row>
    </el-form>

    <el-alert v-if="submitError" :title="submitError" type="error" show-icon :closable="false" />

    <template #footer>
      <el-button :disabled="saving" @click="embedded ? emit('cancel') : dialogVisible = false">取消</el-button>
      <el-button v-if="recovery.uncertain.value" :loading="recovery.checking.value" type="primary" @click="recovery.verify">{{ recovery.state.value === 'UPLOADING' ? '上传中，正在核实' : '核实上传结果' }}</el-button>
      <el-button v-else :loading="saving" type="primary" @click="submit">提交审批</el-button>
    </template>
  </component>
</template>

<script setup lang="ts">
import { trackDraft, type DraftState } from '../shared/draftState'
import { addNaturalYears } from '../shared/validityDates'
import { ElDialog } from 'element-plus'
import InlineFormFrame from '../shared/InlineFormFrame.vue'
import UploadMaterialSlot from '../shared/UploadMaterialSlot.vue'
import OptionalCeMaterials from '../shared/OptionalCeMaterials.vue'
import {
  submitRegistrationCertificateRenewal,
  type DccRegistrationCertificatePageItemVO
} from '@/api/dcc/registrationCertificate'
import { useInterruptedSubmission } from '../shared/interruptedSubmission'
import { createSubmissionKey } from '../shared/submissionKey'
const submissionKey = createSubmissionKey('DCC-REG-CERT-RENEWAL')
import { isFiling, parseFacts, classificationOptions, isStandardClassification, emptyFacts, ceRecordError, type CertificateFacts, systemProjectText } from '../shared/facts'
import CreationFactsFields from '../upload/CreationFactsFields.vue'
import { computed, reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules, UploadFile, UploadFiles, UploadUserFile } from 'element-plus'
import {
  formatRegistrationCertificateDate,
  resolveRegistrationCertificateUserMessage
} from '../shared/state'

defineOptions({ name: 'RegistrationCertificateRenewalDialog' })

const props = defineProps<{
  embedded?: boolean
  retry?: { id: number | string; approvalDate: string; effectiveDate?: string; expiryDate: string;
    categoryChanged?: boolean; classification?: string; certificateNo?: string; originalName?: string; ceCertificatesJson?: string }
  modelValue: boolean
  certificate?: Pick<DccRegistrationCertificatePageItemVO, 'certificateId' | 'rowVersion' | 'versionId' | 'productName' | 'effectiveDate' | 'expiryDate' | 'factsJson' | 'certificateNo' | 'projectCode'>
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  saved: []
  cancel: []; draftState: [DraftState]
}>()

const message = useMessage()
const formRef = ref<FormInstance>()
const saving = ref(false)
const submitError = ref('')
const fileList = ref<UploadUserFile[]>([])
const selectedFile = ref<File | null>(null)
const domesticModelFiles=ref<UploadUserFile[]>([]),domesticTechnicalFiles=ref<UploadUserFile[]>([]),domesticOtherFiles=ref<UploadUserFile[]>([]),domesticInstructionFiles=ref<UploadUserFile[]>([])
const ceProductProofFiles = ref<UploadUserFile[]>([])
const ceDocFiles = ref<UploadUserFile[]>([])
const ceIfuFiles = ref<UploadUserFile[]>([])
const ceOtherFiles = ref<UploadUserFile[]>([])
const ceFacts = ref<CertificateFacts>(emptyFacts())
let formGeneration = 0
const RENEWAL_DATE_ORDER_MESSAGE = '注册证日期顺序不正确：批准日期不能晚于生效日期，生效日期必须早于有效期至'
const RENEWAL_APPROVAL_DATE_MESSAGE = '批准日期不能晚于当前日期'

const form = reactive({
  approvalDate: '',
  effectiveDate: '',
  expiryDate: '',
  categoryChanged: false,
  certificateNo: '',
  classification: ''
})

const certificate = computed(() => props.certificate)
const currentFacts = computed(() => certificate.value ? parseFacts(certificate.value.factsJson) : undefined)
const projectText = computed(() => systemProjectText(currentFacts.value, certificate.value?.projectCode))
const isCeRenewal = computed(() => currentFacts.value?.certificateType === 'CE')
watch(() => form.classification, value => { if (isCeRenewal.value) ceFacts.value.classification = value })
const currentCertificateNo = computed(() => {
  if (!certificate.value) return ''
  const facts = parseFacts(certificate.value.factsJson)
  return facts.certificateType === 'CE'
    ? facts.ceCertificates?.at(-1)?.certificateNo ?? ''
    : certificate.value.certificateNo
})
const currentProductName = computed(() => {
  const names = [currentFacts.value?.productNameEn?.trim(), certificate.value?.productName?.trim()]
  return [...new Set(names.filter(Boolean))].join(' · ')
})
const currentNumbers = computed(() => isCeRenewal.value
  ? currentFacts.value?.ceCertificates?.map(row => row.certificateNo).filter(Boolean).join('、') || certificate.value?.certificateNo
  : currentCertificateNo.value)
const originalExpiry = computed(() => formatRegistrationCertificateDate(certificate.value?.expiryDate))
const nextEffective = computed(() => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(originalExpiry.value) || isCeRenewal.value) return ''
  const next = new Date(originalExpiry.value + 'T00:00:00Z')
  next.setUTCDate(next.getUTCDate() + 1)
  return next.toISOString().slice(0, 10)
})
const renewalDifference = computed(() => {
  if (!form.effectiveDate || !nextEffective.value || form.effectiveDate === nextEffective.value) return ''
  const difference = form.effectiveDate < nextEffective.value ? '与原证有效期重叠' : '与原证有效期之间存在空档'
  return '所填生效日 ' + form.effectiveDate + ' ' + difference + '，请核对。'
})

const renewalInputs = reactive({ fileList, selectedFile, domesticModelFiles, domesticInstructionFiles,
  domesticTechnicalFiles, domesticOtherFiles, ceProductProofFiles, ceDocFiles, ceIfuFiles, ceOtherFiles, ceFacts })
const recovery = useInterruptedSubmission(submissionKey, () => props.modelValue && !!props.certificate,
  () => ['renewal', props.retry?.id, props.certificate?.certificateId, props.certificate?.versionId, props.certificate?.rowVersion],
  () => ({ ...renewalInputs, fields: form }),
  () => { dialogVisible.value = false; emit('saved') })
const recoverRenewal = () => recovery.restore(({ fields, ...draft }) => {
  Object.assign(form, fields)
  Object.assign(renewalInputs, draft)
})
watch(() => [props.modelValue, props.certificate, props.retry], (_, previous) => {
  if (previous) resetForm()
  ++formGeneration
  if (!props.modelValue || !props.certificate) return
  const retry = props.retry
  form.classification = currentFacts.value?.classification ?? ''
  if (!isCeRenewal.value && nextEffective.value) form.expiryDate = addNaturalYears(originalExpiry.value, 5)
  if (isCeRenewal.value) {
    ceFacts.value = JSON.parse(JSON.stringify(currentFacts.value))
    form.certificateNo = currentCertificateNo.value
  }
  if (!retry) return recoverRenewal()
  form.approvalDate = retry.approvalDate ?? ''
  if (isCeRenewal.value) form.expiryDate = retry.expiryDate ?? ''
  else {
    form.effectiveDate = retry.effectiveDate ?? ''
    form.categoryChanged = !!retry.categoryChanged
  }
  if (isCeRenewal.value || form.categoryChanged) {
    form.certificateNo = retry.certificateNo ?? ''
    form.classification = retry.classification ?? form.classification
  }
  if (isCeRenewal.value && retry.ceCertificatesJson) ceFacts.value.ceCertificates = JSON.parse(retry.ceCertificatesJson)
  return recoverRenewal()
}, { immediate: true })

const dialogVisible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

function currentLocalDateText() {
  const now = new Date()
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function isRenewalDateOrderValid() {
  if (isCeRenewal.value) return !form.approvalDate || !form.expiryDate || form.approvalDate < form.expiryDate
  if (!form.approvalDate || !form.effectiveDate || !form.expiryDate) {
    return true
  }
  return !(form.approvalDate > form.effectiveDate || form.effectiveDate >= form.expiryDate)
}

function isRenewalApprovalDateInFuture() {
  if (!form.approvalDate) {
    return false
  }
  return form.approvalDate > currentLocalDateText()
}

function validateRenewalDateOrder(
  _rule: unknown,
  _value: unknown,
  callback: (error?: Error) => void
) {
  if (!isRenewalDateOrderValid()) {
    callback(new Error(RENEWAL_DATE_ORDER_MESSAGE))
    return
  }
  callback()
}

function validateRenewalApprovalDate(
  _rule: unknown,
  _value: unknown,
  callback: (error?: Error) => void
) {
  if (isRenewalApprovalDateInFuture()) {
    callback(new Error(RENEWAL_APPROVAL_DATE_MESSAGE))
    return
  }
  callback()
}

const revalidateRenewalDateFields = () => {
  void formRef.value?.validateField(['approvalDate', 'effectiveDate', 'expiryDate'], () => undefined)
}

const rules = reactive<FormRules>({
  approvalDate: [
    { required: true, message: '请选择批准日期', trigger: 'change' },
    { validator: validateRenewalDateOrder, trigger: 'change' },
    { validator: validateRenewalApprovalDate, trigger: 'change' }
  ],
  effectiveDate: [
    { validator: (_rule, value, callback) => callback(!isCeRenewal.value && !value ? new Error('请选择生效日期') : undefined), trigger: ['blur', 'change'] },
    { validator: validateRenewalDateOrder, trigger: 'change' }
  ],
  expiryDate: [
    { required: true, message: '请选择有效期至', trigger: 'change' },
    { validator: validateRenewalDateOrder, trigger: 'change' }
  ],
  categoryChanged: [{ required: true, message: '请选择产品分类是否变更', trigger: 'change' }],
  certificateNo: [
    {
      validator: (_rule, value: string, callback) => {
        if (!isCeRenewal.value && form.categoryChanged && !value?.trim()) {
          callback(new Error('请输入延续后的注册证号'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  classification: [
    {
      validator: (_rule, value: string, callback) => {
        if (value === '第一类' || !isStandardClassification(currentFacts.value?.certificateType, value)) {
          callback(new Error(!isCeRenewal.value && !form.categoryChanged ? '原分类不符合标准，请选择分类变更并重新选择产品分类' : '请选择产品分类'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
})

const resetForm = () => {
  ++formGeneration
  submissionKey.clear()
  submitError.value = ''
  domesticInstructionFiles.value = []
  form.approvalDate = ''
  form.effectiveDate = ''
  form.expiryDate = ''
  form.categoryChanged = false
  form.certificateNo = ''
  form.classification = ''
  ceFacts.value = emptyFacts()
  fileList.value = []
  selectedFile.value = null
  domesticModelFiles.value=[];domesticTechnicalFiles.value=[];domesticOtherFiles.value=[]
  ceProductProofFiles.value = []
  ceDocFiles.value = []
  ceIfuFiles.value = []
  ceOtherFiles.value = []
  formRef.value?.clearValidate()
}

const handleClosed = () => {
  if (!props.modelValue) resetForm()
}

const handleFileChange = (uploadFile: UploadFile, uploadFiles: UploadFiles) => {
  selectedFile.value = uploadFile.raw ?? null
  fileList.value = uploadFiles as UploadUserFile[]
}

const handleFileRemove = () => {
  selectedFile.value = null
  fileList.value = []
}

const handleCategoryChanged = () => {
  if (!form.categoryChanged) {
    form.certificateNo = ''
    form.classification = currentFacts.value?.classification ?? ''
    formRef.value?.clearValidate(['certificateNo', 'classification'])
  }
}

const submit = async () => {
  if (saving.value || !props.modelValue) return
  saving.value = true
  try {
    await submitRenewal(formGeneration)
  } finally {
    saving.value = false
  }
}

const submitRenewal = async (request: number) => {
  submitError.value = ''
  if (isFiling(currentFacts.value) || form.classification === '第一类') {
    submitError.value = '备案凭证不办理延续'
    return
  }
  if (props.certificate && parseFacts(props.certificate.factsJson).certificateType === 'FDA') {
    submitError.value = 'FDA不适用到期延续，请通过变更办理批准信函或产品资料更新'
    return
  }
  if (!formRef.value) return
  const valid = await formRef.value.validate(() => undefined)
  if (!valid || request !== formGeneration || !props.modelValue) return
  if (!props.certificate) {
    message.error('缺少当前注册证行，无法提交延续申请')
    return
  }
  if (!isCeRenewal.value && nextEffective.value && form.expiryDate !== addNaturalYears(originalExpiry.value, 5)) {
    submitError.value = '延续到期日应为原证到期日加五年，请重新核对'
    return
  }
  if (!selectedFile.value) {
    message.error('请先选择延续注册证文件')
    return
  }
  if (!isRenewalDateOrderValid()) {
    message.error(RENEWAL_DATE_ORDER_MESSAGE)
    return
  }
  if (isRenewalApprovalDateInFuture()) {
    message.error(RENEWAL_APPROVAL_DATE_MESSAGE)
    return
  }

  if (isCeRenewal.value) {
    const ceError = ceRecordError(ceFacts.value, currentFacts.value)
    if (ceError) { submitError.value = ceError; return }
    form.certificateNo = ceFacts.value.ceCertificates!.at(-1)!.certificateNo!.trim()
  }
  const payload = new FormData()
  if (props.retry) payload.append('sourceRequestId', String(props.retry.id))
  payload.append('approvalDate', form.approvalDate)
  if (!isCeRenewal.value) payload.append('effectiveDate', form.effectiveDate)
  payload.append('expiryDate', form.expiryDate)
  payload.append('expectedRowVersion', String(props.certificate.rowVersion))
  payload.append('currentVersionId', String(props.certificate.versionId))
  if (!isCeRenewal.value) payload.append('categoryChanged', String(form.categoryChanged))
  if (isCeRenewal.value || form.categoryChanged) {
    payload.append('certificateNo', form.certificateNo.trim())
    payload.append('classification', form.classification.trim())
  }
  if (isCeRenewal.value) payload.append('ceCertificatesJson', JSON.stringify(ceFacts.value.ceCertificates))
  payload.append('file', selectedFile.value)
  for (const item of domesticInstructionFiles.value) {
    if (!item.raw) throw new Error('说明书文件内容丢失，请重新选择')
    payload.append('domesticInstructionFiles', item.raw)
  }
  const appendFiles = (key: string, files: UploadUserFile[]) => files.every((item) => {
    if (!item.raw) {
      submitError.value = '文件内容丢失，请重新选择'
      return false
    }
    payload.append(key, item.raw)
    return true
  })
  if (isCeRenewal.value) {
    if (![appendFiles('ceProductProofFiles', ceProductProofFiles.value), appendFiles('ceDocFiles', ceDocFiles.value),
      appendFiles('ceIfuFiles', ceIfuFiles.value), appendFiles('ceOtherFiles', ceOtherFiles.value)].every(Boolean)) return
  } else if (![appendFiles('domesticModelFiles',domesticModelFiles.value),appendFiles('domesticTechnicalFiles',domesticTechnicalFiles.value),appendFiles('domesticOtherFiles',domesticOtherFiles.value)].every(Boolean)) return

  try {
    const certificateId = props.certificate.certificateId
    await recovery.send((id, attempt) => submitRegistrationCertificateRenewal(certificateId, payload, id, attempt))
    if (request !== formGeneration) return
    submissionKey.clear()
    message.success('延续注册证已提交注册部经理审批')
    dialogVisible.value = false
    emit('saved')
  } catch (error) {
    if (request !== formGeneration) return
    const messageText = resolveRegistrationCertificateUserMessage(error, '提交延续申请失败')
    submitError.value = messageText.includes('流程定义不存在')
      ? '未找到注册证延续审批流程。请联系流程配置负责人核对延续流程及业务绑定后重试。'
      : messageText
  }
}
trackDraft(() => dialogVisible.value && !!certificate.value, () => saving.value, () => ({form,ceFacts:ceFacts.value,fileList:fileList.value,domesticModelFiles:domesticModelFiles.value,domesticTechnicalFiles:domesticTechnicalFiles.value,domesticInstructionFiles:domesticInstructionFiles.value,domesticOtherFiles:domesticOtherFiles.value,ceProductProofFiles:ceProductProofFiles.value,ceDocFiles:ceDocFiles.value,ceIfuFiles:ceIfuFiles.value,ceOtherFiles:ceOtherFiles.value}), state => emit('draftState', state))
</script>

<style src="../upload/creationForm.css"></style>
<style lang="scss">
.registration-certificate-renewal-dialog {
  .upload-material-grid {
    margin-bottom: 20px;
  }

  .upload-material-grid > .renewal-primary.el-form-item {
    margin: 0;

    > .el-form-item__label {
      justify-content: flex-start;
      gap: 0;
      width: auto !important;
      margin: 0;
    }

    > .el-form-item__content {
      padding: 14px;
      margin-left: 0 !important;
    }

    .renewal-primary__picker,
    .el-upload {
      display: flex;
      flex: 1 0 auto;
      flex-direction: column;
      justify-content: center;
      width: 100%;
      min-width: 0;
    }

    .el-upload {
      padding-block: 22px;
      box-sizing: border-box;
    }

    .el-upload .el-button {
      border-radius: 8px;
      font-size: 12px;
    }

    .el-upload-list {
      width: 100%;
      margin: 0;
    }

    .el-upload-list__item {
      margin: 8px 0 0;
    }
  }
}
.registration-certificate-renewal-dialog.el-dialog {
  max-width: calc(100vw - 24px);
}

.registration-certificate-renewal-dialog {
  .el-dialog__body {
    max-height: calc(100vh - 180px);
    overflow-y: auto;
    padding: 24px 32px !important;
  }

  .el-dialog__footer {
    padding: 16px 24px 20px;
  }

  .registration-certificate-renewal-dialog__form {
    .el-row {
      row-gap: 4px;
    }

    .el-form-item {
      margin-bottom: 20px;
    }

    .el-form-item__label {
      height: auto;
      padding-right: 12px;
      margin-bottom: 0;
      color: #263247;
      font-weight: 600;
      line-height: 32px;
      white-space: nowrap;
    }

    .el-input,
    .el-select,
    .el-date-editor {
      width: 100%;
    }
  }
}

@media (max-width: 720px) {
  .registration-certificate-renewal-dialog {
    .el-dialog__body {
      padding: 20px 16px !important;
    }

    .registration-certificate-renewal-dialog__form {
      .el-form-item {
        display: block;
      }

      .el-form-item__label {
        width: 100% !important;
        justify-content: flex-start;
        padding-right: 0;
        margin-bottom: 8px;
        line-height: 20px;
      }

      .el-form-item__content {
        margin-left: 0 !important;
      }
    }
  }
}
</style>
