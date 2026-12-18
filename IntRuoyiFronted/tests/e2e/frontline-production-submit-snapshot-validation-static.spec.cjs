const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const workspaceRoot = path.resolve(frontendRoot, '..')
const { panel, declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const feedbackApi = fs
  .readFileSync(path.join(frontendRoot, 'src/api/mes/pro/feedback/index.ts'), 'utf8')
  .replace(/\r\n/g, '\n')
const backendAuthorization = fs
  .readFileSync(
    path.join(
      workspaceRoot,
      'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlineSubmitAuthorizationServiceImpl.java'
    ),
    'utf8'
  )
  .replace(/\r\n/g, '\n')

const formalContextBlock = panel.match(/interface FrontlineFormalSubmitContext \{[\s\S]*?\n\}/)?.[0]
assert.ok(formalContextBlock, 'formal submit context interface must exist.')
assert.match(
  formalContextBlock,
  /productionConfigSnapshotJson\?:\s*string[\s\S]*productionConfigSnapshotSha256\?:\s*string/,
  'formal submit context must carry the frozen production configuration snapshot from runtime config.'
)

const readContextBlock = declaration('readFrontlineFormalSubmitContext')
assert.match(
  readContextBlock,
  /productionConfigSnapshotJson:\s*serverContext\?\.productionConfigSnapshotJson[\s\S]*productionConfigSnapshotSha256:\s*serverContext\?\.productionConfigSnapshotSha256/,
  'formal submit context must read the production configuration snapshot from the server-resolved runtime context.'
)
// Exercise the real guard. Error wording can change without changing the rejected conditions.
const processIdentity = { routeId: 11, routeProcessId: 12, processId: 13 }
const runtime = {
  ...processIdentity,
  parameterSnapshotState: 'FROZEN',
  deviceSelectionSnapshotJson: '[]',
  deviceSelectionSnapshotSha256: 'device-hash',
  productionConfigSnapshotJson: '{}',
  productionConfigSnapshotSha256: 'config-hash'
}
const deviceState = {
  selectedProcess: { ...processIdentity },
  selectedEmployee: { userId: 14 },
  selectedActiveOrder: { activeOrderId: 15 },
  runtimeConfig: {
    productionSubmitContext: runtime,
    frontlineSessionSnapshotId: 'session',
    frontlineSessionSnapshotHash: 'hash'
  }
}
const { readFrontlineFormalSubmitContext, assertProductionSubmitSnapshotContext } =
  loadPanelFunctions(
    [
      'isFrontlineProductionProcess',
      'readFrontlineFormalSubmitContext',
      'assertProductionSubmitSnapshotContext'
    ],
    {
      deviceState,
      activeProductionDevice: { value: undefined },
      userStore: { getUser: { id: 1 } },
      context: { actualEmployeeId: 14 },
      productionSignaturePassword: { value: '' }
    }
  )
const formal = readFrontlineFormalSubmitContext()
const check = () => assertProductionSubmitSnapshotContext(formal)
assert.doesNotThrow(check)
for (const key of Object.keys(processIdentity)) {
  deviceState.selectedProcess[key]++
  assert.throws(check, /所选工序不一致/, `selected ${key}`)
  deviceState.selectedProcess[key]--
  runtime[key]++
  assert.throws(check, /工序配置与本次提交信息不一致/, `runtime ${key}`)
  runtime[key]--
}
deviceState.selectedProcess = { qaProcessId: 13 }
assert.throws(check, /尚未获取到当前生产工序/)
deviceState.selectedProcess = { ...processIdentity }
deviceState.runtimeConfig.productionSubmitContext = undefined
assert.throws(check, /生产配置未加载完整/)
deviceState.runtimeConfig.productionSubmitContext = runtime
for (const employee of [undefined, { userId: 99 }]) {
  deviceState.selectedEmployee = employee
  assert.throws(check, /所选员工不一致/)
}
deviceState.selectedEmployee = { userId: 14 }
for (const key of ['frontlineSessionSnapshotId', 'frontlineSessionSnapshotHash']) {
  assert.throws(
    () => assertProductionSubmitSnapshotContext({ ...formal, [key]: undefined }),
    /会话信息不完整/
  )
}
for (const key of ['deviceSelectionSnapshotJson', 'deviceSelectionSnapshotSha256']) {
  deviceState.runtimeConfig.productionSubmitContext = { ...runtime, [key]: undefined }
  assert.throws(check, /缺少设备确认信息/)
}
deviceState.runtimeConfig.productionSubmitContext = runtime
for (const key of ['productionConfigSnapshotJson', 'productionConfigSnapshotSha256']) {
  assert.throws(
    () => assertProductionSubmitSnapshotContext({ ...formal, [key]: undefined }),
    /生产配置不完整/
  )
}
assert.doesNotThrow(check)

const buildPayloadBlock = declaration('buildFrontlineFormalSubmitPayload')
assert.match(
  buildPayloadBlock,
  /const formalContext = readFrontlineFormalSubmitContext\(\)[\s\S]*assertProductionSubmitSnapshotContext\(formalContext\)[\s\S]*assertFrontlineFormalSubmitContext\(formalContext\)/,
  'formal submit payload must run snapshot identity validation before regular required-field validation.'
)
assert.match(
  feedbackApi,
  /export interface ProFrontlineFeedbackSubmitReqVO \{[\s\S]*frontlineSessionSnapshotId:\s*string[\s\S]*frontlineSessionSnapshotHash:\s*string[\s\S]*\}/,
  'formal submit API contract must require the server-issued fullscreen snapshot id and hash.'
)
assert.match(
  buildPayloadBlock,
  /const runtimeConfig = deviceState\.runtimeConfig![\s\S]*frontlineSessionSnapshotId:\s*runtimeConfig\.frontlineSessionSnapshotId[\s\S]*frontlineSessionSnapshotHash:\s*runtimeConfig\.frontlineSessionSnapshotHash/,
  'formal submit payload must send the id and hash from the selected process runtime snapshot.'
)
assert.doesNotMatch(
  buildPayloadBlock,
  /ProFeedbackApi\.getFrontlineRuntimeConfig|switchFrontlineActualEmployee/,
  'formal submit must not refresh runtime config or switch employee while validating the snapshot.'
)
const structuredPayloadBlock = declaration('buildProductionStructuredRawPayload')
assert.match(
  structuredPayloadBlock,
  /productionSubmitContext:[\s\S]*activeOrderProcessSnapshotId:\s*formalContext\.activeOrderProcessSnapshotId[\s\S]*productionConfigSnapshotJson:\s*formalContext\.productionConfigSnapshotJson[\s\S]*productionConfigSnapshotSha256:\s*formalContext\.productionConfigSnapshotSha256/,
  'raw submit payload must retain the production configuration snapshot used by the selected active-order process.'
)
assert.match(
  backendAuthorization,
  /sessionSnapshotService\.require\(command\.frontlineSessionSnapshotId\(\),[\s\S]*command\.frontlineSessionSnapshotHash\(\),[\s\S]*command\.loginUserId\(\)\)/,
  'backend submit authorization must load the original server-issued snapshot by id and hash.'
)
assert.doesNotMatch(
  backendAuthorization,
  /contextService\.requireAuthorizedProcess|contextService\.requireTeamEmployee|templateResolver\.resolve/,
  'backend submit authorization must not replace snapshot validation with submit-time live process, employee, or template reads.'
)

console.log('PASS: frontline production submit snapshot validation static contract')
