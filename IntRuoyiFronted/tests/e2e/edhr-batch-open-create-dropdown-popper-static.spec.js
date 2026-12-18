const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const pagePath = path.resolve(process.cwd(), 'src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue')
const source = fs.readFileSync(pagePath, 'utf8')

// The execution list is downstream of active orders; it must not independently create a batch.
assert.doesNotMatch(source, /edhr-batch-page__work-order-select-popper|openOrCreateEdhrBatch|打开或创建/)
assert.match(source, /getEdhrBatchExecutionPage\(\{ \.\.\.query, summaryOnly: true \}/)
assert.match(source, /data-edhr-batch-active-order-detail[\s\S]*?@click="openActiveOrderDetail\(row\)"/)
assert.match(source, /if \(!batch\?\.activeOrderId \|\| !workOrderCode\)/)
assert.match(source, /query: \{ workOrderCode \}/)
