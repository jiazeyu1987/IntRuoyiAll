const assert = require('node:assert/strict')
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const persistBlock = declaration('persistCurrentPqcTaskDraft')
assert.match(
  persistBlock,
  /activePqcTaskOptionId\.value/,
  'PQC draft persistence must identify the task by the active task id.'
)
assert.doesNotMatch(
  persistBlock,
  /const taskOption = activePqcTaskOption\.value/,
  'PQC draft persistence must not re-derive the task from the newly selected item tab.'
)
assert.match(
  persistBlock,
  /getPqcTaskOptions\(process\)[\s\S]*pqcTaskId === activeTaskId/,
  'PQC draft persistence must resolve the previous task from the selected process task list.'
)

const task = {
  pqcTaskId: 12,
  regulationVersionId: 1,
  qaProcessId: 3,
  inspectionType: 'PATROL',
  businessDate: '2026-08-01',
  shiftCode: 'A',
  roundNo: 1,
  plannedInspectionQuantity: 2
}
const ctx = {
  isFrontlinePqcProcess: () => true,
  getPqcProcessForTaskOption: () => ({ activeOrderId: 20, routeId: 2 }),
  pqcTaskDrafts: {}
}
const api = loadPanelFunctions(
  [
    'getPqcTaskDraftKey',
    'getPqcTaskDraft',
    'createPqcTaskDraftState',
    'getPqcItemSelectionKey',
    'getPqcPieceStateKeyForTask'
  ],
  ctx
)
api.getPqcTaskDraft(task).scrapQuantity = 1
for (const change of [
  { pqcTaskId: 13 },
  { qaProcessId: 4 },
  { roundNo: 2 },
  { businessDate: '2026-08-02' },
  { quantitySourceEventId: 7 }
]) {
  assert.equal(api.getPqcTaskDraft({ ...task, ...change }).scrapQuantity, 0)
}
assert.equal(api.getPqcTaskDraft(task).scrapQuantity, 1)
assert.notEqual(
  api.getPqcPieceStateKeyForTask('A', task),
  api.getPqcPieceStateKeyForTask('A', { ...task, pqcTaskId: 13 })
)
assert.notEqual(
  api.getPqcPieceStateKeyForTask('A', task),
  api.getPqcPieceStateKeyForTask('B', task)
)
const key = (id) =>
  api.getPqcItemSelectionKey(
    { ...task, returnedSubmission: { row: { rejectedReviewId: id } } },
    'A'
  )
assert.notEqual(key(1), key(2))
assert.notEqual(key(1), api.getPqcItemSelectionKey(task, 'A'))
