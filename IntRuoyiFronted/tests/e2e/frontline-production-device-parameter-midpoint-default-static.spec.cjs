const assert = require('node:assert/strict')
const { panel, loadPanelFunctions } = require('./frontline-production-panel.cjs')

assert.match(
  panel,
  /watch\(\s*visibleDeviceCards,\s*\(devices\) => \{\s*syncProductionDeviceParameterDraft\(devices\)[\s\S]*?\{ immediate: true \}/
)
const deviceParameterDraft = {}
const { syncProductionDeviceParameterDraft, normalizeProductionParameter } = loadPanelFunctions(
  [
    'PRESSURE_PUMP_DETECTION_DEVICE_CODE',
    'isProductionSelfCheckNarrativeDevice',
    'getProductionSubmittableParameters',
    'isTextStandardParameter',
    'isSelectParameter',
    'isBooleanParameter',
    'toFiniteProductionParameterNumber',
    'normalizeProductionParameter',
    'syncProductionDeviceParameterDraft'
  ],
  { deviceParameterDraft }
)

// The server supplies the midpoint. Absent defaults must not become zero or a locally inferred midpoint.
const numeric = { valueType: 'DECIMAL', decimalScale: 1, lowerLimit: 10, upperLimit: 15 }
const device = {
  key: 'A',
  deviceCode: 'A',
  parameters: [
    { ...numeric, parameterCode: 'unset' },
    { ...numeric, parameterCode: 'empty', defaultValue: null },
    { ...numeric, parameterCode: 'midpoint', defaultValue: 12.5 },
    { ...numeric, parameterCode: 'zero', lowerLimit: 0, defaultValue: 0 }
  ]
}
syncProductionDeviceParameterDraft([device])
assert.deepEqual({ ...deviceParameterDraft.A }, { midpoint: 12.5, zero: 0 })
for (const value of [undefined, null, '  '])
  assert.equal(normalizeProductionParameter(numeric, value), undefined)
deviceParameterDraft.A.midpoint = 13.1
syncProductionDeviceParameterDraft([device])
assert.equal(
  deviceParameterDraft.A.midpoint,
  13.1,
  'A device refresh must not overwrite the entered value.'
)
