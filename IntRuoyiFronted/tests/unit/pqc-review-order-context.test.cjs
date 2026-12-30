const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/PqcReviewOrderContext.vue')
const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'))
assert.deepEqual(errors, [])
const compiled = compileScript(descriptor, { id: 'pqc-review-order-context', inlineTemplate: true })
const output = {}
vm.runInNewContext(ts.transpileModule(compiled.content, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText, { exports: output, require: () => vue })

async function render(order) {
  const app = vue.createSSRApp(output.default, { order })
  app.component('el-descriptions', { setup: (_, { slots }) => () => vue.h('section', slots.default?.()) })
  app.component('el-descriptions-item', {
    props: ['label'],
    setup: (props, { slots }) => () => vue.h('div', [vue.h('label', props.label), slots.default?.()])
  })
  return renderToString(app)
}

test('renders the linked order quantity, batch and specification', async () => {
  const html = await render({ workOrderQuantity: '1200.50', batchCode: 'B-20261229', productSpecification: 'Φ2.5 × 180' })
  for (const value of ['订单生产数量', '1200.50', '产品批号', 'B-20261229', '产品规格', 'Φ2.5 × 180']) {
    assert.ok(html.includes(value), value)
  }
})

test('preserves zero quantity and explicitly marks missing order values', async () => {
  const html = await render({ workOrderQuantity: 0, batchCode: ' ', productSpecification: undefined })
  assert.ok(html.includes('>0<'))
  assert.equal((html.match(/未提供/g) || []).length, 2)
  const missing = await render({})
  assert.equal((missing.match(/未提供/g) || []).length, 3)
})

test('uses only the supplied linked order values', async () => {
  const html = await render({ workOrderQuantity: 100, batchCode: '正式批号', productSpecification: '正式规格', inspectionTotal: 200, outputQuantity: 300 })
  assert.ok(html.includes('>100<'))
  assert.ok(!html.includes('200'))
  assert.ok(!html.includes('300'))
})
