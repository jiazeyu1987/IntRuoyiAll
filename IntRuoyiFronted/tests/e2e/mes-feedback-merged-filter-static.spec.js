const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const pagePath = path.resolve(process.cwd(), 'src/views/mes/pro/feedback/index.vue')
assert(fs.existsSync(pagePath), `报工页面必须存在：${pagePath}`)

const source = fs.readFileSync(pagePath, 'utf8')
const feedbackFilterStart = source.indexOf('<ContentWrap v-if="activeTab === \'feedback\'">')
const feedbackFilterEnd = source.indexOf('<ContentWrap v-else>', feedbackFilterStart)
assert(feedbackFilterStart >= 0, '正式报工筛选块必须存在。')
assert(feedbackFilterEnd > feedbackFilterStart, '正式报工筛选块必须位于待归属筛选块之前。')
const feedbackFilterSource = source.slice(feedbackFilterStart, feedbackFilterEnd)

assert.match(feedbackFilterSource, /<UnifiedListTemplate[\s\S]*:filter-definitions="feedbackQuickFilterDefinitions"/)
assert.match(feedbackFilterSource, /@update:quick-filter-state="feedbackQuickFilter.updateState"/)
assert.match(feedbackFilterSource, /@quick-filter-query="feedbackQuickFilter.applyQuickFilter"/)
assert.match(feedbackFilterSource, /server-filter\s+:server-filter-query="getList"/)
assert.match(feedbackFilterSource, /:column-filter-definitions="listColumnFilterDefinitions0"/)
const filters = source.slice(source.indexOf('const feedbackQuickFilterDefinitions'), source.indexOf('const confirmBatchBlockReasons'))
for (const [key, label, type] of [
  ['id', '报工编号', 'text'], ['code', '报工单号', 'text'], ['type', '报工类型', 'select'],
  ['status', '状态', 'select'], ['feedbackTime', '报工时间', 'dateRange']
]) {
  assert.match(filters, new RegExp(`key: '${key}',\\s*label: '${label}',\\s*type: '${type}'`))
}
assert.match(filters, /DICT_TYPE.MES_PRO_FEEDBACK_TYPE/)
assert.match(filters, /DICT_TYPE.MES_PRO_FEEDBACK_STATUS/)
assert.match(source, /Object.assign\(queryParams, resetFeedbackQuery\(\)\)\s*feedbackQuickFilter.resetQuickFilter\(\)/)
const reset = source.slice(source.indexOf('const resetFeedbackQuery'), source.indexOf('const resetImportQueryState'))
for (const field of ['workOrderId', 'itemId', 'feedbackUserId', 'creator']) {
  assert.ok(reset.includes(`${field}: undefined`), `重置必须清除旧查询参数：${field}`)
}

for (const legacyProp of ['prop="id"', 'prop="code"', 'prop="type"', 'prop="workOrderId"', 'prop="itemId"', 'prop="feedbackUserId"', 'prop="creator"', 'prop="status"', 'prop="feedbackTime"']) {
  assert(!feedbackFilterSource.includes(legacyProp), `正式报工筛选不得继续平铺旧字段：${legacyProp}`)
}

assert(!source.includes('catch {}'), '报工页不得吞掉异常。')
assert(!source.includes('catch{}'), '报工页不得吞掉异常。')

console.log('PASS: MES feedback merged filter static contract')
