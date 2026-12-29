const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const { ref, computed } = require('vue')
const { parse } = require('vue/compiler-sfc')

const read = path => readFileSync(resolve(__dirname, '../../', path), 'utf8')
const workbench = read('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const detailPage = read('src/views/mes/pro/processpool/ActiveOrderSubmissionDetailPage.vue')
function executable(source, names) {
  const ast = ts.createSourceFile('feedback.ts', source, ts.ScriptTarget.Latest, true)
  const statements = ast.statements.filter(statement => !ts.isImportDeclaration(statement) &&
    (!names || ts.isVariableStatement(statement) && statement.declarationList.declarations.some(
      declaration => names.includes(declaration.name.getText(ast)))))
  if (names) assert.equal(statements.length, names.length)
  return ts.transpileModule(statements.map(statement => statement.getText(ast).replace(/^export /, '')).join('\n'),
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
}
const apiCode = executable(read('src/api/mes/pro/processpool/teamLeader.ts'),
  ['addTeamLeaderActiveOrder', 'getTeamLeaderActiveOrderDetail'])
const addCode = executable(parse(workbench).descriptor.scriptSetup.content,
  ['submitAddActiveOrder', 'resolveErrorMessage', 'activeOrderCommitSuccessMessage'])
const detailCode = executable(parse(detailPage).descriptor.scriptSetup.content)
function evaluate(code, context, names) {
  return Function(...Object.keys(context), `${code}; return { ${names.join(',')} }`)(...Object.values(context))
}
function api(request) {
  return evaluate(apiCode, { request }, ['addTeamLeaderActiveOrder', 'getTeamLeaderActiveOrderDetail'])
}
function requestFailure(error, notifications, configs) {
  return async config => {
    configs.push(config)
    if (config.ignoreErrorMessage !== true) notifications.push(error)
    throw error
  }
}
function addHarness(failure) {
  const messages = [], notifications = [], configs = [], successes = []
  const request = requestFailure(failure, notifications, configs)
  const context = {
    requireWritableHandoff: () => true,
    activeOrderTestResetSubmitting: ref(false), activeOrderErpSyncing: ref(false),
    activeOrderSelectedCandidate: ref({ workOrderId: '42', materialChoices: [] }),
    activeOrderMaterialSelections: ref({}), maintenanceSubmitting: ref(false),
    activeOrderAddDialogVisible: ref(true), activeOrderQuery: { pageNo: 3 },
    requireSelectedActiveOrderCandidateWorkOrderId: async () => '42',
    approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() { throw new Error('不应发布成功') } },
    ...api({ post: request }),
    ElMessage: { error: message => messages.push(message), success: message => successes.push(message) },
    toChineseErrorMessage: message => message,
    requirePositiveNumber: value => value,
    resetActiveOrderForm() { throw new Error('不应清除失败输入') },
    loadActiveOrders() { throw new Error('不应刷新失败加单') }
  }
  return { ...evaluate(addCode, context, ['submitAddActiveOrder']), context, messages, notifications, configs, successes }
}
function detailHarness(failure, { sourceFailure = false, pending } = {}) {
  const messages = [], notifications = [], configs = []
  const route = { params: { activeOrderId: '42' }, query: sourceFailure ? { sourceWorkOrderCode: 'SOURCE' } : {} }
  let fail = true
  const request = {
    get: async config => {
      configs.push(config)
      if (pending) return pending(config)
      if (fail && !sourceFailure) {
        if (config.ignoreErrorMessage !== true) notifications.push(failure)
        throw failure
      }
      return { activeOrderId: config.params.activeOrderId, processes: [{}] }
    }
  }
  const context = {
    ref, computed, defineOptions() {}, onMounted() {}, onBeforeUnmount() {}, watch() {},
    useRoute: () => route, useRouter: () => ({}),
    parsePositiveRouteQueryId: id => id,
    ...api(request),
    getTeamLeaderActiveOrderProductionMaterialLists: async () => [],
    ProWorkOrderApi: { getWorkOrderPage: async (params, options) => {
      configs.push({ params, ...options })
      if (fail && sourceFailure) {
        if (options?.ignoreErrorMessage !== true) notifications.push(failure)
        throw failure
      }
      return { list: [{ code: params.code }] }
    } },
    ElMessage: { error: message => messages.push(message) }
  }
  return { ...evaluate(detailCode, context, ['loadDetail', 'loading', 'detail', 'error']),
    route, messages, notifications, configs, succeed: () => { fail = false } }
}

test('API error-message suppression is opt-in and preserves request rejection and other callers', async () => {
  const failure = new Error('原始业务错误')
  const configs = [], notifications = []
  const request = requestFailure(failure, notifications, configs)
  const calls = api({ get: request, post: request })
  for (const call of [
    () => calls.addTeamLeaderActiveOrder({ workOrderId: '42' }),
    () => calls.getTeamLeaderActiveOrderDetail('42'),
    () => calls.addTeamLeaderActiveOrder({ workOrderId: '42' }, { ignoreErrorMessage: false })
  ]) await assert.rejects(call, error => error === failure)
  assert.equal(notifications.length, 3)
  await assert.rejects(calls.addTeamLeaderActiveOrder({ workOrderId: '42' }, { ignoreErrorMessage: true }), error => error === failure)
  assert.equal(notifications.length, 3)
  assert.equal(configs[3].ignoreErrorMessage, true)
  assert.deepEqual(configs[3].data, { workOrderId: '42' })
})

test('add rejection shows its complete business reason once and keeps the selected order', async () => {
  const reason = '清洁产出物料与订单用料清单不匹配，候选106，实际匹配为空'
  const h = addHarness(Object.assign(new Error('HTTP请求失败'), { response: { data: { msg: reason } } }))
  await h.submitAddActiveOrder()
  assert.deepEqual(h.messages, [reason])
  assert.deepEqual(h.notifications, [])
  assert.deepEqual(h.successes, [])
  assert.equal(h.configs.length, 1)
  assert.equal(h.context.activeOrderAddDialogVisible.value, true)
  assert.equal(h.context.activeOrderSelectedCandidate.value.workOrderId, '42')
  assert.equal(h.context.maintenanceSubmitting.value, false)
})

for (const [failure, shown] of [
  [new Error('未知处理异常，请联系管理员核对记录42'), '未知处理异常，请联系管理员核对记录42'],
  [{ code: 'UNKNOWN' }, '活跃订单加入失败']
]) test(`add unexpected failure remains visible once: ${shown}`, async () => {
  const h = addHarness(failure)
  await h.submitAddActiveOrder()
  assert.deepEqual(h.messages, [shown])
  assert.deepEqual(h.notifications, [])
})

for (const [failure, shown] of [
  [new Error('冻结工序生产物料与工艺路线物料不一致'), '冻结工序生产物料与工艺路线物料不一致'],
  [new Error('未知详情异常42'), '未知详情异常42'],
  [{ response: { data: { msg: '详情权限不足，请核对订单42' } } }, '详情权限不足，请核对订单42'],
  [{ code: 'UNKNOWN' }, '工序提交详情加载失败']
]) test(`detail failure keeps inline reason and displays one floating message: ${shown}`, async () => {
  const h = detailHarness(failure)
  await h.loadDetail()
  assert.deepEqual(h.messages, [shown])
  assert.deepEqual(h.notifications, [])
  assert.equal(h.error.value, shown)
  assert.equal(h.detail.value, undefined)
  assert.equal(h.loading.value, false)
  assert.match(detailPage, /:error="error"/)
  assert.match(detailPage, /@retry="loadDetail"/)
  h.succeed()
  await h.loadDetail()
  assert.equal(h.error.value, '')
  assert.equal(h.detail.value.activeOrderId, '42')
  assert.deepEqual(h.messages, [shown])
})

test('source order failure shares detail feedback ownership without changing global request behavior', async () => {
  const h = detailHarness(new Error('来源订单查询失败，请重试'), { sourceFailure: true })
  await h.loadDetail()
  assert.equal(h.error.value, '来源订单查询失败，请重试')
  assert.deepEqual(h.messages, ['来源订单查询失败，请重试'])
  assert.deepEqual(h.notifications, [])
  assert.equal(h.configs.length, 2)
  assert.ok(h.configs.every(config => config.ignoreErrorMessage === true))
})

test('an obsolete detail failure cannot interrupt a newer successful detail', async () => {
  let rejectOld
  const old = new Promise((resolve, reject) => { rejectOld = reject })
  const h = detailHarness(undefined, { pending: config => config.params.activeOrderId === '42'
    ? old : Promise.resolve({ activeOrderId: '43', processes: [{}] }) })
  const first = h.loadDetail()
  h.route.params.activeOrderId = '43'
  await h.loadDetail()
  rejectOld(new Error('旧订单请求失败'))
  await first
  assert.equal(h.detail.value.activeOrderId, '43')
  assert.equal(h.error.value, '')
  assert.deepEqual(h.messages, [])
  assert.deepEqual(h.notifications, [])
})
