const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const {stripTypeScriptTypes}=require('node:module')
const source=fs.readFileSync('src/views/dcc/registration-certificate/modify/modifyMaterials.ts','utf8')
const js=stripTypeScriptTypes(source.replace(/^import .*$/gm,'').replace(/export /g,''))
const facts = require('../../src/views/dcc/registration-certificate/shared/facts.ts')
const api=new Function('facts','const {is510k,isFiling,filingFacts,isFdaExempt,clearInactiveFdaFields}=facts;'+js+';return {appendModifyMaterials,changePayload}')(facts)
const old={certificateType:'FDA',submissionType:'TRADITIONAL_510K',kpNumber:'K1'}
const file=()=>({name:'a.pdf',raw:new File(['pdf'],'a.pdf')})
test('同K号仅替换一个材料，不要求其他原件重传',()=>{const d=new FormData();assert.equal(api.appendModifyMaterials(d,old,old,{fdaSummaryFiles:[file()]}),true);assert.equal(d.get('fdaSummaryFiles').name,'a.pdf');assert.equal(d.get('file'),null)})
test('新K号强制三件且支持多个主件原字段',()=>{assert.throws(()=>api.appendModifyMaterials(new FormData(),old,{...old,kpNumber:'K2'},{file:[file()]}),/三|重新上传/);const d=new FormData();api.appendModifyMaterials(d,old,{...old,kpNumber:'K2'},{file:[file(),file()],fdaSummaryFiles:[file()],fdaIndicationsFiles:[file()]});assert.equal(d.getAll('additionalPrimaryFiles').length,1)})
test('不接受混合延续材料或丢失文件',()=>{assert.throws(()=>api.appendModifyMaterials(new FormData(),old,old,{renewalFile:[file()]}),/不支持材料/);assert.throws(()=>api.appendModifyMaterials(new FormData(),old,old,{file:[{name:'lost'}]}),/内容丢失/)})
test('PMA不能沿用Summary和Labeling，第一类不接收附件',()=>{const p={certificateType:'FDA',submissionType:'PMA'};assert.throws(()=>api.appendModifyMaterials(new FormData(),p,p,{file:[file()]}),/PMA/);assert.throws(()=>api.appendModifyMaterials(new FormData(),{},{certificateType:'DOMESTIC',classification:'第一类'},{file:[file()]}),/备案凭证/)})
test('变更不能静默丢弃不支持快照字段',()=>{assert.throws(()=>api.changePayload(old,old,false,{unknown:'x'},{rowVersion:1},{},''),/不支持字段/);assert.equal(api.appendModifyMaterials(new FormData(),old,old,{}),false)})

test('更换材料时不提交或清空冻结的目录和产品信息', () => {
  const stored = { ...old, projectCodeIds: [42], catalogDetailIds: [71, 72],
    projectProduct: { projectCodeId: 11 }, projectProducts: [{ projectCodeId: 11 }] }
  const data = api.changePayload(stored, stored, false, {}, { rowVersion: 3 }, { fdaSummaryFiles: [file()] }, '')
  const facts = JSON.parse(data.get('structuredValues[CERTIFICATE_INFORMATION]'))
  for (const key of ['catalogDetailIds','projectProduct','projectProducts']) assert.ok(!(key in facts))
  assert.deepEqual(facts.projectCodeIds, [42])
  assert.deepEqual(stored.catalogDetailIds, [71, 72])
  assert.equal(data.get('expectedRowVersion'), '3')
})

test('直接修改仅替换选中的证件材料，不把国内主件当成变更批件或延续提交', () => {
  const view = fs.readFileSync('src/views/dcc/registration-certificate/modify/ModifyMaterials.vue','utf8')
  assert.match(view, /key:'file',label:'注册证主件'/)
  assert.match(view, /REGISTRATION_CERTIFICATE: 'file'/)
  assert.match(view, /CE_PRODUCT_LIST_PROOF: 'ceProductListProofFiles'/)
  assert.match(view, /fileKeys\[f.fileKind\] === slot.key/)
  assert.doesNotMatch(view, /新增变更批件|renewalFile|CHANGE_APPROVAL: 'file'/)
})

test('豁免确认可无附件，选传仅允许列名截图',()=>{
 const exempt={certificateType:'FDA',submissionType:'EXEMPT'}
 const target=new FormData()
 assert.equal(api.appendModifyMaterials(target,old,exempt,{}),false)
 assert.equal(api.appendModifyMaterials(target,old,exempt,{fdaListingFiles:[file()]}),true)
 assert.equal(target.getAll('fdaListingFiles').length,1)
 assert.equal(target.has('file'),false)
 assert.throws(()=>api.appendModifyMaterials(target,old,exempt,{fdaSummaryFiles:[file()]}),/不支持材料/)
})
