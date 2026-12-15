const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['assertProductionWholeQuantity', 'updateProductionOutputQuantity',
  'adjustProductionOutputQuantity', 'assertProductionSubmissionReady', 'resolveProductionProgressQuantity']
const declarations = names.map(name => {
  const node = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(value => value.name.getText(ast) === name))
  assert.ok(node, `actual page function ${name}`)
  return node.getText(ast)
})
const code = ts.transpileModule(declarations.join('\n') + `\nreturn {${names.join(',')}}`,
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
function page(materials = [], productionQuantity = 100) {
  materials.forEach((material, index) => {
    material.materialId ??= index + 1
    material.quantityFactor ??= 1
  })
  const draft = { outputQuantity: undefined }
  const submittedProductionQuantity = { value: productionQuantity }
  const functions = new Function('submittedProductionQuantity', 'productionDraft', 'persistActiveProductionMaterialDraft',
    'buildProductionMaterialDetailsPayload', 'configuredProductionMaterials',
    'findMissingProductionDeviceParameters', code)(submittedProductionQuantity, draft, () => {}, () => materials.filter(material => material.outputQuantity !== undefined),
    { value: materials }, () => [])
  return { draft, submittedProductionQuantity, ...functions }
}

test('decimal input remains visible and cannot be silently submitted as an integer', () => {
  const materials = [{ materialName: '输出物料', outputQuantity: undefined }]
  const view = page(materials)
  view.updateProductionOutputQuantity({ target: { value: '432.6' } })
  assert.equal(view.draft.outputQuantity, 432.6)
  materials[0].outputQuantity = view.draft.outputQuantity
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为非负整数.*不会自动取整/)
  view.adjustProductionOutputQuantity(1)
  assert.equal(view.draft.outputQuantity, 433.6)
  materials[0].outputQuantity = view.draft.outputQuantity
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为非负整数/)
})

test('every configured output material is required; zero is a valid entered quantity', () => {
  const materials = [
    { materialId: 1, materialName: '弹簧', quantityFactor: 2, outputQuantity: 1000 },
    { materialId: 2, materialName: '螺杆', quantityFactor: 1, outputQuantity: 400 }
  ]
  const view = page(materials, undefined)
  assert.equal(view.resolveProductionProgressQuantity(materials), 500)
  assert.deepEqual(view.assertProductionSubmissionReady(), materials)

  materials[1].outputQuantity = undefined
  assert.throws(() => view.assertProductionSubmissionReady(), /请填写全部输出物料的完成数量/)
  materials[0].outputQuantity = 0
  materials[1].outputQuantity = 0
  assert.equal(view.resolveProductionProgressQuantity(materials), 0)
  assert.deepEqual(view.assertProductionSubmissionReady(), materials)
})

test('material progress is the floored maximum and does not use manual process quantity', () => {
  const materials = [
    { materialId: 1, materialName: '弹簧', quantityFactor: 2, outputQuantity: 1001 },
    { materialId: 2, materialName: '螺杆', quantityFactor: 1, outputQuantity: 499 }
  ]
  const view = page(materials, 99999)
  assert.equal(view.resolveProductionProgressQuantity(materials), 500)
  materials[0].quantityFactor = 0
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料系数必须大于 0/)
  materials[0].quantityFactor = 2
  materials[0].outputQuantity = Number.MAX_SAFE_INTEGER + 1
  assert.throws(() => view.assertProductionSubmissionReady(), /非负整数/)
  materials[0].outputQuantity = 0
  materials[1].outputQuantity = -1
  assert.throws(() => view.assertProductionSubmissionReady(), /非负整数/)
  materials[1].outputQuantity = 0
  assert.deepEqual(view.assertProductionSubmissionReady(), materials)
})

test('decimal coefficients use exact integer division at a whole-number boundary', () => {
  const materials = [
    { materialId: 1, materialName: '物料', quantityFactor: 0.2, outputQuantity: 6 },
    { materialId: 2, materialName: '未产出物料', quantityFactor: 1, outputQuantity: 0 }
  ]
  const view = page(materials)
  assert.equal(view.resolveProductionProgressQuantity(materials), 30)
})

test('a process without configured output materials uses one positive process quantity', () => {
  const view = page([], 12)
  assert.equal(view.resolveProductionProgressQuantity([]), 12)
  assert.deepEqual(view.assertProductionSubmissionReady(), [])
})
