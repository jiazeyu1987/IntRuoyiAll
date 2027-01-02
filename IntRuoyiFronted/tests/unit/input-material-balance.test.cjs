const { test } = require('node:test')
const assert = require('node:assert/strict')
const { materialBalance, inputLossDetails } = require('../../src/views/mes/pro/processpool/components/materialBalance.ts')
const { captureInputLosses, expandInputLosses, toggleInputLossReason } = require('../../src/views/mes/pro/feedback/inputLoss.ts')

test('其他损耗与具体原因可同时选择、独立取消，取消最后一项恢复其他损耗', () => {
  let selected = toggleInputLossReason(['-1'], '5')
  assert.deepEqual(selected, ['-1', '5'])
  selected = toggleInputLossReason(selected, '9')
  assert.deepEqual(selected, ['-1', '5', '9'])
  selected = toggleInputLossReason(selected, '-1')
  assert.deepEqual(selected, ['5', '9'])
  assert.deepEqual(toggleInputLossReason(selected, '-1'), ['5', '9', '-1'])
  selected = toggleInputLossReason(selected, '5')
  assert.deepEqual(selected, ['9'])
  assert.deepEqual(toggleInputLossReason(selected, '9'), ['-1'])
  assert.deepEqual(toggleInputLossReason(['-1'], '-1'), ['-1'])
})

test('输入物料未保存单位时按支登记，整套仍按各自用量和单位展开', () => {
  const screw = { materialId: 1, materialName: '螺杆', batchCodes: ['L1'] }
  assert.equal(expandInputLosses([screw], false, 2)[0].unitName, '支')
  assert.throws(() => expandInputLosses([screw], true, 2), /单件用量/)
  const rows = expandInputLosses([
    { ...screw, unitName: '  ', bomQuantity: 2 },
    { materialId: 2, batchCodes: ['L2'], unitName: '克', bomQuantity: 0.5 }
  ], true, 3)
  assert.deepEqual(rows.map(r => [r.quantity, r.unitName]), [[6, '支'], [1.5, '克']])
})

test('整套损耗按各自用量拆分，移除可用件，单件不再乘系数', () => {
  const inputs = [
    { materialId: 1, unitName: '个', batchCodes: ['L1'], bomQuantity: 2 },
    { materialId: 2, unitName: '克', batchCodes: ['L2', 'L3'], bomQuantity: 0.1 }
  ]
  const rows = expandInputLosses(inputs, true, 3)
  assert.deepEqual(rows.map(r => r.quantity), [6, 0.3])
  assert.deepEqual(captureInputLosses(rows), [
    { materialId: '1', quantity: 6 }, { materialId: '2', quantity: 0.3 }
  ])
  rows.splice(1, 1)
  assert.deepEqual(captureInputLosses(rows), [{ materialId: '1', quantity: 6 }])
  assert.equal(expandInputLosses([inputs[0]], false, 3)[0].quantity, 3)
})

const material = { materialCode: 'A', balanceUnit: '个', balanceClass: 'A', bomQuantity: 2 }
const loss = { materialId: '1', materialCode: 'A', unitName: '个', quantity: 10 }
const event = { reviewStatus: 'APPROVED', submittedQuantity: 1000, originalOutputQuantity: 1000 }
const stage = { processName: '组装', inputMaterials: [material], submissions: [
  { ...event, inputLosses: [loss] }, { ...event, reviewStatus: 'REJECTED', inputLosses: [loss] }
] }
const pack = { processName: '小包装', inputMaterials: [material], submissions: [event] }
const order = { processes: [stage, pack, { ...stage, processName: '外包装' }],
  formalLossSummary: { status: 'VERIFIED', sources: [], lossQuantity: 0 },
  completionPickSnapshotPresent: true,
  inputMaterialUsages: [{ materialCode: 'A', batchCodes: ['L1'], actualQuantity: 2010, unitName: '个',
    sourcePickListDocuments: [{ actualQuantity: 2010 }] }] }

test('全批配件损耗明细保留对应报工的真实签名，缺签不影响原损耗明细', () => {
  const signature = { signatureId: 501, signerName: '张三', signedAt: '2026-12-30 10:00:00', completedAt: '2026-12-30 09:00:00' }
  const signed = { ...event, eventId: '1001', submitterSignature: signature, inputLosses: [loss] }
  const unsigned = { ...event, eventId: '1002', inputLosses: [loss] }
  const details = inputLossDetails({ ...order, processes: [{ ...stage, submissions: [signed, unsigned] }] })
  assert.equal(details.length, 2)
  assert.equal(details[0].submitterSignature, signature)
  assert.equal(details[1].submitterSignature, undefined)
  assert.deepEqual(details.map(row => [row.eventId, row.quantity, row.status]), [
    ['1001', 10, 'APPROVED'], ['1002', 10, 'APPROVED']
  ])
})

test('同次报工两种配件共用多项原因，各自只计一次损耗', () => {
  const inputLossReasons = [{ reasonId: 1, reasonName: '划伤' }, { reasonId: 2, reasonName: '脱管' },
    { reasonId: -1, reasonName: '其他损耗' }]
  const inputLosses = [loss, { ...loss, materialId: '2', materialCode: 'B', quantity: 3 }]
  const process = { ...stage, inputMaterials: [material, { ...material, materialCode: 'B' }],
    submissions: [{ ...event, inputLosses, inputLossReasons }] }
  const result = materialBalance({ ...order, processes: [process, pack] })
  assert.deepEqual(result.rows.map(row => row.loss), [10, 3])
  assert.equal(result.rows[0].ratio, 100)
  assert.deepEqual(result.losses.map(row => row.reasonSpan), [2, 0])
  assert.equal(result.losses[0].submissionReasons, '划伤、脱管、其他损耗')
})

test('报工不填批号，完工后只显示同编码领料批号，跨单多批不重复计损耗', () => {
  const pending = { ...order, completionPickSnapshotPresent: false, inputMaterialUsages: [] }
  assert.equal(inputLossDetails(pending)[0].pickLots, '待完工回填')
  assert.equal(inputLossDetails({ ...order, inputMaterialUsages: [] })[0].pickLots, '未匹配领料批号')
  const completed = { ...order, inputMaterialUsages: [
    { ...order.inputMaterialUsages[0], materialCode: 'B', batchCodes: ['OTHER'] },
    { ...order.inputMaterialUsages[0], batchCodes: ['L1', 'L2'], actualQuantity: 1500,
      sourcePickListDocuments: [{ actualQuantity: '1500' }, { actualQuantity: '510' }] }
  ] }
  const { losses, rows: [row] } = materialBalance(completed)
  assert.equal(losses[0].pickLots, 'L1、L2')
  assert.deepEqual([row.issued, row.loss, row.ratio], [2010, 10, 100])
})

test('成品仅折算已投入的配件，重复工序、包装后损耗和物料产出损耗不多算', () => {
  const part = { ...material, materialCode: '袋', bomQuantity: 1 }
  const processes = [stage, { processName: '光固', inputMaterials: [] },
    { ...pack, inputMaterials: [{ ...material, bomQuantity: '2.00' }, part] },
    { processName: '中包装', inputMaterials: [] }].map((p, i) => ({
      ...p, routeProcessId: i, processId: i, submissions: [{
        ...event, eventId: i, originalLossQuantity: 2, productLossQuantityUnit: '支',
        materials: i === 0 ? [{ lossQuantity: 2 }] : [],
        inputLosses: i === 0 ? [loss] : []
      }]
    }))
  const sources = processes.map((_, i) => ({ routeProcessId: i, processId: i, eventId: String(i), lossQuantity: 2 }))
  const data = { processes, formalLossSummary: { status: 'FROZEN', sources, lossQuantity: 8 } }
  const picks = [{ code: 'A', unit: '个', quantity: 2000, lot: 'L1' },
    { code: '袋', unit: '个', quantity: 1000, lot: 'L2' }]
  const [a, bag] = materialBalance(data, picks).rows
  assert.deepEqual([a.used, a.productLoss, a.loss, a.difference, a.ratio], [2000, 8, 10, -18, 100.9])
  assert.deepEqual([bag.productLoss, bag.difference, bag.ratio], [2, -2, 100.2])
  processes[1].submissions[0].submittedQuantity = 500
  assert.equal(materialBalance(data, picks).rows[0].ratio, undefined)
})

test('不设上下限，零实领或缺少正式损耗依据时不报比例', () => {
  const check = quantity => materialBalance({ ...order,
    inputMaterialUsages: [{ ...order.inputMaterialUsages[0], sourcePickListDocuments: [{ actualQuantity: quantity }] }] }).rows[0]
  assert.equal(check(1000).ratio, 201)
  assert.equal(check(3000).ratio, 67)
  assert.equal(check(0).ratio, undefined)
  assert.equal(materialBalance({ ...order, formalLossSummary: undefined }).rows[0].ratio, undefined)
})

test('按物料去重，排除拒绝和小包装之后的损耗', () => {
  const { packed, rows } = materialBalance(order)
  assert.equal(packed, 1000)
  assert.equal(rows.length, 1)
  assert.equal(rows[0].used, 2000)
  assert.equal(rows[0].loss, 10)
  assert.equal(rows[0].difference, 0)
})

test('单包装截止，不计中包装，两个截止点冲突时不推断', () => {
  const single = { ...pack, processName: '单包装工序' }
  const result = materialBalance({ ...order, processes: [stage, single, { ...stage, processName: '中包装工序' }] })
  assert.equal(result.rows[0].difference, 0)
  assert.equal(result.boundary, '单包装工序')
  assert.throws(() => materialBalance({ ...order, processes: [stage, single, pack] }), /小包装/)
})

test('完工前实领量可按领料单预览，批号仍待回填，空单和异单位不报差额', () => {
  const pick = { code: 'A', unit: '个', quantity: '1000', lot: 'L1' }
  const other = { ...pick, lot: 'L2', quantity: '1012' }
  const pending = { ...order, completionPickSnapshotPresent: false, inputMaterialUsages: [] }
  const result = lines => materialBalance(pending, lines).rows[0]
  assert.equal(materialBalance(pending, [pick]).losses[0].pickLots, '待完工回填')
  assert.equal(result([pick, other]).difference, 2)
  assert.equal(result([]).difference, undefined)
  assert.equal(result([other]).difference, -998)
  assert.equal(result([pick, { ...other, unit: '箱' }]).issued, undefined)
  assert.throws(() => result([{ ...pick, quantity: '' }]), /实发数量/)
})

test('批号、分类或包装边界不明确时不报平衡', () => {
  assert.throws(() => materialBalance({ ...order, processes: [stage] }), /小包装/)
  assert.equal(materialBalance({ ...order, inputMaterialUsages: [] }).rows[0].difference, undefined)
  const b = { ...pack, inputMaterials: [{ ...material, balanceClass: 'B' }] }
  assert.equal(materialBalance({ ...order, processes: [stage, b] }).rows[0].difference, undefined)
  assert.throws(() => captureInputLosses([loss, loss]), /合并/)
})

const firstStep = {
  eventId: '11068', feedbackId: 68, sequence: 1, name: '杠杆架装配', lastStep: false,
  outputQuantity: 1020, signerName: '刘智慧', signatureId: 81868, signedAt: '2027-01-02 15:54:43',
  submittedAt: '2027-01-02 15:54:44', reviewStatus: 'APPROVED', reviewId: 101, reviewSignatureId: 501,
  inputLosses: [{ ...loss, quantity: 1 }], inputLossReasons: [{ reasonName: '其他损耗' }]
}
const finalStep = { ...firstStep, eventId: '11069', lastStep: true, sequence: 2, name: '杠杆与弹簧装配' }
function assemblyOrder() {
  return {
    ...order, activeOrderId: 42,
    processes: [
      { ...stage, routeProcessId: 11, processId: 21, inputMaterials: [{ ...material, materialId: 1, bomQuantity: 1 }],
        submissions: [], internalSubmissions: [firstStep, finalStep] },
      { ...pack, routeProcessId: 12, processId: 22, inputMaterials: [],
        submissions: [{ ...event, eventId: '11070', originalOutputQuantity: 1020, submittedQuantity: 1020 }] }
    ],
    inputMaterialUsages: [{ ...order.inputMaterialUsages[0], batchCodes: ['L1', 'L2', 'L1'],
      sourcePickListDocuments: [{ actualQuantity: 1020 }] }]
  }
}

test('本人签名与班长统一复核分开追溯，负差额和超过百分之百的比例不截断', () => {
  const data = assemblyOrder()
  const { packed, rows: [row], losses: [detail] } = materialBalance(data)
  assert.deepEqual([packed, row.used, row.issued, row.loss, row.difference, row.ratio.toFixed(2)],
    [1020, 1020, 1020, 1, -1, '100.10'])
  assert.deepEqual(detail.submitterSignature, { signatureId: 81868, signerName: '刘智慧', signedAt: firstStep.signedAt })
  assert.deepEqual([detail.internal.reviewId, detail.internal.reviewSignatureId, detail.pickLots], [101, 501, 'L1、L2'])
  assert.equal(detail.candidateLots, true)
  data.inputMaterialUsages = []
  const missing = materialBalance(data)
  assert.equal(missing.losses[0].pickLots, '未匹配领料批号')
  assert.equal(missing.losses[0].missingLots, true)
  assert.equal(missing.rows[0].loss, 1)
  assert.equal(missing.rows[0].ratio, undefined)
  assert.match(missing.rows[0].note, /批号待核对/)
})

test('历史首项无统一复核证据或仍待审时只展示；不能借用同工序另一笔已批准的末道', () => {
  const data = assemblyOrder()
  data.processes[0].submissions = [{ ...event, eventId: finalStep.eventId, inputLosses: finalStep.inputLosses }]
  for (const patch of [{ reviewStatus: 'PENDING' }, { reviewStatus: undefined }, { reviewId: null },
    { reviewSignatureId: null }, { signedAt: null }, { signatureId: null }]) {
    data.processes[0].internalSubmissions = [{ ...firstStep, ...patch }, finalStep]
    const { rows, losses } = materialBalance(data)
    assert.equal(rows[0].loss, 1)
    assert.equal(losses.find(row => row.internal).status, 'PENDING')
  }
})

test('末道以外部有效状态为准，待审、驳回和移出当前分配均不从内部补算', () => {
  const data = assemblyOrder()
  for (const status of ['APPROVED', 'PENDING', 'REJECTED', undefined]) {
    data.processes[0].submissions = status
      ? [{ ...event, eventId: finalStep.eventId, inputLosses: finalStep.inputLosses, reviewStatus: status }] : []
    const { rows, losses } = materialBalance(data)
    assert.equal(rows[0].loss, status === 'APPROVED' ? 2 : 1)
    assert.equal(losses.filter(row => row.eventId === finalStep.eventId).length, status ? 1 : 0)
  }
})

test('同一内部事件按配件明细去重，保留整套多项损耗、原因合并及分次报工', () => {
  const data = assemblyOrder()
  const process = data.processes[0]
  process.inputMaterials.push({ ...material, materialId: 2, materialCode: 'B' })
  const secondLoss = { ...loss, materialCode: 'B', materialId: '2', quantity: 3 }
  const repeated = { ...firstStep, inputLosses: [...firstStep.inputLosses, secondLoss, secondLoss] }
  process.internalSubmissions = [repeated, { ...repeated, eventId: 11068 }, { ...firstStep, eventId: '11071' }]
  const result = materialBalance(data)
  assert.deepEqual(result.rows.map(row => row.loss), [2, 3])
  assert.deepEqual(result.losses.map(row => row.reasonSpan), [2, 0, 1])
})

test('原返工链按明确工序和物料累计已批准损耗，领料和产量仅取当前订单', () => {
  const data = assemblyOrder()
  const old = assemblyOrder()
  old.activeOrderId = 41
  const assembly = old.processes[0]
  assembly.internalSubmissions = [{ ...firstStep, eventId: 10 }, { ...firstStep, eventId: 11, reviewStatus: 'PENDING' }]
  assembly.submissions = [
    { ...event, eventId: 12, inputLosses: [loss], originalLossQuantity: 2, materials: [], productLossQuantityUnit: '支' },
    { ...event, eventId: 13, inputLosses: [loss], reviewStatus: 'REJECTED' }
  ]
  old.formalLossSummary = { status: 'FROZEN', sources: [{ routeProcessId: 11, processId: 21, eventId: 12, lossQuantity: 2 }] }
  data.previousLossCycles = [old, old]
  const { packed, rows: [row], losses } = materialBalance(data)
  assert.deepEqual([packed, row.issued, row.used, row.productLoss, row.loss, row.difference], [1020, 1020, 1020, 2, 12, -14])
  assert.deepEqual(losses.filter(r => r.previous && r.status === 'APPROVED').map(r => r.activeOrderId), [41, 41])
  assembly.inputMaterials[0].materialId = 99
  const changed = materialBalance(data).rows[0]
  assert.equal(changed.loss, 1)
  assert.equal(changed.ratio, undefined)
  assert.match(changed.note, /归属待核对/)
  assembly.routeProcessId = 99
  assert.equal(materialBalance(data).rows[0].loss, 1)
  assert.equal(inputLossDetails(data).find(r => r.previous).matched, false)
})

test('返工原料编码一致但实物换料不同，不将旧损耗转嫁给本周期领料批号', () => {
  const data = assemblyOrder()
  const old = assemblyOrder()
  old.activeOrderId = 40
  old.processes[0].internalSubmissions = [{ ...firstStep, eventId: 88 }]
  const replacement = { materialCode: 'B', perSet: 1, unit: '个', shared: false,
    picks: [{ lotNumber: 'LB1' }, { lotNumber: 'LB2' }] }
  data.processes[0].inputMaterials[0].replacements = [replacement]
  old.processes[0].inputMaterials[0].replacements = [{ ...replacement, materialCode: 'C' }]
  data.inputMaterialUsages[0].materialCode = 'B'
  data.previousLossCycles = [old]
  const { rows: [row], losses: [current, previous] } = materialBalance(data)
  assert.deepEqual([current.pickLots, current.candidateLots], ['B LB1、LB2', true])
  assert.deepEqual([previous.quantity, previous.matched, previous.missingLots], [1, false, true])
  assert.deepEqual([row.code, row.loss, row.ratio], ['B', 1, undefined])
  assert.match(row.note, /归属待核对/)
})

test('旧周期组装工序不再匹配时保留获批配件数量并标明待核，不推算平衡或计入包装后损耗', () => {
  const data = assemblyOrder()
  const old = assemblyOrder()
  old.activeOrderId = 37
  const process = old.processes[0]
  process.routeProcessId = 33
  process.internalSubmissions = [{ ...firstStep, eventId: 71, inputLosses: [{ ...loss, quantity: 4 }] }]
  process.submissions = [{ ...event, eventId: 72, reviewStatus: 'REJECTED', inputLosses: [loss] }]
  old.processes.push({ ...process, processName: '中包装', routeProcessId: 55, submissions: [],
    internalSubmissions: [{ ...firstStep, eventId: 73 }] })
  data.previousLossCycles = [old]
  const { rows: [row], losses } = materialBalance(data)
  assert.deepEqual(losses.filter(r => r.previous && r.status === 'APPROVED')
    .map(r => [r.eventId, r.quantity, r.matched]), [[71, 4, false]])
  assert.deepEqual([row.loss, row.difference, row.ratio], [1, undefined, undefined])
  assert.match(row.note, /归属待核对.*组装 4 个/)
  assert.doesNotMatch(row.note, /10 个|中包装/)
  assert.ok(inputLossDetails(data).some(r => r.eventId === 73))
})

test('旧成品损耗折料须逐项核对原料及替代料单耗和单位，实报配件数量独立保留', () => {
  const data = assemblyOrder()
  const old = assemblyOrder()
  old.activeOrderId = 38
  old.processes[0].internalSubmissions = [{ ...firstStep, eventId: 81 }]
  old.processes[0].submissions = [
    { ...event, eventId: 82, originalLossQuantity: 2, materials: [], productLossQuantityUnit: '支' }
  ]
  old.formalLossSummary = { status: 'FROZEN', sources: [{ routeProcessId: 11, processId: 21, eventId: 82, lossQuantity: 2 }] }
  data.previousLossCycles = [old]
  const current = data.processes[0].inputMaterials[0]
  const previous = old.processes[0].inputMaterials[0]
  const check = () => {
    const { rows: [row] } = materialBalance(data)
    assert.equal(row.loss, 2)
    assert.deepEqual([row.productLoss, row.ratio, row.difference], [undefined, undefined, undefined])
    assert.match(row.note, /返工前成品损耗用料归属待核对/)
  }
  previous.bomQuantity = 2
  check()
  previous.bomQuantity = '1.00'
  previous.balanceUnit = '盒'
  check()
  previous.balanceUnit = current.balanceUnit
  assert.equal(materialBalance(data).rows[0].productLoss, 2)
  const part = { materialCode: 'B', perSet: 2, unit: '个', shared: false, picks: [{ lotNumber: 'B1' }] }
  current.replacements = [part]
  data.inputMaterialUsages[0].materialCode = 'B'
  previous.replacements = [{ ...part, perSet: 1 }]
  check()
  previous.replacements = [{ ...part, unit: '盒' }]
  check()
  previous.replacements = [{ ...part, perSet: '2.00' }]
  assert.equal(materialBalance(data).rows[0].productLoss, 4)
})
