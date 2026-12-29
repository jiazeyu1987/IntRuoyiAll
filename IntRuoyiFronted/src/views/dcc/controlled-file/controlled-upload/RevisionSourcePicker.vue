<template>
  <el-button :disabled="!project" @click="open">选择原受控文件</el-button>
  <el-dialog v-model="visible" title="选择原受控文件" width="min(900px, 94vw)" append-to-body>
    <div class="flex gap-12px mb-16px">
      <el-tree-select v-model="folder" :data="folders" node-key="value" check-strictly default-expand-all
        :props="{ label: 'path', children: 'children', disabled: 'disabled' }" filterable placeholder="选择原文件目录" @change="load">
        <template #default="{ data }">{{ data.name }}</template>
      </el-tree-select>
      <el-input v-model="search" clearable placeholder="搜索文件名称或编号" />
    </div>
    <el-alert v-if="failure" :title="failure" type="error" :closable="false" />
    <el-table v-loading="loading" :data="filtered" max-height="440" row-key="id"
      :empty-text="folder ? '没有匹配的可升版有效文件' : '请先选择目录'">
      <el-table-column prop="fileName" label="文件名称" min-width="210" />
      <el-table-column prop="fileNumber" label="文件编号" min-width="150" />
      <el-table-column prop="versionNo" label="版本" width="90" />
      <el-table-column label="状态" width="80"><template #default>有效</template></el-table-column>
      <el-table-column width="80">
        <template #default="{ row }">
          <el-button link type="primary" @click="choose(row)">选择</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { QmsFolderOption } from './qms-folder-options'
import { getRevisionSources, type RevisionSource } from '@/api/dcc/controlledFile/controlledImports'

const props = defineProps<{ project: string; folders: QmsFolderOption[] }>()
const emit = defineEmits<{ select: [source: RevisionSource, folder: string] }>()
const visible = ref(false)
const folder = ref('')
const loading = ref(false)
const failure = ref('')
const search = ref('')
const rows = ref<RevisionSource[]>([])
const filtered = computed(() => rows.value.filter(row =>
  [row.fileName, row.fileNumber].some(value => value?.toLowerCase().includes(search.value.trim().toLowerCase()))
))
let sequence = 0
const load = async () => {
  const request = ++sequence
  loading.value = true
  failure.value = ''
  rows.value = []
  try {
    const data = await getRevisionSources(props.project, folder.value)
    if (request === sequence) rows.value = data
  } catch (cause) {
    if (request === sequence) failure.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (request === sequence) loading.value = false
  }
}
const open = () => {
  visible.value = true
  if (folder.value) void load()
}
const choose = (row: RevisionSource) => {
  emit('select', row, folder.value)
  visible.value = false
}
</script>
