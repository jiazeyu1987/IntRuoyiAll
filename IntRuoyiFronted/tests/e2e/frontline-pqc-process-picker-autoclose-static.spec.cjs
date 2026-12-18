const assert = require('node:assert/strict')
const { declaration } = require('./frontline-production-panel.cjs')
const processBlock = declaration('handleSelectProcess')
assert.match(
  processBlock,
  /const shouldClosePickerImmediately = true/,
  'process picker selection must close immediately for both production and PQC modes.'
)
assert.doesNotMatch(
  processBlock,
  /const shouldClosePickerImmediately = !isPqcMode\.value/,
  'PQC process picker must not wait for async task or employee context loading before closing.'
)

const requestTokenIndex = processBlock.indexOf('++processSelectionRequestId')
const closeGuardIndex = processBlock.indexOf('if (shouldClosePickerImmediately)')
const closeIndex = processBlock.indexOf('closePicker()', closeGuardIndex)
const pqcSelectIndex = processBlock.indexOf(
  'await selectFrontlinePqcProcess(deviceState, selectedProcess)'
)
const productionSelectIndex = processBlock.indexOf(
  'await selectFrontlineProcess(deviceState, selectedProcess)'
)
const employeeSelectIndex = processBlock.indexOf('await handleSelectEmployee(initialEmployee)')

assert.ok(requestTokenIndex >= 0, 'process selection must keep a stale request guard token.')
assert.ok(closeIndex >= 0, 'process selection must close the picker.')
assert.ok(pqcSelectIndex >= 0, 'PQC process selection must still call the formal PQC selector.')
assert.ok(
  productionSelectIndex >= 0,
  'production process selection must still call the formal selector.'
)
assert.ok(
  employeeSelectIndex >= 0,
  'process selection must still enter the formal employee/template flow.'
)
assert.ok(
  closeIndex < pqcSelectIndex,
  'PQC process picker must close before awaiting PQC task or employee candidate loading.'
)
assert.ok(
  closeIndex < productionSelectIndex,
  'production process picker must continue closing before runtime config loading.'
)
assert.ok(
  closeIndex < employeeSelectIndex,
  'process picker must close before default employee or template switching.'
)

assert.match(
  processBlock,
  /const selectedRuleKey = targetPqcRow\?\.ruleKey \?\? selectedPqcInspectionRuleKey\.value[\s\S]*!hasBrowsablePqcTaskForRule\(process, selectedRuleKey\)[\s\S]*showFrontlineError[\s\S]*return/
)
assert.match(
  processBlock,
  /selectionRequestId === processSelectionRequestId &&\s*deviceState.selectedActiveOrder === selectedOrder && toRaw\(deviceState.selectedProcess\) === toRaw\(selectedProcess\)/
)
assert.match(
  processBlock,
  /if \(!isCurrentProcessSelection\(\)\) return\s*applyProcessToContext\(selectedProcess\)/
)
assert.match(
  processBlock,
  /applyPqcInspectionRowContext\(targetPqcRow\)[\s\S]*applyPqcTaskSnapshotToDraft\(selectedProcess\)/
)
assert.match(
  processBlock,
  /catch \(error\) \{\s*if \(selectionRequestId === processSelectionRequestId &&\s*deviceState.selectedActiveOrder === selectedOrder\) throw error/
)
