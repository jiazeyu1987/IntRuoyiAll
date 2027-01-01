const { test } = require('node:test')
const assert = require('node:assert/strict')
const { materialBalance, inputLossDetails } = require('../../src/views/mes/pro/processpool/components/materialBalance.ts')
const {
  replacementLabels, replacementQuantity, mappedPickTotal, supplementStatus,
  replacementTraces, lookupReplacement, sourceLotLabels
} = require('../../src/views/mes/pro/processpool/components/replacementTrace.ts')

const pick = (quantity, lotNumber, unit = '件') => ({ quantity, lotNumber, unit })
const part = (materialCode, picks, perSet = 1, unit = '件') => ({
  materialCode, picks, perSet, unit, shared: false
})
const input = (materialCode, replacements) => ({
  materialCode, balanceClass: 'A', balanceUnit: '件', bomQuantity: 4, replacements
})
const stage = (processName, inputMaterials, loss) => ({
  processName, inputMaterials, submissions: [{
    reviewStatus: 'APPROVED', submittedQuantity: 10, originalOutputQuantity: 10,
    inputLosses: loss ? [{ materialCode: 'A', quantity: loss, unitName: '件' }] : []
  }]
})
const usage = (materialCode, qty) => ({
  materialCode, batchCodes: ['ERP'], unitName: '件', sourcePickListDocuments: [{ actualQuantity: qty }]
})
const order = (processes, inputMaterialUsages) => ({
  processes, inputMaterialUsages, completionPickSnapshotPresent: true,
  formalLossSummary: { status: 'VERIFIED', sources: [], lossQuantity: 0 }
})

test('同码零件的注册要求只作为对照，原单批号和实发数量保持原值', () => {
  const material = input('B', [part('B', [pick(5983, 'L1'), pick(14033, 'L2')])])
  material.registrationRequirements = ['按钮 ABS']
  material.replacements[0].registrationRequirement = '按钮 ABS'
  const detail = order([stage('组装Ⅱ', [material]), stage('单包装工序', [])], [usage('B', 20016)])
  assert.deepEqual([...replacementLabels(detail).get('B')], ['组装Ⅱ · B · 注册要求 按钮 ABS'])
  assert.equal(replacementQuantity(material), 'B 20016 件')
  assert.deepEqual(material.replacements[0].picks.map(line => line.lotNumber), ['L1', 'L2'])
  assert.equal(materialBalance(detail).rows.length, 1)
})

test('各配套件只显示自己的注册要求，补料不继承领料方案的要求', () => {
  const material = input('A', [part('B', []), part('D', [])])
  material.registrationRequirements = ['钢', 'ABS']
  material.replacements[0].registrationRequirement = '钢'
  material.replacements[1].registrationRequirement = 'ABS'
  material.mappedSupplements = [{ materialCode: 'C', documentStatus: 'B' }]
  const detail = order([stage('组装', [material])], [])
  assert.deepEqual([...replacementLabels(detail).get('B')], ['组装 · A · 注册要求 钢'])
  assert.deepEqual([...replacementLabels(detail).get('D')], ['组装 · A · 注册要求 ABS'])
  assert.deepEqual([...replacementLabels(detail, 'mappedSupplements').get('C')], ['组装 · A'])
  assert.equal(supplementStatus('B'), '未审核（B）')
  assert.equal(supplementStatus('C'), '已审核')
  assert.equal(supplementStatus(), '审核状态未记录')
})

test('配套按各自单位与明确用量取最少套数，补料不加入实领', () => {
  const a = part('B', [pick(12, 'L1'), pick(8, 'L1')], 2)
  const b = part('C', [pick(8, 'L2', '克')], 1, '克')
  const material = input('A', [a, b])
  material.mappedSupplements = [{ materialCode: 'B', quantity: 6, lot: '补料批' }]
  assert.equal(replacementQuantity(material), 'B 20 件、C 8 克、理论最多可配 8 套')
  assert.equal(mappedPickTotal(material, 'B'), 20)
  b.perSet = undefined
  assert.doesNotMatch(replacementQuantity(material), /套/)
  b.perSet = 1
  b.picks.push(pick(5, 'L3', '件'))
  assert.equal(mappedPickTotal(material, 'C'), undefined)
  assert.doesNotMatch(replacementQuantity(material), /套/)
})

test('只有补料单时仍标明用户指定的工序原料，不选定领料方案或带入批号', () => {
  const material = input('A', [])
  material.mappedSupplements = [{ materialCode: 'B', quantity: 6, lot: '补料批' }]
  const detail = order([stage('小包装', [material], 1)], [])
  assert.deepEqual([...replacementLabels(detail, 'mappedSupplements').get('B')], ['小包装 · A'])
  assert.equal(replacementLabels(detail).has('B'), false)
  assert.equal(mappedPickTotal(material, 'B'), undefined)
  assert.doesNotMatch(inputLossDetails(detail)[0].pickLots, /补料批/)
})

test('一件组合料对应两项原输入，共享实领、用量和批号，不分摊未知损耗', () => {
  const shared = { ...part('B', [pick(6, 'L1'), pick(1, 'L1'), pick(3, 'L2')]), shared: true }
  const inputs = [input('A', [shared]), input('D', [shared])]
  const detail = order([stage('组装', inputs), stage('小包装', [])], [usage('B', 10)])
  assert.deepEqual([...replacementLabels(detail).get('B')], ['组装 · A', '组装 · D'])
  const rows = materialBalance(detail).rows
  assert.equal(rows.length, 1)
  assert.deepEqual([rows[0].issued, rows[0].used, rows[0].difference], [10, 10, 0])
  detail.processes[0] = stage('组装', inputs, 2)
  assert.equal(inputLossDetails(detail)[0].pickLots, 'B L1、L2')
  assert.equal(materialBalance(detail).rows[0].loss, undefined)
  assert.match(materialBalance(detail).rows[0].note, /分配待核对/)
})

test('同一原料在三个工序直接用、换 B、换 C 时，各自只算本工序损耗', () => {
  const detail = order([
    stage('安装', [input('A', [part('B', [pick(12, 'LB')])])], 2),
    stage('安装', [input('A', [part('C', [pick(13, 'LC')])])], 3),
    stage('小包装', [input('A')], 1)
  ], [usage('B', 12), usage('C', 13), usage('A', 41)])
  assert.deepEqual(materialBalance(detail).rows.map(r => [r.code, r.loss, r.difference]),
    [['B', 2, 0], ['C', 3, 0], ['A', 1, 0]])
  assert.deepEqual(inputLossDetails(detail).map(r => r.pickLots), ['B LB', 'C LC', 'ERP'])
})

test('缺批号、未提供每套用量或去向不明时，保留事实且不报平衡', () => {
  const replacement = part('B', [pick(10, undefined)])
  const material = input('A', [replacement])
  const detail = order([stage('小包装', [material])], [usage('B', 10)])
  const row = materialBalance(detail, [{ code: 'B', quantity: 10, unit: '件', lot: '' }]).rows[0]
  assert.equal(row.ratio, undefined)
  assert.match(row.note, /批号待核对/)
  replacement.picks[0].lotNumber = 'L1'
  replacement.perSet = undefined
  assert.equal(materialBalance(detail).rows[0].used, undefined)
  material.replacements = []
  assert.equal(materialBalance(detail).rows[0].issued, undefined)
  assert.equal(materialBalance(detail).rows[0].used, undefined)
})

test('按任一编码或批号完整查询，多对多只返回本工序明确的对应关系', () => {
  const issued = (itemId, mappedLotNumber) => ({
    ...pick(1, 'LOT-01-A'), itemId, billNo: 'L1', mappedLotNumber
  })
  const a = input('A', [
    part('B', [issued(1, 'ML.B.B-LOT-01-A'), issued(2, 'ML.B.B-LOT-01-A')]),
    part('C', [issued(3, 'ML.B.C-LOT-01-A')])
  ])
  const d = input('D', [part('B', [issued(1, 'ML.C.B-LOT-01-A'), issued(2, 'ML.C.B-LOT-01-A')])])
  a.mappedSupplements = [{ materialCode: 'B', lot: 'LOT-01-A', mappedLotNumber: 'ML.B.B-LOT-01-A',
    itemId: '1', billNo: 'S1', quantity: 10 }]
  const rows = replacementTraces(order([stage('组装', [a, d])], []))
  assert.deepEqual([...new Set(lookupReplacement(rows, 'A').map(r => r.actualCode))], ['B', 'C'])
  assert.deepEqual([...new Set(lookupReplacement(rows, 'B').map(r => r.inputCode))], ['A', 'D'])
  assert.equal(lookupReplacement(rows, 'LOT-01-A').length, 6)
  const reverse = lookupReplacement(rows, 'ML.B.B-LOT-01-A')
  assert.deepEqual(reverse.map(r => [r.inputCode, r.actualCode, r.lot, r.source, r.itemId]), [
    ['A', 'B', 'LOT-01-A', '领料', 1], ['A', 'B', 'LOT-01-A', '领料', 2],
    ['A', 'B', 'LOT-01-A', '补料', '1']
  ])
  assert.deepEqual(lookupReplacement(rows, 'LOT-01'), [])
  assert.deepEqual(lookupReplacement(rows, 'ML.B.B-LOT-02'), [])
  assert.deepEqual(sourceLotLabels(rows, '领料', 'B', ['1', 2]),
    ['A · 映射批号 ML.B.B-LOT-01-A', 'D · 映射批号 ML.C.B-LOT-01-A'])
  assert.deepEqual(sourceLotLabels(rows, '补料', 'B', [1]), ['A · 映射批号 ML.B.B-LOT-01-A'])
  assert.deepEqual(sourceLotLabels(rows, '领料', 'B', [3]), [])
})

test('等长编号按完整值反查，不依赖长编号前缀，领料和补料保留各自的行', () => {
  const issued = (itemId, mappedLotNumber) => ({ ...pick(3, '25133C0-gM13'), itemId, mappedLotNumber })
  const first = input('A', [part('B', [issued(1, '60812Z2-fT01'), issued(2, '60812Z2-fT01')])])
  first.mappedSupplements = [{ materialCode: 'B', lot: '25133C0-gM13', mappedLotNumber: '60812Z2-fT01',
    itemId: '11', billNo: 'S1', quantity: 2 }]
  const other = input('D', [part('B', [issued(1, '01982Z2-aY56')])])
  const rows = replacementTraces(order([stage('组装', [first, other])], []))
  assert.equal(lookupReplacement(rows, '25133C0-gM13').length, 4)
  assert.deepEqual(lookupReplacement(rows, '60812Z2-fT01').map(r => [r.lot, r.source, r.itemId]),
    [['25133C0-gM13', '领料', 1], ['25133C0-gM13', '领料', 2], ['25133C0-gM13', '补料', '11']])
  assert.deepEqual(lookupReplacement(rows, '01982Z2-aY56').map(r => r.inputCode), ['D'])
  assert.deepEqual(lookupReplacement(rows, '60812Z2-FT01'), [])
})

test('未领料时只能按两侧物料编码查，缺批、无映射和去向不明都不生成批号', () => {
  const noPick = input('A', [part('B', [])])
  const missing = input('C', [part('D', [{ ...pick(1), itemId: 9 }])])
  const rows = replacementTraces(order([stage('组装', [noPick, missing, input('E'), input('F', [])])], []))
  assert.equal(rows.length, 2)
  assert.equal(lookupReplacement(rows, 'B')[0].inputCode, 'A')
  assert.equal(lookupReplacement(rows, 'A')[0].actualCode, 'B')
  assert.equal(rows.some(r => r.mappedLot), false)
  assert.deepEqual(sourceLotLabels(rows, '领料', 'D', [9]), [])
})
