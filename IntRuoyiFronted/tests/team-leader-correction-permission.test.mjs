import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const code = source.slice(source.indexOf('const canCorrectSubmission ='), source.indexOf('const canAllocateSubmission ='))
test('correction requires API permission and retains readonly/history/return restrictions', () => {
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
  assert.equal(ctx.canCorrect({ id: 1, ownReturn: true }), false)
  ctx.route.query.handoffReadOnly = '1'
  assert.equal(ctx.canCorrect({ id: 1 }), false)
  ctx.route.query.handoffReadOnly = undefined
  ctx.isProductionReportHistoryTab.value = true
  assert.equal(ctx.canCorrect({ id: 1 }), false)
})
