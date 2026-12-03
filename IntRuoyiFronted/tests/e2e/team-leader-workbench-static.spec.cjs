const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const page = readUtf8('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const api = readUtf8('src/api/mes/pro/processpool/teamLeader.ts')
const realE2e = readUtf8('tests/e2e/team-leader-workbench-real-flow.e2e.js')

const requirePageMarker = (marker, message) => {
  assert.match(page, new RegExp(marker), message)
}

const requireApiEndpoint = (functionName, endpoint, message) => {
  assert.match(api, new RegExp(`${functionName}\\s*=\\s*async`), `${message}: missing function`)
  assert.match(
    api,
    new RegExp(endpoint.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `${message}: missing endpoint`
  )
}

requirePageMarker(
  'data-team-leader-report-workbench',
  'page must expose a report confirmation workbench area'
)
requirePageMarker(
  'data-team-leader-config-center',
  'page must expose a team configuration center area'
)
requirePageMarker('报工确认工作台', 'page must use the business label 报工确认工作台')
requirePageMarker('班组配置中心', 'page must use the business label 班组配置中心')
requirePageMarker(
  'data-team-leader-active-order-config',
  'config center must include active order maintenance'
)
requirePageMarker(
  'data-team-leader-active-order-work-order-code',
  'active order maintenance must collect the formal production work order through a remote order/product dropdown.'
)
requirePageMarker(
  'placeholder="请输入订单号、产品编码或产品名称"',
  'active order maintenance must tell users they can search by order number, product code, or product name.'
)
requirePageMarker(
  ':remote-method="searchActiveOrderCandidates"',
  'active order maintenance must search formal work order candidates instead of hand-entering route ids.'
)
requirePageMarker(
  'team-leader-workbench__active-order-candidate',
  'active order maintenance must render candidate dropdown options with eligibility status.'
)
requirePageMarker(
  ':teleported="false"',
  'active order candidates must remain inside the dialog focus tree so keyboard users can reach blocked reasons.'
)
requirePageMarker(
  '可加入',
  'active order maintenance must visibly mark candidates that create a new active order.'
)
requirePageMarker(
  '可复用',
  'active order maintenance must visibly mark an existing ACTIVE frozen order.'
)
requirePageMarker(
  '可恢复',
  'active order maintenance must visibly mark a valid REMOVED frozen order.'
)
assert.doesNotMatch(
  page,
  /data-team-leader-employee-config|生产人员工序绑定|绑定工序员工/,
  '生产人员不得再维护工序绑定'
)
requirePageMarker(
  'data-team-leader-device-config',
  'config center must include equipment maintenance'
)
requirePageMarker(
  'data-team-leader-process-config-tab',
  'page must expose the unified process config tab'
)
requirePageMarker(
  'data-team-leader-process-config-table',
  'unified process config tab must include the process config table'
)
requirePageMarker(
  'data-production-leader-responsible-routes',
  'production leader module tabs must display responsible route names in the right-side header area'
)
assert.match(
  page,
  /const\s+productionResponsibleRouteNames\s*=\s*computed\([\s\S]*responsibleRouteRows\.value[\s\S]*row\.routeName[\s\S]*seen\.add\(routeName\)[\s\S]*return routeNames/,
  'production leader route header must use formal responsibility routeName rows.'
)
assert.doesNotMatch(
  page.match(
    /const\s+productionResponsibleRouteNames\s*=\s*computed\(\(\)\s*=>\s*\{[\s\S]*?\n\}\)/
  )?.[0] || '',
  /processConfigRows\.value/,
  'production leader route header must not present process-config maintenance scope as formal responsibility.'
)
requirePageMarker(
  'data-team-leader-process-relation-config',
  'config center must include process exception relations'
)
requirePageMarker(
  'data-team-leader-report-active-order-abnormal',
  'active order rows must expose abnormal reporting'
)
requirePageMarker(
  'data-team-leader-abnormal-report-dialog',
  'abnormal reporting must use the selected active-order row'
)
requirePageMarker(
  'team-leader-workbench__abnormal-work-order-id',
  'abnormal work-order ids must use the error color'
)
requirePageMarker(
  'allocatableActiveOrderOptions',
  'manual allocation must exclude abnormal active orders'
)
requirePageMarker(
  'data-team-leader-structured-detail',
  'submission detail must show structured report content'
)
// FIFO controls were retired when allocation moved to explicit order/quantity input.
assert.doesNotMatch(
  page,
  /data-team-leader-fifo-allocation|previewTeamLeaderReportFifoAllocation/,
  'report workbench must use the current manual allocation flow without retired FIFO controls'
)
requirePageMarker(
  'data-team-leader-allocation-table',
  'report workbench must keep manual allocation table'
)

assert.doesNotMatch(
  page,
  /label="提交看板"/,
  'old top-level 提交看板 tab must be replaced by report workbench'
)
assert.doesNotMatch(
  page,
  /label="班组维护"/,
  'old top-level 班组维护 tab must be replaced by config center'
)
assert.doesNotMatch(
  page,
  /label="生产工单ID"/,
  'abnormal report must not be a primary hand-entered work order id form'
)
assert.doesNotMatch(
  page,
  /label="来源提交ID"/,
  'abnormal report must not require hand-entered source submission id'
)
assert.doesNotMatch(
  page,
  /<template #header>员工工序绑定<\/template>/,
  'old employee binding card must be replaced by employee profile and relation config'
)
assert.doesNotMatch(
  page,
  /<template #header>设备参数上下限<\/template>/,
  'old parameter-only card must be replaced by full device and parameter config'
)
assert.doesNotMatch(
  page,
  /\n\s*<template>\s*\n\s*<ContentWrap v-if="loadError"/,
  'production leader body must not be wrapped in a bare HTML template element because browsers hide template contents.'
)

requireApiEndpoint('addTeamLeaderActiveOrder', '/active-order/add', 'active order add API')
requireApiEndpoint(
  'searchTeamLeaderActiveOrderCandidates',
  '/active-order/candidates',
  'active order candidate search API'
)
assert.match(
  api,
  /interface TeamLeaderActiveOrderAddReqVO\s*\{\s*workOrderId:\s*number\s*\|\s*string\s*\}/,
  'active order add API payload must only include the selected workOrderId.'
)
assert.match(
  api,
  /type TeamLeaderActiveOrderCandidateState\s*=\s*\|?\s*'ADDABLE'\s*\|\s*'REUSABLE'\s*\|\s*'RECOVERABLE'\s*\|\s*'BLOCKED'[\s\S]*interface TeamLeaderActiveOrderCandidateRespVO\s*\{[\s\S]*workOrderId:\s*number[\s\S]*workOrderCode:\s*string[\s\S]*candidateState:\s*TeamLeaderActiveOrderCandidateState[\s\S]*eligible:\s*boolean[\s\S]*ineligibleReason\?:\s*string[\s\S]*\}/,
  'active order candidate API response must expose add, reuse, recovery, and blocked states.'
)
assert.match(
  api,
  /type TeamLeaderActiveOrderCommitAction\s*=\s*'ADD'\s*\|\s*'REUSE'\s*\|\s*'RECOVER'[\s\S]*interface TeamLeaderActiveOrderAddRespVO\s*\{[\s\S]*activeOrderId:\s*number[\s\S]*action:\s*TeamLeaderActiveOrderCommitAction[\s\S]*\}[\s\S]*request\.post<TeamLeaderActiveOrderAddRespVO>/,
  'active order add API must expose the server-committed action together with the active-order ID.'
)
assert.match(
  page,
  /<el-option[\s\S]*v-for="candidate in activeOrderCandidateOptions"[\s\S]*:disabled="!candidate\.eligible"[\s\S]*candidate\.candidateState === 'REUSABLE'[\s\S]*可复用[\s\S]*candidate\.candidateState === 'RECOVERABLE'[\s\S]*可恢复[\s\S]*可加入/,
  'active order dropdown must label history-first states and disable exact blocked candidates.'
)
assert.match(
  page,
  /const\s+workOrderId\s*=\s*await\s+requireSelectedActiveOrderCandidateWorkOrderId\(\)[\s\S]*addTeamLeaderActiveOrder\(\{\s*workOrderId\s*\}\)/,
  'active order UI submit must send only a candidate-verified workOrderId and reject free-text/null selection before the API call.'
)
assert.match(
  page,
  /const\s+activeOrderCandidateKeyword\s*=\s*ref\(''\)[\s\S]*const\s+findActiveOrderCandidateByCode\s*=[\s\S]*candidate\.workOrderCode\.trim\(\)\s*===\s*workOrderCode\.trim\(\)/,
  'active order submit guard must track typed order-number text and match it against real candidates.'
)
assert.match(
  page,
  /const\s+resolveActiveOrderCandidateByKeyword\s*=\s*async\s*\(\)\s*=>[\s\S]*activeOrderCandidateKeyword\.value[\s\S]*searchTeamLeaderActiveOrderCandidates\(keyword\)[\s\S]*return findActiveOrderCandidateByCode\(keyword\)[\s\S]*const\s+requireSelectedActiveOrderCandidateWorkOrderId\s*=\s*async\s*\(\)\s*=>[\s\S]*await resolveActiveOrderCandidateByKeyword\(\)[\s\S]*throw new Error\('请选择订单号\/产品候选'\)[\s\S]*!selectedCandidate\.eligible[\s\S]*selectedCandidate\.ineligibleReason[\s\S]*const selectedId = parsePositiveRouteQueryId\(selectedCandidate\.workOrderId\)[\s\S]*if \(!selectedId\) throw new Error\('请选择订单号\/产品候选'\)[\s\S]*return selectedId/,
  'active order submit guard must resolve an exact candidate and prevent blocked candidates from reaching add.'
)
assert.match(
  page,
  /const\s+activeOrderSubmitLabel\s*=\s*computed[\s\S]*REUSABLE[\s\S]*确认复用[\s\S]*RECOVERABLE[\s\S]*恢复活跃订单[\s\S]*加入活跃订单/,
  'active order submit command must tell the operator whether it will add, reuse, or restore.'
)
assert.match(
  page,
  /const\s+workOrderId\s*=\s*await\s+requireSelectedActiveOrderCandidateWorkOrderId\(\)[\s\S]*const\s+receipt\s*=\s*await\s+addTeamLeaderActiveOrder\(\{\s*workOrderId\s*\}\)[\s\S]*activeOrderCommitSuccessMessage\(receipt\.action\)[\s\S]*ElMessage\.success/,
  'active order success feedback must use the server-committed action instead of the preview candidate state.'
)
assert.doesNotMatch(
  page,
  /activeOrderSubmitSuccessMessage/,
  'preview candidate state must not remain a success-message authority.'
)
assert.match(
  page,
  /popper-class="team-leader-workbench__active-order-candidate-popper"[\s\S]*<el-tooltip[\s\S]*:content="candidate\.ineligibleReason\s*\|\|\s*'暂不符合'"[\s\S]*tabindex="0"[\s\S]*:aria-label="candidate\.ineligibleReason\s*\|\|\s*'暂不符合'"[\s\S]*data-team-leader-active-order-blocked-reason/,
  'blocked candidates must expose their full reason to hover, keyboard focus, and assistive technology.'
)
const blockedReasonStyle =
  page.match(/\.team-leader-workbench__active-order-candidate-reason\s*\{[\s\S]*?\}/)?.[0] || ''
assert.match(
  blockedReasonStyle,
  /white-space:\s*normal/,
  'blocked reasons must wrap at the real dropdown width.'
)
assert.match(
  blockedReasonStyle,
  /overflow-wrap:\s*anywhere/,
  'long Chinese blocker text must remain fully readable.'
)
assert.doesNotMatch(
  blockedReasonStyle,
  /text-overflow:\s*ellipsis|white-space:\s*nowrap/,
  'blocked reasons must not be truncated to one line.'
)
assert.doesNotMatch(
  page,
  /data-team-leader-active-order-route-id|data-team-leader-active-order-route-version-id|data-team-leader-active-order-transfer-ids|activeOrderForm\.(routeId|routeVersionId|transferIdsText)|parsePositiveIntegerList/,
  'active order add dialog must not expose route/version/transfer inputs or parsing logic.'
)
requireApiEndpoint('removeTeamLeaderActiveOrder', '/active-order/remove', 'active order remove API')
requireApiEndpoint('createTeamEmployeeProfile', '/employee-profile/create', 'employee profile API')
assert.doesNotMatch(
  api,
  /saveTeamProcessEmployeeBinding|process-employee-binding\/save/,
  '前端不得保留工序员工绑定 API'
)
requireApiEndpoint('createTeamDevice', '/team-device/create', 'team device create API')
requireApiEndpoint('updateTeamDeviceStatus', '/team-device/status/update', 'team device status API')
for (const [functionName, message] of [
  ['getTeamLeaderProcessConfigList', '工序配置已迁移到工艺路线候选版本维护'],
  ['saveTeamProcessConfigDeviceBinding', '设备映射已迁移到工艺路线候选版本维护'],
  ['saveTeamProcessConfigDeviceParameterRule', '设备参数标准已迁移到工艺路线候选版本维护']
]) {
  const declaration = api.indexOf(`export const ${functionName} = async`)
  assert.ok(declaration >= 0, `retired ${functionName} must fail explicitly`)
  const nextDeclaration = api.indexOf('export const ', declaration + 1)
  const body = api.slice(declaration, nextDeclaration < 0 ? api.length : nextDeclaration)
  assert.ok(body.includes(`throw new Error('${message}')`), `${functionName} must explain its formal replacement`)
  assert.doesNotMatch(body, /request\.(get|post|put|delete)\(/, `${functionName} cannot write through retired endpoints`)
}
assert.doesNotMatch(api, /\/process-config\/(list|device-binding\/save|device-parameter-rule\/save)/,
  'retired shared process config endpoints must not be restored')
assert.match(page, /const showProductionProcessConfigModule = computed\(\s*\(\) => false\s*\)/,
  'retired production config controls must not become reachable')
requireApiEndpoint(
  'saveTeamProcessDefectReason',
  '/process-defect-reason/save',
  'process defect reason API'
)

assert.doesNotMatch(
  page,
  /catch\s*\([^)]*\)\s*\{\s*\}/,
  'page must not silently swallow request errors'
)

assert.match(
  realE2e,
  /WORKSPACE_ROOT\s*=\s*path\.resolve\(__dirname,\s*'\.\.\/\.\.\/\.\.'\)/,
  'real P6 E2E evidence paths must resolve from the workspace root, not from pnpm process.cwd().'
)
assert.match(
  realE2e,
  /EVIDENCE_FILE\s*=\s*path\.resolve\(\s*WORKSPACE_ROOT,\s*'doc',\s*'tasks',\s*TASK_ID,\s*'p6-real-e2e-evidence\.md'\s*\)/,
  'real P6 E2E must write Markdown evidence into the root task directory.'
)
assert.doesNotMatch(
  realE2e,
  /EVIDENCE_FILE\s*=\s*path\.resolve\(\s*process\.cwd\(\)/,
  'real P6 E2E must not write task evidence under IntRuoyiFronted/doc because pnpm changes cwd.'
)
assert.match(
  realE2e,
  /PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH/,
  'real P6 E2E must honor the approved local Chrome path from PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH.'
)
assert.match(
  realE2e,
  /executablePath:\s*chromiumExecutablePath/,
  'real P6 E2E must pass executablePath to chromium.launch when a local Chrome path is provided.'
)
assert.match(
  realE2e,
  /locator\(`\$\{selector\}:visible`\)\.first\(\)/,
  'real P6 E2E helper locators must target visible controls instead of hidden Element Plus duplicates.'
)
assert.match(
  realE2e,
  /async function selectLoginTenant/,
  'real P6 E2E must explicitly select the writable test tenant before login.'
)
assert.match(
  realE2e,
  /\.el-select input:visible/,
  'real P6 E2E must operate the visible Element Plus tenant selector on the login page.'
)
assert.match(
  realE2e,
  /clickFirst\(item,\s*\[\s*'\.el-select__wrapper'/,
  'real P6 E2E must open Element Plus form selects through the visible select wrapper, not the intercepted inner input.'
)
assert.match(
  realE2e,
  /async function fillFormItemForAction/,
  'real P6 E2E must fill duplicated labels by scoping each field to the form that owns the target action button.'
)
assert.match(
  realE2e,
  /async function selectRemoteFormItemOption[\s\S]*active-order\/candidates[\s\S]*candidate\.workOrderCode === optionText/,
  'real P6 E2E must choose active orders from the formal remote order-number candidates.'
)
assert.match(
  realE2e,
  /Object\.keys\(payload\)\.sort\(\)[\s\S]*\['workOrderId'\][\s\S]*Number\(payload\.workOrderId\)/,
  'real P6 E2E must assert the add-active-order request body contains only workOrderId.'
)
assert.doesNotMatch(
  realE2e,
  /fillFormItemForAction\(activeOrderDialog,\s*'加入活跃订单',\s*'(生产订单ID|路线ID|路线版本ID)'/,
  'real P6 E2E must not fill removed active-order route/version/id inputs.'
)
assert.match(
  realE2e,
  /getByRole\('button',\s*\{\s*name:\s*actionText\s*\}\)[\s\S]*locator\('xpath=ancestor::\*\[contains/,
  'real P6 E2E must resolve Element Plus form scope from the action button ancestor before filling duplicated labels like 状态 or 工序ID.'
)
assert.match(
  realE2e,
  /async function clickButtonAndWaitForSuccess/,
  'real P6 E2E must wait for the write API response and assert business success before recording UI write steps.'
)
assert.match(
  realE2e,
  /waitForResponse\(/,
  'real P6 E2E must capture the matching network response for each configuration write action.'
)
assert.match(
  realE2e,
  /strictEqual\(\s*body\.code,\s*0/,
  'real P6 E2E must assert CommonResult code=0 for configuration writes instead of treating any click as success.'
)
assert.match(
  realE2e,
  /\/mes\/pro\/feedback\/frontline\/submit/,
  'real P6 E2E must wait for the formal frontline submit response before treating employee reporting as complete.'
)
assert.match(
  realE2e,
  /\/mes\/pro\/process-pool\/team-leader\/submission\/allocation\/confirm/,
  'real P6 E2E must wait for the formal team-leader allocation confirm response before treating review as complete.'
)
assert.match(
  realE2e,
  /确认报工分配接口业务失败/,
  'real P6 E2E must assert the allocation confirm CommonResult business code instead of relying on a transient toast.'
)
assert.match(
  realE2e,
  /parseStoredAccessToken/,
  'real P6 E2E must parse the nested localStorage ACCESS_TOKEN wrapper before read-only trace verification.'
)
assert.match(
  realE2e,
  /parsed\.v\s*\|\|\s*parsed\.value\s*\|\|\s*parsed\.accessToken\s*\|\|\s*parsed\.token/,
  'real P6 E2E token parser must support the local storage wrapper value field used by this frontend.'
)
assert.doesNotMatch(
  realE2e,
  /await clickButton\(device,\s*'更新状态'\)/,
  'real P6 E2E must not click duplicated-label forms without waiting for the exact device-status write response.'
)
assert.doesNotMatch(
  realE2e,
  /fillFirst\(page,\s*\[\s*'input\[placeholder\*="租户"\]/,
  'real P6 E2E must not fill hidden tenant-name inputs as the login tenant selector.'
)

assert.match(
  realE2e,
  /assertTraceNumber\(\s*allocationBody\.data,\s*'totalAllocatedQuantity',\s*config\.outputQuantity/,
  'real P6 E2E must assert allocation trace totalAllocatedQuantity equals the submitted output quantity.'
)
assert.match(
  realE2e,
  /assertTraceValue\(\s*orderProcessBody\.data,\s*'completionStatus',\s*'COMPLETED'/,
  'real P6 E2E must assert the order-process trace reaches COMPLETED.'
)
assert.match(
  realE2e,
  /assertTraceValue\(\s*orderProcessBody\.data,\s*'backfillStatus',\s*'SUCCESS'/,
  'real P6 E2E must assert the order-process trace backfillStatus is SUCCESS.'
)
assert.match(
  realE2e,
  /assertTracePresent\(\s*orderProcessBody\.data,\s*'backfillExecutionId'/,
  'real P6 E2E must assert backfillExecutionId is present.'
)
assert.match(
  realE2e,
  /assertBatchRecordBackfillTrace\(\s*batchRecordBody\.data,\s*config/,
  'real P6 E2E must assert batch-record trace contains field audit or cell projection evidence.'
)
assert.match(
  realE2e,
  /discoverSubmittedEventId/,
  'real P6 E2E must dynamically discover the eventId created by the real employee submission.'
)
assert.match(
  realE2e,
  /submitDate:\s*resolveSubmissionQueryDate\(config\)/,
  'real P6 E2E must provide the required submitDate when querying the team-leader submission page.'
)
assert.match(
  realE2e,
  /resolveVerifyPath/,
  'real P6 E2E must resolve verification paths after dynamic eventId discovery.'
)
assert.match(
  realE2e,
  /__EVENT_ID__/,
  'real P6 E2E must support an explicit __EVENT_ID__ placeholder instead of requiring a pre-known eventId.'
)

console.log('PASS: team leader workbench static contract is wired')
