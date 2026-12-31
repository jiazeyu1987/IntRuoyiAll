<template>
  <div data-pqc-inspection-review>
    <el-alert v-if="result.error" :title="result.error" type="error" :closable="false" show-icon />
    <template v-else>
      <el-table :data="result.rows" border stripe :span-method="spanMethod" row-key="key" data-pqc-leader-item-snapshot-table>
        <el-table-column label="工序" prop="processName" min-width="90" />
        <el-table-column label="检验项目" prop="itemName" min-width="110" />
        <el-table-column label="检验方法 / 标准" min-width="220">
          <template #default="{ row }"><div>{{ row.inspectionMethod }}</div><div>{{ formatPqcReviewStandard(row) }}<div v-if="row.inspectionTool">量具 {{ row.inspectionTool }}</div><div>{{ row.samplingPlanText }}</div><div v-if="row.standardPrecision != null">小数位 {{ row.standardPrecision }}</div></div></template>
        </el-table-column>
        <el-table-column label="检验方式 / 轮次" min-width="134">
          <template #default="{ row }">{{ inspectionLabel(row.inspectionType) }} / 第 {{ row.roundNo }} 轮<div>{{ formatPqcBusinessDate(row.businessDate) ?? '业务日期异常' }}</div></template>
        </el-table-column>
        <el-table-column label="生产数量（支）" width="125"><template #default="{ row }">{{ row.inspectionTotal == null ? '未记录' : displayDecimal(row.inspectionTotal) }}</template></el-table-column>
        <el-table-column label="检验数量（支）" width="125">
          <template #default="{ row }">
            <el-popover
              trigger="click"
              :persistent="false"
              width="min(640px, 90vw)"
              :title="`${row.itemName} · ${inspectionLabel(row.inspectionType)} / 第 ${row.roundNo} 轮`"
            >
              <template #reference>
                <el-button link type="primary">
                  {{ row.sampleValues.length }}
                  <template v-if="row.inSignature && !readonly">
                    · {{ checked.includes(row.key) ? '已复核' : '去复核' }}
                  </template>
                  <template v-else>· 查看</template>
                </el-button>
              </template>
              <el-scrollbar max-height="40vh">
                <FrontlinePqcSampleResults
                  :values="row.sampleValues"
                  :choice="row.choice"
                  :unit="row.standardUnit"
                  :lower-limit="row.standardLowerLimit"
                  :upper-limit="row.standardUpperLimit"
                />
              </el-scrollbar>
              <div class="mt-8px flex items-center justify-between">
                <span>记录状态 · {{ reviewStatusLabel(row.submissionReviewStatus) }}</span>
                <div v-if="row.inSignature && !readonly" class="flex items-center gap-12px">
                  <el-checkbox
                    :model-value="checked.includes(row.key)"
                    :aria-label="row.processName + row.itemName + row.inspectionType + row.eventId + '已复核'"
                    :disabled="disabled"
                    @change="toggle(row.key, $event)"
                  >
                    已复核
                  </el-checkbox>
                  <slot v-if="complete" name="signature" :record="detail"></slot>
                </div>
                <el-tag v-else effect="plain">{{ row.inSignature ? '当前记录' : '参考记录' }}</el-tag>
              </div>
            </el-popover>
          </template>
        </el-table-column>
        <el-table-column label="损耗数量（支）" width="125"><template #default="{ row }">{{ row.lossQuantity }}</template></el-table-column>
        <el-table-column label="检验设备" min-width="112"><template #default="{ row }"><div>{{ row.selectedEquipmentName }}</div><div>{{ row.selectedEquipmentCode }}</div><div>{{ row.selectedEquipmentNumber }}</div></template></el-table-column>
        <el-table-column label="判定" width="72"><template #default="{ row }">{{ formatPqcReviewJudgement(row.judgement) }}</template></el-table-column>
        <el-table-column label="检验员 / 提交时间" min-width="188">
          <template #default="{ row }">
            <div>{{ row.employeeName }}</div>
            <div>{{ row.initialSubmittedAt != null ? '重新提交 ' : '' }}{{ formatDateTimeValue(row.submittedAt) }}</div>
            <div v-if="row.initialSubmittedAt != null">首次提交 {{ formatDateTimeValue(row.initialSubmittedAt) }}</div>
            <small>事件 {{ row.eventId }}</small>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </div>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ProcessPoolTimelineDetailVO } from '@/api/mes/pro/processpool'
import { displayDecimal } from '@/utils/decimalDisplay'
import { formatDateTimeValue } from '@/utils/formatTime'
import { formatPqcBusinessDate } from '@/api/mes/pro/feedback/pqcProjection'
import FrontlinePqcSampleResults from '../../feedback/FrontlinePqcSampleResults.vue'
import { buildPqcReviewItems, isPqcReviewComplete, formatPqcReviewStandard, formatPqcReviewJudgement } from './pqcInspectionReview'
const props = defineProps<{ detail: ProcessPoolTimelineDetailVO; readonly?: boolean; disabled?: boolean }>()
const emit = defineEmits<{ reviewed: [complete: boolean] }>()
const checked = ref<string[]>([])
const reviewStatusLabel = (status?: string) => {
  if (status === 'APPROVED') return '已批准'
  if (status === 'PENDING') return '待复核'
  if (status === 'REJECTED') return '已驳回'
  return status || '未记录复核状态'
}
const result = computed(() => buildPqcReviewItems(props.detail))
const scope = computed(() => props.detail.expectedReviews?.map(context => String(context.eventId)) || [])
const complete = computed(() => !props.readonly && !result.value.error && isPqcReviewComplete(result.value.rows, checked.value, scope.value))
const toggle = (key: string, value: unknown) => {
  checked.value = value ? [...new Set([...checked.value, key])] : checked.value.filter(item => item !== key)
}
watch(() => JSON.stringify(props.detail), () => { checked.value = []; emit('reviewed', false) }, { immediate: true, flush: 'sync' })
watch(complete, value => emit('reviewed', value), { immediate: true, flush: 'sync' })
const inspectionLabel = (type: string) => ({ FIRST: '首检', PATROL: '巡检', FINAL: '末检' }[type] || type)
const spanMethod = ({ rowIndex, columnIndex }: { rowIndex: number; columnIndex: number }) => {
  if (columnIndex > 2) return { rowspan: 1, colspan: 1 }
  const rows = result.value.rows
  const key = rows[rowIndex].groupKey
  if (rowIndex > 0 && rows[rowIndex - 1].groupKey === key) return { rowspan: 0, colspan: 0 }
  let span = 1
  while (rowIndex + span < rows.length && rows[rowIndex + span].groupKey === key) span++
  return { rowspan: span, colspan: 1 }
}
</script>
