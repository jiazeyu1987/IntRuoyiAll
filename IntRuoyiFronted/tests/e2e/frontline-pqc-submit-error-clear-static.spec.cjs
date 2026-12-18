const assert = require('node:assert/strict')
const { declaration } = require('./frontline-production-panel.cjs')
const handler = declaration('handleConfirmPqcSubmit')
const resetIndex = handler.indexOf(
  'resetPqcSubmissionDrafts(submitPayloads.map((payload) => payload.pqcTaskId), submitReceipts, submittedByName)'
)
const clearIndex = handler.indexOf('clearFrontlineError()')
assert.ok(resetIndex >= 0, 'Successful PQC submit must reset the submitted draft.')
assert.doesNotMatch(
  handler,
  /message\.success\(/,
  'Successful PQC submit must not interrupt with a success popup.'
)
assert.ok(
  handler.indexOf('await ProFeedbackApi.submitFrontlinePqcInspection(') >= 0 &&
    handler.indexOf('await ProFeedbackApi.submitFrontlinePqcInspection(') < clearIndex
)
assert.ok(
  clearIndex >= 0 && clearIndex < resetIndex,
  'Successful PQC submit must clear the old inline error before returning to work.'
)

const failureStart = handler.indexOf('if (isCurrent() && !pqcSubmitResultUncertain.value)')
const failureEnd = handler.indexOf('} finally {', failureStart)
assert.ok(failureStart >= 0 && failureEnd > failureStart, 'PQC submit failure branch is missing.')
assert.match(
  handler.slice(failureStart, failureEnd),
  /showFrontlineError\(error\)/,
  'PQC submit failures must continue to show the latest inline error.'
)

console.log('PASS: successful PQC submit clears the inline error while failures keep it visible')
