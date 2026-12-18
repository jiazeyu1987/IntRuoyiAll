const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const workspaceRoot = path.resolve(frontendRoot, '..')
const backendRoot = path.join(workspaceRoot, 'IntRuoyiBackend')

const read = (filePath) => fs.readFileSync(filePath, 'utf8').replace(/\r\n/g, '\n')

const blockBetween = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.ok(start >= 0, `missing start token: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.ok(end > start, `missing end token after ${startToken}: ${endToken}`)
  return source.slice(start, end)
}

const panelSource = read(
  path.join(frontendRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
)
const feedbackApiSource = read(path.join(frontendRoot, 'src/api/mes/pro/feedback/index.ts'))
const submitReqSource = read(
  path.join(
    backendRoot,
    'yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/vo/frontline/MesFrontlinePqcSubmitReqVO.java'
  )
)
const pqcContextSource = read(
  path.join(
    backendRoot,
    'yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java'
  )
)
const eventServiceSource = read(
  path.join(
    backendRoot,
    'yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/MesProcessPoolEventServiceImpl.java'
  )
)
const createTablesSource = read(
  path.join(backendRoot, 'yudao-module-mes/src/test/resources/sql/create_tables.sql')
)

assert.match(
  feedbackApiSource,
  /export interface FrontlinePqcInspectionSubmitReqVO[\s\S]*scrapQuantity: number[\s\S]*signaturePassword: string/,
  'Frontend PQC submit payload must keep formal quantity and signature fields.'
)
assert.doesNotMatch(
  feedbackApiSource,
  /interface\s+FrontlinePqcInspectionSubmitReqVO[\s\S]*productionSubmitEventId/,
  'Frontend PQC submit payload must not expose manual production submit event binding.'
)
assert.doesNotMatch(
  submitReqSource,
  /@NotNull\(message = "绑定的生产提交事件不能为空"\)[\s\S]{0,120}private Long productionSubmitEventId;/,
  'Backend PQC submit request must not bean-validate productionSubmitEventId as required.'
)

assert.doesNotMatch(
  panelSource,
  /data-pqc-production-submit-select/,
  'Frontend PQC flow must not render a production submit binding select.'
)
assert.doesNotMatch(
  panelSource,
  /productionSubmitCandidates\.value[\s\S]{0,260}productionSubmitEvent/,
  'Frontend PQC readiness must not block on missing or multiple production submit candidates.'
)
assert.doesNotMatch(
  panelSource,
  /selectedPqcProductionSubmitEventId/,
  'Frontend PQC flow must not maintain a required selected production submit event state.'
)

const { declaration, element } = require('./frontline-production-panel.cjs')
for (const [name, target] of [
  ['handleValidate', 'targetTask'],
  ['handlePqcBatchSignatureAction', 'taskOption']
]) {
  const preflight = declaration(name)
  assert.ok(preflight.includes(`assertPqcSignatureAndQuantityReady(false, ${target})`))
  assert.ok(preflight.includes(`findPqcMissingInspectionCell(${target})`))
  assert.doesNotMatch(
    preflight,
    /productionSubmitCandidates|selectedPqcProductionSubmitEventId|FrontlineTemplateApi\.validatePayload/
  )
}
assert.doesNotMatch(
  element('frontline-pqc-entry-panel'),
  /data-pqc-production-submit-select|selectPqcInspectionType\('FINAL'\)/
)
assert.match(
  declaration('pqcRouteInspectionRows'),
  /process.inspectionTypeRules.some[\s\S]*process.finalInspectionApplicable/
)
assert.match(
  declaration('assertPqcItemEquipmentSelection'),
  /if \(!hasPqcEquipmentOptions\(item\)\)[\s\S]*return \{ selection, selectedOption: undefined \}/
)
assert.doesNotMatch(
  panelSource,
  /PQC检验不合格时必须手动填写不良说明/,
  'Frontend PQC submit path must not require a manual defect description for failed inspection.'
)
assert.doesNotMatch(
  panelSource,
  /validatePqcDefectDescription\(\)/,
  'Frontend PQC submit path must not call failed-inspection defect-description validation.'
)

assert.doesNotMatch(
  pqcContextSource,
  /requirePositive\(command\.getProductionSubmitEventId\(\), "productionSubmitEventId"\)/,
  'Backend PQC submit command validation must not require productionSubmitEventId.'
)
// 20260820 decoupling + backend-development.md: production events are not PQC identity.
const identityBlock = blockBetween(
  pqcContextSource,
  'private Long validatePqcTaskSubmissionIdentity(',
  'private List<MesFrontlinePqcInspectionItem> resolveSubmittedInspectionItems('
)
assert.match(
  identityBlock,
  /command\.setProductionSubmitEventId\(null\)/,
  'Formal PQC identity validation must clear production-event binding.'
)
assert.match(identityBlock, /requirePqcEmployee\(loginUserId,\s*command\.getActualEmployeeId\(\)\)/)
assert.match(identityBlock, /taskItemScopeMatches\(task\)/)
assert.match(
  identityBlock,
  /MesPqcQaSources.requireVersionIds\(activeOrder\)[\s\S]*orderLockedVersionIds.contains\(version.getId\(\)\)[\s\S]*if \(!versionLockedByOrder \|\| !regulationMatchesOrder\)[\s\S]*throw exception\(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH/
)
assert.match(
  identityBlock,
  /regulationItemBelongsToTask\(task, item\)[\s\S]*if \(!hasTaskItems\)[\s\S]*throw exception\(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH/
)
for (const field of ['ActiveOrderId', 'RegulationVersionId', 'QaProcessId']) {
  assert.match(
    identityBlock,
    new RegExp(`Objects\\.equals\\(command\\.get${field}\\(\\),\\s*task\\.get${field}\\(\\)\\)`),
    `PQC ${field} must match the formal task.`
  )
}
const submissionBlock = blockBetween(
  pqcContextSource,
  'public MesFrontlinePqcSubmitResult submitPqcInspection(',
  'private void requirePqcSubmitCommand('
)
assert.match(
  submissionBlock,
  /pqcTaskMapper\.selectInitialByIdForUpdate\(command\.getPqcTaskId\(\)\)/
)
assert.match(submissionBlock, /applyPqcTaskContext\(command,\s*task,\s*loginUserId\)/)
const contextBlock = blockBetween(
  pqcContextSource,
  'private Long applyPqcTaskContext(',
  'private Long validatePqcTaskSubmissionIdentity('
)
assert.match(contextBlock, /validatePqcTaskSubmissionIdentity\(command,\s*task,\s*loginUserId\)/)
for (const block of [submissionBlock, contextBlock, identityBlock]) {
  assert.doesNotMatch(
    block,
    /resolveUniqueProductionSubmitEvent|resolveProductionSubmitCandidates|setProductionSubmitEventId\((?!null\))/,
    'PQC submission must not query or bind a production submit event.'
  )
}
assert.match(
  pqcContextSource,
  /requirePqcEmployee\(loginUserId,\s*command\.getActualEmployeeId\(\)\)/,
  'Backend PQC submit flow must keep formal employee binding while removing manual production-submit binding.'
)
assert.doesNotMatch(
  pqcContextSource,
  /requireNonconformanceDescriptionWhenFailed/,
  'Backend PQC submit flow must not require nonconformanceDescription when inspection fails.'
)
assert.doesNotMatch(
  pqcContextSource,
  /inspectionItem\.equipmentOptions/,
  'Backend PQC item snapshot must not block no-equipment QA items because option rows are absent.'
)

const resolveSelectedEquipmentBlock = blockBetween(
  pqcContextSource,
  'static MesFrontlinePqcInspectionItem.EquipmentOption resolveSelectedEquipment(',
  'private MesProWorkOrderDO requireWorkOrder'
)
assert.match(
  resolveSelectedEquipmentBlock,
  /if \(!hasSelectedEquipment\) \{[\s\S]*return null;/,
  'Backend PQC item result must allow omitted selected equipment.'
)

const requirePqcSubmitCommandBlock = blockBetween(
  pqcContextSource,
  'private void requirePqcSubmitCommand(MesFrontlinePqcSubmitCommand command) {',
  'private Long applyPqcTaskContext'
)
for (const requiredField of [
  'pqcTaskId',
  'activeOrderId',
  'regulationVersionId',
  'qaProcessId',
  'actualEmployeeId',
  'actualInspectionQuantity',
  'signaturePassword'
]) {
  assert.match(
    requirePqcSubmitCommandBlock,
    new RegExp(`"${requiredField}"`),
    `Backend PQC submit command must keep required formal field ${requiredField}.`
  )
}
for (const forbiddenRequiredField of [
  'workOrderId',
  'productionSubmitEventId',
  'routeId',
  'routeProcessId',
  'processId',
  'inspectionType',
  'businessDate',
  'shiftCode',
  'roundNo',
  'templateType',
  'rawPayload'
]) {
  assert.doesNotMatch(
    requirePqcSubmitCommandBlock,
    new RegExp(`"${forbiddenRequiredField}"`),
    `Backend PQC submit command must not require ${forbiddenRequiredField}.`
  )
}
assert.match(
  requirePqcSubmitCommandBlock,
  /getActualInspectionQuantity\(\)[\s\S]*<=\s*0|requirePositive\(command\.getActualInspectionQuantity\(\), "actualInspectionQuantity"\)/,
  'Backend PQC submit command must require actualInspectionQuantity > 0.'
)

assert.doesNotMatch(
  eventServiceSource,
  /requirePositive\(reqDTO\.getProductionSubmitEventId\(\), "productionSubmitEventId"\)/,
  'Process-pool PQC event creation and idempotency must not require productionSubmitEventId.'
)
assert.doesNotMatch(
  eventServiceSource,
  /missingContext\("productionSubmitEventId"\)/,
  'Process-pool PQC event idempotency must not fail when productionSubmitEventId is absent.'
)
assert.match(
  createTablesSource,
  /"mes_pro_process_pool_pqc_record"[\s\S]*"production_submit_event_id" bigint DEFAULT NULL/,
  'Test schema must allow PQC records without a production submit event binding.'
)

console.log('PASS: frontline PQC extra restrictions removed static contract')
