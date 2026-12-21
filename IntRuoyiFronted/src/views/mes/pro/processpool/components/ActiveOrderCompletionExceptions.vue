<template>
  <section
    class="completion-exceptions"
    :class="{ 'has-exceptions': result.orderExceptions.length }"
    data-active-order-completion-exceptions
  >
    <div v-if="!completed && result.productionBlockers?.length" class="completion-exceptions__blocked" role="alert">
      <strong>以下工序暂不能完工</strong>
      <ul>
        <li v-for="(item, index) in result.productionBlockers" :key="index">{{ formatCompletionException(item) }}</li>
      </ul>
      请先在“报工管理”中核对报工和组长复核记录，再重新预览。
    </div>
    <div v-if="!completed && result.lossBlockers?.length" class="completion-exceptions__blocked" role="alert">
      <strong>请先核实损耗记录</strong>
      <ul>
        <li v-for="(item, index) in result.lossBlockers" :key="index">{{ formatCompletionException(item) }}</li>
      </ul>
    </div>
    <strong
      v-if="!blocked || result.orderExceptions.length"
      :class="{ 'completion-exceptions__warning': result.orderExceptions.length }"
      :role="result.orderExceptions.length ? 'alert' : undefined"
    >{{ completed ? '完工异常记录' : blocked ? '其他待确认异常' : '完工异常预览' }}</strong>
    <div v-if="completed && result.completedAt != null">
      完工时间：{{ formatDateTimeValue(result.completedAt) }}
    </div>
    <strong v-if="!completed && !blocked && result.orderExceptions.some(item => item.code === 'PRODUCTION_ZERO_CONFIRMED')">
      部分工序的确认产量为零，请逐项核实后再确认。
    </strong>
    <strong v-if="result.orderExceptions.some(item => item.code === 'LOSS_SOURCE_NOT_FORMED')">
      生产损耗总量还不能确定。缺少记录的工序不能按零损耗计算。
    </strong>
    <ul v-if="result.orderExceptions.length">
      <li v-for="(item, index) in result.orderExceptions" :key="index">
        {{ formatCompletionException(item) }}
      </li>
    </ul>
    <div v-else-if="!blocked">{{ completed ? '完工回执中无异常。' : '本次预览未发现异常。' }}</div>
    <div v-if="!completed" class="completion-exceptions__note">
      如果缺少领料明细，提交时系统会尝试同步领料记录，可能发现新的差异。请以完工回执为准。
    </div>
    <strong v-if="confirming && !completed && !blocked && result.simulationLossReviewKey">
      请确认模拟报工没有损耗后再提交。模拟记录仅用于测试，不替代正式生产签名。
    </strong>
    <strong v-else-if="confirming && !completed && result.orderExceptions.length && !blocked">
      有异常也可以提交，但仍需质量人员审核并签名。是否继续提交生产放行申请？
    </strong>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { TeamLeaderActiveOrderCompletionExceptionsRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { formatDateTimeValue } from '@/utils/formatTime'
import { formatCompletionException } from './formatCompletionException'

const props = defineProps<{
  result: TeamLeaderActiveOrderCompletionExceptionsRespVO
  confirming?: boolean
}>()
const completed = computed(() => props.result.completedAt != null || props.result.completedBy != null)
const blocked = computed(() => !completed.value && Boolean(
  props.result.productionBlockers?.length || props.result.lossBlockers?.length
))
</script>

<style scoped>
.completion-exceptions {
  padding: 12px 16px;
  line-height: 1.6;
  overflow-wrap: anywhere;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.completion-exceptions__blocked {
  margin-bottom: 10px;
  color: var(--el-color-danger);
}

.completion-exceptions__warning {
  display: block;
  color: var(--el-color-danger);
  font-size: 18px;
}

.has-exceptions {
  background: var(--el-color-warning-light-9);
  border-left: 3px solid var(--el-color-warning);
}

.completion-exceptions ul {
  max-height: 28vh;
  padding-left: 1.6em;
  margin: 6px 0;
  overflow-y: auto;
  list-style: disc;
}

.completion-exceptions li + li {
  margin-top: 6px;
}

.completion-exceptions__note {
  color: var(--el-text-color-regular);
  font-size: 14px;
}
</style>
