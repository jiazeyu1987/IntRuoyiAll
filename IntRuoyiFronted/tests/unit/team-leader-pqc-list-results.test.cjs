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
  'resolveSubmissionLossQuantityValue', 'resolveSubmissionLossQuantity', 'formatPqcJudgement',
  'normalizePqcSubmittedValues', 'normalizePqcItemLossQuantity', 'resolvePqcPayloadScrapQuantity',
  'toPqcItemSnapshotDetail', 'normalizePqcItemSnapshotDetails', 'resolvePqcItemSnapshotDetails',
  'resolvePqcEventItems', 'matchPqcInspectionItems', 'resolvePqcInspectionTasks',
  'resolvePqcInspectionItemItems', 'resolvePqcSampleSummary'
])
const declarations = ast.statements.filter(ts.isVariableStatement)
  .filter(s => s.declarationList.declarations.some(d => helpers.has(d.name.getText(ast))))
const code = ts.transpileModule([
  read('utils/exactIntegerJson.ts').replace('export const', 'const'),
  ...declarations.map(s => s.getText(ast)),
  'return { resolveSubmissionLossQuantity, resolvePqcSampleSummary, formatPqcJudgement }'
].join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const { resolveSubmissionLossQuantity: loss, resolvePqcSampleSummary: summary, formatPqcJudgement: result } =
  new Function('activeLeaderTab', 'displayDecimal', code)({ value: 'PQC' }, require('../helpers/decimalDisplay.cjs').displayDecimal)

function inspection(pqcResult, scrapQuantity, resultType, sampleValues) {
  return { pqcResult, submissionReviewStatus: 'PENDING', originalPayloadJson: JSON.stringify({
    scrapQuantity, pqcItemDetails: [{ itemCode: 'A', resultType, sampleValues }]
  }) }
}

test('same pending review status does not merge results or mistake failures for loss', () => {
  const passed = inspection('SUCCESS', 0, 'BOOLEAN', ['合格', '合格'])
  const mixed = inspection('FAILURE', 2, 'BOOLEAN', ['合格', '不合格', '合格'])
  assert.deepEqual([result(passed.pqcResult), summary(passed), loss(passed)], ['合格', '', '0 件'])
  assert.deepEqual([result(mixed.pqcResult), summary(mixed), loss(mixed)], ['不合格', '（1/3 件）', '2 件'])
})

test('numeric inspection keeps the formal result, sample count and missing loss distinct', () => {
  const row = inspection('FAILURE', undefined, 'NUMERIC', ['0', '2.50'])
  assert.deepEqual([result(row.pqcResult), summary(row), loss(row)], ['不合格', '2 个数据', '--'])
  assert.equal(result(undefined), '尚无判定')
})
