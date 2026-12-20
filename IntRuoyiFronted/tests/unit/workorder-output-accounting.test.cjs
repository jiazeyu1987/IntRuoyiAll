const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { compile, createSSRApp, ref } = vue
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
const dialogStart = source.lastIndexOf('<el-dialog', source.indexOf('v-if="outputDraft"'))
const dialog = compile(source.slice(dialogStart, source.indexOf('</el-dialog>', dialogStart) + '</el-dialog>'.length))

function moduleLoader(file) {
  const js = ts.transpileModule(read(file), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
  }).outputText
  const load = new Function('require', 'exports', js)
  return imports => {
    const exports = {}
    load(name => {
      assert.ok(name in imports, `未提供测试依赖：${name}`)
      return imports[name]
    }, exports)
    return exports
  }
}
const loadApi = moduleLoader('api/mes/pro/workorder/index.ts')
const loadConfirmation = moduleLoader('views/mes/pro/workorder/useOutputConfirmation.ts')
const order = Object.freeze({
  id: 7, code: 'WO-007', batchCode: 'B-007', quantity: 900, quantityProduced: '0.000000',
  outputAccountingStatus: 'PENDING', outputAccountingReason: '未指定计量工序',
  outputConfirmationDecisionId: '009007199254740993123'
})

function host(options = {}) {
  const list = ref([order])
  const loading = ref(false)
  const calls = { writes: [], refresh: 0, success: [], errors: [] }
  const api = loadApi({ '@/config/axios': { put: async request => {
    calls.writes.push(request)
    return options.put ? options.put() : true
  } } })
  const { useOutputConfirmation } = loadConfirmation({
    vue,
    '@/api/mes/pro/workorder': api,
    '@/utils/permission': { checkPermi: permissions => {
      assert.deepEqual(permissions, ['mes:pro-work-order:update'])
      return options.permission !== false
    } },
    '@/utils/errorMessage': { toChineseErrorMessage: text => text },
    '@/hooks/web/useMessage': { useMessage: () => ({
      success: text => calls.success.push(text), error: text => calls.errors.push(text)
    }) }
  })
  const state = useOutputConfirmation(list, loading, async () => {
    calls.refresh++
    if (options.refreshError) throw options.refreshError
    list.value = [{ ...order, outputAccountingStatus: 'RECORDED', outputConfirmationDecisionId: undefined,
      quantityProduced: calls.writes.at(-1).data.quantity }]
    return true
  })
  return { ...state, list, loading, calls }
}

async function display(row, state = host()) {
  const app = createSSRApp({
    setup: () => ({
      ...state,
      isWorkOrderColumnVisible: () => true, getWorkOrderColumnWidthString: () => '110',
      sortColumnAttrs: () => ({}), formatErpListInteger: value => `原格式(${value})`
    }),
    render: column
  })
  app.component('ElTableColumn', (_, { slots }) => slots.default({ row }))
  app.component('ElTooltip', (props, { slots }) => [slots.default(), props.disabled ? '' : props.content])
  app.component('ElTag', (_, { slots }) => slots.default())
  app.component('ElButton', (props, { slots }) => {
    state.open = () => props.onClick({ stopPropagation() {} })
    return slots.default()
  })
  return (await renderToString(app)).replace(/<[^>]*>/g, '').trim()
}

async function renderDialog(state) {
  const app = createSSRApp({ setup: () => state, render: dialog })
  const inputs = []
  const buttons = []
  app.component('ElDialog', (_, { slots }) => [slots.default(), slots.footer()])
  for (const name of ['ElDescriptions', 'ElDescriptionsItem', 'ElForm', 'ElFormItem']) {
    app.component(name, (_, { slots }) => slots.default())
  }
  app.component('ElAlert', props => props.title)
  app.component('ElInput', props => { inputs.push(props); return null })
  app.component('ElButton', (props, { slots }) => { buttons.push(props); return slots.default() })
  return { text: await renderToString(app), inputs, buttons }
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
  const capture = ({ data }) => data
  const { ProWorkOrderApi } = loadApi({ '@/config/axios': { post: capture, put: capture } })
  const row = { id: 7, quantity: 20, outputAccountingStatus: 'PENDING', outputAccountingReason: '部分返工',
    outputConfirmationDecisionId: order.outputConfirmationDecisionId }
  for (const method of ['createWorkOrder', 'updateWorkOrder']) {
    assert.deepEqual(await ProWorkOrderApi[method](row), { id: 7, quantity: 20 })
    assert.equal(row.outputAccountingStatus, 'PENDING')
  }
})

test('只向有更新权限且具备服务端放行决定的待核实零量或空量订单提供入口', async () => {
  for (const quantityProduced of [0, '0.000', null, undefined, '']) {
    assert.match(await display({ ...order, quantityProduced }), /待核实.*人工确认/)
  }
  assert.match(await display({ ...order, outputAccountingStatus: undefined }), /待核实.*人工确认/)
  for (const change of [
    { outputAccountingStatus: 'RECORDED' }, { quantityProduced: '0.000001' }, { quantityProduced: -1 },
    ...[undefined, null, '', '  ', 123].map(outputConfirmationDecisionId => ({ outputConfirmationDecisionId }))
  ]) {
    const row = { ...order, ...change }
    assert.doesNotMatch(await display(row), /人工确认/)
  }
  const denied = host({ permission: false })
  assert.doesNotMatch(await display(order, denied), /人工确认/)
  denied.openOutputConfirmation(order)
  assert.equal(denied.outputDraft.value, undefined)
})

test('点击列入口，核对工单与批次，空白录入，原样传输决定 ID 和精确数量，仅成功后刷新', async () => {
  const h = host()
  h.list.value = [{ id: 1, children: [order] }]
  await display(order, h)
  h.open()
  const { text, inputs, buttons } = await renderDialog(h)
  for (const value of [order.code, order.batchCode, order.outputAccountingReason, '不可重复确认', '已上市放行']) {
    assert.ok(text.includes(value), value)
  }
  assert.deepEqual(inputs.map(input => input.modelValue), ['', ''])
  const quantity = '999999999999999999.123400'
  const evidence = '凭证 123' + '号'.repeat(294)
  inputs[0]['onUpdate:modelValue'](quantity)
  inputs[1]['onUpdate:modelValue'](` \n${evidence}　`)
  await buttons[1].onClick()
  assert.equal(h.calls.writes.length, 1)
  const request = h.calls.writes[0]
  assert.equal(request.url, '/mes/pro/work-order/confirm-output')
  assert.equal(request.skipAuthRefreshReplay, true)
  assert.deepEqual(request.data, { id: order.id, releaseDecisionId: order.outputConfirmationDecisionId, quantity, evidence })
  assert.equal(h.outputDraft.value, undefined)
  assert.equal(h.calls.refresh, 1)
  assert.equal(h.calls.success.length, 1)
  assert.equal(await display(h.list.value[0], h), quantity)
})

function filled(options) {
  const h = host(options)
  h.openOutputConfirmation(order)
  Object.assign(h.outputDraft.value, { quantity: '0.000001', evidence: '单' })
  return h
}

test('拒绝非正十进制、精度溢出和无效凭证，不截断或取整', async () => {
  const h = filled()
  for (const quantity of ['', 1, '0', '0.000000', '-1', '+1', '1e2', '.5', '1.', '1,000', '1.0000001', '1'.repeat(19)]) {
    h.outputDraft.value.quantity = quantity
    await h.submitOutputConfirmation()
    assert.match(h.outputError.value, /成品数量/, String(quantity))
  }
  h.outputDraft.value.quantity = '1'
  for (const evidence of ['', ' 　\n', '凭'.repeat(301)]) {
    h.outputDraft.value.evidence = evidence
    await h.submitOutputConfirmation()
    assert.match(h.outputError.value, /凭证编号/)
  }
  assert.equal(h.calls.writes.length, 0)
})

test('换单不带入旧值，权限撤销、工单变化或放行决定变更后不能提交旧草稿', async () => {
  const other = { ...order, id: 8, code: 'WO-008', batchCode: 'B-008', outputConfirmationDecisionId: '99' }
  const h = filled()
  h.closeOutputConfirmation()
  h.list.value = [other]
  h.openOutputConfirmation(other)
  assert.equal(h.outputDraft.value.code, other.code)
  assert.equal(h.outputDraft.value.quantity, '')
  assert.equal(h.outputDraft.value.evidence, '')
  for (const change of [{ id: 8 }, { batchCode: '变更' }, { outputConfirmationDecisionId: '99' },
    { outputAccountingStatus: 'RECORDED' }, { quantityProduced: 5 }, { revoke: true }]) {
    const options = {}
    const current = filled(options)
    current.list.value = [{ ...order, ...change }]
    if (change.revoke) options.permission = false
    await current.submitOutputConfirmation()
    assert.match(current.outputError.value, /变化/)
    assert.equal(current.calls.writes.length, 0)
  }
})

test('提交时锁定订单、禁止关闭和连点；刷新失败也不会再次开放已确认的旧行', async () => {
  let finish
  const h = filled({ put: () => new Promise(resolve => { finish = resolve }), refreshError: new Error('查询失败') })
  const pending = h.submitOutputConfirmation()
  assert.equal(h.outputBusy.value, true)
  h.closeOutputConfirmation()
  h.openOutputConfirmation({ ...order, id: 8 })
  assert.equal(h.outputDraft.value.id, order.id)
  await h.submitOutputConfirmation()
  assert.equal(h.calls.writes.length, 1)
  finish(true)
  await pending
  assert.match(h.calls.errors[0], /已确认.*列表刷新失败.*查询失败/)
  assert.equal(h.outputBusy.value, false)
  assert.equal(h.canConfirmOutput(order), false)
  assert.equal(h.outputDraft.value, undefined)
})

test('非布尔 true 或接口拒绝都明确提示，保留草稿且不报成功、不刷新', async () => {
  for (const result of [false, 'true', 1, undefined, new Error('该放行决定已失效')]) {
    const h = filled({ put: () => {
      if (result instanceof Error) throw result
      return result
    } })
    await h.submitOutputConfirmation()
    assert.match((await renderDialog(h)).text, result instanceof Error ? /该放行决定已失效/ : /未确认成功/)
    assert.equal(h.outputDraft.value.quantity, '0.000001')
    assert.equal(h.outputBusy.value, false)
    assert.equal(h.calls.success.length, 0)
    assert.equal(h.calls.refresh, 0)
  }
})
