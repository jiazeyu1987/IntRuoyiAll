<template>
  <ContentWrap :body-style="{ padding: '0' }" class="registration-detail-page" data-testid="registration-certificate-detail-page">
    <RequestDetailPanel
      v-if="approvalRequestId && approvalProcessInstanceId"
      :request-id="Number(approvalRequestId)"
      :process-instance-id="approvalProcessInstanceId"
    />
    <el-alert
      v-else-if="invalidRoute"
      type="error"
      show-icon
      :closable="false"
      title="注册证编号无效，无法加载详情"
    />
    <el-alert
      v-else-if="routeIdentityError"
      type="error"
      show-icon
      :closable="false"
      :title="routeIdentityError"
    />
    <el-skeleton v-else-if="loading" :rows="8" animated />
    <el-alert v-else-if="loadError" type="error" show-icon :closable="false" :title="loadError" />
    <el-empty v-else-if="!detail" description="未加载到注册证详情" />
    <div v-else class="registration-certificate-detail">

      <el-alert
        v-if="detail.status === 'OLD'"
        title="已被替换的旧版本，已停止使用。"
        :description="isFiling(certificateFacts) ? undefined : '原有效期至仅为证载日期，以下证载状态为历史记录。'"
        type="info" :closable="false" class="mb-16px"
      />
      <el-alert
v-if="attachmentActionError" type="error" show-icon :closable="false"
        :title="attachmentActionError" class="mb-12px" />
      <el-alert v-if="historyError" type="warning" show-icon :closable="false" :title="historyError" class="mb-12px" />
      <ArchiveWorkspace
v-model:active-tab="activeTab" :detail="detail" :historical-record="detail.status === 'OLD'"
        :previewing="!!selectedPreviewSource" :expanded="expanded"
        :authorized="downloadAuthorizedFileIds" :requested-id="routeDownloadFileId"
        :request-picker="requestPicker" :can-download="canDownloadRegistrationFiles" :busy="downloadingBusinessFileId"
        @archive="handleArchive" @load-error="handleEvidenceError" @saved="loadDetail" @current="returnCurrent"
        @preview="openMaterial" @reset-preview="closePreview" @download="downloadAttachment" @merge="downloadMerged">
        <template #summary="{ certificateFacts: facts, primary }">
          <div class="summary">
            <div v-if="facts?.certificateType === 'CE' && hasFactValue(facts.firstObtainedDate)">
              <div class="label">首次批准日期</div><strong>{{ formatRegistrationCertificateDate(facts.firstObtainedDate) }}</strong>
            </div>
            <div v-for="item in primary" :key="item.key">
              <div class="label">{{ item.label }}</div><strong>{{ item.text }}</strong>
            </div>
          </div>
        </template>
        <template #preview="{ download }">
          <MaterialPreview
v-if="selectedPreviewSource" :source="selectedPreviewSource" :items="previewItems"
            :file-id="previewId" :title="selectedPreviewTitle" :expanded="expanded"
            :allow-download="canDirectDownload(previewId)" :busy="downloadingBusinessFileId"
            @close="closePreview" @expand="expanded = !expanded" @switch="switchPreview" @download="download" />
        </template>
        <template #supplement>
          <HistoricalApprovalDateSupplement v-if="!isFiling(certificateFacts)" :detail="detail" @saved="loadDetail" @preview="openAttachmentPreview" />
        </template>
        <template #access="{ requestedId, versionId, archives, selectedFiles }">
          <template v-if="requestPicker && authorizedIds.length">
            <el-checkbox
              class="mr-12px" :disabled="!!downloadingBusinessFileId"
              :model-value="selectedDownloads.length === authorizedIds.length"
              :indeterminate="selectedDownloads.length > 0 && selectedDownloads.length < authorizedIds.length"
              @change="toggleAllAuthorized($event === true)"
            >全选已授权（含历史材料 {{ authorizedIds.length }} 份）</el-checkbox>
            <el-button
              type="primary" :disabled="!selectedDownloads.length || !!downloadingBusinessFileId"
              :loading="downloadingBusinessFileId === 'zip'"
              @click="downloadSelection(selectedFiles)"
            >{{ selectedDownloads.length > 1 ? '下载 ZIP' : '下载原件' }}（{{ selectedDownloads.length }}）</el-button>
          </template>
          <el-button
            v-if="canRequestFileDownload && (!accessLink || closedTarget)"
            type="primary" plain :class="{ 'mt-12px': !requestPicker || !authorizedIds.length }"
            :aria-expanded="accessExpanded"
            @click="accessExpanded ? closeDownload(false) : openDownload()"
          >{{ accessExpanded ? '收起申请' : '下载申请' }}{{ selectedRequests.length ? '（' + selectedRequests.length + '）' : '' }}</el-button>
          <span v-if="checkedIds.size" class="ml-12px">已选 {{ checkedIds.size }} 份
            <el-button link type="primary" @click="checkedIds.clear()">清空选择</el-button>
          </span>
          <el-alert
            v-if="accessRequestError"
            type="warning" :closable="false" class="mt-12px"
            :title="accessRequestError"
          />
          <template v-else>
            <RegistrationCertificateActionPanel
              v-if="viewMode === 'access-request'"
              initial-action="access" read-only :certificate-id="detail.certificateId"
              :key="[detail.certificateId, versionId, requestedId, accessExpanded].join('/')"
              :archives="archives" :checked-ids="selectedRequests" @close-download="closeDownload"
              :version-id="versionId" :project-code-id="detail.projectCodeId"
              :business-file-id="requestedId"
              :downloadable-files="downloadableFiles"
              :initial-access-request-type="requestedId || accessExpanded ? 'DOWNLOAD_FILE' : undefined"
              :initial-download-business-file-id="closedTarget ? undefined : requestedId"
            />
          </template>
        </template>
        <template #confirmations>
          <ChangeConfirmationsPanel :certificate-id="detail.certificateId" @state-changed="confirmationState = $event" />
        </template>
      </ArchiveWorkspace>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import HistoricalApprovalDateSupplement from './HistoricalApprovalDateSupplement.vue'

import ArchiveWorkspace from './ArchiveWorkspace.vue'
import type { Material } from './materials'
import { downloadFdaMergedPdf, downloadRegistrationSource, downloadRegistrationZip, type FileSource, type Id } from '@/api/dcc/registrationCertificate/archive'
import router from '@/router'
import { isFiling, parseFacts, hasFactValue } from '../shared/facts'
import ChangeConfirmationsPanel from '../components/ChangeConfirmationsPanel.vue'
import RequestDetailPanel from '../approval/RequestDetailPanel.vue'
import { computed, onActivated, onBeforeUnmount, onDeactivated, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  downloadRegistrationCertificateFile,
  getRegistrationCertificateFileDownloadGrantStatuses,
  getRegistrationDownloadOptions,
  getRegistrationCertificateAccessRequestStatus,
  getRegistrationCertificateDetail,
  getRegistrationCertificateHistory,
  type DccRegistrationCertificateDetailVO,
  type DccRegistrationCertificateHistoryItemVO
} from '@/api/dcc/registrationCertificate'
import {
  buildDccRegistrationCertificatePreviewSource,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { downloadByData } from '@/utils/filt'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { normalizeRouteQueryValue, parsePositiveRouteQueryId } from '@/utils/routeQueryId'
import MaterialPreview from './MaterialPreview.vue'
import { operationLabel } from './materials'
import RegistrationCertificateActionPanel from '../workflow/ActionPanel.vue'
import {
  formatEntrustedEnterpriseNames,
  formatRegistrationCertificateDate,
  resolveRegistrationCertificateUserMessage
} from '../shared/state'

defineOptions({ name: 'DccRegistrationCertificateDetail' })

const props = defineProps<{
  id?: string | number
}>()

const route = useRoute()
// Keep-alive instances must only load for the route that owns this instance.
const detailPagePath = route.path
const userStore = useUserStore()
const canDownloadRegistrationFiles = computed(() =>
  checkPermi(['dcc:registration-certificate:access-request:create', 'dcc:registration-certificate:access-request:approve'])
)
const canRequestFileDownload = computed(() =>
  checkPermi(['dcc:registration-certificate:access-request:create']) &&
  !userStore.getRoles.includes('dcc_registration_certificate_approver')
)
const REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX = 'DCC_REG_CERT_ACCESS:'
const approvalRequestId=computed(()=>parsePositiveRouteQueryId(route.query.requestId))
const approvalProcessInstanceId=computed(()=>normalizeRouteQueryValue(route.query.processInstanceId))
const routeCertificateId = computed(() => parsePositiveRouteQueryId(route.params.id))
const accessRequestId = computed(() => {
  const businessKey = normalizeRouteQueryValue(props.id)
  if (!businessKey.startsWith(REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX)) {
    return ''
  }
  return parsePositiveRouteQueryId(
    businessKey.slice(REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX.length)
  )
})
const accessRequestCertificateId = ref('')
const detailVersionId = computed(() => parsePositiveRouteQueryId(route.query.versionId))
const routeDownloadFileId = computed(() => parsePositiveRouteQueryId(route.query.downloadFileId))
const hasFileTarget = computed(() => route.query.downloadFileId !== undefined)
const accessLink = computed(() => route.query.mode === 'access-request' || hasFileTarget.value)
const accessExpanded = ref(false)
const closedTarget = ref(false)
const checkedIds = ref(new Set<string>())
const selectable = ref(new Map<string, string>())
const openDownload = (id?: Id) => {
  if (id != null) checkedIds.value.add(String(id))
  accessExpanded.value = true
}
const closeDownload = (submitted: boolean) => {
  accessExpanded.value = false
  if (hasFileTarget.value) closedTarget.value = true
  if (submitted) {
    checkedIds.value.clear()
    void loadDetail()
  }
}
const requestPicker = computed(() => canDownloadRegistrationFiles.value && (!accessLink.value || closedTarget.value)
  ? { checked: checkedIds.value, states: selectable.value, open: openDownload } : undefined)
const viewMode = computed(() => {
  if (closedTarget.value && !accessExpanded.value) return 'current'
  if (route.query.mode === 'access-request') return 'access-request'
  if (canRequestFileDownload.value && (accessExpanded.value || hasFileTarget.value)) return 'access-request'
  if (route.query.mode === 'old-detail') return 'old-detail'
  return 'current'
})
const invalidRoute = computed(() => !routeCertificateId.value && !accessRequestId.value)
const loading = ref(false)
const loadError = ref('')
let detailLoadVersion = 0
const detail = ref<DccRegistrationCertificateDetailVO>()
const history = ref<DccRegistrationCertificateHistoryItemVO[]>([])
const historyError = ref('')
const routeIdentityError = ref('')
const selectedPreviewSource = ref<OnlineFilePreviewSource | null>(null)
const selectedPreviewTitle = ref('')
const downloadingBusinessFileId = ref('')
const downloadAuthorizedFileIds = ref<Set<string>>(new Set())
const evidenceFileIds = ref<Array<number | string>>([])
type EvidenceAttachment = {
  id: number | string
  originalName: string
  fileKind: string
  materialLabel: string
}
const activeTab = ref('basic')
const activeBasicTab = ref('certificate')
const approvalCount = ref(0)
const evidenceAttachments = ref<EvidenceAttachment[]>([])
const evidenceError = ref('')
const evidenceLoaded = ref(false)
const snapshotCount = ref(0)
const confirmationState = ref({ loading: true, count: 0, error: '' })
const certificateFacts = computed(() => detail.value ? parseFacts(detail.value.factsJson) : undefined)
const visibleBasicTabs = computed(() => {
  if (!detail.value || !certificateFacts.value) return ['certificate']
  const data = detail.value
  const facts = certificateFacts.value
  const tabs = ['certificate']
  if (['registrantName','selfProduction','entrustedProduction','modelSpecification','structureComposition','intendedUse','technicalRequirements','residenceAddress','productionAddress'].some(key => hasFactValue(data[key]))) tabs.push('production')
  if (facts.ownProduct && hasFactValue(facts.projectProducts)) tabs.push('products')
  if (hasFactValue(formatEntrustedEnterpriseNames(data.entrustedEnterprisesJson, ''))) tabs.push('enterprises')
  if ([data.remark, facts.changeDescription, facts.otherContentDescription].some(hasFactValue)) tabs.push('notes')
  if ([data.uploadOperatorName, data.uploadedAt, data.uploadApproverName, data.uploadApprovedAt].some(hasFactValue)) tabs.push('filing')
  return tabs
})
const handleEvidenceError = (error: string) => {
  evidenceError.value = error
  if (error) evidenceLoaded.value = true
}
const handleEvidenceHistoryLoaded = (count: number) => {
  snapshotCount.value = count
  evidenceLoaded.value = true
}

const otherAttachments = computed(() => {
  const files = [...evidenceAttachments.value]
  history.value.forEach((item) => {
    if (!item.businessFileId || !item.originalFileName || item.fileStatus !== 'BOUND') return
    if (
      item.fileKind !== 'REGISTRATION_CERTIFICATE' &&
      !(item.fileKind === 'CHANGE_APPROVAL' && item.changeStatus === 'APPLIED')
    )
      return
    files.push({
      id: item.businessFileId,
      originalName: item.originalFileName,
      fileKind: item.fileKind,
      materialLabel: item.changeId
        ? (item.fileKind === 'REGISTRATION_CERTIFICATE' ? '变更注册证文件' : '变更批件文件')
        : '延续注册证文件'
    })
  })
  const seen = new Set<string>(
    detail.value?.registrationFileId ? [String(detail.value.registrationFileId)] : []
  )
  return files.filter((file) => {
    if (seen.has(String(file.id))) return false
    seen.add(String(file.id))
    return true
  })
})
const attachmentCount = computed(
  () => otherAttachments.value.length + (detail.value?.registrationFileId ? 1 : 0)
)
watch(
  [routeCertificateId, accessRequestId, detailVersionId, () => route.query.mode, () => route.query.downloadFileId],
  () => {
    accessExpanded.value = false
    closedTarget.value = false
    checkedIds.value.clear()
    activeBasicTab.value = 'certificate'
    activeTab.value = accessLink.value ? 'files' : 'basic'
  },
  { immediate: true }
)
watch([activeTab, canRequestFileDownload, detail], ([tab, eligible, certificate]) => {
  if (tab !== 'files' || !eligible || !certificate) accessExpanded.value = false
})
watch([activeTab, evidenceFileIds, canRequestFileDownload], async ([tab, ids, allowed], _, invalidate) => {
  selectable.value = new Map()
  if (!allowed || tab !== 'files' || !detail.value || !ids.length) return
  let stale = false
  invalidate(() => { stale = true })
  try {
    const options = await getRegistrationDownloadOptions(detail.value.certificateId, ids)
    if (stale) return
    const states = new Map(ids.map(id => [String(id), '不可申请']))
    for (const option of options) {
      states.set(String(option.businessFileId), option.revision ? '' : option.status === 'PENDING' ? '审批中' : '已授权')
    }
    selectable.value = states
  } catch (error) {
    if (!stale) attachmentActionError.value = resolveRegistrationCertificateUserMessage(error, '下载申请状态读取失败')
  }
}, { immediate: true })
const handleEvidenceFilesLoaded = async (ids: Array<number | string>) => {
  evidenceFileIds.value = ids
  const generation = detailLoadVersion
  try {
    await loadDownloadGrantStatuses(generation)
  } catch (error) {
    if (generation === detailLoadVersion)
      attachmentActionError.value = resolveRegistrationCertificateUserMessage(error, '下载申请状态读取失败')
  }
}
const canDirectDownload = (businessFileId: number | string) =>
  canDownloadRegistrationFiles.value && downloadAuthorizedFileIds.value.has(String(businessFileId))
const authorizedIds = computed(() => [...new Set(evidenceFileIds.value.map(String))].filter(canDirectDownload))
const selectedDownloads = computed(() => authorizedIds.value.filter(id => checkedIds.value.has(id)))
const selectedRequests = computed(() => [...checkedIds.value].filter(id =>
  !downloadAuthorizedFileIds.value.has(id) && selectable.value.get(id) === ''))
const toggleAllAuthorized = (checked: boolean) => {
  for (const id of authorizedIds.value) {
    if (checked) checkedIds.value.add(id)
    else checkedIds.value.delete(id)
  }
}
const attachmentActionError = ref('')
const isHistoryItemForCurrentDetailVersion = (item: DccRegistrationCertificateHistoryItemVO) =>
  !isOldRegistrationCertificateDetail.value
  || !detail.value?.versionId
  || !item.targetVersionId
  || String(item.targetVersionId) === String(detail.value.versionId)
const renewalHistory = computed(() => history.value
  .filter((item) => item.eventType === 'RENEWAL_UPLOADED')
  .slice()
  .reverse())
const changeHistory = computed(() => {
  const grouped = new Map<string, DccRegistrationCertificateHistoryItemVO & {
    key: string
    items: DccRegistrationCertificateHistoryItemVO[]
  }>()
  history.value
    .filter((item) => item.eventType === 'CHANGE_SUBMITTED' || item.eventType === 'CHANGE_APPLIED')
    .filter(isHistoryItemForCurrentDetailVersion)
    .forEach((item) => {
      const key = String(item.changeId)
      const existing = grouped.get(key)
      if (existing) {
        existing.items.push(item)
        return
      }
      grouped.set(key, { ...item, key, items: [item] })
    })
  return Array.from(grouped.values()).reverse()
})

const archiveReady = ref(false)
const visibleMainTabs = computed(() => {
  if (archiveReady.value) return isFiling(certificateFacts.value) && !evidenceAttachments.value.length
    ? ['basic', 'changes', 'approvals'] : ['basic', 'files', 'changes', 'approvals']
  const tabs = ['basic']
  const canUpload = !isFiling(certificateFacts.value) && detail.value?.status === 'CURRENT' && certificateFacts.value && ['DOMESTIC', 'CE'].includes(certificateFacts.value.certificateType) && checkPermi(['dcc:registration-certificate:renewal:upload'])
  if (attachmentCount.value || !evidenceLoaded.value || evidenceError.value || canUpload || viewMode.value === 'access-request') tabs.push('files')
  if (!evidenceLoaded.value || evidenceError.value || approvalCount.value || snapshotCount.value) tabs.push('approvals')
  if (!isFiling(certificateFacts.value) && certificateFacts.value?.certificateType !== 'FDA' && renewalHistory.value.length) tabs.push('renewals')
  if (changeHistory.value.length || confirmationState.value.loading || confirmationState.value.error || confirmationState.value.count) tabs.push('changes')
  return tabs
})
watch([visibleMainTabs, visibleBasicTabs, loading], ([mainTabs, basicTabs]) => {
  if (!detail.value || loading.value) return
  if (!mainTabs.includes(activeTab.value)) activeTab.value = 'basic'
  if (!basicTabs.includes(activeBasicTab.value)) activeBasicTab.value = 'certificate'
}, { flush: 'post' })


const previewItems = ref<Array<{ id: Id; originalName: string; meta?: string }>>([])
const previewId = ref('')
const expanded = ref(false)
const closePreview = () => {
  selectedPreviewSource.value = null
  previewItems.value = []
  previewId.value = ''
  selectedPreviewTitle.value = ''
  expanded.value = false
}
const openAttachmentPreview = (businessFileId: Id, fileName: string) => {
  attachmentActionError.value = ''
  if (!previewItems.value.some(file => String(file.id) === String(businessFileId))) {
    previewItems.value = [{ id: businessFileId, originalName: fileName, meta: '所选历史材料' }]
  }
  previewId.value = String(businessFileId)
  selectedPreviewSource.value = buildDccRegistrationCertificatePreviewSource(businessFileId)
  selectedPreviewTitle.value = fileName
}
const openMaterial = (row: Material, rows: Material[]) => {
  previewItems.value = rows.map(({ id, originalName, label, source, status }) => ({
    id, originalName,
    meta: [label, source.facts.kpNumber, operationLabel[source.operation], source.date, status].filter(Boolean).join(' · ')
  }))
  openAttachmentPreview(row.id, row.originalName)
}
const switchPreview = (index: number) => {
  const row = previewItems.value[index]
  if (row) openAttachmentPreview(row.id, row.originalName)
}
const handleArchive = (files: Material[], applications: number, snapshots: number) => {
  archiveReady.value = true
  attachmentActionError.value = ''
  approvalCount.value = applications
  handleEvidenceHistoryLoaded(snapshots)
  evidenceAttachments.value = files.map(f => ({ id: f.id, originalName: f.originalName, fileKind: f.fileKind,
    materialLabel: [f.label, f.source.facts.kpNumber, f.source.date, f.status].filter(Boolean).join(' · ') }))
  void handleEvidenceFilesLoaded(files.map(f => f.id))
}

const returnCurrent = () => {
  const query = { ...route.query }
  delete query.mode
  delete query.versionId
  delete query.downloadFileId
  void router.replace({ path: route.path, query })
}

const downloadMerged = async (versionId: Id, snapshotId: Id, historical: boolean) => {
  if (!detail.value || downloadingBusinessFileId.value || !canDownloadRegistrationFiles.value) return
  const generation = detailLoadVersion
  attachmentActionError.value = ''
  downloadingBusinessFileId.value = 'merged'
  try {
    const result = await downloadFdaMergedPdf({ certificateId: detail.value.certificateId, versionId, snapshotId, historical })
    downloadByData(result.blob, result.fileName, 'application/pdf')
    if (generation !== detailLoadVersion) return
    try {
      await loadDownloadGrantStatuses(generation)
    } catch (error) {
      if (generation === detailLoadVersion)
        attachmentActionError.value = '合并文件已发起保存，下载授权状态刷新失败。' + resolveAttachmentDownloadError(error)
    }
  } catch (error) {
    if (generation === detailLoadVersion) attachmentActionError.value = resolveAttachmentDownloadError(error)
  } finally {
    if (generation === detailLoadVersion) downloadingBusinessFileId.value = ''
  }
}

const isOldRegistrationCertificateDetail = computed(() =>
  route.query.mode === 'old-detail' || detail.value?.status === 'OLD'
)

const expiredRegistrationCertificateFileIds = computed(() => {
  const ids = new Set<string>()
  if (!isOldRegistrationCertificateDetail.value) {
    return ids
  }
  if (detail.value?.registrationFileId) {
    ids.add(String(detail.value.registrationFileId))
  }
  history.value.forEach((item) => {
    if (!item.businessFileId || (item.fileKind !== 'REGISTRATION_CERTIFICATE' && item.fileKind !== 'CHANGE_APPROVAL')) {
      return
    }
    if (String(item.targetVersionId) !== String(detail.value?.versionId)) {
      return
    }
    ids.add(String(item.businessFileId))
  })
  return ids
})

const isExpiredRegistrationCertificateDownload = (businessFileId: number | string) =>
  isOldRegistrationCertificateDetail.value
  && expiredRegistrationCertificateFileIds.value.has(String(businessFileId))

const resolveAttachmentDownloadError = (error: unknown) => resolveRegistrationCertificateUserMessage(
  error,
  '注册证附件下载失败，请检查文件授权和文件状态后重试。'
)

type DownloadTarget = { id: Id; versionId: Id; source?: FileSource }
const downloadSelection = async (resolve: (ids: string[]) => DownloadTarget[]) => {
  if (!detail.value || downloadingBusinessFileId.value || !selectedDownloads.value.length) return
  const generation = detailLoadVersion
  attachmentActionError.value = ''
  try {
    const targets = resolve(selectedDownloads.value)
    if (targets.length === 1) return await downloadAttachment(targets[0].id, targets[0].source)
    downloadingBusinessFileId.value = 'zip'
    const result = await downloadRegistrationZip(detail.value.certificateId, targets.map(({ id, versionId, source }) => ({
      businessFileId: id, versionId, sourceSnapshotId: source?.sourceSnapshotId
    })))
    if (generation !== detailLoadVersion) return
    downloadByData(result.blob, result.fileName, 'application/zip')
  } catch (error) {
    if (generation === detailLoadVersion)
      attachmentActionError.value = '未生成下载包。' + resolveAttachmentDownloadError(error)
  } finally {
    if (generation === detailLoadVersion && downloadingBusinessFileId.value === 'zip') {
      downloadingBusinessFileId.value = ''
      try {
        await loadDownloadGrantStatuses(generation)
      } catch (error) {
        if (generation === detailLoadVersion)
          attachmentActionError.value += '下载授权状态刷新失败。' + resolveAttachmentDownloadError(error)
      }
    }
  }
}

const downloadAttachment = async (businessFileId: number | string, source?: FileSource) => {
  if (!canDownloadRegistrationFiles.value) {
    attachmentActionError.value = '当前账号没有注册证文件下载权限。'
    return
  }
  if (!canDirectDownload(businessFileId)) {
    attachmentActionError.value = '当前无法下载所选文件，请检查授权和文件状态。'
    return
  }
  if (downloadingBusinessFileId.value) return
  const generation = detailLoadVersion
  attachmentActionError.value = ''
  downloadingBusinessFileId.value = String(businessFileId)
  try {
    const result = source ? await downloadRegistrationSource(businessFileId, source)
      : await downloadRegistrationCertificateFile(businessFileId)
    const expired = isExpiredRegistrationCertificateDownload(businessFileId)
    const savedFileName = result.fileName
    console.info('[registration-certificate-download]', {
      businessFileId: String(businessFileId),
      viewMode: viewMode.value,
      detailStatus: detail.value?.status,
      routeVersionId: detailVersionId.value,
      registrationFileId: detail.value?.registrationFileId ? String(detail.value.registrationFileId) : '',
      sourceFileName: result.fileName,
      savedFileName,
      expired
    })
    downloadByData(result.blob, savedFileName, result.blob.type || 'application/octet-stream')
    if (generation !== detailLoadVersion) return
    try {
      await loadDownloadGrantStatuses(generation)
    } catch (error) {
      if (generation === detailLoadVersion)
        attachmentActionError.value = '已向浏览器发起文件保存，但下载授权状态刷新失败。请检查浏览器下载记录并刷新页面。' + resolveRegistrationCertificateUserMessage(error, '无法刷新下载授权状态')
    }
  } catch (error) {
    if (generation === detailLoadVersion) attachmentActionError.value = resolveAttachmentDownloadError(error)
  } finally {
    if (generation === detailLoadVersion) downloadingBusinessFileId.value = ''
  }
}

type DownloadableFileOption = {
  businessFileId: number | string
  fileKind: string
  label: string
}

const downloadableFiles = computed<DownloadableFileOption[]>(() => {
  if (!detail.value) {
    return []
  }
  if (archiveReady.value) {
    return evidenceAttachments.value.map(file => ({
      businessFileId: file.id, fileKind: file.fileKind, label: file.materialLabel + ' · ' + file.originalName
    }))
  }
  const files: DownloadableFileOption[] = []
  if (detail.value.registrationFileId) {
    files.push({
      businessFileId: detail.value.registrationFileId,
      fileKind: 'REGISTRATION_CERTIFICATE',
      label: detail.value.status === 'OLD' ? '失效注册证文件' : '注册证文件'
    })
  }
  let changeApprovalFileIndex = 0
  history.value.forEach((item) => {
    if (!item.businessFileId) {
      return
    }
    if (item.fileKind === 'CHANGE_APPROVAL' && item.fileStatus === 'BOUND' && item.changeStatus === 'APPLIED') {
      changeApprovalFileIndex += 1
      files.push({
        businessFileId: item.businessFileId,
        fileKind: item.fileKind,
        label: `变更批件文件 ${changeApprovalFileIndex}`
      })
      return
    }
    if (item.fileKind === 'REGISTRATION_CERTIFICATE' && item.fileStatus === 'BOUND') {
      files.push({
        businessFileId: item.businessFileId,
        fileKind: item.fileKind,
        label: item.changeId ? '变更注册证文件' : '延续注册证文件'
      })
    }
  })
  evidenceAttachments.value.forEach(file => {
    files.push({ businessFileId: file.id, fileKind: file.fileKind, label: file.materialLabel + '：' + file.originalName })
  })
  const seen = new Set<string>()
  return files.filter((file) => {
    const key = String(file.businessFileId)
    if (seen.has(key)) {
      return false
    }
    seen.add(key)
    return true
  })
})

const accessRequestError = computed(() => {
  if (viewMode.value !== 'access-request') return ''
  // Direct links must satisfy the same submit rule as the existing access request controller.
  if (!userStore.getRoles.includes('dcc_registration_certificate_upload') &&
      !checkPermi(['dcc:registration-certificate:access-request:create'])) {
    return '当前账号没有注册证访问申请权限。'
  }
  if (!hasFileTarget.value || closedTarget.value) return ''
  // A direct link must identify exactly one visible material.
  const raw = route.query.downloadFileId
  const id = routeDownloadFileId.value
  if (!id || (Array.isArray(raw) && raw.length !== 1) ||
      !downloadableFiles.value.some(file => file.fileKind && String(file.businessFileId) === id)) {
    return '链接指定的文件无效或不在当前可申请的材料中，请核对证件和文件。'
  }
  return ''
})

let grantSequence = 0
const loadDownloadGrantStatuses = async (version: number) => {
  const check = ++grantSequence
  downloadAuthorizedFileIds.value = new Set()
  const businessFileIds = [...new Set([...downloadableFiles.value.map((file) => file.businessFileId), ...evidenceFileIds.value])]
  if (!canDownloadRegistrationFiles.value || businessFileIds.length === 0) {
    return
  }
  const statuses = await getRegistrationCertificateFileDownloadGrantStatuses(businessFileIds).catch(error => {
    if (version === detailLoadVersion && check === grantSequence) throw error
  })
  if (version !== detailLoadVersion || check !== grantSequence) return
  if (!statuses) throw new Error('未返回下载授权状态')
  downloadAuthorizedFileIds.value = new Set(
    statuses
      .filter((status) => status.canDownload)
      .map((status) => String(status.businessFileId))
  )
}

const resolveCertificateIdForDetail = async () => {
  const version = detailLoadVersion
  if (routeCertificateId.value) {
    return routeCertificateId.value
  }
  if (!accessRequestId.value) {
    return ''
  }
  const status = await getRegistrationCertificateAccessRequestStatus(accessRequestId.value)
  if (version !== detailLoadVersion) return ''
  const resolvedCertificateId = parsePositiveRouteQueryId(status.certificateId)
  if (!resolvedCertificateId) {
    routeIdentityError.value = '该访问申请未关联有效注册证，无法加载详情，请重新打开申请；仍有问题时请联系管理员。'
    return ''
  }
  accessRequestCertificateId.value = resolvedCertificateId
  return resolvedCertificateId
}

const loadDetail = async () => {
  const version = ++detailLoadVersion
  closePreview()
  archiveReady.value = false
  attachmentActionError.value = ''
  downloadingBusinessFileId.value = ''
  detail.value = undefined
  history.value = []
  historyError.value = ''
  evidenceFileIds.value = []
  evidenceAttachments.value = []
  evidenceError.value = ''
  approvalCount.value = 0
  snapshotCount.value = 0
  evidenceLoaded.value = false
  confirmationState.value = { loading: true, count: 0, error: '' }
  loadError.value = ''
  loading.value = false
  downloadAuthorizedFileIds.value = new Set()
  routeIdentityError.value = ''
  accessRequestCertificateId.value = ''
  if (route.path !== detailPagePath) return
  if (approvalRequestId.value && approvalProcessInstanceId.value) return
  if (invalidRoute.value) return
  const versionId = detailVersionId.value
  loading.value = true
  try {
    const resolvedCertificateId = await resolveCertificateIdForDetail()
    if (!resolvedCertificateId || version !== detailLoadVersion) return
    const loadedDetail = await getRegistrationCertificateDetail(resolvedCertificateId, versionId)
    if (version !== detailLoadVersion) return
    if (!loadedDetail) throw new Error('注册证详情查询未返回数据，请重新打开详情')
    detail.value = loadedDetail
    // Direct links to legacy history still need the original navigation context.
    // The workspace resolves files and grants independently from its authorized archive.
    if (route.query.mode === 'old-detail' || activeTab.value === 'renewals') {
      try {
        const loadedHistory = await getRegistrationCertificateHistory(resolvedCertificateId, loadedDetail.versionId)
        if (version === detailLoadVersion) history.value = loadedHistory
      } catch (error) {
        if (version === detailLoadVersion) historyError.value = resolveRegistrationCertificateUserMessage(error, '旧证履历读取失败')
      }
    }
  } catch (error) {
    if (version !== detailLoadVersion) return
    detail.value = undefined
    history.value = []
    loadError.value = error instanceof Error ? error.message : String(error)
  } finally {
    if (version === detailLoadVersion) loading.value = false
  }
}

watch([() => route.path, routeCertificateId, accessRequestId, detailVersionId, approvalRequestId, approvalProcessInstanceId], loadDetail, { immediate: true })
onActivated(() => {
  if (!loading.value) void loadDetail()
})

onDeactivated(closePreview)
onBeforeUnmount(() => {
  ++detailLoadVersion
  closePreview()
})
</script>


<style scoped>
.registration-detail-page {

  container: registration-detail / inline-size;
  min-width: 0;
  margin-bottom: 0;
}
.registration-certificate-detail {
  height: calc(100dvh - var(--top-tool-height) - var(--tags-view-height) - var(--app-content-padding) - 14px);
  min-height: 420px;
  display: flex;
  flex-direction: column;

}
.registration-certificate-detail > .el-alert { flex: none; }
.registration-certificate-detail :deep(.el-descriptions__cell) { overflow-wrap: anywhere; white-space: pre-wrap; }
</style>
