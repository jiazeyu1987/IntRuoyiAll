<template>
  <el-button @click="open">公司证件原文</el-button>
  <el-dialog v-model="visible" title="公司证件原文" width="90%" append-to-body>
    <p>以下为 Excel“公司证件”工作表的原始记录，按原文保存公司名称、证件编号、日期、地址及附注。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-button v-if="error" @click="load">重新加载</el-button>
    <el-table v-else v-loading="loading" :data="rows" border max-height="560">
      <el-table-column prop="sourceFilename" label="来源文件" width="220" />
      <el-table-column prop="sourceRow" label="Excel 行号" width="100" />
      <el-table-column v-for="label in labels" :key="label" :label="label" min-width="180">
        <template #default="{ row }"><span class="original-text">{{ row.values[label] }}</span></template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="total, prev, pager, next" @current-change="load" />
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { getWorkbookCompanyDocuments, type WorkbookCompanyDocument } from '@/api/dcc/registrationCertificate/historicalImport'
const visible = ref(false)
const loading = ref(false)
const error = ref('')
const page = ref(1)
const total = ref(0)
const rows = ref<WorkbookCompanyDocument[]>([])
const labels = computed(() => [...new Set(rows.value.flatMap(row => Object.keys(row.values)))])
async function open() {
  visible.value = true
  page.value = 1
  await load()
}
async function load() {
  loading.value = true
  error.value = ''
  rows.value = []
  try {
    const result = await getWorkbookCompanyDocuments(page.value, 20)
    rows.value = result.list
    total.value = result.total
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
    total.value = 0
  } finally {
    loading.value = false
  }
}
</script>
<style scoped>
.original-text { white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
