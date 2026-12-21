const assert = require('node:assert/strict')
const { element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const fs = require('node:fs')
const path = require('node:path')
const api = fs.readFileSync(
  path.resolve(__dirname, '../../src/api/mes/pro/feedback/index.ts'),
  'utf8'
)
assert.match(
  element('frontline-production-order-quantity'),
  /data-frontline-production-order-quantity>\s*\{\{ selectedProductionOrderQuantityLabel \}\}/
)
assert.match(
  declaration('selectedProductionOrderQuantityLabel'),
  /formatProductionQuantity\(selectedActiveOrder\.value\.quantity\)/
)
assert.match(
  element('frontline-production-process-submitted'),
  /工序完成量[\s\S]*data-frontline-production-process-submitted-quantity>\s*\{\{ selectedProductionProcessSubmittedQuantityLabel \}\} 件/
)
assert.match(api, /interface FrontlineDeviceRouteProcessVO [^{]*\{[^}]*submittedQuantity:\s*number/)
const submitted = declaration('selectedProductionProcessSubmittedQuantityLabel')
assert.match(submitted, /formatProductionSubmittedQuantity\(selectedProcess\.submittedQuantity\)/)
assert.doesNotMatch(
  submitted,
  /outputQuantity|productionOutputQuantity|resolveProductionProgressQuantity/
)

const header = '.frontline-production-stage .frontline-operator-top.is-production'
assertStyle(header, {
  'grid-template-columns':
    'minmax(0, 1.18fr) 1px minmax(0, 0.94fr) 1px minmax(170px, 0.42fr) 1px auto'
})
assertStyle(
  header,
  {
    'grid-template-columns':
      'minmax(0, 1.1fr) 1px minmax(0, 0.9fr) 1px minmax(140px, 0.4fr) 1px auto'
  },
  '(max-width: 1180px)'
)
assertStyle('.frontline-production-stage .frontline-production-employee-card', {
  'min-width': '0',
  padding: '0'
})
