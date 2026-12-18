const assert = require('node:assert/strict')
const { panel, element, declaration, assertStyle } = require('./frontline-production-panel.cjs')

const submit = element('frontline-production-submit-panel')
assert.match(
  submit,
  /data-frontline-error-slot[\s\S]*role="alert"[\s\S]*data-frontline-error-message>\{\{ frontlineErrorMessage \}\}/
)
assert.match(submit, /data-frontline-error-dismiss[\s\S]*@click="clearFrontlineError"/)
assertStyle('.frontline-production-submit-panel .frontline-inline-error-slot.is-visible', {
  'grid-column': '1 / -1',
  'grid-row': '2'
})
assert.doesNotMatch(
  panel,
  /data-production-submit-password-failure-dialog|productionSubmitFailureOpen|productionSubmitFailureText/
)
const handler = declaration('handleProductionFormalSubmit')
assert.doesNotMatch(
  handler,
  /isProductionPasswordValidationFailure|openProductionSubmitFailureDialog/
)
assert.match(
  handler,
  /await ProFeedbackApi\.frontlineSubmit\(formalPayload, \{ isRequestContextCurrent: isCurrent,[\s\S]*catch \(error\) \{\s*if \(isCurrent\(\)\) showFrontlineError\(writeSucceeded \? `[^`]+` : error\)\s*\} finally \{[\s\S]*if \(isCurrent\(\)\) \{ payloadLoading\.value = false; productionActionInProgress\.value = false \}/,
  'Surface the original write failure only for the current submission, and release loading.'
)
assert.match(
  declaration('showFrontlineError'),
  /frontlineErrorMessage\.value = resolveErrorMessage\(error\)/
)
assert.match(
  declaration('handleValidate'),
  /await handleProductionFormalSubmit\(\)\s*\} catch \(error\) \{\s*showFrontlineError\(error\)/
)
assert.match(
  declaration('confirmProductionFormalSubmitConfirmation'),
  /if \(!productionSignaturePassword\.value\.trim\(\)\) \{\s*showFrontlineError\('请输入所选员工的电子签名凭据。'\)\s*return\s*\}/,
  'Missing credentials must stop confirmation and use the same error zone.'
)
