// Isolated execution of the current read-only component, not business E2E.
// 96e3fb422 removed the conflict/rebuild action and replaced its display with
// ActiveOrderProcessProgress. Backend locks have companion static/Java checks.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const filename = path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderProcessProgress.vue')
const descriptor = parse(fs.readFileSync(filename, 'utf8'), { filename }).descriptor
const ast = ts.createSourceFile('progress.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const script = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')

function harness(api, order = { id: '9007199254741001' }) {
  const calls = [], props = { order }
  let changed, dispose
  const dependencies = {
    ref: value => ({ value }), defineProps: () => props,
    watch: (_source, callback, options) => { assert.equal(options.immediate, true); changed = callback },
    onBeforeUnmount: callback => { dispose = callback },
    getTeamLeaderActiveOrderDetail: async (...args) => { calls.push(args); return api(...args) }
  }
  const code = ts.transpileModule(script + '\nreturn { loadProgress, processes, error, loading, formatQuantity }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const state = new Function(...Object.keys(dependencies), code)(...Object.values(dependencies))
  return { ...state, calls, change: next => { props.order = next; return changed() }, unmount: () => dispose() }
}
const processes = [{ routeProcessId: '9007199254741011', processName: '包装', submittedQuantity: '200.000000', requiredQuantity: '300.500000' }]
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }

test('orders with historical or release evidence remain readable without any rebuild/simulation capability', async () => {
  for (const evidence of [{ hasHistoricalRuntimeData: true }, { releaseApplicationCount: 1 }]) {
    const detail = { ...evidence, processes }
    const original = JSON.stringify(detail)
    const h = harness(async () => detail)
    await h.loadProgress()
    assert.equal(h.calls.length, 1)
    assert.equal(h.calls[0][0], '9007199254741001')
    assert.equal(h.processes.value, processes)
    assert.equal(h.error.value, '')
    assert.equal(h.loading.value, false)
    assert.equal(JSON.stringify(detail), original)
    assert.equal(h.formatQuantity(processes[0].requiredQuantity), '300.5')
  }
  const imports = ast.statements.filter(ts.isImportDeclaration)
    .filter(node => node.moduleSpecifier.text.includes('/api/'))
    .flatMap(node => node.importClause.namedBindings.elements.filter(item => !item.isTypeOnly).map(item => item.name.text))
  assert.deepEqual(imports, ['getTeamLeaderActiveOrderDetail'], 'the current component can only read formal detail')
  assert.doesNotMatch(descriptor.template.content, /rebuild|simulate|重建|推荐.*修复/i)
})

test('an order without evidence is displayed from its formal processes without constructing snapshots', async () => {
  const h = harness(async () => ({ processes }))
  await h.loadProgress()
  assert.equal(h.calls.length, 1)
  assert.equal(h.processes.value, processes)
  assert.equal(h.error.value, '')
  assert.equal(h.loading.value, false)
})

test('server refusal after the read begins is visible and never becomes successful or fabricated progress', async () => {
  const pending = deferred()
  const h = harness(() => pending.promise)
  const request = h.loadProgress()
  assert.equal(h.loading.value, true)
  pending.reject(new Error('已有正式证据，禁止重建'))
  await request
  assert.match(h.error.value, /已有正式证据，禁止重建/)
  assert.deepEqual(h.processes.value, [])
  assert.equal(h.loading.value, false)
  assert.match(descriptor.template.content, /<el-alert v-if="error" :title="error" type="error"/)
})

test('a missing formal process target is an explicit error instead of a successful empty result', async () => {
  const h = harness(async () => ({ processes: [] }))
  await h.loadProgress()
  assert.match(h.error.value, /缺少正式工序目标/)
  assert.deepEqual(h.processes.value, [])
  assert.equal(h.loading.value, false)
})

test('a blocked order does not read and clears previously displayed evidence', async () => {
  const h = harness(async () => ({ processes }))
  await h.loadProgress()
  await h.change({ id: '9007199254741002', readBlocked: true })
  assert.equal(h.calls.length, 1)
  assert.deepEqual(h.processes.value, [])
  assert.match(h.error.value, /不可读取/)
  assert.equal(h.loading.value, false)
})

test('changing the order or unmounting invalidates old reads and their error/success receipts', async () => {
  for (const reject of [false, true]) {
    const old = deferred(), current = deferred()
    const h = harness(id => id === '9007199254741001' ? old.promise : current.promise)
    const first = h.loadProgress()
    const second = h.change({ id: '9007199254741002' })
    assert.equal(h.calls[0][1].isRequestContextCurrent(), false)
    assert.equal(h.calls[0][1].isSuccessReceiptContextCurrent(), false)
    if (reject) old.reject(new Error('过期失败')); else old.resolve({ processes })
    await first
    assert.equal(h.loading.value, true)
    assert.equal(h.error.value, '')
    assert.deepEqual(h.processes.value, [])
    h.unmount()
    assert.equal(h.calls[1][1].isRequestContextCurrent(), false)
    current.resolve({ processes })
    await second
    assert.deepEqual(h.processes.value, [])
    assert.equal(h.error.value, '')
  }
})
