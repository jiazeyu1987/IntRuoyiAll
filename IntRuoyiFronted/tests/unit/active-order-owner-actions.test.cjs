const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const descriptor = parse(source).descriptor
const script = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declaration = script.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(script) === 'isOwnedActiveOrder'))
const code = ts.transpileModule(declaration.getText(script), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const currentUser = { getUser: { id: 42 } }
const isOwnedActiveOrder = Function('currentUser', `${code}; return isOwnedActiveOrder`)(currentUser)
const elements = []
function walk(node) { if (node.type === 1) elements.push(node); for (const child of node.children || []) walk(child) }
walk(descriptor.template.ast)
const markers = [
  'data-team-leader-active-order-deviation', 'data-team-leader-remove-active-order',
  'data-team-leader-recalculate-output-rules',
  'data-team-leader-copy-latest-simulation-order', 'data-team-leader-cleanup-latest-simulation-order'
]
for (const marker of markers) test(`${marker}: cross-team action disabled and owner action retained`, () => {
  const item = elements.find(node => node.props.some(prop => prop.name === marker))
  assert.ok(item, marker)
  const expression = item.props.find(prop => prop.type === 7 && prop.arg?.content === 'disabled').exp.content
  const evaluate = Function('isOwnedActiveOrder', 'row', 'maintenanceSubmitting', 'activeOrderTestResetSubmitting', 'activeOrderSimulationSubmittingId', 'activeOrderRebuildSubmittingId', 'activeOrderVersionUpgradeSubmittingId', `return (${expression})`)
  const disabled = row => evaluate(isOwnedActiveOrder, row, false, false, undefined, undefined, undefined)
  assert.equal(disabled({ leaderUserId: 41, activeStatus: 'ACTIVE' }), true)
  assert.equal(disabled({ leaderUserId: '42', activeStatus: 'ACTIVE', businessStatus: 'ACTIVE' }), false)
  if (marker === 'data-team-leader-recalculate-output-rules') {
    assert.equal(disabled({ leaderUserId: 42, businessStatus: 'COMPLETED' }), true)
    assert.equal(disabled({ leaderUserId: 42, businessStatus: 'ACTIVE', temporaryFrozen: true }), true)
  }
  assert.equal(disabled({ activeStatus: 'ACTIVE' }), true)
  const title = item.props.find(prop => prop.type === 7 && prop.arg?.content === 'title')
  assert.ok(title?.exp.content.includes('ownerOnlyActionReason'))
})
test('uninitialized user never receives owner actions', () => {
  currentUser.getUser.id = 0
  try { assert.equal(isOwnedActiveOrder({ leaderUserId: 0 }), false) }
  finally { currentUser.getUser.id = 42 }
})

test('重算只提交已确认的所属订单和版本，成功刷新，取消与缺少版本都不写入', async () => {
  const vm = require('node:vm')
  const action = script.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(script) === 'handleRecalculateOutputRules'))
  const ids = fs.readFileSync(path.resolve(__dirname, '../../src/utils/exactJavaLong.ts'), 'utf8')
  const js = ts.transpileModule(`${ids}\n${action.getText(script)}\nexports.run = handleRecalculateOutputRules`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText
  const writes = [], errors = [], changes = []
  let refreshes = 0, cancel = false
  const context = {
    exports: {}, isOwnedActiveOrder, requireWritableHandoff: () => true, maintenanceSubmitting: { value: false },
    ElMessageBox: { confirm: async () => { if (cancel) throw 'cancel' } },
    recalculateTeamLeaderOutputRules: async (id, version) => { writes.push([id, version]); return 1 },
    MES_OUTPUT_RULES_RECALCULATED: 'recalculated',
    outputRuleEvents: { emit: (name, id) => changes.push([name, id]) },
    loadActiveOrders: async () => { refreshes++ }, resolveErrorMessage: e => e.message,
    ElMessage: { success: () => {}, error: message => errors.push(message) }
  }
  vm.runInNewContext(js, context)
  const row = { id: '2120759355572002878', workOrderCode: '881MO102723', leaderUserId: 42, version: 0 }
  await context.exports.run({ ...row, leaderUserId: 41 })
  await context.exports.run({ ...row, version: undefined })
  assert.match(errors[0], /订单版本/)
  cancel = true
  await context.exports.run(row)
  assert.deepEqual(writes, [])
  cancel = false
  await context.exports.run(row)
  assert.deepEqual(writes, [[row.id, 0]])
  assert.deepEqual(changes, [['recalculated', row.id]])
  assert.equal(refreshes, 1)
  assert.equal(context.maintenanceSubmitting.value, false)
})

test('重算后只有匹配的缓存生产订单需要重新加载，其他订单和检验草稿不受影响', () => {
  const panel = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
  const tree = ts.createSourceFile('panel.ts', parse(panel).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const listener = tree.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => d.name.getText(tree) === 'invalidateRecalculatedOrder'))
  const js = ts.transpileModule(listener.getText(tree), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const run = Function('isPqcMode', 'deviceState', 'id',
    `let deactivatedPqcRouteFullPath = '/cached'; ${js}; invalidateRecalculatedOrder(id); return deactivatedPqcRouteFullPath`)
  const cache = { runtimeConfigByProcessKey: { '123:1:2:3': {} }, employeeSwitchByKey: { '123:1:2:3:4:MES': {} } }
  const order = {
    selectedActiveOrder: { activeOrderId: 123 }, productionRuntimeCache: cache,
    productionActiveOrderSelectionRequestToken: 3, processSelectionRequestToken: 7, employeeSwitchRequestToken: 11
  }
  assert.equal(run({ value: false }, order, '456'), '/cached')
  assert.equal(run({ value: true }, order, '123'), '/cached')
  assert.equal(run({ value: false }, {}, '123'), '/cached')
  assert.equal(order.productionRuntimeCache, cache)
  assert.equal(run({ value: false }, order, '123'), undefined)
  assert.deepEqual(order.productionRuntimeCache, { runtimeConfigByProcessKey: {}, employeeSwitchByKey: {} })
  assert.equal(order.productionActiveOrderSelectionRequestToken, 4)
  assert.equal(order.processSelectionRequestToken, 8)
  assert.equal(order.employeeSwitchRequestToken, 12)
})
