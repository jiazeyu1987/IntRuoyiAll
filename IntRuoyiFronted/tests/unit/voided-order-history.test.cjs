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
  const runtime = { exports: {}, route: { query: {} }, queryParams: { pageNo: 1 },
    router: { replace: async value => { runtime.saved = value }, push: async value => { runtime.target = value } },
    ElMessage: { error: message => { throw Error(message) } } }
  vm.runInNewContext(ts.transpileModule(statement.getText(ast) + '; exports.open = openActiveOrderDetail', {}).outputText, runtime)
  await runtime.exports.open({ activeOrderId: '2128319615838691329' })
  assert.equal(runtime.saved.query.historyListState, runtime.target.query.historyListState)
  assert.equal(runtime.target.query.activeOrderId, '2128319615838691329')
  assert.equal(runtime.target.query.batchExecutionId, undefined)
  assert.equal(runtime.target.query.from, '/mes/pro/feedback/edhr-batch-history')
  const detail = fs.readFileSync(path.join(root, 'BatchExecutionActiveOrderDetailPage.vue'), 'utf8')
  assert.match(detail, /:read-only="isHistoryDetail \|\| marketReleaseReadOnly"/)
})

test('历史页缓存后连续签两张单，第二次按新工单重新查第一页，不沿用旧条件', () => {
  const page = fs.readFileSync(path.join(root, 'BatchRecordHistoryPage.vue'), 'utf8')
  const init = page.slice(page.indexOf('const emptyHistoryQuery'), page.indexOf('const queryParams ='))
  const hooks = page.slice(page.indexOf('let historyDeactivated'), page.indexOf('onMounted(() =>'))
  const runtime = {
    route: { query: { batchExecutionId: '89', workOrderCode: '881MO105394', batchCode: '2611076' } },
    queryParams: { pageNo: 3, pageSize: 50, workOrderCode: '881MO008486', batchCode: '20191211', productName: '旧产品' },
    onActivated: fn => { runtime.enter = fn }, onDeactivated: fn => { runtime.leave = fn },
    restoreHistoryFilterState() {}, getBatchList() { runtime.reads++ }, reads: 0
  }
  vm.runInNewContext(ts.transpileModule(init + hooks, {}).outputText, runtime)
  runtime.enter()
  assert.equal(runtime.reads, 0)
  runtime.leave()
  runtime.enter()
  assert.equal(runtime.reads, 1)
  assert.equal(runtime.queryParams.pageNo, 1)
  assert.equal(runtime.queryParams.pageSize, 50)
  assert.equal(runtime.queryParams.workOrderCode, '881MO105394')
  assert.equal(runtime.queryParams.batchCode, '2611076')
  assert.equal(runtime.queryParams.productName, '')
})

test('双签流程可追溯但不显示已放行，不得混用正式事务', async () => {
  const item = { id: 90, status: 0, releaseStatus: 'SIGNATURE_FLOW_COMPLETED', workOrderCode: '881MO008486',
    flowProductionAt: 100, flowMarketAt: 200 }
  const h = load('historySources.ts', {
    getEdhrBatchHistoryPage: async params => {
      assert.equal(params.includeReleaseRehearsals, true)
      return { total: 1, list: [item] }
    }
  })
  const source = h.buildHistorySources({}, () => true)[0]
  const [row] = (await source.load(1, 20)).list
  assert.equal(row.statusLabel, '流程结束（不可出货）')
  assert.equal(row.batchExecutionId, 90)
  assert.equal(row.releaseTransactionId, undefined)
  assert.equal(row.releaseApprovedAt, 200)
  item.releaseTransactionId = 999
  await assert.rejects(source.load(1, 20), /不一致/)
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
