const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const load = path => {
  const exports = {}
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(path, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, { exports, Error, require: () => vue })
  return exports
}
const { useListColumnFilter } = load('src/hooks/web/useListColumnFilter.ts')
const { useLatestListRequest } = load('src/hooks/web/useServerListFilter.ts')
const defer = () => {
  let resolve, reject
  const promise = new Promise((a, b) => { resolve = a; reject = b })
  return { promise, resolve, reject }
}
const condition = value => ({ key: 'name', operator: 'contains', value })
function setup() {
  const scope = vue.effectScope()
  return scope.run(() => {
    const request = useLatestListRequest()
    const model = vue.reactive({ pageNo: 1, pageSize: 20 })
    const applied = vue.ref({})
    let rows, pending
    const query = () => {
      const snapshot = { ...model }
      return request.run(() => pending ? pending.promise : Promise.resolve('OLD rows'), value => {
        rows = value
        applied.value = snapshot
      })
    }
    const filter = useListColumnFilter([{ key: 'name', label: 'Name', type: 'text' }], () => [], () => undefined, {
      enabled: () => true, queryModel: () => model, query,
      appliedFilters: () => applied.value.listFilters,
      queryVersion: () => request.generation.value
    })
    return { model, applied, filter, request, query, scope,
      setPending: value => { pending = value }, rows: () => rows }
  })
}
async function seeded() {
  const s = setup()
  s.filter.state.value.conditions = [condition('OLD')]
  await s.filter.apply()
  s.model.pageNo = 3
  return s
}
for (const first of ['A', 'B']) {
  test(`category query supersedes standard filter, ${first} completes first`, async () => {
    const s = await seeded(), a = defer(), b = defer()
    try {
      s.setPending(a)
      s.filter.state.value.conditions = [condition('NEW')]
      const actionA = s.filter.apply()
      // An independent category search resets pageNo and starts a newer request.
      s.model.pageNo = 1
      s.model.certificateType = 'CE'
      s.setPending(b)
      const actionB = s.query()
      if (first === 'A') { a.resolve('stale'); await actionA; assert.equal(s.request.loading.value, true) }
      b.resolve('CE NEW rows'); assert.equal(await actionB, true)
      if (first === 'B') { a.resolve('stale'); await actionA }
      assert.equal(s.rows(), 'CE NEW rows')
      assert.equal(s.model.pageNo, 1)
      assert.equal(JSON.parse(s.model.listFilters)[0].value, 'NEW')
      assert.equal(s.filter.state.value.appliedConditions[0].value, 'NEW')
      assert.equal(s.filter.error.value, '')
    } finally { s.scope.stop() }
  })
}
test('latest category failure remains an error; stale standard rejection cannot roll back its draft', async () => {
  const s = await seeded(), a = defer(), b = defer()
  try {
    s.setPending(a); s.filter.state.value.conditions = [condition('NEW')]
    const actionA = s.filter.apply()
    s.model.pageNo = 1; s.model.certificateType = 'FDA'; s.setPending(b)
    const actionB = s.query()
    b.reject(Error('category failed')); await assert.rejects(actionB, /category failed/)
    const obsoleteFailure = assert.rejects(actionA, /obsolete filter failed/)
    a.reject(Error('obsolete filter failed')); await obsoleteFailure
    assert.equal(s.rows(), 'OLD rows')
    assert.equal(s.filter.state.value.appliedConditions[0].value, 'OLD')
    assert.equal(JSON.parse(s.model.listFilters)[0].value, 'NEW')
    assert.equal(s.model.pageNo, 1)
    assert.equal(s.filter.error.value, '')
  } finally { s.scope.stop() }
})
test('latest standard failure restores successful filter scope and reports the real error', async () => {
  const s = await seeded(), a = defer()
  try {
    s.setPending(a); s.filter.state.value.conditions = [condition('NEW')]
    const work = s.filter.apply()
    a.reject(Error('standard failed')); await assert.rejects(work, /standard failed/)
    assert.equal(JSON.parse(s.model.listFilters)[0].value, 'OLD')
    assert.equal(s.model.pageNo, 3)
    assert.equal(s.filter.state.value.appliedConditions[0].value, 'OLD')
    assert.equal(s.filter.error.value, 'standard failed')
  } finally { s.scope.stop() }
})
test('standard reset commits empty applied conditions and supersedes a pending filter', async () => {
  const s = await seeded(), a = defer(), reset = defer()
  try {
    s.setPending(a); s.filter.state.value.conditions = [condition('NEW')]
    const actionA = s.filter.apply()
    s.filter.state.value.conditions = []
    delete s.model.listFilters; s.model.pageNo = 1
    s.setPending(reset); const actionReset = s.filter.apply()
    reset.resolve('ALL rows'); await actionReset
    a.resolve('stale'); await actionA
    assert.equal(s.rows(), 'ALL rows')
    assert.equal(s.model.listFilters, undefined)
    assert.equal(s.filter.active.value, false)
    assert.equal(s.filter.error.value, '')
  } finally { s.scope.stop() }
})
test('registration category search stays enabled and successful scope is wired to the template', async () => {
  const page = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
  const filters = fs.readFileSync('src/views/dcc/registration-certificate/index/ListFilters.vue', 'utf8')
  const template = fs.readFileSync('src/components/UnifiedListTemplate/index.vue', 'utf8')
  assert.match(page, /<ListFilters[^>]+@search="submitCurrentFilters"/)
  assert.match(filters, /<el-button(?![^>]*(?:disabled|loading))[^>]*@click="apply"[^>]*>\s*组合查询\s*<\/el-button\s*>/)
  assert.match(page, /<ListFilters[^>]+:applied="appliedExportQuery"/)
  assert.match(filters, /Object.entries\(props.applied.combinedFilters/)
  assert.match(page, /<ExcelExportButton[^>]+:query="appliedExportQuery"/)
  assert.match(template, /appliedFilters: \(\) => props.serverFilterAppliedFilters/)
  assert.match(page, /const currentRequest = useLatestListRequest\(\)/)
  assert.match(template, /queryVersion: \(\) => props.serverFilterQueryVersion\?\.\(\)/)

  const { state, pending } = mountCurrentList(page)
  state.queryParams.combinedFilters = { certificateType: ['CE'] }
  const older = state.submitCurrentFilters()
  state.queryParams.combinedFilters.certificateType[0] = 'FDA'
  const newer = state.submitCurrentFilters()
  assert.equal(state.currentRequest.generation.value, 2)
  assert.equal(pending[0].query.combinedFilters.certificateType[0], 'CE')
  assert.equal(pending[1].query.combinedFilters.certificateType[0], 'FDA')
  assert.deepEqual(state.appliedExportQuery.value, {})
  pending[1].resolve({ list: ['FDA-1'], total: 12 })
  assert.equal(await newer, true)
  assert.deepEqual(state.list.value, ['FDA-1'])
  assert.equal(state.appliedExportQuery.value.combinedFilters.certificateType[0], 'FDA')
  assert.equal(state.currentRequest.loading.value, false)
  pending[0].resolve({ list: ['obsolete CE'], total: 1 })
  assert.equal(await older, false)
  assert.deepEqual(state.list.value, ['FDA-1'])
  assert.equal(state.total.value, 12)
  assert.equal(state.appliedExportQuery.value.combinedFilters.certificateType[0], 'FDA')
  state.queryParams.combinedFilters.certificateType[0] = 'DOMESTIC'
  state.queryParams.pageNo = 2
  const next = state.loadCurrentPagination()
  assert.equal(pending[2].query.combinedFilters.certificateType[0], 'FDA')
  assert.equal(pending[2].query.pageNo, 2)
  pending[2].resolve({ list: ['FDA-2'], total: 12 })
  assert.equal(await next, true)
  assert.deepEqual(state.list.value, ['FDA-2'])
  assert.equal(state.queryParams.combinedFilters.certificateType[0], 'DOMESTIC')
  assert.equal(state.appliedExportQuery.value.combinedFilters.certificateType[0], 'FDA')
  assert.equal(state.currentRequest.loading.value, false)
})

// Run the page's actual submit, result publication and refresh handlers.
function mountCurrentList(page, observeSort = false) {
  const { parse } = require('vue/compiler-sfc')
  const loadSource = require('../helpers/load-source-module.cjs')
  const script = parse(page).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('index.ts', script, ts.ScriptTarget.Latest, true)
  const names = new Set([
    'pageQuery', 'lastAttempt', 'versionTotal', 'hasCertificates', 'initialized',
    'currentRequest', 'loading', 'currentQueryError', 'currentQuerySucceeded', 'currentTableRef',
    'queryParams', 'currentSortState', 'selectedCertificates', 'submittedFilterKey', 'appliedExportQuery',
    'list', 'total', 'submitCurrentFilters', 'loadPage', 'runCurrentQuery', 'loadCurrentPagination',
    'statistics', 'activeTab', 'handleTabChange', 'synchronizingCurrentSort', 'isCurrentColumnVisible',
    'CURRENT_SERVER_SORT_FIELDS', 'applyRegistrationCertificateSort', 'handleCurrentSortChange'
  ])
  const code = ast.statements.filter(node => {
    if (ts.isVariableStatement(node)) {
      return node.declarationList.declarations.some(item => names.has(item.name.getText(ast)))
    }
    return observeSort && ts.isExpressionStatement(node) && /^watch\([\s\S]*appliedExportQuery/.test(node.getText(ast))
  }).map(node => node.getText(ast)).join('\n')
  const pending = []
  const base = 'src/views/dcc/registration-certificate/'
  const model = loadSource(base + 'index/listModel.ts', {
    '../shared/facts': loadSource(base + 'shared/facts.ts'),
    '../shared/state': loadSource(base + 'shared/state.ts')
  })
  const currentColumns = vue.ref(['productName', 'firstObtainedDate'].map(key => ({ key, visible: true })))
  const context = {
    ref: vue.ref, reactive: vue.reactive, watch: vue.watch, nextTick: vue.nextTick, useLatestListRequest,
    currentColumns, labels: model.labels, view: {}, columnLoading: vue.ref(false),
    selectedId: vue.ref(0), layout: { suspend() {}, async restore() {} }, isRegistrationCertificateRoute: () => true,
    ...loadSource(base + 'index/exportScope.ts'),
    ...loadSource(base + 'shared/queryValidation.ts'),
    requestPage(query) {
      const request = defer()
      pending.push({ ...request, query })
      return request.promise
    }
  }
  const js = ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const state = new Function(...Object.keys(context), js +
    '\nreturn {queryParams, currentRequest, appliedExportQuery, list, total, submitCurrentFilters, loadCurrentPagination,' +
    'loadPage, handleTabChange, currentTableRef, currentSortState, handleCurrentSortChange}'
  )(...Object.values(context))
  return { state, pending, currentColumns }
}

test('refreshing the current tab or saving a change or renewal never submits an unfinished filter or sort', async () => {
  const page = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
  const { state, pending } = mountCurrentList(page)
  const params = state.queryParams
  const applied = { certificateType: ['CE'], projectCode: ['PR-17'], firstApprovalDateStart: ['2021-02-03'] }
  const draft = { certificateType: ['DOMESTIC'], projectCode: ['PR-42'], firstObtainedDateEnd: ['2024-10-08'] }
  Object.assign(params, { combinedFilters: applied, sortField: 'firstApprovalDate', sortOrder: 'desc' })
  const submit = state.submitCurrentFilters()
  pending[0].resolve({ list: ['CE'], total: 51 })
  assert.equal(await submit, true)
  Object.assign(params, {
    pageNo: 2, pageSize: 25, projectCodeId: '9123456789012345678',
    combinedFilters: draft, sortField: 'firstObtainedDate', sortOrder: 'asc'
  })
  // Returning from the handling route reloads the applied query, independently of statistics.
  assert.match(page, /\/mdm\/registration-certificate\/handling\/\$\{row.certificateId\}/)
  assert.match(page, /onActivated\(\(\) => \{[^}]*if \(activeTab.value === 'current'\) void loadPage\(\)/)
  for (const refresh of [() => state.handleTabChange('current'), state.loadPage, state.loadCurrentPagination]) {
    const count = pending.length
    const result = refresh()
    assert.equal(pending.length, count + 1)
    const request = pending.at(-1)
    assert.deepEqual(request.query, {
      pageNo: 2, pageSize: 25, projectCodeId: '9123456789012345678',
      combinedFilters: applied, sortField: 'firstApprovalDate', sortOrder: 'desc'
    })
    request.resolve({ list: ['CE updated'], total: 51 })
    await result
    await new Promise(resolve => setImmediate(resolve))
    assert.deepEqual(state.appliedExportQuery.value, request.query)
    assert.deepEqual(params.combinedFilters, draft)
    assert.equal(params.sortField, 'firstObtainedDate')
    assert.equal(params.sortOrder, 'asc')
  }
  params.pageNo = 1
  const next = state.submitCurrentFilters()
  assert.deepEqual(pending.at(-1).query.combinedFilters, draft)
  assert.equal(pending.at(-1).query.sortField, 'firstObtainedDate')
  assert.equal(pending.at(-1).query.sortOrder, 'asc')
  pending.at(-1).resolve({ list: ['DOMESTIC'], total: 1 })
  assert.equal(await next, true)
  assert.deepEqual(state.appliedExportQuery.value.combinedFilters, draft)
})

test('page-size changes request the chosen page and limit with the last applied filters', async () => {
  const page = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
  const { state, pending } = mountCurrentList(page)
  Object.assign(state.queryParams, { keyword: '0313140101', pageSize: 10, pageNo: 2 })
  const first = state.submitCurrentFilters()
  pending[0].resolve({ list: ['second page'], total: 43 })
  await first
  state.queryParams.keyword = 'draft'
  const resized = state.loadCurrentPagination({ page: 1, limit: 20 })
  assert.equal(pending[1].query.keyword, '0313140101')
  assert.equal(pending[1].query.pageNo, 1)
  assert.equal(pending[1].query.pageSize, 20)
  pending[1].resolve({ list: ['first page'], total: 43 })
  await resized
  assert.equal(state.appliedExportQuery.value.pageSize, 20)
  assert.equal(state.queryParams.keyword, 'draft')
})

test('hiding and restoring a sorted optional column only updates the header, without querying or replacing a draft', async t => {
  const page = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
  const scope = vue.effectScope()
  t.after(() => scope.stop())
  const { state, pending, currentColumns } = scope.run(() => mountCurrentList(page, true))
  const settle = () => new Promise(resolve => setImmediate(resolve))
  const indicator = []
  state.currentTableRef.value = {
    clearSelection() {},
    sort(prop, order) {
      assert.ok(currentColumns.value.some(column => column.key === prop && column.visible))
      indicator.push([prop, order])
      state.handleCurrentSortChange({ prop, order })
    },
    clearSort() { indicator.push(null) }
  }
  const key = 'firstObtainedDate'
  const applied = { certificateType: ['DOMESTIC'] }
  Object.assign(state.queryParams, { combinedFilters: applied, pageNo: 1, sortField: key, sortOrder: 'asc' })
  const submitted = state.submitCurrentFilters()
  pending[0].resolve({ list: ['first', 'second'], total: 2 })
  assert.equal(await submitted, true)
  await settle()
  assert.deepEqual(indicator, [[key, 'ascending']])
  state.queryParams.combinedFilters = { certificateType: ['CE'] }
  state.queryParams.pageNo = 3
  const column = currentColumns.value.find(c => c.key === key)
  column.visible = false
  await settle()
  assert.equal(indicator.at(-1), null)
  assert.equal(state.appliedExportQuery.value.sortField, key)
  assert.equal(state.appliedExportQuery.value.sortOrder, 'asc')
  column.visible = true
  await settle()
  assert.deepEqual(indicator.at(-1), [key, 'ascending'])
  assert.equal(pending.length, 1)
  assert.deepEqual(state.list.value, ['first', 'second'])
  assert.equal(state.queryParams.pageNo, 3)
  state.handleCurrentSortChange({ prop: key, order: 'descending' })
  assert.equal(pending.length, 2)
  assert.deepEqual(pending[1].query.combinedFilters, applied)
  assert.equal(pending[1].query.pageNo, 1)
  assert.equal(pending[1].query.sortField, key)
  assert.equal(pending[1].query.sortOrder, 'desc')
  pending[1].resolve({ list: ['second', 'first'], total: 2 })
  await settle()
  assert.equal(pending.length, 2)
  assert.deepEqual(indicator.at(-1), [key, 'descending'])
  assert.equal(state.queryParams.sortOrder, 'desc')
  assert.deepEqual(state.queryParams.combinedFilters, { certificateType: ['CE'] })
  assert.deepEqual(state.list.value, ['second', 'first'])
})
