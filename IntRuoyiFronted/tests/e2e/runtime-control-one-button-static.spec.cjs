const fs = require('fs')
const path = require('path')

const repoRoot = path.resolve(__dirname, '../..')

function readUtf8(relativePath) {
  return fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')
}

function assertContains(source, expected, label) {
  if (!source.includes(expected)) {
    throw new Error(`missing ${label}: ${expected}`)
  }
}

function assertNotContains(source, forbidden, label) {
  if (source.includes(forbidden)) {
    throw new Error(`forbidden ${label}: ${forbidden}`)
  }
}

const api = readUtf8('src/api/infra/runtimeControl/index.ts')
const page = readUtf8('src/views/infra/runtime-control/index.vue')

assertContains(api, '/infra/runtime-control/actions/preview', 'action preview API')
assertContains(api, '/infra/runtime-control/actions', 'action execute API')
assertContains(api, '/infra/runtime-control/release-status', 'release status API')
assertContains(api, '/infra/runtime-control/rollback-candidates', 'rollback candidates API')
assertContains(api, '/infra/runtime-control/restore-candidates', 'restore candidates API')

assertContains(page, '@click="createReleaseWorkflow"', 'build-release button action')
assertContains(page, 'await RuntimeControlApi.createRuntimeControlReleaseWorkflow(', 'build workflow')
for (const [state, handler, method, endpoint] of [
  ['READY', 'publishWorkflowToTest', 'publishRuntimeControlReleaseWorkflowToTest', 'publish-test'],
  ['TEST_DEPLOYED', 'acceptWorkflowTest', 'acceptRuntimeControlReleaseWorkflowTest', 'test-acceptance'],
  ['TESTED', 'previewProductionPromotion', 'previewRuntimeControlReleaseWorkflowProduction', 'production-preview']
]) {
  const button = page.match(new RegExp(`<el-button v-if="row.state === '${state}'"[^>]*>`))?.[0] || ''
  assertContains(button, `@click="${handler}(row)"`, `${state} workflow button`)
  assertContains(page, `await RuntimeControlApi.${method}(`, `${state} API call`)
  assertContains(api, '${encodeURIComponent(workflowId)}/' + endpoint, `${state} workflow endpoint`)
}
assertContains(page, '晋级正式服', 'production promotion label')
assertContains(page, "productionDialog.confirmText !== 'PROD'", 'production confirmation guard')
assertContains(page, 'await RuntimeControlApi.authorizeRuntimeControlReleaseWorkflowProduction(', 'production authorization')
assertContains(page, 'await RuntimeControlApi.promoteRuntimeControlReleaseWorkflowProduction(', 'production promote')
assertContains(page, 'prodConfirmText: productionDialog.confirmText', 'workflow confirmation payload')
assertContains(page, 'PROD', 'production confirmation literal')
assertContains(page, 'prodConfirmText', 'production confirmation payload')
assertContains(page, 'releaseTag', 'releaseTag payload')
assertContains(page, 'publishScope', 'publish scope payload')
assertContains(page, 'selectedRecoverySetCandidateId', 'tested recovery set payload')
assertContains(page, 'testConclusion', 'test conclusion payload')

assertNotContains(page, 'build-release publish-test', 'combined rebuild on promote')
assertNotContains(page, '重新构建正式服', 'production promote rebuild copy')

console.log('PASS: runtime-control one-button release static contract is wired')
