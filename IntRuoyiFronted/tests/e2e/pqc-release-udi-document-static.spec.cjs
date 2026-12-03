const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const frontendRoot = path.resolve(__dirname, '../..')
const backendRoot = path.resolve(frontendRoot, '../IntRuoyiBackend')
const read = (relativePath) => fs.readFileSync(path.resolve(frontendRoot, relativePath), 'utf8')
const readBackend = (relativePath) => fs.readFileSync(path.resolve(backendRoot, relativePath), 'utf8')

const releaseApi = read('src/api/mes/pro/productionRelease/index.ts')
const releasePage = read('src/views/mes/pro/production-release/PqcProductionReleasePage.vue')
const detailPanel = read('src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue')
const teamLeaderApi = read('src/api/mes/pro/processpool/teamLeader.ts')
const approveReq = readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/productionrelease/vo/MesPqcProductionReleaseApproveReqVO.java')
const approveCommand = readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/productionrelease/pqc/MesPqcProductionReleaseApproveCommand.java')
const activeOrder = readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/dataobject/pro/processpool/team/MesProcessPoolActiveOrderDO.java')
const detail = readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/team/MesTeamLeaderActiveOrderDetail.java')
const backendFiles = [approveReq, approveCommand, detail,
  readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/productionrelease/pqc/MesPqcProductionReleaseServiceImpl.java'),
  readBackend('yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/processpool/team/vo/MesTeamLeaderActiveOrderDetailRespVO.java')]
for (const source of [releaseApi, releasePage, detailPanel, teamLeaderApi, ...backendFiles]) {
  assert.doesNotMatch(source, /udiControlDocumentNo|UdiControlDocumentNo|UDI编号/)
}
assert.match(approveReq, /电子签名凭据不能为空/)
assert.match(releasePage, /if \(!signaturePassword\)/)
console.log('PASS: UDI input, display and query response removed; signature remains required')
