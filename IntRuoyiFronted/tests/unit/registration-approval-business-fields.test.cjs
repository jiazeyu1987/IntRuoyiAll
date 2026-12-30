const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript } = require('vue/compiler-sfc')
const base = 'src/views/dcc/registration-certificate/'
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const evaluate = (source, imports) => {
  const out = {}
  new Function('exports', 'require', transpile(source))(out, imports)
  return out
}
const facts = evaluate(fs.readFileSync(base + 'shared/facts.ts', 'utf8'), () => { throw Error('unexpected import') })
const state = evaluate(fs.readFileSync(base + 'shared/state.ts', 'utf8'), id => { throw Error('unexpected import ' + id) })
const fields = evaluate(fs.readFileSync(base + 'approval/fields.ts', 'utf8'), id => id === '../shared/state' ? state : facts)
const descriptor = parse(fs.readFileSync(base + 'shared/FactsFields.vue', 'utf8')).descriptor
const script = compileScript(descriptor, { id: 'approval-fields', inlineTemplate: true })
const component = evaluate(script.content, id => {
  if (id === 'vue') return vue
  if (id === './facts') return facts
  if (id === '../approval/fields') return fields
  throw Error('unexpected import ' + id)
}).default
async function render(model, operation) {
  const app = vue.createSSRApp({ render: () => vue.h(component, { modelValue: model, readonly: true, approvalReadonly: true, approvalOperation: operation }) })
  for (const name of ['el-row', 'el-col', 'el-form-item', 'el-descriptions', 'el-descriptions-item', 'el-collapse', 'el-collapse-item', 'el-input', 'el-select', 'el-option', 'el-date-picker', 'el-button']) app.component(name, { setup: (_, ctx) => () => vue.h(name, ctx.attrs, ctx.slots.default?.()) })
  app.component('el-table', { props: ['data'], setup(p, ctx) { vue.provide('rows', () => p.data); return () => vue.h('div', ctx.slots.default?.()) } })
  app.component('el-table-column', { setup(_, ctx) { const rows = vue.inject('rows'); return () => vue.h('div', rows().map(row => ctx.slots.default?.({ row }))) } })
  const before = JSON.stringify(model)
  const html = await renderToString(app)
  assert.equal(JSON.stringify(model), before, 'display must not modify the submitted data')
  assert.doesNotMatch(html, /<(?:input|textarea|select|button|a|el-input|el-select|el-date-picker)\b/, 'approval fields must contain no interactive controls or links')
  return html
}
for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
  test(`${certificateType}: creation and change show complete business fields as plain text`, async () => {
    const model = { certificateType, ownProduct: true, submissionType: 'PMA', customerHeld: true, customerName: '客户甲', changeDescription: '本次调整说明', otherContentDescription: '其他变更内容', modelSpecifications: ['CE型号甲'], ceCertificates: [{ revision: 'Rev.03', certificateNo: 'CE-123', issueDate: '2026-12-17' }] }
    if (certificateType === 'FDA') model.certificateHolder = '审批持证主体甲'
    const creation = await render(model, 'UPLOAD_CERTIFICATE')
    assert.doesNotMatch(creation, /变更描述|其他内容说明|本次调整说明|其他变更内容|CE型号甲/)
    const change = await render(model, 'CHANGE_CERTIFICATE')
    const holderLabel = certificateType === 'FDA' ? '510(k) / PMA Holder（持证主体）' : '证件持证主体'
    for (const expected of ['变更描述', '其他内容说明', '本次调整说明', '其他变更内容', '产品分类', holderLabel, '未填写']) assert.ok(change.includes(expected), expected)
    if (certificateType === 'CE') for (const html of [creation, change]) for (const value of ['Rev.03', 'CE-123', '2026-12-17']) assert.ok(html.includes(value), value)
    if (certificateType === 'CE') assert.ok(change.includes('CE型号甲'))
    if (certificateType === 'FDA') for (const html of [creation, change]) {
      for (const value of [holderLabel, '审批持证主体甲', '客户甲']) assert.ok(html.includes(value), value)
    }
    const snapshot = fields.approvalSnapshotFields(model, 'CHANGE_CERTIFICATE', true)
    assert.ok(snapshot.includes('productName'))
    assert.equal(snapshot.includes('registrantName'), certificateType !== 'FDA')
    assert.equal(snapshot.includes('modelSpecification'), certificateType === 'DOMESTIC')
    assert.equal(snapshot.includes('entrustedEnterprisesJson'), true)
    assert.deepEqual(fields.approvalSnapshotFields(model, 'UPLOAD_CERTIFICATE', false), certificateType === 'FDA' ? ['productName'] : ['productName', 'selfProduction', 'entrustedProduction'])
  })
}
test('FDA exemption and customer ownership follow the application conditions', async () => {
  const model = { certificateType: 'FDA', ownProduct: false, submissionType: 'EXEMPT', customerHeld: false, kpNumber: '应隐藏的KP', approvalDate: '2026-12-17', approvalLetterStatus: 'VALID', customerName: '应隐藏的客户', certificateHolder: '应隐藏的持证主体' }
  for (const operation of ['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE']) {
    const html = await render(model, operation)
    assert.doesNotMatch(html, /K\/P号|批准日期|批准信函状态|应隐藏|持证主体|客户名称/)
    assert.ok(html.includes('豁免'))
    assert.ok(html.includes('工厂登记状态'))
  }
})

test('国内注册证审批和变更展示提交快照，不按当前公式改写日期',async()=>{
  for(const operation of ['UPLOAD_CERTIFICATE','CHANGE_CERTIFICATE']){
    for(const expiryDate of ['2030-06-29','2031-06-18']){
      const model={certificateType:'DOMESTIC',classification:'第三类',ownProduct:false,
        approvalDate:'2025-06-30',effectiveDate:'2026-06-19',expiryDate}
      const html=await render(model,operation)
      for(const value of [model.approvalDate,model.effectiveDate,expiryDate]) assert.ok(html.includes(value),value)
      assert.ok(!html.includes(expiryDate==='2030-06-29'?'2031-06-18':'2030-06-29'))
    }
  }
})
