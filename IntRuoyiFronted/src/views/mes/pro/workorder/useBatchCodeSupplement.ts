import { ref, type Ref } from 'vue'
import { ProWorkOrderApi, type ProWorkOrderVO } from '@/api/mes/pro/workorder'
import { useMessage } from '@/hooks/web/useMessage'
import { checkPermi } from '@/utils/permission'

function validateBatchCode(value: string) {
  const code = value.trim()
  if (!code || ['-', '--', '—'].includes(code)) return '请按原始凭证填写正式生产批号'
  if (code.length > 64 || /\p{Cc}/u.test(code)) return '批号最多 64 个字符，不能含控制字符'
  return true
}

export function useBatchCodeSupplement(
  list: Ref<ProWorkOrderVO[]>,
  loading: Ref<boolean>,
  refresh: () => Promise<boolean>
) {
  const message = useMessage()
  const batchCodeBusy = ref(false)

  function canSupplementBatchCode(row: ProWorkOrderVO) {
    return row.batchCodeSupplementable === true && !row.batchCode?.trim() &&
      checkPermi(['mes:pro-work-order:update'])
  }

  async function supplementBatchCode(row: ProWorkOrderVO) {
    if (batchCodeBusy.value || loading.value || !canSupplementBatchCode(row)) return
    const currentList = list.value
    const { id, code } = row
    batchCodeBusy.value = true
    try {
      let batchCode: string
      try {
        const { value } = await message.prompt(
          `工单 ${code}，产品：${row.productName}。请按原始凭证输入正式生产批号。`,
          '补录批号',
          { inputValue: '', inputValidator: validateBatchCode, confirmButtonText: '核对批号' }
        )
        const valid = validateBatchCode(value)
        if (valid !== true) return message.error(valid)
        batchCode = value.trim()
        await message.confirm(`工单 ${code} 的正式批号为「${batchCode}」。提交后不能在此修改，确认补录？`, '核对生产批号')
      } catch (error) {
        if (error === 'cancel' || error === 'close') return
        throw error
      }
      if (loading.value || currentList !== list.value || row.id !== id || row.code !== code || !canSupplementBatchCode(row)) {
        return message.error('订单或权限已变化，请刷新列表后重新核对。')
      }
      try {
        const ok = await ProWorkOrderApi.supplementBatchCode(id, batchCode)
        if (ok !== true) return message.error('服务端未确认补录成功，请刷新列表核对批号。')
      } catch (error) {
        return message.error(`未能确认补录结果：${error instanceof Error ? error.message : String(error)}。请刷新列表核对批号。`)
      }
      // 即使刷新失败，原行也不能再提供补录入口。
      row.batchCode = batchCode
      try {
        await refresh()
        message.success(`工单 ${code} 已补录批号 ${batchCode}`)
      } catch (error) {
        message.error(`批号已补录，但列表刷新失败：${error instanceof Error ? error.message : String(error)}。请刷新页面。`)
      }
    } finally {
      batchCodeBusy.value = false
    }
  }

  return { batchCodeBusy, canSupplementBatchCode, supplementBatchCode }
}
