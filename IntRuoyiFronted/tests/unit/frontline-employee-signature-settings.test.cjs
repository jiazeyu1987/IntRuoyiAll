const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const root = 'src/views/mes/pro/'
const file = root + 'feedback/EmployeeSignaturePasswordDialog.vue'
const { descriptor, errors } = parse(fs.readFileSync(file, 'utf8'), { filename: file })
assert.deepEqual(errors, [])
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: file, id: file }).errors, [])
const ast = ts.createSourceFile(file, descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const body = ast.statements.filter(s => !ts.isImportDeclaration(s) &&
  !(ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === 'props')))
  .map(s => s.getText(ast)).join('\n')
const code = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const scopeFor = employeeProfileId => ({ activeOrderId: 1, routeId: 2, routeProcessId: 3, processId: 4,
  employeeProfileId, identityDomain: 'MES_EMPLOYEE_PROFILE' })
const qualified = overrides => ({ status: 'ACTIVE', changeRequired: false, expired: false, locked: false,
  identityDomain: 'MES_EMPLOYEE_PROFILE', credentialType: 'PIN', ...overrides })
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function settings(options = {}) {
  const props = vue.reactive({ scope: scopeFor(5), employeeName: '员工甲', disabled: false })
  const calls = [], events = [], messages = [], teardown = [], effects = vue.effectScope()
  const session = vue.reactive({ contextKey: 'tenant-1:account-1' })
  session.syncSession = () => ({ key: session.contextKey })
  session.isCurrent = key => key === session.contextKey
  const window = new EventTarget()
  window.addEventListener('signature-settings-changed', () => events.push('changed'))
  const bindings = { ref: vue.ref, watch: vue.watch, props, window, Event,
    onBeforeUnmount: action => teardown.push(action), onDeactivated: () => {},
    useMessage: () => ({ success: text => messages.push(text) }), useApprovalCenterInvalidationStore: () => session,
    getEmployeeSignatureQualification: options.read || (async () => qualified(options.qualification)),
    changeEmployeeSignaturePassword: async data => { calls.push(data); await options.write?.(data) }
  }
  const state = effects.run(() => Function(...Object.keys(bindings), code +
    ';return { visible, loading, saving, currentType, credentialType, currentPassword, newPassword, confirmation, newPin, confirmPin, error, qualification, open, save, beforeClose };')(...Object.values(bindings)))
  return { ...state, props, session, calls, events, messages, stop() { teardown.forEach(action => action()); effects.stop() } }
}

test('the production employee toolbar mounts settings only for the selected employee profile', () => {
  const source = fs.readFileSync(root + 'feedback/FrontlineFixedTemplatePanel.vue', 'utf8')
  const tag = source.match(/<EmployeeSignaturePasswordDialog\b[^>]*\/>/)[0]
  assert.match(source, /import EmployeeSignaturePasswordDialog from '\.\/EmployeeSignaturePasswordDialog.vue'/)
  assert.match(tag, /v-if="employeeSignaturePasswordScope"/)
  assert.match(tag, /:scope="employeeSignaturePasswordScope"/)
  assert.match(tag, /v-hasPermi="\['mes:pro-feedback:query'\]"/)
  assert.match(tag, /:employee-name="selectedEmployeeLabel"/)
  const script = parse(source).descriptor.scriptSetup.content
  const panelAst = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
  const statement = panelAst.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(panelAst) === 'employeeSignaturePasswordScope'))
  const js = ts.transpileModule(statement.getText(panelAst), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const deviceState = vue.reactive({ selectedEmployee: { employeeProfileId: 5 }, selectedActiveOrder: { activeOrderId: 1 },
    runtimeConfig: { productionSubmitContext: { routeId: 2, routeProcessId: 3, processId: 4 } } })
  const scope = Function('computed', 'deviceState', js + ';return employeeSignaturePasswordScope;')(vue.computed, deviceState)
  assert.deepEqual(scope.value, scopeFor(5))
  deviceState.selectedEmployee = { employeeProfileId: 5, systemUserId: 6 }
  assert.equal(scope.value, undefined)
  deviceState.selectedEmployee = { employeeProfileId: 7 }
  deviceState.selectedActiveOrder = undefined
  assert.equal(scope.value, undefined)
})

test('PIN and password changes retain exact credentials and publish success only after saving', async t => {
  for (const type of ['PIN', 'PASSWORD']) {
    const s = settings({ qualification: { credentialType: type } }); t.after(s.stop)
    await s.open()
    s.currentPassword.value = type === 'PIN' ? '012345' : ' Current@2026! '
    if (type === 'PIN') { s.newPin.value = '000001'; s.confirmPin.value = '000001' }
    else { s.newPassword.value = ' New@2026! '; s.confirmation.value = ' New@2026! ' }
    await s.save()
    assert.deepEqual(s.calls, [{ ...scopeFor(5), credentialType: type,
      currentPassword: type === 'PIN' ? '012345' : ' Current@2026! ',
      ...(type === 'PIN' ? { newPin: '000001' } : { newPassword: ' New@2026! ' }) }])
    assert.deepEqual(s.events, ['changed'])
    assert.equal(s.visible.value, false)
    assert.equal(s.saving.value, false)
    assert.equal(s.currentPassword.value, '')
  }
})

test('expired and reset passwords require replacement for password mode and permit switching to PIN', async t => {
  for (const condition of ['expired', 'changeRequired']) {
    const s = settings({ qualification: { credentialType: 'PASSWORD', [condition]: true } }); t.after(s.stop)
    await s.open(); s.currentPassword.value = ' Old@2026! '
    await s.save()
    assert.equal(s.calls.length, 0)
    assert.match(s.error.value, /新的有效签名密码/)
    s.credentialType.value = 'PIN'
    await s.save()
    assert.deepEqual(s.calls, [{ ...scopeFor(5), currentPassword: ' Old@2026! ', credentialType: 'PIN' }])
    await s.open(); s.currentPassword.value = ' Old@2026! '
    s.newPassword.value = ' New@2026! '; s.confirmation.value = ' New@2026! '
    await s.save()
    assert.equal(s.calls[1].newPassword, ' New@2026! ')
  }
})

test('switching method clears unfinished replacements and never changes the current authentication method', async t => {
  const s = settings(); t.after(s.stop); await s.open()
  s.currentPassword.value = '012345'; s.newPin.value = '123'; s.confirmPin.value = '321'
  s.credentialType.value = 'PASSWORD'
  assert.equal(s.currentType.value, 'PIN')
  assert.equal(s.newPin.value, '')
  s.newPassword.value = ' New@2026! '; s.confirmation.value = ' New@2026! '
  await s.save()
  assert.equal(s.calls[0].currentPassword, '012345')
  assert.equal(s.calls[0].newPin, undefined)
})

test('a forbidden qualification lookup leaves settings blocked and reports the rejection', async t => {
  const s = settings({ read: async () => { throw new Error('没有当前员工的操作权限') } }); t.after(s.stop)
  await s.open(); s.currentPassword.value = '012345'; await s.save()
  assert.equal(s.currentType.value, undefined)
  assert.equal(s.calls.length, 0)
  assert.equal(s.error.value, '没有当前员工的操作权限')
  assert.equal(s.loading.value, false)
})

test('disabled, missing, locked and mismatched employee scopes never submit', async t => {
  for (const mode of ['disabled', 'missing', 'locked', 'mismatch']) {
    const s = settings({ qualification: { locked: mode === 'locked', identityDomain: mode === 'mismatch' ? 'SYSTEM_USER' : 'MES_EMPLOYEE_PROFILE' } }); t.after(s.stop)
    if (mode === 'disabled') s.props.disabled = true
    if (mode === 'missing') s.props.scope = undefined
    await s.open(); s.currentPassword.value = '012345'; await s.save()
    assert.equal(s.calls.length, 0, mode)
    assert.deepEqual(s.events, [])
  }
})

test('late lookup success or failure cannot replace a newer employee or reopen a closed dialog', async t => {
  for (const fail of [false, true]) {
    const old = deferred()
    let reads = 0
    const s = settings({ read: () => ++reads === 1 ? old.promise : Promise.resolve(qualified({ credentialType: 'PASSWORD' })) }); t.after(s.stop)
    const pending = s.open()
    s.props.scope = scopeFor(6)
    await s.open(); s.currentPassword.value = ' NewContext@2026! '
    if (fail) old.reject(new Error('old error'))
    else old.resolve(qualified())
    await pending
    assert.equal(s.currentType.value, 'PASSWORD')
    assert.equal(s.currentPassword.value, ' NewContext@2026! ')
    assert.equal(s.error.value, '')
    assert.equal(s.visible.value, true)
    assert.equal(s.loading.value, false)
  }
})

test('late save success or failure never closes, clears or reports success for another employee', async t => {
  for (const fail of [false, true]) {
    const old = deferred()
    const s = settings({ write: () => old.promise }); t.after(s.stop)
    await s.open(); s.currentPassword.value = '012345'
    const pending = s.save()
    let closed = false
    s.beforeClose(() => { closed = true })
    assert.equal(closed, false)
    s.props.scope = scopeFor(6)
    await s.open(); s.currentPassword.value = '654321'
    if (fail) old.reject(new Error('old save error'))
    else old.resolve()
    await pending
    assert.equal(s.visible.value, true)
    assert.equal(s.currentPassword.value, '654321')
    assert.equal(s.error.value, '')
    assert.equal(s.saving.value, false)
    assert.deepEqual(s.events, [])
    assert.deepEqual(s.messages, [])
    assert.equal(s.calls[0].employeeProfileId, 5)
  }
})

test('a rejected save retains the chosen method and clears entered credentials without success', async t => {
  const s = settings({ write: async () => { throw new Error('员工设置权限已撤回') } }); t.after(s.stop)
  await s.open(); s.currentPassword.value = '012345'; s.newPin.value = '111111'; s.confirmPin.value = '111111'
  await s.save()
  assert.equal(s.error.value, '员工设置权限已撤回')
  assert.equal(s.visible.value, true)
  assert.equal(s.currentPassword.value, '')
  assert.equal(s.newPin.value, '')
  assert.equal(s.saving.value, false)
  assert.deepEqual(s.events, [])
})

test('switching account or tenant closes the employee settings and clears the previous identity credentials', async t => {
  const s = settings(); t.after(s.stop)
  await s.open(); s.currentPassword.value = '012345'
  s.session.contextKey = 'tenant-2:account-2'
  assert.equal(s.visible.value, false)
  assert.equal(s.currentPassword.value, '')
  await s.save()
  assert.deepEqual(s.calls, [])
})

test('reopening the same employee ignores an earlier lookup and unmounting ignores pending saves', async t => {
  const old = deferred()
  let reads = 0
  const s = settings({ read: () => ++reads === 1 ? old.promise : Promise.resolve(qualified({ credentialType: 'PASSWORD' })) }); t.after(s.stop)
  const pending = s.open()
  s.visible.value = false
  await s.open()
  old.resolve(qualified())
  await pending
  assert.equal(s.currentType.value, 'PASSWORD')
  const write = deferred()
  const other = settings({ write: () => write.promise })
  await other.open(); other.currentPassword.value = '012345'
  const saving = other.save()
  other.stop()
  write.resolve()
  await saving
  assert.deepEqual(other.messages, [])
  assert.deepEqual(other.events, [])
  assert.equal(other.currentPassword.value, '')
})

function productionFunction(file, name, bindings) {
  const script = parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content
  const tree = ts.createSourceFile(file, script, ts.ScriptTarget.Latest, true)
  const statement = tree.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(tree) === name))
  assert.ok(statement, name)
  const js = ts.transpileModule(statement.getText(tree), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return Function(...Object.keys(bindings), js + `;return ${name};`)(...Object.values(bindings))
}

test('production context and the final submit request both retain password whitespace and PIN leading zeros', () => {
  const file = root + 'feedback/FrontlineFixedTemplatePanel.vue'
  for (const password of [' Current@2026! ', '012345']) {
    const deviceState = { selectedActiveOrder: { activeOrderId: 1 }, selectedEmployee: { employeeProfileId: 5 },
      runtimeConfig: { productionSubmitContext: { routeId: 2, routeProcessId: 3, processId: 4 } } }
    const productionSignaturePassword = vue.ref(password)
    const context = { actualEmployeeId: 5, templateCode: 'PRODUCTION' }
    const read = productionFunction(file, 'readFrontlineFormalSubmitContext', { deviceState,
      context, productionSignaturePassword, activeProductionDevice: vue.ref(), userStore: { getUser: { id: 8 } } })
    assert.equal(read().signaturePassword, password)
    const build = productionFunction(file, 'buildFrontlineFormalSubmitPayload', {
      deviceState, context, productionSignaturePassword, readFrontlineFormalSubmitContext: read,
      assertProductionSubmitSnapshotContext() {}, assertFrontlineFormalSubmitContext() {},
      buildProductionSelectedDevicesForSubmitScope: () => [], buildProductionParameterReadingsForSubmitScope: () => [],
      buildProductionEquipmentParameterRulesPayloadFromMaterialDetails: () => [],
      buildFrontlineProductionSubmitIdempotencyKey: () => 'submission-1', firstRouteQueryText: () => undefined,
      buildProductionStructuredRawPayload: value => value
    })
    const payload = build({}, { materialDetails: [], quantities: { lossQuantity: 0, lossDetails: [] } })
    assert.equal(payload.signaturePassword, password)
    assert.equal(payload.signatureIdentityDomain, 'MES_EMPLOYEE_PROFILE')
    assert.equal(payload.signatureEmployeeId, 5)
  }
})

test('PQC approval receipt binds the same optional time and zone as the server', async () => {
  const file = root + 'production-release/PqcProductionReleasePage.vue'
  const pqcReleasePayloadHash = productionFunction(file, 'pqcReleasePayloadHash', { CryptoJS: require('crypto-js') })
  const hash = productionFunction(file, 'signedDecisionHash', { pqcReleasePayloadHash })
  const frozen = { applicationId: '1', pqcReleaseWorkTaskId: '2', expectedVersion: 3, actorId: '8' }
  const original = ['APPROVE', '1', '2', '3', '8', null]
  const time = '2026-01-01T08:00:00'
  const timed = await hash(frozen, time)
  assert.equal(timed, await pqcReleasePayloadHash([...original, time, 'Asia/Shanghai']))
  assert.equal(await hash(frozen), await pqcReleasePayloadHash(original))
  assert.notEqual(timed, await hash(frozen))
  assert.notEqual(timed, await hash(frozen, '2026-01-01T08:00:01'))
})

test('PQC production release freezes the exact signature credential before submission', () => {
  for (const password of [' Current@2026! ', '012345']) {
    const freeze = productionFunction(root + 'production-release/PqcProductionReleasePage.vue', 'freezeReleaseRequest', {
      approvalInvalidation: { syncSession: () => ({ loginUserId: '8' }), captureEdhrSuccess: value => value },
      isExactPositiveId: value => /^[1-9][0-9]*$/.test(String(value)), releaseRequestScopeKey: () => 'scope',
      getOrCreateReleaseIdempotencyKey: () => 'release-1', releaseForm: { signaturePassword: password, approvalOpinion: ' 核对通过 ' }
    })
    const request = freeze({ applicationId: '1', pqcReleaseWorkTaskId: '2', version: 3 })
    assert.equal(request.signaturePassword, password)
    assert.equal(request.approvalOpinion, '核对通过')
  }
})
