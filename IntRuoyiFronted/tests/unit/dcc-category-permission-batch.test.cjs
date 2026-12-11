const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')

const directory = 'src/views/dcc/controlled-file/categories/components/'
function loadTs(file) {
  const env = { exports: {}, Error }
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, env)
  return env.exports
}
const { buildCategoryPermissionBatch } = loadTs(directory + 'category-permission-batch.ts')
const { departmentIds } = loadTs('src/views/system/user/components/userPicker.ts')
const users = [{ id: 11, deptId: 1 }, { id: 12, deptId: 2 }, { id: 13, deptId: 3 }]
const departments = [{ id: 1, name: '生产', parentId: 0 }, { id: 2, name: '生产一组', parentId: 1 }, { id: 3, name: '质量', parentId: 0 }]
const plain = value => JSON.parse(JSON.stringify(value))

test('batch first requires a permission and department; individual grants cannot include people outside that department', () => {
  assert.throws(() => buildCategoryPermissionBatch(undefined, 1, 'DEPT', [], users), /先选择/)
  assert.throws(() => buildCategoryPermissionBatch('EDIT', undefined, 'DEPT', [], users), /部门/)
  assert.throws(() => buildCategoryPermissionBatch('EDIT', 1, 'USER', [], users), /人员/)
  assert.throws(() => buildCategoryPermissionBatch('VIEW', 1, 'USER', [13], users.slice(0, 2)), /不在当前部门/)
  const rules = buildCategoryPermissionBatch('VIEW', 1, 'USER', [11, '11', 12], users)
  assert.deepEqual(plain(rules).map(r => [r.actionType, r.subjectType, r.subjectId]), [['VIEW', 'USER', 11], ['VIEW', 'USER', 12]])
  assert.deepEqual(plain(buildCategoryPermissionBatch('EDIT', 1, 'DEPT', [11, 12], users)), [
    { actionType: 'EDIT', subjectType: 'DEPT', subjectId: 1, scopeType: 'GLOBAL', active: true }
  ])
})

async function mount() {
  let rules = [{ actionType: 'VIEW', subjectType: 'ROLE', subjectId: 91, scopeType: 'GLOBAL', active: true }]
  const writes = [], errors = []
  const api = {
    getFileCategoryList: async () => [], getCategoryPermissionRules: async () => rules,
    replaceCategoryPermissionRules: async (category, value) => { writes.push({ category, rules: plain(value) }); rules = plain(value) }
  }
  const source = fs.readFileSync(directory + 'CategoryPermissionRulesTab.vue', 'utf8').replace('</script>', `
    defineExpose({ openRules, openBatchAuthorization, saveBatchAuthorization, batchVisible, batchAction,
      batchDepartmentId, batchScope, batchUserIds, batchDepartmentUsers, editingRules, resetBatchDepartment })
    </script>`)
  const compiled = compileScript(parse(source).descriptor, { id: 'batch-authorization' })
  const env = { exports: {}, Error, ...vue, useMessage: () => ({ error: value => errors.push(value), success() {} }), require: name => {
    if (name === 'vue') return vue
    if (name.endsWith('/userPicker')) return { departmentIds }
    if (name.endsWith('/category-permission-batch')) return { buildCategoryPermissionBatch }
    if (name.endsWith('/fileCategories')) return api
    if (name.endsWith('/dept')) return { getSimpleDeptList: async () => departments }
    if (name.endsWith('/user')) return { getSimpleUserList: async () => users }
    if (name.endsWith('/role')) return { getSimpleRoleList: async () => [] }
    if (name.endsWith('/post')) return { getSimplePostList: async () => [] }
    if (name.endsWith('/lifecycle')) return { DCC_CATEGORY_PERMISSION_OPTIONS: [{ value: 'VIEW' }, { value: 'EDIT' }] }
    if (name.endsWith('UserSelectV2.vue')) return {}
    throw Error('Unexpected module ' + name)
  } }
  vm.runInNewContext(ts.transpileModule(compiled.content, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText, env)
  const renderer = vue.createRenderer({ createComment: () => ({}), insert() {}, remove() {}, parentNode() {}, nextSibling() {} })
  const component = env.exports.default
  component.render = () => null
  const app = renderer.createApp(component, { active: false })
  const state = app.mount({})
  await state.openRules({ id: 100, name: '规程' })
  return { state, writes, errors, app, api }
}

test('actual editor saves one department grant or several user grants in one request, preserving existing rules and deduplicating recipients', async () => {
  const { state, writes, errors, app } = await mount()
  try {
    state.openBatchAuthorization()
    assert.equal(state.batchAction, undefined)
    state.batchAction = 'VIEW'; state.batchDepartmentId = 1; state.batchScope = 'USER'
    assert.deepEqual(plain(state.batchDepartmentUsers).map(u => u.id), [11, 12])
    state.batchUserIds = [11, 12, 11]
    await state.saveBatchAuthorization()
    assert.equal(writes.length, 1)
    assert.equal(writes[0].category, 100)
    assert.deepEqual(writes[0].rules.map(r => [r.subjectType, r.subjectId]), [['ROLE', 91], ['USER', 11], ['USER', 12]])
    assert.equal(state.batchVisible, false)
    state.openBatchAuthorization(); state.batchAction = 'VIEW'; state.batchDepartmentId = 1; state.batchScope = 'USER'; state.batchUserIds = [11]
    await state.saveBatchAuthorization()
    assert.equal(writes[1].rules.length, 3)
    state.openBatchAuthorization(); state.batchAction = 'EDIT'; state.batchDepartmentId = 1
    await state.saveBatchAuthorization()
    assert.deepEqual(writes[2].rules.at(-1), { actionType: 'EDIT', subjectType: 'DEPT', subjectId: 1, scopeType: 'GLOBAL', active: true })
    state.openBatchAuthorization(); state.batchAction = 'EDIT'; state.batchDepartmentId = 1; state.batchScope = 'USER'; state.batchUserIds = [13]
    await state.saveBatchAuthorization()
    assert.equal(writes.length, 3)
    assert.match(errors.at(-1), /不在当前部门/)
    state.resetBatchDepartment()
    assert.equal(state.batchDepartmentId, undefined)
    assert.equal(state.batchUserIds.length, 0)
  } finally { app.unmount() }
})

test('actual batch save reports a server failure and keeps the dialog open; retry does not duplicate rules', async () => {
  const { state, writes, errors, app, api } = await mount()
  try {
    const save = api.replaceCategoryPermissionRules
    api.replaceCategoryPermissionRules = async () => { throw new Error('权限保存被拒绝') }
    state.openBatchAuthorization(); state.batchAction = 'EDIT'; state.batchDepartmentId = 1
    await state.saveBatchAuthorization()
    assert.deepEqual(errors, ['权限保存被拒绝'])
    assert.equal(state.batchVisible, true); assert.equal(writes.length, 0)
    api.replaceCategoryPermissionRules = save
    await state.saveBatchAuthorization()
    assert.equal(writes.length, 1)
    assert.equal(writes[0].rules.filter(rule => rule.subjectType === 'DEPT').length, 1)
  } finally { app.unmount() }
})
