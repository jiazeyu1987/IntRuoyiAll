const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const panelSource = fs
  .readFileSync(
    path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
    'utf8'
  )
  .replace(/\r\n/g, '\n')

const blockBetween = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.ok(start >= 0, `missing start token: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.ok(end > start, `missing end token after ${startToken}: ${endToken}`)
  return source.slice(start, end)
}

const dailyProcessBlock = blockBetween(
  panelSource,
  'data-pqc-daily-process-table',
  'data-pqc-inspection-rule-selector'
)

assert.doesNotMatch(
  dailyProcessBlock,
  /pqcInspectionTypeTabs|data-pqc-inspection-rule-tab/,
  'The daily production-process table must remain separate from inspection rule selection.'
)

const ruleSelectorBlock = blockBetween(
  panelSource,
  'data-pqc-inspection-rule-selector',
  'data-frontline-pqc-inspection-content'
)
const selectorSource = fs.readFileSync(
  path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlinePqcInspectionTypeSelector.vue'),
  'utf8'
)

assert.match(
  ruleSelectorBlock,
  /data-pqc-inspection-rule-selector/,
  'The inspection rule selector must live in its own standard page panel.'
)
assert.match(
  ruleSelectorBlock,
  /:tabs="pqcInspectionTypeTabs"/,
  'Inspection rule buttons must still be rendered from formal task options.'
)
assert.match(
  selectorSource,
  /:key="tab\.ruleKey"/,
  'Inspection rule buttons must use FIRST/PATROL/FINAL as stable keys.'
)
assert.match(
  selectorSource,
  /:class="\{ active: selectedRuleKey === tab\.ruleKey \}"/,
  'The active button must follow the independent selected inspection rule, not the current process default.'
)
assert.match(
  ruleSelectorBlock,
  /@select-rule="selectPqcInspectionRule"/,
  'Clicking a rule button must select a rule key before resolving the target process.'
)
assert.doesNotMatch(
  ruleSelectorBlock,
  /data-pqc-task-option|selectPqcInspectionTaskOption|tab\.pqcTaskId/,
  'The independent rule selector must not bind clicks or DOM identity to one current-process task id.'
)

assert.match(
  panelSource,
  /const selectedPqcInspectionRuleKey = ref<FrontlinePqcInspectionRuleKey>\(\)/,
  'The page must keep inspection rule selection in an independent state ref.'
)
assert.match(
  panelSource,
  /const hasBrowsablePqcTaskForRule = \([\s\S]*process: FrontlinePqcProcessVO[\s\S]*ruleKey: FrontlinePqcInspectionRuleKey[\s\S]*getPqcTaskOptionsByRule\(process, ruleKey\)\.length > 0/,
  'Process eligibility must be tested by formal inspectionRuleKey.'
)
assert.match(
  panelSource,
  /const findFirstPqcProcessForInspectionRule = \([\s\S]*hasBrowsablePqcTaskForRule\(process, ruleKey\)/,
  'Selecting a rule must be able to jump to the first process supporting that rule.'
)
assert.match(
  panelSource,
  /const filteredPqcProcessOptions = computed\(\(\) => \{[\s\S]*selectedPqcInspectionRuleKey\.value[\s\S]*hasBrowsablePqcTaskForRule\(process, ruleKey\)/,
  'PQC process picker and navigation must use the selected inspection rule as filter context.'
)
assert.match(
  panelSource,
  /isPqcMode\.value\s*\?\s*filteredPqcProcessOptions\.value\s*:\s*switchableProcessOptions\.value/,
  'The process picker must show only rule-eligible PQC processes while leaving production untouched.'
)
assert.match(
  panelSource,
  /const selectedPqcProcessIndex = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\.findIndex/,
  'PQC left/right navigation must resolve the current process inside the filtered process list.'
)
assert.match(
  panelSource,
  /const previousPqcProcess = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\[selectedIndex - 1\]/,
  'The previous PQC arrow must only target the previous process eligible for the selected rule.'
)
assert.match(
  panelSource,
  /const nextPqcProcess = computed\(\(\) => \{[\s\S]*filteredPqcProcessOptions\.value\[selectedIndex \+ 1\]/,
  'The next PQC arrow must only target the next process eligible for the selected rule.'
)
assert.match(
  panelSource,
  /const selectPqcInspectionRule = async \(ruleKey: FrontlinePqcInspectionRuleKey, patrolRound\?: number\) => \{[\s\S]*selectedPqcInspectionRuleKey\.value = ruleKey[\s\S]*findFirstPqcProcessForInspectionRule/,
  'Rule selection must set the independent rule first and then resolve the target process.'
)
assert.match(
  panelSource,
  /showFrontlineError\(`当前工序没有可执行的\$\{PQC_INSPECTION_RULE_LABELS\[selectedRuleKey\]\}任务。`\)[\s\S]*return/,
  'Bypassed process selection must reject processes that do not support the selected rule instead of changing the rule.'
)
assert.doesNotMatch(
  panelSource,
  /const nextRuleKey = findFirstPqcInspectionRuleKey\(\[process\]\)[\s\S]*selectedPqcInspectionRuleKey\.value = nextRuleKey/,
  'Process selection must not rebase the selected inspection rule to fit the target process.'
)
assert.match(
  panelSource,
  /const applyPqcTaskSnapshotToDraft = \([\s\S]*selectedPqcInspectionRuleKey\.value[\s\S]*getPqcTaskOptionForRule/,
  'Changing process must preserve the selected rule and bind the same-rule task in the new process.'
)
assert.doesNotMatch(
  panelSource,
  /PQC_INSPECTION_RULE_TYPES\[ruleKey\] === 'PATROL'[\s\S]*hasExecutablePqcTaskForRule/,
  'Patrol rounds must retain their task identity when filtering eligible processes.'
)

console.log('frontline-pqc-inspection-type-process-filter-static: PASS')
