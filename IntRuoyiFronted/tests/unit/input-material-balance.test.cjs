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
