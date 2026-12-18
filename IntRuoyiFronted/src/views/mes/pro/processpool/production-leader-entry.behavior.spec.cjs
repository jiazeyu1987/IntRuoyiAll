const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const { computed, nextTick, ref, watch } = require('vue')
const { parse } = require('vue/compiler-sfc')

const read = file => parse(readFileSync(join(__dirname, file), 'utf8')).descriptor
const entry = read('ProductionLeaderWorkbenchPage.vue')
const workbench = read('TeamLeaderWorkbenchPage.vue').scriptSetup.content.replace(/\r\n/g, '\n')

function run(script, deps, result) {
  const js = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
  return new Function(...Object.keys(deps), `${js}\nreturn ${result}`)(...Object.values(deps))
}

const required = { packagingLeader: false, signatureRequired: true }
function gate(verifyProductionLeaderEntry, getLeaderEntryPolicy = async () => required) {
  const lifecycle = {}
  const authContextRevision = ref(0)
  const script = entry.scriptSetup.content
  const state = run(script.slice(script.indexOf('const userStore'), script.indexOf('defineOptions')), {
    computed, ref, watch, authContextRevision, verifyProductionLeaderEntry, getLeaderEntryPolicy,
    useUserStore: () => ({ getUser: { id: 12 }, getRoles: [] }),
    toChineseErrorMessage: text => text,
    onActivated: fn => { lifecycle.activate = fn }, onDeactivated: fn => { lifecycle.leave = fn },
    onBeforeUnmount: fn => { lifecycle.unmount = fn }
  }, '{ credential, verifyEntry, verified, entryError, policy, loadPolicy, isPackagingLeader }')
  return { ...state, ...lifecycle, authContextRevision }
}

test('when required, only an explicit successful verification mounts the workbench; credentials are cleared', async () => {
  assert.match(entry.template.content, /<TeamLeaderWorkbenchPage\s+v-if="verified"/)
  let calls = 0
  const page = gate(async () => {
    if (++calls === 1) throw new Error('验证失败')
    return calls === 3
  })
  await page.verifyEntry()
  assert.equal(calls, 0)
  for (const accepted of [false, false, true]) {
    page.credential.value = 'test-input'
    await page.verifyEntry()
    assert.equal(page.verified.value, accepted)
    assert.equal(Boolean(page.entryError.value), !accepted)
    assert.equal(page.credential.value, '')
  }
  page.leave()
  page.activate()
  assert.equal(page.verified.value, false)
})

test('late verification cannot unlock another visit or session', async () => {
  for (const invalidate of [p => { p.leave(); p.activate() }, p => p.authContextRevision.value++]) {
    let finish
    const page = gate(() => new Promise(resolve => { finish = resolve }))
    await nextTick()
    page.credential.value = 'test-input'
    const pending = page.verifyEntry()
    invalidate(page)
    finish(true)
    await pending
    assert.equal(page.verified.value, false)
  }
})

test('disabled policy admits the selected role and every re-entry reads the policy again', async () => {
  for (const packagingLeader of [true, false]) {
    let calls = 0
    const page = gate(assert.fail, async () => ({ packagingLeader, signatureRequired: ++calls > 1 }))
    assert.equal(page.verified.value, false)
    page.activate()
    await nextTick()
    assert.equal(page.verified.value, true)
    assert.equal(page.isPackagingLeader.value, packagingLeader)
    page.leave()
    assert.equal(page.verified.value, false)
    page.activate()
    await nextTick()
    assert.equal(calls, 2)
    assert.equal(page.verified.value, false)
    assert.equal(page.policy.value.signatureRequired, true)
  }
})

test('missing, malformed or failed policies block entry until a valid retry', async () => {
  const responses = [undefined, { signatureRequired: false }, { ...required, signatureRequired: 0 }, new Error('无权限')]
  for (const response of responses) {
    let retry = false
    const page = gate(assert.fail, async () => {
      if (retry) return { ...required, signatureRequired: false }
      if (response instanceof Error) throw response
      return response
    })
    await nextTick()
    assert.equal(page.verified.value, false)
    assert.equal(page.policy.value, undefined)
    assert.match(page.entryError.value, /无法读取/)
    retry = true
    await page.loadPolicy()
    assert.equal(page.verified.value, true)
    assert.equal(page.entryError.value, '')
  }
})

test('a stale disabled policy cannot unlock another tenant or visit', async () => {
  for (const change of [p => { p.leave(); p.activate() }, p => p.authContextRevision.value++]) {
    let resolveOld
    const previous = new Promise(resolve => { resolveOld = resolve })
    let calls = 0
    const page = gate(assert.fail, () => ++calls === 1 ? previous : Promise.resolve(required))
    change(page)
    await nextTick()
    resolveOld({ ...required, signatureRequired: false })
    await nextTick()
    assert.equal(page.verified.value, false)
    assert.equal(page.policy.value.signatureRequired, true)
  }
})

function openTab(storage, { user = 12, tenant = 7, visit, query = {} } = {}) {
  const loads = []
  const tab = ref('report')
  const load = workbench.slice(workbench.indexOf('watch(activeProductionModuleTab, async'),
    workbench.indexOf('const loadLegacyProductionWorkbenchData'))
  const init = workbench.slice(workbench.indexOf('if (showProductionModuleTabs.value) {\n  const tabKey'),
    workbench.indexOf('const listColumnFilterDefinitions0'))
  run(load + init, {
    watch, onMounted: fn => fn(), activeProductionModuleTab: tab,
    showProductionModuleTabs: ref(true), activeLeaderTab: ref('PRODUCTION'), isProductionLeader: ref(true),
    currentUser: { getUser: { id: user } }, getTenantId: () => tenant, getVisitTenantId: () => visit,
    route: { query }, localStorage: { getItem: k => storage.get(k), setItem: (k, v) => storage.set(k, v) },
    queryParams: {}, clearInitialSubmissionVisibleDefaultFilter: () => {},
    getSubmissionList: async () => loads.push(tab.value),
    loadActiveOrders: async () => loads.push('activeOrder'),
    refreshProductionPersonnel: async () => loads.push('personnel')
  }, 'undefined')
  return { tab, loads }
}

test('all four tabs reopen with a single matching load, scoped by tenant and account', async () => {
  const storage = new Map()
  let page = openTab(storage)
  assert.deepEqual(page.loads, ['report'])
  for (const tab of ['activeOrder', 'personnel', 'report', 'reportHistory']) {
    page.tab.value = tab
    await nextTick()
    page = openTab(storage)
    await nextTick()
    assert.equal(page.tab.value, tab)
    assert.deepEqual(page.loads, [tab])
  }
  for (const scope of [{ user: 13 }, { tenant: 8 }, { visit: 9 }]) {
    assert.equal(openTab(storage, scope).tab.value, 'report')
  }
  assert.equal(openTab(storage, { query: { handoffTaskId: '1' } }).tab.value, 'report')
  assert.equal(openTab(storage, { query: { eventId: '2' } }).tab.value, 'report')
  assert.equal(openTab(storage).tab.value, 'reportHistory')
  assert.equal(openTab(storage, { query: { workbenchTab: 'activeOrder' } }).tab.value, 'activeOrder')
})
