const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { computed, reactive } = require('vue')
const { parse } = require('vue/compiler-sfc')

const source = parse(fs.readFileSync('src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue', 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['normalizeProductionMaterialCode', 'parseProductionMaterialListQuantity', 'inputMaterialSources', 'productionMaterialListActualUsageByCode', 'pickListMaterials', 'pickListDocuments']
const body = names.map(name => {
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
  assert.ok(statement, name)
  return statement.getText(ast)
}).join('\n')
const js = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const { hasFormalInputMaterialEvidence, inputMaterialEvidenceKey } = require('../helpers/load-source-module.cjs')(
  'src/views/mes/pro/processpool/components/activeOrderMaterialTrace.ts'
)
const { mappedPickTotal, hasMappedMissingLot } = require('../../src/views/mes/pro/processpool/components/replacementTrace.ts')
const setup = detail => Function('props', 'computed', 'hasFormalInputMaterialEvidence', 'inputMaterialEvidenceKey', 'mappedPickTotal', 'hasMappedMissingLot', `${js}; return { pickListMaterials, pickListDocuments, productionMaterialListActualUsageByCode }`)({ detail }, computed, hasFormalInputMaterialEvidence, inputMaterialEvidenceKey, mappedPickTotal, hasMappedMissingLot)
const issue = (overrides = {}) => ({
  id: '2118566488787140609', billNo: 'PICK-1', productionOrderNos: ['WO-1'],
  actualQuantity: 10, batchCodes: ['LOT-1'], sourcePickListItemIds: ['31'], ...overrides
})
const material = (overrides = {}) => ({ materialCode: 'MAT-1', sourcePickListIds: ['2118566488787140609'], sourcePickListItemIds: ['31'], actualQuantity: 10, baseActualQuantity: 10, batchCodes: ['LOT-1'], sourcePickListNos: ['PICK-1'], sourcePickListDocuments: [issue()], ...overrides })

test('order inputs render without process bindings and retain document and batch evidence', () => {
  const detail = { inputMaterialUsages: [material()], processes: [{ processName: '初包装', inputMaterials: [] }] }
  const s = setup(detail)
  assert.deepEqual(s.pickListMaterials.value[0].sourceProcessNames, ['订单级领料'])
  assert.deepEqual(s.pickListMaterials.value[0].batchCodes, ['LOT-1'])
  assert.equal(s.pickListDocuments.value[0].id, '2118566488787140609')
  assert.equal(s.pickListDocuments.value[0].rows.length, 1)
  assert.equal(s.productionMaterialListActualUsageByCode.value.get('MAT-1'), 10)
  assert.deepEqual(detail.processes[0].inputMaterials, [])
})

test('explicit process and order references to the same issue do not duplicate quantities or rows', () => {
  const s = setup({ inputMaterialUsages: [material()], processes: [{ processName: '初包装', inputMaterials: [material()] }] })
  assert.equal(s.pickListMaterials.value.length, 1)
  assert.equal(s.pickListDocuments.value[0].rows.length, 1)
  assert.deepEqual(s.pickListMaterials.value[0].sourceProcessNames, ['订单级领料', '初包装'])
  assert.equal(s.productionMaterialListActualUsageByCode.value.get('MAT-1'), 10)
})

test('the same bill has one row across numeric and textual references, without rounding long IDs', () => {
  const order = material({ sourcePickListDocuments: [issue({ id: 123 })] })
  const process = material({ sourcePickListDocuments: [issue({ id: '123' })] })
  const s = setup({ inputMaterialUsages: [order], processes: [{ processName: '包装', inputMaterials: [process] }] })
  assert.equal(s.pickListDocuments.value.length, 1)
  assert.deepEqual(s.pickListDocuments.value[0].rows[0].sourceProcessNames, ['订单级领料', '包装'])
})

test('each bill shows only its own frozen quantities and lots, independent of order and process totals', () => {
  const first = issue({ billNo: '881SOUT00270924', batchCodes: ['XJC260211'] })
  const second = issue({ id: '2118566488787140610', billNo: '881SOUT00270928', actualQuantity: 4,
    batchCodes: ['XJC260324'], sourcePickListItemIds: ['32'] })
  const boxes = material({ materialCode: 'BOX', sourcePickListNos: [first.billNo, second.billNo],
    batchCodes: ['XJC260211', 'XJC260324'], sourcePickListDocuments: [first, second] })
  const carton = material({ materialCode: 'CARTON', actualQuantity: 2, sourcePickListNos: [first.billNo],
    sourcePickListDocuments: [{ ...first, actualQuantity: 3, batchCodes: ['A', 'B'], sourcePickListItemIds: ['33', '34'] }] })
  const processBox = { ...boxes, actualQuantity: 14, baseActualQuantity: 14 }
  const s = setup({ inputMaterialUsages: [boxes, carton], processes: [
    { processName: '中包装', inputMaterials: [processBox] }, { processName: '复包装', inputMaterials: [processBox] }
  ] })
  const documents = s.pickListDocuments.value
  assert.deepEqual(documents.map(d => [d.billNo, d.rows.map(r => [r.materialCode, r.actualQuantity, r.batchCodes, r.sourcePickListItemIds])]), [
    ['881SOUT00270924', [['BOX', 10, ['XJC260211'], ['31']], ['CARTON', 3, ['A', 'B'], ['33', '34']]]],
    ['881SOUT00270928', [['BOX', 4, ['XJC260324'], ['32']]]]
  ])
  for (const doc of documents) assert.deepEqual(doc.rows[0].sourceProcessNames, ['订单级领料', '中包装', '复包装'])
  assert.deepEqual(documents[0].rows[1].sourceProcessNames, ['订单级领料'])
  assert.equal(s.productionMaterialListActualUsageByCode.value.get('BOX'), 14)
  assert.equal(s.productionMaterialListActualUsageByCode.value.get('CARTON'), 2)
})

test('process-only manual evidence is not relabelled as an order issue; missing bill facts cannot use aggregate values', () => {
  const manual = setup({ processes: [{ processName: '包装', inputMaterials: [material()] }] })
  assert.deepEqual(manual.pickListDocuments.value[0].rows[0].sourceProcessNames, ['包装'])
  for (const invalid of [{ actualQuantity: null }, { batchCodes: [] }, { sourcePickListItemIds: [] }]) {
    const s = setup({ inputMaterialUsages: [material({ sourcePickListDocuments: [issue(invalid)] })] })
    assert.throws(() => s.pickListDocuments.value, /缺少本单实发明细/)
  }
})

test('distinct batches remain separate and absent document metadata is not invented', () => {
  const s = setup({ inputMaterialUsages: [material(), material({ batchCodes: ['LOT-2'], sourcePickListItemIds: ['32'], sourcePickListNos: [], sourcePickListDocuments: [] })] })
  assert.equal(s.pickListMaterials.value.length, 2)
  assert.equal(s.pickListDocuments.value.length, 1)
  assert.equal(s.pickListDocuments.value[0].rows.length, 1)
})

test('empty input stays empty and reactive detail changes discard previous order evidence', () => {
  const detail = reactive({ inputMaterialUsages: [material()], processes: [] })
  const s = setup(detail)
  assert.equal(s.pickListMaterials.value.length, 1)
  detail.inputMaterialUsages = []
  assert.deepEqual(s.pickListMaterials.value, [])
  assert.deepEqual(s.pickListDocuments.value, [])
  assert.equal(s.productionMaterialListActualUsageByCode.value.size, 0)
  assert.deepEqual(setup(undefined).pickListMaterials.value, [])
})

test('替换料的实发量汇总同批不同分录，组合件的多处引用不重复计量', () => {
  const picks = [60, 10, 30].map((quantity, index) => ({
    documentId: '1', lineKey: String(index), quantity, unit: '件', lotNumber: index === 2 ? 'L2' : 'L1'
  }))
  const inputs = ['A', 'C'].map(materialCode => ({
    materialCode, replacements: [{ materialCode: 'B', shared: true, picks }]
  }))
  const s = setup({ processes: [{ inputMaterials: inputs }], inputMaterialUsages: [material({ materialCode: 'B', actualQuantity: 60 })] })
  assert.deepEqual([...s.productionMaterialListActualUsageByCode.value], [['B', 100]])
  assert.equal(s.pickListDocuments.value.length, 1)
})

test('仅缺批号的映射分录保留真实数量，不给其他单据补批号', () => {
  const detail = { processes: [{ inputMaterials: [{
    materialCode: 'A', replacements: [{ materialCode: 'MAT-1', picks: [{ documentId: issue().id, quantity: 10, unit: '件' }] }]
  }] }], inputMaterialUsages: [material({ sourcePickListDocuments: [issue({ batchCodes: [] })] })] }
  const doc = setup(detail).pickListDocuments.value[0]
  assert.deepEqual(doc.rows[0].batchCodes, [])
  assert.equal(doc.rows[0].actualQuantity, 10)
  detail.inputMaterialUsages[0].sourcePickListDocuments[0].id = 'different'
  assert.throws(() => setup(detail).pickListDocuments.value, /缺少本单实发明细/)
})
