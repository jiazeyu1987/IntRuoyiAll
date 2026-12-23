const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const vue = require('vue')
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const validation = {}
new Function('exports', transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/queryValidation.ts', 'utf8')))(validation)
const requests = {}
new Function('exports', 'require', transpile(fs.readFileSync('src/hooks/web/useServerListFilter.ts', 'utf8')))(requests, () => vue)
const exportScope = {}
new Function('exports', transpile(fs.readFileSync('src/views/dcc/registration-certificate/index/exportScope.ts', 'utf8')))(exportScope)
const page = parse(fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')).descriptor
const ast = ts.createSourceFile('page.ts', page.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(item => ['runCurrentQuery', 'retryQuery'].includes(item.name.getText(ast))))
const loadCode = 'let submittedFilterKey = null, lastAttempt;\n' + transpile(declarations.map(item => item.getText(ast)).join('\n'))
function setup(api) {
  const currentQueryError = vue.ref('')
  const context = {
    ...validation, ...exportScope, currentQuerySucceeded: vue.ref(false), appliedExportQuery: vue.ref({}),
    currentQueryError, initialized: vue.ref(false), columnLoading: vue.ref(false), nextTick: vue.nextTick,
    queryParams: {}, currentRequest: requests.useLatestListRequest(), requestPage: api,
    layout: { suspend() {}, async restore() {} }, isRegistrationCertificateRoute: () => true,
    list: vue.ref([]), total: vue.ref(0), selectedCertificates: vue.ref([]),
    hasCertificates: vue.ref(false), versionTotal: vue.ref(0)
  }
  const handlers = new Function(...Object.keys(context), loadCode + ';return {runCurrentQuery,retryQuery}')( ...Object.values(context))
  return { ...context, ...handlers, loadPage: () => handlers.runCurrentQuery({ ...context.queryParams }) }
}
for (const [start, end] of [['firstObtainedStart','firstObtainedEnd'], ['approvalStart','approvalEnd'], ['effectiveStart','effectiveEnd'], ['expiryStart','expiryEnd'], ['ceIssueStart','ceIssueEnd'], ['listingStart','listingEnd']]) {
  test(`${start} rejects reversed dates before requesting current records`, async () => {
    let calls = 0
    const c = setup(async () => { calls++; return { list: ['new'], total: 1 } })
    for (const directoryId of [undefined, 17]) {
      const {queryParams: query, loadPage: load, currentQueryError: error} = c
      query.directoryId = directoryId
      Object.assign(query, { [start]: '2026-11-21', [end]: '2026-11-20' })
      await assert.doesNotReject(load())
      assert.match(error.value, /日期起始不能晚于截止/)
      assert.equal(calls, 0)
      query[end] = '2026-11-21'
      assert.equal(await load(), true)
      assert.equal(calls, 1)
      assert.equal(error.value, '')
      calls = 0
    }
  })
}
test('invalid query invalidates an earlier in-flight result without replacing rows', async () => {
  let resolve
  const c = setup(() => new Promise(done => { resolve = done }))
  const first = c.loadPage()
  Object.assign(c.queryParams, { expiryStart: '2026-11-21', expiryEnd: '2026-11-20' })
  await c.loadPage()
  resolve({ list: ['obsolete'], total: 1 })
  await first
  assert.deepEqual(c.list.value, [])
  assert.equal(c.currentRequest.loading.value, false)
})
test('valid query network failures remain failures rather than empty success pages', async () => {
  let calls = 0
  const c = setup(async query => {
    assert.equal(query.keyword, '0313140102')
    if (++calls === 1) throw new Error('服务不可用')
    return { list: ['recovered'], total: 1 }
  })
  c.queryParams.keyword = '0313140102'
  assert.equal(await c.loadPage(), false)
  assert.match(c.currentQueryError.value, /服务不可用/)
  assert.equal(c.currentQuerySucceeded.value, false)
  assert.equal(c.total.value, 0)
  c.queryParams.keyword = '未提交的草稿'
  assert.equal(await c.retryQuery(), true)
  assert.equal(c.currentQueryError.value, '')
  assert.deepEqual(c.list.value, ['recovered'])
})
