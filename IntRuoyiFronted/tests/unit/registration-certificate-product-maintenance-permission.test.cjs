const { test } = require('node:test')
const assert = require('node:assert/strict')
const { renderProducts, manager, permissions } = require('../helpers/registration-certificate-bound-products.cjs')
const current = [{ projectCodeId: 10, productCatalogId: 33, productCode: 'P33', productName: '原产品' }]

for (const role of ['dcc_registration_certificate_upload', 'dcc_registration_certificate_visitor', 'tenant_admin', 'super_admin']) {
  test(role + ' cannot directly change a formal certificate even with stale selected products and permissions', async () => {
    const view = await renderProducts(current, role)
    assert.deepEqual(view.calls, [])
    assert.deepEqual(view.events, [])
    assert.deepEqual(view.rows, current)
  })
}

for (const missing of permissions) {
  test('manager missing ' + missing + ' cannot submit a formal product change', async () => {
    const view = await renderProducts(current, manager, permissions.filter(permission => permission !== missing))
    assert.deepEqual(view.calls, [])
    assert.deepEqual(view.rows, current)
  })
}

test('even a fully authorized manager has no direct save action at current or stale row versions', async () => {
  for (const revision of [3, 2]) {
    const view = await renderProducts(current, manager, permissions, true, revision)
    assert.deepEqual(view.rows, current)
    assert.deepEqual(view.calls, [])
    assert.deepEqual(view.events, [])
  }
})

test('an authorized manager cannot edit a certificate whose business state forbids editing', async () => {
  const view = await renderProducts(current, manager, permissions, false)
  assert.deepEqual(view.calls, [])
  assert.deepEqual(view.events, [])
  assert.deepEqual(view.rows, current)
})

test('an empty product snapshot shows neither a list nor the former create action', async () => {
  const view = await renderProducts([])
  assert.deepEqual(view.rows, [])
  assert.deepEqual(view.calls, [])
})
