const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = 'src/views/erp/production/material-list/MaterialListEditForm.vue'
const source = fs.readFileSync(path.resolve(__dirname, '../..', filename), 'utf8')
const { descriptor } = parse(source, { filename })
const compiled = compileScript(descriptor, { id: filename })
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: filename,
  compilerOptions: { bindingMetadata: compiled.bindings } }).errors, [])
const ast = ts.createSourceFile('form.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const script = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')
const js = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const rows = () => [
  { id: 1, productionOrderNo: 'ORDER-A', productionOrderLineNo: 1, childMaterialCode: 'M-A', childMaterialName: 'A', childUnitName: '个', requiredQuantity: 1, numerator: null, denominator: null, demandTime: '2026-12-29 10:00:00', drawingNumber: 'A' },
  { id: 2, productionOrderNo: 'ORDER-B', productionOrderLineNo: 2, childMaterialCode: 'M-B', childMaterialName: 'B', childUnitName: '个', requiredQuantity: 2, numerator: 1, denominator: 2, demandTime: null, drawingNumber: null }
]
function mountForm({ read = async () => rows(), update = async () => true } = {}) {
  const reads = [], writes = [], events = [], notices = []
  const dependencies = { ...vue, defineExpose() {}, defineEmits: () => event => events.push(event),
    useMessage: () => ({ success: value => notices.push(value) }),
    ErpProductionMaterialListApi: {
      getEditDetails: code => { reads.push(code); return read(code) },
      update: data => { writes.push(data); return update(data) }
    } }
  const page = new Function(...Object.keys(dependencies), js + '\nreturn { visible, loading, saving, formRef, form, open, submit }')(...Object.values(dependencies))
  page.formRef.value = { validate: async () => true, clearValidate() {} }
  return { ...page, reads, writes, events, notices }
}
test('修改弹窗按单号读取全部行并保留一单多订单', async () => {
  const page = mountForm()
  await page.open('ERP-BILL-1')
  assert.deepEqual(page.reads, ['ERP-BILL-1'])
  assert.equal(page.form.sourceBillNo, 'ERP-BILL-1')
  assert.deepEqual(page.form.details.map(row => row.productionOrderNo), ['ORDER-A', 'ORDER-B'])
  assert.equal(page.visible.value, true)
  assert.equal(page.loading.value, false)
})
test('按明细ID保存可改字段和清空值，不提交来源或关联字段', async () => {
  const page = mountForm(); await page.open('ERP-BILL-1')
  Object.assign(page.form.details[0], { requiredQuantity: 3, numerator: undefined, denominator: undefined, demandTime: '', drawingNumber: '' })
  await page.submit()
  assert.equal(page.writes.length, 1)
  const data = page.writes[0]
  assert.equal(data.sourceBillNo, 'ERP-BILL-1')
  assert.deepEqual(data.details.map(row => row.id), [1, 2])
  assert.deepEqual(data.details[0], { id: 1, requiredQuantity: 3, numerator: null, denominator: null, demandTime: null, drawingNumber: '' })
  assert.deepEqual(Object.keys(data.details[1]).sort(), ['denominator', 'demandTime', 'drawingNumber', 'id', 'numerator', 'requiredQuantity'].sort())
  assert.equal(page.visible.value, false)
  assert.equal(page.saving.value, false)
  assert.deepEqual(page.events, ['success'])
})
test('保存或留痕失败保留输入并传播错误，不刷新或提示成功', async () => {
  const failure = new Error('修改记录保存失败')
  const page = mountForm({ update: async () => { throw failure } }); await page.open('ERP-BILL-1')
  page.form.details[0].drawingNumber = '待保存'
  await assert.rejects(page.submit(), error => error === failure)
  assert.equal(page.form.details[0].drawingNumber, '待保存')
  assert.equal(page.visible.value, true)
  assert.equal(page.saving.value, false)
  assert.deepEqual(page.events, [])
  assert.deepEqual(page.notices, [])
})
test('只改图号时保留原始需求日期时间戳和空日期', async () => {
  const details = rows()
  details[0].demandTime = new Date(2026, 11, 29, 9, 3, 2).getTime()
  const page = mountForm({ read: async () => details })
  await page.open('ERP-BILL-1')
  page.form.details[0].drawingNumber = 'DRAW-1'
  await page.submit()
  assert.equal(page.writes[0].details[0].demandTime, details[0].demandTime)
  assert.equal(page.writes[0].details[1].demandTime, null)
  assert.match(source, /v-model="row.demandTime"[^>]*value-format="x"/)
})
test('校验与保存期间重复点击仅发送一次请求', async () => {
  let resolve
  const validation = new Promise(done => { resolve = done })
  const page = mountForm(); await page.open('ERP-BILL-1')
  page.formRef.value.validate = () => validation
  const first = page.submit(); await page.submit()
  assert.equal(page.writes.length, 0)
  resolve(true); await first
  assert.equal(page.writes.length, 1)
})
test('读取失败关闭弹窗、清除旧明细且不允许保存', async () => {
  const failure = new Error('单据不存在')
  const page = mountForm({ read: async () => { throw failure } })
  page.form.details = rows()
  await assert.rejects(page.open('OTHER-BILL'), error => error === failure)
  assert.equal(page.visible.value, false)
  assert.equal(page.loading.value, false)
  assert.deepEqual(page.form.details, [])
  await page.submit()
  assert.deepEqual(page.writes, [])
})
test('用料清单隐藏修改入口，保留整单修改记录', () => {
  const pageSource = fs.readFileSync(path.resolve(__dirname, '../../src/views/erp/production/material-list/index.vue'), 'utf8')
  assert.match(pageSource, /<el-table-column label="操作" fixed="right" width="170" align="center">/)
  assert.doesNotMatch(pageSource, /v-hasPermi="\['erp:data-material:operate'\]" link type="primary" @click="editFormRef\?\.open\(row.sourceBillNo\)"/)
  assert.match(pageSource, /<DataSyncEditHistory resource="material" :record-id="row.sourceBillNo" \/>/)
  assert.doesNotMatch(pageSource, /<MaterialListEditForm ref="editFormRef" @success="getList" \/>/)
})
