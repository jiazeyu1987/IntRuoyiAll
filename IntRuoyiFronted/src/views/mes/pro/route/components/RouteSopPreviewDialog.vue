<template>
  <el-dialog
    v-model="previewVisible"
    :title="previewTitle"
    width="min(1120px, 95vw)"
    append-to-body
    destroy-on-close
    @close="closePreview"
  >
    <div v-loading="previewLoading" class="min-h-160px">
      <el-alert
        v-if="previewError"
        :title="previewError"
        type="error"
        :closable="false"
        show-icon
      />
      <ProtectedPdfViewer
        v-else-if="previewMetadata"
        :title="previewTitle"
        :preview-kind="previewMetadata.previewKind"
        :preview-blob="previewBlob"
        :onlyoffice-base-url="previewMetadata.onlyofficeBaseUrl"
        :onlyoffice-document-url="previewMetadata.onlyofficeDocumentUrl"
        :preview-unavailable-reason="previewMetadata.previewUnavailableReason"
        :watermark="previewMetadata.watermark"
      />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { createSecureUuid } from '@/utils/uuid'
import { authContextRevision } from '@/utils/auth'
import request from '@/config/axios'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import {
  parseControlledFilePreviewMetadata,
  type ControlledFilePreviewMetadataVO
} from '@/api/dcc/controlledFile/workflow'

const previewVisible = ref(false)
const previewLoading = ref(false)
const previewError = ref('')
const previewTitle = ref('SOP 在线阅读')
const previewMetadata = shallowRef<ControlledFilePreviewMetadataVO>()
const previewBlob = shallowRef<Blob>()
let previewSequence = 0
const closePreview = () => {
  previewSequence++
  previewVisible.value = false
  previewLoading.value = false
  previewMetadata.value = undefined
  previewBlob.value = undefined
}
const open = (title: string, params: Record<string, unknown>, published = false) => {
  const base = '/mes/pro/route-process-flow/'
  const endpoint = params.kind ? '/mes/version-file/' : published ? base + 'sop-library/' : base + 'sop-preview-'
  return loadPreview(title, endpoint, params, published)
}
const openPqcRegulation = (applicationId: string, taskId: string) =>
  loadPreview('检验规程', '/mes/pro/production-release/pqc/inspection-regulation/', { applicationId, taskId })
const openLeaderRegulation = (eventId: string, history: boolean, taskId: string) =>
  loadPreview('检验规程', '/mes/pro/process-pool/team-leader/submission/inspection-regulation/', {
    eventId, history, taskId
  })
const openPqcSop = (applicationId: string, eventId: string) =>
  loadPreview('工艺文件', '/mes/pro/production-release/pqc/process-sop/', { applicationId, eventId })

const loadPreview = async (
  title: string,
  endpoint: string,
  params: Record<string, unknown>,
  published = false
) => {
  const sequence = ++previewSequence
  previewVisible.value = true
  previewLoading.value = true
  previewError.value = ''
  previewMetadata.value = undefined
  previewBlob.value = undefined
  previewTitle.value = title
  try {
    const metadata = parseControlledFilePreviewMetadata(
      await request.get({
        url: endpoint + 'metadata',
        params,
        headers: { 'X-DCC-Request-Id': `SOP-PREVIEW-${createSecureUuid()}` }
      })
    )
    if (sequence !== previewSequence) return
    if (metadata.previewUnavailableReason) throw new Error(metadata.previewUnavailableReason)
    if (metadata.previewKind === 'OFFICE') {
      if (!metadata.onlyofficeBaseUrl || !metadata.onlyofficeDocumentUrl)
        throw new Error('在线阅读服务未配置完整')
    } else {
      if (!['PDF', 'IMAGE'].includes(metadata.previewKind))
        throw new Error('当前文件格式不支持在线阅读')
      const blob = await request.download<Blob>({
        url: endpoint + 'content',
        params: published ? { ...params, download: false } : params
      })
      if (sequence !== previewSequence) return
      previewBlob.value = new Blob([blob], { type: metadata.contentType })
    }
    previewMetadata.value = metadata
  } catch (error) {
    if (sequence === previewSequence)
      previewError.value = toChineseErrorMessage(
        error instanceof Error ? error.message : '文件在线阅读失败'
      )
  } finally {
    if (sequence === previewSequence) previewLoading.value = false
  }
}
watch(authContextRevision, closePreview)
onBeforeUnmount(closePreview)
defineExpose({ open, openPqcRegulation, openLeaderRegulation, openPqcSop, closePreview })
</script>
