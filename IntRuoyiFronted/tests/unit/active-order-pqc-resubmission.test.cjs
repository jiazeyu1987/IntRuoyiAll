const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const signatureEvidence = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/signature-governance/components/signatureRecordEvidence.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureEvidence)
const file = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const script = parse(file).descriptor.scriptSetup.content
const ast = ts.createSourceFile('detail.ts', script, ts.ScriptTarget.Latest, true)
const names = ['formatActiveOrderSignatureCellText', 'resolveSummarySignatureTime', 'resolveLatestSignature',
  'productionTraceReason', 'hasNonconformanceEvidence', 'toOperationFactSignature', 'formatOperationFactSignatureText']
const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.every(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') + `\nreturn {${names.join(',')}}`,
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const helpers = new Function('formatDateTime', 'formatSignatureLinkText', 'signatureRecordSignedAt', 'signatureVerificationDisplay', code)(
  value => value, signatureEvidence.formatSignatureLinkText, value => value, verification => ({ label: verification.label }))

test('original and freshly signed PQC resubmissions stay distinguishable', () => {
  const original = { signatureId: 75023, signerName: '杨珊', signedAt: '2026-12-27T02:14:46', role: 'PQC_SUBMIT' }
  const resubmission = { signatureId: 75099, signerName: '杨珊', signedAt: '2026-12-27T02:25:00', role: 'PQC_RESUBMIT' }
  assert.equal(helpers.formatActiveOrderSignatureCellText(original), '杨珊（2026-12-27 02:14:46）')
  assert.equal(helpers.formatActiveOrderSignatureCellText(resubmission), '杨珊（2026-12-27 02:25:00）')
  assert.equal(helpers.resolveLatestSignature([original, resubmission]), resubmission)
  assert.equal(helpers.resolveLatestSignature([resubmission, original]), resubmission)
  assert.deepEqual([original.signatureId, original.role, original.signedAt], [75023, 'PQC_SUBMIT', '2026-12-27T02:14:46'])
  assert.deepEqual([resubmission.signatureId, resubmission.role, resubmission.signedAt], [75099, 'PQC_RESUBMIT', '2026-12-27T02:25:00'])
})

test('resubmission signature uses chosen time or signedAt independently of the later server submission', () => {
  const fact = { operationType: 'PQC_RESUBMIT', signatureId: 75099, actorName: '杨珊',
    signedAt: '2026-12-27T18:43:44', occurredAt: '2026-12-27T18:43:45' }
  assert.equal(helpers.formatOperationFactSignatureText(fact), '杨珊（2026-12-27 18:43:44）')
  assert.equal(helpers.formatOperationFactSignatureText({ ...fact, completedAt: '2026-12-26T08:00:00' }), '杨珊（2026-12-26 08:00:00）')
  assert.equal(helpers.formatOperationFactSignatureText({ ...fact, signedAt: undefined }), '杨珊（未记录）')
  assert.deepEqual(helpers.toOperationFactSignature(fact), { signatureId: 75099, signerName: '杨珊',
    signedAt: fact.signedAt, completedAt: undefined, role: 'PQC_RESUBMIT' })
})

test('resubmission operations show the actual correction reason without NCR disposition fields', () => {
  const fact = { operationType: 'PQC_RESUBMIT', signatureId: 75099, reviewOpinion: '退回后重填重签' }
  assert.equal(helpers.productionTraceReason(fact), '重提原因：退回后重填重签')
  assert.equal(helpers.hasNonconformanceEvidence(fact), false)
  assert.match(file, /fact\.operationType === 'PQC_RESUBMIT'" data-active-order-pqc-resubmission-signature/)
  assert.match(file, /重新提交签名[\s\S]{0,240}openActiveOrderSignatureRecord\(toOperationFactSignature\(fact\)\)/)
})
