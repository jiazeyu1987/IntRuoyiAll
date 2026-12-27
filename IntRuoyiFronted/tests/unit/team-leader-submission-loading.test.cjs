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
const readList = source.statements.find(s => ts.isFunctionDeclaration(s) && s.name.text === 'getSubmissionList')
const code = ts.transpileModule(readList.getText(source), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function panel(params = {}) {
  const requests = []
  const ui = {
    loading: { value: false }, submissionList: { value: [] }, submissionTotal: {}, loadError: {},
    pqcApprovalRange: {}, clearApprovalSelection() {}, activeLeaderTab: { value: 'PRODUCTION' },
    approvalInvalidation: { syncSession: () => ({ key: 'test' }) }, route: { fullPath: '/leader' },
    queryParams: { pageNo: 1, pageSize: 10, ...params }, nextTick, window: { setTimeout, clearTimeout },
    resolveErrorMessage: (error, message) => error.message || message,
    ElMessage: { error() {} },
    buildSubmissionParams: () => ({ ...ui.queryParams }), enrichSubmissionMaterialNames: async () => {},
    getTeamLeaderSubmissionPage: params => new Promise((resolve, reject) => requests.push({ params, resolve, reject }))
  }
  const load = new Function(...Object.keys(ui), `let submissionReadGeneration = 0; ${code}; return getSubmissionList`)(...Object.values(ui))
  return { ui, load, requests }
}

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

test('signature read failures retain their list source and original reason until a successful retry', async () => {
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
    assert.equal(ui.loadError.value, `${label}读取失败，${failure.message}`)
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
