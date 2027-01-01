const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { computed, ref } = require('vue')
const read = name => fs.readFileSync(path.join(__dirname, '../..', name), 'utf8')
const transpile = source => ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const display = require('../helpers/load-chinese-errors.cjs')()

for (const [file, binding, field, original, shown] of [
  ['product/category/ProductCategoryForm.vue', 'categoryNameDisplay', 'name', 'Kingdee Imported Stock Product', '库存产品'],
  ['product/category/ProductCategoryForm.vue', 'categoryCodeDisplay', 'code', 'KINGDEE_STOCK_PRODUCT', 'STOCK_PRODUCT'],
  ['stock/warehouse/WarehouseForm.vue', 'remarkDisplay', 'remark', 'Kingdee warehouse ERP-1', '仓库 ERP-1'],
  ['product/product/ProductForm.vue', 'remarkDisplay', 'remark', 'Kingdee imported item', '导入物料']
]) {
  test(file + ' ' + field + ' only changes the original value after actual input', () => {
    const source = read('src/views/erp/' + file)
    assert.ok(source.includes('v-model="' + binding + '"'))
    const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
    const ast = ts.createSourceFile(file, script, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
    const declaration = ast.statements.find(statement => statement.declarationList?.declarations.some(item => item.name.text === binding))
    assert.ok(declaration)
    const formData = ref({ [field]: original })
    const value = new Function('computed', 'formData', ...Object.keys(display), transpile(declaration.getText(ast) + '; return ' + binding))(
      computed, formData, ...Object.values(display)
    )
    assert.equal(value.value, shown)
    assert.equal(formData.value[field], original)
    value.value = shown
    assert.equal(formData.value[field], original)
    value.value = '用户输入 ERP-1'
    assert.equal(formData.value[field], '用户输入 ERP-1')
    assert.equal(value.value, '用户输入 ERP-1')
    formData.value = { [field]: undefined }
    assert.equal(value.value, '')
    assert.equal(formData.value[field], undefined)
    value.value = ''
    assert.equal(formData.value[field], undefined)
  })
}

test('system defaults are localized without changing custom categories, notes or order numbers', () => {
  assert.equal(display.businessCategoryName('金蝶同步产品'), '产品')
  assert.equal(display.businessRecordRemark('Kingdee K3Cloud production order: ERP-1'), '生产订单：ERP-1')
  assert.equal(display.businessCategoryCode('ERP-1'), 'ERP-1')
  assert.equal(display.businessCategoryName('Kingdee customer category'), 'Kingdee customer category')
  assert.equal(display.businessRecordRemark('用户备注 Kingdee ERP-1'), '用户备注 Kingdee ERP-1')
})

test('run history and errors keep the failure details and original receipt', () => {
  assert.equal(display.businessDisplayText('已取得来源及同步执行锁'), '已取得来源及更新执行锁')
  const msg = 'Kingdee K3Cloud生产订单请求失败：ERP-1 缺少批次号'
  const response = { msg }
  const err = display.localizeRequestError({ message: msg, response: { data: response } })
  assert.equal(err.message, '外部系统生产订单请求失败：ERP-1 缺少批次号')
  assert.equal(err.originalMessage, msg)
  assert.equal(err.originalResponseData, response)
  assert.equal(response.msg, msg)
  assert.equal(display.toChineseErrorMessage('批次状态同步失败'), '批次状态同步失败')
})
