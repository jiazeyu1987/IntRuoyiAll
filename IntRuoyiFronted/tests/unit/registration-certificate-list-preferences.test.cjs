const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'),
  path = require('node:path'),
  ts = require('typescript'),
  vue = require('vue')
const transpile = (source) =>
  ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
const evaluate = (code, requireFn) => {
  const out = {}
  new Function('exports', 'require', transpile(code))(out, requireFn)
  return out
}
const load = (file) =>
  evaluate(fs.readFileSync(file, 'utf8'), (id) =>
    load(path.resolve(path.dirname(file), id + '.ts'))
  )
const model = load('src/views/dcc/registration-certificate/index/listModel.ts')
const renderer = vue.createRenderer({
  createElement: () => ({}),
  createText: () => ({}),
  createComment: () => ({}),
  insert() {},
  remove() {},
  setText() {},
  setElementText() {},
  parentNode: () => null,
  nextSibling: () => null,
  patchProp() {}
})
const settle = async () => {
  await vue.nextTick()
  await Promise.resolve()
  await vue.nextTick()
  await Promise.resolve()
}
test('column preferences isolate all seven modes, preserve legacy values and widths, and persist restored defaults', async () => {
  const saved = new Map(),
    savedKeys = [],
    legacy = {
      columns: [
        { key: 'expiryDate', visible: false, width: 231 },
        { key: 'ownerCompanyName', visible: true, width: 245 }
      ]
    }
  const api = {
    getUserTableColumnConfig: async (key) =>
      key.endsWith('attributeModificationV2') ? legacy : saved.get(key),
    saveUserTableColumnConfig: async (value) => {
      saved.set(value.tableKey, JSON.parse(JSON.stringify(value)))
      savedKeys.push(value.tableKey)
    }
  }
  const hook = evaluate(
    fs.readFileSync(
      'src/views/dcc/registration-certificate/index/useCurrentListColumns.ts',
      'utf8'
    ),
    (id) => (id === 'vue' ? vue : id.includes('/api/') ? api : model)
  ).useCurrentListColumns
  const applied = vue.ref({ combinedFilters: {} })
  let state
  const app = renderer.createApp({
    setup() {
      state = hook(applied)
      return () => null
    }
  })
  app.mount({})
  await settle()
  assert.equal(
    state.columns.value.find((column) => column.key === 'ownerCompanyName').visible,
    true
  )
  assert.equal(state.columns.value.find((column) => column.key === 'expiryDate').width, 231)
  assert.equal(state.columns.value.find((column) => column.key === 'expiryDate').visible, false)
  assert.deepEqual(
    state.columns.value.slice(0, 2).map((column) => column.key),
    ['certificateType', 'status']
  )
  for (let mask = 1; mask < 8; mask++) {
    applied.value = {
      combinedFilters: { certificateType: model.certificateTypes.filter((_, i) => mask & (1 << i)) }
    }
    await settle()
    await state.reset()
    const first = state.columns.value.find((column) => column.key === 'firstApprovalDate')
    assert.equal(Boolean(first), state.types.value.includes('CE'))
    if (first) {
      assert.equal(first.label, '首次批准日期')
      assert.equal(first.sortable, 'custom')
      assert.equal(first.visible, true)
    }
    assert.deepEqual(
      state.columns.value
        .filter((column) => column.visible && column.key !== 'actions')
        .map((column) => column.key),
      model.defaultKeys(state.types.value)
    )
    assert.equal(
      state.columns.value.find((column) => column.key === 'ownerCompanyName').visible,
      false
    )
  }
  assert.equal(new Set(savedKeys).size, 7)
  const firstApproval = () => state.columns.value.find((column) => column.key === 'firstApprovalDate')
  firstApproval().visible = false
  firstApproval().width = 217
  await state.save()
  applied.value = { combinedFilters: { certificateType: ['CE'] } }
  await settle()
  assert.equal(firstApproval().visible, true)
  applied.value = { combinedFilters: {} }
  await settle()
  assert.equal(firstApproval().visible, false)
  assert.equal(firstApproval().width, 217)
  await state.reset()
  assert.equal(firstApproval().visible, true)
  assert.equal(legacy.columns[0].visible, false)
  applied.value = { combinedFilters: { certificateType: ['DOMESTIC'] } }
  await settle()
  assert.equal(state.columns.value.find((column) => column.key === 'expiryDate').visible, true)
  assert.equal(
    state.columns.value.find((column) => column.key === 'ownerCompanyName').visible,
    false
  )
  const savePreference = api.saveUserTableColumnConfig
  api.saveUserTableColumnConfig = async () => { throw new Error('写入被拒绝') }
  await state.save(state.columns.value.map(c => c.key === 'expiryDate' ? { ...c, visible: false } : c))
  assert.equal(state.columns.value.find(c => c.key === 'expiryDate').visible, true)
  assert.match(state.loadError.value, /未保存.*写入被拒绝/)
  api.saveUserTableColumnConfig = savePreference
  await state.load()
  assert.equal(state.loadError.value, '')
  app.unmount()
})
