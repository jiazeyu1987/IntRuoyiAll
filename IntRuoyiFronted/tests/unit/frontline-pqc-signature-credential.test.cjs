const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { ref } = vue
const { parse, compileScript } = require('vue/compiler-sfc')
const browserEnvironment = require('../helpers/signature-browser-environment.cjs')()

const source = fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
function harness() {
  const errors = []
  const deps = {
    deviceState: { selectedProcess: undefined }, findPqcMissingInspectionCell: () => undefined, pqcMissingInspectionCell: ref(), pqcRowSignatureTaskId: ref(), pqcBatchSignatureTaskIds: ref([]),
    pqcPostSubmitRefreshing: ref(false),
    payloadLoading: ref(false), hasReturnNotification: ref(false),
    isInitialHandoffBlocked: ref(false), pqcSubmitResultUncertain: ref(false), isPqcMode: ref(true),
    clearFrontlineError() {}, showFrontlineError: error => errors.push(error),
    assertPqcFormalSubmissionReady() {}, assertPqcSignatureAndQuantityReady() {},
    assertPqcCurrentProcessAllMethodSubmissionReady() {}, assertPqcCurrentProcessInspectionDisplayFieldsReady() {},
    draft: { fieldValues: {} }, buildPqcFieldValues: () => ({}), payloadPreview: ref(),
    pqcFields: { capture: () => ({}) }, pqcSignaturePassword: ref(''), pqcSignatureDialogVisible: ref(false),
    pqcSubmitGuard: { capture: () => () => true },
    approvalInvalidation: { syncSession: () => ({ key: 'test-session' }) },
    // Stop before writing business data: these tests exercise credential selection and validation only.
    buildPqcInspectionSubmitPayloads() { throw new Error('Reached payload construction') },
    cloneDeep: value => value
  }
  const names = ['handleValidate', 'handleConfirmPqcSubmit']
  const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
    `\nreturn { ${names.join(', ')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return { ...deps, errors,
    ...new Function(...Object.keys(deps), code)(...Object.values(deps)) }
}

// Exercise the shared components and their template event bindings, including the
// parent v-model update before the PIN confirmation runs on the next Vue tick.
const dialogTag = source.match(/<ElectronicSignatureDialog\b[^>]*data-pqc-signature-dialog[^>]*>/)[0]
const roundTag = source.match(/<ElectronicSignatureDialog\b[^>]*data-pqc-round-operation[^>]*>/)[0]
const components = 'src/components/SignatureCredentialInput/'
const loadModule = (file, imports = {}) => {
  const text = fs.readFileSync(components + file, 'utf8')
  const code = file.endsWith('.vue')
    ? compileScript(parse(text, { filename: file }).descriptor, { id: file, inlineTemplate: true }).content
    : text
  const js = ts.transpileModule(code, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const exports = {}
  new Function('require', 'exports', 'window', 'document', js)(
    name => name === 'vue' ? vue : imports[name], exports, browserEnvironment.window, browserEnvironment.document)
  return exports
}
const time = loadModule('signatureTime.ts')
const settle = () => new Promise(resolve => setImmediate(resolve))
async function mountDialog(settings, confirmAction) {
  const getSignatureSettings = typeof settings === 'function' ? settings : async () => ({ credentialType: settings })
  const credential = loadModule('SignatureCredentialInput.vue', {
    './PinCodeInput.vue': loadModule('PinCodeInput.vue'),
    './signatureTime': time,
    '@/api/system/user/profile': { getSignatureSettings }
  })
  const dialog = loadModule('ElectronicSignatureDialog.vue', { './SignatureCredentialInput.vue': credential })
  const inputs = []
  const buttons = []
  function remove(node) {
    if (!node.parent) return
    const siblings = node.parent.children
    siblings.splice(siblings.indexOf(node), 1)
    node.parent = null
  }
  const renderer = vue.createRenderer({
    createElement(type) {
      const node = { type, tag: type, children: [], style: { display: '' }, focus() {} }
      if (type === 'input' || type === 'password-input') inputs.push(node)
      if (type === 'button') buttons.push(node)
      return node
    },
    createText: () => ({}), createComment: () => ({}),
    insert(node, parent, anchor) {
      remove(node)
      node.parent = parent
      const index = parent.children.indexOf(anchor)
      if (index < 0) parent.children.push(node)
      else parent.children.splice(index, 0, node)
    },
    patchProp(node, key, _, value) { node[key] = value },
    setText() {}, setElementText() {}, remove, parentNode: node => node.parent,
    nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null
  })
  const state = vue.reactive({ modelValue: true, credential: '', loading: false, contextKey: '1:2' })
  const signature = time.createSignature()
  const app = renderer.createApp(() => vue.h(dialog.default, {
    ...state, signature, autoConfirmPin: true,
    'onUpdate:credential': value => { state.credential = value },
    confirmAction: () => confirmAction(state.credential, signature.capture())
  }))
  app.component('ElButton', () => vue.h('button'))
  app.component('ElDialog', { inheritAttrs: false, setup: (_, { slots }) => () => [...slots.default(), ...slots.footer()] })
  app.component('ElInput', { inheritAttrs: false, setup: (_, { attrs }) => () => vue.h('password-input', attrs) })
  app.mount({ children: [] })
  await settle()
  return { inputs, state, signature, confirm: () => buttons[1].onClick(), close: () => app.unmount() }
}

test('single and grouped PQC submit use the shared credential lookup and clear the previous value', async () => {
  assert.doesNotMatch(script, /getSignatureSettings|pqcSignatureCredentialType/)
  assert.doesNotMatch(dialogTag, /credentialType|credential-type/)
  assert.match(dialogTag, /v-model:credential="pqcSignaturePassword"/)
  const h = harness()
  h.pqcSignaturePassword.value = 'previous-credential'
  await h.handleValidate()
  assert.equal(h.pqcSignatureDialogVisible.value, true)
  assert.equal(h.pqcSignaturePassword.value, '')
  assert.equal(h.payloadLoading.value, false)
  assert.deepEqual(h.errors, [])
})

for (const type of ['PIN', 'PASSWORD']) {
  test('PQC reloads ' + type + ' settings inside an open dialog and clears the credential and completion time', async () => {
    let current = type
    let lookups = 0
    const h = await mountDialog(async () => {
      lookups++
      return { credentialType: current }
    }, () => assert.fail('changing the method must not sign'))
    try {
      assert.equal(lookups, 1)
      assert.equal(h.inputs.length, type === 'PIN' ? 7 : 2)
      h.inputs[0].onInput({ target: { value: '2025-12-23T16:45', validity: { valid: true } } })
      h.state.credential = type === 'PIN' ? '000001' : 'entered'
      await vue.nextTick()
      assert.equal(h.signature.capture().signatureBusinessOccurredAt, '2025-12-23T16:45:00')
      current = type === 'PIN' ? 'PASSWORD' : 'PIN'
      browserEnvironment.window.dispatchEvent(new Event('signature-settings-changed'))
      await settle()
      assert.equal(lookups, 2)
      assert.equal(h.state.credential, '')
      assert.deepEqual(h.signature.capture(), {})
      assert.equal(h.inputs.at(-1).tag, current === 'PIN' ? 'input' : 'password-input')
    } finally { h.close() }
  })
}

test('failed, missing or unknown signature settings block PQC confirmation without choosing a default', async () => {
  for (const [lookup, error] of [
    [async () => { throw new Error('Settings unavailable') }, /Settings unavailable/],
    [async () => ({}), /签名方式缺失或无效/],
    [async () => ({ credentialType: 'UNKNOWN' }), /签名方式缺失或无效/]
  ]) {
    const signed = []
    const h = await mountDialog(lookup, value => signed.push(value))
    try {
      assert.equal(h.inputs.length, 0)
      assert.throws(() => h.signature.capture(), error)
      await h.confirm()
      assert.deepEqual(signed, [])
    } finally { h.close() }
  }
})

test('a response from a closed PQC context cannot restore a credential or a time session', async () => {
  let resolve
  const h = await mountDialog(() => new Promise(done => { resolve = done }), () => assert.fail('unexpected signature'))
  try {
    h.state.modelValue = false
    await vue.nextTick()
    resolve({ credentialType: 'PIN' })
    await settle()
    assert.equal(h.inputs.length, 0)
    assert.throws(() => h.signature.capture())
    assert.equal(h.state.credential, '')
  } finally { h.close() }
})

test('the shared PQC dialog rejects malformed PINs and preserves the exact credential on submit', async () => {
  for (const type of ['PIN', 'PASSWORD']) {
    const panel = harness()
    await panel.handleValidate()
    const calls = []
    const h = await mountDialog(type, async value => {
      calls.push(value)
      panel.pqcSignaturePassword.value = value
      await panel.handleConfirmPqcSubmit()
    })
    try {
      if (type === 'PIN') {
        for (const input of ['letters', '12345', '1234567', ' 000001', '１２３４５６']) {
          h.state.credential = input
          await h.confirm()
        }
        assert.deepEqual(calls, [])
      }
      const value = type === 'PIN' ? '000001' : ' Example! '
      h.state.credential = value
      await h.confirm()
      assert.deepEqual(calls, [value])
      assert.equal(panel.errors[0].message, 'Reached payload construction')
      assert.equal(panel.pqcSignaturePassword.value, value)
    } finally { h.close() }
  }
})

test('PQC auto-confirms a complete PIN once and retains leading zeros and the selected time', async () => {
  assert.match(dialogTag, /auto-confirm-pin/)
  assert.match(dialogTag, /:confirm-action="handleConfirmPqcSubmit"/)
  const calls = []
  let finish
  const h = await mountDialog('PIN', (value, fields) => {
    calls.push({ value, fields })
    return new Promise(resolve => { finish = resolve })
  })
  try {
    const [date, ...cells] = h.inputs
    assert.equal(cells.length, 6)
    date.onInput({ target: { value: '2025-12-23T16:45', validity: { valid: true } } })
    for (const [index, value] of [...'01234'].entries()) cells[index].onInput({ target: { value } })
    await vue.nextTick()
    assert.deepEqual(calls, [])
    cells[5].onInput({ target: { value: '5' } })
    cells[5].onInput({ target: { value: '5' } })
    await vue.nextTick()
    assert.deepEqual(calls, [{ value: '012345', fields: { signatureBusinessOccurredAt: '2025-12-23T16:45:00' } }])
    assert.equal(cells[5].disabled, true)
    finish()
  } finally { h.close() }
})

test('passwords, malformed PINs, closed dialogs and in-flight submits never auto-confirm', async () => {
  for (const mode of ['PASSWORD', 'invalid', 'closed', 'loading']) {
    const calls = []
    const h = await mountDialog(mode === 'PASSWORD' ? mode : 'PIN', value => calls.push(value))
    try {
      if (mode === 'loading') {
        h.state.loading = true
        await vue.nextTick()
      }
      const [, ...cells] = h.inputs
      if (mode === 'PASSWORD') cells[0]['onUpdate:modelValue']('012345')
      else {
        const digits = mode === 'invalid' ? '01234x' : '012345'
        for (const [index, value] of [...digits].entries()) cells[index].onInput({ target: { value } })
        if (mode === 'closed') h.state.modelValue = false
      }
      await vue.nextTick()
      await vue.nextTick()
      assert.deepEqual(calls, [], mode)
    } finally { h.close() }
  }
})

test('changing the patrol correction target clears both the credential and the completion time', async () => {
  assert.match(roundTag, /:context-key="pqcRoundContext"/)
  assert.match(roundTag, /auto-confirm-pin/)
  const h = await mountDialog('PASSWORD', () => assert.fail('changing targets must not sign'))
  try {
    const [date, password] = h.inputs
    date.onInput({ target: { value: '2025-12-23T16:45', validity: { valid: true } } })
    password['onUpdate:modelValue']('entered')
    assert.equal(h.state.credential, 'entered')
    assert.equal(h.signature.capture().signatureBusinessOccurredAt, '2025-12-23T16:45:00')
    h.state.contextKey = '1:3'
    await vue.nextTick()
    assert.equal(h.state.credential, '')
    assert.deepEqual(h.signature.capture(), {})
  } finally { h.close() }
})
