import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const code = source.slice(source.indexOf('const canCorrectSubmission ='), source.indexOf('const canAllocateSubmission ='))
test('correction requires API permission and allows unreleased production history and retains readonly/release/return restrictions', () => {
  let allowed = false
  const ctx = {
    checkPermi: permissions => { assert.deepEqual(Array.from(permissions), ['mes:pro-process-pool:event-revision:update']); return allowed },
    route: { query: {} }, isProductionReportHistoryTab: { value: false },
    isPqcFormHistoryTab: { value: false }, isProductionLeader: { value: true },
    requiresOwnProductionReturnCorrection: row => row.ownReturn === true
  }
  runInNewContext(ts.transpileModule(code + '\nglobalThis.canCorrect = canCorrectSubmission', {}).outputText, ctx)
  assert.equal(ctx.canCorrect({ id: 1 }), false)
  allowed = true
  assert.equal(ctx.canCorrect({ id: 1 }), true)
  assert.equal(ctx.canCorrect({ id: 1, ownReturn: true, submissionReviewStatus: 'REJECTED' }), true)
  ctx.route.query.handoffReadOnly = '1'
  assert.equal(ctx.canCorrect({ id: 1 }), false)
  ctx.route.query.handoffReadOnly = undefined
  ctx.isProductionReportHistoryTab.value = true
  assert.equal(ctx.canCorrect({ id: 1, submissionReviewStatus: 'APPROVED' }), true)
  assert.equal(ctx.canCorrect({ id: 1, released: true }), false)
  assert.equal(ctx.canCorrect({ id: 1, reportAllocations: [{ released: true }] }), false)
  ctx.isPqcFormHistoryTab.value = true
  assert.equal(ctx.canCorrect({ id: 1 }), false)
})

 test('approved history can be reassigned after quantity correction without enabling released records', () => {
  const code = source.slice(source.indexOf('const canAllocateSubmission ='), source.indexOf('const batchApprovalVisible ='))
  const ctx = { route: { query: {} }, isProductionLeader: { value: true }, isProductionReportHistoryTab: { value: true } }
  runInNewContext(ts.transpileModule(code + '\nglobalThis.allocate = canAllocateSubmission; globalThis.approve = canApproveProductionSubmission', {}).outputText, ctx)
  const row = { id: 1, submissionReviewStatus: 'APPROVED', reportAllocations: [] }
  assert.equal(ctx.allocate(row), true)
  assert.equal(ctx.approve(row), false)
  assert.equal(ctx.allocate({ ...row, released: true }), false)
  assert.equal(ctx.allocate({ ...row, reportAllocations: [{ released: true }] }), false)
  ctx.route.query.handoffReadOnly = '1'
  assert.equal(ctx.allocate(row), false)
})
