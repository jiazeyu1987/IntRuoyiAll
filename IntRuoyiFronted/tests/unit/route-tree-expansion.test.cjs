const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/RouteTreePanel.vue')
const descriptor = parse(fs.readFileSync(filename, 'utf8')).descriptor
const cacheKey = 'mes:route-tree:expanded:1:1:1'
function setup(cache = new Map(), userId = 1) {
  const exports = {}
  const errors = []
  const scope = vue.effectScope()
  const hooks = {}
  const state = { calls: 0, rows: [] }
  const code = descriptor.scriptSetup.content + '\nObject.assign(exports, { rows, tree, comparisonLabel, searchEmptyText, expandedTreeNodeKeys, saveNodeExpansion, toggleAllExpansion, treeRef })'
  scope.run(() => vm.runInNewContext(ts.transpileModule(code, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText, {
    ...vue, exports, setTimeout, clearTimeout, onMounted(fn) { hooks.mount = fn }, onActivated(fn) { hooks.activate = fn }, defineExpose() {}, defineEmits: () => () => {},
    useMessage: () => ({ error: value => errors.push(value) }),
    localStorage: { getItem: key => cache.get(key) ?? null, setItem: (key, value) => cache.set(key, value) },
    require: name => name === '@/utils/auth'
      ? { authContextRevision: vue.ref(0), getTenantId: () => 1, getVisitTenantId: () => undefined }
      : name === '@/store/modules/user' ? { useUserStore: () => ({ getUser: { id: userId } }) }
      : name === '@/api/mes/pro/route/tree' ? { RouteTreeApi: { list: async () => {
        state.calls++
        if (state.failure) throw state.failure
        return state.rows
      } } }
      : name === './routeError' ? { resolveRouteOperationErrorMessage: error => error.message } : {}
  }))
  return { ...exports, errors, hooks, state, stop: () => scope.stop() }
}
test('nested groups without templates keep their flows and never imply a matching structure', async () => {
  const h = setup()
  try {
    h.state.rows = [
      { id: '2123251871393554457', parentId: '2123251871393554458', nodeType: 'FLOW', activeRouteVersionId: '11', different: null },
      { id: '2123251871393554458', parentId: '2123251871393554456', nodeType: 'GROUP', missingTemplate: true },
      { id: '2123251871393554456', nodeType: 'GROUP', missingTemplate: true }
    ]
    const initial = h.hooks.mount()
    h.hooks.activate()
    await initial
    assert.equal(h.state.calls, 1)
    const root = h.tree.value[0]
    assert.equal(root.flowCount, 1)
    assert.equal(root.missingTemplate, true)
    const nested = root.children[0]
    assert.equal(nested.missingTemplate, true)
    assert.equal(nested.children[0].activeRouteVersionId, '11')
    assert.equal(h.comparisonLabel(nested), '未比较')
    assert.equal(h.comparisonLabel(nested.children[0]), '未比较')
    assert.equal(h.comparisonLabel({ different: false }), '与父级一致')
    assert.equal(h.comparisonLabel({ different: true }), '有差异')
    await h.hooks.activate()
    assert.equal(h.state.calls, 2)
  } finally { h.stop() }
})

test('a failed tree request does not invite the user to recreate existing flows', async () => {
  const h = setup()
  try {
    h.state.failure = new Error('上级工艺目录不存在')
    await h.hooks.mount()
    assert.equal(h.searchEmptyText.value, '工艺树加载失败')
  } finally { h.stop() }
})
async function createTree(h) {
  const { default: TreeStore } = await import('element-plus/es/components/tree/src/model/tree-store.mjs')
  const store = new TreeStore({ key: 'id', data: h.tree.value, props: { label: 'name', children: 'children' },
    defaultExpandedKeys: h.expandedTreeNodeKeys.value, autoExpandParent: false })
  store.initialize()
  return store
}

for (const ids of [[922066, 922068], ['2121453182031056967', '2121453182031056969'], [922066, '2121453182031056969']]) {
  test(`restores nested expansion with original ID types: ${ids.map(id => typeof id).join('/')}`, async () => {
    const cache = new Map([[cacheKey, JSON.stringify(ids.map(String))]])
    const h = setup(cache)
    try {
      // Cache is read before the asynchronous tree data arrives, as on a real page reload.
      assert.equal(h.expandedTreeNodeKeys.value.length, 0)
      h.rows.value = [
        { id: ids[0], name: '目录', nodeType: 'GROUP' },
        { id: ids[1], parentId: ids[0], name: '子目录', nodeType: 'GROUP' },
        { id: 'flow', parentId: ids[1], name: '流程', nodeType: 'FLOW' }
      ]
      const store = await createTree(h)
      for (const id of ids) {
        assert.equal(store.getNode(id).expanded, true)
        assert.equal(store.getNode(id).data.id, id, 'business IDs retain their original type and precision')
      }
      h.saveNodeExpansion(h.rows.value[1], false)
      assert.deepEqual(JSON.parse(cache.get(cacheKey)), [String(ids[0])])
      const reopened = setup(cache)
      try {
        reopened.rows.value = h.rows.value
        const restored = await createTree(reopened)
        assert.equal(restored.getNode(ids[0]).expanded, true)
        assert.equal(restored.getNode(ids[1]).expanded, false)
      } finally { reopened.stop() }
      assert.deepEqual(h.errors, [])
    } finally { h.stop() }
  })
}

test('all-collapse/all-expand persists and restores numeric IDs', async () => {
  const cache = new Map([[cacheKey, '["922066","922068"]']])
  const h = setup(cache)
  try {
    h.rows.value = [
      { id: 922066, name: '目录', nodeType: 'GROUP' },
      { id: 922068, parentId: 922066, name: '子目录', nodeType: 'GROUP' },
      { id: 922069, parentId: 922068, name: '流程', nodeType: 'FLOW' }
    ]
    h.treeRef.value = await createTree(h)
    h.toggleAllExpansion()
    assert.deepEqual(JSON.parse(cache.get(cacheKey)), [])
    assert.equal((await createTree(h)).getNode(922066).expanded, false)
    h.toggleAllExpansion()
    const restored = await createTree(h)
    assert.equal(restored.getNode(922066).expanded, true)
    assert.equal(restored.getNode(922068).expanded, true)
  } finally { h.stop() }
})

test('a different user does not inherit saved directory expansion', async () => {
  const h = setup(new Map([[cacheKey, '["922066"]']]), 2)
  try {
    h.rows.value = [{ id: 922066, name: '目录', nodeType: 'GROUP' }]
    assert.equal((await createTree(h)).getNode(922066).expanded, false)
  } finally { h.stop() }
})
