const fs = require('fs')
const path = require('path')
const assert = require('assert')

const root = path.resolve(__dirname, '../..')
const timelineApiPath = path.join(root, 'src/api/mes/pro/processpool/index.ts')
const apiPath = path.join(root, 'src/api/mes/pro/processpool/teamLeader.ts')
const eventRevisionApiPath = path.join(root, 'src/api/mes/pro/processpool/eventRevision.ts')
const pagePath = path.join(root, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const productionLeaderPagePath = path.join(root, 'src/views/mes/pro/processpool/ProductionLeaderWorkbenchPage.vue')
const pqcLeaderPagePath = path.join(root, 'src/views/mes/pro/processpool/PqcLeaderWorkbenchPage.vue')
const routePath = path.join(root, 'src/router/modules/remaining.ts')

const read = (file) => fs.readFileSync(file, 'utf8')

assert(fs.existsSync(apiPath), '班组长工序池必须提供前端 API wrapper。')
assert(fs.existsSync(eventRevisionApiPath), '工序池原始记录修订必须提供前端 API wrapper。')
assert(fs.existsSync(timelineApiPath), '工序池时间轴必须提供前端响应类型。')
assert(fs.existsSync(pagePath), '班组长工序池必须提供工作台页面。')
assert(fs.existsSync(productionLeaderPagePath), '生产组长必须提供独立主导航页面包装。')
assert(fs.existsSync(pqcLeaderPagePath), 'PQC组长必须提供独立主导航页面包装。')

const timelineApi = read(timelineApiPath)
const api = read(apiPath)
const eventRevisionApi = read(eventRevisionApiPath)
const page = read(pagePath)
const productionLeaderPage = read(productionLeaderPagePath)
const pqcLeaderPage = read(pqcLeaderPagePath)
const routes = read(routePath)

for (const endpoint of [
  '/mes/pro/process-pool/team-leader/submission/page',
  '/mes/pro/process-pool/team-leader/submission/detail',
  '/mes/pro/process-pool/team-leader/submission/review',
  '/mes/pro/process-pool/team-leader/work-order/abnormal/report',
  '/mes/pro/process-pool/team-leader/active-order/list',
  '/mes/pro/process-pool/team-leader/active-order/add',
  '/mes/pro/process-pool/team-leader/active-order/remove',
  '/mes/pro/process-pool/team-leader/employee-profile/create',
  '/mes/pro/process-pool/team-leader/team-device/create',
  '/mes/pro/process-pool/team-leader/team-device/status/update',
  '/mes/pro/process-pool/team-leader/process-defect-reason/save',
  '/mes/pro/process-pool/team-leader/submission/approve'
]) {
  assert(api.includes(endpoint), `缺少班组长专用接口: ${endpoint}`)
}

for (const [, type, fields] of api.matchAll(/export interface (\w+ReqVO)\s*\{([\s\S]*?)\n\}/g)) {
  assert.doesNotMatch(fields, /\bleaderUserId\??:/, `${type} 不得由客户端指定组长`)
}
for (const config of ['工序配置', '设备映射', '设备参数标准']) {
  assert.ok(api.includes(`throw new Error('${config}已迁移到工艺路线候选版本维护')`))
}
assert(api.includes('leaderType'), '班组长看板必须显式传递 PRODUCTION/PQC 类型。')

for (const apiName of [
  'getTeamLeaderSubmissionPage',
  'getTeamLeaderSubmissionDetail',
  'reviewTeamLeaderSubmission',
  'markAndReportWorkOrderAbnormal',
  'getTeamLeaderActiveOrderList',
  'addTeamLeaderActiveOrder',
  'removeTeamLeaderActiveOrder',
  'createTemporaryTeamEmployee',
  'createTeamDevice',
  'updateTeamDeviceStatus',
  'getTeamLeaderProcessConfigList',
  'saveTeamProcessConfigDeviceBinding',
  'saveTeamProcessConfigDeviceParameterRule',
  'saveTeamProcessDefectReason',
  'approveTeamLeaderProductionReport'
]) {
  assert(page.includes(apiName), `工作台页面必须调用 ${apiName}`)
}

for (const marker of [
  'data-team-leader-report-workbench',
  'data-team-leader-config-center',
  'data-team-leader-active-order-config',
  'data-team-leader-device-config',
  'data-team-leader-process-config-tab',
  'data-team-leader-process-config-table',
  'data-team-leader-process-relation-config',
  'data-team-leader-report-active-order-abnormal',
  'data-team-leader-abnormal-report-dialog',
  'data-team-leader-structured-detail',
  'data-team-leader-submitted-order-context'
]) {
  assert(page.includes(marker), `班组长工作台缺少当前 PRD 稳定选择器: ${marker}`)
}
assert(page.includes('报工确认工作台'), '生产组长必须有报工确认工作台。')
assert(page.includes('班组配置中心'), '生产组长必须有班组配置中心。')
assert(page.includes('活跃订单池'), '班组配置中心必须维护活跃订单。')
assert(page.includes('生产人员档案'), '人员管理 tab 必须维护生产人员档案。')
assert(!page.includes('生产人员工序绑定'), '生产人员不得再与工序绑定。')
assert(!page.includes('data-team-leader-employee-config'), '班组配置中心不得保留工序员工绑定入口。')
assert(!api.includes('/process-employee-binding/save'), '前端不得保留工序员工绑定接口。')
assert(page.includes('设备档案与状态'), '班组配置中心必须维护设备档案和设备状态。')
assert(page.includes('工序异常关系'), '班组配置中心必须维护工序异常关系。')
assert(page.includes('工序配置'), '生产组长必须通过工序配置统一表维护损耗、设备映射和参数标准。')
assert(page.includes('报修') && page.includes('REPAIRING'), '设备状态必须支持报修，不得误写为保修。')
assert(page.includes('approveTeamLeaderProductionReport'), '批准报工必须沿用员工提交时选择的生产订单。')
assert(!page.includes('buildAllocationSubmitLines'), '批准报工不得要求组长重新填写订单和数量明细。')
assert(page.includes('getTeamLeaderActiveOrderList'), '活跃订单池仍须读取班组负责的订单。')
assert(!page.includes('label="生产订单ID"'), '异常上报不能要求手工填写生产订单 ID，必须来自活跃订单。')
assert(!page.includes('label="来源提交ID"'), '异常上报不能要求手工填写来源提交 ID。')
assert(!page.includes('showProductionExceptionModule'), '不得保留独立异常页签模块。')
assert(page.includes('data-team-leader-report-active-order-abnormal'), '活跃订单行必须提供报异常入口。')
assert(page.includes('data-team-leader-abnormal-report-dialog'), '行内报异常必须打开原因填写对话框。')
assert(page.includes('label="异常原因"'), '异常上报对话框必须填写异常原因。')
assert(!page.includes('data-team-leader-abnormal-reason-select'), '异常上报不再要求选择原因编码。')
const abnormalRequestType = api.slice(
  api.indexOf('export interface WorkOrderAbnormalReportReqVO'),
  api.indexOf('export interface TeamDefectReasonSaveReqVO')
)
assert(
  /activeOrderId:\s*number/.test(abnormalRequestType) &&
    !/workOrderId:\s*number/.test(abnormalRequestType) &&
    /abnormalDescription:\s*string/.test(abnormalRequestType),
  '异常上报请求类型必须只包含活跃订单编号和异常原因。'
)
for (const removedField of ['routeProcessId', 'processId', 'sourceEventId', 'abnormalReasonCode']) {
  assert(!abnormalRequestType.includes(removedField), `异常上报请求类型不应包含 ${removedField}。`)
}
const submitAbnormalStart = page.indexOf('const submitAbnormal = async () => {')
assert(submitAbnormalStart >= 0, '必须保留异常上报提交函数。')
const submitAbnormalEnd = page.indexOf('const resetActiveOrderForm', submitAbnormalStart)
assert(submitAbnormalEnd > submitAbnormalStart, '异常上报提交函数必须在活跃订单表单函数前结束。')
const submitAbnormalBlock = page.slice(submitAbnormalStart, submitAbnormalEnd)
const realtimeRefreshIndex = submitAbnormalBlock.indexOf('await findCurrentActiveOrder(activeOrderId)')
const abnormalSubmitApiIndex = submitAbnormalBlock.indexOf('await markAndReportWorkOrderAbnormal')
assert(
  realtimeRefreshIndex >= 0 && abnormalSubmitApiIndex > realtimeRefreshIndex,
  '异常上报提交前必须单独核验目标工单，不受当前页限制。'
)
assert(
  page.includes('getTeamLeaderActiveOrderPage({ pageNo: 1, pageSize: 1, activeOrderId }') &&
    page.includes('page.list.find(row => String(row.id) === activeOrderId)'),
  '异常上报提交前必须从实时活跃订单列表确认当前活跃订单存在。'
)
assert(
  /markAndReportWorkOrderAbnormal\(\{\s*activeOrderId,\s*abnormalDescription:\s*abnormalForm\.abnormalDescription\.trim\(\)\s*\}\)/.test(submitAbnormalBlock),
  '异常上报提交 payload 必须锁定当前活跃订单并只包含异常原因。'
)
for (const removedField of ['routeProcessId', 'processId', 'sourceEventId', 'abnormalReasonCode']) {
  assert(!submitAbnormalBlock.includes(removedField), `异常上报提交 payload 不应包含 ${removedField}。`)
}
assert(!page.includes('<template #header>员工工序绑定</template>'), '旧员工绑定卡片必须替换为员工档案与工序员工关系配置。')
assert(!page.includes('<template #header>设备参数上下限</template>'), '旧设备参数卡片必须替换为设备档案、状态和运行参数配置。')
assert(page.includes('PQC') && page.includes('PRODUCTION'), '页面必须继续支持生产班组长和 PQC 班组长两类查询。')
assert(page.includes('leaderType?: TeamLeaderType'), '工作台组件必须允许包装页显式锁定 PRODUCTION/PQC 类型。')
assert(page.includes('showLeaderTypeTabs?: boolean'), '工作台组件必须允许包装页关闭内部组长类型切换。')
assert(page.includes('showLeaderTypeTabs: false'), '工作台组件默认不得显示内部生产/PQC 切换页签。')
assert(
  /v-if="showLeaderTypeTabs && !handoffReadOnly"[\s\S]*data-team-leader-type-tabs/.test(page),
  '内部生产/PQC 切换页签只能在显式 showLeaderTypeTabs=true 时显示。'
)
assert(!page.includes('data-team-leader-pqc-placeholder'), 'PQC 组长页签不能停留在占位内容。')
assert(!page.includes('PQC 组长功能正在建设中'), 'PQC 组长必须能看到检验员提交内容，不能显示建设中占位。')
assert(page.includes("if (leaderType === 'PRODUCTION')"), '生产专属活跃订单/配置加载必须与 PQC 提交看板查询区分。')
assert(
  /const handleLeaderTypeChange\s*=\s*async\s*\([^)]*\)\s*=>\s*\{[\s\S]*await resetSubmissionMultiFilter\(\)/.test(page) &&
    /const resetSubmissionMultiFilter\s*=\s*async\s*\(\)\s*=>\s*\{[\s\S]*clearSubmissionVisibleFilterState\(\)[\s\S]*submissionList\.value = \[\][\s\S]*submissionTotal\.value = 0/.test(page) &&
    /const applySubmissionMultiFilter = async \(\) => \{[\s\S]*await applySubmissionMultiFilterState\(\)/.test(page) &&
    !/hasSubmissionDateCondition|提交日期是必填筛选条件/.test(page),
  '切换到 PQC 组长后必须清空可见多维筛选和列表，并继续通过内部提交日期查询提交看板。'
)
assert(page.includes('PQC检验员'), 'PQC 组长提交看板必须按 PQC 检验员展示提交人。')
assert(!page.includes('<el-radio-group v-model="queryParams.leaderType"'), '组长类型必须使用页签，不得继续使用单选按钮。')
assert(page.includes('originalPayloadJson'), 'PQC 结构化明细必须保留从原始 payload 快照解析的能力，复核不能替代原始记录。')
assert(
  /export interface ProcessPoolTimelineEventVO[\s\S]*originalPayloadJson\?: string/.test(timelineApi),
  '组长列表分页响应必须暴露 originalPayloadJson，不能只在详情接口暴露原始 payload。'
)
assert(
  !page.includes('data-pqc-leader-submission-content'),
  'PQC 组长列表不得继续用一整段 PQC提交内容承载逐项填写内容。'
)
assert(
  page.includes('data-pqc-leader-inspection-items'),
  'PQC 组长列表必须用结构化检验项列承载提交内容摘要。'
)
assert(
  page.includes('data-pqc-leader-detail-tab') && page.includes('data-pqc-leader-item-snapshot-table'),
  'PQC 组长详情必须在页签内用项目明细表承载逐项提交内容。'
)
for (const payloadField of ['pqcItemDetails', 'itemResults']) {
  assert(
    page.includes(payloadField),
    `PQC 组长列表必须优先读取正式项目级明细字段: ${payloadField}`
  )
}
assert(
  page.includes('resolvePqcItemSnapshotDetails'),
  'PQC 组长列表必须通过项目级快照解析函数展示检验员逐项填写内容。'
)
assert(
  !/PQC_SUBMISSION_CONTENT_DEFINITIONS[\s\S]*length[\s\S]*appearance[\s\S]*seal[\s\S]*pressure/.test(page),
  'PQC 组长列表不得继续使用固定 length/appearance/seal/pressure 四项作为正式明细。'
)
assert(
  !page.includes('{{ row.submittedSummary || row.pqcSummary || \'--\' }}'),
  'PQC 组长列表提交内容不得继续只展示 submittedSummary/pqcSummary 汇总。'
)
assert(
  page.includes('PQC提交内容缺少正式项目明细'),
  'PQC 原始项目级明细缺失时必须显式提示，不能用汇总字段冒充。'
)
assert(page.includes('reviewStatus') && page.includes('reviewRemark'), '提交复核必须包含复核状态和说明。')
for (const field of [
  'submissionReviewStatus',
  'submissionReviewRemark',
  'submissionReviewLeaderUserId',
  'submissionReviewedAt'
]) {
  assert(timelineApi.includes(`${field}?:`), `组长列表响应必须回显复核日志字段: ${field}`)
  assert(page.includes(field), `组长检查列表必须展示复核日志字段: ${field}`)
}
assert(page.includes('正确') && page.includes('不正确'), '组长复核必须按正确/不正确表达，不得只用通过/退回。')
assert.match(page, /label="处理结果"[\s\S]*label="处理说明"[\s\S]*row.submissionReviewRemark/)
assert(
  eventRevisionApi.includes('/mes/pro/process-pool/event-revision/correct-production-report') &&
    page.includes('correctProcessPoolProductionReport'),
  '组长修改不正确内容必须走正式原始记录修订接口并写修订日志。'
)
assert(
  page.includes('openCorrection') && page.includes('submitCorrection'),
  '组长检查列表必须提供修改不正确内容入口并提交正式修订。'
)
const reviewSubmissionCall =
  page.match(/reviewTeamLeaderSubmission\(\{[\s\S]*?\}\)/)?.[0] || ''
assert(
  !reviewSubmissionCall.includes('afterPayload'),
  '复核判定接口不得携带修正 payload，修改必须走 event-revision 正式日志链路。'
)
assert.match(page, /data-team-leader-structured-detail[\s\S]*服务端提交时间[\s\S]*data-pqc-leader-item-snapshot-table/)
assert.match(page, /parsePqcOriginalPayload\(row.originalPayloadJson\)/)
assert(page.includes('lowerLimit') && page.includes('targetValue') && page.includes('upperLimit'), '工序配置参数标准必须包含下限、目标值和上限字段。')
assert.match(page, /await getTeamLeaderActiveOrderPage\([\s\S]*?catch \(error\) \{\s*if \(!isCurrent\(\)\) return\s*activeOrderOptions.value = \[\]\s*activeOrderTotal.value = 0\s*throw error/, '当前请求读取失败必须清空旧订单并向上抛出错误。')

assert(!routes.includes("path: 'pro/process-pool/team-leader'"), '旧班组长工作台路由必须移除。')
assert(!routes.includes("name: 'MesProProcessPoolTeamLeader'"), '旧班组长工作台页面身份必须移除。')
assert(routes.includes("path: 'pro/process-pool/production-leader'"), 'remaining 路由必须提供独立生产组长主导航入口。')
assert(routes.includes('ProductionLeaderWorkbenchPage.vue'), '生产组长入口必须使用 process-pool 专门包装页。')
assert(routes.includes("path: 'pro/process-pool/pqc-leader'"), 'remaining 路由必须提供独立 PQC组长主导航入口。')
assert(routes.includes('PqcLeaderWorkbenchPage.vue'), 'PQC组长入口必须使用 process-pool 专门包装页。')
assert(!/pro\/feedback\/edhr-batch-(?:team-leader|production-leader|pqc-leader)/.test(routes), '旧 eDHR 组长路由必须移除。')
assert(routes.includes("permission: ['mes:pro-process-pool-team-leader:query']"), '生产组长路由必须保留正式查询权限。')
assert(
  /data-production-leader-workbench-page[\s\S]*leader-type="PRODUCTION"[\s\S]*:show-leader-type-tabs="false"/.test(productionLeaderPage),
  '生产组长独立页面必须锁定生产工作台内容并关闭内部切换。'
)
assert(
  /data-pqc-leader-workbench-page[\s\S]*leader-type="PQC"[\s\S]*:show-leader-type-tabs="false"/.test(pqcLeaderPage),
  'PQC组长独立页面必须锁定 PQC 工作台内容并关闭内部切换。'
)
assert(
  !/EdhrBatchRecordTabs|active-tab=/.test(`${productionLeaderPage}\n${pqcLeaderPage}`),
  '两个独立组长页面不得通过 eDHR 内部 tabs 承载。'
)

console.log('mes-process-pool-team-leader-static PASS')
