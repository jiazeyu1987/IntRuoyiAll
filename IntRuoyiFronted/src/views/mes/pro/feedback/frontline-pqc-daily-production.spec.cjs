const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

function component(file) {
  const filename = __dirname + '/' + file + '.vue'
  const { descriptor, errors } = parse(readFileSync(filename, 'utf8'), { filename })
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: file })
  const template = compileTemplate({
    id: file, source: descriptor.template.content, filename,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  assert.deepEqual(template.errors, [])
  return script
}

function setup(file, props, request) {
  const js = ts.transpileModule(component(file).content, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS, esModuleInterop: true }
  }).outputText
  const exports = {}
  const imports = id => {
    if (id === 'vue') return vue
    if (id === '@/config/axios') return request
    throw new Error(id)
  }
  new Function('exports', 'require', 'useMessage', js)(exports, imports, () => ({ success() {} }))
  return exports.default.setup(props, { expose() {} })
}

test('production and inspection pages compile with the shared time input', () => {
  component('FrontlineFixedTemplatePanel')
  component('../route/index')
  component('../../../../components/SignatureCredentialInput/SignatureCredentialInput')
})

test('selecting production days carries both approved totals and never accepts typed quantities', async () => {
  const sent = []
  const form = setup('PqcDailyInspectionDialog', { save: async data => sent.push(data) })
  const task = { pqcTaskId: 11, inspectionRuleKey: 'FIRST', businessDate: '2026-12-26', taskStatus: 'PENDING' }
  const process = { activeOrderId: 8, qaProcessName: '精洗', pqcTaskOptions: [task], productionDays: [
    { date: '2026-12-26', quantity: 7000 }, { date: '2026-12-27', quantity: 5000 }
  ] }
  form.open(process, task, true)
  form.days.value[1].date = '2026-12-26'
  await form.submit()
  assert.equal(sent.length, 0)
  form.days.value[1].date = '2026-12-27'
  form.days.value[1].quantity = 8000
  await form.submit()
  assert.equal(sent[0].initialQuantity, 7000)
  assert.equal(sent[0].quantity, 5000)
  form.open({ ...process, productionDays: undefined }, task, false)
  assert.match(form.error.value, /未返回分日生产数据/)
  assert.equal(form.available.value.length, 0)
  form.open({ ...process, productionDays: [] }, task, false)
  assert.match(form.error.value, /暂无已审核通过的生产报工/)
  form.open({ ...process, productionDays: [], productionProblem: '未配置' }, task, false)
  assert.equal(form.error.value, '未配置')
  await form.submit()
  assert.equal(sent.length, 1)
})

test('mapping keeps long IDs, separate source, and requires a new choice if the source is removed', async () => {
  const posts = []
  const ids = ['2123251871435498522', '2123251871435498523']
  const form = setup('../route/RoutePqcMapping', {}, {
    get: async () => ({ routeVersionId: '21', production: ids.map(id => ({ id, name: id })),
      groups: [{ versionId: '91', revision: 2, inspections: [{ id: 'qa' }], bindings: [] }] }),
    post: async req => posts.push(req)
  })
  await form.open(1, '工艺路线')
  const row = form.rows.value[0]
  row.related = ids.slice()
  row.source = ids[1]
  await form.save()
  assert.equal(posts[0].data.bindings[0].source, ids[1])
  assert.deepEqual(posts[0].data.bindings[0].related, ids)
  row.related = []
  form.reconcile(row)
  await form.save()
  assert.equal(posts.length, 1)
})

test('order mapping starts at an unconfigured regulation, keeps the frozen IDs and protects saved groups', async () => {
  const urls = [], posts = []
  const routeVersionId = '2123251871393554544'
  const activeOrderId = '9223372036854775800'
  const url = '/mes/pro/route/pqc-mapping/in-process?activeOrderId=' + activeOrderId
  const form = setup('../route/RoutePqcMapping', {}, {
    get: async req => {
      urls.push(req.url)
      return { routeVersionId, routeVersion: 'V19', production: [{ id: '42', name: '精洗' }, { id: '53', name: '单包装' }],
        groups: [
          { versionId: '31', revision: 1, inspections: [{ id: '10' }],
            bindings: [{ qaId: '10', source: '53', related: ['53'] }] },
          { versionId: '21', revision: 0, inspections: [{ id: '9' }], bindings: [] }
        ] }
    },
    post: async req => posts.push(req)
  })
  await form.openOrder(activeOrderId, 'ORDER-1', 'IDI')
  assert.deepEqual(urls, [url])
  assert.equal(form.selected.value, '21')
  assert.equal(form.remaining.value, 1)
  const row = form.rows.value[0]
  row.related = ['42']
  form.reconcile(row)
  await form.save()
  assert.equal(posts[0].url, url)
  assert.deepEqual(posts[0].data, { routeVersionId, versionId: '21', revision: 0,
    bindings: [{ qaId: '9', related: ['42'], source: '42' }] })
  assert.equal(form.remaining.value, 0)
  assert.equal(form.readOnly.value, true)
  form.selected.value = '31'
  assert.equal(form.rows.value[0].source, '53')
  form.rows.value[0].related = ['42']
  form.reconcile(form.rows.value[0])
  await form.save()
  assert.equal(posts.length, 1)
  await form.open('1', 'IDI')
  assert.equal(urls[1], '/mes/pro/route/pqc-mapping?routeId=1')
  assert.equal(form.readOnly.value, false)
})

test('order mapping never uses the active route when the order snapshot is missing', async () => {
  const urls = []
  const form = setup('../route/RoutePqcMapping', {}, {
    get: async req => { urls.push(req.url); throw new Error('缺少工单锁定的检验规程') }
  })
  await form.openOrder('8', 'ORDER-1', 'IDI')
  assert.deepEqual(urls, ['/mes/pro/route/pqc-mapping/in-process?activeOrderId=8'])
  assert.equal(form.config.value, undefined)
  assert.equal(form.error.value, '缺少工单锁定的检验规程')
})

test('small order notice is scoped to selected order and withdrawal takes precedence', () => {
  const src = readFileSync(__dirname + '/FrontlineFixedTemplatePanel.vue', 'utf8')
  const script = src.slice(src.indexOf('const pqcProductionNotice ='), src.indexOf('const getPqcProcessForTaskOption ='))
  const order = vue.ref({ activeOrderId: 8 })
  const processes = vue.ref([{ activeOrderId: 8, pqcTaskOptions: [{ productionNotice: '生产已补报' }] },
    { activeOrderId: 9, pqcTaskOptions: [{ productionNotice: '生产已撤回' }] }])
  const notice = new Function('computed', 'allSwitchablePqcProcessOptions', 'selectedActiveOrder',
    script + 'return pqcProductionNotice')(vue.computed, processes, order)
  assert.equal(notice.value, '生产已补报')
  processes.value[0].pqcTaskOptions.push({ productionNotice: '生产已撤回' })
  assert.equal(notice.value, '生产已撤回')
  order.value = { activeOrderId: 10 }
  assert.equal(notice.value, undefined)
})

test('a production change updates only the pending quantity, keeping signed figures and drafts', () => {
  const src = readFileSync(__dirname + '/FrontlineFixedTemplatePanel.vue', 'utf8')
  const start = src.indexOf('selected.productionDays = refreshed.productionDays')
  const end = src.indexOf('const pollPqcTaskLocks', start)
  assert.ok(start >= 0 && end > start)
  const refresh = new Function('selected', 'refreshed', src.slice(start, src.lastIndexOf('}', end)))
  const signed = { pqcTaskId: 1, taskStatus: 'SUBMITTED', productionEvidence: 'original', dailyProductionQuantity: 7000 }
  const pending = { pqcTaskId: 2, taskStatus: 'PENDING', dailyProductionQuantity: 7000, reportedDailyQuantity: 7000 }
  const selected = { pqcTaskOptions: [signed, pending] }
  const refreshed = { pqcTaskOptions: [
    { ...signed, productionNotice: '生产已更正' },
    { ...pending, reportedDailyQuantity: 6800, productionEvidence: 'corrected' }
  ] }
  refresh(selected, refreshed)
  assert.equal(signed.productionNotice, '生产已更正')
  assert.equal(signed.dailyProductionQuantity, 7000)
  assert.equal(signed.productionEvidence, 'original')
  assert.equal(pending.reportedDailyQuantity, 6800)
  assert.equal(pending.productionEvidence, 'corrected')
  delete refreshed.pqcTaskOptions[1].productionEvidence
  delete refreshed.pqcTaskOptions[1].reportedDailyQuantity
  refresh(selected, refreshed)
  assert.equal(pending.productionEvidence, undefined)
  assert.equal(pending.reportedDailyQuantity, undefined)

  const returned = { ...signed, taskStatus: 'PENDING', returnedSubmission: { row: { rejectedReviewId: 31 } } }
  refresh({ pqcTaskOptions: [returned] }, { pqcTaskOptions: [
    { ...returned, productionNotice: '生产已撤回' }
  ] })
  assert.equal(returned.productionNotice, '生产已撤回')
  assert.equal(returned.dailyProductionQuantity, 7000)
  assert.equal(returned.productionEvidence, 'original')
})

function dailyQuantityCell() {
  const { descriptor } = parse(readFileSync(__dirname + '/FrontlineFixedTemplatePanel.vue', 'utf8'))
  const template = descriptor.template.content
  const start = template.indexOf('<small v-if="row.inspectionDay">')
  const end = template.indexOf('</small>', start)
  assert.ok(start >= 0 && end > start)
  const render = vue.compile(template.slice(start, end + '</small>'.length))
  return async (dailySource, productionProblem) => {
    const row = { inspectionDay: '2026-12-26', dailySource, process: { productionProblem } }
    const html = await renderToString(vue.createSSRApp({ render, setup: () => ({ row }) }))
    return html.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim()
  }
}

test('a rejected inspection keeps the signed daily quantity while editable and after re-signing', async () => {
  const display = dailyQuantityCell()
  const signed = { dailyProductionQuantity: 250, taskStatus: 'SUBMITTED', productionEvidence: 'original' }
  const returned = { ...signed, taskStatus: 'PENDING', returnedSubmission: { row: { rejectedReviewId: 31 } } }
  assert.equal(await display(signed), '2026-12-26 250 支')
  assert.equal(await display(returned), '2026-12-26 250 支')
  assert.equal(await display({ ...returned, productionNotice: '生产已撤回' }), '2026-12-26 250 支')
  const resubmitted = { ...returned, returnedSubmission: undefined, taskStatus: 'SUBMITTED', currentReviewStatus: 'PENDING' }
  assert.equal(await display(resubmitted), '2026-12-26 250 支')
  assert.equal(await display({ ...resubmitted, taskStatus: 'CONFIRMED', currentReviewStatus: 'APPROVED',
    productionNotice: '生产已补报' }), '2026-12-26 250 支')
})

test('an unsigned inspection shows live approved output and never reuses a withdrawn daily quantity', async () => {
  const display = dailyQuantityCell()
  const pending = { dailyProductionQuantity: 100, taskStatus: 'PENDING' }
  assert.equal(await display({ ...pending, reportedDailyQuantity: 250 }), '2026-12-26 250 支')
  assert.equal(await display(pending), '2026-12-26 暂无有效报工')
  assert.equal(await display(pending, '请先在工艺路线中配置产量来源'), '2026-12-26 请先在工艺路线中配置产量来源')
})
