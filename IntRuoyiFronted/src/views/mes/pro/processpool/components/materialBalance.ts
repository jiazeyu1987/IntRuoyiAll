import type { TeamLeaderActiveOrderDetailRespVO as Order, TeamLeaderActiveOrderInputMaterialDetailRespVO as Input } from '@/api/mes/pro/processpool/teamLeader'

const decimal = (value: number) => Number(value.toFixed(12))

export function inputLossDetails(order: Order, stages = order.processes) {
  // 与封面共用完工领料明细。多个批号只列示，不将同一笔损耗拆分或重复计入。
  const lots = new Map(order.inputMaterialUsages?.map(m => [m.materialCode, m.batchCodes.join('、')]))
  const lotsFor = (stage: Order['processes'][number], code: string) => {
    const mapped = stage.inputMaterials?.find(input => input.materialCode === code && input.replacements)
    if (!mapped) return lots.get(code)
    if (!order.completionPickSnapshotPresent) return '待完工回填'
    return mapped.replacements?.map(part => {
      const batches = [...new Set(part.picks.map(pick => pick.lotNumber).filter(Boolean))]
      return part.materialCode + ' ' + (batches.join('、') || '未匹配领料批号')
    }).join('、') || mapped.sourceMatchWarning
  }
  return stages.flatMap((stage, stageIndex) => stage.submissions.flatMap(s =>
    (s.inputLosses ?? []).map((row, index, rows) => ({
      ...row, stageIndex, process: stage.processName, eventId: s.eventId, status: s.reviewStatus,
      submitterSignature: s.submitterSignature,
      submissionReasons: s.inputLossReasons?.map(reason => reason.reasonName).join('、'),
      reasonSpan: s.inputLossReasons?.length ? (index === 0 ? rows.length : 0) : 1,
      pickLots: lotsFor(stage, row.materialCode) || (order.completionPickSnapshotPresent ? '未匹配领料批号' : '待完工回填'),
      allocated: Number(s.submittedQuantity) === Number(s.originalOutputQuantity)
    }))))
}

export interface PickLine {
  code: string
  unit: string
  lot: string
  quantity: string | number
}

export function sumPickLines(lines: PickLine[], mappedMissing = new Set<string>()) {
  const grouped = new Map<string, {
    materialCode: string; unitName: string; unitConflict: boolean; actualQuantity: number; batchCodes: string[]
  }>()
  for (const line of lines) {
    const qty = Number(line.quantity)
    if (!line.code || !line.unit || (!line.lot && !mappedMissing.has(line.code)) || !Number.isFinite(qty) || qty <= 0) {
      throw new Error(`请核对领料单的物料、单位、批号和实发数量（${line.code}）`)
    }
    const item = grouped.get(line.code) ?? {
      materialCode: line.code, unitName: line.unit, unitConflict: false,
      actualQuantity: 0, batchCodes: [] as string[]
    }
    item.unitConflict ||= item.unitName !== line.unit
    item.actualQuantity = decimal(item.actualQuantity + qty)
    if (line.lot) item.batchCodes.push(line.lot)
    grouped.set(line.code, item)
  }
  return Array.from(grouped.values())
}

// 按正式损耗汇总定位报工，不能把原始报工历史或多物料产出损耗当作整支报废。
function productLosses(order: Order, endIndex: number) {
  const summary = order.formalLossSummary
  const rows: { index: number; process: string; quantity: number }[] = []
  if (!summary || summary.status === 'INVALID' || summary.status === 'HISTORICAL_FROZEN') {
    return { rows, issue: '成品损耗来源待核对' }
  }
  const seen = new Set<string>()
  for (const source of summary.sources) {
    const quantity = Number(source.lossQuantity)
    if (quantity === 0) continue
    const index = order.processes.findIndex(stage =>
      String(stage.routeProcessId) === String(source.routeProcessId) && String(stage.processId) === String(source.processId))
    if (index > endIndex) continue
    const stage = order.processes[index]
    const id = String(source.eventId)
    const event = stage?.submissions.find(s => String(s.eventId) === id)
    if (!event || seen.has(id) || event.reviewStatus !== 'APPROVED' || event.quantityConflict ||
        !Number.isFinite(quantity) || quantity < 0 || Number(event.originalLossQuantity) !== quantity ||
        Number(event.submittedQuantity) !== Number(event.originalOutputQuantity)) {
      return { rows, issue: '成品损耗归属或数量待核对' }
    }
    seen.add(id)
    if (event.materials.length) continue
    if (event.productLossQuantityUnit !== '支') return { rows, issue: '成品损耗单位待核对' }
    rows.push({ index, process: stage.processName, quantity })
  }
  return { rows, issue: '' }
}

export function materialBalance(order: Order, picks?: PickLine[]) {
  const mappedMissing = new Set(order.processes.flatMap(stage => stage.inputMaterials.flatMap(input =>
    (input.replacements ?? []).filter(part => part.picks.some(p => !p.lotNumber?.trim())).map(part => part.materialCode))))
  // 完工后订单级 actualQuantity 是单行最大值，实领量要合计各领料单的实发行。
  const usages = picks === undefined ? order.inputMaterialUsages?.map(m => ({
    ...m,
    actualQuantity: m.sourcePickListDocuments.length
      ? decimal(m.sourcePickListDocuments.reduce((sum, doc) => sum + Number(doc.actualQuantity), 0))
      : undefined
  })) : sumPickLines(picks, mappedMissing)
  const stages = order.processes
  const boundaries = stages.filter(stage =>
    stage.processName.includes('小包装') || /^单包装(工序)?$/.test(stage.processName.trim()))
  if (boundaries.length !== 1) throw new Error('无法唯一确定小包装工序，请核对工艺流程。')
  const end = boundaries[0]
  const endIndex = stages.indexOf(end)
  const scope = stages.slice(0, endIndex + 1)
  const products = productLosses(order, endIndex)
  const approved = end.submissions.filter(s => s.reviewStatus === 'APPROVED')
  const packed = approved.reduce((sum, s) => sum + Number(s.submittedQuantity), 0)
  const inputs = new Map<string, { material: Input; process: string; index: number; original?: Input }[]>()
  const losses = inputLossDetails(order, scope)
  for (const [index, stage] of scope.entries()) {
    for (const material of stage.inputMaterials) {
      if (material.replacements?.length) {
        for (const part of material.replacements) {
          const items = inputs.get(part.materialCode) ?? []
          // 共用组合件按实物编码只结算一次。未明确每套用量时不套用原物料的 BOM。
          items.push({
            material: {
              ...material, materialCode: part.materialCode, materialName: part.picks[0]?.materialName ?? part.materialCode,
              balanceUnit: part.unit || part.picks[0]?.unit, bomQuantity: part.perSet
            },
            original: material, process: stage.processName + ' · ' + material.materialCode, index
          })
          inputs.set(part.materialCode, items)
        }
        continue
      }
      const items = inputs.get(material.materialCode) ?? []
      items.push({ material, process: stage.processName, index })
      inputs.set(material.materialCode, items)
    }
  }
  const rows = Array.from(inputs, ([code, items]) => {
    const m = items[0].material
    const unit = m.balanceUnit
    const unresolved = m.replacements != null && !items[0].original
    const issues = unresolved ? [] : usages?.filter(item => item.materialCode === code) ?? []
    const issue = issues.length === 1 ? issues[0] : undefined
    const issued = issue?.actualQuantity == null ? undefined : Number(issue.actualQuantity)
    const relevant = losses.filter(row => row.status === 'APPROVED' && items.some(item =>
      item.index === row.stageIndex && (item.original?.materialCode ?? code) === row.materialCode))
    const unclearLoss = !!relevant.length && items.some(i =>
      i.original && (i.original.replacements?.length !== 1 || i.original.replacements[0].shared))
    const records = unclearLoss ? [] : relevant
    const loss = decimal(records.reduce((sum, row) => sum + Number(row.quantity), 0))
    // 单件用量为整件 BOM 用量，同一编码在多道工序出现也只从首次投入起折算一次。
    const factor = Number(m.bomQuantity)
    const validFactor = !unresolved && Number.isFinite(factor) && factor > 0 && items.every(i => Number(i.material.bomQuantity) === factor)
    const used = validFactor ? decimal(packed * factor) : undefined
    const scrapped = products.rows.filter(p => p.index >= items[0].index).reduce((sum, p) => sum + p.quantity, 0)
    const productLoss = products.issue || !validFactor ? undefined : decimal(scrapped * factor)
    const notes: string[] = []
    if (unresolved) notes.push(m.sourceMatchWarning || '替换物料待核对')
    if (items.some(i => i.original?.replacements?.some(part =>
      part.materialCode === code && part.picks.some(pick => !pick.lotNumber?.trim())))) notes.push('领料批号待核对')
    if (unclearLoss) notes.push('原物料损耗分配待核对')
    if (items.some(i => i.material.balanceClass !== 'A')) notes.push('分类公式待配置')
    if (!unit || items.some(i => i.material.balanceUnit !== unit) || records.some(r => r.unitName !== unit))
      notes.push('单位待核对')
    if (issued == null || !Number.isFinite(issued) || issued <= 0) notes.push('缺少有效实领量')
    else if (issue?.unitConflict || issue?.unitName !== unit) notes.push('领料单位待核对')
    if (records.length && !issue?.batchCodes?.length) notes.push('领料批号待核对')
    if (records.some(r => !r.allocated)) notes.push('跨订单分配待核对')
    if (!validFactor) notes.push('单件用量待核对')
    if (products.issue) notes.push(products.issue)
    if (scope.some(stage => stage.supplementMaterials?.some(row => row.materialCode === code)))
      notes.push('存在补料，需核对')
    if (end.quantityConflict || !approved.length) notes.push('小包装产量待核对')
    const accounted = !notes.length && used != null && productLoss != null ? decimal(used + productLoss + loss) : undefined
    return {
      code, name: m.materialName, unit, issued: issue?.unitConflict ? undefined : issued, used, loss: unclearLoss ? undefined : loss, productLoss,
      processes: items.map(i => i.process + ' · ' + i.material.balanceClass).join('、'),
      difference: accounted == null || issued == null ? undefined : decimal(issued - accounted),
      ratio: accounted == null || issued == null ? undefined : decimal(accounted / issued * 100),
      mapped: m.replacements != null, note: notes.join('，')
    }
  })
  return { packed, losses, rows, boundary: end.processName, products }
}
