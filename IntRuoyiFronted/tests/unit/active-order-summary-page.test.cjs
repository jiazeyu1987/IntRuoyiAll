const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const ts = require('typescript')
const { ref, nextTick } = require('vue')

// Exercise the workbench request state without mounting its unrelated approval and report tabs.
const source = readFileSync(join(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const script = source.slice(source.indexOf('const activeOrderReadScope ='), source.indexOf('const handleRefreshActiveOrders ='))
const code = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function workbench() {
  const pages = []
  let fullReads = 0
  const state = {
    nextTick,
    approvalInvalidation: { syncSession: () => ({ key: 'session' }) },
    route: { fullPath: '/production' },
    activeLeaderTab: ref('PRODUCTION'),
    handoffActiveOrderAnchor: ref(), activeOrderSort: ref(),
    activeOrderQuery: { pageNo: 1, pageSize: 20 },
    activeOrderOptions: ref([]),
    activeOrderTotal: ref(0),
    activeOrderLoading: ref(false),
    getTeamLeaderActiveOrderPage: (params) => new Promise((resolve, reject) => pages.push({ params, resolve, reject })),
    getTeamLeaderActiveOrderList: async () => { fullReads++; return [{ id: 5 }, { id: 6 }] }
  }
  const methods = new Function(...Object.keys(state), `${code}\nreturn {loadActiveOrders, loadActiveOrderFilterRows, findCurrentActiveOrder}`)(...Object.values(state))
  return { ...state, ...methods, pages, fullReads: () => fullReads }
}

test('first load uses restored page size; an older response cannot replace a newer page', async () => {
  const w = workbench()
  const first = w.loadActiveOrders()
  w.activeOrderQuery.pageSize = 50
  await nextTick()
  assert.equal(w.pages[0].params.pageSize, 50)
  w.activeOrderQuery.pageNo = 2
  const second = w.loadActiveOrders()
  await nextTick()
  assert.equal(w.pages[1].params.pageNo, 2)
  w.pages[1].resolve({ list: [{ id: 6 }], total: 51 })
  await second
  w.pages[0].resolve({ list: [{ id: 5 }], total: 1 })
  await first
  assert.equal(w.fullReads(), 0)
  assert.equal(w.activeOrderTotal.value, 51)
  assert.equal(w.activeOrderOptions.value[0].id, 6)
  assert.equal((await w.loadActiveOrderFilterRows()).length, 2)
  assert.equal(w.fullReads(), 1)
})

test('handoff anchor and exact lookup do not rely on membership in the first page', async () => {
  const w = workbench()
  w.handoffActiveOrderAnchor.value = '9007199254740993'
  const pending = w.loadActiveOrders()
  await nextTick()
  assert.equal(w.pages[0].params.activeOrderId, '9007199254740993')
  w.pages[0].resolve({ list: [{ id: '9007199254740993' }], total: 1 })
  await pending
  assert.equal((await w.loadActiveOrderFilterRows()).length, 1)
  assert.equal(w.fullReads(), 0)
  const lookup = w.findCurrentActiveOrder('9007199254740993')
  assert.equal(w.pages[1].params.pageSize, 1)
  w.pages[1].resolve({ list: [], total: 0 })
  assert.equal(await lookup, undefined)
  const failed = w.loadActiveOrders()
  await nextTick()
  w.pages[2].reject(new Error('summary unavailable'))
  await assert.rejects(failed, /summary unavailable/)
  assert.equal(w.activeOrderOptions.value.length, 0)
  assert.equal(w.activeOrderTotal.value, 0)
  assert.equal(w.activeOrderLoading.value, false)
})
