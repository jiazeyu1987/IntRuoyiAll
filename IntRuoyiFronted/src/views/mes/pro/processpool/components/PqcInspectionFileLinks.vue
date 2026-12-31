<template>
  <span v-if="!Array.isArray(files)" class="file-error">未返回检验文件信息</span>
  <span v-else-if="!files.length" class="file-note">无对应检验任务</span>
  <div v-else class="inspection-files">
    <div v-for="file in files" :key="file.taskId" class="inspection-file">
      <span v-if="files.length > 1 && file.fileName" class="file-name" :title="file.fileName">
        {{ file.fileName }}
      </span>
      <span v-if="file.common || file.versionNo" class="file-note">
        {{ file.common ? '通用 ' : '' }}{{ file.versionNo }}
      </span>
      <el-link
        v-if="file.status === 'AVAILABLE'"
        type="primary"
        :title="file.fileName"
        :aria-label="file.fileName ? '在线查看 ' + file.fileName : '在线查看检验规程'"
        @click.stop="emit('preview', file.taskId)"
      >在线查看</el-link>
      <span v-else-if="file.status === 'NOT_UPLOADED'" class="file-note">未上传</span>
      <span v-else class="file-error">规程版本异常</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { PqcInspectionFileLink } from '@/api/mes/pro/processpool'

defineProps<{ files?: PqcInspectionFileLink[] }>()
const emit = defineEmits<{ preview: [taskId: string] }>()
</script>

<style scoped>
.inspection-files {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 4px;
}
.inspection-file {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0 8px;
  overflow-wrap: anywhere;
}
.file-name {
  width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.file-note {
  color: var(--el-text-color-regular);
}
.file-error {
  color: var(--el-color-danger);
}
</style>
