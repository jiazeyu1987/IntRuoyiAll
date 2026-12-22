const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const panelPath = path.join(repoRoot, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const panel = fs.readFileSync(panelPath, 'utf8').replace(/\r\n/g, '\n')

const template = panel.slice(0, panel.indexOf('<script'))
const style = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/feedback/frontlineFixedTemplate.scss'),
  'utf8'
)

assert.doesNotMatch(
  template,
  /data-pqc-submit-receipt|frontline-pqc-submit-receipt/,
  'PQC 页面不能再渲染截图红框里的正式提交成功回执块。'
)
assert.doesNotMatch(style, /\.frontline-pqc-submit-receipt\b/, '删除回执块后不应保留红框浮层样式。')

const { declaration } = require('./frontline-production-panel.cjs')
for (const marker of ['data-pqc-row-signature', 'data-pqc-batch-signature-submit']) {
  const control = template.match(new RegExp(marker + '[^>]*>'))?.[0]
  assert.ok(control)
  assert.match(control, /:disabled="[^"]*pqcSubmitResultUncertain \|\| payloadLoading/)
}
const reset = declaration('resetPqcSubmissionDrafts')
assert.match(reset, /clearPqcLocalTaskData\(submittedPqcTaskIds\)/)
assert.match(
  reset,
  /pqcDraft.scrapQuantity = undefined[\s\S]*payloadPreview.value = undefined[\s\S]*pqcSignatureDialogVisible.value = false[\s\S]*pqcSignaturePassword.value = ''/
)
const confirm = declaration('handleConfirmPqcSubmit')
assert.match(confirm, /if \(payloadLoading.value \|\| pqcSubmitResultUncertain.value\) return/)
assert.match(
  confirm,
  /pqcMethodReceipts.get\(methodKeys\[i\]\)[\s\S]*if \(cached.some\(Boolean\)\)[\s\S]*continue[\s\S]*payload.quantitySourceEventId = previous.pqcEventId/
)
assert.match(
  confirm,
  /if \(returned\)[\s\S]*await submitReturnedPqcInspection\(returned, first, options\)[\s\S]*else if \(payloads.length === 1\)[\s\S]*await ProFeedbackApi.submitFrontlinePqcInspection\(first, options\)[\s\S]*await ProFeedbackApi.submitFrontlinePqcProcess\(payloads, options\)[\s\S]*pqcMethodReceipts.set\(methodKeys\[i\], receipt\)[\s\S]*resetPqcSubmissionDrafts\([\s\S]*resetPqcBatchSignatureState\(\)[\s\S]*syncPqcSubmittedInspectionInBackground/
)
assert.match(confirm, /await recoverPqcSubmitReceiptAfterUncertainError[\s\S]*throw error/)
// 部分成功时只能清理已确认的任务；全部成功才清理全部提交项。
assert.match(confirm, /if \(submitReceipts.length\)[\s\S]*resetPqcSubmissionDrafts\(submitReceipts.map\(r => r.pqcTaskId\)/)
assert.match(confirm, /resetPqcSubmissionDrafts\(submitPayloads.map\(\(payload\) => payload.pqcTaskId\)/)
const cleanup = confirm.slice(confirm.lastIndexOf('finally {'))
assert.doesNotMatch(cleanup, /resetPqcSubmissionDraft|clearPqcLocalTaskData/)
assert.match(cleanup, /pqcMethodWrites.delete\(key\)[\s\S]*payloadLoading.value = false/)
const recovery = declaration('recoverPqcSubmitReceiptAfterUncertainError')
assert.match(
  recovery,
  /pqcUncertainMethods.add\(methodKey\)[\s\S]*pqcSubmitResultUncertain.value = true[\s\S]*getFrontlinePqcSubmitReceipt[\s\S]*catch \(confirmationError\)[\s\S]*showFrontlineError/
)
assert.doesNotMatch(
  recovery,
  /resetPqcSubmissionDraft|message\.success|pqcMethodReceipts.set|pqcSubmitResultUncertain.value = false/
)
