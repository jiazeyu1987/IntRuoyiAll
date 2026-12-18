const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const apiSource = fs.readFileSync(
  path.join(frontendRoot, 'src/api/mes/pro/feedback/index.ts'),
  'utf8'
)
const pageSource = fs.readFileSync(
  path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
)

assert.match(
  apiSource,
  /export interface FrontlinePqcTaskOptionVO \{[\s\S]*qaItemCode\?: string \| null/,
  'PQC task option must expose the QA inspection item identity.'
)
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
assert.match(
  pageSource,
  /data-pqc-row-inspection-quantity\s+@change="updatePqcRouteRowInspectionQuantity\(row, \$event\)"/
)
assert.match(pageSource, /:quantity="getPqcItemQuantity\(row.item.key, row.taskOption\)"/)
assert.match(
  declaration('pqcRouteInspectionRows'),
  /pqcTaskOptionIncludesItem\(task, sourceItem.itemCode\)/
)
const { getPqcInspectionQuantityForItem: quantity } = loadPanelFunctions(
  ['getPqcPlannedQuantityForItem', 'getPqcInspectionQuantityForItem'],
  { getPqcTaskDraft: (option) => option.draft }
)
const task = {
  draft: { itemQuantities: { A: 3 } },
  inspectionItems: [
    { itemCode: 'A', plannedInspectionQuantity: 1 },
    { itemCode: 'B', plannedInspectionQuantity: 2 }
  ]
}
assert.equal(quantity(task, 'A'), 3)
assert.equal(quantity(task, 'B'), 2)
assert.equal(quantity({ ...task, draft: {} }, 'A'), 1)
for (const invalid of [0, -1, 1.5, undefined, Number.MAX_SAFE_INTEGER + 1]) {
  task.inspectionItems[1].plannedInspectionQuantity = invalid
  assert.throws(() => quantity(task, 'B'), /B缺少冻结抽样数量/)
}
