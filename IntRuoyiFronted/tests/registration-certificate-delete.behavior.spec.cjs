const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { cloneExportQuery } = require('./helpers/load-source-module.cjs')('src/views/dcc/registration-certificate/index/exportScope.ts')
const { webcrypto } = require('node:crypto')
const loadUuid = require('./helpers/load-secure-uuid.cjs')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = path.resolve(__dirname, '../src/views/dcc/registration-certificate/index/index.vue')
const { descriptor, errors } = parse(readFileSync(filename, 'utf8'), { filename })
assert.deepEqual(errors, [])
const ast = ts.createSourceFile('index.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const load = require('./helpers/load-source-module.cjs')
const { rowKey } = load('src/views/dcc/registration-certificate/index/listModel.ts', {
  '../shared/facts': load('src/views/dcc/registration-certificate/shared/facts.ts'),
  '../shared/state': load('src/views/dcc/registration-certificate/shared/state.ts')
})
const names = ['deletionRows', 'requestPage', 'selectedVersionIds', 'allCertificatesSelected', 'toggleCertificate', 'toggleAllCertificates', 'handleToggleAllCertificates', 'handleDeleteCertificate']
const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(item => names.includes(item.name.getText(ast))))
const code = ts.transpileModule(declarations.map(item => item.getText(ast)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const row = { certificateId: '9007199254740993', versionId: '9007199254740999', certificateNo: '测试注册证', rowVersion: 7 }
const setup = (options = {}) => {
  const events = []
  const rows = options.rows ?? [row]
  const context = {
    canDeleteRegistrationCertificate: { value: options.allowed !== false },
    computed: vue.computed, cloneExportQuery, currentTableRef: { value: null },
    currentRequest: { generation: vue.ref(1) }, currentQuerySucceeded: vue.ref(true),
    selectingAll: vue.ref(false), deletingCertificate: vue.ref(false), selectedCertificates: vue.ref(rows),
    list: vue.ref(options.list ?? rows), queryParams: { pageNo: 2, pageSize: 20 },
    total: vue.ref(options.total ?? 20 + rows.length),
    versionTotal: vue.ref(options.versionTotal ?? options.total ?? 20 + rows.length),
    rowKey, canReadDirectory: vue.ref(!!options.catalog), getRegistrationCatalogPage: options.catalog,
    appliedExportQuery: vue.ref(options.query ?? {}),
    getRegistrationCertificatePage: options.getPage,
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
    ...loadUuid(options.crypto ?? { getRandomValues: values => webcrypto.getRandomValues(values) })
  }
  const handlers = Function(...Object.keys(context), `${code}; return { ${names.join(',')} }`)(...Object.values(context))
  return { ...context, events, ...handlers }
}
test('registration certificate script and template compile', () => {
  const script = compileScript(descriptor, { id: 'registration' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'registration',
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  assert.match(descriptor.template.content, /:disabled="selectedCertificates.length === 0 \|\| !currentQuerySucceeded \|\| loading"/)
  assert.match(descriptor.template.content, /@change="handleToggleAllCertificates"/)
  assert.match(descriptor.template.content, /@change="toggleCertificate\(row, \$event\)"/)
  assert.match(descriptor.template.content, /@click="handleDeleteCertificate\(\)"/)
})
test('delete preserves string ids, sends revision and command key, then refreshes the unified list', async () => {
  const state = setup()
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events.map(event => event[0]), ['confirm', 'delete', 'current', 'success'])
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
  assert.deepEqual(state.events.map(event => event[0]), ['confirm', 'delete', 'delete', 'error', 'current'])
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

const certificates = Array.from({ length: 213 }, (_, i) => ({
  certificateId: String(9007199254740993n + BigInt(i)), versionId: String(1000 + i),
  certificateNo: 'CE-' + i, rowVersion: i + 1, productName: '产品' + i
}))
const query = { pageNo: 2, pageSize: 20, combinedFilters: { certificateType: ['CE'] },
  projectCodeId: '9007199254740998', sortField: 'productName', sortOrder: 'asc' }
const pageOf = ({ pageNo, pageSize }) => ({
  list: certificates.slice((pageNo - 1) * pageSize, pageNo * pageSize), total: certificates.length
})
const acrossPages = (options = {}) => setup({
  rows: [], ...pageOf(query), query, getPage: pageOf, ...options
})
test('the admin header and row checkboxes show the selection on each page', async () => {
  const state = acrossPages()
  const column = descriptor.template.content.match(/<el-table-column width="44" fixed="left" align="center">[\s\S]*?<\/el-table-column>/)[0]
  assert.match(column, /aria-label="全选当前查询结果（含所有页）"/)
  const render = vue.compile(column)
  const checkboxes = async () => {
    const controls = []
    const app = vue.createSSRApp({ setup: () => state, render })
    app.component('el-table-column', (_, { slots }) => [
      slots.header(), ...state.list.value.map(row => slots.default({ row }))
    ])
    app.component('el-checkbox', props => { controls.push(props); return null })
    await require('vue/server-renderer').renderToString(app)
    return controls
  }
  const [header] = await checkboxes()
  assert.equal(header.disabled, false)
  await header.onChange(true)
  state.list.value = certificates.slice(40, 60)
  const checked = await checkboxes()
  assert.equal(checked.length, 21)
  assert.ok(checked.every(control => control['model-value'] === true))
  checked[1].onChange(false)
  const [partial, first, second] = await checkboxes()
  assert.equal(partial.indeterminate, true)
  assert.equal(first['model-value'], false)
  assert.equal(second['model-value'], true)
})
test('header selects every applied result before confirmation, even from page two of 20', async () => {
  const requests = []
  const state = acrossPages({ getPage: params => {
    requests.push(params)
    assert.deepEqual(state.events, [])
    return pageOf(params)
  } })
  state.queryParams.combinedFilters = { certificateType: ['FDA'] }
  await state.toggleAllCertificates(true)
  assert.deepEqual(requests, [1, 2, 3].map(pageNo => ({ ...query, pageNo, pageSize: 100 })))
  assert.equal(state.allCertificatesSelected.value, true)
  assert.equal(state.selectedCertificates.value.length, 213)
  await state.handleDeleteCertificate()
  assert.match(state.events[0][1], /全部 213 条注册证（含所有页）/)
  const commands = state.events.filter(e => e[0] === 'delete')
  assert.deepEqual(commands.map(e => e.slice(1, 3)), certificates.map(c => [c.certificateId, c.rowVersion]))
  assert.equal(new Set(commands.map(e => e[3])).size, 213)
  assert.equal(state.queryParams.pageNo, 1)
  assert.equal(state.selectedCertificates.value.length, 0)
})
test('deselecting one on another page excludes it, and a failed deletion does not skip later batches', async () => {
  const state = acrossPages({ failedId: certificates[2].certificateId, deleteError: new Error('审批中') })
  await state.toggleAllCertificates(true)
  state.list.value = certificates.slice(200)
  state.toggleCertificate(certificates[203], false)
  assert.equal(state.allCertificatesSelected.value, false)
  await assert.rejects(state.handleDeleteCertificate(), AggregateError)
  assert.match(state.events[0][1], /选中的 212 条/)
  assert.deepEqual(state.events.filter(e => e[0] === 'delete').map(e => e[1]),
    certificates.filter((_, i) => i !== 203).map(c => c.certificateId))
  assert.match(state.events.find(e => e[0] === 'error')[1], /已删除 211 条，1 条删除失败：CE-2/)
  assert.equal(state.queryParams.pageNo, 1)
})
test('clearing all resets other pages and manual picks never expand to the full result', async () => {
  const state = acrossPages()
  await state.toggleAllCertificates(true)
  await state.toggleAllCertificates(false)
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events, [])
  state.toggleCertificate(certificates[20], true)
  state.list.value = certificates.slice(40, 60)
  state.toggleCertificate(certificates[41], true)
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events.filter(e => e[0] === 'delete').map(e => e[1]),
    [certificates[20].certificateId, certificates[41].certificateId])
})
test('failed or inconsistent pages never leave a partial selection ready to delete', async () => {
  for (const getPage of [
    params => { if (params.pageNo === 2) throw new Error('读取失败'); return pageOf(params) },
    params => ({ ...pageOf(params), total: 214 }),
    params => pageOf({ ...params, pageNo: 1 }),
    params => ({ ...pageOf(params), list: pageOf(params).list.slice(1) }),
    params => ({ ...pageOf(params), list: pageOf(params).list.map(c => ({ ...c, rowVersion: 99 })) })
  ]) {
    const state = acrossPages({ getPage })
    await assert.rejects(state.toggleAllCertificates(true), /读取失败|列表已变化/)
    assert.equal(state.selectingAll.value, false)
    assert.deepEqual(state.selectedCertificates.value, [])
    await state.handleDeleteCertificate()
    assert.deepEqual(state.events, [])
    await state.handleToggleAllCertificates(true)
    assert.equal(state.selectingAll.value, false)
    assert.deepEqual(state.selectedCertificates.value, [])
    await state.handleDeleteCertificate()
    assert.deepEqual(state.events.map(e => e[0]), ['error'])
    assert.match(state.events[0][1], /读取失败|列表已变化/)
  }
})
test('changing the query during selection or confirmation prevents stale deletes', async () => {
  const state = acrossPages()
  const pending = state.toggleAllCertificates(true)
  state.currentRequest.generation.value++
  await pending
  assert.deepEqual(state.selectedCertificates.value, [])
  await state.toggleAllCertificates(true)
  const confirm = state.handleDeleteCertificate()
  state.currentRequest.generation.value++
  await confirm
  assert.deepEqual(state.events.map(e => e[0]), ['confirm', 'error'])
})

test('catalog details select versions once and delete each certificate once', async () => {
  const rows = [
    { ...row, productCatalogId: '1' }, { ...row, productCatalogId: '2' },
    { ...row, versionId: '42', productCatalogId: '2' }, certificates[1]
  ]
  const state = setup({ rows: [], list: rows.slice(0, 1), total: 4, versionTotal: 3,
    catalog: async () => ({ list: rows, total: 4 }) })
  await state.toggleAllCertificates(true)
  assert.equal(state.allCertificatesSelected.value, true)
  assert.equal(state.selectedCertificates.value.length, 3)
  await state.handleDeleteCertificate()
  assert.deepEqual(state.events.filter(([key]) => key === 'delete').map(e => e[1]),
    [row.certificateId, certificates[1].certificateId])
  assert.match(state.events[0][1], /全部 2 条注册证/)
})
