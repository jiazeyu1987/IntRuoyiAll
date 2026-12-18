const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['reportAnyOutput', 'isOtherOutputSelected', 'assertProductionWholeQuantity', 'updateProductionOutputQuantity',
  'productionMaterialOutputQuantity', 'buildProductionMaterialDetailsPayload',
  'tryResolveProductionProgressQuantity', 'displayedProductionProgressQuantity',
  'adjustProductionOutputQuantity', 'assertProductionSubmissionReady', 'resolveProductionProgressQuantity']
const declarations = names.map(name => {
  const node = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(value => value.name.getText(ast) === name))
  assert.ok(node, `actual page function ${name}`)
  return node.getText(ast)
})
const code = ts.transpileModule(declarations.join('\n') + `\nreturn {${names.join(',')}}`,
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
function page(materials = [], productionQuantity = 100, reportAnyOutput = false) {
  materials.forEach((material, index) => {
    material.materialId ??= index + 1
    material.key = String(material.materialId)
    material.quantityFactor ??= 1
    material.selectedDeviceKeys = []
  })
  const deps = {
    deviceState: { selectedProcess: { reportAnyOutput } },
    isFrontlineProductionProcess: () => true,
    configuredProductionMaterials: { value: materials },
    submittedProductionQuantity: { value: productionQuantity },
    productionMaterialDrafts: Object.fromEntries(materials.map(m => [m.key, m])),
    computed: getter => ({ get value() { return getter() } }),
    persistActiveProductionMaterialDraft() {}, switchProductionMaterial() {},
    buildProductionLossDetailsFromDraft: () => [], buildProductionSelectedDevicesFromKeys: () => [],
    findMissingProductionDeviceParameters: () => []
  }
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}

test('decimal input remains visible and cannot be silently submitted as an integer', () => {
  const materials = [{ materialName: '输出物料' }]
  const view = page(materials)
  view.updateProductionOutputQuantity('1', { target: { value: '432.6', valueAsNumber: 432.6 } })
  assert.equal(materials[0].outputQuantity, 432.6)
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为非负整数.*不会自动取整/)
  view.adjustProductionOutputQuantity('1', 1)
  assert.equal(materials[0].outputQuantity, 433.6)
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为非负整数/)
  view.updateProductionOutputQuantity('1', { target: { value: '', validity: { badInput: true }, valueAsNumber: NaN } })
  assert.throws(() => view.assertProductionSubmissionReady(), /输出物料完成数量必须为非负整数/)
})

test('five entries and one untouched material show progress and submit all six quantities', () => {
  const materials = ['胶塞', '套筒', '芯杆', '螺盖', '手柄A', '齿条'].map(materialName => ({ materialName }))
  const view = page(materials)
  assert.equal(view.displayedProductionProgressQuantity.value, 0)
  for (const material of materials.slice(0, 5)) {
    view.updateProductionOutputQuantity(material.key, { target: { value: '12', valueAsNumber: 12 } })
  }
  assert.equal(view.displayedProductionProgressQuantity.value, 12)
  const details = view.assertProductionSubmissionReady()
  assert.deepEqual(details.map(d => d.outputQuantity), [12, 12, 12, 12, 12, 0])
  assert.equal(details[5].materialName, '齿条')
  view.updateProductionOutputQuantity('2', { target: { value: '', validity: { badInput: false } } })
  assert.deepEqual(view.assertProductionSubmissionReady().map(d => d.outputQuantity), [12, 0, 12, 12, 12, 0])
  assert.throws(() => view.resolveProductionProgressQuantity(details.slice(0, 5)), /缺少输出物料明细：齿条/)
})

test('报工任选一种：只填一个压力表即可提交，清空后才能切换，不能同时填两个', () => {
  const gauges = [{ materialName: '压力表 106' }, { materialName: '压力表 107' }]
  const view = page(gauges, 1220, true)
  assert.throws(() => view.assertProductionSubmissionReady(), /请填写一种物料/)
  gauges[0].outputQuantity = 1220
  assert.equal(view.isOtherOutputSelected('1'), false)
  assert.equal(view.isOtherOutputSelected('2'), true)
  assert.deepEqual(view.assertProductionSubmissionReady().map(d => d.outputQuantity), [1220, 0])
  gauges[1].outputQuantity = 1220
  assert.equal(view.isOtherOutputSelected('1'), false)
  assert.equal(view.isOtherOutputSelected('2'), false)
  assert.throws(() => view.assertProductionSubmissionReady(), /请填写一种物料/)
  gauges[0].outputQuantity = undefined
  assert.equal(view.isOtherOutputSelected('2'), false)
  assert.deepEqual(view.assertProductionSubmissionReady().map(d => d.outputQuantity), [0, 1220])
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
  assert.deepEqual(view.assertProductionSubmissionReady().map(d => d.outputQuantity), [0, 0])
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
