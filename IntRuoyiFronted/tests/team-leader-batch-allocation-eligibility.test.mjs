import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const extract = (start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)))
const harness = () => {
  const context = {
    isProductionLeader: { value: true },
    isProductionReportHistoryTab: { value: false },
    route: { query: {} },
    canReviewSubmission: row => row.pqcReviewable === true
  }
  runInNewContext(ts.transpileModule(
    extract('const canAllocateSubmission =', 'const batchApprovalVisible =') +
    extract('const canBatchApproveSubmission =', 'const refreshBatchApprovedSubmissions =') +
    '\nglobalThis.canSelect = canBatchApproveSubmission; globalThis.hasAllocation = hasApprovableProductionAllocation',
    { compilerOptions: { target: ts.ScriptTarget.ES2020 } }
  ).outputText, context)
  return context
}

test('a corrected report without CURRENT allocations cannot block a batch of allocated reports', () => {
  const h = harness()
  const corrected = { id: 327854, submissionReviewStatus: 'PENDING', outputQuantity: 10, reportAllocations: [] }
  const allocated = { id: 327906, submissionReviewStatus: 'PENDING', reportAllocations: [{ editable: true, allocatedQuantity: 888 }] }
  assert.equal(h.canSelect(corrected), false)
  assert.equal(h.canSelect(allocated), true)
  assert.deepEqual([allocated, corrected].filter(h.canSelect).map(row => row.id), [327906])
})

test('missing, zero and locked allocations do not qualify, while existing lifecycle restrictions remain', () => {
  const h = harness()
  for (const reportAllocations of [undefined, [], [{ editable: true, allocatedQuantity: 0 }], [{ editable: false, allocatedQuantity: 10 }]]) {
    assert.equal(h.canSelect({ id: 42, reportAllocations }), false)
  }
  for (const state of [{ released: true }, { submissionReviewStatus: 'APPROVED' }, { submissionReviewStatus: 'REJECTED' }]) {
    assert.equal(h.canSelect({ id: 42, ...state, reportAllocations: [{ editable: true, allocatedQuantity: 10 }] }), false)
  }
  const row = { id: 42, reportAllocations: [{ editable: true, allocatedQuantity: 10 }] }
  h.route.query.handoffReadOnly = '1'
  assert.equal(h.canSelect(row), false)
  h.route.query.handoffReadOnly = undefined
  h.isProductionReportHistoryTab.value = true
  assert.equal(h.canSelect(row), false)
})

test('PQC selection still uses its own review conditions without production allocations', () => {
  const h = harness()
  h.isProductionLeader.value = false
  assert.equal(h.canSelect({ pqcReviewable: true }), true)
  assert.equal(h.canSelect({ pqcReviewable: false }), false)
})

test('unallocated pending reports expose the existing allocation workflow instead of an unusable approval', () => {
  assert.match(source, /v-if="canApproveProductionSubmission\(row\) && !hasApprovableProductionAllocation\(row\)"[\s\S]*?v-hasPermi="\['mes:pro-process-pool-team-leader:review'\]"[\s\S]*?@click="openAllocation\(row\)"[\s\S]*?分配/)
  assert.match(source, /v-if="canApproveProductionSubmission\(row\) && hasApprovableProductionAllocation\(row\)"[\s\S]*?@click="openProductionApproval\(row\)"/)
  const batch = readFileSync(new URL('../src/views/mes/pro/processpool/components/BatchSubmissionApprovalDialog.vue', import.meta.url), 'utf8')
  assert.match(batch, /snapshot.version !== context.allocationVersion/)
  assert.match(batch, /snapshot.lines.some\(line => line.editable && Number\(line.allocatedQuantity\) > 0\)/)
})
