const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const forms = [
  ['物料', 'product/product/ProductForm', 'ProductApi', 'createProduct', { barCode: 'M-1' }],
  ['库存汇总', 'stock/stock/StockCreateForm', 'StockApi', 'createStock', { productId: 2, warehouseId: 3, count: 0.125 }],
  ['物料清单', 'production/bom-list/BomListForm', 'ErpBomListApi', 'create', { bomNumber: 'B-1', details: [{ numerator: 0.125 }] }],
  ['即时库存', 'production/inventory-list/InventoryListForm', 'ErpInventoryListApi', 'create', { quantity: '0.125' }],
  ['领料与补料', 'production/components/ProductionMaterialDocumentForm', 'props', 'create', { sourceBillNo: 'P-1', items: [{ requestedQuantity: 0.125 }] }]
]

for (const [label, path, api, method, data] of forms) {
  const filename = `src/views/erp/${path}.vue`
  const { descriptor } = parse(readFileSync(filename, 'utf8'), { filename })
  const compiled = compileScript(descriptor, { id: filename })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: filename,
    compilerOptions: { bindingMetadata: compiled.bindings } })
  assert.deepEqual(template.errors, [], filename)
  const ast = ts.createSourceFile('form.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const submit = ast.statements.filter(ts.isVariableStatement).flatMap(s => [...s.declarationList.declarations])
    .find(declaration => ['submit', 'submitForm'].includes(declaration.name.getText(ast)))
  const code = ts.transpileModule(submit.initializer.getText(ast), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText

  function setup(validate, create) {
    const visible = vue.ref(true)
    const saving = vue.ref(false)
    const form = vue.ref(structuredClone(data))
    const events = []
    const notices = []
    const context = {
      [api]: { [method]: create }, form, formData: form, formType: vue.ref('create'),
      editingId: vue.ref(), loading: vue.ref(false),
      formRef: vue.ref({ validate }), visible, dialogVisible: visible, saving, formLoading: saving,
      t: key => key, message: { success: msg => notices.push(msg) }, emit: event => events.push(event)
    }
    const save = new Function(...Object.keys(context), 'return ' + code)(...Object.values(context))
    return { visible, saving, form, save, events, notices }
  }

  test(label + '在校验期间连续保存只写入一次，成功后关闭并刷新', async () => {
    const writes = []
    const page = setup(async () => true, async body => writes.push(body))
    await Promise.all([page.save(), page.save()])
    assert.deepEqual(writes, [data])
    assert.equal(page.visible.value, false)
    assert.equal(page.saving.value, false)
    assert.deepEqual(page.events, ['success'])
    assert.equal(page.notices.length, 1)
  })

  test(label + '校验和写入失败均保留数据、允许重试且不通知成功', async () => {
    const fail = async () => { throw new Error('拒绝保存') }
    for (const validate of [fail, async () => true]) {
      let writes = 0
      const page = setup(validate, async () => { writes++; await fail() })
      await assert.rejects(page.save(), /拒绝保存/)
      assert.equal(writes, validate === fail ? 0 : 1)
      assert.equal(page.visible.value, true)
      assert.equal(page.saving.value, false)
      assert.deepEqual(page.form.value, data)
      assert.deepEqual(page.events, [])
      assert.deepEqual(page.notices, [])
    }
  })
}

test('新建与同步行的可编辑数量及价格均按保存值展示，不把小数四舍五入到整数', () => {
  const editable = {
    'product/product': ['purchasePrice', 'salePrice', 'minPrice'],
    'stock/stock': ['count'],
    'production/bom-list': ['numerator', 'denominator'],
    'production/material-list': ['numerator', 'denominator', 'requiredQuantity'],
    'production/pick-list': ['requestedQuantity', 'actualQuantity'],
    'production/replenishment-list': ['requestedQuantity', 'actualQuantity'],
    'production/inventory-list': ['quantity']
  }
  for (const [page, props] of Object.entries(editable)) {
    const src = readFileSync('src/views/erp/' + page + '/index.vue', 'utf8')
    const columns = src.match(/<el-table-column\b[^>]+>/g)
    for (const prop of props) {
      const column = columns.find(col => col.includes('prop="' + prop + '"'))
      assert.ok(column, page + ' ' + prop)
      assert.doesNotMatch(column, /:formatter=/)
    }
    if (page === 'production/material-list') assert.match(src, /row-key="sourceBillNo"/)
  }
})
