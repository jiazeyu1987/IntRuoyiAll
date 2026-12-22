const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const vue = require('vue')
const { compile, createSSRApp } = vue
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const read = file => readFileSync(resolve(__dirname, '../../src', file), 'utf8')
const filename = 'views/mes/pro/workorder/index.vue'
const { descriptor, errors } = parse(read(filename), { filename })
assert.deepEqual(errors, [])
const script = compileScript(descriptor, { id: 'workorder' })
const source = descriptor.template.content
assert.deepEqual(compileTemplate({ source, filename, id: 'workorder', compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
const marker = source.indexOf('prop="quantityProduced"')
const column = compile(source.slice(source.lastIndexOf('<el-table-column', marker), source.indexOf('/>', marker) + 2))

test('生产订单直接展示已生产数量，保留零值及原始小数精度', async () => {
  assert.ok(marker >= 0)
  assert.doesNotMatch(source, /outputDraft|人工确认|待核实/)
  for (const quantityProduced of [null, 0, '0.1250', '999999999999999999.123456']) {
    const app = createSSRApp({
      setup: () => ({
        isWorkOrderColumnVisible: () => true,
        getWorkOrderColumnWidthString: () => '110',
        sortColumnAttrs: () => ({})
      }),
      render: column
    })
    app.component('ElTableColumn', props => {
      const row = { quantityProduced }
      assert.equal(props.prop, 'quantityProduced')
      assert.equal(props.formatter, undefined)
      return row[props.prop] == null ? '' : String(row[props.prop])
    })
    assert.equal(await renderToString(app), quantityProduced == null ? '' : String(quantityProduced))
  }
})
