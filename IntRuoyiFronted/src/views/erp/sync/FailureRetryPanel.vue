<template>
  <el-popover trigger="click" width="360" @show="load">
    <template #reference><el-button link type="primary">重试明细</el-button></template>
    <p v-if="!['PRODUCT','SALE_ORDER','PURCHASE_ORDER','PRODUCTION_PICK_LIST','PRODUCTION_REPLENISHMENT_LIST'].includes(syncType)">该类型尚不支持按原失败键重试。</p>
    <el-button v-else type="primary" :loading="busy" @click="retry">仅重试此条记录</el-button>
    <div v-for="attempt in history" :key="attempt.id">
      #{{ attempt.id }} · {{ labels[attempt.status] }} {{ attempt.status === 'FAILED' && attempt.reason ? businessDisplayText(toChineseErrorMessage(attempt.reason)) : businessDisplayText(attempt.reason || '') }}
    </div>
    <p v-if="loaded && !history.length">暂无重试记录</p>
  </el-popover>
</template>
<script setup lang="ts">
import { businessDisplayText, toChineseErrorMessage } from '@/utils/errorMessage'
import { ElMessage } from 'element-plus'
import { retryFailure, retryHistory, type RetryOutcome } from '@/api/erp/sync/failureRetry'
const props = defineProps<{ runId: number; failureId: number; syncType: string }>()
const history = ref<RetryOutcome[]>([])
const loaded = ref(false)
const busy = ref(false)
const labels: Record<string,string> = { RUNNING: '结果待确认', FAILED: '失败', SUCCESS: '成功' }
async function load() {
  loaded.value = false
  history.value = []
  const {runId, failureId} = props
  const rows = await retryHistory(runId, failureId)
  if (runId === props.runId && failureId === props.failureId) {
    history.value = rows
    loaded.value = true
  }
}
async function retry() {
  if (busy.value) return
  busy.value = true
  try {
    const outcome = await retryFailure(props.runId, props.failureId)
    if (outcome.status === 'SUCCESS') ElMessage.success(businessDisplayText(outcome.reason))
    else ElMessage.error(businessDisplayText(toChineseErrorMessage(outcome.reason)))
    await load()
  } finally { busy.value = false }
}
</script>
