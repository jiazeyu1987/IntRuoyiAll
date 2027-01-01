const assert = require('node:assert/strict')
const { element } = require('./frontline-production-panel.cjs')

const devicePanel = element('frontline-production-device-panel')

assert.doesNotMatch(
  devicePanel,
  /<div class="panel-title">填设备<\/div>/,
  'device panel title must stay removed from the compact production layout.'
)
assert.match(
  devicePanel,
  /^<section\s+v-if="!internalReporting \|\| visibleDeviceCards\.length"[^>]*>[\s\S]*class="frontline-production-device-tabs device-tabs"/,
  '关闭内部报工时保留原有设备栏，开启时仅展示有设备的工序。'
)
assert.match(devicePanel, /v-else\s+class="frontline-production-device-empty device-empty"\s+data-frontline-production-no-device-empty[\s\S]*无设备/)
assert.match(
  devicePanel,
  /<p v-if="!internalReporting \|\| selectedProductionDeviceKeys\.length">已选/,
  '未选择设备时隐藏已选台数。'
)
assert.match(
  devicePanel,
  /<div\s+v-if="activeProductionDevice && visibleDeviceCards\.length > 0"\s+class="frontline-production-device-current device-current"/,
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
