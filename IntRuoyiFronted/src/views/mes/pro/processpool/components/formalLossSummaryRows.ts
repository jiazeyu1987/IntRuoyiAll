import { displayDecimal } from '@/utils/decimalDisplay'
import type {
  FormalProductionLossSummary,
  FormalLossMaterialUnit,
  TeamLeaderActiveOrderProcessDetailRespVO
} from '@/api/mes/pro/processpool/teamLeader'

// Compare the signed decimal quantities without rounding or changing the facts.
const sameTotal = (values: Array<number | string>, expected: number | string) => {
  const parts = [...values, expected].map((value) => String(value).match(/^(\d+)(?:\.(\d+))?$/))
  if (parts.some((part) => !part)) return false
  const scale = Math.max(...parts.map((part) => part![2]?.length ?? 0))
  const integers = parts.map((part) => BigInt(part![1] + (part![2] ?? '').padEnd(scale, '0')))
  return integers.slice(0, -1).reduce((total, value) => total + value, 0n) === integers.at(-1)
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
      reviewerName: submission?.reviewerName ?? '未记录'
    }
    const productLossDetails = submission?.productLossQuantityUnit === '支'
      && submission.materials.length === 0 && submission.originalLossQuantity != null
      && sameTotal((submission.lossDetails ?? []).map((item) => item.quantity), submission.originalLossQuantity)
      ? submission.lossDetails ?? [] : []
    return source.lossDetails.flatMap((reason) => {
      const productReasons = productLossDetails.filter((item) => String(item.reasonId) === String(reason.reasonId)
        && item.reasonCode === reason.reasonCode && item.reasonName === reason.reasonName)
      if (productReasons.length && sameTotal(productReasons.map((item) => item.quantity), reason.quantity)) {
        return [{ ...people, reasonName: reason.reasonName, materialName: '产品损耗',
          quantityText: `${displayDecimal(reason.quantity)} 支` }]
      }
      const materials = submission?.materials.flatMap((material) =>
        (material.lossDetails ?? []).filter((item) => String(item.reasonId) === String(reason.reasonId)
          && item.reasonCode === reason.reasonCode && item.reasonName === reason.reasonName)
          .map((item) => ({ material, quantity: item.quantity }))) ?? []
      if (!materials.length || !sameTotal(materials.map((item) => item.quantity), reason.quantity)) {
        return [{ ...people, reasonName: reason.reasonName, materialName: '物料来源未核实',
          quantityText: `${displayDecimal(reason.quantity)}（单位未核实）` }]
      }
      return materials.map(({ material, quantity }) => {
        const sourceMaterial = inputMaterials.find((item) => item.materialCode === material.materialCode)
        const unit = sourceMaterial?.unitConflict ? '单位冲突' : sourceMaterial?.unitName?.trim() || '单位未记录'
        return { ...people, reasonName: reason.reasonName,
          materialName: `${material.materialName} / ${material.materialCode}`,
          quantityText: `${displayDecimal(quantity)} ${unit}` }
      })
    })
  })
}
