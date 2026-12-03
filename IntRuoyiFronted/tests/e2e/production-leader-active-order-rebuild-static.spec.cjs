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

const handler = page.slice(
  page.indexOf('const handleRecommendedActiveOrderConflictResolution'),
  page.indexOf('const handleRemoveActiveOrder')
)
assert.match(handler, /previewTeamLeaderActiveOrderRebuild/, 'handler must preview before destructive rebuild')
assert.match(handler, /hasHistoricalRuntimeData/, 'handler must branch on historical runtime data')
assert.match(handler, /preview.releaseApplicationCount > 0/, 'release history must block destructive rebuild')
assert.match(handler, /confirmDeleteHistoricalRuntimeData: false/, 'the active conflict action preserves historical evidence')
assert.match(handler, /rebuildTeamLeaderActiveOrder/, 'handler must call confirmed rebuild endpoint')
assert.match(handler, /await loadActiveOrders\(\)/, 'successful rebuild must refresh active order list')

console.log('PASS: production leader active-order rebuild frontend contract is explicit')
