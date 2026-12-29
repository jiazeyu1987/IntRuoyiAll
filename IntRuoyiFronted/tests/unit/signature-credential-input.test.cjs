const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const renderer = vue.createRenderer({
  createComment: () => ({}), insert() {}, remove() {}, parentNode() {}, nextSibling() {}
})
function mountScript(file, props, modules = {}) {
  const { descriptor } = parse(fs.readFileSync(file, 'utf8'))
  const source = compileScript(descriptor, { id: file }).content
  const js = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const exports = {}
  new Function('require', 'exports', js)(name => name === 'vue' ? vue : modules[name], exports)
  if (file.endsWith('SignatureCredentialInput.vue') && !props.credentialOnly) props.signature ??= time.createSignature()
  const values = vue.reactive(props)
  const emitted = []
  let state
  const app = renderer.createApp({ setup() {
    state = exports.default.setup(values, { expose() {}, emit(name, value) { emitted.push({ name, value }); if (name === 'update:modelValue') values.modelValue = value } })
    return () => null
  } })
  app.mount({})
  return { state, props: values, emitted, close: () => app.unmount() }
}
test('six PIN cells accept digits only, preserve leading zeros, and paste exactly six digits', () => {
  const h = mountScript('src/components/SignatureCredentialInput/PinCodeInput.vue', { modelValue: '' })
  for (const [index, value] of [...'012345'].entries()) h.state.input(index, { target: { value } })
  assert.equal(h.props.modelValue, '012345')
  h.state.input(0, { target: { value: 'x' } })
  assert.equal(h.props.modelValue, '12345')
  h.state.paste({ clipboardData: { getData: () => '1234567' } })
  assert.equal(h.props.modelValue, '12345')
  h.state.paste({ clipboardData: { getData: () => '000012' } })
  assert.equal(h.props.modelValue, '000012')
  h.state.keydown(0, { key: 'Backspace' })
  h.close()
})
const time = {}
new Function('exports', ts.transpileModule(fs.readFileSync('src/components/SignatureCredentialInput/signatureTime.ts', 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(time)
const adapter = {}
new Function('exports', 'require', ts.transpileModule(fs.readFileSync('src/config/axios/index.ts', 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(
  adapter, name => name === './service' ? { service: options => ({ data: options }) } : { config: { default_headers: 'application/json' } })
const send = (data, signatureFields) => adapter.default.post({ url: '/signed', data, signatureFields })
const modules = getSignatureSettings => ({
  './signatureTime': time,
  './PinCodeInput.vue': {},
  '@/api/system/user/profile': { getSignatureSettings },
  '@/api/mes/pro/employeeSignatureCredential': { getEmployeeSignatureQualification: async () => ({ credentialType: 'PIN' }) }
})
const settle = async () => { await Promise.resolve(); await vue.nextTick() }
global.window = new EventTarget()
global.document = new EventTarget()
document.fullscreenElement = null
for (const type of ['PASSWORD', 'PIN']) test(`signing input reads ${type} and refreshes after personal settings are saved`, async () => {
  let credentialType = type
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: 'old' }, modules(async () => ({ credentialType })))
  await settle()
  assert.equal(h.state.resolvedType.value, type)
  assert.equal(h.props.modelValue, '')
  credentialType = type === 'PIN' ? 'PASSWORD' : 'PIN'
  window.dispatchEvent(new Event('signature-settings-changed'))
  await settle()
  assert.equal(h.state.resolvedType.value, credentialType)
  h.close()
})
test('settings lookup failure blocks input and does not assume another method', async () => {
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: 'old' }, modules(async () => { throw new Error('Settings unavailable') }))
  await settle()
  assert.equal(h.state.resolvedType.value, undefined)
  assert.equal(h.state.error.value, 'Settings unavailable')
  assert.equal(h.props.modelValue, '')
  h.close()
})
test('an older settings response cannot override a newly selected employee scope', async () => {
  let resolveOld
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: '' }, modules(() => new Promise(resolve => { resolveOld = resolve })))
  h.props.employeeScope = { employeeProfileId: 7 }
  await settle(); await settle()
  assert.equal(h.state.resolvedType.value, 'PIN')
  resolveOld({ credentialType: 'PASSWORD' })
  await settle()
  assert.equal(h.state.resolvedType.value, 'PIN')
  h.close()
})
test('unknown signature method blocks the field without choosing a default', async () => {
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: 'old' }, modules(async () => ({ credentialType: 'UNKNOWN' })))
  await settle()
  assert.equal(h.state.resolvedType.value, undefined)
  assert.ok(h.state.error.value)
  assert.equal(h.props.modelValue, '')
  h.close()
})
test('clearing a PIN from the parent clears all six cells; disabled cells reject paste', () => {
  const h = mountScript('src/components/SignatureCredentialInput/PinCodeInput.vue', { modelValue: '012345', disabled: true })
  h.state.paste({ clipboardData: { getData: () => '654321' } })
  assert.equal(h.props.modelValue, '012345')
  h.props.modelValue = ''
  assert.deepEqual([...h.state.digits.value], ['', '', '', '', '', ''])
  h.close()
})
test('signing PIN exposes a credential only after all six cells are filled', () => {
  const h = mountScript('src/components/SignatureCredentialInput/PinCodeInput.vue', { modelValue: '', completeOnly: true })
  h.state.input(0, { target: { value: '0' } })
  assert.equal(h.props.modelValue, '')
  assert.equal(h.state.digits.value[0], '0')
  for (const [index, value] of [...'12345'].entries()) h.state.input(index + 1, { target: { value } })
  assert.equal(h.props.modelValue, '012345')
  h.state.input(2, { target: { value: '' } })
  assert.equal(h.props.modelValue, '')
  assert.deepEqual([...h.state.digits.value], ['0', '1', '', '3', '4', '5'])
  h.close()
})

test('production signature reads selected formal worker and reloads on employee changes', async () => {
  const calls = []
  const deps = modules(async () => { throw new Error('Must not read device operator settings') })
  deps['@/api/mes/pro/employeeSignatureCredential'].getFrontlineSignatureSettings = async scope => {
    calls.push(scope.actualEmployeeId)
    return { credentialType: scope.actualEmployeeId === 7 ? 'PIN' : 'PASSWORD' }
  }
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', {
    modelValue: 'old', frontlineScope: { actualEmployeeId: 7, identityDomain: 'SYSTEM_USER' }
  }, deps)
  await settle()
  assert.equal(h.state.resolvedType.value, 'PIN')
  h.props.modelValue = '888888'
  h.props.frontlineScope = { actualEmployeeId: 8, identityDomain: 'SYSTEM_USER' }
  await settle(); await settle()
  assert.equal(h.props.modelValue, '')
  assert.equal(h.state.resolvedType.value, 'PASSWORD')
  assert.deepEqual(calls, [7, 8])
  h.close()
})

test('selected worker lookup failure blocks signing instead of using current login settings', async () => {
  let loginLookups = 0
  const deps = modules(async () => { loginLookups++; return { credentialType: 'PASSWORD' } })
  deps['@/api/mes/pro/employeeSignatureCredential'].getFrontlineSignatureSettings = async () => { throw new Error('Employee unavailable') }
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', {
    modelValue: 'old', frontlineScope: { actualEmployeeId: 7, identityDomain: 'SYSTEM_USER' }
  }, deps)
  await settle()
  assert.equal(h.state.resolvedType.value, undefined)
  assert.equal(h.state.error.value, 'Employee unavailable')
  assert.equal(h.props.modelValue, '')
  assert.equal(loginLookups, 0)
  h.close()
})


test('optional PIN visibility starts masked and resets when signature settings change', async () => {
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: '', allowPinVisibility: true }, modules(async () => ({ credentialType: 'PIN' })))
  try {
    await settle()
    assert.equal(h.state.pinVisible.value, false)
    h.state.pinVisible.value = true
    window.dispatchEvent(new Event('signature-settings-changed'))
    await settle()
    assert.equal(h.state.pinVisible.value, false)
  } finally { h.close() }
})


for (const credentialType of ['PASSWORD', 'PIN']) test(`assignment ${credentialType} visibility is opt-in and resets with signature settings`, async () => {
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue', { modelValue: '', assignmentPresentation: true, allowPinVisibility: true }, modules(async () => ({ credentialType })))
  try {
    await settle()
    assert.equal(h.state.resolvedType.value, credentialType)
    assert.equal(h.state.passwordVisible.value, false)
    assert.equal(h.state.pinVisible.value, false)
    h.state.passwordVisible.value = true
    h.state.pinVisible.value = true
    window.dispatchEvent(new Event('signature-settings-changed'))
    await settle()
    assert.equal(h.state.passwordVisible.value, false)
    assert.equal(h.state.pinVisible.value, false)
  } finally { h.close() }
})

for (const credentialType of ['PIN', 'PASSWORD']) test(credentialType + ' 签名先选择实际完成时间，重开后不沿用', async () => {
  const open = () => mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue',
    { modelValue: '', credentialType }, modules())
  const h = open()
  await settle()
  h.state.selectTime({ target: { value: '2025-12-23T19:30', validity: { valid: true } } })
  h.state.update('012345')
  const fields = h.props.signature.capture()
  assert.deepEqual(fields, { signatureBusinessOccurredAt: '2025-12-23T19:30:00' })
  assert.equal(h.emitted.at(-1).name, credentialType === 'PIN' ? 'pin-complete' : 'update:modelValue')
  const request = await send({ id: 1, ...fields })
  assert.deepEqual(request.data, { id: 1 })
  assert.equal(request.headers['X-Signature-Business-Time'], '2025-12-23T19:30:00')
  h.close()
  const reopened = open()
  await settle()
  assert.deepEqual(reopened.props.signature.capture(), {})
  reopened.close()
})

test('生产报工留空时取提交时的北京时间，手选时间优先，非法时间不能提交', async t => {
  t.mock.method(Date, 'now', () => Date.parse('2026-01-01T15:59:00Z'))
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue',
    { modelValue: '', credentialType: 'PIN', defaultCompletionTimeNow: true }, modules())
  t.after(() => h.close())
  await settle()
  Date.now.mock.mockImplementation(() => Date.parse('2026-01-01T16:01:02Z'))
  const capture = () => h.props.signature.capture().signatureBusinessOccurredAt
  const select = value => h.state.selectTime({ target: { value, validity: { valid: true } } })
  assert.equal(capture(), '2026-01-02T00:01:02')
  select('2026-01-01T23:30')
  assert.equal(capture(), '2026-01-01T23:30:00')
  select('2026-01-02T00:02')
  assert.throws(capture, /不能晚于当前北京时间/)
  select('')
  assert.equal(capture(), '2026-01-02T00:01:02')
})

test('未来或不完整时间阻止 PIN 自动提交，清空后正常签名', async () => {
  const h = mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue',
    { modelValue: '', credentialType: 'PIN' }, modules())
  await settle()
  for (const target of [{ value: '2999-12-23T10:00', validity: { valid: false } }, { value: '', validity: { badInput: true } }]) {
    h.state.selectTime({ target })
    h.state.update('012345')
    assert.ok(h.state.timeError.value)
    assert.equal(h.props.modelValue, '')
    assert.equal(h.emitted.some(event => event.name === 'pin-complete'), false)
  }
  h.state.selectTime({ target: { value: '', validity: { valid: true } } })
  h.state.update('012345')
  assert.equal(h.props.modelValue, '012345')
  assert.equal(h.emitted.at(-1).name, 'pin-complete')
  h.close()
})

test('批量签名、附件和普通请求之间不共享时间', async () => {
  const fields = { signatureBusinessOccurredAt: '2025-12-23T18:00:00' }
  const data = [{ id: 1 }, { id: 2 }]
  const form = new FormData()
  for (const body of [data, form]) {
    const request = await send(body, fields)
    assert.equal(request.data, body)
    assert.equal(request.headers['X-Signature-Business-Time'], fields.signatureBusinessOccurredAt)
    assert.equal((await send(body)).headers['X-Signature-Business-Time'], undefined)
  }
  await assert.rejects(send({ ...fields }, fields), /重复/)
})

test('两个弹窗互不串用，未挂载、已关闭和输入无效时均不能提交', async () => {
  const signature = time.createSignature()
  assert.throws(() => signature.capture(), /未打开/)
  const open = props => mountScript('src/components/SignatureCredentialInput/SignatureCredentialInput.vue',
    { modelValue: '', credentialType: 'PIN', ...props }, modules())
  const a = open({ signature }), b = open({})
  await settle()
  a.state.selectTime({ target: { value: '2025-12-23T11:30', validity: { valid: true } } })
  const batch = signature.capture()
  assert.deepEqual(b.props.signature.capture(), {})
  a.state.selectTime({ target: { value: '', validity: { badInput: true } } })
  assert.throws(() => signature.capture(), /完整/)
  a.close()
  assert.throws(() => signature.capture(), /未打开/)
  assert.equal(batch.signatureBusinessOccurredAt, '2025-12-23T11:30:00')
  b.close()
})

test('统一签名弹框在提交期间禁止重复确认、取消和关闭，完成后恢复', async () => {
  let finish
  let submissions = 0
  let validations = 0
  const h = mountScript('src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue', {
    modelValue: true, signing: true, signature: time.createSignature(),
    confirmAction() {
      submissions++
      return new Promise(resolve => { finish = resolve })
    }
  }, { './SignatureCredentialInput.vue': {} })
  try {
    h.state.input.value = { validate() { validations++ } }
    const first = h.state.confirm()
    assert.equal(h.state.pending.value, true)
    await h.state.confirm()
    await settle()
    h.state.cancel()
    h.state.beforeClose(() => assert.fail('提交中不能关闭'))
    h.state.changeVisibility(false)
    assert.equal(h.props.modelValue, true)
    assert.equal(submissions, 1)
    assert.equal(validations, 1)
    finish()
    await first
    assert.equal(h.state.pending.value, false)
    h.state.cancel()
    assert.equal(h.props.modelValue, false)
  } finally { h.close() }
})

test('统一签名弹框校验失败时阻止提交，切换业务对象会清理凭据与报错', async () => {
  let submissions = 0
  const h = mountScript('src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue', {
    modelValue: true, signing: true, signature: time.createSignature(), contextKey: 1,
    confirmAction() { submissions++ }
  }, { './SignatureCredentialInput.vue': {} })
  try {
    h.state.input.value = { validate() { throw new Error('实际完成时间不能晚于当前北京时间') } }
    await h.state.confirm()
    assert.equal(submissions, 0)
    assert.match(h.state.error.value, /实际完成时间/)
    assert.equal(h.state.pending.value, false)
    h.props.contextKey = 2
    await settle()
    assert.equal(h.state.error.value, '')
    assert.deepEqual(h.emitted.at(-1), { name: 'update:credential', value: '' })
  } finally { h.close() }
})

test('签名弹框在全屏面板打开，进入与退出全屏均调整挂载位置并在卸载时移除监听', () => {
  const panel = {}
  document.fullscreenElement = panel
  const h = mountScript('src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue', {
    modelValue: true, signing: true, signature: time.createSignature(), confirmAction() {}
  }, { './SignatureCredentialInput.vue': {} })
  try {
    assert.equal(h.state.dialogTarget.value, panel)
    document.fullscreenElement = null
    document.dispatchEvent(new Event('fullscreenchange'))
    assert.equal(h.state.dialogTarget.value, 'body')
    document.fullscreenElement = panel
    document.dispatchEvent(new Event('fullscreenchange'))
    assert.equal(h.state.dialogTarget.value, panel)
  } finally { h.close() }
  document.fullscreenElement = null
  document.dispatchEvent(new Event('fullscreenchange'))
  assert.equal(h.state.dialogTarget.value, panel)
})
