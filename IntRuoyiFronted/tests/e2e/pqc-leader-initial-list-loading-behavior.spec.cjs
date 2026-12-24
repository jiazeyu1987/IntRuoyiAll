const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { ref, computed, watch, nextTick } = require('vue')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8').replace(/\r\n/g, '\n')
const mounted = source.slice(source.indexOf('onMounted(() => {'), source.indexOf('\nconst listColumnFilterDefinitions0'))
const watcher = source.slice(source.indexOf('let submissionDetailReadGeneration'),
  source.indexOf('\nwatch(activeProductionModuleTab, async (tab) => {'))
const management = source.slice(source.indexOf('const pqcDetailFromManagement ='),
  source.indexOf('const showLegacyDailyCloseDashboardModule ='))
const navigation = source.slice(source.indexOf('const loadSubmissionDetail ='),
  source.indexOf('const leaderReviewGuard ='))
let personnelReads = 0
let submissionReads = 0
let resets = 0
const requests = []
const context = {
  ref, computed, watch,
  props: { leaderType: 'PQC' }, route: { query: {} },
  isProductionLeader: { value: false }, showPqcModuleTabs: { value: true },
  activePqcModuleTab: ref('management'), activeLeaderTab: { value: 'PQC' },
  showProductionReportHistoryModule: ref(false), showPqcFormHistoryModule: ref(false),
  detail: ref(), detailLoading: ref(false), detailVisible: ref(false), pqcDetailQuery: {},
  requirePositiveNumber: Number, rememberLeaderTab: () => {},
  getTeamLeaderSubmissionDetail: id => new Promise(resolve => requests.push({ id, resolve })),
  resetBatchApproval: () => { resets++ },
  queryParams: { pageNo: 3 },
  isPqcFormHistoryTab: { value: false }, isProductionReportHistoryTab: { value: false },
  showProductionReportModule: { value: false },
  resolveCurrentLeaderType: () => context.activeLeaderTab.value,
  normalizePositiveNumber: (value) => Number(value) > 0 ? Number(value) : undefined,
  refreshPqcPersonnel: async () => { personnelReads++ },
  getSubmissionList: async () => { submissionReads++ },
  clearInitialSubmissionVisibleDefaultFilter: () => {},
  onMounted: (callback) => callback()
}
vm.createContext(context)
const run = (code) => vm.runInContext(ts.transpileModule(code, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)

async function main() {
  const builder = source.match(/const buildSubmissionParams = [\s\S]*?\n}\n/)[0]
  run(builder + '\nglobalThis.build = buildSubmissionParams')
  for (const savedStatus of [undefined, 'PENDING', 'APPROVED', 'REJECTED']) {
    context.queryParams.submissionReviewStatus = savedStatus
    context.isPqcFormHistoryTab.value = false
    assert.equal(context.build().submissionReviewStatus, 'PENDING')
    assert.equal(context.build().pqcFormView, 'CURRENT')
    context.isPqcFormHistoryTab.value = true
    assert.equal(context.build().submissionReviewStatus, 'APPROVED')
    assert.equal(context.build().pqcFormView, 'HISTORY')
  }
  for (const tab of ['management', 'history']) {
    personnelReads = submissionReads = 0
    context.activePqcModuleTab.value = tab
    run(mounted)
    assert.equal(personnelReads, 0, `${tab} first load must not request hidden personnel`)
    assert.equal(submissionReads, 1, `${tab} first load must request its list once`)
  }
  personnelReads = submissionReads = 0
  context.activePqcModuleTab.value = 'personnel'
  run(mounted)
  assert.equal(personnelReads, 1)
  assert.equal(submissionReads, 0)
  context.activePqcModuleTab.value = 'management'
  run(management + watcher + navigation)
  const changeTab = async tab => {
    context.activePqcModuleTab.value = tab
    await nextTick()
  }
  await changeTab('personnel')
  assert.equal(personnelReads, 2, 'Reopening personnel refreshes current data')
  await changeTab('management')
  assert.equal(context.queryParams.pageNo, 1)
  assert.match(source, /v-if="showPqcManagementModule"\s+v-show="!showPqcDetailModule"/)
  assert.match(source, /@click="backToPqcManagement"/)
  Object.assign(context.queryParams, { pageNo: 4, pageSize: 100, workOrderCode: 'WO-1' })
  const before = { ...context.queryParams }
  const originalResets = resets
  for (let id = 1; id <= 100; id++) {
    await run('openDetail({ id: ' + id + ', groupedEventIds: [1, 2] })')
    assert.equal(context.activePqcModuleTab.value, 'detail')
    assert.equal(run('showPqcManagementModule.value'), true, 'Keep the existing table mounted')
    run('backToPqcManagement()')
    await nextTick()
    assert.equal(context.activePqcModuleTab.value, 'management')
  }
  assert.equal(submissionReads, 1, '100 detail returns must not request the list again')
  assert.deepEqual(context.queryParams, before)
  assert.equal(resets, originalResets, 'Keep the inspection range and batch selection')

  const first = run('openDetail({ id: 101 })')
  await nextTick()
  run('backToPqcManagement()')
  await nextTick()
  const second = run('openDetail({ id: 102 })')
  await nextTick()
  requests[0].resolve({ id: 101 })
  await first
  assert.equal(context.detail.value, undefined)
  assert.equal(context.detailLoading.value, true)
  requests[1].resolve({ id: 102 })
  await second
  assert.equal(context.detail.value.id, 102)
  await changeTab('management')
  assert.equal(submissionReads, 1, 'Clicking the management tab also resumes the list')
  await changeTab('history')
  assert.equal(context.queryParams.submissionReviewStatus, 'APPROVED')
  assert.equal(submissionReads, 2)
  await changeTab('detail')
  assert.equal(run('showPqcManagementModule.value'), false)
  run('backToPqcManagement()')
  await nextTick()
  assert.equal(submissionReads, 3, 'History rows cannot be reused as management rows')
  assert.equal(context.queryParams.submissionReviewStatus, undefined)
  assert.equal(personnelReads, 2, 'List switching must not read personnel')
  context.showPqcModuleTabs.value = false
  personnelReads = submissionReads = 0
  run(mounted)
  assert.equal(personnelReads, 1, 'Combined workbench still loads visible personnel')
  assert.equal(submissionReads, 1)
  console.log('PASS PQC list initial loading, personnel refresh and tab switching')
}
main().catch((error) => { console.error(error); process.exitCode = 1 })
