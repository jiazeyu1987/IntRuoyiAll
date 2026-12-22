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
        v-if="!fileUrl"
        :show-file-list="false"
        :disabled="disabled || uploading"
        :before-upload="beforeUpload"
        :http-request="uploadSop"
        accept=".pdf,.doc,.docx,.png,.jpg,.jpeg,.webp"
      >
        <el-button
          :disabled="disabled || uploading"
          :loading="uploading"
          size="small"
          type="primary"
          plain
        >
          上传 SOP
        </el-button>
      </el-upload>
      <el-button
        v-else
        type="danger"
        plain
        size="small"
        :disabled="disabled || uploading"
        @click="openDelete"
      >
        删除 SOP
      </el-button>
      <el-dialog
        v-model="deleting"
        title="删除当前草稿中的 SOP"
        width="min(460px, 94vw)"
        append-to-body
      >
        <p class="mb-12px">仅删除当前候选版本的关联。已发布版本和历史订单仍保留原文件。</p>
        <el-input
          v-model="reason"
          type="textarea"
          :rows="3"
          :maxlength="300"
          show-word-limit
          aria-label="删除原因"
          placeholder="请填写删除原因"
        />
        <template #footer>
          <el-button @click="deleting = false">取消</el-button>
          <el-button type="danger" :disabled="!reason.trim() || disabled" @click="confirmDelete"
            >确认删除</el-button
          >
        </template>
      </el-dialog>
      <p class="text-12px text-[var(--el-text-color-secondary)]">
        支持 PDF、Word（DOC、DOCX）、PNG、JPG、JPEG、WebP，小于
        5MB。保存仅修改当前草稿，发布后生效。
      </p>
    </template>
    <RouteSopLibrary
      v-if="
        routeId &&
        checkPermi(['mes:pro-route:query']) &&
        checkPermi(['mes:pro-route:version-query'])
      "
      :route-id="routeId"
    />
    <RouteSopPreviewDialog ref="viewer" />
  </div>
</template>

<script setup lang="ts">
import type { UploadProps, UploadRequestOptions } from 'element-plus'
import { useUpload } from '@/components/UploadFile/src/useUpload'
import { resolveUrlPathFileName } from '@/utils/fileName'
import { createSecureUuid } from '@/utils/uuid'
import { checkPermi } from '@/utils/permission'
import RouteSopPreviewDialog from './RouteSopPreviewDialog.vue'
import RouteSopLibrary from './RouteSopLibrary.vue'

const props = defineProps<{
  routeId?: number | string
  routeVersionId?: number | string
  routeProcessId: number | string
  fileUrl?: string | null
  editable: boolean
  disabled: boolean
}>()
const emit = defineEmits<{
  change: [url: string | null, reason?: string]
  uploading: [value: boolean]
}>()
const message = useMessage()
const uploading = ref(false)
const viewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const openPreview = () => {
  if (!props.fileUrl) return
  return viewer.value?.open(resolveUrlPathFileName(props.fileUrl), {
    routeId: props.routeId,
    routeVersionId: props.routeVersionId,
    routeProcessId: props.routeProcessId,
    fileUrl: props.fileUrl
  })
}
watch(
  () => props.fileUrl,
  () => viewer.value?.closePreview()
)
const deleting = ref(false)
const reason = ref('')
const openDelete = () => {
  reason.value = ''
  deleting.value = true
}
const confirmDelete = () => {
  if (
    !props.editable ||
    props.disabled ||
    uploading.value ||
    !props.fileUrl ||
    !reason.value.trim()
  )
    return
  emit('change', null, reason.value.trim())
  deleting.value = false
}
let mounted = true
const setUploading = (value: boolean) => {
  uploading.value = value
  emit('uploading', value)
}
const beforeUpload: UploadProps['beforeUpload'] = (file) => {
  if (props.fileUrl || !props.editable || props.disabled || uploading.value) return false
  if (!/\.(pdf|docx?|png|jpe?g|webp)$/i.test(file.name)) {
    message.error('请选择 PDF、Word（DOC、DOCX）或 PNG、JPG、JPEG、WebP 图片')
    return false
  }
  if (!file.size || file.size >= 5 * 1024 * 1024) {
    message.error('SOP 文件不能为空，且必须小于 5MB')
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
    if (typeof result?.data !== 'string' || !result.data.trim())
      throw new Error('上传响应缺少 SOP 文件地址')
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
  mounted = false
  emit('uploading', false)
})
</script>
