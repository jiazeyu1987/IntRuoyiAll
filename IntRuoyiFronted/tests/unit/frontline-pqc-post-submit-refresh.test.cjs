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
  const task = id => ({ pqcTaskId: id, taskStatus: 'PENDING', inspectionRuleKey: 'FIRST', quantitySourceEventId: 2, regulationVersionId: 3, qaProcessId: 4 })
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
    pqcFields: { capture: () => ({}) }, pqcSubmitResultUncertain: ref(false), pqcSignaturePassword: ref('193742'),
    pqcActionInProgress: ref(false), pqcBatchSignedCount: ref(0), pqcPostSubmitSyncError: ref(''), initialHandoffEpoch: 0, frontlinePagePath: '/pqc',
    approvalInvalidation: { syncSession: () => ({ key: 's' }), isCurrent: key => key === d.approvalInvalidation.syncSession().key,
      captureHandoffSourceSuccess: () => ({ session: { key: 's' } }), publishEdhrSuccess: noop },
    assertPqcFormalSubmissionReady: noop, assertPqcSignatureAndQuantityReady: noop, assertPqcCurrentProcessAllMethodSubmissionReady: noop,
    cloneDeep: structuredClone, buildPqcInspectionSubmitPayloads: () => Array.from({ length: count }, (_, i) => ({ pqcTaskId: 7 + i * 2, activeOrderId: 1, quantitySourceEventId: 2, regulationVersionId: 3, qaProcessId: 4 })),
    pqcMethodKey: (_, p) => String(p.pqcTaskId), pqcMethodWrites: new Set(), pqcMethodReceipts: new Map(), pqcUncertainMethods: new Set(),
    deviceState: state, isFrontlinePqcProcess: p => !!p?.pqcTaskOptions, currentLoginUserId: ref(2), clearFrontlineError: noop,
    showFrontlineError: e => errors.push(String(e)), resolveErrorMessage: e => e.message,
    clearInactivePqcOrder: () => false,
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
  d.activeOrderSelectionRequestId = 1
  d.pqcTouchedTaskIds = new Set()
  d.activePqcResultDetail = ref()
  d.pqcBatchSelectedTaskIds = ref([])
  d.clearPqcLocalTaskData = ids => { d.cleared = ids }
  d.closePqcInspectionRowResultDetail = () => { d.activePqcResultDetail.value = undefined }
  d.invalidatePqcSubmitContext = () => {
    d.pqcSignatureDialogVisible.value = d.payloadLoading.value = d.pqcActionInProgress.value = false
    d.pqcSignaturePassword.value = ''
    d.pqcSubmitGuard.invalidate()
  }
  d.latestProcesses = async () => state.processOptions
  Object.assign(d, load(['withPqcTaskOptions', 'applyPqcTaskLocks', 'refreshPqcTaskLocks', 'verifyPendingPqcSubmission'],
    { ...d, ProFeedbackApi: { getPqcProcesses: (...args) => d.latestProcesses(...args) } },
    'let pqcLockReadVersion = 0;\n'))
  watch(key, () => d.invalidatePqcSubmitContext(), { flush: 'sync' })
  const update = load(['withPqcTaskOptions', 'updatePqcSubmittedTasksInProcess'], {}).updatePqcSubmittedTasksInProcess
  d.resetPqcSubmissionDrafts = (ids, receipts, name) => {
    state.selectedProcess = update(state.selectedProcess, new Set(ids), new Map(receipts.map(r => [r.pqcTaskId, r])), name)
  }
  const functions = load(['syncPqcSubmissionReceipts', 'syncPqcSubmittedInspectionInBackground'], d, 'let pqcPostSubmitSyncVersion = 0;\n')
  let background
  Object.assign(d, functions, { syncPqcSubmittedInspectionInBackground: (...args) => background = functions.syncPqcSubmittedInspectionInBackground(...args) })
  Object.assign(d, load(['cleanupPqcReturnQueryAfterSubmit', 'describePqcSubmissionIdentity'], d))
  const run = load(['handleConfirmPqcSubmit'], d).handleConfirmPqcSubmit
  const formal = (id = 7, event = 8) => ({ activeOrderId: 1, regulationVersionId: 3, qaProcessId: 4, pqcTaskOptions: [{
    pqcTaskId: id, submittedEventId: event, taskStatus: 'SUBMITTED', submittedInspection: { items: ['formal'] }, submittedContentHash: 'hash'
  }] })
  const reopenSignature = () => {
    d.pqcSignatureDialogVisible.value = true
    d.pqcSignaturePassword.value = '123456'
  }
  return { run, reopenSignature, errors, logs, success, routes, reads, writes, navigated, state, route, deps: d, formal, background: () => background }
}

for (const taskStatus of ['SUBMITTED', 'CONFIRMED']) test(taskStatus + ' by another inspector locks both snapshots and stops the entire signature', async () => {
  const h = harness({ count: 2 })
  h.state.selectedProcess = structuredClone(toRaw(h.state.processOptions[0]))
  const record = h.formal()
  Object.assign(record.pqcTaskOptions[0], {
    taskStatus, submittedByName: '检验员甲', submittedById: 18, submittedAt: 1234,
    submittedInspection: { actualInspectionQuantity: 2, scrapQuantity: 0, items: [{ itemCode: 'A', sampleValues: ['合格', '不合格'] }] }
  })
  h.deps.latestProcesses = async () => [record, h.state.processOptions[1]]
  h.deps.activePqcResultDetail.value = { taskOption: h.state.selectedProcess.pqcTaskOptions[0] }
  await h.run()
  assert.equal(h.writes.length, 0)
  assert.equal(h.deps.pqcSignatureDialogVisible.value, false)
  assert.equal(h.deps.activePqcResultDetail.value, undefined)
  assert.equal(h.deps.payloadLoading.value, false)
  assert.deepEqual(h.deps.cleared, [7])
  assert.match(h.errors[0], /已显示原检验结果和签名/)
  for (const process of [h.state.selectedProcess, h.state.processOptions[0]]) {
    const [signed, pending] = process.pqcTaskOptions
    assert.equal(signed.taskStatus, taskStatus)
    assert.equal(process.taskSummary.pendingCount, 1)
    const rows = [signed, pending].map((taskOption, i) => ({ rowKey: String(i), item: { key: 'A', type: 'choice' }, process, taskOption }))
    const view = load(['isPqcInspectionRowEditable', 'isPqcEquipmentSelectionReadonly', 'getPqcDisplayedPieceValues', 'pqcSignatureGroups'], {
      computed: require('vue').computed, pqcRouteInspectionRows: ref(rows), isSameProcess: (a, b) => a === b,
      toDateTimeValue: value => new Date(value)
    })
    assert.equal(view.isPqcInspectionRowEditable(rows[0]), false)
    assert.equal(view.isPqcEquipmentSelectionReadonly(rows[0]), true)
    assert.equal(view.isPqcInspectionRowEditable(rows[1]), true)
    assert.deepEqual(view.getPqcDisplayedPieceValues(rows[0].item, signed), ['合格', '不合格'])
    const group = view.pqcSignatureGroups.value.get('0')
    assert.deepEqual([...group.pendingTasks.keys()], [9])
    assert.equal(group.signers.get(18).name, '检验员甲')
    assert.equal(group.signers.get(18).at.getTime(), 1234)
  }
})

test('switching to a completed process opens its signed record and releases navigation', async () => {
  const h = harness()
  const checking = ref()
  const { checkPqcProcessSelection } = load(['checkPqcProcessSelection'], {
    ...h.deps, pqcCheckingProcess: checking, processSelectionRequestId: 5,
    isSameProcess: (a, b) => a.qaProcessId === b.qaProcessId
  })
  const process = h.state.processOptions[1]
  const latest = h.formal(10)
  latest.qaProcessId = process.qaProcessId
  h.deps.latestProcesses = async () => [latest]
  const pending = checkPqcProcessSelection(process, 5)
  assert.equal(checking.value, 5)
  const result = await pending
  assert.equal(result.taskSummary.pendingCount, 0)
  assert.equal(result.pqcTaskOptions[0].submittedEventId, 8)
  assert.equal(checking.value, undefined)
  assert.equal(h.writes.length, 0)
})

test('visible-page polling locks a signed task, skips hidden and busy pages and never overlaps', async () => {
  const h = harness()
  const doc = { visibilityState: 'hidden' }
  const busy = ref(false)
  const { pollPqcTaskLocks } = load(['pollPqcTaskLocks'], {
    ...h.deps, document: doc, deactivatedPqcRouteFullPath: undefined, pqcActiveOrderRefreshPromise: undefined,
    isPqcInteractionPending: busy, pqcBatchSignatureValidating: ref(false)
  }, 'let pqcLockPollRunning = false;')
  const requests = []
  h.deps.latestProcesses = () => new Promise(resolve => requests.push(resolve))
  await pollPqcTaskLocks()
  doc.visibilityState = 'visible'
  busy.value = true
  await pollPqcTaskLocks()
  assert.equal(requests.length, 0)
  busy.value = false
  const pending = pollPqcTaskLocks()
  await pollPqcTaskLocks()
  assert.equal(requests.length, 1)
  requests[0]([h.formal()])
  await pending
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].taskStatus, 'SUBMITTED')
  assert.equal(h.deps.pqcSignatureDialogVisible.value, false)
  assert.equal(h.writes.length, 0)
})

test('a failed status read blocks the signature without clearing any pending data', async () => {
  const h = harness()
  h.deps.latestProcesses = async () => { throw new Error('读取失败') }
  await h.run()
  assert.match(h.errors[0], /无法核对最新检验记录.*读取失败/)
  assert.equal(h.deps.pqcSignatureDialogVisible.value, false)
  assert.equal(h.deps.cleared, undefined)
  assert.equal(h.writes.length, 0)
  assert.equal(h.deps.pqcMethodWrites.size, 0)
})

test('late status response after switching orders is discarded', async () => {
  const h = harness()
  let finish
  h.deps.latestProcesses = () => new Promise(resolve => { finish = resolve })
  const pending = h.run()
  h.state.selectedActiveOrder = { activeOrderId: 2 }
  finish([h.formal()])
  await pending
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].taskStatus, 'PENDING')
  assert.equal(h.writes.length, 0)
  assert.deepEqual(h.errors, [])
})

test('a concurrent signature after the precheck refreshes immediately without crediting this inspector', async () => {
  const h = harness()
  let checked = 0
  h.deps.latestProcesses = async () => ++checked === 1 ? h.state.processOptions : [h.formal()]
  h.deps.ProFeedbackApi.submitFrontlinePqcInspection = async () => { throw Object.assign(new Error('已提交'), { code: 1040506109 }) }
  h.deps.recoverPqcSubmitReceiptAfterUncertainError = async () => false
  await load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit()
  assert.equal(checked, 2)
  assert.equal(h.state.selectedProcess.pqcTaskOptions[0].submittedEventId, 8)
  assert.equal(h.deps.pqcMethodReceipts.size, 0)
  assert.equal(h.deps.payloadLoading.value, false)
  assert.equal(h.navigated.length, 0)
})

test('unmodified pending quantities can advance while edited and changed quantities require confirmation', async () => {
  const h = harness()
  h.deps.pqcSignatureDialogVisible.value = false
  h.deps.pqcTouchedTaskIds.add(9)
  const tasks = h.state.processOptions.flatMap(p => p.pqcTaskOptions)
  const latest = tasks.map(task => ({ ...task, quantitySourceEventId: 8 }))
  latest[2].inspectionTotal = 99
  h.deps.applyPqcTaskLocks(1, new Map(latest.map(task => [task.pqcTaskId, task])))
  assert.deepEqual(tasks.map(t => t.quantitySourceEventId), [8, 2, 2])
  h.reopenSignature()
  await h.run()
  assert.equal(h.writes.length, 0)
  assert.match(h.errors[0], /核对生产数量/)
})

test('a manually entered production total remains valid when its source is unchanged', async () => {
  const h = harness()
  const payload = { ...h.deps.buildPqcInspectionSubmitPayloads()[0], inspectionTotal: 40 }
  h.state.selectedProcess.pqcTaskOptions[0].inspectionTotal = 40
  const latest = h.state.processOptions.map(process => structuredClone(toRaw(process)))
  latest[0].pqcTaskOptions[0].inspectionTotal = 30
  h.deps.latestProcesses = async () => latest
  assert.equal(await h.deps.verifyPendingPqcSubmission([payload], () => true), true)
  latest[0].pqcTaskOptions[0].dailyProductionQuantity = 20
  await assert.rejects(h.deps.verifyPendingPqcSubmission([payload], () => true), /当日报工已变化，请刷新订单并核对产量/)
})

for (const changed of [true, false]) test('a returned task requires its original revision, changed=' + changed, async () => {
  const h = harness()
  const task = h.state.selectedProcess.pqcTaskOptions[0]
  task.returnedSubmission = { row: { rejectedReviewId: 77, expectedRevisionId: 5 } }
  h.reopenSignature()
  h.deps.latestProcesses = async () => [{ activeOrderId: 1, pqcTaskOptions: [
    { ...task, returnedSubmission: { row: { rejectedReviewId: 77, expectedRevisionId: changed ? 6 : 5 } } }
  ] }]
  h.deps.submitReturnedPqcInspection = async returned => { h.writes.push(returned.row); return { eventId: 8 } }
  await load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit()
  assert.equal(h.writes.length, changed ? 0 : 1)
  if (changed) assert.match(h.errors[0], /退回轮次已变化/)
  else {
    assert.equal(h.writes[0].rejectedReviewId, 77)
    h.reads[0].resolve([h.formal()]); await h.background()
  }
})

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

for (const count of [1, 2]) test('selected time survives the receipt and the formal refresh, tasks=' + count, async () => {
  const h = harness({ count })
  const selected = '2026-12-28T23:59:58'
  h.deps.pqcFields.capture = () => ({ signatureBusinessOccurredAt: selected })
  await h.run()
  const tasks = h.state.selectedProcess.pqcTaskOptions.slice(0, count)
  assert.deepEqual(tasks.map(task => task.businessOccurredAt), Array(count).fill(selected))
  const records = tasks.map(task => {
    const record = h.formal(task.pqcTaskId, task.submittedEventId)
    Object.assign(record.pqcTaskOptions[0], { submittedAt: '2026-12-29T10:01:02', businessOccurredAt: selected })
    return record
  })
  h.reads[0].resolve(records)
  await h.background()
  assert.equal(h.deps.pqcPostSubmitSyncError.value, '')
  for (const task of tasks) {
    assert.equal(task.businessOccurredAt, selected)
    assert.equal(task.submittedAt, '2026-12-29T10:01:02')
  }
})

test('a returned inspection never carries the old selected time into a new signature', async () => {
  const h = harness()
  const task = h.state.selectedProcess.pqcTaskOptions[0]
  Object.assign(task, { submittedAt: 1234, businessOccurredAt: '2026-12-27T09:00:00',
    returnedSubmission: { row: { rejectedReviewId: 77, expectedRevisionId: 5 } } })
  h.deps.submitReturnedPqcInspection = async () => ({ eventId: 8 })
  await load(['handleConfirmPqcSubmit'], h.deps).handleConfirmPqcSubmit()
  const signed = h.state.selectedProcess.pqcTaskOptions[0]
  assert.equal(signed.businessOccurredAt, undefined)
  const record = h.formal()
  record.pqcTaskOptions[0].businessOccurredAt = '2026-12-28T15:30:00'
  h.reads[0].resolve([record])
  await h.background()
  assert.equal(signed.businessOccurredAt, '2026-12-28T15:30:00')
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
  h.reopenSignature()
  h.deps.buildPqcInspectionSubmitPayloads = () => {
    const task = h.state.selectedProcess.pqcTaskOptions.find(task => task.pqcTaskId === 9)
    return [{ activeOrderId: 1, pqcTaskId: 9, regulationVersionId: 3, qaProcessId: 4, quantitySourceEventId: task.quantitySourceEventId }]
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
