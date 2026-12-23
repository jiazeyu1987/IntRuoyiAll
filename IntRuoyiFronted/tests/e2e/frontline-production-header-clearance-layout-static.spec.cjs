const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const quantity = element('frontline-production-quantity-panel')
const device = element('frontline-production-device-panel')
const submit = element('frontline-production-submit-panel')
assert.doesNotMatch(quantity, /<div class="panel-title">填数量<\/div>/)
assert.doesNotMatch(device, /<div class="panel-title">填设备<\/div>/)
assert.match(device, /<h2>设备选择<\/h2>/)
assert.doesNotMatch(submit, />\s*提交前确认\s*</)
assert.match(submit, /aria-label="提交前确认"/)

// Clearance belongs to the submit area even if there is no equipment.
assert.doesNotMatch(device, /data-production-clearance-confirmations/)
const confirmations = element('frontline-production-clearance-confirmations')
assert.ok(submit.includes(confirmations))
assert.match(confirmations, /v-for="confirmation in FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS"/)
assert.doesNotMatch(confirmations, /v-if=.*(?:activeProductionDevice|visibleDeviceCards)/)
assertStyle(
  '.frontline-production-stage .frontline-production-layout > .frontline-production-device-panel',
  {
    display: 'flex',
    'flex-direction': 'column',
    overflow: 'hidden'
  }
)
assertStyle('.frontline-production-submit-panel .frontline-production-clearance-confirmations', {
  'grid-column': '1 / -1',
  'grid-row': '1',
  display: 'flex'
})
assertStyle('.frontline-production-submit-panel .frontline-production-clearance-confirmation', {
  flex: '1'
})
