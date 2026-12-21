const assert = require('node:assert/strict')
const { panel, element, assertStyle } = require('./frontline-production-panel.cjs')

const deviceTabsBlock = element('frontline-production-device-tabs')

assert.match(
  deviceTabsBlock,
  /v-for="device in visibleDeviceCards"/,
  'device tabs must iterate the full visible device collection.'
)
assert.match(
  deviceTabsBlock,
  /'--frontline-device-tab-count': visibleDeviceCards\.length/,
  'device tabs must expose the full visible device count to CSS.'
)

assert.match(
  panel,
  /const visibleDeviceCards = computed\(\(\) => configuredDeviceCards\.value\)/,
  'visible devices must be the full configured runtime device collection.'
)
assert.doesNotMatch(
  panel,
  /configuredDeviceCards\.value\.slice\(0,\s*3\)/,
  'visible devices must not be truncated to the first three runtime devices.'
)

// Two columns, two rows and one gutter fit four machines. More machines remain scrollable.
assertStyle('.frontline-production-device-tabs', { display: 'grid' })
assertStyle('.frontline-production-stage .frontline-production-device-tabs', {
  'grid-template-columns': 'repeat(2, minmax(0, 1fr))',
  'grid-auto-rows': '86px',
  gap: '6px',
  'max-height': '178px',
  overflow: 'auto'
})
assertStyle('.frontline-production-stage .frontline-production-device-card', { height: '86px' })
