const test = require('node:test')
const assert = require('node:assert/strict')
const { compile, createSSRApp } = require('vue')
const { renderToString } = require('vue/server-renderer')
const { loadPanelFunctions, element } = require('../e2e/frontline-production-panel.cjs')

function harness() {
  const state = {
    productionMaterialScopeConfirmed: { value: false },
    selectedProductionMaterialKey: { value: '30' },
    configuredProductionMaterials: { value: [30, 40].map(id => ({
      key: String(id), materialId: id, materialName: '压力表', materialCode: `P${id}`,
      materialSpecification: `${id}atm`
    })) },
    configuredDefectReasons: { value: [{ key: '-1', reasonId: -1, label: '其他损耗' }] },
    productionMaterialDrafts: Object.fromEntries([30, 40].map(id => [id, {
      outputQuantity: undefined, defectQuantities: { '-1': 0 }, selectedDeviceKeys: [],
      deviceParameters: {}, deviceMeteringValidity: {}
    }])),
    productionDefectDraft: { '-1': 0 },
    selectedProductionDeviceKey: { value: undefined },
    selectedProductionDeviceKeys: { value: [] },
    deviceParameterDraft: {}, deviceMeteringValidityDraft: {},
    cloneProductionDeviceParameters: draft => structuredClone(draft),
    replaceReactiveRecord(target, value) {
      for (const key of Object.keys(target)) delete target[key]
      Object.assign(target, value)
    },
    restoreProductionDeviceDraft() {},
    buildProductionSelectedDevicesFromKeys: () => [],
    buildProductionDeviceParameterReadingsFromDraft: () => [],
    normalizeProductionQuantity: value => Number(value),
    showFrontlineError(error) { throw error }
  }
  const functions = loadPanelFunctions([
    'persistActiveProductionMaterialDraft', 'restoreProductionMaterialDraft', 'switchProductionMaterial',
    'productionMaterialOutputQuantity', 'updateProductionOutputQuantity', 'adjustProductionOutputQuantity',
    'getProductionDefectQuantity', 'updateProductionDefectQuantity', 'adjustProductionDefectQuantity',
    'buildProductionLossDetailsFromDraft', 'buildProductionMaterialDetailsPayload'
  ], state)
  return { state, functions }
}

test('editing 30atm output and then the unused 40atm zero row cannot change loss attribution', () => {
  const { state, functions: f } = harness()
  f.updateProductionOutputQuantity('30', { target: { value: '1013', valueAsNumber: 1013 } })
  f.updateProductionOutputQuantity('40', { target: { value: '0', valueAsNumber: 0 } })
  assert.equal(state.productionMaterialScopeConfirmed.value, false)
  f.switchProductionMaterial('30')
  assert.equal(state.productionMaterialScopeConfirmed.value, true)
  f.updateProductionDefectQuantity('-1', { target: { value: '1' } })
  f.adjustProductionOutputQuantity('40', 1)
  f.adjustProductionOutputQuantity('40', -1)
  assert.equal(state.selectedProductionMaterialKey.value, '30')
  const rows = f.buildProductionMaterialDetailsPayload()
  assert.deepEqual(Array.from(rows, row => [row.materialId, row.outputQuantity, row.lossQuantity]),
    [[30, 1013, 1], [40, 0, 0]])
})

test('explicitly recorded zero-output loss stays with its selected material when switching back', () => {
  const { state, functions: f } = harness()
  f.switchProductionMaterial('30')
  f.adjustProductionDefectQuantity('-1', 1)
  f.switchProductionMaterial('40')
  f.adjustProductionDefectQuantity('-1', 2)
  f.switchProductionMaterial('30')
  assert.equal(state.productionDefectDraft['-1'], 1)
  const rows = f.buildProductionMaterialDetailsPayload()
  assert.deepEqual(Array.from(rows, row => [row.materialId, row.outputQuantity, row.lossQuantity]),
    [[30, 0, 1], [40, 0, 2]])
  assert.throws(() => f.switchProductionMaterial('unknown'), /报工物料不属于当前工序，请重新选择工序和物料/)
  assert.equal(state.selectedProductionMaterialKey.value, '30')
})

test('multiple materials require a visible selection before native loss controls are enabled', async () => {
  const { state, functions: f } = harness()
  const render = compile(element('frontline-production-loss-panel').replace(/ as HTMLSelectElement/g, ''))
  const context = () => ({
    ...f,
    configuredProductionMaterials: state.configuredProductionMaterials.value,
    internalReporting: true, editingInputs: false, lossInputs: [],
    configuredDefectReasons: state.configuredDefectReasons.value,
    productionMaterialScopeConfirmed: state.productionMaterialScopeConfirmed.value,
    selectedProductionMaterialKey: state.selectedProductionMaterialKey.value,
    payloadLoading: false, productionScrapQuantity: 0,
    formatProductionMaterialName: material => `${material.materialName} / ${material.materialCode}`
  })
  const html = () => renderToString(createSSRApp({
    render: () => render(context(), [])
  }).component('Icon', { render: () => null }).component('el-button', { render: () => null })
    .component('InputLossEditor', { render: () => null }))
  const before = await html()
  assert.match(before, /请选择所属物料/)
  assert.match(before, /P30.*30atm/)
  assert.match(before, /P40.*40atm/)
  assert.match(before, /aria-label="其他损耗数量" disabled/)
  f.switchProductionMaterial('40')
  const after = await html()
  assert.doesNotMatch(after, /aria-label="其他损耗数量" disabled/)
  assert.match(after, /<select aria-label="损耗及设备所属物料" value="40">/)
})

test('the device panel uses the loss panel material selection without a duplicate selector', async () => {
  const { state, functions: f } = harness()
  const render = compile(element('frontline-production-device-panel').replace(/ as HTMLSelectElement/g, ''))
  const visibleDeviceCards = []
  let internalReporting = false
  const html = () => renderToString(createSSRApp({ render: () => render({
    ...f,
    configuredProductionMaterials: state.configuredProductionMaterials.value,
    productionMaterialScopeConfirmed: state.productionMaterialScopeConfirmed.value,
    selectedProductionMaterialKey: state.selectedProductionMaterialKey.value,
    payloadLoading: false,
    formatProductionMaterialName: material => `${material.materialName} / ${material.materialCode}`,
    selectedProductionDeviceCards: [], selectedProductionDeviceKeys: [], visibleDeviceCards, internalReporting,
    isProductionDeviceMeteringValid: () => false,
    activeProductionDevice: undefined
  }, []) })
    .component('Icon', { render: () => null })
    .component('el-option', { render: () => null })
    .component('el-select', { render: () => null })
    .directive('decimal-display', {}))
  assert.match(await html(), /已选[\s\S]*无设备/)
  internalReporting = true
  assert.doesNotMatch(await html(), /设备选择|已选|无设备/)
  visibleDeviceCards.push({ key: '9', label: '设备09' })
  const before = await html()
  assert.match(before, /设备09/)
  assert.doesNotMatch(before, /所属物料|已选/)
  assert.match(before, /aria-label="设备选择" inert/)
  f.switchProductionMaterial('40')
  const after = await html()
  assert.match(after, /设备09/)
  assert.doesNotMatch(after, /所属物料/)
  assert.doesNotMatch(after, /\sinert(?:[ >])/)
})
