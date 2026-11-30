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
      // CategoryFilters.apply changes pageNo and emits search -> loadPage, outside filter.apply.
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
test('registration category search stays enabled and successful scope is wired to the template', () => {
  const page = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
  const template = fs.readFileSync('src/components/UnifiedListTemplate/index.vue', 'utf8')
  assert.match(page, /<CategoryFilters[^>]+@search="submitCurrentFilters"/)
  assert.match(page, /:server-filter-applied-filters="appliedExportQuery.listFilters"/)
  assert.match(template, /appliedFilters: \(\) => props.serverFilterAppliedFilters/)
  assert.match(page, /:server-filter-query-version="\(\) => currentRequest.generation.value"/)
  assert.match(template, /queryVersion: \(\) => props.serverFilterQueryVersion\?\.\(\)/)
})
