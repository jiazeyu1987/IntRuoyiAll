<template>
  <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
  <ReleaseOrderExceptions v-else :order-exceptions="orderExceptions" />
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { getEdhrRelease, type EdhrReleaseRowVO } from '@/api/mes/pro/edhr/release'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import ReleaseOrderExceptions from './ReleaseOrderExceptions.vue'

const props = defineProps<{
  releaseTransactionId: string
  batchExecutionId: string
  activeOrderId?: string | number
}>()
const orderExceptions = ref<EdhrReleaseRowVO['orderExceptions']>()
const error = ref('')

watch(
  () => [props.releaseTransactionId, props.batchExecutionId, props.activeOrderId] as const,
  async ([transactionId, batchId, orderId], _, onCleanup) => {
    let current = true
    onCleanup(() => { current = false })
    orderExceptions.value = undefined
    error.value = ''
    try {
      if (!/^[1-9]\d*$/.test(transactionId)) throw new Error('放行事务编号无效。')
      const detail = await getEdhrRelease(transactionId, {
        ignoreErrorMessage: true, isRequestContextCurrent: () => current
      })
      if (!current) return
      if (String(detail.releaseTransactionId) !== String(transactionId) ||
        String(detail.batchExecutionId) !== String(batchId) ||
        (orderId != null && String(detail.activeOrderId) !== String(orderId))) {
        throw new Error('放行事务与当前批次或活跃订单不一致。')
      }
      orderExceptions.value = detail.orderExceptions
    } catch (cause) {
      if (!current) return
      error.value = cause instanceof Error ? `完工异常清单读取失败：${toChineseErrorMessage(cause.message)}` : '完工异常清单读取失败。'
    }
  },
  { immediate: true }
)
</script>
