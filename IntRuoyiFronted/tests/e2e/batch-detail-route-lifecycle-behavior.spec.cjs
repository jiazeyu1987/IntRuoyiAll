const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const { ref, computed } = require('vue')
const { parse } = require('vue/compiler-sfc')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch/BatchExecutionActiveOrderDetailPage.vue'), 'utf8')
const ast = ts.createSourceFile('page.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const js = ts.transpileModule(ast.statements.filter(n => !ts.isImportDeclaration(n))
  .map(n => n.getText(ast)).join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function setup(access = async () => ({ writable: true })) {
  const route = { path: '/batch-detail', query: { batchExecutionId: '3' } }
  const watchers = [], errors = [], redirects = [], reads = []
  let traceContext
  const permissions = new Set()
  const deps = {
    hasPermission: keys => keys.every(key => permissions.has(key)),
    useMarketReleaseTraceExceptions(context) { traceContext = context; return { orderExceptions: ref(), error: ref('') } },
    ref, computed, defineOptions() {}, onMounted() {}, onActivated() {}, onDeactivated() {}, onBeforeUnmount() {},
    watch: (_, callback) => watchers.push(callback), useRoute: () => route,
    useRouter: () => ({ replace: async target => redirects.push(target) }),
    useWorkflowInteractionLog: () => ({}), canReverseTrace: () => false,
    document: { hidden: false }, clearInterval() {},
    ElMessage: { error: message => errors.push(message) },
    getMarketReleaseAccess: query => { reads.push(query); return access(query) }
  }
  const state = Function(...Object.keys(deps), `${js}; return { refreshMarketReleaseAccess, marketReleaseReadOnly, detail };`)(...Object.values(deps))
  return { state, route, watchers, errors, redirects, reads, traceContext, permissions }
}

test('历史异常只读取有权限、已打开的当前批次和订单的放行事务', () => {
  const h = setup()
  h.route.query.releaseTransactionId = '87'
  h.state.detail.value = { activeOrderId: '95' }
  assert.equal(h.traceContext(), undefined)
  h.permissions.add('mes:pro-edhr-release:query')
  assert.deepEqual(h.traceContext(), { releaseTransactionId: '87', batchExecutionId: '3', activeOrderId: '95' })
  h.route.path = '/other'
  assert.equal(h.traceContext(), undefined)
  h.route.path = '/batch-detail'
  delete h.route.query.releaseTransactionId
  assert.equal(h.traceContext(), undefined)
})

test('leaving a cached detail page does not parse the destination query or read access', async () => {
  const h = setup()
  h.route.path = '/batch-list'
  h.route.query = {}
  h.watchers[0]()
  await h.state.refreshMarketReleaseAccess()
  assert.deepEqual(h.reads, [])
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.redirects, [])
})

test('invalid identifier on the detail route is handled as a visible error', async () => {
  const h = setup()
  h.route.query = {}
  await h.state.refreshMarketReleaseAccess()
  assert.match(h.errors[0], /缺少有效批次执行编号/)
  assert.deepEqual(h.reads, [])
  assert.equal(h.redirects.length, 1)
  assert.equal(h.state.marketReleaseReadOnly.value, true)
})

for (const outcome of ['resolve', 'reject']) {
  test(`late access ${outcome} after navigation cannot redirect or enable edits`, async () => {
    let resolve, reject
    const pending = new Promise((ok, fail) => { resolve = ok; reject = fail })
    const h = setup(() => pending)
    const refresh = h.state.refreshMarketReleaseAccess()
    h.route.path = '/batch-list'
    h.route.query = {}
    if (outcome === 'resolve') resolve({ writable: true })
    else reject(new Error('access denied'))
    await refresh
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.redirects, [])
    assert.equal(h.state.marketReleaseReadOnly.value, true)
  })
}

test('valid detail still checks access with the requested batch identity', async () => {
  const h = setup()
  await h.state.refreshMarketReleaseAccess()
  assert.deepEqual(h.reads, [{ batchExecutionId: '3' }])
  assert.equal(h.state.marketReleaseReadOnly.value, false)
})
