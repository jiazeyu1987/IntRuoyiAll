import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const extract = name => {
  const start = source.indexOf('const ' + name + ' =')
  assert.notEqual(start, -1, 'Missing declaration: ' + name)
  const end = source.indexOf('\nconst ', start)
  assert.notEqual(end, -1, 'Missing declaration boundary: ' + name)
  return source.slice(start, end)
}
const harness = () => {
  const context = {
    isProductionLeader: { value: true },
    isProductionReportHistoryTab: { value: false },
    handoffReadOnly: { value: false },
    checkPermi: () => true,
    currentUser: { getUser: { id: 20 } },
    route: { query: {} },
    isPqcFormHistoryTab: { value: false },
    ALL_PQC_RANGES: 0,
    pqcApprovalRange: { value: 0 },
    reviewEvent: { value: undefined },
    reviewDialogMode: { value: 'APPROVAL' },
    structuredClone,
    toRaw: value => value
  }
  const internal = readFileSync(new URL('../src/views/mes/pro/processpool/components/internalReview.ts', import.meta.url), 'utf8')
  const module = { exports: {} }
  runInNewContext(ts.transpileModule(internal, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 }
  }).outputText, module)
  context.internalReviewProblem = module.exports.internalReviewProblem
  runInNewContext(ts.transpileModule(
    [
      'isProductionReportOpen', 'canManageProductionReport', 'canApproveProductionSubmission',
      'canReviewSubmission', 'canOpenPqcSubmissionNonconformanceReview', 'isSubmissionHead', 'approvalRangeKey', 'inApprovalRange',
      'isSubmissionOrderFrozen', 'canWithdrawProductionApproval', 'canBatchApproveSubmission', 'requireProductionDisplayedReview'
    ].map(extract).join('\n') +
    '\nglobalThis.canSelect = canBatchApproveSubmission; globalThis.displayedReview = requireProductionDisplayedReview',
    { compilerOptions: { target: ts.ScriptTarget.ES2020 } }
  ).outputText, context)
  return context
}

const pending = { id: 42, productionReportLocked: false, submissionReviewStatus: 'PENDING' }

test('open pending reports can be selected with or without manual allocations', () => {
  const h = harness()
  const corrected = { ...pending, id: 327854, reportAllocations: [] }
  const allocated = { ...pending, id: 327906, reportAllocations: [{ allocatedQuantity: 888 }] }
  assert.deepEqual([pending, allocated, corrected].filter(h.canSelect), [pending, allocated, corrected])
})

test('only explicitly unlocked and unprocessed production reports qualify in a writable view', () => {
  const h = harness()
  for (const state of [
    { id: undefined }, { productionReportLocked: true }, { productionReportLocked: undefined },
    { released: true }, { reportAllocations: [{ released: false }, { released: true }] },
    { submissionReviewStatus: 'APPROVED' }, { submissionReviewStatus: 'REJECTED' }
  ]) {
    assert.equal(h.canSelect({ ...pending, ...state }), false)
  }
  h.route.query.handoffReadOnly = '1'
  assert.equal(h.canSelect(pending), false)
  h.route.query.handoffReadOnly = undefined
  h.isProductionReportHistoryTab.value = true
  assert.equal(h.canSelect(pending), false)
  const own = { ...pending, submissionReviewStatus: 'APPROVED', submissionReviewLeaderUserId: 20 }
  assert.equal(h.canSelect(own), true)
  assert.equal(h.canSelect({ ...own, submissionReviewLeaderUserId: 21 }), false)
  assert.equal(h.canSelect({ ...own, temporaryFrozen: true }), false)
})

test('PQC selection still uses its own review conditions without production allocations', () => {
  const h = harness()
  h.isProductionLeader.value = false
  const row = { id: 42, activeOrderId: 1, batchRangeName: '前段' }
  assert.equal(h.canSelect(row), true)
  assert.equal(h.canSelect({ ...row, pqcLine: { submissionSpan: 0 } }), false)
  assert.equal(h.canSelect({ ...row, processInspectionAggregationStatus: 'AGGREGATED' }), false)
  const frozen = { ...row, nonconformanceReviewPending: true }
  assert.equal(h.canSelect(frozen), false)
  assert.equal(runInNewContext('canReviewSubmission({ id: 42, nonconformanceReviewPending: true })', h), false)
  assert.equal(runInNewContext('canOpenPqcSubmissionNonconformanceReview({ id: 42, activeOrderId: 1, nonconformanceReviewPending: true })', h), false)
  assert.equal(runInNewContext('canOpenPqcSubmissionNonconformanceReview({ id: 42, activeOrderId: 1, nonconformanceReviewPending: false })', h), true)
  h.pqcApprovalRange.value = JSON.stringify([1, '前段'])
  assert.equal(h.canSelect(row), true)
  assert.equal(h.canSelect({ ...row, activeOrderId: 2 }), false)
  assert.equal(h.canSelect({ ...row, batchRangeName: '后段' }), false)
})

test('production approval requires a unique displayed review matching the event and carrying a version', () => {
  assert.match(source, /v-if="canApproveProductionSubmission\(row\)"\s+v-hasPermi="\['mes:pro-process-pool-team-leader:review'\]"[^>]*@click="openProductionApproval\(row\)"/)
  assert.match(extract('openProductionApproval'), /requireProductionDisplayedReview\(\)\s+reviewVisible.value = true/)
  const h = harness()
  const review = {
    eventId: pending.id, payloadHash: 'hash', revisionId: 1, reviewId: 2,
    reviewRound: 1, reviewStatus: 'PENDING', allocationVersion: 3
  }
  h.reviewEvent.value = { ...pending, expectedReviews: [review] }
  assert.deepEqual(h.displayedReview(), review)
  h.reviewEvent.value = { ...pending, expectedReviews: [{ ...review, internalReviewHash: 'signed' }] }
  assert.throws(h.displayedReview, /内部工序复核信息不完整/)
  for (const expectedReviews of [
    [], [review, review], [{ ...review, eventId: 43 }], [{ ...review, allocationVersion: null }]
  ]) {
    h.reviewEvent.value = { ...pending, expectedReviews }
    assert.throws(h.displayedReview, /缺少复核信息，请刷新后重新复核/)
  }
})
