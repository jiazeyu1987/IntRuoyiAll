const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { compile } = require('vue')
const { parse } = require('vue/compiler-sfc')

const read = file => fs.readFileSync(path.join(__dirname, file), 'utf8')
const { descriptor } = parse(read('components/ActiveOrderSubmissionDetailPanel.vue'))
const script = descriptor.scriptSetup.content
const transpile = source => ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const evidence = new Function('exports', transpile(read('../../../signature-governance/components/signatureRecordEvidence.ts')) +
  '\nreturn exports')({})
const formatters = script.slice(script.indexOf('const formatActiveOrderSignatureCellText ='),
  script.indexOf('const openActiveOrderSignatureRecord ='))
const formatActiveOrderSignatureCellText = new Function('signatureRecordSignedAt', 'formatDateTime',
  transpile(formatters) + '\nreturn formatActiveOrderSignatureCellText')(evidence.signatureRecordSignedAt, value => value)

test('生产表单和弹窗分别展示两人的实际完成时间，点击仍打开各自的原签名', () => {
  const row = {
    submitterSignature: { signatureId: 31, signerName: '甲', completedAt: '2026-12-29T23:59:00', signedAt: '2026-12-30 17:54:11' },
    reviewerSignature: { signatureId: 32, signerName: '乙', completedAt: Date.parse('2026-12-30T08:25:00Z'), signedAt: '2026-12-30 17:54:43' },
    submittedAt: '2026-12-30 17:54:12'
  }
  const buttons = descriptor.template.content.match(/<button\b[^>]*data-active-order-production-record-(?:submitter|reviewer)-signature[^>]*>[\s\S]*?<\/button>/g)
  assert.equal(buttons.length, 4)
  const opened = []
  const cells = buttons.map(template => compile(template)({
    row, formatActiveOrderSignatureCellText, openActiveOrderSignatureRecord: signature => opened.push(signature.signatureId)
  }, []))
  const pair = ['甲（2026-12-29 23:59:00）', '乙（2026-12-30 16:25:00）']
  assert.deepEqual(cells.map(cell => cell.children), [...pair, ...pair])
  cells.forEach(cell => cell.props.onClick())
  assert.deepEqual(opened, [31, 32, 31, 32])
  assert.equal(formatActiveOrderSignatureCellText(row.submitterSignature), pair[0])
})

test('未签名与实际完成时间缺失分开显示，前端不自行补入签署时间', () => {
  assert.equal(formatActiveOrderSignatureCellText(undefined), '未签名')
  assert.equal(formatActiveOrderSignatureCellText({
    signerName: '甲', signatureId: 31, signedAt: '2026-12-30 17:54:11'
  }), '甲（实际完成时间未记录）')
})

test('过程检首签、重签、复核及放行各用本次实际完成时间，并按原编号打开详情', () => {
  const ids = []
  const bindings = script.slice(script.indexOf('const openActiveOrderSignatureRecord ='),
    script.indexOf('const toNumberOrUndefined ='))
  const { openActiveOrderSignatureRecord, formatOperationFactSignatureText, toOperationFactSignature,
    formatMarketReleaseSignatureCellText } = new Function('signatureEvidenceViewer', 'formatActiveOrderSignatureCellText',
      transpile(bindings) + '\nreturn {openActiveOrderSignatureRecord, formatOperationFactSignatureText, toOperationFactSignature, formatMarketReleaseSignatureCellText}'
    )({ open: id => ids.push(id) }, formatActiveOrderSignatureCellText)
  for (const [index, role] of ['PQC_SUBMIT', 'PQC_RESUBMIT', 'TEAM_LEADER_REVIEW', 'PQC_RELEASE'].entries()) {
    const row = { role, signatureId: 40 + index, signerName: '甲', signedAt: '2026-12-30 17:54:11',
      completedAt: '2026-12-29 11:21:0' + index }
    assert.ok(formatActiveOrderSignatureCellText(row).includes(row.completedAt))
    assert.ok(!formatActiveOrderSignatureCellText(row).includes(row.signedAt))
    openActiveOrderSignatureRecord(row)
  }
  const fact = { signatureId: 44, actorName: '乙', signedAt: '2026-12-30 17:54:11',
    completedAt: '2026-12-28 08:21:00', operationType: 'MARKET_RELEASE' }
  const signature = toOperationFactSignature(fact)
  assert.equal(formatOperationFactSignatureText(fact), '乙（2026-12-28 08:21:00）')
  assert.equal(formatMarketReleaseSignatureCellText({ signature }), '乙（2026-12-28 08:21:00）')
  openActiveOrderSignatureRecord(signature)
  assert.deepEqual(ids, [40, 41, 42, 43, 44])
})

test('总表生产周期按完成日期计算，人员取最新签署的那一笔，再显示该笔的完成日期', () => {
  const submissions = [
    { submitterSignature: { signatureId: 52, signedAt: '2026-12-30 13:00:00', completedAt: '2026-12-26 12:00:00' } },
    { submitterSignature: { signatureId: 51, signedAt: '2026-12-30 12:00:00', completedAt: '2026-12-29 18:30:00' } }
  ]
  const source = script.slice(script.indexOf('const summaryProductionCycleText ='),
    script.indexOf('const summaryProcessPersonnelRows ='))
  const result = new Function('props', 'computed', 'signatureRecordSignedAt',
    transpile(source) + '\nreturn {summaryProductionCycleText, resolveLatestProductionSubmitterSignature, formatSummarySignatureDate}'
  )({ detail: { processes: [{ submissions }] } }, fn => fn(), evidence.signatureRecordSignedAt)
  const latest = result.resolveLatestProductionSubmitterSignature(submissions)
  assert.equal(latest.signatureId, 52)
  assert.equal(result.formatSummarySignatureDate(latest), '2026-12-26')
  assert.equal(result.summaryProductionCycleText, '2026-12-26~2026-12-29')
})
