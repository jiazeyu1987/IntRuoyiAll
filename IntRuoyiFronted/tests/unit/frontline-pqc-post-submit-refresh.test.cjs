const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { reactive, ref, watch, nextTick, toRaw } = require('vue')
const source = parse(fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const declarations = new Map(ast.statements.filter(ts.isVariableStatement).flatMap(s =>
  s.declarationList.declarations.map(d => [d.name.getText(ast), s.getText(ast)])))
function load(names, deps, prefix = '') {
  const code = ts.transpileModule(prefix + names.map(n => declarations.get(n)).join('\n') + '\nreturn {' + names.join(',') + '}',
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}
function harness({ returned = false, count = 1, next = false, navigationError } = {}) {
  const errors = [], logs = [], success = [], routes = [], reads = [], writes = [], navigated = []
  const task = id => ({ pqcTaskId: id, taskStatus: 'PENDING', inspectionRuleKey: 'FIRST', quantitySourceEventId: 2 })
  const state = reactive({ selectedActiveOrder: { activeOrderId: 1 }, selectedProcess: {
    activeOrderId: 1, regulationVersionId: 3, qaProcessId: 4, pqcTaskOptions: [task(7), task(9)]
  }, processOptions: [] })
  state.processOptions = [state.selectedProcess, { activeOrderId: 1, regulationVersionId: 3, qaProcessId: 5, pqcTaskOptions: [task(10)] }]
  const route = reactive({ fullPath: '/pqc', path: '/pqc', query: returned ? { returnTaskId: 7, handoffType: 'PQC_RETURN' } : {} })
  const noop = () => {}
  const d = {
    FRONTLINE_PQC_RESULTS: { DETECTION_FAILED: 'DETECTION_FAILED' },
    pqcRouteContextFullPath: ref(route.fullPath), pqcRowSignatureTaskId: ref(), pqcBatchSignatureTaskIds: ref([]),
    allSwitchablePqcProcessOptions: { get value() { return state.processOptions } },
    getPqcTaskDraftKey: task => `${task.pqcTaskId}:${task.quantitySourceEventId}`, pqcTaskDrafts: {},
    resetPqcBatchSignatureState: noop, pqcSignatureDialogVisible: ref(true),
    savePendingInspectionDrafts: payloads => payloads.map(() => []),
    hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false), payloadLoading: ref(false),
    pqcFields: { capture: () => ({}) }, pqcSubmitResultUncertain: ref(false), pqcSignatureCredentialType: ref('PIN'), pqcSignaturePassword: ref('888888'),
    pqcActionInProgress: ref(false), pqcBatchSignedCount: ref(0), pqcPostSubmitSyncError: ref(''), initialHandoffEpoch: 0, frontlinePagePath: '/pqc',
    approvalInvalidation: { syncSession: () => ({ key: 's' }), isCurrent: key => key === d.approvalInvalidation.syncSession().key,
      captureHandoffSourceSuccess: () => ({ session: { key: 's' } }), publishEdhrSuccess: noop },
    assertPqcFormalSubmissionReady: noop, assertPqcSignatureAndQuantityReady: noop, assertPqcCurrentProcessAllMethodSubmissionReady: noop,
    cloneDeep: structuredClone, buildPqcInspectionSubmitPayloads: () => Array.from({ length: count }, (_, i) => ({ pqcTaskId: 7 + i * 2, activeOrderId: 1, quantitySourceEventId: 2 })),
    pqcMethodKey: (_, p) => String(p.pqcTaskId), pqcMethodWrites: new Set(), pqcMethodReceipts: new Map(), pqcUncertainMethods: new Set(),
    deviceState: state, isFrontlinePqcProcess: p => !!p?.pqcTaskOptions, currentLoginUserId: ref(2), clearFrontlineError: noop,
    showFrontlineError: e => errors.push(String(e)), resolveErrorMessage: e => e.message,
    message: { success: v => success.push(v) }, console: { info: noop, error: (...v) => logs.push(v) },
    ProFeedbackApi: {
      submitFrontlinePqcProcess: async payloads => payloads.map(p => {
        writes.push(structuredClone(p))
        return { pqcTaskId: p.pqcTaskId, pqcEventId: writes.length + 7, signatureId: 55, serverSubmitTime: 100 }
      }),
      submitFrontlinePqcInspection: async p => { writes.push(structuredClone(p)); return { pqcEventId: writes.length + 7 } },
      getPqcProcesses: () => new Promise((resolve, reject) => reads.push({ resolve, reject }))
    },
    route, router: { replace: async v => { routes.push(v) } }, context: {}, isPqcMode: ref(true),
    activePqcTaskOptionId: ref(7), selectedPqcInspectionRuleKey: ref('FIRST')
  }
  d.pqcSuccessfulReturnCleanup = ref(false)
  d.nextPqcProcess = ref(next ? state.processOptions[1] : undefined)
  d.nextTick = nextTick
  d.toRaw = toRaw
  d.handleSelectProcess = async process => {
    navigated.push(process)
    state.selectedProcess = process
    if (navigationError) throw new Error(navigationError)
  }
  const guardSource = fs.readFileSync('src/store/modules/approvalCenterInvalidationState.ts', 'utf8')
  const guardAst = ts.createSourceFile('guard.ts', guardSource, ts.ScriptTarget.Latest, true)
  const guardStmt = guardAst.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(x => x.name.getText(guardAst) === 'createFormalActionGuard'))
  const createGuard = new Function(ts.transpileModule(guardStmt.getText(guardAst).replace(/^export /, ''), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText + ';return createFormalActionGuard')()
  const key = load(['pqcSubmitContextKey'], d).pqcSubmitContextKey
  d.pqcSubmitGuard = createGuard(key)
  watch(key, () => d.pqcSubmitGuard.invalidate(), { flush: 'sync' })
  const update = load(['withPqcTaskOptions', 'updatePqcSubmittedTasksInProcess'], {}).updatePqcSubmittedTasksInProcess
  d.resetPqcSubmissionDrafts = ids => { state.selectedProcess = update(state.selectedProcess, new Set(ids)) }
  const functions = load(['syncPqcSubmissionReceipts', 'syncPqcSubmittedInspectionInBackground'], d, 'let pqcPostSubmitSyncVersion = 0;\n')
  let background
  Object.assign(d, functions, { syncPqcSubmittedInspectionInBackground: (...args) => background = functions.syncPqcSubmittedInspectionInBackground(...args) })
  Object.assign(d, load(['cleanupPqcReturnQueryAfterSubmit', 'describePqcSubmissionIdentity'], d))
  const run = load(['handleConfirmPqcSubmit'], d).handleConfirmPqcSubmit
  const formal = (id = 7, event = 8) => ({ activeOrderId: 1, regulationVersionId: 3, qaProcessId: 4, pqcTaskOptions: [{
    pqcTaskId: id, submittedEventId: event, taskStatus: 'SUBMITTED', submittedInspection: { items: ['formal'] }, submittedContentHash: 'hash'
  }] })
  return { run, errors, logs, success, routes, reads, writes, navigated, state, route, deps: d, formal, background: () => background }
}

test('submission completes and releases locks before background details; no success popup', async () => {
  const h = harness(); await h.run()
  assert.equal(h.reads.length, 1)
  assert.equal(h.deps.payloadLoading.value, false)
  assert.equal(h.deps.pqcActionInProgress.value, false)
  assert.equal(h.deps.pqcMethodWrites.size, 0)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].taskStatus, 'SUBMITTED')
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].submittedEventId, 8)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[1].quantitySourceEventId, 8)
  assert.equal(h.state.processOptions[1].pqcTaskOptions[0].quantitySourceEventId, 8)
  assert.equal(h.success.length, 0)
  h.reads[0].resolve([h.formal()]); await h.background()
  assert.deepEqual(h.state.selectedProcess.pqcTaskOptions[0].submittedInspection, { items: ['formal'] })
})

test('all methods in one process share the pre-submit quantity source', async () => {
  const h = harness({ count: 2 }); await h.run()
  assert.deepEqual(h.writes.map(p => p.quantitySourceEventId), [2, 2])
  assert.equal(h.state.processOptions[1].pqcTaskOptions[0].quantitySourceEventId, 9)
  h.reads[0].resolve([h.formal(), h.formal(9, 9)]); await h.background()
  assert.equal(h.errors.length, 0)
})

test('a review completed during batch signing is visible as soon as receipts are verified', async () => {
  const h = harness({ count: 2 }); await h.run()
  const first = h.formal(7, 8), second = h.formal(9, 9)
  const review = { eventId: 8, reviewStatus: 'APPROVED', reviewSignatureName: '组长', reviewSignedAt: 1000 }
  Object.assign(first.pqcTaskOptions[0], { taskStatus: 'CONFIRMED', currentReviewStatus: 'APPROVED', reviewHistory: [review] })
  Object.assign(second.pqcTaskOptions[0], { currentReviewStatus: 'PENDING', reviewHistory: [] })
  h.reads[0].resolve([second, first]); await h.background()
  const [approved, pending] = h.state.selectedProcess.pqcTaskOptions
  assert.equal(approved.currentReviewStatus, 'APPROVED')
  assert.deepEqual(approved.reviewHistory, [review])
  assert.equal(pending.currentReviewStatus, 'PENDING')
  assert.deepEqual(pending.reviewHistory, [])
})

test('background merge preserves selection, quantity source and the next write context', async () => {
  const h = harness(); await h.run()
  h.deps.activePqcTaskOptionId.value = 9
  const selected = h.state.selectedProcess
  selected.pqcTaskOptions[1].quantitySourceEventId = 20
  h.deps.payloadLoading.value = true
  const isCurrent = h.deps.pqcSubmitGuard.capture()
  h.reads[0].resolve([h.formal()]); await h.background()
  assert.equal(h.state.selectedProcess, selected)
  assert.equal(h.deps.activePqcTaskOptionId.value, 9)
  assert.equal(selected.pqcTaskOptions[1].quantitySourceEventId, 20)
  assert.equal(h.deps.payloadLoading.value, true)
  assert.equal(isCurrent(), true)
  assert.ok(selected.pqcTaskOptions[0].submittedInspection)
})

for (const change of ['order', 'route', 'session']) test('old background result cannot affect new ' + change, async () => {
  const h = harness(); await h.run()
  if (change === 'order') h.state.selectedActiveOrder = { activeOrderId: 2 }
  if (change === 'route') h.route.path = '/other'
  if (change === 'session') h.deps.approvalInvalidation.syncSession = () => ({ key: 'new' })
  h.reads[0].resolve([h.formal()]); await h.background()
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].submittedInspection, undefined)
  assert.equal(h.errors.length, 0)
})

for (const mismatch of [false, true]) test('background ' + (mismatch ? 'receipt mismatch' : 'read failure') + ' is visible without relocking', async () => {
  const h = harness(); await h.run()
  if (mismatch) h.reads[0].resolve([h.formal(7, 99)])
  else h.reads[0].reject(new Error('network'))
  await h.background()
  assert.equal(h.logs.length, 1)
  assert.match(h.deps.pqcPostSubmitSyncError.value, /检验已提交.*核验失败/)
  assert.doesNotMatch(h.deps.pqcPostSubmitSyncError.value, /请刷新/)
  assert.equal(h.errors.length, 0)
  assert.equal(h.deps.payloadLoading.value, false)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].taskStatus, 'SUBMITTED')
})

test('return-task route cleanup does not wait for background read', async () => {
  const h = harness({ returned: true }); await h.run()
  assert.equal(h.routes.length, 1)
  h.reads[0].resolve([h.formal()]); await h.background()
})

test('failed return-task cleanup is reported separately from successful write', async () => {
  const h = harness({ returned: true })
  h.deps.router.replace = async () => new Error('navigation cancelled')
  await h.run()
  assert.match(h.errors[0], /提交已成功.*navigation cancelled/)
  h.reads[0].resolve([h.formal()]); await h.background()
})

test('a newer submission supersedes old background results without restoring the old event', async () => {
  const h = harness(); await h.run()
  const firstBackground = h.background()
  const nextBackground = h.deps.syncPqcSubmittedInspectionInBackground(1, [{ pqcTaskId: 9, pqcEventId: 10 }])
  h.state.selectedProcess.pqcTaskOptions[0].submittedEventId = 11
  h.reads[0].resolve([h.formal()]); await firstBackground
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].submittedInspection, undefined)
  h.reads[1].reject(new Error('new failure')); await nextBackground
  assert.match(h.deps.pqcPostSubmitSyncError.value, /new failure/)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].submittedEventId, 11)
})

test('write failure preserves the pending task and never starts background success processing', async () => {
  const h = harness()
  h.deps.ProFeedbackApi.submitFrontlinePqcInspection = async () => { throw new Error('write rejected') }
  h.deps.recoverPqcSubmitReceiptAfterUncertainError = async () => {}
  const run = load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit
  await run()
  assert.match(h.errors[0], /write rejected/)
  assert.equal(h.reads.length, 0)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].taskStatus, 'PENDING')
  assert.equal(h.deps.payloadLoading.value, false)
  assert.equal(h.deps.pqcMethodReceipts.size, 0)
})

test('a second pending task submits while the first background request is unresolved', async () => {
  const h = harness(); await h.run()
  const first = h.background()
  h.deps.activePqcTaskOptionId.value = 9
  h.deps.buildPqcInspectionSubmitPayloads = () => {
    const task = h.state.selectedProcess.pqcTaskOptions.find(task => task.pqcTaskId === 9)
    return [{ activeOrderId: 1, pqcTaskId: 9, quantitySourceEventId: task.quantitySourceEventId }]
  }
  await load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit()
  assert.equal(h.writes.length, 2)
  assert.equal(h.writes[1].quantitySourceEventId, 8)
  assert.equal(h.reads.length, 2)
  assert.equal(h.deps.payloadLoading.value, false)
  const second = h.background()
  h.reads[1].resolve([h.formal(9, 9)]); await second
  h.reads[0].resolve([h.formal()]); await first
  assert.equal(h.state.selectedProcess.pqcTaskOptions[1].submittedEventId, 9)
  assert.equal(h.errors.length, 0)
})

for (const returned of [false, true]) test(`successful ${returned ? 'returned' : 'ordinary'} inspection advances to the next process before details arrive`, async () => {
  const h = harness({ next: true, returned })
  await h.run()
  assert.equal(h.navigated.length, 1)
  assert.equal(h.navigated[0].qaProcessId, 5)
  assert.equal(h.state.selectedProcess.qaProcessId, 5)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].quantitySourceEventId, 8)
  assert.equal(h.reads.length, 1)
  assert.equal(h.routes.length, returned ? 1 : 0)
  assert.equal(h.deps.pqcSuccessfulReturnCleanup.value, false)
  assert.equal(h.success.length, 0)
  h.reads[0].resolve([h.formal()]); await h.background()
  assert.equal(h.state.selectedProcess.qaProcessId, 5)
})

test('the final process remains selected without wrapping to the first process', async () => {
  const h = harness(); await h.run()
  assert.equal(h.navigated.length, 0)
  assert.equal(h.state.selectedProcess.qaProcessId, 4)
  h.reads[0].resolve([h.formal()]); await h.background()
})

test('failed submission does not advance to the next process', async () => {
  const h = harness({ next: true })
  h.deps.ProFeedbackApi.submitFrontlinePqcInspection = async () => { throw new Error('write rejected') }
  h.deps.recoverPqcSubmitReceiptAfterUncertainError = async () => {}
  await load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit()
  assert.equal(h.navigated.length, 0)
  assert.equal(h.state.selectedProcess.qaProcessId, 4)
  assert.equal(h.reads.length, 0)
})

test('process initialization failure reports the confirmed write and actual switch failure', async () => {
  const h = harness({ next: true, navigationError: 'permission check failed' }); await h.run()
  assert.match(h.errors[0], /检验已提交.*切换下一工序失败.*permission check failed/)
  h.reads[0].resolve([h.formal()]); await h.background()
})

test('late return-route cleanup cannot pull the user back from a new process', async () => {
  const h = harness({ returned: true, next: true })
  let finish
  h.deps.router.replace = () => new Promise(resolve => { finish = resolve })
  const submission = h.run()
  await new Promise(resolve => setImmediate(resolve))
  h.state.selectedProcess = { qaProcessId: 99, pqcTaskOptions: [] }
  finish(); await submission
  assert.equal(h.navigated.length, 0)
  assert.equal(h.state.selectedProcess.qaProcessId, 99)
  h.reads[0].resolve([h.formal()]); await h.background()
})

test('successful return-route cleanup preserves selection; other route changes still reset normally', async () => {
  const statement = ast.statements.find(s => ts.isExpressionStatement(s) && ts.isCallExpression(s.expression) &&
    s.expression.expression.getText(ast) === 'watch' && s.expression.arguments[0].getText(ast) === '() => [route.path, JSON.stringify(route.query)]')
  const code = ts.transpileModule(statement.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  let callback, resets = 0
  const flag = ref(true), route = { path: '/pqc', query: {} }
  new Function('watch', 'initialHandoffPageMounted', 'pqcSuccessfulReturnCleanup', 'route', 'frontlinePagePath', 'clearFrontlineEntryState', 'hasReturnNotification', 'deactivatedPqcRouteFullPath', code)(
    (_, cb) => { callback = cb }, true, flag, route, '/pqc', () => resets++, ref(true), undefined)
  await callback()
  assert.equal(resets, 0)
  route.query = { returnTaskId: 'other' }
  await callback()
  assert.equal(resets, 1)
})
