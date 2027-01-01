const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const loadAudit = require('../helpers/load-permission-audit.cjs')

const filename = path.resolve(__dirname, '../../src/views/system/role/RoleAssignUserForm.vue')
const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'), { filename })
assert.deepEqual(errors, [])
const script = compileScript(descriptor, { id: 'role-assignment' })
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'role-assignment',
  compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
const source = ts.transpileModule(script.content, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText

async function setup(options = {}) {
  const role = { id: 99, name: '待分配角色', code: options.manager ? 'manager' : 'ordinary' }
  const users = [123, 124, 125, 126].map(id => ({ id, username: 'u' + id, nickname: '人员' + id,
    deptId: id === 125 ? 2 : 1, status: id === 126 ? 1 : 0 }))
  const roles = options.roles || { 123: [11], 124: [12], 125: [] }
  const writes = [], departmentWrites = [], events = [], messages = [], confirmations = [], reads = []
  const imports = {
    vue,
    '@/utils/permissionAudit': loadAudit(options.crypto),
    '@/api/system/user': {
      getDepartmentTree: async () => [{ id: 1, name: '一组', parentId: 3 }, { id: 2, name: '二组', parentId: 3 },
        { id: 3, name: '研发', parentId: 0 }],
      getSelectionPage: async () => ({ list: users, total: users.length })
    },
    '../user/components/userPicker': { departmentIds: id => id === 3 ? [3, 1, 2] : [id] },
    '@/api/system/permission': {
      getRoleTargets: async roleId => ({
        deptIds: options.depts || [], excludedUserIds: options.excluded || [], allowDepartments: !options.manager,
        userIds: users.filter(user => roles[user.id]?.includes(roleId)).map(user => user.id)
      }),
      assignRoleDepartments: async data => {
        if (options.conflict) throw new Error('部门授权已变化')
        departmentWrites.push(JSON.parse(JSON.stringify(data)))
        options.depts = [...data.deptIds]
        options.excluded = [...data.excludedUserIds]
      },
      registrationManagerCode: 'manager', getRegistrationScopes: async () => options.scopes || {},
      getUserRoleList: async id => {
        reads.push(id)
        if (options.pending) await options.pending
        if (id === options.failRead) throw new Error('read failed')
        return roles[id] || []
      },
      assignUserRole: async data => {
        if (data.userId === options.failWrite) throw new Error('write failed')
        writes.push(JSON.parse(JSON.stringify(data)))
        roles[data.userId] = data.roleIds
      }
    }
  }
  const globals = { ...vue, useMessage: () => ({
    error: value => messages.push(value), success: value => messages.push(value),
    confirm: async value => { confirmations.push(value); if (options.cancel) throw options.cancel }
  }) }
  const module = {}
  new Function('exports', 'require', ...Object.keys(globals), source)(module, id => {
    if (id.endsWith('.vue')) return {}
    assert.ok(imports[id], id)
    return imports[id]
  }, ...Object.values(globals))
  const form = module.default.setup({}, { expose() {}, emit: e => events.push(e) })
  await form.open(role)
  return { ...form, writes, departmentWrites, events, messages, confirmations, reads }
}

test('opens the three-column picker directly, filters, batches and undoes without adding inactive users', async () => {
  const f = await setup()
  assert.match(descriptor.template.content, /DeptTreeSelect/)
  assert.match(descriptor.template.content, /GrantPeople/)
  assert.doesNotMatch(descriptor.template.content, /变更原因/)
  f.pick(1)
  f.add(f.results.value)
  assert.deepEqual(f.selected.value, ['123', '124'])
  f.undo()
  assert.deepEqual(f.selected.value, [])
  f.query.value = 'u124'
  assert.equal(f.results.value.length, 1)
  f.toggle('124')
  f.reset()
  assert.equal(f.changes.value.length, 0)
})

test('preserves each user’s other roles, sends audit keys and refreshes after confirmed assignment', async () => {
  const f = await setup({ crypto: { getRandomValues: bytes => require('node:crypto').webcrypto.getRandomValues(bytes) } })
  f.add([...f.results.value, f.results.value[0]])
  await f.save()
  assert.deepEqual(f.writes.map(w => w.roleIds), [[11, 99], [12, 99], [99]])
  for (const w of f.writes) {
    assert.match(w.idempotencyKey, /^SYSTEM-PERM-USER-ROLE-\d+-[0-9a-f-]{36}$/)
    assert.ok(w.reason.includes('待分配角色'))
    assert.equal(w.registrationTypes, undefined)
  }
  assert.match(f.confirmations[0], /待分配角色.*\n.*人员123/)
  assert.deepEqual(f.events, ['success'])
  assert.equal(f.visible.value, false)
})

test('unchanged selection and reset produce no writes', async () => {
  const f = await setup({ roles: { 123: [99] } })
  f.toggle('123')
  f.reset()
  await f.save()
  assert.deepEqual(f.reads, [])
  assert.deepEqual(f.writes, [])
})

test('each manager needs a type and multiple managers can share one type', async () => {
  const f = await setup({ manager: true })
  f.toggle('123')
  f.toggle('124')
  f.types.value['123'] = ['DOMESTIC', 'CE']
  await f.save()
  assert.match(f.messages[0], /至少选择/)
  assert.equal(f.reads.length, 0)
  f.types.value['124'] = ['CE']
  await f.save()
  assert.deepEqual(f.writes.map(w => w.registrationTypes), [['DOMESTIC', 'CE'], ['CE']])
})

test('scope-only changes persist, removing the manager clears scope and preserves other roles', async () => {
  const f = await setup({ manager: true, roles: { 123: [99, 11], 124: [99, 12], 125: [99] },
    scopes: { 123: ['CE'], 124: ['FDA'], 125: [] } })
  f.types.value['123'] = ['FDA']
  f.toggle('124')
  f.toggle('125')
  await f.save()
  assert.deepEqual(f.writes.map(w => w.roleIds), [[99, 11], [12], []])
  assert.deepEqual(f.writes.map(w => w.registrationTypes), [['FDA'], undefined, undefined])
})

for (const remove of [true, false]) {
  test('cancel before any read or write, removing=' + remove, async () => {
    const f = await setup({ roles: { 123: remove ? [99] : [] }, cancel: 'cancel' })
    f.toggle('123')
    await f.save()
    assert.deepEqual(f.reads, [])
    assert.equal(f.saving.value, false)
    assert.equal(f.visible.value, true)
  })
  for (const key of ['failRead', 'failWrite']) {
    test(key + ' stops after partial success, retry only unsaved users, removing=' + remove, async () => {
      const options = { roles: { 123: remove ? [11, 99] : [11], 124: remove ? [99] : [], 125: remove ? [99] : [] }, [key]: 124 }
      const f = await setup(options)
      for (const id of ['123', '124', '125']) f.toggle(id)
      await assert.rejects(f.save(), /failed/)
      assert.deepEqual(f.writes.map(w => w.userId), [123])
      assert.match(f.messages[0], /已保存 1 项/)
      assert.deepEqual(f.events, ['success'])
      delete options[key]
      await f.save()
      assert.deepEqual(f.writes.map(w => w.userId), [123, 124, 125])
      assert.deepEqual(f.writes[0].roleIds, remove ? [11] : [11, 99])
    })
  }
}

test('pending submission locks the role and prevents repeated saves', async () => {
  let release
  const f = await setup({ pending: new Promise(resolve => { release = resolve }) })
  f.toggle('123')
  const pending = f.save()
  await f.open({ id: 77 })
  await f.save()
  release()
  await pending
  assert.deepEqual(f.writes.map(w => w.roleIds), [[11, 99]])
})

test('missing secure randomness prevents permission writes and restores the dialog', async () => {
  const f = await setup({ crypto: {} })
  f.toggle('123')
  await assert.rejects(f.save(), /安全随机数/)
  assert.deepEqual(f.writes, [])
  assert.equal(f.saving.value, false)
})

test('unexpected confirmation failures remain errors', async () => {
  const f = await setup({ cancel: new Error('confirmation failed') })
  f.toggle('123')
  await assert.rejects(f.save(), /confirmation failed/)
  assert.equal(f.reads.length, 0)
})

test('invalid IDs are rejected before permission reads', async () => {
  const f = await setup()
  f.toggle('invalid')
  await assert.rejects(f.save(), /人员列表/)
  assert.deepEqual(f.reads, [])
})

test('department selection filters the list, red exclusion is reversible and survives reopening', async () => {
  const f = await setup()
  assert.match(descriptor.template.content, /class="exclude"[\s\S]*?@change="toggleExclusion\(row.id\)"/)
  assert.match(descriptor.styles[0].content, /--el-checkbox-checked-icon-color: var\(--el-color-danger\)/)
  f.query.value = 'u125'
  f.page.value = 3
  f.toggleDept(1)
  assert.equal(f.deptId.value, 1)
  assert.equal(f.page.value, 1)
  assert.deepEqual(f.current.value.map(p => p.id), ['123', '124', '126'])
  assert.equal(f.counts.value.get(1), 2)
  assert.equal(f.counts.value.get(3), 3)
  assert.deepEqual(f.selected.value, [])
  f.toggleExclusion('123')
  assert.deepEqual([...f.effective.value], ['124'])
  assert.match(f.current.value[0].sources[0], /已排除/)
  assert.equal(f.eligible(f.current.value).length, 0)
  f.toggleExclusion('123')
  assert.equal(f.effective.value.size, 2)
  f.toggleExclusion('124')
  await f.save()
  assert.deepEqual(f.departmentWrites[0].deptIds, [1])
  assert.deepEqual(f.departmentWrites[0].excludedUserIds, [124])
  assert.match(f.departmentWrites[0].idempotencyKey, /^SYSTEM-PERM-ROLE-DEPARTMENT-99-/)
  assert.deepEqual(f.writes, [])
  await f.open(f.role.value)
  assert.deepEqual(f.deptIds.value, [1])
  assert.deepEqual(f.excluded.value, ['124'])
  f.kind.value = '已排除'
  assert.deepEqual(f.exclusions.value.map(p => p.id), ['124'])
  f.toggleExclusion('124')
  assert.equal(f.gained.value, 1)
  await f.save()
  assert.deepEqual(f.departmentWrites[1].expectedExcludedUserIds, [124])
  assert.deepEqual(f.departmentWrites[1].excludedUserIds, [])
})

test('parent and child overlap, independent direct grants and exclusion warnings are explicit', async () => {
  const f = await setup({ roles: { 123: [99] }, depts: [1] })
  f.toggleDept(3)
  assert.equal(f.inherited(1), true)
  assert.equal(f.effective.value.size, 3)
  f.toggleExclusion('123')
  f.toggleExclusion('124')
  assert.equal(f.effective.value.size, 2)
  assert.match(f.exclusionLabel('123'), /仍有个人直授/)
  f.toggleDept(3)
  assert.deepEqual(f.deptIds.value, [1])
  assert.deepEqual([...f.effective.value], ['123'])
  await f.save()
  assert.match(f.confirmations[0], /仍有个人直授.*人员123/)
  assert.deepEqual(f.writes, [])
})

test('removing a draft branch clears orphan draft exclusions, reset and conflicts keep saved data', async () => {
  const f = await setup({ depts: [1], excluded: [123], conflict: true })
  f.toggleDept(2)
  f.toggleExclusion('125')
  f.toggleDept(2)
  assert.equal(f.dirty.value, false)
  f.toggleExclusion('123')
  await assert.rejects(f.save(), /已变化/)
  assert.equal(f.visible.value, true)
  assert.equal(f.dirty.value, true)
  f.reset()
  assert.deepEqual(f.excluded.value, ['123'])
  assert.equal(f.dirty.value, false)
  const restricted = await setup({ manager: true })
  restricted.toggleDept(1)
  assert.deepEqual(restricted.deptIds.value, [])
})
