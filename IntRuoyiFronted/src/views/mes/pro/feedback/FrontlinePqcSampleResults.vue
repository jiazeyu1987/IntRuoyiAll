<template>
  <div class="frontline-pqc-result-detail__grid" role="list" aria-label="逐支检验结果" data-pqc-result-detail-table>
    <div v-for="(value, index) in values" :key="index" class="frontline-pqc-result-detail__sample" :class="{ 'is-out-of-range': isOutOfRange(value) }" role="listitem">
      <span class="frontline-pqc-result-detail__sample-label">第 {{ index + 1 }} 支</span>
      <el-tag v-if="choice" :type="value === '合格' ? 'success' : value === '不合格' ? 'danger' : 'info'"
        :data-pqc-result-detail-value="value || '待判定'">{{ value || '待判定' }}</el-tag>
      <strong v-else :data-pqc-result-detail-value="value || '待判定'">{{ displayDecimal(value) || '待判定' }}<template v-if="value"> {{ unit }}</template></strong>
    </div>
    <p v-if="!values.length">当前没有检验数量或结果记录。</p>
  </div>
</template>
<script setup lang="ts">
import { displayDecimal } from '@/utils/decimalDisplay'
const props = defineProps<{ values: string[]; choice: boolean; unit?: string; lowerLimit?: number | string; upperLimit?: number | string }>()
const isOutOfRange = (value: string) => !props.choice && value.trim() !== '' && Number.isFinite(Number(value)) &&
  ((props.lowerLimit != null && Number(value) < Number(props.lowerLimit)) ||
   (props.upperLimit != null && Number(value) > Number(props.upperLimit)))
</script>
<style scoped>
.frontline-pqc-result-detail__grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(110px, 1fr)); gap: 8px; }
.frontline-pqc-result-detail__sample { display: flex; flex-direction: column; gap: 5px; padding: 8px; border: 1px solid var(--el-border-color-light); border-radius: 4px; }
.frontline-pqc-result-detail__sample-label { color: var(--el-text-color-secondary); font-size: 12px; }
.is-out-of-range { color: var(--el-color-danger); border-color: var(--el-color-danger); }
</style>
