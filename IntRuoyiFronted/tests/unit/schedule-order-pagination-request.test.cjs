const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const source = parse(fs.readFileSync('src/views/mes/pro/scheduleorder/index.vue', 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('page.ts', source, ts.ScriptTarget.Latest, true)
function setup() {
  const requests = []
  const context = {
    sourceRouteError: { value: '' }, rememberPreference() {},
    scheduleOrderQueryParams: { pageNo: 1, pageSize: 10 },
    scheduleOrderLoading: { value: false }, scheduleOrderList: { value: [] }, scheduleOrderTotal: { value: 42 },
    MesProScheduleOrderApi: { getScheduleOrderPage(params) { return new Promise(resolve => requests.push({ params: { ...params }, resolve })) } },
    sortScheduleOrderListForDisplay: rows => rows, syncScheduleOrderPriorityAriaSort() {}
  }
  const names = ['getScheduleOrderListRequestSequence', 'getScheduleOrderList', 'handleScheduleOrderSortChange']
  const code = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast)))).map(s => s.getText(ast)).join('\n')
  const compiled = ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return { ...context, requests, ...Function(...Object.keys(context), compiled + ';return {load:getScheduleOrderList,sort:handleScheduleOrderSortChange}')( ...Object.values(context)) }
}
test('schedule order: page two survives its response and a late page-one response', async () => {
  const s = setup()
  const first = s.load()
  s.scheduleOrderQueryParams.pageNo = 2
  const second = s.load()
  assert.equal(s.requests[1].params.pageNo, 2)
  assert.equal(s.scheduleOrderTotal.value, 42)
  s.requests[1].resolve({ list: [{ id: 2 }], total: 42 })
  await second
  s.requests[0].resolve({ list: [{ id: 1 }], total: 1 })
  assert.equal(await first, false)
  assert.equal(s.scheduleOrderQueryParams.pageNo, 2)
  assert.deepEqual(s.scheduleOrderList.value, [{ id: 2 }])
  assert.equal(s.scheduleOrderTotal.value, 42)
})
test('schedule order: explicit priority sorting still resets page and requests server sorting', async () => {
  const s = setup()
  s.scheduleOrderQueryParams.pageNo = 2
  const pending = s.sort({ prop: 'priorityNo', order: 'descending' })
  assert.deepEqual(s.requests[0].params, { pageNo: 1, pageSize: 10, sortField: 'priorityNo', sortOrder: 'desc' })
  s.requests[0].resolve({ list: [], total: 42 })
  await pending
})
