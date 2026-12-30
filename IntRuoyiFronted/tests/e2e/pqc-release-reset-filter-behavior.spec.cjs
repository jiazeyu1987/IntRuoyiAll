const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')
const vue = require('vue')
const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
const template = parse(source).descriptor.template.content
const unified = fs.readFileSync(path.join(root, 'src/components/UnifiedListTemplate/index.vue'), 'utf8')
test('server filter reset clears custom inputs before exactly one query', async () => {
  const callback = template.match(/:server-filter-reset="([^"]+)"/)
  assert.ok(callback, 'server-filter mode must provide its reset callback; @reset is bypassed')
  const queryParams = { workOrderCode: 'WO-1', batchCode: 'MISSING-BATCH', pageNo: 3 }
  const reset = Function('queryParams', 'return (' + callback[1] + ')')(queryParams)
  const body = unified.match(/const handleStandardFilterReset = async \(\) => \{\s*if \(props.serverFilter\) \{([\s\S]*?)\n    return/)[1]
  let calls = 0
  const columnFilter = { state: { value: { conditions: ['old'], activeConditionId: 'old' } } }
  const run = Function('props', 'columnFilter', 'handleStandardFilterQuery', 'return (async () => {' + body + '})()')
  await run({ serverFilter: true, serverFilterReset: reset }, columnFilter, async () => {
    calls++
    assert.equal(queryParams.workOrderCode, '')
    assert.equal(queryParams.batchCode, '')
    assert.deepEqual(columnFilter.state.value.conditions, [])
  })
  assert.equal(calls, 1)
})

// Source behavior tests, not browser E2E: run the real template handlers and filter
// composable, and capture the page's actual request parameters at the API boundary.
const compile = source => ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText
const filterModule = { exports: {} }
Function('require', 'exports', compile(fs.readFileSync(path.join(root, 'src/hooks/web/useListColumnFilter.ts'), 'utf8')))(require, filterModule.exports)
const { useListColumnFilter } = filterModule.exports
const script = parse(source).descriptor.scriptSetup.content
const arrow = (text, name) => {
  const ast = ts.createSourceFile('component.ts', text, ts.ScriptTarget.Latest, true)
  let result
  const visit = node => {
    if (ts.isVariableDeclaration(node) && node.name.getText(ast) === name) result = node.initializer.getText(ast)
    ts.forEachChild(node, visit)
  }
  visit(ast)
  assert.ok(result, `missing actual handler ${name}`)
  return result
}
const handler = (text, name, scope) => Function(...Object.keys(scope), compile(`return (${arrow(text, name)})`))(...Object.values(scope))
const pageAst = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
let requestParams
const findRequest = node => {
  if (ts.isCallExpression(node) && node.expression.getText(pageAst) === 'getPqcProductionReleasePage') {
    // 重置的是当前页查询，独立的待放行数量查询不会携带表格筛选条件。
    const params = node.arguments[0]
    if (ts.isObjectLiteralExpression(params) && params.properties.some(p => p.name?.getText(pageAst) === 'listFilters')) {
      assert.equal(requestParams, undefined, 'expected a unique filtered page query')
      requestParams = params.getText(pageAst)
    }
  }
  ts.forEachChild(node, findRequest)
}
findRequest(pageAst)
assert.ok(requestParams, 'page must supply actual API request parameters')

test('生产放行列表和自定义筛选共用项目代码、检验规程文件名', () => {
  const columns = handler(script, 'listFilterColumns0', {})
  const definitions = handler(script, 'listColumnFilterDefinitions0', {
    computed: vue.computed, activeView: vue.ref('PENDING'), PQC_RELEASE_VIEW_PENDING: 'PENDING'
  })
  const fields = filterModule.exports.buildListColumnFilters(columns, definitions.value)
  assert.deepEqual(fields.map(({ key, label }) => [key, label]), [
    ['workOrderCode', '生产对象'], ['projectCode', '项目代码'],
    ['regulationFileName', '检验规程文件名'], ['releaseStatusDisplay', '状态']
  ])
  const table = template.slice(template.indexOf('data-pqc-production-release-list'), template.indexOf('</el-table>'))
  assert.doesNotMatch(table, /label="申请"|申请编号：|处置信息/)
  for (const { key, label } of fields.slice(1, 3)) {
    const column = table.split(`label="${label}"`)[1].split('</el-table-column>')[0]
    assert.ok(column.includes(`prop="${key}"`))
    assert.ok(column.includes(`{{ row.${key} }}`))
    assert.ok(column.includes('show-overflow-tooltip'))
  }
})

test('检验规程列区分真实文件名、当前发布版无文件和接口缺字段', async () => {
  const { renderToString } = require('vue/server-renderer')
  const column = template.split('label="检验规程文件名"')[1].split('</el-table-column>')[0]
  const content = column.split('<template #default="{ row }">')[1].split('</template>')[0]
  const render = vue.compile(`<div>${content}</div>`)
  const cell = row => renderToString(vue.createSSRApp({ render, setup: () => ({ row }) }))
  assert.match(await cell({ regulationFileName: 'PQC-ID-001 (G 1).pdf' }), /PQC-ID-001 \(G 1\)\.pdf/)
  assert.match(await cell({ regulationFileName: null }), /未查到已发布规程的文件名/)
  assert.match(await cell({}), /接口未返回规程文件名/)
})

function setup(viewStatus) {
  const queryParams = vue.reactive({ pageNo: 3, pageSize: 10, workOrderCode: 'WO-1', batchCode: 'RESET-NOT-EXIST-20261210' })
  const requests = []
  let fail = false
  const getList = async () => {
    requests.push(Function('queryParams', 'activeView', 'exactContext', 'PQC_RELEASE_VIEW_PENDING',
      compile(`return (${requestParams})`))(queryParams, { value: viewStatus }, undefined, 'PENDING'))
    if (fail) throw new Error('reset query failed')
    return true
  }
  const callback = template.match(/:server-filter-reset="([^"]+)"/)
  assert.ok(callback, 'server filter reset must clear custom fields')
  const props = {
    serverFilter: true,
    serverFilterReset: Function('queryParams', `return (${callback[1]})`)(queryParams)
  }
  const columnFilter = useListColumnFilter([], () => [], () => undefined, {
    enabled: () => true, queryModel: () => queryParams, query: getList
  })
  const handleStandardFilterQuery = handler(unified, 'handleStandardFilterQuery', { columnFilter, props, columnFilteringEnabled: { value: true } })
  const handleStandardFilterReset = handler(unified, 'handleStandardFilterReset', { columnFilter, props, handleStandardFilterQuery })
  const reset = handler(unified, 'handleCustomFilterReset', { props, handleStandardFilterReset })
  return { queryParams, requests, columnFilter, query: handleStandardFilterQuery, reset, fail: () => { fail = true } }
}

for (const status of ['PENDING', 'PRODUCTION_RELEASED', 'COMPLETED']) {
  test(`${status}: query nonexistent batch then reset removes request filters and returns to page one`, async () => {
    const ctx = setup(status)
    await ctx.query()
    assert.equal(ctx.requests[0].batchCode, 'RESET-NOT-EXIST-20261210')
    ctx.queryParams.pageNo = 3
    ctx.columnFilter.state.value.conditions = [{ id: 'old', key: 'workOrderCode', operator: 'contains', value: 'OLD' }]
    const before = ctx.requests.length
    await ctx.reset()
    assert.equal(ctx.requests.length - before, 1, 'reset must query once')
    assert.equal(ctx.queryParams.workOrderCode, '')
    assert.equal(ctx.queryParams.batchCode, '')
    const request = ctx.requests.at(-1)
    assert.equal(request.workOrderCode, undefined)
    assert.equal(request.batchCode, undefined)
    assert.equal(request.listFilters, undefined)
    assert.equal(request.pageNo, 1)
    assert.equal(request.pageSize, 10)
    assert.equal(request.viewStatus, status)
    assert.equal(request.includeReleaseRehearsals, status === 'PENDING')
    assert.equal(ctx.columnFilter.state.value.conditions.length, 0)
    assert.equal(ctx.columnFilter.active.value, false)
  })
}

test('reset query rejection stays visible and does not restore stale custom input', async () => {
  const ctx = setup('PENDING')
  ctx.fail()
  await assert.rejects(ctx.reset(), /reset query failed/)
  assert.equal(ctx.requests.length, 1)
  assert.equal(ctx.queryParams.batchCode, '')
  assert.equal(ctx.queryParams.workOrderCode, '')
  assert.equal(ctx.columnFilter.error.value, 'reset query failed')
})
