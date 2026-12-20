const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const read = file => readFileSync(resolve(__dirname, '../../src', file), 'utf8')
function load(source, deps = {}) {
  const js = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
  }).outputText
  const exports = {}
  new Function('require', 'exports', js)(id => deps[id] ?? require(id), exports)
  return exports
}
function component(filename, deps, inlineTemplate = true) {
  const { descriptor, errors } = parse(read(`views/mes/pro/processpool/components/${filename}.vue`))
  assert.deepEqual(errors, [])
  assert.deepEqual(compileTemplate({ id: filename, filename, source: descriptor.template.content }).errors, [])
  return load(compileScript(descriptor, { id: filename, inlineTemplate }).content, deps).default
}
const api = get => load(read('api/mes/pro/processpool/teamLeader.ts'), {
  '@/config/axios': { get }
}).getTeamLeaderActiveOrderCompletionExceptions
const Display = component('ActiveOrderCompletionExceptions', {
  '@/utils/formatTime': load(read('utils/formatTime.ts'))
})
const render = (result, confirming = false) => renderToString(vue.h(Display, { result, confirming }))
const orderExceptions = [
  { code: 'ERP_DIFF', message: '差异数量 3' },
  { code: 'ERP_DIFF', message: '另一项 <b>差异</b>' }
]

test('只读请求使用准确的班长订单路径和原始长 ID', async () => {
  const id = '9007199254740993'
  const isRequestContextCurrent = () => true
  const get = api(async config => {
    assert.equal(config.url, '/mes/pro/process-pool/team-leader/active-order/completion-exceptions')
    assert.deepEqual(config.params, { activeOrderId: id })
    assert.equal(config.isRequestContextCurrent, isRequestContextCurrent)
    return { orderExceptions }
  })
  assert.deepEqual(await get(id, { isRequestContextCurrent }), { orderExceptions })
})

test('空数组有效，缺失或损坏的异常不能视作无异常', async () => {
  assert.deepEqual(await api(async () => ({ orderExceptions: [] }))(1), { orderExceptions: [] })
  for (const invalid of [null, {}, { orderExceptions: '[]' }, { orderExceptions: [null] },
    { orderExceptions: [{ code: ' ', message: '异常' }] }, { orderExceptions: [{ code: 'ERR' }] }]) {
    await assert.rejects(api(async () => invalid)(1), /完工异常清单缺失或格式错误/)
  }
})

test('预览逐项展示同码异常，按文本转义，空预览也说明提交时 ERP 可能新增差异', async () => {
  const html = await render({ orderExceptions }, true)
  assert.match(html, /完工异常预览（2 条）/)
  assert.equal(html.match(/ERP_DIFF/g).length, 2)
  assert.match(html, /差异数量 3/)
  assert.match(html, /&lt;b&gt;差异&lt;\/b&gt;/)
  assert.match(html, /是否继续提交生产放行申请/)
  assert.match(html, /本地没有领料明细时，提交会尝试同步 ERP，可能发现新的差异/)
  const empty = await render({ orderExceptions: [] }, true)
  assert.match(empty, /本次预览未发现异常/)
  assert.match(empty, /本地没有领料明细时，提交会尝试同步 ERP/)
  assert.doesNotMatch(empty, /是否继续|完工人 ID/)
})

test('回执显示完工时间、完工人数字 ID 与原始异常，不再提示预览或审批', async () => {
  const receipt = { completedAt: '2026-12-19T09:08:07', completedBy: 123 }
  const html = await render({ ...receipt, orderExceptions })
  assert.match(html, /完工异常记录（2 条）/)
  assert.match(html, /完工时间：2026-12-19 09:08:07/)
  assert.match(html, /完工人 ID：123/)
  assert.match(html, /差异数量 3/)
  assert.doesNotMatch(html, /预览|同步 ERP|是否继续/)
  assert.match(await render({ ...receipt, orderExceptions: [] }), /完工回执中无异常/)
})

test('详情切单丢弃旧响应，读取失败能重试且不伪造空清单', async () => {
  const requests = []
  const Record = component('ActiveOrderCompletionExceptionRecord', {
    './ActiveOrderCompletionExceptions.vue': Display,
    '@/api/mes/pro/processpool/teamLeader': {
      getTeamLeaderActiveOrderCompletionExceptions: (id, options) => new Promise((resolve, reject) => {
        requests.push({ id, options, resolve, reject })
      })
    }
  }, false)
  const props = vue.reactive({ activeOrderId: '11' })
  const scope = vue.effectScope()
  try {
    const state = scope.run(() => Record.setup(props, { expose() {} }))
    props.activeOrderId = '22'
    await vue.nextTick()
    assert.equal(requests[0].options.isRequestContextCurrent(), false)
    requests[1].reject(Error('无法读取回执'))
    requests[0].resolve({ orderExceptions: [] })
    await vue.nextTick()
    assert.match(state.error.value, /完工异常记录加载失败：无法读取回执/)
    assert.equal(state.result.value, undefined)
    state.retry.value++
    await vue.nextTick()
    assert.equal(requests[2].id, '22')
    requests[2].resolve({ orderExceptions })
    await vue.nextTick()
    assert.equal(state.error.value, '')
    assert.deepEqual(state.result.value.orderExceptions, orderExceptions)
  } finally {
    scope.stop()
  }
})

test('班长订单详情只在角色、路由和接口权限同时满足且详情已加载时读取异常', async () => {
  const orderId = '9007199254740993'
  const leader = 'MesProcessPoolActiveOrderSubmissionDetail'
  const production = 'production_leader_permission'
  const packaging = 'packaging_leader_permission'
  const calls = []
  const api = {
    getTeamLeaderActiveOrderDetail: async id => ({ activeOrderId: id, processes: [{ id: 1 }] }),
    getTeamLeaderActiveOrderProductionMaterialLists: async () => [],
    getTeamLeaderActiveOrderCompletionExceptions: async id => { calls.push(id); return { orderExceptions } }
  }
  const Record = component('ActiveOrderCompletionExceptionRecord', {
    './ActiveOrderCompletionExceptions.vue': Display,
    '@/api/mes/pro/processpool/teamLeader': api
  })
  const route = { name: leader, params: { activeOrderId: orderId }, query: {} }
  const store = { getRoles: [] }
  let grants = []
  const layout = (_, { slots }) => slots.default()
  const Page = component('../ActiveOrderSubmissionDetailPage', {
    vue: { ...vue, onMounted: vue.onServerPrefetch },
    'vue-router': { useRoute: () => route, useRouter: () => ({}) },
    'element-plus': { ElMessage: { error: assert.fail } },
    '@/utils/routeQueryId': load(read('utils/routeQueryId.ts')),
    '@/utils/permission': { checkPermi: list => list.some(permission => grants.includes(permission)) },
    '@/store/modules/user': { useUserStore: () => store },
    '@/api/mes/pro/processpool/teamLeader': api,
    '@/api/mes/pro/workorder': {},
    './components/ActiveOrderCompletionExceptionRecord.vue': Record,
    './components/ActiveOrderDetailLayout.vue': layout,
    './components/ActiveOrderSubmissionDetailPanel.vue': () => vue.h('main', '订单详情'),
    './components/OrderPickEditor.vue': {},
    './components/OrderMaterialEditor.vue': {}
  })
  for (const [role, name, permission, allowed] of [
    [production, leader, 'query', true],
    [packaging, leader, 'release-apply', true],
    [production, leader, 'maintain', true],
    [production, leader, 'review', false],
    [production, 'MesInProcessOrderDetail', 'query', false],
    [packaging, 'MesInProcessOrderDetail', 'release-apply', false],
    ['pqc_packaging_leader_permission', leader, 'query', false],
    ['pqc_leader_permission', leader, 'maintain', false],
    ['super_admin', leader, 'query', false]
  ]) {
    calls.length = 0
    route.name = name
    store.getRoles = [role]
    grants = [`mes:pro-process-pool-team-leader:${permission}`]
    const app = vue.createSSRApp(Page)
    app.component('ContentWrap', layout)
    app.component('ElButton', {})
    const html = await renderToString(app)
    assert.match(html, /订单详情/)
    assert.deepEqual(calls, allowed ? [orderId] : [], `${role} ${name} ${permission}`)
    if (!allowed) assert.doesNotMatch(html, /完工异常|加载失败/)
  }
})

test('成品计量候选保留长字符串 ID，异常候选不误选、记录日志且不挡完工', async t => {
  const preview = snapshotId => api(async () => ({
    orderExceptions: [], rework: true, outputCandidates: [{ snapshotId, processName: '包装' }]
  }))(1)
  const id = '9007199254740993'
  assert.equal((await preview(id)).outputCandidates[0].snapshotId, id)
  const warn = t.mock.method(console, 'warn', () => {})
  for (const invalid of [Number(id), '9223372036854775808', '1']) {
    const result = await api(async () => ({ orderExceptions, outputCandidates: [
      { snapshotId: 1, processName: '包装' }, { snapshotId: invalid, processName: '装箱' }
    ] }))(1)
    assert.deepEqual(result.outputCandidates, [])
    assert.deepEqual(result.orderExceptions, orderExceptions)
    const html = await renderToString(vue.h(Selection, { result }))
    assert.match(html, /计量工序信息异常，可继续提交，产量待核实/)
    assert.doesNotMatch(html, /<select/)
  }
  assert.equal(warn.mock.callCount(), 3)
  assert.match(warn.mock.calls[0].arguments[0], /finished-output/)
  assert.deepEqual(warn.mock.calls[0].arguments[1], { activeOrderId: 1 })
})

const Selection = component('ActiveOrderOutputSelection')
test('计量工序可选，未选和未确认整单返工时说明产量待核实', async () => {
  const renderOutput = (result, initialSnapshotId) => renderToString(vue.h(Selection, { result, initialSnapshotId }))
  const empty = await renderOutput({})
  assert.match(empty, /暂无可选的成品计量工序，可继续提交，产量待核实/)
  assert.doesNotMatch(empty, /<select|checkbox/)
  const id = '9007199254740993'
  const outputCandidates = [{ snapshotId: id, processName: '包装' }]
  const single = await renderOutput({ outputCandidates }, id)
  assert.match(single, /<option value>待核实/)
  assert.match(single, /9007199254740993/)
  assert.match(single, /包装/)
  assert.doesNotMatch(single, /产量待核实|checkbox/)
  const multiple = await renderOutput({ outputCandidates: [...outputCandidates, { snapshotId: 2, processName: '封箱' }] })
  assert.match(multiple, /封箱/)
  assert.match(multiple, /未选择成品计量工序，可继续提交，产量待核实/)
  const rework = await renderOutput({ outputCandidates, rework: true }, id)
  assert.match(rework, /本轮为整单返工，按本轮成品产出计量/)
  assert.doesNotMatch(rework, / checked/)
  assert.match(rework, /部分返工或范围未明.*不合并产量.*产量待核实/)
})

test('损耗来源阻断与普通异常分开，消息只能作文本显示', async () => {
  const response = { orderExceptions: [], lossBlockers: [{ code: 'LOSS_SOURCE_INVALID', message: '<b>粗洗</b>来源不明' }] }
  const html = await render(await api(async () => response)(1), true)
  assert.match(html, /损耗来源需先核实（1 项）/)
  assert.match(html, /&lt;b&gt;粗洗&lt;\/b&gt;来源不明/)
  assert.doesNotMatch(html, /未发现异常|是否继续/)
  await assert.rejects(api(async () => ({ ...response, lossBlockers: [null] }))(1), /损耗来源检查结果格式错误/)
})

test('旧模拟确认标识必须与提示配对，已完成回执不再次确认', async () => {
  const issues = [{ code: 'STAGE1_SIMULATION_ZERO_REVIEW', message: '旧模拟报工' }]
  const key = 'b'.repeat(64)
  for (const response of [{ orderExceptions: issues }, { orderExceptions: issues, simulationLossReviewKey: 'bad' },
    { orderExceptions: [], simulationLossReviewKey: key }]) {
    await assert.rejects(api(async () => response)(1), /模拟损耗核对信息不完整/)
  }
  const preview = await api(async () => ({ orderExceptions: issues, simulationLossReviewKey: key }))(1)
  assert.match(await render(preview, true), /不替代正式生产签名/)
  const receipt = await api(async () => ({ orderExceptions: issues, completedBy: 1 }))(1)
  assert.doesNotMatch(await render(receipt), /再提交/)
})

test('缺失工序逐条警示并保留质量审核，混入签名错误时不得提示继续', async () => {
  const pending = ['粗洗', '包装'].map(name => ({
    code: 'LOSS_SOURCE_NOT_FORMED', message: `${name}：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。`
  }))
  const result = await api(async () => ({ orderExceptions: pending, lossBlockers: [] }))(1)
  const html = await render(result, true)
  assert.match(html, /completion-exceptions__warning.*role="alert".*完工异常预览（2 条）/s)
  assert.match(html, /正式生产损耗合计待核实/)
  assert.match(html, /粗洗：.*损耗待核实.*包装：.*损耗待核实/s)
  assert.match(html, /可带异常申请，仍需质量审核和签名/)
  assert.doesNotMatch(html, /模拟损耗|损耗为 0|损耗来源需先核实/)
  const blocked = await render({ ...result, lossBlockers: [{ code: 'PRODUCTION_SIGNATURE_REQUIRED', message: '签名归属错误' }] }, true)
  assert.match(blocked, /签名归属错误/)
  assert.doesNotMatch(blocked, /可带异常申请|是否继续/)
  const receipt = await render({ ...result, completedBy: 11 }, true)
  assert.match(receipt, /完工异常记录（2 条）.*损耗待核实/s)
  assert.doesNotMatch(receipt, /是否继续/)
})

const FormalLoss = component('ActiveOrderFormalLossSummary')
const processes = [
  { routeProcessId: 21, processId: 1, processName: '首次清洗' },
  { routeProcessId: 22, processId: 1, processName: '再次清洗' },
  { routeProcessId: 23, processId: 2, processName: '包装' }
]
const lossHtml = summary => renderToString(vue.h(FormalLoss, { summary, processes }))
const lossSource = { routeProcessId: 21, processId: 1, eventId: '9007199254740993', lossQuantity: '2.5',
  lossDetails: [{ reasonId: 1, reasonName: '破损', quantity: '2.5' }] }
const blockers = processes.slice(1).map(row => ({
  routeProcessId: String(row.routeProcessId), processId: String(row.processId),
  blockerType: 'LOSS_SOURCE_NOT_FORMED', reason: '缺少正式生产反馈'
}))

test('PQC及上市详情共用正式损耗汇总，待核实不把已有证据相加或当作零', async () => {
  const panel = read('views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue')
  const tag = panel.match(/<ActiveOrderFormalLossSummary[\s\S]*?\/>/)[0]
  const summary = { status: 'PENDING', lossQuantity: null, sources: [lossSource], blockers }
  for (const context of [{ pqcReleaseApplicationId: '32', recordScope: 'DETAIL_RECORD' },
    { pqcReleaseApplicationId: undefined, recordScope: 'FORMAL_BATCH_SOURCE_DETAIL' }]) {
    const html = await renderToString(vue.createSSRApp({
      template: tag, components: { ActiveOrderFormalLossSummary: FormalLoss },
      setup: () => ({ ...context, showSummaryTab: true, detail: { formalLossSummary: summary, processes } })
    }))
    assert.match(html, /role="alert".*正式生产损耗合计：待核实.*2 项异常/s)
    assert.match(html, /再次清洗：.*缺少正式生产反馈.*损耗待核实.*包装：.*损耗待核实/s)
    assert.match(html, /已有损耗记录（1 条）.*首次清洗：损耗 2.5.*9007199254740993.*破损 2.5/s)
    assert.doesNotMatch(html, /合计：(?:0|2.5)|已签名|无损耗/)
  }
  const empty = await lossHtml({ ...summary, sources: [] })
  assert.match(empty, /合计：待核实/)
  assert.doesNotMatch(empty, /已有损耗记录|损耗 0|报工事件/)
})

test('只展示正式总量，区分真实零、历史回执、无效来源和未返回的汇总', async () => {
  const summary = { status: 'VERIFIED', lossQuantity: 0, sources: [{ ...lossSource, lossQuantity: 0, lossDetails: [] }], blockers: [] }
  assert.match(await lossHtml(summary), /合计：0/)
  assert.match(await lossHtml({ ...summary, status: 'FROZEN', lossQuantity: '2.5', sources: [lossSource] }), /合计：2.5/)
  assert.match(await lossHtml({ ...summary, status: 'HISTORICAL_FROZEN', sources: [], lossQuantity: 8 }), /合计：8.*历史完工回执/s)
  assert.match(await lossHtml({ ...summary, status: 'PENDING', blockers }), /合计：待核实/)
  assert.match(await lossHtml({ ...summary, status: 'FROZEN', lossQuantity: null }), /汇总异常，待核实/)
  assert.match(await lossHtml(undefined), /未返回损耗汇总，待核实/)
  const invalid = await lossHtml({ status: 'INVALID', lossQuantity: null, sources: [], blockers: [
    { ...blockers[0], blockerType: 'PRODUCTION_SIGNATURE_REQUIRED', reason: '签名归属错误', suggestion: '请核对 <签名>' }
  ] })
  assert.match(invalid, /来源无效.*再次清洗：.*签名归属错误.*请核对 &lt;签名&gt;/s)
  assert.doesNotMatch(invalid, /损耗待核实|合计：0|已签名/)
})

test('无生产和检验提交时保留工序，不生成报工数量、签名或检验行', () => {
  const { descriptor } = parse(read('views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'))
  const source = descriptor.scriptSetup.content
  const section = (start, end) => source.slice(source.indexOf(`const ${start} =`), source.indexOf(end, source.indexOf(`const ${start} =`)))
  const process = { ...processes[0], submittedQuantity: 0, submissions: [], submissionCount: 0 }
  const state = load(`
    import { computed } from 'vue'
    import { summaryReportReviewLines } from './review'
    const props = { detail: ${JSON.stringify({ processes: [process], pqcSubmissions: [] })} }
    const blankSummaryField = ''
    ${section('buildProductionRecordRows', 'const selectedProductionRecordRows')}
    ${section('resolveLatestProductionSubmitterSignature', 'const summaryProcessPersonnelPairs')}
    ${section('compareActiveOrderPqcProcessGroups', 'type ActiveOrderDetailPickListMaterialRow')}
    export { buildProductionRecordRows, summaryProcessPersonnelRows, pqcProcessGroups }
  `, { './review': load(read('views/mes/pro/processpool/components/activeOrderSummaryReportReview.ts')) })
  assert.deepEqual(state.buildProductionRecordRows(process), [])
  assert.deepEqual(state.pqcProcessGroups.value, [])
  const [row] = state.summaryProcessPersonnelRows.value
  assert.equal(row.processName, process.processName)
  assert.equal(row.submittedQuantityText, '缺少报工记录，待核实')
  assert.equal(row.signature, undefined)
  assert.equal(row.operatorText, '')
  assert.match(descriptor.template.content, /v-if="process.submissions\?\.length" class="team-leader-workbench__production-record-totals"/)
  assert.match(descriptor.template.content, /v-if="selectedProductionRecordRows.length" class="team-leader-workbench__production-record-totals"/)
  assert.match(descriptor.template.content, /暂无一线PQC提交，检验情况待核实/)
})
