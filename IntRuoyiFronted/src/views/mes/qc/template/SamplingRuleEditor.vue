<template>
  <div class="sampling-rule-editor">
    <el-select :model-value="inspectionLevel" placeholder="检验水平" aria-label="巡检检验水平"
      :disabled="disabled" @update:model-value="$emit('update:inspectionLevel', $event)">
      <el-option v-for="level in levels" :key="level" :value="level"
        :label="level.startsWith('S') ? `S-${level.slice(1)}` : level" />
    </el-select>
    <span>AQL</span>
    <el-select :model-value="aql" placeholder="选择AQL" aria-label="AQL" :disabled="disabled"
      @update:model-value="$emit('update:aql', $event ?? undefined)">
      <el-option v-for="value in aqlValues" :key="value" :value="value" :label="aqlLabels[value]" />
    </el-select>
  </div>
</template>
<script setup lang="ts">
import { AQL_VALUES } from '@/utils/qcSampling'

defineProps<{ inspectionLevel?: string; aql?: number; disabled?: boolean }>()
defineEmits<{ 'update:inspectionLevel': [value: string]; 'update:aql': [value: number | undefined] }>()
const levels = ['I', 'II', 'III', 'S1', 'S2', 'S3', 'S4']
const aqlValues = AQL_VALUES
const aqlLabels: Record<number, string> = {
  0.01: '0.010', 0.015: '0.015', 0.025: '0.025', 0.04: '0.040', 0.065: '0.065', 0.1: '0.10',
  0.15: '0.15', 0.25: '0.25', 0.4: '0.40', 0.65: '0.65', 1: '1.0', 1.5: '1.5', 2.5: '2.5',
  4: '4.0', 6.5: '6.5', 10: '10', 15: '15', 25: '25', 40: '40', 65: '65', 100: '100',
  150: '150', 250: '250', 400: '400', 650: '650', 1000: '1000'
}
</script>
<style scoped>
.sampling-rule-editor { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.sampling-rule-editor .el-select { width: 110px; }
.sampling-rule-editor .el-select:last-child { width: 140px; }
</style>
