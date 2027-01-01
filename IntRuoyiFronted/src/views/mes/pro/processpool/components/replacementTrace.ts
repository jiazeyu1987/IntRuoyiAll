import type {
  TeamLeaderActiveOrderDetailRespVO as Order,
  TeamLeaderActiveOrderInputMaterialDetailRespVO as Input
} from '@/api/mes/pro/processpool/teamLeader'

export function replacementLabels(order?: Order, source: 'replacements' | 'mappedSupplements' = 'replacements') {
  const labels = new Map<string, Set<string>>()
  for (const stage of order?.processes ?? []) {
    for (const input of stage.inputMaterials ?? []) {
      for (const replacement of input[source] ?? []) {
        const targets = labels.get(replacement.materialCode) ?? new Set<string>()
        const requirements = 'registrationRequirement' in replacement ? replacement.registrationRequirement : undefined
        targets.add(stage.processName + ' · ' + input.materialCode + (requirements ? ' · 注册要求 ' + requirements : ''))
        labels.set(replacement.materialCode, targets)
      }
    }
  }
  return labels
}

interface ReplacementTrace {
  process: string
  inputCode: string
  actualCode: string
  source: '领料' | '补料'
  itemId?: string | number
  billNo?: string
  lot?: string
  mappedLot?: string
}

// 按工单已有对应关系双向查找。保留同批的每一条分录，共用物料列出所有明确的工艺输入。
export function replacementTraces(order?: Order) {
  const rows: ReplacementTrace[] = []
  for (const stage of order?.processes ?? []) {
    for (const input of stage.inputMaterials ?? []) {
      const target = { process: stage.processName, inputCode: input.materialCode }
      for (const part of input.replacements ?? []) {
        const actualCode = part.materialCode
        if (!part.picks.length) rows.push({ ...target, actualCode, source: '领料' })
        for (const line of part.picks) {
          rows.push({ ...target, actualCode, source: '领料', itemId: line.itemId, billNo: line.billNo,
            lot: line.lotNumber, mappedLot: line.mappedLotNumber })
        }
      }
      for (const line of input.mappedSupplements ?? []) {
        rows.push({ ...target, actualCode: line.materialCode, source: '补料', itemId: line.itemId,
          billNo: line.billNo, lot: line.lot, mappedLot: line.mappedLotNumber })
      }
    }
  }
  return rows
}

export function lookupReplacement(rows: ReplacementTrace[], query: string) {
  const key = query.trim()
  if (!key) return rows
  return rows.filter(row => [row.inputCode, row.actualCode, row.lot, row.mappedLot]
    .some(value => value?.trim() === key))
}

export function sourceLotLabels(rows: ReplacementTrace[], source: ReplacementTrace['source'],
  code: string, itemIds: (number | string)[]) {
  const ids = new Set(itemIds.map(String))
  const labels = new Set<string>()
  for (const row of rows) {
    if (row.source === source && row.actualCode === code && row.itemId != null &&
        ids.has(String(row.itemId)) && row.mappedLot) {
      labels.add(row.inputCode + ' · 映射批号 ' + row.mappedLot)
    }
  }
  return [...labels]
}

export function supplementStatus(status?: string) {
  if (!status) return '审核状态未记录'
  return status.toUpperCase() === 'C' ? '已审核' : '未审核（' + status + '）'
}

export function replacementQuantity(input: Pick<Input, 'replacements' | 'sourceMatchWarning'>) {
  const materials = input.replacements ?? []
  const sets: number[] = []
  const quantities = materials.map(row => {
    if (!row.picks.length) return row.materialCode + ' 待领料'
    const total = mappedPickTotal(input, row.materialCode)
    if (total == null) return row.materialCode + ' 单位待核对'
    const unit = row.picks[0].unit
    const factor = Number(row.perSet)
    if (row.unit === unit && Number.isFinite(factor) && factor > 0) {
      sets.push(Math.floor(Number((total / factor).toFixed(12))))
    }
    return row.materialCode + ' ' + total + ' ' + unit + (row.shared ? '（共用）' : '')
  })
  if (materials.length > 1 && sets.length === materials.length && !input.sourceMatchWarning) {
    quantities.push('理论最多可配 ' + Math.min(...sets) + ' 套')
  }
  return quantities.join('、')
}

export function mappedPickTotal(input: Pick<Input, 'replacements'>, actualCode: string) {
  const replacement = input.replacements?.find(r => r.materialCode === actualCode)
  if (!replacement?.picks.length) return undefined
  const unit = replacement.picks[0].unit
  if (!unit || replacement.picks.some(p => p.unit !== unit)) return undefined
  return Number(replacement.picks.reduce((sum, p) => sum + Number(p.quantity), 0).toFixed(12))
}

export function hasMappedMissingLot(order: Order | undefined, code: string, billId: string | number) {
  return order?.processes?.some(stage => stage.inputMaterials?.some(input =>
    input.replacements?.some(part => part.materialCode === code &&
      part.picks.some(line => String(line.documentId) === String(billId) && !line.lotNumber?.trim()))))
}
