const assert = require('node:assert/strict')
const { element, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const table = element('frontline-pqc-entry-panel')
assert.match(
  table,
  /:data="pqcRouteInspectionRows"[\s\S]*row-key="rowKey"[\s\S]*data-pqc-inspection-item-table/
)
assert.match(table, /PQC_INSPECTION_RULE_LABELS\[row.ruleKey\]/)
assert.doesNotMatch(table, /frontline-pqc-round-tabs|data-pqc-inspection-rule-tab/)
const item = { itemCode: 'A', applicableInspectionTypes: ['FIRST', 'PATROL', 'FINAL'] }
const task = (pqcTaskId, inspectionRuleKey, roundNo = 1, businessDate = '2026-08-01') => ({
  pqcTaskId,
  inspectionRuleKey,
  roundNo,
  businessDate,
  inspectionItems: [item]
})
const processRow = {
  regulationVersionId: 7,
  qaProcessId: 8,
  inspectionItems: [item],
  finalInspectionApplicable: true,
  inspectionTypeRules: [{ key: 'FIRST' }, { key: 'PATROL' }, { key: 'FINAL' }],
  pqcTaskOptions: [
    task(1, 'FIRST'),
    task(2, 'PATROL'),
    task(3, 'PATROL', 2),
    task(4, 'FINAL', 1, '2026-07-31'),
    task(5, 'FIRST', 1, '2026-07-31')
  ]
}
const ctx = {
  computed: (get) => get,
  allSwitchablePqcProcessOptions: { value: [processRow] },
  getBrowsablePqcTaskOptions: (p) => p.pqcTaskOptions,
  selectedPqcBusinessDate: { value: '2026-08-01' },
  selectedPqcPatrolRound: { value: 1 },
  activePqcTaskOptionId: {},
  mapPqcInspectionItem: (i) => i,
  getPqcRowApproval: () => undefined
}
const { pqcRouteInspectionRows: rows, PQC_INSPECTION_RULE_LABELS: labels } = loadPanelFunctions(
  [
    'PQC_INSPECTION_TYPE_LABELS',
    'PQC_INSPECTION_RULE_LABELS',
    'PQC_INSPECTION_RULE_ORDER',
    'PQC_INSPECTION_RULE_TYPES',
    'pqcTaskOptionIncludesItem',
    'pqcRouteInspectionRows'
  ],
  ctx
)
assert.deepEqual(
  Array.from(rows(), (row) => labels[row.ruleKey]),
  ['首检', '巡检', '末检']
)
assert.deepEqual(
  Array.from(rows(), (row) => row.rowKey),
  ['7:8:A:FIRST:1', '7:8:A:PATROL:2', '7:8:A:FINAL:4']
)
ctx.selectedPqcPatrolRound.value = 2
processRow.finalInspectionApplicable = false
assert.deepEqual(
  Array.from(rows(), (row) => row.taskOption.pqcTaskId),
  [1, 3]
)
processRow.inspectionTypeRules.shift()
assert.deepEqual(
  Array.from(rows(), (row) => row.ruleKey),
  ['PATROL']
)
ctx.selectedPqcPatrolRound.value = 3
assert.equal(rows().length, 0)
ctx.selectedPqcPatrolRound.value = 1
item.applicableInspectionTypes = ['FIRST']
assert.equal(rows().length, 0)
