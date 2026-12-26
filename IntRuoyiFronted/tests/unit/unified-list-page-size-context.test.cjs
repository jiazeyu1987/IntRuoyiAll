const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')

const dialogInjectionKey = Symbol('dialog')
const storage = new Map()
const renderer = vue.createRenderer({
  createElement: () => ({}), createText: () => ({}), createComment: () => ({}),
  insert() {}, remove() {}, setText() {}, setElementText() {}, patchProp() {},
  parentNode: () => null, nextSibling: () => null
})
function loadComponent(file) {
  const filename = path.resolve(__dirname, '../../src/components', file)
  const descriptor = parse(fs.readFileSync(filename, 'utf8')).descriptor
  const code = ts.transpileModule(compileScript(descriptor, { id: file }).content, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const module = { exports: {} }
  const modules = {
    vue,
    'element-plus': { dialogInjectionKey, ElMessage: { warning() {} } },
    '@/hooks/web/useOperationPreferences': {
      preferencesEnabled: vue.ref(true), readPreference: key => storage.get(key),
      rememberPreference: (key, value) => storage.set(key, value)
    },
    'vue-router': { useRoute: () => ({ matched: [{ path: '/test/:id' }], path: '/test/123' }) },
    '@/store/modules/app': { useAppStore: () => ({ currentSize: 'default' }) },
    '@/hooks/web/useTableTouchColumnResize': { useTableTouchColumnResize() {} },
    '@/hooks/web/useListColumnFilter': {
      buildListColumnFilters: () => [],
      useListColumnFilter: () => ({
        state: vue.ref({ conditions: [], appliedConditions: [] }),
        active: vue.ref(false), rows: vue.ref([]), loading: vue.ref(false),
        error: vue.ref(''), apply: async () => {}, reset() {}
      })
    }
  }
  const requireModule = name => {
    if (name in modules) return modules[name]
    if (name.endsWith('.vue')) return { default: {} }
    throw new Error(`Unexpected import: ${name}`)
  }
  const window = { location: { pathname: '/test' }, localStorage: {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value)
  } }
  Function('require', 'module', 'exports', 'document', 'window', 'ref', code)(
    requireModule, module, module.exports, { body: { clientWidth: 1400 } }, window, vue.ref
  )
  return { ...module.exports.default, render: () => null }
}

test('page size memory does not leak from a dialog into a page with the same table key', () => {
  storage.clear()
  storage.set('list.size.shared%3Adialog', '30')
  const page = mount(Pagination, {
    storageKey: 'shared:page', defaultPageSize: 20, limit: 50, total: 100
  })
  assert.deepEqual(page.updates, [20])
  page.unmount()
})
const List = loadComponent('UnifiedListTemplate/index.vue')
const Pagination = loadComponent('Pagination/index.vue')

function mount(component, props, dialog = false) {
  let instance
  const updates = []
  const app = renderer.createApp({ setup() {
    if (dialog) vue.provide(dialogInjectionKey, {})
    return () => vue.h(component, { ...props,
      ref: vm => { if (vm) instance = vm.$ },
      'onUpdate:limit': value => updates.push(value)
    })
  } })
  app.mount({})
  return { state: instance.setupState, updates, unmount: () => app.unmount() }
}
const rows = Array.from({ length: 45 }, (_, id) => ({ id }))

test('registration layout owns both page and limit without a second preference overwriting either', () => {
  const key = 'dcc.registrationCertificate.current.listV3.CE'
  const captured = []
  const props = { page: 2, limit: 30, total: 200, pageSizeManagedByParent: true }
  const view = mount(List, { ...props, tableKey: key })
  assert.equal(view.state.resolvedLimit, 30)
  assert.equal(view.state.resolvedPage, 2)
  assert.deepEqual(view.updates, [])
  view.unmount()

  storage.clear()
  const page = mount(Pagination, { ...props, storageKey: key + ':page', onPagination: event => captured.push(event) })
  assert.deepEqual(page.updates, [])
  page.state.handleSizeChange(50)
  assert.deepEqual(captured, [{ page: 2, limit: 50 }])
  assert.equal(storage.size, 0)
  page.unmount()

  const index = fs.readFileSync(path.resolve(__dirname,
    '../../src/views/dcc/registration-certificate/index/index.vue'), 'utf8')
  assert.match(index, /<UnifiedListTemplate\s[^>]*page-size-managed-by-parent/)
  assert.doesNotMatch(index, /useOperationPreferences/)
})

for (const dialog of [true, false]) {
  const size = dialog ? 10 : 20
  test(`${dialog ? 'dialog' : 'page'}: local rows start with ${size} and page correctly`, async () => {
    const view = mount(List, { tableKey: 'test', rows }, dialog)
    assert.equal(view.state.defaultPageSize, size)
    assert.equal(view.state.resolvedLimit, size)
    assert.equal(view.state.resolvedTotal, 45)
    assert.equal(view.state.pageRows.length, size)
    view.state.updatePage(2)
    await vue.nextTick()
    assert.equal(view.state.pageRows[0].id, size)
    view.state.updateLimit(30)
    await view.state.handleStandardFilterQuery()
    assert.equal(view.state.resolvedLimit, 30, 'filtering must retain the chosen size')
    assert.equal(rows.length, 45, 'paging must not mutate source rows')
    view.unmount()
  })
  test(`${dialog ? 'dialog' : 'page'}: filterRows also page before any condition is applied`, () => {
    const view = mount(List, { tableKey: 'test', filterRows: rows }, dialog)
    assert.equal(view.state.resolveRows(rows).length, size)
    assert.equal(view.state.resolvedTotal, 45)
    view.unmount()
  })
  test(`${dialog ? 'dialog' : 'page'}: server list receives context size before parent mount`, () => {
    const view = mount(List, { tableKey: 'test', serverFilter: true, limit: 50, total: 100 }, dialog)
    assert.deepEqual(view.updates, [size])
    assert.equal(view.state.resolveRows(rows), rows, 'server pages must not be sliced locally')
    view.unmount()
  })
  test(`${dialog ? 'dialog' : 'page'}: Pagination restores context default and explicit user preference`, () => {
    const key = `test:${dialog ? 'dialog' : 'page'}`
    storage.clear()
    const initial = mount(Pagination, { storageKey: key, defaultPageSize: size, limit: 50, total: 100 })
    assert.deepEqual(initial.updates, [size])
    initial.unmount()
    storage.set(`list.size.${encodeURIComponent(key)}`, '30')
    const remembered = mount(Pagination, { storageKey: key, defaultPageSize: size, limit: 50, total: 100 })
    assert.deepEqual(remembered.updates, [30])
    remembered.unmount()
  })
}

test('a remembered size equal to the incoming limit wins over parent initialization', () => {
  storage.clear()
  storage.set('list.size.test%3Apage', '50')
  const page = mount(Pagination, { storageKey: 'test:page', limit: 50, defaultPageSize: 20, total: 150 })
  assert.deepEqual(page.updates, [50])
  page.unmount()
})

test('anonymous paging uses the route pattern rather than a business record id', () => {
  storage.clear()
  const page = mount(Pagination, { limit: 20, total: 150 })
  page.state.handleSizeChange(30)
  assert.deepEqual([...storage.keys()], ['list.size.' + encodeURIComponent('route:/test/:id:0')])
  page.unmount()
})
