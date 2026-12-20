const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const { compile, createSSRApp } = require('vue')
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
const column = compile(source.slice(source.lastIndexOf('<el-table-column', marker), source.indexOf('</el-table-column>', marker) + '</el-table-column>'.length))
async function display(row) {
  const app = createSSRApp({
    setup: () => ({
      isWorkOrderColumnVisible: () => true, getWorkOrderColumnWidthString: () => '110',
      sortColumnAttrs: () => ({}), formatErpListInteger: value => `原格式(${value})`
    }),
    render: column
  })
  app.component('ElTableColumn', (_, { slots }) => slots.default({ row }))
  app.component('ElTooltip', (props, { slots }) => [slots.default(), props.disabled ? '' : props.content])
  app.component('ElTag', (_, { slots }) => slots.default())
  return (await renderToString(app)).replace(/<[^>]*>/g, '').trim()
}

test('待核实显示原因，不把空值或零当产量，也不覆盖已存在的非零数量', async () => {
  const pending = { outputAccountingStatus: 'PENDING', outputAccountingReason: '未指定工序' }
  for (const quantityProduced of [undefined, null, 0, '0.000']) {
    assert.equal(await display({ ...pending, quantityProduced }), '待核实未指定工序')
  }
  assert.equal(await display({ ...pending, quantityProduced: '0.1250' }), '0.1250待核实未指定工序')
})

test('已记录保留原始小数和真实零，未返回状态的旧订单仍使用原整数格式', async () => {
  for (const quantityProduced of ['9007199254740993.123400', 0.125, 0]) {
    assert.equal(await display({ outputAccountingStatus: 'RECORDED', quantityProduced }), String(quantityProduced))
  }
  assert.equal(await display({ quantityProduced: 0 }), '原格式(0)')
  assert.equal(await display({ quantityProduced: 2.5 }), '原格式(2.5)')
})

test('创建和更新订单不回传只读计量结果', async () => {
  const js = ts.transpileModule(read('api/mes/pro/workorder/index.ts'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
  }).outputText
  const exports = {}
  const capture = ({ data }) => data
  new Function('require', 'exports', js)(() => ({ post: capture, put: capture }), exports)
  const row = { id: 7, quantity: 20, outputAccountingStatus: 'PENDING', outputAccountingReason: '部分返工' }
  for (const method of ['createWorkOrder', 'updateWorkOrder']) {
    assert.deepEqual(await exports.ProWorkOrderApi[method](row), { id: 7, quantity: 20 })
    assert.equal(row.outputAccountingStatus, 'PENDING')
  }
})
