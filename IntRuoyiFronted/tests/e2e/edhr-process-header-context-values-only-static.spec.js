const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')
const detailPath = path.join(repoRoot, 'src', 'views', 'mes', 'pro', 'edhr-batch', 'BatchExecutionDetailPage.vue')
const detail = fs.readFileSync(detailPath, 'utf8')

const processContextStart = detail.indexOf('<div class="edhr-batch-detail__preview-context" aria-label="当前正式批记录上下文">')
const processContextEnd = detail.indexOf('</div>', processContextStart)
assert.notEqual(processContextStart, -1, '工序栏顶部必须保留当前批记录上下文容器。')
assert.notEqual(processContextEnd, -1, '当前批记录上下文容器必须正确闭合。')

const processContextBlock = detail.slice(processContextStart, processContextEnd)
for (const forbiddenToken of ['生产订单：', '批记录号：']) {
  assert.ok(!processContextBlock.includes(forbiddenToken), `上下文区域不得显示标签文案：${forbiddenToken}`)
}

// The compact preview truncates long values; both full values must remain available on hover.
assert.match(processContextBlock, /<span :title="detail\?\.workOrderCode \|\| ''"><WorkOrderCodeLink :code="detail\?\.workOrderCode"/)
assert.match(processContextBlock, /<span :title="resolveCurrentBatchRecordNo\(\)">\{\{\s*resolveCurrentBatchRecordNo\(\)\s*\}\}/)
const style = detail.match(/\.edhr-batch-detail__preview-context span \{([^}]+)\}/)
assert.ok(style)
for (const requiredStyle of ['overflow: hidden', 'text-overflow: ellipsis', 'white-space: nowrap']) {
  assert.ok(style[1].includes(requiredStyle), `紧凑上下文必须保留完整 title 并限制列宽：${requiredStyle}`)
}

console.log('PASS: EDHR process header context retains full values in titles when compact text is truncated.')
