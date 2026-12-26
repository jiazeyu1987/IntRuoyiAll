const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'),
  path = require('node:path'),
  ts = require('typescript'),
  vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const transpile = (source) =>
  ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
const evaluate = (code, requireFn) => {
  const out = {}
  new Function('exports', 'require', transpile(code))(out, requireFn)
  return out
}
const load = (file) =>
  evaluate(fs.readFileSync(file, 'utf8'), (id) =>
    load(path.resolve(path.dirname(file), id + '.ts'))
  )
const model = load('src/views/dcc/registration-certificate/index/listModel.ts')
const stateOptions = load('src/views/dcc/registration-certificate/shared/state.ts')
const renderer = vue.createRenderer({
  createElement: () => ({}),
  createText: () => ({}),
  createComment: () => ({}),
  insert() {},
  remove() {},
  setText() {},
  setElementText() {},
  parentNode: () => null,
  nextSibling: () => null,
  patchProp() {}
})
function mountFilters() {
  const { descriptor } = parse(
    fs.readFileSync('src/views/dcc/registration-certificate/index/ListFilters.vue', 'utf8')
  )
  const query = vue.reactive({ pageNo: 3, pageSize: 10, combinedFilters: {} })
  const applied = vue.reactive({ combinedFilters: {} })
  let searches = 0
  const component = evaluate(compileScript(descriptor, { id: 'filters-test' }).content, (id) =>
    id === 'vue'
      ? vue
      : id.includes('/api/')
        ? {
            getRegistrationCertificateFilterCompanies: async (q) =>
              q === '乙' ? [{ id: '2', name: '乙公司' }] : [{ id: '1', name: '甲公司' }],
            getRegistrationCertificateFilterClassifications: async () => []
          }
        : id.endsWith('/state')
          ? stateOptions
          : model
  ).default
  component.render = () => null
  const app = renderer.createApp(component, {
    query,
    applied,
    'onUpdate:query': (value) => Object.assign(query, value),
    onSearch: () => searches++
  })
  app.mount({})
  return {
    query,
    applied,
    state: app._instance.setupState,
    searches: () => searches,
    unmount: () => app.unmount()
  }
}
test('draft type changes clear only inapplicable values and do not submit', () => {
  const view = mountFilters(),
    state = view.state
  Object.assign(view.query.combinedFilters, {
    certificateType: ['FDA'],
    productName: ['中文'],
    productNameEn: ['English'],
    projectCode: ['P1'],
    reminder: ['NORMAL'],
    expiryDateStart: ['2026-01-01'],
    classification: ['CE|Class I'],
    listingNumber: ['L1']
  })
  view.query.sortField = 'projectCode'
  state.changeTypes()
  assert.equal(view.searches(), 0)
  assert.deepEqual(Object.keys(view.query.combinedFilters).sort(), [
    'certificateType',
    'listingNumber',
    'productName',
    'productNameEn',
    'projectCode'
  ])
  assert.deepEqual(view.query.combinedFilters.projectCode, ['P1'])
  assert.equal(view.query.sortField, 'projectCode')
  view.query.sortField = 'expiryDate'
  state.changeTypes()
  assert.equal(view.query.sortField, undefined)
  assert.deepEqual(view.applied.combinedFilters, {})
  view.unmount()
})
test('CE first approval range and both sort directions apply independently and clear outside CE', () => {
  const view = mountFilters()
  const { state, query } = view
  assert.ok(state.visibleDates.includes('firstApprovalDate'))
  assert.ok(state.sortKeys.includes('firstApprovalDate'))
  query.combinedFilters = { certificateType: ['CE'] }
  state.changeTypes()
  assert.ok(state.visibleDates.includes('firstApprovalDate'))
  assert.ok(!state.visibleDates.includes('approvalDate'))
  state.setText('firstApprovalDateStart', '2021-02-04')
  state.setText('firstApprovalDateEnd', '2021-02-03')
  state.apply()
  assert.match(state.error, /首次批准日期/)
  assert.equal(view.searches(), 0)
  state.setText('firstApprovalDateStart', '2021-02-03')
  query.sortField = 'firstApprovalDate'
  for (const order of ['asc', 'desc']) {
    query.sortOrder = order
    state.apply()
    assert.equal(query.sortField, 'firstApprovalDate')
    assert.equal(query.sortOrder, order)
    assert.deepEqual(query.combinedFilters.firstApprovalDateStart, ['2021-02-03'])
    assert.deepEqual(query.combinedFilters.firstApprovalDateEnd, ['2021-02-03'])
  }
  assert.equal(view.searches(), 2)
  query.combinedFilters.certificateType = ['FDA']
  state.changeTypes()
  assert.equal(query.sortField, undefined)
  assert.equal(query.sortOrder, undefined)
  assert.deepEqual(query.combinedFilters, { certificateType: ['FDA'] })
  view.unmount()
})
test('all seven modes keep the date sort choices aligned with their applicable columns', () => {
  const view = mountFilters()
  const { query, state } = view
  try {
    const dates = { DOMESTIC: 'firstObtainedDate', CE: 'firstApprovalDate', FDA: 'approvalDate' }
    for (let mask = 1; mask < 8; mask++) {
      const types = Object.keys(dates).filter((_, index) => mask & (1 << index))
      query.combinedFilters = mask === 7 ? {} : { certificateType: types }
      state.changeTypes()
      for (const [type, key] of Object.entries(dates)) {
        const applicable = types.includes(type) || (key === 'approvalDate' && types.includes('DOMESTIC'))
        assert.equal(state.sortKeys.filter(value => value === key).length, applicable ? 1 : 0)
        assert.equal(state.visibleDates.includes(key), applicable)
      }
    }
    query.combinedFilters = { certificateType: ['DOMESTIC'] }
    for (const order of ['asc', 'desc']) {
      query.sortField = 'firstObtainedDate'
      query.sortOrder = order
      state.apply()
      assert.equal(query.sortField, 'firstObtainedDate')
      assert.equal(query.sortOrder, order)
    }
    query.combinedFilters.certificateType = ['CE', 'FDA']
    state.changeTypes()
    assert.equal(query.sortField, undefined)
    assert.equal(query.sortOrder, undefined)
    assert.equal(view.searches(), 2)
  } finally {
    view.unmount()
  }
})
test('company selections survive keyword changes, cancel stays draft, confirm does not query', async () => {
  const view = mountFilters(),
    state = view.state
  state.openCompany()
  await vue.nextTick()
  state.companyDraft = ['1']
  state.companyKeyword = '乙'
  await state.searchCompanies()
  state.companyDraft = ['1', '2']
  assert.equal(state.companyCache.size, 2)
  state.companyOpen = false
  assert.equal(view.query.combinedFilters.ownerCompanyId, undefined)
  state.openCompany()
  await vue.nextTick()
  assert.deepEqual(state.companyDraft, [])
  state.companyDraft = ['1', '2']
  state.confirmCompany()
  assert.deepEqual(view.query.combinedFilters.ownerCompanyId, ['1', '2'])
  assert.equal(view.searches(), 0)
  state.companyDraft = []
  state.confirmCompany()
  assert.deepEqual(view.query.combinedFilters.ownerCompanyId, [])
  view.unmount()
})
test('reversed dates keep results, valid single bounds and false survive trimming, reset clears filters', () => {
  const view = mountFilters(),
    state = view.state
  view.query.combinedFilters = {
    certificateType: ['FDA'],
    listingDateStart: ['2026-12-22'],
    listingDateEnd: ['2026-12-21'],
    customerHeld: ['false'],
    customerName: ['  Client  ']
  }
  state.apply()
  assert.equal(view.searches(), 0)
  assert.match(state.error, /列名日期/)
  delete view.query.combinedFilters.listingDateEnd
  state.apply()
  assert.equal(view.searches(), 1)
  assert.equal(view.query.pageNo, 1)
  assert.deepEqual(view.query.combinedFilters.customerHeld, ['false'])
  assert.deepEqual(view.query.combinedFilters.customerName, ['Client'])
  state.clear()
  assert.equal(view.searches(), 2)
  assert.deepEqual(view.query.combinedFilters, {})
  assert.equal(view.query.pageSize, 10)
  view.unmount()
})
