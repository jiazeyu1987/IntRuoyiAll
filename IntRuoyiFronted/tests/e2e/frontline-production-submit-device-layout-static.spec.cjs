const assert = require('node:assert/strict')
const { element, assertStyle } = require('./frontline-production-panel.cjs')

const main = element('frontline-production-layout')
assert.match(main, /^<main\s/)
for (const panel of ['quantity', 'loss', 'device', 'submit']) {
  assert.ok(
    main.includes(element(`frontline-production-${panel}-panel`)),
    `${panel} must be in the main grid`
  )
}
assert.ok(
  element('frontline-production-submit-panel').includes(element('frontline-production-submit-bar'))
)
const stage = '.frontline-production-stage '
const layout = stage + '.frontline-production-layout'
const submit = layout + ' > .frontline-production-submit-panel'
assertStyle(stage + '.frontline-operator-screen', {
  'grid-template-rows': 'minmax(104px, auto) minmax(0, 1fr)'
})
assertStyle(layout, {
  'grid-template-columns': 'minmax(0, 1.12fr) minmax(0, 0.88fr) minmax(0, 1.08fr)',
  'grid-template-rows': 'minmax(0, 1fr) auto',
  gap: '14px'
})
assertStyle(stage + '.frontline-production-quantity-panel', { 'grid-column': '1', 'grid-row': '1' })
assertStyle(stage + '.frontline-production-loss-panel', { 'grid-column': '2', 'grid-row': '1' })
assertStyle(stage + '.frontline-production-device-panel', { 'grid-column': '3', 'grid-row': '1' })
assertStyle(submit, { 'grid-column': '1 / -1', 'grid-row': '2' })

// Use the same selector specificity as the desktop rule so the footer cannot cover the second row.
const narrow = '(max-width: 1280px)'
assertStyle(
  layout,
  {
    'grid-template-columns': 'minmax(0, 1fr) minmax(0, 0.85fr)',
    'grid-template-rows': 'minmax(0, 1fr) minmax(0, 1fr) auto'
  },
  narrow
)
assertStyle(
  stage + '.frontline-production-loss-panel',
  { 'grid-column': '1', 'grid-row': '2' },
  narrow
)
assertStyle(
  stage + '.frontline-production-device-panel',
  { 'grid-column': '2', 'grid-row': '1 / 3' },
  narrow
)
assertStyle(submit, { 'grid-column': '1 / -1', 'grid-row': '3' }, narrow)
