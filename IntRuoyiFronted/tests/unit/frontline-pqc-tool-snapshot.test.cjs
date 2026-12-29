const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

function loadMethods(relativePath, names, bindings) {
  const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro', relativePath), 'utf8')
  const ast = ts.createSourceFile('panel.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const statements = ast.statements.filter(statement => ts.isFunctionDeclaration(statement)
    ? names.includes(statement.name.text)
    : ts.isVariableStatement(statement) && statement.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') + `\nreturn {${names}}`,
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(bindings), code)(...Object.values(bindings))
}

function harness(inspectionTool) {
  const item = { key: 'VISUAL', itemName: '外观', label: '外观', inspectionTool, equipmentOptions: [] }
  const task = { inspectionItems: [item] }
  const selection = {}
  const methods = loadMethods('feedback/FrontlineFixedTemplatePanel.vue', [
    'hasPqcEquipmentOptions', 'assertPqcItemEquipmentSelection', 'requirePqcItemSelection',
    'buildPqcItemResultsPayload', 'buildPqcItemDetailsPayload', 'getPqcUnconfiguredEquipmentLabel'
  ], { getPqcItemSelection: () => selection, mapPqcInspectionItem: item => item,
    getPqcExactPieceValuesForTask: () => ['合格', '不合格'] })
  return { item, task, selection, ...methods }
}

test('displayed formal tool is identical in signing details, submitted results and history', () => {
  const history = loadMethods('processpool/components/ActiveOrderSubmissionDetailPanel.vue',
    ['formatActiveOrderPqcEquipmentSummary'], { normalizeActiveOrderPqcText: value => String(value ?? '').trim() })
  for (const tool of ['目测', '手感', '目测、手感']) {
    const h = harness(tool)
    const shown = h.getPqcUnconfiguredEquipmentLabel({ item: h.item, taskOption: h.task })
    const signingDetails = h.buildPqcItemDetailsPayload(h.task)
    const results = h.buildPqcItemResultsPayload(h.task)
    assert.equal(shown, tool)
    assert.equal(signingDetails[0].selectedEquipmentNumber, shown)
    assert.equal(results[0].selectedEquipmentNumber, shown)
    assert.equal(results[0].selectedEquipmentId, undefined)
    assert.equal(history.formatActiveOrderPqcEquipmentSummary(JSON.parse(JSON.stringify(signingDetails))), shown)
  }
})

test('old returned forms preserve their original tool snapshot including an empty record', () => {
  for (const number of [undefined, '目测']) {
    const h = harness('手感')
    h.task.returnedSubmission = { pqc: { items: [{ itemCode: 'VISUAL', selectedEquipmentNumber: number }] } }
    h.selection.selectedEquipmentNumber = number
    assert.equal(h.getPqcUnconfiguredEquipmentLabel({ item: h.item, taskOption: h.task }), number || '未记录')
    assert.equal(h.buildPqcItemResultsPayload(h.task)[0].selectedEquipmentNumber, number)
    assert.equal(h.buildPqcItemDetailsPayload(h.task)[0].selectedEquipmentNumber, number)
  }
})

test('an unconfigured row cannot submit an invented selected device', () => {
  const h = harness('手感')
  h.selection.selectedEquipmentNumber = '目测'
  assert.throws(() => h.buildPqcItemResultsPayload(h.task), /未配置检验设备/)
})
