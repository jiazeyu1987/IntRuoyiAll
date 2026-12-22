const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const manager = 'dcc_registration_certificate_approver'
const permissions = ['dcc:registration-certificate:access-request:approve', 'dcc:registration-certificate:upload:create', 'dcc:registration-certificate:query-current']
const { renderToString } = require('vue/server-renderer')

// int_qms 在 ba78b747c 移除了已有证书的追加产品接口。渲染正式组件，
// 同时传入旧入口曾用到的状态，确保权限或旧版本号无法重新激活写入。
async function renderProducts(products, role = manager, grants = permissions, editable = true, rowVersion = 3) {
  const source = fs.readFileSync('src/views/dcc/registration-certificate/components/ProductBindings.vue', 'utf8')
  const { descriptor, errors } = parse(source)
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: 'product-maintenance' })
  const template = compileTemplate({ id: 'product-maintenance', source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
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
  const compiled = {}
  const renderCode = ts.transpileModule(template.code, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  new Function('exports', 'require', renderCode)(compiled, id => {
    assert.equal(id, 'vue')
    return vue
  })
  const component = exports.default
  component.render = compiled.render
  assert.deepEqual(Object.keys(component.props), ['products'])
  const input = structuredClone(products)
  const rows = [], columns = [], warnings = []
  const app = vue.createSSRApp(component, {
    certificateId: 1, rowVersion, products, editable, selected: [77], onSaved: () => events.push('saved')
  })
  app.config.warnHandler = warning => warnings.push(warning)
  app.component('el-card', { inheritAttrs: false, setup(_, { slots }) {
    return () => vue.h('section', [slots.header(), slots.default()])
  } })
  app.component('el-table', { props: ['data'], setup(props, { slots }) {
    return () => {
      rows.push(...props.data)
      return vue.h('table', slots.default())
    }
  } })
  app.component('el-table-column', { props: ['prop', 'label'], setup(props) {
    return () => {
      columns.push([props.prop, props.label])
      return vue.h('th', props.label)
    }
  } })
  const html = await renderToString(app)
  assert.deepEqual(warnings, [])
  assert.doesNotMatch(html, /追加产品|添加产品|确认保存|<button|<dialog|<input/)
  for (const key of ['canMaintainProducts', 'open', 'save', 'selected', 'visible']) {
    assert.equal(Object.hasOwn(script.bindings, key), false, key)
  }
  assert.deepEqual(calls, [])
  assert.deepEqual(events, [])
  assert.deepEqual(products, input)
  assert.deepEqual(rows, input)
  if (products.length) {
    assert.match(html, /关联产品/)
    assert.deepEqual(columns, [['productCode', 'DCC产品编码'], ['productName', '产品名称']])
  } else {
    assert.doesNotMatch(html, /关联产品|<table/)
    assert.deepEqual(columns, [])
  }
  return { html, rows, columns, calls, events }
}
module.exports = { renderProducts, manager, permissions }
