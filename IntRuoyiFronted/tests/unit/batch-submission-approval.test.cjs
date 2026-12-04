// Execute the actual dialog setup with explicit API boundaries and the real
// context guard. These are component behavior tests, not live business E2E.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const filename = path.resolve('src/views/mes/pro/processpool/components/BatchSubmissionApprovalDialog.vue')
const descriptor = parse(fs.readFileSync(filename, 'utf8'), { filename }).descriptor
const ast = ts.createSourceFile('dialog.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const setup = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')
const guardModule = { exports: {} }
new Function('module', 'exports', ts.transpileModule(fs.readFileSync('src/store/modules/approvalCenterInvalidationState.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(guardModule, guardModule.exports)
const row = id => ({ id, actualEmployeeUserName: '检验员', workOrderCode: `WO-${id}`, processName: '包装',
  expectedReviews: [{ eventId: id, revisionId: `rev-${id}`, reviewId: `review-${id}`, reviewRound: 2,
    payloadHash: `hash-${id}`, reviewStatus: 'PENDING', allocationVersion: 3 }] })
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function harness(options = {}) {
  const calls = [], successes = [], errors = [], events = [], published = [], stops = [], lifecycle = []
  const props = vue.reactive({ modelValue: false, rows: options.rows || [row('9007199254741001'), row('9007199254741002')], leaderType: options.leaderType || 'PQC' })
  const route = vue.reactive({ fullPath: '/mes/process-pool/team-leader' })
  const session = vue.reactive({ key: 'tenant1:user1' })
  const emit = (name, value) => { events.push([name, value]); if (name === 'update:modelValue') props.modelValue = value }
  const dependencies = {
    computed: vue.computed, ref: vue.ref, watch: (...args) => { const stop = vue.watch(...args); stops.push(stop) },
    defineProps: () => props, defineEmits: () => emit, useRoute: () => route,
    onBeforeUnmount: callback => lifecycle.push(callback), onDeactivated: callback => lifecycle.push(callback),
    ElMessage: { success: message => successes.push(message), error: message => errors.push(message) },
    useApprovalCenterInvalidationStore: () => ({ syncSession: () => session,
      captureHandoffSourceSuccess: (type, id) => ({ type, id, session: session.key }),
      publishEdhrSuccess: receipt => published.push(receipt) }),
    createFormalActionGuard: guardModule.exports.createFormalActionGuard,
    createSecureUuid: () => `uuid-${calls.length}`,
    getCurrentTeamLeaderReportAllocation: async (id, leaderType) => {
      calls.push(['read', id, leaderType])
      return options.read ? options.read(id) : { eventId: id, version: 3, lines: [{ activeOrderId: '9007199254741101', allocatedQuantity: '4', editable: true }] }
    },
    confirmTeamLeaderReportAllocation: async payload => { calls.push(['confirm', payload]); return options.confirm?.(payload) },
    reviewTeamLeaderSubmission: async (payload, requestOptions) => { calls.push(['review', payload, requestOptions]); return options.review?.(payload) }
  }
  const code = ts.transpileModule(setup + '\nreturn { submit, pendingRows, signaturePassword, submitting, allClearanceConfirmed }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const state = new Function(...Object.keys(dependencies), code)(...Object.values(dependencies))
  props.modelValue = true
  state.signaturePassword.value = ' signed-credential '
  return { ...state, props, route, session, calls, successes, errors, events, published,
    dispose: () => { lifecycle.forEach(fn => fn()); stops.forEach(fn => fn()) } }
}

test('PQC batch sends exact identities and displayed review context through signed commands, then refreshes', async () => {
  const h = harness()
  const original = JSON.stringify(h.props.rows)
  await h.submit()
  assert.deepEqual(h.calls.map(call => call[0]), ['review', 'review'])
  assert.deepEqual(h.calls.map(call => call[1].eventId), ['9007199254741001', '9007199254741002'])
  assert.deepEqual(h.calls[0][1].expectedReviews, h.props.rows[0].expectedReviews)
  assert.equal(h.calls[0][1].leaderType, 'PQC')
  assert.equal(h.calls[0][1].reviewStatus, 'APPROVED')
  assert.equal(h.calls[0][1].signaturePassword, 'signed-credential')
  assert.deepEqual(h.calls[0][2], { ignoreErrorMessage: true })
  assert.equal(h.published.length, 2)
  assert.equal(h.events.filter(([name]) => name === 'approved').length, 1)
  assert.deepEqual(h.successes, ['已批准 2 条报工'])
  assert.equal(h.pendingRows.value.length, 0)
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.submitting.value, false)
  assert.equal(h.props.modelValue, false)
  assert.equal(JSON.stringify(h.props.rows), original)
  h.dispose()
})

test('invalid context anywhere in the selection blocks all approvals before the first write', async () => {
  for (const field of ['payloadHash', 'revisionId', 'reviewId', 'reviewRound']) {
    const rows = [row(1), row(2)]
    delete rows[1].expectedReviews[0][field]
    const h = harness({ rows })
    await h.submit()
    assert.deepEqual(h.calls, [])
    assert.equal(h.published.length, 0)
    assert.equal(h.successes.length, 0)
    assert.match(h.errors[0], /缺少复核上下文/)
    assert.equal(h.signaturePassword.value, '')
    h.dispose()
  }
})

test('a frozen order stops the remaining commands and keeps the exact partial outcome without internal IDs', async () => {
  for (const failAt of [1, 2]) {
    let count = 0
    const h = harness({ rows: [row(1), row(2), row(3)], review: async () => {
      if (++count === failAt) throw Object.assign(new Error('internal review ID 777777'), { code: '1040750474' })
    } })
    await h.submit()
    assert.equal(h.calls.length, failAt)
    assert.equal(h.published.length, failAt - 1)
    assert.deepEqual(h.pendingRows.value.map(item => item.id), failAt === 1 ? [1, 2, 3] : [2, 3])
    assert.deepEqual(h.errors, [failAt === 1 ? '该活跃订单正在不合格评审中' : '已批准 1 条，其余未批准：该活跃订单正在不合格评审中'])
    assert.equal(h.successes.length, 0)
    assert.equal(h.props.modelValue, true)
    assert.equal(h.events.filter(([name]) => name === 'approved').length, failAt - 1)
    assert.equal(h.signaturePassword.value, '')
    assert.equal(h.submitting.value, false)
    h.dispose()
  }
})

test('ordinary refusal remains visible and never publishes a successful approval', async () => {
  const h = harness({ review: async () => { throw new Error('复核轮次已变化，请刷新') } })
  await h.submit()
  assert.match(h.errors[0], /已批准 0 条，其余未批准：复核轮次已变化/)
  assert.equal(h.calls.length, 1)
  assert.equal(h.published.length, 0)
  assert.equal(h.successes.length, 0)
  assert.equal(h.pendingRows.value.length, 2)
  h.dispose()
})

test('production batch validates all allocation versions before sending signed confirmations', async () => {
  const h = harness({ leaderType: 'PRODUCTION' })
  await h.submit()
  assert.deepEqual(h.calls.map(call => call[0]), ['read', 'read', 'confirm', 'confirm'])
  const payload = h.calls[2][1]
  assert.equal(payload.eventId, '9007199254741001')
  assert.equal(payload.expectedVersion, 3)
  assert.equal(payload.expectedReview.reviewId, 'review-9007199254741001')
  assert.equal(payload.signaturePassword, 'signed-credential')
  assert.deepEqual(payload.allocations, [{ activeOrderId: '9007199254741101', allocatedQuantity: '4' }])
  assert.notEqual(payload.idempotencyKey, h.calls[3][1].idempotencyKey)
  assert.equal(h.successes.length, 1)
  h.dispose()
})

test('stale or empty production allocation blocks the whole selection before any confirmation', async () => {
  for (const invalid of [{ version: 4 }, { lines: [] }, { lines: [{ editable: false, allocatedQuantity: 5 }] }]) {
    const h = harness({ leaderType: 'PRODUCTION', rows: [row(1), row(2)], read: async id => ({
      eventId: id, version: 3, lines: [{ activeOrderId: 8, editable: true, allocatedQuantity: 5 }], ...(id === 2 ? invalid : {})
    }) })
    await h.submit()
    assert.deepEqual(h.calls.map(call => call[0]), ['read', 'read'])
    assert.equal(h.successes.length, 0)
    assert.equal(h.published.length, 0)
    assert.equal(h.errors.length, 1)
    h.dispose()
  }
})

test('missing signature, unconfirmed clearance and an empty selection cannot approve', async () => {
  const h = harness({ leaderType: 'PRODUCTION' })
  h.signaturePassword.value = ' '
  await h.submit()
  h.signaturePassword.value = 'credential'
  h.pendingRows.value[0].clearanceConfirmed = false
  await h.submit()
  assert.match(h.errors[0], /每条生产报工均已清场/)
  h.pendingRows.value = []
  await h.submit()
  assert.equal(h.calls.length, 0)
  assert.equal(h.successes.length, 0)
  h.dispose()
})

test('a repeated click while the first signed command is pending does not duplicate approvals', async () => {
  const pending = deferred()
  const h = harness({ review: () => pending.promise })
  const first = h.submit()
  await h.submit()
  assert.equal(h.calls.length, 1)
  assert.equal(h.submitting.value, true)
  pending.resolve()
  await first
  assert.equal(h.calls.length, 2)
  assert.equal(h.successes.length, 1)
  h.dispose()
})

test('route, session, leader type or unmount invalidates the batch before its next command', async () => {
  for (const change of [h => { h.route.fullPath = '/elsewhere' }, h => { h.session.key = 'tenant2:user2' },
    h => { h.props.leaderType = 'PRODUCTION' }, h => h.dispose()]) {
    const pending = deferred()
    const h = harness({ review: () => pending.promise })
    const first = h.submit()
    change(h)
    assert.equal(h.signaturePassword.value, '')
    pending.resolve()
    await first
    assert.equal(h.calls.length, 1)
    assert.equal(h.successes.length, 0)
    assert.equal(h.errors.length, 0)
    assert.equal(h.events.filter(([name]) => name === 'approved').length, 0)
    assert.equal(h.submitting.value, false)
    h.dispose()
  }
})
