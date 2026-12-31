const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const vm = require('node:vm')
const ts = require('typescript')
const { compile, computed, h } = require('vue')
const { renderToString } = require('vue/server-renderer')

const signatureEvidence = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/signature-governance/components/signatureRecordEvidence.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureEvidence)

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
function section(start, end) {
  const from = source.indexOf(start)
  const to = source.indexOf(end, from)
  assert.ok(from >= 0 && to > from, start)
  return source.slice(from, to)
}
const script = ts.transpile([
  section('const formatActiveOrderSignatureCellText =', 'const openActiveOrderSignatureRecord ='),
  section('const resolveSummarySignatureTime =', 'const resolveLatestProductionSubmitterSignature ='),
  section('const resolveLossProductionSignatures =', 'const summaryProcessPersonnelRows ='),
  section('const resolvePqcReviewStatusText =', 'const resolvePqcInspectionTypeText ='),
  section('const resolveLatestSignature =', 'type ActiveOrderDetailReplenishmentMaterialRow'),
  'Object.assign(globalThis, { pqcLossReportRows, formatActiveOrderSignatureCellText })'
].join('\n'), { target: ts.ScriptTarget.ES2022 })
const row = source.match(/<tr\s+v-for="row in pqcLossReportRows"[\s\S]*?<\/tr>/)[0]
const render = compile(`<table><tbody>${row}</tbody></table>`)
const reviewer = { signatureId: '23', signerName: '复核甲', signedAt: '2026-12-26T10:30:15', completedAt: '2026-12-25T08:20:01' }

async function lossRow(reviewStatuses, extra = {}) {
  const submission = {
    scrapQuantity: 1, qaProcessName: '清洗', businessDate: '2026-12-26', reviewStatuses,
    submitterSignatures: [{ signatureId: '17', signerName: '检验乙', signedAt: '2026-12-26' }],
    reviewerSignatures: [reviewer], ...extra
  }
  const context = {
    props: { detail: { pqcSubmissions: [submission] } }, computed, blankSummaryField: '',
    formatSummaryDate: String, formatSummaryCycleDate: String, formatTraceQuantity: String,
    formatSignatureLinkText: signatureEvidence.formatSignatureLinkText,
    signatureRecordSignedAt: signatureEvidence.signatureRecordSignedAt
  }
  vm.runInNewContext(script, context)
  const html = await renderToString(h({ setup: () => context, render }))
  assert.match(html, /清洗/)
  assert.match(html, /检验乙/)
  assert.equal(submission.reviewerSignatures.length, extra.reviewerSignatures?.length ?? 1)
  return html
}

test('退回复核签名保留在原始记录，损耗表不把退回人列为批准人', async () => {
  const html = await lossRow(['REJECTED'])
  assert.doesNotMatch(html, /复核甲|data-active-order-pqc-loss-approver-signature/)
  assert.match(html, /已退回/)
})

test('重提待审、未记录、混合状态和 QA 让步均不能用复核签名代替批准', async () => {
  for (const statuses of [['PENDING'], undefined, [], ['UNKNOWN'], ['APPROVED', 'REJECTED'], ['APPROVED', 'PENDING']]) {
    assert.doesNotMatch(await lossRow(statuses), /复核甲|data-active-order-pqc-loss-approver-signature/)
  }
  assert.match(await lossRow(['PENDING']), /待复核/)
  assert.doesNotMatch(await lossRow(['REJECTED'], { qaConcessionClosed: true }), /复核甲/)
})

test('正式批准后显示可点击的签名和日期，缺签名时不能生成批准链接', async () => {
  const html = await lossRow(['APPROVED'])
  assert.match(html, /data-active-order-pqc-loss-approver-signature/)
  assert.match(html, /复核甲（2026-12-25 08:20:01）/)
  assert.doesNotMatch(html, /复核甲（2026-12-26 10:30:15）/)
  for (const completedAt of [undefined, null, '']) {
    const unselected = await lossRow(['APPROVED'], { reviewerSignatures: [{ ...reviewer, completedAt }] })
    assert.match(unselected, /复核甲（2026-12-26 10:30:15）/)
  }
  const missing = await lossRow(['APPROVED'], { reviewerSignatures: [] })
  assert.match(missing, /已批准（缺少签名）/)
  assert.doesNotMatch(missing, /data-active-order-pqc-loss-approver-signature/)
})
