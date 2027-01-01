const assert = require('node:assert/strict')
const { panel, element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const submitPanel = element('frontline-production-submit-panel')

assert.match(
  panel,
  /type ProductionClearanceConfirmationKey = 'workplace' \| 'material' \| 'cleaning'/,
  'clearance confirmation keys must be explicit and stable.'
)
assert.match(
  panel,
  /const FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS[\s\S]*key: 'workplace'[\s\S]*label: '清场'[\s\S]*key: 'material'[\s\S]*label: '物料'[\s\S]*key: 'cleaning'[\s\S]*label: '清洁'/,
  'three short labels must be 清场、物料、清洁 in stable order.'
)
assert.doesNotMatch(
  panel,
  /key: 'validity'[\s\S]*label: '效期'/,
  'bottom global validity confirmation must be removed from clearance confirmations.'
)
const labels = [
  ...declaration('FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS').matchAll(/label: '([^']+)'/g)
].map((match) => match[1])
assert.deepEqual(labels, ['清场', '物料', '清洁'])
for (const label of labels) {
  assert.ok(label.length <= 4, `visible label must be no longer than four characters: ${label}`)
}
for (const description of [
  '工作场所无上批遗留的产品、文件或与本批产品生产无关的物料、工具',
  '所有的物料转移到指定的区域存放并标识',
  '按《INT/GL/7.5.8-03清场管理制度》、《INT/PD/6.4工作环境控制程序》规程执行清洁设备、工器具及环境'
]) {
  assert.ok(panel.includes(description), `full detail description must be present: ${description}`)
}
assert.match(
  panel,
  /createDefaultProductionClearanceConfirmations[\s\S]*confirmation\.key, true/,
  'clearance confirmation defaults must initialize every switch to true.'
)
assert.match(
  panel,
  /resetProductionClearanceConfirmations[\s\S]*productionClearanceConfirmationDraft\[confirmation\.key\] = true/,
  'reset must restore every clearance confirmation switch to true.'
)
assert.match(
  submitPanel,
  /data-production-clearance-confirmations[\s\S]*v-for="confirmation in FRONTLINE_PRODUCTION_CLEARANCE_CONFIRMATIONS"[\s\S]*<input[\s\S]*v-model="productionClearanceConfirmationDraft\[confirmation\.key\]"[\s\S]*type="checkbox"[\s\S]*data-production-clearance-checkbox/,
  'submit panel must render editable checkbox controls bound to the three clearance confirmation items.'
)
assert.doesNotMatch(
  submitPanel,
  /<el-switch[\s\S]*data-production-clearance-confirmations|data-production-clearance-confirmations[\s\S]*<el-switch/,
  'clearance confirmation controls must use checkbox controls, not switch controls.'
)
const trigger = element('frontline-production-clearance-label')
assert.doesNotMatch(submitPanel, /详情/)
assert.match(trigger, /aria-haspopup="dialog"/)
assert.match(trigger, /@click="openProductionClearanceConfirmationDetail\(confirmation\.key\)"\s*>\s*\{\{ confirmation\.label \}\}\s*<\/button>/)
assert.match(
  panel,
  /v-if="activeProductionClearanceConfirmation[^"]*"[\s\S]*data-production-clearance-confirmation-dialog[\s\S]*role="dialog"[\s\S]*activeProductionClearanceConfirmation\.description/,
  'full description dialog must be rendered inside the component fullscreen root.'
)
const clearanceDialog = element('frontline-production-clearance-confirmation-modal')
assert.ok(element('frontline-operator-panel').includes(clearanceDialog))
assert.doesNotMatch(
  clearanceDialog,
  /append-to-body|<Teleport/,
  'clearance detail dialog must not teleport to body in fullscreen mode.'
)
assert.match(
  declaration('buildProductionStructuredRawPayload'),
  /clearanceConfirmations: buildProductionClearanceConfirmationPayload\(\)/,
  'production raw payload must include clearance confirmation audit data.'
)
assert.match(
  declaration('buildFrontlineFormalSubmitPayload'),
  /entryContent:[\s\S]*clearanceConfirmations: buildProductionClearanceConfirmationPayload\(\)/,
  'recordbook entry content must include clearance confirmation audit data.'
)

assertStyle('.frontline-production-submit-panel .frontline-production-clearance-confirmation', {
  'grid-template-columns': 'minmax(0, 1fr) auto',
  'min-width': '0'
})
assert.match(element('frontline-production-clearance-checkbox'), /<em v-if="!internalReporting">.*'已选' : '未选'/)
assertStyle('.internal-reporting .frontline-production-clearance-checkbox', { 'place-items': 'center' })
assertStyle('.frontline-production-clearance-checkbox', {
  display: 'grid',
  'grid-template-columns': 'auto auto',
  cursor: 'pointer'
})
assertStyle('.frontline-production-confirmation-card', {
  'container-type': 'inline-size'
})
assertStyle('.frontline-production-clearance-confirmation .frontline-production-clearance-label', {
  'font-size': 'clamp(28px, 3cqi, 36px)'
})
assertStyle('.frontline-production-clearance-confirmation-dialog', {
  'max-height': 'min(76vh, 680px)',
  overflow: 'auto',
  width: 'min(100%, 920px)'
})
