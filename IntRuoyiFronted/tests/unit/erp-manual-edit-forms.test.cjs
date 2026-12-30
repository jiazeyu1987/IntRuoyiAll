const assert = require('node:assert/strict')
const test = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const vue = require('vue')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const cases = [
  {
    label: '物料', form: 'product/product/ProductForm', api: 'ProductApi',
    read: 'getProduct', write: 'updateProduct', open: ['update', 12],
    row: { id: 12, name: '原物料', categoryId: 2, unitId: 7, status: 0 }, change: { name: '新名称' },
    expected: { id: 12, name: '新名称', categoryId: 2, unitId: 7, status: 0 }
  },
  {
    label: '库存汇总', form: 'stock/stock/StockEditForm', api: 'StockApi',
    read: 'getStock', write: 'updateStock', open: [{ id: 12, productId: 2, warehouseId: 7, count: 2 }],
    row: { id: 12, productId: 2, warehouseId: 7, count: 3.125 }, change: { count: 0 },
    expected: { id: 12, productId: 2, warehouseId: 7, expectedCount: 3.125, count: 0 }
  },
  {
    label: '物料清单', form: 'production/bom-list/BomListEditForm', api: 'ErpBomListApi',
    read: 'get', write: 'update', open: [12],
    row: { id: 12, sourceFid: 'E1', bomNumber: 'B-1', parentMaterialCode: 'P1', childMaterialCode: 'C-01',
      childMaterialName: '零件', childMaterialSpecification: '旧规格', childUnitName: '件', numerator: 1, denominator: 2 },
    change: { childMaterialSpecification: null, numerator: 3 },
    expected: { id: 12, childMaterialCode: 'C-01', childMaterialName: '零件', childMaterialSpecification: null,
      childUnitName: '件', numerator: 3, denominator: 2 }
  },
  {
    label: '即时库存', form: 'production/inventory-list/InventoryListForm', api: 'ErpInventoryListApi',
    read: 'get', write: 'update', open: [12],
    row: { id: 12, editVersion: '原库存版本', quantityText: '123456789123456789.123456', stockOrgNumber: 'ORG',
      stockOrgName: '组织', warehouseNumber: 'W1', warehouseName: '仓库', lotNumber: '9', unitName: '个',
      materialNumber: 'M1', materialName: '原名', materialSpecification: null },
    change: { materialName: '新名' },
    expected: { id: 12, editVersion: '原库存版本', quantity: '123456789123456789.123456',
      stockOrgName: '组织', warehouseName: '仓库', unitName: '个', materialName: '新名', materialSpecification: null }
  }
]

for (const spec of cases) {
  const filename = path.resolve(__dirname, '../../src/views/erp/' + spec.form + '.vue')
  const descriptor = parse(fs.readFileSync(filename, 'utf8'), { filename }).descriptor
  const compiled = compileScript(descriptor, { id: spec.form })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: spec.form,
    compilerOptions: { bindingMetadata: compiled.bindings } })
  assert.deepEqual(template.errors, [])
  const ast = ts.createSourceFile('form.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const script = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')
  const js = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  function mount({ id = 12, fail = false } = {}) {
    const reads = [], writes = [], events = []
    const dependencies = { ...vue, defineExpose() {}, defineOptions() {}, useI18n: () => ({ t: key => key }),
      defineEmits: () => event => events.push(event), useMessage: () => ({ success() {} }),
      CommonStatusEnum: { ENABLE: 0 }, handleTree: rows => rows,
      ProductCategoryApi: { getProductCategorySimpleList: async () => [] },
      ProductUnitApi: { getProductUnitSimpleList: async () => [] },
      [spec.api]: {
        [spec.read]: async key => { reads.push(key); return { ...spec.row, id } },
        [spec.write]: async params => {
          writes.push(JSON.parse(JSON.stringify(params)))
          if (fail) throw new Error('留痕写入失败')
          return true
        }
      }
    }
    const code = js + '\nreturn { open, formRef, model: typeof form === "undefined" ? formData : form,' +
      'visibleRef: typeof visible === "undefined" ? dialogVisible : visible,' +
      'save: typeof submit === "undefined" ? submitForm : submit }'
    const state = new Function(...Object.keys(dependencies), code)(...Object.values(dependencies))
    state.formRef.value = { async validate() {}, resetFields() {}, clearValidate() {} }
    return { ...state, reads, writes, events }
  }
  test(spec.label + '读取所选行，双击保存仅更新一次，保留原身份和小数', async () => {
    const state = mount()
    await state.open(...spec.open)
    assert.deepEqual(state.reads, [12])
    assert.equal(state.visibleRef.value, true)
    Object.assign(state.model.value, spec.change)
    await Promise.all([state.save(), state.save()])
    assert.deepEqual(state.writes, [spec.expected])
    assert.deepEqual(state.events, ['success'])
    assert.equal(state.visibleRef.value, false)
  })
  test(spec.label + '拒绝回填错误行，保存失败保留修改且不发送成功事件', async () => {
    const mismatch = mount({ id: 11 })
    await assert.rejects(mismatch.open(...spec.open), /不匹配|不一致/)
    assert.equal(mismatch.visibleRef.value, false)
    assert.deepEqual(mismatch.writes, [])
    const state = mount({ fail: true })
    await state.open(...spec.open)
    Object.assign(state.model.value, spec.change)
    await assert.rejects(state.save(), /留痕写入失败/)
    assert.equal(state.visibleRef.value, true)
    assert.deepEqual(state.writes, [spec.expected])
    assert.deepEqual(state.events, [])
  })
}
