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
  'data-team-leader-copy-latest-simulation-order', 'data-team-leader-cleanup-latest-simulation-order'
]
for (const marker of markers) test(`${marker}: cross-team action disabled and owner action retained`, () => {
  const item = elements.find(node => node.props.some(prop => prop.name === marker))
  assert.ok(item, marker)
  const expression = item.props.find(prop => prop.type === 7 && prop.arg?.content === 'disabled').exp.content
  const evaluate = Function('isOwnedActiveOrder', 'row', 'maintenanceSubmitting', 'activeOrderTestResetSubmitting', 'activeOrderSimulationSubmittingId', 'activeOrderRebuildSubmittingId', 'activeOrderVersionUpgradeSubmittingId', `return (${expression})`)
  const disabled = row => evaluate(isOwnedActiveOrder, row, false, false, undefined, undefined, undefined)
  assert.equal(disabled({ leaderUserId: 41, activeStatus: 'ACTIVE' }), true)
  assert.equal(disabled({ leaderUserId: '42', activeStatus: 'ACTIVE' }), false)
  assert.equal(disabled({ activeStatus: 'ACTIVE' }), true)
  const title = item.props.find(prop => prop.type === 7 && prop.arg?.content === 'title')
  assert.ok(title?.exp.content.includes('ownerOnlyActionReason'))
})
test('uninitialized user never receives owner actions', () => {
  currentUser.getUser.id = 0
  try { assert.equal(isOwnedActiveOrder({ leaderUserId: 0 }), false) }
  finally { currentUser.getUser.id = 42 }
})
