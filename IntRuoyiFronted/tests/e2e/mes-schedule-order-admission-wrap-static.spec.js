const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const pagePath = path.resolve(process.cwd(), 'src/views/mes/pro/scheduleorder/index.vue')
assert(fs.existsSync(pagePath), `排产工单页面必须存在：${pagePath}`)

const source = fs.readFileSync(pagePath, 'utf8')

assert(
  source.includes('workOrderCode') &&
    source.includes('productCode') &&
    source.includes('productName') &&
    source.includes('productSpecification') &&
    source.includes('message'),
  '同步工单表必须保留工单编码、产品编号、产品名称、规格型号、不可排原因这些列。'
)

assert(
  source.includes('schedule-order-pool__admission-cell-text'),
  '同步工单表长文本列必须使用统一的文本 class。'
)

assert(
  !source.includes('schedule-order-pool__admission-table__cell--wrap'),
  '同步工单表不应再强制长文本列换行。'
)

assert.match(
  source,
  /class="schedule-order-pool__admission-table"[\s\S]*?:show-overflow-tooltip="true"/,
  '同步工单表必须启用完整内容悬停提示。'
)

for (const selector of [
  '.schedule-order-pool__admission-table :deep(.cell)',
  '.schedule-order-pool__admission-message-cell'
]) {
  const start = source.indexOf(`${selector} {`)
  assert(start >= 0, `缺少样式：${selector}`)
  const rule = source.slice(start, source.indexOf('}', start))
  for (const declaration of ['overflow: hidden', 'text-overflow: ellipsis', 'white-space: nowrap']) {
    assert(rule.includes(declaration), `${selector} 必须包含 ${declaration}`)
  }
}

console.log('PASS: MES schedule order admission single-line overflow contract')
