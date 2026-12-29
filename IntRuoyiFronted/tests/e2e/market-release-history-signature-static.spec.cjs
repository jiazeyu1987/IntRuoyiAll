const fs = require('fs')
const path = require('path')

const root = path.resolve(__dirname, '../..')
const historyPage = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/edhr-batch/BatchRecordHistoryPage.vue'),
  'utf8'
)

const assert = require('node:assert/strict')
const detail = fs.readFileSync(path.join(root, 'src/views/mes/pro/edhr-batch/BatchExecutionActiveOrderDetailPage.vue'), 'utf8')
const panel = fs.readFileSync(path.join(root, 'src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
assert.match(historyPage, /edhr-batch-execution\/active-order-detail[\s\S]*releaseTransactionId: batch\.releaseTransactionId/)
assert.match(detail, /<ActiveOrderSubmissionDetailPanel[\s\S]*:read-only="isHistoryDetail \|\| marketReleaseReadOnly"/)
assert.match(panel, /data-active-order-summary-market-release-signature[\s\S]*openActiveOrderSignatureRecord\(summaryMarketRelease\.signature\)/)
assert.match(panel, /signatureEvidenceViewer\.open\(signature\.signatureId\)/)
assert.match(panel, /实际完成时间（北京时间）[\s\S]*evidence\.businessOccurredAt/)
assert.match(panel, /签署时间[\s\S]*evidence\.signedAt/)
assert.match(panel, /本地摘要核验[\s\S]*时间值核验[\s\S]*创建审计绑定/)

console.log('PASS market-release-history-signature-static')
