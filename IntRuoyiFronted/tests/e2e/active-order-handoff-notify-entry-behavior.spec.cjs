const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const descriptor = parse(fs.readFileSync(path.join(root, 'src/views/Profile/Index.vue'), 'utf8')).descriptor
const ast = ts.createSourceFile('notify.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declaration = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === 'canReadActiveOrderHandoffs'))
assert.ok(declaration)
const find = (node, predicate) => predicate(node) ? node : (node.children || []).map(child => find(child, predicate)).find(Boolean)
const panel = find(descriptor.template.ast, node => node.tag === 'ActiveOrderHandoffPanel')
assert.ok(panel)
const template = compileTemplate({ source: panel.loc.source, filename: 'result-entry.vue', id: 'result-entry', compilerOptions: { mode: 'function', prefixIdentifiers: false, cacheHandlers: false } })
assert.deepEqual(template.errors, [])
const render = Function('Vue', template.code)({ ...vue, resolveComponent: () => 'handoff-panel' })
const code = ts.transpileModule(declaration.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function entry(permissions, handoffTaskId) {
  const enabled = Function('computed', 'hasPermission', code + '; return canReadActiveOrderHandoffs;')(vue.computed, values => values.some(value => permissions.includes(value)))
  return render({ canReadActiveOrderHandoffs: enabled.value, route: { query: { handoffTaskId } } }, [])
}
test('ordinary profile has no business handoff list, prefetch, or detail without an original task', () => {
  const tab = find(descriptor.template.ast, node => node.tag === 'el-tab-pane' && node.props.some(p => ['handoffs', '交接列表'].includes(p.value?.content)))
  assert.equal(tab, undefined)
  assert.doesNotMatch(descriptor.scriptSetup.content, /myHandoffs/)
  assert.equal(entry(['mes:pro-feedback:query']).type, vue.Comment)
})
test('original notice opens only the read-only result and does not request the task list', () => {
  const result = entry(['mes:pro-feedback:query'], '1900000000000000001')
  assert.equal(result.type, 'handoff-panel')
  assert.ok(Object.hasOwn(result.props, 'result-only'))
  assert.deepEqual(result.props['initial-tasks'], [])
})
test('a notice id alone grants no business access', () => {
  assert.equal(entry(['system:notify-message:query'], '1900000000000000001').type, vue.Comment)
})
