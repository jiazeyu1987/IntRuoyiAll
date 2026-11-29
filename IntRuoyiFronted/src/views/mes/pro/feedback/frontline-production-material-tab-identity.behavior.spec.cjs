const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const declarations = ['formatProductionSubmittedQuantity', 'productionOutputSubmittedQuantity',
  'formatProductionMaterialTabLabel'].map(name => {
  const declaration = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(value => value.name.getText(ast) === name))
  assert.ok(declaration, `exercise the actual production page function ${name}`)
  return declaration.getText(ast)
})
const code = ts.transpileModule(declarations.join('\n') + '\nreturn formatProductionMaterialTabLabel',
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
const material = (key, materialCode, materialName = '压力表') => ({ key, materialId: key, materialCode, materialName })
function formatter(materials, quantities = {}, targetQuantity = 400) {
  return new Function('deviceState', 'isFrontlineProductionProcess', 'configuredProductionMaterials', code)(
    { selectedProcess: { routeProcessId: 21, targetQuantity,
      outputSubmittedQuantities: Object.fromEntries(materials.map(value =>
        [String(value.materialId), quantities[value.key] ?? 0])) } },
    process => 'routeProcessId' in process, { value: materials })
}
test('unique material labels show formal cumulative submission and target quantities', () => {
  const value = material('one', 'A001')
  assert.equal(formatter([value])(value), '压力表 0/400')
  assert.equal(formatter([value], { one: 10 })(value), '压力表 10/400')
})
test('same-name outputs remain distinguishable before and after entering quantities', () => {
  const one = material('one', 'A001.02.033.106'), two = material('two', 'A001.02.033.107')
  const empty = formatter([one, two])
  assert.equal(empty(one), '压力表 / A001.02.033.106 0/400')
  assert.equal(empty(two), '压力表 / A001.02.033.107 0/400')
  const filled = formatter([one, two], { one: 10, two: 8 })
  assert.equal(filled(one), '压力表 / A001.02.033.106 10/400')
  assert.equal(filled(two), '压力表 / A001.02.033.107 8/400')
  assert.match(panel, /:aria-label="formatProductionMaterialTabLabel\(material\)"/)
  assert.match(panel, /data-production-output-submitted-quantity>\{\{ formatProductionMaterialTabLabel\(material\) \}\}/)
})
test('formal cumulative quantity and target must be valid instead of displaying guessed totals', () => {
  const one = material('one', 'A001')
  assert.throws(() => formatter([one], { one: NaN })(one), /已提交数量无效/)
  assert.throws(() => formatter([one], {}, 0)(one), /工序所需总数无效/)
})
test('an ambiguous output without its formal code is rejected instead of sharing a label', () => {
  const two = material('two', 'A002')
  for (const code of ['', '  ', undefined, null]) {
    const one = material('one', code)
    assert.throws(() => formatter([one, two])(one), /同名输出物料缺少正式物料编码/)
  }
})
test('only current output candidates determine ambiguity and formatting does not mutate identity or quantities', () => {
  const one = material('one', 'A001'), two = material('two', 'A002')
  const quantities = { one: 20, two: 30 }
  const before = JSON.stringify({ one, two, quantities })
  assert.equal(formatter([one], quantities)(one), '压力表 20/400')
  assert.equal(formatter([one, two], quantities)(one), '压力表 / A001 20/400')
  assert.equal(formatter([one, two], quantities)(two), '压力表 / A002 30/400')
  assert.equal(JSON.stringify({ one, two, quantities }), before)
})
