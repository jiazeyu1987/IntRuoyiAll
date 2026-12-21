const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const read = (filePath) => fs.readFileSync(filePath, 'utf8').replace(/\r\n/g, '\n')

const viewSource = read(
  path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
)
const feedbackApiSource = read(path.join(frontendRoot, 'src/api/mes/pro/feedback/index.ts'))

const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
assert.match(
  feedbackApiSource,
  /pqcTaskOptions: FrontlinePqcTaskOptionVO\[\]/,
  'PQC process API type must expose formal task options for switching.'
)
assert.match(
  viewSource,
  /type InspectionType = 'FIRST' \| 'PATROL' \| 'FINAL'/,
  'One-line PQC page must support configured FIRST/PATROL/FINAL inspection types.'
)
assert.match(
  viewSource,
  /const PQC_INSPECTION_RULE_LABELS: Record<FrontlinePqcInspectionRuleKey, string> = \{[\s\S]*FINAL:\s*(?:'末检'|PQC_INSPECTION_TYPE_LABELS\.FINAL)/,
  'PQC page must render FINAL when a formal final-inspection task exists.'
)
assert.doesNotMatch(
  viewSource,
  /@click="selectPqcInspectionType\('FINAL'\)"/,
  'One-line PQC page must not hard-code a FINAL button outside formal task options.'
)
assert.match(
  declaration('pqcRouteInspectionRows'),
  /ruleKey !== 'FINAL' \|\| process.finalInspectionApplicable/
)
assert.match(
  declaration('activatePqcInspectionRow'),
  /handleSelectProcess\(process, false, row\)[\s\S]*applyPqcInspectionRowContext\(row\)[\s\S]*task.pqcTaskId === option.pqcTaskId[\s\S]*applyPqcTaskOptionToSelectedProcess\(currentOption\)/
)
const state = {
  selectedPqcInspectionRuleKey: {},
  selectedPqcPatrolRound: {},
  selectedPqcInspectionKey: {}
}
const { applyPqcInspectionRowContext: select } = loadPanelFunctions(
  ['applyPqcInspectionRowContext'],
  state
)
select({ ruleKey: 'PATROL', taskOption: { roundNo: 3 }, item: { key: 'A' } })
assert.equal(state.selectedPqcPatrolRound.value, 3)
select({ ruleKey: 'FINAL', item: { key: 'B' } })
assert.equal(state.selectedPqcInspectionRuleKey.value, 'FINAL')
assert.equal(state.selectedPqcInspectionKey.value, 'B')
