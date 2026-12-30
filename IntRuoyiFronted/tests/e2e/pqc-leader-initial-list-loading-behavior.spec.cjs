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
const historyScope = source.slice(source.indexOf('const pqcDetailSourceTab ='),
  source.indexOf('const activeSubmissionColumnControl ='))
const management = source.slice(source.indexOf('const showPqcFormHistoryModule ='),
  source.indexOf('const showLegacyDailyCloseDashboardModule ='))
const navigation = source.slice(source.indexOf('const loadSubmissionDetail ='),
  source.indexOf('const leaderReviewGuard ='))
let personnelReads = 0
let submissionReads = 0
let resets = 0
const requests = []
const context = {
  ref, computed, watch,
  pqcDetailFullyReviewed: ref(false),
  props: { leaderType: 'PQC' }, route: { query: {} },
  isProductionLeader: { value: false }, showPqcModuleTabs: { value: true },
  activePqcModuleTab: ref('management'), activeLeaderTab: { value: 'PQC' },
  showProductionReportHistoryModule: ref(false), submissionList: ref([]), submissionTotal: ref(0),
  detail: ref(), detailLoading: ref(false), detailVisible: ref(false), pqcDetailQuery: {},
  requirePositiveNumber: Number, rememberLeaderTab: () => {},
  getTeamLeaderPqcProcessDetail: (id, history) => new Promise(resolve => requests.push({ id, history, resolve })),
  resetBatchApproval: () => { resets++ },
  queryParams: { pageNo: 3 },
  isProductionReportHistoryTab: { value: false },
  showProductionReportModule: { value: false },
  resolveCurrentLeaderType: () => context.activeLeaderTab.value,
  normalizePositiveNumber: (value) => Number(value) > 0 ? Number(value) : undefined,
  refreshPqcPersonnel: async () => { personnelReads++ },
  getSubmissionList: async () => { submissionReads++ },
  handleDisplayedSubmissionFailure: assert.fail,
  clearInitialSubmissionVisibleDefaultFilter: () => {},
  onMounted: (callback) => callback()
}
vm.createContext(context)
const run = (code) => vm.runInContext(ts.transpileModule(code, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)

async function main() {
  const builder = source.match(/const buildSubmissionParams = [\s\S]*?\n}\n/)[0]
  run(historyScope + builder + '\nglobalThis.build = buildSubmissionParams')
  for (const savedStatus of [undefined, 'PENDING', 'APPROVED', 'REJECTED']) {
    context.queryParams.submissionReviewStatus = savedStatus
    context.activePqcModuleTab.value = 'management'
    assert.equal(context.build().submissionReviewStatus, 'PENDING')
    assert.equal(context.build().pqcFormView, 'CURRENT')
    context.activePqcModuleTab.value = 'history'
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
  const orderFilter = JSON.stringify([{ key: 'workOrderCode', operator: 'contains', value: 'WO-1' }])
  Object.assign(context.queryParams, { pageNo: 4, pageSize: 100, listFilters: orderFilter })
  const before = { ...context.queryParams }
  const originalResets = resets
  for (let id = 1; id <= 100; id++) {
    const row = { id, activeOrderId: id + 100, workOrderId: id + 200, groupedEventIds: [1, 2] }
    const opening = run('openDetail')(row)
    const request = requests.shift()
    assert.equal(request.id, id, 'Grouped submissions also load the complete process from the server')
    assert.equal(request.history, false)
    request.resolve({ ...row })
    await opening
    assert.equal(context.detail.value.workOrderId, row.workOrderId)
    assert.equal(context.activePqcModuleTab.value, 'detail')
    assert.equal(run('showPqcManagementModule.value'), true, 'Keep the existing table mounted')
    run('backToPqcManagement()')
    await nextTick()
    assert.equal(context.activePqcModuleTab.value, 'management')
  }
  assert.equal(submissionReads, 1, '100 detail returns must not request the list again')
  assert.deepEqual(context.queryParams, before)
  assert.equal(resets, originalResets, 'Keep the inspection range and batch selection')

  const firstRow = { id: 101, activeOrderId: 1, workOrderId: 2 }
  const secondRow = { id: 102, activeOrderId: 3, workOrderId: 4 }
  const first = run('openDetail')(firstRow)
  await nextTick()
  run('backToPqcManagement()')
  await nextTick()
  const second = run('openDetail')(secondRow)
  await nextTick()
  requests[0].resolve(firstRow)
  await first
  assert.equal(context.detail.value, undefined)
  assert.equal(context.detailLoading.value, true)
  requests[1].resolve(secondRow)
  await second
  assert.equal(context.detail.value.id, 102)
  await changeTab('management')
  assert.equal(submissionReads, 1, 'Clicking the management tab also resumes the list')
  await changeTab('history')
  assert.equal(context.queryParams.submissionReviewStatus, 'APPROVED')
  assert.equal(submissionReads, 2)
  assert.equal(context.build().listFilters, undefined, 'History must not inherit management filters')
  Object.assign(context.queryParams, { pageNo: 2, listFilters: orderFilter })
  context.submissionList.value = [{ id: 103 }]
  context.submissionTotal.value = 62
  const historical = run('openDetail({ id: 103 })')
  assert.equal(requests[2].history, true, 'Read history scope before switching tabs')
  requests[2].resolve({ id: 103 })
  await historical
  assert.equal(run('showPqcManagementModule.value'), true, 'Keep the history filter mounted')
  assert.equal(context.build().pqcFormView, 'HISTORY')
  await changeTab('history')
  assert.equal(submissionReads, 2)
  assert.equal(context.build().listFilters, orderFilter)
  assert.equal(context.build().pageNo, 2)
  assert.equal(context.submissionTotal.value, 62)
  const reopen = run('openDetail({ id: 103 })')
  requests[3].resolve({ id: 103 })
  await reopen
  run('backToPqcManagement()')
  await nextTick()
  assert.equal(submissionReads, 3, 'History rows cannot be reused as management rows')
  assert.equal(context.build().listFilters, undefined, 'No invisible history filter on return')
  assert.equal(context.build().pageNo, 1)
  assert.equal(context.build().pqcFormView, 'CURRENT')
  assert.equal(context.submissionList.value.length, 0)
  assert.equal(context.submissionTotal.value, 0)
  assert.equal(context.queryParams.submissionReviewStatus, undefined)
  assert.equal(context.detail.value, undefined, 'Leaving historical detail clears its snapshot')
  assert.equal(context.pqcDetailFullyReviewed.value, false, 'Leaving detail clears all review checks')
  await changeTab('detail')
  assert.equal(context.detail.value, undefined, 'Opening a blank detail tab cannot revive historical data under management scope')
  await changeTab('management')
  assert.equal(personnelReads, 2, 'List switching must not read personnel')
  context.showPqcModuleTabs.value = false
  personnelReads = submissionReads = 0
  run(mounted)
  assert.equal(personnelReads, 1, 'Combined workbench still loads visible personnel')
  assert.equal(submissionReads, 1)
  console.log('PASS PQC list initial loading, personnel refresh and tab switching')
}
main().catch((error) => { console.error(error); process.exitCode = 1 })
