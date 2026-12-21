const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { loadPanelFunctions } = require('../e2e/frontline-production-panel.cjs')

function load(file, modules) {
  const source = fs.readFileSync(`src/${file}.ts`, 'utf8')
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const api = {}
  new Function('exports', 'require', code)(api, name => {
    assert.ok(name in modules, `unexpected import: ${name}`)
    return modules[name]
  })
  return api
}
function setup(request) {
  const errors = []
  const auth = { session: 'A', tenant: 1, visit: 2, user: '9007199254740992', revision: vue.ref(0) }
  const api = load('hooks/web/useOperationPreferences', {
    vue, 'element-plus': { ElMessage: { error: error => errors.push(error) } },
    '@/config/axios': { default: request },
    '@/utils/auth': { authContextRevision: auth.revision, getAuthSessionId: () => auth.session,
      getTenantId: () => auth.tenant, getVisitTenantId: () => auth.visit },
    '@/store/modules/user': { useUserStoreWithOut: () => ({ getUser: { id: auth.user } }) }
  })
  return { api, errors, auth }
}
test('login, account and tenant changes discard stale preferences and late responses', async () => {
  const reads = []
  const { api, auth } = setup({ get: () => new Promise(resolve => reads.push(resolve)) })
  const first = api.loadOperationPreferences()
  auth.visit = 3
  auth.revision.value++
  const second = api.loadOperationPreferences()
  reads[1]({ 'inspection.range': '后' })
  await second
  reads[0]({ 'inspection.range': '前' })
  await first
  assert.equal(api.readPreference('inspection.range'), '后')
  auth.user = '9007199254740993'
  assert.equal(api.readPreference('inspection.range'), undefined)
  auth.session = undefined
  auth.revision.value++
  assert.equal(api.preferencesReady.value, false)
})
test('cloud settings survive a fresh session, support ordered reset, and do not write when paused', async () => {
  const data = {}
  const request = {
    get: async () => ({ ...data }),
    put: async ({ data: row }) => { data[row.key] = row.value; return true },
    delete: async ({ params }) => {
      for (const key of Object.keys(data)) if (key.startsWith(params.group + '.')) delete data[key]
      return true
    }
  }
  const { api } = setup(request)
  await api.loadOperationPreferences()
  api.rememberPreference('inspection.range', '前')
  await api.savePreference('inspection.range', '后')
  const other = setup(request).api
  await other.loadOperationPreferences()
  assert.equal(other.readPreference('inspection.range'), '后')
  await api.setPreferencesEnabled(false)
  assert.equal(api.readPreference('inspection.range'), undefined)
  api.rememberPreference('inspection.range', '中')
  await api.setPreferencesEnabled(true)
  assert.equal(api.readPreference('inspection.range'), '后')
  api.rememberPreference('production.process', '123')
  await api.resetPreferences('production')
  assert.equal(api.readPreference('production.process'), undefined)
  assert.equal(data['production.process'], undefined)
  assert.equal(data['inspection.range'], '后')
})
test('rapid changes use the latest manual range until confirmed, with failed changes removed', async () => {
  const writes = []
  const { api, errors } = setup({ get: async () => ({ 'inspection.range': '前' }),
    put: () => new Promise(resolve => writes.push(resolve)) })
  await api.loadOperationPreferences()
  api.rememberPreference('inspection.range', '中')
  api.rememberPreference('inspection.range', '后')
  assert.equal(api.readPreference('inspection.range'), '后')
  await new Promise(resolve => setImmediate(resolve))
  writes[0](true)
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(api.readPreference('inspection.range'), '后')
  writes[1](false)
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(api.readPreference('inspection.range'), '中')
  assert.match(errors[0], /保存未确认/)
})
test('failed reads and writes are visible and cannot report a saved preference', async () => {
  const request = { get: async () => { throw Error('读取失败') }, put: async () => false }
  const { api, errors } = setup(request)
  await api.loadOperationPreferences()
  assert.equal(api.preferencesReady.value, false)
  assert.match(errors[0], /读取失败/)
  request.get = async () => ({})
  await api.loadOperationPreferences()
  await assert.rejects(api.savePreference('inspection.range', '前'), /保存未确认/)
  assert.equal(api.readPreference('inspection.range'), undefined)
  assert.match(errors[1], /保存未确认/)
})
test('production process only restores an available exact route version and never overrides a direct task', () => {
  const order = { activeOrderId: 7, routeId: 8, routeVersionId: 9 }
  const options = [1, 2].map(processId => ({ ...order, processId, routeProcessId: 10 + processId, processName: '组装' }))
  const saved = new Map()
  const ctx = { isPqcMode: vue.ref(false), hasInitialHandoffQuery: vue.ref(false), hasReturnNotification: vue.ref(false),
    deviceState: { selectedActiveOrder: order, selectedProcess: options[1] },
    context: {}, readPreference: key => saved.get(key), rememberPreference: (key, value) => saved.set(key, value) }
  const api = loadPanelFunctions(['isFrontlineProductionProcess','isFrontlinePqcProcess','isSameProcess',
    'productionProcessIdentity','rememberProductionProcess','findInitialProcess'], ctx)
  api.rememberProductionProcess(options[1])
  assert.equal(api.findInitialProcess(options), options[1])
  assert.equal(api.findInitialProcess(options, { processId: 1 }), options[0])
  ctx.hasInitialHandoffQuery.value = true
  assert.equal(api.findInitialProcess(options), options[0])
  ctx.hasInitialHandoffQuery.value = false
  order.routeVersionId++
  assert.equal(api.findInitialProcess(options), options[0])
})
test('preset dates are recalculated for the current calendar period and invalid conditions are rejected', () => {
  const dayjs = require('dayjs')
  const fields = [{ key: 'date', type: 'dateRange', label: '日期' }]
  const filters = load('hooks/web/useTableMultiFilter', { vue, 'element-plus': {} })
  const { resolvePreset, parsePresets } = load('components/UnifiedListTemplate/filterPreferences', {
    dayjs: { default: dayjs }, '@/hooks/web/useTableMultiFilter': filters
  })
  const item = { name: '本月', period: 'month', conditions: [{ key: 'date', operator: 'between' }] }
  const date = dayjs('2028-02-23')
  const month = resolvePreset(item, fields, date)[0]
  assert.equal(month.value, '2028-02-01')
  assert.equal(month.valueEnd, '2028-02-29')
  const week = resolvePreset({ ...item, period: 'week' }, fields, dayjs('2026-12-20'))[0]
  assert.equal(week.value, '2026-12-14')
  assert.equal(week.valueEnd, '2026-12-20')
  assert.throws(() => resolvePreset(item, [], date), /已变化/)
  assert.throws(() => parsePresets('{"items":[],"defaultName":"missing"}'), /无效/)
})

test('dynamic tables restore width, visibility and order, keep fixed columns and reset cleanly', async () => {
  let stored = [{ key: 'b', visible: true, width: 175 }, { key: 'removed' }, { key: 'a', visible: false }]
  const { useUserTableColumns } = load('hooks/web/useUserTableColumns', {
    vue: { ...vue, onMounted() {} },
    'element-plus': { ElMessage: { success() {}, error: assert.fail }, ElMessageBox: { confirm: async () => true } },
    '@/api/system/userTableColumnConfig': {
      getUserTableColumnConfig: async () => ({ columns: stored }),
      saveUserTableColumnConfig: async request => { stored = request.columns },
      resetUserTableColumnConfig: async () => { stored = [] }
    }
  })
  const defaults = [{ key: 'id', movable: false }, { key: 'a' }, { key: 'b' }, { key: 'added' },
    { key: 'operation', movable: false, hideable: false }]
  const dynamic = useUserTableColumns('example', defaults, { reorderable: true })
  const keys = table => table.columns.value.map(item => item.key)
  await dynamic.loadConfig()
  assert.deepEqual(keys(dynamic), ['id', 'b', 'a', 'added', 'operation'])
  assert.equal(dynamic.getColumnWidth('b'), 175)
  assert.equal(dynamic.isColumnVisible('a'), false)
  const fixed = useUserTableColumns('example', defaults)
  await fixed.loadConfig()
  assert.deepEqual(keys(fixed), defaults.map(item => item.key))
  const [id, b, a, added, op] = dynamic.columns.value
  await dynamic.saveConfig([id, added, b, a, op])
  await dynamic.handleHeaderDragend(236, 175, { property: 'b' })
  await dynamic.loadConfig()
  assert.deepEqual(keys(dynamic), ['id', 'added', 'b', 'a', 'operation'])
  assert.equal(dynamic.getColumnWidth('b'), 236)
  await dynamic.resetConfig()
  assert.deepEqual(keys(dynamic), defaults.map(item => item.key))
  assert.equal(dynamic.isColumnVisible('a'), true)
})
