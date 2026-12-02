<template>
  <p>这里记录离职或转岗时，你实际移出或接收的任务。交接完成后，接收人仍须继续办理。</p>
  <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
  <el-button @click="load" :loading="loading">刷新记录</el-button>
  <el-table :data="rows" v-loading="loading" empty-text="没有本人移入或移出的记录">
    <el-table-column label="来源" width="110">
      <template #default="{ row }">{{ sourceNames[row.sourceType] }}</template>
    </el-table-column>
    <el-table-column prop="direction" label="方向" width="68" />
    <el-table-column label="单据类型" width="100">
      <template #default="{ row }">{{ row.documentType === 'RESIGNATION' ? '离职单' : '转岗单' }}</template>
    </el-table-column>
    <el-table-column prop="documentNo" label="单号" min-width="130" />
    <el-table-column prop="taskName" label="任务" min-width="160" />
    <el-table-column prop="previousName" label="原处理人" min-width="100" />
    <el-table-column prop="recipientName" label="接收人" min-width="100" />
    <el-table-column prop="reason" label="交接原因" min-width="180" />
    <el-table-column label="交接时间" min-width="170">
      <template #default="{ row }">{{ formatDateTimeValue(row.createTime) }}</template>
    </el-table-column>
  </el-table>
  <Pagination v-model:page="pageNo" v-model:limit="pageSize" :total="total" @pagination="load" />
</template>

<script setup lang="ts">
import { ref, onMounted, onActivated, onDeactivated, onBeforeUnmount, watch } from 'vue'
import { useUserStore } from '@/store/modules/user'
import request from '@/config/axios'
import { formatDateTimeValue } from '@/utils/formatTime'

interface PersonnelHandoverRecord {
  sourceType: 'BPM' | 'EDHR_TASK' | 'DCC_TASK'
  direction: string
  documentType: 'RESIGNATION' | 'TRANSFER'
  documentNo: string
  taskName: string
  previousName: string
  recipientName: string
  reason: string
  createTime: string
}
const sourceNames = { BPM: '普通流程', EDHR_TASK: 'eDHR任务', DCC_TASK: '文控任务' }
const userStore = useUserStore()
const rows = ref<PersonnelHandoverRecord[]>([]), pageNo = ref(1), pageSize = ref(10), total = ref(0)
const loading = ref(false), error = ref('')
let sequence = 0
let active = true
const invalidate = () => {
  ++sequence
  rows.value = []
  total.value = 0
  error.value = ''
  loading.value = false
}
const load = async () => {
  if (!active) return
  const actor = userStore.getUser.id
  const current = ++sequence
  const isCurrent = () => active && current === sequence && actor === userStore.getUser.id
  loading.value = true
  error.value = ''
  try {
    const page = await request.get<{ list: PersonnelHandoverRecord[]; total: number }>({ url: '/bpm/task/supervisor-handover/my-records', params: { pageNo: pageNo.value, pageSize: pageSize.value } })
    if (!isCurrent()) return
    rows.value = page.list
    total.value = page.total
  } catch (cause) {
    if (!isCurrent()) return
    rows.value = []
    total.value = 0
    error.value = '人员交接记录加载失败：' + String(cause instanceof Error ? cause.message : cause)
  } finally {
    if (isCurrent()) loading.value = false
  }
}
watch(() => userStore.getUser.id, () => { invalidate(); pageNo.value = 1; if (active) void load() })
onMounted(load)
onDeactivated(() => { active = false; invalidate() })
onActivated(() => { if (!active) { active = true; void load() } })
onBeforeUnmount(() => { active = false; invalidate() })
</script>
