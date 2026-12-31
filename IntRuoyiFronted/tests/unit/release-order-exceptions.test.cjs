const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')
const { ElAlert } = require('element-plus')

function page(file) {
  const filename = path.resolve(__dirname, '../../src/views/mes/pro', file)
  const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'), { filename })
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: file })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: file,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  return descriptor
}
const pqc = page('production-release/PqcProductionReleasePage.vue')
const market = page('edhr-batch/BatchExecutionListPage.vue')
const history = page('edhr-batch/BatchExecutionActiveOrderDetailPage.vue')
const trace = page('edhr-release/ReleasePage.vue')
const issues = [
  { code: 'DEVIATION_OPEN', message: '偏差 A 待复核' },
  { code: 'DEVIATION_OPEN', message: '偏差 <B> 待复核' }
]

const transpile = source => ts.transpileModule(source, { compilerOptions: {
  module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
} }).outputText

const formatter = {}
const formatterFile = path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/formatCompletionException.ts')
Function('exports', transpile(fs.readFileSync(formatterFile, 'utf8')))(formatter)

function exceptionComponent(listTemplate = ({ rows }, { slots }) => slots.table({ rows })) {
  const descriptor = page('production-release/components/ReleaseOrderExceptions.vue')
  const script = compileScript(descriptor, { id: 'exceptions', inlineTemplate: true })
  const exports = {}
  Function('exports', 'require', transpile(script.content))(exports, name => {
    if (name === '@/components/UnifiedListTemplate/index.vue') return { default: listTemplate }
    if (name === '../../processpool/components/formatCompletionException') return formatter
    return require(name)
  })
  return {
    ...exports.default,
    components: {
      ElAlert,
      ElTable: ({ data }, { slots }) => vue.h('table', [data.map(item => item.message), slots.default()]),
      ElTableColumn: ({ label }) => vue.h('th', label)
    }
  }
}

test('清单保留同类异常的每条记录，不显示原始标识，不提供放行操作', async () => {
  const component = exceptionComponent()
  const render = orderExceptions => renderToString(vue.createSSRApp(component, { orderExceptions }))
  for (const value of [undefined, []]) assert.doesNotMatch(await render(value), /完工异常|role="alert"/)
  const html = await render(issues)
  assert.match(html, /异常说明/)
  assert.doesNotMatch(html, /完工异常清单|随单|role="alert"/)
  assert.equal(html.match(/还有偏差未关闭/g).length, 2)
  assert.doesNotMatch(html, /DEVIATION_OPEN|偏差 A|<B>|<button|<input/)
})

test('完工异常清单只显示中文说明和工序名，不显示编号、百分比、条数或序号', async () => {
  const orderExceptions = [
    { code: 'ROUTE_VERSION_CHANGED', message: '生产时路线版本ID 2123251871393554492；当前启用版本ID：2123251871393554519。请复核版本差异。' },
    { code: 'PRODUCTION_INCOMPLETE', message: '生产复核进度 6.666666%，按实际数量提交。' },
    { code: 'PQC_INCOMPLETE', message: '检验进度 0%，尚有必检内容未完成。' },
    { code: 'LOSS_SOURCE_NOT_FORMED', message: '精洗工序（ROUTE_PROCESS #2123251871435498162）：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。' },
    { code: 'LOSS_SOURCE_NOT_FORMED', message: '组装 I 工序（ROUTE_PROCESS #2123251871435498165）：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。' }
  ]
  const original = structuredClone(orderExceptions)
  const html = await renderToString(vue.createSSRApp(exceptionComponent(), { orderExceptions }))
  const text = html.replace(/<[^>]*>/g, '')
  assert.match(text, /工艺版本与当前版本不同.*核对实际完成数量.*必检项目未完成.*精洗工序：.*损耗待核实.*组装工序：.*损耗待核实/s)
  assert.doesNotMatch(text, /[A-Za-z0-9_#%％]|编码|编号/)
  assert.doesNotMatch(html, /<ol\b|<code\b/)
  assert.deepEqual(orderExceptions, original)
})

test('缺报损耗保留正式工序名中的罗马数字，区分同名阶段且隐藏来源编号', async () => {
  const stages = ['组装Ⅰ工序', '组装Ⅱ工序', '组装Ⅲ工序', '硅化Ⅰ工序', '硅化Ⅱ工序', '硅化Ⅲ工序']
  const orderExceptions = stages.map(name => ({
    code: 'LOSS_SOURCE_NOT_FORMED',
    message: `${name}（ROUTE_PROCESS #2123251871435498165）：缺少已复核的生产反馈，损耗待核实。`
  }))
  const html = await renderToString(vue.createSSRApp(exceptionComponent(), { orderExceptions }))
  const text = html.replace(/<[^>]*>/g, '')
  for (const stage of stages) assert.ok(text.includes(stage + '：缺少已复核的报工记录'), stage)
  assert.doesNotMatch(text, /[A-Za-z0-9_#%％]|编码|编号/)
})

test('生产放行详情的异常页签保留计数和分页表格，去掉清单标题、提示和筛选区', async () => {
  const panel = page('processpool/components/ActiveOrderSubmissionDetailPanel.vue')
  const pane = panel.template.content.match(/<el-tab-pane\s+[^>]*name="orderExceptions"[\s\S]*?<\/el-tab-pane>/)[0]
  const countExpression = panel.scriptSetup.content.match(/const exceptionCount = ([\s\S]*?)\nwatch\(exceptionCount/)[1]
  const count = Function('computed', 'props', 'conditionalTabErrors', `return ${countExpression}`)
  const component = exceptionComponent(({ rows, ...options }, { slots }) => {
    assert.equal(options['show-query-form'], false)
    assert.equal(options['show-column-settings'], false)
    assert.deepEqual(rows.map(row => row.index), [1, 2])
    return slots.table({ rows: rows.slice(1) })
  })
  const render = (orderExceptions, conditionalTabErrors = [], orderExceptionsError = '') => renderToString(vue.createSSRApp({
    template: pane, setup: () => ({ orderExceptions, conditionalTabErrors, orderExceptionsError,
      exceptionCount: count(vue.computed, { orderExceptions, orderExceptionsError }, vue.ref(conditionalTabErrors)) }),
    components: {
      ElAlert,
      ReleaseOrderExceptions: component,
      ElTabPane: ({ label }, { slots }) => vue.h('section', [label, slots.default()])
    }
  }))
  for (const empty of [undefined, []]) assert.doesNotMatch(await render(empty), /异常|<section/)
  const html = await render(issues)
  assert.match(html, /异常（2）.*还有偏差未关闭.*异常说明/s)
  assert.doesNotMatch(html, /完工异常清单|随单|人工复核和签名/)
  assert.equal(html.match(/还有偏差未关闭/g).length, 1)
  assert.doesNotMatch(html, /序号/)
  assert.doesNotMatch(html, /异常编码|DEVIATION_OPEN|偏差 A|<ol|role="alert"/)
  const failures = ['偏差查询失败：无权限', '补正历史查询失败：超时', '更正记录查询失败：超时']
  const onlyErrors = await render(undefined, failures)
  assert.match(onlyErrors, /异常（3）.*偏差查询失败：无权限.*补正历史查询失败：超时.*更正记录查询失败：超时/s)
  assert.doesNotMatch(onlyErrors, /重新加载|随单|完工异常清单/)
  const traceError = '完工异常清单读取失败：放行事务与当前批次或活跃订单不一致。'
  assert.match(await render(undefined, [], traceError), /异常（1）.*完工异常清单读取失败/s)
  assert.match(await render(undefined, failures, traceError), /异常（4）.*完工异常清单读取失败.*更正记录查询失败/s)
  const loss = { code: 'LOSS_SOURCE_NOT_FORMED', message: '精洗工序（ROUTE_PROCESS #2123251871435498162）：待核实（缺少反馈）' }
  const mixed = await render([issues[0], loss], failures)
  assert.match(mixed, /异常（5）.*精洗工序：缺少已复核的报工记录，损耗待核实/s)
  assert.doesNotMatch(mixed, /异常编码|LOSS_SOURCE_NOT_FORMED|ROUTE_PROCESS|2123251871435498162|重新加载/)
  assert.match(loss.message, /ROUTE_PROCESS/)
})

test('异常清单只在生产放行、驳回、作废和批记录详情的异常页签中展示', () => {
  const voided = page('edhr-batch/BatchVoidedPage.vue')
  for (const view of [pqc, voided]) {
    assert.match(view.template.content, /<ActiveOrderSubmissionDetailPanel[^>]*:order-exceptions="orderDetail\?\.orderExceptions"/)
  }
  assert.match(pqc.template.content, /<el-tab-pane\s+v-if="rejectedDecision.orderExceptions\?\.length"[^>]*>\s*<ReleaseOrderExceptions :order-exceptions="rejectedDecision\.orderExceptions"/)
  assert.match(history.template.content, /<ActiveOrderSubmissionDetailPanel[^>]*:order-exceptions="orderExceptions"[^>]*:order-exceptions-error="orderExceptionsError"/)
  assert.match(page('edhr-batch/BatchRecordHistoryPage.vue').scriptSetup.content, /releaseTransactionId: batch.releaseTransactionId/)
})

test('已签资料、检查项、不予放行和撤回弹窗不显示清单，保留错误提示和处置操作', () => {
  const negative = page('production-release/components/MarketReleaseNegativeDecision.vue')
  for (const view of [trace, negative]) {
    assert.doesNotMatch(view.template.content, /ReleaseOrderExceptions|orderExceptions|完工异常清单/)
    assert.doesNotMatch(view.scriptSetup.content, /useMarketReleaseTraceExceptions|ReleaseOrderExceptions/)
  }
  assert.match(trace.template.content, /v-if="signedDossierError"/)
  assert.match(trace.template.content, /v-if="actionError"/)
  assert.match(trace.template.content, /label="失败原因"/)
  assert.match(negative.template.content, /:confirm-action="submit"[\s\S]*v-if="error"[\s\S]*<template #footer[\s\S]*@click="confirm"/)
  assert.match(pqc.template.content, /@click="openNonconformanceReview\(row\)"/)
  assert.match(market.template.content, /<MarketReleaseNegativeDecision/)
})

// Execute the page's own state and opening functions without mounting unrelated workbench controls.
function setup(view, names, dependencies) {
  const ast = ts.createSourceFile('page.ts', view.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const source = ast.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
    .map(s => s.getText(ast)).join('\n')
  const env = {
    ref: vue.ref, reactive: vue.reactive, route: { fullPath: '/release' },
    approvalInvalidation: { syncSession: () => ({ key: 'session' }), isCurrent: () => true },
    resolveErrorMessage: e => e.message, ...dependencies
  }
  return Function(...Object.keys(env), `${transpile(source)};return {${names.join(',')}}`)(...Object.values(env))
}
const common = ['releaseForm', 'releaseDialogVisible', 'releaseError', 'openReleaseDialog']
const row = { applicationId: '9007199254740993', pqcReleaseWorkTaskId: '12', version: 1,
  viewStatus: 'PENDING', applicationStatus: 'PQC_RELEASE_PENDING' }
function pqcDialog(read, readPage = async () => ({ list: [row], total: 1 }), signing = {}) {
  const route = { fullPath: '/pqc', query: { applicationId: row.applicationId, workTaskId: '12', releaseMode: 'approval' } }
  return setup(pqc, [...common, 'releaseDialogGeneration', 'releaseRequestScopeKey', 'isExactPositiveId',
    'captureReleaseContext', 'submitRelease', 'selectedRow', 'releaseSubmitting', 'releaseResult', 'releaseOutcomeUncertain', 'resetReleaseDialog',
    'readPqcReleaseRouteContext', 'openPqcReleaseFromRoute', 'requirePqcReleaseAuthority', 'getList',
    'queryParams', 'list', 'total', 'activeView', 'loading', 'loadError', 'pqcReleaseRouteGeneration',
    'detailRequestSequence', 'listRequestSequence', 'listReturnState', 'selectReleaseForApproval'], {
    route, userStore: { permissions: new Set(['*:*:*']) }, clearOrderDetail() {}, releaseRequestStates: new Map(),
    navigatePqcReleaseSelection: () => false, PQC_RELEASE_VIEW_PENDING: 'PENDING', getPqcProductionRelease: read,
    PQC_RELEASE_VIEW_COMPLETED: 'COMPLETED', getPqcProductionReleasePage: readPage, releaseFields: { capture: () => ({}) }, ...signing
  })
}

test('PQC 双签完成后打开旧任务只返回列表，不再弹签名框', async () => {
  let returned = 0
  const h = pqcDialog(async () => ({ ...row, status: row.applicationStatus }),
    async () => ({ list: [{ ...row, viewStatus: 'SIGNATURE_FLOW_COMPLETED' }], total: 1 }),
    { handleDetailBack: async () => { returned++ } })
  await h.openPqcReleaseFromRoute()
  assert.equal(returned, 1, h.loadError.value)
  assert.equal(h.releaseDialogVisible.value, false)
  assert.equal(h.list.value.length, 0)
})

test('PQC 已处理页在原状态列区分双签结束和正式放行', () => {
  const { resolveStatusLabel } = setup(pqc, ['resolveStatusLabel'], {
    PQC_RELEASE_VIEW_PENDING: 'PENDING', PQC_RELEASE_VIEW_RELEASED: 'RELEASED',
    PQC_RELEASE_VIEW_VOIDED: 'VOIDED', PQC_RELEASE_VIEW_REWORKED: 'REWORKED',
    PQC_RELEASE_VIEW_CONCESSION_RELEASED: 'CONCESSION_RELEASED'
  })
  assert.equal(resolveStatusLabel({ ...row, viewStatus: 'SIGNATURE_FLOW_COMPLETED' }), '流程结束')
  assert.equal(resolveStatusLabel({ ...row, viewStatus: 'RELEASED' }), '已放行')
  assert.equal(resolveStatusLabel(row), '待放行')
})

test('PQC 切换放行页签只查询当前列表，保留当前列表的分页总数', async () => {
  const calls = []
  const h = pqcDialog(assert.fail, async query => {
    calls.push(query.viewStatus)
    return query.viewStatus === 'PENDING' ? { list: [row], total: 17 } : { list: [], total: 0 }
  })
  const views = ['PENDING', 'PRODUCTION_RELEASED', 'COMPLETED']
  for (const view of views) {
    h.activeView.value = view
    await h.getList()
    assert.equal(h.total.value, view === 'PENDING' ? 17 : 0)
    assert.deepEqual(h.list.value, view === 'PENDING' ? [row] : [])
  }
  assert.deepEqual(calls, views)
})

test('生产放行确认弹窗不显示异常清单，保留错误提示、签名和放行按钮', async () => {
  const dialog = pqc.template.content.match(/<ElectronicSignatureDialog\b[^>]*data-pqc-production-release-dialog[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
  assert.match(dialog, /\stitle="确认生产放行"/)
  assert.doesNotMatch(dialog, /仅流程签署|ReleaseOrderExceptions|orderExceptions|完工异常清单/)
  assert.match(dialog, /:confirm-action="submitRelease"[\s\S]*v-if="releaseError"[\s\S]*<template #footer[\s\S]*@click="confirm"/)
  const action = dialog.match(/data-pqc-production-release-confirm[^>]*>([\s\S]*?)<\/el-button>/)[1]
  const render = signatureFlow => renderToString(vue.createSSRApp({
    template: '<button>' + action + '</button>',
    setup: () => ({ selectedRow: { signatureFlow } })
  }))
  const signing = await render({ exceptions: issues })
  assert.doesNotMatch(signing, /确认放行/)
  assert.match(signing, /确认流程签名/)
  assert.match(await render(undefined), /确认放行/)
})

test('生产放行完成时保留订单号和批次号，回执只写下一步', () => {
  const dialog = pqc.template.content.match(/<ElectronicSignatureDialog\b[^>]*data-pqc-production-release-dialog[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
  assert.match(dialog, /label="订单号"[\s\S]*?selectedRow\.workOrderCode/)
  assert.match(dialog, /label="批次号"[\s\S]*?selectedRow\.batchCode/)
  const result = dialog.match(/<el-result v-if="releaseResult"[\s\S]*?<\/el-result>/)[0]
  assert.match(result, /title="生产放行完成"/)
  assert.match(result, /已提交上市放行。/)
  assert.doesNotMatch(result, /批次执行|batchExecutionId|申请编号|applicationId/)
})

test('PQC 每次打开都核对申请和任务，不把异常清单传入签名弹窗，不自动签名', async () => {
  const reads = []
  const h = pqcDialog(async id => {
    reads.push(id)
    return { ...row, status: row.applicationStatus, orderExceptions: reads.length === 1 ? issues : undefined }
  })
  await h.openPqcReleaseFromRoute()
  assert.deepEqual(h.selectedRow.value, row)
  assert.equal(h.releaseDialogVisible.value, true)
  assert.equal(h.releaseResult.value, undefined)
  assert.equal(h.releaseForm.signaturePassword, '')
  h.selectReleaseForApproval(row)
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(reads, [row.applicationId, row.applicationId])
  assert.deepEqual(h.selectedRow.value, row)
  assert.equal(h.releaseDialogVisible.value, true)
})

test('PQC 申请任务不符或读取失败不进入签批；旧响应不能覆盖新申请', async () => {
  const first = Promise.withResolvers()
  let reads = 0
  const h = pqcDialog(async () => {
    if (++reads === 1) return first.promise
    if (reads === 2) return { ...row, pqcReleaseWorkTaskId: '13', orderExceptions: issues }
    throw Error('申请详情读取失败')
  })
  const pending = h.openPqcReleaseFromRoute()
  await h.openPqcReleaseFromRoute()
  first.resolve({ ...row, status: row.applicationStatus, orderExceptions: issues })
  await pending
  assert.match(h.loadError.value, /不一致/)
  assert.equal(h.selectedRow.value, undefined)
  await h.openPqcReleaseFromRoute()
  assert.match(h.loadError.value, /申请详情读取失败/)
  assert.equal(h.releaseDialogVisible.value, false)
})

function marketDialog(read, signing = {}) {
  const context = { batchExecutionId: '31', activeOrderId: '10', releaseTransactionId: '41',
    workOrderId: '61', workOrderCode: 'WO61', batchCode: 'LOT31', version: 1,
    releaseApprovalWorkTaskId: '51', releaseStatus: 'PENDING_APPROVAL' }
  return setup(market, [...common, 'marketReleaseRouteGeneration', 'marketReleaseWrites', 'releaseResultUncertain',
    'readMarketReleaseTarget', 'matchesMarketReleaseTarget', 'loadMarketReleasePreview',
    'uncertainPrepareId', 'confirmedMarketReceipt', 'marketReleaseWriteScope', 'resetMarketReleaseDialog',
    'releaseContext', 'releasePreview', 'marketRehearsal', 'releaseContextLoading', 'releaseLoading', 'releaseCompletedReadOnly',
    'releaseTransactionMissing', 'selectedReleaseBatch', 'releaseAccessError',
    'releaseNegativeBusy', 'list', 'submitRelease'], {
    releaseNegativeUncertain: vue.ref(false), releaseFields: { capture: () => ({}) }, ...signing,
    createSecureUuid: require('node:crypto').randomUUID, getEdhrRelease: async id => ({ ...context, ...await read(id) }),
    getEdhrReleasePage: async () => ({ list: [context] }),
    getApprovalReviewPreview: async () => require('../helpers/market-release-preview.cjs')(context, 'p')
  })
}

test('上市放行确认弹窗不显示异常清单，保留错误提示、签名和放行按钮', async () => {
  const dialog = market.template.content.match(/<ElectronicSignatureDialog\b[^>]*title="上市放行确认"[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
  const title = dialog.match(/<h2>.*?<\/h2>/)[0]
  assert.doesNotMatch(dialog, /ReleaseOrderExceptions|orderExceptions|完工异常清单/)
  assert.match(dialog, /:confirm-action="submitRelease"[\s\S]*v-if="releaseAccessError \|\| releaseError"[\s\S]*<template #footer[\s\S]*@click="confirm"/)
  const action = dialog.match(/@click="confirm"[^>]*>([\s\S]*?)<\/el-button>/)[1]
  const render = marketRehearsal => renderToString(vue.createSSRApp({
    template: title + '<button>' + action + '</button>',
    setup: () => ({ marketRehearsal })
  }))
  const signing = await render({ exceptions: issues })
  assert.match(signing, /<h2>上市放行确认<\/h2>.*确认流程签名/s)
  assert.doesNotMatch(signing, /不可出货|确认上市放行/)
  assert.match(await render(undefined), /<h2>上市放行确认<\/h2>.*确认上市放行/s)
})

test('上市放行列表和通知都按事务号读取详情，保留异常记录和签署预览，失败不开放签署', async () => {
  const reads = []
  const h = marketDialog(async query => {
    reads.push(query)
    if (reads.length === 3) throw Error('批次详情失败')
    return { orderExceptions: reads.length === 1 ? issues : [] }
  })
  const batch = { id: 31, activeOrderId: 10, releaseTransactionId: 41,
    workOrderId: 61, workOrderCode: 'WO61', batchCode: 'LOT31' }
  await h.openReleaseDialog(batch)
  assert.equal(h.releaseDialogVisible.value, true)
  assert.deepEqual(h.releaseContext.value.orderExceptions, issues)
  assert.equal(h.releasePreview.value.prepareId, 'p')
  await h.openReleaseDialog(batch, { batchExecutionId: '31', releaseTransactionId: '41', workTaskId: '51' })
  assert.deepEqual(h.releaseContext.value.orderExceptions, [])
  assert.equal(h.releaseContext.value.releaseStatus, 'PENDING_APPROVAL')
  assert.equal(h.marketReleaseWrites.size, 0)
  await h.openReleaseDialog(batch)
  assert.equal(h.releasePreview.value, undefined)
  assert.match(h.releaseError.value, /批次详情失败/)
  assert.deepEqual(reads, ['41', '41', '41'])
})

test('上市放行事务、批次或任务与列表不符时，不加载错误的事务或准备签署', async () => {
  for (const field of ['releaseTransactionId', 'batchExecutionId', 'releaseApprovalWorkTaskId']) {
    const h = marketDialog(async () => ({ [field]: '99', orderExceptions: issues }))
    await h.openReleaseDialog({ id: 31 })
    assert.match(h.releaseError.value, /不一致/)
    assert.equal(h.releaseContext.value, undefined)
    assert.equal(h.releasePreview.value, undefined)
  }
})

test('追溯只读当前放行事务，切换批次丢弃旧响应，身份错误明确提示', async () => {
  const file = path.resolve(__dirname, '../../src/views/mes/pro/production-release/useMarketReleaseTraceExceptions.ts')
  const api = {}
  const first = Promise.withResolvers()
  const props = vue.reactive({ releaseTransactionId: '41', batchExecutionId: '1', activeOrderId: 10 })
  const read = async id => id === '41' ? first.promise : {
    releaseTransactionId: id, batchExecutionId: '2', activeOrderId: '20', orderExceptions: issues
  }
  Function('exports', 'require', transpile(fs.readFileSync(file, 'utf8')))(api, name => {
    if (name === '@/api/mes/pro/edhr/release') return { getEdhrRelease: read }
    if (name === '@/utils/errorMessage') return { toChineseErrorMessage: text => text }
    return require(name)
  })
  const scope = vue.effectScope()
  const enabled = vue.ref(true)
  const state = scope.run(() => api.useMarketReleaseTraceExceptions(() => enabled.value ? { ...props } : undefined))
  Object.assign(props, { releaseTransactionId: '42', batchExecutionId: '2', activeOrderId: 20 })
  await vue.nextTick()
  first.resolve({ releaseTransactionId: '41', batchExecutionId: '1', activeOrderId: 10 })
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(state.orderExceptions.value, issues)
  props.activeOrderId = 30
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(state.orderExceptions.value, undefined)
  assert.match(state.error.value, /不一致/)
  enabled.value = false
  await vue.nextTick()
  assert.equal(state.error.value, '')
  assert.equal(state.orderExceptions.value, undefined)
  scope.stop()
})

function signingModule(transport) {
  const file = path.resolve(__dirname, '../../src/api/mes/pro/productionRelease/rehearsal.ts')
  const api = {}
  Function('exports', 'require', transpile(fs.readFileSync(file, 'utf8')))(api, () => ({ default: transport }))
  return { ...api, message: { success() {} } }
}

test('旧签名不覆盖待放行按钮，上市放行仍须读取正式事务和预览', async () => {
  const legacy = { productionSignatureId: '101', marketSignatureId: '102', exceptions: [] }
  const h = pqcDialog(async () => ({ ...row, status: row.applicationStatus, orderExceptions: issues }),
    async () => ({ list: [{ ...row, rehearsal: legacy }], total: 1 }))
  await h.openPqcReleaseFromRoute()
  assert.equal(h.releaseDialogVisible.value, true, h.loadError.value)
  assert.equal(h.selectedRow.value.signatureFlow, undefined)
  assert.equal(h.releaseResult.value, undefined)
  const next = marketDialog(async () => ({ orderExceptions: issues }))
  const batch = { id: 31, workOrderId: 61, workOrderCode: 'WO61', batchCode: 'LOT31', releaseRehearsal: legacy }
  await next.openReleaseDialog(batch)
  assert.equal(next.releasePreview.value, undefined)
  assert.match(next.releaseError.value, /不一致/)
  await next.openReleaseDialog({ ...batch, releaseTransactionId: 41 })
  assert.equal(next.releasePreview.value, undefined)
  assert.match(next.releaseError.value, /不一致/)
  await next.openReleaseDialog({ ...batch, releaseRehearsal: undefined, releaseTransactionId: 41 })
  assert.equal(next.releaseContext.value?.releaseTransactionId, '41', next.releaseError.value)
  assert.deepEqual(next.releaseContext.value.orderExceptions, issues)
  assert.equal(next.releasePreview.value?.prepareId, 'p', next.releaseError.value)
  assert.equal(next.marketReleaseWrites.size, 0)
  for (const page of [pqc, market]) {
    assert.doesNotMatch(page.template.content, /测试已签名|放行演练|测试签名/)
    assert.match(page.scriptSetup.content, /includeReleaseRehearsals/)
  }
  assert.match(market.template.content, /<div v-else-if="uploadOnly"/)
})

test('同一放行入口：生产签完返回列表，上市签完进历史追溯，不触发正式签批', async () => {
  const flow = { ...row, workOrderCode: 'WO61', batchCode: 'LOT31', batchExecutionId: '31', exceptions: issues }
  const signed = { ...flow, productionSignatureId: '101' }
  const steps = []
  const api = signingModule({
    get: async () => [signed],
    post: async req => {
      steps.push(req.url.split('/').at(-1))
      return steps.length === 1 ? signed : { ...signed, marketSignatureId: '102' }
    }
  })
  const p = pqcDialog(async () => ({ ...flow, status: row.applicationStatus }),
    async query => {
      assert.equal(query.includeReleaseRehearsals, true)
      return { list: [{ ...flow, signatureFlow: flow }], total: 1 }
    }, { ...api, handleDetailBack: async () => steps.push('list') })
  await p.openPqcReleaseFromRoute()
  assert.equal(p.releaseDialogVisible.value, true, p.loadError.value)
  p.releaseForm.signaturePassword = 'unit-only'
  await p.submitRelease()
  assert.deepEqual(steps, ['pqc', 'list'], p.releaseError.value)
  const m = marketDialog(() => assert.fail('不得读取正式事务'), {
    ...api, router: { push: async target => {
      assert.equal(target.query.workOrderCode, 'WO61')
      assert.equal(target.query.batchCode, 'LOT31')
      steps.push(target.path)
    } }
  })
  await m.openReleaseDialog({ id: 31, workOrderCode: 'WO61', batchCode: 'LOT31', releaseRehearsal: signed })
  assert.equal(m.marketRehearsal.value?.productionSignatureId, '101', m.releaseError.value)
  m.releaseForm.password = 'unit-only'
  await m.submitRelease()
  assert.deepEqual(steps, ['pqc', 'list', 'market', '/mes/pro/feedback/edhr-batch-history'], m.releaseError.value)
  assert.equal(m.marketReleaseWrites.size, 0)
  assert.equal(m.releaseDialogVisible.value, false)
})

test('开关变化、版本不符、重复签名及错误回执不能转为正式提交', async () => {
  const item = { ...row, workOrderCode: 'WO61', batchCode: 'LOT31', batchExecutionId: '31',
    exceptions: issues, productionSignatureId: '101' }
  let writes = 0
  const api = signingModule({
    get: async () => [],
    post: async () => { writes++; return { ...item, productionSignatureId: '201', marketSignatureId: '202' } }
  })
  assert.throws(() => api.productionRehearsal([item], { ...item, version: 2 }), /已变化/)
  await assert.rejects(api.signRehearsal('pqc', item, 'unit-only', '', () => true), /阶段已变化/)
  assert.equal(writes, 0)
  await assert.rejects(api.signRehearsal('market', item, 'unit-only', '', () => true), /回执/)
  assert.equal(writes, 1)
})
