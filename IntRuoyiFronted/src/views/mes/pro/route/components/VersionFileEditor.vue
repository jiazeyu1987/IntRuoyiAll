<template>
  <div class="version-file">
    <span>{{ label }}</span>
    <el-button
      v-if="modelValue?.fileId"
      class="version-file__name"
      link
      type="primary"
      :title="modelValue.name"
      @click="preview"
      ><span>{{ modelValue.name }}</span></el-button
    >
    <span v-else-if="!editable">—</span>
    <el-button v-if="canDownloadCommon" link type="primary" @click="downloadCommon">下载</el-button>
    <template v-if="editable">
      <el-upload :show-file-list="false" :disabled="disabled || uploading" :http-request="upload">
        <el-button size="small" plain type="primary" :disabled="disabled" :loading="uploading">
          {{ modelValue?.fileId ? '更换' : '上传' }}
        </el-button>
      </el-upload>
      <el-button
        v-if="modelValue?.fileId"
        link
        type="danger"
        :disabled="disabled || uploading"
        @click="emit('update:modelValue', { fileId: '' })"
        >移除</el-button
      >
    </template>
    <RouteSopPreviewDialog ref="viewer" />
  </div>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { authContextRevision } from '@/utils/auth'
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'
import {
  saveVersionFile,
  uploadVersionFile,
  type VersionFile,
  type VersionFileKind
} from '@/api/mes/versionFile'
import RouteSopPreviewDialog from './RouteSopPreviewDialog.vue'

const props = defineProps<{
  kind: VersionFileKind
  label: string
  modelValue?: VersionFile
  savedId?: string
  versionId?: string | number
  editable: boolean
  disabled?: boolean
}>()
const emit = defineEmits<{
  'update:modelValue': [value: VersionFile]
  uploading: [value: boolean]
}>()
const viewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const uploading = ref(false)
let sequence = 0
function invalidate() {
  sequence++
  if (uploading.value) emit('uploading', false)
  uploading.value = false
  viewer.value?.closePreview()
}
watch([authContextRevision, () => props.versionId], invalidate)
onBeforeUnmount(invalidate)
const upload = async ({ file }: UploadRequestOptions) => {
  if (!props.editable || props.disabled || uploading.value) throw new Error('当前不能上传文件')
  const id = ++sequence
  uploading.value = true
  emit('uploading', true)
  try {
    const uploaded = await uploadVersionFile(props.kind, file)
    if (sequence !== id || !props.editable) throw new Error('版本已切换，请重新上传')
    emit('update:modelValue', uploaded)
    return uploaded
  } catch (error) {
    if (sequence === id) ElMessage.error(error instanceof Error ? error.message : '文件上传失败')
    throw error
  } finally {
    if (sequence === id) {
      uploading.value = false
      emit('uploading', false)
    }
  }
}
const canDownloadCommon = computed(
  () =>
    props.kind === 'common' &&
    !!props.versionId &&
    !!props.modelValue?.fileId &&
    props.modelValue.fileId === props.savedId &&
    checkPermi(['dcc:controlled-file:edit', 'dcc:controlled-file:download-read-only'])
)
async function downloadCommon() {
  const file = props.modelValue
  if (!canDownloadCommon.value || !file?.name) return
  const current = sequence
  const blob = await request.download<Blob>({
    url: '/mes/version-file/content',
    params: { kind: props.kind, versionId: props.versionId, fileId: file.fileId, download: true }
  })
  if (current === sequence && props.modelValue?.fileId === file.fileId)
    saveVersionFile(blob, file.name)
}
function preview() {
  const file = props.modelValue
  if (!file?.fileId) return
  return viewer.value?.open(file.name || props.label, {
    kind: props.kind,
    fileId: file.fileId,
    versionId: file.fileId === props.savedId ? props.versionId : undefined
  })
}
</script>

<style scoped>
.version-file {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 0;
  font-size: 13px;
}
.version-file__name {
  max-width: min(100%, 320px);
  min-width: 0;
}
.version-file__name :deep(span) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
