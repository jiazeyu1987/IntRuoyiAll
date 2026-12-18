const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const panel = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
).replace(/\r\n/g, '\n')

const { compile, createSSRApp } = require('vue')
const { renderToString } = require('vue/server-renderer')

const start = panel.indexOf('<div v-if="selectedActiveOrder" class="frontline-production-order-summary__product">')
const end = panel.indexOf('</div>', start)
assert.ok(start >= 0 && end > start, 'production order product line must exist')
const productLine = panel.slice(start, end + '</div>'.length)
assert.match(productLine, /data-frontline-production-order-quantity/)
const render = compile(productLine)

async function checkLine(selectedActiveOrder, expected) {
  const app = createSSRApp({
    render,
    setup: () => ({
      selectedActiveOrder,
      productionProductNameLabel: '球囊扩张压力泵',
      selectedProductionOrderQuantityLabel: '817'
    })
  })
  const html = await renderToString(app)
  assert.equal(html.replace(/<[^>]*>/g, '').trim(), expected)
}

Promise.all([
  checkLine({ dccProjectCode: 'PR-01' }, '球囊扩张压力泵·PR-01·817'),
  checkLine({ dccProjectCode: null }, '球囊扩张压力泵·817'),
  checkLine(undefined, '')
]).then(() => console.log('PASS: production order line shows only product, project code and quantity'))
