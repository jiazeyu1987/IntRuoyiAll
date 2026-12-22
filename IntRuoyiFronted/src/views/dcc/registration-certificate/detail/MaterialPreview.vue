<template>
  <section class="previewpane material-preview" aria-label="材料预览">
    <header class="panelhead"><strong>材料预览</strong><div class="row">
      <button class="link" @click="emit('expand')">{{ expanded ? '还原宽度' : '扩大预览' }}</button>
      <button class="close" aria-label="关闭预览" @click="emit('close')">×</button>
    </div></header>
    <div class="previewbar">
      <strong class="fn filename"><RegistrationFileIcon :file-name="title" />{{ title }}</strong>
      <div v-if="selected?.meta" class="muted small metadata">{{ selected.meta }}</div>
      <select :value="index" :title="title" aria-label="切换预览文件" @change="choose">
        <option v-for="(item, n) in items" :key="String(item.id)" :value="n">{{ item.originalName }}</option>
      </select>
      <div class="row between">
        <button class="link" v-if="allowDownload" :disabled="!!busy" @click="emit('download', fileId)">单独下载</button>
        <small v-else>未获下载授权</small>
      </div>
    </div>
    <div class="viewer">
      <ProtectedPdfViewer v-if="source" :key="String(fileId)" :preview-source="source" title="附件在线查看" compact review-toolbar />
      <el-empty v-else description="未取得预览来源" />
    </div>
    <footer class="previewfoot row between">
      <div class="row">
        <button :disabled="index <= 0" @click="emit('switch', index - 1)">‹ 上一份</button>
        <button :disabled="index < 0 || index >= items.length - 1" @click="emit('switch', index + 1)">下一份 ›</button>
      </div>
      <span v-if="items.length" class="muted small">{{ index + 1 }} / {{ items.length }} 份</span>
    </footer>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { OnlineFilePreviewSource } from '@/api/common/filePreview'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import RegistrationFileIcon from './RegistrationFileIcon.vue'

const props = defineProps<{
  source: OnlineFilePreviewSource | null
  items: Array<{ id: Id; originalName: string; meta?: string }>
  fileId: Id
  title: string
  expanded: boolean
  allowDownload: boolean
  busy: string
}>()
const emit = defineEmits<{
  close: []; expand: []; switch: [index: number]; download: [id: Id]
}>()
const index = computed(() => props.items.findIndex(item => String(item.id) === String(props.fileId)))
const selected = computed(() => props.items[index.value])
const choose = (event: Event) => {
  const n = Number((event.target as HTMLSelectElement).value)
  if (Number.isInteger(n) && n >= 0 && n < props.items.length) emit('switch', n)
}
</script>

<style scoped>
.material-preview { min-width: 0; min-height: 0; }
.previewbar { overflow-wrap: anywhere; }
.previewfoot { flex: none; }
.previewbar .filename { overflow-wrap: anywhere; }
@container archive-right (max-width: 480px) {
  .material-preview .previewbar, .material-preview .previewfoot, .material-preview .panelhead { padding: 4px 7px; }
  .material-preview .previewbar select { margin: 3px 0; padding: 3px; }
  .material-preview .previewfoot button { padding: 3px 6px; }
  .material-preview .previewbar .filename { display: none; }
}
@media (max-height: 820px) {
  .material-preview .previewbar, .material-preview .previewfoot, .material-preview .panelhead { padding: 3px 7px; }
  .material-preview .previewfoot button { padding: 3px 6px; }
  .material-preview .previewbar { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 0 5px; }
  .material-preview .previewbar .metadata { grid-column: 1 / -1; }
  .material-preview .previewbar .filename { display: none; }
  .material-preview .previewbar select { margin: 3px 0; }
}
.viewer { padding: 0; flex: 1; min-height: 0; overflow: auto; background: var(--el-fill-color-light); }
.viewer :deep(.protected-viewer-shell) { min-width: 0; padding: 6px; }
.viewer :deep(.protected-viewer-compact-tools) { flex-wrap: wrap; gap: 4px; padding: 4px; }
.viewer :deep(.protected-viewer-compact-tools .el-button) { padding: 4px; margin: 0; }
.viewer :deep(.protected-viewer-shell--compact) { height: 100%; min-height: 0; }
.viewer :deep(.protected-viewer-pdf-tools__row > [role="status"]:empty) { display: none; }
.viewer :deep(.protected-viewer-pdf-tools) { padding: 4px; gap: 4px; margin: 0 0 4px; font-size: 12px; }
.viewer :deep(.protected-viewer-pdf-tools .el-button) { padding: 4px; min-height: 24px; margin: 0; }
.viewer :deep(.protected-viewer-pdf-tools__row) { min-width: 0; flex: 1 1 300px; max-width: 100%; }
.viewer :deep(.protected-viewer-pdf-tools__row > [role="status"]) { white-space: normal; overflow-wrap: anywhere; }
.viewer :deep(.protected-viewer-pdf-tools__page) { width: 46px; }
.viewer :deep(.protected-viewer-pdf-tools__row.preview-navigation) { flex: 1 1 275px; margin: 0; }
.viewer :deep(.protected-viewer-toolbar), .viewer :deep(.protected-viewer-toolbar__actions), .viewer :deep(.protected-viewer-pdf-tools__row) { flex-wrap: wrap; gap: 4px; }
.viewer :deep(.protected-viewer-pdf-tools__query) { min-width: 72px; max-width: 100%; flex: 1 1 94px; }
.viewer :deep(.protected-viewer-frame--transformable) { max-height: none; min-height: 108px; }
.viewer :deep(.protected-viewer-shell--review .protected-viewer-compact-tools) { padding: 2px; gap: 3px; }
.viewer :deep(.protected-viewer-shell--review .protected-preview-badge) { padding-block: 2px; }
.viewer :deep(.protected-viewer-shell--compact:not(.protected-viewer-shell--expanded)) { overflow: auto; }
.viewer :deep(.protected-viewer-shell--compact.protected-viewer-shell--expanded) { height: auto; }
.viewer :deep(.protected-viewer-frame--media), .viewer :deep(.protected-viewer-frame--text) { min-height: 240px; }
@container archive-right (max-width: 560px) {
  .viewer :deep(.protected-viewer-shell--review .protected-preview-badge) { display: flex; flex-wrap: wrap; gap: 5px; align-items: center; }
  .viewer :deep(.protected-viewer-shell--review .protected-viewer-pdf-tools) { padding: 2px; gap: 2px; }
  .viewer :deep(.protected-viewer-shell--review .protected-viewer-pdf-tools__row) { gap: 2px; }
}
</style>
