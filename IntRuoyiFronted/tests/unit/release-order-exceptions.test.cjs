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

function exceptionComponent(listTemplate) {
  const descriptor = page('production-release/components/ReleaseOrderExceptions.vue')
  const script = compileScript(descriptor, { id: 'exceptions', inlineTemplate: true })
  const exports = {}
  Function('exports', 'require', transpile(script.content))(exports, name =>
    name === '@/components/UnifiedListTemplate/index.vue' ? { default: listTemplate } : require(name))
  return {
    ...exports.default,
    components: {
      ElAlert,
      ElTable: ({ data }, { slots }) => vue.h('table', [JSON.stringify(data), slots.default()]),
      ElTableColumn: ({ label }) => vue.h('th', label)
    }
  }
}

test('清单只显示后端给出的异常，保留同码多条、转义文本，不提供放行操作', async () => {
  const component = exceptionComponent()
  const render = orderExceptions => renderToString(vue.createSSRApp(component, { orderExceptions }))
  for (const value of [undefined, []]) assert.doesNotMatch(await render(value), /完工异常|role="alert"/)
  const html = await render(issues)
  assert.match(html, /完工异常清单（2 项）/)
  assert.match(html, /随单.*无需逐项审批.*人工复核和签名.*不会自动放行/)
  assert.equal(html.match(/DEVIATION_OPEN/g).length, 2)
  assert.match(html, /偏差 A 待复核.*偏差 &lt;B&gt; 待复核/s)
  assert.doesNotMatch(html, /<button|<input/)
})

test('生产放行详情仅在有异常时显示带数量的页签，标准列表保留同码异常并使用分页行', async () => {
  const panel = page('processpool/components/ActiveOrderSubmissionDetailPanel.vue')
  const pane = panel.template.content.match(/<el-tab-pane\s+[^>]*name="orderExceptions"[\s\S]*?<\/el-tab-pane>/)[0]
  const component = exceptionComponent(({ rows, columns }, { slots }) => {
    assert.deepEqual(rows, issues.map((item, i) => ({ ...item, index: i + 1 })))
    assert.deepEqual(columns.map(c => c.key), ['message', 'code'])
    return slots.table({ rows: rows.slice(1) })
  })
  const render = orderExceptions => renderToString(vue.createSSRApp({
    template: pane, setup: () => ({ orderExceptions }),
    components: {
      ReleaseOrderExceptions: component,
      ElTabPane: ({ label }, { slots }) => vue.h('section', [label, slots.default()])
    }
  }))
  for (const empty of [undefined, []]) assert.doesNotMatch(await render(empty), /异常|<section/)
  const html = await render(issues)
  assert.match(html, /异常（2）.*随单.*人工复核和签名.*偏差 &lt;B&gt; 待复核.*序号.*异常说明.*异常编码/s)
  assert.doesNotMatch(html, /偏差 A|<ol|role="alert"/)
})

test('生产与上市放行的订单详情、签批及追溯共用清单，保留人工签名和负向处置', () => {
  const negative = page('production-release/components/MarketReleaseNegativeDecision.vue')
  assert.match(pqc.template.content, /<ActiveOrderSubmissionDetailPanel[^>]*:order-exceptions="orderDetail\?\.orderExceptions"/)
  assert.match(pqc.template.content, /<ReleaseOrderExceptions v-if="rejectedDecision" :order-exceptions="rejectedDecision\.orderExceptions"/)
  for (const [view, field] of [
    [pqc, 'selectedRow.orderExceptions'], [market, 'releaseContext?.orderExceptions'],
    [trace, 'signedRelease?.orderExceptions'], [negative, 'receipt?.orderExceptions']]) {
    assert.ok(view.template.content.includes(`:order-exceptions="${field}"`))
  }
  for (const view of [history, trace]) assert.match(view.template.content, /<MarketReleaseTraceExceptions/)
  assert.match(page('edhr-batch/BatchRecordHistoryPage.vue').scriptSetup.content, /releaseTransactionId: batch.releaseTransactionId/)
  for (const view of [pqc, market]) {
    assert.match(view.template.content, /<ReleaseOrderExceptions[^>]*>[\s\S]*<SignatureCredentialInput[\s\S]*@click="submitRelease"/)
  }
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
function pqcDialog(read) {
  const route = { fullPath: '/pqc', query: { applicationId: row.applicationId, workTaskId: '12', releaseMode: 'approval' } }
  return setup(pqc, [...common, 'releaseDialogGeneration', 'releaseRequestScopeKey', 'isExactPositiveId',
    'selectedRow', 'releaseSubmitting', 'releaseResult', 'releaseOutcomeUncertain', 'resetReleaseDialog',
    'readPqcReleaseRouteContext', 'openPqcReleaseFromRoute', 'requirePqcReleaseAuthority', 'getList',
    'queryParams', 'list', 'total', 'activeView', 'loading', 'loadError', 'pqcReleaseRouteGeneration',
    'detailRequestSequence', 'listRequestSequence', 'listReturnState', 'selectReleaseForApproval'], {
    route, userStore: { permissions: new Set(['*:*:*']) }, clearOrderDetail() {}, releaseRequestStates: new Map(),
    navigatePqcReleaseSelection: () => false, PQC_RELEASE_VIEW_PENDING: 'PENDING', getPqcProductionRelease: read,
    getPqcProductionReleasePage: async () => ({ list: [row], total: 1 })
  })
}

test('PQC 清单来自已核对的申请和任务，不从分页推测；重开同一申请刷新清单，不自动签名', async () => {
  const reads = []
  const h = pqcDialog(async id => {
    reads.push(id)
    return { ...row, status: row.applicationStatus, orderExceptions: reads.length === 1 ? issues : undefined }
  })
  await h.openPqcReleaseFromRoute()
  assert.deepEqual(h.selectedRow.value.orderExceptions, issues)
  assert.equal(h.releaseDialogVisible.value, true)
  assert.equal(h.releaseResult.value, undefined)
  assert.equal(h.releaseForm.signaturePassword, '')
  h.selectReleaseForApproval(row)
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(reads, [row.applicationId, row.applicationId])
  assert.equal(h.selectedRow.value.orderExceptions, undefined)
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

function marketDialog(read) {
  const context = { batchExecutionId: '31', activeOrderId: '10', releaseTransactionId: '41',
    releaseApprovalWorkTaskId: '51', releaseStatus: 'PENDING_APPROVAL' }
  return setup(market, [...common, 'marketReleaseRouteGeneration', 'marketReleaseWrites', 'releaseResultUncertain',
    'uncertainPrepareId', 'confirmedMarketReceipt', 'marketReleaseWriteScope', 'resetMarketReleaseDialog',
    'releaseContext', 'releasePreview', 'releaseContextLoading', 'releaseLoading', 'releaseCompletedReadOnly',
    'releaseTransactionMissing', 'selectedReleaseBatch', 'releaseAccessError'], {
    createSecureUuid: require('node:crypto').randomUUID, getEdhrRelease: async id => ({ ...context, ...await read(id) }),
    getEdhrReleasePage: async () => ({ list: [context] }),
    getApprovalReviewPreview: async () => ({ prepareId: 'p', content: { canonicalBusinessContentJson: '{}', allowedActions: ['APPROVE'] } })
  })
}

test('上市放行列表和通知都按事务号取清单，保留原签署预览，失败不开放签署', async () => {
  const reads = []
  const h = marketDialog(async query => {
    reads.push(query)
    if (reads.length === 3) throw Error('批次详情失败')
    return { orderExceptions: reads.length === 1 ? issues : [] }
  })
  const batch = { id: 31, activeOrderId: 10 }
  await h.openReleaseDialog(batch)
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

test('上市放行事务、批次或任务与列表不符时，不展示错误清单或准备签署', async () => {
  for (const field of ['releaseTransactionId', 'batchExecutionId', 'releaseApprovalWorkTaskId']) {
    const h = marketDialog(async () => ({ [field]: '99', orderExceptions: issues }))
    await h.openReleaseDialog({ id: 31 })
    assert.match(h.releaseError.value, /不一致/)
    assert.equal(h.releaseContext.value, undefined)
    assert.equal(h.releasePreview.value, undefined)
  }
})

test('追溯只读当前放行事务，切换批次丢弃旧响应，身份错误明确提示', async () => {
  const descriptor = page('production-release/components/MarketReleaseTraceExceptions.vue')
  const ast = ts.createSourceFile('trace.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const code = transpile(ast.statements.filter(s => !ts.isImportDeclaration(s)).map(s => s.getText(ast)).join('\n'))
  const first = Promise.withResolvers()
  const props = vue.reactive({ releaseTransactionId: '41', batchExecutionId: '1', activeOrderId: 10 })
  const read = async id => id === '41' ? first.promise : {
    releaseTransactionId: id, batchExecutionId: '2', activeOrderId: '20', orderExceptions: issues
  }
  const scope = vue.effectScope()
  const state = scope.run(() => Function('ref', 'watch', 'defineProps', 'getEdhrRelease', 'toChineseErrorMessage',
    `${code}; return { orderExceptions, error }`)(vue.ref, vue.watch, () => props, read, text => text))
  Object.assign(props, { releaseTransactionId: '42', batchExecutionId: '2', activeOrderId: 20 })
  await vue.nextTick()
  first.resolve({ releaseTransactionId: '41', batchExecutionId: '1', activeOrderId: 10 })
  await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(state.orderExceptions.value, issues)
  props.activeOrderId = 30
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(state.orderExceptions.value, undefined)
  assert.match(state.error.value, /不一致/)
  scope.stop()
})
