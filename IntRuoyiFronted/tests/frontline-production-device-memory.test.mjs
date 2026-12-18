import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { compile } from 'vue'

const panel = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = new Set([
  'cloneProductionDeviceParameters', 'replaceReactiveRecord',
  'buildProductionMaterialDeviceMemoryKey', 'buildProductionMaterialDeviceMemoryStorageKey',
  'buildProductionProcessDeviceMemoryKey', 'restoreProductionDeviceDraft',
  'parseProductionMaterialDeviceMemory', 'loadProductionMaterialDeviceMemory',
  'saveProductionMaterialDeviceMemory', 'createProductionMaterialDraftState',
  'persistActiveProductionMaterialDraft', 'restoreProductionMaterialDraft',
  'clearProductionMaterialDrafts', 'syncProductionMaterialDrafts', 'resetProductionMaterialDrafts',
  'formatProductionMaterialName', 'formatProductionSubmittedQuantity', 'productionOutputSubmittedQuantity',
  'productionMaterialOutputQuantity', 'updateProductionOutputQuantity', 'adjustProductionOutputQuantity', 'assertProductionWholeQuantity',
  'resolveProductionProgressQuantity', 'tryResolveProductionProgressQuantity',
  'buildProductionMaterialDetailsPayload', 'buildProductionLossDetailsFromDraft',
  'buildProductionSelectedDevicesFromKeys', 'buildProductionSelectedDeviceFromDevice',
  'switchProductionMaterial', 'rememberProductionMaterialDeviceDrafts', 'resetProductionSubmissionDraft',
  'syncProductionDeviceParameterDraft', 'ensureProductionDefaultDeviceSelection',
  'resetProductionDeviceParameterDraft', 'resetProductionDeviceMeteringValidityDraft'
])
const declarations = ast.statements.filter(statement =>
  ts.isFunctionDeclaration(statement) ? names.has(statement.name?.text) :
    ts.isVariableStatement(statement) && statement.declarationList.declarations.some(value => names.has(value.name.getText(ast))))
assert.equal(declarations.length, names.size)
const code = ts.transpileModule(declarations.map(value => value.getText(ast)).join('\n') +
  `\nObject.assign(globalThis, { ${[...names].join(', ')} })`,
{ compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
const ref = value => ({ value })
const plain = value => JSON.parse(JSON.stringify(value))

function harness(storage = new Map(), materials = [{ key: '101' }, { key: '102' }]) {
  const r = {
    productionMaterialDrafts: {}, productionMaterialLastDeviceDrafts: {},
    PRODUCTION_MATERIAL_DEVICE_MEMORY_STORAGE_PREFIX: 'mes.frontline.production-device-memory.v1',
    userStore: { getUser: { id: 7 } },
    localStorage: { getItem: key => storage.get(key), setItem: (key, value) => storage.set(key, value) },
    deviceState: { selectedActiveOrder: { routeVersionId: 10, productId: 50 }, selectedProcess: { routeProcessId: 20, processId: 30 }, runtimeConfig: {} },
    isPqcMode: ref(false),
    isFrontlineProductionProcess: process => Boolean(process?.routeProcessId),
    configuredProductionMaterials: ref(materials),
    configuredDefectReasons: ref([{ key: 'loss' }]),
    selectedProductionMaterialKey: ref(), selectedProductionDeviceKey: ref(), selectedProductionDeviceKeys: ref([]),
    submittedProductionQuantity: ref(), productionDefectDraft: {}, deviceParameterDraft: {}, deviceMeteringValidityDraft: {},
    visibleDeviceCards: ref(['first', 'second'].map(key => ({ key, parameters: [{ parameterCode: 'temperature', defaultValue: 25 }] }))),
    getProductionSubmittableParameters: device => device.parameters,
    isTextStandardParameter: () => false, isSelectParameter: () => false, isBooleanParameter: () => false,
    normalizeProductionParameter: (_parameter, value) => value,
    syncProductionDeviceMeteringValidityDraft(devices) {
      for (const device of devices) this.deviceMeteringValidityDraft[device.key] ??= true
    },
    resetProductionClearanceConfirmations() {}, createFrontlineDefaultValues: () => ({}),
    createProductionSubmitDraftKey: () => 'next', context: { templateCode: 'production' },
    draft: { fieldValues: {} }, payloadPreview: ref(), productionSubmitDraftKey: ref()
  }
  // These helpers are invoked as plain functions by the production script.
  r.syncProductionDeviceMeteringValidityDraft = r.syncProductionDeviceMeteringValidityDraft.bind(r)
  runInNewContext(code, r)
  r.resetProductionMaterialDrafts()
  return r
}

function enter(r, temperature) {
  r.selectedProductionDeviceKey.value = 'second'
  r.selectedProductionDeviceKeys.value = ['second']
  r.deviceParameterDraft.second = { temperature, enabled: false, mode: '低温' }
  const key = r.selectedProductionMaterialKey.value
  if (key) r.updateProductionOutputQuantity(key, { target: { value: '12', valueAsNumber: 12 } })
  else r.submittedProductionQuantity.value = 12
  r.productionDefectDraft.loss = 2
}

test('successful submission retains the selected device and exact values for the next entry, clearing quantities', () => {
  const r = harness()
  enter(r, 0)
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }])
  r.resetProductionSubmissionDraft()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['second'])
  assert.equal(r.selectedProductionDeviceKey.value, 'second')
  assert.deepEqual(plain(r.deviceParameterDraft.second), { temperature: 0, enabled: false, mode: '低温' })
  assert.equal(r.productionMaterialDrafts[101].outputQuantity, undefined)
  assert.equal(r.productionDefectDraft.loss, 0)
})

test('reopening uses the last submitted values and unsaved edits do not replace them', () => {
  const storage = new Map(), r = harness(storage)
  enter(r, 68)
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }])
  r.deviceParameterDraft.second.temperature = 99
  r.resetProductionSubmissionDraft()
  assert.equal(r.deviceParameterDraft.second.temperature, 68)
  const reopened = harness(storage)
  assert.deepEqual(plain(reopened.selectedProductionDeviceKeys.value), ['second'])
  assert.equal(reopened.deviceParameterDraft.second.temperature, 68)
  assert.equal(reopened.productionMaterialDrafts[101].outputQuantity, undefined)
})

test('products and process versions keep separate memories and blank rows do not overwrite a submitted product', () => {
  const storage = new Map(), r = harness(storage)
  enter(r, 60)
  r.switchProductionMaterial('102')
  enter(r, 80)
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }, { materialId: 102 }])
  r.resetProductionSubmissionDraft()
  assert.equal(r.deviceParameterDraft.second.temperature, 60)
  enter(r, 65)
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }])
  r.resetProductionSubmissionDraft()
  r.switchProductionMaterial('102')
  assert.equal(r.deviceParameterDraft.second.temperature, 80)
  r.deviceState.selectedActiveOrder.routeVersionId = 11
  r.resetProductionMaterialDrafts()
  assert.equal(r.deviceParameterDraft.second.temperature, 25)
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['first'])
})

test('processes without output material rows remember the product device and parameters after reset and reopening', () => {
  const storage = new Map(), r = harness(storage, [])
  enter(r, 72)
  r.rememberProductionMaterialDeviceDrafts([])
  // A successful submission refreshes the process before clearing the form.
  r.resetProductionMaterialDrafts()
  r.resetProductionSubmissionDraft()
  assert.equal(r.selectedProductionDeviceKey.value, 'second')
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['second'])
  assert.equal(r.deviceParameterDraft.second.temperature, 72)
  assert.equal(r.submittedProductionQuantity.value, undefined)
  const reopened = harness(storage, [])
  assert.equal(reopened.deviceParameterDraft.second.temperature, 72)
  reopened.deviceState.selectedActiveOrder.productId = 51
  reopened.resetProductionMaterialDrafts()
  assert.deepEqual(plain(reopened.selectedProductionDeviceKeys.value), ['first'])
  assert.equal(reopened.deviceParameterDraft.second.temperature, 25)
})

test('formal success saves device memory before refreshing the selected process or resetting drafts', () => {
  const handler = source.slice(source.indexOf('const handleProductionFormalSubmit = async'), source.indexOf('const assertPqcSignatureAndQuantityReady ='))
  const receipt = handler.indexOf("submitResult.submissionStatus !== 'SUBMITTED'")
  const remember = handler.indexOf('rememberProductionMaterialDeviceDrafts(materialDetails)')
  const refresh = handler.indexOf('await refreshProductionSelectedProcessSubmittedQuantity')
  const reset = handler.indexOf('resetProductionSubmissionDraft()')
  assert.ok(receipt >= 0 && remember > receipt && refresh > remember && reset > remember)
})

test('string Long product IDs load without blocking and preserve distinct product memories beyond JS integer precision', () => {
  const storage = new Map(), r = harness(storage, [])
  r.deviceState.selectedActiveOrder.productId = '2050000000000000001'
  assert.doesNotThrow(() => r.resetProductionMaterialDrafts())
  enter(r, 73)
  r.rememberProductionMaterialDeviceDrafts([])
  r.resetProductionSubmissionDraft()
  assert.equal(r.selectedProductionDeviceKey.value, 'second')
  assert.equal(r.deviceParameterDraft.second.temperature, 73)
  assert.ok([...storage.keys()].some(key => key.endsWith('product:2050000000000000001')))
  r.deviceState.selectedActiveOrder.productId = '2050000000000000002'
  r.resetProductionMaterialDrafts()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['first'])
  assert.equal(r.deviceParameterDraft.second.temperature, 25)
  r.deviceState.selectedActiveOrder.productId = '2050000000000000001'
  r.resetProductionMaterialDrafts()
  assert.equal(r.deviceParameterDraft.second.temperature, 73)
})

test('missing or malformed product identities still report an explicit error', () => {
  const r = harness(new Map(), [])
  for (const productId of [undefined, null, '', 0, -1, NaN, 'invalid']) {
    r.deviceState.selectedActiveOrder.productId = productId
    assert.throws(() => r.resetProductionMaterialDrafts(), /设备参数记忆缺少当前订单的产品身份/)
  }
})


test('six output rows accept independent quantities, including zero, and keep losses with the right material', () => {
  const materials = Array.from({ length: 6 }, (_, i) => ({
    key: String(i + 1), materialId: i + 1, materialName: `物料${i + 1}`, quantityFactor: 2, plannedQuantity: 100
  }))
  const r = harness(new Map(), materials)
  r.visibleDeviceCards.value = []
  r.resetProductionMaterialDrafts()
  r.deviceState.selectedProcess.outputSubmittedQuantities = Object.fromEntries(materials.map(m => [m.key, 0]))
  const start = panel.indexOf('<div v-else class="frontline-production-material-list"')
  const end = panel.indexOf('</section>', start)
  assert.ok(start >= 0 && end > start)
  assert.doesNotMatch(panel.slice(start, end), /frontline-production-material-rules|折算规则|当前物料/)
  const render = compile(panel.slice(start, end).replace('<div v-else', '<div'))
  const list = () => render({ ...r, configuredProductionMaterials: materials, payloadLoading: false,
    selectedProductionMaterialKey: r.selectedProductionMaterialKey.value }, [])
  const [heading, body] = list().children
  assert.deepEqual(heading.children.map(cell => cell.children), ['物料名称', '累计 / 目标', '系数', '本次报工（件）'])
  assert.deepEqual(body.children[0].children[0].children.map(cell => cell.children), ['物料1', '0 / 100', '2'])
  const rows = () => list().children[1].children
  const controls = row => row.children[1].children
  const initial = rows()
  assert.equal(initial.length, 6)
  assert.equal(new Set(initial.map(row => controls(row)[1].props.id)).size, 6)
  const values = [0, 10, 20, 30, 40, 51]
  for (const [i, row] of initial.entries()) {
    const input = controls(row)[1]
    assert.equal(input.type, 'input')
    assert.equal(input.props.type, 'number')
    assert.equal(input.props.value, '')
    assert.equal(input.props.placeholder, '0')
    row.props.onFocusin()
    input.props.onInput({ target: { value: String(values[i]), valueAsNumber: values[i] } })
    r.productionDefectDraft.loss = i
  }
  assert.deepEqual(rows().map(row => controls(row)[1].props.value), values)
  controls(rows()[1])[2].props.onClick()
  controls(rows()[0])[0].props.onClick()
  const details = r.buildProductionMaterialDetailsPayload()
  assert.deepEqual(plain(details.map(d => d.outputQuantity)), [0, 11, 20, 30, 40, 51])
  assert.deepEqual(plain(details.map(d => d.lossQuantity)), [0, 1, 2, 3, 4, 5])
  assert.equal(r.tryResolveProductionProgressQuantity(details), 25)
  controls(rows()[5])[1].props.onInput({ target: { value: '', validity: { badInput: false } } })
  const cleared = r.buildProductionMaterialDetailsPayload()
  assert.equal(cleared[5].outputQuantity, 0)
  assert.equal(cleared[5].lossQuantity, 5)
  assert.equal(r.tryResolveProductionProgressQuantity(cleared), 20)
  r.resetProductionSubmissionDraft()
  assert.ok(rows().every(row => controls(row)[1].props.value === ''))
})
