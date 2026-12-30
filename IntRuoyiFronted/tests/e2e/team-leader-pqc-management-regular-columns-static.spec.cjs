const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const pagePath = path.join(
  frontendRoot,
  'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'
)
const page = fs.readFileSync(pagePath, 'utf8').replace(/\r\n/g, '\n')

const extractConstArray = (constName) => {
  const start = page.indexOf(`const ${constName}`)
  const arrayStart = page.indexOf('[', page.indexOf('=', start))
  const end = page.indexOf('\n]', arrayStart)
  assert.ok(start >= 0 && arrayStart > start && end > arrayStart, `${constName} must be declared.`)
  return page.slice(arrayStart, end + 2)
}

const extractColumnPairs = (arraySource) =>
  [...arraySource.matchAll(/\{\s*key:\s*'([^']+)'[\s\S]*?label:\s*'([^']+)'/g)].map(
    ([, key, label]) => ({ key, label })
  )

const pqcDefaultColumns = extractConstArray('pqcSubmissionDefaultColumns')
const pqcPairs = extractColumnPairs(pqcDefaultColumns)
const businessPairs = pqcPairs.filter((column) => column.key !== 'operation')
const expectedBusinessPairs = [
  ['submittedAt', '提交时间'],
  ['employeeUser', 'PQC检验员'],
  ['process', '工序'],
  ['inspectionItems', '检验项目'],
  ['inspectionTask', '检验类型/轮次'],
  ['workOrder', '生产订单'],
  ['completionQuantity', '检验数量'],
  ['lossQuantity', '损耗数量'],
  ['pqcResult', '检验结果'],
  ['product', '产品']
]

assert.deepEqual(
  businessPairs.map((column) => [column.key, column.label]),
  expectedBusinessPairs,
  'PQC管理应在工序后默认显示检验项目，保留损耗数量和检验结果。'
)
assert.match(
  pqcDefaultColumns,
  /key:\s*'operation'[\s\S]*label:\s*'操作'[\s\S]*hideable:\s*false/,
  'PQC管理必须保留不可隐藏的操作列用于进入详情。'
)

assert.match(
  page,
  /isSubmissionColumnVisible\('inspectionItems'\)"\s+label="检验项目"\s+prop="inspectionItems"[\s\S]*?row\.pqcLine\.item\.displayItemName/,
  '检验项目列应展示该行提交的项目明细。'
)
assert.match(extractConstArray('pqcFormHistoryDefaultColumns'), /column.key !== 'inspectionItems'/)

const detailOnlyKeys = [
  'lossBreakdown',
  'equipmentSnapshot',
  'selectedDevice',
  'equipmentNumber',
  'acceptanceStandard',
  'inspectionMethod',
  'inspectionJudgement',
  'parameterSnapshot',
  'deviceParameterReadings'
]
for (const key of detailOnlyKeys) {
  assert.doesNotMatch(
    pqcDefaultColumns,
    new RegExp(`key:\\s*'${key}'`),
    `${key} must be removed from the PQC管理 regular default columns.`
  )
}

assert.match(page, /prop="lossQuantity"[\s\S]*?resolveSubmissionLossQuantity\(row\)/)
assert.match(page, /prop="pqcResult"[\s\S]*?formatPqcJudgement\(resolvePqcListJudgement\(row\)\)[\s\S]*?resolvePqcSampleSummary\(row\)/)
assert.match(page, /key: 'pqcResult',\s*label: '检验结果',\s*type: 'select',[\s\S]*?value: 'SUCCESS'[\s\S]*?value: 'FAILURE'/)

assert.match(page, /:row-key="submissionTableRowKey"\s+:span-method="submissionCellSpan"/)
assert.match(page, /:selectable="canBatchApproveSubmission"/)
assert.match(page, /isSubmissionHead\(row\) && canReviewSubmission\(row\)/)
assert.match(page, /@selection-change="selectedApprovalRows = \$event.filter\(canBatchApproveSubmission\).map\(submissionEvent\)"/)
assert.match(page, /@click="openReview\(submissionEvent\(row\)\)"/)

const detailTabMarker = 'data-pqc-leader-detail-tab'
const detailMarkerIndex = page.indexOf(detailTabMarker)
assert.ok(detailMarkerIndex >= 0, 'PQC详情页签必须存在。')
const detailStart = page.lastIndexOf('<ContentWrap', detailMarkerIndex)
const detailEnd = page.indexOf('</ContentWrap>', detailMarkerIndex)
assert.ok(detailStart >= 0 && detailEnd > detailStart, 'PQC详情页签内容块必须可定位。')
const detailBlock = page.slice(detailStart, detailEnd)

assert.match(detailBlock, /<PqcInspectionReviewTable\s+:detail="detail"/)
const reviewTable = fs.readFileSync(
  path.join(path.dirname(pagePath), 'components/PqcInspectionReviewTable.vue'), 'utf8'
)
assert.doesNotMatch(reviewTable, /PQC项目明细|本次签名涉及|当前为只读查看/)
assert.doesNotMatch(detailBlock, /data-pqc-detail-open-signature|全项复核完成，电子签名/)
for (const label of ['检验项目', '检验设备', '检验数量（支）', '检验方法 / 标准', '判定']) {
  assert.ok(reviewTable.includes('label="' + label + '"'), 'PQC详情必须继续显示' + label)
}
assert.doesNotMatch(reviewTable, /<el-table-column\b[^>]*label="(?:检验结果|签名范围)"/)
assert.match(reviewTable, /row\.selectedEquipmentNumber/)
assert.match(reviewTable, /row\.inspectionMethod/)
assert.match(reviewTable, /formatPqcReviewStandard\(row\)/)
const quantityColumn = reviewTable.match(/<el-table-column label="检验数量（支）"[\s\S]*?<\/el-table-column>/)[0]
assert.match(quantityColumn, /<el-popover\s+trigger="click"[\s\S]*?#reference[\s\S]*?row\.sampleValues\.length/)
assert.match(quantityColumn, /<FrontlinePqcSampleResults\s+:values="row\.sampleValues"/)
assert.match(quantityColumn, /v-if="row\.inSignature && !readonly"[^>]*>\s*<el-checkbox[\s\S]*?@change="toggle\(row\.key, \$event\)"/)
assert.match(quantityColumn, /<slot v-if="complete" name="signature" :record="detail">\s*<\/slot>[\s\S]*?<\/el-popover>/)
assert.match(detailBlock, /#signature="[^{]*\{ record \}"[\s\S]*?canReviewSubmission\(record\)[\s\S]*?mes:pro-process-pool-team-leader:review[\s\S]*?@click="openReview\(record\)"/)

console.log('PASS: PQC管理列表保留检验结果，详情隐藏检验结果和签名范围列，点击检验数量可核对样本')
