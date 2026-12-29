const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const page = readFileSync('src/views/mes/pro/workorder/index.vue', 'utf8')
const api = readFileSync('src/api/mes/pro/workorder/index.ts', 'utf8')
function handler(pageNo, count) {
  const queryParams = { pageNo, pageSize: 100, listFilters: [{ field: 'code', value: 'OWN' }], batchCode: 'OWN' }
  const context = { exports: {}, queryParams, list: { value: Array.from({ length: count }) }, calls: 0 }
  context.getList = async () => { context.calls++ }
  const ast = ts.createSourceFile('page.ts', parse(page).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(s => ts.isVariableStatement(s)
    && s.declarationList.declarations.some(d => d.name.getText(ast) === 'handleDeleted'))
  const code = declaration.getText(ast) + '\nexports.run = handleDeleted'
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return context
}
test('删除后保留筛选，末页最后一行退页，其余页码不变', async () => {
  for (const [pageNo, count, expected] of [[1, 1, 1], [3, 1, 2], [3, 2, 3]]) {
    const c = handler(pageNo, count)
    await c.exports.run()
    assert.equal(c.queryParams.pageNo, expected)
    assert.equal(c.queryParams.listFilters[0].value, 'OWN')
    assert.equal(c.queryParams.batchCode, 'OWN')
    assert.equal(c.calls, 1)
  }
})
test('最右侧复用删除组件、既有权限和当前行编号，模板可编译', () => {
  assert.match(page, /label="操作" fixed="right" width="170" align="center"/)
  assert.match(page, /import DataSyncDelete from '@\/views\/erp\/components\/DataSyncDelete.vue'/)
  assert.match(page, /permission="mes:pro-work-order:delete"/)
  assert.match(page, /:remove="\(\) => ProWorkOrderApi.deleteWorkOrder\(row.id\)"/)
  assert.match(page, /@success="handleDeleted"/)
  assert.ok(page.indexOf('<DataSyncEditHistory') < page.indexOf('<DataSyncDelete'))
  const descriptor = parse(page).descriptor
  const script = compileScript(descriptor, { id: 'workorder-delete' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'workorder.vue',
    id: 'workorder-delete', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
})
test('删除API原样传递长ID，不转为Number', async () => {
  const requests = []
  const js = ts.transpileModule(api.replace(/^import .*$/gm, ''), { compilerOptions: {
    target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
  const context = { exports: {}, request: { delete: async data => requests.push(data) } }
  vm.runInNewContext(js, context)
  await context.exports.ProWorkOrderApi.deleteWorkOrder('2137813626259447809')
  assert.equal(requests[0].url, '/mes/pro/work-order/delete?id=2137813626259447809')
})
