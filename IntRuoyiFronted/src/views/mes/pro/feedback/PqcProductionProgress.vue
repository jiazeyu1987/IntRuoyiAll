<template>
  <el-tooltip
    ref="tooltip"
    placement="left"
    effect="light"
    trigger="hover"
    enterable
    :offset="4"
    :popper-style="{ padding: '12px', boxShadow: 'var(--el-box-shadow-light)' }"
    :popper-options="popperOptions"
    :show-after="180"
    :hide-after="250"
    :persistent="false"
    @before-show="load"
    @before-hide="cancel"
  >
    <template #content>
      <div
        ref="details"
        class="progress-details"
        tabindex="-1"
        :style="{ width: columns.length * 520 + 'px' }"
      >
        <strong>{{ order.workOrderCode }} · 生产进度</strong>
        <p v-if="error" role="alert">{{ error }}</p>
        <p v-else-if="loading" role="status">正在读取各工序生产进度…</p>
        <p v-else-if="!rows.length">暂无工序</p>
        <template v-else>
          <span class="process-count">共 {{ rows.length }} 道工序</span>
          <div class="process-columns">
            <table v-for="column in columns" :key="column[0].routeProcessId">
              <thead>
                <tr>
                  <th>工序</th>
                  <th>已完成</th>
                  <th>总损耗</th>
                  <th>目标量</th>
                  <th>生产进度</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in column" :key="row.routeProcessId">
                  <td>{{ row.processName }}</td>
                  <td>{{ formatQuantity(row.submittedQuantity) }}</td>
                  <td>{{ formatQuantity(row.totalLossQuantity) }}</td>
                  <td>{{ formatQuantity(row.targetQuantity) }}</td>
                  <td>
                    <el-progress
                      v-if="row.targetQuantity > 0 && Number.isFinite(row.submittedQuantity)"
                      :percentage="ratio(row)"
                    />
                    <span v-else>数量无效</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </template>
      </div>
    </template>
    <button
      type="button"
      class="progress-entry"
      :aria-label="order.workOrderCode + ' 逐工序生产进度 ' + percentLabel"
      @focus="tooltip?.onOpen()"
      @blur="tooltip?.onClose()"
      @keydown.esc="tooltip?.hide()"
      @keydown.down.prevent="details?.scrollBy(0, 26)"
      @keydown.up.prevent="details?.scrollBy(0, -26)"
      @click="focusProgress"
    >
      <el-progress
        v-if="order.productionProgressPercent != null"
        :percentage="percent"
        :show-text="false"
        :stroke-width="8"
      />
      <span>{{ percentLabel }}</span>
    </button>
  </el-tooltip>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useResizeObserver, useWindowSize } from '@vueuse/core'
import { displayDecimal } from '@/utils/decimalDisplay'
import type { TooltipInstance } from 'element-plus'
import {
  ProFeedbackApi,
  type FrontlineActiveOrderVO,
  type FrontlineProductionProgress
} from '@/api/mes/pro/feedback'

const props = defineProps<{ order: FrontlineActiveOrderVO; percentLabel: string }>()
const percent = computed(() => Math.min(100, Number(props.order.productionProgressPercent)))
const formatQuantity = (quantity: number) =>
  Number.isFinite(quantity) ? `${displayDecimal(quantity)} 支` : '数量无效'
const ratio = (row: FrontlineProductionProgress) =>
  Math.min(100, Math.floor((row.submittedQuantity * 1000) / row.targetQuantity) / 10)
const rows = ref<FrontlineProductionProgress[]>([])
const loading = ref(false)
const error = ref('')
const tooltip = ref<TooltipInstance>()
const details = ref<HTMLElement>()
const popperOptions = {
  modifiers: [{ name: 'preventOverflow', options: { altAxis: true, tether: false } }]
}
useResizeObserver(details, () => tooltip.value?.updatePopper())
const { width, height } = useWindowSize()
const columns = computed(() => {
  // 预留浮层边距、标题和表头。单列放不下时，按工艺顺序从上到下分栏。
  const capacity = Math.max(1, Math.floor((height.value - 100) / 26))
  const available = Math.max(1, Math.floor((width.value - 40) / 440))
  const count = Math.min(available, Math.max(1, Math.ceil(rows.value.length / capacity)))
  const size = rows.value.length / count
  return Array.from({ length: count }, (_, i) =>
    rows.value.slice(Math.ceil(i * size), Math.ceil((i + 1) * size))
  )
})
let revision = 0
const focusProgress = (event: MouseEvent) => {
  if (event.currentTarget instanceof HTMLButtonElement) event.currentTarget.focus()
}
const cancel = () => {
  revision++
}
onBeforeUnmount(cancel)
const load = async () => {
  const request = ++revision
  loading.value = true
  error.value = ''
  try {
    const data = await ProFeedbackApi.getPqcProductionProgress(props.order.activeOrderId)
    if (request === revision) rows.value = data
  } catch (e) {
    if (request === revision) error.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (request === revision) loading.value = false
  }
}
</script>
<style scoped>
.progress-entry {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 0;
  color: var(--el-color-primary);
  background: transparent;
  border: none;
  cursor: pointer;
}
.progress-entry .el-progress { flex: 1; }
.progress-details {
  max-width: calc(100vw - 40px);
  max-height: calc(100dvh - 40px);
  overflow: auto;
  overscroll-behavior: contain;
  font-size: 14px;
  line-height: 22px;
  color: var(--el-text-color-regular);
}
.process-count {
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.process-columns {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  gap: 16px;
  align-items: start;
  margin-top: 4px;
}
.process-columns table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.process-columns :is(th, td) {
  height: 26px;
  padding: 0 5px;
  text-align: right;
  white-space: nowrap;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.process-columns th {
  color: var(--el-text-color-secondary);
}
.process-columns :is(th, td):first-child {
  text-align: left;
  white-space: normal;
  overflow-wrap: anywhere;
}
.process-columns :is(th, td):last-child {
  width: 100px;
  padding-left: 12px;
  text-align: left;
}
.process-columns tr:hover td {
  background: var(--el-fill-color-light);
}
</style>
