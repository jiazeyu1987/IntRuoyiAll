const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '..', '..')
const workspaceRoot = path.resolve(frontendRoot, '..')
const panel = fs.readFileSync(
  path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
)
const api = fs.readFileSync(
  path.join(frontendRoot, 'src/api/mes/pro/feedback/index.ts'),
  'utf8'
)
const service = fs.readFileSync(
  path.join(
    workspaceRoot,
    'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java'
  ),
  'utf8'
)
const requestVo = fs.readFileSync(
  path.join(
    workspaceRoot,
    'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/vo/frontline/MesFrontlinePqcSubmitReqVO.java'
  ),
  'utf8'
)
const realFlow = fs.readFileSync(
  path.join(frontendRoot, 'tests/e2e/role-requirement-matrix-real-flow.e2e.js'),
  'utf8'
)

const submitInterface = api.match(
  /export interface FrontlinePqcInspectionSubmitReqVO \{([\s\S]*?)\n\}/
)?.[1] || ''
for (const clientSourceField of ['deviceAccountId', 'deviceId', 'workstationId']) {
  assert.doesNotMatch(
    submitInterface,
    new RegExp(`\\b${clientSourceField}\\b`),
    `PQC frontend submit contract must not accept client-owned ${clientSourceField}.`
  )
}

const payloadBuilder = panel.match(
  /const buildPqcInspectionSubmitPayloadForTask = \([\s\S]*?\r?\n\}\r?\n/
)?.[0] || ''
assert.ok(payloadBuilder, 'PQC per-task payload builder is missing')
assert.ok(submitInterface, 'PQC submit contract is missing')
assert.doesNotMatch(
  payloadBuilder,
  /productionSubmitEventId\s*:/,
  'PQC payload builder must not let employees manually bind a production submit event.'
)
for (const clientInference of [
  /userStore\.getUser/,
  /activeProductionDevice/,
  /process\?\.deviceId/,
  /process\?\.workstationId/,
  /missingFormalContext\.push\('deviceAccountId'\)/,
  /missingFormalContext\.push\('deviceId'\)/,
  /missingFormalContext\.push\('workstationId'\)/
]) {
  assert.doesNotMatch(
    payloadBuilder,
    clientInference,
    'PQC must not infer server-owned device context on the client.'
  )
}

for (const serverOwnedField of ['deviceAccountId', 'deviceId', 'workstationId']) {
  assert.doesNotMatch(
    requestVo,
    new RegExp(`private Long ${serverOwnedField};`),
    `PQC request VO must not expose server-owned ${serverOwnedField}.`
  )
}

const taskContext = service.match(/private Long applyPqcTaskContext\([\s\S]*?\r?\n    \}/)?.[0]
const identity = service.match(/private Long validatePqcTaskSubmissionIdentity\([\s\S]*?\r?\n    \}/)?.[0]
assert.match(taskContext, /command\.setDeviceAccountId\(loginUserId\)/)
assert.match(taskContext, /validatePqcTaskSubmissionIdentity\(command, task, loginUserId\)/)
assert.match(identity, /!versionLockedByOrder \|\| !regulationMatchesOrder[\s\S]*throw exception\(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH/)
assert.match(identity, /regulationItemBelongsToTask\(task, item\)[\s\S]*if \(!hasTaskItems\)[\s\S]*throw exception\(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH/)
assert.match(identity, /command\.setProductionSubmitEventId\(null\)/)
assert.doesNotMatch(identity, /resolveUniqueProductionSubmitEvent|EVENT_TYPE_PRODUCTION_SUBMIT/)
assert.match(payloadBuilder, /activeOrderId: process.activeOrderId[\s\S]*pqcTaskId: taskOption.pqcTaskId[\s\S]*regulationVersionId: taskOption.regulationVersionId[\s\S]*qaProcessId: taskOption.qaProcessId[\s\S]*actualEmployeeId: employee.userId/)
assert.match(realFlow, /async function selectFirstFormalPqcOption[\s\S]*option:not\(\[value=""\]\)[\s\S]*equipmentIds.includes\(id\)[\s\S]*selectOption\(value\)/)
assert.match(realFlow, /selectFirstFormalPqcOption\(row.locator\('\[data-pqc-equipment-select\]'\), item.equipmentIds\)/)
assert.doesNotMatch(realFlow, /data-pqc-equipment-number-select/)

const { requirePqcSubmitIdentity } = require('./role-requirement-matrix-real-flow.e2e.js')
const regulation = { activeOrderId: 5, pqcTaskId: 7, selectedRegulationVersionId: 12, qaProcessId: 19 }
const employee = { actualEmployeeId: 13 }
const payload = { activeOrderId: 5, pqcTaskId: 7, regulationVersionId: 12, qaProcessId: 19,
  actualEmployeeId: 13, signaturePassword: 'test-only' }
requirePqcSubmitIdentity(payload, regulation, employee)
for (const field of ['activeOrderId', 'pqcTaskId', 'regulationVersionId', 'qaProcessId', 'actualEmployeeId',
  'deviceAccountId', 'deviceId', 'workstationId', 'productionSubmitEventId', 'processPoolEventId', 'signatureId']) {
  assert.throws(() => requirePqcSubmitIdentity({ ...payload, [field]: 999 }, regulation, employee), new RegExp(field))
}
assert.throws(() => requirePqcSubmitIdentity({ ...payload, signaturePassword: '' }, regulation, employee), /签名/)
console.log('PASS: PQC signing uses the locked task and server-owned device account without a production event')
