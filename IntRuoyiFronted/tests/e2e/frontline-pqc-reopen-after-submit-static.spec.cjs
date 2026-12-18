const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const read = (relativePath) =>
  fs.readFileSync(path.join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const panelSource = read('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const contextSource = read('src/views/mes/pro/feedback/frontlineDeviceEmployeeContext.ts')

const blockBetween = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.ok(start >= 0, `missing start token: ${startToken}`)
  const end = source.indexOf(endToken, start + startToken.length)
  assert.ok(end > start, `missing end token after ${startToken}: ${endToken}`)
  return source.slice(start, end)
}

assert.match(
  contextSource,
  /export const invalidateFrontlinePqcProcessCacheForActiveOrder\s*=/,
  'Submitting PQC must have an explicit cache invalidation helper for the active order.'
)
const invalidateBlock = blockBetween(
  contextSource,
  'export const invalidateFrontlinePqcProcessCacheForActiveOrder',
  'const getPqcProcessesWithCache'
)
assert.match(
  invalidateBlock,
  /pqcProcessOptionsCache\.delete\(cacheKey\)/,
  'PQC active-order cache invalidation must remove cached process snapshots.'
)
assert.match(
  invalidateBlock,
  /pqcProcessOptionsRequests\.delete\(requestKey\)/,
  'PQC active-order cache invalidation must also discard in-flight request handles.'
)
assert.match(
  contextSource,
  /pqcProcessCacheInvalidationVersionByOrder/,
  'PQC process cache writes must be guarded against stale in-flight responses after invalidation.'
)

const importBlock = blockBetween(
  panelSource,
  'import {\n  FRONTLINE_PQC_NO_PENDING_ORDER_TEXT',
  "} from './frontlineDeviceEmployeeContext'"
)
assert.match(
  importBlock,
  /invalidateFrontlinePqcProcessCacheForActiveOrder/,
  'PQC submit panel must import the active-order cache invalidation helper.'
)

assert.match(
  panelSource,
  /const updatePqcSubmittedTasksInProcess\s*=\s*\(/,
  'PQC submit panel must update task status through a reusable process snapshot helper.'
)
assert.match(
  panelSource,
  /const syncPqcSubmittedTasksInProcessOptions\s*=\s*\(/,
  'PQC submit panel must synchronize the process picker options after submit.'
)
const { loadPanelFunctions } = require('./frontline-production-panel.cjs')
const original = {
  activeOrderId: 1,
  pqcTaskOptions: [
    { pqcTaskId: 1, taskStatus: 'PENDING', returnedSubmission: {} },
    { pqcTaskId: 2, taskStatus: 'PENDING' }
  ]
}
const other = { ...original, activeOrderId: 2 }
const deviceState = { selectedProcess: original, processOptions: [original, other] }
const invalidated = []
let next
const { markPqcTasksSubmittedAndSelectNext } = loadPanelFunctions(
  [
    'withPqcTaskOptions',
    'updatePqcSubmittedTasksInProcess',
    'syncPqcSubmittedTasksInProcessOptions',
    'markPqcTasksSubmittedAndSelectNext'
  ],
  {
    deviceState,
    isFrontlinePqcProcess: () => true,
    invalidateFrontlinePqcProcessCacheForActiveOrder: (state, id) => {
      assert.equal(state, deviceState)
      invalidated.push(id)
    },
    getDefaultPqcTaskOption: (p) => p.pqcTaskOptions.find((t) => t.taskStatus === 'PENDING'),
    applyPqcTaskOptionToDraft: (t) => {
      next = t.pqcTaskId
    }
  }
)
markPqcTasksSubmittedAndSelectNext(
  [1],
  new Map([[1, { pqcEventId: 71, serverSubmitTime: 81 }]]),
  '员工甲'
)
for (const p of [deviceState.selectedProcess, deviceState.processOptions[0]]) {
  const task = p.pqcTaskOptions[0]
  assert.equal(task.taskStatus, 'SUBMITTED')
  assert.equal(task.currentReviewStatus, 'PENDING')
  assert.equal(task.returnedSubmission, undefined)
  assert.equal(task.submittedEventId, 71)
  assert.equal(task.submittedByName, '员工甲')
  assert.equal(task.submittedAt, 81)
  assert.equal(p.taskSummary.pendingCount, 1)
  assert.equal(p.taskSummary.submittedCount, 1)
  assert.equal(p.taskSummary.state, 'MIXED')
}
assert.equal(deviceState.processOptions[1], other)
assert.equal(next, 2)
assert.deepEqual(invalidated, [1])
