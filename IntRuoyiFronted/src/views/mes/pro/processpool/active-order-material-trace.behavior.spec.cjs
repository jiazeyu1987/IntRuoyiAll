const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { computed } = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const panel = fs.readFileSync(path.join(__dirname, 'components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const { descriptor } = parse(panel)
const transpile = text => ts.transpileModule(text, {
  compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
}).outputText
const helpers = new Function('exports', transpile(fs.readFileSync(
  path.join(__dirname, 'components/activeOrderMaterialTrace.ts'), 'utf8')) + '\nreturn exports')({})
const script = descriptor.scriptSetup.content
const summaryBlock = script.slice(script.indexOf('const pickListMaterials ='), script.indexOf('const pickListDocuments ='))
const summary = (sources, detail = {}) => new Function('computed', 'inputMaterialSources', 'hasFormalInputMaterialEvidence', 'props',
  'inputMaterialEvidenceKey', transpile(summaryBlock) + '\nreturn pickListMaterials.value')(
  computed, { value: sources }, helpers.hasFormalInputMaterialEvidence, { detail }, helpers.inputMaterialEvidenceKey)
const formal = overrides => ({
  materialCode: 'A001.02.033.106', materialName: '压力表', batchCodes: ['LOT-30'],
  sourcePickListIds: [21], sourcePickListNos: ['LL-21'], sourcePickListItemIds: [31],
  actualQuantity: 10, ...overrides
})

test('总表只列有正式领料身份的材料，路线空行和同名不同编码均不补批号', () => {
  const issued = formal()
  const template = { ...issued, batchCodes: [], sourcePickListIds: [], sourcePickListNos: [],
    sourcePickListItemIds: [], actualQuantity: undefined }
  const otherCode = { ...template, materialCode: 'A001.02.033.107' }
  const rows = summary([
    { scopeName: '订单级领料', materials: [issued] },
    { scopeName: '清洁', materials: [template, otherCode] }
  ])
  assert.equal(rows.length, 1)
  assert.deepEqual(rows[0].batchCodes, ['LOT-30'])
  assert.equal(rows[0].materialCode, issued.materialCode)
  assert.deepEqual(template.batchCodes, [])
  assert.deepEqual(otherCode.batchCodes, [])
})

test('同一领料明细跨工序出现只展示一次，差异数量不生成重复行也不相加', () => {
  const issued = formal()
  const rows = summary([
    { scopeName: '订单级领料', materials: [issued] },
    { scopeName: '清洁', materials: [formal({ actualQuantity: 20, materialName: '压力表30atm' })] },
    { scopeName: '组装', materials: [formal()] }
  ])
  assert.equal(rows.length, 1)
  assert.equal(rows[0].actualQuantity, 10)
  assert.deepEqual(rows[0].sourceProcessNames, ['订单级领料', '清洁', '组装'])
})

test('同编码不同领料明细保留各自批号及来源，不按名称去重', () => {
  const rows = summary([{ scopeName: '订单级领料', materials: [formal(), formal({
    batchCodes: ['LOT-B'], sourcePickListIds: [22], sourcePickListNos: ['LL-22'], sourcePickListItemIds: [32]
  })] }])
  assert.equal(rows.length, 2)
  assert.deepEqual(rows.map(row => row.batchCodes), [['LOT-30'], ['LOT-B']])
})

test('评审参考批号保留独立来源标识，同编码已有正式证据时不再追加空模板行', () => {
  const template = { materialCode: 'A001.02.033.106', materialName: '压力表', batchCodes: [] }
  assert.equal(summary([{ scopeName: '清洁', materials: [template] }], { reviewPickTrace: { source: 'ERP_CURRENT' } }).length, 1)
  const rows = summary([
    { scopeName: '订单级领料', materials: [formal()] },
    { scopeName: '清洁', materials: [template] }
  ], { reviewPickTrace: { source: 'ERP_CURRENT' } })
  assert.equal(rows.length, 1)
  assert.deepEqual(rows[0].batchCodes, ['LOT-30'])
})

test('正式领料与路线配置产出同时保留，未匹配项显示真实原因', () => {
  assert.equal(helpers.formatInputMaterialSource(formal({ routeOutputProcessNames: ['粗洗'] })),
    '本订单正式领料（同编码关联）。路线配置产出工序 粗洗')
  const input = { sourcePickListItemIds: [], routeOutputProcessNames: ['组装Ⅰ'] }
  assert.equal(helpers.formatInputMaterialSource(input), '路线配置产出工序 组装Ⅰ')
  assert.equal(helpers.formatInputMaterialSource({ sourcePickListItemIds: [], sourceMatchWarning: '编码未匹配' }),
    '编码未匹配')
  assert.equal(helpers.formatInputMaterialSource({ sourcePickListItemIds: [] }),
    '路线输入配置，尚未关联正式领料明细')
})

test('两个工序明细入口均展示来源与实发口径，历史缺失输出不虚构物料', () => {
  assert.equal((descriptor.template.content.match(/formatInputMaterialSource\(row\)/g) || []).length, 2)
  assert.equal((descriptor.template.content.match(/领料数量不代表本工序实际消耗/g) || []).length, 2)
  assert.equal((descriptor.template.content.match(/empty-text="本次提交未记录输出物料"/g) || []).length, 2)
  const result = compileTemplate({ id: 'material-trace', source: descriptor.template.content, filename: 'ActiveOrderSubmissionDetailPanel.vue' })
  assert.deepEqual(result.errors, [])
})
