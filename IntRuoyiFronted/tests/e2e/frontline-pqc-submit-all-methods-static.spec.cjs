const assert = require('node:assert/strict')
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const apply = declaration('applyPqcTaskOptionToDraft')
assert.match(
  apply,
  /getPqcTaskDraft\(option\)[\s\S]*pqcDraft.inspectionQuantity = storedDraft.inspectionQuantity[\s\S]*pqcDraft.scrapQuantity = storedDraft.scrapQuantity/
)
assert.doesNotMatch(apply, /clearPqcPieceValues|clearPqcLocalTaskData/)
const item = (itemCode) => ({ itemCode, itemName: itemCode, applicableInspectionTypes: ['PATROL'] })
const scope = {
  inspectionRuleKey: 'PATROL',
  inspectionType: 'PATROL',
  businessDate: '2026-08-01',
  shiftCode: 'A',
  roundNo: 2
}
const first = {
  ...scope,
  pqcTaskId: 1,
  taskStatus: 'PENDING',
  inspectionItems: [item('A'), item('B')]
}
const second = { ...scope, pqcTaskId: 2, taskStatus: 'PENDING', inspectionItems: [item('C')] }
const done = { ...scope, pqcTaskId: 3, taskStatus: 'SUBMITTED', inspectionItems: [item('D')],
  submittedById: 4, submittedByName: '检验员', submittedAt: 1000 }
const current = {
  qaProcessName: '清洗',
  inspectionItems: [...first.inspectionItems, ...second.inspectionItems, ...done.inspectionItems],
  pqcTaskOptions: [first, second, done]
}
const ctx = {
  activePqcTaskOption: { value: first },
  selectedPqcDailyProcesses: { value: [current] },
  selectedPqcBusinessDate: { value: scope.businessDate },
  isExecutableFrontlinePqcTaskOption: () => true,
  resolveFrontlinePqcTaskInvalidFields: () => [],
  formatPqcTaskOptionLabel: () => '巡检',
  pqcBatchSignatureValidating: { value: false },
  payloadLoading: { value: false },
  pqcBatchSelectedTaskIds: {},
  pqcBatchSelectedProcessCount: {},
  isPqcNavigationUnavailable: { value: false },
  pqcSubmitResultUncertain: { value: false },
  computed: get => ({ get value() { return get() } }),
  toDateTimeValue: value => new Date(value),
  pqcRouteInspectionRows: {
    value: [first, first, second, done].map((taskOption, i) => ({
      taskOption, rowKey: String(i), process: { qaProcessId: 1, regulationVersionId: 7 }
    }))
  }
}
const api = loadPanelFunctions(
  [
    'getPqcCurrentSubmitTaskContexts',
    'pqcTaskOptionIncludesItem',
    'hasPqcTaskOptionSnapshot',
    'getPqcTaskOptions',
    'getBrowsablePqcTaskOptions',
    'isFrontlinePqcProcess', 'isSameProcess', 'pqcSignatureGroups', 'isPqcBatchRowSelectable',
    'handlePqcBatchSelectionChange'
  ],
  ctx
)
assert.deepEqual(
  Array.from(api.getPqcCurrentSubmitTaskContexts(), (c) => c.taskOption.pqcTaskId),
  [1, 2]
)
for (const change of [
  { roundNo: 1 },
  { businessDate: '2026-08-02' },
  { shiftCode: 'B' },
  { inspectionRuleKey: 'FIRST' },
  { inspectionType: 'FIRST' },
  { taskStatus: 'CANCELLED' }
]) {
  current.pqcTaskOptions = [first, { ...second, ...change }, done]
  assert.throws(api.getPqcCurrentSubmitTaskContexts, /清洗 · C缺少巡检检验任务/)
}
api.handlePqcBatchSelectionChange([ctx.pqcRouteInspectionRows.value[0]])
assert.equal(ctx.pqcBatchSelectedProcessCount.value, 1)
assert.deepEqual(Array.from(ctx.pqcBatchSelectedTaskIds.value), [1, 2])
const submit = declaration('handleConfirmPqcSubmit')
assert.match(submit, /rowTaskId !== undefined && batchTaskIds.length\) throw new Error/)
assert.match(
  submit,
  /pqcRouteInspectionRows.value.some[\s\S]*taskOption.taskStatus !== 'PENDING'[\s\S]*batchTasks.length \? batchTasks : rowTask \? \[rowTask\] : \[\]/
)
assert.match(
  submit,
  /for \(const taskOption of tasksToSubmit\)[\s\S]*assertPqcCurrentProcessAllMethodSubmissionReady\(taskOption\)[\s\S]*tasksToSubmit.map\(buildPqcInspectionSubmitPayloadForTask\)[\s\S]*buildPqcInspectionSubmitPayloads\(\)[\s\S]*for \(const indices of groups.values\(\)\)[\s\S]*const payloads = indices.map\(i => submitPayloads\[i\]\)[\s\S]*submitFrontlinePqcProcess\(payloads, options\)/
)
assert.match(
  declaration('buildPqcInspectionSubmitPayloads'),
  /getPqcCurrentSubmitTaskContexts\(\)[\s\S]*taskContexts.map[\s\S]*buildPqcInspectionSubmitPayloadForTask\(taskOption\)/
)
assert.match(
  submit,
  /resetPqcSubmissionDrafts\(submitPayloads.map\(\(payload\) => payload.pqcTaskId\), submitReceipts, submittedByName\)/
)
