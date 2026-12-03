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
    isBrowserTraceabilityPage: { value: false }, isApprovalUploadHandlingPage: { value: false },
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
