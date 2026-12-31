const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const signatureEvidence = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/signature-governance/components/signatureRecordEvidence.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureEvidence)
const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const descriptor = parse(source).descriptor
const ast = ts.createSourceFile('detail.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['formatActiveOrderSignatureCellText']
const declarations = ast.statements.filter(ts.isVariableStatement)
  .filter(statement => statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
const helpers = Function('formatSignatureLinkText', 'signatureRecordSignedAt', 'signatureVerificationDisplay', ts.transpileModule(
  declarations.map(statement => statement.getText(ast)).join('\n') + `\nreturn { ${names.join(', ')} }`,
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)(signatureEvidence.formatSignatureLinkText, value => value, verification => ({ label: verification.label }))

test('submission detail links show signer and chosen time while preserving unsigned, simulation and invalid warnings', () => {
  const { formatActiveOrderSignatureCellText: text } = helpers
  const formal = { signatureId: '711', signerName: '正式员工', completedAt: '2026-12-29T09:00:00', signedAt: '2026-12-30T10:00:00', submittedAt: '2026-12-30T10:00:01' }
  for (const role of ['PRODUCTION_SUBMIT', 'TEAM_LEADER_REVIEW', 'PQC_SUBMIT', 'PQC_RESUBMIT']) {
    assert.equal(text({ ...formal, role }), '正式员工（2026-12-29 09:00:00）')
    assert.equal(text({ ...formal, role, completedAt: undefined }), '正式员工（2026-12-30 10:00:00）')
  }
  assert.equal(text({ ...formal, verification: { verificationStatus: 'INVALID', label: '签名核验未通过' } }), '正式员工（2026-12-29 09:00:00） · 签名核验未通过')
  assert.equal(text(undefined), '未签名')
  assert.equal(text({ signerName: '未签人员' }), '未签名')
  const simulated = { ...formal, signatureId: undefined, role: 'SIMULATION_SESSION' }
  assert.equal(text(simulated), '模拟记录：正式员工（2026-12-29T09:00:00）')
  assert.equal(text({ ...formal, signedAt: undefined, completedAt: undefined }), '正式员工（未记录）')
  assert.match(text(simulated), /^模拟记录：正式员工/)
})

test('production, PQC and original inspection record links use the shared formatter and retain their original actions', () => {
  for (const [marker, expectedCount, argument] of [
    ['data-active-order-production-record-submitter-signature', 2, 'row.submitterSignature'],
    ['data-active-order-production-record-reviewer-signature', 2, 'row.reviewerSignature'],
    ['data-active-order-pqc-original-submitter-signature', 1, 'signature'],
    ['data-active-order-pqc-original-reviewer-signature', 1, 'signature'],
    ['data-active-order-pqc-inspection-record-inspector-signature', 2, 'signature'],
    ['data-active-order-pqc-inspection-record-reviewer-signature', 2, 'signature']
  ]) {
    const offsets = [...descriptor.template.content.matchAll(new RegExp(marker, 'g'))].map(match => match.index)
    assert.equal(offsets.length, expectedCount, marker)
    for (const offset of offsets) {
      const button = descriptor.template.content.slice(descriptor.template.content.lastIndexOf('<button', offset),
        descriptor.template.content.indexOf('</button>', offset))
      assert.ok(button.includes(`formatActiveOrderSignatureCellText(${argument})`), marker)
      assert.ok(button.includes(`openActiveOrderSignatureRecord(${argument})`), marker)
      assert.ok(button.includes(`:disabled="!${argument}${argument === 'signature' ? '.' : '?.'}signatureId"`), marker)
    }
  }
  assert.doesNotMatch(source, /formatSubmissionDetailSignatureLinkText/)
  assert.match(descriptor.template.content, /formatActiveOrderSignatureCellText\(summaryPqcProductionRelease\.signature\)/)
  assert.doesNotMatch(descriptor.template.content, /formatLossReportSignatureDateText\(signature\)/)
  assert.match(descriptor.scriptSetup.content, /formatSignatureLinkText\(signature\.signerName, signature\.completedAt, signature\.signedAt\)/)
  assert.match(descriptor.template.content, /<span v-if="!row\.submitterSignatures\.length">未签名<\/span>/)
  assert.match(descriptor.template.content, /<span v-if="!row\.reviewerSignatures\.length">未签名<\/span>/)
})

test('active order detail Vue script and template compile', () => {
  const script = compileScript(descriptor, { id: 'active-order-detail' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'ActiveOrderSubmissionDetailPanel.vue',
    id: 'active-order-detail', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
})

test('submission and review headers name the signature links and preserve separate business times and review status', () => {
  const template = descriptor.template.content
  assert.equal((template.match(/<th>操作人签名<\/th>/g) || []).length, 2)
  assert.equal((template.match(/<th>检验员签名<\/th>/g) || []).length, 2)
  assert.equal((template.match(/<th>复核人签名<\/th>/g) || []).length, 4)
  assert.match(template, /<span>提交签名<\/span>/)
  assert.match(template, /<span>复核人签名 · \{\{ resolvePqcReviewStatusText\(submission\) \}\}<\/span>/)
  assert.equal((template.match(/\{\{ formatDateTime\(row\.submittedAt\) \}\}/g) || []).length, 2)
  assert.match(template, /<th>实际完成时间 \/ 发生时间<\/th>/)
})
