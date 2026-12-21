const assert = require('node:assert/strict')
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const materials = [
  { materialName: '甲', outputQuantity: 10, lossQuantity: 2 },
  { materialName: '乙', outputQuantity: 6, lossQuantity: 1 }
]
const { buildProductionFormalSubmitConfirmation } = loadPanelFunctions(
  ['buildProductionFormalSubmitConfirmation', 'resolveProductionLossQuantity', 'buildProductionLossDetailsForSubmitScope'],
  {
    draft: { fieldValues: {} },
    productionDefectDraft: {},
    resolveProductionProgressQuantity: (rows) => {
      assert.equal(rows, materials)
      return 6
    }
  }
)
assert.equal(
  buildProductionFormalSubmitConfirmation(materials).text,
  '本次折算工序进度：6，损耗合计：3\n甲：实际产出10，损耗2\n乙：实际产出6，损耗1'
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
