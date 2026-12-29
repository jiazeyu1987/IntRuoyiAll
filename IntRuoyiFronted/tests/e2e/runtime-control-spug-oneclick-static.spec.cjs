const fs = require('fs')
const path = require('path')

const repoRoot = path.resolve(__dirname, '../..')
const api = fs.readFileSync(path.join(repoRoot, 'src/api/infra/runtimeControl/index.ts'), 'utf8')
const page = fs.readFileSync(path.join(repoRoot, 'src/views/infra/runtime-control/index.vue'), 'utf8')
const spugPanelStart = page.indexOf('Spug 并行发布')
const spugPanelEnd = page.indexOf('</section>', spugPanelStart)
if (spugPanelStart < 0 || spugPanelEnd < 0) throw new Error('Spug release panel not found')
const spugPanel = page.slice(spugPanelStart, spugPanelEnd)

function assertContains(source, expected, label) {
  if (!source.includes(expected)) throw new Error(`missing ${label}: ${expected}`)
}

function assertNotContains(source, forbidden, label) {
  if (source.includes(forbidden)) throw new Error(`forbidden ${label}: ${forbidden}`)
}

assertContains(api, 'RuntimeControlSpugTestReleaseWorkflowVO', 'typed Spug workflow response')
assertContains(api, "url: '/infra/runtime-control/spug-test-releases'", 'durable workflow API')
assertContains(api, 'createRuntimeControlSpugTestRelease', 'single start request')
assertContains(api, 'getRuntimeControlSpugTestReleases', 'read-only workflow refresh')
assertContains(api, 'getRuntimeControlSpugTestRelease', 'read-only workflow detail')
assertContains(api, '/infra/runtime-control/spug-test-releases/capability', 'read-only capability check')
assertContains(api, 'approvedApplicationCommit?: string', 'approved source commit in creation context')

assertContains(page, '同步代码并发布测试服', 'one-click source sync and test release button')
assertContains(page, '测试服将在构建和准备期间停写', 'visible test maintenance impact')
assertContains(page, 'createSpugTestRelease', 'one-click workflow handler')
assertContains(page, '本次将同步的已批准源码提交', 'pre-submit source commit display')
assertContains(page, '同步已批准源码提交 ${sourceCommit}', 'commit-bound confirmation prompt')
assertContains(page, 'isApprovedCommit(sourceCommit)', 'full commit validation before submit')
assertContains(page, 'expectedSourceCommit: sourceCommit', 'POST binds the confirmed source commit')
assertContains(page, 'spugTestReleases', 'persistent workflow list')
assertContains(page, 'buildRequestId', 'build request visibility')
assertContains(page, 'publishRequestId', 'publish request visibility')
assertContains(page, 'workflowBusy', 'duplicate click guard')
assertContains(page, 'infra:runtime-control:operate', 'existing operation permission')
assertContains(page, '!spugCapability?.available', 'capability fail-closed button state')
assertContains(page, 'synchronize-approved-source', 'approved source synchronization progress')
assertNotContains(page, 'expectedExternalPackageSha256', 'server-owned digest parameter')
assertNotContains(page, 'serviceKey', 'service credential')
assertNotContains(spugPanel, 'promote-backup', 'backup action on one-click panel')

console.log('PASS: Spug one-click test release page contract')
