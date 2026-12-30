const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, reactive, watch } = require('vue')
const { parse } = require('vue/compiler-sfc')
const page = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
const file = ts.createSourceFile('page.ts', parse(page).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)

const names = new Set([
  'revokeVisible', 'revokeRow', 'revoking',
  'releaseDialogVisible', 'releaseSubmitting', 'releaseError', 'selectedRow', 'releaseResult',
  'releaseOutcomeUncertain', 'releaseRequestOwner', 'releaseIdempotencyKeys', 'releaseRequestStates',
  'releaseDialogGeneration', 'pqcReleaseRouteGeneration', 'captureReleaseContext', 'openReleaseDialog',
  'resetReleaseDialog', 'getOrCreateReleaseIdempotencyKey', 'assertReleasedReceipt', 'applyReleaseSuccess',
  'recoverUncertainRelease', 'submitRelease', 'releaseForm', 'releaseRequestScopeKey', 'freezeReleaseRequest',
  'isExactPositiveId', 'isFormalSignedTime', 'requirePqcReleaseAuthority', 'confirmReleasedReceipt',
  'confirmedReleaseRejection', 'isReleaseTransportTimeout', 'pqcReleasePayloadHash', 'signedDecisionHash',
  'invalidatePqcReleasePage', 'selectionNavigationGeneration', 'selectionNavigationPending',
  'listRequestSequence', 'loading', 'loadError', 'list', 'total', 'pendingCount', 'clearOrderDetail',
  'detailRequestSequence', 'detailVisible', 'detailLoading', 'detailError', 'detailRow', 'detailApplicationId',
  'detailReadOnly', 'rejectedDecision', 'orderDetail', 'getList', 'queryParams'
])
const statements = file.statements.filter(s => ts.isVariableStatement(s)
  ? s.declarationList.declarations.some(d => names.has(d.name.getText(file)))
  : /^(if \(!releaseRequestOwner\.pqcReleaseRequests|watch\(releaseDialogVisible,|onBeforeUnmount\(invalidatePqcReleasePage)/.test(s.getText(file)))
const code = ts.transpileModule(statements.map(s => s.getText(file)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None }
}).outputText

function harness() {
  const messages = [], writes = [], reads = [], refreshes = [], events = []
  let unmount
  const queue = collection => request => {
    const pending = Promise.withResolvers()
    collection.push({ request, ...pending })
    return pending.promise
  }
  const context = {
    ref, reactive, watch, onBeforeUnmount: fn => { unmount = fn },
    approvalInvalidation: {
      syncSession: () => ({ key: 'session', loginUserId: '7' }),
      isCurrent: key => key === 'session', captureEdhrSuccess: event => event,
      publishEdhrSuccess: event => events.push(event)
    },
    route: { fullPath: '/pqc', query: {} }, CryptoJS: require('crypto-js'),
    releaseFields: { capture: () => ({}) }, createSecureUuid: () => 'sample',
    activeView: ref('PENDING'), PQC_RELEASE_VIEW_PENDING: 'PENDING', PQC_RELEASE_VIEW_COMPLETED: 'COMPLETED',
    message: { success: text => messages.push(text), warning: text => messages.push(text), error: text => messages.push(text) },
    approvePqcProductionRelease: queue(writes), getPqcProductionRelease: queue(reads),
    getPqcProductionReleasePage: queue(refreshes), resolveErrorMessage: error => error.message
  }
  const api = Function(...Object.keys(context), code + '\nreturn {' + [...names].join(',') + '}')(...Object.values(context))
  const open = id => {
    api.openReleaseDialog({ applicationId: id, pqcReleaseWorkTaskId: '2' + id, version: 1 })
    api.releaseForm.signaturePassword = 'sample'
  }
  const submit = async id => {
    open(id)
    const done = api.submitRelease()
    await new Promise(resolve => setImmediate(resolve))
    const write = writes.at(-1)
    assert.equal(write?.request.applicationId, id, api.releaseError.value)
    const frozen = [...api.releaseRequestOwner.pqcReleaseRequests.requests.values()].find(r => r.applicationId === id)
    assert.ok(frozen)
    assert.equal('signaturePassword' in frozen, false)
    const receipt = { applicationId: id, pqcReleaseWorkTaskId: '2' + id, decision: 'APPROVE',
      status: 'REPORT_UPLOAD_PENDING', version: 3, batchExecutionId: '4' + id, signatureId: '5' + id,
      decidedBy: '7', decidedAt: 1791232971334, sourceSnapshotHash: 'a'.repeat(64),
      decisionIdempotencyKey: write.request.idempotencyKey, decisionPayloadHash: frozen.payloadHash }
    return { done, write, receipt }
  }
  return { ...api, open, submit, unmount, messages, events, writes, reads, refreshes }
}

for (const same of [false, true]) test('生产放行旧成功回执不覆盖' + (same ? '同单重开' : '新单'), async () => {
  const h = harness()
  const old = await h.submit('1')
  h.releaseDialogVisible.value = false
  h.open(same ? '1' : '2')
  if (same) {
    await h.submitRelease()
    assert.equal(h.writes.length, 1)
    assert.equal(h.releaseOutcomeUncertain.value, true)
  }
  old.write.resolve(old.receipt)
  await old.done
  assert.equal(h.releaseResult.value, undefined)
  assert.equal(h.releaseForm.signaturePassword, 'sample')
  assert.equal(h.messages.length, 0)
  assert.deepEqual(h.events.map(e => e.sourceTaskId), ['21'])
})

test('旧报错不会解除新单提交锁', async () => {
  const h = harness()
  const first = await h.submit('1')
  h.releaseDialogVisible.value = false
  const second = await h.submit('2')
  first.write.reject(Error('old'))
  await first.done
  assert.equal(h.releaseError.value, '')
  assert.equal(h.releaseSubmitting.value, true)
  second.write.resolve(second.receipt)
  await new Promise(resolve => setImmediate(resolve))
  h.refreshes[0].resolve({ list: [], total: 0 })
  await second.done
  assert.equal(h.releaseResult.value.applicationId, '2')
})

for (const fails of [false, true]) test('生产放行超时后旧单回查不影响新单，查询' + (fails ? '失败' : '成功'), async () => {
  const h = harness()
  const old = await h.submit('1')
  old.write.reject({ isAxiosError: true, request: {}, code: 'ETIMEDOUT' })
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(h.reads[0].request, '1')
  h.releaseDialogVisible.value = false
  h.open('2')
  if (fails) h.reads[0].reject(Error('late'))
  else h.reads[0].resolve(old.receipt)
  await old.done
  assert.equal(h.releaseResult.value, undefined)
  assert.equal(h.releaseForm.signaturePassword, 'sample')
  assert.equal(h.releaseError.value, '')
  assert.equal(h.releaseOutcomeUncertain.value, false)
  assert.equal(h.messages.length, 0)
  assert.equal(h.events.length, fails ? 0 : 1)
})

test('当前失败可见且阻止重复提交，正常放行只提示一次', async () => {
  const h = harness()
  const first = await h.submit('1')
  first.write.reject(Error('current failure'))
  await first.done
  assert.match(h.releaseError.value, /current failure/)
  assert.equal(h.releaseSubmitting.value, false)
  await h.submitRelease()
  assert.equal(h.writes.length, 1)
  const second = await h.submit('2')
  second.write.resolve(second.receipt)
  await new Promise(resolve => setImmediate(resolve))
  h.refreshes[0].resolve({ list: [], total: 0 })
  await second.done
  assert.equal(h.releaseResult.value.applicationId, '2')
  assert.deepEqual(h.messages, ['生产放行完成'])
})

test('生产放行卸载后不显示旧结果', async () => {
  const h = harness()
  const old = await h.submit('1')
  h.unmount()
  old.write.resolve(old.receipt)
  await old.done
  assert.equal(h.releaseResult.value, undefined)
  assert.equal(h.messages.length, 0)
  assert.equal(h.refreshes.length, 0)
})

test('旧放行列表刷新不能在新单重复提示成功或覆盖结果', async () => {
  const h = harness()
  const old = await h.submit('1')
  old.write.resolve(old.receipt)
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(h.messages, ['生产放行完成'])
  h.releaseDialogVisible.value = false
  h.open('2')
  h.refreshes[0].resolve({ list: ['old'], total: 1 })
  await old.done
  assert.deepEqual(h.messages, ['生产放行完成'])
  assert.equal(h.releaseResult.value, undefined)
  assert.deepEqual(h.list.value, [])
})

test('生产放行列表丢弃过期成功和失败响应', async () => {
  for (const fails of [false, true]) {
    const h = harness()
    h.list.value = ['new']
    let current = true
    const pending = h.getList(() => current)
    current = false
    if (fails) h.refreshes[0].reject(Error('old'))
    else h.refreshes[0].resolve({ list: ['old'], total: 2 })
    await pending
    assert.deepEqual(h.list.value, ['new'])
    assert.equal(h.loadError.value, '')
  }
})
