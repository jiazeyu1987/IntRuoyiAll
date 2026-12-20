import { reactive, ref, type Ref } from 'vue'
import {
  ProWorkOrderApi,
  type ConfirmWorkOrderOutputReqVO,
  type ProWorkOrderVO
} from '@/api/mes/pro/workorder'
import { useMessage } from '@/hooks/web/useMessage'
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { checkPermi } from '@/utils/permission'

type OrderRow = ProWorkOrderVO & { children?: OrderRow[] }
type OutputDraft = ConfirmWorkOrderOutputReqVO &
  Pick<OrderRow, 'code' | 'batchCode' | 'unitMeasureName' | 'outputAccountingReason'>

const errorText = (error: unknown) =>
  toChineseErrorMessage(error instanceof Error ? error.message : String(error))

export function useOutputConfirmation(
  list: Ref<OrderRow[]>,
  loading: Ref<boolean>,
  refresh: () => Promise<boolean>
) {
  const message = useMessage()
  const outputDraft = ref<OutputDraft>()
  const outputBusy = ref(false)
  const outputError = ref('')
  // 成功后即使列表刷新失败，也不能再从旧行提交同一放行决定。
  const confirmed = reactive(new Map<OrderRow['id'], string>())

  function canConfirmOutput(
    row: OrderRow
  ): row is OrderRow & { outputConfirmationDecisionId: string } {
    const { outputConfirmationDecisionId: decision, outputAccountingStatus, quantityProduced } = row
    return (
      typeof decision === 'string' &&
      decision.trim().length > 0 &&
      row.id != null &&
      confirmed.get(row.id) !== decision &&
      (outputAccountingStatus == null || outputAccountingStatus === 'PENDING') &&
      (quantityProduced == null ||
        quantityProduced === '' ||
        /^0+(?:\.0+)?$/.test(String(quantityProduced))) &&
      checkPermi(['mes:pro-work-order:update'])
    )
  }

  function openOutputConfirmation(row: OrderRow) {
    if (loading.value || outputBusy.value || outputDraft.value || !canConfirmOutput(row)) return
    outputError.value = ''
    outputDraft.value = {
      id: row.id,
      code: row.code,
      batchCode: row.batchCode,
      unitMeasureName: row.unitMeasureName,
      outputAccountingReason: row.outputAccountingReason,
      releaseDecisionId: row.outputConfirmationDecisionId,
      quantity: '',
      evidence: ''
    }
  }

  function closeOutputConfirmation() {
    if (!outputBusy.value) outputDraft.value = undefined
  }

  function matchesCurrentOrder(rows: OrderRow[], draft: OutputDraft): boolean {
    return rows.some((row) => {
      if (row.id !== draft.id) return row.children && matchesCurrentOrder(row.children, draft)
      return (
        canConfirmOutput(row) &&
        row.outputConfirmationDecisionId === draft.releaseDecisionId &&
        row.code === draft.code &&
        row.batchCode === draft.batchCode &&
        row.unitMeasureName === draft.unitMeasureName &&
        row.outputAccountingReason === draft.outputAccountingReason
      )
    })
  }

  async function submitOutputConfirmation() {
    const draft = outputDraft.value
    if (!draft || outputBusy.value) return
    if (loading.value || !matchesCurrentOrder(list.value, draft)) {
      outputError.value = '当前工单或确认权限已变化，请关闭后刷新列表，重新核对。'
      return
    }
    const { id, releaseDecisionId, quantity } = draft
    const evidence = draft.evidence.trim()
    // 全程按字符串校验和传输，避免大整数失真或小数被四舍五入。
    if (
      typeof quantity !== 'string' ||
      !/^\d{1,18}(?:\.\d{1,6})?$/.test(quantity) ||
      !/[1-9]/.test(quantity)
    ) {
      outputError.value = '请输入大于 0 的成品数量，整数最多 18 位，小数最多 6 位。'
      return
    }
    if (!evidence || evidence.length > 300) {
      outputError.value = '请填写凭证编号或核实依据，去除首尾空白后须为 1–300 字。'
      return
    }

    outputBusy.value = true
    outputError.value = ''
    try {
      const ok = await ProWorkOrderApi.confirmOutput({ id, releaseDecisionId, quantity, evidence })
      if (ok !== true) {
        outputError.value = '服务端未确认成功，请刷新列表核对工单状态。'
        return
      }
      confirmed.set(id, releaseDecisionId)
      outputDraft.value = undefined
    } catch (error) {
      outputError.value = `未能确认成品数量：${errorText(error)}。请刷新列表核对工单状态。`
      return
    } finally {
      outputBusy.value = false
    }

    try {
      await refresh()
      message.success(`工单 ${draft.code} 的成品数量已确认`)
    } catch (error) {
      message.error(
        `工单 ${draft.code} 已确认，但列表刷新失败：${errorText(error)}。请刷新页面，勿重复提交。`
      )
    }
  }

  return {
    outputDraft,
    outputBusy,
    outputError,
    canConfirmOutput,
    openOutputConfirmation,
    closeOutputConfirmation,
    submitOutputConfirmation
  }
}
