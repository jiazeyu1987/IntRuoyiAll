<template>
  <el-card shadow="never" v-loading="loading" data-testid="registration-approval-submission">
    <template #header>
      <div class="request-header">
        <span>{{ isFiling(facts) ? '本次备案凭证申请' : '本次注册证申请材料' }}</span>
        <div v-if="downloadable.length" class="request-download">
          <span v-if="downloadable.length < detail.files.length" class="available-count">
            本单 {{ detail.files.length }} 份，当前可下载 {{ downloadable.length }} 份
          </span>
          <el-button
            v-if="downloadable.length === 1 || canDownloadZip"
            type="primary" :loading="busy === 'all'" :disabled="!!busy" @click="downloadAll"
          >{{ downloadLabel }}</el-button>
        </div>
      </div>
    </template>
    <el-alert v-if="error" type="error" :title="error" :closable="false" show-icon />
    <template v-else-if="detail">
      <el-alert v-if="detail.submission?.historicalApprovalDateSupplement === true" type="warning" :closable="false" title="旧版本批准日期补录：审批只补充该旧版本的缺失日期，旧版仍停用。下方材料为该版原始证件依据。" />
      <el-descriptions v-if="detail.submission?.historicalApprovalDateSupplement === true" :column="2" border>
        <el-descriptions-item label="目标旧版本">第 {{ detail.submission.targetVersionNo }} 版</el-descriptions-item>
        <el-descriptions-item label="原批准日期">缺失</el-descriptions-item>
        <el-descriptions-item label="补录批准日期">{{ detail.submission.approvalDate }}</el-descriptions-item>
        <el-descriptions-item label="补录原因">{{ detail.submission.reason }}</el-descriptions-item>
      </el-descriptions>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="申请状态">{{ statusLabels[detail.status] || detail.status }}</el-descriptions-item>
        <el-descriptions-item label="申请时间（北京时间）">{{ formatRegistrationCertificateDateTime(detail.requestedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="!isFiling(facts)" label="所属公司">{{ detail.submission?.ownerCompanyName || '未填写' }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.submission?.operation === 'MODIFY_CERTIFICATE_ATTRIBUTES'" :label="'申请时的' + productNameLabel">{{ detail.submission.productName || '未记录' }}</el-descriptions-item>
        <el-descriptions-item v-if="!isFiling(facts) && projectText" label="系统项目代码">{{ projectText }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.requestType === 'DOWNLOAD_FILE'" label="注册证名称">{{ detail.submission?.certificateName }}</el-descriptions-item>
        <el-descriptions-item label="申请说明">{{ detail.purpose || '未填写' }}</el-descriptions-item>
        <el-descriptions-item v-if="disposition" label="延续生效规则" :span="2">{{ disposition }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.rejectReason" label="驳回原因">{{ detail.rejectReason }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.withdrawReason" label="撤回原因">{{ detail.withdrawReason }}</el-descriptions-item>
      </el-descriptions>
      <el-descriptions v-if="!isFiling(facts) && detail.submission?.historicalApprovalDateSupplement !== true && detail.submission?.operation === 'CHANGE_CERTIFICATE' && facts?.certificateType !== 'FDA'" :column="2" border class="mt-16px">
        <el-descriptions-item label="本次变更批件批准日">{{ detail.submission?.approvalDate || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="原主证批准日">{{ detail.originalApprovalDate || '未记录' }}</el-descriptions-item>
      </el-descriptions>
      <AttributeComparison v-if="detail.submission?.operation === 'MODIFY_CERTIFICATE_ATTRIBUTES'" :before="detail.submission.before" :after="detail.submission.after" />
      <el-descriptions v-if="catalogSummary" :column="1" border class="mt-16px">
        <el-descriptions-item label="关联产品">{{ catalogSummary }}</el-descriptions-item>
      </el-descriptions>
      <template v-if="canReadCatalog && facts?.catalogDetailIds?.length">
        <div class="mt-16px">{{ detail.submission?.input?.factsChanges?.catalogDetailIds ? '修改前' : '申请时' }}</div>
        <CatalogProductPicker :model-value="facts.catalogDetailIds" :details="detail.catalogDetails" readonly />
      </template>
      <template v-if="canReadCatalog && detail.submission?.input?.factsChanges?.catalogDetailIds">
        <div class="mt-16px">修改后</div>
        <CatalogProductPicker :model-value="detail.submission.input.factsChanges.catalogDetailIds" :details="detail.catalogDetails" readonly />
        <span v-if="!detail.submission.input.factsChanges.catalogDetailIds.length">无关联产品</span>
      </template>
      <el-table v-if="modifiedFactRows.length" :data="modifiedFactRows" border class="mt-16px">
        <el-table-column prop="label" label="修改字段" width="180" />
        <el-table-column label="修改前"><template #default="{row}">{{ display(row.before, row.field) }}</template></el-table-column>
        <el-table-column label="修改后"><template #default="{row}">{{ display(row.after, row.field) }}</template></el-table-column>
      </el-table>
      <el-table v-if="modifiedSnapshotRows.length" :data="modifiedSnapshotRows" border class="mt-16px">
        <el-table-column prop="label" label="修改字段" width="180" />
        <el-table-column label="修改前"><template #default="{row}">{{ display(row.before, row.field) }}</template></el-table-column>
        <el-table-column label="修改后"><template #default="{row}">{{ display(row.after, row.field) }}</template></el-table-column>
      </el-table>
      <el-descriptions v-if="facts && isFiling(facts)" :column="2" border class="mt-16px">
        <el-descriptions-item v-for="field in filingSubmissionFields(facts, detail.submission)" :key="field.key" :label="field.label">
          {{ field.value || '—' }}
        </el-descriptions-item>
      </el-descriptions>
      <el-form v-else-if="facts" class="mt-16px approval-readonly-fields" label-width="140px" inert><FactsFields :model-value="facts" readonly approval-readonly :approval-operation="detail.submission?.operation" /></el-form>
      <el-descriptions v-if="draft && !isFiling(facts)" :column="2" border>
        <el-descriptions-item v-for="(label, key) in visibleDraftLabels" :key="key" :label="label">{{ display(draft[key], key) }}</el-descriptions-item>
      </el-descriptions>
      <el-table v-if="detail.changes.length" :data="detail.changes" border class="mt-16px">
        <el-table-column label="变更事项" width="130"><template #default="{row}">{{ isFiling(facts) && row.itemType === 'CERTIFICATE_INFORMATION' ? '备案凭证信息' : isFiling(facts) && row.itemType === 'PRODUCTION_RELATION' ? '生产方式' : formatRegistrationCertificateChangeType(row.itemType) }}</template></el-table-column>
        <el-table-column label="变更前"><template #default="{row}"><div class="value-text">{{ formatRegistrationCertificateChangeValue(row.itemType,row.beforeValueJson) }}</div></template></el-table-column>
        <el-table-column label="变更后"><template #default="{row}"><div class="value-text">{{ formatRegistrationCertificateChangeValue(row.itemType,row.afterValueJson) }}</div></template></el-table-column>
      </el-table>
      <el-table v-if="!isFiling(facts) || detail.files.length" :data="detail.files" border class="mt-16px" empty-text="本次申请没有文件材料">
        <el-table-column label="材料类型" width="160"><template #default="{row}">{{ certificateMaterialLabel(facts, row.fileKind) }}</template></el-table-column>
        <el-table-column prop="originalName" label="文件名" />
        <el-table-column label="操作" :width="reviewerGrants.size ? 284 : 160">
          <template #default="{ row }">
            <el-button link type="primary" @click="preview(row)">在线查看</el-button>
            <el-button
              v-if="authorized.has(String(row.id))" key="download" link type="primary"
              :disabled="!!busy" :loading="busy === String(row.id)" @click="download(row.id)">下载</el-button>
            <el-button
              v-if="reviewerGrants.get(String(row.id))?.status === 'ACTIVE'" key="revoke" link type="danger"
              :disabled="!!busy" :loading="busy === 'revoke-' + row.id" @click="revokeDownload(row)">撤销下载授权</el-button>
            <span v-else-if="reviewerGrants.get(String(row.id))?.status === 'REVOKED'" class="ml-12px">已撤权</span>
          </template>
        </el-table-column>
      </el-table>
      <el-alert v-if="grantError" type="error" :title="grantError" :closable="false" show-icon />
      <el-alert v-if="downloadError" type="error" :title="downloadError" :closable="false" show-icon />
    </template>
  </el-card>
  <el-dialog v-model="previewOpen" :title="previewName" width="90%" destroy-on-close append-to-body>
    <ProtectedPdfViewer v-if="previewSource" :preview-source="previewSource" />
  </el-dialog>
</template>
<script setup lang="ts">
import { onActivated, onDeactivated } from 'vue'
import CatalogProductPicker from '../shared/CatalogProductPicker.vue'
import AttributeComparison from '../modify/AttributeComparison.vue'
import request from '@/config/axios'
import FactsFields from '../shared/FactsFields.vue'
import { approvalSnapshotFields, filingSubmissionFields, renewalDisposition } from './fields'
import { certificateFactLabel, formatAttributeValue, isFiling, parseFacts, factLabels, factOptions, certificateMaterialLabel, type CertificateType, systemProjectText } from '../shared/facts'
import { formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'
import { formatEntrustedEnterpriseNames, resolveRegistrationCertificateUserMessage } from '../shared/state'
import { ElMessageBox } from 'element-plus'
import { checkPermi, checkRole } from '@/utils/permission'
import { downloadByData } from '@/utils/filt'
import { downloadRegistrationZip, type Id } from '@/api/dcc/registrationCertificate/archive'
import {
  downloadRegistrationCertificateFile, getRegistrationCertificateFileDownloadGrantStatuses,
  getRegistrationCertificateAccessRequestStatus, revokeRegistrationCertificateGrant,
  type DccRegistrationCertificateGrantStatusVO
} from '@/api/dcc/registrationCertificate'
import { formatRegistrationCertificateChangeType, formatRegistrationCertificateChangeValue } from '../shared/changeDisplay'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import { buildDccRegistrationCertificateApprovalPreviewSource, type OnlineFilePreviewSource } from '@/api/common/filePreview'

const canReadCatalog = checkPermi(['dcc:project-code:query'])
const props = defineProps<{ requestId: number; processInstanceId: string }>()
const loading = ref(false)
const error = ref('')
const detail = ref<any>()
const draft = computed(() => detail.value?.submission?.draft)
const facts = computed(() => {
  const json = draft.value?.factsJson || detail.value?.submission?.factsJson
  return json ? parseFacts(json) : undefined
})
const projectText = computed(() => systemProjectText(facts.value, detail.value?.submission?.projectCodes?.join('、')))
const catalogSummary = computed(() => {
  const before = facts.value?.catalogDetailIds
  const after: (number | string)[] | undefined = detail.value?.submission?.input?.factsChanges?.catalogDetailIds
  if (!after) return before?.length ? `已关联 ${before.length} 条明细` : ''
  const previous = new Set((before ?? []).map(String))
  const current = new Set(after.map(String))
  const removed = [...previous].filter(id => !current.has(id)).length
  const added = [...current].filter(id => !previous.has(id)).length
  return `修改前 ${previous.size} 条，修改后 ${current.size} 条（新增 ${added} 条，移除 ${removed} 条）`
})
const disposition = computed(() => renewalDisposition(facts.value, detail.value?.submission))
const modifiedFactRows = computed(() => {
  const submission = detail.value?.submission
  if (submission?.operation !== 'MODIFY_CERTIFICATE_ATTRIBUTES') return []
  const changes = submission.input?.factsChanges ?? {}
  if (!Object.keys(changes).length) return []
  let before: Record<string, any> = {}
  try { before = parseFacts(submission.factsJson) } catch { return [] }
  return Object.entries(changes).filter(([field]) => field !== 'catalogDetailIds').map(([field, after]) => ({ field, label: isFiling(before) && field === 'certificateNo' ? '备案编号' : certificateFactLabel({ ...parseFacts(submission.factsJson), ...changes }, field), before: before[field], after }))
})
const productNameLabel = computed(() => ['CE', 'FDA'].includes(facts.value?.certificateType ?? '') ? '产品名称备注' : '产品中文名称')
const modifiedSnapshotRows = computed(() => {
  const submission = detail.value?.submission
  if (submission?.operation !== 'MODIFY_CERTIFICATE_ATTRIBUTES') return []
  const changes = submission.input?.snapshotChanges ?? {}
  return Object.entries(changes).map(([field, after]) => ({
    field, label: field === 'productName' ? productNameLabel.value : draftLabels[field] || field, before: submission.snapshotBefore?.[field], after
  }))
})
const statusLabels: Record<string,string> = {SUBMITTED:'已提交',BPM_BOUND:'审批中',APPROVED:'已批准',REJECTED:'已驳回',WITHDRAWN:'已撤回'}
const draftLabels: Record<string,string> = {productName:'产品中文名称',registrantName:'注册人',modelSpecification:'型号规格',structureComposition:'结构组成',intendedUse:'适用范围',technicalRequirements:'技术要求',residenceAddress:'住所',productionAddress:'生产地址',selfProduction:'自产',entrustedProduction:'委托生产',entrustedEnterprisesJson:'受托企业'}
const visibleDraftLabels = computed(() => {
  const operation = detail.value?.submission?.operation
  if (!facts.value || !['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE'].includes(operation)) return draftLabels
  return Object.fromEntries(approvalSnapshotFields(facts.value, operation, draft.value?.entrustedProduction).map(field => [field, field === 'productName' ? productNameLabel.value : draftLabels[field]]))
})
const nestedLabels: Record<string,string> = {draft:'本次完整信息',factsJson:'注册证信息',ceCertificates:'证书Rev.记录',revision:'Rev.',issueDate:'签发日期'}
const display = (value: any, key = '', type: CertificateType = facts.value?.certificateType || 'DOMESTIC'): string => {
  if (key === 'entrustedEnterprisesJson') {
    try {
      if (value != null && typeof value !== 'string') throw new Error('受托企业记录格式异常')
      if (draft.value?.entrustedEnterpriseDisplayError) return draft.value.entrustedEnterpriseDisplayError
      if (!value && draft.value?.entrustedEnterpriseIds?.length) return '受托企业名称未记录，无法核对'
      return formatEntrustedEnterpriseNames(value, '无')
    } catch {
      return '受托企业数据格式异常'
    }
  }
  if (key === 'factsJson' && typeof value === 'string') return display(parseFacts(value))
  if (value == null || value === '') return '未填写'
  if (key === 'ceCertificates' && Array.isArray(value)) return formatAttributeValue(value, key)
  if (Array.isArray(value)) return value.map(item => display(item, key, type)).join('；') || '无'
  if (typeof value === 'object') {
    const certificateType = value.certificateType || type
    return Object.entries(value).map(([field, item]) => `${factLabels[field] || draftLabels[field] || nestedLabels[field] || field}：${display(item, field, certificateType)}`).join('\n')
  }
  if (key === 'certificateType') return value === 'DOMESTIC' ? '国内' : String(value)
  const option = factOptions(key, type).find(option => option.value === value)
  return option?.label || (value === true ? '是' : value === false ? '否' : String(value))
}
const previewOpen = ref(false)
const previewName = ref('')
const previewSource = shallowRef<OnlineFilePreviewSource>()
const preview = (file: any) => {
  previewSource.value = buildDccRegistrationCertificateApprovalPreviewSource(file.id, props.requestId, props.processInstanceId)
  previewName.value = file.originalName
  previewOpen.value = true
}
let sequence = 0
const authorized = ref(new Set<string>())
const busy = ref('')
const downloadError = ref('')
type RequestFile = { id: Id; versionId?: Id; sourceSnapshotId?: Id }
const canDownloadZip = computed(() => checkPermi(['dcc:registration-certificate:query-current']))
const downloadable = computed<RequestFile[]>(() => {
  const request = detail.value
  if (request?.requestType !== 'DOWNLOAD_FILE' || request.status !== 'APPROVED') return []
  return request.files.filter((file: RequestFile) => authorized.value.has(String(file.id)))
})
const downloadLabel = computed(() => {
  const count = downloadable.value.length
  if (count === 1) return '下载原件'
  return (count === detail.value.files.length ? '全部下载 ZIP' : '下载已授权 ZIP') + '（' + count + ' 份）'
})

const refreshGrants = async (current: number) => {
  authorized.value.clear()
  const ids = detail.value.files.map((file: { id: number | string }) => file.id)
  if (!ids.length) return
  try {
    const statuses = await getRegistrationCertificateFileDownloadGrantStatuses(ids)
    if (current !== sequence) return
    authorized.value = new Set(statuses.filter(s => s.canDownload).map(s => String(s.businessFileId)))
  } catch (e) {
    if (current === sequence) downloadError.value = resolveRegistrationCertificateUserMessage(e, '下载授权查询失败，请刷新页面')
  }
}
const downloadAll = () => downloadFiles(downloadable.value, 'all')
const download = (id: Id) => downloadFiles([{ id }], String(id))
const downloadFiles = async (files: RequestFile[], action: string) => {
  if (busy.value || !files.length || files.some(file => !authorized.value.has(String(file.id)))) return
  const current = sequence
  busy.value = action
  downloadError.value = ''
  try {
    const { blob, fileName } = files.length === 1
      ? await downloadRegistrationCertificateFile(files[0].id)
      : await downloadRegistrationZip(detail.value.certificateId, files.map(file => {
          if (!detail.value.certificateId || !file.versionId) throw new Error('申请材料缺少证书版本信息，请刷新后重试。')
          return { businessFileId: file.id, versionId: file.versionId, sourceSnapshotId: file.sourceSnapshotId }
        }))
    if (current === sequence) downloadByData(blob, fileName, blob.type || 'application/octet-stream')
  } catch (e) {
    if (current === sequence) downloadError.value = resolveRegistrationCertificateUserMessage(e, '文件下载失败')
  } finally {
    if (current === sequence) await refreshGrants(current)
    if (current === sequence) busy.value = ''
  }
}
const reviewerGrants = ref(new Map<string, DccRegistrationCertificateGrantStatusVO>())
const grantError = ref('')
const mayRevoke = () => checkPermi(['dcc:registration-certificate:access-request:approve']) &&
  checkRole(['dcc_registration_certificate_approver']) && !checkRole(['super_admin'])
const refreshReviewerGrants = async (current: number) => {
  reviewerGrants.value.clear()
  grantError.value = ''
  if (!mayRevoke()) return
  try {
    const status = await getRegistrationCertificateAccessRequestStatus(props.requestId)
    if (current !== sequence) return
    if (String(status.requestId) !== String(props.requestId) || status.requestType !== 'DOWNLOAD_FILE' ||
        status.requestStatus !== 'APPROVED' || status.bpmProcessInstanceId !== props.processInstanceId) {
      throw new Error('申请状态已变化，请重新打开申请')
    }
    for (const grant of status.grants) {
      if (grant.grantType === 'DOWNLOAD' && grant.businessFileId) {
        reviewerGrants.value.set(String(grant.businessFileId), grant)
      }
    }
  } catch (e) {
    if (current === sequence) grantError.value = resolveRegistrationCertificateUserMessage(e, '申请人授权记录加载失败，请重新打开申请')
  }
}
const revokeDownload = async (file: { id: Id; originalName: string }) => {
  const grant = reviewerGrants.value.get(String(file.id))
  if (busy.value || !mayRevoke() || grant?.status !== 'ACTIVE') return
  const current = sequence
  busy.value = 'revoke-' + file.id
  grantError.value = ''
  try {
    const { value } = await ElMessageBox.prompt(
      '仅撤销申请人在本单中对「' + file.originalName + '」的下载授权，其他文件不受影响。',
      '撤销下载授权', {
        inputType: 'textarea', inputPlaceholder: '请填写撤权原因（最多 512 字）',
        inputValidator: text => !!text?.trim() && text.trim().length <= 512 || '请填写 1 至 512 字的原因',
        confirmButtonText: '确认撤权', cancelButtonText: '取消'
      })
    if (current !== sequence || !mayRevoke()) return
    await revokeRegistrationCertificateGrant(grant.grantId, { reason: value.trim() })
    if (current === sequence) await Promise.all([refreshReviewerGrants(current), refreshGrants(current)])
  } catch (e) {
    if (current === sequence && e !== 'cancel' && e !== 'close') {
      grantError.value = resolveRegistrationCertificateUserMessage(e, '撤权失败，请重新打开申请核对授权状态')
    }
  } finally {
    if (current === sequence) busy.value = ''
  }
}

const loadRequest = async () => {
  const current = ++sequence
  reviewerGrants.value.clear()
  grantError.value = ''
  authorized.value.clear()
  busy.value = ''
  downloadError.value = ''
  loading.value = true
  error.value = ''
  detail.value = undefined
  previewOpen.value = false
  previewSource.value = undefined
  previewName.value = ''
  try {
    const result = await request.get({url:'/dcc/registration-certificates/approval-detail',params:{requestId:props.requestId,processInstanceId:props.processInstanceId}})
    if (current !== sequence) return
    detail.value = result
    if (result.requestType === 'DOWNLOAD_FILE' && result.status === 'APPROVED' &&
      checkPermi(['dcc:registration-certificate:access-request:create', 'dcc:registration-certificate:access-request:approve'])) {
      await Promise.all([refreshGrants(current), refreshReviewerGrants(current)])
    }
  } catch (e: any) {
    if (current === sequence) error.value = e.message || '申请材料加载失败'
  } finally { if (current === sequence) loading.value = false }
}
watch(() => [props.requestId, props.processInstanceId], loadRequest, { immediate: true })
// 在审批中心重新打开同一申请时，缓存页的申请编号不会变化。
let refreshOnReturn = false
onDeactivated(() => {
  ++sequence
  refreshOnReturn = !detail.value || detail.value.requestType === 'DOWNLOAD_FILE'
})
onActivated(() => {
  if (refreshOnReturn) void loadRequest()
  refreshOnReturn = false
})
</script>
<style scoped>
.request-header, .request-download { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
.request-header { justify-content: space-between; }
.available-count { color: var(--el-text-color-secondary); font-size: 14px; }
.value-text { white-space: pre-wrap; overflow-wrap: anywhere; }
.approval-readonly-fields { pointer-events: none; }
</style>
