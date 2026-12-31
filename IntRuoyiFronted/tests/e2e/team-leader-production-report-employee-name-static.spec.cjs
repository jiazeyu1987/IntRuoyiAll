const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const page = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'),
  'utf8'
)

const submissionColumnStart = page.indexOf('prop="submittedAt"')
assert.ok(submissionColumnStart >= 0, '生产组长/PQC 组长提交列表必须存在提交签名列。')
const submissionColumnBlockStart = page.lastIndexOf('<el-table-column', submissionColumnStart)
const submissionColumnBlockEnd = page.indexOf('</el-table-column>', submissionColumnStart)
assert.ok(
  submissionColumnBlockStart >= 0 && submissionColumnBlockEnd > submissionColumnBlockStart,
  '提交签名列模板必须可定位。'
)
const submissionColumnBlock = page.slice(submissionColumnBlockStart, submissionColumnBlockEnd)

assert.match(
  submissionColumnBlock,
  /label="提交签名"[\s\S]*v-for="signature in row\.submissionSignatures"[\s\S]*<SignatureTimeLink[\s\S]*:signature-id="signature\.signatureId"[\s\S]*:signer="signature\.signerName"[\s\S]*:signed-at="signature\.signedAt"[\s\S]*:completed-at="signature\.completedAt" show-signer \/>/,
  '提交签名必须逐笔使用后端返回的真实签名，入口显示签名人及选择时间，未选时显示同笔签署时间。'
)
assert.doesNotMatch(
  submissionColumnBlock,
  /actualEmployeeUserId|\{\{\s*row\.actualEmployeeUserName|formatDateTime\(/,
  '提交签名列不得额外叠加员工字段、人员编号或提交时间。'
)
assert.match(submissionColumnBlock, /<span v-if="!row\.submissionSignatures\?\.length">--<\/span>/,
  '未签名记录保留空态，不得使用员工或事件编号伪造签名。')

const detailMarker = '<el-descriptions-item label="提交签名">'
const detailStart = page.indexOf(detailMarker)
assert.ok(detailStart >= 0, '提交详情必须提供提交签名入口。')
const detailBlock = page.slice(detailStart, page.indexOf('</el-descriptions-item>', detailStart))
assert.match(detailBlock, /v-for="signature in detail\.submissionSignatures"[\s\S]*:signer="signature\.signerName"[\s\S]*show-signer \/>/,
  '提交详情必须逐笔使用真实签名人快照，入口显示签名人及选择时间，未选时显示同笔签署时间。')
assert.doesNotMatch(detailBlock, /actualEmployeeUserId|\{\{\s*detail\.actualEmployeeUserName/,
  '提交详情签名入口不得额外叠加员工编号或姓名字段。')

console.log('PASS: team leader submission list and detail use signer and signature completion time')
