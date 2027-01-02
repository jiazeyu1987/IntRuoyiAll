import type { TeamLeaderActiveOrderDetailRespVO as Order, TeamLeaderActiveOrderInputMaterialDetailRespVO as Input } from '@/api/mes/pro/processpool/teamLeader'

const decimal = (value: number) => Number(value.toFixed(12))

type Stage = Order['processes'][number]
type Internal = NonNullable<Stage['internalSubmissions']>[number]
type LossCycle = Pick<Order, 'activeOrderId' | 'processes' | 'formalLossSummary'>

export function internalLossApproved(s: Internal) {
  return s.lastStep === false && s.reviewStatus === 'APPROVED' && s.signedAt != null &&
    [s.eventId, s.signatureId, s.reviewId, s.reviewSignatureId].every(id => Number(id) > 0)
}

function lossCycles(order: Order): LossCycle[] {
  const seen = new Set([String(order.activeOrderId)])
  const cycles: LossCycle[] = [order]
  for (const cycle of order.previousLossCycles ?? []) {
    const id = String(cycle.activeOrderId)
    if (seen.has(id)) continue
    seen.add(id)
    cycles.push(cycle)
  }
  return cycles
}

function sameStage(a: Stage, b: Pick<Stage, 'routeProcessId' | 'processId'>) {
  return a.routeProcessId != null && a.processId != null &&
    String(a.routeProcessId) === String(b.routeProcessId) && String(a.processId) === String(b.processId)
}

// 返工只沿明确的原工序和原物料对应；不得按同名工序或相邻行套用另一个周期的替换方案。
function sameInput(a: Input, b: Input) {
  if (a.materialCode !== b.materialCode || String(a.materialId) !== String(b.materialId)) return false
  const codes = (input: Input) => input.replacements?.map(part => part.materialCode).sort()
  return JSON.stringify(codes(a)) === JSON.stringify(codes(b))
}

// 实报配件损耗已有数量，只有成品折料才依赖工序当时的单耗。
function sameProductUsage(a: Input, b: Input) {
  if (!sameInput(a, b) || a.balanceUnit !== b.balanceUnit || a.unitName !== b.unitName ||
      Number(a.bomQuantity) !== Number(b.bomQuantity)) return false
  return !a.replacements || a.replacements.every(part => {
    const other = b.replacements?.find(candidate => candidate.materialCode === part.materialCode)
    return other && Number(part.perSet) === Number(other.perSet) &&
      (part.unit || part.picks[0]?.unit) === (other.unit || other.picks[0]?.unit)
  })
}

const isPackStage = (stage: Stage) =>
  stage.processName.includes('小包装') || /^单包装(工序)?$/.test(stage.processName.trim())

function lossSubmissions(stage: Stage) {
  const external = stage.submissions.map(s => ({
    ...s, internal: undefined, allocated: Number(s.submittedQuantity) === Number(s.originalOutputQuantity)
  }))
  // 末道即使已被退回、在外部列表中消失，也不能从计件明细补算。
  const internal = (stage.internalSubmissions ?? []).filter(s => s.lastStep === false).map(s => ({
    ...s, internal: s, allocated: true,
    reviewStatus: internalLossApproved(s) ? 'APPROVED' : 'PENDING',
    submitterSignature: {
      signerName: s.signerName, signedAt: s.signedAt, signatureId: s.signatureId
    }
  }))
  return [...external, ...internal]
}

export function inputLossDetails(order: Order, stages = order.processes) {
  // 与封面共用完工领料明细。多个批号只列示，不将同一笔损耗拆分或重复计入。
  const lots = new Map(order.inputMaterialUsages?.map(m => [m.materialCode, [...new Set(m.batchCodes.filter(code => code?.trim()))]]))
  const lotsFor = (input?: Input) => {
    if (!order.completionPickSnapshotPresent) {
      return { pickLots: '待完工回填', candidateLots: false, missingLots: false }
    }
    const missing = '未匹配领料批号'
    if (!input?.replacements) {
      const batches = input ? lots.get(input.materialCode) : undefined
      return { pickLots: batches?.join('、') || missing, candidateLots: !!batches && batches.length > 1, missingLots: !batches?.length }
    }
    let candidateLots = false
    let missingLots = !input.replacements.length
    const labels = input.replacements.map(part => {
      const batches = new Set(part.picks.map(pick => pick.lotNumber).filter(code => code?.trim()))
      candidateLots ||= batches.size > 1
      missingLots ||= !batches.size || part.picks.some(pick => !pick.lotNumber?.trim())
      return part.materialCode + ' ' + ([...batches].join('、') || missing)
    })
    return { pickLots: labels.join('、') || input.sourceMatchWarning || missing, candidateLots, missingLots }
  }
  const seen = new Set<string>()
  return lossCycles(order).flatMap(cycle => cycle.processes.flatMap(stage => {
    const previous = cycle !== order
    const stageIndex = previous ? stages.findIndex(current => sameStage(current, stage)) : stages.indexOf(stage)
    if (stageIndex < 0 && stages !== order.processes) {
      if (!previous) return []
      // 已知在旧周期包装之后的损耗仍排除。旧工序失配时保留原始记录，不映射到同名工序。
      const boundaries = cycle.processes.filter(isPackStage)
      if (boundaries.length === 1 && cycle.processes.indexOf(stage) > cycle.processes.indexOf(boundaries[0])) return []
    }
    return lossSubmissions(stage).flatMap(s => {
      const rows = (s.inputLosses ?? []).filter(row => {
        if (s.eventId == null) return true
        const key = JSON.stringify([String(s.eventId), String(row.materialId), row.materialCode])
        if (seen.has(key)) return false
        seen.add(key)
        return true
      })
      return rows.map((row, index) => {
        const input = stage.inputMaterials.find(m => m.materialCode === row.materialCode &&
          (m.materialId == null || String(m.materialId) === String(row.materialId)))
        const currentInput = previous && input
          ? stages[stageIndex]?.inputMaterials.find(m => sameInput(input, m)) : input
        return {
          ...row, stageIndex, process: stage.processName, eventId: s.eventId, status: s.reviewStatus,
          activeOrderId: cycle.activeOrderId, previous, matched: !!currentInput, internal: s.internal,
          submitterSignature: s.submitterSignature, allocated: s.allocated,
          submissionReasons: s.inputLossReasons?.map(reason => reason.reasonName).join('、'),
          reasonSpan: s.inputLossReasons?.length ? (index === 0 ? rows.length : 0) : 1,
          ...lotsFor(currentInput)
        }
      })
    })
  }))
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
  const rows: { index: number; process: string; quantity: number; activeOrderId: number }[] = []
  const seen = new Set<string>()
  for (const cycle of lossCycles(order)) {
    const summary = cycle.formalLossSummary
    if (!summary || summary.status === 'INVALID' || summary.status === 'HISTORICAL_FROZEN') {
      return { rows, issue: '成品损耗来源待核对' }
    }
    for (const source of summary.sources) {
      const quantity = Number(source.lossQuantity)
      if (quantity === 0) continue
      const index = order.processes.findIndex(stage => sameStage(stage, source))
      if (index > endIndex) continue
      const stage = cycle.processes.find(item => sameStage(item, source))
      const id = String(source.eventId)
      const event = stage?.submissions.find(s => String(s.eventId) === id)
      if (index < 0 || !stage || !event || seen.has(id) || event.reviewStatus !== 'APPROVED' || event.quantityConflict ||
          !Number.isFinite(quantity) || quantity < 0 || Number(event.originalLossQuantity) !== quantity ||
          Number(event.submittedQuantity) !== Number(event.originalOutputQuantity)) {
        return { rows, issue: '成品损耗归属或数量待核对' }
      }
      seen.add(id)
      if (event.materials.length) continue
      if (event.productLossQuantityUnit !== '支') return { rows, issue: '成品损耗单位待核对' }
      if (cycle !== order && order.processes.slice(0, index + 1).some(current => {
        const old = cycle.processes.find(item => sameStage(current, item))
        return !old || old.inputMaterials.length !== current.inputMaterials.length ||
          current.inputMaterials.some(m => !old.inputMaterials.some(other => sameProductUsage(m, other)))
      })) return { rows, issue: '返工前成品损耗用料归属待核对' }
      rows.push({ index, process: stage.processName, quantity, activeOrderId: cycle.activeOrderId })
    }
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
  const boundaries = stages.filter(isPackStage)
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
      (item.index === row.stageIndex || row.stageIndex < 0) && (item.original?.materialCode ?? code) === row.materialCode))
    const unclearLoss = !!relevant.length && items.some(i =>
      i.original && (i.original.replacements?.length !== 1 || i.original.replacements[0].shared))
    const records = unclearLoss ? [] : relevant.filter(row => row.matched)
    const loss = decimal(records.reduce((sum, row) => sum + Number(row.quantity), 0))
    // 单件用量为整件 BOM 用量，同一编码在多道工序出现也只从首次投入起折算一次。
    const factor = Number(m.bomQuantity)
    const validFactor = !unresolved && Number.isFinite(factor) && factor > 0 && items.every(i => Number(i.material.bomQuantity) === factor)
    const used = validFactor ? decimal(packed * factor) : undefined
    const scrapped = products.rows.filter(p => p.index >= items[0].index).reduce((sum, p) => sum + p.quantity, 0)
    const productLoss = products.issue || !validFactor ? undefined : decimal(scrapped * factor)
    const notes: string[] = []
    if (unresolved) notes.push(m.sourceMatchWarning || '替换物料待核对')
    const missingMappedLot = items.some(i => i.original?.replacements?.some(part =>
      part.materialCode === code && part.picks.some(pick => !pick.lotNumber?.trim())))
    if (missingMappedLot || records.some(r => r.missingLots || !issue?.batchCodes?.length)) notes.push('领料批号待核对')
    if (unclearLoss) notes.push('原物料损耗分配待核对')
    const unmatched = relevant.filter(row => !row.matched)
    if (unmatched.length) notes.push('配件损耗归属待核对（未计入 ' +
      unmatched.map(row => row.process + ' ' + row.quantity + ' ' + row.unitName).join('、') + '）')
    if (items.some(i => i.material.balanceClass !== 'A')) notes.push('分类公式待配置')
    if (!unit || items.some(i => i.material.balanceUnit !== unit) || records.some(r => r.unitName !== unit))
      notes.push('单位待核对')
    if (issued == null || !Number.isFinite(issued) || issued <= 0) notes.push('缺少有效实领量')
    else if (issue?.unitConflict || issue?.unitName !== unit) notes.push('领料单位待核对')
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
