<template>
  <span @input.capture="checkCompleteInput" @change.capture="validateInput" @keydown.enter.capture="validateInput">
    <el-date-picker
      :key="pickerRevision"
      :model-value="modelValue"
      type="date"
      format="YYYY-MM-DD"
      placeholder="YYYY-MM-DD"
      aria-label="定位日期"
      :disabled="disabled"
      :append-to="appendTo"
      style="width: 160px"
      @update:model-value="emit('update:modelValue', $event)"
    />
  </span>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'

defineProps<{ modelValue: Date | null; disabled?: boolean; appendTo?: HTMLElement }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: Date | null): void }>()
const pickerRevision = ref(0)
const rejectedInputs = new WeakSet<HTMLInputElement>()

const isCalendarDate = (text: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text)) return false
  const [year, month, day] = text.split('-').map(Number)
  const date = new Date(0)
  date.setFullYear(year, month - 1, day)
  return year > 0 && date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day
}

// 在日期组件的宽松解析之前检查原始输入，避免 2 月 30 日被转换为 3 月 2 日。
const validateInput = (event: Event) => {
  if (!(event.target instanceof HTMLInputElement)) return
  const text = event.target.value
  if (!text || isCalendarDate(text) || rejectedInputs.has(event.target)) return
  rejectedInputs.add(event.target)
  event.preventDefault()
  event.stopPropagation()
  emit('update:modelValue', null)
  pickerRevision.value++
  const appendTo = document.fullscreenElement instanceof HTMLElement ? document.fullscreenElement : document.body
  ElMessage.error({ message: '日期不存在或格式不正确，请输入有效日期（YYYY-MM-DD）', appendTo })
}

const checkCompleteInput = (event: Event) => {
  if (event.target instanceof HTMLInputElement && event.target.value.length >= 10) validateInput(event)
}
</script>
