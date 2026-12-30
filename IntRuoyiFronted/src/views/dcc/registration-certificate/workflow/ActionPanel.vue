<template>
  <DownloadRequest
    v-if="requestOpen && certificateId && archives?.length"
    :key="certificateId" :certificate-id="certificateId" :project-code-id="projectCodeId"
    :archives="archives" :initial-ids="selectedDownloadBusinessFileIds" @close="closeRequest"
  />
  <ContentWrap v-if="!initialAccessRequestType || !requestOpen" class="registration-certificate-workflow" data-testid="registration-certificate-workflow-actions">
    <template #header>
      <span>注册证业务操作</span>
    </template>
    <el-alert
      v-if="lastActionError"
      class="registration-certificate-workflow__alert"
      type="error"
      show-icon
      :closable="false"
      :title="lastActionError"
    />
    <el-alert
      v-if="lastActionResult"
      class="registration-certificate-workflow__alert"
      type="success"
      show-icon
      :closable="false"
      :title="lastActionResult"
    />

    <el-tabs v-model="activeAction" class="registration-certificate-workflow__tabs">
      <el-tab-pane v-if="!props.readOnly && (!props.certificateStatus || props.certificateStatus === 'DRAFT')" label="草稿维护" name="draft">
        <div data-testid="registration-certificate-draft-action" class="registration-certificate-workflow__panel">
          <el-form :model="draftForm" inline data-testid="registration-certificate-draft-form">
            <el-form-item label="所属公司"><el-input v-model="draftForm.ownerCompanyId" aria-label="公司 ID" /></el-form-item>
            <el-form-item label="产品"><el-input v-model="draftForm.productMasterId" aria-label="产品 ID" /></el-form-item>
            <el-form-item label="项目代码"><el-input v-model="draftForm.projectCodeId" aria-label="项目代码 ID（可选）" /></el-form-item>
            <el-form-item v-if="!draftFiling" label="首次获证"><el-date-picker v-model="draftForm.firstObtainedDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
            <el-form-item label="注册证号"><el-input v-model="draftForm.certificateNo" /></el-form-item>
            <el-form-item label="批准日期"><el-date-picker v-model="draftForm.approvalDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
            <el-form-item v-if="!draftFiling" label="生效日期"><el-date-picker v-model="draftForm.effectiveDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
            <el-form-item v-if="!draftFiling" label="有效期至"><el-date-picker disabled :model-value="draftExpiry" type="date" value-format="YYYY-MM-DD" /></el-form-item>
            <el-form-item label="类别"><el-select v-model="draftForm.classification" placeholder="请选择产品分类">
              <el-option v-for="value in classificationOptions('DOMESTIC')" :key="value" :label="value" :value="value" />
            </el-select></el-form-item>
            <el-form-item label="备注">
              <el-input v-model="draftForm.remark" maxlength="1024" show-word-limit />
            </el-form-item>
          </el-form>
          <el-button type="primary" :loading="submitting" @click="handleCreateDraft">创建草稿</el-button>
          <el-button :loading="submitting" @click="handleUpdateDraft">更新草稿</el-button>
          <el-button type="danger" plain :loading="submitting" @click="handleDeleteDraft">删除草稿</el-button>
        </div>
      </el-tab-pane>
      <el-tab-pane v-if="!props.readOnly && (!props.certificateStatus || props.certificateStatus === 'DRAFT')" label="正式化" name="formalize">
        <div data-testid="registration-certificate-formalize-action" class="registration-certificate-workflow__panel">
          <el-button type="primary" :loading="submitting" @click="handleFormalize">正式化</el-button>
        </div>
      </el-tab-pane>
      <el-tab-pane v-if="!props.readOnly && props.certificateStatus !== 'DRAFT'" label="延续" name="renewal">
        <div data-testid="registration-certificate-renewal-action" class="registration-certificate-workflow__panel">
          <el-button type="warning" plain :loading="submitting" @click="handleVoidRenewal">作废延续候选</el-button>
        </div>
      </el-tab-pane>
      <el-tab-pane label="访问申请" name="access">
        <div data-testid="registration-certificate-access-request-action" class="registration-certificate-workflow__panel">
          <el-radio-group v-model="accessRequestType" aria-label="访问申请类型">
            <el-radio-button value="VIEW_OLD_CERTIFICATE">查看旧证</el-radio-button>
            <el-radio-button value="DOWNLOAD_FILE">下载文件</el-radio-button>
          </el-radio-group>
          <p>审批通过后，可长期重复{{ accessRequestType === 'DOWNLOAD_FILE' ? '下载获批文件' : '查看该证的旧版本' }}，无需再次申请。授权撤销或不再满足访问条件后不可使用。</p>
          <el-button v-if="accessRequestType === 'DOWNLOAD_FILE'" type="primary" @click="requestOpen = true">
            选择申请材料
          </el-button>
          <el-button v-else type="primary" :loading="submitting" @click="handleSubmitAccessRequest">提交访问申请</el-button>
        </div>
      </el-tab-pane>
    </el-tabs>
  </ContentWrap>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import DownloadRequest from '../download/DownloadRequest.vue'
import type { Id, RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { initialExpiryFromEffectiveDate } from '../shared/validityDates'
import { classificationOptions, isDomesticRegistration } from '../shared/facts'
import { resolveRegistrationCertificateUserMessage } from '../shared/state'
import {
  createRegistrationCertificateDraft,
  updateRegistrationCertificateDraft,
  deleteRegistrationCertificateDraft,
  formalizeRegistrationCertificate,
  voidRegistrationCertificateRenewalCandidate,
  submitRegistrationCertificateAccessRequest,
  type DccRegistrationCertificateDraftReqVO
} from '@/api/dcc/registrationCertificate'
import { generateUUID } from '@/utils'

type DownloadableFileOption = {
  businessFileId: number | string
  fileKind: string
  label: string
}

const props = defineProps<{
  certificateId?: number | string
  versionId?: number | string
  snapshotRevision?: number
  rowVersion?: number
  projectCodeId?: number | string
  businessFileId?: number | string
  archives?: RegistrationArchive[]
  checkedIds?: Id[]
  downloadableFiles?: DownloadableFileOption[]
  initialAccessRequestType?: 'VIEW_OLD_CERTIFICATE' | 'DOWNLOAD_FILE'
  initialDownloadBusinessFileId?: number | string
  initialAction?: 'draft' | 'formalize' | 'renewal' | 'access'
  readOnly?: boolean
  certificateStatus?: string
}>()

const activeAction = ref(props.initialAction || 'draft')
const submitting = ref(false)
const lastActionError = ref('')
const lastActionResult = ref('')
const accessRequestType = ref<'VIEW_OLD_CERTIFICATE' | 'DOWNLOAD_FILE'>(
  props.initialAccessRequestType || 'VIEW_OLD_CERTIFICATE'
)
const pendingVersionId = ref<number | string>()
const emit = defineEmits<{ closeDownload: [submitted: boolean] }>()
const requestOpen = ref(props.initialAccessRequestType === 'DOWNLOAD_FILE')
const closeRequest = (submitted: boolean) => {
  requestOpen.value = false
  emit('closeDownload', submitted)
}

const operationKeys = {
  draftCreate: ref(''),
  draftUpdate: ref(''),
  draftDelete: ref(''),
  formalize: ref(''),
  renewalUpload: ref(''),
  renewalVoid: ref(''),
  accessSubmit: ref('')
}

type IdempotencyOperation = keyof typeof operationKeys

const draftForm = reactive<DccRegistrationCertificateDraftReqVO>({
  ownerCompanyId: '',
  productMasterId: '',
  projectCodeId: '',
  firstObtainedDate: '',
  certificateNo: '',
  effectiveDate: '',
  expiryDate: '',
  classification: '',
  remark: ''
})

const downloadFileOptions = computed<DownloadableFileOption[]>(() => {
  return (props.downloadableFiles ?? []).filter((file) =>
    Boolean(file.businessFileId) && Boolean(file.fileKind)
  )
})

const selectedDownloadBusinessFileIds = computed(() => {
  const selected = new Set(props.checkedIds?.map(String))
  if (props.initialDownloadBusinessFileId) selected.add(String(props.initialDownloadBusinessFileId))
  const visible = downloadFileOptions.value.filter(option => selected.has(String(option.businessFileId)))
    .map(option => option.businessFileId)
  // Another snapshot may hide checked rows. The dialog revalidates them against all authorized versions.
  for (const id of visible) selected.delete(String(id))
  return [...visible, ...selected]
})

const draftFiling = computed(() => draftForm.classification === '第一类')
const draftExpiry = computed(() => isDomesticRegistration({ certificateType: 'DOMESTIC', classification: draftForm.classification }) && draftForm.effectiveDate ? initialExpiryFromEffectiveDate(draftForm.effectiveDate) : '')
const draftPayload = (): DccRegistrationCertificateDraftReqVO => ({
  ...draftForm,
  firstObtainedDate: draftFiling.value ? '' : draftForm.firstObtainedDate,
  effectiveDate: draftFiling.value ? '' : draftForm.effectiveDate,
  expiryDate: draftExpiry.value,
  projectCodeId: draftForm.projectCodeId || undefined,
  remark: (draftForm.remark ?? '').trim() || undefined
})

const getOrCreateIdempotencyKey = (operation: IdempotencyOperation) => {
  const keyRef = operationKeys[operation]
  if (!keyRef.value) {
    keyRef.value = `DCC-REG-CERT-${operation.toUpperCase()}-${generateUUID()}`
  }
  return keyRef.value
}

const resetIdempotencyKey = (operation: IdempotencyOperation) => {
  operationKeys[operation].value = ''
}

const requireCertificateId = () => {
  if (!props.certificateId) {
    throw new Error('未关联注册证主档，无法执行该操作。')
  }
  return props.certificateId
}



const requirePendingVersionId = () => {
  if (!pendingVersionId.value) {
    throw new Error('当前没有系统生成的延续候选，无法执行作废操作。')
  }
  return pendingVersionId.value
}

const requireBusinessFileId = () => {
  return props.businessFileId
}

const requireRowVersion = () => {
  if (!props.rowVersion || props.rowVersion <= 0) {
    throw new Error('缺少当前行版本，无法执行该操作。')
  }
  return props.rowVersion
}

const requireSnapshotRevision = () => {
  if (!props.snapshotRevision || props.snapshotRevision <= 0) {
    throw new Error('缺少快照版本，无法执行该操作。')
  }
  return props.snapshotRevision
}

const runAction = async (
  name: string,
  action: () => Promise<unknown>,
  operation?: IdempotencyOperation
) => {
  submitting.value = true
  lastActionError.value = ''
  lastActionResult.value = ''
  try {
    await action()
    if (operation) resetIdempotencyKey(operation)
    lastActionResult.value = `${name}成功`
  } catch (error) {
    lastActionError.value = resolveRegistrationCertificateUserMessage(error, `${name}失败`)
    throw error
  } finally {
    submitting.value = false
  }
}

const handleCreateDraft = () => runAction('创建草稿', () =>
  createRegistrationCertificateDraft(draftPayload(), getOrCreateIdempotencyKey('draftCreate')), 'draftCreate')

const handleUpdateDraft = () => runAction('更新草稿', () =>
  updateRegistrationCertificateDraft(requireCertificateId(), {
    ...draftPayload(),
    expectedRowVersion: requireRowVersion(),
    expectedSnapshotRevision: requireSnapshotRevision()
  }, getOrCreateIdempotencyKey('draftUpdate')), 'draftUpdate')

const handleDeleteDraft = () => runAction('删除草稿', () =>
  deleteRegistrationCertificateDraft(
    requireCertificateId(),
    requireRowVersion(),
    requireSnapshotRevision(),
    getOrCreateIdempotencyKey('draftDelete')
  ), 'draftDelete')

const handleFormalize = () => runAction('正式化', () =>
  formalizeRegistrationCertificate(requireCertificateId(), {
    expectedRowVersion: requireRowVersion(),
    expectedSnapshotRevision: requireSnapshotRevision(),
    businessFileId: requireBusinessFileId()
  }, getOrCreateIdempotencyKey('formalize')), 'formalize')

const handleVoidRenewal = () => runAction('作废延续候选', () =>
  voidRegistrationCertificateRenewalCandidate(requireCertificateId(), requirePendingVersionId(), {
    expectedRowVersion: requireRowVersion(),
    voidReason: '页面提交的延续候选作废原因'
  }, getOrCreateIdempotencyKey('renewalVoid')), 'renewalVoid')

const handleSubmitAccessRequest = () => runAction('提交访问申请', async () => {
  const requestId = await submitRegistrationCertificateAccessRequest(
    { certificateId: requireCertificateId(), requestType: 'VIEW_OLD_CERTIFICATE', purpose: '页面提交的旧注册证查看申请' },
    getOrCreateIdempotencyKey('accessSubmit')
  )
  return requestId
}, 'accessSubmit')
</script>

<style scoped>
.registration-certificate-workflow__alert {
  margin-bottom: 12px;
}

.registration-certificate-workflow__panel {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.registration-certificate-workflow__panel :deep(.el-input) {
  max-width: 320px;
}


</style>
