const { test } = require('node:test')
const assert = require('node:assert/strict')
const ts = require('typescript')
const fs = require('node:fs')
function fixture() {
  const events = new EventTarget()
  const user = { id: 15 }
  let result = null, queries = 0, confirmed = 0
  const dependencies = {
    vue: { ref: value => ({ value }), onMounted: fn => fn(), onBeforeUnmount() {} },
    'lodash-es': { cloneDeep: structuredClone },
    'element-plus': { ElMessage: { info() {}, warning() {}, success() {} } },
    '@/config/axios': { default: { get: async ({ params }) => {
      queries++
      assert.equal(params.key, 'unique')
      return result
    } } },
    '@/utils/auth': { getTenantId: () => 7, getVisitTenantId: () => 8, getAuthSessionId: () => 'active' },
    '@/store/modules/user': { useUserStore: () => ({ user }) },
    '@/utils/sessionExit': { sessionExit: { pending: false } }
  }
  const source = fs.readFileSync(__dirname + '/../../src/views/dcc/registration-certificate/shared/interruptedSubmission.ts', 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const api = {}
  events.setTimeout = () => {}
  new Function('require', 'exports', 'window', 'useRoute', code)(id => dependencies[id], api, events, () => ({ path: '/registration' }))
  const form = { product: 'test', files: [new Blob(['abc'])] }
  const recovery = api.useInterruptedSubmission({ get: () => 'unique' }, () => true, () => ['new'], () => form, () => confirmed++)
  return { user, recovery, confirmed: () => confirmed, form, events, receipt: value => { result = value }, count: () => queries }
}
test('only the original user can recover the interrupted form and file', async () => {
  const h = fixture()
  h.events.dispatchEvent(new Event('session-interrupted'))
  h.form.product = ''
  h.user.id++
  await h.recovery.restore(() => assert.fail('cross-account restore'))
  h.user.id--
  let restored
  await h.recovery.restore(data => { restored = data })
  assert.equal(restored.product, 'test')
  assert.equal(await restored.files[0].text(), 'abc')
  await h.recovery.restore(() => assert.fail('draft should be consumed'))
})
test('lost response checks receipt without uploading twice', async () => {
  const h = fixture()
  let attempts = 0
  h.receipt('913')
  await h.recovery.send(async () => { attempts++; throw new Error('timeout') })
  assert.equal(h.count(), 1)
  assert.equal(attempts, 1)
})
test('uncertain result blocks further uploads, even if the receipt appears later', async () => {
  const h = fixture()
  let attempts = 0
  const send = () => h.recovery.send(async () => { attempts++; throw new Error('timeout') })
  await assert.rejects(send(), /待确认/)
  await assert.rejects(send(), /待确认/)
  h.receipt('914')
  await h.recovery.verify()
  assert.equal(h.confirmed(), 1)
  assert.equal(h.recovery.uncertain.value, false)
  assert.equal(attempts, 1)
})
