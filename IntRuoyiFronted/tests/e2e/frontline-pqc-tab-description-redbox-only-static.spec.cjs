const assert = require('node:assert/strict')
const { element } = require('./frontline-production-panel.cjs')
const table = element('frontline-pqc-entry-panel')
const title = table.match(/<el-table-column label="检验项目"[^>]*>[\s\S]*?<\/el-table-column>/)?.[0]
assert.ok(title)
assert.match(
  title,
  /<template #default="\{ row \}">\s*<strong>\{\{ row.item.itemName \|\| row.item.label \}\}<\/strong>\s*<\/template>/
)
assert.doesNotMatch(
  title,
  /getPqcTabStateLabel|formatPqcMethodSummary|data-pqc-tab-method|<small|<em>/
)
assert.match(element('frontline-pqc-method-cell'), /formatPqcMethodSummary\(row.item\)/)
