import test from 'node:test'
import { isUncertainWrite, batchInterruption } from '../src/views/mes/pro/feedback/frontlineRecovery.ts'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { stripTypeScriptTypes } from 'node:module'
import { runInNewContext } from 'node:vm'
import { computed, reactive, ref, watch } from 'vue'
import { parsePositiveRouteQueryId } from '../src/utils/routeQueryId.ts'
import cloneDeep from 'lodash-es/cloneDeep.js'
import { createFormalActionGuard, createApprovalListLoader } from '../src/store/modules/approvalCenterInvalidationState.ts'

const frontlineFile = 'feedback/FrontlineFixedTemplatePanel.vue'
const source = file => readFileSync(new URL(`../src/views/mes/pro/${file}`, import.meta.url), 'utf8')
const declaration = (file, name, nextName) => {
  const text = source(file)
  const start = text.indexOf(`const ${name} =`)
  const end = text.indexOf(`const ${nextName} =`, start)
  assert.ok(start >= 0 && end > start, name)
  return text.slice(start, end)
}
const evaluate = (text, dependencies) => {
  const context = { ...dependencies }
  runInNewContext(stripTypeScriptTypes(text), context)
  return context
}
const deferred = () => {
  let resolve, reject
  const promise = new Promise((a, b) => { resolve = a; reject = b })
  return { promise, resolve, reject }
}
const tick = () => new Promise(resolve => setImmediate(resolve))
const timeout = () => ({ isAxiosError: true, code: 'ECONNABORTED', message: 'timed out' })
const receipt = task => ({ pqcTaskId: task, pqcEventId: task + 100, signatureId: task + 200 })
const frontlineFixture = () => {
  let sessionKey = 'tenant-1:user-1:1'
  const route = { fullPath: '/frontline/pqc?activeOrderId=11' }
  const taskOptions = [1, 2].map(pqcTaskId => ({ pqcTaskId, regulationVersionId: 31, qaProcessId: 20 + pqcTaskId, taskStatus: 'PENDING',
    inspectionRuleKey: 'FIRST', inspectionType: 'FIRST', businessDate: '2026-10-07', shiftCode: 'DAY',
    roundNo: 1, inspectionItems: [{ itemCode: `METHOD-${pqcTaskId}` }] }))
  const deviceState = { selectedActiveOrder: { activeOrderId: 11, workOrderId: 12 },
    selectedProcess: { activeOrderId: 11, routeId: 13, qaProcessId: 21, pqcTaskOptions: taskOptions },
    selectedEmployee: { userId: 41, systemUserId: 42 } }
  const domainContext = { routeId: 13, routeProcessId: 14, processId: 15, actualEmployeeId: 41 }
  const notices = [], events = [], writes = [], resets = []
  const hooks = {}
  let reader = async () => undefined
  let writer = async payload => receipt(payload.pqcTaskId)
  const payloads = taskOptions.map(option => ({ activeOrderId: 11, pqcTaskId: option.pqcTaskId,
    regulationVersionId: 31, qaProcessId: option.pqcTaskId === 1 ? 21 : 22, actualEmployeeId: 41, signaturePassword: 'original-password',
    rawPayload: reactive({ method: { field: 'original' } }) }))
  const runtime = evaluate(
    declaration(frontlineFile, 'pqcSubmitContextKey', 'isSubmitBlocked')
    + declaration(frontlineFile, 'recoverPqcSubmitReceiptAfterUncertainError', 'syncPqcSubmissionReceipts')
    + declaration(frontlineFile, 'handleConfirmPqcSubmit', 'assertFormalPayloadContext')
    + '\nglobalThis.api = { handleConfirmPqcSubmit, recoverPqcSubmitReceiptAfterUncertainError, pqcSubmitContextKey, invalidatePqcSubmitContext, pqcMethodKey, pqcMethodReceipts, pqcUncertainMethods, pqcMethodWrites, pqcSubmitGuard, pqcActionInProgress }', {
      ref: value => ({ value }), createFormalActionGuard, cloneDeep,
      pqcFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-10-07T12:13:14' }) },
      pqcRouteContextFullPath: { get value() { return route.fullPath } },
      window: { clearInterval() {} }, pqcLockTimer: 1, pqcLockReadVersion: 0, pqcPostSubmitSyncVersion: 0,
      pqcRowSignatureTaskId: {}, pqcBatchSignatureTaskIds: { value: [] }, pqcBatchSignedCount: { value: 0 },
      pqcBatchSignatureValidating: {}, pqcBatchSelectedTaskIds: {}, pqcBatchSelectedProcessCount: {},
      pqcBatchSelectionMode: {}, pqcInspectionTableRef: {}, nextPqcProcess: {}, isUncertainWrite, batchInterruption,
      allSwitchablePqcProcessOptions: { value: [deviceState.selectedProcess] },
      verifyPendingPqcSubmission: async (payloads, current) => current() && payloads.every(payload =>
        taskOptions.some(task => task.pqcTaskId === payload.pqcTaskId && task.qaProcessId === payload.qaProcessId &&
          task.taskStatus === 'PENDING')),
      savePendingInspectionDrafts: inputs => inputs.map(() => []),
      resetPqcBatchSignatureState() {}, syncPqcSubmissionReceipts() {}, syncPqcSubmittedInspectionInBackground() {},
      cleanupPqcReturnQueryAfterSubmit() {}, describePqcSubmissionIdentity: payload => payload.pqcTaskId,
      FRONTLINE_PQC_RESULTS: { DETECTION_FAILED: 'DETECTION_FAILED' },
      watch: (key, invalidate, options) => { hooks.watch = { key, invalidate, options } },
      onBeforeUnmount: invalidate => { hooks.unmount = invalidate },
      onDeactivated: invalidate => { hooks.deactivate = invalidate },
      route, deviceState, context: domainContext, isPqcMode: { value: true },
      activePqcTaskOptionId: { value: 1 }, selectedPqcInspectionRuleKey: { value: 'FIRST' },
      isFrontlinePqcProcess: process => Boolean(process?.qaProcessId),
      approvalInvalidation: {
        syncSession: () => ({ key: sessionKey }),
        captureHandoffSourceSuccess: (type, id) => ({ session: { key: sessionKey }, type, id }),
        publishEdhrSuccess: event => events.push(event)
      },
      hasReturnNotification: { value: false }, isInitialHandoffBlocked: { value: false },
      payloadLoading: { value: false }, pqcSubmitResultUncertain: { value: false },
      pqcSignaturePassword: { value: 'original-password' }, pqcSignatureDialogVisible: { value: true },
      assertPqcFormalSubmissionReady: () => {}, assertPqcSignatureAndQuantityReady: () => {},
      assertPqcCurrentProcessAllMethodSubmissionReady: () => {}, buildPqcInspectionSubmitPayloads: () => payloads,
      ProFeedbackApi: {
        submitFrontlinePqcInspection: (payload, options) => {
          assert.equal(options.signatureFields.signatureBusinessOccurredAt, '2026-10-07T12:13:14')
          writes.push(payload)
          return writer(payload)
        },
        getFrontlinePqcSubmitReceipt: input => reader(input)
      },
      frontlineErrorMessage: { value: '' },
      showFrontlineError: error => {
        runtime.frontlineErrorMessage.value = String(error.message || error)
        notices.push(runtime.frontlineErrorMessage.value)
      },
      clearFrontlineError: () => {
        if (runtime.frontlineErrorMessage.value) notices.push('clear')
        runtime.frontlineErrorMessage.value = ''
      },
      resetPqcSubmissionDrafts: ids => resets.push(Array.from(ids)),
      message: { success: text => notices.push(text) }, resolveErrorMessage: error => error.message,
      isAxiosError: error => error.isAxiosError === true
    })
  return { ...runtime.api, runtime, route, deviceState, domainContext, payloads, notices, events, writes, resets, hooks,
    setWriter: fn => { writer = fn }, setReader: fn => { reader = fn },
    setSession: value => { sessionKey = value },
    seedNewUi: () => {
      runtime.pqcSignaturePassword.value = 'new-password'
      runtime.payloadLoading.value = true
      runtime.pqcSignatureDialogVisible.value = true
    } }
}

for (const [name, switchContext] of [
  ['full route', f => { f.route.fullPath += '&new=1' }],
  ['active order', f => { f.deviceState.selectedActiveOrder.activeOrderId = 99 }],
  ['work order', f => { f.deviceState.selectedActiveOrder.workOrderId = 99 }],
  ['process', f => { f.deviceState.selectedProcess.qaProcessId = 99 }],
  ['employee', f => { f.deviceState.selectedEmployee.userId = 99 }],
  ['formal context', f => { f.domainContext.actualEmployeeId = 99 }],
  ['selected task', f => { f.runtime.activePqcTaskOptionId.value = 2 }],
  ['method set', f => { f.deviceState.selectedProcess.pqcTaskOptions[0].inspectionItems[0].itemCode = 'changed' }],
  ['session', f => f.setSession('tenant-2:user-2:2')],
  ['deactivation', f => f.hooks.deactivate()],
  ['unmount', f => f.hooks.unmount()]
]) {
  test(`actual multi-method PQC stops further writes and isolates old success after ${name}`, async () => {
    const f = frontlineFixture(), first = deferred()
    f.setWriter(() => first.promise)
    const pending = f.handleConfirmPqcSubmit()
    await tick()
    assert.equal(f.writes.length, 1)
    switchContext(f)
    f.seedNewUi()
    first.resolve(receipt(1))
    await pending
    assert.equal(f.writes.length, 1)
    assert.equal(f.events.length, 1)
    assert.equal(f.events[0].session.key, 'tenant-1:user-1:1')
    assert.equal(f.events[0].id, 1)
    assert.equal(f.runtime.pqcSignaturePassword.value, 'new-password')
    assert.equal(f.runtime.payloadLoading.value, true)
    assert.equal(f.runtime.pqcSignatureDialogVisible.value, true)
    assert.equal(f.resets.length, 0)
    assert.equal(f.notices.length, 0)
    assert.equal(f.pqcMethodReceipts.size, 1)
    assert.equal(f.pqcMethodWrites.size, 0)
  })
}
test('actual PQC payloads are detached from Vue reactive drafts across method awaits', async () => {
  const f = frontlineFixture(), first = deferred()
  f.setWriter(payload => payload.pqcTaskId === 1 ? first.promise : Promise.resolve(receipt(2)))
  const pending = f.handleConfirmPqcSubmit()
  f.payloads[1].rawPayload.method.field = 'edited'
  first.resolve(receipt(1))
  await pending
  assert.equal(f.writes[1].rawPayload.method.field, 'original')
  assert.equal(f.events.length, 2)
  assert.equal(f.resets.length, 1)
})
test('actual PQC registered context watcher revokes an attempt even after returning to its original route', async () => {
  const f = frontlineFixture(), first = deferred()
  f.setWriter(() => first.promise)
  const pending = f.handleConfirmPqcSubmit()
  await tick()
  assert.equal(f.hooks.watch.options.flush, 'sync')
  f.route.fullPath += '&away=1'
  f.hooks.watch.invalidate()
  f.route.fullPath = '/frontline/pqc?activeOrderId=11'
  f.hooks.watch.invalidate()
  f.seedNewUi()
  first.resolve(receipt(1))
  await pending
  assert.equal(f.writes.length, 1)
  assert.equal(f.events.length, 1)
  assert.equal(f.runtime.pqcSignaturePassword.value, 'new-password')
  assert.equal(f.runtime.payloadLoading.value, true)
  assert.equal(f.resets.length, 0)
  assert.equal(f.notices.length, 0)
})
test('actual PQC duplicates are locked, and partial success is never written again after another method fails', async () => {
  const f = frontlineFixture(), first = deferred()
  f.setWriter(payload => payload.pqcTaskId === 1 ? first.promise : Promise.reject(Error('method two rejected')))
  const pending = f.handleConfirmPqcSubmit()
  await f.handleConfirmPqcSubmit()
  assert.equal(f.writes.length, 1)
  first.resolve(receipt(1))
  await pending
  assert.equal(f.events.length, 1)
  assert.deepEqual(f.resets, [[1]])
  assert.match(f.notices[0], /已确认提交 1 项.*method two rejected/)
  f.runtime.pqcSignaturePassword.value = 'retry-password'
  f.setWriter(async payload => receipt(payload.pqcTaskId))
  await f.handleConfirmPqcSubmit()
  assert.deepEqual(f.writes.map(payload => payload.pqcTaskId), [1, 2, 2])
  assert.equal(f.events.length, 2)
})
for (const recovery of ['success', 'failure']) {
  test(`actual uncertain PQC receipt ${recovery} after a context switch cannot edit the new UI or prove success`, async () => {
    const f = frontlineFixture(), read = deferred()
    f.setWriter(async () => { throw timeout() })
    f.setReader(() => read.promise)
    const pending = f.handleConfirmPqcSubmit()
    await tick()
    assert.equal(f.runtime.pqcSubmitResultUncertain.value, true)
    f.route.fullPath += '&changed=1'
    f.invalidatePqcSubmitContext()
    f.seedNewUi()
    if (recovery === 'success') read.resolve(receipt(1))
    else read.reject(Error('late read failure'))
    await pending
    assert.equal(f.events.length, 0)
    assert.equal(f.notices.length, 0)
    assert.equal(f.runtime.pqcSignaturePassword.value, 'new-password')
    assert.equal(f.runtime.payloadLoading.value, true)
    assert.equal(f.pqcUncertainMethods.size, 1)
    f.route.fullPath = '/frontline/pqc?activeOrderId=11'
    f.runtime.payloadLoading.value = false
    f.runtime.pqcSignaturePassword.value = 'retry'
    await f.handleConfirmPqcSubmit()
    assert.equal(f.writes.length, 1)
    assert.equal(f.runtime.pqcSubmitResultUncertain.value, true)
  })
}
test('actual PQC structured timeout while stale records uncertainty without a GET or late error', async () => {
  const f = frontlineFixture(), write = deferred()
  let reads = 0
  f.setWriter(() => write.promise)
  f.setReader(async () => { reads++; return receipt(1) })
  const pending = f.handleConfirmPqcSubmit()
  await tick()
  f.setSession('new-session')
  f.seedNewUi()
  write.reject(timeout())
  await pending
  assert.equal(reads, 0)
  assert.equal(f.events.length, 0)
  assert.equal(f.pqcUncertainMethods.size, 1)
  assert.equal(f.notices.length, 0)
  assert.equal(f.runtime.payloadLoading.value, true)
})
test('actual PQC explicit response failure does not recover, publish, or continue other methods', async () => {
  const f = frontlineFixture()
  let reads = 0
  f.setWriter(async () => { throw { ...timeout(), response: { status: 403 } } })
  f.setReader(async () => { reads++; return receipt(1) })
  await f.handleConfirmPqcSubmit()
  assert.equal(reads, 0)
  assert.equal(f.events.length, 0)
  assert.equal(f.writes.length, 1)
  assert.equal(f.pqcUncertainMethods.size, 0)
  assert.match(f.notices[0], /timed out/)
})
test('actual PQC late explicit failure cannot change a new context or continue methods', async () => {
  const f = frontlineFixture(), write = deferred()
  let reads = 0
  f.setWriter(() => write.promise)
  f.setReader(async () => { reads++; return receipt(1) })
  const pending = f.handleConfirmPqcSubmit()
  await tick()
  f.route.fullPath += '&changed=1'
  f.seedNewUi()
  write.reject({ ...timeout(), response: { status: 403 } })
  await pending
  assert.equal(reads, 0)
  assert.equal(f.events.length, 0)
  assert.equal(f.writes.length, 1)
  assert.equal(f.notices.length, 0)
  assert.equal(f.runtime.pqcSignaturePassword.value, 'new-password')
  assert.equal(f.runtime.payloadLoading.value, true)
  assert.equal(f.runtime.pqcSignatureDialogVisible.value, true)
  assert.equal(f.pqcMethodWrites.size, 0)
})
test('actual PQC receipt read cannot prove the attempt even in the same original context', async () => {
  const f = frontlineFixture()
  f.setWriter(async () => { throw timeout() })
  f.setReader(async () => receipt(1))
  await f.handleConfirmPqcSubmit()
  assert.equal(f.events.length, 0)
  assert.equal(f.runtime.pqcSubmitResultUncertain.value, true)
  assert.match(f.notices[0], /查到以前的检验记录，但无法确认本次是否提交成功/)
  await f.handleConfirmPqcSubmit()
  assert.equal(f.writes.length, 1)
})

// REVIEW_IN_MODULE opens the approval detail. The retired board no longer signs from a list row.
const centerFile = '../../approval-center/index.vue'
const detailFile = 'edhr/ApprovalDetailPage.vue'
const taskId = '9223372036854775806'
const taskQuery = { id: '22', workTaskId: taskId }
const detailPath = '/mes/pro/feedback/edhr-approval/detail'

test('candidate review opens the formal approval task without a list-side write', () => {
  const locations = []
  const f = evaluate(
    declaration(centerFile, 'isDccModuleHandlingAction', 'resolveViewDisabledReason')
    + declaration(centerFile, 'canReview', 'resetReviewRequestContext')
    + '\nglobalThis.open = openReviewAction', {
      queryParams: { viewType: 'TODO' }, bpmMissingPermissionReason: () => '',
      DCC_OFFLINE_TRAINING_RECORD: 'DCC_OFFLINE_TRAINING_RECORD',
      router: { push: location => locations.push(location) }, openReviewDialog: assert.fail
    })
  f.open({ moduleCode: 'EDHR', sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: taskId,
    availableActions: ['REVIEW_IN_MODULE', 'PROCESS_IN_MODULE'],
    decisionDetailRoute: detailPath, decisionDetailQuery: taskQuery })
  assert.equal(locations.length, 1)
  assert.equal(locations[0].path, detailPath)
  assert.deepEqual({ ...locations[0].query }, taskQuery)
})

const candidateFixture = () => {
  const session = ref('original-session')
  const route = reactive({ fullPath: detailPath + '?id=22&workTaskId=' + taskId, query: { ...taskQuery } })
  const hooks = {}, notices = [], events = [], writes = [], reads = []
  const write = deferred(), read = deferred()
  const row = { id: 22, executionId: 22, workTaskId: taskId, taskType: 'REVIEW', status: 1,
    canApprove: true, signatureCellKey: 'cell-1', bpmTaskId: 'bpm-1', processInstanceId: 'instance-1',
    approvalSnapshotId: 33, approvalSnapshotHash: 'hash-1', executionSnapshotJson: '{}' }
  const runtime = evaluate(
    declaration(detailFile, 'loading', 'resolveApprovalTaskKind')
    + declaration(detailFile, 'requiredDetailError', 'canApprove')
    + declaration(detailFile, 'resolveApproveSuccessMessage', 'loadArchive')
    + 'let approvalDetailReadGeneration = 0;\n'
    + declaration(detailFile, 'loadDetail', 'openArchiveGenerateDialog')
    + '\nglobalThis.api = { detail, loading, loadError, actionError, actionLoading, actionDialogVisible, actionForm, openActionDialog, submitAction }', {
      route, ref, reactive, computed, watch, createFormalActionGuard, parsePositiveRouteQueryId,
      onDeactivated: callback => { hooks.deactivate = callback },
      onBeforeUnmount: callback => { hooks.unmount = callback },
      hasApprovePermission: ref(true), actionFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-10-07T12:13:14' }) },
      EDHR_EXECUTION_STATUS: { SUBMITTED: 1 }, EDHR_APPROVAL_ACTION_RESULT_TYPE: { REVIEW_INTERMEDIATE: 'REVIEW_INTERMEDIATE' },
      approvalInvalidation: {
        syncSession: () => ({ key: session.value }), isCurrent: key => session.value === key,
        captureEdhrSuccess: identity => ({ session: { key: session.value }, identity }),
        publishEdhrSuccess: event => events.push(event)
      },
      approveEdhrExecution: (payload, options) => { writes.push({ payload, options }); return write.promise },
      getEdhrApprovalDetail: (id, workTaskId, bpmTaskId, options) => {
        reads.push({ id, workTaskId, options })
        return read.promise
      },
      getEdhrTrackingTimeline: async () => [], getEdhrExecutionSignaturePage: async () => ({ list: [] }),
      loadArchive: async () => {}, resolveErrorMessage: error => error.message,
      message: { success: text => notices.push(text), error: text => notices.push(text) }
    })
  const api = runtime.api
  api.detail.value = row
  api.openActionDialog('approve')
  assert.equal(api.actionDialogVisible.value, true)
  api.actionForm.password = 'test-only'
  return { ...api, row, route, session, hooks, notices, events, writes, reads, write, read }
}

for (const [name, change] of [
  ['route', f => { f.route.fullPath += '&away=1' }],
  ['session', f => { f.session.value = 'new-session' }],
  ['deactivation', f => f.hooks.deactivate()],
  ['unmount', f => f.hooks.unmount()],
  ['formal task', f => { f.detail.value.bpmTaskId = 'another-task' }],
  ['snapshot', f => { f.detail.value.approvalSnapshotHash = 'replaced' }],
  ['route round trip', f => {
    const original = f.route.fullPath
    f.route.fullPath += '&away=1'
    f.route.fullPath = original
  }]
]) {
  test('candidate confirmation is revoked on ' + name, async () => {
    const f = candidateFixture()
    change(f)
    assert.equal(f.actionDialogVisible.value, false)
    assert.equal(f.actionForm.password, '')
    if (name === 'session' || name.startsWith('route')) assert.equal(f.detail.value, undefined)
    await f.submitAction()
    assert.equal(f.writes.length, 0)
    assert.equal(f.events.length, 0)
    assert.equal(f.notices.length, 0)
  })
}

const reviewReceipt = { status: 1, resultType: 'REVIEW_INTERMEDIATE' }
test('candidate signs once, closes the dialog and refreshes the current task', async () => {
  const f = candidateFixture()
  const pending = f.submitAction()
  f.openActionDialog('approve')
  await f.submitAction()
  assert.equal(f.writes.length, 1)
  f.write.resolve(reviewReceipt)
  f.read.resolve({ ...f.row, canApprove: false })
  await pending
  assert.equal(f.events.length, 1)
  assert.equal(f.actionDialogVisible.value, false)
  assert.equal(f.actionForm.password, '')
  assert.equal(f.actionLoading.value, false)
  assert.equal(f.loading.value, false)
  assert.equal(f.detail.value.canApprove, false)
  assert.equal(f.actionError.value, '')
  assert.equal(f.loadError.value, '')
  assert.equal(f.reads.length, 1)
})

for (const outcome of ['success', 'failure']) {
  test('duplicate candidate signature is locked and late ' + outcome + ' cannot update a new session', async () => {
    const f = candidateFixture()
    const pending = f.submitAction()
    await f.submitAction()
    assert.equal(f.writes.length, 1)
    const { payload, options } = f.writes[0]
    assert.equal(payload.signatureBusinessOccurredAt, '2026-10-07T12:13:14')
    assert.equal(payload.workTaskId, taskId)
    assert.equal(payload.executionId, f.row.executionId)
    assert.equal(payload.bpmTaskId, f.row.bpmTaskId)
    assert.equal(payload.approvalSnapshotHash, f.row.approvalSnapshotHash)
    assert.equal(options.isRequestContextCurrent(), true)
    f.session.value = 'new-session'
    assert.equal(options.isRequestContextCurrent(), false)
    f.actionError.value = 'new-error'
    f.actionLoading.value = true
    if (outcome === 'success') f.write.resolve(reviewReceipt)
    else f.write.reject(Error('old failure'))
    await pending
    assert.equal(f.events.length, outcome === 'success' ? 1 : 0)
    if (outcome === 'success') {
      assert.equal(f.events[0].session.key, 'original-session')
      assert.equal(f.events[0].identity.sourceTaskId, taskId)
    }
    assert.equal(f.reads.length, 0)
    assert.equal(f.notices.length, 0)
    assert.equal(f.actionError.value, 'new-error')
    assert.equal(f.actionLoading.value, true)
  })
}

for (const outcome of ['success', 'failure']) {
  test('late candidate detail refresh ' + outcome + ' cannot replace a newer task or clear its loading state', async () => {
    const f = candidateFixture()
    const pending = f.submitAction()
    f.write.resolve(reviewReceipt)
    await tick()
    assert.equal(f.reads.length, 1)
    const { id, workTaskId, options } = f.reads[0]
    assert.equal(id, taskQuery.id)
    assert.equal(workTaskId, taskId)
    assert.equal(options.isRequestContextCurrent(), true)
    f.hooks.deactivate()
    assert.equal(options.isRequestContextCurrent(), false)
    f.detail.value = { ...f.row, workTaskId: '44' }
    f.loading.value = true
    f.loadError.value = 'new-error'
    if (outcome === 'success') f.read.resolve(f.row)
    else f.read.reject(Error('old read failure'))
    await pending
    assert.equal(f.detail.value.workTaskId, '44')
    assert.equal(f.loading.value, true)
    assert.equal(f.loadError.value, 'new-error')
    assert.equal(f.actionError.value, '')
    assert.equal(f.events.length, 1)
    assert.equal(f.notices.length, 1)
    assert.match(f.notices[0], /审核签名已完成/)
  })
}

for (const [name, change] of [
  ['list view', query => { query.viewType = 'DONE' }],
  ['query', query => { query.pageNo = 2 }]
]) {
  test('old approval task list cannot overwrite a new ' + name + ' during refresh', async () => {
    const read = deferred(), next = deferred()
    const requests = []
    const f = evaluate(
      'let listUiGeneration = 0, approvalLastLoadedRouteStateKey;\n'
      + declaration(centerFile, 'approvalListLoader', 'handlePagination')
      + '\nglobalThis.load = getList', {
        createApprovalListLoader, queryParams: { viewType: 'TODO', moduleCode: 'EDHR', pageNo: 1, pageSize: 10 },
        list: ref([]), total: ref(0), loading: ref(false), loadError: ref(''),
        approvalInvalidation: { syncSession: () => ({ key: 'session' }), isCurrent: key => key === 'session', revision: () => 0 },
        buildApprovalCenterRouteStateKey: () => 'approval-center', isUnfilteredTodoQuery: () => false,
        getApprovalTaskPage: (query, options) => {
          requests.push(options)
          return requests.length === 1 ? read.promise : next.promise
        }
      })
    const pending = f.load()
    change(f.queryParams)
    assert.equal(requests[0].isRequestContextCurrent(), false)
    const current = f.load()
    f.loadError.value = 'new-error'
    read.resolve({ list: [{ id: taskId }], total: 20 })
    assert.equal(await pending, false)
    assert.equal(f.loading.value, true)
    assert.equal(f.loadError.value, 'new-error')
    assert.equal(f.list.value.length, 0)
    assert.equal(f.total.value, 0)
    next.resolve({ list: [{ id: '44' }], total: 11 })
    assert.equal(await current, true)
    assert.equal(f.list.value[0].id, '44')
    assert.equal(f.total.value, 11)
    assert.equal(f.loading.value, false)
  })
}
