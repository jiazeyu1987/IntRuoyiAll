const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = 'src/views/erp/production/material-list/MaterialListCreateForm.vue'
const source = fs.readFileSync(path.resolve(__dirname, '../..', filename), 'utf8')
const { descriptor } = parse(source, { filename })
const compiled = compileScript(descriptor, { id: filename })
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: filename,
  compilerOptions: { bindingMetadata: compiled.bindings } }).errors, [])
const ast = ts.createSourceFile('form.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const script = ast.statements.filter(node => !ts.isImportDeclaration(node)).map(node => node.getText(ast)).join('\n')
const js = ts.transpileModule(script, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function mountForm(create = async () => 'LOCAL-PML-1') {
  const calls = [], events = [], notices = []
  const dependencies = { ...vue, defineExpose() {}, defineEmits: () => event => events.push(event),
    useMessage: () => ({ success: value => notices.push(value), warning: value => notices.push(value) }),
    ErpProductionMaterialListApi: { create: data => { calls.push(data); return create(data) } } }
  const form = new Function(...Object.keys(dependencies), js + '\nreturn { visible, saving, formRef, form, open, submit }')(...Object.values(dependencies))
  form.formRef.value = { validate: async () => true, clearValidate() {} }
  return { ...form, calls, events, notices }
}
function fill(page) {
  page.visible.value = true
  page.form.productionOrderNo = ' WO-1 '
  Object.assign(page.form.details[0], { childMaterialCode: ' M-1 ', requiredQuantity: 2, demandTime: '2026-12-29 10:00:00' })
}
test('保存真实表单内容后关闭弹窗并通知列表刷新', async () => {
  const page = mountForm(); fill(page)
  await page.submit()
  assert.equal(page.calls.length, 1)
  assert.equal(page.calls[0].productionOrderNo, 'WO-1')
  assert.equal(page.calls[0].details[0].childMaterialCode, 'M-1')
  assert.equal(page.calls[0].details[0].requiredQuantity, 2)
  assert.equal(page.visible.value, false)
  assert.equal(page.saving.value, false)
  assert.deepEqual(page.events, ['success'])
})
test('服务端保存失败保留表单且传播错误，不报告成功', async () => {
  const failure = new Error('物料不存在')
  const page = mountForm(async () => { throw failure }); fill(page)
  await assert.rejects(page.submit(), error => error === failure)
  assert.equal(page.visible.value, true)
  assert.equal(page.saving.value, false)
  assert.equal(page.form.details[0].childMaterialCode, ' M-1 ')
  assert.deepEqual(page.events, [])
  assert.deepEqual(page.notices, [])
})
test('校验期间重复点击仅提交一次', async () => {
  let resolve
  const validation = new Promise(done => { resolve = done })
  const page = mountForm(); fill(page)
  page.formRef.value.validate = () => validation
  const first = page.submit()
  await page.submit()
  assert.equal(page.calls.length, 0)
  resolve(true); await first
  assert.equal(page.calls.length, 1)
})
test('重复物料先提示，不发送创建请求', async () => {
  const page = mountForm(); fill(page)
  page.form.details.push({ ...page.form.details[0], childMaterialCode: 'm-1' })
  await page.submit()
  assert.equal(page.calls.length, 0)
  assert.equal(page.visible.value, true)
  assert.equal(page.saving.value, false)
  assert.deepEqual(page.events, [])
  assert.equal(page.notices.length, 1)
})
