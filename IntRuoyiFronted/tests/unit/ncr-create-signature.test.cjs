const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const ts = require('typescript')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr-nonconformance/NonconformanceReviewPage.vue'), 'utf8')
const { descriptor } = require('vue/compiler-sfc').parse(source)
const ast = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function harness(password) {
  const calls = [], errors = []
  const c = {
    route: { query: {} }, SOURCE_TYPE_PQC_SUBMISSION: 'PQC_SUBMISSION',
    createFields: { capture: () => ({}) }, createLoading: { value: false }, createDialogVisible: { value: true },
    selectedActiveOrderId: { value: 8101 }, entryForm: { qaReviewerUserId: 21, nonconformanceReason: '不良', signaturePassword: password },
    reviewContextGeneration: 1, createContextGeneration: 1, listRequestSequence: 1,
    listLoading: { value: false }, activeOrderCandidatesLoading: { value: false },
    errorText: { value: '' }, activeTab: { value: 'all' }, queryParams: {}, autoCreate: { value: false },
    approvalInvalidation: { captureHandoffSourceSuccess: () => ({ session: { key: 's' } }), syncSession: () => ({ key: 's' }), isCurrent: () => true, publishEdhrSuccess: () => {} },
    message: { error: x => errors.push(x), success: () => {}, warning: () => {} },
    closeCreateDialog: () => { c.entryForm.signaturePassword = ''; c.createDialogVisible.value = false }, loadReviews: async () => {},
    resolveErrorMessage: e => e.message,
    createNonconformanceReview: async payload => { calls.push(payload); return { id: 142 } }
  }
  vm.createContext(c)
  for (const name of ['submitCreateReview', 'invalidateCreateContext']) {
    const stmt = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
    vm.runInContext(ts.transpileModule(stmt.getText(ast) + `\nglobalThis.${name} = ${name}`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, c)
  }
  return { c, calls, errors }
}
test('missing create credential stops before sending any business write', async () => {
  const { c, calls, errors } = harness(' ')
  await c.submitCreateReview()
  assert.equal(calls.length, 0)
  assert.match(errors[0], /签名凭据/)
})
test('create submits actor credential and clears it after the receipt', async () => {
  const credential = ' 两侧空格应保留 '
  const { c, calls } = harness(credential)
  c.createFields.capture = () => ({ signatureBusinessOccurredAt: '2025-12-23T16:30:00' })
  await c.submitCreateReview()
  assert.equal(calls.length, 1)
  assert.equal(calls[0].signaturePassword, credential)
  assert.equal(calls[0].signatureBusinessOccurredAt, '2025-12-23T16:30:00')
  assert.equal(calls[0].activeOrderId, 8101)
  assert.equal(c.entryForm.signaturePassword, '')
})
test('changing the creation context discards the previous credential', () => {
  const { c } = harness('123456')
  c.invalidateCreateContext()
  assert.equal(c.entryForm.signaturePassword, '')
})

test('PQC entry preserves the formal event identity with the active order', async () => {
  const { c, calls } = harness('123456')
  c.route.query = { sourceType: 'PQC_SUBMISSION', sourceId: '160' }
  await c.submitCreateReview()
  assert.equal(calls.length, 1)
  assert.equal(calls[0].sourceType, 'PQC_SUBMISSION')
  assert.equal(calls[0].sourceId, 160)
  assert.equal(calls[0].activeOrderId, 8101)
})
