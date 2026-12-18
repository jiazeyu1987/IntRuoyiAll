const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const panel = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
).replace(/\r\n/g, '\n')
const api = fs.readFileSync(
  path.join(root, 'src/api/mes/pro/feedback/index.ts'),
  'utf8'
).replace(/\r\n/g, '\n')
const backendVo = fs.readFileSync(
  path.resolve(
    root,
    '../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/vo/frontline/MesFrontlineActiveOrderRespVO.java'
  ),
  'utf8'
)

function extractBetween(source, startNeedle, endNeedle) {
  const start = source.indexOf(startNeedle)
  assert.ok(start >= 0, startNeedle + ' must exist.')
  const end = source.indexOf(endNeedle, start)
  assert.ok(end > start, endNeedle + ' must appear after ' + startNeedle + '.')
  return source.slice(start, end)
}

function extractBalancedBlock(source, startNeedle) {
  const start = source.lastIndexOf(startNeedle)
  assert.ok(start >= 0, startNeedle + ' block must exist.')
  const open = source.indexOf('{', start)
  assert.ok(open > start, startNeedle + ' block must open.')
  let depth = 0
  for (let index = open; index < source.length; index += 1) {
    if (source[index] === '{') depth += 1
    if (source[index] === '}') depth -= 1
    if (depth === 0) return source.slice(start, index + 1)
  }
  throw new Error(startNeedle + ' block must close.')
}

const productionHeader = extractBetween(
  panel,
  'data-frontline-production-selection-grid',
  '</header>'
)
const orderCard = extractBetween(
  productionHeader,
  'data-frontline-production-active-order-card',
  'data-frontline-production-process-nav-card'
)

assert.match(
  orderCard,
  /class="frontline-production-order-summary"/,
  'active-order card must render the dedicated production summary block.'
)
assert.match(
  orderCard,
  /data-frontline-production-active-order-summary/,
  'active-order card must expose a single formal summary marker.'
)
assert.match(
  orderCard,
  /:aria-label="productionActiveOrderSummaryLabel"/,
  'active-order card must retain the accessible order summary.'
)
assert.doesNotMatch(
  orderCard,
  /class="frontline-production-order-summary__label">[^<]*产品/,
  'active-order card must leave the yellow-box label area empty.'
)
assert.match(orderCard, /productionOrderLabel/, 'active-order card must show the order code.')
assert.match(orderCard, /productionProductNameLabel/, 'active-order card must show the product name.')
assert.match(orderCard, /selectedProductionOrderQuantityLabel/, 'active-order card must show the order quantity.')
assert.match(orderCard, /selectedActiveOrder\.dccProjectCode/, 'active-order card must show the project code.')
assert.match(
  panel,
  /const productionActiveOrderSummaryLabel = computed\([\s\S]*一线活跃订单缺少正式订单号[\s\S]*一线活跃订单缺少正式产品名/,
  'summary label must fail fast when formal order code or product name is missing.'
)

assert.match(api, /export interface FrontlineActiveOrderVO[\s\S]*batchCode\?:\s*string/, 'frontend active-order contract must still expose batchCode for downstream payloads.')
assert.match(backendVo, /private String batchCode;/, 'backend frontline active-order response must still expose batchCode.')

const styles = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/frontlineFixedTemplate.scss'), 'utf8')
const summaryBlock = extractBalancedBlock(styles, '\n.frontline-production-order-summary {')
assert.match(summaryBlock, /display:\s*grid/, 'summary must use a stable grid.')
const codeBlock = extractBalancedBlock(panel, '.frontline-production-order-summary__code {')
assert.match(codeBlock, /white-space:\s*normal/, 'order code must allow wrapping.')
assert.match(codeBlock, /overflow-wrap:\s*anywhere/, 'long order codes must wrap inside the card.')
const textBlock = extractBalancedBlock(styles, '.frontline-production-order-summary__text {')
assert.match(textBlock, /text-overflow:\s*ellipsis/, 'long product and project values must leave room for quantity.')
assert.match(orderCard, /:title="productionProductNameLabel"/, 'full product name must remain available.')
assert.match(orderCard, /:title="selectedActiveOrder\.dccProjectCode"/, 'full project code must remain available.')

console.log('PASS: production order summary keeps order and batch above product, project and quantity')
