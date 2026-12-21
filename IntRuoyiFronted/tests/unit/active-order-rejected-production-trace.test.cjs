const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const start = panel.indexOf('const activeOrderOperationTypeLabels:')
const end = panel.indexOf('const isApprovedReleaseFact', start)
assert.ok(start >= 0 && end > start)
const body = ts.transpileModule(panel.slice(start, end), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText
const { format, reason, ncr } = Function(`${body}; return {
  format: formatActiveOrderOperationType, reason: productionTraceReason, ncr: hasNonconformanceEvidence
}`)()

test('生产提交、驳回和补正独立展示，原因不是不合格评审或签名入口', () => {
  const submit = { operationType: 'PRODUCTION_SUBMIT', operationName: '提交生产记录：粗洗（产出 17，损耗 0）' }
  const reject = { operationType: 'PRODUCTION_REVIEW', operationName: '驳回生产记录：粗洗',
    resultStatus: 'REJECTED', reviewOpinion: '请核实弹簧损耗_1' }
  const correction = { operationType: 'PRODUCTION_CORRECTION', operationName: '补正生产记录：粗洗（产出 17，损耗 1）',
    resultStatus: 'SUCCESS', reviewOpinion: '已补记弹簧损耗' }
  for (const item of [submit, reject, correction]) {
    assert.equal(format(item), item.operationName)
    assert.equal(ncr(item), false)
  }
  assert.equal(reason(submit), '')
  assert.equal(reason(reject), '驳回原因：请核实弹簧损耗_1')
  assert.equal(reason(correction), '补正原因：已补记弹簧损耗')
  assert.equal(reason({ ...reject, resultStatus: 'SUCCESS' }), '')
  assert.equal(reason({ ...reject, reviewOpinion: ' ' }), '')
  const row = panel.match(/<tr v-if="productionTraceReason\(fact\)"[^>]*>[\s\S]*?<\/tr>/)
  assert.ok(row)
  assert.match(row[0], /\{\{ productionTraceReason\(fact\) \}\}/)
  assert.doesNotMatch(row[0], /@click|signatureId|v-html/)
})

test('不合格评审意见仍在原证据区展示', () => {
  const review = { operationType: 'NONCONFORMANCE_REVIEW_CREATE', reviewOpinion: '质量评审', signatureId: 100 }
  assert.equal(reason(review), '')
  assert.equal(ncr(review), true)
})
