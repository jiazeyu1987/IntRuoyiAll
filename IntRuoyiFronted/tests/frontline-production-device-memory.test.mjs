import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import decimals from './helpers/decimalDisplay.cjs'
import { compile, computed, createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'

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
  'formatProductionMaterialName', 'formatProductionSubmittedQuantity', 'productionOutputSubmittedQuantity', 'productionLastOutputQuantity',
  'directProductionProgress', 'adjustSubmittedProductionQuantity',
  'reportAnyOutput', 'isOtherOutputSelected',
  'productionMaterialOutputQuantity', 'updateProductionOutputQuantity', 'adjustProductionOutputQuantity', 'assertProductionWholeQuantity',
  'resolveProductionProgressQuantity', 'tryResolveProductionProgressQuantity',
  'buildProductionMaterialDetailsPayload', 'buildProductionLossDetailsFromDraft',
  'buildProductionSelectedDevicesFromKeys', 'buildProductionSelectedDeviceFromDevice',
  'switchProductionMaterial', 'rememberProductionMaterialDeviceDrafts', 'resetProductionSubmissionDraft',
  'requireProductionReceipt',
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
  const session = { tenantId: 1, visitTenantId: undefined }
  const r = {
    displayDecimal: decimals.displayDecimal,
    session, getTenantId: () => session.tenantId, getVisitTenantId: () => session.visitTenantId,
    computed, productionMaterialDrafts: {}, productionMaterialLastDeviceDrafts: {},
    PRODUCTION_MATERIAL_DEVICE_MEMORY_STORAGE_PREFIX: 'mes.frontline.production-device-memory.v1',
    userStore: { getUser: { id: 7 } },
    localStorage: { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value) },
    deviceState: { selectedActiveOrder: { routeId: 9, routeVersionId: 10, productId: 50 }, selectedProcess: { routeProcessId: 20, processId: 30 }, runtimeConfig: {} },
    isPqcMode: ref(false),
    isFrontlineProductionProcess: process => Boolean(process?.routeProcessId),
    configuredProductionMaterials: ref(materials),
    configuredDefectReasons: ref([{ key: 'loss' }]),
    productionMaterialScopeConfirmed: ref(false),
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

test('material rows keep separate memories and versions share only submitted selections', () => {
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
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['second'])
  r.switchProductionMaterial('102')
  assert.equal(r.selectedProductionDeviceKey.value, 'second')
  assert.equal(r.deviceParameterDraft.second.temperature, 25)
})

for (const materials of [[{ key: '101' }, { key: '102' }], []]) {
  test(`new version restores devices with fresh parameters and metering status (${materials.length} outputs)`, () => {
    const storage = new Map(), old = harness(storage, materials)
    enter(old, 180)
    old.deviceMeteringValidityDraft.second = false
    old.rememberProductionMaterialDeviceDrafts(materials.length ? [{ materialId: 101 }] : [])
    const selection = [...storage].find(([key]) => key.includes(':selection:'))
    assert.deepEqual(JSON.parse(selection[1]), { selectedDeviceKey: 'second', selectedDeviceKeys: ['second'] })
    const r = harness(storage, materials)
    r.deviceState.selectedActiveOrder.routeVersionId = 11
    // 发布新版会重新生成路线工序关联 ID，工序位置也可能变化（V55 第 6 道 → V56 第 5 道）。
    Object.assign(r.deviceState.selectedProcess, { routeProcessId: 21, sort: 5 })
    r.visibleDeviceCards.value[1].parameters[0].defaultValue = 200
    r.visibleDeviceCards.value.unshift({ key: 'added', parameters: [] })
    r.resetProductionSubmissionDraft()
    assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['second'])
    assert.equal(r.selectedProductionDeviceKey.value, 'second')
    assert.deepEqual(plain(r.deviceParameterDraft.second), { temperature: 200 })
    assert.equal(r.deviceMeteringValidityDraft.second, true)
    assert.equal(r.productionDefectDraft.loss, 0)
    if (materials.length) {
      r.switchProductionMaterial('102')
      assert.equal(r.selectedProductionDeviceKey.value, 'added')
      r.switchProductionMaterial('101')
    }
    r.selectedProductionDeviceKeys.value = ['added']
    r.selectedProductionDeviceKey.value = 'added'
    r.rememberProductionMaterialDeviceDrafts(materials.length ? [{ materialId: 101 }] : [])
    r.deviceState.selectedActiveOrder.routeVersionId = 12
    r.deviceState.selectedProcess.routeProcessId = 22
    r.resetProductionMaterialDrafts()
    assert.equal(r.selectedProductionDeviceKey.value, 'added')
    r.deviceState.selectedActiveOrder.routeVersionId = 10
    r.deviceState.selectedProcess.routeProcessId = 20
    r.resetProductionMaterialDrafts()
    assert.equal(r.selectedProductionDeviceKey.value, 'second')
    assert.equal(r.deviceParameterDraft.second.temperature, 180)
  })
}

test('different route, process, account or product never shares selection', () => {
  const r = harness(new Map(), [])
  enter(r, 180)
  r.rememberProductionMaterialDeviceDrafts([])
  const { selectedActiveOrder: order, selectedProcess: process } = r.deviceState
  order.routeVersionId = 11
  for (const [obj, key] of [[order, 'routeId'], [process, 'processId'],
    [order, 'productId'], [r.userStore.getUser, 'id']]) {
    const original = obj[key]
    obj[key] = 999
    r.resetProductionMaterialDrafts()
    assert.equal(r.selectedProductionDeviceKey.value, 'first', key)
    obj[key] = original
  }
  order.routeVersionId = 10
  r.userStore.getUser.id = 999
  r.resetProductionMaterialDrafts()
  assert.equal(r.selectedProductionDeviceKey.value, 'first')
  assert.equal(r.deviceParameterDraft.second.temperature, 25)
})

test('new version drops removed devices and respects newly single-select groups', () => {
  const r = harness()
  enter(r, 180)
  r.selectedProductionDeviceKeys.value = ['first', 'second', 'third']
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }])
  r.deviceState.selectedActiveOrder.routeVersionId = 11
  r.resetProductionMaterialDrafts()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['first', 'second'])
  for (const device of r.visibleDeviceCards.value) Object.assign(device, { selectionMode: 'SINGLE', deviceGroupKey: 'A' })
  r.resetProductionMaterialDrafts()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['second'])
  r.visibleDeviceCards.value = [{ key: 'new', parameters: [] }]
  r.resetProductionMaterialDrafts()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), ['new'])
  r.visibleDeviceCards.value = []
  r.resetProductionMaterialDrafts()
  assert.deepEqual(plain(r.selectedProductionDeviceKeys.value), [])
})

test('invalid selection memory is reported rather than choosing another device silently', () => {
  const storage = new Map(), r = harness(storage)
  enter(r, 180)
  r.rememberProductionMaterialDeviceDrafts([{ materialId: 101 }])
  storage.set([...storage.keys()].find(key => key.includes(':selection:')), '{}')
  r.deviceState.selectedActiveOrder.routeVersionId = 11
  assert.throws(() => r.resetProductionMaterialDrafts(), /设备选择记忆格式无效/)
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

test('device memory is isolated by login tenant and visited tenant across route versions', () => {
  const r = harness(new Map(), [])
  enter(r, 72)
  r.rememberProductionMaterialDeviceDrafts([])
  for (const version of [10, 11]) {
    r.deviceState.selectedActiveOrder.routeVersionId = version
    for (const [tenantId, visitTenantId] of [[1, 2], [2, 1]]) {
      Object.assign(r.session, { tenantId, visitTenantId })
      r.resetProductionMaterialDrafts()
      assert.equal(r.selectedProductionDeviceKey.value, 'first')
      assert.equal(r.deviceParameterDraft.second.temperature, 25)
    }
    Object.assign(r.session, { tenantId: 1, visitTenantId: undefined })
    r.resetProductionMaterialDrafts()
    assert.equal(r.selectedProductionDeviceKey.value, 'second')
    assert.equal(r.deviceParameterDraft.second.temperature, version === 10 ? 72 : 25)
  }
  r.session.tenantId = undefined
  assert.throws(() => r.resetProductionMaterialDrafts(), /设备参数记忆缺少当前租户/)
})

test('formal success saves device memory before refreshing the selected process or resetting drafts', () => {
  const { requireProductionReceipt } = harness()
  for (const result of [null, { submissionStatus: 'SUBMITTED' }, { submissionStatus: 'QUANTITY_BLOCKED', processPoolEventId: 1 }]) {
    assert.throws(() => requireProductionReceipt(result), { code: 'INVALID_RECEIPT' })
  }
  const confirmed = { submissionStatus: 'SUBMITTED', processPoolEventId: 1 }
  assert.equal(requireProductionReceipt(confirmed), confirmed)

  const handler = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(decl => decl.name.getText(ast) === 'handleProductionFormalSubmit')).getText(ast)
  const receipt = handler.indexOf('submitResult = requireProductionReceipt(result)')
  const recovered = handler.indexOf('submitResult = requireProductionReceipt(await ProFeedbackApi.getFrontlineSubmitReceipt(')
  const remember = handler.indexOf('rememberProductionMaterialDeviceDrafts(materialDetails)')
  const refresh = handler.indexOf('await refreshProductionSelectedProcessSubmittedQuantity')
  const reset = handler.indexOf('resetProductionSubmissionDraft()')
  assert.ok(receipt >= 0 && recovered > receipt && remember > recovered && refresh > remember && reset > remember)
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


function renderQuantityList(r) {
  const start = panel.indexOf('<div class="frontline-production-material-list"')
  const end = panel.indexOf('</section>', start)
  assert.ok(start >= 0 && end > start)
  assert.doesNotMatch(panel.slice(start, end), /frontline-production-material-rules|折算规则|当前物料/)
  const render = compile(panel.slice(start, end))
  return () => render({
    ...r, reportAnyOutput: r.reportAnyOutput.value, configuredProductionMaterials: r.configuredProductionMaterials.value,
    directProductionProgress: r.directProductionProgress.value, submittedProductionQuantity: r.submittedProductionQuantity.value,
    payloadLoading: false, selectedProductionMaterialKey: r.selectedProductionMaterialKey.value
  }, [])
}

test('direct reporting uses the shared four columns and keeps its own quantity controls', async () => {
  const r = harness(new Map(), [])
  Object.assign(r.deviceState.selectedProcess, { submittedQuantity: 47, targetQuantity: 100, lastSubmittedQuantity: 10 })
  const list = renderQuantityList(r)
  let tree
  const renderRow = () => renderToString(createSSRApp({ render: () => (tree = list()) }))
  await renderRow()
  const [heading, row, materials] = tree.children.slice(-3)
  assert.deepEqual(heading.children.map(cell => cell.children), ['报工项目', '累计 / 目标', '上次', '本次报工（支）'])
  assert.equal(row.props.class, 'frontline-production-material-row is-current')
  assert.deepEqual(row.children[0].children.map(cell => cell.children), ['生产数量', '47 / 100', '10'])
  assert.equal(materials.children.length, 0)
  const [minus, input, plus] = row.children[1].children
  assert.equal(input.props.placeholder, '0')
  assert.equal(row.children[0].props.for, input.props.id)
  assert.equal(minus.props.disabled, true)
  plus.props.onClick()
  assert.equal(r.tryResolveProductionProgressQuantity([]), 1)
  assert.match(await renderRow(), /value="1"/)
  tree.children.at(-2).children[1].children[0].props.onClick()
  assert.equal(r.submittedProductionQuantity.value, 0)
  assert.deepEqual(plain(r.buildProductionMaterialDetailsPayload()), [])
})

test('direct reporting distinguishes first submission from missing progress data', () => {
  const progress = fields => {
    const r = harness(new Map(), [])
    Object.assign(r.deviceState.selectedProcess, fields)
    return r.directProductionProgress.value
  }
  assert.deepEqual(plain(progress({ submittedQuantity: 0, targetQuantity: 100 })), { cumulative: '0 / 100', last: '—' })
  assert.throws(() => progress({ submittedQuantity: 1, targetQuantity: 100 }), /上次报工数据缺失/)
  assert.throws(() => progress({ submittedQuantity: 0 }), /工序目标数量无效/)
})

test('six output rows accept independent quantities, including zero, and keep losses with the right material', () => {
  const materials = Array.from({ length: 6 }, (_, i) => ({
    key: String(i + 1), materialId: i + 1, materialName: `物料${i + 1}`, quantityFactor: 2, plannedQuantity: 100
  }))
  const r = harness(new Map(), materials)
  r.visibleDeviceCards.value = []
  r.resetProductionMaterialDrafts()
  r.deviceState.selectedProcess.outputSubmittedQuantities = Object.fromEntries(materials.map(m => [m.key, 0]))
  r.deviceState.selectedProcess.reportAnyOutput = false
  r.deviceState.selectedProcess.lastOutputQuantities = { 1: 12 }
  const list = renderQuantityList(r)
  const [heading, direct, body] = list().children.slice(-3)
  assert.equal(direct.type, Symbol.for('v-cmt'))
  assert.deepEqual(heading.children.map(cell => cell.children), ['物料名称', '累计 / 目标', '上次', '本次报工（支）'])
  assert.deepEqual(body.children[0].children[0].children.map(cell => cell.children), ['物料1', '0 / 100', '12'])
  const rows = () => list().children.at(-1).children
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
    assert.equal(row.props.onFocusin, undefined)
    input.props.onInput({ target: { value: String(values[i]), valueAsNumber: values[i] } })
    r.switchProductionMaterial(materials[i].key)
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
