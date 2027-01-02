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
  qaProcessId, inspectionGroupNo: 1,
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
    pqcPatrolQuantityInputs: new Map(),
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
  const errors = [], clearedTaskIds = []
  const deps = {
    ref, computed, deviceState, pqcRangePreferenceError: ref(''), selectedPqcRange: ref(0), ALL_PQC_RANGES: 0,
    context: {}, initialHandoffEpoch: 1, activeOrderSelectionRequestId: 0,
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
    applyPqcTaskLocks() {},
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
  }
  const handlers = load([
    'PQC_INSPECTION_RULE_ORDER', 'PQC_INSPECTION_RULE_TYPES', 'selectedPqcBusinessDate',
    'selectedPqcDailyProcessIds', 'selectedPqcInspectionRuleKey', 'selectedPqcPatrolRound',
    'switchableProcessOptions', 'allSwitchablePqcProcessOptions', 'withPqcTaskOptions',
    'selectedPqcDailyProcesses', 'isPqcFinalProcess', 'pqcFinalEligibleProcesses',
    'setPqcDailyProcessSelectionFromTasks',
    'selectInitialPqcTaskScope',
    'pqcTaskOptionIncludesItem', 'getBrowsablePqcTaskOptions', 'getPqcTaskOptionsForInspectionItem',
    'getPqcTaskOptionsByRule', 'hasBrowsablePqcTaskForRule', 'findFirstPqcInspectionRuleKey',
    'findFirstPqcProcessForInspectionRule', 'findInitialProcess', 'pqcRouteInspectionRows',
    'handleSelectActiveOrder', 'syncPqcReportedProduction', 'refreshPqcActiveOrdersAndEnsureSelection',
    'isPqcSpecificTaskEntry', 'canEditInspectionDay',
  ], deps)
  return { ...deps, ...handlers, order, errors, clearedTaskIds }
}

test('restoring, refreshing and reopening show all initial tasks without an order admission date', async () => {
  const date = '2026-12-15'
  const first = { ...makeTask(1, date, 'FIRST'), taskStatus: 'CONFIRMED' }
  const patrol = { ...makeTask(1, date, 'PATROL'), taskStatus: 'SUBMITTED' }
  const final = { ...makeTask(1, date, 'FINAL'), pqcTaskId: 103, taskStatus: 'CONFIRMED' }
  const h = orderHarness([makeProcess(1, [
    { ...makeTask(1, date, 'PATROL'), pqcTaskId: 105, roundNo: 2 },
    { ...makeTask(1, '2026-12-16', 'FIRST'), pqcTaskId: 106, inspectionGroupNo: 2 },
    first, patrol, final
  ], ['FIRST', 'PATROL', 'FINAL']), makeProcess(2, [makeTask(2, date, 'PATROL')])])
  for (const open of [h.refreshPqcActiveOrdersAndEnsureSelection, h.refreshPqcActiveOrdersAndEnsureSelection,
      () => h.handleSelectActiveOrder(h.order)]) {
    await open()
    assert.deepEqual(h.errors, [])
    assert.equal(h.selectedPqcBusinessDate.value, date)
    assert.equal(h.selectedPqcPatrolRound.value, 1)
    assert.deepEqual(h.pqcRouteInspectionRows.value.map(row => row.taskOption.pqcTaskId), [101, 102, 103, 202])
    assert.equal(h.deviceState.processOptions[0].taskSummary.totalCount, 3)
    assert.equal(h.deviceState.processOptions[0].taskSummary.pendingCount, 0)
  }
})

test('a later patrol round never replaces the initial draft on refresh', async () => {
  const first = makeTask(1, '2026-12-15', 'PATROL')
  const h = orderHarness([makeProcess(1, [first], ['PATROL'])])
  await h.handleSelectActiveOrder(h.order)
  const second = { ...first, pqcTaskId: 103, roundNo: 2 }
  h.ProFeedbackApi.getPqcProcesses = async () => [makeProcess(1, [first, second], ['PATROL'])]
  h.activePqcTaskOption.value = first
  await h.refreshPqcActiveOrdersAndEnsureSelection()
  assert.deepEqual(h.clearedTaskIds, [])
  assert.deepEqual(h.deviceState.selectedProcess.pqcTaskOptions.map(task => task.pqcTaskId), [102])
  assert.deepEqual(h.deviceState.processOptions[0].pqcTaskOptions.map(task => task.pqcTaskId), [102])
  assert.deepEqual(h.errors, [])
})

test('initial task date comes from the task even if the first process is empty', async () => {
  const h = orderHarness([makeProcess(1), makeProcess(2, [makeTask(2, '2026-12-16', 'PATROL')])])
  await h.handleSelectActiveOrder(h.order)
  assert.deepEqual(h.errors, [])
  assert.equal(h.selectedPqcBusinessDate.value, '2026-12-16')
  assert.deepEqual(h.pqcRouteInspectionRows.value.map(row => row.taskOption.pqcTaskId), [202])
})

test('opening and refreshing isolate the original order-wide batch when later inspections reused group 1 round 1', async () => {
  const original = '2026-12-12'
  const later = '2026-12-16'
  const start = Date.parse('2026-12-12T00:48:13+08:00')
  const added = Date.parse('2026-12-16T19:58:19+08:00')
  const h = orderHarness([
    makeProcess(1, [
      { ...makeTask(1, later, 'FIRST'), pqcTaskId: 110, taskStatus: 'SUBMITTED', createTime: added },
      { ...makeTask(1, original, 'FIRST'), createTime: start + 1000 },
      { ...makeTask(1, original, 'PATROL'), createTime: start },
      { ...makeTask(1, original, 'PATROL'), pqcTaskId: 111, roundNo: 2, createTime: added + 1000 }
    ]),
    makeProcess(2, [{ ...makeTask(2, later, 'PATROL'), taskStatus: 'CONFIRMED', createTime: added }]),
    makeProcess(3, [{ ...makeTask(3, original, 'PATROL'), createTime: start + 2000 }])
  ])
  for (const open of [() => h.handleSelectActiveOrder(h.order), h.refreshPqcActiveOrdersAndEnsureSelection]) {
    await open()
    assert.deepEqual(h.errors, [])
    assert.equal(h.selectedPqcBusinessDate.value, original)
    assert.deepEqual(h.pqcRouteInspectionRows.value.map(row => row.taskOption.pqcTaskId), [101, 102, 302])
    assert.deepEqual(h.deviceState.processOptions.map(p => p.taskSummary.totalCount), [2, 0, 1])
    assert.deepEqual([...h.selectedPqcDailyProcessIds.value], [1, 3])
  }
})

test('a backdated pending task cannot replace the first created batch even when it is complete', async () => {
  const h = orderHarness([makeProcess(1, [
    { ...makeTask(1, '2026-12-10', 'FIRST'), pqcTaskId: 110, createTime: '2026-12-16T12:00:00+08:00' },
    { ...makeTask(1, '2026-12-12', 'FIRST'), taskStatus: 'CONFIRMED', createTime: '2026-12-12T12:00:00+08:00' }
  ])])
  await h.handleSelectActiveOrder(h.order)
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.pqcRouteInspectionRows.value.map(row => row.taskOption.pqcTaskId), [101])
  assert.equal(h.deviceState.processOptions[0].taskSummary.pendingCount, 0)
})

test('multiple dates with missing or ambiguous creation times cannot select an arbitrary batch', async () => {
  for (const createTime of [undefined, 1234]) {
    const h = orderHarness([makeProcess(1, [
      { ...makeTask(1, '2026-12-15', 'FIRST'), createTime: 1234 },
      { ...makeTask(1, '2026-12-16', 'PATROL'), createTime }
    ])])
    await h.handleSelectActiveOrder(h.order)
    assert.match(h.errors[0], /无法区分初始任务|无法确定初始任务/)
    assert.deepEqual(h.pqcRouteInspectionRows.value, [])
  }
})

test('missing initial tasks is reported without selecting another group or round', async () => {
  const task = makeTask(1, '2026-12-16', 'PATROL')
  for (const processes of [[], [makeProcess(1)], [makeProcess(1, [{ ...task, roundNo: 2 }])],
      [makeProcess(1, [{ ...task, inspectionGroupNo: 2 }])]]) {
    const h = orderHarness(processes)
    await h.handleSelectActiveOrder(h.order)
    assert.match(h.errors[0], /没有初始检验任务/)
    assert.deepEqual(h.pqcRouteInspectionRows.value, [])
    assert.equal(h.deviceState.selectedProcess, undefined)
  }
})

test('three manual days appear under the same process, retain one order final and survive reload', async () => {
  const dates = ['2026-12-10', '2026-12-11', '2026-12-12']
  const daily = dates.flatMap((date, i) => ['FIRST', 'PATROL'].map((type, j) => ({
    ...makeTask(1, date, type), pqcTaskId: 10 * i + j + 1, dailyProductionQuantity: 5000
  })))
  const final = { ...makeTask(1, dates[0], 'FINAL'), pqcTaskId: 31 }
  const h = orderHarness([makeProcess(1, [...daily.reverse(), final], ['FIRST', 'PATROL', 'FINAL']),
    makeProcess(2, [makeTask(2, dates[0], 'PATROL')])])
  for (const open of [() => h.handleSelectActiveOrder(h.order), h.refreshPqcActiveOrdersAndEnsureSelection]) {
    await open()
    assert.deepEqual(h.errors, [])
    const rows = h.pqcRouteInspectionRows.value
    assert.deepEqual(rows.map(row => row.taskOption.pqcTaskId), [1, 2, 11, 12, 21, 22, 31, 202])
    assert.deepEqual(rows.map(row => row.inspectionDay), [...dates.flatMap(d => [d, d]), 'FINAL', undefined])
    assert.equal(rows[6].dailySource, undefined)
  }
})

test('same-day rework requires a new date selection even after production approval', async () => {
  const date = '2026-12-27'
  const original = { ...makeTask(1, date, 'FIRST'), dailyProductionQuantity: 7013, taskStatus: 'SUBMITTED' }
  const processes = [{ ...makeProcess(1, [original]), activeOrderId: 50 }]
  const h = orderHarness(processes)
  const order = { ...h.order, workOrderId: 700 }
  await h.handleSelectActiveOrder(order)
  assert.equal(h.pqcRouteInspectionRows.value[0].inspectionDay, date)
  assert.equal(h.pqcRouteInspectionRows.value[0].dailySource.dailyProductionQuantity, 7013)

  const next = { ...order, activeOrderId: 51, reworkSourceActiveOrderId: order.activeOrderId }
  const pending = { ...makeTask(1, date, 'FIRST'), pqcTaskId: 201, dailyProductionQuantity: null }
  processes[0] = { ...makeProcess(1, [pending]), activeOrderId: 51, productionDays: [] }
  await h.handleSelectActiveOrder(next)
  assert.equal(h.pqcRouteInspectionRows.value[0].inspectionDay, undefined)
  h.ProFeedbackApi.getPqcProcesses = async () => [{
    ...processes[0], productionDays: [{ date, quantity: 7013 }]
  }]
  await h.refreshPqcActiveOrdersAndEnsureSelection()
  assert.deepEqual(h.errors, [])
  const [row] = h.pqcRouteInspectionRows.value
  assert.equal(row.process.activeOrderId, 51)
  assert.equal(row.dailySource.pqcTaskId, 201)
  assert.equal(row.process.productionDays[0].quantity, 7013)
  assert.equal(row.dailySource.dailyProductionQuantity, null)
  assert.equal(row.inspectionDay, undefined)
  assert.equal(h.canEditInspectionDay(row), true)
})

test('only approved production days can be selected, split once and extended by distinct days', async () => {
  const vue = fs.readFileSync(path.join(path.dirname(panelPath), 'PqcDailyInspectionDialog.vue'), 'utf8')
  const script = vue.slice(vue.indexOf('const props ='), vue.indexOf('</script>'))
  const code = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const saved = []
  const dialog = new Function('ref', 'defineProps', 'defineExpose', code + '\nreturn {open,submit,days,available,error,visible}')(
    ref, () => ({ save: async request => saved.push(request) }), () => {})
  const first = makeTask(1, '2026-12-19', 'FIRST')
  const process = makeProcess(1, [first])
  process.activeOrderId = 8
  process.productionDays = [
    { date: '2026-12-19', quantity: 5000 },
    { date: '2026-12-20', quantity: 5000 },
    { date: '2026-12-21', quantity: 1000 }
  ]
  dialog.open(process, first, true)
  assert.equal(dialog.days.value.length, 2)
  assert.equal(dialog.days.value[0].date, first.businessDate)
  assert.deepEqual(dialog.available.value.map(day => day.date), ['2026-12-19', '2026-12-20', '2026-12-21'])
  dialog.days.value[1].date = '2026-12-22'
  await dialog.submit()
  assert.match(dialog.error.value, /请选择有有效报工的生产日期/)
  assert.equal(dialog.visible.value, true)
  assert.equal(saved.length, 0)
  dialog.days.value[1].date = first.businessDate
  await dialog.submit()
  assert.match(dialog.error.value, /同一天/)
  assert.equal(saved.length, 0)
  dialog.days.value[1].date = '2026-12-20'
  await dialog.submit()
  assert.equal(saved[0].initialQuantity, 5000)
  assert.equal(saved[0].initialDate, first.businessDate)
  assert.equal(saved[0].productionDate, '2026-12-20')
  assert.equal(saved[0].quantity, 5000)
  first.dailyProductionQuantity = 5000
  process.pqcTaskOptions.push({ ...first, pqcTaskId: 102, businessDate: '2026-12-20' })
  dialog.open(process, first, true)
  assert.equal(dialog.days.value.length, 1)
  dialog.days.value[0].date = '2026-12-21'
  await dialog.submit()
  assert.equal(saved[1].initialQuantity, undefined)
  assert.equal(saved[1].productionDate, '2026-12-21')
  assert.equal(saved[1].quantity, 1000)
  assert.equal(dialog.visible.value, false)
  first.taskStatus = 'CONFIRMED'
  first.dailyProductionQuantity = null
  dialog.open(process, first, true)
  assert.deepEqual([...dialog.days.value], [{ date: '' }])
})
