const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const root = path.resolve(__dirname, '../../..')
const backend = 'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/'
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const page = read('IntRuoyiFronted/src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const service = read(backend + 'service/pro/processpool/team/MesTeamLeaderActiveOrderServiceImpl.java')
const controller = read(backend + 'controller/admin/pro/processpool/team/MesProcessPoolTeamLeaderController.java')
const block = (source, start, end) => {
  const a = source.indexOf(start), b = source.indexOf(end, a + start.length)
  assert.ok(a >= 0 && b > a, `missing business node ${start}`)
  return source.slice(a, b)
}

// The UI action was removed in 96e3fb422; the maintenance API still exists.
// Follow controller -> owner/row lock -> fresh preview -> evidence -> cleanup.
assert.doesNotMatch(page, /handleRecommendedActiveOrderConflictResolution|将删除 \$\{preview.releaseApplicationCount\} 条放行申请历史/)
const endpoint = block(controller, '@PostMapping("/active-order/rebuild")', '@GetMapping("/active-order/version-upgrade/preview")')
assert.match(endpoint, /@PreAuthorize\("@ss.hasPermission\('mes:pro-process-pool-team-leader:maintain'\)/)
assert.match(endpoint, /leaderUserId\(SecurityFrameworkUtils.getLoginUserId\(\)\)/)
assert.match(endpoint, /activeOrderService.rebuildActiveOrder\(/)
const rebuild = block(service, 'public MesTeamLeaderActiveOrderRebuildResult rebuildActiveOrder', 'private MesProcessPoolActiveOrderDO requireActiveOrderForRebuild')
const sequence = ['gxpAuditService.acquireLedgerLock()', 'requireActiveOrderForRebuild(', 'buildRebuildPreview(activeOrder)', 'requireNoReleaseApplication(preview)', 'requireNoRebuildEvidence(preview)', 'cleanupActiveOrderRuntimeHistory(activeOrder, preview)']
let previous = -1
for (const node of sequence) {
  const index = rebuild.indexOf(node)
  assert.ok(index > previous, `${node} must run before cleanup and in the declared order`)
  previous = index
}
const ownership = block(service, 'private MesProcessPoolActiveOrderDO requireActiveOrderForRebuild', 'private void requireNoRebuildEvidence')
assert.match(ownership, /activeOrderMapper.selectByIdForUpdate\(activeOrderId\)/)
assert.match(ownership, /!Objects.equals\(activeOrder.getLeaderUserId\(\), leaderUserId\)/)
assert.match(ownership, /!STATUS_ACTIVE.equals\(activeOrder.getActiveStatus\(\)\)/)
assert.match(ownership, /ensureWorkOrderNotFrozen[\s\S]*requireNoCompletionEvidence/)
assert.match(ownership, /completionReceiptMapper.selectByActiveOrderIdForUpdate[\s\S]*completionBackfillMapper.selectListByActiveOrderIdForUpdate[\s\S]*throw exception/)
const guards = block(service, 'private void requireNoRebuildEvidence', 'private ActiveOrderRebuildCleanupSummary cleanupActiveOrderRuntimeHistory')
assert.match(guards, /if \(preview.isHasHistoricalRuntimeData\(\)\)[\s\S]*throw exception[\s\S]*PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_EVIDENCE_BLOCKED/)
assert.match(guards, /if \(preview.getReleaseApplicationCount\(\) > 0\)[\s\S]*throw exception\(PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED/)
const cleanup = block(service, 'private ActiveOrderRebuildCleanupSummary cleanupActiveOrderRuntimeHistory', 'private MesTeamLeaderActiveOrderRebuildPreview buildRebuildPreview')
assert.doesNotMatch(cleanup, /releaseApplicationMapper\.delete/,
  'release history is protected by refusal, never deleted by rebuild cleanup')
assert.doesNotMatch(rebuild, /getConfirmDeleteHistoricalRuntimeData/,
  'a caller confirmation must not bypass the evidence guards')
console.log('PASS: retained maintenance rebuild endpoint enforces owner, release and historical evidence locks before cleanup')
