const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const pageSource = fs.readFileSync(
  path.join(frontendRoot, 'src/views/dcc/registration-certificate/index/index.vue'),
  'utf8'
)

const current = pageSource.match(/<UnifiedListTemplate[\s\S]*?<\/UnifiedListTemplate>/)?.[0]
assert.ok(current)
assert.match(current, /class="registration-certificate-current-list"/)
assert.match(current, /class="registration-certificate-current-table-scroll-region"[\s\S]*?<el-table\s/)
assert.match(current, /class="registration-certificate-current-table"[\s\S]*?height="100%"[\s\S]*?scrollbar-always-on/)
assert.match(current, /label="操作"[\s\S]*?fixed="right"/)
assert.match(current, /@pagination="loadCurrentPagination"/)
assert.doesNotMatch(current, /<ListFilters\b/)
const style = pageSource.slice(pageSource.indexOf('<style'))
assert.match(style, /\.registration-list\s*\{[^}]*height:\s*calc\(100dvh - var\(--top-tool-height\) - var\(--tags-view-height\)/)
assert.match(style, /\.catalog-workspace\s*\{[^}]*min-height:\s*0;[^}]*flex:\s*1;[^}]*overflow:\s*hidden;/)
assert.match(style, /\.catalog-results\s*\{[^}]*min-width:\s*0;/)
assert.match(style, /\.registration-certificate-current-list,\s*\.registration-certificate-current-list :deep\(\.unified-list-template__table-shell\),\s*\.registration-certificate-current-table-scroll-region\s*\{[^}]*display:\s*flex;[^}]*flex:\s*1 1 0;[^}]*min-height:\s*0;[^}]*overflow:\s*hidden;/)
assert.match(style, /\.registration-certificate-current-list :deep\(\.el-pagination\)\s*\{[^}]*flex:\s*none;/)
assert.match(style, /\.registration-certificate-current-table :deep\(\.el-scrollbar__bar\.is-horizontal\)\s*\{[^}]*opacity:\s*1;/)

console.log('PASS: registration certificate table fixes header/footer while only body scrolls')
