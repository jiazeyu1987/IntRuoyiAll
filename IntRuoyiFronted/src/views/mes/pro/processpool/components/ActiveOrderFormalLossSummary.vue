<template>
  <UnifiedListTemplate
    table-key="mes.pro.activeOrder.formalLossSummary"
    :show-query-form="false"
    :show-column-settings="false"
  >
    <template #table>
      <el-alert
        v-if="unitSource" :title="unitSource.message"
        :description="unitSource.status === 'AVAILABLE' ? undefined : '未找到领料单位的物料损耗默认按“支”显示。单位冲突会单独标明。'"
        :type="unitSource.status === 'AVAILABLE' ? 'info' : 'warning'" :closable="false" show-icon />
      <el-table :data="lossRows" :empty-text="emptyText" data-user-table-column-explicit border stripe>
        <el-table-column label="工序" prop="processName" min-width="150" />
        <el-table-column label="损耗类型" prop="reasonName" min-width="140" />
        <el-table-column label="损耗数量" prop="quantityText" min-width="160">
          <template #default="{ row }">
            <span :title="row.materialName">{{ row.quantityText }}</span>
          </template>
        </el-table-column>
        <el-table-column label="填写人" prop="submitterName" min-width="200">
          <template #default="{ row }">
            <slot v-if="row.submitterSignature" name="signature" :signature="row.submitterSignature"></slot>
            <span v-else>{{ row.submitterName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="审核人" prop="reviewerName" min-width="200">
          <template #default="{ row }">
            <slot v-if="row.reviewerSignature" name="signature" :signature="row.reviewerSignature"></slot>
            <span v-else>{{ row.reviewerName }}</span>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </UnifiedListTemplate>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { buildFormalLossSummaryRows } from './formalLossSummaryRows'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import type {
  FormalProductionLossSummary,
  FormalLossMaterialUnit,
  FormalLossMaterialUnitSource,
  TeamLeaderActiveOrderProcessDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{
  summary?: FormalProductionLossSummary
  processes: TeamLeaderActiveOrderProcessDetailRespVO[]
  inputMaterials?: FormalLossMaterialUnit[]
  unitSource?: FormalLossMaterialUnitSource
}>()

const lossRows = computed(() => buildFormalLossSummaryRows(props.summary, props.processes, props.inputMaterials))

const emptyText = computed(() => {
  if (!props.summary) return '未返回损耗汇总'
  if (props.summary.status === 'INVALID') return '损耗来源无效'
  if (props.summary.status === 'PENDING') return '损耗待核实'
  return '暂无损耗明细'
})
</script>
