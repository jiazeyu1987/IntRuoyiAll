import fs from 'node:fs'
import path from 'node:path'
import assert from 'node:assert/strict'

const frontendRoot = process.env.FRONTEND_ROOT || process.cwd()
const pagePath = path.resolve(
  frontendRoot,
  'src/views/dcc/registration-certificate/index/index.vue'
)
const pageSource = fs.readFileSync(pagePath, 'utf8')

const filters = fs.readFileSync(path.join(path.dirname(pagePath), 'ListFilters.vue'), 'utf8')
const bar = filters.match(/<div class="search-bar"[\s\S]*?<\/slot><\/div>/)?.[0]
assert.ok(bar)
assert.match(bar, /data-testid="registration-certificate-current-filter-form"/)
assert.match(bar, /v-model="query.keyword"[\s\S]*?注册证类型[\s\S]*?组合筛选[\s\S]*?查询[\s\S]*?重置/)
assert.match(bar, /<div class="tools"><slot><\/slot>/)
const actions = pageSource.match(/<ListFilters\b[\s\S]*?<\/ListFilters>/)?.[0]
assert.ok(actions)
for (const entry of ['WorkbookImport', 'ExcelExportButton', '上传注册证', 'UserTableColumnSettings']) {
  assert.ok(actions.includes(entry), 'missing list action ' + entry)
}
assert.ok(pageSource.indexOf(actions) < pageSource.indexOf('<UnifiedListTemplate'))
assert.match(pageSource, /:show-query-form="false"/)
assert.match(filters, /\.search-bar,\s*\.tools\s*\{[^}]*display:\s*flex;[^}]*align-items:\s*center;[^}]*flex-wrap:\s*wrap;/)
assert.match(filters, /\.tools\s*\{[^}]*margin-left:\s*auto;/)
assert.match(filters, /\.keyword\s*\{[^}]*flex:\s*1 1 \d+px;/)
assert.match(filters, /@media \(max-width: 1500px\)\s*\{\s*\.search-bar,\s*\.tools\s*\{[^}]*gap:\s*6px;/)
console.log('PASS: shared list toolbar keeps query and authorized actions together and wraps on narrow screens')
