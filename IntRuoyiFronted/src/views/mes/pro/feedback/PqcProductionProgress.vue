<template>
  <el-popover
    placement="left"
    width="min(570px, 94vw)"
    :trigger="['hover', 'focus']"
    :show-after="180"
    :persistent="false"
    @before-enter="load"
    @before-leave="cancel"
  >
    <template #reference>
      <button
        type="button"
        class="progress-entry"
        :aria-label="order.workOrderCode + ' 逐工序生产进度 ' + percentLabel"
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
    </template>
    <strong>{{ order.workOrderCode }} · 生产进度</strong>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-else-if="loading" role="status">正在读取各工序生产进度…</p>
    <el-table v-else :data="rows" max-height="380" row-key="routeProcessId" size="small">
      <el-table-column label="工序" prop="processName" min-width="128" />
      <el-table-column label="已完成" prop="submittedQuantity" align="right" />
      <el-table-column label="总损耗" prop="totalLossQuantity" align="right" />
      <el-table-column label="目标量" prop="targetQuantity" align="right" />
      <el-table-column label="生产进度" width="100">
        <template #default="{ row }">
          <el-progress
            v-if="row.targetQuantity > 0 && Number.isFinite(row.submittedQuantity)"
            :percentage="ratio(row)"
          />
          <span v-else>数量无效</span>
        </template>
      </el-table-column>
    </el-table>
  </el-popover>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import {
  ProFeedbackApi,
  type FrontlineActiveOrderVO,
  type FrontlineProductionProgress
} from '@/api/mes/pro/feedback'

const props = defineProps<{ order: FrontlineActiveOrderVO; percentLabel: string }>()
const percent = computed(() => Math.min(100, Number(props.order.productionProgressPercent)))
const ratio = (row: FrontlineProductionProgress) =>
  Math.min(100, Math.floor((row.submittedQuantity * 1000) / row.targetQuantity) / 10)
const rows = ref<FrontlineProductionProgress[]>([])
const loading = ref(false)
const error = ref('')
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
</style>
