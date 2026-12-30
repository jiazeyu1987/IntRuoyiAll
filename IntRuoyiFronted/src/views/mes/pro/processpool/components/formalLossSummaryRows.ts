import { displayDecimal } from '@/utils/decimalDisplay'
import type {
  FormalProductionLossSummary,
  FormalLossMaterialUnit,
  TeamLeaderActiveOrderProcessDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

// Compare the signed decimal quantities without rounding or changing the facts.
const sameTotal = (values: Array<number | string>, expected: Array<number | string>) => {
  const parts = [...values, ...expected].map((value) => String(value).match(/^(\d+)(?:\.(\d+))?$/))
  if (parts.some((part) => !part)) return false
  const scale = Math.max(...parts.map((part) => part![2]?.length ?? 0))
  const integers = parts.map((part) => BigInt(part![1] + (part![2] ?? '').padEnd(scale, '0')))
  return integers.reduce((total, value, index) => index < values.length ? total + value : total - value, 0n) === 0n
}

export const buildFormalLossSummaryRows = (
  summary: FormalProductionLossSummary | undefined,
  processes: TeamLeaderActiveOrderProcessDetailRespVO[],
  inputMaterials: FormalLossMaterialUnit[] = []
) => {
  if (!summary || summary.status === 'INVALID') return []
  return summary.sources.flatMap((source) => {
    const process = processes.find((row) => String(row.routeProcessId) === String(source.routeProcessId)
      && String(row.processId) === String(source.processId))
    const submission = process?.submissions.find((row) => String(row.eventId) === String(source.eventId))
    const people = {
      processName: process?.processName ?? '未匹配工序',
      submitterName: submission?.submitterName ?? '未记录',
      reviewerName: submission?.reviewerName ?? '未记录',
      submitterSignature: submission?.submitterSignature,
      reviewerSignature: submission?.reviewerSignature
    }
    const productLossDetails = submission?.productLossQuantityUnit === '支'
      && submission.materials.length === 0 && submission.originalLossQuantity != null
      && sameTotal((submission.lossDetails ?? []).map((item) => item.quantity), [submission.originalLossQuantity])
      ? submission.lossDetails ?? [] : []
    // 同一次报工中，不同物料可以分别填同一损耗原因。先按原因核对两边总数，再逐物料展示一次。
    const groups = new Map<string, typeof source.lossDetails>()
    for (const reason of source.lossDetails) {
      const key = JSON.stringify([String(reason.reasonId), reason.reasonCode, reason.reasonName])
      const group = groups.get(key)
      if (group) group.push(reason)
      else groups.set(key, [reason])
    }
    return Array.from(groups.values()).flatMap((reasons) => {
      const reason = reasons[0]
      const quantities = reasons.map((item) => item.quantity)
      const productReasons = productLossDetails.filter((item) => String(item.reasonId) === String(reason.reasonId)
        && item.reasonCode === reason.reasonCode && item.reasonName === reason.reasonName)
      if (productReasons.length && sameTotal(productReasons.map((item) => item.quantity), quantities)) {
        return reasons.map((item) => ({ ...people, reasonName: item.reasonName, materialName: '产品损耗',
          quantityText: `${displayDecimal(item.quantity)} 支` }))
      }
      const materials = submission?.materials.flatMap((material) =>
        (material.lossDetails ?? []).filter((item) => String(item.reasonId) === String(reason.reasonId)
          && item.reasonCode === reason.reasonCode && item.reasonName === reason.reasonName)
          .map((item) => ({ material, quantity: item.quantity }))) ?? []
      if (!materials.length || !sameTotal(materials.map((item) => item.quantity), quantities)) {
        return reasons.map((item) => ({ ...people, reasonName: item.reasonName, materialName: '物料来源未核实',
          quantityText: `${displayDecimal(item.quantity)}（单位未核实）` }))
      }
      return materials.map(({ material, quantity }) => {
        const sourceMaterial = inputMaterials.find((item) => item.materialCode === material.materialCode)
        // 缺少领料单位时仅在损耗展示中按支计，保留原单据和单位冲突提示。
        const unit = sourceMaterial?.unitConflict ? '单位冲突' : sourceMaterial?.unitName?.trim() || '支'
        return { ...people, reasonName: reason.reasonName,
          materialName: `${material.materialName} / ${material.materialCode}`,
          quantityText: `${displayDecimal(quantity)} ${unit}` }
      })
    })
  })
}
