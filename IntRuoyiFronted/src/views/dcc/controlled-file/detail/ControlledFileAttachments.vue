<template>
  <section data-testid="dcc-detail-attachments" :class="toolbar ? 'attachment-toolbar-entry' : 'mb-16px min-w-0 w-full'">
    <template v-if="toolbar">
      <el-alert v-if="validationError" :title="validationError" type="error" :closable="false" />
      <el-button v-else-if="attachments.length" size="small" @click="listVisible = true">附件（{{ attachments.length }}）</el-button>
      <span v-else-if="file" class="text-13px text-[var(--el-text-color-secondary)]">无附件</span>
    </template>
    <el-dialog v-if="toolbar" v-model="listVisible" title="文件附件" width="720px" append-to-body
      @open="$emit('preview-open')" @closed="$emit('preview-close')">
      <ControlledFileAttachments :file="file" :body-read-context="bodyReadContext" :checkout-download-allowed="checkoutDownloadAllowed" :context-error="contextError" :review="review" compact />
    </el-dialog>
    <template v-if="!toolbar">
    <div v-if="!compact || validationError || attachments.length" class="mb-12px flex items-center justify-between gap-12px">
      <div class="text-15px font-600">文件附件</div>
      <el-tag size="small" type="info">共 {{ validationError ? '—' : attachments.length }} 个</el-tag>
    </div>
    <el-alert v-if="validationError || actionError" :title="validationError || actionError" type="error" :closable="false" class="mb-12px" />
    <el-table v-if="!validationError && attachments.length" :data="attachments" border class="w-full" table-layout="auto">
      <el-table-column prop="fileName" label="附件名称" min-width="220" show-overflow-tooltip />
      <el-table-column v-if="!compact" label="用途" min-width="90"><template #default="{ row }">{{ attachmentPurposeText(row) }}</template></el-table-column>
      <el-table-column v-if="!compact" label="上传人" min-width="120" show-overflow-tooltip><template #default="{ row }">{{ attachmentUploaderText(row) }}</template></el-table-column>
      <el-table-column v-if="!compact" label="上传时间" min-width="150"><template #default="{ row }">{{ attachmentUploadTimeText(row) }}</template></el-table-column>
      <el-table-column v-if="!compact" label="首次提交轮次" min-width="120" show-overflow-tooltip><template #default="{ row }">{{ attachmentRoundText(row) }}</template></el-table-column>
      <el-table-column v-if="!compact" label="类型" min-width="90" show-overflow-tooltip><template #default="{ row }">{{ row.contentType || row.previewKind || '未记录' }}</template></el-table-column>
      <el-table-column v-if="!compact" label="大小" min-width="85"><template #default="{ row }">{{ formatSize(row.fileSize) }}</template></el-table-column>
      <el-table-column label="操作" min-width="135" fixed="right">
        <template #default="{ row }">
          <el-button v-if="!['OFFICE', 'DOWNLOAD_ONLY'].includes(row.previewKind || '')" link type="primary" @click="preview(row)">在线查看</el-button>
          <span v-else class="text-12px text-[var(--el-text-color-secondary)]">不支持在线预览</span>
          <el-button v-if="(row.canDownload === true || checkoutDownloadAllowed)" link type="primary" :loading="downloading === String(row.attachmentId)" :disabled="Boolean(downloading)" @click="download(row)">下载</el-button>
        </template>
      </el-table-column>
    </el-table>
    <p v-else-if="!validationError && file" class="text-13px text-[var(--el-text-color-secondary)]">{{ compact ? '无附件' : '暂无文件附件' }}</p>
    <ProtectedPdfViewer v-if="inline && previewSource && previewVisible" :key="String(selected?.attachmentId)" :preview-source="previewSource" :title="selected?.fileName" compact hide-reading-details review-toolbar />
    <el-dialog v-if="!inline" v-model="previewVisible" :title="selected?.fileName || '附件预览'" width="90%" destroy-on-close append-to-body>
      <ProtectedPdfViewer v-if="previewSource && previewVisible" :key="String(selected?.attachmentId)" :preview-source="previewSource" :title="selected?.fileName || '附件预览'" :compact="review" :review-toolbar="review" :hide-reading-details="review">
        <template #document-entry><span>附件：{{ selected?.fileName }}</span></template>
      </ProtectedPdfViewer>
    </el-dialog>
    </template>
  </section>
</template>
<script setup lang="ts">
import type { DccBodyReadContext } from '@/api/dcc/controlledFile/bodyReadContext'
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import { ElMessageBox } from 'element-plus'
import ProtectedPdfViewer from '../view/index.vue'
import { buildDccControlledFileAttachmentPreviewSource } from '@/api/common/filePreview'
import { downloadCheckedOutFileWithName, downloadControlledFileAttachmentWithName, type ControlledFileVO, type ControlledFileAttachmentVO } from '@/api/dcc/controlledFile/workflow'
import { attachmentPurposeText, attachmentUploaderText, attachmentUploadTimeText, attachmentRoundText, assertAttachmentBelongsToVersion } from './attachment-facts'
import { downloadByData } from '@/utils/filt'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { useUserStoreWithOut } from '@/store/modules/user'

const props = defineProps<{ file?: ControlledFileVO; bodyReadContext?: DccBodyReadContext; contextError?: string; compact?: boolean; toolbar?: boolean; inline?: boolean; checkoutDownloadAllowed?: boolean; review?: boolean }>()
defineEmits<{ 'preview-open': []; 'preview-close': [] }>()
const listVisible = ref(false)
const userStore = useUserStoreWithOut()
const actionError = ref(''), downloading = ref(''), selected = ref<ControlledFileAttachmentVO>(), previewVisible = ref(false)
const validationError = computed(() => {
  if (props.contextError) return props.contextError
  if (!props.file) return ''
  try {
    if (!Array.isArray(props.file.attachments)) throw new Error('文件附件清单未返回，请刷新详情')
    props.file.attachments.forEach(row => assertAttachmentBelongsToVersion(row, props.file!.id))
    return ''
  } catch (error) { return error instanceof Error ? error.message : String(error) }
})
const attachments = computed(() => validationError.value ? [] : props.file?.attachments || [])
const previewSource = computed(() => selected.value && props.file
  ? buildDccControlledFileAttachmentPreviewSource(props.file.id, selected.value.attachmentId, props.bodyReadContext) : undefined)
const formatSize = (size?: number | null) => size == null ? '未记录' : size >= 1048576 ? `${(size / 1048576).toFixed(2)} MB` : size >= 1024 ? `${(size / 1024).toFixed(2)} KB` : `${size} B`
const readAuthority = () => JSON.stringify([
  String(getTenantId() ?? ''), String(getVisitTenantId() ?? ''), String(userStore.getUser.id)
])
let loadedAuthority = ''
watch(() => props.file, file => {
  loadedAuthority = file ? readAuthority() : ''
}, { immediate: true, flush: 'sync' })
const downloadFingerprint = (file?: ControlledFileVO): string => JSON.stringify([
  String(file?.id ?? ''), file?.versionNo,
  readAuthority(), file?.attachments, props.checkoutDownloadAllowed
])
let generation = 0
watch(() => [props.file, props.bodyReadContext, downloadFingerprint(props.file)], () => {
  listVisible.value = false
  generation++; selected.value = undefined; previewVisible.value = false; actionError.value = ''; downloading.value = ''
}, { flush: 'sync' })
onBeforeUnmount(() => {
  generation++; selected.value = undefined; previewVisible.value = false; downloading.value = ''
})
const ensureLoadedAuthority = () => {
  if (props.file && loadedAuthority === readAuthority()) return true
  generation++; selected.value = undefined; previewVisible.value = false; downloading.value = ''
  actionError.value = '当前文件、登录账号或访问空间已变化，请重新打开文件详情后重试。'
  return false
}
const preview = (row: ControlledFileAttachmentVO) => {
  try {
    if (validationError.value) throw new Error(validationError.value)
    if (!props.file) throw new Error('文件详情未读取')
    if (!ensureLoadedAuthority()) return
    assertAttachmentBelongsToVersion(row, props.file.id)
    selected.value = row; previewVisible.value = true; actionError.value = ''
  } catch (error) { actionError.value = error instanceof Error ? error.message : String(error) }
}
const download = async (row: ControlledFileAttachmentVO) => {
  if (!ensureLoadedAuthority() || downloading.value) return
  const file = props.file, token = generation, fingerprint = downloadFingerprint(file)
  try {
    if (!file || (row.canDownload !== true && !props.checkoutDownloadAllowed)) throw new Error('当前版本附件不可下载')
    assertAttachmentBelongsToVersion(row, file.id)
    downloading.value = String(row.attachmentId)
    await ElMessageBox.confirm('确认下载该附件？下载后的文件为非受控文件，系统将记录本次下载留痕。', '附件下载确认', { type: 'warning' })
    if (token !== generation || props.file?.id !== file.id || (row.canDownload !== true && !props.checkoutDownloadAllowed)
      || fingerprint !== downloadFingerprint(props.file)) throw new Error('文件详情、附件清单、登录账号、访问空间或下载权限已变化，请刷新详情后重新确认。')
    actionError.value = ''
    const result = props.checkoutDownloadAllowed
      ? await downloadCheckedOutFileWithName(file.id, row.attachmentId)
      : await downloadControlledFileAttachmentWithName(file.id, row.attachmentId, { nonControlledWarningConfirmed: true })
    if (token !== generation || fingerprint !== downloadFingerprint(props.file)) throw new Error('下载期间文件、附件、登录账号、访问空间或访问权限已变化，请重新打开对应文件版本后核对。')
    downloadByData(result.blob, result.fileName, result.blob.type)
  } catch (error) {
    if (error !== 'cancel' && error !== 'close' && token === generation) actionError.value = error instanceof Error ? error.message : String(error)
  } finally { if (token === generation) downloading.value = '' }
}
</script>
