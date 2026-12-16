const fs = require('fs')
const path = require('path')
const assert = require('assert')

const repoRoot = path.resolve(__dirname, '../../../../../')
const read = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const controller = read(
  'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/batchrecord/MesProEdhrBatchExecutionController.java'
)
const servicePath = 'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesProEdhrBatchActiveOrderDetailService.java'
assert.ok(fs.existsSync(path.join(repoRoot, servicePath)), '批次活跃订单详情服务必须存在。')
const service = read(servicePath)
const api = read('IntRuoyiFronted/src/api/mes/pro/edhr/batchExecution.ts')
const detailPage = read('IntRuoyiFronted/src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue')
const historyPage = read('IntRuoyiFronted/src/views/mes/pro/edhr-batch/BatchRecordHistoryPage.vue')
const historyDetailPage = read('IntRuoyiFronted/src/views/mes/pro/edhr-batch/BatchExecutionActiveOrderDetailPage.vue')
const traceDrawer = read('IntRuoyiFronted/src/views/mes/pro/edhr/form-trace/BatchExecutionTraceDrawer.vue')

assert.match(
  controller,
  /@GetMapping\("\/active-order-detail"\)[\s\S]*@PreAuthorize\("@ss\.hasPermission\('mes:pro-edhr-batch-execution:query'\)"\)[\s\S]*getActiveOrderDetail\(\s*@RequestParam\(value = "batchExecutionId", required = false\) Long batchExecutionId,\s*@RequestParam\(value = "activeOrderId", required = false\) Long activeOrderId\s*\)/,
  '批次执行必须提供自己的活跃订单详情读取入口，并使用批次执行查询权限。'
)
assert.match(
  controller,
  /activeOrderId != null[\s\S]*getDetailByActiveOrderId\(activeOrderId\)[\s\S]*getDetail\(batchExecutionId\)[\s\S]*MesProcessPoolTeamLeaderController\.toActiveOrderDetailRespVO/,
  '批次执行接口必须复用活跃订单详情同一份响应结构。'
)
assert.match(
  service,
  /batchExecutionService\.get\(batchExecutionId\)/,
  '批次执行详情服务必须先通过批次执行正式读取入口解析来源。'
)
assert.match(
  service,
  /batch\.getActiveOrderId\(\)/,
  '批次执行详情服务必须从正式批次来源关系取得 activeOrderId。'
)
assert.match(
  service,
  /activeOrderMapper\.selectByIdIgnoreDeleted\(activeOrderId\)/,
  '批次执行详情服务必须校验批次绑定的正式活跃订单来源，即使该来源已从当前活跃池归档。'
)
assert.match(
  service,
  /detailService\.getArchivedFormalDetail\(activeOrderId\)/,
  '批次执行详情服务必须复用活跃订单正式事实投影，且上市放行后仍能读取同一份详情。'
)
assert.match(
  service,
  /getDetailByActiveOrderId\(Long activeOrderId\)\s*\{\s*requireActiveOrderSource\(activeOrderId\);\s*return detailService\.getArchivedFormalDetail\(activeOrderId\);/,
  '按活跃订单查看历史详情时，必须先校验正式来源再读取归档详情。'
)
assert.match(
  service,
  /private void requireActiveOrderSource\(Long activeOrderId\)[\s\S]*marketReleaseAccess\.requireActiveOrderReadable\(activeOrderId\)[\s\S]*activeOrderMapper\.selectByIdIgnoreDeleted\(activeOrderId\)/,
  '作废活跃订单没有批次执行 ID 时，批次作用域详情入口必须支持 activeOrderId 正式身份。'
)
assert.match(
  api,
  /getEdhrBatchActiveOrderDetail[\s\S]*batchExecutionId\?: EdhrRouteId[\s\S]*activeOrderId\?: EdhrRouteId[\s\S]*BATCH_EXECUTION_BASE_URL[\s\S]*active-order-detail/,
  '前端批次执行 API 必须调用批次执行自己的详情入口。'
)

for (const [name, source] of [
  ['历史追溯订单详情页', historyDetailPage],
  ['批次执行详情页', detailPage],
  ['批次追溯抽屉', traceDrawer]
]) {
  assert.match(
    source,
    /getEdhrBatchActiveOrderDetail/,
    `${name} 必须通过批次执行自己的详情入口读取活跃订单详情。`
  )
  assert.doesNotMatch(
    source,
    /getTeamLeaderActiveOrderDetail/,
    `${name} 不得直接调用生产组长详情接口，否则没有生产组长权限时会打不开。`
  )
}

assert.match(
  historyPage,
  /edhr-batch-execution\/active-order-detail[\s\S]*batchExecutionId/,
  '历史追溯页必须跳转到批次执行作用域详情入口，并携带批次执行身份。'
)
assert.doesNotMatch(
  historyPage,
  /getTeamLeaderActiveOrderDetail/,
  '历史追溯页不得直接调用生产组长详情接口。'
)

console.log('mes-edhr-batch-active-order-detail-source static contract passed')
