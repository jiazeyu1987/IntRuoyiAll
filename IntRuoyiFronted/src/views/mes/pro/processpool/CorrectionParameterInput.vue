<template>
  <el-select v-if="valueType === 'SELECT'" :model-value="value" filterable allow-create
    default-first-option @update:model-value="update">
    <el-option v-for="option in options" :key="option" :label="option" :value="option" />
  </el-select>
  <el-select v-else-if="valueType === 'BOOLEAN'" :model-value="value" @update:model-value="update">
    <el-option label="是" :value="1" />
    <el-option label="否" :value="0" />
  </el-select>
  <el-input v-else-if="valueType === 'TEXT_STANDARD'" :model-value="value" @update:model-value="update" />
  <div v-else class="numeric-reading" :class="{ 'is-out-of-range': warning }">
    <el-input-number v-decimal-display :aria-label="String($attrs['aria-label'] ?? '')" :model-value="typeof value === 'number' ? value : undefined"
      :precision="!rangeDescription && valueType === 'INTEGER' ? 0 : undefined" :controls="false" @update:model-value="update" />
    <small aria-live="polite">{{ warning ? warning + '，' : '' }}{{ rangeText }}</small>
  </div>
</template>

<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { displayDecimal } from '@/utils/decimalDisplay'
import { computed } from 'vue'

const props = defineProps<{
  value?: number | string
  valueType?: string
  options: string[]
  rangeDescription?: string
  outsideRanges?: boolean
  lowerLimit?: number | string
  upperLimit?: number | string
  standardText?: string
  unit?: string
}>()
const bound = (raw?: number | string) =>
  raw != null && String(raw).trim() !== '' && Number.isFinite(Number(raw)) ? Number(raw) : undefined
const low = computed(() => bound(props.lowerLimit))
const high = computed(() => bound(props.upperLimit))
const warning = computed(() => {
  if (typeof props.value !== 'number') return ''
  if (props.rangeDescription) return props.outsideRanges ? '超出范围' : ''
  if (low.value !== undefined && props.value < low.value) return '低于下限'
  if (high.value !== undefined && props.value > high.value) return '高于上限'
  return ''
})
const rangeText = computed(() => {
  const unit = props.unit || ''
  if (props.rangeDescription) return `${props.rangeDescription} ${unit}`.trim()
  if (low.value !== undefined && high.value !== undefined) return `阈值范围：${displayDecimal(low.value)}–${displayDecimal(high.value)}${unit}`
  if (low.value === undefined && high.value === undefined) {
    return props.standardText ? `标准：${props.standardText}（未设上下限）` : '未设上下限'
  }
  return [
    low.value === undefined ? '' : `下限 ${displayDecimal(low.value)}${unit}`,
    high.value === undefined ? '' : `上限 ${displayDecimal(high.value)}${unit}`
  ].filter(Boolean).join('，')
})
const emit = defineEmits<{ (event: 'change', value: number | string | undefined): void }>()
const update = (value: number | string | undefined) => emit('change', value)
</script>

<style scoped>
.numeric-reading { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 12px; }
.numeric-reading :deep(.el-input-number) { width: 150px; max-width: 100%; }
.numeric-reading small { color: var(--el-text-color-secondary); line-height: 1.4; }
.is-out-of-range small, .is-out-of-range :deep(.el-input__inner) { color: var(--el-color-danger); }
.is-out-of-range :deep(.el-input__wrapper) { box-shadow: 0 0 0 1px var(--el-color-danger) inset; }
</style>
