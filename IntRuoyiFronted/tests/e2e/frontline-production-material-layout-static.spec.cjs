const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const panel = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
)

const viewSource = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/frontlineFixedTemplate.scss'), 'utf8')
const orderSummaryStyle = viewSource.match(/\.frontline-production-order-summary\s*\{[^{}]*--frontline-production-order-summary-line-height:[^{}]*\}/)
assert.ok(orderSummaryStyle, 'production order summary style must exist.')
assert.match(orderSummaryStyle[0], /max-height:\s*100%/)
assert.match(orderSummaryStyle[0], /overflow:\s*auto/)
assert.match(viewSource, /\.frontline-production-order-summary__value\s*\{[^{}]*line-height:\s*var\(--frontline-production-order-summary-line-height\)/)

const list = viewSource.match(/\.frontline-production-material-list\s*\{[^{}]*\}/)?.[0]
assert.ok(list, 'Output material rows must have their own container.')
assert.match(list, /min-height:\s*0/)
assert.match(list, /overflow-y:\s*auto/, 'All rows must remain reachable on shorter screens.')
assert.doesNotMatch(list, /grid-template-columns|grid-auto-flow:\s*column/)
assert.match(viewSource, /\.frontline-production-material-row\s*\{[^{}]*display:\s*grid;[^{}]*grid-template-columns:/)
assert.doesNotMatch(viewSource, /\.frontline-production-material-tab/)
const defectSectionStart = panel.indexOf('class="frontline-production-defect-section defect-section"')
const defectSectionEnd = panel.indexOf('</section>', defectSectionStart)
assert.ok(defectSectionStart >= 0 && defectSectionEnd > defectSectionStart)
assert.doesNotMatch(panel.slice(defectSectionStart, defectSectionEnd), />\s*不良明细\s*</)

const inlineErrorStyle = viewSource.match(/\.frontline-inline-error-slot\s*\{[\s\S]*?\n\}/)
assert.ok(inlineErrorStyle, 'inline error slot style must exist.')
assert.match(inlineErrorStyle[0], /display:\s*none/, 'hidden inline error slot must not reserve whitespace.')
const visibleInlineErrorStyle = viewSource.match(/\.frontline-inline-error-slot\.is-visible\s*\{[\s\S]*?\n\}/)
assert.ok(visibleInlineErrorStyle, 'visible inline error slot style must exist.')
assert.match(visibleInlineErrorStyle[0], /display:\s*grid/, 'inline error slot must render as grid only when visible.')

const defectSectionStyle = viewSource.match(/\.frontline-production-defect-section\s*\{[\s\S]*?\n\}/)
assert.ok(defectSectionStyle, 'production defect section style must exist.')
assert.match(
  defectSectionStyle[0],
  /grid-template-rows:\s*minmax\(min-content,\s*1fr\)/,
  'defect section must allocate the whole red-box area to defect reason controls.'
)
assert.match(
  defectSectionStyle[0],
  /overflow:\s*visible/,
  'defect section must not hide configured defect reason controls.'
)

const defectGridStyle = viewSource.match(/\.frontline-production-defect-grid\s*\{[\s\S]*?\n\}/)
assert.ok(defectGridStyle, 'production defect grid style must exist.')
assert.doesNotMatch(
  defectGridStyle[0],
  /grid-template-rows:\s*repeat\(4,\s*minmax\(0,\s*1fr\)\)/,
  'defect grid must not force all reasons into four shrinking rows.'
)
assert.match(
  defectGridStyle[0],
  /grid-auto-rows:\s*minmax\(62px,\s*auto\)/,
  'defect grid rows must be tall enough to show labels, buttons, quantity and unit fully.'
)
assert.match(
  defectGridStyle[0],
  /align-content:\s*start/,
  'defect grid must stack visible reason rows from the top of the defect area.'
)

console.log('PASS: frontline production material layout static contract')
