const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const repoRoot = path.resolve(__dirname, '..', '..')
const detailPath = path.join(repoRoot, 'src', 'views', 'mes', 'pro', 'edhr-batch', 'BatchExecutionDetailPage.vue')
const detail = fs.readFileSync(detailPath, 'utf8')

const header = detail.match(/<div\s+v-if="selectedProcessContext && !isReleaseProcessSelected"\s+class="edhr-batch-detail__preview-header"[\s\S]*?class="edhr-batch-detail__preview-actions"/)
assert.ok(header, '当前正式批记录上下文必须在工序表单预览操作之前。')
assert.doesNotMatch(header[0], /edhr-batch-detail__review-subtitle|>工序</)
assert.match(header[0], /edhr-batch-detail__preview-context[\s\S]*WorkOrderCodeLink[\s\S]*resolveCurrentBatchRecordNo\(\)/)
const style = detail.match(/\.edhr-batch-detail__preview-context \{([^}]+)\}/)
assert.ok(style)
assert.match(style[1], /display: flex;/)
assert.match(style[1], /min-width: 0;/)
assert.match(style[1], /font-size: 12px;/)

console.log('PASS: EDHR process header hides title and uses compact context text.')
