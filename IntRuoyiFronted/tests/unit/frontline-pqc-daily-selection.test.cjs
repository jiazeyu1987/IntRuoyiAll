const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')

const panelPath = path.resolve('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const source = fs.readFileSync(panelPath, 'utf8')
const ast = ts.createSourceFile('panel.ts', source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1], ts.ScriptTarget.Latest, true)
function load(names, deps) {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.every(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') +
    `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}

const makeProcess = (qaProcessId, tasks = [], types = ['FIRST', 'PATROL']) => ({
  qaProcessId, regulationVersionId: 9, pqcTaskOptions: tasks,
  inspectionTypeRules: types.map(key => ({ key, required: true })),
  inspectionItems: [{ itemCode: 'A', applicableInspectionTypes: types }],
  finalInspectionApplicable: types.includes('FINAL')
})
const makeTask = (qaProcessId, businessDate, inspectionRuleKey) => ({
  pqcTaskId: qaProcessId * 100 + (inspectionRuleKey === 'FIRST' ? 1 : 2),
  qaProcessId,
  businessDate,
  inspectionRuleKey, inspectionType: inspectionRuleKey,
  inspectionItems: [{ itemCode: 'A' }], taskStatus: 'PENDING', roundNo: 1
})

test('date selection contains only processes with first or patrol work on that date', () => {
  const today = '2026-12-14'
  const yesterday = '2026-12-13'
  const processA = makeProcess(1, [makeTask(1, today, 'FIRST'), makeTask(1, yesterday, 'PATROL')])
  const processB = makeProcess(2, [makeTask(2, yesterday, 'FIRST')])
  const allSwitchablePqcProcessOptions = ref([processA, processB])
  const selectedPqcDailyProcessIds = ref(new Set())
  const h = load(['setPqcDailyProcessSelectionFromTasks'], {
    allSwitchablePqcProcessOptions,
    selectedPqcDailyProcessIds
  })

  h.setPqcDailyProcessSelectionFromTasks(today)
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [1])
  h.setPqcDailyProcessSelectionFromTasks(yesterday)
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [1, 2])
})

test('manual daily addition includes patrol-only processes and opens the verified date', async () => {
  const businessDate = '2026-12-14'
  const processA = makeProcess(11)
  const processB = makeProcess(12, [], ['PATROL'])
  const calls = []
  const errors = []
  const deviceState = reactive({ selectedActiveOrder: { activeOrderId: 50 }, processOptions: [] })
  const deps = {
    deviceState,
    isPqcProcessNavigationBlocked: ref(false),
    pqcPatrolRoundCreating: ref(false),
    currentLoginUserId: ref(7),
    persistCurrentPqcTaskDraft: () => calls.push('persist'),
    ProFeedbackApi: {
      createFrontlinePqcDailySelection: async request => { calls.push(request); return 3 },
      getPqcProcesses: async () => [
        { ...processA, pqcTaskOptions: [makeTask(11, businessDate, 'FIRST'), makeTask(11, businessDate, 'PATROL')] },
        { ...processB, pqcTaskOptions: [makeTask(12, businessDate, 'PATROL')] }
      ]
    },
    invalidateFrontlinePqcProcessCacheForActiveOrder: () => calls.push('invalidate'),
    showPqcTaskDate: async date => calls.push(['show', date]),
    showFrontlineError: error => errors.push(String(error)),
    resolveErrorMessage: error => error.message
  }
  const { createPqcDailyInspectionTasks } = load(['createPqcDailyInspectionTasks'], deps)
  await createPqcDailyInspectionTasks(businessDate, [processA, processB])

  assert.deepEqual(errors, [])
  assert.deepEqual(calls, [
    'persist',
    { activeOrderId: 50, businessDate, qaProcessIds: [11, 12] },
    'invalidate',
    ['show', businessDate]
  ])
  assert.equal(deps.pqcPatrolRoundCreating.value, false)
})

test('reset clears drafts only for submitted tasks, or all when no task ids are supplied', () => {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(declaration =>
      ['clearPqcTaskDraftsByTaskIds', 'clearPqcLocalTaskData', 'resetPqcSubmissionDrafts'].includes(declaration.name.getText(ast))))
  assert.equal(statements.length, 3)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') +
    '\nreturn resetPqcSubmissionDrafts', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const drafts = { '1:11:version': { inspectionQuantity: 3 }, '1:21:version': { inspectionQuantity: 5 } }
  const pieces = { '1:11:version:item': ['合格'], '1:21:version:item': ['不合格'] }
  const equipment = { '11:item': { selectedEquipmentId: 31 }, '21:item': { selectedEquipmentId: 41 } }
  const touched = new Set([11, 21])
  const deps = {
    pqcTaskDrafts: drafts,
    pqcEmptyInspectionQuantities: new Set(),
    pqcNumericDraftValues: {}, pqcNumericEntryConfirmed: {}, pqcChoiceEditingStateKeys: {},
    pqcPieceValues: pieces,
    pqcItemSelections: equipment,
    pqcTouchedTaskIds: touched,
    selectedPqcDailyProcesses: { value: [{ pqcTaskOptions: [{ pqcTaskId: 21 }] }] },
    pqcDraft: {}, payloadPreview: {}, pqcSignatureDialogVisible: {}, pqcSignaturePassword: {},
    markPqcTaskSubmittedAndSelectNext() {},
    markPqcTasksSubmittedAndSelectNext() {}
  }
  const reset = new Function(...Object.keys(deps), code)(...Object.values(deps))
  reset([11])
  assert.deepEqual(Object.keys(drafts), ['1:21:version'])
  assert.deepEqual(pieces, { '1:21:version:item': ['不合格'] })
  assert.deepEqual(equipment, { '21:item': { selectedEquipmentId: 41 } })
  assert.deepEqual([...touched], [21])
  reset()
  assert.deepEqual(drafts, {})
  assert.deepEqual(pieces, {})
  assert.deepEqual(equipment, {})
})

function orderHarness(processes) {
  const order = { activeOrderId: 50 }
  const deviceState = reactive({ processOptions: [] })
  const writes = [], errors = [], clearedTaskIds = []
  const today = ref('2026-12-17')
  const deps = {
    ref, computed, deviceState, context: {}, initialHandoffEpoch: 1, activeOrderSelectionRequestId: 0,
    route: reactive({ path: '/pqc', query: {} }), frontlinePagePath: '/pqc',
    isPqcMode: ref(true), hasReturnNotification: ref(false), hasInitialHandoffQuery: ref(false),
    pqcActiveOrderRefreshPromise: undefined, pqcAutomaticOrderSelectionAttempted: false,
    pqcSubmitResultUncertain: ref(false), pqcSignatureDialogVisible: ref(false), pqcSignaturePassword: ref(''),
    pqcActionInProgress: ref(false), payloadLoading: ref(false), activeOrderSelectionLoading: ref(false),
    pqcPatrolRoundCreating: ref(false), isPqcProcessNavigationBlocked: ref(false),
    pqcBatchSelectionMode: ref(false), pqcBatchSignatureValidating: ref(false),
    employeeTemplateCode: ref(), payloadPreview: ref(), activePqcTaskOption: ref(), activePqcTaskOptionId: ref(),
    currentLoginUserId: ref(7), confirmPqcPageLeave: () => true,
    clearFrontlineError() {}, showFrontlineError: error => errors.push(String(error)),
    clearPqcExecutionSelection() {}, applyActiveOrderToContext() {}, closePicker() {},
    clearPqcLocalTaskData: ids => clearedTaskIds.push(...ids),
    rememberSelectedPqcActiveOrder() {}, readLastSelectedPqcActiveOrderId: () => order.activeOrderId,
    loadFrontlinePqcActiveOrders: async () => [order],
    invalidateFrontlinePqcProcessCacheForActiveOrder() {},
    selectFrontlinePqcActiveOrder: async (state, chosen) => { state.selectedActiveOrder = chosen; return processes },
    ProFeedbackApi: { getPqcProcesses: async () => processes },
    handleSelectProcess: async process => { deviceState.selectedProcess = process },
    isFrontlinePqcProcess: process => Boolean(process?.qaProcessId),
    toDateTimeValue: value => value && new Date(value), resolveFrontlinePqcTaskInvalidFields: () => [],
    mapPqcInspectionItem: item => item, getPqcRowApproval: () => undefined,
    persistCurrentPqcTaskDraft() {}, getShanghaiPqcBusinessDate: () => today.value,
    pqcAppendDialog: ref({ open: false, showModal() { this.open = true }, close() { this.open = false } }),
    createPqcPatrolRound: async () => writes.push('PATROL'),
    createPqcFinalInspection: async () => writes.push('FINAL'),
    createPqcDailyInspectionTasks: async (date, selected) => writes.push([date, selected.map(p => p.qaProcessId)])
  }
  const handlers = load([
    'PQC_INSPECTION_RULE_ORDER', 'PQC_INSPECTION_RULE_TYPES', 'selectedPqcBusinessDate',
    'selectedPqcDailyProcessIds', 'selectedPqcInspectionRuleKey', 'selectedPqcPatrolRound',
    'switchableProcessOptions', 'allSwitchablePqcProcessOptions', 'pqcDatedTasks', 'pqcTaskDates',
    'selectedPqcDailyProcesses', 'pqcDailySelectableProcesses', 'isPqcFinalProcess', 'pqcFinalEligibleProcesses',
    'pqcPatrolRounds', 'pqcAvailablePatrolRounds', 'setPqcDailyProcessSelectionFromTasks',
    'setPqcTaskScope', 'selectInitialPqcTaskScope', 'showPqcTaskDate', 'handlePqcBusinessDateChange',
    'pqcTaskOptionIncludesItem', 'getBrowsablePqcTaskOptions', 'getPqcTaskOptionsForInspectionItem',
    'getPqcTaskOptionsByRule', 'hasBrowsablePqcTaskForRule', 'findFirstPqcInspectionRuleKey',
    'findFirstPqcProcessForInspectionRule', 'findInitialProcess', 'pqcRouteInspectionRows',
    'handleSelectActiveOrder', 'refreshPqcActiveOrdersAndEnsureSelection', 'isPqcSpecificTaskEntry',
    'pqcTaskSwitchBlocked', 'pqcAppendDate', 'pqcAppendMode', 'pqcAppendOptions', 'openPqcAppendDialog', 'confirmPqcAppend'
  ], deps)
  return { ...deps, ...handlers, order, today, errors, writes, clearedTaskIds }
}

test('reopening after midnight and refreshing browse existing tasks without creating any', async () => {
  const firstDay = '2026-12-15', nextDay = '2026-12-16'
  const h = orderHarness([makeProcess(1, [
    { ...makeTask(1, firstDay, 'FIRST'), taskStatus: 'CONFIRMED' },
    { ...makeTask(1, nextDay, 'PATROL'), taskStatus: 'SUBMITTED' },
    { ...makeTask(1, nextDay, 'PATROL'), pqcTaskId: 103, roundNo: 2 },
    { ...makeTask(1, nextDay, 'PATROL'), pqcTaskId: 104, roundNo: 3, taskStatus: 'CANCELLED' },
    { ...makeTask(1, firstDay, 'FINAL'), pqcTaskId: 105 }
  ], ['FIRST', 'PATROL', 'FINAL'])])
  await h.refreshPqcActiveOrdersAndEnsureSelection() // restore last order
  assert.deepEqual(h.pqcTaskDates.value, [firstDay, nextDay])
  assert.equal(h.selectedPqcBusinessDate.value, nextDay)
  assert.equal(h.selectedPqcPatrolRound.value, 2)
  const ids = () => h.pqcRouteInspectionRows.value.map(row => row.taskOption.pqcTaskId)
  assert.deepEqual(ids(), [103, 105])
  await h.handlePqcBusinessDateChange(firstDay)
  await h.refreshPqcActiveOrdersAndEnsureSelection()
  assert.equal(h.selectedPqcBusinessDate.value, firstDay)
  assert.deepEqual(ids(), [101, 105])
  await h.handleSelectActiveOrder(h.order)
  assert.deepEqual(ids(), [103, 105])
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.writes, [])
})

test('when another inspector adds a round, refresh keeps the selected round and its draft', async () => {
  const first = makeTask(1, '2026-12-16', 'PATROL')
  const h = orderHarness([makeProcess(1, [first], ['PATROL'])])
  await h.handleSelectActiveOrder(h.order)
  const second = { ...first, pqcTaskId: 103, roundNo: 2 }
  h.ProFeedbackApi.getPqcProcesses = async () => [makeProcess(1, [first, second], ['PATROL'])]
  h.activePqcTaskOption.value = first
  await h.refreshPqcActiveOrdersAndEnsureSelection()
  assert.equal(h.selectedPqcPatrolRound.value, 1)
  assert.deepEqual(h.clearedTaskIds, [])
  assert.deepEqual(h.pqcAvailablePatrolRounds.value.map(round => round.roundNo), [1, 2])
  assert.deepEqual(h.deviceState.selectedProcess.pqcTaskOptions.map(task => task.pqcTaskId), [102, 103])
  assert.deepEqual(h.writes, [])
  assert.deepEqual(h.errors, [])
})

test('no tasks means an empty view, not a request to create tasks', async () => {
  const h = orderHarness([makeProcess(5, [], ['FINAL'])])
  await h.handleSelectActiveOrder(h.order)
  await h.refreshPqcActiveOrdersAndEnsureSelection()
  assert.deepEqual(h.pqcTaskDates.value, [])
  assert.deepEqual(h.pqcRouteInspectionRows.value, [])
  assert.deepEqual(h.writes, [])
  h.openPqcAppendDialog()
  assert.deepEqual(h.pqcAppendOptions.value.map(o => o.mode), ['FINAL'])
  h.pqcAppendMode.value = 'FINAL'
  h.pqcAppendDialog.value.close()
  await h.confirmPqcAppend()
  assert.deepEqual(h.writes, [])
  h.openPqcAppendDialog()
  h.pqcAppendMode.value = 'FINAL'
  await h.confirmPqcAppend()
  assert.deepEqual(h.writes, ['FINAL'])
  assert.deepEqual(h.errors, [])
})

test('only explicit confirmation adds a round or today’s tasks; a stale date is refused', async () => {
  const h = orderHarness([makeProcess(3, [makeTask(3, '2026-12-16', 'PATROL')], ['PATROL'])])
  await h.handleSelectActiveOrder(h.order)
  h.openPqcAppendDialog()
  assert.deepEqual(h.pqcAppendOptions.value.map(o => o.mode), ['PATROL', 'DAILY'])
  assert.match(h.pqcAppendOptions.value[0].label, /2026-12-16.*2/)
  h.pqcAppendMode.value = 'DAILY'
  h.today.value = '2026-12-18'
  await h.confirmPqcAppend()
  assert.match(h.errors[0], /日期已变化/)
  assert.deepEqual(h.writes, [])
  h.openPqcAppendDialog()
  assert.equal(h.pqcAppendMode.value, '')
  h.pqcAppendMode.value = 'DAILY'
  await h.confirmPqcAppend()
  await h.confirmPqcAppend()
  assert.deepEqual(h.writes, [['2026-12-18', [3]]])
  h.openPqcAppendDialog()
  h.pqcAppendMode.value = 'PATROL'
  await h.confirmPqcAppend()
  assert.deepEqual(h.writes, [['2026-12-18', [3]], 'PATROL'])
})

test('no second daily or final set; handoff, correction and batch signing cannot append', async () => {
  const h = orderHarness([makeProcess(1, [makeTask(1, '2026-12-17', 'FIRST'),
    { ...makeTask(1, '2026-12-17', 'FINAL'), pqcTaskId: 103 }], ['FIRST', 'FINAL'])])
  await h.handleSelectActiveOrder(h.order)
  h.route.query.returnTaskId = '7'
  h.openPqcAppendDialog()
  assert.equal(h.pqcAppendDialog.value.open, false)
  delete h.route.query.returnTaskId
  for (const locked of [h.hasInitialHandoffQuery, h.pqcBatchSelectionMode, h.pqcBatchSignatureValidating]) {
    locked.value = true
    h.openPqcAppendDialog()
    assert.equal(h.pqcAppendDialog.value.open, false)
    locked.value = false
  }
  h.openPqcAppendDialog()
  assert.equal(h.pqcAppendDialog.value.open, true)
  assert.deepEqual(h.pqcAppendOptions.value, [])
  assert.deepEqual(h.writes, [])
})
