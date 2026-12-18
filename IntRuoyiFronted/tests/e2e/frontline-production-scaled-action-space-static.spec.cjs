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
  'grid-template-columns': 'minmax(170px, 0.42fr) minmax(0, 1.2fr) minmax(340px, 1fr)',
  'grid-template-rows': 'minmax(76px, auto) auto',
  'min-height': '124px',
  overflow: 'visible'
})
assertStyle(stage + '.frontline-production-submit-panel .frontline-production-submit-bar', {
  'grid-column': '3',
  'grid-row': '1',
  'min-height': '64px',
  'grid-template-columns': 'minmax(120px, 0.6fr) minmax(220px, 1.4fr)',
  gap: '10px'
})
