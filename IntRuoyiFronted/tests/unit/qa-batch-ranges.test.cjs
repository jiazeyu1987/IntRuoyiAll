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
const { previewBatchRanges } = utility('processpool/qaBatchRanges.ts')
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
    computed, ref, nextTick, allSwitchablePqcProcessOptions: ref(processes),
    selectedPqcBusinessDate: ref(day), selectedPqcPatrolRound: ref(), activePqcTaskOptionId: ref(),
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
    'pqcRangeNames', 'pqcRouteInspectionRows', 'isFrontlinePqcProcess', 'isSameProcess', 'pqcSignatureGroups',
    'hasPqcBatchSelectableRows', 'hasPqcBatchPassChoices', 'handlePqcBatchPass', 'isPqcBatchRowSelectable',
    'handlePqcBatchSelectionChange', 'startPqcBatchSelection', 'resetPqcBatchSignatureState', 'handlePqcBatchSignatureAction'
  ], ctx)
  return { api, ctx, selected, errors }
}

function openInspection(storage, processes) {
  const { api, ctx, errors } = setup()
  if (processes) ctx.allSwitchablePqcProcessOptions.value = processes
  const order = ref({ activeOrderId: 1 })
  const context = {
    ...api, watch, selectedActiveOrder: order, currentLoginUserId: ref(1), preferencesReady: ref(true),
    isPqcSpecificTaskEntry: ref(false), readPreference: key => storage.get(key),
    rememberPreference: (key, value) => storage.set(key, value)
  }
  const source = panel.slice(panel.indexOf('const rememberSelectedPqcRange ='), panel.indexOf('const inspectionPosition ='))
  const { outputText } = ts.transpileModule(source + '\nreturn rememberSelectedPqcRange', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  })
  const remember = new Function(...Object.keys(context), outputText)(...Object.values(context))
  const choose = name => {
    api.selectedPqcRange.value = name
    remember(name)
  }
  return { api, ctx, errors, order, choose, context }
}

test('inspection restores the last manual range only when the loaded order offers it', async () => {
  assert.match(panel, /<el-select v-model="selectedPqcRange"[^>]*@change="rememberSelectedPqcRange"/)
  const storage = new Map()
  const first = openInspection(storage)
  assert.equal(first.api.selectedPqcRange.value, undefined)
  first.choose('前')
  first.api.startPqcBatchSelection()
  first.api.handlePqcBatchSelectionChange(first.api.pqcRouteInspectionRows.value)
  assert.ok(first.ctx.pqcBatchSelectedTaskIds.value.length)
  first.choose('中')
  assert.equal(first.ctx.pqcBatchSelectedTaskIds.value.length, 0)
  const { api, ctx, order } = openInspection(storage, [])
  assert.equal(api.selectedPqcRange.value, undefined)
  const options = first.ctx.allSwitchablePqcProcessOptions.value
  ctx.allSwitchablePqcProcessOptions.value = options
  await nextTick()
  assert.equal(api.selectedPqcRange.value, '中')
  assert.equal(ctx.pqcBatchSelectionMode.value, false)
  assert.equal(ctx.pqcBatchSelectedTaskIds.value.length, 0)
  order.value = { activeOrderId: 2 }
  ctx.allSwitchablePqcProcessOptions.value = [options[0]]
  await nextTick()
  assert.equal(api.selectedPqcRange.value, undefined)
  assert.equal(api.hasPqcBatchPassChoices.value, false)
  ctx.allSwitchablePqcProcessOptions.value = [{ ...options[0], batchRangeName: undefined }]
  await nextTick()
  assert.equal(api.selectedPqcRange.value, undefined)
  assert.equal(api.hasPqcBatchPassChoices.value, true)
  order.value = { activeOrderId: 3 }
  ctx.allSwitchablePqcProcessOptions.value = options
  await nextTick()
  assert.equal(api.selectedPqcRange.value, '中')
})

test('task entry and missing identity cannot restore a regular range', async () => {
  const storage = new Map([['inspection.range', '后']])
  const { api, context, choose } = openInspection(storage)
  assert.equal(api.selectedPqcRange.value, '后')
  context.isPqcSpecificTaskEntry.value = true
  await nextTick()
  assert.equal(api.selectedPqcRange.value, undefined)
  choose('中')
  assert.equal(storage.get('inspection.range'), '后')
  context.isPqcSpecificTaskEntry.value = false
  context.preferencesReady.value = false
  await nextTick()
  assert.equal(api.selectedPqcRange.value, undefined)
})

test('range selection constrains batch pass, select-all, signature and stale task IDs', async () => {
  const { api, ctx, selected, errors } = setup()
  assert.equal(api.hasPqcBatchPassChoices.value, false)
  assert.equal(api.hasPqcBatchSelectableRows.value, false)
  api.handlePqcBatchPass()
  assert.deepEqual(ctx.pqcPieceValues, {})
  api.selectedPqcRange.value = '前'
  api.handlePqcBatchPass()
  assert.deepEqual(Object.keys(ctx.pqcPieceValues), ['1', '2', '32'])
  api.startPqcBatchSelection()
  assert.deepEqual(selected.map(row => row.process.qaProcessId), [1, 4])
  api.handlePqcBatchSelectionChange(api.pqcRouteInspectionRows.value)
  assert.deepEqual([...ctx.pqcBatchSelectedTaskIds.value], [1, 2, 32])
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


test('leader select-all keeps orders separate even when the range names are identical', () => {
  const page = fs.readFileSync('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', 'utf8')
  const source = page.slice(page.indexOf('const approvalRangeKey ='), page.indexOf('const refreshBatchApprovedSubmissions ='))
  const context = {
    computed, activeLeaderTab: ref('PQC'), isProductionLeader: ref(false),
    isSubmissionHead: row => row.head, canReviewSubmission: row => row.pending,
    selectedApprovalRows: ref([]), approvalTable: ref(), pqcApprovalRange: ref(),
    submissionList: ref([[1, '前段'], [1, '后段'], [2, '前段'], [3, undefined]].map(([activeOrderId, batchRangeName]) =>
      ({ activeOrderId, batchRangeName, head: true, pending: true, workOrderCode: `W${activeOrderId}` })))
  }
  const { outputText } = ts.transpileModule(source + '\nreturn { canBatchApproveSubmission, pqcApprovalRanges, clearApprovalSelection }', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  })
  const actions = new Function(...Object.keys(context), outputText)(...Object.values(context))
  const rows = context.submissionList.value
  assert.equal(rows.filter(actions.canBatchApproveSubmission).length, 0)
  context.pqcApprovalRange.value = actions.pqcApprovalRanges.value[0].key
  assert.deepEqual(rows.filter(actions.canBatchApproveSubmission), [rows[0]])
  context.selectedApprovalRows.value = [rows[0]]
  actions.clearApprovalSelection()
  assert.equal(context.selectedApprovalRows.value.length, 0)
  rows[0].pending = false
  assert.equal(rows.filter(actions.canBatchApproveSubmission).length, 0)
})
