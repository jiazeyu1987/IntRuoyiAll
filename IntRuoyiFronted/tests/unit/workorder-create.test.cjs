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
  const ast = ts.createSourceFile('source.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const code = names.map(name => ast.statements.find(statement => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some(declaration => declaration.name.getText(ast) === name)).getText(ast)).join('\n')
  vm.runInNewContext(ts.transpileModule(`${code}\nObject.assign(exports, { ${names.join(',')} })`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  return context.exports
}

test('正式新建 API 只发送人工可填写字段，不发送外部身份或业务结果', async () => {
  const writes = []
  const context = { exports: {}, require: name => {
    assert.equal(name, '@/config/axios')
    return { default: { post: async request => { writes.push(request); return '9007199254740993' } } }
  } }
  vm.runInNewContext(ts.transpileModule(read('api/mes/pro/workorder/index.ts'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, context)
  const result = await context.exports.ProWorkOrderApi.createWorkOrder({
    code: 'WO-001', name: '正式订单', type: 1, orderSourceType: 2,
    productId: '9007199254740995', quantity: 10, requestDate: '2026-12-29',
    id: 7, parentId: 8, orderSourceCode: 'LOCAL_TEST_RUN:BAD', status: 2,
    quantityProduced: 100, quantityScheduled: 100, tenantId: 9, erpFid: 'ERP-1'
  })
  assert.equal(result, '9007199254740993')
  assert.equal(writes[0].url, '/mes/pro/work-order/create')
  assert.deepEqual(JSON.parse(JSON.stringify(writes[0].data)), {
    code: 'WO-001', name: '正式订单', type: 1, orderSourceType: 2,
    productId: '9007199254740995', parentId: 8, quantity: 10, requestDate: '2026-12-29'
  })
})

function submitHost(error) {
  const calls = { validated: 0, writes: 0, success: 0, events: [] }
  const context = {
    exports: {}, formRef: vue.ref({ validate: async () => { calls.validated++ } }),
    formLoading: vue.ref(false), formType: vue.ref('create'), formData: vue.ref({ code: 'WO-001' }),
    dialogVisible: vue.ref(true), message: { success: () => { calls.success++ } },
    emit: (...args) => calls.events.push(args),
    ProWorkOrderApi: { createWorkOrder: async () => { calls.writes++; if (error) throw error; return '9007199254740993' } }
  }
  return { context, calls, ...evaluate(form, ['submitForm'], context) }
}

test('正式保存成功关闭弹窗，并让首页重新读取真实列表', async () => {
  const host = submitHost()
  await host.submitForm()
  assert.equal(host.calls.validated, 1)
  assert.equal(host.calls.writes, 1)
  assert.equal(host.context.dialogVisible.value, false)
  assert.equal(host.context.formData.value.id, undefined)
  assert.equal(host.context.formLoading.value, false)
  const queryParams = { pageNo: 4, listFilters: '保留筛选' }
  let refreshed = 0
  const handlers = evaluate(page, ['handleFormSuccess'], {
    exports: {}, queryParams, getList: async () => { refreshed++; assert.equal(queryParams.pageNo, 1) }
  })
  assert.equal(host.calls.events[0][0], 'success')
  await handlers.handleFormSuccess(host.calls.events[0][1])
  assert.equal(refreshed, 1)
  assert.equal(queryParams.listFilters, '保留筛选')
})

test('创建接口拒绝时保留表单，不提示成功或触发刷新', async () => {
  const host = submitHost(new Error('产品不存在'))
  await assert.rejects(host.submitForm, /产品不存在/)
  assert.equal(host.context.dialogVisible.value, true)
  assert.equal(host.context.formLoading.value, false)
  assert.equal(host.calls.success, 0)
  assert.equal(host.calls.events.length, 0)
})

test('产品选择仅查询获授权的产品分页，不依赖物料分类查询', async () => {
  const requests = []
  const handlers = evaluate(form, ['productOptions', 'productOptionsLoading', 'productOptionsRequest',
    'loadProductOptions', 'handleProductSelectVisible'], {
    ...vue, exports: {}, CommonStatusEnum: { ENABLE: 0 },
    MdItemApi: { getItemPage: async request => { requests.push(request); return { list: [{ id: 5, name: '产品' }] } } }
  })
  await handlers.handleProductSelectVisible(true)
  await handlers.loadProductOptions(' 产品 ')
  assert.equal(requests.length, 2)
  assert.equal(requests[1].name, '产品')
  assert.equal(requests[1].status, 0)
  assert.equal(handlers.productOptions.value[0].id, 5)
  assert.equal(handlers.productOptionsLoading.value, false)
  assert.doesNotMatch(form, /MdItemSelect|MdItemType/)
})

test('新建表单与列表均可编译', () => {
  for (const source of [form, page]) {
    const descriptor = parse(source).descriptor
    const script = compileScript(descriptor, { id: 'workorder-create' })
    const template = compileTemplate({ source: descriptor.template.content, filename: 'workorder.vue',
      id: 'workorder-create', compilerOptions: { bindingMetadata: script.bindings } })
    assert.deepEqual(template.errors, [])
  }
})
