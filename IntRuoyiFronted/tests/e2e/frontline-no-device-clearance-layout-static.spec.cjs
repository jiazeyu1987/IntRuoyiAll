const assert = require('node:assert/strict')
const { panel, element, assertStyle } = require('./frontline-production-panel.cjs')
const devices = element('frontline-production-device-panel')
const submit = element('frontline-production-submit-panel')
assert.ok(panel.indexOf(devices) < panel.indexOf(submit))
assert.match(devices, /data-frontline-production-no-device-empty/)
assert.doesNotMatch(devices, /data-production-clearance-confirmations/)
assert.match(
  submit,
  /data-production-clearance-confirmations[\s\S]*data-production-clearance-checkbox/
)
assertStyle('.frontline-production-stage .frontline-production-device-panel', { 'grid-row': '1' })
assertStyle('.frontline-production-stage .frontline-production-device-empty', {
  'grid-row': 'auto',
  'min-height': '88px'
})
assertStyle(
  '.frontline-production-stage .frontline-production-layout > .frontline-production-submit-panel',
  { 'grid-row': '2', 'grid-column': '1 / -1' }
)
assertStyle('.frontline-production-submit-panel .frontline-production-clearance-confirmations', {
  'grid-column': '1 / -1',
  'grid-row': '1',
  display: 'flex'
})
