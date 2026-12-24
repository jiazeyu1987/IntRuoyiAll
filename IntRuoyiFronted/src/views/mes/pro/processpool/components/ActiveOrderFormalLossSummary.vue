<template>
  <UnifiedListTemplate
    table-key="mes.pro.activeOrder.formalLossSummary"
    :show-query-form="false"
    :show-column-settings="false"
  >
    <template #table>
      <el-table :data="lossRows" :empty-text="emptyText" data-user-table-column-explicit border stripe>
        <el-table-column label="工序" prop="processName" min-width="150" />
        <el-table-column label="损耗类型" prop="reasonName" min-width="140" />
        <el-table-column label="损耗个数" :formatter="decimalColumn" prop="quantity" min-width="100" />
        <el-table-column label="填写人" prop="submitterName" min-width="110" />
        <el-table-column label="审核人" prop="reviewerName" min-width="110" />
      </el-table>
    </template>
  </UnifiedListTemplate>
</template>

<script setup lang="ts">
import { decimalColumn } from '@/utils/decimalDisplay'
import { computed } from 'vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import type {
  FormalProductionLossSummary,
  TeamLeaderActiveOrderProcessDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{
  summary?: FormalProductionLossSummary
  processes: TeamLeaderActiveOrderProcessDetailRespVO[]
}>()

const lossRows = computed(() => {
  if (!props.summary) return []
  return props.summary.sources.flatMap((source) => {
    const process = props.processes.find(
      (row) =>
        String(row.routeProcessId) === String(source.routeProcessId) &&
        String(row.processId) === String(source.processId)
    )
    // 同一道工序可能多次报工，人员只取这条正式损耗对应的报工记录。
    const submission = process?.submissions.find((row) => String(row.eventId) === source.eventId)
    return source.lossDetails.map((item) => ({
      processName: process?.processName ?? '未匹配工序',
      reasonName: item.reasonName,
      quantity: item.quantity,
      submitterName: submission?.submitterName ?? '未记录',
      reviewerName: submission?.reviewerName ?? '未记录'
    }))
  })
})

const emptyText = computed(() => {
  if (!props.summary) return '未返回损耗汇总'
  if (props.summary.status === 'INVALID') return '损耗来源无效'
  if (props.summary.status === 'PENDING') return '损耗待核实'
  return '暂无损耗明细'
})
</script>
