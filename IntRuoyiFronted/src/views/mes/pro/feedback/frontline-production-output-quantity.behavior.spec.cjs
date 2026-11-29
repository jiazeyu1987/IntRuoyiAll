const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['assertProductionWholeQuantity', 'updateProductionOutputQuantity',
  'adjustProductionOutputQuantity', 'assertProductionSubmissionReady']
const declarations = names.map(name => {
  const node = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(value => value.name.getText(ast) === name))
  assert.ok(node, `actual page function ${name}`)
  return node.getText(ast)
})
const code = ts.transpileModule(declarations.join('\n') + `\nreturn {${names.join(',')}}`,
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
function page(materials = []) {
  const draft = { outputQuantity: undefined }
  const functions = new Function('productionDraft', 'persistActiveProductionMaterialDraft',
    'buildProductionMaterialDetailsPayload', 'configuredProductionMaterials',
    'findMissingProductionDeviceParameters', code)(draft, () => {}, () => materials,
    { value: materials }, () => [])
  return { draft, ...functions }
}
test('decimal input remains visible and cannot be silently submitted as an integer', () => {
  const view = page()
  view.updateProductionOutputQuantity({ target: { value: '432.6' } })
  assert.equal(view.draft.outputQuantity, 432.6)
  assert.throws(() => view.assertProductionSubmissionReady(), /必须为正整数.*不会自动取整/)
  view.adjustProductionOutputQuantity(1)
  assert.equal(view.draft.outputQuantity, 433.6)
  assert.throws(() => view.assertProductionSubmissionReady(), /必须为正整数/)
})
test('material switching cannot hide a decimal in an inactive output draft', () => {
  const view = page([{ materialName: '输出物料', outputQuantity: 432.6 }])
  view.draft.outputQuantity = 612
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为正整数/)
})
test('integer quantities pass unchanged, while missing and unsafe numbers fail', () => {
  const view = page()
  for (const value of [1, 420, 432, 612, 772]) {
    view.updateProductionOutputQuantity({ target: { value: String(value) } })
    assert.equal(view.draft.outputQuantity, value)
    assert.deepEqual(view.assertProductionSubmissionReady(), [])
  }
  for (const value of [0, -1, NaN, Infinity, undefined, Number.MAX_SAFE_INTEGER + 1]) {
    assert.throws(() => view.assertProductionWholeQuantity(value, '完成数量'), /必须为正整数/)
  }
  view.updateProductionOutputQuantity({ target: { value: '' } })
  assert.equal(view.draft.outputQuantity, undefined)
  assert.throws(() => view.assertProductionSubmissionReady(), /请填写完成数量/)
  view.adjustProductionOutputQuantity(1)
  assert.equal(view.draft.outputQuantity, 1)
})
