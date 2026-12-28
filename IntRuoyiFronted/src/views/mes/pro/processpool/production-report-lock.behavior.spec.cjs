const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const page = fs.readFileSync(path.join(__dirname, 'TeamLeaderWorkbenchPage.vue'), 'utf8')
const script = page.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
const names = ['isProductionReportOpen', 'canManageProductionReport', 'canCorrectSubmission',
  'canApproveProductionSubmission', 'canRejectProductionSubmission', 'canDeleteOrphanSubmission',
  'canBatchApproveSubmission', 'hasSubmissionOperation', 'openBatchReview', 'deleteOrphanSubmission',
  'isSubmissionOrderFrozen', 'canWithdrawProductionApproval', 'openProductionReject', 'submitReview',
  'canCloseWrongEmployeeReturn', 'dailyCloseRejectedCount',
  'requireProductionDisplayedReview', 'resetLeaderReviewContext', 'resetReviewReportState', 'buildReviewSignaturePayload']
const source = ast.statements.filter(s => ts.isVariableStatement(s) &&
  names.includes(s.declarationList.declarations[0].name.getText(ast))).map(s => s.getText(ast)).join('\n')
const code = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const reviewModule = {}
new Function('exports', ts.transpileModule(fs.readFileSync(path.join(__dirname, 'components/submissionReviewProblem.ts'), 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(reviewModule)

function actions(history = false) {
  const sent = [], errors = [], successes = [], refreshed = []
  const ctx = {
    ...reviewModule,
    computed: require('vue').computed, submissionList: { value: [] },
    route: { query: {} }, checkPermi: () => ctx.allowed.value, isProductionLeader: { value: true },
    currentUser: { getUser: { id: 20 } }, allowed: { value: true }, handoffReadOnly: { value: false },
    requireWritableHandoff: () => !ctx.handoffReadOnly.value,
    requirePositiveNumber: id => { assert.ok(id > 0); return id },
    reviewForm: {}, reviewEvent: {}, reviewDialogMode: {}, reviewSubmitting: {}, reviewVisible: {},
    reviewFields: { capture: () => ({}) },
    productionReportApproveIdempotencyState: {}, toRaw: value => value,
    leaderReviewGuard: { capture: () => () => true, invalidate() {} },
    approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() {} },
    resolveCurrentLeaderType: () => 'PRODUCTION', resolveErrorMessage: error => error.message,
    closeWrongEmployeeReturn: async request => {
      sent.push({ closeReturn: request })
      if (ctx.failure) throw ctx.failure
      return true
    },
    reviewTeamLeaderSubmission: async (request, options) => {
      assert.equal(options.ignoreErrorMessage, true)
      sent.push(request)
      if (ctx.failure) throw ctx.failure
    },
    loadError: { value: '' }, displayedSubmissionFailures: new WeakSet(),
    getSubmissionList: async () => {
      refreshed.push('history')
      if (ctx.listFailure) {
        ctx.loadError.value = ctx.submissionListProblem(ctx.listFailure, '生产报工历史')
        ctx.displayedSubmissionFailures.add(ctx.listFailure)
        throw ctx.listFailure
      }
    },
    loadActiveOrders: () => refreshed.push('progress'),
    activeProductionModuleTab: { value: history ? 'reportHistory' : 'report' },
    isProductionReportHistoryTab: { value: history }, isPqcFormHistoryTab: { value: false },
    selectedApprovalRows: { value: [] }, batchApprovalVisible: { value: false }, batchReviewStatus: {},
    inApprovalRange: () => true,
    ElMessage: { warning() {}, error: text => errors.push(text), success: text => successes.push(text) }
  }
  return { ...ctx, sent, errors, successes, refreshed, ctx,
    ...Function(...Object.keys(ctx), code + `\nreturn {${names}}`)(...Object.values(ctx)) }
}
const pending = { id: 1, submissionReviewStatus: 'PENDING', released: false,
  productionReportLocked: false, reportAllocations: [{ released: false }] }
const locked = { ...pending, id: 2, productionReportLocked: true, reportAllocations: [{ released: false }, { released: false }] }
const approved = {
  ...pending, submissionReviewStatus: 'APPROVED', submissionReviewLeaderUserId: 20,
  expectedReviews: [{ eventId: 1, reviewStatus: 'APPROVED', reviewId: 65, reviewRound: 2,
    payloadHash: 'signed', revisionId: 12, allocationVersion: 3 }]
}

test('生产驳回统一结束，组长无需判断是否选错员工', async () => {
  const h = actions()
  const report = { ...pending, expectedReviews: [{ ...approved.expectedReviews[0], reviewStatus: 'PENDING', reviewId: 0 }] }
  assert.doesNotMatch(page, /reviewForm\.wrongEmployee|员工选错，无需更正/)
  assert.match(page, /请线下联系实际员工/)
  for (const reason of ['误选小红', '产量有误']) {
    h.openProductionReject(report)
    h.reviewForm.reviewRemark = reason
    h.reviewForm.reviewSignaturePassword = 'test-credential'
    await h.submitReview()
    assert.equal(h.sent.at(-1).reviewStatus, 'REJECTED')
    assert.equal(h.sent.at(-1).reviewRemark, reason)
    assert.equal('wrongEmployee' in h.sent.at(-1), false)
  }
  assert.deepEqual(h.errors, [])
  assert.equal(h.sent.length, 2)
})

test('普通驳回已结束，不再计入日结待处理数', () => {
  const h = actions()
  const rejected = { ...pending, submissionReviewStatus: 'REJECTED' }
  h.submissionList.value = [pending, { ...rejected, productionReportLocked: true }, rejected]
  assert.equal(h.dailyCloseRejectedCount.value, 1)
})

test('只有原组长能签名结束当前驳回轮次，不再提交一笔驳回或报工', async () => {
  const h = actions(true)
  const row = { ...approved, submissionReviewStatus: 'REJECTED', reportAllocations: [],
    expectedReviews: [{ ...approved.expectedReviews[0], reviewStatus: 'REJECTED', reviewRound: 0 }] }
  assert.equal(h.canCloseWrongEmployeeReturn(row), true)
  assert.equal(h.canCloseWrongEmployeeReturn({ ...row, expectedReviews: [{ ...row.expectedReviews[0], reviewRound: 1 }] }), false)
  for (const change of [{ submissionReviewLeaderUserId: 21 }, { productionReportLocked: true },
    { submissionReviewStatus: 'PENDING' }, { temporaryFrozen: true }, { released: true },
    { reportAllocations: [{ released: false }] }]) {
    assert.equal(h.canCloseWrongEmployeeReturn({ ...row, ...change }), false)
  }
  h.openProductionReject(row, 'CLOSE_WRONG_EMPLOYEE')
  await h.submitReview()
  assert.match(h.errors.at(-1), /签名/)
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.reviewEvent.value.expectedReviews[0].reviewStatus = 'APPROVED'
  await h.submitReview()
  assert.match(h.errors.at(-1), /驳回记录已变化/)
  assert.equal(h.sent.length, 0)
  h.reviewEvent.value.expectedReviews[0].reviewStatus = 'REJECTED'
  await Promise.all([h.submitReview(), h.submitReview()])
  assert.deepEqual(h.sent, [{ closeReturn: { eventId: 1, expectedReview: row.expectedReviews[0], signaturePassword: 'test-credential' } }])
  assert.deepEqual(h.refreshed, ['history'])
  assert.equal(h.reviewVisible.value, false)
})

test('only the approving leader can withdraw unlocked reports from history', () => {
  const h = actions(true)
  assert.match(page, /v-if="canWithdrawProductionApproval\(row\)"[^>]+@click="openProductionReject\(row, 'WITHDRAWAL'\)"/)
  assert.equal(h.canWithdrawProductionApproval(approved), true)
  assert.equal(actions().canWithdrawProductionApproval(approved), false)
  for (const change of [
    { submissionReviewLeaderUserId: 21 }, { submissionReviewLeaderUserId: undefined },
    { submissionReviewStatus: 'PENDING' }, { submissionReviewStatus: 'REJECTED' },
    { productionReportLocked: true }, { productionReportLocked: undefined },
    { temporaryFrozen: true }, { nonconformanceReviewPending: true },
    { released: true }, { reportAllocations: [{ released: false }, { released: true }] }
  ]) assert.equal(h.canWithdrawProductionApproval({ ...approved, ...change }), false)
  h.handoffReadOnly.value = true
  assert.equal(h.canWithdrawProductionApproval(approved), false)
  h.handoffReadOnly.value = false
  h.allowed.value = false
  assert.equal(h.canWithdrawProductionApproval(approved), false)
})

test('批量撤回只允许选择本人已批准的可写记录，打开弹窗前再次核对整批', () => {
  const h = actions(true)
  const other = { ...approved, id: 2, submissionReviewLeaderUserId: 21 }
  const closed = { ...approved, id: 3, productionReportLocked: true }
  assert.deepEqual([pending, approved, other, closed].filter(h.canBatchApproveSubmission), [approved])
  for (const selection of [[], [approved, other], [approved, closed], [pending]]) {
    h.selectedApprovalRows.value = selection
    h.openBatchReview('WITHDRAWAL')
    assert.equal(h.batchApprovalVisible.value, false)
  }
  h.selectedApprovalRows.value = [approved]
  h.handoffReadOnly.value = true
  h.openBatchReview('WITHDRAWAL')
  assert.equal(h.batchApprovalVisible.value, false)
  h.handoffReadOnly.value = false
  h.openBatchReview('WITHDRAWAL')
  assert.equal(h.batchReviewStatus.value, 'WITHDRAWAL')
  assert.equal(h.batchApprovalVisible.value, true)
  assert.match(page, /@withdrawn="refreshBatchApprovedSubmissions"/)
})

test('withdrawal signs one displayed approval, requires a reason and refreshes progress', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  assert.equal(h.reviewVisible.value, true)
  assert.equal(h.reviewDialogMode.value, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '  '
  await h.submitReview()
  assert.match(h.errors[0], /撤回原因/)
  h.reviewForm.reviewRemark = ' 数量有误 '
  await h.submitReview()
  assert.match(h.errors[1], /签名/)
  assert.equal(h.sent.length, 0)
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  await Promise.all([h.submitReview(), h.submitReview()])
  assert.deepEqual(h.sent, [{ eventId: 1, leaderType: 'PRODUCTION', reviewStatus: 'REJECTED',
    expectedReview: approved.expectedReviews[0], reviewRemark: '数量有误', signaturePassword: 'test-credential' }])
  assert.deepEqual(h.refreshed, ['history', 'progress'])
  assert.equal(h.reviewVisible.value, false)
  assert.match(h.successes[0], /退回一线生产/)
})

test('withdrawal rechecks the approving user before signing', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '请核对数量'
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.currentUser.getUser.id = 21
  await h.submitReview()
  assert.match(h.errors[0], /不能撤回批准/)
  assert.equal(h.sent.length, 0)
})

test('撤回已确认但列表签名核验异常时，保留成功提示，读取问题只显示在列表上', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '请核对数量'
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.ctx.listFailure = new Error('读取驳回复核签名失败（订单号=MO234，提交记录=777777）')
  await h.submitReview()
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.successes, ['已撤回批准，报工已退回一线生产修改'])
  assert.equal(h.reviewVisible.value, false)
  assert.equal(h.reviewForm.problem, undefined)
  assert.match(h.loadError.value, /生产报工历史读取失败.*MO234.*未通过核验.*请勿重复提交/)
  assert.doesNotMatch(h.loadError.value, /777777/)
})

test('withdrawal stops on changed context and never reports a failed write as success', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '数量有误'
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.reviewEvent.value.expectedReviews[0].reviewStatus = 'PENDING'
  await h.submitReview()
  assert.match(h.errors[0], /原批准记录已变化/)
  assert.equal(h.sent.length, 0)
  h.reviewEvent.value.expectedReviews[0].reviewStatus = 'APPROVED'
  h.ctx.failure = Object.assign(new Error('已放行，eventId=1234567'), { code: 1040760358 })
  await h.submitReview()
  assert.equal(h.errors.length, 1)
  assert.match(h.reviewForm.problem.message, /未能撤回.*已经放行/)
  assert.doesNotMatch(h.reviewForm.problem.message, /eventId|1234567/)
  assert.equal(h.reviewForm.problem.blocked, true)
  assert.equal(h.reviewVisible.value, true)
  assert.equal(h.successes.length, 0)
  assert.equal(h.refreshed.length, 0)
})

test('单笔撤回超时后弹窗只提示一次，禁用后续签署，关闭再打开清除提示', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '请核对数量'
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.ctx.failure = Object.assign(new Error('eventId=1234567'), { code: 'ETIMEDOUT' })
  await h.submitReview()
  assert.match(h.reviewForm.problem.message, /本条报工的撤回结果未确认.*超时.*请勿重复提交.*报工历史/)
  assert.doesNotMatch(h.reviewForm.problem.message, /eventId|1234567/)
  assert.equal(h.reviewForm.problem.blocked, true)
  assert.equal(h.reviewForm.reviewSignaturePassword, '')
  h.reviewForm.reviewSignaturePassword = 'new-credential'
  await h.submitReview()
  assert.equal(h.sent.length, 1)
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.successes, [])
  assert.deepEqual(h.refreshed, [])
  h.resetLeaderReviewContext()
  assert.equal(h.reviewForm.problem, undefined)
})

test('单笔撤回签名明确拒绝可以修改后重新提交', async () => {
  const h = actions(true)
  h.openProductionReject(approved, 'WITHDRAWAL')
  h.reviewForm.reviewRemark = '请核对数量'
  h.reviewForm.reviewSignaturePassword = 'test-credential'
  h.ctx.failure = Object.assign(new Error('eventId=1234567'), { code: 1002003033 })
  await h.submitReview()
  assert.match(h.reviewForm.problem.message, /未能撤回.*签名验证失败.*重新输入/)
  assert.equal(h.reviewForm.problem.blocked, false)
  assert.equal(h.reviewForm.reviewSignaturePassword, '')
  h.ctx.failure = undefined
  h.reviewForm.reviewSignaturePassword = 'correct-credential'
  await h.submitReview()
  assert.equal(h.sent.at(-1).signaturePassword, 'correct-credential')
  assert.equal(h.sent.length, 2)
  assert.deepEqual(h.errors, [])
  assert.equal(h.successes.length, 1)
  assert.deepEqual(h.refreshed, ['history', 'progress'])
})

test('completed reports are read-only without a final release, including batch selection and deletion', async () => {
  const h = actions()
  for (const row of [locked, { ...locked, reportAllocations: [] }, { ...pending, productionReportLocked: undefined },
    { ...pending, reportAllocations: [{ released: false }, { released: true }] }]) {
    for (const check of ['canCorrectSubmission', 'canApproveProductionSubmission', 'canRejectProductionSubmission',
      'canDeleteOrphanSubmission', 'canBatchApproveSubmission', 'hasSubmissionOperation']) {
      assert.equal(h[check](row), false, check)
      assert.equal(h[check](pending), true, check)
    }
    await h.deleteOrphanSubmission(row) // must return before any confirmation or write
  }
  h.selectedApprovalRows.value = [pending, locked]
  h.openBatchReview('APPROVED')
  assert.equal(h.batchApprovalVisible.value, false)
  h.selectedApprovalRows.value = [pending]
  h.openBatchReview('APPROVED')
  assert.equal(h.batchApprovalVisible.value, true)
  assert.match(page, /v-if="canDeleteOrphanSubmission\(row\)"/)
  assert.match(page, /:selectable="canBatchApproveSubmission"/)
  assert.match(page, /\$event\.filter\(canBatchApproveSubmission\)/)
})

test('history keeps pre-existing correction eligibility for open cycles only', () => {
  const h = actions(true)
  for (const status of ['PENDING', 'REJECTED', 'APPROVED']) {
    const row = { ...pending, submissionReviewStatus: status, reportAllocations: [] }
    assert.equal(h.canCorrectSubmission(row), true)
    assert.equal(h.canCorrectSubmission({ ...row, productionReportLocked: true }), false)
    assert.equal(h.canApproveProductionSubmission(row), false)
    assert.equal(h.canRejectProductionSubmission(row), false)
    assert.equal(h.canDeleteOrphanSubmission(row), false)
    assert.equal(h.canBatchApproveSubmission(row), false)
  }
  h.route.query.handoffReadOnly = '1'
  assert.equal(h.canCorrectSubmission(pending), false)
})
