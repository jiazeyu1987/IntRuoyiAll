const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const page = fs.readFileSync(path.join(repoRoot, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const api = fs.readFileSync(path.join(repoRoot, 'src/api/mes/pro/processpool/teamLeader.ts'), 'utf8')

assert.match(page, /key:\s*'workOrder',[\s\S]*label:\s*'生产订单'/)
assert.match(page, /label="生产订单"[\s\S]*WorkOrderCodeLink/)
assert.match(page, /data-team-leader-submitted-order-context[\s\S]*报工订单[\s\S]*reviewEvent\?\.workOrderCode/)
assert.match(page, /approveTeamLeaderProductionReport\([\s\S]*expectedReview/)
assert.doesNotMatch(page, /data-team-leader-report-allocations|data-team-leader-allocation-table|未分配数量|分配数量/)
assert.doesNotMatch(api, /\/submission\/allocation\/confirm|confirmTeamLeaderReportAllocation/)

console.log('PASS: report list and approval show the selected production order')
