const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'),
  path = require('node:path'),
  ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
function load(file) {
  const out = {}
  const code = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  new Function('exports', 'require', code)(out, (id) =>
    load(path.resolve(path.dirname(file), id + '.ts'))
  )
  return out
}
const model = load('src/views/dcc/registration-certificate/index/listModel.ts')
const expected = {
  DOMESTIC:
    'certificateType status productName displayNumber catalogProductCode projectCode classification approvalDate effectiveDate expiryDate entrustedProduction productionMode',
  CE: 'certificateType status productName displayNumber catalogProductCode projectCode classification firstApprovalDate effectiveDate expiryDate entrustedProduction notifiedBodyCode',
  FDA: 'certificateType status productName displayNumber catalogProductCode projectCode submissionType productCode classification approvalDate listingNumber listingDate customerHeld customerName factoryRegistrationStatus'
}
test('all seven submitted type combinations determine stable headers without reading page rows', () => {
  for (let mask = 1; mask < 8; mask++) {
    const types = model.certificateTypes.filter((_, i) => mask & (1 << i))
    const keys = model.defaultKeys(types)
    assert.equal(new Set(keys).size, keys.length)
    if (types.length === 1) assert.equal(keys.join(' '), expected[types[0]])
    else {
      assert.deepEqual(keys.slice(0, 2), ['certificateType', 'status'])
      assert.deepEqual(
        new Set(keys),
        new Set(types.flatMap(type => expected[type].split(' ')))
      )
    }
  }
  assert.deepEqual(model.selectedTypes({}), model.certificateTypes)
})
test('type-inapplicable cells are blank, false is preserved, numbers and Holder stay separate', () => {
  const row = {
    productName: '中文',
    projectCode: 'PROJECT-1',
    catalogProductCode: '0313140101',
    factsJson: JSON.stringify({
      certificateType: 'FDA',
      customerHeld: false,
      customerName: '客户',
      certificateHolder: 'Holder',
      certificateNo: 'stale',
      kpNumber: 'K123',
      productCode: 'ABC'
    })
  }
  assert.equal(model.cellValue(row, 'customerHeld'), '否')
  assert.equal(model.cellValue(row, 'customerName'), '客户')
  assert.equal(model.cellValue(row, 'certificateNo'), '')
  assert.equal(model.cellValue(row, 'projectCode'), 'PROJECT-1')
  assert.equal(model.cellValue(row, 'catalogProductCode'), '0313140101')
  assert.equal(model.cellValue(row, 'productCode'), 'ABC')
  assert.equal(model.cellValue(row, 'kpNumber'), 'K123')
  const ce = {
    factsJson: JSON.stringify({
      certificateType: 'CE',
      ceCertificates: [{ certificateNo: 'A' }, { certificateNo: 'B' }],
      approvalDate: '2020-01-01',
      productCode: 'stale'
    })
  }
  assert.equal(model.cellValue(ce, 'ceCertificateNo'), 'A、B')
  assert.equal(model.cellValue(ce, 'productCode'), '')
  assert.equal(model.cellValue({ ...ce, entrustedProduction: false }, 'entrustedProduction'), '否')
  assert.equal(model.cellValue(ce, 'firstApprovalDate'), '')
})
test('CE first approval uses only the snapshot Initial Issue Date in CE and mixed lists', () => {
  const facts = {
    certificateType: 'CE',
    firstObtainedDate: '2021-02-03',
    approvalDate: '2025-06-07',
    effectiveDate: '2025-06-07',
    ceCertificates: [{ revision: '02', issueDate: '2025-06-08' }]
  }
  const row = (overrides) => ({ factsJson: JSON.stringify({ ...facts, ...overrides }) })
  for (const types of [['CE'], ['DOMESTIC', 'CE'], ['CE', 'FDA'], model.certificateTypes]) {
    assert.ok(model.defaultKeys(types).includes('firstApprovalDate'))
    assert.equal(model.fieldLabel('firstApprovalDate', types), '首次批准日期')
    assert.equal(model.cellValue(row(), 'firstApprovalDate'), '2021-02-03')
  }
  for (const firstObtainedDate of [null, undefined, '']) {
    assert.equal(model.cellValue(row({ firstObtainedDate }), 'firstApprovalDate'), '')
  }
  for (const certificateType of ['DOMESTIC', 'FDA']) {
    assert.equal(model.cellValue(row({ certificateType }), 'firstApprovalDate'), '')
  }
  assert.equal(model.cellValue(row({ certificateType: 'FDA' }), 'approvalDate'), '2025-06-07')
  assert.equal(model.cellValue(row({ certificateType: 'DOMESTIC' }), 'firstObtainedDate'), '2021-02-03')
  assert.equal(model.cellValue(row(), 'approvalDate'), '')
})
test('each local SFC compiles with the installed Vue compiler', () => {
  for (const name of ['index.vue', 'ListFilters.vue', 'ProductDirectory.vue', 'DirectoryEditor.vue']) {
    const source = fs.readFileSync('src/views/dcc/registration-certificate/index/' + name, 'utf8')
    const { descriptor, errors } = parse(source)
    assert.deepEqual(errors, [])
    const script = compileScript(descriptor, { id: name })
    const result = compileTemplate({
      id: name,
      source: descriptor.template.content,
      compilerOptions: { bindingMetadata: script.bindings }
    })
    assert.deepEqual(result.errors, [])
  }
})

test('domestic classification selects the right columns, names and filter fields without using page data', () => {
  const types = ['DOMESTIC']
  const filing = model.listScope({ classification: ['DOMESTIC|第一类'] })
  const registration = model.listScope({ classification: ['DOMESTIC|第二类', 'DOMESTIC|第三类'] })
  const mixed = model.listScope({ classification: ['DOMESTIC|第一类', 'CE|Class I'] })
  assert.equal(model.fieldLabel('certificateNo', types, filing), '备案编号')
  assert.equal(model.fieldLabel('certificateNo', types, registration), '注册证号')
  assert.equal(model.fieldLabel('certificateNo', types, mixed), '注册证号 / 备案编号')
  assert.deepEqual(model.defaultKeys(types, filing), ['certificateType', 'status', 'productName', 'displayNumber', 'catalogProductCode', 'projectCode', 'classification', 'approvalDate', 'productionMode'])
  for (const key of ['expiryDate', 'effectiveDate', 'reminder', 'firstObtainedDate', 'entrustedProduction']) {
    assert.equal(model.applicable(key, types, filing), false)
    assert.equal(model.applicable(key, types, registration), true)
  }
  for (const scope of [filing, registration]) {
    assert.equal(model.applicable('approvalDate', types, scope), true)
    assert.ok(model.defaultKeys(types, scope).includes('approvalDate'))
  }
  for (const classification of ['第二类', '第三类']) {
    const row = {factsJson: JSON.stringify({certificateType:'DOMESTIC',classification,approvalDate:'2026-05-08'})}
    assert.equal(model.cellValue(row, 'approvalDate'),'2026-05-08')
  }
  for (const key of ['productionMode']) {
    assert.equal(model.applicable(key, types, registration), false)
    assert.equal(model.defaultKeys(types, registration).includes(key), false)
    assert.equal(model.applicable(key, types, filing), true)
  }
  const row = { factsJson: JSON.stringify({certificateType:'DOMESTIC',classification:'Ⅰ类',expiryDate:'2020-01-01',certificateNo:'备案-02',approvalDate:'2026-01-02'}), entrustedProduction:true, selfProduction:false }
  assert.equal(model.cellValue(row, 'productionMode'), '委托生产')
  assert.equal(model.cellValue(row, 'expiryDate'), '')
  assert.equal(model.cellValue(row, 'reminder'), '')
})
