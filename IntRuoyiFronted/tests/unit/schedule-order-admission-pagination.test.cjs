const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
function setup() {
  const source = parse(fs.readFileSync('src/views/mes/pro/scheduleorder/index.vue', 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('page.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === 'getWorkOrderAdmissionList'))
  const requests = []
  const context = { workOrderAdmissionQueryParams: { pageNo: 2, pageSize: 10 }, workOrderAdmissionLoading: { value: false }, workOrderAdmissionLoadError: { value: '' }, workOrderAdmissionList: { value: [{ id: 'old' }] }, workOrderAdmissionTotal: { value: 42 }, selectedWorkOrders: { value: [] }, message: { error() {} }, console: { error() {} }, MesProScheduleOrderApi: { getAdmissionDiff(params) { return new Promise((resolve, reject) => requests.push({ params: { ...params }, resolve, reject })) } } }
  const code = ts.transpileModule(declaration.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return { ...context, requests, load: Function(...Object.keys(context), 'let workOrderAdmissionRequestSerial=0;' + code + '; return getWorkOrderAdmissionList')(...Object.values(context)) }
}
test('admission: page two keeps total during loading and receives its rows', async () => {
  const s = setup(); const pending = s.load()
  assert.equal(s.workOrderAdmissionTotal.value, 42)
  assert.equal(s.requests[0].params.pageNo, 2)
  assert.deepEqual(s.workOrderAdmissionList.value, [])
  s.requests[0].resolve({ list: [{ id: 2 }], total: 42 }); await pending
  assert.equal(s.workOrderAdmissionQueryParams.pageNo, 2)
  assert.deepEqual(s.workOrderAdmissionList.value, [{ id: 2 }])
})
test('admission: late old response cannot overwrite current page', async () => {
  const s = setup(); const old = s.load(); s.workOrderAdmissionQueryParams.pageNo=3; const current=s.load()
  s.requests[1].resolve({ list: [{ id: 3 }], total: 42 }); await current
  s.requests[0].resolve({ list: [{ id: 2 }], total: 1 }); assert.equal(await old, false)
  assert.equal(s.workOrderAdmissionTotal.value, 42); assert.deepEqual(s.workOrderAdmissionList.value, [{ id: 3 }])
})
test('admission: current failure clears total and preserves the error', async () => {
  const s = setup(); const pending=s.load(); const error=new Error('request failed')
  s.requests[0].reject(error); await assert.rejects(pending, error)
  assert.equal(s.workOrderAdmissionTotal.value, 0); assert.match(s.workOrderAdmissionLoadError.value, /request failed/)
  assert.equal(s.workOrderAdmissionLoading.value, false)
})
