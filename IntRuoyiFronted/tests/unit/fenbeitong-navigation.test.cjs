const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/store/modules/permission.ts'), 'utf8')
const code = source.slice(0, source.indexOf('export const usePermissionStore'))
  .replace(/^import .*from .*$/gm, '')
  .replace('const { wsCache } = useCache()', '')
const js = ts.transpileModule(code, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const filter = new Function('cloneDeep', 'showroomRoutes', 'exports', js + '\nreturn filterHiddenModuleMenus')(
  structuredClone, [], {}
)

test('已授权的分贝通凭证保留完整导航，其他 ERP 入口继续隐藏，原始路由不变', () => {
  for (const absolute of [false, true]) {
    const leafPath = absolute ? '/erp/finance/fenbeitong-voucher' : 'fenbeitong-voucher'
    const financePath = absolute ? '/erp/finance' : 'finance'
    const routes = [{ path: '/erp', children: [
      { path: financePath, children: [{ path: leafPath }, { path: 'account' }] },
      { path: 'purchase' }
    ] }]
    const before = structuredClone(routes)
    const result = filter(routes, ['fenbeitong_voucher_view'])
    assert.deepEqual(result, [{ path: '/erp', children: [
      { path: financePath, children: [{ path: leafPath }] }
    ] }])
    assert.deepEqual(routes, before)
  }
})

test('未授权页面、仅按钮授权或无可见子菜单时不展示 ERP 空目录', () => {
  for (const children of [[], [{ path: 'invoice-voucher-print', meta: { hidden: true } }],
    [{ path: 'fenbeitong-voucher', meta: { hidden: true } }]]) {
    assert.deepEqual(filter([{ path: '/erp', children: [{ path: 'finance', children }] }],
      ['fenbeitong_voucher_view']), [])
  }
  assert.deepEqual(filter([], ['fenbeitong_voucher_view']), [])
})

test('以服务端菜单授权为准，不限制拥有同一菜单的其他角色', () => {
  const routes = [{ path: '/erp', children: [{ path: 'finance', children: [
    { path: 'fenbeitong-voucher' }
  ] }] }]
  assert.deepEqual(filter(routes, ['tenant_admin']), routes)
})

test('已授权的发票凭证打印保留完整侧栏入口，支持相对与绝对路径', () => {
  for (const absolute of [false, true]) {
    const leafPath = absolute ? '/erp/finance/invoice-voucher-print' : 'invoice-voucher-print'
    const financePath = absolute ? '/erp/finance' : 'finance'
    const routes = [{ path: '/erp', children: [
      { path: financePath, children: [{ path: leafPath }, { path: 'account' }] },
      { path: 'purchase' }
    ] }]
    const before = structuredClone(routes)
    assert.deepEqual(filter(routes, ['finance_invoice_voucher_print']), [{
      path: '/erp', children: [{ path: financePath, children: [{ path: leafPath }] }]
    }])
    assert.deepEqual(routes, before)
  }
})

test('同时授权两项财务助手时都保留，单独分配打印角色不生成未授权菜单', () => {
  const routes = [{ path: '/erp', children: [{ path: 'finance', children: [
    { path: 'fenbeitong-voucher' }, { path: 'invoice-voucher-print' }
  ] }] }]
  assert.deepEqual(filter(routes, ['finance_invoice_voucher_print', 'fenbeitong_voucher_view']), routes)
  assert.deepEqual(filter([{ path: '/erp', children: [{ path: 'finance', children: [] }] }],
    ['finance_invoice_voucher_print']), [])
})

test('数据同步仅展示服务端下发的页签，保留隐藏标记，不开放目录外的同路径入口', () => {
  const pages = [
    '/mes/md/erp-product', '/mes/md/erp-stock', '/erp/production/bom-list',
    '/erp/production/material-list', '/erp/production/pick-list',
    '/erp/production/replenishment-list', '/erp/production/inventory-list',
    '/mes/pro/work-order', '/erp/kingdee-sync'
  ].map(path => ({ path }))
  const retired = { path: '/erp/sync/config', meta: { hidden: true } }
  for (const children of [[...pages, retired], [pages[1]], []]) {
    const sync = { path: '/mes/edhr-data-sync', children }
    assert.deepEqual(filter([sync, pages[1], pages[2], pages[8]], []), [sync])
  }
})
