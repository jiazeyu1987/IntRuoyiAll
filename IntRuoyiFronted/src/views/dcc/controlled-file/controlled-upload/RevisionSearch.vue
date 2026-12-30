<template>
  <RevisionSourcePicker v-if="project" ref="picker" :folders="folders" @select="load" @clear="clearResults" />
  <div v-else class="search-row">
    <el-input
      v-model="keyword" clearable maxlength="256" placeholder="输入文件编号或名称，搜索所有可升版文件"
      @input="schedule" @keydown.enter.prevent="search" />
    <el-button type="primary" :loading="loading && !folder" :disabled="!keyword.trim()" @click="search">搜索</el-button>
  </div>
  <p v-if="folder" class="location">当前目录 · {{ folder.path }}</p>
  <el-alert v-if="failure" :title="failure" type="error" :closable="false" />
  <p v-else-if="loading" role="status">正在查找可升版文件…</p>
  <div v-else-if="results" class="results">
    <p v-if="!results.length">{{ folder ? '该目录下没有可升版文件，请选择其他目录或按编号搜索。' :
      '未找到可升版文件。请核对编号、名称、文件状态及升版权限。' }}</p>
    <div v-if="!results.length && alternatives.length" class="alternatives">
      <span>查看其他同名目录</span>
      <button v-for="item in alternatives" :key="item.value" type="button" @click="picker?.jump(item)">
        <span>{{ item.path }}</span>
      </button>
    </div>
    <p v-if="results.length > 50 && !folder">仅显示前 50 条，请输入更完整的编号或名称。</p>
    <button
      v-for="row in results.slice(0, folder ? results.length : 50)" :key="row.source.id"
      type="button" @click="choose(row)">
      <strong>{{ row.source.fileName }}</strong>
      <span>{{ row.source.fileNumber }} · {{ row.source.versionNo }}</span>
      <small v-if="row.hit">{{ hitLocation(row.hit) }}</small>
      <b>选择</b>
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import RevisionSourcePicker from './RevisionSourcePicker.vue'
import { getRevisionSources, searchRevisionSources, type RevisionMatch, type RevisionSource } from '@/api/dcc/controlledFile/controlledImports'
import type { QmsFolderOption } from './qms-folder-options'

interface Row { source: RevisionSource; hit?: RevisionMatch }
const props = defineProps<{ project?: string; activeProject?: string; folders: QmsFolderOption[] }>()
const picker = ref<InstanceType<typeof RevisionSourcePicker>>()
const emit = defineEmits<{ select: [hit: RevisionMatch]; choose: [source: RevisionSource, folder: string] }>()
const keyword = ref('')
const folder = ref<QmsFolderOption>()
const available = computed(() => {
  const options = new Map<string, QmsFolderOption>()
  const visit = (nodes: QmsFolderOption[]) => {
    for (const node of nodes) {
      if (!node.disabled) options.set(node.value, node)
      visit(node.children)
    }
  }
  visit(props.folders)
  return options
})
const alternatives = computed(() => [...available.value.values()].filter(item =>
  item.name === folder.value?.name && item.value !== folder.value?.value))
const hitLocation = (hit: RevisionMatch) => {
  const path = String(hit.projectId) === props.activeProject && available.value.get(String(hit.folderId))?.path
  if (!path) return hit.projectName + ' · 所在文件夹：' + hit.folderName
  return path === hit.projectName || path.startsWith(hit.projectName + ' / ') ? path : hit.projectName + ' / ' + path
}
const results = ref<Row[]>()
const failure = ref('')
const loading = ref(false)
let sequence = 0
let timer: ReturnType<typeof setTimeout> | undefined
const clearResults = () => {
  clearTimeout(timer)
  sequence++
  loading.value = false
  failure.value = ''
  results.value = undefined
  folder.value = undefined
}
const load = async (directory?: QmsFolderOption) => {
  clearResults()
  const request = sequence
  folder.value = directory
  loading.value = true
  try {
    let rows: Row[]
    if (directory) {
      if (!props.project) throw new Error('请先选择项目或文件库')
      rows = (await getRevisionSources(props.project, directory.value)).map(source => ({ source }))
    } else {
      rows = (await searchRevisionSources(keyword.value.trim())).map(hit => ({ source: hit.source, hit }))
    }
    if (request === sequence) results.value = rows
  } catch (cause) {
    if (request === sequence) failure.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (request === sequence) loading.value = false
  }
}
const search = () => {
  if (keyword.value.trim() && !loading.value) void load()
}
const schedule = () => {
  clearResults()
  if (keyword.value.trim()) timer = setTimeout(search, 350)
}
const choose = (row: Row) => {
  if (row.hit) emit('select', row.hit)
  else if (folder.value) emit('choose', row.source, folder.value.value)
}
onBeforeUnmount(clearResults)
</script>

<style scoped>
.search-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.search-row .el-input { flex: 1 1 210px; }
.results { max-height: 60vh; overflow-y: auto; }
.results button {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 5px;
  width: 100%;
  padding: 12px;
  text-align: left;
  cursor: pointer;
  overflow-wrap: anywhere;
  color: var(--el-text-color-primary);
  background: transparent;
  border: 0;
  border-top: 1px solid var(--el-border-color-lighter);
}
.results button > :not(b) { grid-column: 1; }
.results b { grid-column: 2; grid-row: 1 / 3; align-self: center; color: var(--el-color-primary); }
p { color: var(--el-text-color-regular); line-height: 1.6; overflow-wrap: anywhere; }
.results button:hover, .results button:focus-visible { background: var(--el-color-primary-light-9); }
.results span { color: var(--el-color-primary); }
.results small { color: var(--el-text-color-regular); font-size: 13px; }
</style>
