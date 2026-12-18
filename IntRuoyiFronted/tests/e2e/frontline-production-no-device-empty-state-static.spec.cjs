const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const devicePanel = element('frontline-production-device-panel')

assert.doesNotMatch(
  devicePanel,
  /<div class="panel-title">填设备<\/div>/,
  'device panel title must stay removed from the compact production layout.'
)
assert.match(
  devicePanel,
  /<div\s+v-if="visibleDeviceCards\.length > 0"\s+class="frontline-production-device-tabs device-tabs"/,
  'device tabs must render only when formal visibleDeviceCards is non-empty.'
)
assert.match(
  devicePanel,
  /<div\s+v-else\s+class="frontline-production-device-empty device-empty"\s+data-frontline-production-no-device-empty[\s\S]*?>[\s\S]*无设备[\s\S]*<\/div>/,
  'device panel must show 无设备 empty state when there is no formal device.'
)
assert.match(
  devicePanel,
  /<div\s+v-if="activeProductionDevice && visibleDeviceCards\.length > 0"\s+class="frontline-production-device-current device-current"\s*>/,
  'device parameter inputs must stay behind the active device and non-empty list guard.'
)
assert.doesNotMatch(
  devicePanel,
  /设备\s*[1一]|默认设备|mock/i,
  'empty state must not use default/mock device labels to hide missing device configuration.'
)

assert.ok(
  element('frontline-production-device-current').includes(
    element('frontline-production-device-param')
  )
)
assertStyle('.frontline-production-device-empty', {
  display: 'grid',
  'place-items': 'center',
  'font-size': '28px'
})
assertStyle('.frontline-production-stage .frontline-production-device-empty', {
  'grid-row': 'auto',
  'min-height': '88px'
})
