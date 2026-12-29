const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { test } = require('node:test')
const { computed, ref, nextTick, watch } = require('vue')
const { loadPanelFunctions, panel } = require('../e2e/frontline-production-panel.cjs')

function utility(file) {
  const source = fs.readFileSync(require.resolve('../../src/views/mes/pro/' + file), 'utf8')
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  })
  const api = {}
  new Function('exports', outputText)(api)
  return api
}
const { previewBatchRanges, ALL_PQC_RANGES } = utility('processpool/qaBatchRanges.ts')
const { fillMissingPqcChoiceValues } = utility('feedback/frontlinePqcBatchPass.ts')

test('preview uses process identity, not label, and reports gaps and overlaps', () => {
  const steps = ['P:A', 'P:B', 'C:2:A', 'C:3:A'].map((key, i) => ({ key, name: String(i + 1) }))
  const rules = [
    { name: '首尾', mode: 'CUSTOM', processKeys: ['P:A', 'C:3:A'] },
    { name: '中间', mode: 'BETWEEN', startKey: 'P:A', endKey: 'C:3:A', includeStart: false, includeEnd: false }
  ]
  assert.deepEqual(previewBatchRanges(rules, steps), { members: ['1、4', '2、3'], issues: [] })
  rules[1].includeStart = true
  rules[0].processKeys.pop()
  assert.deepEqual(previewBatchRanges(rules, steps).issues, ['1 被重复划分', '未划分：4'])
})

function setup() {
  const day = '2026-12-18'
  const item = { key: 'K', itemCode: 'K', applicableInspectionTypes: ['FIRST', 'PATROL'], type: 'choice' }
  const processes = ['前', '中', '后', '前'].map((batchRangeName, i) => ({
    qaProcessId: i + 1, regulationVersionId: 3, batchRangeName, inspectionItems: [item],
    inspectionTypeRules: [{ key: 'FIRST' }, { key: 'PATROL' }],
    pqcTaskOptions: ['FIRST', 'PATROL'].map((inspectionRuleKey, j) => ({
      pqcTaskId: i * 10 + j + 1, businessDate: day, inspectionRuleKey, inspectionItems: [item],
      ...(i === 3 && j === 0
        ? { taskStatus: 'SUBMITTED', submittedById: 1, submittedByName: '检验员', submittedAt: 1000 }
        : { taskStatus: 'PENDING' })
    }))
  }))
  const selected = []
  const errors = []
  const ctx = {
    computed, ref, nextTick, ALL_PQC_RANGES, allSwitchablePqcProcessOptions: ref(processes),
    isPqcSpecificTaskEntry: ref(false), selectedPqcBusinessDate: ref(day), selectedPqcPatrolRound: ref(), activePqcTaskOptionId: ref(),
    getBrowsablePqcTaskOptions: process => process.pqcTaskOptions,
    mapPqcInspectionItem: item => item, getPqcRowApproval() {}, toDateTimeValue: value => new Date(value),
    isPqcNavigationUnavailable: ref(false), isPqcProcessNavigationBlocked: ref(false),
    pqcBatchSignatureValidating: ref(false), payloadLoading: ref(false), pqcSubmitResultUncertain: ref(false),
    hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false), pqcBatchSelectedTaskIds: ref([]),
    pqcBatchSelectedProcessCount: ref(0), pqcBatchSelectionMode: ref(false), pqcBatchSignatureTaskIds: ref([]),
    pqcInspectionTableRef: ref({ toggleRowSelection: row => selected.push(row), clearSelection: () => { selected.length = 0 } }),
    getPqcInspectionQuantityForItem: () => 1, getPqcPieceStateKeyForTask: (_, task) => String(task.pqcTaskId),
    getPqcStoredPieceValues: () => [''], pqcPieceValues: {}, pqcChoiceEditingStateKeys: {},
    message: { success() {}, info() {} }, markPqcTaskTouched() {}, fillMissingPqcChoiceValues,
    showFrontlineError: e => errors.push(String(e)), clearFrontlineError() {}, pqcMissingInspectionCell: ref(),
    pqcSubmitGuard: { capture: () => () => true }, assertPqcFormalSubmissionReady() {}
  }
  const api = loadPanelFunctions([
    'PQC_INSPECTION_RULE_ORDER', 'PQC_INSPECTION_RULE_TYPES', 'pqcTaskOptionIncludesItem', 'selectedPqcRange',
    'pqcRangePreferenceError', 'pqcRangeNames', 'pqcRouteInspectionRows', 'isFrontlinePqcProcess', 'isSameProcess', 'pqcSignatureGroups',
    'hasPqcBatchSelectableRows', 'hasPqcBatchPassChoices', 'handlePqcBatchPass', 'isPqcBatchRowSelectable',
    'handlePqcBatchSelectionChange', 'startPqcBatchSelection', 'resetPqcBatchSignatureState', 'handlePqcBatchSignatureAction'
  ], ctx)
  return { api, ctx, selected, errors }
}

test('inspection defaults to all ranges and includes only pending tasks in batch pass and signature', () => {
  assert.match(panel, /<el-select v-model="selectedPqcRange"[^>]*>\s*<el-option label="全部" :value="ALL_PQC_RANGES"/)
  assert.match(panel, /readPreference\('inspection\.range'\)/)
  const { api, ctx, selected } = setup()
  assert.equal(api.selectedPqcRange.value, ALL_PQC_RANGES)
  assert.equal(api.hasPqcBatchPassChoices.value, false)
  assert.equal(api.hasPqcBatchSelectableRows.value, true)
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value.filter(row => [1, 3].includes(row.process.qaProcessId)))
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['1', '2', '21', '22'])
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['1', '2', '11', '12', '21', '22', '32'])
  api.handlePqcBatchSelectionChange([])
  api.startPqcBatchSelection()
  assert.deepEqual(selected.map(row => row.process.qaProcessId), [1, 2, 3, 4])
  api.handlePqcBatchSelectionChange(selected)
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [1, 2, 11, 12, 21, 22, 32])
})

test('changing ranges clears selection, and without a saved preference a new order or task entry starts at all ranges', async () => {
  const { api, ctx } = setup()
  const order = ref({ activeOrderId: 1 })
  const context = {
    ...api, watch, ALL_PQC_RANGES, selectedActiveOrder: order, currentLoginUserId: ref(1),
    isPqcSpecificTaskEntry: ref(false), isPqcMode: ref(true), preferencesEnabled: ref(false),
    activeOrderSelectionLoading: ref(false), deviceState: { loadingProcesses: false },
    readPreference() {}, rememberPreference() {}
  }
  Object.assign(context, loadPanelFunctions(['restorePqcRangePreference'], context))
  const source = panel.slice(panel.indexOf('watch([', panel.indexOf('const resetPqcBatchSignatureState =')),
    panel.indexOf('const inspectionPosition ='))
  new Function(...Object.keys(context), source)(...Object.values(context))
  api.startPqcBatchSelection()
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  assert.ok(ctx.pqcBatchSelectedTaskIds.value.length)
  api.selectedPqcRange.value = '中'
  assert.equal(ctx.pqcBatchSelectedTaskIds.value.length, 0)
  assert.equal(ctx.pqcBatchSelectionMode.value, false)
  order.value = { activeOrderId: 2 }
  await nextTick()
  assert.equal(api.selectedPqcRange.value, ALL_PQC_RANGES)
  api.selectedPqcRange.value = '前'
  context.isPqcSpecificTaskEntry.value = true
  await nextTick()
  assert.equal(api.selectedPqcRange.value, ALL_PQC_RANGES)
})

test('an unavailable remembered range blocks every row including processes without a range', () => {
  const { api, ctx } = setup()
  ctx.allSwitchablePqcProcessOptions.value[0].batchRangeName = undefined
  api.pqcRangePreferenceError.value = '请重新选择检验范围'
  assert.ok(api.pqcRouteInspectionRows.value.every(row => row.outsideBatchRange))
  assert.equal(api.hasPqcBatchSelectableRows.value, false)
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  assert.equal(ctx.pqcBatchSelectedTaskIds.value.length, 0)
})

test('unsegmented inspection keeps manual selection and does not auto-check tasks', () => {
  const { api, ctx, selected } = setup()
  ctx.allSwitchablePqcProcessOptions.value.forEach(process => { process.batchRangeName = undefined })
  assert.equal(api.pqcRangeNames.value.length, 0)
  assert.equal(api.hasPqcBatchPassChoices.value, false)
  api.startPqcBatchSelection()
  assert.equal(selected.length, 0)
})

test('range selection constrains batch pass, select-all, signature and stale task IDs', async () => {
  const { api, ctx, selected, errors } = setup()
  api.selectedPqcRange.value = '前'
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), [])
  api.handlePqcBatchSelectionChange([api.pqcRouteInspectionRows.value[0]])
  assert.equal(api.hasPqcBatchPassChoices.value, true)
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['1', '2'])
  api.handlePqcBatchSelectionChange([])
  api.startPqcBatchSelection()
  assert.deepEqual(selected.map(row => row.process.qaProcessId), [1, 4])
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [1, 2, 32])
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['1', '2', '32'])
  await api.handlePqcBatchSignatureAction([11])
  assert.match(errors[0], /超出当前检验范围/)
  api.resetPqcBatchSignatureState()
  await nextTick()
  assert.equal(selected.length, 0)
  assert.equal(ctx.pqcBatchSelectedTaskIds.value.length, 0)
  api.selectedPqcRange.value = '中'
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [11, 12])
})


test('leader defaults to all eligible submissions, specific ranges still match both order and name', () => {
  const page = fs.readFileSync('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', 'utf8')
  assert.match(page, /v-model="pqcApprovalRange"[^>]*@change="clearApprovalSelection">\s*<el-option label="全部" :value="ALL_PQC_RANGES"/)
  assert.match(page, /:all-pqc-ranges="pqcApprovalRange === ALL_PQC_RANGES"/)
  assert.doesNotMatch(page, /readPreference\('leader\.range'\)/)
  const source = page.slice(page.indexOf('const pqcApprovalRange ='), page.indexOf('const refreshBatchApprovedSubmissions ='))
  const context = {
    computed, ref, ALL_PQC_RANGES, activeLeaderTab: ref('PQC'), isProductionLeader: ref(false),
    isSubmissionHead: row => row.head, canReviewSubmission: row => row.pending,
    selectedApprovalRows: ref([]), approvalTable: ref(),
    submissionList: ref([[1, '前段'], [1, '后段'], [2, '前段'], [3, undefined]].map(([activeOrderId, batchRangeName]) =>
      ({ activeOrderId, batchRangeName, head: true, pending: true, workOrderCode: `W${activeOrderId}` })))
  }
  const { outputText } = ts.transpileModule(source + '\nreturn { canBatchApproveSubmission, pqcApprovalRange, pqcApprovalRanges, clearApprovalSelection }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  })
  const actions = new Function(...Object.keys(context), outputText)(...Object.values(context))
  const rows = context.submissionList.value
  assert.equal(actions.pqcApprovalRange.value, ALL_PQC_RANGES)
  assert.deepEqual(rows.filter(actions.canBatchApproveSubmission), [...rows])
  assert.equal(actions.canBatchApproveSubmission({ ...rows[0], pending: false }), false)
  assert.equal(actions.canBatchApproveSubmission({ ...rows[0], head: false }), false)
  actions.pqcApprovalRange.value = actions.pqcApprovalRanges.value[0].key
  assert.deepEqual(rows.filter(actions.canBatchApproveSubmission), [rows[0]])
  context.selectedApprovalRows.value = [rows[0]]
  actions.clearApprovalSelection()
  assert.equal(context.selectedApprovalRows.value.length, 0)
  rows[0].pending = false
  assert.equal(rows.filter(actions.canBatchApproveSubmission).length, 0)
})

test('selecting an added day only fills and signs that day of the same process', () => {
  const { api, ctx } = setup()
  const tasks = ctx.allSwitchablePqcProcessOptions.value[0].pqcTaskOptions
  tasks.forEach(t => { t.dailyProductionQuantity = 5000 })
  tasks.push(...tasks.map(t => ({ ...t, businessDate: '2026-12-19', pqcTaskId: 100 + t.pqcTaskId })))
  const rows = api.pqcRouteInspectionRows.value
  assert.deepEqual(rows.slice(0, 4).map(row => row.taskOption.pqcTaskId), [1, 2, 101, 102])
  assert.equal(api.pqcSignatureGroups.value.get(rows[0].rowKey).rowspan, 2)
  assert.equal(api.pqcSignatureGroups.value.get(rows[2].rowKey).rowspan, 2)
  api.handlePqcBatchSelectionChange([rows[2]])
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [101, 102])
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['101', '102'])
})
