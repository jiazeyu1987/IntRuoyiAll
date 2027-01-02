const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { ref, reactive } = require('vue')

const panelFile = path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const panelText = fs.readFileSync(panelFile, 'utf8')
const panelSource = parse(panelText).descriptor.scriptSetup.content
const contextSource = fs.readFileSync(path.resolve(path.dirname(panelFile), 'frontlineDeviceEmployeeContext.ts'), 'utf8')

function functions(source, names, dependencies, prefix = '') {
  const ast = ts.createSourceFile('source.ts', source, ts.ScriptTarget.Latest, true)
  const declarations = new Map(ast.statements.filter(ts.isVariableStatement).flatMap(statement =>
    statement.declarationList.declarations.map(declaration => [declaration.name.getText(ast), statement.getText(ast)])))
  const code = prefix + names.map(name => {
    assert.ok(declarations.has(name), `Missing declaration ${name}`)
    return declarations.get(name).replace(/^export /, '')
  }).join('\n') + '\nreturn {' + names.join(',') + '}'
  return Function(...Object.keys(dependencies), ts.transpileModule(code, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText)(...Object.values(dependencies))
}

function harness({ nextOrders, listFailure, deferList = false } = {}) {
  const oldOrder = { activeOrderId: 10, workOrderId: 100, workOrderCode: 'ORDER-100' }
  const rework = { ...oldOrder, activeOrderId: 20, reworkReviewId: 8, reworkSourceActiveOrderId: 10 }
  const oldTask = { pqcTaskId: 30, taskStatus: 'PENDING', quantitySourceEventId: 40 }
  const oldProcess = { activeOrderId: 10, qaProcessId: 50, pqcTaskOptions: [oldTask] }
  const state = reactive({
    selectedActiveOrder: oldOrder, selectedProcess: oldProcess, selectedEmployee: { userId: 7 },
    template: { templateNo: 'old-template' }, runtimeConfig: { old: true },
    activeOrderOptions: [oldOrder], processOptions: [oldProcess], employeeOptions: [{ userId: 7 }],
    pqcActiveOrderSelectionRequestToken: 1, processSelectionRequestToken: 1, employeeSwitchRequestToken: 1,
    pqcProcessOptionsCache: new Map([['10:7', [oldProcess]]]), pqcProcessCacheInvalidationVersionByOrder: {},
    pqcProcessOptionsRequests: new Map(), loadingActiveOrders: false,
    loadingProcesses: false, loadingEmployees: false, loadingTemplate: false
  })
  const errors = [], reads = [], selected = [], events = []
  const stored = new Map([['other-cycle', 'untouched']])
  let resolveList
  const dependencies = {
    deviceState: state, route: reactive({ path: '/pqc', query: {} }), frontlinePagePath: '/pqc',
    isPqcMode: ref(true), hasReturnNotification: ref(false), hasInitialHandoffQuery: ref(false),
    payloadLoading: ref(false), pqcActionInProgress: ref(false), pqcPatrolRoundCreating: ref(false),
    pqcSamplingPreviewPending: ref(false), pqcPatrolQuantitySavingKeys: new Set(), pqcTaskAvailabilityIssue: ref(),
    currentLoginUserId: ref(7), allSwitchablePqcProcessOptions: ref([oldProcess]),
    document: { visibilityState: 'visible' }, isPqcInteractionPending: ref(false), isInitialHandoffBlocked: ref(false),
    pqcBatchSignatureValidating: ref(false), deactivatedPqcRouteFullPath: undefined,
    activePicker: ref('order'), cancelPqcOrderSearch: () => {}, pqcOrderSearchVersion: 1,
    localStorage: { getItem: k => stored.get(k) ?? null, setItem: (k, v) => stored.set(k, v), removeItem: k => stored.delete(k) },
    writeResultDraft: require('../../src/views/mes/pro/feedback/frontlineRecovery.ts').writeResultDraft,
    recoveryOwner: () => [1, 1, 7, 'SYSTEM_USER', 7], getPqcProcessForTaskOption: () => state.selectedProcess,
    getPqcTaskDraft: () => ({ scrapQuantity: 1 }), getPqcInspectionQuantityForTask: () => 2, getPqcItemSelection: () => ({}),
    approvalInvalidation: { syncSession: () => ({ key: 'session' }), isCurrent: key => key === 'session' },
    activeOrderSelectionLoading: ref(true), selectedPqcInspectionRuleKey: ref('PATROL'),
    selectedPqcPatrolRound: ref(1), selectedPqcBusinessDate: ref('2026-12-27'),
    selectedPqcDailyProcessIds: ref(new Set([50])), payloadPreview: ref('old-payload'),
    context: { workOrderId: 100, routeId: 2, actualEmployeeId: 7 }, employeeTemplateCode: ref('old-template'),
    pqcPostSubmitSyncError: ref(''), activePqcTaskOptionId: ref(30), pqcDraft: { inspectionQuantity: 100 },
    pqcSignatureDialogVisible: ref(true), pqcSignaturePassword: ref('credential'), pqcSubmitResultUncertain: ref(true),
    pqcTaskDrafts: { 'old:30': { result: 'old-result' } }, pqcTouchedTaskIds: new Set([30]),
    pqcEmptyInspectionQuantities: new Set(['old:30']), pqcPatrolQuantityInputs: new Map(), restoredInspectionKeys: new Set(['old']),
    pqcPieceValues: { old: ['不合格'] }, pqcNumericDraftValues: { old: 2 },
    pqcNumericEntryConfirmed: { old: true }, pqcChoiceEditingStateKeys: { old: true }, pqcItemSelections: { old: {} },
    pqcExpandedNumericItemKey: ref('old'), selectedPqcInspectionKey: ref('old'),
    pqcRoundVisible: ref(true), pqcRoundCredential: ref('old-credential'),
    pqcRoundOperation: { sourceTaskId: 30, targetTaskId: 31 },
    closePqcFactsDialog: () => events.push('close-facts'), resetPqcBatchSignatureState: () => events.push('reset-signature'),
    closePqcInspectionRowResultDetail: () => events.push('close-result'), closePicker: () => events.push('close-picker'),
    showFrontlineError: error => errors.push(error), selectInitialPqcTaskScope: processes => processes,
    applyPqcTaskLocks: () => {}, isFrontlinePqcProcess: process => !!process?.pqcTaskOptions,
    activePqcTaskOption: ref(oldTask), readLastSelectedPqcActiveOrderId: () => 10,
    handleSelectActiveOrder: async order => { selected.push(order); state.selectedActiveOrder = order },
    withPqcTaskOptions: (process, tasks) => ({ ...process, pqcTaskOptions: tasks }),
    hasPqcTaskOptionSnapshot: () => true, hydrateReturnedPqcTask: () => {},
    tagsView: { refreshPage: () => events.push('redirect') },
    ProFeedbackApi: {
      getFrontlinePqcActiveOrders: async () => {
        reads.push('orders')
        if (listFailure) throw listFailure
        if (deferList) return new Promise(resolve => { resolveList = resolve })
        return nextOrders || [rework]
      },
      getPqcProcesses: async id => { reads.push(id); return [oldProcess] }
    },
    resolveFrontlineErrorMessage: error => error.message, resolveErrorMessage: error => error.message
  }
  Object.assign(dependencies, functions(contextSource, [
    'loadFrontlinePqcActiveOrders', 'clearFrontlinePqcSelectionIfUnavailable', 'pruneFrontlinePqcProcessCache',
    'invalidateFrontlinePqcProcessCacheForActiveOrder', 'buildFrontlinePqcActiveOrderProcessCacheKey', 'getPqcProcessesWithCache'
  ], dependencies, 'const frontlinePqcActiveOrderRequests = new WeakMap();\n'))
  const api = functions(panelSource, [
    'applyActiveOrderToContext', 'clearAllPqcTaskDrafts', 'clearPqcPieceValues', 'clearPqcTaskOptionDraft',
    'clearPqcExecutionSelection', 'clearUnavailablePqcActiveOrder', 'refreshPqcReviewsOnReturn', 'refreshPqcOrderPicker',
    'clearInactivePqcOrder', 'refreshPqcTaskLocks', 'pollPqcTaskLocks', 'handlePqcForegroundRefresh',
    'storedInspectionDraftKeys', 'inspectionDraftKey', 'saveInspectionDraft', 'requirePqcScrapQuantity',
    'refreshPqcActiveOrdersAndEnsureSelection', 'refreshCurrentPage', 'assertPqcFormalSubmissionReady'
  ], dependencies, `
    let initialHandoffEpoch = 1, activeOrderSelectionRequestId = 1, processSelectionRequestId = 1,
      pqcPostSubmitSyncVersion = 1, pqcLockReadVersion = 1;
    let pqcActiveOrderRefreshPromise, pqcAutomaticOrderSelectionAttempted = true;
    let pqcLockPollRunning = false;
  `)
  const draftKey = api.saveInspectionDraft(oldTask, 'appearance', ['合格', '不合格'])
  return { api, state, dependencies, errors, reads, selected, events, rework, stored, draftKey,
    resolveList: orders => resolveList(orders) }
}

function assertOldCycleCleared(h, reads = ['orders']) {
  assert.equal(h.state.selectedActiveOrder, undefined)
  assert.equal(h.state.selectedProcess, undefined)
  assert.equal(h.state.selectedEmployee, undefined)
  assert.equal(h.state.template, undefined)
  assert.deepEqual(h.state.processOptions, [])
  assert.equal(h.state.loadingActiveOrders, false)
  assert.equal(h.state.pqcProcessOptionsCache.size, 0)
  for (const key of ['pqcTaskDrafts', 'pqcPieceValues', 'pqcNumericDraftValues', 'pqcItemSelections']) {
    assert.deepEqual(h.dependencies[key], {})
  }
  assert.equal(h.dependencies.pqcTouchedTaskIds.size, 0)
  assert.equal(h.dependencies.activePqcTaskOptionId.value, undefined)
  assert.equal(h.dependencies.pqcSignatureDialogVisible.value, false)
  assert.equal(h.dependencies.pqcSignaturePassword.value, '')
  assert.equal(h.dependencies.pqcRoundVisible.value, false)
  assert.equal(h.dependencies.pqcRoundCredential.value, '')
  assert.equal(h.dependencies.pqcRoundOperation.sourceTaskId, undefined)
  assert.equal(h.dependencies.pqcRoundOperation.targetTaskId, undefined)
  assert.equal(h.dependencies.context.workOrderId, undefined)
  assert.equal(h.dependencies.context.actualEmployeeId, undefined)
  assert.equal(h.dependencies.selectedPqcBusinessDate.value, '')
  assert.equal(h.dependencies.selectedPqcDailyProcessIds.value.size, 0)
  assert.equal(h.dependencies.payloadPreview.value, undefined)
  assert.equal(h.state.pqcActiveOrderSelectionRequestToken, 2)
  assert.equal(h.state.processSelectionRequestToken, 2)
  assert.equal(h.state.employeeSwitchRequestToken, 2)
  assert.deepEqual(h.selected, [])
  assert.deepEqual(h.reads, reads)
  assert.ok(h.events.includes('close-result'))
}

for (const entry of ['refreshCurrentPage', 'refreshPqcActiveOrdersAndEnsureSelection', 'refreshPqcReviewsOnReturn', 'refreshPqcOrderPicker']) {
  test(`${entry} closes the retired cycle and requires explicit rework order selection`, async () => {
    const h = harness()
    await h.api[entry]()
    assertOldCycleCleared(h)
    assert.deepEqual([...h.stored.keys()], ['other-cycle'])
    assert.match(h.errors[0], /返工周期.*原周期表单和未提交内容已清除.*重新选择订单/)
    assert.deepEqual(h.state.activeOrderOptions, [h.rework])
    assert.throws(() => h.api.assertPqcFormalSubmissionReady(), /请先完成PQC人员和任务切换/)
    assert.throws(() => h.api.assertPqcFormalSubmissionReady([{ pqcTaskId: 30 }]), /请先完成PQC人员和任务切换/)
    await h.api.refreshPqcActiveOrdersAndEnsureSelection()
    assert.deepEqual(h.selected, [], 'a later focus must not silently restore another cycle')
  })
}

test('a matching order number without a formal rework source is never treated as the rework cycle', async () => {
  const h = harness({ nextOrders: [{ activeOrderId: 99, workOrderId: 100, workOrderCode: 'ORDER-100' }] })
  await h.api.refreshCurrentPage()
  assertOldCycleCleared(h)
  assert.match(h.errors[0], /当前订单已不可用/)
  assert.doesNotMatch(h.errors[0], /已进入返工周期/)
})

test('returning to an available cycle preserves the current form and pending draft', async () => {
  const h = harness({ nextOrders: [{ activeOrderId: 10, workOrderId: 100 }] })
  await h.api.refreshPqcReviewsOnReturn()
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 10)
  assert.equal(JSON.parse(h.stored.get(h.draftKey)).scrapQuantity, 1)
  assert.deepEqual(h.dependencies.pqcTaskDrafts, { 'old:30': { result: 'old-result' } })
  assert.deepEqual(h.reads, ['orders', 10])
  assert.deepEqual(h.errors, [])
})

test('a cached cycle with all inspections confirmed still closes after rework', async () => {
  const h = harness()
  h.dependencies.allSwitchablePqcProcessOptions.value[0].pqcTaskOptions[0].taskStatus = 'CONFIRMED'
  await h.api.refreshPqcReviewsOnReturn()
  assertOldCycleCleared(h)
  assert.match(h.errors[0], /返工周期/)
})

test('order pool read failure is reported and never changes the selected cycle', async () => {
  const h = harness({ listFailure: Error('活动订单读取失败') })
  await h.api.refreshCurrentPage()
  assert.equal(h.errors[0].message, '活动订单读取失败')
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 10)
  assert.deepEqual(h.reads, ['orders'])
  assert.deepEqual(h.dependencies.pqcTaskDrafts, { 'old:30': { result: 'old-result' } })
})

test('a late review return cannot clear a newly selected order', async () => {
  const h = harness({ deferList: true })
  const pending = h.api.refreshPqcReviewsOnReturn()
  h.state.selectedActiveOrder = { activeOrderId: 60, workOrderId: 600 }
  h.resolveList([{ activeOrderId: 60, workOrderId: 600 }])
  await pending
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 60)
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.reads, ['orders'])
})

for (const entry of ['refreshCurrentPage', 'refreshPqcReviewsOnReturn']) {
  test(`${entry} ignores an older list missing the newly selected cycle`, async () => {
    const h = harness({ deferList: true })
    const pending = h.api[entry]()
    h.state.pqcActiveOrderSelectionRequestToken++
    h.state.selectedActiveOrder = h.rework
    h.state.activeOrderOptions = [h.rework]
    h.state.pqcProcessOptionsCache.set('20:7', [])
    h.dependencies.pqcTaskDrafts['new:71'] = { result: 'new-result' }
    h.resolveList([{ activeOrderId: 10, workOrderId: 100 }])
    await pending
    assert.equal(h.state.selectedActiveOrder?.activeOrderId, 20)
    assert.deepEqual(h.state.activeOrderOptions, [h.rework])
    assert.equal(h.state.pqcProcessOptionsCache.has('20:7'), true)
    assert.equal(h.state.loadingActiveOrders, false)
    assert.deepEqual(h.dependencies.pqcTaskDrafts['new:71'], { result: 'new-result' })
    assert.deepEqual(h.errors, [])
    assert.deepEqual(h.reads, ['orders'])
  })
}

test('only requests for the same selection share a list and release its loading state', async () => {
  const h = harness()
  const resolvers = []
  h.dependencies.ProFeedbackApi.getFrontlinePqcActiveOrders = () =>
    new Promise(resolve => resolvers.push(resolve))
  const load = () => h.dependencies.loadFrontlinePqcActiveOrders(h.state)
  const first = load()
  const shared = load()
  assert.equal(resolvers.length, 1)
  h.state.pqcActiveOrderSelectionRequestToken++
  h.state.selectedActiveOrder = h.rework
  const latest = load()
  assert.equal(resolvers.length, 2)
  resolvers[0]([])
  await Promise.all([first, shared])
  assert.equal(h.state.loadingActiveOrders, true)
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 20)
  resolvers[1]([h.rework])
  await latest
  assert.deepEqual(h.state.activeOrderOptions, [h.rework])
  assert.equal(h.state.loadingActiveOrders, false)
})

test('daily inspection dialog state belongs to a specific active order cycle', () => {
  assert.match(panelText, /<PqcDailyInspectionDialog v-if="selectedActiveOrder" :key="selectedActiveOrder\.activeOrderId"/)
})

const retired = () => Object.assign(Error('旧订单，workOrderId=10, routeId=null'), { code: 1040760114 })

for (const status of ['PENDING', 'CONFIRMED']) {
  test('visible page poll clears ' + status + ' tasks immediately when the cycle expires', async () => {
    const h = harness()
    h.dependencies.pqcSubmitResultUncertain.value = false
    h.state.selectedProcess.pqcTaskOptions[0].taskStatus = status
    h.dependencies.ProFeedbackApi.getPqcProcesses = async id => { h.reads.push(id); throw retired() }
    await h.api.pollPqcTaskLocks()
    assertOldCycleCleared(h, [10])
    assert.deepEqual(h.state.activeOrderOptions, [])
    assert.deepEqual([...h.stored.keys()], ['other-cycle'])
    assert.equal(h.errors.length, 1)
    assert.match(h.errors[0], /重新选择订单/)
    assert.doesNotMatch(h.errors[0], /workOrderId|routeId|null|核对最新/)
    await h.api.refreshCurrentPage()
    assert.deepEqual(h.state.activeOrderOptions, [h.rework])
    assert.deepEqual(h.selected, [])
  })
}

for (const entry of ['handlePqcForegroundRefresh', 'refreshPqcReviewsOnReturn']) {
  test(entry + ' handles rework between the order list and the process read', async () => {
    const h = harness({ nextOrders: [{ activeOrderId: 10, workOrderId: 100 }] })
    h.dependencies.ProFeedbackApi.getPqcProcesses = async id => { h.reads.push(id); throw retired() }
    await h.api[entry]()
    await new Promise(resolve => setImmediate(resolve))
    assertOldCycleCleared(h, ['orders', 10])
    assert.doesNotMatch(h.errors[0], /workOrderId|routeId|null/)
    assert.deepEqual([...h.stored.keys()], ['other-cycle'])
  })
}

test('late retired task response cannot erase the next order or its draft', async () => {
  const h = harness()
  let reject
  h.dependencies.ProFeedbackApi.getPqcProcesses = () => new Promise((_, fail) => { reject = fail })
  const pending = h.api.refreshPqcTaskLocks(() => true)
  h.state.selectedActiveOrder = h.rework
  h.dependencies.pqcTaskDrafts.new = { scrapQuantity: 2 }
  reject(retired())
  await pending
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 20)
  assert.equal(h.dependencies.pqcTaskDrafts.new.scrapQuantity, 2)
  assert.deepEqual(h.errors, [])
})

test('a late process response cannot repopulate the retired cycle cache', async () => {
  const h = harness()
  let finish
  h.state.pqcProcessOptionsCache.clear()
  h.dependencies.ProFeedbackApi.getPqcProcesses = () => new Promise(resolve => { finish = resolve })
  const pending = h.dependencies.getPqcProcessesWithCache(h.state, h.state.selectedActiveOrder, 7)
  await h.api.refreshCurrentPage()
  finish([{ activeOrderId: 10 }])
  await pending
  assertOldCycleCleared(h)
  assert.equal(h.state.pqcProcessOptionsRequests.size, 0)
})

test('a timeout or a temporary read block never deletes a persisted draft', async () => {
  const h = harness({ nextOrders: [{ activeOrderId: 10, workOrderId: 100, readBlocked: true }] })
  h.dependencies.ProFeedbackApi.getPqcProcesses = async () => { throw Error('读取超时') }
  await assert.rejects(h.api.refreshPqcTaskLocks(() => true), /读取超时/)
  assert.equal(h.state.selectedActiveOrder.activeOrderId, 10)
  assert.equal(h.dependencies.pqcTaskDrafts['old:30'].result, 'old-result')
  await h.api.refreshCurrentPage()
  assert.equal(JSON.parse(h.stored.get(h.draftKey)).scrapQuantity, 1)
})

test('storage errors are reported but never keep a retired form editable', async () => {
  const h = harness()
  h.dependencies.localStorage.removeItem = () => { throw Error('存储受限') }
  await h.api.refreshCurrentPage()
  assertOldCycleCleared(h)
  assert.match(h.errors[0], /清理失败.*存储受限/)
  assert.doesNotMatch(h.errors[0], /已清除/)
})
