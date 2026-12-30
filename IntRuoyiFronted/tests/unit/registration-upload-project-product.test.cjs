const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const vue = require('vue')
const compiler = require('vue/compiler-sfc')
const ts = require('typescript')

// Vue 的原生输入框在更新 v-model 时读取焦点。此 Node 渲染器没有聚焦控件。
const previousDocument = globalThis.document
test.before(() => { globalThis.document = { activeElement: null } })
test.after(() => {
  if (previousDocument === undefined) delete globalThis.document
  else globalThis.document = previousDocument
})

const filename = path.resolve(__dirname, '../../src/views/dcc/registration-certificate/upload/UploadDialog.vue')
const { descriptor } = compiler.parse(fs.readFileSync(filename, 'utf8'), { filename })
const script = compiler.compileScript(descriptor, { id: 'registration-upload-test' })
const template = compiler.compileTemplate({ source: descriptor.template.content, filename, id: 'registration-upload-test', compilerOptions: { bindingMetadata: script.bindings } })
assert.deepEqual(template.errors, [])

const node = (type, text = '') => Object.assign(new EventTarget(), {
  type, text, props: {}, children: [], parent: null, tagName: type.toUpperCase(),
  ...(type === 'select' ? { options: [], selectedIndex: -1 } : {})
})
const renderer = vue.createRenderer({
  createElement: node, createText: text => node('#text', text), createComment: text => node('#comment', text),
  setText: (el, text) => { el.text = text }, setElementText: (el, text) => { el.text = text; el.children = [] },
  patchProp: (el, key, old, value) => {
    el.props[key] = value
    if (key === 'value') { el.value = value; el._value = value }
  }, parentNode: el => el.parent,
  nextSibling: el => el.parent?.children[el.parent.children.indexOf(el) + 1] ?? null,
  insert(el, parent, anchor = null) {
    if (el.parent) el.parent.children.splice(el.parent.children.indexOf(el), 1)
    el.parent = parent
    const i = parent.children.indexOf(anchor)
    parent.children.splice(i < 0 ? parent.children.length : i, 0, el)
    if (parent.type === 'select') parent.options = parent.children.filter(child => child.type === 'option')
  },
  remove(el) { const i = el.parent?.children.indexOf(el); if (i >= 0) el.parent.children.splice(i, 1); el.parent = null }
})
const file = name => ({ name, raw: new Blob([name], { type: 'application/pdf' }) })
const fillDomestic = state => {
  Object.assign(state.facts, { certificateType: 'DOMESTIC', classification: '第二类', certificateNo: 'CN-01',
    approvalDate: '2024-02-01', firstObtainedDate: '2024-01-01', effectiveDate: '2024-02-01', expiryDate: '2029-01-31' })
  state.companyId = '21'
  state.facts.productCompanyId = '22'
  state.facts.productCompanyName = '产品归属公司'
  state.entrustedProduction = false
  state.selfProduction = true
  state.files = [file('cert.pdf')]
  state.domesticTechnicalFiles = [file('technical.pdf')]
  state.domesticInstructionFiles = [file('ifu.pdf')]
}
const flush = async () => { await new Promise(setImmediate); await vue.nextTick() }

function mount(apiOverrides = {}, props = {}) {
  const api = { getUploadOwnerCompanies: async () => [], getUploadProjectCodes: async () => [{ id: '501', projectCode: 'IDI' }, { id: '502', projectCode: 'P502' }], getUploadProjectProduct: async () => assert.fail('选择系统项目时不能自动解析目录产品'), ...apiOverrides }
  const run = source => {
    const module = { exports: {} }
    const js = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
    const resolve = id => {
      if (id === '../shared/interruptedSubmission') return require('./registration-form-session.cjs')
      if (id === 'vue') return vue
      if (id.includes('registrationCertificate')) return api
      if (id === '@/utils/uuid') return run(fs.readFileSync(path.resolve(__dirname, '../../src/utils/uuid.ts'), 'utf8'))
      if (id === './draftMaterials') return run(fs.readFileSync(path.resolve(path.dirname(filename), 'draftMaterials.ts'), 'utf8'))
      if (id.endsWith('/facts') || id.endsWith('/submissionKey') || id.endsWith('/systemProjects')) {
        return run(fs.readFileSync(path.resolve(path.dirname(filename), id + '.ts'), 'utf8'))
      }
      if (id.endsWith('.vue')) return { __esModule: true, default: { render: () => null } }
      throw new Error('Unexpected dependency ' + id)
    }
    vm.runInNewContext(js, { module, exports: module.exports, require: resolve, crypto: globalThis.crypto, FormData,
      useMessage: () => ({ success() {}, error() {} }) })
    return module.exports
  }
  const component = run(script.content).default
  component.render = run(template.code).render
  const app = renderer.createApp(component, { modelValue: false, ...props })
  app.directive('loading', (el, binding) => { el.props.loading = Boolean(binding.value) })
  for (const name of ['el-image-viewer', 'el-dialog', 'el-form', 'el-row', 'el-col', 'el-form-item', 'el-select', 'el-option', 'el-input', 'el-button', 'el-alert', 'el-upload', 'el-checkbox', 'el-radio', 'el-radio-group', 'Icon']) {
    app.component(name, { inheritAttrs: false, setup: (_, { attrs, slots }) => () => vue.h(name, attrs, [slots.default?.(), slots.footer?.()]) })
  }
  const host = node('root')
  const instance = app.mount(host)
  return { state: instance.$.setupState, host, app, open: () => { instance.$.props.modelValue = true } }
}
function elements(host, type) { return [ ...(host.type === type ? [host] : []), ...host.children.flatMap(child => elements(child, type)) ] }

test('缺少产品归属时不能从数据所属公司推断，选择其他无需填写其他名称', async () => {
  const calls = []
  const { state, app } = mount({ submitRegistrationCertificateUpload: async body => calls.push(body) })
  try {
    fillDomestic(state)
    state.productName = '归属校验'
    state.projectCodeIds = ['501']
    delete state.facts.productCompanyId
    delete state.facts.productCompanyName
    await flush()
    await state.submit()
    assert.equal(state.error, '请选择产品归属')
    assert.equal(calls.length, 0)
    state.facts.ownProduct = false
    await flush()
    await state.submit()
    assert.equal(state.error, '')
    const sent = JSON.parse(calls[0].get('factsJson'))
    assert.equal(sent.ownProduct, false)
    assert.equal(sent.productCompanyId, undefined)
    assert.equal(calls[0].get('companyId'), '21')
  } finally { app.unmount() }
})

test('选定项目只绑定系统项目代码，证载名称可独立编辑且不衍生产品关联', async () => {
  const calls = []
  const { state, host, app } = mount({ submitRegistrationCertificateUpload: async body => calls.push(body) })
  try {
    fillDomestic(state)
    state.productName = '证载产品名称'
    state.projectCodeIds = ['501']
    await flush()
    assert.equal(state.projectCodeIds[0], '501')
    assert.equal(state.productName, '证载产品名称')
    assert.equal(state.facts.projectProduct, undefined)
    const input = elements(host, 'input').find(node => node.props.id === 'creation-product-name')
    assert.ok(input)
    assert.equal(input.value, '证载产品名称')
    assert.equal(input.props.readonly, undefined)
    assert.ok(!elements(host, 'el-input').some(node => node.props['model-value'] === '0313170202'))
    input.value = '修订后的名称'
    input.dispatchEvent(new Event('input'))
    await flush()
    assert.equal(state.productName, '修订后的名称')
    await state.submit()
    assert.equal(state.error, '')
    assert.equal(calls.length, 1)
    assert.equal(calls[0].get('productName'), '修订后的名称')
    assert.equal(calls[0].get('projectCodeId'), '501')
    const sent = JSON.parse(calls[0].get('factsJson'))
    assert.deepEqual(sent.projectCodeIds, ['501'])
    assert.equal(sent.productCompanyId, '22')
    assert.equal(calls[0].get('companyId'), '21')
    assert.equal(sent.projectProduct, undefined)
    assert.equal(sent.projectProducts, undefined)
  } finally { app.unmount() }
})

test('快速切换项目时，旧请求不能覆盖新项目和证载名称', async () => {
  const pending = new Map()
  const { state, app } = mount({ getUploadProjectCodes: ({ keyword }) => new Promise(resolve => pending.set(keyword, resolve)) })
  try {
    state.projectCodeIds = ['501']
    const first = state.searchProjectCodes('501')
    state.projectCodeIds = ['502']
    state.productName = '证载产品502'
    const second = state.searchProjectCodes('502')
    pending.get('502')([{ id: '502', projectCode: 'P502' }])
    await second
    pending.get('501')([{ id: '501', projectCode: 'P501' }])
    await first
    assert.equal(state.productName, '证载产品502')
    assert.deepEqual(Array.from(state.projectCodeIds), ['502'])
    assert.deepEqual(Array.from(state.projects, item => item.id), ['502'])
    assert.equal(state.facts.projectProduct, undefined)
    assert.equal(state.projectLoading, false)
  } finally { app.unmount() }
})

test('缺少目录绑定时证载名称仍必填，补齐可提交且不带旧产品资料', async () => {
  const calls = []
  const { state, app } = mount({ submitRegistrationCertificateUpload: async data => calls.push(data) })
  try {
    fillDomestic(state)
    state.projectCodeIds = ['501']
    await flush()
    assert.equal(state.productName, '')
    assert.equal(state.facts.projectProduct, undefined)
    await state.submit()
    assert.match(state.error, /产品中文名称/)
    assert.equal(calls.length, 0)
    state.productName = '未绑定的证载产品'
    state.facts.projectProduct = { projectCodeId: '502', productCode: 'OLD' }
    await state.submit()
    assert.equal(state.error, '')
    assert.equal(calls.length, 1)
    assert.equal(calls[0].get('productName'), '未绑定的证载产品')
    assert.equal(JSON.parse(calls[0].get('factsJson')).projectProduct, undefined)
  } finally { app.unmount() }
})

test('清空项目后不会保留产品，非瑛泰产品仍可手填名称', async () => {
  const { state, app } = mount()
  state.projectCodeIds = ['501']; await flush()
  state.projectCodeIds = []; await flush()
  assert.equal(state.productName, '')
  assert.equal(state.facts.projectProduct, undefined)
  state.facts.ownProduct = false; await flush()
  state.productName = '客户产品'
  assert.equal(state.productName, '客户产品')
  app.unmount()
})

test('办理任务保留预设项目和任务身份，名称由用户填写，重选项目仍正确绑定', async () => {
  const calls = []
  const { state, host, app, open } = mount({ submitRegistrationCertificateUpload: async data => calls.push(data) },
    { taskProject: { id: '501', projectCode: 'IDI' }, handlingTaskId: '733' })
  try {
    open(); await flush(); await flush()
    assert.equal(state.projectCodeIds[0], '501')
    assert.equal(state.productName, '')
    assert.deepEqual(Array.from(state.projectCodeIds), ['501'])
    assert.equal(elements(host, 'el-option').find(option => option.props.label === 'IDI')?.props.value, state.projectCodeIds[0])
    assert.equal(state.facts.projectProduct, undefined)
    assert.equal(state.hydrating, false)
    fillDomestic(state)
    await flush()
    state.productName = '任务产品'
    state.projectCodeIds = ['502']
    await state.submit()
    assert.match(state.error, /必须保留任务所属项目/)
    assert.equal(calls.length, 0)
    state.projectCodeIds = ['502', '501']
    await state.submit()
    assert.equal(state.error, '')
    assert.equal(calls.length, 1)
    assert.equal(calls[0].get('handlingTaskId'), '733')
    assert.equal(calls[0].get('projectCodeId'), '501')
    assert.deepEqual(JSON.parse(calls[0].get('factsJson')).projectCodeIds, ['501', '502'])
  } finally { app.unmount() }
})

test('任务中切换国内、CE 和 FDA，只保留任务指定项目，清除其他项目、产品及材料', async () => {
  const id = '2121453181393523290'
  const { state, app, open } = mount({}, { handlingTaskId: '733', taskProject: { id, projectCode: 'IDI' } })
  try {
    open(); await flush()
    for (const type of ['CE', 'FDA', 'DOMESTIC']) {
      state.projectCodeIds = [id, '800']
      state.productName = '旧证产品'
      state.files = [file('old.pdf')]
      state.facts.certificateType = type
      await flush()
      assert.deepEqual(Array.from(state.projectCodeIds), [id])
      assert.equal(state.productName, '')
      assert.equal(state.facts.projectProduct, undefined)
      assert.equal(state.files.length, 0)
      assert.equal(state.projects[0].projectCode, 'IDI')
    }
  } finally { app.unmount() }
})

test('从我的申请重提办理任务时仍校验原任务的首项目，不另传任务身份', async () => {
  const calls = []
  const original = '2121453181393523290'
  const { state, app, open } = mount({
    getUploadProjectCodes: async () => [{ id: original, projectCode: 'ID-01' }, { id: '800', projectCode: 'ID-02' }],
    getMyRegistrationCertificateUpload: async () => ({
      request: { detailJson: JSON.stringify({ handlingTaskId: '733',
        draft: { productName: '证载产品', ownerCompanyId: '1', projectCodeId: original },
        factsJson: JSON.stringify({ certificateType: 'DOMESTIC', ownProduct: true, projectCodeIds: [original] }) }) }, files: []
    }), submitRegistrationCertificateUpload: async data => calls.push(data)
  }, { requestId: '109' })
  try {
    open(); await flush()
    assert.deepEqual(Array.from(state.projectCodeIds), [original])
    fillDomestic(state)
    await flush()
    state.projectCodeIds = ['800']
    await state.submit()
    assert.match(state.error, /必须保留任务所属项目/)
    assert.equal(calls.length, 0)
    state.projectCodeIds = ['800', original]
    await state.submit()
    assert.equal(state.error, '')
    assert.equal(calls.length, 1)
    assert.equal(calls[0].get('sourceRequestId'), '109')
    assert.equal(calls[0].has('handlingTaskId'), false)
    assert.equal(calls[0].get('projectCodeId'), original)
    assert.deepEqual(JSON.parse(calls[0].get('factsJson')).projectCodeIds, [original, '800'])
  } finally { app.unmount() }
})

test('驳回后重提非瑛泰产品时保留原产品名称', async () => {
  const { state, app, open } = mount({ getMyRegistrationCertificateUpload: async () => ({
    request: { detailJson: JSON.stringify({ draft: { productName: '客户产品', ownerCompanyId: '1' }, factsJson: JSON.stringify({ certificateType: 'DOMESTIC', ownProduct: false }) }) }, files: []
  }) }, { requestId: '101' })
  open(); await flush(); await flush()
  assert.equal(state.productName, '客户产品')
  assert.equal(state.facts.projectProduct, undefined)
  assert.equal(state.hydrating, false)
  app.unmount()
})

test('驳回重提按原申请核验选项外的项目，保留长整型 ID 字符串', async () => {
  const id = '2121453181393523290', calls = []
  const { state, app, open } = mount({
    getUploadProjectCodes: async params => { calls.push(params); return params.ids ? [{ id, projectCode: 'REAL-733', projectName: '真实项目' }] : [{ id: '1', projectCode: 'OLD' }] },
    getMyRegistrationCertificateUpload: async () => ({ request: { detailJson: JSON.stringify({ draft: { productName: '证载名称', ownerCompanyId: '1' }, factsJson: JSON.stringify({ certificateType: 'DOMESTIC', ownProduct: true, projectProducts: [{ projectCodeId: id }] }) }) }, files: [] })
  }, { requestId: '733' })
  open(); await flush(); await flush()
  assert.equal(state.projects[0].projectCode, 'REAL-733')
  assert.equal(state.projects[0].projectName, '真实项目')
  assert.equal(state.projectCodeIds[0], id)
  assert.equal(state.productName, '证载名称')
  assert.deepEqual(Array.from(calls[1].ids), [id])
  assert.equal(calls[1].sourceRequestId, '733')
  assert.equal(calls.length, 2)
  await state.searchProjectCodes('OLD')
  assert.equal(state.projects.find(project => project.id === id)?.projectName, '真实项目')
  app.unmount()
})
test('项目搜索忽略过期响应，保留已选名称且只由最新请求结束loading', async () => {
  const pending = []
  const { state, app } = mount({
    getUploadProjectCodes: params => new Promise(resolve => pending.push({ keyword: params.keyword, resolve }))
  })
  state.projects = [{ id: '501', projectCode: 'SELECTED', projectName: '已选项目' }]
  state.projectCodeIds = ['501']
  await flush()
  const first = state.searchProjectCodes('old')
  const second = state.searchProjectCodes('new')
  pending[0].resolve([{ id: '601', projectCode: 'OLD' }])
  await first
  assert.equal(state.projectLoading, true)
  assert.equal(state.projects[0].projectCode, 'SELECTED')
  pending[1].resolve([{ id: '602', projectCode: 'NEW' }])
  await second
  await flush()
  assert.equal(state.projectLoading, false)
  assert.deepEqual(Array.from(state.projects, p => p.projectCode), ['NEW', 'SELECTED'])
  const third = state.searchProjectCodes('older')
  const fourth = state.searchProjectCodes('latest')
  pending[3].resolve([{ id: '604', projectCode: 'LATEST' }])
  await fourth
  pending[2].resolve([{ id: '603', projectCode: 'STALE' }])
  await third
  await flush()
  assert.equal(state.projectLoading, false)
  assert.deepEqual(Array.from(state.projects, p => p.projectCode), ['LATEST', 'SELECTED'])
  assert.equal(state.projects[1].projectName, '已选项目')
  app.unmount()
})

test('重提的项目已失效时显示核验错误，不从旧产品恢复或选择首项', async () => {
  const { state, app, open } = mount({
    getUploadProjectCodes: async ({ ids }) => {
      if (ids) throw new Error('原项目已停用')
      return [{ id: '502', projectCode: 'OTHER' }]
    },
    getMyRegistrationCertificateUpload: async () => ({
      request: { detailJson: JSON.stringify({
        draft: { productName: '证载中文名', ownerCompanyId: '1', projectCodeId: '501',
          entrustedProduction: false, selfProduction: true, entrustedEnterpriseIds: [] },
        factsJson: JSON.stringify({ certificateType: 'DOMESTIC', ownProduct: true, projectCodeIds: ['501'] })
      }) }, files: []
    })
  }, { requestId: '728' })
  try {
    open()
    await flush()
    assert.match(state.error, /系统项目代码核验失败.*原项目已停用/)
    assert.deepEqual(Array.from(state.projectCodeIds), [])
    assert.equal(state.productName, '证载中文名')
    assert.equal(state.hydrating, false)
    assert.deepEqual(Array.from(state.projects, p => String(p.id)), ['502'])
    state.projectCodeIds = ['502']
    await flush()
    assert.equal(state.error, '')
  } finally { app.unmount() }
})

for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
  for (const representation of ['names', 'snapshot']) {
    test(`${certificateType}: 重提回显${representation}中未入名单的手填名及同名选择`, async () => {
      const searches = []
      const draft = { productName: '证载名称', ownerCompanyId: '1', entrustedProduction: true, selfProduction: false,
        ...(representation === 'names' ? { entrustedEnterpriseNames: ['同名企业', '待批准手填企业'] }
          : { entrustedEnterprisesJson: JSON.stringify([{ enterpriseId: 88, enterpriseName: '同名企业' }, { enterpriseName: '待批准手填企业' }]) }) }
      const { state, host, app, open } = mount({
        getUploadEntrustedEnterprises: async params => { searches.push(params); return [{ id: certificateType + '-88', name: '同名企业' }] },
        getMyRegistrationCertificateUpload: async () => ({ request: { detailJson: JSON.stringify({ draft, factsJson: JSON.stringify({ certificateType, ownProduct: false }) }) }, files: [] })
      }, { requestId: '901' })
      try {
        open(); await flush(); await flush()
        assert.equal(state.error, '')
        assert.equal(state.hydrating, false)
        assert.deepEqual(Array.from(state.entrustedEnterpriseIds), ['同名企业', '待批准手填企业'])
        assert.deepEqual(searches.map(row => ({ keyword: row.keyword, certificateType: row.certificateType })), [{ keyword: '', certificateType }])
        const select = elements(host, 'el-select').find(el => el.props.id === 'creation-enterprise')
        assert.ok(select)
        assert.equal(select.props['allow-create'], '')
        assert.equal(typeof select.props['remote-method'], 'function')
        const option = elements(select, 'el-option').find(el => el.props.label === '同名企业')
        assert.equal(option.props.value, '同名企业')
      } finally { app.unmount() }
    })
  }
}
