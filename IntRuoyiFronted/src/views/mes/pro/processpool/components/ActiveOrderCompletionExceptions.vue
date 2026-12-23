<template>
  <section
    v-if="result.productionBlockers?.length || result.lossBlockers?.length"
    class="completion-exceptions"
    data-active-order-completion-exceptions
  >
    <div v-if="result.productionBlockers?.length" class="completion-exceptions__blocked" role="alert">
      <strong>以下工序暂不能完工</strong>
      <ul>
        <li v-for="(item, index) in result.productionBlockers" :key="index">{{ formatCompletionException(item) }}</li>
      </ul>
      请先在“报工管理”中核对报工和组长复核记录，再重新预览。
    </div>
    <div v-if="result.lossBlockers?.length" class="completion-exceptions__blocked" role="alert">
      <strong>请先核实损耗记录</strong>
      <ul>
        <li v-for="(item, index) in result.lossBlockers" :key="index">{{ formatCompletionException(item) }}</li>
      </ul>
    </div>
  </section>
</template>

<script setup lang="ts">
import type { TeamLeaderActiveOrderCompletionExceptionsRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { formatCompletionException } from './formatCompletionException'

defineProps<{
  result: Pick<TeamLeaderActiveOrderCompletionExceptionsRespVO, 'productionBlockers' | 'lossBlockers'>
}>()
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
</style>
