const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '../../../../..')
const read = relativePath => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')
const context = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java')
const contextApi = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextService.java')
const controller = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/MesFrontlineDeviceAccountController.java')
const request = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/vo/frontline/MesFrontlinePqcDailySelectionReqVO.java')
const orderService = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderActiveOrderServiceImpl.java')
const completeness = read('IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesOrderReleaseCompletenessServiceImpl.java')
const serviceTest = read('IntRuoyiBackend/yudao-module-mes/src/test/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcPatrolRoundTest.java')
const completenessTest = read('IntRuoyiBackend/yudao-module-mes/src/test/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesOrderReleaseCompletenessServiceTest.java')

function sliceMethod(source, marker, nextMarker) {
  const start = source.indexOf(marker)
  assert.ok(start >= 0, `Missing method: ${marker}`)
  const end = source.indexOf(nextMarker, start + marker.length)
  assert.ok(end > start, `Missing method end: ${nextMarker}`)
  return source.slice(start, end)
}

const dailySelection = sliceMethod(context, 'public int createDailyInspectionTasks(', 'private MesPqcInspectionTaskDO buildDailyProcessInspectionTask(')
const dailyTaskBuilder = sliceMethod(context, 'private MesPqcInspectionTaskDO buildDailyProcessInspectionTask(', 'public Integer createPatrolRound(')
const patrolRound = sliceMethod(context, 'public Integer createPatrolRound(', 'public Map<String, MesQcSamplingPlan.Evidence> previewInspectionSampling(')
const finalInspection = sliceMethod(context, 'public void createFinalInspection(', 'public List<MesFrontlinePqcProcessRespVO> listProcessesByActiveOrder(')

assert.match(contextApi, /createDailyInspectionTasks\(Long loginUserId, Long activeOrderId, LocalDate businessDate,\s*List<Long> qaProcessIds\)/,
  'PQC creation API must accept the selected date and process ids')
assert.match(controller, /@PostMapping\("\/pqc\/daily-selection"\)[\s\S]*createDailyInspectionTasks\([\s\S]*getBusinessDate\(\),\s*req\.getQaProcessIds\(\)/,
  'Controller must pass the inspector-selected date and processes')
assert.match(controller, /@PreAuthorize\("@ss\.hasPermission\('mes:pro-feedback:create'\) and @ss\.hasAnyRoles\('pqc_permission'/,
  'Daily creation must retain the PQC permission gate')
assert.match(request, /private LocalDate businessDate/)
assert.match(request, /@NotEmpty\s+private List<@NotNull @Positive Long> qaProcessIds/)

assert.match(dailySelection, /businessDate\.isAfter\(today\)/, 'Future dates must be rejected')
assert.match(dailySelection, /qaProcessIds\.stream\(\)\.distinct\(\)\.count\(\) != qaProcessIds\.size\(\)/,
  'Duplicate selected process ids must be rejected')
assert.match(dailySelection, /for \(String type : List\.of\("FIRST", "PATROL"\)\)/,
  'Every selected process must receive a first inspection and patrol task')
assert.match(dailySelection, /Objects\.equals\(businessDate, task\.getBusinessDate\(\)\)/,
  'The daily task identity must include the selected date')
assert.match(dailySelection, /handoffService\.pqcReady\(task\.getId\(\), loginUserId\)/,
  'Created tasks must enter the existing PQC handoff path')
assert.match(dailyTaskBuilder, /\.businessDate\(businessDate\)/)
assert.match(dailyTaskBuilder, /MesQcSamplingPlan\.calculate/)
assert.match(dailyTaskBuilder, /item\.getFirstInspectionQuantity\(\)/)

assert.match(patrolRound, /createPatrolRound\(Long loginUserId, Long activeOrderId, LocalDate businessDate/)
assert.match(patrolRound, /Objects\.equals\(businessDate, task\.getBusinessDate\(\)\)/,
  'Additional patrol rounds must be date scoped')
assert.ok(patrolRound.includes('"FIRST".equals(task.getInspectionRuleKey()) || "PATROL".equals(task.getInspectionRuleKey())')
  && patrolRound.includes('item.getApplicableInspectionTypes().contains(type)'),
  'Additional rounds must include patrol-only processes without inventing first inspections')
assert.ok(finalInspection.includes('Objects.equals(item.getItemCode(), task.getQaItemCode())')
  && finalInspection.includes('if (alreadyPresent) continue;'),
  'Final inspection must create at most one task per frozen item across the order')
assert.doesNotMatch(context, /createInspectionGroup|deleteInspectionGroup|createDailyFirst/,
  'The old numbered-group and separate-first-round creation paths must be removed')

assert.ok(orderService.includes('freezePqcQaSourceSnapshot(activeOrder, qaSource)'))
assert.ok(orderService.includes('freezePqcQaSourceSnapshot(activeOrder, snapshotSource.qaSource())'))
assert.match(orderService, /insertInitialPqcInspectionTasks\(activeOrder,\s*pqcTaskPlan\)/,
  'Active-order admission must persist the frozen initial PQC task plan')
assert.match(completeness, /missingExpectedPqcTaskIdentitiesByProductionDate/)
assert.match(completeness, /firstProcessesByDate/)
assert.match(completeness, /patrolProcessesByDateAndRound/)
assert.match(completeness, /尚未按日期选择实际生产工序并创建首检和巡检任务/)
assert.match(completeness, /缺少整单末检任务/)

assert.match(serviceTest, /inspectorSelectsDifferentProcessSetsPerDayAndGetsFirstAndPatrolTasks/,
  'Backend tests must cover different process choices on different dates')
assert.match(completenessTest, /dailyCoverageAllowsDifferentSelectedProcessesAndRoundCountsByDate/,
  'Release checks must cover date-specific process sets and patrol rounds')

console.log('PASS mes-pqc-task-generation-static')
