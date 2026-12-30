<template>
  <div v-if="offline" class="search-row">
    <el-input
      v-model="keyword" clearable maxlength="256" placeholder="输入文件编号或名称，搜索所有可升版文件"
      @input="clearResults" @keydown.enter.prevent="search" />
    <el-button type="primary" :loading="loading" :disabled="!keyword.trim()" @click="search">搜索</el-button>
    <el-button link type="primary" @click="toggle">{{ browsing ? '收起目录' : '按目录查找' }}</el-button>
  </div>
  <el-alert v-if="failure" :title="failure" type="error" :closable="false" />
  <div v-if="results" class="results">
    <p v-if="!results.length">没有匹配的可升版文件，请核对编号、名称或编辑权限。</p>
    <p v-if="results.length > 50">仅显示前 50 条，请输入更完整的编号或名称。</p>
    <button v-for="hit in results.slice(0, 50)" :key="hit.source.id" type="button" @click="emit('select', hit)">
      <strong>{{ hit.source.fileName }}</strong>
      <span>{{ hit.source.fileNumber }} · {{ hit.source.versionNo }}</span>
      <small>{{ hit.projectName }} {{ hit.projectCode }} / {{ hit.folderName }}</small>
    </button>
  </div>
  <slot v-if="!offline || browsing"></slot>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { searchRevisionSources, type RevisionMatch } from '@/api/dcc/controlledFile/controlledImports'

defineProps<{ offline: boolean }>()
const emit = defineEmits<{ select: [hit: RevisionMatch]; browse: [] }>()
const keyword = ref('')
const browsing = ref(false)
const results = ref<RevisionMatch[]>()
const failure = ref('')
const loading = ref(false)
let sequence = 0
const clearResults = () => {
  sequence++
  loading.value = false
  failure.value = ''
  results.value = undefined
}
const toggle = () => {
  clearResults()
  browsing.value = !browsing.value
  if (browsing.value) emit('browse')
}
const search = async () => {
  if (loading.value || !keyword.value.trim()) return
  clearResults()
  browsing.value = false
  loading.value = true
  const request = sequence
  try {
    const rows = await searchRevisionSources(keyword.value.trim())
    if (request === sequence) results.value = rows
  } catch (cause) {
    if (request === sequence) failure.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (request === sequence) loading.value = false
  }
}
</script>

<style scoped>
.search-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.search-row .el-input { flex: 1 1 210px; }
.results { max-height: 360px; overflow-y: auto; }
.results button {
  display: grid;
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
.results button:hover, .results button:focus-visible { background: var(--el-color-primary-light-9); }
.results span { color: var(--el-color-primary); }
.results small { color: var(--el-text-color-regular); font-size: 13px; }
</style>
