const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = __dirname + '/index.vue'
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
const source = descriptor.scriptSetup.content
const actions = source.slice(source.indexOf('const withdrawingId ='), source.indexOf('const canReview ='))
const predicate = source.match(/const isRegistrationCertificateTask = [^\n]*\n[^\n]*/)[0]
const script = ts.transpileModule(predicate + '\n' + actions, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText
const row = {
  moduleCode: 'DCC', sourceTaskType: 'DCC_REGISTRATION_CERTIFICATE_REQUEST',
  businessTitle: '注册证变更审批', sourceTaskId: '27', businessStatus: 'BPM_BOUND',
  availableActions: ['WITHDRAW']
}
function setup(prompt, receipt = { requestId: 27, status: 'WITHDRAWN' }) {
  const calls = []
  const env = {
    queryParams: { viewType: 'MY_INITIATED' }, ref: () => ({}),
    approvalInvalidation: { syncSession: () => ({ key: 'user' }), isCurrent: () => true },
    buildApprovalCenterRouteStateKey: () => 'initiated',
    ElMessageBox: { prompt },
    ElMessage: { success: () => calls.push('success'), error: () => calls.push('error') },
    resolveErrorMessage: String,
    getList: async refresh => calls.push(['refresh', refresh]),
    withdrawRegistrationCertificateApplication: async (...args) => { calls.push(args); return receipt }
  }
  const methods = new Function(...Object.keys(env), script + ';return {canWithdrawApplication,withdrawApplication}')(...Object.values(env))
  return { ...methods, calls, query: env.queryParams }
}
test('approval center compiles with withdrawal in row actions', () => {
  const { bindings } = compileScript(descriptor, { id: 'center' })
  const template = descriptor.template.content
  assert.deepEqual(compileTemplate({ source: template, filename, id: 'center', compilerOptions: { bindingMetadata: bindings } }).errors, [])
  assert.match(template, /v-if="canWithdrawApplication\(row\)"[^>]*@click="withdrawApplication\(row\)"/)
})
test('only actionable pending registration rows under My Initiated qualify', () => {
  const { canWithdrawApplication: can, query } = setup()
  assert.equal(can(row), true)
  for (const patch of [{ availableActions: [] }, { businessDeleted: true }, { sourceTaskType: 'OTHER' },
    ...['WITHDRAWN', 'APPROVED', 'REJECTED'].map(businessStatus => ({ businessStatus }))]) {
    assert.equal(can({ ...row, ...patch }), false)
  }
  for (query.viewType of ['TODO', 'DONE', 'CC']) assert.equal(can(row), false)
})
test('uses the selected application, validates reason, confirms receipt and refreshes', async () => {
  const { calls, withdrawApplication } = setup(async (message, title, options) => {
    assert.match(message, /27/)
    assert.match(title, /注册证变更/)
    assert.notEqual(options.inputValidator('   '), true)
    assert.notEqual(options.inputValidator('x'.repeat(513)), true)
    return { value: ' 填写错误 ' }
  })
  await Promise.all([withdrawApplication(row), withdrawApplication(row)])
  assert.deepEqual(calls, [['27', '填写错误'], 'success', ['refresh', true]])
})
test('cancel sends no request and a different receipt cannot report success', async () => {
  const cancel = setup(() => Promise.reject('cancel'))
  await cancel.withdrawApplication(row)
  assert.deepEqual(cancel.calls, [])
  const mismatch = setup(async () => ({ value: '误填' }), { requestId: 28, status: 'WITHDRAWN' })
  await mismatch.withdrawApplication(row)
  assert.deepEqual(mismatch.calls, [['27', '误填'], 'error', ['refresh', true]])
})
