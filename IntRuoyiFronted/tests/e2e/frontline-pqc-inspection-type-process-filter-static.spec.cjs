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

const rows = blockBetween(panelSource, 'const pqcRouteInspectionRows =', 'const rows = pqcRouteInspectionRows.value')
assert.match(rows, /allSwitchablePqcProcessOptions\.value\.flatMap/)
assert.match(rows, /sourceItem\.applicableInspectionTypes\.includes\(PQC_INSPECTION_RULE_TYPES\[ruleKey\]\)/)
assert.match(rows, /process\.inspectionTypeRules\.some\(rule => rule.key === ruleKey\)/)
assert.match(rows, /ruleKey !== 'FINAL' \|\| process\.finalInspectionApplicable/)
assert.match(rows, /task\.inspectionRuleKey === ruleKey/)
assert.match(rows, /ruleKey === 'FINAL' \|\| task.businessDate === selectedPqcBusinessDate.value/)
assert.match(rows, /ruleKey !== 'PATROL'[\s\S]*task.roundNo === selectedPqcPatrolRound.value/)
assert.match(rows, /pqcTaskOptionIncludesItem\(task, sourceItem.itemCode\)/)
assert.match(rows, /\.filter\(row => row.taskOption !== undefined\)/)
assert.match(panelSource, /:data="pqcRouteInspectionRows"[\s\S]*PQC_INSPECTION_RULE_LABELS\[row.ruleKey\]/)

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
