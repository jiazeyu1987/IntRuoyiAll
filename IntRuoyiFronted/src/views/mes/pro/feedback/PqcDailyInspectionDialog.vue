<template>
  <el-dialog
    v-model="visible"
    :title="processName + (add ? ' · 增加一天' : ' · 登记生产日期')"
    width="min(480px, 94vw)"
    append-to-body
    :show-close="!saving"
    :close-on-press-escape="!saving"
    :close-on-click-modal="false"
  >
    <p>按实际生产日期合计已审核的报工。每天按订单总量计算巡检抽样量。</p>
    <el-form label-position="top" @submit.prevent="submit">
      <div v-for="(day, i) in days" :key="i" class="day">
        <el-form-item :label="days.length === 2 && !i ? '原生产日期' : '生产日期'">
          <el-select v-model="day.date" placeholder="选择生产日期" :disabled="saving || !available.length"
                     aria-label="生产日期" @change="error = ''">
            <el-option v-for="option in available" :key="option.date" :value="option.date"
                       :label="option.date" :disabled="otherDates.has(option.date)" />
          </el-select>
        </el-form-item>
        <el-form-item label="当天合计产量">
          <output>{{ quantity(day.date) == null ? '—' : quantity(day.date) + ' 支' }}</output>
        </el-form-item>
      </div>
    </el-form>
    <el-alert
      v-if="resetDraft && available.length"
      type="warning"
      :closable="false"
      title="保存后，原日期未签名的检验结果需要重新填写。"
    />
    <p v-if="error" role="alert" class="error">{{ error }}</p>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!available.length" @click="submit">确认保存</el-button>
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
const days = ref<{ date: string }[]>([])
const available = ref<NonNullable<FrontlinePqcProcessVO['productionDays']>>([])
const quantity = (date: string) => available.value.find(day => day.date === date)?.quantity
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
  const productionDays = process.productionDays
  available.value = Array.isArray(productionDays) ? productionDays : []
  days.value = []
  if (resetDraft.value) days.value.push({ date: quantity(task.businessDate) == null ? '' : task.businessDate })
  if (append) days.value.push({ date: '' })
  error.value = process.productionProblem || (!Array.isArray(productionDays)
    ? '系统未返回分日生产数据，请联系管理员核对前后端版本。'
    : available.value.length ? '' : '该工序暂无已审核通过的生产报工。')
  visible.value = true
}

const submit = async () => {
  if (saving.value) return
  const entries = days.value.map(day => ({ date: day.date, quantity: quantity(day.date) }))
  if (entries.some(d => !d.date || !Number.isSafeInteger(d.quantity) || Number(d.quantity) <= 0)) {
    error.value = '请选择有有效报工的生产日期。'
    return
  }
  if (entries.some(d => otherDates.has(d.date)) || new Set(entries.map(d => d.date)).size !== entries.length) {
    error.value = '同一天只登记一组检验，请选择其他日期。'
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
