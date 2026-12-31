const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const { nextTick } = require('vue')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')

const script = parse(readFileSync(join(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')).descriptor.scriptSetup.content
const source = ts.createSourceFile('leader.ts', script, ts.ScriptTarget.Latest, true)
const readList = source.statements.filter(s =>
  ts.isFunctionDeclaration(s) && ['getSubmissionList', 'refreshSubmissionList', 'handleDisplayedSubmissionFailure', 'consumeDisplayedSubmissionError'].includes(s.name.text) ||
  ts.isVariableStatement(s) && ['displayedSubmissionFailures', 'refreshBatchApprovedSubmissions'].includes(s.declarationList.declarations[0].name.getText(source)))
const code = ts.transpileModule(readList.map(s => s.getText(source)).join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const reviewModule = {}
new Function('exports', ts.transpileModule(readFileSync(join(__dirname,
  '../../src/views/mes/pro/processpool/components/submissionReviewProblem.ts'), 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(reviewModule)

test('报工列表把成品和配件损耗分开，保留原单位，无单位才显示支', () => {
  const functions = source.statements.filter(s => ts.isVariableStatement(s) &&
    ['isRecord', 'submissionInputLossItems', 'resolveSubmissionLossQuantity', 'formatSubmissionQuantity']
      .includes(s.declarationList.declarations[0].name.getText(source)))
  const js = ts.transpileModule(functions.map(s => s.getText(source)).join('\n'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const display = new Function('resolvePqcPayloadPair', 'isPqcSubmissionRow',
    'resolveSubmissionLossQuantityValue', 'displayDecimal', js + '\nreturn resolveSubmissionLossQuantity')(
    row => ({ rootPayload: row }), row => row.pqc, row => row.lossQuantity, String
  )
  const row = { lossQuantity: 0, inputLosses: [
    { materialName: '吸塑盒', quantity: 1, unitName: '个' },
    { materialName: '弹簧', quantity: 2, unitName: ' ' },
    { materialName: '稀释剂', quantity: '0.001', unitName: '组' }
  ], inputLossReasons: [{ reasonName: '划伤' }, { reasonName: '脱管' }] }
  assert.equal(display(row), '成品 0 支，吸塑盒 1 个，弹簧 2 支，稀释剂 0.001 组')
  assert.equal(display({ ...row, pqc: true, lossQuantity: 1 }), '1 支')
  assert.equal(display({ lossQuantity: 3 }), '3 支')
})

function panel(params = {}) {
  const requests = []
  const ui = {
    ...reviewModule,
    isProductionLeader: { value: true }, handleRefreshActiveOrders: async () => { ui.progressRefreshed = true },
    loading: { value: false }, submissionList: { value: [] }, submissionTotal: {}, loadError: {},
    ALL_PQC_RANGES: 0, pqcApprovalRange: { value: 0 }, clearApprovalSelection() {}, activeLeaderTab: { value: 'PRODUCTION' },
    approvalInvalidation: { syncSession: () => ({ key: 'test' }) }, route: { fullPath: '/leader' },
    queryParams: { pageNo: 1, pageSize: 10, ...params }, nextTick, window: { setTimeout, clearTimeout },
    resolveErrorMessage: (error, message) => error.message || message,
    ElMessage: { error: assert.fail },
    buildSubmissionParams: () => ({ ...ui.queryParams }), enrichSubmissionMaterialNames: async () => {},
    getTeamLeaderSubmissionPage: params => new Promise((resolve, reject) => requests.push({ params, resolve, reject }))
  }
  const actions = new Function(...Object.keys(ui), `let submissionReadGeneration = 0; ${code};
    return { load: getSubmissionList, refresh: refreshSubmissionList, batch: refreshBatchApprovedSubmissions, consume: handleDisplayedSubmissionFailure }`)(...Object.values(ui))
  return { ui, requests, ...actions }
}

test('刷新按钮和签后刷新消费已展示的读取错误，不触发未捕获拒绝，不误报读取成功', async () => {
  for (const action of ['refresh', 'batch']) {
    const h = panel({ leaderType: 'PRODUCTION', allocationView: 'HISTORY' })
    const pending = h[action]()
    await nextTick()
    const failure = Object.assign(new Error('Network Error'), { code: 'ERR_NETWORK' })
    h.requests[0].reject(failure)
    assert.equal(await pending, action === 'refresh' ? false : undefined)
    assert.match(h.ui.loadError.value, /生产报工历史读取失败.*网络连接中断/)
    assert.equal(h.ui.loading.value, false)
    if (action === 'batch') assert.equal(h.ui.progressRefreshed, true)
    assert.throws(() => h.consume(failure), error => error === failure)
  }
})

test('刷新不消费无关异常，列表显示过其他错误也不能掩盖页面代码错误', async () => {
  const { ui, refresh, requests, consume } = panel()
  const failure = new TypeError('render failed')
  ui.loadError.value = '前一次读取失败'
  assert.throws(() => consume(failure), error => error === failure)
  Object.defineProperty(ui.submissionList, 'value', { set() { throw failure } })
  const pending = refresh()
  await nextTick()
  requests[0].resolve({ list: ['new'], total: 1 })
  await assert.rejects(pending, error => error === failure)
})

test('PQC 管理直接平铺不同订单的待审记录，审核后刷新仍显示其他订单', async () => {
  const { ui, load, requests, batch } = panel({ leaderType: 'PQC', pqcFormView: 'CURRENT', submissionReviewStatus: 'PENDING' })
  ui.activeLeaderTab.value = 'PQC'
  ui.isProductionLeader.value = false
  const rows = [{ id: 1, workOrderId: 10, activeOrderId: 11 }, { id: 2, workOrderId: 20, activeOrderId: 21 }]
  const first = load()
  await nextTick()
  requests[0].resolve({ list: rows, total: 2 })
  assert.equal(await first, true)
  assert.deepEqual(ui.submissionList.value, rows)
  assert.equal(ui.submissionTotal.value, 2)
  const refreshed = batch()
  await nextTick()
  requests[1].resolve({ list: [rows[1]], total: 1 })
  await refreshed
  assert.deepEqual(ui.submissionList.value, [rows[1]])
  assert.equal(ui.submissionTotal.value, 1)
})

test('first report query uses page size restored on mount instead of rejecting its own response', async () => {
  const { ui, load, requests } = panel()
  const pending = load()
  ui.queryParams.pageSize = 20
  await nextTick()
  assert.equal(requests[0].params.pageSize, 20)
  requests[0].resolve({ list: ['current'], total: 1 })
  assert.equal(await pending, true)
  assert.deepEqual(ui.submissionList.value, ['current'])
  assert.equal(ui.loading.value, false)
})

test('stale result cannot fill the list or stop a newer spinner, latest request always frees its spinner', async () => {
  const { ui, load, requests } = panel()
  const first = load()
  await nextTick()
  ui.queryParams.pageNo = 2
  const second = load()
  await nextTick()
  requests[0].resolve({ list: ['stale'] })
  assert.equal(await first, false)
  assert.equal(ui.loading.value, true)
  ui.route.fullPath = '/elsewhere'
  requests[1].resolve({ list: ['other route'] })
  assert.equal(await second, false)
  assert.equal(ui.loading.value, false)
  assert.deepEqual(ui.submissionList.value, [])
})

test('leaving the page before pagination settles never issues a request under the new route', async () => {
  const { ui, load, requests } = panel()
  const pending = load()
  ui.route.fullPath = '/elsewhere'
  assert.equal(await pending, false)
  assert.equal(requests.length, 0)
  assert.equal(ui.loading.value, false)
})

test('signature read failures retain the list, order and reason without exposing internal IDs, and rethrow the original error', async () => {
  for (const [params, label] of [
    [{ leaderType: 'PRODUCTION', allocationView: 'WORKBENCH' }, '生产报工管理'],
    [{ leaderType: 'PRODUCTION', allocationView: 'HISTORY' }, '生产报工历史'],
    [{ leaderType: 'PQC', pqcFormView: 'CURRENT' }, 'PQC 检验管理'],
    [{ leaderType: 'PQC', pqcFormView: 'HISTORY' }, 'PQC 检验历史']
  ]) {
    const { ui, load, requests } = panel(params)
    ui.submissionList.value = ['previous']
    const pending = load()
    await nextTick()
    const failure = new Error('读取驳回复核签名失败（订单号=881MO103434，提交记录=11，复核记录=124，签名=61），电子签名命令非法，原因：签名事实未通过完整核验')
    requests[0].reject(failure)
    await assert.rejects(pending, error => error === failure)
    assert.equal(ui.loadError.value, `${label}读取失败。订单 881MO103434 的驳回复核签名未通过核验。请勿重复提交，请联系管理员核对原签名。`)
    assert.doesNotMatch(ui.loadError.value, /提交记录|复核记录|签名=|命令非法/)
    assert.deepEqual(ui.submissionList.value, [])
    assert.equal(ui.submissionTotal.value, 0)
    assert.equal(ui.loading.value, false)
    // The source is frozen for the request even when the displayed leader changes.
    ui.activeLeaderTab.value = 'PRODUCTION'
    assert.match(ui.loadError.value, new RegExp(`^${label}读取失败`))
    const retry = load()
    await nextTick()
    requests[1].resolve({ list: ['verified'], total: 1 })
    assert.equal(await retry, true)
    assert.equal(ui.loadError.value, '')
  }
})

test('列表读取异常说明原因和刷新办法，不透传错误参数或暴露无效的订单号', async () => {
  for (const [failure, reason] of [
    [Object.assign(new Error('eventId=777777'), { code: 'ERR_NETWORK' }), /网络连接中断.*刷新核对/],
    [Object.assign(new Error('eventId=777777'), { code: 500 }), /系统处理时发生异常.*刷新核对/],
    [new Error('读取驳回复核签名失败（订单号=null，提交记录=777777），签名事实未通过完整核验'), /驳回复核签名未通过核验.*联系管理员/]
  ]) {
    const { ui, load, requests } = panel()
    const pending = load()
    await nextTick()
    requests[0].reject(failure)
    await assert.rejects(pending, error => error === failure)
    assert.match(ui.loadError.value, reason)
    assert.doesNotMatch(ui.loadError.value, /eventId|777777|null/)
  }
})

test('an obsolete signature read failure cannot replace a newer successful list', async () => {
  const { ui, load, requests } = panel({ leaderType: 'PRODUCTION', allocationView: 'HISTORY' })
  const oldRead = load()
  await nextTick()
  const newRead = load()
  await nextTick()
  requests[1].resolve({ list: ['current'], total: 1 })
  assert.equal(await newRead, true)
  requests[0].reject(new Error('签名事实未通过完整核验'))
  assert.equal(await oldRead, false)
  assert.deepEqual(ui.submissionList.value, ['current'])
  assert.equal(ui.loadError.value, '')
})
