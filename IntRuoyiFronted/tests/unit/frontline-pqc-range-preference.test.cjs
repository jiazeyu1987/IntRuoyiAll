const assert = require('node:assert/strict')
const fs = require('node:fs')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { loadPanelFunctions, panel } = require('../e2e/frontline-production-panel.cjs')
const rangeConstants = {}
new Function('exports', ts.transpileModule(
  fs.readFileSync('src/views/mes/pro/processpool/qaBatchRanges.ts', 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }
).outputText)(rangeConstants)

// Exercise the real preference hook and panel watchers with local unit fixtures only.
function setup(initial = { 'inspection.range': '小包装' }) {
  const auth = vue.reactive({ user: 1, tenant: 1, session: 'first' })
  const revision = vue.ref(0)
  const fixtures = new Map([[1, { ...initial }], [2, { 'inspection.range': '组装' }]])
  const writes = []
  const errors = []
  const source = fs.readFileSync('src/hooks/web/useOperationPreferences.ts', 'utf8')
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const preferences = {}
  const imports = {
    vue,
    'element-plus': { ElMessage: { error: value => errors.push(value) } },
    '@/utils/auth': { authContextRevision: revision, getAuthSessionId: () => auth.session,
      getTenantId: () => auth.tenant, getVisitTenantId: () => undefined },
    '@/store/modules/user': { useUserStoreWithOut: () => ({ getUser: { id: auth.user } }) },
    '@/config/axios': { default: {
      get: async () => ({ ...fixtures.get(auth.user) }),
      put: async ({ data }) => {
        writes.push({ user: auth.user, ...data })
        fixtures.get(auth.user)[data.key] = data.value
        return true
      }
    } }
  }
  const scope = vue.effectScope()
  let api
  const ctx = {
    ...vue, isPqcMode: vue.ref(true), isPqcSpecificTaskEntry: vue.ref(false),
    currentLoginUserId: vue.computed(() => auth.user),
    selectedActiveOrder: vue.ref(), activeOrderSelectionLoading: vue.ref(false),
    deviceState: vue.reactive({ loadingProcesses: false }),
    allSwitchablePqcProcessOptions: vue.ref([]), ALL_PQC_RANGES: rangeConstants.ALL_PQC_RANGES,
    resetPqcBatchSignatureState() { ctx.resets++ }, resets: 0
  }
  scope.run(() => {
    new Function('exports', 'require', code)(preferences, name => {
      assert.ok(name in imports, `Unexpected import ${name}`)
      return imports[name]
    })
    Object.assign(ctx, preferences)
    api = loadPanelFunctions(['selectedPqcRange', 'pqcRangePreferenceError', 'pqcRangeNames',
      'restorePqcRangePreference', 'rememberPqcRangePreference'], ctx)
    Object.assign(ctx, api)
    const watchers = panel.slice(panel.indexOf('watch([', panel.indexOf('const resetPqcBatchSignatureState =')),
      panel.indexOf('const inspectionPosition ='))
    new Function(...Object.keys(ctx), watchers)(...Object.values(ctx))
  })
  async function loadOrder(id = 10, names = ['组装', '小包装']) {
    ctx.activeOrderSelectionLoading.value = true
    ctx.selectedActiveOrder.value = { activeOrderId: id }
    ctx.deviceState.loadingProcesses = true
    ctx.allSwitchablePqcProcessOptions.value = []
    await vue.nextTick()
    ctx.allSwitchablePqcProcessOptions.value = names.map(batchRangeName => ({ batchRangeName }))
    ctx.deviceState.loadingProcesses = false
    ctx.activeOrderSelectionLoading.value = false
    await vue.nextTick()
  }
  async function choose(range) {
    api.selectedPqcRange.value = range
    api.rememberPqcRangePreference(range)
    await new Promise(resolve => setImmediate(resolve))
  }
  return { api, ctx, auth, revision, preferences, writes, fixtures, errors, loadOrder, choose, stop: () => scope.stop() }
}

test('restores only after the selected order and its ranges finish loading, without saving initialization', async t => {
  const env = setup()
  t.after(env.stop)
  await env.preferences.loadOperationPreferences()
  env.ctx.activeOrderSelectionLoading.value = true
  env.ctx.selectedActiveOrder.value = { activeOrderId: 10 }
  env.ctx.deviceState.loadingProcesses = true
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
  assert.equal(env.api.pqcRangePreferenceError.value, '')
  await env.loadOrder()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  assert.equal(env.api.pqcRangePreferenceError.value, '')
  assert.deepEqual(env.writes, [])
  await env.choose('组装')
  assert.deepEqual(env.writes, [{ user: 1, key: 'inspection.range', value: '组装' }])
  await env.loadOrder(11)
  assert.equal(env.api.selectedPqcRange.value, '组装')
  assert.equal(env.writes.length, 1)
  assert.ok(env.ctx.resets > 0)
})

test('account and tenant context changes cannot reuse the previous range', async t => {
  const env = setup()
  t.after(env.stop)
  await env.preferences.loadOperationPreferences()
  await env.loadOrder()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  env.auth.user = 2
  env.auth.session = 'second'
  env.revision.value++
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
  await env.preferences.loadOperationPreferences()
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, '组装')
  env.auth.tenant = 2
  env.revision.value++
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
  assert.deepEqual(env.writes, [])
})

test('disabled preferences use the default and do not save range changes, re-enabling restores the saved range', async t => {
  const env = setup({ enabled: 'false', 'inspection.range': '小包装' })
  t.after(env.stop)
  await env.preferences.loadOperationPreferences()
  await env.loadOrder()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
  await env.choose('组装')
  assert.deepEqual(env.writes, [])
  assert.equal(env.fixtures.get(1)['inspection.range'], '小包装')
  await env.preferences.setPreferencesEnabled(true)
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  await env.preferences.setPreferencesEnabled(false)
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
})

test('an unavailable saved range requires an explicit selection and is never silently replaced or saved', async t => {
  const env = setup()
  t.after(env.stop)
  await env.preferences.loadOperationPreferences()
  await env.loadOrder(10, ['组装'])
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  assert.match(env.api.pqcRangePreferenceError.value, /当前订单不可用.*重新选择/)
  assert.deepEqual(env.writes, [])
  await env.loadOrder(11, [])
  assert.match(env.api.pqcRangePreferenceError.value, /重新选择/)
  assert.match(panel, /v-if="pqcRangeNames.length \|\| pqcRangePreferenceError"/)
  assert.match(panel, /v-if="pqcRouteInspectionRows.length && !pqcRangePreferenceError"/)
  await env.choose(env.ctx.ALL_PQC_RANGES)
  assert.equal(env.api.pqcRangePreferenceError.value, '')
  assert.equal(env.fixtures.get(1)['inspection.range'], String(env.ctx.ALL_PQC_RANGES))
  await env.loadOrder(12, ['组装'])
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
})

test('direct task entry ignores and never overwrites the account range preference', async t => {
  const env = setup()
  t.after(env.stop)
  env.ctx.isPqcSpecificTaskEntry.value = true
  await env.preferences.loadOperationPreferences()
  await env.loadOrder()
  assert.equal(env.api.selectedPqcRange.value, env.ctx.ALL_PQC_RANGES)
  await env.choose('组装')
  assert.deepEqual(env.writes, [])
  env.ctx.isPqcSpecificTaskEntry.value = false
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
})

test('range-list refresh clears batch selection when the same selected range becomes unavailable', async t => {
  const env = setup()
  t.after(env.stop)
  await env.preferences.loadOperationPreferences()
  await env.loadOrder()
  const previousResets = env.ctx.resets
  env.ctx.allSwitchablePqcProcessOptions.value = [{ batchRangeName: '组装' }]
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  assert.match(env.api.pqcRangePreferenceError.value, /重新选择/)
  assert.ok(env.ctx.resets > previousResets)
  env.ctx.allSwitchablePqcProcessOptions.value = [{ batchRangeName: '小包装' }]
  await vue.nextTick()
  assert.equal(env.api.selectedPqcRange.value, '小包装')
  assert.equal(env.api.pqcRangePreferenceError.value, '')
  assert.deepEqual(env.writes, [])
})
