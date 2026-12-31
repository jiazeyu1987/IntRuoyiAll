const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const attr = (node, name) => node.props.find(prop => prop.type === 6 && prop.name === name)
const directive = (node, name, argument) => node.props.find(prop => prop.type === 7 && prop.name === name && (!argument || prop.arg?.content === argument))
function elements(node, predicate, parents = []) {
  const matches = node.type === 1 && predicate(node) ? [{ node, parents }] : []
  for (const child of node.children || []) matches.push(...elements(child, predicate, [...parents, node]))
  return matches
}
function runDeclaration(page, name, context) {
  const source = parse(page).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('actual.ts', source, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(node => ts.isVariableStatement(node) && node.declarationList.declarations.some(d => ts.isIdentifier(d.name) && d.name.text === name))
  assert.ok(statement, `真实页面必须保留 ${name}`)
  vm.runInNewContext(ts.transpileModule(statement.getText(ast) + `\nexports.action=${name}`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return context.exports.action
}
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
const productionLeaderDetail = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/processpool/ActiveOrderSubmissionDetailPage.vue'),
  'utf8'
)
const batchExecutionDetail = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch/BatchExecutionActiveOrderDetailPage.vue'),
  'utf8'
)
const batchVoidedDetail = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch/BatchVoidedPage.vue'),
  'utf8'
)
const nonconformanceDetail = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/edhr-nonconformance/NonconformanceReviewPage.vue'),
  'utf8'
)
const marker = source.indexOf('data-pqc-production-release-detail')
assert.ok(marker >= 0, 'PQC release needs a detail action')
assert.ok(marker < source.indexOf('data-pqc-production-release-approve'), 'Detail precedes release')
assert.match(source, /@click="openActiveOrderDetail\(row\)"/)
assert.match(source, /:disabled="!hasActiveOrderDetail\(row\)"/)
const start = source.indexOf('const openActiveOrderDetail =')
const end = source.indexOf('\nconst ', start + 1)
assert.ok(start >= 0 && end > start)
const handler = source.slice(start, end)
assert.match(handler, /openPqcReleaseFromRoute\(\)/)
assert.doesNotMatch(handler, /loadActiveOrderDetail\(/, '重复打开同一详情必须重新核对正式回执与签名')
assert.match(handler, /navigatePqcReleaseSelection\(row, 'detail'\)/)
const loaderStart = source.indexOf('const loadActiveOrderDetail =')
const loader = source.slice(loaderStart, source.indexOf('\nconst ', loaderStart + 1))
assert.match(loader, /getPqcProductionReleaseOrderDetail\(applicationId, /)
assert.doesNotMatch(loader, /workOrderId|getTeamLeaderActiveOrderDetail|\|\|/)
assert.match(source, /loadActiveOrderDetail\(context.applicationId\)/)
assert.doesNotMatch(handler, /router\.push|router\.replace|getTeamLeaderActiveOrderDetail/)
const detailPages = [
  ['生产班长/活跃工单', productionLeaderDetail, 'data-team-leader-active-order-detail-back', 'goBack'],
  ['批次执行/历史追溯', batchExecutionDetail, 'data-edhr-batch-source-detail-back', 'goBack'],
  ['PQC生产放行', source, 'data-pqc-production-release-detail-back', 'handleDetailBack'],
  ['批次执行作废', batchVoidedDetail, 'data-edhr-batch-voided-detail-back', 'detailVisible = false'],
  ['不合格评审', nonconformanceDetail, 'data-edhr-ncr-active-order-detail-back', 'closeOrderDetail']
]

for (const [name, page, backMarker, click] of detailPages) {
  const matches = elements(parse(page).descriptor.template.ast, node => node.tag === 'el-button' && attr(node, backMarker))
  assert.equal(matches.length, 1, name + ' 详情必须有唯一返回按钮')
  const { node: button, parents } = matches[0]
  const layout = parents.at(-1)
  assert.equal(layout.tag, 'ActiveOrderDetailLayout', name)
  assert.equal(layout.children.filter(node => node.type === 1).at(-1), button, name + ' 返回按钮必须位于底部')
  assert.ok(!directive(button, 'if'), name + ' 返回按钮在所有详情状态下可用')
  assert.equal(directive(button, 'on', 'click')?.exp?.content, click, name)
  assert.ok(button.children.some(node => node.type === 2 && node.content.trim() === '返回'))
}

const backCalls = []
const leaderContext = { exports: {}, inProcessReadOnly: { value: false }, router: { back: () => backCalls.push('back'), push: path => backCalls.push(path) } }
const leaderBack = runDeclaration(productionLeaderDetail, 'goBack', leaderContext)
leaderBack()
leaderContext.inProcessReadOnly.value = true
leaderBack()
assert.deepEqual(backCalls, ['back', '/mes/pro/in-process-order'])
assert.match(batchExecutionDetail, /const path = resolveReturnPath\(\)\s+await router\.push\(\{\s+path,/)
assert.match(batchExecutionDetail, /query: path === reverseTraceHistoryPath && typeof route\.query\.historyListState === 'string'\s+\? \{ historyListState: route\.query\.historyListState \}\s+: \{\}/, '返回历史追溯列表时传递原列表筛选状态')
const closeContext = { exports: {}, orderDetailSequence: 7 }
for (const key of ['orderDetailVisible', 'orderDetailLoading', 'orderDetail', 'orderDetailReview', 'orderDetailSummary', 'orderDetailError']) closeContext[key] = { value: true }
runDeclaration(nonconformanceDetail, 'closeOrderDetail', closeContext)()
assert.equal(closeContext.orderDetailSequence, 8, '返回时使正在读取的旧详情失效')
assert.equal(closeContext.orderDetailVisible.value, false)
assert.equal(closeContext.orderDetailLoading.value, false)
for (const key of ['orderDetail', 'orderDetailReview', 'orderDetailSummary']) assert.equal(closeContext[key].value, undefined)
assert.equal(closeContext.orderDetailError.value, '')

const sharedLayout = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderDetailLayout.vue'),
  'utf8'
)
assert.match(sharedLayout, /class="active-order-detail-layout"/)
assert.match(sharedLayout, /display:\s*grid/)
assert.match(sharedLayout, /gap:\s*16px/)
assert.match(sharedLayout, /<slot\s*(?:\/>|><\/slot>)/)

console.log('PASS: active-order detail return actions preserve their current layout, navigation and cleanup contracts')

async function verifyPqcDetailBack() {
  const originalQuery = { applicationId: '101', workTaskId: '202', releaseMode: 'detail', workOrderCode: 'WO-001', custom: ['a', 'b'] }
  const replacements = []
  let clearCount = 0
  let reloadCount = 0
  const context = {
    exports: {},
    route: { query: originalQuery },
    router: { replace: async location => { replacements.push(location) } },
    message: { error: message => assert.fail(message) },
    resolveErrorMessage: error => String(error),
    clearOrderDetail: () => clearCount++,
    openPqcReleaseFromRoute: async () => reloadCount++
  }
  const back = runDeclaration(source, 'handleDetailBack', context)
  await back()
  assert.equal(replacements.length, 1)
  assert.deepEqual(Object.keys(replacements[0].query).sort(), ['custom', 'workOrderCode'])
  assert.equal(replacements[0].query.workOrderCode, 'WO-001')
  assert.deepEqual(replacements[0].query.custom, ['a', 'b'])
  assert.equal(originalQuery.applicationId, '101', '不直接修改当前路由对象')
  assert.equal(clearCount, 0, '路由 watcher 统一清理详情')
  assert.equal(reloadCount, 0, '路由 watcher 统一刷新，避免重复请求')
  context.route.query = { workOrderCode: 'WO-001' }
  await back()
  assert.equal(replacements.length, 1)
  assert.equal(clearCount, 1)
  assert.equal(reloadCount, 1, '没有路由详情参数时仍重新加载列表')
}
verifyPqcDetailBack().catch(error => { console.error(error); process.exitCode = 1 })
