const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/dcc/controlled-file/basic-data/components/ProjectCodeTabPanel.vue'), 'utf8')
const section = (a, b) => source.slice(source.indexOf(a), source.indexOf(b, source.indexOf(a)))
const compile = source => ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const code = compile(
  section('const submitProjectAccessRules =', 'const projectCodeQuickFilterDefinitions') +
  section('const projectAccessRulesVisible =', 'const selectedAssociatedFileIds') +
  'let projectAccessRuleRowSequence = 0;\n' +
  section('const buildProjectAccessRuleFormRow =', 'const productOnboardingFormData'))
const pickerSource = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/system/user/components/userPicker.ts'), 'utf8')
const departmentIds = new Function(compile(pickerSource.slice(pickerSource.indexOf('export const departmentIds'),
  pickerSource.indexOf('export const selectionError'))).replace('export ', '') + '; return departmentIds')()
const rule = (subjectId, accessLevel, extra = {}) => ({ subjectType: 'USER', subjectId, accessLevel, active: true, ...extra })
const departments = [{ id: 1, parentId: 0 }, { id: 2, parentId: 1 }, { id: 3, parentId: 0 }]
const users = [{ id: 11, deptId: 1 }, { id: 12, deptId: 2 }, { id: 13, deptId: 3 }, { id: 14, deptId: 1, disabled: true }]

async function setup(initial = [rule(11, 'OWNER')]) {
  const writes = [], errors = []
  const api = { save: async (id, data) => { writes.push({ id, ...data }); return data.rules } }
  const globals = { ...vue, departmentIds, canManageProjectAccessRules: () => true, selectedProjectCode: vue.ref({ id: 100 }),
    message: { error: text => errors.push(text), success() {} },
    toChineseErrorMessage: text => text,
    getProjectCodeAccessRules: async () => initial,
    getSimpleUserList: async () => users, getSimpleDeptList: async () => departments,
    replaceProjectCodeAccessRules: (...args) => api.save(...args), projectAttributesSaved: async () => {} }
  const h = new Function(...Object.keys(globals), code + `; return {
    openProjectAccessRules, openProjectBatchAuthorization, resetProjectBatchDepartment, saveProjectBatchAuthorization,
    projectBatchVisible, projectBatchAction, projectBatchDepartmentId, projectBatchScope, projectBatchUserIds,
    projectBatchDepartmentUsers, projectAccessRuleFormRows, projectAccessRulesVisible
  }`)(...Object.values(globals))
  await h.openProjectAccessRules()
  h.openProjectBatchAuthorization()
  h.projectBatchAction.value = 'EDIT'
  h.projectBatchDepartmentId.value = 1
  return { h, writes, errors, api }
}

test('project authorization template and script compile', () => {
  const { descriptor, errors } = parse(source)
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: 'project-batch' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: 'ProjectCodeTabPanel.vue',
    id: 'project-batch', compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
})

test('department batch submits one department rule with existing owner in a single request', async () => {
  const { h, writes, errors } = await setup()
  await h.saveProjectBatchAuthorization()
  assert.deepEqual(errors, [])
  assert.equal(writes.length, 1)
  assert.equal(writes[0].id, 100)
  assert.deepEqual(writes[0].rules.map(r => [r.subjectType, r.subjectId, r.accessLevel]),
    [['USER', 11, 'OWNER'], ['DEPT', 1, 'EDIT']])
  assert.equal(h.projectBatchVisible.value, false)
})

test('multi-user batch includes descendants, deduplicates and preserves owner, stronger grants and dates', async () => {
  const { h, writes } = await setup([rule(11, 'OWNER'), rule(12, 'EDIT', { expireTime: '2027-01-01T00:00:00' })])
  h.projectBatchAction.value = 'VIEW'; h.projectBatchScope.value = 'USER'
  assert.deepEqual(h.projectBatchDepartmentUsers.value.map(u => u.id), [11, 12])
  h.projectBatchUserIds.value = [11, 12, '12']
  await h.saveProjectBatchAuthorization()
  assert.deepEqual(writes[0].rules.map(r => r.accessLevel), ['OWNER', 'EDIT'])
  assert.equal(writes[0].rules[1].expireTime, '2027-01-01T00:00:00')
})

test('batch upgrades existing view, reactivates disabled grants and adds new recipients', async () => {
  const { h, writes } = await setup([rule(11, 'OWNER'), rule(12, 'VIEW', { active: false }),
    rule(1, 'VIEW', { subjectType: 'DEPT' })])
  await h.saveProjectBatchAuthorization()
  assert.equal(writes[0].rules.find(r => r.subjectType === 'DEPT').accessLevel, 'EDIT')
  await h.openProjectAccessRules(); h.openProjectBatchAuthorization()
  h.projectBatchAction.value = 'EDIT'; h.projectBatchDepartmentId.value = 1
  h.projectBatchScope.value = 'USER'; h.projectBatchUserIds.value = [12]
  await h.saveProjectBatchAuthorization()
  assert.equal(writes[1].rules.find(r => r.subjectId === 12).active, true)
  assert.equal(writes[1].rules.find(r => r.subjectId === 12).accessLevel, 'EDIT')
  const fresh = await setup()
  fresh.h.projectBatchScope.value = 'USER'; fresh.h.projectBatchUserIds.value = [12]
  await fresh.h.saveProjectBatchAuthorization()
  assert.equal(fresh.writes[0].rules.at(-1).subjectId, 12)
})

test('invalid selection and missing owner block all writes', async () => {
  for (const [field, value] of [['projectBatchAction', undefined], ['projectBatchDepartmentId', 99],
    ['projectBatchScope', 'ROLE']]) {
    const { h, writes, errors } = await setup()
    h[field].value = value
    await h.saveProjectBatchAuthorization()
    assert.equal(writes.length, 0); assert.equal(errors.length, 1)
  }
  for (const ids of [[], [13], [14]]) {
    const { h, writes, errors } = await setup()
    h.projectBatchScope.value = 'USER'; h.projectBatchUserIds.value = ids
    await h.saveProjectBatchAuthorization()
    assert.equal(writes.length, 0); assert.equal(errors.length, 1)
    assert.equal(h.projectAccessRuleFormRows.value.length, 1)
  }
  const { h, writes, errors } = await setup([])
  await h.saveProjectBatchAuthorization()
  assert.equal(writes.length, 0); assert.match(errors[0], /有效授权主体/)
  assert.equal(h.projectBatchVisible.value, true)
})

test('server failure remains visible, retry does not duplicate grants, reopening resets selections', async () => {
  const { h, writes, errors, api } = await setup()
  const save = api.save
  api.save = async () => { throw Error('权限保存被拒绝') }
  await h.saveProjectBatchAuthorization()
  assert.deepEqual(errors, ['权限保存被拒绝'])
  assert.equal(h.projectBatchVisible.value, true); assert.equal(writes.length, 0)
  api.save = save
  await h.saveProjectBatchAuthorization()
  assert.equal(writes[0].rules.length, 2)
  h.projectBatchScope.value = 'USER'; h.projectBatchUserIds.value = [12]
  h.openProjectBatchAuthorization()
  assert.equal(h.projectBatchAction.value, undefined)
  assert.equal(h.projectBatchDepartmentId.value, undefined)
  assert.deepEqual(h.projectBatchUserIds.value, [])
  assert.equal(h.projectBatchScope.value, 'DEPT')
})
