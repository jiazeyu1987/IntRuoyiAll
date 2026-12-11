const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const manager = 'dcc_registration_certificate_approver'
const permissions = ['dcc:registration-certificate:access-request:approve', 'dcc:registration-certificate:upload:create', 'dcc:registration-certificate:query-current']
const drain = async () => { await vue.nextTick(); for (let i = 0; i < 10; i++) await Promise.resolve() }

function mount(role, grants = permissions, editable = true) {
  const source = fs.readFileSync('src/views/dcc/registration-certificate/components/ProductBindings.vue', 'utf8')
  const { descriptor, errors } = parse(source)
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: 'product-maintenance' })
  assert.deepEqual(compileTemplate({ id: 'product-maintenance', source: descriptor.template.content, compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  const calls = [], events = [], exports = {}
  const api = {
    getUploadProjectCodes: async args => { calls.push(['candidates', args]); return [] },
    getUploadProjectProduct: async id => { calls.push(['product', id]); return { productCatalogId: id, productCode: 'TEST', productName: '测试产品' } },
    addRegistrationCertificateProducts: async (...args) => calls.push(['save', ...args])
  }
  const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  new Function('exports', 'require', code)(exports, id => {
    if (id === 'vue') return vue
    if (id === '@/utils/permission') return { checkPermi: requested => requested.some(permission => grants.includes(permission)) }
    if (id === '@/store/modules/user') return { useUserStore: () => ({ getRoles: [role] }) }
    if (id === '@/api/dcc/registrationCertificate') return api
    throw Error('unexpected import ' + id)
  })
  exports.default.render = () => vue.h('section')
  const renderer = vue.createRenderer({ createElement: () => ({ children: [] }), createComment: () => ({}), createText: () => ({}), insert: (child, parent) => parent.children.push(child), remove() {}, setText() {}, setElementText() {}, patchProp() {}, parentNode: () => null, nextSibling: () => null })
  const app = renderer.createApp(exports.default, { certificateId: 1, rowVersion: 3, products: [], editable, onSaved: () => events.push('saved') })
  const host = app.mount({ children: [] })
  return { state: host.$.setupState, calls, events, app }
}

for (const role of ['dcc_registration_certificate_upload', 'dcc_registration_certificate_visitor', 'tenant_admin', 'super_admin']) {
  test(role + ' cannot directly change a formal certificate even with stale selected products and permissions', async () => {
    const c = mount(role)
    try {
      assert.equal(c.state.canMaintainProducts, false)
      c.state.selected = [77]
      await drain(); await c.state.open(); await c.state.save()
      assert.equal(c.state.visible, false)
      assert.deepEqual(c.calls, [])
      assert.deepEqual(c.events, [])
    } finally { c.app.unmount() }
  })
}

for (const missing of permissions) {
  test('manager missing ' + missing + ' cannot submit a formal product change', async () => {
    const c = mount(manager, permissions.filter(permission => permission !== missing))
    try {
      assert.equal(c.state.canMaintainProducts, false)
      await c.state.open(); await c.state.save()
      assert.deepEqual(c.calls, [])
    } finally { c.app.unmount() }
  })
}

test('an authorized manager can select products and save with the current row version', async () => {
  const c = mount(manager)
  try {
    assert.equal(c.state.canMaintainProducts, true)
    await c.state.open()
    assert.equal(c.state.visible, true)
    c.state.selected = [77]
    await drain(); await c.state.save()
    assert.deepEqual(c.calls, [['candidates', { keyword: '' }], ['product', 77], ['save', 1, { expectedRowVersion: 3, projectCodeIds: [77] }]])
    assert.deepEqual(c.events, ['saved'])
    assert.equal(c.state.visible, false)
  } finally { c.app.unmount() }
})

test('an authorized manager cannot edit a certificate whose business state forbids editing', async () => {
  const c = mount(manager, permissions, false)
  try {
    await c.state.open(); await c.state.save()
    assert.deepEqual(c.calls, [])
    assert.equal(c.state.visible, false)
  } finally { c.app.unmount() }
})
