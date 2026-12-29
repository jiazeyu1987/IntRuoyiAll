const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const load = require('../helpers/load-source-module.cjs')

const filename = 'src/views/erp/production/material-list/index.vue'
const source = fs.readFileSync(path.resolve(__dirname, '../..', filename), 'utf8')
const { descriptor } = parse(source, { filename })
const compiled = compileScript(descriptor, { id: 'material-list-lifecycle' })
assert.deepEqual(compileTemplate({
  source: descriptor.template.content,
  filename,
  id: 'material-list-lifecycle',
  compilerOptions: { bindingMetadata: compiled.bindings }
}).errors, [])
assert.match(source, /@pagination="getList"/)
assert.match(source, /@quick-filter-query="quickFilter\.applyQuickFilter"/)
assert.match(source, /:server-filter-query="getList"/)
assert.match(source, /v-model:page="queryParams\.pageNo"/)
assert.match(source, /v-model:limit="queryParams\.pageSize"/)

const messages = { warning: message => assert.fail(message), error: message => assert.fail(message) }
const multiFilter = load('src/hooks/web/useTableMultiFilter.ts', { vue, 'element-plus': { ElMessage: messages } })
const { useTableQuickFilter } = load('src/hooks/web/useTableQuickFilter.ts', {
  vue,
  'element-plus': { ElMessage: messages },
  '@/hooks/web/useTableMultiFilter': multiFilter
})
const { useLatestListRequest } = load('src/hooks/web/useServerListFilter.ts', { vue })
const { useErpCodeSyncFilter } = load('src/views/erp/components/useErpCodeSyncFilter.ts')
function compilePage(component) {
  const ast = ts.createSourceFile('page.ts', component.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const script = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')
  const js = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return dependencies => new Function(...Object.keys(dependencies), js +
    '\nreturn { queryParams, getList, quickFilter, list, total, loading }')(...Object.values(dependencies))
}
const setupMaterialPage = compilePage(descriptor)
const flush = async () => { await vue.nextTick(); await new Promise(resolve => setImmediate(resolve)) }
const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => { resolve = resolvePromise; reject = rejectPromise })
  return { promise, resolve, reject }
}

// Vue 本身负责 mounted/activated 的顺序与缓存，测试不访问浏览器或服务。
function mountPage({ setupPage = setupMaterialPage, keepAlive = true, query = {}, response = async () => ({ list: [], total: 0 }) } = {}) {
  const route = vue.reactive({ query })
  const requests = []
  let page
  const node = type => ({ type, children: [], parent: null })
  const renderer = vue.createRenderer({
    createElement: node, createText: node, createComment: node,
    insert(child, parent, anchor) {
      if (child.parent) child.parent.children.splice(child.parent.children.indexOf(child), 1)
      const index = anchor ? parent.children.indexOf(anchor) : -1
      parent.children.splice(index < 0 ? parent.children.length : index, 0, child)
      child.parent = parent
    },
    remove(child) {
      if (child.parent) child.parent.children.splice(child.parent.children.indexOf(child), 1)
      child.parent = null
    },
    setText() {}, setElementText() {}, patchProp() {},
    parentNode: child => child.parent,
    nextSibling: child => child.parent?.children[child.parent.children.indexOf(child) + 1] || null
  })
  const visible = vue.ref(true)
  const fetchPage = params => {
    requests.push(structuredClone(params))
    return response(params)
  }
  const Page = { name: 'ErpProductionMaterialList', setup() {
    page = setupPage({
      ...vue,
      defineOptions() {},
      useMessage: () => messages,
      useRoute: () => route,
      useRouter: () => ({}),
      useLatestListRequest,
      useTableQuickFilter,
      useErpCodeSyncFilter,
      useUserTableColumns: () => ({}),
      ErpProductionMaterialListApi: { getGroupPage: fetchPage },
      ErpBomListApi: { getPage: fetchPage }
    })
    return () => vue.h('section')
  } }
  const Other = { render: () => vue.h('main') }
  const app = renderer.createApp({ render: () => keepAlive
    ? vue.h(vue.KeepAlive, null, { default: () => vue.h(visible.value ? Page : Other) })
    : vue.h(Page) })
  app.mount(node('root'))
  return { get page() { return page }, route, requests, visible, unmount: () => app.unmount() }
}

test('物料清单首次显示只查一次，切回时保留筛选并刷新一次', async () => {
  const bom = fs.readFileSync(path.resolve(__dirname, '../../src/views/erp/production/bom-list/index.vue'), 'utf8')
  const mounted = mountPage({ setupPage: compilePage(parse(bom).descriptor) })
  try {
    await flush()
    assert.equal(mounted.requests.length, 1)
    mounted.page.queryParams.bomNumber = 'BOM-1'
    mounted.visible.value = false
    await flush()
    mounted.visible.value = true
    await flush()
    assert.equal(mounted.requests.length, 2)
    assert.equal(mounted.requests[1].bomNumber, 'BOM-1')
  } finally { mounted.unmount() }
})

for (const keepAlive of [false, true]) test(`首次进入只查一次，KeepAlive=${keepAlive}`, async () => {
  const pending = deferred()
  const mounted = mountPage({ keepAlive, query: { productionOrderNo: '881MO103610' }, response: () => pending.promise })
  try {
    await flush()
    assert.equal(mounted.requests.length, 1, 'mounted 与首次 activated 不能重复发请求，即使首个请求还没结束')
    assert.equal(mounted.requests[0].productionOrderNo, '881MO103610')
    assert.equal(mounted.requests[0].pageNo, 1)
    assert.equal(mounted.page.loading.value, true)
    pending.resolve({ list: [{ id: 11 }], total: 1 })
    await flush()
    assert.equal(mounted.page.list.value[0].id, 11)
    assert.equal(mounted.page.total.value, 1)
    assert.equal(mounted.page.loading.value, false)
  } finally { mounted.unmount() }
})

test('缓存返回每次刷新一次，读取新的路由订单参数', async () => {
  const mounted = mountPage({ query: { productionOrderNo: 'ORDER-A' } })
  try {
    await flush()
    for (const order of ['ORDER-B', undefined, 'ORDER-C']) {
      mounted.visible.value = false
      await flush()
      const count = mounted.requests.length
      mounted.route.query = order ? { productionOrderNo: order } : {}
      await flush()
      assert.equal(mounted.requests.length, count, '缓存页失活期间不能查询别的页面路由')
      mounted.visible.value = true
      await flush()
      assert.equal(mounted.requests.length, count + 1)
      assert.equal(mounted.requests.at(-1).productionOrderNo, order)
    }
  } finally { mounted.unmount() }
})

test('筛选回到第一页，翻页与缓存返回保留筛选和每页条数', async () => {
  const mounted = mountPage()
  try {
    await flush()
    mounted.page.queryParams.pageNo = 4
    mounted.page.quickFilter.state.fieldKey = 'sourceBillNo'
    await vue.nextTick()
    mounted.page.quickFilter.state.value = '881PPBOM00004329'
    await mounted.page.quickFilter.applyQuickFilter()
    assert.equal(mounted.requests.length, 2)
    assert.equal(mounted.requests.at(-1).sourceBillNo, '881PPBOM00004329')
    assert.equal(mounted.requests.at(-1).pageNo, 1)
    mounted.page.queryParams.pageNo = 2
    mounted.page.queryParams.pageSize = 20
    await mounted.page.getList()
    assert.equal(mounted.requests.length, 3)
    assert.equal(mounted.requests.at(-1).pageNo, 2)
    assert.equal(mounted.requests.at(-1).pageSize, 20)
    assert.equal(mounted.requests.at(-1).sourceBillNo, '881PPBOM00004329')
    mounted.visible.value = false
    await flush()
    mounted.visible.value = true
    await flush()
    assert.equal(mounted.requests.length, 4)
    assert.equal(mounted.requests.at(-1).sourceBillNo, '881PPBOM00004329')
    assert.equal(mounted.requests.at(-1).pageNo, 2)
    assert.equal(mounted.requests.at(-1).pageSize, 20)
    mounted.page.queryParams.listFilters = JSON.stringify([{ key: 'productionOrderSummary', operator: 'contains', value: '881MO103610' }])
    await mounted.page.getList()
    assert.equal(mounted.requests.length, 5)
    assert.equal(mounted.requests.at(-1).listFilters, mounted.page.queryParams.listFilters)
  } finally { mounted.unmount() }
})

test('查询失败保留已显示数据，错误继续传播且不自动重试', async () => {
  let fail = false
  const failure = new Error('查询失败')
  const mounted = mountPage({ response: async () => {
    if (fail) throw failure
    return { list: [{ id: 11 }], total: 1 }
  } })
  try {
    await flush()
    fail = true
    await assert.rejects(mounted.page.getList(), error => error === failure)
    assert.equal(mounted.requests.length, 2)
    assert.equal(mounted.page.list.value[0].id, 11)
    assert.equal(mounted.page.total.value, 1)
    assert.equal(mounted.page.loading.value, false)
  } finally { mounted.unmount() }
})
