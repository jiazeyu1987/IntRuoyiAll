const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '../../../../..')
const read = relativePath => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')
const context = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java')
const contextApi = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextService.java')
const controller = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/MesFrontlineDeviceAccountController.java')
const orderService = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderActiveOrderServiceImpl.java')
const completeness = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesOrderReleaseCompletenessServiceImpl.java')
const client = read('IntRuoyiFronted/src/api/mes/pro/feedback/index.ts')
const mapper = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/processpool/pqc/MesPqcInspectionTaskMapper.java')

for (const source of [controller, contextApi, context]) {
  assert.doesNotMatch(source, /createDailyInspectionTasks|createPatrolRound|createFinalInspection|createInspectionGroup|splitPendingGroupedPqcTask/)
}
for (const source of [controller, client]) {
  assert.doesNotMatch(source, /\/pqc\/(daily-selection|patrol-round|final-inspection)["']/)
}
assert.doesNotMatch(context, /pqcTaskMapper\.insert/)
assert.match(orderService, /freezePqcQaSourceSnapshot\(activeOrder, qaSource\)/)
assert.match(orderService, /freezePqcQaSourceSnapshot\(activeOrder, snapshotSource.qaSource\(\)\)/)
assert.equal(orderService.match(/insertInitialPqcInspectionTasks\(activeOrder, pqcTaskPlan\)/g)?.length, 2,
  'Only admission and re-admission after removal generate an initial plan')
assert.match(orderService, /LocalDate businessDate = activeOrder.getJoinedAt\(\).toLocalDate\(\);[\s\S]*?\.inspectionGroupNo\(1\)[\s\S]*?\.businessDate\(businessDate\)[\s\S]*?\.roundNo\(DEFAULT_ROUND_NO\)/)
for (const source of [context, orderService]) assert.match(source, /selectInitialListByActiveOrderIds\(/)
assert.match(mapper, /selectEffectiveListByActiveOrderIdForUpdate[\s\S]*?return selectInitialListByActiveOrderIdForUpdate/)
assert.match(completeness, /for \(String process : requiredProcesses\)/)
assert.match(completeness, /缺少整单末检任务/)
console.log('PASS mes-pqc-task-generation-static')
