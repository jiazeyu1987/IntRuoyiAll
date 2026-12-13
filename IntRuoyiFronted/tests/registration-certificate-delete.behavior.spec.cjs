const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { webcrypto } = require('node:crypto')
const loadUuid = require('./helpers/load-secure-uuid.cjs')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = path.resolve(__dirname, '../src/views/dcc/registration-certificate/index/index.vue')
const { descriptor, errors } = parse(readFileSync(filename, 'utf8'), { filename })
assert.deepEqual(errors, [])
const ast = ts.createSourceFile('index.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declaration = ast.statements.find(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(item => item.name.getText(ast) === 'handleDeleteCertificate'))
const code = ts.transpileModule(declaration.getText(ast), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const row = { certificateId: '9007199254740993', certificateNo: '测试注册证', rowVersion: 7 }
const setup = (options = {}) => {
  const events = []
  const rows = options.rows ?? [row]
  const context = {
    canDeleteRegistrationCertificate: { value: options.allowed !== false },
    selectedCurrentPage: { value: rows }, currentTableRef: { value: null },
    deletingCertificate: { value: false }, selectedCertificates: { value: rows },
    list: { value: options.list ?? rows }, queryParams: { pageNo: 2 },
    message: {
      delConfirm: async text => { events.push(['confirm', text]); if (options.confirmError) throw options.confirmError },
      success: text => events.push(['success', text]),
      error: text => events.push(['error', text])
    },
    deleteRegistrationCertificate: async (...args) => {
      events.push(['delete', ...args])
      if (options.deleteError && (!options.failedId || options.failedId === args[0])) throw options.deleteError
    },
    loadPage: async () => { events.push(['current']); if (options.refreshError) throw options.refreshError },
    loadOldIndexPage: async () => events.push(['old']),
    ...loadUuid(options.crypto ?? { getRandomValues: values => webcrypto.getRandomValues(values) })
  }
  const handleDeleteCertificate = Function(...Object.keys(context), `${code}; return handleDeleteCertificate`)(...Object.values(context))
  return { ...context, events, handleDeleteCertificate }
}
test('registration certificate script and template compile', () => {
  const script = compileScript(descriptor, { id: 'registration' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'registration',
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  assert.match(descriptor.template.content, /:disabled="selectedCurrentPage.length === 0 \|\| loading"/)
  assert.match(descriptor.template.content, /@click="handleDeleteCertificate\(\)"/)
})
test('delete preserves string ids, sends revision and command key, then refreshes both lists', async () => {
  const state = setup()
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events.map(event => event[0]), ['confirm', 'delete', 'current', 'old', 'success'])
  assert.match(state.events[0][1], /历史版本、附件和审计证据仍保留/)
  assert.deepEqual(state.events[1].slice(0, 3), ['delete', row.certificateId, 7])
  assert.match(state.events[1][3], /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/)
  assert.equal(state.queryParams.pageNo, 1)
  assert.deepEqual(state.selectedCertificates.value, [])
  assert.equal(state.deletingCertificate.value, false)
})
test('cancel and close never delete or refresh', async () => {
  for (const confirmError of ['cancel', 'close']) {
    const state = setup({ confirmError })
    await state.handleDeleteCertificate()
    assert.deepEqual(state.events.map(event => event[0]), ['confirm'])
    assert.equal(state.deletingCertificate.value, false)
  }
})
test('unexpected confirmation, API and refresh failures propagate and reset pending state', async () => {
  for (const key of ['confirmError', 'refreshError']) {
    const error = new Error(key)
    const state = setup({ [key]: error })
    await assert.rejects(state.handleDeleteCertificate(), actual => actual === error)
    assert.equal(state.deletingCertificate.value, false)
    if (key !== 'refreshError') assert.equal(state.events.some(event => event[0] === 'success'), false)
  }
})
test('missing selection and duplicate clicks do not issue another delete', async () => {
  const state = setup({ rows: [] })
  await state.handleDeleteCertificate()
  state.selectedCertificates.value = [row]
  state.deletingCertificate.value = true
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events, [])
})

test('multiple selections each send their own id, revision and command key', async () => {
  const second = { certificateId: '9007199254740994', certificateNo: '第二条', rowVersion: 9 }
  const third = { certificateId: '9007199254740995', certificateNo: '第三条', rowVersion: 11 }
  const state = setup({ rows: [row, second, third] })
  await state.handleDeleteCertificate()
  assert.match(state.events[0][1], /选中的 3 条注册证/)
  const commands = state.events.filter(event => event[0] === 'delete')
  assert.deepEqual(commands.map(command => command.slice(0, 3)), [
    ['delete', row.certificateId, 7],
    ['delete', second.certificateId, 9],
    ['delete', third.certificateId, 11]
  ])
  assert.equal(new Set(commands.map(command => command[3])).size, 3)
  for (const command of commands) {
    assert.match(command[3], /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/)
  }
  assert.equal(state.queryParams.pageNo, 1)
  assert.match(state.events.at(-1)[1], /已删除 3 条/)
})

test('partial failure reports failed certificates, refreshes successful deletions and propagates errors', async () => {
  const second = { certificateId: '9007199254740994', certificateNo: '删除失败的注册证', rowVersion: 9 }
  const error = new Error('审批中不允许删除')
  const state = setup({ rows: [row, second], deleteError: error, failedId: second.certificateId })
  await assert.rejects(state.handleDeleteCertificate(), actual =>
    actual instanceof AggregateError && actual.errors[0] === error)
  assert.deepEqual(state.events.map(event => event[0]), ['confirm', 'delete', 'delete', 'error', 'current', 'old'])
  assert.match(state.events[3][1], /已删除 1 条，1 条删除失败：删除失败的注册证/)
  assert.equal(state.queryParams.pageNo, 2)
  assert.equal(state.deletingCertificate.value, false)
})

test('all failures retain selection and pagination and never show success', async () => {
  const error = new Error('无删除权限')
  const state = setup({ deleteError: error })
  await assert.rejects(state.handleDeleteCertificate(), actual =>
    actual instanceof AggregateError && actual.errors[0] === error)
  assert.deepEqual(state.events.map(event => event[0]), ['confirm', 'delete', 'error'])
  assert.deepEqual(state.selectedCertificates.value, [row])
  assert.equal(state.queryParams.pageNo, 2)
  assert.equal(state.deletingCertificate.value, false)
})

test('missing secure random source prevents delete and resets pending state', async () => {
  const state = setup({ crypto: {} })
  await assert.rejects(state.handleDeleteCertificate(), /不支持安全随机数/)
  assert.deepEqual(state.events.map(event => event[0]), ['confirm'])
  assert.deepEqual(state.selectedCertificates.value, [row])
  assert.equal(state.queryParams.pageNo, 2)
  assert.equal(state.deletingCertificate.value, false)
})

test('row delete targets only the clicked certificate', async () => {
  const state = setup()
  const clicked = { certificateId: '42', certificateNo: '指定证件', rowVersion: 3 }
  await state.handleDeleteCertificate(clicked)
  assert.deepEqual(state.events.filter(e => e[0] === 'delete').map(e => e.slice(1, 3)), [['42', 3]])
})
test('confirmation identifies certificates without a certificate number', async () => {
  const state = setup({ confirmError: 'cancel' })
  await state.handleDeleteCertificate({ certificateId: '42', certificateNo: null, productName: 'FDA测试产品', rowVersion: 3 })
  assert.match(state.events[0][1], /ID：42，产品：FDA测试产品，编号：未填写/)
  assert.doesNotMatch(state.events[0][1], /null|undefined/)
})
test('users without manager deletion access cannot delete', async () => {
  const state = setup({ allowed: false })
  await state.handleDeleteCertificate(row)
  assert.deepEqual(state.events, [])
})
