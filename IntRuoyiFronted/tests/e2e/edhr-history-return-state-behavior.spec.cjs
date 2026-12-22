const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const ts = require('typescript')
const root = path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch')
const history = fs.readFileSync(path.join(root, 'BatchRecordHistoryPage.vue'), 'utf8')
const detail = fs.readFileSync(path.join(root, 'BatchExecutionActiveOrderDetailPage.vue'), 'utf8')
const run = (source, context) => vm.runInNewContext(ts.transpile(source, { target: ts.ScriptTarget.ES2022 }), context)
const plain = value => JSON.parse(JSON.stringify(value))
;(async () => {
  const state = { pageNo: 4, pageSize: 50, workOrderCode: 'WO-001', productName: '产品', batchCode: '', releaseApprovedTime: ['2026-12-01', '2026-12-10'], joinedDateRange: ['2026-11-28', '2026-12-02'] }
  const calls = []
  const context = {
    queryParams: state,
    route: { query: {} },
    router: { replace: async value => calls.push(['replace', value]), push: async value => calls.push(['push', value]) },
    ElMessage: { error: message => { throw Error(message) } }
  }
  run(history.slice(history.indexOf('const openActiveOrderDetail ='), history.indexOf('const openReverseTrace =')) + '\nglobalThis.openDetail = openActiveOrderDetail', context)
  await context.openDetail({ batchExecutionId: 7 })
  assert.deepEqual(JSON.parse(calls[0][1].query.historyListState), state)
  assert.equal(calls[1][1].query.historyListState, calls[0][1].query.historyListState)
  const backCalls = []
  const back = {
    route: { query: plain(calls[1][1].query) },
    resolveReturnPath: () => '/mes/pro/feedback/edhr-batch-history',
    reverseTraceHistoryPath: '/mes/pro/feedback/edhr-batch-history',
    router: { push: async value => backCalls.push(value) }
  }
  run(detail.slice(detail.indexOf('const goBack ='), detail.indexOf('\nwatch(', detail.indexOf('const goBack ='))) + '\nglobalThis.goBack = goBack', back)
  await back.goBack()
  let mounted
  let filterState
  let loaded = 0
  const restored = Object.fromEntries(Object.keys(state).map(key => [key, key === 'pageNo' ? 1 : key === 'pageSize' ? 20 : '']))
  const restore = {
    route: { query: plain(backCalls[0].query) }, queryParams: restored,
    readReverseTraceState: () => undefined,
    filterDefinitions: [{ key: 'workOrderCode', operators: ['contains'] }, { key: 'productName', operators: ['contains'] }, { key: 'releaseApprovedTime', operators: ['between'] }, { key: 'joinedDateRange', operators: ['between'] }],
    quickFilter: { updateState: value => { filterState = value } },
    loadError: { value: '' }, historyMounted: false,
    onMounted: callback => { mounted = callback }, getBatchList: () => { loaded++ }
  }
  run(history.slice(history.indexOf('const restoreHistoryFilterState ='), history.indexOf('const updateQuickFilterState =')) + history.slice(history.indexOf('onMounted(() => {'), history.indexOf('</script>')), restore)
  mounted()
  assert.deepEqual(plain(restored), state)
  assert.equal(loaded, 1)
  assert.equal(filterState.appliedConditions.find(item => item.key === 'workOrderCode').value, 'WO-001')
  const joined = filterState.appliedConditions.find(item => item.key === 'joinedDateRange')
  assert.deepEqual([joined.value, joined.valueEnd], state.joinedDateRange)
  assert.deepEqual(plain(filterState.conditions), plain(filterState.appliedConditions))
  restore.route.query.historyListState = '{broken'
  mounted()
  assert.equal(loaded, 1)
  assert.ok(restore.loadError.value)
  console.log('edhr-history-return-state-behavior: PASS')
})().catch(error => { console.error(error); process.exitCode = 1 })
