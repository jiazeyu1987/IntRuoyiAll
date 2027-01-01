const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const read = name => fs.readFileSync(path.join(__dirname, '../../src/views/mes/pro/feedback', name), 'utf8')
const compile = text => ts.transpileModule(text, { compilerOptions: {
  target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS
} }).outputText
const contextCode = compile(read('frontlineDeviceEmployeeContext.ts'))
const source = parse(read('FrontlineFixedTemplatePanel.vue')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['isFrontlinePqcProcess', 'isFrontlineProductionProcess', 'switchableProcessOptions',
  'isSameProcess', 'selectedProductionProcessIndex', 'previousProductionProcess', 'nextProductionProcess',
  'handleNavigateProductionProcess']
const navigation = ast.statements.filter(s => ts.isVariableStatement(s)
  ? names.includes(s.declarationList.declarations[0].name.getText(ast))
  : ts.isExpressionStatement(s) && ts.isCallExpression(s.expression) &&
    s.expression.expression.getText(ast) === 'watch' && s.expression.arguments[0].getText(ast) === '() => deviceState.runtimeConfig')
const navigationCode = compile(navigation.map(s => s.getText(ast)).join('\n'))
const processRow = id => ({ activeOrderId: 10, routeId: 20, routeProcessId: id, processId: 100 + id })
const config = id => ({ ...processRow(id), employees: [{ employeeProfileId: id }],
  employeeSwitchSnapshots: [{ actualEmployeeId: id, identityDomain: 'MES_EMPLOYEE_PROFILE', template: { id } }] })

function fixture() {
  const calls = [], employee = Promise.withResolvers()
  const api = {
    getFrontlineRuntimeConfig(params) {
      const pending = Promise.withResolvers()
      calls.push({ params, ...pending })
      return pending.promise
    },
    switchFrontlineActualEmployee: () => employee.promise
  }
  const ctx = {}
  Function('require', 'exports', contextCode)(name => {
    if (name === '@/utils/errorMessage') return { toChineseErrorMessage: x => x }
    if (name === '@/api/mes/pro/feedback') return { ProFeedbackApi: api }
    throw Error(name)
  }, ctx)
  const state = vue.reactive(ctx.createFrontlineDeviceEmployeeState())
  state.processOptions = [1, 2, 3, 4].map(processRow)
  const select = row => ctx.selectFrontlineProcess(state, row)
  const navigation = () => {
    const env = {
      computed: vue.computed, watch: vue.watch, deviceState: state, isPqcMode: vue.ref(false),
      route: { path: '/production' }, frontlinePagePath: '/production',
      hasInitialHandoffQuery: vue.ref(false), hasReturnNotification: vue.ref(false),
      ensureFrontlineRuntimeConfig: ctx.ensureFrontlineRuntimeConfig,
      isProductionProcessNavigationBlocked: vue.ref(false), handleSelectProcess: select, rememberProductionProcess() {},
      showFrontlineError: error => { throw error }
    }
    return Function(...Object.keys(env), navigationCode + ';return handleNavigateProductionProcess')(...Object.values(env))
  }
  return { state, ctx, calls, select, employee, navigation }
}

test('当前工序就绪后只预读相邻工序，点击与全屏预读复用同一请求，命中缓存同步切换', async () => {
  const { ctx, state, calls, select, navigation } = fixture()
  const move = navigation()
  const first = select(processRow(2))
  calls[0].resolve(config(2))
  await first
  await vue.nextTick()
  assert.deepEqual(calls.map(c => c.params.routeProcessId), [2, 3, 1])
  assert.equal(state.selectedProcess.routeProcessId, 2)
  const fullscreen = ctx.preloadFrontlineProductionRuntimeCache(state, [processRow(3)])
  const next = move(1)
  assert.equal(state.selectedProcess.routeProcessId, 3)
  assert.equal(calls.length, 3)
  calls[1].resolve(config(3))
  calls[2].resolve(config(1))
  await Promise.all([next, fullscreen, vue.nextTick()])
  assert.equal(state.runtimeConfig.routeProcessId, 3)
  assert.equal(calls[3].params.routeProcessId, 4)
  calls[3].resolve(config(4))
  const back = move(-1)
  assert.equal(state.runtimeConfig.routeProcessId, 2)
  assert.equal(state.loadingEmployees, false)
  await back
  await ctx.switchFrontlineActualEmployee(state, 2, 'MES_EMPLOYEE_PROFILE')
  assert.equal(state.template.id, 2)
  assert.equal(calls.length, 4)
})

test('连续点击时立刻跟随最后的工序，过期响应和员工模板不能覆盖当前选择', async () => {
  const { ctx, state, calls, select, employee, navigation } = fixture()
  const first = select(processRow(1))
  calls[0].resolve({ ...config(1), employeeSwitchSnapshots: [] })
  await first
  const oldEmployee = ctx.switchFrontlineActualEmployee(state, 1, 'MES_EMPLOYEE_PROFILE')
  const scope = vue.effectScope()
  const move = scope.run(() => navigation())
  const second = move(1)
  const third = move(1)
  assert.equal(state.selectedProcess.routeProcessId, 3)
  assert.equal(state.loadingTemplate, false)
  scope.stop()
  calls[2].resolve(config(3))
  await third
  await ctx.switchFrontlineActualEmployee(state, 3, 'MES_EMPLOYEE_PROFILE')
  calls[1].resolve(config(2))
  employee.resolve(config(1).employeeSwitchSnapshots[0])
  await Promise.all([second, oldEmployee])
  assert.equal(state.runtimeConfig.routeProcessId, 3)
  assert.equal(state.selectedEmployee.userId, 3)
  assert.equal(state.template.id, 3)
  const slow = select(processRow(4))
  await select(processRow(3))
  assert.equal(state.loadingEmployees, false)
  calls[3].reject(Error('旧工序读取失败'))
  await slow
  assert.equal(state.lastError, undefined)
  assert.equal(state.runtimeConfig.routeProcessId, 3)
})

test('旧订单的预读不会回填缓存；当前工序读取失败时明确报错且释放等待状态', async () => {
  const { ctx, state, calls, select } = fixture()
  const old = ctx.ensureFrontlineRuntimeConfig(state, processRow(1))
  state.productionActiveOrderSelectionRequestToken++
  calls[0].resolve(config(1))
  await old
  assert.deepEqual(state.productionRuntimeCache.runtimeConfigByProcessKey, {})
  const current = select(processRow(1))
  calls[1].reject(Error('配置读取失败'))
  await assert.rejects(current, /配置读取失败/)
  assert.equal(state.lastError, '配置读取失败')
  assert.equal(state.loadingEmployees, false)
  assert.equal(state.runtimeConfig, undefined)
})

test('切回缓存工序不覆盖最近一次请求返回的租户开关', async () => {
  const { state, calls, select } = fixture()
  const first = select(processRow(1))
  calls[0].resolve({ ...config(1), internalReportingEnabled: true })
  await first
  assert.equal(state.latestInternalReportingSetting.enabled, true)
  const second = select(processRow(2))
  calls[1].resolve(config(2))
  await second
  assert.equal(state.latestInternalReportingSetting.enabled, false)
  await select(processRow(1))
  assert.equal(state.runtimeConfig.routeProcessId, 1)
  assert.equal(calls.length, 2)
  assert.equal(state.latestInternalReportingSetting.enabled, false)
})
