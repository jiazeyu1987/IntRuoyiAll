const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

function handlers(file, names, bindings, prefix = '') {
  const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro', file, 'index.vue'), 'utf8')
  const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
  const nodes = names.map(name => {
    const node = ast.statements.find(n => n.declarationList?.declarations.some(d => d.name.text === name))
    assert.ok(node, name)
    return node.getText(ast)
  })
  const code = ts.transpileModule(prefix + '\n' + nodes.join('\n') + '\nreturn {' + names.join(',') + '}', {
    compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
  }).outputText
  return new Function(...Object.keys(bindings), code)(...Object.values(bindings))
}

test('source drilldown navigates with complete source identity and exact order set', () => {
  const calls = []
  const h = handlers('scheduler-workbench', ['openProcessWipOrders'], { router: { push: q => calls.push(q) } })
  h.openProcessWipOrders({ processId: 4, processName: '清洗', sourceApplyLogId: 10, routeId: 1, routeVersionId: 2, routeProcessId: 3, scheduleOrderIds: [7, 8] })
  assert.deepEqual(calls[0], { name: 'MesProScheduleOrder', query: { currentProcessId: '4', currentProcessName: '清洗', source: 'scheduler-workbench', sourceApplyLogId: '10', sourceRouteId: '1', sourceRouteVersionId: '2', sourceRouteProcessId: '3', sourceScheduleOrderIds: ['7', '8'] } })
})

test('missing source scope refuses navigation', () => {
  const calls = []
  const h = handlers('scheduler-workbench', ['openProcessWipOrders'], { router: { push: q => calls.push(q) } })
  assert.throws(() => h.openProcessWipOrders({ processId: 4, scheduleOrderIds: [7] }), /来源统计范围不完整/)
  assert.throws(() => h.openProcessWipOrders({ processId: 4, sourceApplyLogId: 10, scheduleOrderIds: [] }), /来源统计范围不完整/)
  assert.equal(calls.length, 0)
})

test('explicit all-orders action removes source constraints but keeps process and ordinary query', () => {
  let navigated
  const query = { currentProcessId: '4', currentProcessName: '清洗', source: 'scheduler-workbench', sourceApplyLogId: '10', sourceRouteId: '1', sourceRouteVersionId: '2', sourceRouteProcessId: '3', sourceScheduleOrderIds: ['7'], code: 'SCH' }
  const h = handlers('scheduleorder', ['showAllProcessOrders'], {
    route: { query }, router: { resolve: q => ({ href: JSON.stringify(q) }) }, window: { location: { assign: href => navigated = JSON.parse(href) } }
  })
  h.showAllProcessOrders()
  assert.deepEqual(navigated.query, { currentProcessId: '4', currentProcessName: '清洗', source: 'process-all-orders', code: 'SCH' })
  assert.equal(query.sourceApplyLogId, '10')
})

function deferred() {
  let resolve, reject
  const promise = new Promise((r, j) => { resolve = r; reject = j })
  return { promise, resolve, reject }
}

for (const oldOutcome of ['success', 'failure']) {
  test(`old summary ${oldOutcome} cannot erase a newer summary or start stale WIP loading`, async () => {
    const old = deferred(), latest = deferred()
    const responses = [old.promise, latest.promise]
    const state = { summary: { value: {} }, summaryError: { value: '' }, loading: { value: false }, processWipStatistics: { value: ['initial'] } }
    const secondaryCalls = []
    const h = handlers('scheduler-workbench', ['loadSummary', 'reloadWorkbench'], {
      ...state,
      selectedDate: { value: '2026-12-08' },
      SchedulerWorkbenchApi: { getSummary: () => responses.shift() },
      resolveSchedulerWorkbenchErrorMessage: e => e.message,
      loadSchedulerWorkbenchSecondaryData: async serial => { secondaryCalls.push(serial); state.processWipStatistics.value = ['new WIP'] }
    }, 'let schedulerWorkbenchRequestSerial = 0; let summaryRequestSerial = 0; const isStaleSchedulerWorkbenchRequest = s => s !== schedulerWorkbenchRequestSerial;')
    const first = h.reloadWorkbench()
    const second = h.reloadWorkbench()
    latest.resolve({ sourceApplyLogId: 20 })
    await second
    if (oldOutcome === 'success') old.resolve({ sourceApplyLogId: 10 })
    else old.reject(new Error('old failed'))
    await first
    assert.deepEqual(secondaryCalls, [2])
    assert.equal(state.summary.value.sourceApplyLogId, 20)
    assert.deepEqual(state.processWipStatistics.value, ['new WIP'])
    assert.equal(state.summaryError.value, '')
  })
}
