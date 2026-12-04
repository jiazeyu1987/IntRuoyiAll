const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/dcc/controlled-file/detail/index.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const elements = descriptor.template.ast.children.filter(node => node.type === 1)
const main = elements.find(node => node.tag === 'template' && node.props.some(p => p.name === 'else'))
const branches = elements.slice(0, elements.indexOf(main) + 1)
const ast = ts.createSourceFile('detail.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const layout = ast.statements.find(node => node.declarationList?.declarations.some(d => d.name.text === 'useControlledDetailLayout'))
const condition = node => node.props.find(p => ['if', 'else-if', 'else'].includes(p.name))
const evaluate = (expression, state) => vm.runInNewContext(expression, state)
function visible(state) {
  const branch = branches.find(node => !condition(node).exp || evaluate(condition(node).exp.content, state))
  if (branch !== main) return branch.props.find(p => p.name === 'data-testid')?.value.content || branch.tag
  const context = { computed: read => ({ get value() { return read() } }),
    isBrowserTraceabilityPage: { value: !!state.traceability }, isApprovalUploadHandlingPage: { value: !!state.handling },
    fileDetail: { value: state.fileDetail } }
  vm.runInNewContext(`${layout.getText(ast)}; result = useControlledDetailLayout.value`, context)
  return context.result ? 'new-layout' : 'legacy-layout'
}
const initial = { distributionReadMode: false, accessExplanationError: '', fileDetail: undefined,
  isWorkingBrowserDetailCurrent: false, viewerMode: false }

test('operation entry and reload show loading until the current file is ready, then enter the new layout', () => {
  assert.equal(visible(initial), 'dcc-detail-loading')
  const ready = { ...initial, fileDetail: { id: '21', status: 'ACTIVE' }, isWorkingBrowserDetailCurrent: true }
  assert.equal(visible(ready), 'new-layout')
  assert.equal(visible({ ...ready, isWorkingBrowserDetailCurrent: false }), 'dcc-detail-loading')
  assert.equal(visible({ ...ready, fileDetail: undefined }), 'dcc-detail-loading')
  assert.equal(visible({ ...ready, fileDetail: { id: '22', status: 'CONTROLLED_PENDING_EFFECTIVE' } }), 'new-layout')
})

test('read failures retain their error view and special reading modes retain their entry', () => {
  assert.equal(visible({ ...initial, accessExplanationError: '无权查看文件' }), 'ContentWrap')
  assert.equal(visible({ ...initial, distributionReadMode: true }), 'DistributionReadPanel')
  assert.equal(visible({ ...initial, viewerMode: true }), 'dcc-detail-loading')
  assert.equal(visible({ ...initial, viewerMode: true, fileDetail: { id: '21' }, isWorkingBrowserDetailCurrent: true }), 'ContentWrap')
})

test('the complete detail script and template compile with the loading branch', () => {
  const script = compileScript(descriptor, { id: 'detail-loading' })
  const compiled = compileTemplate({ source: descriptor.template.content, filename, id: 'detail-loading',
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(compiled.errors, [])
})

test('all ordinary detail entries use the new layout for every lifecycle status', () => {
  const lifecycle = fs.readFileSync(path.resolve(__dirname, '../../src/views/dcc/controlled-file/shared/lifecycle.ts'), 'utf8')
  const statuses = [...lifecycle.match(/DCC_CONTROLLED_FILE_STATUSES = \[([\s\S]*?)\]/)[1].matchAll(/'([^']+)'/g)].map(match => match[1])
  assert.ok(statuses.includes('PENDING_SUPERVISOR_REVIEW'))
  for (const status of statuses) {
    const state = { ...initial, fileDetail: { id: '22', status }, isWorkingBrowserDetailCurrent: true }
    assert.equal(visible(state), 'new-layout', status)
    assert.equal(visible({ ...state, traceability: true }), 'new-layout', status)
    assert.equal(visible({ ...state, handling: true }), 'legacy-layout', status)
  }
})

test('submitting a revision opens the exact candidate identity in the new layout', async () => {
  const navigation = { exports: {} }
  const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/dcc/controlled-file/shared/submitted-application-navigation.ts'), 'utf8')
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, navigation)
  const submitted = ast.statements.find(node => node.declarationList?.declarations.some(d => d.name.text === 'handleApplicationSubmitted'))
  const routes = []
  const context = { ...navigation.exports, message: { success() {} }, controlledFileId: { value: '21' },
    route: { query: { management: '1', from: 'browser', returnTo: '/dcc/controlled-file/browser', taskId: 'old-task' } },
    router: { push: async route => routes.push(route) }, reloadAll: async () => { throw Error('must open candidate') } }
  vm.runInNewContext(ts.transpileModule(submitted.getText(ast) + '; exports.submit = handleApplicationSubmitted', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, { ...context, exports: context })
  await context.submit('9007199254740993')
  assert.equal(routes[0].path, '/dcc/controlled-file/detail/9007199254740993')
  assert.equal(routes[0].query.taskId, undefined)
  assert.equal(visible({ ...initial, fileDetail: { id: '9007199254740993', status: 'PENDING_SUPERVISOR_REVIEW' }, isWorkingBrowserDetailCurrent: true }), 'new-layout')
})

test('new detail header retains withdrawal and failure/withdrawn actions with their original guards', () => {
  const section = main.children.find(node => node.type === 1 && condition(node)?.exp?.content === 'useControlledDetailLayout')
  const nodes = []
  function visit(node) {
    if (node.type === 1) nodes.push(node)
    for (const child of node.children || []) visit(child)
  }
  visit(section)
  const withdraw = nodes.find(node => node.props.some(prop => prop.name === 'data-testid' && prop.value?.content === 'dcc-withdraw-application'))
  assert.equal(condition(withdraw).exp.content, 'canWithdraw')
  assert.ok(withdraw.props.some(prop => prop.name === 'on' && prop.arg?.content === 'click' && prop.exp.content === 'handleWithdraw'))
  for (const [command, allowed] of [['retry-stamp', 'detailActionState.canRetryFinalization && canRetryStampPermission'], ['delete-withdrawn-flow', 'canDeleteWithdrawnFlow'], ['resubmit-withdrawn-flow', 'canResubmitWithdrawnFlow']]) {
    const action = nodes.find(node => node.props.some(prop => prop.name === 'on' && prop.exp?.content === `handleDetailDangerCommand('${command}')`))
    assert.equal(condition(action).exp.content, `showDetailManagementActions && ${allowed}`)
  }
})
