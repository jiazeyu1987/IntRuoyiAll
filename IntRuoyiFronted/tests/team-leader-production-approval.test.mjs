import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { parse, compileTemplate } from 'vue/compiler-sfc'

const filename = new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url)
const source = readFileSync(filename, 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const names = ['canAllocateSubmission', 'canApproveProductionSubmission', 'openProductionApproval',
  'requireProductionDisplayedReview', 'buildReviewSignaturePayload', 'resetLeaderReviewContext', 'submitReview']
const ast = ts.createSourceFile('leader.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
  `\nObject.assign(globalThis, { ${names.join(', ')} })`, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

function harness() {
  const expected = { eventId: 42, payloadHash: 'hash', revisionId: 0, reviewId: 0,
    reviewRound: 0, reviewStatus: 'PENDING', allocationVersion: 1 }
  const event = { id: 42, submissionReviewStatus: 'PENDING', expectedReviews: [expected] }
  const snapshot = { eventId: 42, version: 1, lines: [
    { activeOrderId: 81, allocatedQuantity: '12', editable: true },
    { activeOrderId: 82, allocatedQuantity: '3', editable: false }
  ] }
  const sent = [], errors = [], successes = [], refreshed = []
  let current = true
  const c = {
    route: { query: {} }, isProductionLeader: { value: true },
    isProductionReportHistoryTab: { value: false }, reviewVisible: { value: false },
    reviewSubmitting: { value: false }, reviewDialogMode: { value: 'REVIEW' },
    allocationConfirming: { value: false },
    reviewEvent: { value: undefined }, allocationSnapshot: { value: undefined },
    reviewForm: { reviewSignaturePassword: '', reviewRemark: '' },
    structuredClone, toRaw: value => value,
    requireWritableHandoff: () => c.route.query.handoffReadOnly !== '1',
    requirePositiveNumber: value => { assert.ok(value > 0); return value },
    leaderReviewGuard: { capture: () => () => current, invalidate() {} },
    resetReviewAllocation() { c.allocationSnapshot.value = undefined },
    getCurrentTeamLeaderReportAllocation: async () => snapshot,
    applyAllocationSnapshot: value => { c.allocationSnapshot.value = value },
    addAllocationLine: () => { c.orderConfirmationOpened = true },
    buildAllocationSubmitLines: () => { if (!c.confirmedLines?.length) throw new Error('请选择订单'); return c.confirmedLines },
    resolveCurrentLeaderType: () => 'PRODUCTION',
    getOrCreateAllocationSaveIdempotencyKey: () => 'approval-request',
    confirmTeamLeaderReportAllocation: async request => { sent.push(request) },
    approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() {} },
    getSubmissionList: async () => refreshed.push('reports'),
    loadActiveOrders: async () => refreshed.push('orders'),
    ElMessage: { error: value => errors.push(value), success: value => successes.push(value) },
    resolveErrorMessage: error => error.message
  }
  runInNewContext(code, c)
  return { c, event, snapshot, sent, errors, successes, refreshed,
    invalidate: () => { current = false } }
}

test('approval opens signature dialog and submits the exact existing allocations, including locked rows', async () => {
  const h = harness()
  h.c.reviewForm.reviewSignaturePassword = 'old-secret'
  await h.c.openProductionApproval(h.event)
  assert.equal(h.c.reviewVisible.value, true)
  assert.equal(h.c.reviewDialogMode.value, 'APPROVAL')
  assert.equal(h.c.reviewForm.reviewSignaturePassword, '')
  assert.equal(h.sent.length, 0)
  h.c.reviewForm.reviewSignaturePassword = '123456'
  await h.c.submitReview()
  assert.equal(h.sent.length, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(h.sent[0].allocations)),
    h.snapshot.lines.map(({ activeOrderId, allocatedQuantity }) => ({ activeOrderId, allocatedQuantity })))
  assert.equal(h.sent[0].signaturePassword, '123456')
  assert.equal(h.sent[0].expectedVersion, 1)
  assert.equal(h.sent[0].expectedReview.payloadHash, 'hash')
  assert.deepEqual(h.successes, ['生产报工已批准'])
  assert.deepEqual(h.refreshed.sort(), ['orders', 'reports'])
  assert.equal(h.c.reviewVisible.value, false)
})

test('blank signature and rejected signature never report successful approval', async () => {
  const h = harness()
  await h.c.openProductionApproval(h.event)
  await h.c.submitReview()
  assert.equal(h.sent.length, 0)
  assert.match(h.errors[0], /PIN/)
  h.c.reviewForm.reviewSignaturePassword = '123456'
  h.c.confirmTeamLeaderReportAllocation = async () => { throw new Error('签名验证失败') }
  await h.c.submitReview()
  assert.deepEqual(h.successes, [])
  assert.equal(h.c.reviewVisible.value, true)
  assert.equal(h.c.reviewSubmitting.value, false)
  assert.equal(h.errors.at(-1), '签名验证失败')
})

test('clearance is checked on opening; unchecking blocks approval even with a valid signature', async () => {
  const h = harness()
  h.c.reviewForm.clearanceConfirmed = false
  await h.c.openProductionApproval(h.event)
  assert.equal(h.c.reviewForm.clearanceConfirmed, true)
  h.c.reviewForm.reviewSignaturePassword = '123456'
  h.c.reviewForm.clearanceConfirmed = false
  await h.c.submitReview()
  assert.equal(h.sent.length, 0)
  assert.deepEqual(h.successes, [])
  assert.equal(h.c.reviewVisible.value, true)
  assert.equal(h.c.reviewSubmitting.value, false)
  assert.equal(h.errors.at(-1), '请先确认清场后再签名批准')
  h.c.reviewForm.clearanceConfirmed = true
  await h.c.submitReview()
  assert.equal(h.sent.length, 1)
  h.c.reviewForm.clearanceConfirmed = false
  await h.c.openProductionApproval(h.event)
  assert.equal(h.c.reviewForm.clearanceConfirmed, true)
})

test('approved, rejected, released, historical, PQC and read-only rows have no approval action', () => {
  for (const change of [h => { h.event.submissionReviewStatus = 'APPROVED' },
    h => { h.event.submissionReviewStatus = 'REJECTED' }, h => { h.event.released = true },
    h => { h.c.isProductionReportHistoryTab.value = true },
    h => { h.c.isProductionLeader.value = false }, h => { h.c.route.query.handoffReadOnly = '1' }]) {
    const h = harness()
    change(h)
    assert.equal(h.c.canApproveProductionSubmission(h.event), false)
  }
})

test('changed version and failed reads cannot open a signing dialog', async () => {
  for (const change of [h => { h.snapshot.version = 2 },
    h => { h.snapshot.eventId = 43 },
    h => { h.c.getCurrentTeamLeaderReportAllocation = async () => { throw new Error('读取失败') } }]) {
    const h = harness()
    change(h)
    await h.c.openProductionApproval(h.event)
    assert.equal(h.c.reviewVisible.value, false)
    assert.equal(h.errors.length, 1)
    assert.equal(h.sent.length, 0)
  }
})

test('superseded reads cannot open a stale approval dialog; duplicate submits are blocked', async () => {
  const h = harness()
  let finish
  h.c.getCurrentTeamLeaderReportAllocation = () => new Promise(resolve => { finish = resolve })
  const pending = h.c.openProductionApproval(h.event)
  h.invalidate()
  finish(h.snapshot)
  await pending
  assert.equal(h.c.reviewVisible.value, false)
  const next = harness()
  await next.c.openProductionApproval(next.event)
  next.c.reviewSubmitting.value = true
  await next.c.submitReview()
  assert.equal(next.sent.length, 0)
})

test('workbench template compiles with the approval entry and signature component', () => {
  const result = compileTemplate({ source: descriptor.template.content, filename: filename.pathname, id: 'approval' })
  assert.deepEqual(result.errors, [])
  assert.match(result.code, /openProductionApproval/)
  assert.match(result.code, /SignatureCredentialInput/)
})

 test('corrected report can be approved again with its current revision and unchanged quantities', async () => {
  const h = harness()
  Object.assign(h.event.expectedReviews[0], { revisionId: 12, reviewId: 2213, reviewRound: 0 })
  await h.c.openProductionApproval(h.event)
  h.c.reviewForm.reviewSignaturePassword = '123456'
  await h.c.submitReview()
  assert.equal(h.sent.length, 1)
  assert.equal(h.sent[0].expectedReview.revisionId, 12)
  assert.equal(h.sent[0].expectedReview.reviewId, 2213)
  assert.equal(h.sent[0].allocations[0].allocatedQuantity, '12')
})

test('quantity reduction with cleared allocations is confirmed inside approval without a separate allocation action', async () => {
  const h = harness()
  h.snapshot.lines = []
  await h.c.openProductionApproval(h.event)
  assert.equal(h.c.reviewVisible.value, true)
  assert.equal(h.c.orderConfirmationOpened, true)
  h.c.reviewForm.reviewSignaturePassword = '123456'
  await h.c.submitReview()
  assert.equal(h.sent.length, 0)
  h.c.confirmedLines = [{ activeOrderId: 81, allocatedQuantity: 8 }]
  await h.c.submitReview()
  assert.equal(h.sent.length, 1)
  assert.deepEqual(JSON.parse(JSON.stringify(h.sent[0].allocations)), h.c.confirmedLines)
})
