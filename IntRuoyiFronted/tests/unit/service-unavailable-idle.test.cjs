const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const root = path.resolve(__dirname, '../..')
function load(file, imports, globals = {}) {
  const module = { exports: {} }
  const source = ts.transpileModule(fs.readFileSync(path.join(root, file), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  Function('require', 'module', 'exports', ...Object.keys(globals), source)(id => {
    assert.ok(Object.hasOwn(imports, id), `unexpected import ${id}`)
    return imports[id]
  }, module, module.exports, ...Object.values(globals))
  return module.exports
}
function fixture(config) {
  const calls = { logout: 0, removed: 0, alerts: [], redirects: [], errors: [], timers: [] }
  let mount
  const window = { addEventListener() {}, removeEventListener() {}, clearTimeout() {},
    setTimeout(fn, ms) { calls.timers.push({ fn, ms }); return 1 },
    location: { reload() { calls.redirects.push('reload') }, assign(path) { calls.redirects.push(path) } } }
  const availability = load('src/utils/serviceAvailability.ts', {
    'element-plus': { ElMessageBox: { alert: (...args) => { calls.alerts.push(args); return Promise.resolve() } } }
  }, { window })
  const hook = load('src/hooks/web/useIdleLogout.ts', {
    '@/utils/serviceAvailability': availability,
    'element-plus': { ElMessage: { error: msg => calls.errors.push(msg) } },
    '@/api/infra/config': { getConfigKey: config },
    '@/store/modules/tagsView': { useTagsViewStore: () => ({ delAllViews() {} }) },
    '@/store/modules/lock': { useLockStore: () => ({ resetLockInfo() {} }) },
    '@/store/modules/user': { useUserStore: () => ({ async loginOut() { calls.logout++ }, resetState() {} }) },
    '@/hooks/web/useCache': { deleteUserCache() {} },
    '@/utils/auth': { getAuthSessionId: () => 'session' },
    '@/api/login': { loginOut: async () => { calls.logout++ }, getInfo: async () => ({ user: { id: 1 } }) },
    '@/utils/sessionExit': { sessionExit: { pending: false, finish: async reason => calls.redirects.push(reason) } },
    vue: require('vue')
  }, { window, document: { addEventListener() {}, removeEventListener() {} },
    useRouter: () => ({ replace: async path => calls.redirects.push(path) }),
    useRoute: () => ({ fullPath: '/user/profile' }), onMounted: fn => { mount = fn }, onBeforeUnmount() {},
    console: { error() {} } })
  const idle = hook.useIdleLogout()
  return { calls, mount, availability, idle }
}
const tick = () => new Promise(resolve => setImmediate(resolve))
for (const error of [
  { isAxiosError: true, code: 'ERR_NETWORK' },
  { isAxiosError: true, code: 'ECONNABORTED' },
  { response: { status: 502 } },
  { code: 500 }
]) {
  test(`idle config ${JSON.stringify(error)} blocks initialization without logging out`, async () => {
    const h = fixture(async () => { throw error })
    h.mount()
    await tick()
    assert.equal(h.calls.logout, 0)
    assert.equal(h.calls.removed, 0)
    assert.equal(h.calls.timers.length, 0)
    assert.equal(h.calls.alerts.length, 1)
    assert.deepEqual(h.calls.redirects, [])
    h.calls.alerts[0][2].callback()
    assert.deepEqual(h.calls.redirects, ['reload'])
  })
}
test('valid idle configuration still schedules the configured logout', async () => {
  const h = fixture(async () => '15')
  h.mount()
  await tick()
  assert.ok(Math.abs(h.calls.timers[0].ms - 840000) < 50)
})
test('one minute setting warns immediately and explicit logout ends once', async () => {
  const h = fixture(async () => '1')
  h.mount()
  await tick()
  assert.equal(h.idle.remaining.value, 60)
  await h.idle.continueSession()
  assert.equal(h.calls.logout, 0)
  await Promise.all([h.idle.exit(), h.idle.exit()])
  assert.equal(h.calls.logout, 1)
  assert.deepEqual(h.calls.redirects, ['manual'])
})
test('invalid idle configuration still fails explicitly', async () => {
  const h = fixture(async () => 'invalid')
  h.mount()
  await tick()
  assert.equal(h.calls.logout, 1)
  assert.equal(h.calls.errors.length, 1)
  assert.equal(h.calls.alerts.length, 0)
})
test('authentication rejection and cancellation are not treated as service downtime', () => {
  const h = fixture(async () => '15')
  for (const error of [{ code: 401 }, { code: 400 }, { response: { status: 401 } },
    { isAxiosError: true, code: 'ERR_CANCELED' }, new Error('invalid configuration')]) {
    assert.equal(h.availability.isServiceUnavailable(error), false)
  }
})
