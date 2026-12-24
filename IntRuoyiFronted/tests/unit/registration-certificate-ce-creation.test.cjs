const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript } = require('vue/compiler-sfc')
const elementPlus = require('element-plus')
const root = 'src/views/dcc/registration-certificate/shared/'
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const facts = {}
new Function('exports', transpile(fs.readFileSync(root + 'facts.ts', 'utf8')))(facts)
const approvalFields = {}
new Function('exports', 'require', transpile(fs.readFileSync(root + '../approval/fields.ts', 'utf8')))(approvalFields, id => {
  if (id === '../shared/state') {
    const state = {}
    new Function('exports', transpile(fs.readFileSync(root + 'state.ts', 'utf8')))(state)
    return state
  }
  assert.equal(id, '../shared/facts')
  return facts
})
const script = compileScript(parse(fs.readFileSync(root + 'FactsFields.vue', 'utf8')).descriptor, { id: 'ce-creation', inlineTemplate: true })
const component = {}
new Function('exports', 'require', transpile(script.content))(component, id => id === './facts' ? facts : id === '../approval/fields' ? approvalFields : require(id))
const render = (type, creation, extra = {}) => {
  const app = vue.createSSRApp({ render: () => vue.h(elementPlus.ElForm, { labelWidth: '140px' }, () => vue.h(component.default, { modelValue: { certificateType: type, ownProduct: false, classification: 'Class IIa', certificateStatus: 'VALID', expiryDate: '2030-01-01', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }] }, creation, ...extra })) })
  app.use(elementPlus.default)
  app.provide(elementPlus.ID_INJECTION_KEY, { prefix: 1024, current: 0 })
  app.provide(elementPlus.ZINDEX_INJECTION_KEY, { current: 0 })
  return renderToString(app)
}

test('CE creation retains optional first issue and required approval dates with expiry and revisions', async () => {
  const html = await render('CE', true)
  for (const label of ['型号规格', '变更描述']) assert.ok(!html.includes(label), label)
  assert.ok(html.includes('批准日期'))
  for (const label of ['有效期至', '产品英文名称', '公告机构代码', '备注', '证书Rev.记录']) assert.ok(html.includes(label), label)
  assert.throws(() => facts.validateFacts({ certificateType: 'CE', productNameEn: 'Device', notifiedBodyCode: '0123', ownProduct: false, classification: 'Class IIa', certificateStatus: 'VALID', expiryDate: '2030-01-01', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }] }), /请填写批准日期/)
  assert.throws(() => facts.validateFacts({ certificateType: 'CE', productNameEn: 'Device', notifiedBodyCode: '0123', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }], classification: 'Class IIa', certificateStatus: 'VALID', approvalDate: '2026-01-01' }), /请填写有效期至/)
})

test('creation has independent fields and record forms keep change details separate from approval dates', async () => {
  const ce = await render('CE', false)
  for (const label of ['型号规格', '变更描述', '有效期至', '证书Rev.记录']) assert.ok(ce.includes(label), label)
  for (const label of ['Initial Issue Date', '首次获证日期']) assert.ok(ce.includes(label), label)
  const domestic = await render('DOMESTIC', true)
  assert.ok(domestic.includes('批准日期'))
  assert.ok(!domestic.includes('变更描述'))
  for (const label of ['首次获证日期', '有效期至']) assert.ok(domestic.includes(label), label)
  // 有效、失效由日期决定；不能隐藏同一控件里的撤销和暂停。
  for (const type of ['DOMESTIC', 'CE']) {
    assert.ok(facts.creationFieldsFor(type).includes('certificateStatus'))
    assert.ok(!facts.requiredFactFieldsFor(type).includes('certificateStatus'))
    assert.ok((await render(type, true)).includes('证件状态'))
  }
  const fda = await render('FDA', true)
  assert.ok(!fda.includes('变更描述'))
  assert.ok(!fda.includes('证件状态'))
  assert.ok(fda.includes('批准日期'))
  assert.ok((await render('FDA', false)).includes('变更描述'))
  const domesticRecord = await render('DOMESTIC', false)
  for (const label of ['首次获证日期', '有效期至', '变更描述']) assert.ok(domesticRecord.includes(label), label)
  assert.ok(domesticRecord.includes('批准日期'))
})

test('creation schema and validation reject removed fields while change validation remains independent', () => {
  for (const type of ['DOMESTIC', 'CE', 'FDA']) {
    const model = type === 'FDA'
      ? { certificateType: type, ownProduct: false, classification: 'Class II', submissionType: 'PMA', kpNumber: 'P240012', tradeName: 'Device', regulationCode: '21 CFR 870.1330', listingNumber: 'D498215', listingDate: '2026-01-01', customerHeld: false, approvalLetterStatus: 'VALID', factoryRegistrationStatus: 'ACTIVE', approvalDate: '2026-01-01' }
      : { certificateType: type, ownProduct: false, classification: type === 'CE' ? 'Class IIa' : '第二类', certificateStatus: 'VALID', expiryDate: '2030-01-01', ...(type === 'DOMESTIC' ? { certificateNo: 'CN-1', approvalDate: '2025-01-01', projectCode: 'CUSTOMER-CN', firstObtainedDate: '2025-01-01', effectiveDate: '2025-01-02' } : { productNameEn: 'Device', notifiedBodyCode: '0123', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }], approvalDate: '2026-01-01' }) }
    assert.doesNotThrow(() => facts.validateCreationFacts(model))
    const removed = ['changeDescription', ...(type === 'CE' ? ['modelSpecifications', 'productCode'] : [])]
    for (const field of removed) {
      assert.ok(!facts.creationFieldsFor(type).includes(field))
      const invalid = { ...model, [field]: field === 'modelSpecifications' ? ['A'] : field.endsWith('Date') ? '2025-01-01' : '变更内容' }
      assert.throws(() => facts.validateCreationFacts(invalid), /新建.*不支持/)
      assert.doesNotThrow(() => facts.validateFacts(invalid))
    }
  }
})

test('FDA requires a holder only when the certificate is customer-held', async () => {
  const customerHeld = await render('FDA', true, { modelValue: { certificateType: 'FDA', ownProduct: false, classification: 'Class II', customerHeld: true, customerName: '客户甲', certificateHolder: '持有人乙' }, creationSection: 'attributes' })
  const notCustomerHeld = await render('FDA', true, { modelValue: { certificateType: 'FDA', ownProduct: false, classification: 'Class II', customerHeld: false }, creationSection: 'attributes' })
  assert.ok(customerHeld.includes('510(k) / PMA Holder（持证主体）'))
  assert.ok(!notCustomerHeld.includes('持证主体'))
  const valid = { certificateType: 'FDA', ownProduct: false, classification: 'Class II', tradeName: '无', productNameEn: 'Example', productCode: 'DYB', submissionType: 'TRADITIONAL_510K', kpNumber: 'K000001', approvalDate: '2025-01-02', approvalLetterStatus: 'VALID', customerTradeName: 'Customer product', customerHeld: true, customerName: '客户甲', certificateHolder: '持有人乙', regulationCode: '21 CFR 870.1330', listingNumber: 'D498215', listingDate: '2026-01-01', factoryRegistrationStatus: 'ACTIVE' }
  assert.doesNotThrow(() => facts.validateCreationFacts(valid))
  assert.throws(() => facts.validateCreationFacts({ ...valid, certificateHolder: '  ' }), /持证主体/)
  assert.throws(() => facts.validateCreationFacts({ ...valid, customerTradeName: '  ' }), /客户商品名/)
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...valid, tradeName: '  ' }))
  assert.equal(valid.customerName, undefined)
  const hidden = { ...valid, customerHeld: false }
  assert.doesNotThrow(() => facts.validateCreationFacts(hidden))
  assert.equal(hidden.certificateHolder, undefined)
  assert.equal(hidden.customerName, undefined)
  const html = await render('FDA', true, { modelValue: valid, creationSection: 'attributes' })
  assert.match(html,/客户商品名/)
  assert.doesNotMatch(html,/客户名称/)
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...valid, submissionType: 'EXEMPT', customerHeld: undefined, tradeName: '', certificateHolder: undefined }))
  assert.ok(!(await render('FDA', true, { modelValue: { ...valid, customerHeld: false }, creationSection: 'attributes' })).includes('客户名称'))
})

test('国内首次获批必须填写本次批准日期，首次获证独立保留',async()=>{
 assert.equal(facts.creationFieldsFor('DOMESTIC').includes('approvalDate'),true)
 for(const ownProduct of [true,false]){const model={certificateType:'DOMESTIC',ownProduct,classification:'第二类',certificateNo:'CN-1',approvalDate:'2026-05-08',firstObtainedDate:'2026-05-08',effectiveDate:'2026-05-08',expiryDate:'2031-05-07'};assert.doesNotThrow(()=>facts.validateCreationFacts(model));assert.throws(()=>facts.validateCreationFacts({...model,approvalDate:undefined}),/批准日期/);assert.ok((await render('DOMESTIC',true,{modelValue:model,creationSection:'certificate'})).includes('批准日期'))}
})

test('CE creation accepts expiry and one required certificate with optional issue date', () => {
  const model = { certificateType: 'CE', productNameEn: 'Device', notifiedBodyCode: '0123', ownProduct: false, classification: 'Class IIa', certificateStatus: 'VALID', approvalDate: '2026-11-28', expiryDate: '2027-01-20', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }] }
  assert.equal(facts.creationFieldsFor('CE').includes('approvalDate'), true)
  assert.doesNotThrow(() => facts.validateCreationFacts(model))
  assert.throws(() => facts.validateCreationFacts({ ...model, approvalDate: undefined }), /请填写批准日期/)
  assert.throws(() => facts.validateCreationFacts({ ...model, approvalDate: model.expiryDate }), /批准日期必须早于/)
  assert.throws(() => facts.validateCreationFacts({ ...model, expiryDate: undefined }), /请填写有效期至/)
})

test('change certificate sections omit original domestic and CE approval dates but readonly facts retain them', async () => {
  for (const type of ['DOMESTIC', 'CE']) {
    assert.equal((await render(type, true, { creationSection: 'certificate' })).includes('批准日期'), true)
    assert.ok(!(await render(type, true, { creationSection: 'certificate', change: true })).includes('批准日期'))
    assert.ok((await render(type, false, { readonly: true })).includes('批准日期'))
  }
  assert.ok((await render('FDA', true, { creationSection: 'certificate', change: true })).includes('批准日期'), 'FDA edits its approval facts without a separate change approval date')
})


test('domestic creation does not require a legacy project code or system project', async () => {
  const model = { certificateType: 'DOMESTIC', ownProduct: false, classification: '第二类', certificateStatus: 'VALID', certificateNo: 'CN-OTHER', approvalDate:'2026-11-28', firstObtainedDate: '2026-11-28', effectiveDate: '2026-11-28', expiryDate: '2028-11-28' }
  for (const projectCode of [undefined, '', '  ']) assert.doesNotThrow(() => facts.validateCreationFacts({ ...model, projectCode }))
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...model, projectCode: 'CUSTOMER-CN' }))
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...model, ownProduct: true }))
  assert.ok(!(await render('DOMESTIC', true, { creationSection: 'attributes' })).includes('实际项目代码'))
  assert.ok(!(await render('CE', true, { creationSection: 'attributes' })).includes('实际项目代码'))
  assert.ok((await render('DOMESTIC', true, { creationSection: 'attributes', change: true })).includes('实际项目代码'), 'historical change forms retain the legacy fact')
})

test('new certificate date fields follow the domestic CE and FDA split', async () => {
  const expected = { DOMESTIC: ['首次获证日期', '批准日期', '生效日期', '有效期至'], CE: ['首次获证日期', '批准日期', '有效期至'], FDA: ['批准日期', '列名日期'] }
  for (const type of ['DOMESTIC', 'CE', 'FDA']) {
    const html = await render(type, true, { creationSection: 'certificate' })
    for (const label of ['首次获证日期', '生效日期', '有效期至', '批准日期', '列名日期']) {
      assert.equal(html.includes(label), expected[type].includes(label), type + ': ' + label)
    }
    assert.equal(html.includes('添加Rev.记录'), type === 'CE')
  }
})

test('CE first issue date stays optional and does not replace mandatory approval', () => {
  const model = { certificateType: 'CE', productNameEn: 'Device', notifiedBodyCode: '0123', ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-1' }], ownProduct: false, classification: 'Class IIa', certificateStatus: 'VALID', approvalDate: '2026-11-28', expiryDate: '2027-01-20' }
  assert.ok(facts.creationFieldsFor('CE').includes('firstObtainedDate'))
  assert.ok(!facts.requiredFactFieldsFor('CE').includes('firstObtainedDate'))
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...model }))
  assert.doesNotThrow(() => facts.validateCreationFacts({ ...model, firstObtainedDate: '2025-01-01' }))
  assert.throws(() => facts.validateCreationFacts({ ...model, approvalDate: undefined, firstObtainedDate: '2025-01-01' }), /请填写批准日期/)
})
