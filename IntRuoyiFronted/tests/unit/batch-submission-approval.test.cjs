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
  let uuidSequence = 0
  const props = vue.reactive({ modelValue: false, allPqcRanges: options.allPqcRanges === true,
    rows: options.rows || [row('9007199254741001'), row('9007199254741002')],
    leaderType: options.leaderType || 'PQC', reviewStatus: options.reviewStatus || 'APPROVED' })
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
    createSecureUuid: () => `uuid-${uuidSequence++}`,
    approveTeamLeaderProductionReport: async payload => { calls.push(['approve', payload]); return options.approve?.(payload) },
    reviewTeamLeaderSubmission: async (payload, requestOptions) => { calls.push(['review', payload, requestOptions]); return options.review?.(payload) }
  }
  const code = ts.transpileModule(setup + '\nreturn { submit, pendingRows, reviewRemark, signaturePassword, submitting, allClearanceConfirmed }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const state = new Function(...Object.keys(dependencies), code)(...Object.values(dependencies))
  props.modelValue = true
  state.signaturePassword.value = ' signed-credential '
  return { ...state, props, route, session, calls, successes, errors, events, published,
    dispose: () => { lifecycle.forEach(fn => fn()); stops.forEach(fn => fn()) } }
}

test('single approval distinguishes PQC from production and never calls a rejection approved', async () => {
  const page = fs.readFileSync(path.resolve(path.dirname(filename), '../TeamLeaderWorkbenchPage.vue'), 'utf8')
  const script = parse(page).descriptor.scriptSetup.content
  const source = ts.createSourceFile('leader.ts', script, ts.ScriptTarget.Latest, true)
  const submit = source.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(source) === 'submitReview'))
  const code = ts.transpileModule(submit.getText(source) + '\nreturn submitReview', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  for (const [leaderType, mode, status, message] of [
    ['PQC', 'REVIEW', 'APPROVED', '已批准 1 条检验记录'],
    ['PQC', 'REVIEW', 'REJECTED', '复核已提交'],
    ['PRODUCTION', 'APPROVAL', 'APPROVED', '生产报工已批准']
  ]) {
    const successes = [], calls = []
    const deps = {
      requireWritableHandoff: () => true, leaderReviewGuard: { capture: () => () => true },
      reviewDialogMode: vue.ref(mode), reviewSubmitting: vue.ref(false), reviewVisible: vue.ref(true),
      reviewForm: { reviewStatus: status, reviewRemark: '复核说明', clearanceConfirmed: true },
      reviewEvent: vue.ref(row(1)), requirePositiveNumber: id => id,
      isProductionLeader: vue.ref(leaderType === 'PRODUCTION'), resolveCurrentLeaderType: () => leaderType,
      approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() {} },
      buildReviewSignaturePayload: () => ({ signaturePassword: 'signed-credential' }),
      requireProductionDisplayedReview: () => row(1).expectedReviews[0],
      getOrCreateProductionReportApproveIdempotencyKey: () => 'uuid',
      approveTeamLeaderProductionReport: () => calls.push('PRODUCTION'),
      reviewTeamLeaderSubmission: payload => calls.push(payload.leaderType),
      getSubmissionList() {}, loadActiveOrders() {}, resolveErrorMessage: error => error.message,
      ElMessage: { success: text => successes.push(text), error: assert.fail }
    }
    const submitReview = new Function(...Object.keys(deps), code)(...Object.values(deps))
    await submitReview()
    assert.deepEqual(calls, [leaderType])
    assert.deepEqual(successes, [message])
  }
})

test('PQC counts approved submissions, not the inspection members inside each submission', async () => {
  for (const count of [1, 20, 65]) {
    const rows = Array.from({ length: count }, (_, i) => row(i + 1))
    rows[0].expectedReviews.push(...row(count + 1).expectedReviews)
    const h = harness({ rows })
    await h.submit()
    assert.deepEqual(h.successes, [`已批准 ${count} 条检验记录`])
    h.dispose()
  }
})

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
  assert.deepEqual(h.successes, ['已批准 2 条检验记录'])
  assert.equal(h.pendingRows.value.length, 0)
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.submitting.value, false)
  assert.equal(h.props.modelValue, false)
  assert.equal(JSON.stringify(h.props.rows), original)
  h.dispose()
})

const approvedReport = id => ({
  ...row(id), submissionReviewStatus: 'APPROVED',
  expectedReviews: [{ ...row(id).expectedReviews[0], reviewStatus: 'APPROVED', reviewId: 100 + id }]
})
const withdrawal = options => harness({
  leaderType: 'PRODUCTION', reviewStatus: 'WITHDRAWAL', rows: [1, 2].map(approvedReport),
  review: async payload => payload.eventId + 200, ...options
})

test('批量撤回共用原因和一次输入的签名，逐条绑定原批准版本，不调用批准或普通误报处理', async () => {
  const h = withdrawal()
  h.reviewRemark.value = '  '
  await h.submit()
  h.reviewRemark.value = '  复核后请修改数量  '
  h.signaturePassword.value = ''
  await h.submit()
  assert.deepEqual(h.calls, [])
  h.signaturePassword.value = 'credential'
  h.pendingRows.value[0].clearanceConfirmed = false
  await Promise.all([h.submit(), h.submit()])
  assert.deepEqual(h.calls, h.props.rows.map(item => ['review', {
    eventId: item.id, leaderType: 'PRODUCTION', reviewStatus: 'REJECTED',
    reviewRemark: '复核后请修改数量', expectedReview: item.expectedReviews[0], signaturePassword: 'credential'
  }, { ignoreErrorMessage: true }]))
  assert.deepEqual(h.events.map(([name]) => name), ['withdrawn', 'update:modelValue'])
  assert.deepEqual(h.published.map(item => item.id), [1, 2])
  assert.deepEqual(h.successes, ['已撤回 2 条报工'])
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.reviewRemark.value, '')
  h.dispose()
})

test('批量撤回在首次提交前拦截错选角色或任一条失效的原批准', async () => {
  for (const change of [{ reviewId: 0 }, { reviewStatus: 'REJECTED' }, { eventId: 9 }, { allocationVersion: null }]) {
    const h = withdrawal()
    Object.assign(h.pendingRows.value[1].expectedReviews[0], change)
    h.reviewRemark.value = '请改正'
    await h.submit()
    assert.deepEqual(h.calls, [])
    assert.equal(h.errors.length, 1)
    h.dispose()
  }
  const h = withdrawal({ leaderType: 'PQC' })
  h.reviewRemark.value = '请改正'
  await h.submit()
  assert.deepEqual(h.calls, [])
  assert.match(h.errors[0], /仅支持批量撤回生产报工/)
  h.dispose()
})

test('撤回部分失败后停止，保留原因并要求重新签名，只处理剩余记录', async () => {
  let attempt = 0
  const h = withdrawal({ rows: [1, 2, 3].map(approvedReport), review: async () => ++attempt === 2 ? null : 123 })
  h.reviewRemark.value = '请改正'
  await h.submit()
  assert.match(h.errors[0], /已撤回 1 条.*未确认撤回结果/)
  assert.deepEqual(h.pendingRows.value.map(item => item.id), [2, 3])
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.reviewRemark.value, '请改正')
  assert.deepEqual(h.events.map(([name]) => name), ['withdrawn'])
  h.signaturePassword.value = 'second-credential'
  await h.submit()
  assert.deepEqual(h.calls.map(([, payload]) => payload.eventId), [1, 2, 2, 3])
  assert.deepEqual(h.published.map(item => item.id), [1, 2, 3])
  assert.equal(h.props.modelValue, false)
  h.dispose()
})

test('PQC batch rejection signs each selected record with the same reason and its own group context', async () => {
  const rows = [row(1), row(2)]
  rows[0].expectedReviews.push(...row(3).expectedReviews)
  const h = harness({ rows, reviewStatus: 'REJECTED' })
  h.reviewRemark.value = '  请补充检验结果  '
  await h.submit()
  assert.deepEqual(h.calls, rows.map(item => ['review', {
    eventId: item.id, leaderType: 'PQC', reviewStatus: 'REJECTED', reviewRemark: '请补充检验结果',
    expectedReviews: item.expectedReviews, signaturePassword: 'signed-credential'
  }, { ignoreErrorMessage: true }]))
  assert.deepEqual(h.published.map(receipt => receipt.id), [1, 2])
  assert.deepEqual(h.events.map(([name]) => name), ['rejected', 'update:modelValue'])
  assert.deepEqual(h.successes, ['已驳回 2 条检验记录'])
  assert.equal(h.props.modelValue, false)
  assert.equal(h.reviewRemark.value, '')
  assert.equal(h.signaturePassword.value, '')
  h.dispose()
})

test('batch rejection requires a reason and signature, and cannot approve production reports', async () => {
  const h = harness({ reviewStatus: 'REJECTED' })
  h.reviewRemark.value = '  '
  await h.submit()
  h.reviewRemark.value = '请补充检验结果'
  h.signaturePassword.value = ''
  await h.submit()
  assert.deepEqual(h.calls, [])
  assert.equal(h.props.modelValue, true)
  h.props.modelValue = false
  h.props.reviewStatus = 'APPROVED'
  h.props.modelValue = true
  h.signaturePassword.value = 'credential'
  await h.submit()
  assert.equal(h.calls[0][1].reviewStatus, 'APPROVED')
  assert.equal(h.calls[0][1].reviewRemark, undefined)
  h.dispose()

  const production = harness({ leaderType: 'PRODUCTION', reviewStatus: 'REJECTED' })
  production.reviewRemark.value = '请补充检验结果'
  await production.submit()
  assert.deepEqual(production.calls, [])
  assert.match(production.errors[0], /仅支持批量驳回 PQC/)
  production.dispose()
})

test('a failed rejection stops the batch; re-signing retries only the remaining records', async () => {
  let failed = false
  const h = harness({ rows: [row(1), row(2), row(3)], reviewStatus: 'REJECTED', review: async payload => {
    if (payload.eventId === 2 && !failed) {
      failed = true
      throw new Error('签名验证失败')
    }
  } })
  h.reviewRemark.value = '请补充检验结果'
  await h.submit()
  assert.deepEqual(h.errors, ['已驳回 1 条，其余未驳回：签名验证失败'])
  assert.deepEqual(h.pendingRows.value.map(item => item.id), [2, 3])
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.reviewRemark.value, '请补充检验结果')
  assert.equal(h.props.modelValue, true)
  assert.deepEqual(h.events.map(([name]) => name), ['rejected'])
  h.signaturePassword.value = 'new-credential'
  await h.submit()
  assert.deepEqual(h.calls.map(([, payload]) => payload.eventId), [1, 2, 2, 3])
  assert.deepEqual(h.published.map(receipt => receipt.id), [1, 2, 3])
  assert.equal(h.props.modelValue, false)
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
    assert.match(h.errors[0], /检验记录缺少复核上下文/)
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

test('PQC retry counts only submissions approved on the new signature', async () => {
  let attempt = 0
  const h = harness({ rows: [row(1), row(2), row(3)], review: () => {
    if (++attempt === 2) throw new Error('签名验证失败')
  } })
  await h.submit()
  assert.deepEqual(h.errors, ['已批准 1 条，其余未批准：签名验证失败'])
  assert.deepEqual(h.successes, [])
  h.signaturePassword.value = 'new-credential'
  await h.submit()
  assert.deepEqual(h.successes, ['已批准 2 条检验记录'])
  assert.deepEqual(h.published.map(receipt => receipt.id), [1, 2, 3])
  h.dispose()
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

test('production batch validates all displayed contexts before approving the submitted orders', async () => {
  const h = harness({ leaderType: 'PRODUCTION' })
  await h.submit()
  assert.deepEqual(h.calls.map(call => call[0]), ['approve', 'approve'])
  const payload = h.calls[0][1]
  assert.equal(payload.eventId, '9007199254741001')
  assert.equal(payload.expectedVersion, 3)
  assert.equal(payload.expectedReview.reviewId, 'review-9007199254741001')
  assert.equal(payload.leaderType, 'PRODUCTION')
  assert.equal(payload.signaturePassword, 'signed-credential')
  assert.equal(Object.hasOwn(payload, 'allocations'), false)
  assert.notEqual(payload.idempotencyKey, h.calls[1][1].idempotencyKey)
  assert.deepEqual(h.successes, ['已批准 2 条报工'])
  h.dispose()
})

test('a missing displayed production version blocks the whole selection before any approval', async () => {
  const rows = [row(1), row(2)]
  rows[1].expectedReviews[0].allocationVersion = undefined
  const h = harness({ leaderType: 'PRODUCTION', rows })
    await h.submit()
  assert.deepEqual(h.calls, [])
  assert.equal(h.successes.length, 0)
  assert.equal(h.published.length, 0)
  assert.equal(h.errors.length, 1)
  h.dispose()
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

test('PQC all ranges can approve or reject selected submissions across orders and ranges', async () => {
  const rows = [
    { ...row(1), activeOrderId: 1, batchRangeName: '前段' },
    { ...row(2), activeOrderId: 1, batchRangeName: '后段' },
    { ...row(3), activeOrderId: 2, batchRangeName: '前段' },
    { ...row(4), activeOrderId: 3 }
  ]
  for (const reviewStatus of ['APPROVED', 'REJECTED']) {
    const h = harness({ rows, reviewStatus, allPqcRanges: true })
    if (reviewStatus === 'REJECTED') h.reviewRemark.value = '重新检验'
    await h.submit()
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.calls.map(([, payload]) => payload.eventId), [1, 2, 3, 4])
    assert.ok(h.calls.every(([, payload]) => payload.reviewStatus === reviewStatus))
    assert.deepEqual(h.calls.map(([, payload]) => payload.expectedReviews), rows.map(item => item.expectedReviews))
    h.dispose()
  }
})

test('PQC specific range rejects cross-range and cross-order approvals before the first signed command', async () => {
  for (const second of [{ activeOrderId: 1, batchRangeName: '后段' }, { activeOrderId: 2, batchRangeName: '前段' }]) {
    const h = harness({ rows: [{ ...row(1), activeOrderId: 1, batchRangeName: '前段' }, { ...row(2), ...second }] })
    await h.submit()
    assert.equal(h.calls.length, 0)
    assert.match(h.errors[0], /同一订单和检验范围/)
    h.dispose()
  }
  const h = harness({ rows: [1, 2].map(id => ({ ...row(id), activeOrderId: 1, batchRangeName: '前段' })) })
  await h.submit()
  assert.deepEqual(h.calls.map(call => call[1].eventId), [1, 2])
  h.dispose()
})
