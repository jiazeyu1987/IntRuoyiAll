<template>
  <section class="formal-loss" :class="{ 'is-warning': totalIssue }" :role="totalIssue ? 'alert' : undefined">
    <strong>正式生产损耗合计：{{ totalIssue ?? summary?.lossQuantity }}</strong>
    <template v-if="summary">
      <span v-if="summary.determinationMode === 'STAGE1_SIMULATION_ZERO_REVIEW'">（模拟记录，不代表正式生产签名）</span>
      <span v-else-if="summary.status === 'HISTORICAL_FROZEN'">（历史完工回执）</span>
      <span v-if="summary.blockers.length">（{{ summary.blockers.length }} 项异常）</span>
      <ul v-if="summary.blockers.length">
        <li v-for="(item, index) in summary.blockers" :key="index">
          <strong>{{ processLabel(item) }}：</strong>
          {{ item.reason }}<span v-if="item.blockerType === 'LOSS_SOURCE_NOT_FORMED'">，损耗待核实</span>
          <span v-else-if="item.suggestion">。{{ item.suggestion }}</span>
        </li>
      </ul>
      <div v-else-if="summary.status === 'PENDING'">未返回待核实的工序明细。</div>
      <details v-if="summary.sources.length">
        <summary>已有损耗记录（{{ summary.sources.length }} 条）</summary>
        <ul>
          <li v-for="source in summary.sources" :key="source.eventId">
            {{ processLabel(source) }}：损耗 {{ source.lossQuantity }}（报工事件 #{{ source.eventId }}）
            <span v-for="item in source.lossDetails" :key="item.reasonId"> · {{ item.reasonName }} {{ item.quantity }}</span>
          </li>
        </ul>
      </details>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { FormalProductionLossSummary, TeamLeaderActiveOrderProcessDetailRespVO } from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{
  summary?: FormalProductionLossSummary
  processes: TeamLeaderActiveOrderProcessDetailRespVO[]
}>()

// 只展示服务端核实的总量，已有证据可能只覆盖部分工序。
const totalIssue = computed(() => {
  const summary = props.summary
  if (!summary) return '未返回损耗汇总，待核实'
  if (summary.status === 'INVALID') return '来源无效，请核实'
  if (summary.status === 'PENDING') return '待核实'
  if (!['VERIFIED', 'FROZEN', 'HISTORICAL_FROZEN'].includes(summary.status) || summary.blockers.length ||
      summary.lossQuantity == null || !String(summary.lossQuantity).trim()) return '汇总异常，待核实'
  return undefined
})

const processLabel = (item: { routeProcessId?: number | string; processId?: number | string }) => {
  const process = props.processes.find(row => String(row.routeProcessId) === String(item.routeProcessId) &&
    String(row.processId) === String(item.processId))
  if (process?.processName) return process.processName
  return item.routeProcessId != null ? `路线工序 #${item.routeProcessId}` : '工序未标明'
}
</script>

<style scoped>
.formal-loss {
  margin: 8px 0;
  padding: 8px 12px;
  background: var(--el-fill-color-light);
  overflow-wrap: anywhere;
}
.is-warning {
  border-left: 3px solid var(--el-color-warning);
  background: var(--el-color-warning-light-9);
}
.is-warning > strong {
  color: var(--el-color-danger);
}
.formal-loss ul {
  max-height: 22vh;
  margin: 4px 0;
  overflow-y: auto;
}
.formal-loss summary {
  cursor: pointer;
}
</style>
