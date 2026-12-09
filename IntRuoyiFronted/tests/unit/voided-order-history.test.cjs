const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const root = path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch')
function load(file, dependencies = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(root, file), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const runtime = { exports: {}, require: () => dependencies }
  vm.runInNewContext(code, runtime)
  return runtime.exports
}
const { loadHistoryPage } = load('historyPagination.ts')
function sources(fail = false) {
  const calls = []
  const h = load('historySources.ts', {
    getEdhrBatchHistoryPage: async () => ({ total: 2, list: [1, 2].map(id => ({ id, status: 40, batchExecutionCode: 'EDHR-' + id })) }),
    getEdhrVoidedOrderHistoryPage: async params => {
      calls.push(params)
      if (fail) throw new Error('query failed')
      return { total: 1, list: [{ id: '2128319615838691328', activeOrderId: '2128319615838691329', recordCode: 'BHGSP-1', status: 60, workOrderCode: '881MO072484' }] }
    }
  })
  return { h, calls }
}
test('pre-application void crosses page boundary with exact cycle identity', async () => {
  const { h } = sources()
  const list = h.buildHistorySources({}, () => true)
  const first = await loadHistoryPage(list, 1, 2)
  const second = await loadHistoryPage(list, 2, 2)
  assert.equal(first.total, 3)
  assert.equal(second.total, 3)
  assert.equal(second.list.length, 1)
  const row = second.list[0]
  assert.equal(row.activeOrderId, '2128319615838691329')
  assert.equal(row.recordCode, 'BHGSP-1')
  assert.equal(row.batchExecutionId, undefined)
  assert.equal(row.batchExecutionCode, '未申请')
  assert.equal(row.statusLabel, '已作废')
  assert.equal(row.workOrderCode, '881MO072484')
})
test('filters reach void source and dates use backend format', async () => {
  const { h, calls } = sources()
  await loadHistoryPage(h.buildHistorySources({ workOrderCode: '881MO072484', releaseApprovedTime: ['2026-12-01', '2026-12-03'] }, () => true), 1, 20)
  assert.equal(calls[0].workOrderCode, '881MO072484')
  assert.deepEqual(Array.from(calls[0].releaseApprovedTime), ['2026-12-01 00:00:00', '2026-12-03 23:59:59'])
})
test('missing permission and failed void query surface an error', async () => {
  const { h } = sources(true)
  assert.throws(() => h.buildHistorySources({}, () => false), /没有历史追溯/)
  await assert.rejects(loadHistoryPage(h.buildHistorySources({}, () => true), 1, 20), /query failed/)
})
test('history details route by formal active order ID and remain read only', async () => {
  const page = fs.readFileSync(path.join(root, 'BatchRecordHistoryPage.vue'), 'utf8')
  const script = page.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === 'openActiveOrderDetail'))
  const runtime = { exports: {}, router: { push: async value => { runtime.target = value } }, ElMessage: { error: message => { throw Error(message) } } }
  vm.runInNewContext(ts.transpileModule(statement.getText(ast) + '; exports.open = openActiveOrderDetail', {}).outputText, runtime)
  await runtime.exports.open({ activeOrderId: '2128319615838691329' })
  assert.equal(runtime.target.query.activeOrderId, '2128319615838691329')
  assert.equal(runtime.target.query.batchExecutionId, undefined)
  assert.equal(runtime.target.query.from, '/mes/pro/feedback/edhr-batch-history')
  const detail = fs.readFileSync(path.join(root, 'BatchExecutionActiveOrderDetailPage.vue'), 'utf8')
  assert.match(detail, /:read-only="isHistoryDetail \|\| marketReleaseReadOnly"/)
})

test('specification, exact lots and zero order quantity reach both sources and preserve result columns', async () => {
  const calls = []
  const h = load('historySources.ts', {
    getEdhrBatchHistoryPage: async params => {
      calls.push(params)
      return { total: 1, list: [{ id: 1, status: 40, materialSpecification: 'A-10', orderQuantity: 0, batchCode: 'LOT-1' }] }
    },
    getEdhrVoidedOrderHistoryPage: async params => { calls.push(params); return { total: 0, list: [] } }
  })
  const result = await loadHistoryPage(h.buildHistorySources({ materialSpecification: 'A-10', orderQuantity: 0, exactBatchCode: 'LOT-1', exactMaterialLot: 'IN-1' }, () => true), 1, 20)
  for (const call of calls) {
    assert.equal(call.materialSpecification, 'A-10')
    assert.equal(call.orderQuantity, 0)
    assert.equal(call.exactBatchCode, 'LOT-1')
    assert.equal(call.exactMaterialLot, 'IN-1')
  }
  assert.equal(calls.length, 2)
  assert.equal(result.list[0].materialSpecification, 'A-10')
  assert.equal(result.list[0].orderQuantity, 0)
})
