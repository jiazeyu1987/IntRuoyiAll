const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const page = fs.readFileSync(path.join(__dirname, 'TeamLeaderWorkbenchPage.vue'), 'utf8')
const script = page.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
const names = ['isProductionReportOpen', 'canManageProductionReport', 'canCorrectSubmission',
  'canApproveProductionSubmission', 'canRejectProductionSubmission', 'canDeleteOrphanSubmission',
  'canBatchApproveSubmission', 'hasSubmissionOperation', 'openBatchReview', 'deleteOrphanSubmission']
const source = ast.statements.filter(s => ts.isVariableStatement(s) &&
  names.includes(s.declarationList.declarations[0].name.getText(ast))).map(s => s.getText(ast)).join('\n')
const code = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function actions(history = false) {
  const ctx = {
    route: { query: {} }, checkPermi: () => true, isProductionLeader: { value: true },
    activeProductionModuleTab: { value: history ? 'reportHistory' : 'report' },
    isProductionReportHistoryTab: { value: history }, isPqcFormHistoryTab: { value: false },
    selectedApprovalRows: { value: [] }, batchApprovalVisible: { value: false }, batchReviewStatus: {},
    inApprovalRange: () => true, ElMessage: { warning() {} }
  }
  return { ...ctx, ...Function(...Object.keys(ctx), code + `\nreturn {${names}}`)(...Object.values(ctx)) }
}
const pending = { id: 1, submissionReviewStatus: 'PENDING', released: false,
  productionReportLocked: false, reportAllocations: [{ released: false }] }
const locked = { ...pending, id: 2, productionReportLocked: true, reportAllocations: [{ released: false }, { released: false }] }

test('completed reports are read-only without a final release, including batch selection and deletion', async () => {
  const h = actions()
  for (const row of [locked, { ...locked, reportAllocations: [] }, { ...pending, productionReportLocked: undefined },
    { ...pending, reportAllocations: [{ released: false }, { released: true }] }]) {
    for (const check of ['canCorrectSubmission', 'canApproveProductionSubmission', 'canRejectProductionSubmission',
      'canDeleteOrphanSubmission', 'canBatchApproveSubmission', 'hasSubmissionOperation']) {
      assert.equal(h[check](row), false, check)
      assert.equal(h[check](pending), true, check)
    }
    await h.deleteOrphanSubmission(row) // must return before any confirmation or write
  }
  h.selectedApprovalRows.value = [pending, locked]
  h.openBatchReview('APPROVED')
  assert.equal(h.batchApprovalVisible.value, false)
  h.selectedApprovalRows.value = [pending]
  h.openBatchReview('APPROVED')
  assert.equal(h.batchApprovalVisible.value, true)
  assert.match(page, /v-if="canDeleteOrphanSubmission\(row\)"/)
  assert.match(page, /:selectable="canBatchApproveSubmission"/)
  assert.match(page, /\$event\.filter\(canBatchApproveSubmission\)/)
})

test('history keeps pre-existing correction eligibility for open cycles only', () => {
  const h = actions(true)
  for (const status of ['PENDING', 'REJECTED', 'APPROVED']) {
    const row = { ...pending, submissionReviewStatus: status, reportAllocations: [] }
    assert.equal(h.canCorrectSubmission(row), true)
    assert.equal(h.canCorrectSubmission({ ...row, productionReportLocked: true }), false)
    assert.equal(h.canApproveProductionSubmission(row), false)
    assert.equal(h.canRejectProductionSubmission(row), false)
    assert.equal(h.canDeleteOrphanSubmission(row), false)
    assert.equal(h.canBatchApproveSubmission(row), false)
  }
  h.route.query.handoffReadOnly = '1'
  assert.equal(h.canCorrectSubmission(pending), false)
})
