const assert = require('assert')
const fs = require('fs')
const path = require('path')

const root = path.resolve(__dirname, '../..')
const page = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const api = fs.readFileSync(path.join(root, 'src/api/mes/pro/processpool/teamLeader.ts'), 'utf8')

assert.match(api, /previewTeamLeaderActiveOrderRebuild/, 'API wrapper must expose rebuild preview')
assert.match(api, /rebuildTeamLeaderActiveOrder/, 'API wrapper must expose confirmed rebuild')
assert.match(api, /\/active-order\/rebuild\/preview/, 'preview endpoint path must be wired')
assert.match(api, /\/active-order\/rebuild/, 'rebuild endpoint path must be wired')

const activeOrderColumns = page.slice(
  page.indexOf('data-user-table-key="mes.pro.processPool.teamLeader.activeOrders"'),
  page.indexOf('title="新增活跃订单"')
)
assert.doesNotMatch(activeOrderColumns, />\s*重建\s*</, 'active order row operation area must not render rebuild button')
assert.doesNotMatch(page, /data-team-leader-rebuild-active-order|@click="handleRebuildActiveOrder\(row\)"/, 'removed rebuild entry must not invoke the row handler')
assert.match(activeOrderColumns, /data-team-leader-active-order-release-apply/, 'complete action must remain available')

// 96e3fb422 removed the conflict drawer and its destructive action. The current
// entry expands read-only formal process quantities instead of rebuilding them.
assert.doesNotMatch(page, /handleRecommendedActiveOrderConflictResolution|data-team-leader-active-order-conflict-(?:drawer|recommended-action)/,
  'the removed recommended rebuild entry must not return')
assert.doesNotMatch(page, /(?:previewTeamLeaderActiveOrderRebuild|rebuildTeamLeaderActiveOrder)\s*\(/,
  'the workbench must not invoke the retained maintenance rebuild API')
assert.match(activeOrderColumns, /<el-table-column type="expand"[\s\S]*?<ActiveOrderProcessProgress :order="row"/,
  'the active-order row must expose its current read-only progress component')
const progress = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/components/ActiveOrderProcessProgress.vue'), 'utf8')
assert.match(progress, /getTeamLeaderActiveOrderDetail\(props.order.id/,
  'progress must read the selected exact order identity from the formal detail API')
assert.match(progress, /process\.submittedQuantity[\s\S]*process\.requiredQuantity/,
  'progress must show formal submitted and required quantities')
assert.doesNotMatch(progress, /rebuild|simulate|request\.(?:post|put|delete)/i,
  'the replacement progress entry must not mutate historical evidence')

console.log('PASS: removed rebuild entry is replaced by read-only formal process progress')
