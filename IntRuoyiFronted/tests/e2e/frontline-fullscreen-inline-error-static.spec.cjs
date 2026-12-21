const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const panelSource = fs
  .readFileSync(
    path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
    'utf8'
  )
  .replace(/\r\n/g, '\n')
const feedbackApiSource = fs
  .readFileSync(path.join(root, 'src/api/mes/pro/feedback/index.ts'), 'utf8')
  .replace(/\r\n/g, '\n')
const templateApiSource = fs
  .readFileSync(path.join(root, 'src/api/mes/pro/feedbackFrontlineTemplate.ts'), 'utf8')
  .replace(/\r\n/g, '\n')

const { element, declaration, assertStyle } = require('./frontline-production-panel.cjs')
const extractArrowBlock = (source, anchor) => {
  const start = source.indexOf(anchor)
  assert.ok(start >= 0, `missing arrow function: ${anchor}`)
  const arrowIndex = source.indexOf('=> {', start)
  assert.ok(arrowIndex > start, `missing arrow function body: ${anchor}`)
  const openIndex = arrowIndex + 3
  let depth = 0
  for (let index = openIndex; index < source.length; index += 1) {
    const char = source[index]
    if (char === '{') depth += 1
    if (char === '}') {
      depth -= 1
      if (depth === 0) return source.slice(openIndex + 1, index)
    }
  }
  assert.fail(`unterminated arrow function: ${anchor}`)
}

const pqc = element('frontline-pqc-entry-panel')
assert.match(
  pqc,
  /<el-alert\s+v-if="frontlineErrorMessage"\s+:title="frontlineErrorMessage"\s+type="error"\s+show-icon\s+closable\s+data-frontline-error-slot\s+@close="clearFrontlineError"/
)
const production = element('frontline-production-submit-panel')
assert.match(
  production,
  /class="frontline-inline-error-slot"\s+data-frontline-error-slot[\s\S]*role="alert"\s+aria-live="assertive"/
)
assert.match(production, /data-frontline-error-message>\{\{\s*frontlineErrorMessage\s*\}\}/)
assert.match(production, /data-frontline-error-dismiss[\s\S]*@click="clearFrontlineError"/)
assert.match(declaration('clearFrontlineError'), /frontlineErrorMessage\.value = ''/)
assert.equal(
  (panelSource.match(/data-frontline-error-slot/g) || []).length,
  2,
  'production and PQC must each render exactly one inline error slot.'
)
assert.match(
  panelSource,
  /const frontlineErrorMessage = ref\(''\)/,
  'both modes must share one component-owned error state.'
)

const showErrorBlock = extractArrowBlock(panelSource, 'const showFrontlineError =')
assert.match(
  showErrorBlock,
  /frontlineErrorMessage\.value\s*=\s*resolveErrorMessage\(error\)/,
  'the visible error boundary must preserve the real resolved error text.'
)
assert.doesNotMatch(
  showErrorBlock,
  /message\.error\(/,
  'frontline error boundary must not own errors with body-level Element Plus toasts.'
)
assert.doesNotMatch(
  panelSource,
  /showFrontlineError\([^\n]+\)\n\s*throw error/,
  'a visible frontline error must terminate the command instead of escaping into a native event handler.'
)

const productionPasswordConfirm = extractArrowBlock(
  panelSource,
  'const confirmProductionFormalSubmitConfirmation ='
)
assert.match(
  productionPasswordConfirm,
  /showFrontlineError\('请输入所选员工的电子签名凭据。'\)/,
  'missing production signature credential must use the inline error boundary.'
)
const pqcSubmitConfirm = extractArrowBlock(panelSource, 'const handleConfirmPqcSubmit =')
assert.match(
  pqcSubmitConfirm,
  /showFrontlineError\('请输入所选员工的电子签名凭据。'\)/,
  'missing PQC signature credential must use the inline error boundary.'
)
assert.doesNotMatch(
  panelSource,
  /productionSubmitFailureOpen|data-production-submit-password-failure-dialog|isProductionPasswordValidationFailure/,
  'production password errors must no longer diverge into a separate fullscreen dialog.'
)

assertStyle('.frontline-inline-error-slot', { 'min-height': '54px', 'min-width': '0' })
assertStyle('.frontline-inline-error-slot.is-visible', {
  display: 'grid',
  border: '3px solid #e85d5d',
  background: '#fff2f2'
})

for (const methodName of [
  'frontlineSubmit',
  'getFrontlineDeviceAccountProcesses',
  'getFrontlineProductionActiveOrders',
  'getFrontlinePqcActiveOrders',
  'getPqcProcesses',
  'getFrontlineEmployeeCandidates',
  'getFrontlineRuntimeConfig',
  'getFrontlinePqcEmployeeCandidates',
  'switchFrontlineActualEmployee',
  'switchFrontlinePqcActualEmployee',
  'submitFrontlinePqcInspection',
  'getFrontlinePqcSubmitReceipt'
]) {
  const methodBlock = extractArrowBlock(feedbackApiSource, `${methodName}: async`)
  assert.match(
    methodBlock,
    /ignoreErrorMessage:\s*true/,
    `${methodName} must delegate visible error ownership to the fullscreen component.`
  )
}

const catalogMethod = extractArrowBlock(templateApiSource, 'getCatalog: async')
assert.match(
  catalogMethod,
  /ignoreErrorMessage:\s*true/,
  'frontline template catalog failures must use the same in-component error boundary.'
)

console.log('PASS: production and PQC errors use the fullscreen-visible inline error zone')
