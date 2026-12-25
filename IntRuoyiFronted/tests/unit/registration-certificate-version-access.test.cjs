const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const source = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
const descriptor = parse(source).descriptor
const script = compileScript(descriptor, { id: 'version-access' })
const { renderCurrentList } = require('../helpers/registration-certificate-current-list.cjs')
const api = fs.readFileSync('src/api/dcc/registrationCertificate/index.ts', 'utf8')
const panel = parse(fs.readFileSync('src/views/dcc/registration-certificate/workflow/ActionPanel.vue', 'utf8')).descriptor
const actions = (submit, certificateId) => {
  const names = ['operationKeys', 'getOrCreateIdempotencyKey', 'resetIdempotencyKey', 'submitting', 'lastActionError',
    'lastActionResult', 'requireCertificateId', 'runAction', 'handleSubmitAccessRequest']
  const ast = ts.createSourceFile('workflow.ts', panel.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declarations = ast.statements.filter(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(item => names.includes(item.name.getText(ast))))
  const body = ts.transpileModule(declarations.map(node => node.getText(ast)).join('\n'),
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  let id = 0
  return new Function('ref', 'props', 'generateUUID', 'submitRegistrationCertificateAccessRequest',
    'resolveRegistrationCertificateUserMessage', body + '\nreturn { submitting, lastActionError, handleSubmitAccessRequest }')(
    require('vue').ref, { certificateId }, () => String(++id), submit, e => e.message)
}

test('the current page omits the old list without removing its API or access approval', async () => {
  assert.deepEqual(compileTemplate({ id: 'version-access', source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  assert.doesNotMatch(source, /OLD_TABLE_KEY|getRegistrationCertificateOldIndexPage|registration-certificate-old-index|label="老证"/)
  assert.match(api, /getRegistrationCertificateOldIndexPage[\s\S]*?\/registration-certificates\/old-index\/page/)
  assert.match(api, /submitRegistrationCertificateAccessRequest[\s\S]*?\/registration-certificates\/access-requests[\s\S]*?'Idempotency-Key': idempotencyKey/)
  assert.match(panel.template.content, /:loading="submitting" @click="handleSubmitAccessRequest"/)
  const calls = []
  const state = actions(async (...args) => { calls.push(args) }, 42)
  const pending = state.handleSubmitAccessRequest()
  assert.equal(state.submitting.value, true)
  await pending
  assert.equal(calls.length, 1)
  assert.equal(calls[0][0].requestType, 'VIEW_OLD_CERTIFICATE')
  assert.equal(calls[0][0].certificateId, 42)
  assert.ok(calls[0][0].purpose)
  assert.equal(state.submitting.value, false)
})

test('a failed access request propagates, releases loading and retains its key until success', async () => {
  const error = new Error('offline'), keys = []
  const state = actions(async (_, key) => { keys.push(key); if (keys.length === 1) throw error }, 42)
  await assert.rejects(state.handleSubmitAccessRequest(), error)
  assert.equal(state.submitting.value, false)
  assert.equal(state.lastActionError.value, 'offline')
  await state.handleSubmitAccessRequest()
  await state.handleSubmitAccessRequest()
  assert.equal(keys[0], keys[1])
  assert.notEqual(keys[1], keys[2])
  await assert.rejects(actions(() => assert.fail('missing master'), null).handleSubmitAccessRequest(), /未关联注册证/)
})

test('detail routing uses the clicked version while a product detail separates duplicate rows', async () => {
  assert.match(source, /:row-key="rowKey"/)
  const row = { certificateId: 42, versionId: 84, productCatalogId: 7 }
  const view = await renderCurrentList({ row })
  view.actions.openRow(row, { label: '产品名称' }, { target: { closest: () => null } })
  assert.deepEqual(view.routes, [{ path: '/mdm/registration-certificate/detail/42', query: { versionId: '84' } }])
})
