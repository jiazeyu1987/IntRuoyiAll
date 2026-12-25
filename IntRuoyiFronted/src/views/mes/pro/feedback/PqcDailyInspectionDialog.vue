<template>
  <el-dialog
    v-model="visible"
    :title="processName + (add ? ' · 增加一天' : ' · 修改日期和产量')"
    width="min(480px, 94vw)"
    append-to-body
    :show-close="!saving"
    :close-on-press-escape="!saving"
    :close-on-click-modal="false"
  >
    <p>同一天多次报工，请填写当天合计产量。首检、巡检按各项目的规程计算。</p>
    <el-form label-position="top" @submit.prevent="submit">
      <div v-for="(day, i) in days" :key="i" class="day">
        <el-form-item :label="days.length === 2 && !i ? '原生产日期' : '生产日期'">
          <el-date-picker
            v-model="day.date"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择生产日期"
            :disabled="saving"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="当天合计产量">
          <el-input-number
            v-model="day.quantity"
            :min="1"
            :controls="false"
            :disabled="saving"
            placeholder="输入正整数"
            style="width: 100%"
          />
        </el-form-item>
      </div>
    </el-form>
    <el-alert
      v-if="resetDraft"
      type="warning"
      :closable="false"
      title="修改原日期或产量会重新计算抽样量，原日期未签名的检验结果需要重新填写。"
    />
    <p v-if="error" role="alert" class="error">{{ error }}</p>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import type { FrontlinePqcProcessVO, FrontlinePqcTaskOptionVO, PqcDailyInspectionRequest } from '@/api/mes/pro/feedback'

const props = defineProps<{ save: (request: PqcDailyInspectionRequest) => Promise<void> }>()
const visible = ref(false)
const saving = ref(false)
const resetDraft = ref(false)
const error = ref('')
const processName = ref('')
const add = ref(false)
const days = ref<{ date: string; quantity?: number }[]>([])
let source: Pick<PqcDailyInspectionRequest, 'activeOrderId' | 'sourceTaskId' | 'sourceDate' | 'expectedDailyQuantity'>
let otherDates: Set<string>

const open = (process: FrontlinePqcProcessVO, task: FrontlinePqcTaskOptionVO, append: boolean) => {
  const daily = process.pqcTaskOptions.filter(t => t.inspectionRuleKey !== 'FINAL')
  const original = daily.filter(t => t.businessDate === task.businessDate)
  const split = append && task.dailyProductionQuantity == null &&
    original.every(t => t.taskStatus === 'PENDING' && !t.returnedSubmission)
  source = {
    activeOrderId: process.activeOrderId,
    sourceTaskId: task.pqcTaskId,
    sourceDate: task.businessDate,
    expectedDailyQuantity: task.dailyProductionQuantity
  }
  processName.value = process.qaProcessName
  add.value = append
  resetDraft.value = !append || split
  otherDates = new Set(daily.filter(t => !resetDraft.value || t.businessDate !== task.businessDate)
    .map(t => t.businessDate))
  days.value = []
  if (resetDraft.value) days.value.push({ date: task.businessDate, quantity: task.dailyProductionQuantity ?? undefined })
  if (append) days.value.push({ date: '' })
  error.value = ''
  visible.value = true
}

const submit = async () => {
  if (saving.value) return
  const entries = days.value
  if (entries.some(d => !d.date || !Number.isSafeInteger(d.quantity) || Number(d.quantity) <= 0)) {
    error.value = '请选择生产日期并填写正整数产量。'
    return
  }
  if (entries.some(d => otherDates.has(d.date)) || new Set(entries.map(d => d.date)).size !== entries.length) {
    error.value = '同一天只登记一组检验，请合并当天产量后修改原记录。'
    return
  }
  const day = entries[entries.length - 1]
  if (!add.value && day.date === source.sourceDate && day.quantity === source.expectedDailyQuantity) {
    visible.value = false
    return
  }
  saving.value = true
  error.value = ''
  try {
    await props.save({
      ...source, add: add.value, productionDate: day.date, quantity: day.quantity!,
      ...(entries.length === 2 ? { initialDate: entries[0].date, initialQuantity: entries[0].quantity } : {})
    })
    visible.value = false
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.day {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 12px;
}
.day > * { min-width: 0; }
.error { color: var(--el-color-danger); }
</style>
