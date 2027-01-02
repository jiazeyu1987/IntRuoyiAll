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
const row = id => ({ id, activeOrderId: 88, workOrderId: 99, actualEmployeeUserName: '检验员', workOrderCode: `WO-${id}`, processName: '包装',
  expectedReviews: [{ eventId: id, revisionId: `rev-${id}`, reviewId: `review-${id}`, reviewRound: 2,
    payloadHash: `hash-${id}`, reviewStatus: 'PENDING', allocationVersion: 3 }] })
const pqcDetail = submission => ({
  ...submission,
  pqcOrderContext: { processes: [] },
  pqcProcessSubmissions: submission.expectedReviews.map(({ eventId }) => ({
    id: eventId, qaProcessId: 10, qaProcessName: submission.processName,
    originalPayloadJson: JSON.stringify({ pqcItemDetails: [{ itemCode: 'A', itemName: '外观', sampleValues: ['合格'] }] })
  }))
})
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
function loadModule(file, deps = {}) {
  const js = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
  }).outputText
  const exports = {}
  new Function('require', 'exports', js)(name => deps[name], exports)
  return exports
}
const { submissionReviewProblem } = loadModule(path.join(path.dirname(filename), 'submissionReviewProblem.ts'))
const { internalReviewProblem } = loadModule(path.join(path.dirname(filename), 'internalReview.ts'))
const internalItem = {
  eventId: 44, feedbackId: 45, name: '杠杆架装配', sequence: 1, lastStep: false, signerName: '李明',
  outputQuantity: 1020, lossQuantity: 2, lossDetails: [{ reasonName: '外观损伤', quantity: 2 }],
  inputLosses: [{ materialId: 1, materialCode: 'A-1', materialName: '杠杆架', unitName: '支', quantity: 1 }],
  inputLossReasons: [{ reasonName: '划伤' }], signatureId: '9007199254741032', signedAt: '2027-01-02 15:54:44'
}
const { buildPqcReviewItems, pqcReviewContextKey } = loadModule(path.join(path.dirname(filename), 'pqcInspectionReview.ts'), {
  '@/utils/exactIntegerJson': loadModule('src/utils/exactIntegerJson.ts')
})
const rejected = code => Object.assign(new Error('eventId=777777, signaturePassword=private'), { code })
const teamApi = post => loadModule('src/api/mes/pro/processpool/teamLeader.ts', {
  '@/utils/exactJavaLong': loadModule('src/utils/exactJavaLong.ts'),
  '@/config/axios': { post }
})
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
    submissionReviewProblem, internalReviewProblem, buildPqcReviewItems, pqcReviewContextKey,
    computed: vue.computed, ref: vue.ref, watch: (...args) => { const stop = vue.watch(...args); stops.push(stop) },
    defineProps: () => props, defineEmits: () => emit, useRoute: () => route,
    onBeforeUnmount: callback => lifecycle.push(callback), onDeactivated: callback => lifecycle.push(callback),
    ElMessage: { success: message => successes.push(message), error: message => errors.push(message) },
    useApprovalCenterInvalidationStore: () => ({ syncSession: () => session,
      captureHandoffSourceSuccess: (type, id) => ({ type, id, session: session.key }),
      publishEdhrSuccess: receipt => { published.push(receipt); options.onPublish?.() } }),
    createFormalActionGuard: guardModule.exports.createFormalActionGuard,
    createSignature: () => ({ capture: () => ({ ...(options.signatureFields || {}) }) }),
    createSecureUuid: () => `uuid-${uuidSequence++}`,
    ...teamApi(({ url, data, ignoreErrorMessage }) => {
      if (url.endsWith('/submission/approve')) {
        calls.push(['approve', data, { ignoreErrorMessage }])
        return options.approve ? options.approve(data) : true
      }
      assert.ok(url.endsWith('/submission/review'))
      calls.push(['review', data, { ignoreErrorMessage }])
      return options.review ? options.review(data) : 357
    }),
    getTeamLeaderPqcProcessDetail: async id => options.detail ? options.detail(id) : pqcDetail(props.rows.find(row => String(row.id) === String(id)))
  }
  const code = ts.transpileModule(setup + '\nreturn { submit, pendingRows, reviewRemark, signaturePassword, submitting, allClearanceConfirmed, problem, blocked, allPqcReviewed, pqcDetailsError }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const state = new Function(...Object.keys(dependencies), code)(...Object.values(dependencies))
  props.modelValue = true
  state.signaturePassword.value = 'signed-credential'
  const ready = async () => { await Promise.resolve(); await Promise.resolve(); await vue.nextTick() }
  return { ...state, ready, submitDirect: state.submit, submit: async () => {
    await ready()
    return state.submit()
  }, props, route, session, calls, successes, errors, events, published,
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
    ['PQC', 'REVIEW', 'APPROVED', '检验记录已批准'],
    ['PQC', 'REVIEW', 'REJECTED', '复核已提交'],
    ['PRODUCTION', 'APPROVAL', 'APPROVED', '生产报工已批准']
  ]) {
    const successes = [], calls = []
    const deps = {
      submissionReviewProblem,
      activeLeaderTab: vue.ref(leaderType), reviewBlocked: vue.ref(false),
      detail: vue.ref(), pqcDetailFullyReviewed: vue.ref(false), activePqcModuleTab: vue.ref('detail'),
      submissionDetailReadGeneration: 0, backToPqcManagement() {}, displayedSubmissionFailures: new Set(),
      requireWritableHandoff: () => true, leaderReviewGuard: { capture: () => () => true },
      reviewDialogMode: vue.ref(mode), reviewSubmitting: vue.ref(false), reviewVisible: vue.ref(true),
      reviewForm: { reviewStatus: status, reviewRemark: '复核说明', clearanceConfirmed: true },
      reviewEvent: vue.ref(row(1)), requirePositiveNumber: id => id,
      isProductionLeader: vue.ref(leaderType === 'PRODUCTION'), resolveCurrentLeaderType: () => leaderType,
      approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() {} },
      buildReviewSignaturePayload: () => ({ signaturePassword: 'signed-credential' }),
      requireProductionDisplayedReview: () => row(1).expectedReviews[0],
      getOrCreateProductionReportApproveIdempotencyKey: () => 'uuid',
      ...teamApi(({ data, ignoreErrorMessage }) => {
        assert.equal(ignoreErrorMessage, true)
        calls.push(data.leaderType)
        return mode === 'APPROVAL' ? true : 356
      }),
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

test('撤回回执不明时准确区分已确认、当前未知与后续未发送，禁止原弹窗再次签署', async () => {
  for (const [failAt, failure, reason] of [
    [1, rejected(500), /系统处理时发生异常/],
    [2, Object.assign(rejected('ERR_BAD_RESPONSE'), { response: { status: 500 } }), /系统处理时发生异常/],
    [2, null, /未收到有效的处理结果/],
    [3, rejected('ERR_NETWORK'), /网络连接中断/],
    [1, rejected('ECONNABORTED'), /超时/]
  ]) {
    const h = withdrawal({ rows: [1, 2, 3].map(approvedReport), review: async ({ eventId }) => {
      if (eventId !== failAt) return 123
      if (failure) throw failure
      return null
    } })
    h.reviewRemark.value = '请改正'
    await h.submit()
    const { message, blocked } = h.problem.value
    assert.ok(message.includes(`已确认撤回 ${failAt - 1} 条。本次第 ${failAt} 条报工（下表首行）的撤回结果未确认。后续 ${3 - failAt} 条未发送。`))
    assert.match(message, reason)
    assert.match(message, /请勿重复提交.*刷新后核对“报工历史”/)
    assert.doesNotMatch(message, /其余未撤回|777777|eventId|private|回执编号|重新签名/)
    assert.equal(blocked, true)
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.successes, [])
    assert.deepEqual(h.pendingRows.value.map(item => item.id), [1, 2, 3].slice(failAt - 1))
    assert.equal(h.signaturePassword.value, '')
    assert.equal(h.reviewRemark.value, '请改正')
    assert.equal(h.published.length, failAt - 1)
    assert.deepEqual(h.events.map(([name]) => name), failAt === 1 ? [] : ['withdrawn'])
    h.signaturePassword.value = 'second-credential'
    assert.equal(h.blocked.value, true)
    await h.submit()
    assert.equal(h.calls.length, failAt)
    assert.equal(h.props.modelValue, true)
    h.props.modelValue = false
    assert.equal(h.problem.value, undefined)
    h.dispose()
  }
})

test('撤回签名被明确拒绝后，保留原因并允许重新签名，只处理剩余记录', async () => {
  let attempt = 0
  const h = withdrawal({ rows: [1, 2, 3].map(approvedReport), review: async () => {
    if (++attempt === 2) throw rejected(1002003033)
    return 123
  } })
  h.reviewRemark.value = '请改正'
  await h.submit()
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /已确认撤回 1 条.*第 2 条报工.*未能撤回.*后续 1 条未发送.*签名验证失败.*重新输入/)
  assert.doesNotMatch(h.problem.value.message, /777777|private/)
  assert.equal(h.problem.value.blocked, false)
  assert.deepEqual(h.pendingRows.value.map(item => item.id), [2, 3])
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.reviewRemark.value, '请改正')
  assert.deepEqual(h.events.map(([name]) => name), ['withdrawn'])
  h.signaturePassword.value = 'second-credential'
  assert.equal(h.blocked.value, false)
  await h.submit()
  assert.deepEqual(h.calls.map(([, payload]) => payload.eventId), [1, 2, 2, 3])
  assert.deepEqual(h.published.map(item => item.id), [1, 2, 3])
  assert.equal(h.problem.value, undefined)
  assert.equal(h.props.modelValue, false)
  h.dispose()
})

test('检验批准和驳回都不重试未知结果，也不把无错误码的原文误判为签名拒绝', async () => {
  for (const reviewStatus of ['APPROVED', 'REJECTED']) {
    const h = harness({ reviewStatus, review: async () => { throw new Error('签名验证失败') } })
    h.reviewRemark.value = '请补充检验结果'
    await h.submit()
    assert.match(h.problem.value.message, reviewStatus === 'APPROVED'
      ? /检验记录.*批准结果未确认.*历史表单/
      : /检验记录.*驳回结果未确认.*PQC管理/)
    assert.equal(h.problem.value.blocked, true)
    h.signaturePassword.value = 'new-credential'
    await h.submit()
    assert.equal(h.calls.length, 1)
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.published, [])
    h.dispose()
  }
})

test('收到回执后页面更新失败，保留确认数，不重复提交已确认的报工', async () => {
  const h = withdrawal({ onPublish: () => { throw rejected(500) } })
  h.reviewRemark.value = '请改正'
  await h.submit()
  assert.deepEqual(h.errors, ['已确认撤回 1 条，列表更新失败。请刷新核对，勿重复提交。'])
  assert.equal(h.problem.value, undefined)
  assert.deepEqual(h.pendingRows.value.map(item => item.id), [2])
  assert.equal(h.calls.length, 1)
  assert.deepEqual(h.events.map(([name]) => name), ['withdrawn'])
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
      throw rejected(1040750207)
    }
    return 358
  } })
  h.reviewRemark.value = '请补充检验结果'
  await h.submit()
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /已确认驳回 1 条.*未能驳回.*签名验证失败/)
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
    assert.match(h.errors[0], /检验记录缺少复核信息/)
    assert.equal(h.signaturePassword.value, '')
    h.dispose()
  }
})

test('a frozen order stops the remaining commands and keeps the exact partial outcome without internal IDs', async () => {
  for (const failAt of [1, 2]) {
    let count = 0
    const h = harness({ rows: [row(1), row(2), row(3)], review: async () => {
      if (++count === failAt) throw Object.assign(new Error('internal review ID 777777'), { code: '1040750474' })
      return 359
    } })
    await h.submit()
    assert.equal(h.calls.length, failAt)
    assert.equal(h.published.length, failAt - 1)
    assert.deepEqual(h.pendingRows.value.map(item => item.id), failAt === 1 ? [1, 2, 3] : [2, 3])
    assert.deepEqual(h.errors, [])
    assert.ok(h.problem.value.message.startsWith(`已确认批准 ${failAt - 1} 条。`))
    assert.match(h.problem.value.message, /未能批准.*正在不合格评审中/)
    assert.doesNotMatch(h.problem.value.message, /777777|review ID/)
    assert.equal(h.problem.value.blocked, true)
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
    if (++attempt === 2) throw rejected(1002003033)
    return 360
  } })
  await h.submit()
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /已确认批准 1 条.*未能批准.*签名验证失败/)
  assert.deepEqual(h.successes, [])
  h.signaturePassword.value = 'new-credential'
  await h.submit()
  assert.deepEqual(h.successes, ['已批准 2 条检验记录'])
  assert.deepEqual(h.published.map(receipt => receipt.id), [1, 2, 3])
  h.dispose()
})

test('ordinary refusal remains visible and never publishes a successful approval', async () => {
  const h = harness({ review: async () => { throw rejected(1040760416) } })
  await h.submit()
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /已确认批准 0 条.*未能批准.*复核内容不完整或已变化/)
  assert.equal(h.calls.length, 1)
  assert.equal(h.published.length, 0)
  assert.equal(h.successes.length, 0)
  assert.equal(h.pendingRows.value.length, 2)
  h.dispose()
})

test('历史复核签名信息缺失时不能判定为密码错误，也不能原窗重签', async () => {
  const h = withdrawal({ review: () => { throw rejected(1040760330) } })
  h.reviewRemark.value = '请改正'
  await h.submit()
  assert.match(h.problem.value.message, /未能撤回.*签名信息不完整.*核对原复核记录和签名/)
  assert.doesNotMatch(h.problem.value.message, /777777|private|重新输入/)
  assert.equal(h.problem.value.blocked, true)
  h.signaturePassword.value = 'new-credential'
  await h.submit()
  assert.equal(h.calls.length, 1)
  assert.deepEqual(h.published, [])
  h.dispose()
})

test('生产批准明确拒绝签名核验时，不误导重新签名核对原请求', async () => {
  const h = harness({ leaderType: 'PRODUCTION', approve: () => { throw rejected(1047000001) } })
  await h.submit()
  assert.match(h.problem.value.message, /第 1 条报工.*未能批准.*签名信息未通过核验.*联系管理员/)
  assert.doesNotMatch(h.problem.value.message, /777777|private|核对原请求/)
  assert.equal(h.problem.value.blocked, true)
  assert.equal(h.calls.length, 1)
  assert.deepEqual(h.published, [])
  assert.deepEqual(h.errors, [])
  h.dispose()
})

test('production batch validates all displayed contexts before approving the submitted orders', async () => {
  const h = harness({ leaderType: 'PRODUCTION' })
  await h.submit()
  assert.deepEqual(h.calls.map(call => call[0]), ['approve', 'approve'])
  assert.ok(h.calls.every(call => call[2].ignoreErrorMessage === true))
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

test('签名前按末道报工展示内部人员、实际产量、成品与配件损耗、原因及本人签名', async () => {
  const { compileScript } = require('vue/compiler-sfc')
  const { renderToString } = require('vue/server-renderer')
  const file = path.resolve(path.dirname(filename), 'InternalReviewItems.vue')
  const { descriptor } = parse(fs.readFileSync(file, 'utf8'), { filename: file })
  const script = compileScript(descriptor, { id: 'internal-review', inlineTemplate: true })
  const code = ts.transpileModule(script.content, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const exports = {}
  const deps = { vue, '@/utils/formatTime': loadModule('src/utils/formatTime.ts', { dayjs: require('dayjs') }) }
  new Function('require', 'exports', code)(name => deps[name], exports)
  const render = rows => renderToString(vue.createSSRApp(exports.default, { rows }))
  const html = await render([row(1), { ...row(2), internalReviewItems: [internalItem] }])
  for (const value of ['WO-2', '杠杆架装配', '李明', '1020', '成品损耗 2', '外观损伤', 'A-1', '1 支',
    '划伤', '9007199254741032', '2027-01-02 15:54:44']) assert.ok(html.includes(value), value)
  assert.doesNotMatch(html, /WO-1/)
  assert.doesNotMatch(await render([row(1)]), /内部报工/)
})

test('复核摘要和非末道明细须成对存在，末行异常也阻止整批第一笔写入', async () => {
  for (const [hash, items] of [['digest', undefined], ['digest', []], [undefined, [internalItem]],
    ['  ', [internalItem]], ['digest', [{ ...internalItem, lastStep: true }]],
    ['digest', [{ ...internalItem, signatureId: null }]]]) {
    const bad = row(2)
    bad.expectedReviews[0].internalReviewHash = hash
    bad.internalReviewItems = items
    const h = harness({ leaderType: 'PRODUCTION', rows: [row(1), bad] })
    assert.equal(h.blocked.value, true)
    await h.submitDirect()
    assert.deepEqual(h.calls, [])
    h.dispose()
  }
})

test('单条生产批准只打开完整的内部签名范围，打开后不随列表变更，无内部工序仍可签署', () => {
  const page = fs.readFileSync(path.resolve(path.dirname(filename), '../TeamLeaderWorkbenchPage.vue'), 'utf8')
  const source = ts.createSourceFile('leader.ts', parse(page).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const names = ['openProductionApproval', 'requireProductionDisplayedReview', 'resetReviewReportState', 'resetLeaderReviewContext']
  const declarations = source.statements.filter(s => ts.isVariableStatement(s) &&
    names.includes(s.declarationList.declarations[0].name.getText(source)))
  const code = ts.transpileModule(declarations.map(s => s.getText(source)).join('\n') + '\nreturn openProductionApproval', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const errors = []
  const deps = {
    internalReviewProblem, reviewSubmitting: vue.ref(false), reviewVisible: vue.ref(false),
    reviewForm: {}, reviewEvent: vue.ref(), reviewDialogMode: vue.ref(), productionReportApproveIdempotencyState: vue.ref(),
    canApproveProductionSubmission: () => true, requireWritableHandoff: () => true, leaderReviewGuard: { invalidate() {} },
    toRaw: vue.toRaw, ElMessage: { error: text => errors.push(text) }, resolveErrorMessage: error => error.message
  }
  const open = new Function(...Object.keys(deps), code)(...Object.values(deps))
  const selected = row(24)
  open(selected)
  assert.equal(deps.reviewVisible.value, true)
  selected.internalReviewItems = [{ ...internalItem }]
  open(selected)
  assert.equal(deps.reviewVisible.value, false)
  assert.match(errors[0], /内部工序复核信息不完整/)
  selected.expectedReviews[0].internalReviewHash = 'displayed'
  open(selected)
  assert.equal(deps.reviewVisible.value, true)
  selected.internalReviewItems[0].outputQuantity = 99
  selected.expectedReviews[0].internalReviewHash = 'changed'
  assert.equal(deps.reviewEvent.value.internalReviewItems[0].outputQuantity, 1020)
  assert.equal(deps.reviewEvent.value.expectedReviews[0].internalReviewHash, 'displayed')
})

test('production approval retries the same row identity after a committed response is lost, then continues the batch', async () => {
  const committed = new Map()
  const writes = []
  let lost = false
  const fields = { signatureBusinessOccurredAt: '2026-01-01T10:00:00' }
  const h = harness({ leaderType: 'PRODUCTION', rows: [row(1), row(2), row(3)], signatureFields: fields,
    approve: payload => {
      if (committed.has(payload.idempotencyKey)) {
        assert.deepEqual(payload.expectedReview, committed.get(payload.idempotencyKey).expectedReview)
        return true
      }
      committed.set(payload.idempotencyKey, payload)
      writes.push(payload.eventId)
      if (payload.eventId === 2 && !lost) { lost = true; throw new Error('response lost after commit') }
      return true
    } })
  h.signaturePassword.value = '  exact password  '
  await h.submit()
  assert.deepEqual(writes, [1, 2])
  assert.deepEqual(h.pendingRows.value.map(item => item.id), [2, 3])
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /已确认批准 1 条.*第 2 条报工.*批准结果未确认.*后续 1 条未发送.*核对原请求.*继续批准剩余报工/)
  assert.equal(h.problem.value.blocked, false)
  assert.equal(h.calls[0][1].signaturePassword, '  exact password  ')
  assert.equal(h.signaturePassword.value, '')
  h.signaturePassword.value = '  exact password  '
  await h.submit()
  assert.deepEqual(writes, [1, 2, 3])
  assert.deepEqual(h.calls.map(([, payload]) => payload.eventId), [1, 2, 2, 3])
  assert.equal(h.calls[1][1].idempotencyKey, h.calls[2][1].idempotencyKey)
  assert.equal(h.calls[2][1].signatureBusinessOccurredAt, fields.signatureBusinessOccurredAt)
  assert.deepEqual(h.published.map(item => item.id), [1, 2, 3])
  assert.equal(h.props.modelValue, false)
  h.dispose()
})

test('production approval cannot treat an invalid response as confirmed or send later rows', async () => {
  const h = harness({ leaderType: 'PRODUCTION', rows: [row(1), row(2)], approve: () => undefined })
  await h.submit()
  assert.equal(h.calls.length, 1)
  assert.equal(h.published.length, 0)
  assert.equal(h.pendingRows.value.length, 2)
  assert.deepEqual(h.errors, [])
  assert.match(h.problem.value.message, /第 1 条报工.*批准结果未确认.*后续 1 条未发送/)
  h.dispose()
})

test('single production leader signatures preserve password whitespace and the selected business time', () => {
  const source = ts.createSourceFile('leader.ts', parse(fs.readFileSync(path.resolve(path.dirname(filename), '../TeamLeaderWorkbenchPage.vue'), 'utf8')).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = source.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(source) === 'buildReviewSignaturePayload'))
  const code = ts.transpileModule(declaration.getText(source) + '\nreturn buildReviewSignaturePayload', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const fields = { signatureBusinessOccurredAt: '2026-01-01T10:00:00' }
  const form = { reviewSignaturePassword: '  exact password  ' }
  const build = new Function('reviewForm', 'reviewFields', code)(form, { capture: () => fields })
  assert.deepEqual(build(), { ...fields, signaturePassword: '  exact password  ' })
  form.reviewSignaturePassword = ' '
  assert.throws(build, /请输入/)
})

test('production leader record revisions preserve password whitespace', () => {
  const source = ts.createSourceFile('revision.ts', parse(fs.readFileSync(path.resolve(path.dirname(filename), '../EventRevisionPage.vue'), 'utf8')).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = source.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(source) === 'buildRequestPayload'))
  const code = ts.transpileModule(declaration.getText(source) + '\nreturn buildRequestPayload', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const fields = { signatureBusinessOccurredAt: '2026-01-01T10:00:00' }
  const form = { eventId: 1, afterPayloadJson: '{}', changeReason: '修正', signaturePassword: '  exact password  ' }
  const deps = { payloadInput: vue.ref(), revisionForm: form, parseJsonField: JSON.parse,
    changedFields: vue.ref([{ fieldName: '数量', fieldCode: 'quantity', originalField: 'quantity' }]),
    requirePositiveNumber: value => value, signatureFields: { capture: () => fields } }
  const build = new Function(...Object.keys(deps), code)(...Object.values(deps))
  assert.equal(build().signaturePassword, '  exact password  ')
  assert.equal(build().signatureBusinessOccurredAt, fields.signatureBusinessOccurredAt)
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
  pending.resolve(361)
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
    await h.ready()
    const first = h.submitDirect()
    change(h)
    assert.equal(h.signaturePassword.value, '')
    pending.resolve(361)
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

test('corrected production reapproval carries the displayed review and no allocation list in both dialogs', async () => {
  const displayed = {
    ...row(14), submissionReviewStatus: 'PENDING',
    internalReviewItems: [internalItem],
    expectedReviews: [{ eventId: 14, reviewId: 401, revisionId: 22, reviewRound: 2,
      reviewStatus: 'APPROVED', allocationVersion: 4, payloadHash: 'increased-quantity', internalReviewHash: 'source-digest' }]
  }
  const fields = { signatureBusinessOccurredAt: '2026-12-23T12:35:42' }
  const h = harness({ leaderType: 'PRODUCTION', rows: [displayed], signatureFields: fields })
  h.signaturePassword.value = '  exact input  '
  await h.submit()
  assert.deepEqual(h.successes, ['已批准 1 条报工'])
  const source = ts.createSourceFile('leader.ts', parse(fs.readFileSync(path.resolve(path.dirname(filename),
    '../TeamLeaderWorkbenchPage.vue'), 'utf8')).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const methods = ['submitReview', 'requireProductionDisplayedReview', 'buildReviewSignaturePayload',
    'productionReportApproveRequestIdentity', 'getOrCreateProductionReportApproveIdempotencyKey']
  const declarations = source.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => methods.includes(d.name.getText(source))))
  assert.equal(declarations.length, methods.length)
  const code = ts.transpileModule(declarations.map(d => d.getText(source)).join('\n') + '\nreturn submitReview', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const calls = [], successes = [], errors = [], published = []
  let receipt = false
  const deps = {
    submissionReviewProblem, internalReviewProblem, activeLeaderTab: vue.ref('PRODUCTION'), reviewBlocked: vue.ref(false),
    ...teamApi(({ data }) => { calls.push(data); return receipt }),
    requireWritableHandoff: () => true, leaderReviewGuard: { capture: () => () => true },
    reviewDialogMode: vue.ref('APPROVAL'), reviewSubmitting: vue.ref(false), reviewVisible: vue.ref(true),
    reviewForm: { reviewStatus: 'APPROVED', reviewRemark: '', clearanceConfirmed: true,
      reviewSignaturePassword: '  exact input  ' },
    reviewEvent: vue.ref(displayed), requirePositiveNumber: id => id, reviewFields: { capture: () => fields },
    toRaw: vue.toRaw, isProductionLeader: vue.ref(true), resolveCurrentLeaderType: () => 'PRODUCTION',
    productionReportApproveIdempotencyState: vue.ref(), createSecureUuid: () => 'uuid-' + calls.length,
    approvalInvalidation: { captureHandoffSourceSuccess: (_, id) => id, publishEdhrSuccess: id => published.push(id) },
    getSubmissionList() {}, loadActiveOrders() {}, resolveErrorMessage: error => error.message,
    ElMessage: { success: text => successes.push(text), error: text => errors.push(text) }
  }
  const submit = new Function(...Object.keys(deps), code)(...Object.values(deps))
  deps.reviewEvent.value = { ...displayed, internalReviewItems: [] }
  await submit()
  deps.reviewEvent.value = { ...displayed, expectedReviews: [{ ...displayed.expectedReviews[0], internalReviewHash: undefined }] }
  await submit()
  assert.equal(calls.length, 0)
  assert.equal(errors.length, 2)
  assert.ok(errors.every(text => text.includes('内部工序复核信息不完整')))
  errors.length = 0
  deps.reviewEvent.value = displayed
  await submit()
  assert.equal(errors.length, 0)
  assert.match(deps.reviewForm.problem.message, /WO-14.*包装.*批准结果未确认.*核对原请求/)
  assert.equal(deps.reviewForm.problem.blocked, false)
  assert.equal(deps.reviewForm.reviewSignaturePassword, '')
  assert.equal(deps.reviewVisible.value, true)
  assert.deepEqual(successes, [])
  assert.deepEqual(published, [])
  receipt = true
  deps.reviewForm.reviewSignaturePassword = '  exact input  '
  await submit()
  assert.deepEqual(published, [14])
  assert.deepEqual(successes, ['生产报工已批准'])
  assert.equal(calls[0].idempotencyKey, calls[1].idempotencyKey)
  for (const payload of [calls[1], h.calls[0][1]]) {
    assert.deepEqual(payload.expectedReview, displayed.expectedReviews[0])
    assert.equal(payload.expectedReview.internalReviewHash, 'source-digest')
    assert.equal(Object.hasOwn(payload, 'internalReviewItems'), false)
    assert.equal(Object.hasOwn(payload.expectedReview, 'internalReviewItems'), false)
    assert.equal(payload.expectedVersion, 4)
    assert.equal(payload.signaturePassword, '  exact input  ')
    assert.equal(payload.signatureBusinessOccurredAt, fields.signatureBusinessOccurredAt)
    assert.equal(Object.hasOwn(payload, 'allocations'), false)
  }
  h.dispose()
})

test('签后读取和结束整改只由页面提示，接口继续抛出原错误', async () => {
  const failure = rejected(500)
  const calls = []
  const request = options => { calls.push(options); throw failure }
  const api = loadModule('src/api/mes/pro/processpool/teamLeader.ts', { '@/config/axios': { get: request, post: request } })
  await assert.rejects(api.getTeamLeaderSubmissionPage({}), error => error === failure)
  await assert.rejects(api.closeWrongEmployeeReturn({ signaturePassword: 'signed-credential' }), error => error === failure)
  assert.deepEqual(calls.map(item => item.ignoreErrorMessage), [true, true])
})

test('review API requires exact positive long receipts and production accepts only true', async () => {
  const req = { signaturePassword: 'signed-credential' }
  for (const bad of [undefined, null, false, true, 0, -1, 1.5, '01', '1e3', '9223372036854775808', 2 ** 54]) {
    const api = teamApi(() => bad)
    await assert.rejects(api.reviewTeamLeaderSubmission(req), /复核回执编号/)
    if (bad !== true) await assert.rejects(api.approveTeamLeaderProductionReport(req), /批准回执/)
  }
  await assert.rejects(teamApi(() => 'true').approveTeamLeaderProductionReport(req), /批准回执/)
  const max = '9223372036854775807'
  assert.equal(await teamApi(() => max).reviewTeamLeaderSubmission(req), max)
  const h = harness({ review: () => undefined })
  await h.submit()
  assert.equal(h.calls.length, 1)
  assert.equal(h.published.length, 0)
  assert.equal(h.successes.length, 0)
  assert.equal(h.pendingRows.value.length, 2)
  h.dispose()
})


test('PQC 批量批准和驳回在全部数据核验通过后自动勾选，无需手动确认', async () => {
  for (const reviewStatus of ['APPROVED', 'REJECTED']) {
    const last = deferred()
    const h = harness({ rows: [row(1), row(2)], reviewStatus,
      detail: id => id === 2 ? last.promise : pqcDetail(row(id)) })
    if (reviewStatus === 'REJECTED') h.reviewRemark.value = '重新检验'
    await h.ready()
    assert.equal(h.allPqcReviewed.value, false)
    assert.equal(h.blocked.value, true)
    await h.submit()
    assert.deepEqual(h.calls, [])
    last.resolve(pqcDetail(row(2)))
    await h.ready()
    assert.equal(h.allPqcReviewed.value, true)
    assert.equal(h.blocked.value, false)
    await h.submit()
    assert.equal(h.calls.length, 2)
    assert.equal(h.allPqcReviewed.value, false)
    h.dispose()
  }
})

test('PQC 勾选后才进入不合格评审时按最新详情阻止批量签名', async () => {
  for (const reviewStatus of ['APPROVED', 'REJECTED']) {
    const h = harness({ rows: [row(1), row(2)], reviewStatus,
      detail: id => ({ ...pqcDetail(row(id)), nonconformanceReviewPending: id === 2 }) })
    await h.ready()
    assert.match(h.pqcDetailsError.value, /正在不合格评审中/)
    assert.equal(h.allPqcReviewed.value, false)
    assert.equal(h.blocked.value, true)
    await h.submit()
    assert.deepEqual(h.calls, [])
    h.dispose()
  }
})

test('PQC 批量审核不展示明细时仍拦截缺失的检验样本', async () => {
  const h = harness({ detail: id => {
    const detail = pqcDetail(row(id))
    detail.pqcProcessSubmissions[0].originalPayloadJson = JSON.stringify({
      pqcItemDetails: [{ itemCode: 'A', itemName: '外观', sampleValues: [] }]
    })
    return detail
  } })
  await h.ready()
  assert.match(h.pqcDetailsError.value, /缺少完整项目或样本数据/)
  assert.equal(h.allPqcReviewed.value, false)
  assert.equal(h.blocked.value, true)
  await h.submit()
  assert.deepEqual(h.calls, [])
  h.dispose()
})

test('PQC batch detail load failure, changed scope or wrong order blocks signing visibly', async () => {
  for (const detail of [async () => { throw new Error('正式明细不可用') },
    async id => ({ ...row(id), activeOrderId: 999, pqcOrderContext: { processes: [] } }),
    async id => ({ ...row(id), workOrderId: 999, pqcOrderContext: { processes: [] } }),
    async id => ({ ...row(id), expectedReviews: [], pqcOrderContext: { processes: [] } })]) {
    const h = harness({ detail })
    await h.ready()
    assert.ok(h.pqcDetailsError.value)
    assert.equal(h.allPqcReviewed.value, false)
    assert.equal(h.blocked.value, true)
    await h.submit()
    assert.deepEqual(h.calls, [])
    h.dispose()
  }
})

test('跨订单批量审核部分成功后只重新核验剩余提交，通过后自动勾选并要求重新签名', async () => {
  let attempt = 0
  const rows = [row(1), row(2), { ...row(3), activeOrderId: 89, workOrderId: 100 }]
  const requests = []
  const h = harness({ rows, detail: id => {
    requests.push(id)
    return pqcDetail(rows.find(row => row.id === id))
  }, review: async () => {
    if (++attempt === 2) throw rejected(1002003033)
    return 123
  } })
  await h.ready()
  assert.deepEqual(requests, [1, 2, 3])
  await h.submit()
  assert.deepEqual(h.pendingRows.value.map(row => row.id), [2, 3])
  assert.deepEqual(requests, [1, 2, 3, 2, 3])
  assert.equal(h.allPqcReviewed.value, true)
  assert.equal(h.signaturePassword.value, '')
  assert.equal(h.blocked.value, true)
  h.dispose()
})
