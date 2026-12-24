<template>
  <div v-loading="loading" class="active-order-process-progress" data-active-order-process-progress>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon>
      <el-button v-if="!order.readBlocked" link type="primary" @click="loadProgress"
        >重试</el-button
      >
    </el-alert>
    <div v-else-if="processes.length" class="active-order-process-progress__scroll">
      <table aria-label="各工序已提交数量与总量">
        <thead>
          <tr>
            <th v-for="process in processes" :key="process.routeProcessId" scope="col">
              {{ process.processName }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td
              v-for="process in processes"
              :key="process.routeProcessId"
              :title="`${process.processName}：已提交 ${formatQuantity(process.submittedQuantity)} / 总量 ${formatQuantity(process.requiredQuantity)}`"
            >
              {{ formatQuantity(process.submittedQuantity) }}/{{
                formatQuantity(process.requiredQuantity)
              }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { displayDecimal } from '@/utils/decimalDisplay'
import { ref, watch, onBeforeUnmount } from 'vue'
import {
  getTeamLeaderActiveOrderDetail,
  type TeamLeaderActiveOrderRespVO,
  type TeamLeaderActiveOrderProcessDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{ order: TeamLeaderActiveOrderRespVO }>()
const loading = ref(false)
const error = ref('')
const processes = ref<TeamLeaderActiveOrderProcessDetailRespVO[]>([])
let generation = 0

// 数量仅在展示时舍入，去掉小数末尾的零。
const formatQuantity = (value: number | string) =>
  displayDecimal(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')

const loadProgress = async () => {
  const currentGeneration = ++generation
  const isCurrent = () => currentGeneration === generation
  processes.value = []
  error.value = ''
  loading.value = false
  if (props.order.readBlocked) {
    error.value = '该订单数据暂不可读取，无法查看工序提交情况'
    return
  }
  loading.value = true
  try {
    const detail = await getTeamLeaderActiveOrderDetail(props.order.id, {
      ignoreErrorMessage: true,
      isRequestContextCurrent: isCurrent,
      isSuccessReceiptContextCurrent: isCurrent
    })
    if (!isCurrent()) return
    if (!detail.processes?.length) {
      throw new Error('该订单缺少正式工序目标，无法查看提交情况')
    }
    processes.value = detail.processes
  } catch (cause) {
    if (!isCurrent()) return
    error.value = cause instanceof Error ? cause.message : '工序提交情况加载失败，请重试'
  } finally {
    if (isCurrent()) loading.value = false
  }
}

watch(() => props.order, loadProgress, { immediate: true })
onBeforeUnmount(() => {
  generation++
})
</script>

<style scoped lang="scss">
.active-order-process-progress {
  min-width: 0;
  min-height: 60px;
  padding: 12px 20px;

  &__scroll {
    overflow-x: auto;
  }

  table {
    width: 100%;
    border-collapse: collapse;
    text-align: center;
  }

  th,
  td {
    min-width: 120px;
    padding: 10px 16px;
    white-space: nowrap;
    border: 1px solid var(--el-border-color-lighter);
  }

  th {
    color: var(--el-text-color-regular);
    background: var(--el-fill-color-light);
    font-weight: 600;
  }
}
</style>
