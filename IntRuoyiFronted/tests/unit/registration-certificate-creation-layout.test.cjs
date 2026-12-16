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
const creationScript = compileScript(parse(fs.readFileSync('src/views/dcc/registration-certificate/upload/CreationFactsFields.vue', 'utf8')).descriptor, { id: 'creation-native', inlineTemplate: true })
const creationComponent = {}
new Function('exports', 'require', transpile(creationScript.content))(creationComponent, id => id === '../shared/facts' ? facts : require(id === 'element-plus/es/locale/lang/zh-cn' ? 'element-plus/lib/locale/lang/zh-cn' : id))
async function render(model, section) {
  const app = vue.createSSRApp({ render: () => vue.h(elementPlus.ElForm, {}, () => vue.h(creationComponent.default, { modelValue: model, section })) })
  app.use(elementPlus.default)
  app.provide(elementPlus.ID_INJECTION_KEY, { prefix: 1024, current: 0 })
  app.provide(elementPlus.ZINDEX_INJECTION_KEY, { current: 0 })
  return renderToString(app)
}
const labels = html => [...html.replace(/<button\b[^>]*>.*?<\/button>/gs, '').matchAll(/<label\b[^>]*>(.*?)<\/label>/gs)].map(match => match[1].replace(/<[^>]*>/g, '').trim().replace(/^\*/, ''))

for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
  for (const ownProduct of [true, false]) {
    test(`${certificateType}/${ownProduct}: prototype renders every confirmed creation field once without changing data`, async () => {
      const model = { ...facts.emptyFacts(), certificateType, ownProduct, remark: '原有备注', ceCertificates: [{ revision: '1', certificateNo: 'CE-01' }], ...(certificateType === 'FDA' ? { customerHeld: true, customerName: '客户甲', certificateHolder: '持有人乙' } : {}) }
      const before = JSON.stringify(model)
      const sections = []
      for (const section of ['attributes', 'certificate', 'supplement']) sections.push(await render(model, section))
      const grouped = sections.flatMap(labels)
      const expected = facts.creationFieldsFor(certificateType).map(field => facts.factLabels[field])
      if (certificateType === 'FDA') expected.push('客户名称')
      if (certificateType === 'CE') expected[expected.indexOf('首次获证日期')] = 'Initial Issue Date（首次获证日期，可选）'
      if (certificateType === 'CE') expected.push('证书Rev.记录')
      assert.deepEqual(grouped.toSorted(), expected.toSorted())
      assert.equal(grouped.length, new Set(grouped).size, 'no duplicated fields across sections')
      assert.deepEqual(labels(sections[2]), ['备注'])
      assert.equal(sections[0].includes('证书Rev.记录'), false)
      assert.equal(sections[1].includes('证书Rev.记录'), certificateType === 'CE')
      assert.equal(JSON.stringify(model), before, 'layout must not mutate certificate facts')
    })
  }
}

test('prototype layout orders domestic dates, CE revisions and FDA approval fields without adding a CE registration number', async () => {
  const expected = {
    DOMESTIC: ['注册证号', '首次获证日期', '生效日期', '有效期至', '注册证链接'],
    CE: ['公告机构代码', '批准日期', '有效期至', 'Initial Issue Date（首次获证日期，可选）', '注册证链接', '证书Rev.记录'],
    FDA: ['注册提交类型', 'K/P号', '产品代码', '法规监管代码', '批准日期', '批准信函状态', '列名编号', '列名日期', '工厂登记状态', '注册证链接']
  }
  for (const certificateType of Object.keys(expected)) {
    const html = await render({ ...facts.emptyFacts(), certificateType }, 'certificate')
    assert.deepEqual(labels(html), expected[certificateType])
    if (certificateType === 'CE') assert.ok(!html.includes('注册证号'))
  }
})

test('creation and change share the layout and Chinese date picker', async () => {
 const base='src/views/dcc/registration-certificate/'
 for(const file of ['upload/UploadDialog.vue','change/ChangeDialog.vue']){
  const source=fs.readFileSync(base+file,'utf8')
  assert.match(source,/class="certificate-creation-dialog"/);assert.match(source,/creationForm.css/)
  for(const section of ['attributes','certificate','supplement'])assert.match(source,new RegExp('<CreationFactsFields[^>]*section="'+section+'"'))
  assert.doesNotMatch(source,/拆分为「审批信息」|横向并排上传|支持点击选择或拖拽/)
 }
 const source=fs.readFileSync(base+'upload/CreationFactsFields.vue','utf8')
 assert.doesNotMatch(source,/<input[^>]*type="date"/);assert.match(source,/<el-config-provider :locale="zhCn">/)
 const html=await render({...facts.emptyFacts(),certificateType:'DOMESTIC',firstObtainedDate:'2026-12-05'},'certificate')
 assert.match(html,/el-date-editor/)
 const locale=require('element-plus/lib/locale/lang/zh-cn').default
 assert.equal(locale.el.datepicker.month1,'1 月');assert.equal(locale.el.datepicker.weeks.sun,'日')
})
