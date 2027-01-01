<template>
  <div>
    <p>告警 {{ issues.length }} 条，其中缺料 {{ materialCount }} 条；当前显示 {{ filtered.length }} 条。</p>
    <div class="warning-toolbar">
      <el-input v-model="keyword" clearable placeholder="筛选工单、工序、物料或说明" />
      <el-button @click="exportWarnings">导出当前结果</el-button>
    </div>
    <el-table :data="filtered" border max-height="360" empty-text="没有匹配的告警">
      <el-table-column prop="workOrderCode" label="工单" min-width="150" />
      <el-table-column prop="processName" label="工序" min-width="120" />
      <el-table-column prop="materialCode" label="物料编码" min-width="150" />
      <el-table-column prop="materialName" label="物料名称" min-width="150" />
      <el-table-column prop="requiredQty" label="需求数量" min-width="100" />
      <el-table-column prop="availableQty" label="可用数量" min-width="100" />
      <el-table-column prop="shortageQty" label="缺料数量" min-width="100" />
      <el-table-column prop="message" label="说明" min-width="260"><template #default="{ row }">{{ businessDisplayText(row.message || '') }}</template></el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { businessDisplayText } from '@/utils/errorMessage'
import type { ProTaskAutoScheduleIssueVO } from '@/api/mes/pro/task/autoSchedule'

const props = defineProps<{ issues: ProTaskAutoScheduleIssueVO[] }>()
const keyword = ref('')
const materialCount = computed(() => props.issues.filter((issue) => Number(issue.shortageQty) > 0).length)
const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return props.issues.filter((issue) =>
    [issue.workOrderCode, issue.processName, issue.materialCode, issue.materialName, businessDisplayText(issue.message || '')]
      .join(' ').toLowerCase().includes(query)
  )
})
const exportWarnings = async () => {
  const { utils, writeFileXLSX } = await import('xlsx')
  const workbook = utils.book_new()
  const rows = filtered.value.map((issue) => [issue.workOrderCode, issue.processName,
    issue.materialCode, issue.materialName, issue.requiredQty, issue.availableQty,
    issue.shortageQty, businessDisplayText(issue.message || '')])
  utils.book_append_sheet(workbook, utils.aoa_to_sheet([
    ['工单', '工序', '物料编码', '物料名称', '需求数量', '可用数量', '缺料数量', '说明'], ...rows
  ]), '重排告警')
  writeFileXLSX(workbook, '重排告警.xlsx')
}
</script>

<style scoped>
.warning-toolbar { display: flex; gap: 8px; margin-bottom: 12px; }
@media (max-width: 600px) { .warning-toolbar { flex-wrap: wrap; } }
</style>
