const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const root = path.resolve(__dirname, '../..')
const component = name => parse(fs.readFileSync(path.join(root, `src/views/dcc/controlled-file/${name}/index.vue`), 'utf8')).descriptor
const browser = component('browser')
const detail = component('detail')
const ast = descriptor => ts.createSourceFile('component.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declarations = (descriptor, names) => {
  const source = ast(descriptor)
  return source.statements.filter(row => row.declarationList?.declarations.some(item => names.includes(item.name.text)))
    .map(row => row.getText(source)).join('\n')
}
const run = (source, context) => vm.runInNewContext(ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)

test('both revision entries select the version tab and preserve the selected working body', () => {
  for (const intent of ['PARTIAL', 'REPLACEMENT']) {
    for (const status of ['ACTIVE', 'WORKING']) {
      const opened = []
      const context = {
        checkPermi: () => true, canStartRevision: () => true,
        openManagement: (...args) => opened.push(args), message: { warning: text => assert.fail(text) }
      }
      run(declarations(browser, ['openRevision']) + '\nthis.open = openRevision', context)
      context.open({ id: '2054545668044084691', status, canEditFile: true,
        revisionBaseActiveControlledFileId: '2054545668044084690' }, intent)
      assert.equal(opened[0][0], status === 'WORKING' ? '2054545668044084690' : '2054545668044084691')
      assert.equal(opened[0][1].tab, 'version')
      assert.equal(opened[0][1].revisionIntent, intent)
      assert.equal(opened[0][1].revisionIterationId, status === 'WORKING' ? '2054545668044084691' : undefined)
    }
  }
})

test('initial detail and reused detail select the requested tab; ordinary detail opens overview', () => {
  const source = ast(detail)
  const watcher = source.statements.find(row => ts.isExpressionStatement(row)
    && row.getText(source).startsWith('watch(() => route.fullPath,'))
  assert.ok(watcher)
  for (const tab of ['version', undefined, 'unknown']) {
    const context = { route: { query: { tab } }, ref: value => ({ value }),
      controlledRevisionVisible: { value: true }, watch: (_, callback) => { context.navigate = callback } }
    run(declarations(detail, ['controlledDetailTab']) + '\nthis.tab = controlledDetailTab;\n' + watcher.getText(source), context)
    assert.equal(context.tab.value, tab === 'version' ? 'version' : 'overview')
    for (const nextTab of ['version', undefined]) {
      context.route.query.tab = nextTab
      context.controlledRevisionVisible.value = true
      context.navigate()
      assert.equal(context.tab.value, nextTab === 'version' ? 'version' : 'overview')
      assert.equal(context.controlledRevisionVisible.value, false)
    }
  }
})

test('both changed Vue templates compile', () => {
  for (const descriptor of [browser, detail]) {
    assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: 'component.vue', id: 'revision-tab' }).errors, [])
  }
})
