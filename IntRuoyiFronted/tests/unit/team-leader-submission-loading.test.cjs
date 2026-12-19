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

function panel() {
  const requests = []
  const ui = {
    loading: { value: false }, submissionList: { value: [] }, submissionTotal: {}, loadError: {},
    pqcApprovalRange: {}, clearApprovalSelection() {}, activeLeaderTab: { value: 'PRODUCTION' },
    approvalInvalidation: { syncSession: () => ({ key: 'test' }) }, route: { fullPath: '/leader' },
    queryParams: { pageNo: 1, pageSize: 10 }, nextTick, window: { setTimeout, clearTimeout },
    buildSubmissionParams: () => ({ ...ui.queryParams }), enrichSubmissionMaterialNames: async () => {},
    getTeamLeaderSubmissionPage: params => new Promise(resolve => requests.push({ params, resolve }))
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
