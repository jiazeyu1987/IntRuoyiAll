const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const page = parse(fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')).descriptor
const ast = ts.createSourceFile('page.ts', page.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['isExactPositiveId', 'canRevoke', 'openRevocation', 'submitRevocation']
const source = ast.statements.filter(n => ts.isVariableStatement(n) && names.includes(n.declarationList.declarations[0].name.getText(ast))).map(n => n.getText(ast)).join('\n')
const script = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function setup() {
  const calls = []
  const ctx = {
    revokeRow: { value: null }, revokeError: { value: '' }, revokeVisible: { value: false }, revoking: { value: false },
    current: true, activeView: { value: 'RELEASED' }, queryParams: { pageNo: 3 }, PQC_RELEASE_VIEW_PENDING: 'PENDING',
    approvalInvalidation: {
      syncSession: () => ({ key: 'session' }), isCurrent: () => ctx.current,
      captureEdhrSuccess: value => value, publishEdhrSuccess: value => calls.push({ event: value })
    },
    revokePqcProductionRelease: async (data, current) => { calls.push({ data, current: current() }); return '12' },
    message: { success: value => calls.push({ success: value }) }, getList: async () => calls.push({ refresh: true }),
    resolveErrorMessage: error => error.message
  }
  const actions = Function(...Object.keys(ctx), script + ';return { canRevoke, openRevocation, submitRevocation }')(...Object.values(ctx))
  const row = { applicationId: '10', pqcReleaseWorkTaskId: '11', version: 4, decidedBy: '7', applicationStatus: 'MANAGER_RELEASE_PENDING' }
  return { ...actions, calls, ctx, row }
}
test('another signer can revoke while release and freeze boundaries remain visible', () => {
  const { canRevoke, row } = setup()
  assert.equal(canRevoke(row), true)
  assert.equal(canRevoke({ ...row, applicationStatus: 'REPORT_UPLOAD_PENDING' }), true)
  for (const change of [{ decidedBy: null }, { signatureFlow: true }, { underReview: true }, { applicationStatus: 'RELEASED' }]) {
    assert.equal(canRevoke({ ...row, ...change }), false)
  }
})
test('existing confirmation opens without asking for text and submits exact identity', async () => {
  const { openRevocation, submitRevocation, ctx, calls, row } = setup()
  openRevocation(row)
  assert.equal(ctx.revokeVisible.value, true)
  assert.match(page.template.content, /v-model="revokeVisible"/)
  assert.doesNotMatch(page.template.content, /v-model="revokeReason"/)
  await submitRevocation()
  assert.deepEqual(calls[0].data, { applicationId: '10', pqcReleaseWorkTaskId: '11', expectedVersion: 4 })
  assert.equal(ctx.revokeVisible.value, false)
  assert.equal(ctx.activeView.value, 'PENDING')
  assert.equal(ctx.revoking.value, false)
  assert.equal(calls.length, 4)
})
test('failed revocation stays in the confirmation with a visible error', async () => {
  const { openRevocation, submitRevocation, ctx, calls, row } = setup()
  // The closure resolves this function from its own binding, so create the failure through the returned ID.
  row.applicationId = '12'
  openRevocation(row)
  await submitRevocation()
  assert.equal(ctx.revokeVisible.value, true)
  assert.match(ctx.revokeError.value, /未确认新的待放行申请/)
  assert.equal(calls.length, 1)
})
test('a response from a changed session cannot close the dialog or publish success', async () => {
  const { openRevocation, submitRevocation, ctx, calls, row } = setup()
  openRevocation(row)
  const pending = submitRevocation()
  ctx.current = false
  await pending
  assert.equal(ctx.revokeVisible.value, true)
  assert.equal(ctx.revokeError.value, '')
  assert.equal(calls.length, 1)
})
