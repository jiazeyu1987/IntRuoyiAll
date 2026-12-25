const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const stage = '.frontline-production-stage '
assert.match(element('frontline-production-stage'), /:style="productionStageStyle"/)
assertStyle(stage + '.frontline-production-top-actions', {
  display: 'flex',
  'flex-direction': 'row'
})
assertStyle(stage + '.frontline-production-top-actions > button', {
  'min-width': '126px',
  'min-height': '60px',
  padding: '0 16px'
})
assertStyle(stage + '.frontline-production-layout > .frontline-production-submit-panel', {
  'grid-template-columns': 'subgrid',
  'grid-template-rows': 'minmax(136px, auto)'
})
const card = element('frontline-production-confirmation-card')
assert.ok(card.includes(element('frontline-production-clearance-confirmations')))
assertStyle('.frontline-production-confirmation-card', {
  'grid-column': '1 / -2',
  'grid-row': '1'
})
assertStyle(stage + '.frontline-production-submit-panel .frontline-production-submit-bar', {
  'grid-column': '-2 / -1',
  'grid-row': '1',
  display: 'flex',
  'flex-direction': 'column'
})
assert.doesNotMatch(element('frontline-production-submit-bar'), /frontline-production-reset-button|重填/)
assertStyle('.frontline-production-submit-panel .frontline-production-submit-button', {
  flex: '1'
})
assertStyle('.frontline-production-submit-panel [data-production-submit-open-confirmation] .frontline-production-action-icon', {
  width: '80px',
  height: '80px'
})
