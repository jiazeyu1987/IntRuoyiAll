const fs = require('fs')
const path = require('path')
const assert = require('assert')

const root = path.resolve(__dirname, '../..')

const read = (relativePath) => fs.readFileSync(path.join(root, relativePath), 'utf8')

const extractBetween = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.ok(start >= 0, `Missing start token: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.ok(end > start, `Missing end token after ${startToken}: ${endToken}`)
  return source.slice(start, end)
}

const batchRecordFormListPage = read('src/views/mes/pro/batchrecordformlist/index.vue')
const cellRules = read('src/views/mes/pro/batchrecordformlist/BatchRecordCellRulesConfirmDialog.vue')
const executionPage = read('src/views/mes/pro/edhr/ExecutionPage.vue')
const batchDetailPage = read('src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue')

assert.ok(batchRecordFormListPage.includes("openTemplateAction(selectedReport, 'cellRules')") &&
  batchRecordFormListPage.includes('<BatchRecordCellRulesConfirmDialog'),
  'ordinary process fill configuration must remain reachable from the form list')
const routeUseDialog = extractBetween(
  cellRules,
  '<strong>整表填写责任</strong>',
  '配置整表填写责任</el-button>'
)
const routeUseSubmit = extractBetween(
  cellRules,
  '} else if (wholeFormFillRuleForSave) {',
  'const confirmedData ='
)
const submitDialog = extractBetween(
  executionPage,
  'class="edhr-fill-workspace__submit-sign-dialog"',
  '</ElectronicSignatureDialog>'
)
const submitHandler = extractBetween(
  executionPage,
  'const submitReviewSource = computed(',
  'const resetFormReviewSignForm ='
)
const pendingMainPreviewStart = batchDetailPage.indexOf(
  'class="edhr-batch-detail__form-panel edhr-batch-detail__review-preview"'
)
const pendingRailStart = batchDetailPage.indexOf('<aside class="edhr-batch-detail__review-rail"')
assert.ok(pendingMainPreviewStart >= 0, 'Missing pending main preview start')
assert.ok(pendingRailStart > pendingMainPreviewStart, 'Missing right rail after pending main preview')
const pendingMainPreview = batchDetailPage.slice(pendingMainPreviewStart, pendingRailStart)
const pendingDetailPanel = extractBetween(
  batchDetailPage,
  '<aside class="edhr-batch-detail__review-rail"',
  '</aside>'
)
const pendingTaskRules = extractBetween(
  batchDetailPage,
  'const canOpenTask =',
  'const canOperateSpecialNode ='
)

for (const token of ['整表填写责任', '填写责任来源', '整表填写人', '填写完成条件', 'wholeFormFillRule.candidateSourceIds']) {
  assert.ok(routeUseDialog.includes(token), `ordinary process config must keep filler token: ${token}`)
}

for (const forbiddenToken of ['fillRuleKindOptions', "'EQUIPMENT'", "'QUALITY'", '设备填写', '质量填写']) {
  assert.ok(!batchRecordFormListPage.includes(forbiddenToken), `ordinary process config must remove legacy filler token: ${forbiddenToken}`)
}

for (const forbiddenToken of [
  '审核人设置',
  '批准人设置',
  '添加审核/批准人',
  '签名角色',
  '签名位Key',
  'cloneSignatureRules(permissionForm.signatureRules)'
]) {
  assert.ok(!routeUseDialog.includes(forbiddenToken), `ordinary process config must not expose approval token: ${forbiddenToken}`)
}

assert.ok(
  /saveByReport\(\{\s*batchRecordReportId: reportId.value,\s*fillRule: wholeFormFillRuleForSave\s*\}\)/.test(routeUseSubmit),
  'ordinary process config save must persist only the fill rule payload'
)

// Both kinds of record share this dialog. Only records routed to review have a selector.
// field-change-signature.test.cjs also executes both branches and inspects the serialized request.
assert.ok(
  submitDialog.includes('v-if="hasSubmitReviewAssigneeOptions"') &&
    submitHandler.includes('record.routeBindingId != null || record.routeBindingSnapshotHash?.trim()') &&
    submitHandler.includes('submitReviewSource.value?.reviewAssigneeOptions ?? []') &&
    submitHandler.includes('submitReviewAssigneeOptions.value.length > 0') &&
    /if \(!hasSubmitReviewAssigneeOptions.value\) \{\s*return undefined/.test(submitHandler),
  'ordinary submissions must omit the review selector and assignee list'
)
assert.ok(
  submitDialog.includes('v-model:credential="submitForm.password"') &&
    submitDialog.includes(':signature="submitFields"') &&
    submitDialog.includes(':confirm-action="handleSubmitExecution"') &&
    submitHandler.includes('...submitFields.capture()'),
  'ordinary submission must use the shared credential and time session'
)

for (const forbiddenToken of [
  '审批</div>',
  'approvalStatus',
  "REVIEWER: '审核人'",
  "APPROVER: '批准人'",
  "'REVIEW_APPROVE'",
  "'REVIEW_REJECT'",
  "hasAllowedTaskAction(row, 'APPROVE')",
  "hasAllowedTaskAction(row, 'REJECT')",
  '去审核',
  '去批准'
]) {
  assert.ok(!pendingDetailPanel.includes(forbiddenToken), `ordinary pending detail must not expose approval state: ${forbiddenToken}`)
  assert.ok(!pendingTaskRules.includes(forbiddenToken), `ordinary pending task rules must not route to approval action: ${forbiddenToken}`)
}

assert.ok(
  pendingDetailPanel.includes('edhr-batch-detail__rail-process-form-filler') &&
    pendingDetailPanel.includes('resolveTaskCardFillersText(task)'),
  'ordinary pending detail must keep filler information on each right-side form card'
)
assert.ok(
  !pendingDetailPanel.includes('class="edhr-batch-detail__primary-fill-meta"') &&
    !pendingDetailPanel.includes('primaryFormFillMetaItems') &&
    !pendingMainPreview.includes('class="edhr-batch-detail__primary-fill-meta"'),
  'ordinary pending detail must not keep independent filler metadata red-box content'
)
console.log('PASS: eDHR ordinary process fill-only T4 static contract')
