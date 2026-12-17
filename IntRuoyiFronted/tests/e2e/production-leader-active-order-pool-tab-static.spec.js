const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const read = (relativePath) => fs.readFileSync(path.join(root, relativePath), 'utf8')

const source = read('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const apiSource = read('src/api/mes/pro/processpool/teamLeader.ts')
const controllerSource = read(
  '../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/processpool/team/MesProcessPoolTeamLeaderController.java'
)

const sliceContentWrapByMarker = (marker) => {
  const markerIndex = source.indexOf(marker)
  assert.notEqual(markerIndex, -1, `Expected marker in TeamLeaderWorkbenchPage.vue: ${marker}`)
  const start = source.lastIndexOf('<ContentWrap', markerIndex)
  const end = source.indexOf('</ContentWrap>', markerIndex)
  assert.notEqual(start, -1, `Expected ContentWrap start for marker: ${marker}`)
  assert.notEqual(end, -1, `Expected ContentWrap end for marker: ${marker}`)
  return source.slice(start, end)
}

const sliceDialogByMarker = (marker) => {
  const markerIndex = source.indexOf(marker)
  assert.notEqual(markerIndex, -1, `Expected dialog marker in TeamLeaderWorkbenchPage.vue: ${marker}`)
  const start = source.lastIndexOf('<el-dialog', markerIndex)
  const end = source.indexOf('</el-dialog>', markerIndex)
  assert.notEqual(start, -1, `Expected el-dialog start for marker: ${marker}`)
  assert.notEqual(end, -1, `Expected el-dialog end for marker: ${marker}`)
  return source.slice(start, end)
}

const sliceInterfaceBlock = (content, interfaceName) => {
  const start = content.indexOf(`export interface ${interfaceName}`)
  assert.notEqual(start, -1, `Expected interface: ${interfaceName}`)
  const bodyStart = content.indexOf('{', start)
  const bodyEnd = content.indexOf('}', bodyStart)
  assert.notEqual(bodyStart, -1, `Expected interface body start: ${interfaceName}`)
  assert.notEqual(bodyEnd, -1, `Expected interface body end: ${interfaceName}`)
  return content.slice(start, bodyEnd + 1)
}

assert.match(
  source,
  /const\s+activeProductionModuleTab\s*=\s*ref<[\s\S]*'activeOrder'[\s\S]*>\('report'\)/,
  'Production leader module state must include the active-order pool tab.'
)
assert.match(
  source,
  /const\s+showProductionActiveOrderModule\s*=\s*computed\([\s\S]*activeProductionModuleTab\.value\s*===\s*'activeOrder'/,
  'The active-order pool content must be controlled by its own production module gate.'
)

const productionModuleTabStripCount = (source.match(/data-production-leader-module-tabs/g) || []).length
const activeOrderTabCount = (source.match(/data-production-leader-module-tab-active-order/g) || []).length
assert.ok(
  productionModuleTabStripCount > 0,
  'The production leader page must retain at least one production module tab strip.'
)
assert.equal(
  activeOrderTabCount,
  productionModuleTabStripCount,
  'Every retained production module tab strip must expose 活跃订单池 after removing the team configuration tab.'
)
// Route names now belong to the order row, not a shared responsibility summary.
const activeOrderBlock = sliceContentWrapByMarker('data-team-leader-active-order-pool-tab')
assert.match(activeOrderBlock, /label="路线名称" prop="routeName"/)
assert.doesNotMatch(activeOrderBlock, /data-production-leader-responsible-routes|productionResponsibleRouteNames/)
assert.match(activeOrderBlock, /v-if="row.readBlocked" data-active-order-read-error>[\s\S]*?row.readBlockReason/)
assert.match(activeOrderBlock, /:disabled="row.readBlocked"\s+data-team-leader-active-order-detail/)
assert.match(activeOrderBlock, /data-team-leader-active-order-production-progress[\s\S]*?row.productionProgressPercent/)
assert.match(activeOrderBlock, /data-team-leader-active-order-inspection-progress[\s\S]*?row.inspectionProgressPercent/)
const activeOrderAddReqBlock = sliceInterfaceBlock(apiSource, 'TeamLeaderActiveOrderAddReqVO')
assert.match(
  activeOrderBlock,
  /data-team-leader-simulate-active-order-stage1-p1[\s\S]*@click="handleSimulateStage1\(row\)"[\s\S]*>\s*<Icon icon="ep:refresh" \/>\s*P1双100\s*<\/el-dropdown-item>[\s\S]*data-team-leader-generate-active-order-stage1-p2[\s\S]*@click="handleGenerateStage1Forms\(row\)"[\s\S]*>\s*<Icon icon="ep:document" \/>\s*P2生成\s*<\/el-dropdown-item>/,
  'The active-order list must split the Stage1 simulation experience into P1双100 and P2生成.'
)
assert.doesNotMatch(
  activeOrderBlock,
  /data-team-leader-simulate-active-order-completion|handleSimulateActiveOrderCompletion|ep:magic-stick|模拟完成/,
  'The active-order list must remove the generic magic-wand simulation entry.'
)
assert.match(
  activeOrderBlock,
  /data-team-leader-active-order-config/,
  'The new active-order tab must retain the stable active-order maintenance marker.'
)
assert.match(
  activeOrderBlock,
  /<UnifiedListTemplate[\s\S]*table-key="mes\.processPool\.teamLeader\.activeOrders"/,
  'The active-order tab must use the standard unified list template.'
)
assert.match(
  activeOrderBlock,
  /<template #actions v-if="!handoffReadOnly">[\s\S]*?v-hasPermi="\['mes:pro-process-pool-team-leader:maintain'\]"[^>]*data-team-leader-open-active-order-dialog\s+@click="openActiveOrderDialog"[\s\S]*?新增\s*<\/el-button>/,
  'The active order add action must require maintenance permission and a writable handoff.'
)
assert.match(
  activeOrderBlock,
  /:data="resolveRows\(pagedActiveOrderRows\)"[\s\S]*data-team-leader-active-order-list/,
  'The standard list must render all active-order rows through client-side pagination.'
)
for (const label of ['生产订单号', '批次号', '产品名称', '路线名称', 'ERP生产数量', '生产进度', '加入时间', '操作']) {
  assert.match(activeOrderBlock, new RegExp(`label="${label}"`), `The active-order list must show ${label}.`)
}
assert.doesNotMatch(
  activeOrderBlock,
  /label="路线ID"|label="路线版本ID"|label="状态"\s+width="100"/,
  'The active-order list must not expose route IDs, route-version IDs, or the active status column.'
)
assert.doesNotMatch(
  activeOrderBlock,
  /data-team-leader-active-order-transfer-trace|调拨库存追溯/,
  'The active-order tab must not render the removed transfer-trace panel.'
)

const activeOrderAddDialog = sliceDialogByMarker('data-team-leader-active-order-add-dialog')

assert.match(
  activeOrderAddDialog,
  /<el-dialog[\s\S]*data-team-leader-active-order-add-dialog[\s\S]*title="新增活跃订单"[\s\S]*<el-form-item\s+label="订单号\/产品"[\s\S]*<el-select[\s\S]*v-model="activeOrderForm\.workOrderId"[\s\S]*filterable[\s\S]*remote[\s\S]*:remote-method="searchActiveOrderCandidates"[\s\S]*placeholder="请输入订单号、产品编码或产品名称"[\s\S]*@change="handleActiveOrderCandidateChange"[\s\S]*@clear="handleActiveOrderCandidateClear"[\s\S]*@click="submitAddActiveOrder"/,
  'The 新增活跃订单 dialog must expose one remote searchable 订单号/产品 el-select bound to workOrderId.'
)
assert.match(
  activeOrderAddDialog,
  /<el-option[\s\S]*v-for="candidate in activeOrderCandidateOptions"[\s\S]*team-leader-workbench__active-order-candidate[\s\S]*'is-eligible': candidate\.eligible[\s\S]*符合要求/,
  'The active-order candidate dropdown must render eligible candidates with a green visible 符合要求 marker.'
)
assert.match(
  source,
  /\.team-leader-workbench__active-order-candidate\.is-eligible[\s\S]*color:\s*#16a34a/,
  'The active-order candidate dropdown must style eligible candidates in green.'
)
assert.doesNotMatch(
  activeOrderAddDialog,
  /data-team-leader-active-order-route-id|data-team-leader-active-order-route-version-id|data-team-leader-active-order-transfer-ids|label="生产订单ID"|label="路线ID"|label="路线版本ID"|label="调拨单ID列表"/,
  'The add dialog must remove old route/version/transfer inputs and only ask for 订单号/产品.'
)
assert.doesNotMatch(
  activeOrderAddDialog,
  /正式领料单|data-team-leader-active-order-pick-list|activeOrderForm\.pickListId|activeOrderPickListOptions/,
  'The add dialog must not expose pick-list selection or pre-binding state.'
)
assert.match(
  source,
  /const\s+openActiveOrderDialog\s*=\s*\(\)\s*=>[\s\S]*activeOrderAddDialogVisible\.value\s*=\s*true/,
  'The page must expose an explicit dialog-opening action.'
)
assert.match(
  source,
  /const\s+activeOrderCandidateKeyword\s*=\s*ref\(''\)[\s\S]*const\s+findActiveOrderCandidateByCode\s*=[\s\S]*candidate\.workOrderCode\.trim\(\)\s*===\s*workOrderCode\.trim\(\)/,
  'The add dialog must keep the typed order-number keyword and match it against real candidate codes.'
)
assert.match(
  source,
  /const resolveActiveOrderCandidateByKeyword = async[\s\S]*?searchTeamLeaderActiveOrderCandidates\(keyword\)[\s\S]*?return findActiveOrderCandidateByCode\(keyword\)[\s\S]*?const requireSelectedActiveOrderCandidateWorkOrderId = async[\s\S]*?await resolveActiveOrderCandidateByKeyword\(\)[\s\S]*?if \(!selectedCandidate\.eligible\) \{\s*throw new Error[\s\S]*?const selectedId = parsePositiveRouteQueryId\(selectedCandidate\.workOrderId\)\s+if \(!selectedId\) throw new Error\('请选择订单号\/产品候选'\)\s+return selectedId/,
  'The dialog submit action must resolve exact typed order/product text to a real candidate or block before sending workOrderId.'
)
assert.match(
  source,
  /const workOrderId = await requireSelectedActiveOrderCandidateWorkOrderId\(\)[\s\S]*?if \(!requireWritableHandoff\(\)\) return\s+const receipt = await addTeamLeaderActiveOrder\(\{\s*workOrderId\s*\}\)/,
  'The dialog submit action must call the add API with only the candidate-verified workOrderId.'
)
assert.doesNotMatch(
  source.match(/await\s+addTeamLeaderActiveOrder\(\{[\s\S]*?\}\)/)?.[0] || '',
  /(routeId|routeVersionId|transferIds):/,
  'The active-order add request body must not contain old route/version/transfer fields.'
)
assert.match(
  source,
  /const\s+handleRemoveActiveOrder\s*=\s*async\s*\(row:\s*TeamLeaderActiveOrderRespVO\)[\s\S]*removeTeamLeaderActiveOrder\(\{[\s\S]*activeOrderId:/,
  'Each active-order list row must retain the formal remove action.'
)
assert.match(activeOrderBlock, /data-team-leader-report-active-order-abnormal\s+@click="openAbnormalDialog\(row\)"\s*>\s*异常/)
assert.match(activeOrderBlock, /v-hasPermi="\['mes:pro-process-pool-team-leader:release-apply'\]"\s+data-team-leader-active-order-release-apply\s+@click="submitActiveOrderReleaseApplication\(row\)"\s*>\s*完工/)
assert.match(activeOrderBlock, /<el-dropdown-item\s+:disabled="\s*!isOwnedActiveOrder\(row\)[^>]*data-team-leader-remove-active-order\s+@click="handleRemoveActiveOrder\(row\)"[\s\S]*?移除\s*<\/el-dropdown-item>/)
assert.match(
  activeOrderBlock,
  /'team-leader-workbench__abnormal-work-order-id': row\.abnormal[\s\S]*data-team-leader-abnormal-report-dialog/,
  'The active-order list must render abnormal ids in red and host the row-bound abnormal dialog.'
)

const configBlock = sliceContentWrapByMarker('data-team-leader-config-center')
assert.doesNotMatch(
  configBlock,
  /data-team-leader-active-order-config|activeOrderForm|activeOrderRemoveForm/,
  '班组配置 must not duplicate active-order maintenance after the dedicated tab is introduced.'
)

for (const field of [
  'routeId: number',
  'routeName: string',
  'routeVersionId: number',
  'routeVersionNo: string',
  'erpFixedQuantitySnapshot?: number | string',
  'businessStatus?: string',
  'version?: number',
  'abnormal: boolean',
  'abnormalReason?: string'
]) {
  assert.ok(apiSource.includes(field), `TeamLeaderActiveOrderRespVO must include ${field}.`)
}
assert.match(
  apiSource,
  /export interface TeamLeaderActiveOrderCandidateRespVO\s*\{[\s\S]*workOrderId:\s*number[\s\S]*workOrderCode:\s*string[\s\S]*eligible:\s*boolean[\s\S]*ineligibleReason\?:\s*string[\s\S]*\}/,
  'The team-leader API must expose active-order candidate eligibility fields.'
)
assert.match(
  apiSource,
  /searchTeamLeaderActiveOrderCandidates[\s\S]*\/mes\/pro\/process-pool\/team-leader\/active-order\/candidates[\s\S]*params:\s*\{\s*keyword\s*\}/,
  'The team-leader API must expose the active-order candidate search endpoint.'
)
assert.match(
  activeOrderAddReqBlock,
  /export interface TeamLeaderActiveOrderAddReqVO\s*\{\s*workOrderId:\s*number \| string\s*\}/,
  'The active-order add request type must contain only workOrderId.'
)
assert.doesNotMatch(
  activeOrderAddReqBlock,
  /(pickListId|pickListCandidateSnapshotHash|idempotencyKey|routeId|routeVersionId|transferIds):/,
  'The active-order add request type must not expose pick-list, idempotency, route/version, or transfer fields.'
)
assert.match(
  controllerSource,
  /\.idempotencyKey\("ACTIVE_ORDER_ADD:"\s*\+\s*SecurityFrameworkUtils\.getLoginUserId\(\)\s*\+\s*":"\s*\+\s*reqVO\.getWorkOrderId\(\)\)/,
  'The backend must derive the order-level idempotency key from leader and workOrderId.'
)

console.log('PASS: production leader active-order pool tab static contract')
