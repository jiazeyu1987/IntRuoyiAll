const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const page = readUtf8('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const api = readUtf8('src/api/mes/pro/processpool/teamLeader.ts')
const controller = readUtf8('../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/processpool/team/MesProcessPoolTeamLeaderController.java')

assert.match(api, /approveTeamLeaderProductionReport\s*=\s*async/)
assert.match(api, /\/submission\/approve/)
assert.match(controller, /@PostMapping\("\/submission\/approve"\)[\s\S]*approveProductionReport/)
assert.match(controller, /\.directOrderApproval\(true\)/)
assert.match(page, /data-team-leader-submitted-order-context/)
assert.match(page, /报工订单[\s\S]*reviewEvent\?\.workOrderCode[\s\S]*本次报工数量/)
assert.match(page, /approveTeamLeaderProductionReport\(/)
assert.doesNotMatch(page, /data-team-leader-allocation-table|allocatableActiveOrderOptions|confirmTeamLeaderReportAllocation|buildAllocationSubmitLines/)
assert.doesNotMatch(api, /\/submission\/allocation\/confirm|confirmTeamLeaderReportAllocation/)
assert.doesNotMatch(page, /key:\s*'reportUnallocatedQuantity'|未分配数量/)

console.log('PASS: production report approval preserves the submitted order')
