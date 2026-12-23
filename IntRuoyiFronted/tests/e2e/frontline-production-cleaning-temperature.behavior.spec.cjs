const assert = require('node:assert/strict')
const { loadPanelFunctions } = require('./frontline-production-panel.cjs')

const temperature = {
  parameterCode: 'P004',
  parameterName: '清洗温度',
  valueType: 'TEXT_STANDARD',
  standardText: '室温',
  defaultText: '室温'
}
const device = { key: '1', deviceCode: 'B09353', parameters: [
  temperature,
  { ...temperature, parameterCode: 'other', parameterName: '存放温度' },
  { ...temperature, parameterCode: 'specified', defaultText: '25°' }
] }
const devices = [device, {
  key: '2', deviceCode: 'B09031', parameters: [{ ...temperature, defaultText: null }]
}]
const draft = {}
const panel = loadPanelFunctions([
  'PRESSURE_PUMP_DETECTION_DEVICE_CODE', 'isProductionSelfCheckNarrativeDevice',
  'getProductionSubmittableParameters', 'isTextStandardParameter',
  'isRoomTemperatureWashParameter', 'isWashTemperatureNumber',
  'syncProductionDeviceParameterDraft', 'ensureProductionDeviceParameters',
  'updateProductionDeviceParameter', 'normalizeProductionParameter',
  'buildProductionDeviceParameterReadingsFromDraft', 'cloneProductionDeviceParameters',
  'parseProductionMaterialDeviceMemory', 'loadProductionMaterialDeviceMemory'
], {
  deviceParameterDraft: draft,
  activeProductionDevice: { value: device },
  visibleDeviceCards: { value: devices },
  productionMaterialLastDeviceDrafts: {},
  localStorage: {
    getItem: () => JSON.stringify({
      selectedDeviceKeys: ['1'], deviceMeteringValidity: {},
      deviceParameters: { 1: { P004: '室温', other: '室温' }, 2: { P004: '23°' } }
    })
  }
})

panel.syncProductionDeviceParameterDraft(devices)
assert.deepEqual({ ...draft[1] }, { P004: '21', other: '室温', specified: '25°' })
assert.equal(draft[2].P004, '21')
const reading = () => panel.buildProductionDeviceParameterReadingsFromDraft(device, draft)[0]
assert.equal(reading().textValue, '21°')
const edit = (value) => {
  const target = { value }
  panel.updateProductionDeviceParameter('1', 'P004', { target })
  return target.value
}
for (const value of ['', '22.']) {
  assert.equal(edit(value), value)
  assert.throws(reading, /清洗温度请填写有效数字/)
}
assert.equal(edit('22.5'), '22.5')
panel.syncProductionDeviceParameterDraft(devices)
assert.equal(draft[1].P004, '22.5')
for (const value of ['22.5°', '室温', '1e2', '12a3', '22..5', ' 25', '-1', '+3']) {
  assert.equal(edit(value), '22.5')
  assert.equal(reading().textValue, '22.5°')
}
const withUnit = { ...device, parameters: [{ ...temperature, unit: '°' }] }
const separate = panel.buildProductionDeviceParameterReadingsFromDraft(withUnit, draft)[0]
assert.equal(separate.textValue, '22.5')
assert.equal(separate.unit, '°')
const memory = panel.loadProductionMaterialDeviceMemory({ version: 'v1', selection: 'selection' })
assert.equal(memory.deviceParameters[1].P004, '21')
assert.equal(memory.deviceParameters[1].other, '室温')
assert.equal(memory.deviceParameters[2].P004, '23')
assert.equal(temperature.defaultText, '室温')
assert.equal(temperature.standardText, '室温')
