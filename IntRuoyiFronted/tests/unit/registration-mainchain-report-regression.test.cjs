const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const ts=require('typescript')
const vue=require('vue')
const {parse,compileScript,compileTemplate}=require('vue/compiler-sfc')
const transpile=source=>ts.transpileModule(source,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
const factsModule={};new Function('exports',transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/facts.ts','utf8')))(factsModule)
function loadDisplayModule(path){const out={};new Function('exports','require',transpile(fs.readFileSync(path,'utf8')))(out,id=>loadDisplayModule(id==='@/utils/businessTime'?'src/utils/businessTime.ts':'src/views/dcc/registration-certificate/shared/dateTimeDisplay.ts'));return out}
const pathModule=require('node:path')
const loadTs=file=>{const exports={};new Function('exports','require',transpile(fs.readFileSync(file,'utf8')))(exports,id=>loadTs(id.startsWith('@/')?'src/'+id.slice(2)+'.ts':pathModule.join(pathModule.dirname(file),id+'.ts')));return exports}
const drain=async()=>{for(let i=0;i<30;i++)await Promise.resolve();await vue.nextTick()}
function mount(path,props,api={}){
 const source=fs.readFileSync('src/views/dcc/registration-certificate/'+path,'utf8')
 const script=compileScript(parse(source).descriptor,{id:path})
 const template=compileTemplate({id:path,source:parse(source).descriptor.template.content,compilerOptions:{bindingMetadata:script.bindings}});assert.deepEqual(template.errors,[])
 const exports={},messages=[]
 new Function('exports','require','useMessage',transpile(script.content))(exports,id=>{
  if(id==='vue')return vue
  if(id==='@/api/dcc/registrationCertificate')return {getUploadEntrustedEnterprises:async()=>[],...api}
  if(id==='@/api/common/filePreview')return {buildDccRegistrationCertificatePreviewSource:businessFileId=>({type:'DCC_REGISTRATION_CERTIFICATE',businessFileId})}
  if(id==='@/utils')return {generateUUID:()=> 'test-key'}
  if(id.endsWith('/applicationDisplay'))return loadDisplayModule('src/views/dcc/registration-certificate/shared/applicationDisplay.ts')
  if(id.endsWith('/state')){const state={};new Function('exports',transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/state.ts','utf8')))(state);return state}
  if(id.endsWith('/facts'))return factsModule
  if(id.startsWith('../shared/')&&!id.endsWith('.vue'))return loadTs('src/views/dcc/registration-certificate/shared/'+id.split('/').pop()+'.ts')
  if(id.endsWith('.vue'))return {default:{}}
  throw Error('unexpected import '+id)
 },()=>({success:value=>messages.push(['success',value]),error:value=>messages.push(['error',value])}))
 exports.default.render=()=>vue.h('section')
 const renderer=vue.createRenderer({createElement:()=>({children:[]}),createComment:()=>({children:[]}),createText:()=>({children:[]}),insert:(c,p)=>p.children.push(c),remove(){},setText(){},setElementText(){},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const reactive=vue.reactive(props),app=renderer.createApp({render:()=>vue.h(exports.default,reactive)}),host=app.mount({children:[]})
 return {props:reactive,state:host.$.subTree.component.setupState,app,messages}
}
const domestic=()=>({certificateType:'DOMESTIC',ownProduct:false,certificateStatus:'VALID',classification:'II',certificateNo:'原证号',firstObtainedDate:'2024-01-01',effectiveDate:'2024-01-02',expiryDate:'2030-01-01',ceCertificates:[]})
const uploadApi=extra=>({getUploadOwnerCompanies:async()=>[{id:10,name:'公司'}],getUploadProjectCodes:async()=>[],getUploadEntrustedEnterprises:async()=>[],...extra})
async function fillUpload(s,facts){s.facts=facts;await drain();s.companyId=10;s.productName='测试产品';s.entrustedProduction=false;s.selfProduction=true}
const raw=name=>({name,raw:new Blob([name],{type:'application/pdf'})})

// Exercises the real upload component; transport is isolated, no business API is called.
for (const certificateType of ['DOMESTIC', 'CE']) {
 test(`${certificateType}: explicit approval date survives actual upload submission`, async () => {
  const calls = []
  const c = mount('upload/UploadDialog.vue', {modelValue:false}, uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try {
   c.props.modelValue=true; await drain()
   c.state.facts.certificateType=certificateType; await drain()
   await fillUpload(c.state, {certificateType, ownProduct:false, classification:'II', certificateStatus:'VALID', approvalDate:'2026-11-28', expiryDate:'2027-11-28', ...(certificateType==='DOMESTIC'?{certificateNo:'REPORT-CN', projectCode:'REPORT-PROJECT', firstObtainedDate:'2026-11-28', effectiveDate:'2026-11-28'}:{ceCertificates:[]})})
   c.state.files=[raw('certificate.pdf')]
   await c.state.submit()
   assert.equal(c.state.error,''); assert.equal(calls.length,1)
   const submitted=JSON.parse(calls[0].get('factsJson'))
   assert.equal(submitted.approvalDate,'2026-11-28')
   assert.equal(calls[0].get('companyId'),'10')
   assert.equal(submitted.effectiveDate,certificateType==='DOMESTIC'?'2026-11-28':undefined)
   delete c.state.facts.approvalDate
   await c.state.submit()
   assert.match(c.state.error,/请填写批准日期/); assert.equal(calls.length,1)
   c.state.facts.approvalDate='2027-11-28'
   await c.state.submit()
   assert.match(c.state.error,certificateType==='CE'?/批准日期必须早于有效期至/:/批准日期不能晚于生效日期/)
   assert.equal(calls.length,1)
  } finally {c.app.unmount()}
 })
}

test('company candidates are loaded independently of a product holder association',async()=>{
 const keywords=[]
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadOwnerCompanies:async query=>{keywords.push(query.keyword);return [{id:'1234567890123456789',name:'本轮持证公司'}]}}))
 try {
  c.props.modelValue=true;await drain()
  assert.equal(c.state.companies[0].name,'本轮持证公司')
  await c.state.searchOwnerCompanies('本轮')
  assert.deepEqual(keywords,['','本轮']); assert.equal(c.state.companyLoading,false)
  assert.equal(c.state.facts.projectProducts?.length||0,0)
 }finally{c.app.unmount()}
})

test('company loading failure remains visible and does not fabricate candidates',async()=>{
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadOwnerCompanies:async()=>{throw new Error('公司候选不可用')}}))
 try{c.props.modelValue=true;await drain();assert.match(c.state.error,/公司候选不可用/);assert.equal(c.state.companyLoading,false);assert.deepEqual(c.state.companies,[])}finally{c.app.unmount()}
})
