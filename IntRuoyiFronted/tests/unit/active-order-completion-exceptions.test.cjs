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
function component(filename, deps) {
  const { descriptor, errors } = parse(read(`views/mes/pro/processpool/components/${filename}.vue`))
  assert.deepEqual(errors, [])
  assert.deepEqual(compileTemplate({ id: filename, filename, source: descriptor.template.content }).errors, [])
  return load(compileScript(descriptor, { id: filename, inlineTemplate: true }).content, deps).default
}
const api = get => load(read('api/mes/pro/processpool/teamLeader.ts'), {
  '@/config/axios': { get }, '@/utils/exactJavaLong': load(read('utils/exactJavaLong.ts'))
}).getTeamLeaderActiveOrderCompletionExceptions
const formatter = load(read('views/mes/pro/processpool/components/formatCompletionException.ts'))
const Display = component('ActiveOrderCompletionExceptions', { './formatCompletionException': formatter })
const render = result => renderToString(vue.h(Display, { result }))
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
    return { orderExceptions, productionBlockers: [] }
  })
  assert.deepEqual(await get(id, { isRequestContextCurrent }), { orderExceptions, productionBlockers: [] })
})

test('空数组有效，缺失或损坏的异常不能视作无异常', async () => {
  assert.deepEqual(await api(async () => ({ orderExceptions: [], productionBlockers: [] }))(1), { orderExceptions: [], productionBlockers: [] })
  for (const invalid of [null, {}, { orderExceptions: '[]' }, { orderExceptions: [null] },
    { orderExceptions: [{ code: ' ', message: '异常' }] }, { orderExceptions: [{ code: 'ERR' }] }]) {
    await assert.rejects(api(async () => invalid)(1), /完工异常清单缺失或格式错误/)
  }
})

const visibleText = html => html.replace(/<[^>]*>/g, '')
const previewIssues = [
  { code: 'ROUTE_VERSION_CHANGED', message: '生产时路线版本ID 2123251871393554485；当前启用版本ID：2123251871393554522。请复核版本差异。' },
  { code: 'PRODUCTION_OVER_LIMIT', message: '工序 光固 I 工序 复核产量 350 超过冻结上限 253。' },
  { code: 'PRODUCTION_OVER_LIMIT', message: '工序 硅化 I 工序 复核产量 360.5 超过冻结上限 253。' },
  { code: 'LOSS_SOURCE_NOT_FORMED', message: '单包装工序（ROUTE_PROCESS #2123251871435498083）：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。' }
]

test('普通异常和空结果都不在完工弹窗显示清单或占位提示', async () => {
  for (const issues of [previewIssues, []]) {
    const html = await render({ orderExceptions: issues, productionBlockers: [], lossBlockers: [] })
    assert.equal(visibleText(html), '')
    assert.doesNotMatch(html, /<section|<ul|role="alert"/)
  }
})

test('详情异常说明保留工序名，不暴露系统编号，不改写原始记录', () => {
  const original = structuredClone(previewIssues)
  const text = previewIssues.map(formatter.formatCompletionException).join('')
  assert.match(text, /工艺版本与当前版本不同.*光固工序：.*超过.*上限.*硅化工序：.*核对报工数量.*单包装工序：缺少已复核的报工记录/s)
  assert.doesNotMatch(text, /[A-Za-z0-9_#%]|编码|编号/)
  assert.deepEqual(previewIssues, original)
})

test('报工、检验、领料和偏差提示不带单号、用量、进度或系统标识', async () => {
  const issues = [
    { code: 'REPORT_UNAPPROVED', message: '报工事件 2123251871435498083 分配数量 6 未取得有效复核' },
    { code: 'PRODUCTION_INCOMPLETE', message: '生产复核进度 69.2%，按实际数量提交。' },
    { code: 'PQC_INCOMPLETE', message: '检验进度 0%，尚有必检内容未完成。' },
    { code: 'PICK_LIST_MISSING', message: 'ERP中未查询到生产订单(881MO104876)对应的领料单' },
    { code: 'DEVIATION_OPEN', message: '偏差 DEV-1 尚未关闭' },
    { code: 'NEW_ISSUE', message: '包装（PRODUCTION_EVENT #112）：请核对签名' }
  ]
  const text = issues.map(formatter.formatCompletionException).join('')
  assert.match(text, /尚未通过复核.*计划要求.*必检项目.*领料单.*偏差未关闭.*包装：请核对签名/s)
  assert.doesNotMatch(text, /[A-Za-z0-9_#%]|编码|编号/)
})

test('已完工的普通异常不在弹窗重复展示', async () => {
  const html = await render({ completedAt: '2026-12-19T09:08:07', completedBy: 123, orderExceptions: previewIssues, productionBlockers: [] })
  assert.equal(visibleText(html), '')
})

test('工序提交详情和在制订单详情均不展示或请求完工异常', async () => {
  const orderId = '9007199254740993'
  const leader = 'MesProcessPoolActiveOrderSubmissionDetail'
  const calls = []
  const api = {
    getTeamLeaderActiveOrderDetail: async id => ({ activeOrderId: id, processes: [{ id: 1 }] }),
    getTeamLeaderActiveOrderProductionMaterialLists: async () => [],
    getTeamLeaderActiveOrderCompletionExceptions: async id => { calls.push(id); return { orderExceptions } }
  }
  const route = { name: leader, params: { activeOrderId: orderId }, query: {} }
  const layout = (_, { slots }) => slots.default()
  const Page = component('../ActiveOrderSubmissionDetailPage', {
    vue: { ...vue, onMounted: vue.onServerPrefetch },
    'vue-router': { useRoute: () => route, useRouter: () => ({}) },
    'element-plus': { ElMessage: { error: assert.fail } },
    '@/utils/routeQueryId': load(read('utils/routeQueryId.ts')),
    '@/utils/permission': { checkPermi: () => true },
    '@/api/mes/pro/processpool/teamLeader': api,
    '@/api/mes/pro/workorder': {},
    './components/ActiveOrderDetailLayout.vue': layout,
    './components/ActiveOrderSubmissionDetailPanel.vue': () => vue.h('main', '订单详情'),
    './components/OrderPickEditor.vue': {},
    './components/OrderMaterialEditor.vue': {}
  })
  for (const name of [leader, 'MesInProcessOrderDetail']) {
    route.name = name
    const app = vue.createSSRApp(Page)
    app.component('ContentWrap', layout)
    app.component('ElButton', (_, { slots }) => vue.h('button', slots.default?.()))
    const html = await renderToString(app)
    assert.deepEqual(calls, [], name)
    assert.equal(visibleText(html), '订单详情返回', name)
  }
})

test('生产阻断清单必须明确返回，缺失或损坏时不能当作允许申请', async () => {
  for (const productionBlockers of [undefined, null, {}, [null], [{ code: 'ERR', message: ' ' }]]) {
    await assert.rejects(api(async () => ({ orderExceptions, productionBlockers }))(1), /生产完工阻断清单缺失或格式错误/)
  }
})

test('零数量由服务端区分：待核实可确认，生产阻断逐工序展示且不提示继续', async () => {
  const zero = { code: 'PRODUCTION_ZERO_CONFIRMED', message: '工序“粗洗”（节点 21，工序 ID 12）的生产完成记录 #323：原始确认数量为 0，待核实。' }
  const review = { orderExceptions: [zero], productionBlockers: [] }
  const allowed = await render(await api(async () => review)(1))
  assert.equal(visibleText(allowed), '')
  const productionBlockers = [
    { code: 'PRODUCTION_COMPLETION', message: '工序“粗洗”：缺少组长复核确认记录' },
    { code: 'PRODUCTION_COMPLETION', message: '工序“<b>精洗</b>”：复核确认数量必须大于零' }
  ]
  const blocked = await render(await api(async () => ({ ...review, productionBlockers,
    lossBlockers: [{ code: 'LOSS_SOURCE_INVALID', message: '包装签名错误' }] }))(1))
  assert.match(blocked, /暂不能完工.*粗洗.*缺少组长复核确认记录.*精洗.*复核确认数量必须大于零/s)
  assert.doesNotMatch(visibleText(blocked), /[A-Za-z0-9_#]/)
  assert.match(blocked, /包装签名错误/)
  assert.doesNotMatch(blocked, /其他待确认异常|确认产量为零/)
  assert.equal(blocked.match(/<li\b/g).length, 3)
  assert.doesNotMatch(blocked, /未发现异常|有异常也可以提交|是否继续|逐项核实后再确认/)
  const onlyBlockers = await render({ productionBlockers, orderExceptions: [] })
  assert.doesNotMatch(onlyBlockers, /未发现异常|有异常也可以提交|是否继续/)
})

test('损耗来源阻断与普通异常分开，消息只能作文本显示', async () => {
  const response = { orderExceptions: [], productionBlockers: [], lossBlockers: [{ code: 'LOSS_SOURCE_INVALID', message: '<b>粗洗</b>（PRODUCTION_EVENT #1234）：来源不明' }] }
  const html = await render(await api(async () => response)(1))
  assert.match(html, /请先核实损耗记录/)
  assert.match(html, /粗洗：来源不明/)
  assert.doesNotMatch(html, /<b>/)
  assert.doesNotMatch(visibleText(html), /[A-Za-z0-9_#]/)
  assert.doesNotMatch(html, /未发现异常|是否继续/)
  await assert.rejects(api(async () => ({ ...response, lossBlockers: [null] }))(1), /损耗来源检查结果格式错误/)
})

test('签名或复核阻止完工时，保留核对步骤，不显示追溯编号和原始数量', async () => {
  const html = await render({
    orderExceptions: [],
    productionBlockers: [{ code: 'PRODUCTION_COMPLETION', message: '工序“精洗”：复核确认数量为3.5，未达到应完成数量6；缺少组长复核确认记录' }],
    lossBlockers: [{ code: 'PRODUCTION_SIGNATURE_REQUIRED', message: '包装（PRODUCTION_EVENT #123）：生产电子签名与正式提交来源或完整性证据不一致（1040760455）。请核对原报工签名和提交记录' }]
  })
  const text = visibleText(html)
  assert.match(text, /精洗.*复核产量未达到计划要求.*缺少组长复核确认记录.*包装：报工电子签名未通过核验。请核对原报工签名和提交记录/s)
  assert.doesNotMatch(text, /[A-Za-z0-9_#]|是否继续|未发现异常/)
})

test('旧模拟确认标识必须与提示配对，已完成回执不再次确认', async () => {
  const issues = [{ code: 'STAGE1_SIMULATION_ZERO_REVIEW', message: '旧模拟报工' }]
  const key = 'b'.repeat(64)
  for (const response of [{ orderExceptions: issues }, { orderExceptions: issues, simulationLossReviewKey: 'bad' },
    { orderExceptions: [], simulationLossReviewKey: key }]) {
    await assert.rejects(api(async () => ({ ...response, productionBlockers: [] }))(1), /模拟损耗核对信息不完整/)
  }
  const preview = await api(async () => ({ orderExceptions: issues, productionBlockers: [], simulationLossReviewKey: key }))(1)
  assert.equal(preview.simulationLossReviewKey, key)
  assert.equal(visibleText(await render(preview)), '')
  const receipt = await api(async () => ({ orderExceptions: issues, productionBlockers: [], completedBy: 1 }))(1)
  assert.doesNotMatch(await render(receipt), /再提交/)
})

test('损耗待核实与签名错误同时存在时，只展示阻止提交的签名错误', async () => {
  const pending = ['粗洗', '包装'].map(name => ({
    code: 'LOSS_SOURCE_NOT_FORMED', message: `${name}：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。`
  }))
  const result = await api(async () => ({ orderExceptions: pending, productionBlockers: [], lossBlockers: [] }))(1)
  assert.equal(visibleText(await render(result)), '')
  const blocked = await render({ ...result, lossBlockers: [{ code: 'PRODUCTION_SIGNATURE_REQUIRED', message: '签名归属错误' }] })
  assert.match(blocked, /签名归属错误/)
  assert.doesNotMatch(blocked, /粗洗|包装|损耗待核实|有异常也可以提交|是否继续/)
})

const FormalLoss = component('ActiveOrderFormalLossSummary', {
  './formalLossSummaryRows': load(read('views/mes/pro/processpool/components/formalLossSummaryRows.ts'), {
    '@/utils/decimalDisplay': load(read('utils/decimalDisplay.ts'))
  }),
  '@/components/UnifiedListTemplate/index.vue': {
    props: ['tableKey', 'showQueryForm', 'showColumnSettings'],
    setup(props, { slots }) {
      assert.equal(props.showQueryForm, false)
      assert.equal(props.showColumnSettings, false)
      return () => slots.table()
    }
  }
})
const damaged = { reasonId: 1, reasonCode: 'DAMAGE', reasonName: '破损', quantity: '2.5' }
const polluted = { reasonId: 2, reasonCode: 'DIRT', reasonName: '污染', quantity: 1 }
const processes = [
  { routeProcessId: 21, processId: 1, processName: '首次清洗', submissions: [
    { eventId: '9007199254740992', submitterName: '其他填写人', reviewerName: '其他审核人' },
    { eventId: '9007199254740993', submitterName: '张三', reviewerName: '李四',
      materials: [], productLossQuantityUnit: '支', originalLossQuantity: '3.5', lossDetails: [damaged, polluted] }
  ] },
  { routeProcessId: 22, processId: 1, processName: '再次清洗', submissions: [
    { eventId: 42, submitterName: '王五', reviewerName: '赵六',
      materials: [], productLossQuantityUnit: '支', originalLossQuantity: '2.5', lossDetails: [damaged] }
  ] }
]
const lossSource = {
  routeProcessId: '21', processId: '1', eventId: '9007199254740993', lossQuantity: '2.5',
  lossDetails: [damaged]
}

const lossTag = read('views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue')
  .match(/<ActiveOrderFormalLossSummary[\s\S]*?<\/ActiveOrderFormalLossSummary>/)[0]
async function renderLoss(summary) {
  const app = vue.createSSRApp({
    template: lossTag,
    components: { ActiveOrderFormalLossSummary: FormalLoss },
    setup: () => ({ detail: { formalLossSummary: summary, processes } })
  })
  app.component('ElAlert', props => vue.h('aside', props.title))
  app.component('ElTableColumn', {})
  app.component('ElTable', {
    props: ['data', 'emptyText'],
    setup(props, { slots }) {
      return () => {
        const columns = slots.default()
        return vue.h('table', [
          vue.h('thead', columns.map(column => vue.h('th', column.props.label))),
          vue.h('tbody', props.data.length
            ? props.data.map(row => vue.h('tr', columns.map(column => vue.h('td', column.children?.default ? column.children.default({ row }) : row[column.props.prop]))))
            : props.emptyText)
        ])
      }
    }
  })
  return renderToString(app)
}

test('损耗汇总仅显示五列，按正式损耗类型逐行列出，对应到同一工序的具体报工人和审核人', async () => {
  const html = await renderLoss({
    status: 'PENDING', lossQuantity: null, blockers: [{ reason: '缺少正式生产反馈' }],
    sources: [
      { ...lossSource, lossQuantity: '3.5', lossDetails: [
        ...lossSource.lossDetails, polluted
      ] },
      { ...lossSource, routeProcessId: 22, eventId: '42' }
    ]
  })
  assert.equal(visibleText(html), '工序损耗类型损耗数量填写人审核人' +
    '首次清洗破损2.5 支张三李四首次清洗污染1 支张三李四再次清洗破损2.5 支王五赵六')
  assert.doesNotMatch(html, /<details|<summary|报工事件|9007199254740993|合计|异常/)
})

test('损耗汇总找不到对应报工时保留正式明细，不借用其他报工人员', async () => {
  const html = await renderLoss({ status: 'FROZEN', sources: [{ ...lossSource, eventId: '42' }] })
  assert.match(visibleText(html), /首次清洗破损2.5（单位未核实）未记录未记录$/)
})

test('没有损耗明细时仅显示表格空态，不把历史合计、待核实或无效来源当作损耗行', async () => {
  const summary = { status: 'VERIFIED', lossQuantity: 0, sources: [{ ...lossSource, lossQuantity: 0, lossDetails: [] }] }
  for (const [value, expected] of [
    [summary, '暂无损耗明细'],
    [{ status: 'HISTORICAL_FROZEN', sources: [], lossQuantity: 8 }, '暂无损耗明细'],
    [{ status: 'PENDING', sources: [] }, '损耗待核实'],
    [{ status: 'INVALID', sources: [] }, '损耗来源无效'],
    [undefined, '未返回损耗汇总']
  ]) {
    assert.equal(visibleText(await renderLoss(value)), '工序损耗类型损耗数量填写人审核人' + expected)
  }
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
