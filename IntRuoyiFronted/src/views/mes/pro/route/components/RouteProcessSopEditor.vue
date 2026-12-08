<template>
  <div data-flow-panel="version-process-sop">
    <div class="mb-8px">
      <span>版本SOP：</span>
      <el-link v-if="fileUrl" type="primary" @click="openPreview">
        {{ resolveUrlPathFileName(fileUrl) }}
      </el-link>
      <span v-else>该版本未绑定SOP文件</span>
    </div>
    <template v-if="editable">
      <el-upload
        :show-file-list="false"
        :disabled="disabled || uploading"
        :before-upload="beforeUpload"
        :http-request="uploadSop"
        accept=".pdf,.doc,.docx,.png,.jpg,.jpeg,.webp"
      >
        <el-button :disabled="disabled || uploading" :loading="uploading" size="small" type="primary" plain>
          {{ fileUrl ? '更换SOP' : '上传SOP' }}
        </el-button>
      </el-upload>
      <el-button v-if="fileUrl" class="mt-8px" :disabled="disabled || uploading" size="small" link type="danger" @click="emit('change', null)">
        解除绑定
      </el-button>
      <p class="text-12px text-[var(--el-text-color-secondary)]">
        支持 PDF、Word（DOC、DOCX）、PNG、JPG、JPEG、WebP，小于 5MB。保存后仅修改当前候选版本，审批发布后生效。
      </p>
    </template>
    <el-dialog v-model="previewVisible" :title="previewTitle" width="min(1120px, 95vw)" append-to-body destroy-on-close @close="closePreview">
      <div v-loading="previewLoading" class="min-h-160px">
        <el-alert v-if="previewError" :title="previewError" type="error" :closable="false" show-icon />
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
  </div>
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'
import type { UploadProps, UploadRequestOptions } from 'element-plus'
import { useUpload } from '@/components/UploadFile/src/useUpload'
import { resolveUrlPathFileName } from '@/utils/fileName'
import { createSecureUuid } from '@/utils/uuid'
import { authContextRevision } from '@/utils/auth'
import request from '@/config/axios'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import { parseControlledFilePreviewMetadata, type ControlledFilePreviewMetadataVO } from '@/api/dcc/controlledFile/workflow'

const props = defineProps<{
  routeId?: number | string
  routeVersionId?: number | string
  routeProcessId: number | string
  fileUrl?: string | null
  editable: boolean
  disabled: boolean
}>()
const emit = defineEmits<{
  change: [url: string | null]
  uploading: [value: boolean]
}>()
const message = useMessage()
const uploading = ref(false)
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
const openPreview = async () => {
  const fileUrl = props.fileUrl
  if (!fileUrl) return
  const sequence = ++previewSequence
  previewVisible.value = true
  previewLoading.value = true
  previewError.value = ''
  previewMetadata.value = undefined
  previewBlob.value = undefined
  previewTitle.value = resolveUrlPathFileName(fileUrl)
  const params = { routeId: props.routeId, routeVersionId: props.routeVersionId,
    routeProcessId: props.routeProcessId, fileUrl }
  try {
    const metadata = parseControlledFilePreviewMetadata(await request.get({
      url: '/mes/pro/route-process-flow/sop-preview-metadata', params,
      headers: { 'X-DCC-Request-Id': `SOP-PREVIEW-${createSecureUuid()}` }
    }))
    if (sequence !== previewSequence) return
    if (metadata.previewUnavailableReason) throw new Error(metadata.previewUnavailableReason)
    if (metadata.previewKind === 'OFFICE') {
      if (!metadata.onlyofficeBaseUrl || !metadata.onlyofficeDocumentUrl) throw new Error('Word 在线阅读服务未配置完整')
    } else {
      if (!['PDF', 'IMAGE'].includes(metadata.previewKind)) throw new Error('当前 SOP 格式不支持在线阅读')
      const blob = await request.download<Blob>({ url: '/mes/pro/route-process-flow/sop-preview-content', params })
      if (sequence !== previewSequence) return
      previewBlob.value = new Blob([blob], { type: metadata.contentType })
    }
    previewMetadata.value = metadata
  } catch (error) {
    if (sequence === previewSequence) previewError.value = toChineseErrorMessage(error instanceof Error ? error.message : 'SOP 在线阅读失败')
  } finally {
    if (sequence === previewSequence) previewLoading.value = false
  }
}
watch(() => props.fileUrl, closePreview)
watch(authContextRevision, closePreview)
let mounted = true
// 每次组件使用独立文件目录，更换文件不会覆盖已发布版本引用的内容。
const setUploading = (value: boolean) => {
  uploading.value = value
  emit('uploading', value)
}
const beforeUpload: UploadProps['beforeUpload'] = (file) => {
  if (!props.editable || props.disabled || uploading.value) return false
  if (!/\.(pdf|docx?|png|jpe?g|webp)$/i.test(file.name)) {
    message.error('请选择 PDF、Word（DOC、DOCX）或 PNG、JPG、JPEG、WebP 图片')
    return false
  }
  if (file.size >= 5 * 1024 * 1024) {
    message.error('SOP 文件必须小于 5MB')
    return false
  }
  return true
}
const uploadSop = async (options: UploadRequestOptions) => {
  setUploading(true)
  try {
    const { httpRequest } = useUpload(`mes/route-sop/${createSecureUuid()}`)
    const result = await httpRequest(options)
    if (!mounted) throw new Error('工序已切换，请在目标工序重新上传')
    if (typeof result?.data !== 'string' || !result.data.trim()) throw new Error('上传响应缺少 SOP 文件地址')
    emit('change', result.data)
    message.success('SOP 已上传，请保存当前候选版本')
    return result
  } catch (error) {
    if (mounted) message.error(error instanceof Error ? error.message : 'SOP 上传失败')
    throw error
  } finally {
    if (mounted) setUploading(false)
  }
}
onBeforeUnmount(() => {
  closePreview()
  mounted = false
  emit('uploading', false)
})
</script>
