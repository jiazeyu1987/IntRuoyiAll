const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const source = read('src/views/mes/pro/processpool/components/formalLossSummaryRows.ts')
const moduleValue = { exports: {} }
const script = ts.transpileModule(source, { compilerOptions: {
  target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS
} }).outputText
Function('module', 'exports', 'require', script)(moduleValue, moduleValue.exports, name => {
  assert.equal(name, '@/utils/decimalDisplay')
  return { displayDecimal: value => String(value) }
})
const build = moduleValue.exports.buildFormalLossSummaryRows
const reason = (quantity, reasonId = '201') => ({ reasonId, reasonCode: `R${reasonId}`, reasonName: '报废', quantity })
const material = (code, quantity, reasonId = '201') => ({ materialCode: code, materialName: `物料${code}`,
  lossQuantity: quantity, lossDetails: [reason(quantity, reasonId)] })
function fixture(materials = [material('A', 1)], losses = [reason(1)]) {
  return {
    summary: { status: 'FROZEN', sources: [{ routeProcessId: 10, processId: 20,
      eventId: '2123251871389360001', lossDetails: losses }] },
    processes: [{ routeProcessId: 10, processId: 20, processName: '粗洗',
      submissions: [{ eventId: '2123251871389360002', submitterName: '其他人', materials: [material('B', 99)] },
        { eventId: '2123251871389360001', submitterName: '填写人', reviewerName: '复核人', materials }] }]
  }
}
test('release and history use the exact formal event and each material frozen unit', () => {
  const f = fixture([material('A', '0.1'), material('B', '0.2')], [reason('0.3')])
  const rows = build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }, { materialCode: 'B', unitName: '米' }])
  assert.deepEqual(rows.map(row => row.quantityText), ['0.1 支', '0.2 米'])
  assert.deepEqual(rows.map(row => row.materialName), ['物料A / A', '物料B / B'])
  assert.ok(rows.every(row => row.submitterName === '填写人' && row.reviewerName === '复核人'))
})
test('损耗汇总按工序和报工事件分别绑定填写人与审核人的签名', () => {
  const f = fixture()
  const [other, matched] = f.processes[0].submissions
  other.submitterSignature = { signatureId: '11' }
  matched.submitterSignature = { signatureId: '21', completedAt: '2026-12-29 17:54:04', signedAt: '2026-12-30 17:54:11' }
  matched.reviewerSignature = { signatureId: '22', completedAt: '2026-12-30 17:54:43', signedAt: '2026-12-30 17:54:43' }
  const [row] = build(f.summary, f.processes)
  assert.equal(row.submitterSignature, matched.submitterSignature)
  assert.equal(row.reviewerSignature, matched.reviewerSignature)
})
test('同一报工两种物料分别上报同一原因，逐项保留各自领料单位且不重复展示', () => {
  const f = fixture([material('A', 1), material('B', 1)], [reason(1), reason(1)])
  const rows = build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }])
  assert.deepEqual(rows.map(row => row.quantityText), ['1 支', '1 支'])
  assert.deepEqual(rows.map(row => row.materialName), ['物料A / A', '物料B / B'])
})
test('同一原因的总数不符时保留未核实原行，不从物料猜测单位', () => {
  const f = fixture([material('A', 1), material('B', 1)], [reason(2), reason(1)])
  const rows = build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }])
  assert.deepEqual(rows.map(row => row.quantityText), ['2（单位未核实）', '1（单位未核实）'])
})
test('物料损耗缺少领料单位时默认显示支，不覆盖已有单位或单位冲突', () => {
  const f = fixture()
  assert.equal(build(f.summary, f.processes)[0].quantityText, '1 支')
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'B', unitName: '米' }])[0].quantityText, '1 支')
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '  ' }])[0].quantityText, '1 支')
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支', unitConflict: true }])[0].quantityText, '1 单位冲突')
})
test('missing material attribution or changed reason totals remain unverified', () => {
  const f = fixture([material('A', 2)])
  let rows = build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }])
  assert.equal(rows[0].materialName, '物料来源未核实')
  assert.equal(rows[0].quantityText, '1（单位未核实）')
  delete f.processes[0].submissions[1].materials[0].lossDetails
  rows = build(f.summary, f.processes)
  assert.equal(rows[0].quantityText, '1（单位未核实）')
  assert.deepEqual(build({ ...f.summary, status: 'INVALID' }, f.processes), [])
})
test('large signed quantities and adjacent IDs retain their exact attribution', () => {
  const f = fixture([material('A', '9007199254740993')], [reason('9007199254740993')])
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '件' }])[0].quantityText, '9007199254740993 件')
})
test('numeric and string representations of the same exact formal event both match', () => {
  const f = fixture()
  f.summary.sources[0].eventId = 12345
  f.processes[0].submissions[1].eventId = '12345'
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }])[0].quantityText, '1 支')
  f.summary.sources[0].eventId = '12345'
  f.processes[0].submissions[1].eventId = 12345
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '支' }])[0].quantityText, '1 支')
})
test('top-level losses without signed output materials cannot borrow units from the order inputs', () => {
  // 881MO092780 has formal top-level losses in these processes, while the
  // signed submissions explicitly contain no output material attribution.
  for (const processName of ['硅化Ⅰ工序', '检测工序', '单包装工序']) {
    const f = fixture([], [reason(1)])
    f.processes[0].processName = processName
    f.processes[0].submissions[1].lossDetails = [reason(1)]
    f.processes[0].submissions[1].originalLossQuantity = 1
    const frozenInputs = [{ materialCode: 'SLEEVE', unitName: '支' },
      { materialCode: 'PACKAGING', unitName: '个' }, { materialCode: 'TAPE', unitName: '米' }]
    const [row] = build(f.summary, f.processes, frozenInputs)
    assert.equal(row.processName, processName)
    assert.equal(row.quantityText, '1（单位未核实）')
    assert.equal(row.materialName, '物料来源未核实')
    assert.equal(row.submitterName, '填写人')
    assert.equal(row.reviewerName, '复核人')
  }
})
test('signed product losses use the product unit independently from unrelated input material units', () => {
  for (const processName of ['硅化Ⅰ工序', '检测工序', '单包装工序']) {
    const f = fixture([], [reason(1)])
    const submission = f.processes[0].submissions[1]
    f.processes[0].processName = processName
    submission.productLossQuantityUnit = '支'
    submission.originalLossQuantity = 1
    submission.lossDetails = [reason(1)]
    const [row] = build(f.summary, f.processes, [{ materialCode: 'INPUT', unitName: '米' }])
    assert.equal(row.quantityText, '1 支')
    assert.equal(row.materialName, '产品损耗')
    assert.equal(row.processName, processName)
    assert.equal(row.submitterName, '填写人')
    assert.equal(row.reviewerName, '复核人')
  }
})

test('product branch requires matching signed reasons and totals and no material details', () => {
  const f = fixture([], [reason(1)])
  const submission = f.processes[0].submissions[1]
  submission.productLossQuantityUnit = '支'
  submission.originalLossQuantity = 1
  submission.lossDetails = [reason(2)]
  assert.equal(build(f.summary, f.processes)[0].quantityText, '1（单位未核实）')
  submission.lossDetails = [reason(1, '202')]
  assert.equal(build(f.summary, f.processes)[0].quantityText, '1（单位未核实）')
  submission.lossDetails = [reason(1)]
  submission.materials = [material('A', 1)]
  assert.equal(build(f.summary, f.processes, [{ materialCode: 'A', unitName: '米' }])[0].quantityText, '1 米')
  submission.materials = []
  delete submission.originalLossQuantity
  assert.equal(build(f.summary, f.processes)[0].quantityText, '1（单位未核实）')
})

test('work in progress uses 支 for product pieces and keeps other units and missing evidence explicit', () => {
  const unit = { exports: {} }
  const source = read('src/views/mes/pro/in-process-order/productQuantityUnit.ts')
  const js = ts.transpileModule(source, { compilerOptions: {
    target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS
  } }).outputText
  Function('exports', js)(unit.exports)
  const display = unit.exports.productQuantityUnit
  assert.deepEqual([' Pcs ', 'PCS', '支', '米', '张', '', undefined, null].map(display),
    ['支', '支', '支', '米', '张', '单位未记录', '单位未记录', '单位未记录'])
  const f = fixture([material('A', 1)])
  const rows = build(f.summary, f.processes, [{ materialCode: 'A', unitName: 'Pcs' }])
  assert.equal(rows[0].quantityText, '1 Pcs')
})

test('both shared detail consumers receive frozen unit evidence and changed tables compile', () => {
  const panel = read('src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue')
  assert.match(panel, /:input-materials="detail\.materialLossUnitSource\?\.units"/)
  assert.match(panel, /:unit-source="detail\.materialLossUnitSource"/)
  const table = read('src/views/mes/pro/processpool/components/ActiveOrderFormalLossSummary.vue')
  assert.deepEqual([...table.matchAll(/<el-table-column label="([^"]+)"/g)].map(match => match[1]),
    ['工序', '损耗类型', '损耗数量', '填写人', '审核人'])
  assert.match(table, /:title="row\.materialName">{{ row\.quantityText }}/)
  assert.match(table, /:title="unitSource\.message"/)
  assert.match(table, /unitSource\.status === 'AVAILABLE' \? 'info' : 'warning'/)
  const wip = read('src/views/mes/pro/in-process-order/index.vue')
  assert.match(wip, /productQuantityUnit\(row\.quantityUnit\)/)
  assert.match(wip, /:title="row\.quantityUnit\?\.trim\(\)"/)
  for (const file of ['src/views/mes/pro/processpool/components/ActiveOrderFormalLossSummary.vue',
    'src/views/mes/pro/in-process-order/index.vue']) {
    const { descriptor, errors } = parse(read(file), { filename: file })
    assert.deepEqual(errors, [])
    compileScript(descriptor, { id: 'quantity-unit' })
    assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: file, id: 'quantity-unit' }).errors, [])
  }
})
