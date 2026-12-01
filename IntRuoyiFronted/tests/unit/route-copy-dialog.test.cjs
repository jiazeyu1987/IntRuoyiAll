const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/index.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const names = ['copyDialogVisible', 'copySaving', 'copySourceLoading', 'copyError',
  'copySourceRoute', 'copyForm', 'copySourceLoadSequence', 'closeCopyRouteDialog',
  'openCopyRouteDialog', 'submitCopyRoute']
const ast = ts.createSourceFile(filename, descriptor.scriptSetup.content,
  ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
const source = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  .map(statement => statement.getText(ast)).join('\n')
const code = ts.transpileModule(source + '\nObject.assign(exports, {' + names.join(',') + '})', {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText

const current = (id = 1) => ({ id, code: `R${id}`, name: `源流程${id}`, dccProjectCode: 'P001',
  activeRouteVersionId: 11, activeRouteVersionNo: 'V3' })
const deferred = () => {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
function setup(overrides = {}) {
  const out = {}, calls = [], notices = [], opened = []
  const api = {
    getRoute: async id => current(id),
    copyRoute: async data => { calls.push(data); return 99 },
    ...overrides
  }
  vm.runInNewContext(code, {
    exports: out, ref: vue.ref, reactive: vue.reactive, ProRouteApi: api,
    message: Object.fromEntries(['success', 'error', 'warning'].map(kind =>
      [kind, text => notices.push([kind, text])])),
    resolveRouteVersionErrorMessage: (error, fallback) => error?.message || fallback,
    isDuplicateRouteNameError: () => false,
    getList: async () => {},
    openForm: async (...args) => { opened.push(args); await overrides.afterOpen?.() }
  })
  return { ...out, calls, notices, opened }
}
async function ready(h) {
  await h.openCopyRouteDialog({ ...current(), name: '过期列表名称' })
  h.copyForm.targetName = ' 新流程 '
  h.copyForm.targetCode = ' NEW '
  h.copyForm.dccProjectCodeId = 2
}

test('route page script and template compile', () => {
  compileScript(descriptor, { id: 'route-copy' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'route-copy' }).errors, [])
})

test('copy reloads current source details and submits the displayed version and target project', async () => {
  const h = setup()
  await ready(h)
  assert.equal(h.copySourceRoute.value.name, '源流程1')
  assert.equal(h.copySourceRoute.value.activeRouteVersionNo, 'V3')
  await h.submitCopyRoute()
  assert.deepEqual(JSON.parse(JSON.stringify(h.calls)), [{ sourceRouteId: 1, sourceRouteVersionId: 11,
    dccProjectCodeId: 2, targetName: '新流程', targetCode: 'NEW' }])
  assert.deepEqual(h.opened, [['detail', 99]])
  assert.equal(h.copyDialogVisible.value, false)
})

test('source without project or active version blocks copying with a visible reason', async () => {
  for (const source of [{ ...current(), dccProjectCode: '' },
    { ...current(), activeRouteVersionId: undefined }]) {
    const h = setup({ getRoute: async () => source })
    await h.openCopyRouteDialog(current())
    assert.equal(h.copySourceRoute.value, undefined)
    assert.match(h.copyError.value, /无法复制/)
    assert.equal(h.calls.length, 0)
  }
})

test('late responses cannot replace a subsequently selected source or a closed dialog', async () => {
  const pending = deferred()
  const h = setup({ getRoute: id => id === 1 ? pending.promise : Promise.resolve(current(id)) })
  const first = h.openCopyRouteDialog(current(1))
  await h.openCopyRouteDialog(current(2))
  pending.resolve(current(1))
  await first
  assert.equal(h.copySourceRoute.value.id, 2)
  const another = deferred()
  const closed = setup({ getRoute: () => another.promise })
  const loading = closed.openCopyRouteDialog(current())
  closed.copyDialogVisible.value = false
  another.resolve(current())
  await loading
  assert.equal(closed.copySourceRoute.value, undefined)
})

test('loading, missing target project and repeated confirmation do not create extra copies', async () => {
  const pending = deferred()
  const h = setup({ copyRoute: async data => { h.calls.push(data); return pending.promise } })
  h.copySourceLoading.value = true
  await h.submitCopyRoute()
  assert.equal(h.calls.length, 0)
  await ready(h)
  h.copyForm.dccProjectCodeId = undefined
  await h.submitCopyRoute()
  assert.equal(h.calls.length, 0)
  h.copyForm.dccProjectCodeId = 2
  const saving = h.submitCopyRoute()
  await h.submitCopyRoute()
  let closed = false
  h.closeCopyRouteDialog(() => { closed = true })
  assert.equal(closed, false)
  assert.equal(h.calls.length, 1)
  pending.resolve(99)
  await saving
  h.closeCopyRouteDialog(() => { closed = true })
  assert.equal(closed, true)
})

test('copy failure stays in the dialog and never opens a successful result', async () => {
  const h = setup({ copyRoute: async () => { throw new Error('源生效版本已变化') } })
  await ready(h)
  await h.submitCopyRoute()
  assert.match(h.copyError.value, /源生效版本已变化/)
  assert.equal(h.copyDialogVisible.value, true)
  assert.equal(h.copySaving.value, false)
  assert.equal(h.opened.length, 0)
  assert.equal(h.notices.some(([kind]) => kind === 'success'), false)
})

test('detail failure after successful creation does not reopen the copy dialog', async () => {
  const h = setup({ afterOpen: async () => { throw new Error('详情加载失败') } })
  await ready(h)
  await h.submitCopyRoute()
  assert.equal(h.calls.length, 1)
  assert.equal(h.copyDialogVisible.value, false)
  assert.equal(h.copyError.value, '')
  assert.deepEqual(h.notices, [['success', '工艺流程已复制'], ['error', '详情加载失败']])
})
