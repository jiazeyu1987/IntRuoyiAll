const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')

const readSource = (relativePath) => {
  const absolutePath = path.join(repoRoot, relativePath)
  assert.equal(fs.existsSync(absolutePath), true, `missing required file: ${relativePath}`)
  return fs.readFileSync(absolutePath, 'utf8')
}

const detailPage = readSource('src/views/dcc/controlled-file/detail/index.vue')

assert.match(
  detailPage,
  /const canLoadApprovalDetail = Boolean\(taskId\) \|\| checkPermi\(\['bpm:process-instance:query'\]\)/,
  'DCC detail must allow precise task reads or retain process-query permission for general reads'
)
assert.match(
  detailPage,
  /canLoadApprovalDetail\s*\?\s*ProcessInstanceApi\.getApprovalDetail\(\{ processInstanceId, taskId \}\)\s*:\s*Promise\.resolve\(null\)/,
  'DCC detail must request approval detail only through the task-or-process permission decision'
)
assert.match(
  detailPage,
  /approvalTodoTask\.value = findCurrentUserTodoTask\(normalizedTaskList\)/,
  'DCC detail must still resolve the current approver task from the task list'
)
assert.match(
  detailPage,
  /findCurrentUserTodoTask[\s\S]*task\.assigneeUser\?\.id[\s\S]*task\.assigneeUserId[\s\S]*task\.assignee/,
  'DCC detail must match the current approver from assigneeUser, assigneeUserId, or Flowable assignee fields'
)
assert.match(
  detailPage,
  /TaskApi\.getTaskListByProcessInstanceId\(processInstanceId\)/,
  'DCC detail must keep loading the process task list for stage progress and current task actions'
)
assert.doesNotMatch(
  detailPage,
  /catch\s*\([^)]*\)\s*=>\s*(null|undefined|Promise\.resolve)/,
  'DCC detail must not swallow approval-detail errors; it should avoid unauthorized reads by permission gate'
)

const backend = path.resolve(repoRoot, '..', 'IntRuoyiBackend/yudao-module-bpm/src/main/java/cn/iocoder/yudao/module/bpm/controller/admin/task')
const taskController = fs.readFileSync(path.join(backend, 'BpmTaskController.java'), 'utf8')
const processController = fs.readFileSync(path.join(backend, 'BpmProcessInstanceController.java'), 'utf8')
assert.match(taskController, /@bpmDccTaskReadAccess\.canRead\(authentication\.principal\.id, #processInstanceId, null\)/,
  'task-list read must use the precise DCC current-task grant')
assert.match(processController, /@bpmDccTaskReadAccess\.canRead\(authentication\.principal\.id, #reqVO\.processInstanceId, #reqVO\.taskId\)/,
  'approval-detail read must validate both process and precise task through the DCC grant')
assert.match(detailPage, /validateApplicationApprovalRead\(processInstanceId, taskId, taskList\)/,
  'task reads must retain round and task identity validation')
assert.match(detailPage, /approvalProgressError\.value = resolveReadSideErrorMessage\(cause,/,
  'approval read failures must remain visible')

console.log('PASS: DCC detail own task approval static contract')
