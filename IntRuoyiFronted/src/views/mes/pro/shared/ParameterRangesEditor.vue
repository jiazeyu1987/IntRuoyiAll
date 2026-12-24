<template>
  <div class="parameter-ranges">
    <el-select :model-value="parameter.validationMode ?? 'LEGACY'" aria-label="数值校验方式" @change="switchMode">
      <el-option label="单区间（原规则）" value="LEGACY" />
      <el-option label="参考 · 越界提示，可提交" value="REFERENCE" />
      <el-option label="强制 · 越界禁止提交" value="REQUIRED" />
    </el-select>
    <template v-if="parameter.validationMode">
      <div v-for="(row, index) in parameter.ranges" :key="index" class="range-row">
        <el-input :model-value="row.productSpecification" :aria-label="`区间 ${index + 1} 产品型号`"
          placeholder="产品型号" @update:model-value="update(index, { productSpecification: $event || undefined })"
          @change="update(index, { productSpecification: $event.trim() || undefined })" />
        <el-input-number v-decimal-display :model-value="row.lowerLimit" :controls="false" placeholder="下限"
          :aria-label="`区间 ${index + 1} 下限`" @update:model-value="update(index, { lowerLimit: $event })" />
        <span>至</span>
        <el-input-number v-decimal-display :model-value="row.upperLimit" :controls="false" placeholder="上限"
          :aria-label="`区间 ${index + 1} 上限`" @update:model-value="update(index, { upperLimit: $event })" />
        <el-button link type="primary" :disabled="row.lowerLimit == null" @click="update(index, { upperLimit: row.lowerLimit })">固定</el-button>
        <el-button link type="danger" :disabled="parameter.ranges?.length === 1" @click="remove(index)">删除</el-button>
      </div>
      <el-button link type="primary" @click="add">＋ 添加区间</el-button>
      <div class="range-note">上下限均包含在内。填下限后点“固定”即可设为固定值。型号全部留空表示通用，否则须逐行填写工单规格型号，同型号可填多行。</div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import type { DeviceParameterRange, DeviceParameterRanges, ParameterValidationMode } from '@/api/mes/pro/parameterRanges'

interface Rule extends DeviceParameterRanges {
  lowerLimit?: number | null
  upperLimit?: number | null
}
const props = defineProps<{ parameter: Rule }>()
const emit = defineEmits<{ change: [changes: Rule] }>()
const switchMode = (mode: ParameterValidationMode | 'LEGACY') => {
  if (mode === 'LEGACY') {
    emit('change', { validationMode: undefined, ranges: undefined })
    return
  }
  const { ranges, lowerLimit, upperLimit } = props.parameter
  emit('change', {
    validationMode: mode,
    ranges: ranges ?? [{ lowerLimit: lowerLimit ?? undefined, upperLimit: upperLimit ?? undefined }],
    lowerLimit: undefined,
    upperLimit: undefined
  })
}
const update = (index: number, patch: DeviceParameterRange) => {
  emit('change', { ranges: props.parameter.ranges!.map((row, i) => i === index ? { ...row, ...patch } : row) })
}
const remove = (index: number) => emit('change', { ranges: props.parameter.ranges!.filter((_, i) => i !== index) })
const add = () => emit('change', { ranges: [...props.parameter.ranges!, {}] })
</script>

<style scoped>
.parameter-ranges { width: 100%; min-width: 0; }
.parameter-ranges .el-select { width: 100%; }
.range-row { display: grid; grid-template-columns: 1.45fr 1fr auto 1fr auto auto; align-items: center; gap: 6px; margin-top: 6px; }
.range-row .el-input-number { width: 100%; min-width: 0; }
.range-row .el-button { margin: 0; }
.range-note { color: var(--el-text-color-regular); font-size: 12px; line-height: 1.5; }
</style>
