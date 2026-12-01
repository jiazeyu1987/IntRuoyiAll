const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const base = 'src/views/dcc/registration-certificate/'
test('supplement and approval components compile', () => {
  for (const name of ['detail/HistoricalApprovalDateSupplement.vue', 'approval/RequestDetailPanel.vue']) {
    const { descriptor, errors } = parse(fs.readFileSync(base + name, 'utf8'))
    assert.deepEqual(errors, [])
    compileScript(descriptor, { id: name })
    assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: name, id: name }).errors, [])
  }
})
test('only missing domestic and CE old dates can be supplemented', () => {
  const source = fs.readFileSync(base + 'detail/HistoricalApprovalDateSupplement.vue', 'utf8')
  const expression = source.match(/const eligible = computed\(\(\) => (.*)\)/)[1]
  const evaluate = new Function('props', 'parseFacts', 'return ' + expression)
  const detail = { status: 'OLD', factsJson: { certificateType: 'CE' }, registrationFileId: 1, registrationFileName: 'original.pdf' }
  const check = overrides => evaluate({ detail: { ...detail, ...overrides } }, x => x)
  assert.equal(check({}), true)
  assert.equal(check({ status: 'CURRENT' }), false)
  assert.equal(check({ factsJson: { certificateType: 'FDA' } }), false)
  assert.equal(check({ factsJson: { certificateType: 'CE', approvalDate: '2020-01-01' } }), false)
  assert.equal(check({ approvalDate: '2020-01-01' }), false)
  assert.equal(check({ registrationFileId: undefined }), false)
})

test('submission validates required inputs and preserves long IDs, snapshot revision and idempotency key', async () => {
  const ts = require('typescript')
  const source = fs.readFileSync(base + 'detail/HistoricalApprovalDateSupplement.vue', 'utf8')
  const body = source.slice(source.indexOf('const visible ='), source.indexOf('</script>'))
  const calls = []
  const detail = { certificateId: '9223372036854775801', versionId: '9223372036854775802', snapshotRevision: 7, registrationFileId: '9223372036854775803' }
  const state = new Function('ref', 'props', 'generateUUID', 'submitHistoricalApprovalDateSupplement', 'message', 'emit', ts.transpileModule(body + '\nreturn { open, submit, date, reason, confirmed, error }', {}).outputText)(require('vue').ref, { detail }, () => 'stable-key', async (...args) => calls.push(args), { success() {} }, () => {})
  state.open()
  await state.submit()
  assert.equal(calls.length, 0)
  state.date.value = '2020-01-01'
  state.reason.value = '   '
  state.confirmed.value = true
  await state.submit()
  assert.equal(calls.length, 0)
  state.reason.value = ' original evidence '
  state.confirmed.value = false
  await state.submit()
  assert.equal(calls.length, 0)
  state.confirmed.value = true
  await state.submit()
  assert.deepEqual(calls, [[detail.certificateId, { targetVersionId: detail.versionId, expectedSnapshotRevision: 7, approvalDate: '2020-01-01', reason: 'original evidence', evidenceFileId: detail.registrationFileId }, 'stable-key']])
  const apiSource = fs.readFileSync('src/api/dcc/registrationCertificate/historicalApprovalDate.ts', 'utf8').replace(/^import .*$/m, '').replace('export interface', 'interface').replace('export const', 'const')
  const requests = []
  const api = new Function('request', ts.transpileModule(apiSource + '\nreturn submitHistoricalApprovalDateSupplement', {}).outputText)({ post: async options => requests.push(options) })
  await api(...calls[0])
  assert.deepEqual(requests[0], { url: `/dcc/registration-certificates/${detail.certificateId}/historical-approval-date-supplements`, data: calls[0][1], headers: { 'Idempotency-Key': 'stable-key' } })
})
