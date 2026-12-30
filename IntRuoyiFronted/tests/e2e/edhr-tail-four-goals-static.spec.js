const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const root = process.cwd()

const read = (relativePath) => {
  const absolutePath = path.resolve(root, relativePath)
  assert(fs.existsSync(absolutePath), `${relativePath} must exist`)
  return fs.readFileSync(absolutePath, 'utf8')
}

const assertIncludes = (source, needle, message) => {
  assert(source.includes(needle), message)
}

const flowConfigApi = read('src/api/mes/pro/route/flowconfig.ts')
assertIncludes(flowConfigApi, "export type ProRouteFlowRecordCategory", 'route flow API must type record categories.')
assertIncludes(flowConfigApi, "export type ProRouteFlowValidationProfile", 'route flow API must type validation profiles.')
assertIncludes(flowConfigApi, 'permissionScopeId?: number | null', 'route flow API must carry object permission scope id.')

const routeFlowConfigPanel = read('src/views/mes/pro/route/RouteFlowGraphDesigner.vue')
assert(!routeFlowConfigPanel.includes('已启用但未绑定批记录表格'), 'route flow page must allow enabled process rows without a batch record report.')
assert(!routeFlowConfigPanel.includes('placeholder="权限范围ID"'), 'route flow page must hide internal permission scope id editing.')
assert(!routeFlowConfigPanel.includes('class="route-flow-config-panel-report-scope"'), 'route flow page must remove scope id input control.')
assert(!routeFlowConfigPanel.includes('availableValidationProfileOptions(report)'), 'route flow page must not expose validation profile filtering for batch record bindings.')
assertIncludes(routeFlowConfigPanel, 'recordCategory: sourceBinding.recordCategory || null', 'route flow binding copy must preserve backend record category metadata.')
assertIncludes(routeFlowConfigPanel, 'validationProfile: sourceBinding.validationProfile || null', 'route flow binding copy must preserve backend validation profile metadata.')
assertIncludes(routeFlowConfigPanel, 'ProRouteFlowConfigApi.saveBatchRecordConfig', 'route flow page must save batch record configuration through flow config API.')
assertIncludes(routeFlowConfigPanel, 'formBindings: processConfig.formBindings', 'route flow save payload must submit form bindings separately.')

const batchExecutionApi = read('src/api/mes/pro/edhr/batchExecution.ts')
assert(!batchExecutionApi.includes('EdhrSignatureTimeReqVO'), 'formal signature time must remain server-owned.')
assertIncludes(batchExecutionApi, 'EdhrBatchExecutionQualityRejectReqVO extends SignatureFields', 'batch quality decisions accept completion time.')
assertIncludes(batchExecutionApi, 'recordCategory?: EdhrRecordCategory', 'batch execution API must expose record category metadata.')
assertIncludes(batchExecutionApi, 'permissionScopeId?: number | null', 'batch execution API must expose permission scope metadata.')
assertIncludes(batchExecutionApi, 'workTaskId?: number', 'batch execution open response must expose the eDHR work task id.')

const batchExecutionDetailPage = read('src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue')
assertIncludes(batchExecutionDetailPage, 'opened.workTaskId', 'batch execution detail page must route by backend returned workTaskId.')
assertIncludes(batchExecutionDetailPage, 'opened.executionPageQuery?.workTaskId', 'batch execution detail page must preserve query workTaskId.')

const fieldAuditApi = read('src/api/mes/pro/edhr/fieldAudit.ts')
assertIncludes(fieldAuditApi, 'EdhrFieldChangeSaveReqVO extends SignatureFields', 'field audit attaches completion time to the signed submission.')

const approvalApi = read('src/api/mes/pro/edhr/approval.ts')
assertIncludes(approvalApi, 'EdhrApprovalActionReqVO extends SignatureFields', 'approval and rejection use the common completion time field.')

const executionPage = read('src/views/mes/pro/edhr/ExecutionPage.vue')
assertIncludes(executionPage, '...submitFields.capture()', 'execution page must capture this dialog’s completion time.')
assert(!executionPage.includes('placeholder="可选择人工签名时间"'), 'execution page must not let users choose formal signature time.')
assert(!executionPage.includes('选择人工签名时间时必须说明原因'), 'execution page must not collect selected signature time reason for formal signatures.')
assertIncludes(executionPage, 'recordCategory', 'execution page must retain record category metadata.')
assertIncludes(executionPage, 'validationProfile', 'execution page must retain validation profile metadata.')
assert(!executionPage.includes('缺少权限范围'), 'execution page must not expose object permission scope as a filler-facing blocker.')

const signatureTimeTool = read('src/components/SignatureCredentialInput/signatureTime.ts')
assertIncludes(signatureTimeTool, 'if (!value) return {}', 'an omitted completion time must remain absent.')

const approvalPage = read('src/views/mes/pro/edhr/ApprovalPage.vue')
assertIncludes(approvalPage, "path: '/approval-center'", 'approval page must redirect to approval center.')
assertIncludes(approvalPage, "moduleCode: 'EDHR'", 'approval page redirect must preserve eDHR module context.')

const approvalDetailPage = read('src/views/mes/pro/edhr/ApprovalDetailPage.vue')
assertIncludes(approvalDetailPage, '...actionFields.capture()', 'approval must use its own signature session.')
assert(!approvalDetailPage.includes('placeholder="可选择人工签名时间"'), 'approval detail page must not let users choose formal signature time.')

const signaturesPage = read('src/views/mes/pro/edhr/SignaturePage.vue')
assertIncludes(signaturesPage, 'formatSignatureSignedAt(row.signedAt)', 'signature list must show server signing time.')
assertIncludes(signaturesPage, 'formatSignatureSignedAt(row.businessOccurredAt ?? row.signedAt)', 'signature list must show the selected time or the signing time of this signature.')
assertIncludes(signaturesPage, 'selectedTimeAuditHash', 'signature list must show selected-time audit hash.')

const operationAuditApi = read('src/api/mes/pro/edhr/operationAudit.ts')
assertIncludes(operationAuditApi, '/mes/pro/edhr-operation-audit/page', 'operation audit API must call page endpoint.')
assertIncludes(operationAuditApi, 'permissionDecision?: EdhrOperationAuditPermissionDecision', 'operation audit API must expose permission decision.')

const operationAuditPage = read('src/views/mes/pro/edhr/OperationAuditPage.vue')
assertIncludes(operationAuditPage, 'EdhrOperationAuditApi.getPage', 'operation audit page must query backend audit API.')
assertIncludes(operationAuditPage, 'permissionDecision', 'operation audit page must filter permission decisions.')
assertIncludes(operationAuditPage, 'operationType', 'operation audit page must filter operation type.')
assertIncludes(operationAuditPage, 'operationResult', 'operation audit page must filter operation result.')

const permissionApi = read('src/api/mes/pro/edhr/permission.ts')
assertIncludes(permissionApi, '/mes/pro/edhr-permission-scopes/evaluate', 'permission API must call evaluate endpoint.')
assertIncludes(permissionApi, '/mes/pro/edhr-permission-scopes/get', 'permission API must call get endpoint.')
assertIncludes(permissionApi, '/mes/pro/edhr-permission-scopes/save', 'permission API must call save endpoint.')
assertIncludes(permissionApi, 'abilities: EdhrPermissionAbility[]', 'permission API must submit ability matrix.')
assertIncludes(permissionApi, 'rules: EdhrPermissionRuleSaveVO[]', 'permission API must save object permission rules.')

const permissionPage = read('src/views/mes/pro/edhr/PermissionMatrixPage.vue')
assertIncludes(permissionPage, 'EdhrPermissionApi.evaluate', 'permission matrix page must evaluate object permissions through backend.')
assertIncludes(permissionPage, 'EdhrPermissionApi.save', 'permission matrix page must save object permission rules.')
assertIncludes(permissionPage, 'EdhrPermissionApi.get', 'permission matrix page must load object permission rules.')
assertIncludes(permissionPage, 'abilityOptions', 'permission matrix page must expose object abilities.')
assertIncludes(permissionPage, 'permissionScopeId', 'permission matrix page must support scope id checks.')
assertIncludes(permissionPage, 'ruleRows', 'permission matrix page must render editable rule rows.')
assertIncludes(permissionPage, '保存规则', 'permission matrix page must expose a save rules action.')

const routerSource = read('src/router/modules/remaining.ts')
// 旧审计链接由权限守卫迁移到统一操作日志，权限矩阵仍有独立路由。
const navigation = read('src/utils/operationLogNavigation.ts')
const guard = read('src/permission.ts')
const sources = read('src/views/system/operatelog/logSources.ts')
const mesSources = read('src/views/system/operatelog/sources/mesRecords.ts')
const logPage = read('src/views/system/operatelog/index.vue')
assertIncludes(guard, 'operationLogDestination(to.path, to.query, to.hash)', 'saved audit links must pass through the navigation guard.')
assertIncludes(guard, 'next(logDestination)', 'the guard must navigate to the resolved log destination.')
assertIncludes(navigation, "'/mes/pro/feedback/edhr-operation-audit': 'edhr-operation'", 'old eDHR audit links must identify the correct log source.')
assertIncludes(navigation, "path: '/system/log/operate-log', query: { ...query, logSource: source }, hash", 'log navigation must preserve audit filters and fragments.')
assertIncludes(sources, '...mesRecordLogSources', 'the unified log must register MES sources.')
assert.match(mesSources, /id:\s*'edhr-operation'[^}]*'mes:pro-edhr-operation-audit:query'[^}]*OperationAuditPage\.vue/,
  'eDHR audit must load the audit page under its query permission.')
assertIncludes(logPage, 'hasPermission(source.permissions)', 'log sources must be permission filtered.')
assertIncludes(logPage, 'authorized.value.find(source => source.id === route.query.logSource)', 'the selected log must be authorized.')
assertIncludes(logPage, ':is="selected.component"', 'the selected audit component must render.')
assert.match(routerSource, /path:\s*'pro\/feedback\/edhr-permission-matrix'[^}]*PermissionMatrixPage\.vue/,
  'router must expose the eDHR permission matrix page.')

console.log('PASS: eDHR tail four goals frontend static contract')
