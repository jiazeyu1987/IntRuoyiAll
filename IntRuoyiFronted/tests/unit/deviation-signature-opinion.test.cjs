const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const vue = require('vue')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const file = path.resolve(__dirname, '../../src/views/mes/pro/edhr-deviation/DeviationDetail.vue')
const source = fs.readFileSync(file, 'utf8')
const descriptor = parse(source, { filename: file }).descriptor
const rowsKey = Symbol('tableRows')
const Table = vue.defineComponent({
  props: ['data'],
  setup(props, { slots }) {
    vue.provide(rowsKey, () => props.data)
    return () => vue.h('table', slots.default?.())
  }
})
const Column = vue.defineComponent({
  props: ['label', 'prop'],
  setup(props, { slots }) {
    const rows = vue.inject(rowsKey)
    return () => vue.h('tbody', { 'data-column': props.label }, rows().map(row =>
      vue.h('tr', [vue.h('td', slots.default ? slots.default({ row }) : row[props.prop])])
    ))
  }
})

function findTable(node, field) {
  if (node.tag === 'el-table' && node.props.some(prop => prop.type === 7 &&
      prop.name === 'bind' && prop.arg?.content === 'data' && prop.exp?.content === `handling.${field}`)) return node
  for (const child of node.children || []) {
    const found = findTable(child, field)
    if (found) return found
  }
}

async function render(field, rows) {
  const table = findTable(descriptor.template.ast, field)
  assert.ok(table, `missing actual ${field} table`)
  const app = vue.createSSRApp({
    setup: () => ({ handling: { [field]: rows }, nodeLabels: { QA: 'QA关闭确认' },
      resolveUserName: () => '签署人', signatureRecordSignedAt: value => value }),
    render: vue.compile(table.loc.source)
  })
  app.component('el-table', Table)
  app.component('el-table-column', Column)
  return renderToString(app)
}

test('current signature table renders the stored opinion as complete escaped text', async () => {
  const opinion = '核对完成✅\n条件 <保留> & 后续说明' + '长意见'.repeat(500)
  const html = await render('signatureEvidence', [{ id: 1, node: 'QA', reason: opinion, signedAt: '2026-12-25 12:00:00' }])
  assert.match(html, /data-column="签名意见"/)
  assert.ok(html.includes(opinion.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')))
  assert.match(source, /\.signature-opinion\s*\{[^}]*white-space:\s*pre-wrap;[^}]*overflow-wrap:\s*anywhere;/)
})

test('signature history keeps the old and current opinions attached to their own records', async () => {
  const html = await render('signatureHistory', [
    { id: 1, node: 'QA', reason: '旧版待补证据', validityStatus: 'SUPERSEDED_INVALID' },
    { id: 2, node: 'QA', reason: '新版证据已补齐', validityStatus: 'CURRENT_VALID' }
  ])
  assert.match(html, /旧版待补证据[\s\S]*新版证据已补齐/)
  assert.match(html, /已被替代，失效/)
  assert.match(html, /当前有效/)
})

test('both signature tables explain missing evidence opinions without copying verification content', async () => {
  for (const field of ['signatureEvidence', 'signatureHistory']) {
    for (const reason of [undefined, null, '', '   ']) {
      const html = await render(field, [{ id: 1, node: 'QA', reason, verificationContent: '仅用于整改验证' }])
      assert.match(html, /签名证据中未提供意见/)
      assert.doesNotMatch(html, /仅用于整改验证/)
    }
  }
})

function signingContext(node = 'QA', overrides = {}) {
  const events = []
  const evidence = { id: 77, node, reason: '核对完成\n保留意见' }
  const state = {
    props: { id: 901, readonly: false }, loadSequence: 0,
    signForm: vue.reactive({ node, password: 'test-credential', comment: '  核对完成\n保留意见  ' }),
    mySignNodes: vue.ref([node]), canSignSavedHandling: () => true,
    handling: vue.ref({ contentVersion: 4, contentHash: 'reviewed-content' }),
    signFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-23T19:30:00' }) },
    signing: vue.ref(false), signVisible: vue.ref(true), signatureOpinionError: vue.ref(''),
    signDeviationHandling: async payload => { events.push(['sign', payload]); return 77 },
    loadHandling: async () => {
      assert.equal(state.signVisible.value, false, 'a completed signature must close its credential dialog before rereading')
      events.push(['read'])
      return { signatureEvidence: [evidence], signatureHistory: [evidence] }
    },
    ElMessage: { success: message => events.push(['success', message]), error: message => events.push(['error', message]) }
  }
  Object.assign(state, overrides)
  const ast = ts.createSourceFile('detail.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(statement => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some(item => item.name.getText(ast) === 'signHandling'))
  const js = ts.transpileModule(declaration.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const sign = Function(...Object.keys(state), `${js}; return signHandling`)(...Object.values(state))
  return { state, events, sign }
}

test('ordinary and major deviation nodes send the entered opinion and confirm the returned signature ID', async () => {
  for (const node of ['PREPARER', 'MANAGEMENT_REP']) {
    const { state, events, sign } = signingContext(node)
    await sign()
    assert.equal(events[0][1].comment, '核对完成\n保留意见')
    assert.equal(events[0][1].node, node)
    assert.equal(events[0][1].expectedContentVersion, 4)
    assert.equal(events[0][1].expectedContentHash, 'reviewed-content')
    assert.equal(events[0][1].signatureBusinessOccurredAt, '2026-12-23T19:30:00')
    assert.deepEqual(events.map(event => event[0]), ['sign', 'read', 'success'])
    assert.equal(state.signatureOpinionError.value, '')
    assert.equal(state.signForm.password, '')
    assert.equal(state.signing.value, false)
  }
})

test('missing, changed and wrong-record opinions report the completed signature without a success toast or another signing request', async () => {
  const variants = [
    { signatureEvidence: [{ id: 77, node: 'QA', reason: '' }], signatureHistory: [{ id: 77, node: 'QA', reason: '' }] },
    { signatureEvidence: [{ id: 77, node: 'QA', reason: '不同的意见' }] },
    { signatureEvidence: [{ id: 78, node: 'QA', reason: '核对完成\n保留意见' }] },
    { signatureEvidence: [{ id: 77, node: 'PREPARER', reason: '核对完成\n保留意见' }] },
    { signatureEvidence: [{ id: 77, node: 'QA', reason: '核对完成\n保留意见' }], signatureHistory: [{ id: 77, node: 'QA', reason: '' }] }
  ]
  for (const record of variants) {
    const { state, events, sign } = signingContext('QA', { loadHandling: async () => record })
    await sign()
    assert.match(state.signatureOpinionError.value, /签名 77 已完成.*签名意见.*不一致.*勿重复签署/)
    assert.equal(state.signVisible.value, false)
    assert.deepEqual(events.map(event => event[0]), ['sign'])
    assert.equal(state.signForm.password, '')
    assert.equal(state.signing.value, false)
  }
})

test('read failure after signing identifies the completed signature and leaves the credential dialog closed', async () => {
  const { state, events, sign } = signingContext('QA', { loadHandling: async () => undefined })
  await sign()
  assert.match(state.signatureOpinionError.value, /签名 77 已完成.*回读失败.*勿重复签署/)
  assert.equal(state.signVisible.value, false)
  assert.deepEqual(events.map(event => event[0]), ['sign'])
})

test('a later content revision can return the just-signed opinion through its own history record', async () => {
  const { state, events, sign } = signingContext('QA', { loadHandling: async () => ({
    signatureEvidence: [{ id: 78, node: 'QA', reason: '新版本意见' }],
    signatureHistory: [{ id: 77, node: 'QA', reason: '核对完成\n保留意见' }]
  }) })
  await sign()
  assert.equal(state.signatureOpinionError.value, '')
  assert.deepEqual(events.map(event => event[0]), ['sign', 'success'])
})

test('signing captures the submitted opinion before asynchronous UI changes', async () => {
  let finish
  const context = signingContext('QA', { signDeviationHandling: async () => {
    await new Promise(resolve => { finish = resolve })
    return 77
  } })
  const pending = context.sign()
  context.state.signForm.comment = '稍后改变的输入'
  finish()
  await pending
  assert.equal(context.state.signatureOpinionError.value, '')
  assert.equal(context.events.at(-1)[0], 'success')
})

test('a failed signing request retains the dialog and propagates its error', async () => {
  const { state, events, sign } = signingContext('QA', { signDeviationHandling: async () => { throw Error('签名未通过') } })
  await assert.rejects(sign(), /签名未通过/)
  assert.equal(state.signVisible.value, true)
  assert.equal(state.signForm.password, '')
  assert.equal(state.signing.value, false)
  assert.deepEqual(events, [])
})

test('late evidence does not show an opinion error for another deviation', async () => {
  let finish
  const context = signingContext('QA', { loadHandling: () => new Promise(resolve => { finish = resolve }) })
  const pending = context.sign()
  await Promise.resolve()
  context.state.props.id = 902
  finish({ signatureEvidence: [] })
  await pending
  assert.equal(context.state.signatureOpinionError.value, '')
  assert.deepEqual(context.events.map(event => event[0]), ['sign'])
})

test('signature opinion errors are visible and the detail component compiles', () => {
  assert.match(source, /<el-alert v-if="signatureOpinionError"[^>]*:title="signatureOpinionError"/)
  assert.match(source, /签名意见保存在电子签名证据中。办理与验证中填写的验证意见保存在处理记录中。/)
  const script = compileScript(descriptor, { id: 'deviation-signature-opinion' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: file,
    id: 'deviation-signature-opinion', compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
})
