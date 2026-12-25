const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const pagePath = path.join(root, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const page = fs.readFileSync(pagePath, 'utf8').replace(/\r\n/g, '\n')

function indexOfRequired(source, needle) {
  const index = source.indexOf(needle)
  assert.ok(index >= 0, `${needle} must exist.`)
  return index
}

function extractColumn(source, prop) {
  const propNeedle = `prop="${prop}"`
  const propIndex = indexOfRequired(source, propNeedle)
  const start = source.lastIndexOf('<el-table-column', propIndex)
  assert.ok(start >= 0, `${prop} column must start with el-table-column.`)
  const end = source.indexOf('</el-table-column>', propIndex)
  assert.ok(end > propIndex, `${prop} column must close.`)
  return source.slice(start, end + '</el-table-column>'.length)
}

function extractArray(source, name) {
  const start = indexOfRequired(source, `const ${name}: UserTableColumnDefinition[] = [`)
  const end = source.indexOf(']\n', start)
  assert.ok(end > start, `${name} array must close.`)
  return source.slice(start, end)
}

const processColumnIndex = indexOfRequired(page, 'prop="process"')
const workplaceColumnIndex = indexOfRequired(page, 'prop="clearanceWorkplace"')
const materialColumnIndex = indexOfRequired(page, 'prop="clearanceMaterial"')
const cleaningColumnIndex = indexOfRequired(page, 'prop="clearanceCleaning"')
const workOrderColumnIndex = indexOfRequired(page, 'prop="workOrder"')

assert.ok(
  processColumnIndex < workplaceColumnIndex &&
    workplaceColumnIndex < materialColumnIndex &&
    materialColumnIndex < cleaningColumnIndex &&
    cleaningColumnIndex < workOrderColumnIndex,
  'report table columns must be ordered as 工序、清场、物料、清洁、生产订单.'
)

for (const [prop, label, key] of [
  ['clearanceWorkplace', '清场', 'workplace'],
  ['clearanceMaterial', '物料', 'material'],
  ['clearanceCleaning', '清洁', 'cleaning']
]) {
  const column = extractColumn(page, prop)
  assert.match(column, new RegExp(`label="${label}"`), `${label} column label must be stable.`)
  assert.match(
    column,
    new RegExp(`isSubmissionColumnVisible\\('${prop}'\\)`),
    `${label} column must honor table column visibility.`
  )
  assert.match(
    column,
    new RegExp(`resolveProductionClearanceConfirmationText\\(row, '${key}'\\)`),
    `${label} column must render from the submitted clearance snapshot key.`
  )
}

const managementColumns = extractArray(page, 'productionSubmissionDefaultColumns')
assert.match(page, /const formatSubmissionQuantity =[^]*?return `\$\{displayDecimal\(String\(value\)\.trim\(\)\)\} 支`/)
const quantityColumns = [
  ['reportQuantity', '报工数量', 'resolveSubmissionCompletionQuantity(row)'],
  ['workOrderQuantity', '订单总量', 'formatSubmissionQuantity(row.workOrderQuantity)'],
  ['processReportedQuantity', '工单历次累计报工', 'formatSubmissionQuantity(row.processReportedQuantity)'],
  ['reportLossQuantity', '损耗量', 'resolveSubmissionLossQuantity(row)']
]
const managementOrder = ['process', ...quantityColumns.map(([key]) => key), 'workOrder']
  .map((key) => indexOfRequired(managementColumns, `key: '${key}'`))
assert.deepEqual([...managementOrder].sort((a, b) => a - b), managementOrder)
for (const [key, label, renderer] of quantityColumns) {
  const column = extractColumn(page, key)
  assert.ok(column.includes(`label="${label}"`))
  assert.ok(column.includes(`isSubmissionColumnVisible('${key}')`))
  assert.ok(column.includes(renderer))
}
for (const key of ['clearanceWorkplace', 'clearanceMaterial', 'clearanceCleaning', 'reportAllocations']) {
  assert.ok(!managementColumns.includes(`key: '${key}'`), `${key} must be hidden in report management and its column picker.`)
}
const managementTemplateOrder = ['process', ...quantityColumns.map(([key]) => key), 'workOrder']
  .map((key) => indexOfRequired(page, `prop="${key}"`))
assert.deepEqual([...managementTemplateOrder].sort((a, b) => a - b), managementTemplateOrder)

// History shows the same quantities and retains its review metadata.
const defaultColumns = extractArray(page, 'productionReportHistoryDefaultColumns')
const defaultOrder = ['process', ...quantityColumns.map(([key]) => key), 'workOrder']
  .map((key) => indexOfRequired(defaultColumns, `key: '${key}'`))
assert.deepEqual(
  [...defaultOrder].sort((a, b) => a - b),
  defaultOrder,
  'production history must show the same quantity order as report management.'
)
for (const key of ['clearanceWorkplace', 'clearanceMaterial', 'clearanceCleaning', 'reportAllocations']) {
  assert.ok(!defaultColumns.includes(`key: '${key}'`), `${key} must be hidden in history and its column picker.`)
}
const historyActions = extractColumn(page, 'operation')
assert.match(historyActions, /v-if="isProductionReportHistoryTab && resolveRows\(submissionList\)\.some\(row => canWithdrawProductionApproval\(row\) \|\| canCloseWrongEmployeeReturn\(row\)\)"/)
assert.doesNotMatch(historyActions, /openReview\(|openProductionApprove\(/)
assert.match(defaultColumns, /key: 'operation',[^\n]*hideable: false, business: false/)
for (const key of ['approvedBy', 'approvedAt', 'reviewStatus', 'reviewRemark']) {
  assert.ok(defaultColumns.includes(`key: '${key}'`))
}
const pqcColumns = extractArray(page, 'pqcSubmissionDefaultColumns')
for (const [key] of quantityColumns) {
  assert.ok(defaultColumns.includes(`key: '${key}'`))
  assert.ok(!pqcColumns.includes(`key: '${key}'`))
}
assert.match(page, /showProductionReportModule\.value \|\| showProductionReportHistoryModule\.value/)

assert.match(
  page,
  /type ProductionClearanceConfirmationColumnKey = 'workplace' \| 'material' \| 'cleaning'/,
  'clearance column keys must match the three frontline production confirmations.'
)
assert.match(
  page,
  /const resolveProductionClearanceConfirmationText = \([\s\S]*rootPayload\?\.clearanceConfirmations[\s\S]*item\.key === key[\s\S]*confirmation\.confirmed === true[\s\S]*'已选'[\s\S]*confirmation\.confirmed === false[\s\S]*'未选'[\s\S]*'--'/,
  'clearance columns must parse originalPayloadJson clearanceConfirmations and avoid defaulting missing snapshots.'
)

console.log('PASS: report management and history show quantities and retain review metadata')
