const assert = require('node:assert/strict')
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const materials = [
  { materialName: '弹簧', outputQuantity: 2000, lossQuantity: 2 },
  { materialName: '杠杆', outputQuantity: 1000, lossQuantity: 1 }
]
const { buildProductionFormalSubmitConfirmation } = loadPanelFunctions(
  ['buildProductionFormalSubmitConfirmation', 'resolveProductionLossQuantity', 'buildProductionLossDetailsForSubmitScope'],
  {
    draft: { fieldValues: {} },
    captureInputLosses: require('../../src/views/mes/pro/feedback/inputLoss.ts').captureInputLosses,
    inputLossRows: { value: [] },
    productionDefectDraft: {},
    resolveProductionProgressQuantity: (rows) => {
      assert.equal(rows, materials)
      return 6
    }
  }
)
assert.equal(
  buildProductionFormalSubmitConfirmation(materials).text,
  '弹簧 2000支\n杠杆 1000支\n弹簧 损耗 2支\n杠杆 损耗 1支'
)
const payload = declaration('buildFrontlineFormalSubmitPayload')
assert.match(payload, /selectedDevices: submittedSelectedDevices/)
assert.match(payload, /deviceParameterReadings: submittedDeviceParameterReadings/)
assert.match(payload, /buildProductionSelectedDevicesForSubmitScope\(materialDetails\)/)
assert.match(payload, /buildProductionParameterReadingsForSubmitScope\(materialDetails\)/)

const submitScope =
  declaration('buildProductionSelectedDevicesForSubmitScope') +
  declaration('buildProductionParameterReadingsForSubmitScope')
assert.match(submitScope, /buildProductionSelectedDevicesFromMaterialDetails\(materialDetails\)/)
assert.match(submitScope, /buildProductionParameterReadingsFromMaterialDetails\(materialDetails\)/)
assert.match(submitScope, /buildProductionSelectedDevicesPayload\(\)/)
assert.match(submitScope, /buildProductionDeviceParameterReadingsPayload\(\)/)

console.log('PASS: frontline multi-material submit summary contract')
