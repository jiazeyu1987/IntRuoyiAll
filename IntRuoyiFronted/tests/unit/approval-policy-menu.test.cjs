const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/store/modules/permission.ts'), 'utf8')
const code = source.slice(0, source.indexOf('export const usePermissionStore'))
  .replace(/^import .*from .*$/gm, '')
  .replace('const { wsCache } = useCache()', '')
const js = ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
const merge = new Function('cloneDeep', 'showroomRoutes', 'exports', js + '\nreturn mergeApprovalCenterRoute')(
  (value) => structuredClone(value), [], {}
)
const mergeRoutes = new Function('cloneDeep', 'showroomRoutes', 'exports', 'isUrl', js + '\nreturn mergeStaticRoutesWithDynamicRoutes')(
  (value) => structuredClone(value), [], {}, (value) => /^https?:\/\//.test(value)
)
const policy = { path: 'business-approval-policy', name: 'ApprovalCenterBpmBusinessApprovalPolicy', meta: { hidden: false, permission: ['bpm:business-approval-policy:query'] } }
const model = { path: 'model', name: 'ApprovalCenterBpmModel', meta: { hidden: false } }
const staticRoute = { path: '/approval-center', name: 'ApprovalCenter', children: [
  { path: 'cc', name: 'ApprovalCenterCc' },
  { path: 'manager', name: 'ApprovalCenterWorkflowManagement', children: [model, policy,
    { path: 'form', name: 'ApprovalCenterBpmForm', meta: { hidden: true } }] },
  { path: 'oa', name: 'ApprovalCenterOaExample', meta: { hidden: true } }
] }
const dynamic = (children) => ({ path: '/approval-center', children: [
  { path: 'cc', name: 'ApprovalCenterCc' },
  { path: 'manager', name: 'ApprovalCenterWorkflowManagement', children }
] })

test('管理员已有策略授权时，在流程管理内显示模型和业务审批策略，其他管理入口保持隐藏', () => {
  const before = structuredClone(staticRoute)
  const result = merge(staticRoute, dynamic([model, policy, { path: 'form', meta: { hidden: false } }]))
  const manager = result.children.find((r) => r.name === 'ApprovalCenterWorkflowManagement')
  assert.equal(manager.meta.hidden, false)
  assert.equal(manager.meta.alwaysShow, true)
  assert.deepEqual(manager.children.filter((r) => !r.meta?.hidden).map((r) => r.path), ['model', 'business-approval-policy'])
  assert.equal(result.children[1], manager)
  assert.deepEqual(staticRoute, before)
})

test('只有策略查询授权时仍能进入流程管理，重定向至策略页', () => {
  const result = merge(staticRoute, dynamic([policy]))
  const manager = result.children.find((r) => r.name === 'ApprovalCenterWorkflowManagement')
  assert.equal(manager.meta.hidden, false)
  assert.equal(manager.redirect, '/approval-center/manager/business-approval-policy')
})

test('普通用户没有策略授权时不新增策略入口，流程模型保留原位置', () => {
  const result = merge(staticRoute, dynamic([model]))
  const manager = result.children.find((r) => r.name === 'ApprovalCenterWorkflowManagement')
  assert.equal(manager.meta.hidden, true)
  assert.equal(manager.children.some((r) => r.name === policy.name), false)
  assert.equal(result.children.find((r) => r.name === model.name).path, 'manager/model')
})

for (const otherRoutes of [[], [{ path: '/erp', name: 'Erp', children: [] }]]) {
  test(`没有审批中心管理授权时仍保留本人入口（其他授权菜单数：${otherRoutes.length}）`, () => {
    const profile = { path: '/user', name: 'User', children: [{ path: 'profile', name: 'Profile' }] }
    const before = structuredClone(staticRoute)
    const result = mergeRoutes([profile, staticRoute], otherRoutes)
    assert.deepEqual(result.staticRouteNamesToRemove, [])
    assert.equal(result.mergedStaticRoutes[0].name, 'User')
    assert.deepEqual(result.mergedStaticRoutes[1].children.map(route => route.name), ['ApprovalCenterCc'])
    assert.deepEqual(result.dynamicRoutesToAdd, otherRoutes)
    assert.equal(result.mergedRoutesToReplace.length, 1)
    assert.deepEqual(result.mergedRoutesToReplace[0], result.mergedStaticRoutes[1])
    assert.deepEqual(staticRoute, before)
  })
}

test('仅普通审批入口授权时不保留流程管理及其管理页面', () => {
  const result = mergeRoutes([staticRoute], [{ path: '/approval-center', children: [
    { path: 'cc', name: 'ApprovalCenterCc' }
  ] }])
  assert.deepEqual(result.staticRouteNamesToRemove, [])
  const center = result.mergedRoutesToReplace[0]
  assert.deepEqual(center.children.filter((route) => !route.meta?.hidden).map((route) => route.name), ['ApprovalCenterCc'])
  assert.equal(center.children.some((route) => route.name === 'ApprovalCenterWorkflowManagement'), false)
})

test('完整菜单合并保留明确授予的流程管理权限，撤权后仅保留本人入口', () => {
  const granted = mergeRoutes([staticRoute], [dynamic([model, policy])])
  const manager = granted.mergedRoutesToReplace[0].children.find((route) => route.name === 'ApprovalCenterWorkflowManagement')
  assert.equal(manager.meta.hidden, false)
  assert.deepEqual(manager.children.filter((route) => !route.meta?.hidden).map((route) => route.path), ['model', 'business-approval-policy'])
  const revoked = mergeRoutes([staticRoute], [])
  assert.deepEqual(revoked.staticRouteNamesToRemove, [])
  assert.deepEqual(revoked.mergedRoutesToReplace[0].children.map(route => route.name), ['ApprovalCenterCc'])
})

test('无角色员工和仅获部分菜单的员工均可发现四个本人列表，管理页不随之开放', () => {
  const personal = ['ApprovalCenterTodo', 'ApprovalCenterDone', 'ApprovalCenterMyInitiated', 'ApprovalCenterCc']
    .map((name, index) => ({ name, path: ['todo', 'done', 'my-initiated', 'cc'][index] }))
  const route = { ...staticRoute, redirect: '/approval-center/todo', children: [...personal, ...staticRoute.children.slice(1)] }
  for (const menus of [[], [{ path: '/approval-center', children: [personal[3]] }]]) {
    const result = mergeRoutes([route], menus)
    const center = result.mergedRoutesToReplace[0]
    assert.deepEqual(center.children.filter(child => !child.meta?.hidden).map(child => child.name), personal.map(child => child.name))
    assert.equal(center.redirect, '/approval-center/todo')
    assert.equal(center.children.some(child => child.name === 'ApprovalCenterWorkflowManagement'), false)
  }
})
