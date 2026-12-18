const assert = require('node:assert/strict')
const { panel, element, assertStyle } = require('./frontline-production-panel.cjs')

const deviceTabsBlock = element('frontline-production-device-tabs')

assert.match(
  deviceTabsBlock,
  /v-for="device in visibleDeviceCards"/,
  'device card tabs must iterate all visible runtime devices.'
)
assert.match(
  deviceTabsBlock,
  /'--frontline-device-tab-count': visibleDeviceCards\.length/,
  'device card tabs must size columns from the visible device count.'
)
assert.match(
  deviceTabsBlock,
  /class="[^"]*\bdevice-tab-card\b[^"]*"/,
  'each device card must use a two-row card container.'
)
assert.match(
  deviceTabsBlock,
  /class="device-tab-code"[^>]*[\s\S]*\{\{ device\.label \}\}/,
  'the top row must display the formal device code.'
)
assert.match(
  deviceTabsBlock,
  /type="checkbox"[\s\S]*data-frontline-device-metering-validity[\s\S]*在计量效期内/,
  'the bottom row must render the metering-validity checkbox text.'
)
assert.match(
  deviceTabsBlock,
  /:checked="isProductionDeviceMeteringValid\(device\.key\)"/,
  'metering-validity checkboxes must default through the per-device state helper.'
)
assert.match(
  deviceTabsBlock,
  /@change="updateProductionDeviceMeteringValidity\(device\.key, \$event\)"/,
  'metering-validity checkboxes must update only their own device key.'
)

assert.match(
  panel,
  /const visibleDeviceCards = computed\(\(\) => configuredDeviceCards\.value\)/,
  'visible devices must remain the full configured runtime device collection.'
)
assert.doesNotMatch(
  panel,
  /configuredDeviceCards\.value\.slice\(0,\s*3\)/,
  'visible devices must not be truncated to the first three runtime devices.'
)
assert.match(
  panel,
  /const deviceMeteringValidityDraft = reactive<ProductionDeviceMeteringValidityDraft>\(\{\}\)/,
  'per-device metering validity state must be tracked independently from the active tab.'
)
assert.match(
  panel,
  /deviceMeteringValidityDraft\[device\.key\] === undefined[\s\S]*deviceMeteringValidityDraft\[device\.key\] = true/,
  'new device cards must default metering validity to checked.'
)
assert.match(
  panel,
  /const isProductionDeviceMeteringValid = \(deviceKey: string\) =>[\s\S]*deviceMeteringValidityDraft\[deviceKey\] !== false/,
  'unchecked must be the only false state so missing device keys default to checked.'
)
assert.match(
  panel,
  /deviceMeteringValidity: buildProductionDeviceMeteringValidityForSubmitScope\(materialDetails\)/,
  'structured raw payload must aggregate metering validity from all submitted material details.'
)
assert.match(
  panel,
  /inMeteringValidityPeriod:\s*meteringValidityDraft\[device\.key\] !== false/,
  'each material selected-device snapshot must preserve its own metering validity.'
)
assert.doesNotMatch(
  panel,
  /type ProductionClearanceConfirmationKey = 'workplace' \| 'validity' \| 'material' \| 'cleaning'[\s\S]*key: 'validity'[\s\S]*label: '效期'/,
  'the bottom global validity confirmation must be removed while the device-card metering checkbox remains.'
)
assert.match(
  panel,
  /type ProductionClearanceConfirmationKey = 'workplace' \| 'material' \| 'cleaning'/,
  'the bottom global clearance confirmations must only keep workplace, material, and cleaning.'
)

assertStyle('.frontline-production-stage .frontline-production-device-card', {
  'grid-template-rows': '44px 40px',
  height: '86px',
  'border-width': '1px'
})
assertStyle('.frontline-production-device-card', { overflow: 'hidden' })
assertStyle('.frontline-production-stage .frontline-production-device-header', { 'grid-row': '1' })
assertStyle('.frontline-production-stage .frontline-production-device-metering-validity', {
  'grid-row': '2',
  'min-height': '40px'
})
assertStyle('.frontline-production-stage .frontline-production-device-card.active', {
  'border-color': '#0b8c6e',
  background: '#e8f6f1'
})

console.log(
  'PASS: frontline production device cards keep metering validity while global validity is removed'
)
