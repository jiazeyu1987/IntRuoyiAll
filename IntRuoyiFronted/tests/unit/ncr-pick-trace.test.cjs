const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { compile, computed, createSSRApp, h, reactive } = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse } = require('vue/compiler-sfc')

const panel = fs.readFileSync('src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue', 'utf8')
const ast = ts.createSourceFile('panel.ts', parse(panel).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = [
  'blankSummaryField', 'formatActiveOrderBatchCodes', 'inputMaterialSources', 'inputMaterialCodeProps',
  'pickListMaterials', 'pickListDocuments', 'reviewPickLinesByCode', 'formatSummaryMaterialBatchCodes',
  'buildActiveOrderSummaryPairs', 'summaryPickListMaterialPairs', 'productionMaterialListActualUsageByCode',
  'normalizeProductionMaterialCode', 'parseProductionMaterialListQuantity'
]
const body = names.map(name => {
  const declaration = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
  assert.ok(declaration, name)
  return declaration.getText(ast)
}).join('\n')
const js = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const helperJs = ts.transpileModule(fs.readFileSync('src/views/mes/pro/processpool/components/activeOrderMaterialTrace.ts', 'utf8'),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
const helpers = Function('exports', `${helperJs}; return exports`)({})
const decimalJs = ts.transpileModule(fs.readFileSync('src/utils/decimalDisplay.ts', 'utf8'),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
const { displayDecimal } = Function('exports', `${decimalJs}; return exports`)({})
const { businessDisplayText } = require('../helpers/load-chinese-errors.cjs')()
const setup = detail => Function('props', 'computed', 'hasFormalInputMaterialEvidence', 'inputMaterialEvidenceKey', 'displayDecimal', 'businessDisplayText',
  `${js}; return { ${names.join(',')}, detail: props.detail, displayDecimal, businessDisplayText }`)(
  { detail }, computed, helpers.hasFormalInputMaterialEvidence, helpers.inputMaterialEvidenceKey, displayDecimal, businessDisplayText)
const code = 'A001.02.034.201'
const line = { pickListId: '2118566488787140609', billNo: '881SOUT00252219', materialCode: code, materialName: '弹簧', actualQuantity: 3019, lotNumber: 'YG250901' }
const trace = { source: 'ERP_CURRENT', note: 'ERP 当前源单，不是完工快照', lines: [line] }
const order = () => ({ workOrderCode: '881MO085766', inputMaterialUsages: [], reviewPickTrace: trace,
  processes: [{ processName: '精洗', inputMaterials: [{ materialCode: code, materialName: '弹簧', batchCodes: [] }] }] })

test('总表和领料页均标明参考来源，单号、批号与实发量可见，且不增加正式用量', async () => {
  const state = setup(order())
  const summary = panel.match(/<table\b[^>]*data-active-order-summary-material-batches-table[^>]*>[\s\S]*?<\/table>/)[0]
  const tab = panel.match(/<section\b[^>]*data-ncr-pick-trace>[\s\S]*?<\/section>/)[0]
  const app = createSSRApp({ render: compile(summary + tab), setup: () => state })
  app.component('MaterialCodeLink', { props: ['code'], render() { return h('span', this.code) } })
  app.component('ElTable', { props: ['data'], provide() { return { rows: this.data } }, render() { return h('div', this.$slots.default()) } })
  app.component('ElTableColumn', { props: ['prop'], inject: ['rows'], render() {
    return h('span', this.rows.map(row => this.prop ? row[this.prop] : this.$slots.default({ row })))
  } })
  const html = await renderToString(app)
  assert.equal(html.split(businessDisplayText(trace.note)).length, 3)
  assert.equal(state.detail.reviewPickTrace.note, trace.note)
  assert.doesNotMatch(html, /ERP|金蝶/)
  assert.match(html, /原领料单参考：881SOUT00252219：YG250901/)
  assert.match(html, /data-ncr-pick-trace[\s\S]*881MO085766[\s\S]*881SOUT00252219[\s\S]*3019[\s\S]*YG250901/)
  assert.deepEqual(state.pickListDocuments.value, [])
  assert.equal(state.productionMaterialListActualUsageByCode.value.size, 0)
  assert.deepEqual(state.detail.processes[0].inputMaterials[0].batchCodes, [])
})

test('只按完整编码匹配，跨单逐行保留来源，缺批号显示具体原因，切单不残留', () => {
  const detail = reactive(order())
  const state = setup(detail)
  const label = () => state.formatSummaryMaterialBatchCodes(state.pickListMaterials.value[0])
  detail.reviewPickTrace = { ...trace, lines: [line, { ...line, pickListId: '2118566488787140610', billNo: 'B', lotNumber: 'LOT-B' },
    { ...line, pickListId: '2118566488787140610', billNo: 'B', lotNumber: null, missingReason: '明细未记录批号' },
    { ...line, materialCode: code + '0', lotNumber: 'WRONG' }] }
  assert.equal(label(), '原领料单参考：881SOUT00252219：YG250901；B：LOT-B；B：明细未记录批号')
  const material = state.pickListMaterials.value[0]
  assert.equal(state.formatSummaryMaterialBatchCodes({ ...material, sourcePickListNos: [line.billNo] }), '原领料单参考：881SOUT00252219：YG250901')
  assert.equal(state.formatSummaryMaterialBatchCodes({ ...material, sourcePickListIds: [line.pickListId] }), '原领料单参考：881SOUT00252219：YG250901')
  assert.match(state.formatSummaryMaterialBatchCodes({ ...material, sourcePickListIds: [line.pickListId], sourcePickListNos: ['B'] }), /未匹配/)
  detail.reviewPickTrace = { ...trace, lines: [] }
  assert.match(label(), /未匹配本工单/)
  detail.reviewPickTrace = { source: 'UNAVAILABLE', note: '无查询权限', lines: [] }
  assert.match(label(), /原因见表头/)
  delete detail.reviewPickTrace
  assert.deepEqual(state.pickListMaterials.value, [])
})

test('冻结批号不被当前 ERP 数据改写，未完工的冻结绑定不标为 ERP', () => {
  const detail = order()
  const state = setup(detail)
  const material = state.pickListMaterials.value[0]
  assert.equal(state.formatSummaryMaterialBatchCodes({ ...material, batchCodes: ['FROZEN'] }), 'FROZEN')
  const bound = setup({ ...detail, reviewPickTrace: { source: 'BOUND', lines: [{ ...line, lotNumber: 'OLD' }] } })
  assert.equal(bound.formatSummaryMaterialBatchCodes(material), '881SOUT00252219：OLD')
})
