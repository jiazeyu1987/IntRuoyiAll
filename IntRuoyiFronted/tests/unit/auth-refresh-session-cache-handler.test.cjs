const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const axios = require('axios')

const root = path.resolve(__dirname, '../..')
const oldTokens = { accessToken: 'unit-old-access', refreshToken: 'unit-old-refresh' }
const newTokens = { accessToken: 'unit-new-access', refreshToken: 'unit-new-refresh' }
const flush = () => new Promise((resolve) => setImmediate(resolve))
const deferred = () => {
  let resolve
  const promise = new Promise((done) => { resolve = done })
  return { promise, resolve }
}

// Compile complete production modules, without extracting/reimplementing the refresh handler.
// Only Vite's import.meta.env is supplied by the isolated module host.
const provideViteEnv = (context) => {
  const visit = (node) => {
    if (ts.isPropertyAccessExpression(node) && node.name.text === 'env'
        && ts.isMetaProperty(node.expression)
        && node.expression.keywordToken === ts.SyntaxKind.ImportKeyword) {
      return ts.factory.createIdentifier('__viteEnv')
    }
    return ts.visitEachChild(node, visit, context)
  }
  return (source) => ts.visitNode(source, visit)
}

function session({ visitTenant = true, authenticatedCache = true, refreshPayload, refreshError, holdRefresh = false, sharedValues,
  randomSource = { getRandomValues: values => require('node:crypto').webcrypto.getRandomValues(values) }, initializeSession = true } = {}) {
  const values = sharedValues || new Map()
  const mutations = []
  const businessCalls = []
  const refreshCalls = []
  const prompts = []
  const refreshStarted = deferred()
  const refreshGate = deferred()
  const receivedByUrl = new Map()

  // Explicit browser storage port shared by the actual useCache/auth modules.
  class MemoryStorageCache {
    get(key) { return values.get(key) }
    set(key, value) { mutations.push({ operation: 'set', key, value }); values.set(key, value) }
    delete(key) { mutations.push({ operation: 'delete', key }); values.delete(key) }
  }

  const response = (config, data) => ({ config, data, status: 200, statusText: 'OK', headers: {} })
  const transport = axios.create({
    adapter: async (config) => {
      assert.equal(config.method, 'post')
      assert.equal(config.url, '/admin-api/system/auth/refresh-token?refreshToken=unit-old-refresh')
      refreshCalls.push({ tenant: config.headers.get('tenant-id') })
      refreshStarted.resolve()
      if (holdRefresh) await refreshGate.promise
      if (refreshError) throw refreshError
      return response(config, refreshPayload === undefined ? { code: 0, data: newTokens } : refreshPayload)
    }
  })
  // Both clients are real Axios instances. Their only network boundary is a private adapter.
  transport.create = (config) => axios.create({
    ...config,
    adapter: async (request) => {
      assert.ok(request.url.startsWith('/session-fixture/'), 'unexpected business endpoint')
      const seen = receivedByUrl.get(request.url) || 0
      receivedByUrl.set(request.url, seen + 1)
      businessCalls.push({
        url: request.url,
        authorization: request.headers.get('Authorization'),
        tenant: request.headers.get('tenant-id'),
        visit: request.headers.get('visit-tenant-id')
      })
      return response(request, seen === 0
        ? { code: 401, msg: '访问令牌已过期' }
        : { code: 0, data: { url: request.url } })
    }
  })

  const location = {
    href: 'https://session-fixture.invalid/dcc/controlled-file/view?id=186',
    pathname: '/dcc/controlled-file/view',
    search: '?id=186'
  }
  const notice = message => prompts.push({ message })
  const modules = new Map()
  const sourceFiles = {
    '@/utils/sessionExit': 'src/utils/sessionExit.ts',
    '@/utils/errorMessage': 'src/utils/errorMessage.ts',
    '../config/axios/errorCode': 'src/config/axios/errorCode.ts',
    '@/utils/serviceAvailability': 'src/utils/serviceAvailability.ts',
    '@/hooks/web/useCache': 'src/hooks/web/useCache.ts',
    '@/utils/sessionExit': 'src/utils/sessionExit.ts',
    '@/utils/auth': 'src/utils/auth.ts',
    '@/utils/uuid': 'src/utils/uuid.ts',
    '@/config/axios/config': 'src/config/axios/config.ts',
    './errorCode': 'src/config/axios/errorCode.ts'
  }
  function load(relativePath) {
    if (modules.has(relativePath)) return modules.get(relativePath).exports
    const module = { exports: {} }
    modules.set(relativePath, module)
    const output = ts.transpileModule(fs.readFileSync(path.join(root, relativePath), 'utf8'), {
      fileName: relativePath,
      compilerOptions: {
        module: ts.ModuleKind.CommonJS,
        target: ts.ScriptTarget.ES2022,
        esModuleInterop: true
      },
      transformers: { before: [provideViteEnv] }
    }).outputText
    vm.runInNewContext(output, {
      exports: module.exports,
      module,
      require: (id) => {
        if (sourceFiles[id]) return load(sourceFiles[id])
        if (id === 'axios') return transport
        if (id === 'qs') return require('qs')
        if (id === 'vue') return require('vue')
        if (id === 'web-storage-cache') return MemoryStorageCache
        if (id === '@/utils/jsencrypt') return { decrypt: () => { throw new Error('unexpected login-form decrypt') } }
        if (id === '@/utils/encrypt') return {
          ApiEncrypt: { getEncryptHeader: () => 'x-unit-encrypted' }
        }
        if (id === 'element-plus') return {
          ElMessage: { error: notice, warning: notice },
          ElNotification: { error: notice },
          ElMessageBox: {
            confirm: (...args) => {
              const decision = deferred()
              prompts.push({ args, decision })
              return decision.promise
            }
          }
        }
        throw new Error(`unexpected module dependency: ${id}`)
      },
      __viteEnv: { VITE_APP_TENANT_ENABLE: 'true', VITE_BASE_URL: '', VITE_API_URL: '/admin-api' },
      useI18n: () => ({ t: (key) => key }),
      window: { location },
      console,
      Response,
      crypto: randomSource
    }, { filename: relativePath })
    return module.exports
  }

  const cacheApi = load('src/hooks/web/useCache.ts')
  const auth = load('src/utils/auth.ts')
  const cache = cacheApi.useCache().wsCache
  const keys = cacheApi.CACHE_KEY
  const protectedKeys = [keys.USER, keys.ROLE_ROUTERS, keys.VisitTenantId]
  const profile = {
    user: { id: '910412', username: 'unit-U' },
    roles: ['unit-author'],
    permissions: ['dcc:controlled-file:query']
  }
  const routes = [{ path: '/dcc', children: [{ path: 'controlled-file' }] }]
  cache.set('ACCESS_TOKEN', oldTokens.accessToken)
  cache.set('REFRESH_TOKEN', oldTokens.refreshToken)
  cache.set(keys.TenantId, '1')
  cache.set(keys.THEME, { isDark: false, marker: 'unit-theme' })
  cache.set(keys.LoginForm, { tenantName: 'unit-tenant', username: 'unit-U', rememberMe: false })
  if (authenticatedCache) {
    cache.set(keys.USER, profile)
    cache.set(keys.ROLE_ROUTERS, routes)
    if (visitTenant) cache.set(keys.VisitTenantId, '20000000000000017')
  }
  if (initializeSession) auth.getAuthSessionId()
  const before = new Map(values)
  mutations.length = 0
  const api = load('src/config/axios/service.ts')

  const { sessionExit } = load('src/utils/sessionExit.ts')
  sessionExit.finish = async (reason) => {
    assert.equal(reason, 'expired')
    auth.removeToken()
    location.href = '/login?redirect=' + encodeURIComponent(location.pathname + location.search)
  }
  return {
    ...api, sessionExit: load('src/utils/sessionExit.ts').sessionExit, auth, cache, keys, protectedKeys, before, mutations, businessCalls, refreshCalls,
    prompts, location, refreshStarted, refreshGate,
    request: (name = 'protected', options) => api.service.get(`/session-fixture/${name}`, options)
  }
}

function assertPreservedIdentity(h) {
  for (const key of [h.keys.USER, h.keys.ROLE_ROUTERS, h.keys.VisitTenantId, h.keys.TenantId]) {
    assert.strictEqual(h.cache.get(key), h.before.get(key), `refresh must preserve exact cached ${key}`)
  }
  assert.deepEqual(h.mutations.filter((entry) => h.protectedKeys.includes(entry.key)), [],
    'same-session refresh must not clear and recreate authenticated identity caches')
}

test('HTTP login creates a stable session, refresh preserves it and next login rotates it', () => {
  const h = session({ httpCrypto: true })
  h.auth.setToken(newTokens)
  const first = h.auth.getAuthSessionId()
  assert.match(first, /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/)
  assert.equal(h.auth.getAuthSessionId(), first)
  h.auth.setRefreshedToken(oldTokens)
  assert.equal(h.auth.getAuthSessionId(), first)
  h.auth.removeToken()
  assert.equal(h.auth.getAuthSessionId(), undefined)
  h.auth.setToken(newTokens)
  assert.notEqual(h.auth.getAuthSessionId(), first)
})

function assertNewTokenPair(h) {
  assert.equal(h.auth.getAccessToken(), newTokens.accessToken)
  assert.equal(h.auth.getRefreshToken(), newTokens.refreshToken)
  assert.deepEqual(h.mutations.filter((entry) => entry.operation === 'set').map((entry) => entry.key).sort(),
    ['ACCESS_TOKEN', 'REFRESH_TOKEN'])
  assert.equal(h.refreshCalls.length, 1)
  assert.equal(h.refreshCalls[0].tenant, '1')
}

for (const code of [0, 200]) {
  for (const visitTenant of [false, true]) {
    test(`actual refresh handler code=${code} preserves USER/roles/routes and visit=${visitTenant}`, async () => {
      const h = session({ visitTenant, refreshPayload: { code, data: newTokens } })
      const result = await h.request()
      assert.equal(result.code, 0)
      assertNewTokenPair(h)
      assert.equal(h.businessCalls.length, 2)
      assert.equal(h.businessCalls[0].authorization, 'Bearer unit-old-access')
      assert.equal(h.businessCalls[1].authorization, 'Bearer unit-new-access')
      assert.equal(h.businessCalls[1].visit, visitTenant ? '20000000000000017' : undefined)
      assertPreservedIdentity(h)
      assert.equal(h.prompts.length, 0)
    })
  }
}

test('actual login setToken clears all three old identity caches before storing another account token', () => {
  const h = session()
  const loginPair = { accessToken: 'unit-other-access', refreshToken: 'unit-other-refresh', userId: 991 }
  h.auth.setToken(loginPair)
  const firstTokenWrite = h.mutations.findIndex((entry) => entry.operation === 'set')
  for (const key of h.protectedKeys) {
    assert.equal(h.cache.get(key), undefined)
    const deletionIndex = h.mutations.findIndex((entry) => entry.operation === 'delete' && entry.key === key)
    assert.ok(deletionIndex >= 0 && deletionIndex < firstTokenWrite)
  }
  assert.equal(h.auth.getAccessToken(), loginPair.accessToken)
  assert.equal(h.auth.getRefreshToken(), loginPair.refreshToken)
  for (const key of [h.keys.TenantId, h.keys.THEME, h.keys.LoginForm]) {
    assert.strictEqual(h.cache.get(key), h.before.get(key))
  }
  assert.equal(h.refreshCalls.length, 0)
})

test('HTTP login creates and reuses UUID v4 session identity; refresh preserves it and login renews it', () => {
  const h = session()
  const uuidV4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/
  const initial = h.auth.getAuthSessionId()
  assert.match(initial, uuidV4)
  assert.equal(h.auth.getAuthSessionId(), initial)
  h.auth.setRefreshedToken(newTokens)
  assert.equal(h.auth.getAuthSessionId(), initial)
  h.auth.setToken(newTokens)
  const next = h.auth.getAuthSessionId()
  assert.match(next, uuidV4)
  assert.notEqual(next, initial)
  h.auth.removeToken()
  assert.equal(h.auth.getAuthSessionId(), undefined)
})

test('session identity creation propagates unavailable or failing secure random sources without storing an ID', () => {
  const failure = new Error('unit secure random failure')
  for (const randomSource of [{}, { getRandomValues: () => { throw failure } }]) {
    const h = session({ randomSource, initializeSession: false })
    assert.throws(() => h.auth.getAuthSessionId(), randomSource.getRandomValues ? failure : /不支持安全随机数/)
    assert.equal(h.cache.get('AUTH_SESSION_ID'), undefined)
  }
})

test('two actual 401 handlers share one refresh and replay both requests without losing identity', { timeout: 10000 }, async () => {
  const h = session({ holdRefresh: true })
  const results = Promise.all([h.request('first'), h.request('second')])
  try {
    await h.refreshStarted.promise
    await flush()
    assert.equal(h.businessCalls.length, 2)
    assert.equal(h.refreshCalls.length, 1)
  } finally {
    h.refreshGate.resolve()
  }
  assert.deepEqual((await results).map((result) => result.data.url).sort(),
    ['/session-fixture/first', '/session-fixture/second'])
  assertNewTokenPair(h)
  assert.deepEqual(h.businessCalls.slice(2).map((call) => call.authorization),
    ['Bearer unit-new-access', 'Bearer unit-new-access'])
  assertPreservedIdentity(h)
})

for (const [name, payload] of [
  ['business failure even with token-shaped data', { code: 1002001, msg: 'unit refresh rejected', data: newTokens }],
  ['success missing refreshToken', { code: 0, data: { accessToken: newTokens.accessToken } }],
  ['success missing accessToken', { code: 200, data: { refreshToken: newTokens.refreshToken } }]
]) {
  test(name + ' rejects renewal without persisting invalid data or logging out', async () => {
    const h = session({ refreshPayload: payload })
    await assert.rejects(h.request(), error => error.message.includes('登录续期响应异常'))
    assert.equal(h.refreshCalls.length, 1)
    assert.equal(h.businessCalls.length, 1)
    assert.equal(h.prompts.length, 1)
    assert.equal(h.prompts[0].decision, undefined)
    assert.equal(h.sessionExit.pending, false)
    assert.equal(h.auth.getAccessToken(), oldTokens.accessToken)
    assert.equal(h.auth.getRefreshToken(), oldTokens.refreshToken)
    assert.deepEqual(h.mutations, [])
    assertPreservedIdentity(h)
  })
}

test('late 401 after logout on the login page neither opens a modal nor redirects again', async () => {
  const h = session()
  h.auth.removeToken()
  h.location.pathname = '/login'
  h.location.search = '?redirect=/user/profile'
  h.location.href = 'https://session-fixture.invalid/login?redirect=/user/profile'
  const loginUrl = h.location.href
  await assert.rejects(h.request('login', { ignoreErrorMessage: true }), reason => reason.code === 401)
  assert.equal(h.refreshCalls.length, 0)
  assert.equal(h.prompts.length, 0)
  assert.equal(h.location.href, loginUrl)
  assert.equal(h.auth.getAccessToken(), undefined)
  assert.equal(h.location.href, '/login?redirect=' + encodeURIComponent(h.location.pathname + h.location.search))
})

test('a write that needs renewal is not automatically repeated', async () => {
  const h = session()
  await assert.rejects(h.service.post('/session-fixture/approval', { approval: true }),
    error => error.code === 401 && error.message.includes('未自动重试'))
  assert.equal(h.businessCalls.length, 1)
  assertNewTokenPair(h)
  assertPreservedIdentity(h)
})

test('successful refresh never fabricates absent user identity or permissions', async () => {
  const h = session({ authenticatedCache: false })
  await h.request()
  assertNewTokenPair(h)
  for (const key of h.protectedKeys) assert.equal(h.cache.get(key), undefined)
})

for (const [name, options] of [
  ['network disconnect', { refreshError: new axios.AxiosError('Network Error', 'ERR_NETWORK') }],
  ['timeout', { refreshError: new axios.AxiosError('timeout', 'ECONNABORTED') }],
  ['gateway unavailable', { refreshError: new axios.AxiosError('unavailable', 'ERR_BAD_RESPONSE', null, null, { status: 502 }) }],
  ['server startup failure', { refreshPayload: { code: 500, msg: 'starting' } }]
]) {
  test(`${name} preserves credentials and rejects all queued calls without replay`, async () => {
    const h = session({ ...options, holdRefresh: true })
    const results = Promise.allSettled([h.request('first'), h.request('second')])
    await h.refreshStarted.promise
    await flush()
    h.refreshGate.resolve()
    assert.deepEqual((await results).map(x => x.status), ['rejected', 'rejected'])
    assert.equal(h.businessCalls.length, 2)
    assert.equal(h.refreshCalls.length, 1)
    assert.equal(h.auth.getAccessToken(), oldTokens.accessToken)
    assert.equal(h.auth.getRefreshToken(), oldTokens.refreshToken)
    assertPreservedIdentity(h)
    assert.equal(h.location.href, 'https://session-fixture.invalid/dcc/controlled-file/view?id=186')
    // A later request is allowed to proceed; no refresh lock or pending queue remains.
    assert.equal((await h.request('first')).code, 0)
  })
}

test('confirmed expiry asks once before handing off to the session exit handler', async () => {
  const h = session({ refreshPayload: { code: 401, msg: '刷新令牌已过期' } })
  const exits = []
  h.sessionExit.finish = async reason => { exits.push(reason) }
  await assert.rejects(h.request(), error => error.code === 'SESSION_EXPIRED')
  await assert.rejects(h.request('other'), error => error.code === 401)
  assert.equal(h.prompts.length, 1)
  assert.equal(h.refreshCalls.length, 1)
  assert.equal(h.sessionExit.pending, true)
  assert.deepEqual(exits, [])
  h.prompts[0].decision.resolve()
  await flush()
  assert.deepEqual(exits, ['expired'])
})

test('independent tabs can store the same backend renewal result without invalidating each other', async () => {
  const sharedValues = new Map()
  const pair = { accessToken: newTokens.accessToken, refreshToken: oldTokens.refreshToken }
  const options = { sharedValues, holdRefresh: true, refreshPayload: { code: 0, data: pair } }
  const first = session(options)
  const second = session(options)
  const results = Promise.all([first.request(), second.request()])
  await Promise.all([first.refreshStarted.promise, second.refreshStarted.promise])
  first.refreshGate.resolve()
  await flush()
  second.refreshGate.resolve()
  assert.equal((await results).length, 2)
  assert.equal(first.auth.getAccessToken(), pair.accessToken)
  assert.equal(second.auth.getAccessToken(), pair.accessToken)
  assert.equal(first.businessCalls.length, 2)
  assert.equal(second.businessCalls.length, 2)
  assert.deepEqual(first.mutations.filter(entry => first.protectedKeys.includes(entry.key)), [])
  assertPreservedIdentity(second)
})

for (const refreshPayload of [undefined, { code: 401, msg: '刷新令牌已过期' }]) {
  test(`late renewal ${refreshPayload ? 'failure' : 'success'} cannot overwrite or clear another login`, async () => {
    const h = session({ holdRefresh: true, refreshPayload })
    const request = assert.rejects(h.request(), error => error.code === 'REQUEST_CONTEXT_EXPIRED')
    await h.refreshStarted.promise
    const anotherLogin = { accessToken: 'another-access', refreshToken: 'another-refresh' }
    h.auth.setToken(anotherLogin)
    h.refreshGate.resolve()
    await request
    assert.equal(h.auth.getAccessToken(), anotherLogin.accessToken)
    assert.equal(h.auth.getRefreshToken(), anotherLogin.refreshToken)
    assert.equal(h.businessCalls.length, 1)
    assert.equal(h.location.href, 'https://session-fixture.invalid/dcc/controlled-file/view?id=186')
  })
}

test('closing the first page does not cancel renewal for another live request', async () => {
  const h = session({ holdRefresh: true })
  let active = true
  const first = assert.rejects(h.request('first', { isRequestContextCurrent: () => active }),
    error => error.code === 'REQUEST_CONTEXT_EXPIRED')
  await h.refreshStarted.promise
  const second = h.request('second', { isRequestContextCurrent: () => true })
  await flush()
  active = false
  h.refreshGate.resolve()
  await first
  assert.equal((await second).data.url, '/session-fixture/second')
  assert.deepEqual(h.businessCalls.map(call => call.url),
    ['/session-fixture/first', '/session-fixture/second', '/session-fixture/second'])
  assert.equal(h.refreshCalls.length, 1)
  assert.equal(h.businessCalls[2].authorization, 'Bearer unit-new-access')
  assertNewTokenPair(h)
  assertPreservedIdentity(h)
})

for (const [name, changeTenant] of [
  ['tenant', h => h.auth.setTenantId(2)],
  ['visited tenant', h => h.auth.setVisitTenantId(3)],
  ['visited tenant switched back', h => {
    const initial = h.auth.getVisitTenantId()
    h.auth.setVisitTenantId(3)
    h.auth.setVisitTenantId(initial)
  }]
]) {
  for (const refreshPayload of [undefined, { code: 401, msg: '刷新令牌已过期' }]) {
    test(name + ' change discards late renewal ' + (refreshPayload ? 'failure' : 'success'), async () => {
      const h = session({ holdRefresh: true, refreshPayload })
      const request = assert.rejects(h.request(), error => error.code === 'REQUEST_CONTEXT_EXPIRED')
      await h.refreshStarted.promise
      changeTenant(h)
      const mutations = h.mutations.length
      h.refreshGate.resolve()
      await request
      assert.equal(h.mutations.length, mutations)
      assert.equal(h.businessCalls.length, 1)
      assert.equal(h.prompts.length, 0)
      assert.equal(h.location.href, 'https://session-fixture.invalid/dcc/controlled-file/view?id=186')
    })
  }
}

test('a new tenant starts its own renewal while the previous tenant is still waiting', async () => {
  const h = session({ holdRefresh: true })
  const old = assert.rejects(h.request('old'), error => error.code === 'REQUEST_CONTEXT_EXPIRED')
  await h.refreshStarted.promise
  h.auth.setTenantId(2)
  const current = h.request('current')
  await flush()
  h.refreshGate.resolve()
  await old
  assert.equal((await current).data.url, '/session-fixture/current')
  assert.deepEqual(h.refreshCalls.map(call => String(call.tenant)), ['1', '2'])
  assert.deepEqual(h.businessCalls.map(call => call.url),
    ['/session-fixture/old', '/session-fixture/current', '/session-fixture/current'])
  assert.equal(String(h.businessCalls[2].tenant), '2')
  assert.equal(h.auth.getAccessToken(), newTokens.accessToken)
  assert.equal(h.auth.getRefreshToken(), newTokens.refreshToken)
  assert.deepEqual(h.mutations.map(entry => entry.key), [h.keys.TenantId, 'REFRESH_TOKEN', 'ACCESS_TOKEN'])
})

for (const change of ['login', 'visit', 'logout']) {
  test('a delayed 401 cannot replay an old write after ' + change, async () => {
    const h = session()
    const started = deferred()
    const gate = deferred()
    let attempts = 0
    const result = Promise.allSettled([h.service.post('/session-fixture/approval', { approval: true }, {
      adapter: async config => {
        attempts++
        started.resolve()
        await gate.promise
        return { config, data: { code: attempts === 1 ? 401 : 200 }, headers: {}, status: 200, statusText: 'OK' }
      }
    })])
    await started.promise
    if (change === 'login') h.auth.setToken({ accessToken: 'other-access', refreshToken: 'other-refresh' })
    if (change === 'visit') h.auth.setVisitTenantId(8)
    if (change === 'logout') h.auth.removeToken()
    const mutations = h.mutations.length
    gate.resolve()
    const [settled] = await result
    assert.equal(attempts, 1)
    assert.equal(h.refreshCalls.length, 0)
    assert.equal(h.mutations.length, mutations)
    assert.equal(h.location.href, 'https://session-fixture.invalid/dcc/controlled-file/view?id=186')
    assert.equal(settled.status, 'rejected')
    assert.equal(settled.reason.code, 'REQUEST_CONTEXT_EXPIRED')
  })
}
