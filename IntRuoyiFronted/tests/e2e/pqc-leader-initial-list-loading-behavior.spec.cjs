const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8').replace(/\r\n/g, '\n')
const mounted = source.slice(source.indexOf('onMounted(() => {'), source.indexOf('\nconst listColumnFilterDefinitions0'))
const watcher = source.slice(source.indexOf('watch(activePqcModuleTab, async (tab) => {'),
  source.indexOf('\nwatch(activeProductionModuleTab, async (tab) => {'))
let personnelReads = 0
let submissionReads = 0
let tabChanged
const context = {
  props: { leaderType: 'PQC' }, route: { query: {} },
  isProductionLeader: { value: false }, showPqcModuleTabs: { value: true },
  activePqcModuleTab: { value: 'management' }, activeLeaderTab: { value: 'PQC' },
  queryParams: { pageNo: 3 },
  isPqcFormHistoryTab: { value: false }, isProductionReportHistoryTab: { value: false },
  showProductionReportModule: { value: false },
  resolveCurrentLeaderType: () => context.activeLeaderTab.value,
  normalizePositiveNumber: (value) => Number(value) > 0 ? Number(value) : undefined,
  refreshPqcPersonnel: async () => { personnelReads++ },
  getSubmissionList: async () => { submissionReads++ },
  clearInitialSubmissionVisibleDefaultFilter: () => {},
  onMounted: (callback) => callback(),
  watch: (_ref, callback) => { tabChanged = callback }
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
  run(watcher)
  await tabChanged('personnel')
  assert.equal(personnelReads, 2, 'Reopening personnel refreshes current data')
  await tabChanged('management')
  assert.equal(context.queryParams.pageNo, 1)
  await tabChanged('history')
  assert.equal(context.queryParams.submissionReviewStatus, 'APPROVED')
  assert.equal(submissionReads, 2)
  assert.equal(personnelReads, 2, 'List switching must not read personnel')
  context.showPqcModuleTabs.value = false
  personnelReads = submissionReads = 0
  run(mounted)
  assert.equal(personnelReads, 1, 'Combined workbench still loads visible personnel')
  assert.equal(submissionReads, 1)
  console.log('PASS PQC list initial loading, personnel refresh and tab switching')
}
main().catch((error) => { console.error(error); process.exitCode = 1 })
