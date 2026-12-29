const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const root = process.cwd()

const files = [
  'src/views/mes/pro/edhr/ApprovalDetailPage.vue',
  'src/views/mes/pro/edhr/ExecutionPage.vue',
  'src/components/SignatureCredentialInput/signatureTime.ts',
  'src/api/mes/pro/edhr/approval.ts',
  'src/api/mes/pro/edhr/archive.ts',
  'src/api/mes/pro/edhr/fieldAudit.ts',
  'src/api/mes/pro/feedback/index.ts',
  'src/api/mes/pro/edhr/batchExecution.ts'
]

for (const file of files) {
  const source = fs.readFileSync(path.resolve(root, file), 'utf8')
  assert.ok(
    !source.includes('placeholder="可选择人工签名时间"'),
    `${file} 正式电子签名入口不得继续暴露人工选择签名时间输入框。`
  )
  assert.ok(
    !source.includes('选择人工签名时间时必须说明原因'),
    `${file} 正式电子签名入口不得继续收集人工签名时间原因。`
  )
  // Response summaries can still describe the source of existing evidence.
  const requestCode = file.endsWith('.vue') ? source : source.replace(/export interface EdhrBatchExecutionReviewSignatureRecord \{[^}]*\}/g, '')
  assert.doesNotMatch(requestCode, /\bselectedSignedAt\s*[?:]|\bselectedTimeZone\s*[?:]|\bselectedTimeReason\s*[?:]|\bsignatureTime\s*[?:]|buildSignatureTimePayload/, file)
}
