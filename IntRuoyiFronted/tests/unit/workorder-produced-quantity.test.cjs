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

test('生产订单只在展示时将已生产数量舍入到两位，保留零值及大整数', async () => {
  assert.ok(marker >= 0)
  assert.doesNotMatch(source, /outputDraft|人工确认|待核实/)
  for (const [quantityProduced, expected] of [
    [null, ''], [0, '0'], [1.2, '1.2'], ['0.1250', '0.13'],
    ['999999999999999999.123456', '999999999999999999.12']
  ]) {
    const app = createSSRApp({
      setup: () => ({
        decimalColumn: require('../helpers/decimalDisplay.cjs').decimalColumn,
        isWorkOrderColumnVisible: () => true,
        getWorkOrderColumnWidthString: () => '110',
        sortColumnAttrs: () => ({})
      }),
      render: column
    })
    app.component('ElTableColumn', props => {
      const row = { quantityProduced }
      assert.equal(props.prop, 'quantityProduced')
      const display = props.formatter(row, props, row[props.prop])
      assert.equal(row.quantityProduced, quantityProduced)
      return display
    })
    assert.equal(await renderToString(app), expected)
  }
})
