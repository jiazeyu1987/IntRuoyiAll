const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const deviceSection = element('frontline-production-device-panel')

assert.doesNotMatch(
  deviceSection,
  /<div class="panel-title">填设备<\/div>/,
  'device panel title must stay removed from the compact production layout.'
)
assert.match(
  deviceSection,
  /class="frontline-production-device-param device-param"/,
  'device parameter rows must remain rendered.'
)
assert.match(
  deviceSection,
  /class="device-param-label"/,
  'device parameter labels must remain rendered.'
)
assert.match(
  deviceSection,
  /class="device-num"/,
  'device parameter step buttons must remain rendered.'
)
assert.match(
  deviceSection,
  /class="device-value"/,
  'device parameter input values must remain rendered.'
)
assert.match(deviceSection, /class="device-unit"/, 'device parameter units must remain rendered.')
assert.match(
  deviceSection,
  /<input\s+v-if="isTextStandardParameter\(parameter\)"[\s\S]*?data-frontline-text-parameter-input\s+@input="updateProductionDeviceParameter\(activeProductionDevice\.key, parameter\.parameterCode, \$event\)"/,
  'Text parameters must be editable on the active device.'
)
const current = '.frontline-production-device-current'
assertStyle('.frontline-production-stage ' + current, {
  display: 'grid',
  gap: '0',
  padding: '12px',
  'overflow-x': 'hidden',
  'overflow-y': 'auto'
})
assertStyle('.frontline-production-stage .frontline-production-layout', {
  '--production-entry-row-height': '102px'
})
const row = current + ' .frontline-production-device-param'
assertStyle(row, {
  'min-height': 'var(--production-entry-row-height)',
  'grid-template-columns': 'minmax(0, 0.92fr) 38px minmax(0, 1fr) 38px 64px',
  gap: '4px'
})
assertStyle(row + ' > *', { 'min-width': '0', 'box-sizing': 'border-box' })
assertStyle(row + ' .device-param-label', { 'font-size': '16px' })
assertStyle(row + ' button', { height: '48px', 'font-size': '24px' })
for (const control of ['input', 'select']) {
  assertStyle(row + ' ' + control, {
    height: '48px',
    'font-size': 'var(--device-param-value-font-size)'
  })
}
assertStyle('.frontline-production-device-param', { '--device-param-value-font-size': '21px' })
assertStyle(row + ' .frontline-production-device-text', { 'grid-column': '2 / 5' })
