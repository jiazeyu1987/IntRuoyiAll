const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const source = fs.readFileSync(path.join(__dirname, 'components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const script = parse(source).descriptor.scriptSetup.content
const code = script.slice(script.indexOf('const activeOrderOperationTypeLabels:'), script.indexOf('const isApprovedReleaseFact ='))
const { action, status, reason, showQa } = new Function(ts.transpileModule(code, {
  compilerOptions: { target: ts.ScriptTarget.ES2020 }
}).outputText + `
  return { action: formatActiveOrderOperationType, status: formatActiveOrderOperationResultStatus,
    reason: productionTraceReason, showQa: hasNonconformanceEvidence }
`)()

test('撤回批准与普通驳回按实际结果分开显示，不根据原因文字猜测', () => {
  const review = { operationType: 'PRODUCTION_REVIEW', operationName: '撤回生产报工批准：粗洗',
    resultStatus: 'WITHDRAWN', reviewOpinion: '复核清洗时间' }
  assert.equal(action(review), '撤回生产报工批准：粗洗')
  assert.equal(status(review.resultStatus), '已撤回批准')
  assert.equal(reason(review), '撤回原因：复核清洗时间')
  assert.equal(showQa(review), false)
  const rejected = { ...review, operationName: '驳回生产记录：粗洗', resultStatus: 'REJECTED', reviewOpinion: '请撤回错误记录' }
  assert.equal(action(rejected), '驳回生产记录：粗洗')
  assert.equal(status(rejected.resultStatus), '已拒绝')
  assert.equal(reason(rejected), '驳回原因：请撤回错误记录')
  assert.equal(reason({ ...review, resultStatus: 'SUCCESS' }), '')
})

test('检验驳回理由显示在该次复核下，不生成不合格评审卡片', () => {
  const review = { operationType: 'PQC_REVIEW', resultStatus: 'REJECTED', reviewOpinion: '核对巡检损耗' }
  assert.equal(reason(review), '驳回原因：核对巡检损耗')
  assert.equal(showQa(review), false)
  assert.equal(reason({ ...review, reviewOpinion: '' }), '')
  assert.equal(showQa({ ...review, operationType: 'NONCONFORMANCE_REVIEW_CREATE' }), true)
})

test('签名台账保留首次、更正后与旧签的业务名称和签署原文', () => {
  const folder = path.resolve(__dirname, '../../../signature-governance/components')
  const display = fs.readFileSync(path.join(folder, 'signatureRecordDisplay.ts'), 'utf8')
  const pane = parse(fs.readFileSync(path.join(folder, 'SignatureGovernanceRecordsPane.vue'), 'utf8')).descriptor.scriptSetup.content
  const functions = [
    pane.slice(pane.indexOf('const businessRecordTextReplacements:'), pane.indexOf('const recordScopeOptions =')),
    pane.slice(pane.indexOf('const isUpperCaseCode ='), pane.indexOf('const formatMappedText =')),
    pane.slice(pane.indexOf('const isLegacyApprovalSubject ='), pane.indexOf('const formatEvidenceStatusText ='))
  ].join('\n')
  const options = { compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS } }
  const helpers = new Function('exports', ts.transpileModule(display, options).outputText + '\nreturn exports')({})
  const [record, summary] = new Function('signatureCommentSummary', ts.transpileModule(functions, options).outputText +
    '\nreturn [formatBusinessRecordName, formatSignatureSummaryText]')(helpers.signatureCommentSummary)
  const original = { sourceCode: 'MES', businessRecordCode: '333695', businessRecordName: '生产报工组长驳回',
    comment: '组长驳回生产报工:PRODUCTION:333695' }
  const withdrawal = { ...original, businessRecordName: '撤回批准 #7301（生产报工）',
    comment: '组长撤回生产报工批准:PRODUCTION:333695' }
  const inspectionReviews = ['组长复核通过', '组长复核驳回', '更正后组长复核通过', '更正后组长复核驳回']
    .map((businessRecordName) => ({ ...original, businessRecordName,
      comment: `组长复核:PQC:334060:${businessRecordName.endsWith('通过') ? 'APPROVED' : 'REJECTED'}` }))
  for (const row of [original, withdrawal, ...inspectionReviews]) {
    assert.equal(record(row), row.businessRecordName)
    assert.equal(summary(row), row.comment)
  }
})
