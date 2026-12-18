const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')
const detailPath = path.join(
  repoRoot,
  'src',
  'views',
  'mes',
  'pro',
  'edhr-batch',
  'BatchExecutionDetailPage.vue'
)

const detail = fs.readFileSync(detailPath, 'utf8')

const headerStart = detail.indexOf('class="edhr-batch-detail__preview-context"')
const actionsStart = detail.indexOf('class="edhr-batch-detail__preview-actions"', headerStart)
assert.ok(headerStart >= 0 && actionsStart > headerStart, '当前正式批记录上下文必须在操作区前。')
const processHeaderBlock = detail.slice(headerStart, actionsStart)
assert.match(processHeaderBlock, /<WorkOrderCodeLink :code="detail\?\.workOrderCode" :work-order-id="detail\?\.workOrderId" empty-text="--"/)
assert.match(processHeaderBlock, /:title="resolveCurrentBatchRecordNo\(\)">\{\{\s*resolveCurrentBatchRecordNo\(\)\s*\}\}/)

for (const forbiddenToken of ['生产订单：', '批记录号：']) {
  assert.ok(!processHeaderBlock.includes(forbiddenToken), `工序列表顶部上下文不得显示标签文案：${forbiddenToken}`)
}

assert.ok(
  !processHeaderBlock.includes('<div class="edhr-batch-detail__review-subtitle">工序</div>'),
  '工序列表顶部不得继续显示“工序”标题。'
)

const pendingTitleLine = '<div class="edhr-batch-detail__pending-task-title">待处理工序</div>'
assert.ok(
  !detail.includes(pendingTitleLine),
  '左侧红框位置不得继续显示“待处理工序”标题。'
)

for (const requiredToken of [
  'const resolveCurrentBatchRecordNo = () =>',
  'selectedExecution.value?.batchRecordReportCode',
  'selectedTaskForEvidence.value?.batchRecordReportCode',
  'selectedExecution.value?.batchRecordReportName',
  'selectedTaskForEvidence.value?.batchRecordReportName',
  'selectedExecution.value?.batchRecordReportId',
  'selectedTaskForEvidence.value?.batchRecordReportId'
]) {
  assert.ok(
    detail.includes(requiredToken),
    `批记录号必须优先使用当前已填写或待处理工序对应字段：${requiredToken}`
  )
}

console.log('PASS: EDHR process header shows work order and batch record context.')
