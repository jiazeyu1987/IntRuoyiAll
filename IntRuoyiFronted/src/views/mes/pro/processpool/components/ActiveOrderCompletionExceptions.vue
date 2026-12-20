<template>
  <section
    class="completion-exceptions"
    :class="{ 'has-exceptions': result.orderExceptions.length }"
    data-active-order-completion-exceptions
  >
    <div v-if="!completed && result.lossBlockers?.length" class="completion-exceptions__blocked" role="alert">
      <strong>损耗来源需先核实（{{ result.lossBlockers.length }} 项）</strong>
      <ol>
        <li v-for="(item, index) in result.lossBlockers" :key="index">{{ item.message }} [{{ item.code }}]</li>
      </ol>
    </div>
    <strong
      :class="{ 'completion-exceptions__warning': result.orderExceptions.length }"
      :role="result.orderExceptions.length ? 'alert' : undefined"
    >{{ completed ? '完工异常记录' : '完工异常预览' }}（{{ result.orderExceptions.length }} 条）</strong>
    <div v-if="completed" class="completion-exceptions__receipt">
      <span v-if="result.completedAt != null">完工时间：{{ formatDateTimeValue(result.completedAt) }}</span>
      <span v-if="result.completedBy != null">完工人 ID：{{ result.completedBy }}</span>
    </div>
    <strong v-if="result.orderExceptions.some(item => item.code === 'LOSS_SOURCE_NOT_FORMED')">
      正式生产损耗合计待核实，请核对以下工序。
    </strong>
    <ol v-if="result.orderExceptions.length">
      <li v-for="(item, index) in result.orderExceptions" :key="index">
        <span class="completion-exceptions__code">{{ item.code }}</span>
        {{ item.message }}
      </li>
    </ol>
    <div v-else-if="!result.lossBlockers?.length">{{ completed ? '完工回执中无异常。' : '本次预览未发现异常。' }}</div>
    <div v-if="!completed" class="completion-exceptions__note">
      本地没有领料明细时，提交会尝试同步 ERP，可能发现新的差异。最终异常记录以完工回执为准。
    </div>
    <strong v-if="confirming && !completed && !result.lossBlockers?.length && result.simulationLossReviewKey">
      本单含旧版模拟报工。请核对模拟损耗为 0 后再提交，仅用于测试，不替代正式生产签名。
    </strong>
    <strong v-else-if="confirming && !completed && result.orderExceptions.length && !result.lossBlockers?.length">
      可带异常申请，仍需质量审核和签名。是否继续提交生产放行申请？
    </strong>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { TeamLeaderActiveOrderCompletionExceptionsRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { formatDateTimeValue } from '@/utils/formatTime'

const props = defineProps<{
  result: TeamLeaderActiveOrderCompletionExceptionsRespVO
  confirming?: boolean
}>()
const completed = computed(() => props.result.completedAt != null || props.result.completedBy != null)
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

.completion-exceptions ol {
  max-height: 28vh;
  padding-left: 1.6em;
  margin: 6px 0;
  overflow-y: auto;
  list-style: decimal;
}

.completion-exceptions__code {
  margin-right: 6px;
  font-weight: 600;
}

.completion-exceptions__receipt {
  display: flex;
  flex-wrap: wrap;
  gap: 0 20px;
}

.completion-exceptions__note {
  color: var(--el-text-color-regular);
  font-size: 14px;
}
</style>
