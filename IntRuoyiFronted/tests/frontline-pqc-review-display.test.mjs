import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse } from 'vue/compiler-sfc'

const require = createRequire(import.meta.url)
const ts = require('typescript')
const module = { exports: {} }
const source = readFileSync(new URL('../src/views/mes/pro/feedback/frontlinePqcReviewDisplay.ts', import.meta.url), 'utf8')
new Function('exports', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(module.exports)
const { getPqcRowApproval, getPqcReviewLabel, getPqcReviewCounts, formatPqcReviewStatus } = module.exports

test('submission and review approval have distinct display states', () => {
  assert.equal(getPqcReviewLabel({ taskStatus: 'PENDING' }), '待检验提交')
  assert.equal(getPqcReviewLabel({ taskStatus: 'SUBMITTED', currentReviewStatus: 'PENDING' }), '待复核')
  assert.equal(getPqcReviewLabel({ taskStatus: 'CONFIRMED', currentReviewStatus: 'APPROVED' }), '复核通过')
  assert.equal(getPqcReviewLabel({ taskStatus: 'PENDING', returnedSubmission: { row: { rejectedReviewId: 8 } } }), '退回待修改')
  assert.equal(getPqcReviewLabel({ taskStatus: 'CANCELLED' }), '已撤销')
  assert.throws(() => getPqcReviewLabel({ taskStatus: 'UNKNOWN' }), /未知PQC任务状态/)
})

test('order review counts keep submitted, approved, returned and draft tasks separate', () => {
  assert.deepEqual(getPqcReviewCounts([
    { taskStatus: 'SUBMITTED', currentReviewStatus: 'PENDING' }, { taskStatus: 'CONFIRMED', currentReviewStatus: 'APPROVED' }, { taskStatus: 'CONFIRMED', currentReviewStatus: 'APPROVED' },
    { taskStatus: 'PENDING', returnedSubmission: { row: { rejectedReviewId: 8 } } },
    { taskStatus: 'PENDING' }, { taskStatus: 'CANCELLED' }
  ]), { pending: 1, confirmed: 2, returned: 1, unavailable: 0 })
})

test('historical decisions are named as reviews and unknown backend states fail visibly', () => {
  assert.equal(formatPqcReviewStatus('APPROVED'), '复核通过')
  assert.equal(formatPqcReviewStatus('REJECTED'), '退回修改')
  assert.throws(() => formatPqcReviewStatus('PENDING'), /未知PQC复核状态/)
})


test('other operators rejected records and resubmitted revisions use the current review fact', () => {
  const task = { taskStatus: 'SUBMITTED', currentReviewStatus: 'REJECTED',
    reviewHistory: [{ reviewId: 5, reviewStatus: 'REJECTED' }] }
  assert.equal(getPqcReviewLabel(task), '退回待修改')
  assert.deepEqual(getPqcReviewCounts([task]), { pending: 0, confirmed: 0, returned: 1, unavailable: 0 })
  task.currentReviewStatus = 'PENDING'
  assert.equal(getPqcReviewLabel(task), '待复核')
  assert.deepEqual(getPqcReviewCounts([task]), { pending: 1, confirmed: 0, returned: 0, unavailable: 0 })
  assert.equal(task.reviewHistory[0].reviewStatus, 'REJECTED')
})

test('missing current review facts are reported without guessing from task status or old reviews', () => {
  const task = { taskStatus: 'CONFIRMED', reviewHistory: [{ reviewStatus: 'APPROVED' }] }
  assert.equal(getPqcReviewLabel(task), '复核状态缺失，请刷新订单')
  assert.deepEqual(getPqcReviewCounts([task]), { pending: 0, confirmed: 0, returned: 0, unavailable: 1 })
})

const panel = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const ast = ts.createSourceFile('panel.ts', parse(panel).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function loadPanel(names, deps = {}, extra = '') {
  const declarations = ast.statements.filter(ts.isVariableStatement).filter(statement =>
    statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(declarations.length, names.length)
  const body = ts.transpileModule(declarations.map(statement => statement.getText(ast)).join('\n') +
    `\n${extra}\nreturn {${names.join(',')}}`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), body)(...Object.values(deps))
}

test('successful resubmission receipt changes current review to pending while preserving historical rejection', () => {
  const { updatePqcSubmittedTasksInProcess: update } = loadPanel(['withPqcTaskOptions', 'updatePqcSubmittedTasksInProcess'])
  const history = [{ reviewId: 51, reviewStatus: 'REJECTED' }]
  const task = { pqcTaskId: 31, taskStatus: 'PENDING', currentReviewStatus: 'REJECTED', dailyProductionQuantity: 250,
    reviewHistory: history, returnedSubmission: { row: { rejectedReviewId: 51 } } }
  const result = update({ pqcTaskOptions: [task], taskSummary: {} }, new Set([31]))
  assert.equal(getPqcReviewLabel(result.pqcTaskOptions[0]), '待复核')
  assert.equal(result.pqcTaskOptions[0].returnedSubmission, undefined)
  assert.equal(result.pqcTaskOptions[0].dailyProductionQuantity, 250)
  assert.equal(result.pqcTaskOptions[0].reviewHistory, history)
  assert.equal(task.currentReviewStatus, 'REJECTED')
})

test('approver column uses the signed identity of the latest review of this submission', () => {
  const rejected = { eventId: 17, reviewStatus: 'REJECTED', reviewSignatureName: '原组长', reviewSignedAt: 101 }
  const approved = { eventId: 17, reviewStatus: 'APPROVED', reviewerName: '当前昵称', reviewedAt: 203,
    reviewSignatureName: '签名时姓名', reviewSignedAt: 202 }
  const task = { taskStatus: 'CONFIRMED', submittedEventId: 17, currentReviewStatus: 'APPROVED',
    reviewHistory: [rejected, approved] }
  const display = getPqcRowApproval(task)
  assert.equal(display.label, '通过')
  assert.equal(display.signature.reviewSignatureName, '签名时姓名')
  assert.equal(display.signature.reviewSignedAt, 202)
  assert.equal(getPqcRowApproval({ ...task, submittedEventId: 18 }).error, '复核记录不一致')
  assert.equal(getPqcRowApproval({ ...task, reviewHistory: [{ ...approved, reviewSignedAt: undefined }] }).error,
    '组长电子签名信息缺失')
})

test('editable returned items keep the rejection signature, but a new review is pending after resubmission', () => {
  const rejected = { eventId: 17, reviewStatus: 'REJECTED', reviewRemark: '请更正设备', reviewSignatureName: '检验组长', reviewSignedAt: 101 }
  const task = { taskStatus: 'SUBMITTED', submittedEventId: 17, currentReviewStatus: 'REJECTED', reviewHistory: [rejected] }
  for (const review of [task, { ...task, taskStatus: 'PENDING', returnedSubmission: { row: { eventId: 17 } } }]) {
    assert.equal(getPqcRowApproval(review).label, '驳回')
    assert.equal(getPqcRowApproval(review).signature, rejected)
    assert.equal(getPqcRowApproval(review).rejectionReason, '请更正设备')
  }
  const pending = getPqcRowApproval({ ...task, currentReviewStatus: 'PENDING' })
  assert.equal(pending.label, '待复核')
  assert.equal(pending.previous, '上次驳回：')
  assert.equal(pending.rejectionReason, undefined)
  assert.equal(getPqcRowApproval({ ...task, submittedEventId: 18 }).rejectionReason, undefined)
  const missing = getPqcRowApproval({ ...task, reviewHistory: [{ ...rejected, reviewRemark: ' ' }] })
  assert.equal(missing.error, '驳回原因缺失')
  assert.equal(missing.signature.reviewSignatureName, '检验组长')
  assert.equal(getPqcRowApproval({ taskStatus: 'SUBMITTED', currentReviewStatus: 'PENDING' }).signature, undefined)
  assert.equal(getPqcRowApproval({ taskStatus: 'PENDING' }), undefined)
  assert.equal(getPqcRowApproval({ ...task, taskStatus: 'CANCELLED' }), undefined)
})

function cachedPage() {
  const route = { path: '/pqc', fullPath: '/pqc', query: {} }
  const submitted = id => ({ pqcTaskId: id, submittedEventId: id + 100, taskStatus: 'SUBMITTED', currentReviewStatus: 'PENDING' })
  const process = (id, ...tasks) => ({ activeOrderId: 42, qaProcessId: id, pqcTaskOptions: tasks })
  const draft = { pqcTaskId: 4, taskStatus: 'PENDING', quantitySourceEventId: 103 }
  const state = {
    selectedActiveOrder: { activeOrderId: 42 }, selectedProcess: process(1, submitted(1), draft),
    processOptions: [process(1, submitted(1), draft), process(2, submitted(2), submitted(3))]
  }
  const reviewed = (id, status) => ({ ...submitted(id), currentReviewStatus: status,
    taskStatus: status === 'APPROVED' ? 'CONFIRMED' : 'PENDING',
    reviewHistory: [{ eventId: id + 100, reviewStatus: status, reviewSignatureName: `组长${id}`, reviewSignedAt: 1000 + id }],
    ...(status === 'REJECTED' ? { returnedSubmission: { row: { rejectedReviewId: 23 } }, dailyProductionQuantity: 250 } : {}) })
  const latest = [process(2, submitted(3), reviewed(2, 'REJECTED')), process(1, reviewed(1, 'APPROVED'))]
  const reads = [], errors = [], hydrated = []
  let enter
  const routeWatch = ast.statements.find(s => ts.isExpressionStatement(s) && ts.isCallExpression(s.expression) &&
    s.expression.expression.getText(ast) === 'watch' && s.expression.arguments[0].getText(ast) === '() => [route.path, JSON.stringify(route.query)]')
  const deps = {
    hasPqcTaskOptionSnapshot: task => task.taskStatus === 'PENDING', hydrateReturnedPqcTask: task => hydrated.push(task.pqcTaskId),
    route, frontlinePagePath: route.path, initialHandoffPageMounted: true, deactivatedPqcRouteFullPath: route.fullPath,
    hasInitialHandoffQuery: { value: false }, productionReads: [],
    loadLeaderReturns: reason => deps.productionReads.push(reason),
    loadFrontlinePqcActiveOrders: async device => [device.selectedActiveOrder],
    clearInactivePqcOrder: () => false,
    watch: (_, callback) => { enter = callback }, deviceState: state, allSwitchablePqcProcessOptions: { value: state.processOptions },
    isFrontlinePqcProcess: p => !!p?.pqcTaskOptions, isPqcMode: { value: true }, hasReturnNotification: { value: false },
    pqcActionInProgress: { value: false }, payloadLoading: { value: false }, pqcPostSubmitSyncError: { value: '' },
    activeOrderSelectionRequestId: 1, currentLoginUserId: { value: 9 }, showFrontlineError: error => errors.push(error.message),
    approvalInvalidation: { syncSession: () => ({ key: 'user' }), isCurrent: key => key === 'user' },
    ProFeedbackApi: { getPqcProcesses: async (...args) => { reads.push(args); return latest } }
  }
  loadPanel(['withPqcTaskOptions', 'applyPqcTaskLocks', 'refreshPqcReviewsOnReturn', 'pqcPostSubmitSyncVersion'], deps, routeWatch.getText(ast))
  return { enter, state, draft, latest, reads, errors, deps, route, hydrated }
}

test('returning from batch review updates the selected process and all rows by event without losing pending input', async () => {
  const h = cachedPage()
  await h.enter()
  assert.deepEqual(h.reads, [[42, 9]])
  assert.deepEqual(h.errors, [])
  const [first, second] = h.state.processOptions
  assert.equal(getPqcRowApproval(first.pqcTaskOptions[0]).label, '通过')
  assert.equal(getPqcRowApproval(h.state.selectedProcess.pqcTaskOptions[0]).signature.reviewSignatureName, '组长1')
  assert.equal(h.state.selectedProcess.taskSummary.confirmedCount, 1)
  assert.equal(first.pqcTaskOptions[1], h.draft)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[1], h.draft)
  assert.equal(getPqcRowApproval(second.pqcTaskOptions[0]).label, '驳回')
  assert.equal(second.pqcTaskOptions[0].returnedSubmission.row.rejectedReviewId, 23)
  assert.equal(second.pqcTaskOptions[0].dailyProductionQuantity, 250)
  assert.deepEqual(h.hydrated, [2])
  assert.equal(getPqcRowApproval(second.pqcTaskOptions[1]).label, '待复核')
})

test('a changed submission event blocks the entire cached review update and shows an error', async () => {
  const h = cachedPage()
  h.latest[0].pqcTaskOptions[1].submittedEventId = 999
  await h.enter()
  assert.equal(h.errors[0], '当前检验任务的提交记录已变化，请刷新订单。')
  assert.equal(getPqcRowApproval(h.state.processOptions[0].pqcTaskOptions[0]).label, '待复核')
})

test('switching orders while review results are in flight discards the outdated response', async () => {
  const h = cachedPage()
  const read = h.deps.ProFeedbackApi.getPqcProcesses
  h.deps.ProFeedbackApi.getPqcProcesses = (...args) => {
    const response = read(...args)
    h.state.selectedActiveOrder = { activeOrderId: 43 }
    return response
  }
  await h.enter()
  assert.equal(h.reads.length, 1)
  assert.equal(getPqcRowApproval(h.state.selectedProcess.pqcTaskOptions[0]).label, '待复核')
  assert.deepEqual(h.errors, [])
})

test('a production tab does not query inspection reviews; a PQC read failure is visible', async () => {
  const production = cachedPage()
  production.deps.isPqcMode.value = false
  await production.enter()
  assert.deepEqual(production.reads, [])
  // 本人和组长待办由同一次生产页刷新统一读取。
  assert.deepEqual(production.deps.productionReads, ['refresh'])
  const h = cachedPage()
  h.deps.ProFeedbackApi.getPqcProcesses = async () => { throw new Error('复核记录读取失败') }
  await h.enter()
  assert.deepEqual(h.errors, ['复核记录读取失败'])
  assert.equal(getPqcRowApproval(h.state.selectedProcess.pqcTaskOptions[0]).label, '待复核')
})
