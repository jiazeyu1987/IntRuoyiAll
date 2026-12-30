const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const read = path => readFileSync(`src/${path}`, 'utf8')
const form = read('views/mes/pro/workorder/WorkOrderForm.vue')
const page = read('views/mes/pro/workorder/index.vue')
function evaluate(source, names, context) {
  const ast = ts.createSourceFile('form.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const code = names.map(name => ast.statements.find(statement => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some(declaration => declaration.name.getText(ast) === name)).getText(ast)).join('\n')
  vm.runInNewContext(ts.transpileModule(`${code}\nObject.assign(exports, { ${names.join(',')} })`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  return context.exports
}
function host(status, error) {
  const calls = { writes: [], events: [], success: [] }
  const context = {
    exports: {}, formRef: vue.ref({ validate: async () => {} }), formLoading: vue.ref(false),
    formType: vue.ref('update'), dialogVisible: vue.ref(true), originalFormData: vue.ref(''),
    formData: vue.ref({ id: '9007199254740993', status, code: 'ERP-001', quantityProduced: 10,
      orderSourceCode: 'KINGDEE:123', name: '订单名称', requestDate: '2026-12-29', remark: undefined }),
    MesProWorkOrderStatusEnum: { PREPARE: 0 },
    ProWorkOrderApi: { updateWorkOrder: async data => { calls.writes.push(data); if (error) throw error } },
    message: { success: value => calls.success.push(value) }, emit: (...args) => calls.events.push(args)
  }
  return { context, calls, ...evaluate(form, ['submitForm'], context) }
}

test('每种状态可保存备注，编制态额外发送名称和日期，生产结果和身份不提交', async () => {
  for (const status of [0, 1, 2, 3, 99]) {
    const h = host(status)
    await h.submitForm()
    const payload = JSON.parse(JSON.stringify(h.calls.writes[0]))
    assert.deepEqual(Object.keys(payload).sort(), status === 0
      ? ['id', 'name', 'remark', 'requestDate'] : ['id', 'remark'])
    assert.equal(payload.remark, null)
    assert.equal(payload.id, '9007199254740993')
    assert.equal(h.context.dialogVisible.value, false)
    assert.equal(h.calls.events[0][0], 'success')
    assert.equal(h.context.formLoading.value, false)
  }
})

test('重复点击只提交一次，失败时保留表单且不报成功', async () => {
  const h = host(2)
  await Promise.all([h.submitForm(), h.submitForm()])
  assert.equal(h.calls.writes.length, 1)
  const failed = host(2, new Error('留痕失败，事务回滚'))
  await assert.rejects(failed.submitForm, /留痕失败/)
  assert.equal(failed.context.dialogVisible.value, true)
  assert.equal(failed.context.formLoading.value, false)
  assert.equal(failed.calls.events.length, 0)
  assert.equal(failed.calls.success.length, 0)
})

test('切换订单后忽略迟到的旧详情，编号不一致或读取失败时关闭弹窗', async () => {
  let resolveFirst
  const first = new Promise(resolve => { resolveFirst = resolve })
  const context = {
    exports: {}, formLoading: vue.ref(false), formType: vue.ref(''), activeTab: vue.ref(''),
    dialogVisible: vue.ref(false), originalFormData: vue.ref(''), formData: vue.ref({}),
    resetForm() { context.formData.value = {} },
    ProWorkOrderApi: { getWorkOrder: async id => {
      if (id === 1) return first
      if (id === 4) throw new Error('读取失败')
      return { id: 2, name: '第二张订单' }
    } }
  }
  const { open } = evaluate(form, ['formOpenRequestSequence', 'open'], context)
  const pending = open('update', 1)
  await open('update', 2)
  resolveFirst({ id: 1, name: '第一张订单' })
  await pending
  assert.equal(context.formData.value.id, 2)
  assert.equal(context.formLoading.value, false)
  await assert.rejects(open('update', 3), /不一致/)
  assert.equal(context.dialogVisible.value, false)
  await assert.rejects(open('update', 4), /读取失败/)
  assert.equal(context.dialogVisible.value, false)
  await assert.rejects(open('update'), /缺少编号/)
})

test('修改成功刷新当前页，保留页码与筛选', async () => {
  const queryParams = { pageNo: 5, listFilters: '保持筛选' }
  let reads = 0
  const handler = evaluate(page, ['handleFormSuccess'], {
    exports: {}, queryParams, getList: async () => { reads++ }
  })
  await handler.handleFormSuccess()
  assert.equal(queryParams.pageNo, 5)
  assert.equal(queryParams.listFilters, '保持筛选')
  assert.equal(reads, 1)
})

test('修改 API 保留显式清空并排除保护字段', async () => {
  const requests = []
  const context = { exports: {}, require: () => ({ default: { put: async request => { requests.push(request) } } }) }
  vm.runInNewContext(ts.transpileModule(read('api/mes/pro/workorder/index.ts'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, context)
  await context.exports.ProWorkOrderApi.updateWorkOrder({ id: '9007199254740993', remark: null,
    code: '不得更改', quantityProduced: 999, status: 2, orderSourceCode: '伪造来源' })
  assert.equal(requests[0].url, '/mes/pro/work-order/update')
  assert.deepEqual(JSON.parse(JSON.stringify(requests[0].data)), { id: '9007199254740993', remark: null })
})

test('工单隐藏修改入口并保留历史，更新界面不挂载BOM编辑', () => {
  assert.match(page, /<el-table-column label="操作" fixed="right" width="170" align="center">/)
  assert.doesNotMatch(page, /v-hasPermi="\['mes:pro-work-order:update'\]" @click="openForm\('update', row.id\)"/)
  assert.match(page, /<DataSyncEditHistory resource="workorder" :record-id="row.id" \/>/)
  assert.match(form, /v-if="formData.id && formType !== 'update'"/)
  for (const source of [form, page]) {
    const descriptor = parse(source).descriptor
    const script = compileScript(descriptor, { id: 'workorder-edit' })
    const template = compileTemplate({ source: descriptor.template.content, filename: 'workorder.vue',
      id: 'workorder-edit', compilerOptions: { bindingMetadata: script.bindings } })
    assert.deepEqual(template.errors, [])
  }
})
