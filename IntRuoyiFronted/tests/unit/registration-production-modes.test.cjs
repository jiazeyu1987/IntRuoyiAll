const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vue = require('vue')
const ts = require('typescript')
const { parse, compileScript } = require('vue/compiler-sfc')

function load(source, imports) {
  const exports = {}
  const js = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  new Function('exports', 'require', 'useMessage', js)(exports, imports, () => ({ success() {}, error() {} }))
  return exports
}
const noImports = id => { throw Error('Unexpected import: ' + id) }
const facts = load(fs.readFileSync('src/views/dcc/registration-certificate/shared/facts.ts', 'utf8'), noImports)
const systemProjects = load(fs.readFileSync('src/views/dcc/registration-certificate/shared/systemProjects.ts', 'utf8'), noImports)
const uuid = load(fs.readFileSync('src/utils/uuid.ts', 'utf8'), noImports)
const submissionKey = load(fs.readFileSync('src/views/dcc/registration-certificate/shared/submissionKey.ts', 'utf8'), id => {
  assert.equal(id, '@/utils/uuid')
  return uuid
})
const source = fs.readFileSync('src/views/dcc/registration-certificate/upload/UploadDialog.vue', 'utf8')
const script = compileScript(parse(source).descriptor, { id: 'production-modes' }).content

async function setup(type) {
  const submissions = []
  const component = load(script, id => {
    if (id === 'vue') return vue
    if (id === '../shared/facts') return facts
    if (id === '../shared/systemProjects') return systemProjects
    if (id === '../shared/submissionKey') return submissionKey
    if (id === '@/api/dcc/registrationCertificate') return {
      submitRegistrationCertificateUpload: async payload => { submissions.push(payload) }
    }
    if (id.endsWith('.vue')) return { default: {} }
    throw Error('Unexpected import: ' + id)
  }).default
  component.render = () => null
  const renderer = vue.createRenderer({
    createComment: () => ({}), insert() {}, remove() {}, parentNode: () => null, nextSibling: () => null
  })
  const app = renderer.createApp(component, { modelValue: false })
  const state = app.mount({}).$.setupState
  state.facts.certificateType = type
  await vue.nextTick()
  Object.assign(state.facts, {
    certificateType: type, ownProduct: false, classification: type === 'CE' ? 'Class IIa' : '第二类', certificateNo: 'PRODUCTION-TEST',
    certificateStatus: 'VALID', firstObtainedDate: '2025-01-01',
    effectiveDate: '2025-01-01', expiryDate: '2030-12-31'
  })
  if (type === 'CE') Object.assign(state.facts, {
    approvalDate: '2025-01-01', productNameEn: 'Production Test', notifiedBodyCode: '0123',
    ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-PRODUCTION' }]
  })
  state.projectCodeIds = ['3011']
  state.companyId = 501
  state.productName = '生产方式测试产品'
  state.files = [{ name: 'certificate.pdf', raw: new Blob(['certificate'], { type: 'application/pdf' }) }]
  if (type === 'DOMESTIC') {
    state.domesticTechnicalFiles = [{ name: 'technical.pdf', raw: new Blob(['technical'], { type: 'application/pdf' }) }]
    state.domesticInstructionFiles = [{ name: 'instructions.pdf', raw: new Blob(['instructions'], { type: 'application/pdf' }) }]
  }
  return { state, app, submissions }
}

for (const type of ['DOMESTIC', 'CE']) {
  test(`${type}: 自行和委托同时为是时提交两个标记及受托企业`, async () => {
    const { state, app, submissions } = await setup(type)
    try {
      state.entrustedProduction = true
      state.selfProduction = true
      state.entrustedEnterpriseIds = [301]
      assert.equal(state.completion.completed, state.completion.total)
      await state.submit()
      assert.equal(state.error, '')
      assert.equal(submissions.length, 1)
      assert.equal(submissions[0].get('entrustedProduction'), 'true')
      assert.equal(submissions[0].get('selfProduction'), 'true')
      assert.deepEqual(submissions[0].getAll('entrustedEnterpriseIds'), ['301'])
    } finally { app.unmount() }
  })

  test(`${type}: 自行和委托同时为否可提交`, async () => {
    const { state, app, submissions } = await setup(type)
    try {
      state.entrustedProduction = false
      state.selfProduction = false
      assert.equal(state.completion.completed, state.completion.total)
      await state.submit()
      assert.equal(state.error, '')
      assert.equal(submissions.length, 1)
      assert.equal(submissions[0].get('entrustedProduction'), 'false')
      assert.equal(submissions[0].get('selfProduction'), 'false')
    } finally { app.unmount() }
  })

  test(`${type}: 未选择、委托为是但无受托企业时阻止提交`, async () => {
    const { state, app, submissions } = await setup(type)
    try {
      for (const [entrusted, self, message] of [
        [undefined, true, /请选择是否委托生产和是否自行生产/],
        [true, undefined, /请选择是否委托生产和是否自行生产/],
        [true, true, /必须填写受托企业/]
      ]) {
        state.entrustedProduction = entrusted
        state.selfProduction = self
        assert.ok(state.completion.completed < state.completion.total)
        await state.submit()
        assert.match(state.error, message)
        assert.equal(submissions.length, 0)
      }
    } finally { app.unmount() }
  })
}
