const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const TreeStore = require('element-plus/lib/components/tree/src/model/tree-store.js').default

const filename = path.resolve(__dirname, '../../src/views/system/user/components/UserSelectDialogV2.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
const script = compileScript(descriptor, {
  id: 'department-query',
  fs: { fileExists: fs.existsSync, readFile: file => fs.readFileSync(file, 'utf8') }
})
const template = compileTemplate({
  source: descriptor.template.content, filename, id: 'department-query',
  compilerOptions: { bindingMetadata: script.bindings }
})
assert.deepEqual(template.errors, [])
function findElement(node, tag) {
  if (node.tag === tag) return node
  for (const child of node.children || []) {
    const found = findElement(child, tag)
    if (found) return found
  }
}
const treeElement = findElement(descriptor.template.ast, 'el-tree-select')
const listElement = findElement(descriptor.template.ast, 'UnifiedListTemplate')
const binding = (element, name) => element.props.find(prop => prop.arg?.content === name)?.exp?.content

function evaluate(source, dependencies) {
  const exports = {}
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, {
    exports, require: id => dependencies[id] || {}, ...vue,
    useMessage: () => ({ warning() {} })
  })
  return exports
}
function setup(canQueryUsers = true) {
  const requests = []
  const load = endpoint => async query => {
    requests.push({ endpoint, query: JSON.parse(JSON.stringify(query)) })
    return { list: [{ id: 1, nickname: '部门人员', deptId: 10, status: 0 }], total: 1 }
  }
  const picker = evaluate(fs.readFileSync(path.join(path.dirname(filename), 'userPicker.ts'), 'utf8'), {})
  const component = evaluate(script.content, {
    vue, './userPicker': picker,
    '@/api/system/user': { getUserPage: load('page'), getSelectionPage: load('selection-page') },
    '@/directives/permission/hasPermi': { hasPermission: () => canQueryUsers },
    '@/hooks/web/useUserTableColumns': { useUserTableColumns: () => ({}) }
  }).default
  const state = component.setup(vue.reactive({ multiple: true, min: 0 }), { expose() {}, emit() {} })
  return { state, requests }
}

test('checked department nodes supply real IDs to both personnel query endpoints', async () => {
  const nodeKey = treeElement.props.find(prop => prop.name === 'node-key')?.value.content || 'value'
  const store = new TreeStore({
    key: nodeKey, props: { label: 'name', children: 'children' }, defaultCheckedKeys: [],
    data: [{ id: 10, name: '生产部', children: [{ id: 11, name: '生产一组' }] }, { id: 20, name: '质量部' }]
  })
  store.initialize()
  store.setChecked(store.root.childNodes[0], true, false)
  assert.deepEqual(store.getCheckedKeys(), [10])
  store.setChecked(store.root.childNodes[1], true, false)
  assert.deepEqual(store.getCheckedKeys(), [10, 20])
  for (const canQueryUsers of [true, false]) {
    const { state, requests } = setup(canQueryUsers)
    state.queryParams.deptIds = store.getCheckedKeys()
    Object.assign(state.queryParams, {
      pageNo: 5, nickname: '张', username: 'zhang', mobile: '138',
      roleId: 3, postId: 4, status: 0, includeChildDepts: false, departmentMemberType: 'MEMBER'
    })
    await state.handleQuery()
    assert.equal(requests[0].endpoint, canQueryUsers ? 'page' : 'selection-page')
    assert.deepEqual(requests[0].query, {
      pageNo: 1, pageSize: 20, nickname: '张', username: 'zhang', mobile: '138',
      deptIds: [10, 20], roleId: 3, postId: 4, status: 0,
      includeChildDepts: false, deptLeaderMode: 'MEMBER'
    })
    assert.equal(state.list.value[0].nickname, '部门人员')
    assert.equal(state.total.value, 1)
    state.queryParams.includeChildDepts = true
    await state.handleQuery()
    assert.equal(requests[1].query.includeChildDepts, true)
  }
})

test('template reset clears form filters before querying again', async () => {
  const { state, requests } = setup()
  Object.assign(state.queryParams, {
    deptIds: [10], departmentMemberType: 'LEADER', nickname: '张', username: 'zhang',
    mobile: '138', roleId: 3, postId: 4, status: 1, includeChildDepts: false, pageNo: 5
  })
  const reset = binding(listElement, 'server-filter-reset')
  assert.equal(typeof state[reset], 'function', 'server reset must clear the custom form fields')
  await state[reset]()
  await state[binding(listElement, 'server-filter-query')]()
  assert.deepEqual(requests[0].query, {
    pageNo: 1, pageSize: 20, nickname: '', username: '', mobile: '',
    deptIds: [], status: 0, includeChildDepts: true, deptLeaderMode: 'ALL'
  })
})
