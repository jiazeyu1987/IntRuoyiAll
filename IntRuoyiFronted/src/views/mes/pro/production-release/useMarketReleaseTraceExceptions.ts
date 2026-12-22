import { ref, watch } from 'vue'
import { getEdhrRelease, type EdhrReleaseRowVO } from '@/api/mes/pro/edhr/release'
import { toChineseErrorMessage } from '@/utils/errorMessage'

interface ReleaseTraceContext {
  releaseTransactionId: string
  batchExecutionId: string
  activeOrderId?: string | number
}

export function useMarketReleaseTraceExceptions(context: () => ReleaseTraceContext | undefined) {
  const orderExceptions = ref<EdhrReleaseRowVO['orderExceptions']>()
  const error = ref('')

  watch(context, async (source, _, onCleanup) => {
    orderExceptions.value = undefined
    error.value = ''
    if (!source) return
    const { releaseTransactionId: transactionId, batchExecutionId: batchId, activeOrderId: orderId } = source
    let current = true
    onCleanup(() => { current = false })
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
  }, { immediate: true })

  return { orderExceptions, error }
}
