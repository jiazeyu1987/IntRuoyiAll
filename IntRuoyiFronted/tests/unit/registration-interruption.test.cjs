const { test } = require('node:test')
const assert = require('node:assert/strict')
const ts = require('typescript')
const fs = require('node:fs')
function fixture() {
  const events = new EventTarget()
  const user = { id: 15 }
  let result = new Error('offline'), queries = 0, confirmed = 0, issued = 0
  const markers = new Map(), timers = new Map()
  events.sessionStorage = {
    getItem: k => markers.get(k) ?? null,
    setItem: (k, v) => markers.set(k, v),
    removeItem: k => markers.delete(k)
  }
  events.clearTimeout = id => timers.delete(id)
  const dependencies = {
    vue: { ref: value => ({ value }), onMounted: fn => fn(), onBeforeUnmount() {} },
    'lodash-es': { cloneDeep: structuredClone },
    'element-plus': { ElMessage: { info() {}, warning() {}, success() {}, error() {} } },
    '@/config/axios': { default: { post: async ({ url, params }) => {
      if (url.endsWith('/attempt')) return 'DCC-UP2-' + String(++issued).padStart(36, '0')
      assert.ok(url.endsWith('/receipt'))
      queries++
      assert.ok([...markers.values()].includes(params.attempt + ':' + params.key))
      if (result instanceof Error) throw result
      return result
    } } },
    '@/utils/auth': { getTenantId: () => 7, getVisitTenantId: () => 8, getAuthSessionId: () => 'active' },
    '@/store/modules/user': { useUserStore: () => ({ user }) },
    '@/utils/sessionExit': { sessionExit: { pending: false } }
  }
  const source = fs.readFileSync(__dirname + '/../../src/views/dcc/registration-certificate/shared/interruptedSubmission.ts', 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const api = {}
  events.setTimeout = (fn, ms) => { timers.set(fn, ms); return fn }
  new Function('require', 'exports', 'window', 'useRoute', code)(id => dependencies[id], api, events, () => ({ path: '/registration' }))
  const form = { product: 'test', files: [new Blob(['abc'])] }
  const mount = () => api.useInterruptedSubmission({get: () => "original"}, () => true, () => ['new'], () => form, () => confirmed++)
  return { user, recovery: mount(), mount, markers, timers, confirmed: () => confirmed, form, events, receipt: value => { result = value }, count: () => queries }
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
  h.receipt({ state: 'SUCCESS', requestId: '913' })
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
  h.receipt({ state: 'SUCCESS', requestId: '914' })
  await h.recovery.verify()
  assert.equal(h.confirmed(), 1)
  assert.equal(h.recovery.uncertain.value, false)
  assert.equal(attempts, 1)
})

test('failed after interruption permits exactly one manual retry with a new number', async () => {
  const h = fixture(), ids = []
  h.receipt({ state: 'FAILED' })
  await assert.rejects(h.recovery.send(async (key, id) => { assert.equal(key, "original"); ids.push(id); throw Error('offline') }), /重新提交/)
  assert.equal(ids.length, 1)
  assert.equal(h.markers.size, 0)
  await h.recovery.send(async (key, id) => { assert.equal(key, "original"); ids.push(id) })
  assert.equal(new Set(ids).size, 2)
})
test('in progress blocks resubmission until the server confirms it failed', async () => {
  const h = fixture()
  h.receipt({ state: 'UPLOADING' })
  await assert.rejects(h.recovery.send(async () => { throw Error('timeout') }), /正在上传/)
  await assert.rejects(h.recovery.send(assert.fail), /待确认/)
  h.receipt({ state: 'FAILED' })
  await h.recovery.verify()
  assert.equal(h.recovery.uncertain.value, false)
})
test('expiry rechecks the server without automatically retrying the upload', async () => {
  const h = fixture()
  await assert.rejects(h.recovery.send(async () => { throw Error('timeout') }), /待确认/)
  h.receipt({ state: 'FAILED' })
  for (const [fn, delay] of h.timers) if (delay === 1800000) fn()
  await new Promise(setImmediate)
  assert.equal(h.recovery.state.value, 'FAILED')
  assert.equal(h.markers.size, 0)
  assert.equal(h.count(), 2)
})
test('refresh cannot discard an unresolved number, malformed receipts never authorize retry', async () => {
  const h = fixture()
  await assert.rejects(h.recovery.send(async () => { throw Error('offline') }), /待确认/)
  const fresh = h.mount()
  await assert.rejects(fresh.send(assert.fail), /待确认/)
  h.receipt({state:'SUCCESS', requestId:'bad'})
  await fresh.restore(() => {})
  assert.equal(fresh.state.value, 'UNKNOWN')
  assert.equal(h.markers.size, 1)
  h.receipt({state:'SUCCESS', requestId:'923'})
  await fresh.verify()
  assert.equal(h.confirmed(), 1)
  assert.equal(h.markers.size, 0)
})
