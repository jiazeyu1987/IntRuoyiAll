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
const businessTime = {}
new Function('exports', transpile(fs.readFileSync('src/utils/businessTime.ts', 'utf8')))(businessTime)
const dates = {};new Function('exports',transpile(fs.readFileSync(root+'validityDates.ts','utf8')))(dates)
const creationComponent = {}
new Function('exports', 'require', transpile(creationScript.content))(creationComponent, id => id === '@/api/dcc/registrationCertificate' ? { getCertificateHolders: () => assert.fail('render must not query candidates') } : id === '../shared/validityDates' ? dates : id === '../shared/facts' ? facts : id === '@/utils/businessTime' ? businessTime : require(id === 'element-plus/es/locale/lang/zh-cn' ? 'element-plus/lib/locale/lang/zh-cn' : id))
async function render(model, section, inspectStatus, options = {}) {
  const app = vue.createSSRApp({ render: () => vue.h(elementPlus.ElForm, {}, () => vue.h(creationComponent.default, { modelValue: model, section, ...options })) })
  if (inspectStatus) {
    // SSR 不会给 v-for 的原生 option 输出 selected，直接读取 Vue 绑定到下拉框的指令。
    const inspect = node => {
      if (node?.type === 'select' && node.props?.id === 'creation-certificateStatus') {
        const binding = node.dirs.find(entry => entry.dir === vue.vModelSelect)
        assert.ok(binding)
        inspectStatus(binding.value, node.props['onUpdate:modelValue'])
      }
      if (Array.isArray(node?.children)) node.children.forEach(inspect)
    }
    app.component('el-config-provider', {
      setup: (_, { slots }) => () => {
        const nodes = slots.default()
        nodes.forEach(inspect)
        return nodes
      }
    })
    app.component('el-date-picker', elementPlus.ElDatePicker)
    app.component('el-select', elementPlus.ElSelect)
    app.component('el-option', elementPlus.ElOption)
  } else {
    app.use(elementPlus.default)
  }
  app.provide(elementPlus.ID_INJECTION_KEY, { prefix: 1024, current: 0 })
  app.provide(elementPlus.ZINDEX_INJECTION_KEY, { current: 0 })
  return renderToString(app)
}
const labels = html => [...html.replace(/<button\b[^>]*>.*?<\/button>/gs, '').matchAll(/<label\b[^>]*>(.*?)<\/label>/gs)].map(match => match[1].replace(/<[^>]*>/g, '').trim().replace(/^\*/, ''))

test('CE holder supports a single approved or manually entered name and preserves locked values', async () => {
  const model = { ...facts.emptyFacts(), certificateType: 'CE', certificateHolder: 'Acme Medical' }
  const html = await render(model, 'attributes')
  assert.match(html, /data-field="certificateHolder".*is-filterable.*role="combobox"/)
  assert.equal(model.certificateHolder, 'Acme Medical')
  const locked = await render(model, 'attributes', null, { lockedFields: ['certificateHolder'] })
  assert.match(locked, /data-field="certificateHolder".*<input(?=[^>]*role="combobox")(?=[^>]*disabled)/)
})

test('new and change forms render only the standard choices of the selected type', async () => {
  const options = {
    DOMESTIC: ['第一类', '第二类', '第三类'],
    CE: ['Class I', 'Class Is', 'Class Im', 'Class Ir', 'Class IIa', 'Class IIb', 'Class III'],
    FDA: ['Class I', 'Class II', 'Class III']
  }
  for (const [certificateType, expected] of Object.entries(options)) {
    const html = await render({ certificateType, classification: '历史自定义' }, 'attributes')
    const selects = [...html.matchAll(/<select id="creation-classification"[^>]*>(.*?)<\/select>/gs)]
    assert.equal(selects.length, 1)
    assert.doesNotMatch(html, /<input[^>]*id="creation-classification"/)
    assert.match(html, /历史自定义.*请重新选择/)
    const choices = [...selects[0][1].matchAll(/<option value="([^"]+)"[^>]*>([^<]+)<\/option>/g)]
    assert.deepEqual(choices.map(([, value, label]) => [value, label]), expected.map(value => [value, value]))
    for (const label of [...Object.values(options).flat(), '自由输入', 'II']) {
      assert.equal(facts.isStandardClassification(certificateType, label), expected.includes(label))
    }
  }
  assert.equal(facts.classificationLabel('CE', 'II'), 'II')
  assert.equal(facts.classificationLabel('CE', 'Ⅱb'), 'Class IIb')
  assert.equal(facts.classificationLabel('FDA', 'Class IIa'), 'Class IIa')
})

for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
  for (const ownProduct of [true, false]) {
    test(`${certificateType}/${ownProduct}: prototype renders every confirmed creation field once without changing data`, async () => {
      const model = { ...facts.emptyFacts(), certificateType, ownProduct, remark: '原有备注', ceCertificates: [{ revision: '1', certificateNo: 'CE-01' }], ...(certificateType === 'FDA' ? { submissionType: 'TRADITIONAL_510K', customerHeld: true, customerTradeName: '客户用商品', certificateHolder: '持有人乙', approvalLetterStatus: 'REVOKED' } : {}) }
      const before = JSON.stringify(model)
      const sections = []
      for (const section of ['attributes', 'certificate', 'supplement']) sections.push(await render(model, section))
      const grouped = sections.flatMap(labels)
      // The bilingual inputs now live together in the parent, above the shared sections.
      const upload = fs.readFileSync('src/views/dcc/registration-certificate/upload/UploadDialog.vue', 'utf8')
      if (certificateType !== 'DOMESTIC') {
        const english = [...upload.matchAll(/<label for="creation-product-name-en">(?:<span[^>]*>\*<\/span>)?([^<]+)<\/label>/g)]
        assert.equal(english.length, 1)
        grouped.push(english[0][1])
      }
      const expected = facts.creationFieldsFor(certificateType).map(field => facts.factLabels[field])
      if (certificateType === 'FDA') {
        expected[expected.indexOf('证件持证主体')] = '510(k) / PMA Holder（持证主体）'
        expected[expected.indexOf('产品代码')] = 'FDA 产品代码'
        expected[expected.indexOf('商品名')] = '内部商品名'
        assert.ok(expected.includes('客户商品名') && expected.includes('撤销日期'))
        assert.ok(!grouped.includes('客户名称'))
      }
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
    DOMESTIC: ['注册证号', '批准日期', '首次获证日期', '生效日期', '有效期至', '注册证链接', '证件状态'],
    CE: ['公告机构代码', '批准日期', '有效期至', 'Initial Issue Date（首次获证日期，可选）', '注册证链接', '证件状态', '证书Rev.记录'],
    FDA: ['注册提交类型', 'K/P号', 'FDA 产品代码', '法规监管代码', '批准日期', '批准信函状态', '列名编号', '列名日期', '工厂登记状态', '注册证链接']
  }
  for (const certificateType of Object.keys(expected)) {
    const html = await render({ ...facts.emptyFacts(), certificateType }, 'certificate')
    assert.deepEqual(labels(html), expected[certificateType])
    if (certificateType === 'CE') assert.ok(!html.includes('注册证号'))
  }
})

test('CE Class III shows both required records and the three allowed notified body codes', async () => {
  const model = { ...facts.emptyFacts(), certificateType: 'CE', classification: 'Class III' }
  const html = await render(model, 'certificate')
  const body = html.match(/<select[^>]*id="creation-notifiedBodyCode"[^>]*>(.*?)<\/select>/s)
  assert.ok(body)
  assert.match(body[0], /aria-required="true"/)
  assert.deepEqual([...body[1].matchAll(/<option value="(\d+)"/g)].map(match => match[1]), ['0123', '2797', '2764'])
  assert.match(html, /EU QMS.*EU TD/s)
  assert.equal((html.match(/value="Rev.00"/g) ?? []).length, 2)
  assert.match(html, /添加 EU QMS 记录/)
  assert.match(html, /添加 EU TD 记录/)
  assert.doesNotMatch(html, /删除/)
})

test('CE creation and modification expose add for each certificate and protect its last row', async () => {
  for (const modifying of [false, true]) {
    const single = { certificateType: 'CE', classification: 'Class IIa',
      ceCertificates: [{ certificateType: null, revision: 'Rev.00', certificateNo: 'single' }] }
    const initial = await render(single, 'certificate', undefined, { modifying })
    assert.match(initial, /添加Rev\.记录/)
    assert.doesNotMatch(initial, /删除|添加 EU/)
    single.ceCertificates.push({ revision: 'Rev.01', certificateNo: 'second' })
    const additional = await render(single, 'certificate', undefined, { modifying })
    assert.equal((additional.match(/class="certificate-delete-revision"/g) ?? []).length, 2)
    const dual = { certificateType: 'CE', classification: 'Class III', ceCertificates: [
      { certificateType: 'EU_QMS', revision: 'Rev.00' }, { certificateType: 'EU_TD', revision: 'Rev.00' },
      { certificateType: 'EU_QMS', revision: 'Rev.01' }
    ] }
    const revisions = await render(dual, 'certificate', undefined, { modifying })
    assert.match(revisions, /删除第1条Rev\.记录/)
    assert.doesNotMatch(revisions, /删除第2条Rev\.记录/)
    assert.match(revisions, /删除第3条Rev\.记录/)
    const locked = await render(dual, 'certificate', undefined, { modifying, lockedFields: ['ceCertificates'] })
    assert.doesNotMatch(locked, /添加 EU|删除第/)
  }
})

test('creation and change share the layout and Chinese date picker', async () => {
 const base='src/views/dcc/registration-certificate/'
 for(const file of ['upload/UploadDialog.vue','change/ChangeDialog.vue']){
  const source=fs.readFileSync(base+file,'utf8')
  assert.match(source, /v-if="facts.certificateType !== 'DOMESTIC'"[^>]*><label for="[^"]+-product-name-en">(?:<span[^>]*>\*<\/span>)?产品英文名称/)
  assert.match(source, /v-model="facts.productNameEn"[^>]*maxlength="4096"/)
  assert.ok(source.indexOf('产品英文名称') < source.indexOf('产品名称备注'))
  assert.match(source, /请输入产品名称备注[^>]*maxlength="255"/)
  const frame=file.startsWith('upload/') ? source : fs.readFileSync(base+'change/ChangeFormFrame.vue','utf8')
  if (frame !== source) assert.match(source, /<ChangeFormFrame/)
  assert.match(frame,/class="certificate-creation-dialog"/);assert.match(frame,/creationForm.css/)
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

test('国内和 CE 只允许选择特殊状态，日期按上海自然日展示且不改写原记录', async (t) => {
  // 上海时间 12 月 2 日零点，UTC 仍为 12 月 1 日。
  t.mock.method(Date, 'now', () => Date.parse('2026-12-01T16:00:00Z'))
  for (const certificateType of ['DOMESTIC', 'CE']) {
    for (const [expiryDate, stored, shown] of [
      ['2026-12-01', 'VALID', 'EXPIRED'], ['2026-12-02', 'EXPIRED', 'VALID'],
      ['2026-12-03', undefined, 'VALID'], ['2026-12-01', 'REVOKED', 'REVOKED'],
      ...(certificateType === 'CE' ? [['2026-12-03', 'SUSPENDED', 'SUSPENDED']] : [])
    ]) {
      const model = { ...facts.emptyFacts(), certificateType, expiryDate, certificateStatus: stored }
      const selected = []
      let setStatus
      const html = await render(model, 'certificate', (value, update) => {
        selected.push(value)
        setStatus = update
      })
      const select = html.match(/<select[^>]*id="creation-certificateStatus"[^>]*>([\s\S]*?)<\/select>/)
      assert.ok(select, certificateType)
      const options = [...select[1].matchAll(/<option\b([^>]*)>([^<]*)<\/option>/g)].map(([, attrs]) => ({
        value: attrs.match(/value="([^"]+)"/)?.[1], disabled: /\bdisabled\b/.test(attrs)
      }))
      assert.deepEqual(options.filter(o => o.disabled).map(o => o.value), ['VALID', 'EXPIRED'])
      assert.deepEqual(options.filter(o => !o.disabled && o.value).map(o => o.value),
        certificateType === 'DOMESTIC' ? ['REVOKED'] : ['SUSPENDED', 'REVOKED'])
      assert.deepEqual(selected, [shown])
      assert.ok(options.some(o => o.value === shown))
      setStatus('VALID')
      setStatus('EXPIRED')
      assert.equal(model.certificateStatus, stored, '自动判断不能改写待提交数据')
      setStatus('REVOKED')
      assert.equal(model.certificateStatus, 'REVOKED')
      setStatus('SUSPENDED')
      assert.equal(model.certificateStatus, certificateType === 'CE' ? 'SUSPENDED' : 'REVOKED')
      setStatus(undefined)
      assert.equal(model.certificateStatus, undefined)
    }
  }
  const fda = await render({ ...facts.emptyFacts(), certificateType: 'FDA' }, 'certificate')
  assert.ok(!fda.includes('creation-certificateStatus'))
  assert.ok(fda.includes('creation-approvalLetterStatus'))
})

test('修改与变更共用页面，回填前隐藏字段并锁定提交，按类型显示原证信息', async () => {
 const base='src/views/dcc/registration-certificate/'
 const frame=fs.readFileSync(base+'change/ChangeFormFrame.vue','utf8')
 assert.match(frame, /<slot v-if="ready"/)
 for (const file of ['change/ChangeDialog.vue','modify/ModifyDialog.vue']) {
   const page=fs.readFileSync(base+file,'utf8')
   assert.match(page, /<ChangeFormFrame[^>]*:ready="!!detail && !loading"/)
   assert.match(page, /:disabled="saving\s*\|\|[^"]*loading[^"]*"/)
   for (const section of ['attributes','certificate','supplement'])
     assert.match(page, new RegExp('<CreationFactsFields[^>]*section="'+section+'"'))
 }
 const edit=(data, section='certificate')=>render(data,section,null,{approved:true,modifying:true})
 const domestic=await edit({certificateType:'DOMESTIC',classification:'第二类'})
 for(const key of ['certificateNo','approvalDate','firstObtainedDate','effectiveDate','expiryDate','registrationLink','certificateStatus'])
   assert.ok(domestic.includes('data-field="'+key+'"'),key)
 assert.match(domestic,/本版获批日期/)
 const filing=await edit({certificateType:'DOMESTIC',classification:'第一类'})
 assert.match(filing,/备案编号/)
 assert.doesNotMatch(filing,/expiryDate|本版获批日期|原证批准日期/)
 const ce=await edit({certificateType:'CE',classification:'Class III',notifiedBodyCode:'9999',
   ceCertificates:['EU_QMS','EU_TD'].map(certificateType=>({certificateType,revision:'Rev.00',certificateNo:certificateType}))})
 assert.match(ce,/9999（历史值）/)
 assert.match(ce,/EU QMS[\s\S]*EU TD/)
 assert.equal(ce.match(/value="Rev.00"/g).length,2)
 const fda={certificateType:'FDA',classification:'Class II',customerHeld:false,submissionType:'EXEMPT'}
 assert.doesNotMatch(await edit(fda),/kpNumber|approvalDate|approvalLetterStatus/)
 assert.doesNotMatch(await edit(fda,'attributes'),/customerName|certificateHolder/)
 assert.doesNotMatch(await edit({...fda,customerHeld:true},'attributes'),/customerName|certificateHolder|customerHeld|customerTradeName/)
 assert.match(await edit({...fda,submissionType:'PMA',customerHeld:true},'attributes'),/customerName[\s\S]*certificateHolder/)
 assert.match(await edit({...fda,submissionType:'SPECIAL_510K',customerHeld:true},'attributes'),/内部商品名[\s\S]*客户商品名[\s\S]*certificateHolder/)
 assert.match(await edit({...fda,submissionType:'PMA'}),/kpNumber[\s\S]*approvalLetterStatus/)
})

test('修改只读显示当前行的目录产品编码，切换无关联行不保留前值，不写入提交', () => {
 const base='src/views/dcc/registration-certificate/'
 const page=fs.readFileSync(base+'index/index.vue','utf8')
 const dialog=fs.readFileSync(base+'modify/ModifyDialog.vue','utf8')
 assert.match(page, /@closed="selectedRow = undefined"/)
 assert.match(page, /selectedRow.value = row[\s\S]*const row = selectedRow.value[\s\S]*versionId: String\(row.versionId\), catalogProductCode: row.catalogProductCode, action/)
 assert.match(page, /catalogProductCode: row\.catalogProductCode/);const handling=fs.readFileSync(base+'handling/HandlingPage.vue','utf8');assert.match(handling,/:catalog-product-code="route.query.catalogProductCode/)
 assert.match(dialog, /v-if="catalogProductCode"[^>]*>当前行产品编码 · {{ catalogProductCode }}/)
 assert.doesNotMatch(dialog.slice(dialog.indexOf('const submit =')), /catalogProductCode/)
})
