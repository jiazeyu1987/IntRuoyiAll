const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = process.cwd()
const page = fs.readFileSync(path.join(frontendRoot, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const api = fs.readFileSync(path.join(frontendRoot, 'src/api/mes/pro/processpool/teamLeader.ts'), 'utf8')

const submittedOrderContext = page.match(/data-team-leader-submitted-order-context[\s\S]*?<\/div>/)?.[0] || ''
assert.match(submittedOrderContext, /报工订单/)
assert.match(submittedOrderContext, /reviewEvent\?\.workOrderCode/)
assert.match(submittedOrderContext, /work-order-id="reviewEvent\.workOrderId"/)
assert.match(submittedOrderContext, /本次报工数量/)
assert.doesNotMatch(submittedOrderContext, /<el-select|el-input-number|activeOrderOptions/)

assert.match(api, /export interface TeamLeaderProductionReportApproveReqVO[\s\S]*eventId:\s*number/)
assert.doesNotMatch(
  api.match(/export interface TeamLeaderProductionReportApproveReqVO\s*\{[\s\S]*?\n\}/)?.[0] || '',
  /activeOrderId|allocations|allocationMode/
)
assert.doesNotMatch(page, /data-team-leader-allocation-table|allocatableActiveOrderOptions/)

console.log('PASS: production approval displays its submitted order without an order picker')
