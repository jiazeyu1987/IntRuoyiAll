const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const read = file => fs.readFileSync(path.join(__dirname, '../../src', file), 'utf8')
const script = parse(read('views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('leader.ts', script, ts.ScriptTarget.Latest, true)
const helpers = new Set([
  'isRecord', 'parsePqcOriginalPayload', 'resolvePqcPayloadPair', 'isPqcSubmissionRow',
  'readSubmissionNestedRecord', 'readSubmissionPayloadValue', 'formatSubmissionQuantity',
  'resolveSubmissionCompletionQuantity', 'resolveSubmissionLossQuantityValue',
  'resolveSubmissionLossQuantity', 'submissionInputLossItems', 'formatPqcJudgement',
  'normalizePqcSubmittedValues', 'normalizePqcItemLossQuantity', 'resolvePqcPayloadScrapQuantity',
  'toPqcItemSnapshotDetail', 'normalizePqcItemSnapshotDetails', 'resolvePqcItemSnapshotDetails',
  'resolvePqcEventItems', 'matchPqcInspectionItems', 'resolvePqcInspectionTasks',
  'flattenPqcInspectionItems', 'resolvePqcInspectionTypeText', 'formatPqcProductionQuantity',
  'resolvePqcInspectionItemItems', 'resolvePqcSampleSummary'
])
const declarations = ast.statements.filter(ts.isVariableStatement)
  .filter(s => s.declarationList.declarations.some(d => helpers.has(d.name.getText(ast))))
const code = ts.transpileModule([
  read('utils/exactIntegerJson.ts').replace('export const', 'const'),
  read('views/mes/pro/processpool/components/pqcInspectionReview.ts')
    .replace(/^import .*$/gm, '').replace(/^export /gm, ''),
  ...declarations.map(s => s.getText(ast)),
  'return { formatSubmissionQuantity, resolveSubmissionCompletionQuantity, resolveSubmissionLossQuantity, resolvePqcSampleSummary, formatPqcJudgement, resolvePqcInspectionTasks, flattenPqcInspectionItems, formatPqcProductionQuantity }'
].join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const createHelpers = new Function('activeLeaderTab', 'displayDecimal', code)
const { displayDecimal } = require('../helpers/decimalDisplay.cjs')
const { resolveSubmissionLossQuantity: loss, resolvePqcSampleSummary: summary, formatPqcJudgement: result } =
  createHelpers({ value: 'PQC' }, displayDecimal)

test('PQC review keeps inspection type and round visible beside the item', () => {
  const columns = ast.statements.filter(ts.isVariableStatement)
    .flatMap(s => [...s.declarationList.declarations])
    .find(d => d.name.getText(ast) === 'pqcSubmissionDefaultColumns')
  const defaults = Function('return ' + columns.initializer.getText(ast))()
  const task = defaults[defaults.findIndex(c => c.key === 'inspectionItems') + 1]
  assert.equal(task.key, 'inspectionTask')
  assert.equal(task.hideable, false)
  const template = parse(read('views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')).descriptor.template.content
  const itemEnd = template.indexOf('</el-table-column>', template.indexOf('prop="inspectionItems"'))
  const nextColumn = template.slice(itemEnd + '</el-table-column>'.length).split('</el-table-column>')[0]
  assert.match(nextColumn, /prop="inspectionTask"/)
  assert.match(nextColumn, /resolvePqcInspectionTypeText\(row.inspectionType\)/)
  assert.match(nextColumn, /row.roundNo/)
})

test('production report and history show 支 for all four quantities and preserve missing values', () => {
  const production = createHelpers({ value: 'PRODUCTION' }, displayDecimal)
  const row = {
    originalPayloadJson: JSON.stringify({ outputQuantity: 273, lossQuantity: 0 }),
    workOrderQuantity: 3819,
    processReportedQuantity: '3819.00'
  }
  assert.equal(production.resolveSubmissionCompletionQuantity(row), '273 支')
  assert.equal(production.formatSubmissionQuantity(row.workOrderQuantity), '3819 支')
  assert.equal(production.formatSubmissionQuantity(row.processReportedQuantity), '3819.00 支')
  assert.equal(production.resolveSubmissionLossQuantity(row), '0 支')
  assert.equal(production.formatSubmissionQuantity(null), '--')
})

test('PQC detail uses the submitted sampling lot size and distinguishes grouped rounds', () => {
  const { resolvePqcInspectionTasks, formatPqcProductionQuantity } = createHelpers({ value: 'PQC' }, displayDecimal)
  const quantity = row => formatPqcProductionQuantity(resolvePqcInspectionTasks(row))
  const snapshot = (roundNo, inspectionTotal) => JSON.stringify({
    inspectionType: 'PATROL', roundNo, inspectionTotal, actualInspectionQuantity: 125, scrapQuantity: 2
  })
  const row = { workOrderQuantity: 5000, originalPayloadJson: snapshot(1, 1800) }
  assert.equal(quantity(row), '1800 支')
  assert.equal(quantity({ ...row, originalPayloadJson: snapshot(1) }), '--')
  const grouped = second => quantity({ ...row, groupedOriginalPayloadJsons: [row.originalPayloadJson, snapshot(2, second)] })
  assert.equal(grouped(1800), '1800 支')
  assert.equal(grouped(900), '巡检 / 第 1 轮：1800 支；巡检 / 第 2 轮：900 支')
  assert.equal(grouped(undefined), '巡检 / 第 1 轮：1800 支；巡检 / 第 2 轮：--')
})

function inspection(pqcResult, scrapQuantity, resultType, sampleValues) {
  return { pqcResult, submissionReviewStatus: 'PENDING', originalPayloadJson: JSON.stringify({
    scrapQuantity, pqcItemDetails: [{ itemCode: 'A', resultType, sampleValues }]
  }) }
}

test('PQC approval and history keep each resubmission time separate from its first submission', () => {
  const { resolvePqcInspectionTasks, flattenPqcInspectionItems } = createHelpers({ value: 'PQC' }, displayDecimal)
  const first = '2026-12-21 18:42:11'
  const current = '2026-12-21 18:43:44'
  const source = inspection('SUCCESS', 2, 'BOOLEAN', ['合格'])
  const rows = flattenPqcInspectionItems([
    ...resolvePqcInspectionTasks({ ...source, id: 1, submittedAt: current, initialSubmittedAt: first }),
    ...resolvePqcInspectionTasks({ ...source, id: 2, submittedAt: first, submissionReviewStatus: 'APPROVED' })
  ])
  assert.deepEqual(rows.map(row => [row.submittedAt, row.initialSubmittedAt]), [[current, first], [first, undefined]])
  const template = parse(read('views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')).descriptor.template.content
  const review = parse(read('views/mes/pro/processpool/components/PqcInspectionReviewTable.vue')).descriptor.template.content
  assert.match(template, /首次提交 {{ formatDateTime\(row.initialSubmittedAt\) }}/)
  assert.match(review, /首次提交 {{ formatDateTimeValue\(row.initialSubmittedAt\) }}/)
  assert.match(template, /首次提交 {{ formatDateTime\(detail.initialSubmittedAt\) }}/)
})

test('same pending review status does not merge results or mistake failures for loss', () => {
  const passed = inspection('SUCCESS', 0, 'BOOLEAN', ['合格', '合格'])
  const mixed = inspection('FAILURE', 2, 'BOOLEAN', ['合格', '不合格', '合格'])
  assert.deepEqual([result(passed.pqcResult), summary(passed), loss(passed)], ['合格', '', '0 支'])
  assert.deepEqual([result(mixed.pqcResult), summary(mixed), loss(mixed)], ['不合格', '（1/3 支）', '2 支'])
})

test('numeric inspection keeps the formal result, sample count and missing loss distinct', () => {
  const row = inspection('FAILURE', undefined, 'NUMERIC', ['0', '2.50'])
  assert.deepEqual([result(row.pqcResult), summary(row), loss(row)], ['不合格', '2 个数据', '--'])
  assert.equal(result(undefined), '尚无判定')
})
