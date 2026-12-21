const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const card = element('frontline-production-device-card')
assert.match(card, /:class="\{ active: selectedProductionDeviceKeys\.includes\(device\.key\) \}"/)
assert.match(
  card,
  /class="device-tab-selection"[\s\S]*role="checkbox"[\s\S]*:aria-checked="selectedProductionDeviceKeys\.includes\(device\.key\)"/
)

// Both rows share the card background. The selection control is separate from metering validity.
const stage = '.frontline-production-stage '
assertStyle(stage + '.frontline-production-device-card', { background: '#ffffff' })
assertStyle(stage + '.frontline-production-device-card .device-tab', {
  background: 'transparent',
  color: 'var(--frontline-ink)',
  padding: '0 44px'
})
assertStyle(stage + '.frontline-production-device-card.active .device-tab-selection::before', {
  background: '#0b8c6e',
  'border-color': '#0b8c6e'
})
const metering = '.frontline-production-device-metering-validity'
assertStyle(metering, { color: 'var(--frontline-ink)', cursor: 'pointer' })
assertStyle(metering + ' input', { position: 'absolute', opacity: '0' })
assertStyle(stage + metering, { display: 'flex', background: 'transparent', 'min-width': '0' })
assertStyle(stage + metering + ' span', { width: '24px', height: '24px' })
assertStyle(stage + metering + ' em', { 'font-size': '16px' })
