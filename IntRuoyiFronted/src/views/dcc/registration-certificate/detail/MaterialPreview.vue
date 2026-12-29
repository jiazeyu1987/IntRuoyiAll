<template>
  <dialog ref="reader" class="material-reader system-control" aria-label="材料预览" @cancel.prevent="emit('close')">
    <div class="reader-head">
      <button type="button" class="directory-toggle" aria-label="附件目录" :aria-expanded="visible" @click="toggle">
        <span aria-hidden="true">{{ visible ? '‹' : '›' }}</span>目录 ({{ items.length }})
      </button>
      <span v-if="product" class="product" :title="product">{{ product }}</span>
      <strong :title="title">{{ title }}</strong>
      <el-button v-if="allowDownload" type="primary" plain :disabled="!!busy" @click="emit('download', fileId)">
        {{ busy ? '下载中…' : '下载' }}
      </el-button>
      <el-button v-else-if="requestState === ''" type="primary" plain :disabled="!!busy" @click="emit('openPicker')">申请下载</el-button>
      <span v-else class="state">{{ requestState || '未获下载授权' }}</span>
      <button type="button" aria-label="关闭预览" class="exit" autofocus @click="emit('close')">×</button>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div class="reader-body">
      <nav v-if="visible" ref="directory" aria-label="附件目录">
        <template v-for="group in groups" :key="group.name">
          <div class="group-title">{{ group.name }} · {{ group.entries.length }}</div>
          <button v-for="{ item, index } in group.entries" :key="String(item.id)" type="button"
            :aria-current="String(item.id) === String(fileId)" :aria-label="'预览 ' + item.originalName"
            @click="choose(index)">
            <RegistrationFileIcon :file-name="item.originalName" />
            <span>{{ item.originalName }}<small>{{ item.meta }}</small></span>
          </button>
        </template>
      </nav>
      <div class="viewer">
        <ProtectedPdfViewer :key="String(fileId)" :preview-source="source" title="附件在线查看" compact review-toolbar reading-mode />
      </div>
    </div>
  </dialog>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import type { OnlineFilePreviewSource } from '@/api/common/filePreview'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import RegistrationFileIcon from './RegistrationFileIcon.vue'

const props = defineProps<{
  source: OnlineFilePreviewSource
  items: Array<{ id: Id; originalName: string; group?: string; meta?: string }>
  fileId: Id
  title: string
  product?: string
  allowDownload: boolean
  requestState?: string
  error?: string
  busy: string
}>()
const emit = defineEmits<{
  close: []; openPicker: []; switch: [index: number]; download: [id: Id]
}>()
const reader = ref<HTMLDialogElement>()
const directory = ref<HTMLElement>()
const visible = ref(window.innerWidth > 760)
const groups = computed(() => {
  const sections = new Map<string, Array<{ item: typeof props.items[number]; index: number }>>()
  props.items.forEach((item, index) => {
    const name = item.group || '所选材料'
    if (!sections.has(name)) sections.set(name, [])
    sections.get(name)!.push({ item, index })
  })
  return Array.from(sections, ([name, entries]) => ({ name, entries }))
})
const reveal = () => directory.value?.querySelector?.('[aria-current="true"]')?.scrollIntoView({ block: 'nearest' })
const toggle = () => {
  visible.value = !visible.value
  if (visible.value) void nextTick(reveal)
}
const choose = (index: number) => {
  if (window.innerWidth <= 760) visible.value = false
  if (String(props.items[index].id) !== String(props.fileId)) emit('switch', index)
}
onMounted(() => {
  reader.value!.showModal()
  reveal()
})
onBeforeUnmount(() => reader.value?.close())
</script>

<style scoped>
.material-reader.system-control {
  position: fixed;
  inset: 0;
  width: 100%;
  height: 100%;
  max-width: none;
  max-height: none;
  padding: 0;
  margin: 0;
  border: 0;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  font-size: 14px;
  overflow: hidden;
  overscroll-behavior: none;
}
.material-reader[open] { display: flex; flex-direction: column; }
.reader-head, .reader-body, .directory-toggle, nav button { display: flex; }
.reader-head { align-items: center; gap: 14px; padding: 9px 16px; border-bottom: 1px solid var(--el-border-color); }
.reader-head strong, .product { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.reader-head strong { flex: 1; }
.product { max-width: 25%; border-right: 1px solid var(--el-border-color); padding-right: 14px; }
.product, .state, small { color: var(--el-text-color-secondary); font-size: 12px; }
.directory-toggle, .exit, nav button { cursor: pointer; background: transparent; border: 0; color: inherit; }
.directory-toggle { align-items: center; gap: 6px; padding: 6px; color: var(--el-color-primary); }
.exit { width: 32px; font-size: 24px; line-height: 32px; }
.exit:hover, nav button:hover { background: var(--el-fill-color-light); }
.reader-body { flex: 1; min-height: 0; position: relative; }
nav { flex: 0 0 260px; overflow: auto; border-right: 1px solid var(--el-border-color); overscroll-behavior: contain; }
.group-title { padding: 12px 16px; font-weight: 600; font-size: 13px; background: var(--el-fill-color-light); }
nav button { width: 100%; text-align: left; gap: 8px; padding: 14px 12px; border-left: 3px solid transparent; overflow-wrap: anywhere; line-height: 1.5; }
nav button[aria-current="true"] { border-color: var(--el-color-primary); background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
small { display: block; margin-top: 5px; }
.viewer { flex: 1; min-width: 0; overflow: hidden; }
.viewer :deep(.protected-viewer-shell--review) { height: 100%; padding: 0; }
.viewer :deep(.protected-viewer-compact-tools) { padding: 7px 12px; gap: 6px; }
.viewer :deep(.el-button + .el-button) { margin-left: 0; }
.viewer :deep(.protected-viewer-pdf-tools) { margin: 0; padding: 6px 12px; border-radius: 0; flex: none; }
.viewer :deep(.protected-viewer-pdf-tools__row) { flex-wrap: wrap; gap: 6px; }
.material-reader .viewer :deep(.protected-viewer-shell--review > .protected-viewer-frame),
.material-reader .viewer :deep(.onlyoffice-viewer-shell) { flex: 1; min-height: 0; max-height: none; padding-bottom: 12px; border-radius: 0; }
.viewer :deep(.protected-viewer-page__canvas-viewport) { box-shadow: 0 2px 10px #192d421a; }
@media (max-width: 760px) {
  .product { display: none; }
  .reader-head { padding: 6px; gap: 5px; }
  nav { position: absolute; inset: 0 auto 0 0; width: min(300px, 90%); z-index: 10; background: var(--el-bg-color); box-shadow: 4px 0 12px #192d4220; }
  .viewer :deep(.protected-viewer-pdf-tools__row) { flex: 1 1 auto; }
}
</style>
