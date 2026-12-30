const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const root = path.resolve(__dirname, '../..')
function load(relative) {
  const filename = path.join(root, relative)
  const source = ts.transpileModule(fs.readFileSync(filename, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const mod = { exports: {} }
  new Function('require', 'module', 'exports', source)(name => {
    assert.equal(name, '@/utils/exactIntegerJson')
    return load('src/utils/exactIntegerJson.ts')
  }, mod, mod.exports)
  return mod.exports
}
const { buildPqcReviewItems, isPqcReviewComplete, pqcReviewContextKey, formatPqcReviewStandard } = load('src/views/mes/pro/processpool/components/pqcInspectionReview.ts')
const expected = id => ({ eventId: id, payloadHash: `hash-${id}`, revisionId: id, reviewId: id, reviewRound: 1 })
const item = (overrides = {}) => ({ itemCode: 'I1', itemName: '直径', standardText: '外径要求', standardLowerLimit: 0, standardUpperLimit: 2, standardPrecision: 2, standardUnit: 'mm', inspectionMethod: '测量', resultType: 'DECIMAL', sampleValues: ['0.00', '1.20'], selectedEquipmentCode: 'G01', selectedEquipmentName: '卡尺', selectedEquipmentNumber: '001', judgement: 'SUCCESS', ...overrides })
const submission = (id, changes = {}, itemChanges = {}, config = {}) => ({ id, qaProcessId: 10, qaProcessName: '工序A', inspectionType: 'FIRST', roundNo: 1,
  originalPayloadJson: JSON.stringify({ businessDate: '2026-01-01', scrapQuantity: 3, pqcItemDetails: [item(itemChanges)], selectedProcess: { inspectionItems: [{ itemCode: 'I1', inspectionTool: '游标卡尺', samplingPlanText: '全检', ...config }] } }), ...changes })
const detail = submissions => ({ expectedReviews: submissions.map(row => expected(row.id)), pqcProcessSubmissions: submissions })
test('same formal item merges across rounds while retaining every sample, equipment and per-inspection loss', () => {
  const value = detail([submission(1), submission(2, { inspectionType: 'PATROL', roundNo: 2 })])
  value.scrapQuantity = 999
  const result = buildPqcReviewItems(value)
  assert.equal(result.error, undefined)
  assert.equal(result.rows.length, 2)
  assert.equal(result.rows[0].groupKey, result.rows[1].groupKey)
  assert.deepEqual(result.rows.map(row => row.sampleValues), [['0.00', '1.20'], ['0.00', '1.20']])
  assert.deepEqual(result.rows.map(row => row.lossQuantity), [3, 3])
  assert.equal(result.rows[0].selectedEquipmentNumber, '001')
  assert.equal(result.rows[0].standardPrecision, 2)
  assert.equal(result.rows[0].businessDate, '2026-01-01')
  assert.equal(formatPqcReviewStandard(result.rows[0]), '外径要求；0 ~ 2mm')
})
test('different process, standard, method, precision, tool or sampling plan remains separate', () => {
  for (const other of [submission(2, { qaProcessId: 11, qaProcessName: '工序B' }), submission(2, {}, { standardUpperLimit: 3 }), submission(2, {}, { inspectionMethod: '目视' }), submission(2, {}, { standardPrecision: 3 }), submission(2, {}, {}, { inspectionTool: '千分尺' }), submission(2, {}, {}, { samplingPlanText: '抽检' })]) {
    const result = buildPqcReviewItems(detail([submission(1), other]))
    assert.equal(result.error, undefined)
    assert.notEqual(result.rows[0].groupKey, result.rows[1].groupKey)
  }
})
test('every expected group member needs every item checked, reference items never expand signature scope', () => {
  const value = detail([submission(1), submission(2), submission(3)])
  value.expectedReviews = [expected(1), expected(2)]
  const { rows } = buildPqcReviewItems(value)
  const checked = rows.filter(row => row.inSignature).map(row => row.key)
  assert.equal(rows[2].inSignature, false)
  assert.equal(isPqcReviewComplete(rows, checked, ['1', '2']), true)
  assert.equal(isPqcReviewComplete(rows, checked.slice(1), ['1', '2']), false)
  assert.equal(isPqcReviewComplete(rows, checked, ['1', '2', '4']), false)
  assert.equal(isPqcReviewComplete(rows, checked, []), false)
})
test('missing member, malformed snapshot and blank sample surface errors and cannot be reviewed', () => {
  const missing = detail([submission(1)])
  missing.expectedReviews.push(expected(2))
  for (const value of [missing, detail([submission(1, { originalPayloadJson: '{}' })]), detail([submission(1, { originalPayloadJson: '{broken' })]), detail([submission(1, {}, { sampleValues: [''] })]), detail([submission(1, { qaProcessId: undefined })])]) {
    const result = buildPqcReviewItems(value)
    assert.ok(result.error)
    assert.deepEqual(result.rows, [])
    assert.equal(isPqcReviewComplete(result.rows, [], ['1']), false)
  }
})
test('signature fingerprint tolerates ordering and invalidates any changed formal review context', () => {
  const values = [expected(1), expected(2)]
  assert.equal(pqcReviewContextKey(values), pqcReviewContextKey([...values].reverse()))
  for (const field of ['payloadHash', 'revisionId', 'reviewId', 'reviewRound']) {
    const changed = structuredClone(values)
    changed[0][field] = 'changed'
    assert.notEqual(pqcReviewContextKey(values), pqcReviewContextKey(changed))
  }
})
test('both leader and inspector use shared full sample display and signature requires complete reviews', () => {
  const read = relative => fs.readFileSync(path.join(root, relative), 'utf8')
  const leader = read('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
  const batch = read('src/views/mes/pro/processpool/components/BatchSubmissionApprovalDialog.vue')
  assert.match(read('src/views/mes/pro/processpool/components/PqcInspectionReviewTable.vue'), /<FrontlinePqcSampleResults/)
  assert.match(read('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), /<FrontlinePqcSampleResults/)
  assert.match(leader, /activeLeaderTab.value === 'PQC' && reviewBlocked.value/)
  assert.match(batch, /!allPqcReviewed.value/)
  assert.match(batch, /String\(row.activeOrderId\) !== String\(detail.activeOrderId\)/)
  assert.match(batch, /String\(row.workOrderId\) !== String\(detail.workOrderId\)/)
  assert.match(batch, /<PqcReviewOrderContext/)
  assert.match(batch, /<PqcReviewProductionOverview/)
})


test('selecting another order clears the old list, details and batch state before awaiting the request', async () => {
  const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8').replace(/\r\n/g, '\n')
  const method = source.match(/const selectPqcReviewOrder = async[\s\S]*?\n}\n/)[0]
  let resolve
  const pending = new Promise(done => { resolve = done })
  const ref = value => ({ value })
  const state = {
    requirePositiveNumber: value => value,
    submissionReadGeneration: 1, submissionDetailReadGeneration: 1,
    submissionList: ref([{ id: 1 }]), submissionTotal: ref(1),
    clearApprovalSelection() { state.selection = [] },
    resetBatchApproval() { state.batchApprovalVisible.value = false; state.range = 'ALL' },
    batchApprovalVisible: ref(true), selection: [1], range: 'OLD',
    pqcDetailFullyReviewed: ref(true), reviewEvent: ref({ id: 1 }),
    selectedPqcReviewOrder: ref({ activeOrderId: 1, workOrderId: 2 }),
    pqcReviewOrderDialogVisible: ref(true), detail: ref({ id: 1 }), detailLoading: ref(true), reviewVisible: ref(true),
    queryParams: { pageNo: 4, submitDate: '2026-12-29', listFilters: 'old' },
    clearSubmissionFilterParams() {}, clearSubmissionVisibleFilterState() {}, refreshSubmissionList: () => pending
  }
  const code = ts.transpileModule(method + '\nreturn selectPqcReviewOrder', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const select = new Function(...Object.keys(state), code)(...Object.values(state))
  const changing = select({ activeOrderId: 3, workOrderId: 4 })
  assert.deepEqual(state.submissionList.value, [])
  assert.equal(state.submissionTotal.value, 0)
  assert.deepEqual(state.selection, [])
  assert.equal(state.range, 'ALL')
  assert.equal(state.batchApprovalVisible.value, false)
  assert.equal(state.pqcDetailFullyReviewed.value, false)
  assert.equal(state.reviewEvent.value, undefined)
  assert.equal(state.detail.value, undefined)
  assert.equal(state.reviewVisible.value, false)
  assert.equal(state.queryParams.submitDate, undefined)
  assert.equal(state.queryParams.listFilters, undefined)
  assert.deepEqual(state.selectedPqcReviewOrder.value, { activeOrderId: 3, workOrderId: 4 })
  resolve()
  await changing
})
