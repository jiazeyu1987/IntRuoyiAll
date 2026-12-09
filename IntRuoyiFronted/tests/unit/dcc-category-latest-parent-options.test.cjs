const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const { ref, computed } = require('vue')

function host() {
  const source = fs.readFileSync('src/views/dcc/controlled-file/categories/index.vue', 'utf8')
  const { descriptor } = parse(source)
  compileScript(descriptor, { id: 'category-parent-refresh' })
  const result = compileTemplate({ source: descriptor.template.content, filename: 'categories.vue', id: 'category-parent-refresh' })
  assert.deepEqual(result.errors, [])
  const ast = ts.createSourceFile('categories.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const names = ['loadData', 'openForm', 'ensureActiveTabLoaded', 'categoryTreeOptions']
  const actual = ast.statements.filter(n => ts.isVariableStatement(n) && n.declarationList.declarations.some(d => names.includes(d.name.text))).map(n => n.getText(ast)).join('\n')
  const treeModule = { exports: {} }
  Function('exports', ts.transpileModule(fs.readFileSync('src/utils/tree.ts', 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(treeModule.exports)
  const calls = []
  const state = {
    categories: ref([]), directories: ref([]), fileTypeTaxonomies: ref([]), categoryRevision: ref(0),
    loading: ref(false), categoryFormMounted: ref(false), ref, computed,
    handleTree: treeModule.exports.handleTree, markTabPaneMounted() {}, nextTick: async () => {},
    getFileCategoryList: async () => {
      if (state.fail) throw new Error('类别加载失败')
      return [{ id: 908781, name: 'qms', parentId: null, fileTypeTaxonomyId: 223 }]
    },
    getDirectoryTree: async () => [], getFileTypeTaxonomyList: async () => [{ id: 223, name: 'qms' }],
    formRef: ref({ open: (type, payload) => calls.push(payload) }), message: { error() {} },
    require: () => ({})
  }
  const keys = Object.keys(state)
  const compiled = ts.transpileModule(actual + '\nreturn { openForm, ensureActiveTabLoaded }', { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  return { state, calls, handlers: Function(...keys, compiled)(...keys.map(k => state[k])) }
}

test('opening a category form refreshes stale data and offers the new third-level type category using its category ID', async () => {
  const { state, calls, handlers } = host()
  await handlers.openForm('create')
  assert.equal(calls[0].categories[0].name, 'qms')
  assert.equal(calls[0].categories[0].id, 908781)
  assert.equal(calls[0].categories[0].fileTypeTaxonomyId, 223)
  assert.equal(state.loading.value, false)
})

test('returning to the category list refreshes after types were created in another tab', async () => {
  const { state, handlers } = host()
  await handlers.ensureActiveTabLoaded('list')
  state.categories.value = []
  await handlers.ensureActiveTabLoaded('list')
  assert.equal(state.categories.value[0].name, 'qms')
  assert.equal(state.categoryRevision.value, 2)
})

test('a failed category refresh does not open a form with an empty parent list', async () => {
  const { state, calls, handlers } = host()
  state.fail = true
  await assert.rejects(handlers.openForm('create'), /类别加载失败/)
  assert.equal(calls.length, 0)
  assert.equal(state.loading.value, false)
})
