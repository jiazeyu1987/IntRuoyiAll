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
const loadTs=file=>{const exports={};new Function('exports','require',transpile(fs.readFileSync(file,'utf8')))(exports,id=>id==='vue'?vue:loadTs(id.startsWith('@/')?'src/'+id.slice(2)+'.ts':pathModule.join(pathModule.dirname(file),id+'.ts')));return exports}
const drain=async()=>{for(let i=0;i<30;i++)await Promise.resolve();await vue.nextTick()}
function mount(path,props,api={},permissions=[],roles=[]){
 const source=fs.readFileSync('src/views/dcc/registration-certificate/'+path,'utf8')
 const script=compileScript(parse(source).descriptor,{id:path})
 const template=compileTemplate({id:path,source:parse(source).descriptor.template.content,compilerOptions:{bindingMetadata:script.bindings}});assert.deepEqual(template.errors,[])
 const exports={},messages=[]
 new Function('exports','require','useMessage','document',transpile(script.content))(exports,id=>{
  if (id === '../shared/interruptedSubmission') return require('./registration-form-session.cjs')
  if(id==='vue')return vue
  if(id==='element-plus')return {ElDialog:{}}
  if(id==='@/config/axios')return {default:{post:async options=>{assert.equal(options.headersType,'multipart/form-data');const input=JSON.parse(options.data.get('input')); if(api.directSave)return api.directSave(options);await api.submitCertificateAttributes?.(Number(options.url.match(/modifications\/(\d+)/)[1]),input);return {}}}}
  if(id==='@/store/modules/user')return {useUserStore:()=>({getRoles:roles})}
  if(id==='element-plus/es/locale/lang/zh-cn')return require('element-plus/lib/locale/lang/zh-cn')
  if(id==='@/api/dcc/registrationCertificate')return {getUploadEntrustedEnterprises:async()=>[],...api}
  if(id==='../shared/approvedMaterials')return {getApprovedMaterials:async(id,version,snapshot)=> (await api.getApprovedMaterials(id,version,snapshot)).files}
  if(id==='@/api/dcc/registrationCertificate/archive')return {getRegistrationArchive:api.getRegistrationArchive}
  if(id==='@/api/common/filePreview')return {buildDccRegistrationCertificatePreviewSource:businessFileId=>({type:'DCC_REGISTRATION_CERTIFICATE',businessFileId})}
  if(id==='@/utils')return {generateUUID:()=> 'test-key'}
  if(id==='@/utils/permission')return {checkRole:requested=>requested.some(role=>roles.includes(role)),checkPermi:requested=>requested.some(permission=>permissions.includes(permission))}
  if(id==='../approval/fields')return loadTs('src/views/dcc/registration-certificate/approval/fields.ts')
  if(id.endsWith('/applicationDisplay'))return loadDisplayModule('src/views/dcc/registration-certificate/shared/applicationDisplay.ts')
  if(id.endsWith('/state')){const state={};new Function('exports',transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/state.ts','utf8')))(state);return state}
  if(id.endsWith('/facts'))return factsModule
  if(id==='../shared/interruptedSubmission')return require('../helpers/registration-interrupted-submission.cjs')(transpile)
  if(id.startsWith('../shared/')&&!id.endsWith('.vue'))return loadTs('src/views/dcc/registration-certificate/shared/'+id.split('/').pop()+'.ts')
  if(id==='@/utils/uuid')return loadTs('src/utils/uuid.ts')
  if(id==='./draftMaterials')return loadTs('src/views/dcc/registration-certificate/upload/draftMaterials.ts')
  if(id==='./modifyMaterials')return loadTs('src/views/dcc/registration-certificate/modify/modifyMaterials.ts')
  if(id==='./renewalPayload'){
   const out={}
   new Function('exports','require',transpile(fs.readFileSync('src/views/dcc/registration-certificate/modify/renewalPayload.ts','utf8')))(out,name=>name.endsWith('/facts')?factsModule:api)
   return out
  }
  if(id==='./fdaChange'||id==='../change/fdaChange')return loadTs('src/views/dcc/registration-certificate/change/fdaChange.ts')
  if(id.endsWith('.vue'))return {default:{}}
  throw Error('unexpected import '+id)
 },()=>({success:value=>messages.push(['success',value]),error:value=>messages.push(['error',value])}),{getElementById:()=>null})
 exports.default.render=()=>vue.h('section')
 const renderer=vue.createRenderer({createElement:()=>({children:[]}),createComment:()=>({children:[]}),createText:()=>({children:[]}),insert:(c,p)=>p.children.push(c),remove(){},setText(){},setElementText(){},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const reactive=vue.reactive(props),app=renderer.createApp({render:()=>vue.h(exports.default,reactive)}),host=app.mount({children:[]})
 const state=host.$.subTree.component.setupState
 if(path==='upload/UploadDialog.vue')vue.watch(()=>state.hydrating,loading=>{if(!loading){state.domesticTechnicalFiles=[raw('technical.pdf')];state.domesticInstructionFiles=[raw('instructions.pdf')]}},{flush:'post'})
 return {props:reactive,state,app,messages}
}
const domestic=()=>({certificateType:'DOMESTIC',ownProduct:false,certificateStatus:'VALID',classification:'第二类',certificateNo:'原证号',approvalDate:'2024-01-01',projectCode:'CUSTOMER-PRJ-01',firstObtainedDate:'2024-01-01',effectiveDate:'2024-01-02',expiryDate:'2030-01-01',ceCertificates:[]})
test('domestic files stay optional after changing company',async()=>{
 const owner={id:22,name:'上海瑛泰医疗器械股份有限公司'}
 const other={id:10,name:'上海瑛泰医疗器械股份有限公司分公司'}
 const calls=[]
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({
  getUploadOwnerCompanies:async({keyword})=>keyword?[other]:[other,owner],
  submitRegistrationCertificateUpload:async data=>calls.push(data)
 }))
 try{
  c.props.modelValue=true
  await drain()
  const s=c.state
  await fillUpload(s,{...domestic(),ownProduct:false})
  s.domesticTechnicalFiles=[]
  s.domesticInstructionFiles=[]
  const total=s.completion.total
  s.companyId='22'
  await s.searchOwnerCompanies('分公司')
  assert.equal(s.missingMaterial,'')
  assert.equal(s.completion.total,total)
  await s.submit()
  assert.equal(calls.length,1,s.error)
  assert.equal(calls[0].has('file'),false)
 }finally{c.app.unmount()}
})
const uploadApi=extra=>({getUploadOwnerCompanies:async()=>[{id:10,name:'公司'}],getUploadProjectCodes:async()=>[{id:11,projectCode:'P-11'},{id:12,projectCode:'P-12'}],getUploadEntrustedEnterprises:async()=>[],...extra})
async function fillUpload(s,facts){s.facts=facts.ownProduct ? {productCompanyId:10,productCompanyName:'公司',...facts} : facts;await drain();s.companyId=10;await drain();if(!s.projectCodeIds.length)s.projectCodeIds=[11];s.productName='测试产品';s.entrustedProduction=false;s.selfProduction=true;await drain()}
const managerPermissions=['dcc:registration-certificate:access-request:approve','dcc:registration-certificate:upload:create','dcc:registration-certificate:query-current']
const raw=name=>({name,raw:new Blob([name],{type:'application/pdf'})})

test('prototype required progress follows real domestic production and FDA material requirements',async()=>{
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi())
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,domestic());c.state.files=[raw('certificate.pdf')]
  assert.equal(c.state.completion.completed,c.state.completion.total)
  c.state.entrustedProduction=undefined
  c.state.selfProduction=undefined
  assert.equal(c.state.completion.completed,c.state.completion.total-2,'both production choices must be answered')
  c.state.selfProduction=false
  assert.equal(c.state.completion.completed,c.state.completion.total-1,'an explicit no is an answer')
  c.state.entrustedProduction=false
  assert.equal(c.state.completion.completed,c.state.completion.total,'both explicit answers are valid')
  c.state.entrustedProduction=true
  assert.equal(c.state.completion.completed,c.state.completion.total-1,'entrusted enterprise must be chosen')
  c.state.entrustedEnterpriseIds=[9]
  assert.equal(c.state.completion.completed,c.state.completion.total)
  c.state.facts.certificateType='FDA';await drain()
   await fillUpload(c.state,{certificateType:'FDA',ownProduct:false,classification:'Class II',tradeName:'无',submissionType:'EXEMPT',customerHeld:false,factoryRegistrationStatus:'ACTIVE',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01'})
  assert.equal(c.state.completion.completed,c.state.completion.total-2)
  assert.deepEqual(c.state.completion.missing,['产品英文名称','FDA 产品代码'])
  c.state.facts.productNameEn='FDA name'
  c.state.facts.productCode='DYB'
  c.state.productName=''
  assert.equal(c.state.completion.completed,c.state.completion.total,'exempt has no required materials')
  assert.equal(c.state.readyForApproval,true)
  Object.assign(c.state.facts,{submissionType:'PMA',kpNumber:'P123',approvalLetterStatus:'VALID',customerHeld:false})
  await drain()
  c.state.files=[raw('letter.pdf')]
  assert.equal(c.state.completion.completed,c.state.completion.total-2,'PMA requires Summary and Labeling')
  c.state.fdaSummaryFiles=[raw('summary.pdf')]
  assert.equal(c.state.completion.completed,c.state.completion.total-1)
  c.state.fdaLabelingFiles=[raw('labeling.pdf')]
  assert.equal(c.state.completion.completed,c.state.completion.total,'false is a completed customer-held answer')
 }finally{c.app.unmount()}
})

test('FDA approval snapshots show both customer fields only for customer-held certificates',()=>{
 const {approvalFactFields}=loadTs('src/views/dcc/registration-certificate/approval/fields.ts')
 for(const operation of ['UPLOAD_CERTIFICATE','CHANGE_CERTIFICATE','MODIFY_CERTIFICATE_ATTRIBUTES']){
  for(const customerHeld of [true,false,undefined]){
   const fields=approvalFactFields({certificateType:'FDA',submissionType:'PMA',customerHeld},operation)
   for(const key of ['certificateHolder','customerName'])
    assert.equal(fields.filter(field=>field===key).length,customerHeld===true?1:0,operation+' '+key)
  }
 }
 assert.ok(approvalFactFields({certificateType:'CE'},'MODIFY_CERTIFICATE_ATTRIBUTES').includes('certificateHolder'))
})

test('CE modification preserves the original pairs, checks each Rev and sends only the selected arrays',async()=>{
 const facts={certificateType:'CE',classification:'Class I',ownProduct:false,projectCode:'CE-1',projectCodeIds:[11],
  approvalDate:'2024-01-01',expiryDate:'2030-01-01',modelSpecifications:['A'],
  ceCertificates:[{revision:'01',certificateNo:'C1',issueDate:'2024-01-01'},{revision:'02',certificateNo:'C2',issueDate:'2024-02-01'}]}
 const calls=[]
 const c=mount('modify/ModifyDialog.vue',{modelValue:false,certificateId:5},{
  getRegistrationCertificateDetail:async()=>({certificateId:5,ownerCompanyId:10,status:'CURRENT',rowVersion:3,factsJson:JSON.stringify(facts)}),
  getApprovedMaterials:async()=>({files:[]}),getAttributeCompanies:async()=>[],getAttributeProjects:async()=>[{id:11,projectCode:"P-11"}],
  submitCertificateAttributes:async(id,body)=>calls.push({id,body})},['dcc:registration-certificate:change:submit'],['tenant_admin'])
 try{
  c.props.modelValue=true;await drain()
  const s=c.state
  assert.equal(s.error,'')
  assert.ok(s.selectedFactFields.includes('ceCertificates') && s.selectedFactFields.includes('modelSpecifications'))
  s.factsChanges.ceCertificates[1].certificateNo='C2A'
  s.factsChanges.ceCertificates[1].revision='   '
  s.factsChanges.modelSpecifications.push(' A ')
  assert.deepEqual(s.beforeFacts.ceCertificates,facts.ceCertificates)
  assert.deepEqual(s.beforeFacts.modelSpecifications,['A'])
  await s.submit();assert.match(s.error,/修改原因/)
  s.reason='复核证书及型号';await drain()
  await s.submit();assert.match(s.error,/Rev/);assert.equal(calls.length,0)
  s.factsChanges.ceCertificates[1].revision='02'
  await s.submit();assert.match(s.error,/型号规格/)
  s.factsChanges.modelSpecifications[1]=' B '
  await s.submit();assert.equal(s.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].id,5)
  assert.deepEqual(calls[0].body.factsChanges,{ceCertificates:[facts.ceCertificates[0],{...facts.ceCertificates[1],certificateNo:'C2A'}],modelSpecifications:['A','B']})
 }finally{c.app.unmount()}
})

test('domestic upload identifies date conflicts, retains input, and submits after correction',async()=>{
 const cases=[
  [{firstObtainedDate:'2024-01-03'},'首次获证日期不能晚于生效日期'],
  [{expiryDate:'2024-01-02'},'生效日期必须早于有效期至'],
  [{expiryDate:'2024-01-01'},'生效日期必须早于有效期至']
 ]
 for(const [dates,message] of cases){
  const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try{
   c.props.modelValue=true;await drain();const facts={...domestic(),...dates};await fillUpload(c.state,facts);c.state.files=[raw('certificate.pdf')]
   await c.state.submit();assert.equal(c.state.error,message);assert.equal(calls.length,0);assert.deepEqual(c.state.facts,facts);assert.equal(c.state.files.length,1)
   assert.equal(c.state.completionHint,'请核对日期')
   c.state.productName='名称已改，日期仍冲突';await drain()
   assert.equal(c.state.error,message);assert.equal(c.state.readyForApproval,false)
   Object.assign(c.state.facts,domestic());await drain()
   assert.equal(c.state.error,'');assert.equal(c.state.completionHint,'可提交审批')
   await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  }finally{c.app.unmount()}
 }
 assert.doesNotThrow(()=>factsModule.validateCreationFacts(domestic()))
})

test('domestic upload preserves required approval date for own and other products', async()=>{
 for(const ownProduct of [true,false]){
  const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectProduct:async id=>({projectCodeId:id,productCatalogId:88,productCode:'P88',productName:'产品',bindings:[]}),submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try{
   c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),ownProduct});
   if(ownProduct){c.state.projectCodeIds=[11];await drain()}
   c.state.files=[raw('certificate.pdf')];await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
   assert.equal(JSON.parse(calls[0].get('factsJson')).approvalDate,'2024-01-01')
  }finally{c.app.unmount()}
 }
})

test('upload notifies its parent only after closing, and cancellation never navigates',async()=>{
 let saved=0
 const c=mount('upload/UploadDialog.vue',{modelValue:false,onSaved:()=>saved++},uploadApi({submitRegistrationCertificateUpload:async()=>{}}))
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,domestic());c.state.files=[raw('certificate.pdf')]
  await c.state.submit();assert.equal(saved,0)
  c.state.handleClosed();assert.equal(saved,1)
  c.state.handleClosed();assert.equal(saved,1)
 }finally{c.app.unmount()}
 const cancelled=mount('upload/UploadDialog.vue',{modelValue:false,onSaved:()=>saved++},uploadApi({}))
 try{cancelled.state.handleClosed();assert.equal(saved,1)}finally{cancelled.app.unmount()}
})
test('real upload rejects PMA missing either required file and accepts its two distinct file kinds',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try{c.props.modelValue=true;await drain();c.state.facts.certificateType='FDA';await drain();await fillUpload(c.state,{certificateType:'FDA',ownProduct:false,classification:'Class II',tradeName:'无',submissionType:'PMA',kpNumber:'P123',approvalLetterStatus:'VALID',customerHeld:false,factoryRegistrationStatus:'ACTIVE',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01',ceCertificates:[]});await drain();c.state.companyId=10;c.state.productName='测试产品';c.state.entrustedProduction=false;c.state.selfProduction=true
  await c.state.submit();assert.match(c.state.error,/批准信函/);assert.equal(calls.length,0)
   c.state.files=[raw('letter.pdf')];await c.state.submit();assert.match(c.state.error,/Summary/);assert.equal(calls.length,0)
   c.state.fdaSummaryFiles=[raw('summary.pdf')];await c.state.submit();assert.match(c.state.error,/Labeling/);assert.equal(calls.length,0)
  c.state.projectSelection=['none']
   c.state.fdaLabelingFiles=[raw('labeling.pdf')];await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].has('projectCodeId'),false)
  assert.deepEqual(JSON.parse(calls[0].get('factsJson')).projectCodeIds,[])
   assert.equal(calls[0].getAll('file').length,1);assert.equal(calls[0].getAll('fdaSummaryFiles').length,1);assert.equal(calls[0].getAll('fdaLabelingFiles').length,1);assert.equal(calls[0].get('entrustedProduction'),'false')
 }finally{c.app.unmount()}
})
test('new CE upload requires a certificate number and preserves the optional issue date',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{c.props.modelValue=true;await drain();c.state.facts.certificateType='CE';await drain();await fillUpload(c.state,{certificateType:'CE',ownProduct:false,certificateStatus:'SUSPENDED',classification:'Class IIa',approvalDate:'2026-01-01',expiryDate:'2030-01-01',productNameEn:'CE Device',notifiedBodyCode:'0123',ceCertificates:[{revision:'Rev.00',certificateNo:'',issueDate:''}]});c.state.files=[raw('ce.pdf')]
  await c.state.submit();assert.match(c.state.error,/证书编号/);assert.equal(calls.length,0)
  c.state.projectSelection=['none']
  c.state.facts.ceCertificates[0].certificateNo='CE-1'
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].has('projectCodeId'),false)
  assert.deepEqual(JSON.parse(calls[0].get('factsJson')).projectCodeIds,[])
  assert.deepEqual(JSON.parse(calls[0].get('factsJson')).ceCertificates,c.state.facts.ceCertificates)
  assert.equal(JSON.parse(calls[0].get('factsJson')).approvalDate,'2026-01-01')
 }finally{c.app.unmount()}
})
test('rejected upload prefill retains actual facts, company, production choices and selected original files',async()=>{
 const calls=[],facts=domestic(),c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:'42'},uploadApi({getMyRegistrationCertificateUpload:async()=>({request:{status:'REJECTED',detailJson:JSON.stringify({factsJson:JSON.stringify(facts),ownerCompanyName:'原公司',draft:{productName:'原产品',ownerCompanyId:20,projectCodeId:null,entrustedProduction:false,selfProduction:true,entrustedEnterpriseIds:[]}})},files:[{id:1,fileKind:'REGISTRATION_CERTIFICATE',originalName:'原证.pdf'},{id:2,fileKind:'CERTIFICATE_ATTACHMENT',originalName:'原附件.pdf'}]}),submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{c.props.modelValue=true;await drain();assert.deepEqual(c.state.facts,facts);assert.equal(c.state.productName,'原产品');assert.equal(c.state.companyId,20);assert.equal(c.state.selfProduction,true);assert.equal(c.state.retainedFiles.length,2)
  assert.deepEqual(c.state.projectCodeIds,[])
  c.state.projectSelection=['none']
  c.state.retainedFiles[1].retained=false;await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls[0].get('sourceRequestId'),'42');assert.deepEqual(calls[0].getAll('retainedFileIds'),['1']);assert.equal(calls[0].get('file'),null)
 }finally{c.app.unmount()}
})
test('new upload refuses removed certificate fields before calling the submission API',async()=>{
 for(const type of ['DOMESTIC','CE','FDA']){
  const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try{
   c.props.modelValue=true;await drain()
    const facts=type==='DOMESTIC'?domestic():type==='CE'?{certificateType:type,ownProduct:false,classification:'Class IIa',productNameEn:'CE Device',notifiedBodyCode:'0123',ceCertificates:[{revision:'Rev.00',certificateNo:'CE-1'}],certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01'}:{certificateType:type,ownProduct:false,classification:'Class II',tradeName:'无',submissionType:'PMA',kpNumber:'P00001',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01',customerHeld:false,approvalLetterStatus:'VALID',factoryRegistrationStatus:'ACTIVE'}
    c.state.facts.certificateType=type;await drain();await fillUpload(c.state,facts);c.state.files=[raw('certificate.pdf')];c.state.fdaSummaryFiles=[raw('summary.pdf')];c.state.fdaLabelingFiles=[raw('labeling.pdf')]
   for(const field of ['changeDescription',...(type==='CE'?['modelSpecifications']:[])]){
    c.state.facts[field]=field==='modelSpecifications'?['A']:field.endsWith('Date')?'2025-01-01':'内容'
    await c.state.submit();assert.match(c.state.error,/新建.*不支持/);assert.equal(calls.length,0);delete c.state.facts[field]
   }
   await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
   const submitted=JSON.parse(calls[0].get('factsJson'));assert.equal(submitted.changeDescription,undefined)
   assert.equal(submitted.classification, facts.classification)
   assert.equal(calls[0].get('classification'), facts.classification)
   if(type==='DOMESTIC')assert.equal(submitted.approvalDate,'2024-01-01')
   if(type==='CE')assert.equal(submitted.approvalDate,'2026-01-01')
   if(type==='CE'){assert.equal(submitted.firstObtainedDate,undefined);assert.equal(submitted.modelSpecifications,undefined);assert.equal(calls[0].get('firstObtainedDate'),null)}
  }finally{c.app.unmount()}
 }
})
const approvedFdaArchive = facts => ({
 version:{ id:200, status:'CURRENT', versionType:'INITIAL_CERTIFICATE' }, snapshotId:50,
 snapshots:[{id:50,versionId:200,revisionNo:1,factsJson:JSON.stringify(facts)}],
 applications:[],modifications:[],changes:[],domesticDecisions:[],fdaSelections:[],
 files:(facts.submissionType==='EXEMPT'?['FDA_LISTING_SCREENSHOT']:['REGISTRATION_CERTIFICATE','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING']).map(
   (fileKind,index)=>({fileKind,id:index+1,originalName:fileKind+'.pdf',ownerType:'VERSION',ownerId:200,fileStatus:'BOUND'}))
})
const current=()=>({certificateId:100,versionId:200,snapshotId:50,rowVersion:8,factsJson:JSON.stringify(domestic()),productName:'目前正式产品',modelSpecification:'型号',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'})
test('all certificate types submit actual field changes and optional notes without a change selector',async()=>{
 const source=fs.readFileSync('src/views/dcc/registration-certificate/change/ChangeDialog.vue','utf8')
 const template=parse(source).descriptor.template.content
 assert.doesNotMatch(template,/请选择变更内容|v-model="selected"/)
 assert.match(template,/<textarea v-model="values\[field.key\]"/)
 assert.match(template,/<label>其他变更说明<\/label><textarea v-model="other"/)
 for(const type of ['DOMESTIC','CE','FDA']){
   const original=type==='DOMESTIC'?domestic():type==='CE'?{certificateType:type,ownProduct:false,classification:'IIa',certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01',notifiedBodyCode:'0123'}:{certificateType:type,ownProduct:false,classification:'Class II',productNameEn:'FDA Example',productCode:'FDA',tradeName:'无',submissionType:'EXEMPT',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01',customerHeld:false,factoryRegistrationStatus:'ACTIVE',changeDescription:'本次变更说明'}
  const calls=[],c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({...current(),snapshotId:50,factsJson:JSON.stringify(original)}),getRegistrationArchive:async()=>approvedFdaArchive(original),getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>calls.push(data)})
  try{
   c.props.modelValue=true;await drain();c.state.files=[raw('change.pdf')];c.state.approvalDate='2026-11-01'
   c.state.files=[raw('change.pdf')];c.state.other='  ';await c.state.submit();assert.match(c.state.error,/请至少修改一项内容/);assert.equal(calls.length,0)
   c.state.files=[raw('change.pdf')];c.state.values.PRODUCT_NAME='修改后的产品';await c.state.submit();assert.equal(c.state.error,'');assert.deepEqual(calls[0].getAll('changeTypes'),['PRODUCT_NAME']);assert.equal(calls[0].get('structuredValues[PRODUCT_NAME]'),'修改后的产品');assert.equal(calls[0].get('otherDescription'),null)
   c.state.files=[raw('change.pdf')];c.state.values.PRODUCT_NAME=current().productName;c.state.other='  其他变更事实  ';await c.state.submit();assert.equal(c.state.error,'');assert.deepEqual(calls[1].getAll('changeTypes'),['CERTIFICATE_INFORMATION','OTHER_CONTENT']);assert.equal(JSON.parse(calls[1].get('structuredValues[CERTIFICATE_INFORMATION]')).otherContentDescription,'其他变更事实');assert.equal(calls[1].get('otherDescription'),'其他变更事实')
   if(type==='CE'){
    for (const invalid of [' ', '0456']) {
      c.state.facts.notifiedBodyCode=invalid;await c.state.submit();assert.match(c.state.error,/请选择公告机构代码/);assert.equal(calls.length,2)
    }
    c.state.facts.notifiedBodyCode='2797';await c.state.submit();assert.equal(c.state.error,'');assert.equal(JSON.parse(calls[2].get('structuredValues[CERTIFICATE_INFORMATION]')).notifiedBodyCode,'2797')
   }
  }finally{c.app.unmount()}
 }
})

test('changing only classification preselects legacy values and sends the new label in the existing facts',async()=>{
 for(const [type, legacy, selected, next] of [['DOMESTIC','Ⅱ类','第二类','第三类'],['CE','Is','Class Is','Class Ir'],['FDA','II','Class II','Class I']]){
  const initial=type==='DOMESTIC'?domestic():type==='CE'?{approvalDate:'2026-01-01',expiryDate:'2030-01-01'}:
    {productNameEn:'FDA Example',productCode:'FDA',tradeName:'无',submissionType:'EXEMPT',customerHeld:false,factoryRegistrationStatus:'ACTIVE',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01'}
  const factsJson=JSON.stringify({...initial,certificateType:type,ownProduct:false,classification:legacy})
  const calls=[], c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{
    getRegistrationCertificateDetail:async()=>({...current(),snapshotId:50,factsJson}),
    getRegistrationArchive:async()=>approvedFdaArchive(JSON.parse(factsJson)),
    getApprovedMaterials:async()=>({files:[{fileKind:'FDA_PRODUCT_DESCRIPTION_SUMMARY'},{fileKind:'FDA_PRODUCT_DESCRIPTION_LABELING'}]}),
    submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try{
   c.props.modelValue=true;await drain()
   assert.equal(c.state.facts.classification,selected)
   c.state.files=[raw('change.pdf')];c.state.approvalDate='2026-11-01'
   c.state.facts.classification=next
   await c.state.submit()
   assert.equal(c.state.error,'')
   assert.deepEqual(calls[0].getAll('changeTypes'),['CERTIFICATE_INFORMATION'])
   assert.equal(JSON.parse(calls[0].get('structuredValues[CERTIFICATE_INFORMATION]')).classification,next)
  }finally{c.app.unmount()}
 }
})

test('rejected CHANGE request opens change dialog, not first upload form',async()=>{
 const c=mount('upload/MyApplications.vue',{}, {getMyRegistrationCertificateUploads:async()=>[]})
 try{await drain();await c.state.retry({id:42,detailJson:JSON.stringify({operation:'CHANGE_CERTIFICATE'})});assert.equal(c.state.error,'');assert.equal(c.state.changing,true);assert.equal(c.state.editing,false);assert.equal(c.state.renewing,false);assert.equal(c.state.sourceId,42)
 }finally{c.app.unmount()}
})
test('a rejected attachment-only change may retain or replace its own primary, never reuse an approved file', async () => {
  for (const replace of [false, true]) {
    const calls = []
    const frozen = { operation: 'CHANGE_CERTIFICATE', factsJson: current().factsJson,
      draft: current(), approvalDate: '2026-10-01' }
    const c = mount('change/ChangeDialog.vue', { modelValue: false, requestId: '42' }, {
      getMyRegistrationCertificateUpload: async () => ({
        request: { status: 'REJECTED', certificateId: 100, detailJson: JSON.stringify(frozen) },
        files: [{ id: 7, fileKind: 'CHANGE_APPROVAL', originalName: '本次批件.pdf' }]
      }),
      getRegistrationCertificateDetail: async () => current(),
      getApprovedMaterials: async () => ({
        files: [{ id: 8, fileKind: 'CHANGE_APPROVAL', originalName: '已生效批件.pdf' }]
      }),
      submitRegistrationCertificateChange: async (id, data) => calls.push(data)
    })
    try {
      c.props.modelValue = true
      await drain()
      c.state.retainedFiles[0].retained = false
      await c.state.submit()
      assert.match(c.state.error, /请上传变更批件文件/)
      assert.equal(calls.length, 0)
      if (replace) c.state.files = [raw('替换批件.pdf')]
      else c.state.retainedFiles[0].retained = true
      await c.state.submit()
      assert.equal(c.state.error, '')
      assert.equal(calls.length, 1)
      assert.equal(calls[0].get('sourceRequestId'), '42')
      assert.equal(calls[0].get('expectedRowVersion'), '8')
      assert.deepEqual(calls[0].getAll('retainedFileIds'), replace ? [] : ['7'])
      assert.equal(calls[0].has('file'), replace)
      assert.deepEqual(calls[0].getAll('changeTypes'), ['CERTIFICATE_INFORMATION'])
      assert.equal(calls[0].get('approvalDate'), frozen.approvalDate)
      assert.equal(calls[0].get('structuredValues[PRODUCT_NAME]'), null)
    } finally { c.app.unmount() }
  }
})

test('rejected change restores submitted facts and values, retains approval file, submits latest row version',async()=>{
 const calls=[],facts=domestic(),frozen={operation:'CHANGE_CERTIFICATE',factsJson:JSON.stringify(facts),draft:{...current(),productName:'拒绝当次产品',modelSpecification:'拒绝当次未改型号'},structuredValues:{PRODUCT_NAME:'拒绝当次产品'},approvalDate:'2026-10-01',otherDescription:'拒绝当次说明'}
 const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:'42'},{getMyRegistrationCertificateUpload:async()=>({request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},files:[{id:7,fileKind:'CHANGE_APPROVAL',originalName:'批件.pdf'}]}),getRegistrationCertificateDetail:async()=>current(),getApprovedMaterials:async()=>({files:[{fileKind:'REGISTRATION_CERTIFICATE',originalName:'已批准原证.pdf'},{fileKind:'CERTIFICATE_ATTACHMENT',originalName:'已批准附件.pdf'},{fileKind:'FDA_PRODUCT_DESCRIPTION',originalName:'已批准描述.pdf'}]}),submitRegistrationCertificateChange:async(id,data)=>calls.push([id,data])})
 try{c.props.modelValue=true;await drain();assert.equal(c.state.facts.certificateNo,'原证号');assert.equal(c.state.values.PRODUCT_NAME,'拒绝当次产品');assert.equal(c.state.values.MODEL_SPECIFICATION,'拒绝当次未改型号');assert.equal(c.state.other,'拒绝当次说明');assert.equal(c.state.approvalDate,'2026-10-01');assert.deepEqual(c.state.currentFiles.map(f=>f.originalName),['已批准原证.pdf','已批准附件.pdf','已批准描述.pdf'])
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1);assert.equal(calls[0][1].get('sourceRequestId'),'42');assert.deepEqual(calls[0][1].getAll('retainedFileIds'),['7']);assert.equal(calls[0][1].get('expectedRowVersion'),'8');assert.equal(calls[0][1].get('file'),null);assert.equal(calls[0][1].get('structuredValues[PRODUCT_NAME]'),'拒绝当次产品');assert.equal(calls[0][1].get('otherDescription'),'拒绝当次说明');assert.ok(calls[0][1].getAll('changeTypes').includes('OTHER_CONTENT'))
 }finally{c.app.unmount()}
})

test('actual new upload type switch isolates fields, names and FDA selected files',async()=>{
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi())
 try{c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),certificateHolder:'持有人',registrationLink:'https://example.com/certificate',remark:'共用备注'});c.state.files=[raw('domestic.pdf')];c.state.fdaListingFiles=[raw('old-screenshot.png')];c.state.domesticOtherFiles=[raw('old-attachment.pdf')];c.state.fdaSummaryFiles=[raw('summary.pdf')];c.state.fdaLabelingFiles=[raw('labeling.pdf')];c.state.fdaOtherFiles=[raw('other.pdf')]
  c.state.facts.certificateType='FDA';await drain();assert.equal(c.state.facts.classification,'');assert.equal(c.state.facts.certificateHolder,undefined);assert.equal(c.state.facts.registrationLink,undefined);assert.equal(c.state.facts.remark,undefined);assert.equal(c.state.productName,'');assert.equal(c.state.facts.certificateNo,undefined);assert.equal(c.state.facts.expiryDate,undefined);assert.equal(c.state.files.length,0);assert.equal(c.state.fdaListingFiles.length,0);assert.equal(c.state.domesticOtherFiles.length,0);assert.equal(c.state.fdaSummaryFiles.length,0);assert.equal(c.state.fdaLabelingFiles.length,0);assert.equal(c.state.fdaOtherFiles.length,0)
  c.state.facts.submissionType='PMA';c.state.facts.approvalDate='2026-01-01';c.state.facts.certificateType='CE';await drain();assert.equal(c.state.facts.submissionType,undefined);assert.equal(c.state.facts.approvalDate,undefined);assert.deepEqual(c.state.facts.ceCertificates,[])
 }finally{c.app.unmount()}
})

test('renewal rejection cannot open upload dialog just because its frozen submission has a draft',async()=>{
 const c=mount('upload/MyApplications.vue',{}, {getMyRegistrationCertificateUploads:async()=>[]})
 try{await drain();await c.state.retry({id:43,detailJson:JSON.stringify({operation:'RENEWAL_CERTIFICATE',draft:current()})});assert.equal(c.state.editing,false);assert.equal(c.state.changing,false);assert.equal(c.state.renewing,false);assert.equal(c.state.error,'续证申请缺少关联注册证，请联系注册部核对')}finally{c.app.unmount()}
})

test('rejected renewal checks current certificate, permission and pending renewal before opening its own dialog',async()=>{
 const permission='dcc:registration-certificate:renewal:upload'
 const cases=[
  {permissions:[],detail:{status:'CURRENT',hasPendingRenewal:false},error:'没有发起续证的权限'},
  {permissions:[permission],detail:{status:'OLD',hasPendingRenewal:false},error:'该注册证已不是当前有效证件，不能重新发起续证'},
  {permissions:[permission],detail:{status:'CURRENT',hasPendingRenewal:true},error:'该注册证已有待审批或待生效的延续，请勿重复提交'},
  {permissions:[permission],detail:{status:'CURRENT',hasPendingRenewal:false},error:''}
 ]
 for(const scenario of cases){
  const calls=[],detail={...current(),...scenario.detail}
  const c=mount('upload/MyApplications.vue',{}, {getMyRegistrationCertificateUploads:async()=>[],getRegistrationCertificateDetail:async id=>{calls.push(id);return detail}},scenario.permissions)
  try{
   await drain();await c.state.retry({id:44,certificateId:100,detailJson:JSON.stringify({operation:'RENEWAL_CERTIFICATE',draft:current()})})
   assert.deepEqual(calls,[100]);assert.equal(c.state.error,scenario.error);assert.equal(c.state.editing,false);assert.equal(c.state.changing,false)
   assert.equal(c.state.renewing,!scenario.error)
   if(!scenario.error)assert.deepEqual(c.state.renewalCertificate,detail)
  }finally{c.app.unmount()}
 }
})

for(const scenario of [
 {name:'authorized current certificate',permissions:['dcc:registration-certificate:renewal:upload'],status:'CURRENT',pending:false,opens:true},
 {name:'permission denied',permissions:[],status:'CURRENT',pending:false,error:/权限/},
 {name:'historical certificate',permissions:['dcc:registration-certificate:renewal:upload'],status:'SUPERSEDED',pending:false,error:/当前有效/},
 {name:'pending renewal',permissions:['dcc:registration-certificate:renewal:upload'],status:'CURRENT',pending:true,error:/待审批或待生效/}
])test('renewal retry uses current certificate and permission: '+scenario.name,async()=>{
 const reads=[],certificate={...current(),status:scenario.status,hasPendingRenewal:scenario.pending}
 const c=mount('upload/MyApplications.vue',{}, {getMyRegistrationCertificateUploads:async()=>[],getRegistrationCertificateDetail:async id=>{reads.push(id);return certificate}},scenario.permissions)
 try{
  await drain();await c.state.retry({id:43,certificateId:'9223372036854775701',detailJson:JSON.stringify({operation:'RENEWAL_CERTIFICATE',draft:{status:'CURRENT'}})})
  assert.deepEqual(reads,['9223372036854775701']);assert.equal(c.state.editing,false);assert.equal(c.state.changing,false)
  assert.equal(c.state.renewing,!!scenario.opens)
  if(scenario.error)assert.match(c.state.error,scenario.error)
  else{assert.equal(c.state.error,'');assert.deepEqual(c.state.renewalCertificate,certificate)}
 }finally{c.app.unmount()}
})

test('normal change loads all current approved material names from the selected current version',async()=>{
 const calls=[],files=[{fileKind:'REGISTRATION_CERTIFICATE',originalName:'原证.pdf'},{fileKind:'CERTIFICATE_ATTACHMENT',originalName:'附件.pdf'},{fileKind:'FDA_PRODUCT_DESCRIPTION',originalName:'描述.pdf'}]
 const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>current(),getApprovedMaterials:async(...args)=>{calls.push(args);return {files}}})
 try{c.props.modelValue=true;await drain();assert.equal(c.state.error,'');assert.equal(c.state.detail.versionId,200);assert.deepEqual(calls,[[100,200,50]]);assert.deepEqual(c.state.currentFiles,files);assert.equal(c.state.retainedFiles.length,0)}finally{c.app.unmount()}
})

test('denied current approved materials do not leave a submittable partially loaded change',async()=>{
 const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>current(),getApprovedMaterials:async()=>{throw Error('当前材料无权查看')}})
 try{c.props.modelValue=true;await drain();assert.match(c.state.error,/当前材料无权查看/);assert.equal(c.state.detail,undefined);assert.deepEqual(c.state.currentFiles,[]);assert.equal(c.state.loading,false)}finally{c.app.unmount()}
})


test('new domestic upload omits legacy project code while historical changes preserve it',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),projectCode:'CUSTOMER-PRJ-01'});c.state.files=[raw('other.pdf')];await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1);assert.equal(calls[0].get('projectCodeId'),'11');assert.equal(calls[0].get('productMasterId'),null);assert.equal(Object.hasOwn(JSON.parse(calls[0].get('factsJson')),'projectCode'),false)
 }finally{c.app.unmount()}
 const changeCalls=[],currentOther={...current(),factsJson:JSON.stringify({...domestic(),projectCode:'CUSTOMER-PRJ-01'})}
 const change=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>currentOther,getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>changeCalls.push(data)})
 try{change.props.modelValue=true;await drain();assert.equal(change.state.facts.projectCode,'CUSTOMER-PRJ-01');assert.ok(change.state.lockedFields.includes('projectCode'));change.state.values.PRODUCT_NAME='变更后产品';change.state.files=[raw('batch.pdf')];change.state.approvalDate='2026-10-30';await change.state.submit();assert.equal(change.state.error,'');assert.equal(changeCalls.length,1);assert.equal(changeCalls[0].get('structuredValues[CERTIFICATE_INFORMATION]'),null);assert.equal(changeCalls[0].get('structuredValues[PRODUCT_NAME]'),'变更后产品');assert.equal(change.state.facts.projectCode,'CUSTOMER-PRJ-01')
 }finally{change.app.unmount()}
})


test('task upload requires its project and a stated product name without resolving catalog products',async()=>{
 const calls=[];let resolved=0
 const c=mount('upload/UploadDialog.vue',{modelValue:false,handlingTaskId:'22',taskProject:{id:'349',projectCode:'11.9',projectName:'2026.11.9'}},uploadApi({getUploadProjectProduct:async()=>{resolved++;throw Error('catalog resolution is not part of upload')},submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,domestic());c.state.files=[raw('certificate.pdf')]
  assert.deepEqual([...c.state.projectCodeIds],['349']);assert.equal(resolved,0)
  c.state.productName='';await c.state.submit();assert.match(c.state.error,/产品中文名称/);assert.equal(calls.length,0)
  c.state.productName='证载产品';c.state.projectCodeIds=['350'];await c.state.submit();assert.match(c.state.error,/必须保留任务所属项目/);assert.equal(calls.length,0)
  c.state.projectCodeIds=['349'];await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].get('productName'),'证载产品');assert.equal(calls[0].get('handlingTaskId'),'22');assert.equal(resolved,0)
 }finally{c.app.unmount()}
})

test('project search ignores a late response and preserves selected projects and the stated product name',async()=>{
 const pending=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectCodes:({keyword})=>keyword?new Promise(resolve=>pending.push(resolve)):Promise.resolve([])}))
 try{
  c.props.modelValue=true;await drain();c.state.productName='手填产品';c.state.projectCodeIds=['1'];c.state.projects=[{id:'1',projectCode:'SELECTED'}]
  const first=c.state.searchProjectCodes('old'),second=c.state.searchProjectCodes('new')
  pending[1]([{id:'2',projectCode:'NEW'}]);await second;pending[0]([{id:'3',projectCode:'OLD'}]);await first
  assert.deepEqual(c.state.projects.map(p=>p.id),['2','1']);assert.equal(c.state.projectLoading,false);assert.equal(c.state.productName,'手填产品')
 }finally{c.app.unmount()}
})

test('binding an existing project submits normally while the task entry submits its explicit task identity',async()=>{
 for(const handlingTaskId of [undefined,'22']){
  const calls=[],project={id:'356',projectCode:'PRJ-356',projectName:'小马宝莉云宝'}
  const c=mount('upload/UploadDialog.vue',{modelValue:false,...(handlingTaskId?{handlingTaskId,taskProject:project}:{})},uploadApi({getUploadProjectCodes:async()=>[project],getUploadProjectProduct:async()=>({projectCodeId:'356',productCatalogId:'663',productCode:'PRODUCT-1',productName:'云宝产品',bindings:[]}),submitRegistrationCertificateUpload:async data=>calls.push(data)}))
  try{
   c.props.modelValue=true;await drain();Object.assign(c.state.facts,domestic(),{ownProduct:true,productCompanyId:10,productCompanyName:'公司'});c.state.companyId=10;c.state.productName='证载产品';c.state.entrustedProduction=false;c.state.selfProduction=true;c.state.projectCodeIds=['356'];await drain();c.state.files=[raw('registration.pdf')]
   await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
   assert.equal(calls[0].get('projectCodeId'),'356');assert.equal(calls[0].get('handlingTaskId'),handlingTaskId??null)
  }finally{c.app.unmount()}
 }
})
 test('direct CE model addition deletion and Rev number edits submit without selecting change content',async()=>{
 const calls=[],original={certificateType:'CE',ownProduct:false,classification:'IIa',certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01',modelSpecifications:['A'],ceCertificates:[{revision:'1',certificateNo:'CE-OLD'}]}
 const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({...current(),factsJson:JSON.stringify(original)}),getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>calls.push(data)})
 try{c.props.modelValue=true;await drain();c.state.facts.changeDescription='增加B型号';c.state.facts.modelSpecifications.push('B');c.state.facts.ceCertificates[0].certificateNo='CE-NEW';c.state.files=[raw('change.pdf')];c.state.approvalDate='2026-11-01';await c.state.submit();assert.equal(c.state.error,'');let sent=JSON.parse(calls[0].get('structuredValues[CERTIFICATE_INFORMATION]'));assert.deepEqual(sent.modelSpecifications,['A','B']);assert.equal(sent.classification,'Class IIa');assert.equal(sent.ceCertificates[0].certificateNo,'CE-NEW');assert.equal(c.state.selected,undefined)
 c.state.facts.changeDescription='删除A型号';c.state.facts.modelSpecifications.splice(0,1);await c.state.submit();sent=JSON.parse(calls[1].get('structuredValues[CERTIFICATE_INFORMATION]'));assert.deepEqual(sent.modelSpecifications,['B'])
 }finally{c.app.unmount()}
 })


test('upload submits required project identities with a product name independent of catalog products',async()=>{
 let payload,resolved=0
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectProduct:async()=>{resolved++;throw Error('unexpected catalog resolution')},submitRegistrationCertificateUpload:async data=>{payload=data}}))
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),ownProduct:true});c.state.projectCodeIds=[11,12];c.state.files=[raw('certificate.pdf')]
  await c.state.submit();assert.equal(c.state.error,'');assert.ok(payload)
  assert.equal(payload.get('projectCodeId'),'11');assert.deepEqual(JSON.parse(payload.get('factsJson')).projectCodeIds,[11,12])
  assert.equal(payload.get('productName'),'测试产品');assert.equal(resolved,0);assert.equal(Object.hasOwn(JSON.parse(payload.get('factsJson')),'projectProducts'),false)
 }finally{c.app.unmount()}
})

test('upload does not submit stale catalog product facts or a legacy project code',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),projectProducts:[{productCatalogId:100}],projectProduct:{productCatalogId:100}});c.state.files=[raw('certificate.pdf')]
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  const sent=JSON.parse(calls[0].get('factsJson'));assert.deepEqual(sent.projectCodeIds,[11])
  for(const field of ['projectProducts','projectProduct','projectCode','catalogDetailIds'])assert.equal(Object.hasOwn(sent,field),false)
 }finally{c.app.unmount()}
})


const { renderProducts } = require('../helpers/registration-certificate-bound-products.cjs')
test('historical bindings keep both original products and never submit a stale selection', async () => {
 const existing = [
   {projectCodeId:100,productCatalogId:10,productCode:'P10',productName:'甲',bindings:[]},
   {projectCodeId:200,productCatalogId:20,productCode:'P20',productName:'乙',bindings:[]}
 ]
 const view = await renderProducts(existing)
 assert.deepEqual(view.rows.map(item => item.productCatalogId), [10, 20])
 assert.deepEqual(view.rows.map(item => item.productName), ['甲', '乙'])
 assert.deepEqual(view.events, [])
 assert.deepEqual(view.calls, [])
 assert.equal(existing.length, 2)
})

test('two historical project bindings for one product stay intact without any append request', async () => {
 const existing = [100, 200].map(projectCodeId => ({projectCodeId,productCatalogId:10,productCode:'P10',productName:'甲'}))
 const view = await renderProducts(existing)
 assert.deepEqual(view.rows.map(row => row.projectCodeId), [100, 200])
 assert.deepEqual(view.rows.map(row => row.productCatalogId), [10, 10])
 assert.deepEqual(view.calls, [])
 assert.deepEqual(view.events, [])
})

test('PMA requires both submission files even when both exist on the certificate, and requires fresh notes for new files',async()=>{
  const original={certificateType:'FDA',ownProduct:false,classification:'Class II',tradeName:'无',submissionType:'PMA',kpNumber:'P00001',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01',customerHeld:false,approvalLetterStatus:'VALID',factoryRegistrationStatus:'ACTIVE',changeDescription:'历史说明'}
 const calls=[],c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({...current(),snapshotId:50,factsJson:JSON.stringify(original)}),getRegistrationArchive:async()=>approvedFdaArchive(original),submitRegistrationCertificateChange:async(id,data)=>calls.push(data)})
 try{c.props.modelValue=true;await drain();assert.deepEqual(c.state.fields.map(f=>f.key),['PRODUCT_NAME']);c.state.files=[raw('letter-1.pdf'),raw('letter-2.pdf')];c.state.approvalDate=''
 assert.equal(c.state.materialName('CHANGE_APPROVAL'),'批准信函')
 assert.equal(c.state.materialName('FDA_PRODUCT_DESCRIPTION_SUMMARY'),'Summary')
 assert.equal(c.state.materialName('FDA_PRODUCT_DESCRIPTION_LABELING'),'Labeling')
 c.state.facts.factoryRegistrationStatus='INACTIVE';c.state.facts.registrationLink='https://example.test/fda'
 assert.doesNotThrow(()=>factsModule.validateChangeFacts({...c.state.facts},original,false))
 await c.state.submit();assert.match(c.state.error,/Summary/);assert.equal(calls.length,0)
 c.state.facts.changeDescription='本次更新两类材料'
 c.state.fdaSummaryFiles=[raw('summary.pdf')];await c.state.submit();assert.match(c.state.error,/Labeling/);assert.equal(calls.length,0)
 c.state.fdaSummaryFiles=[];c.state.fdaLabelingFiles=[raw('labeling.pdf')];await c.state.submit();assert.match(c.state.error,/Summary/);assert.equal(calls.length,0)
 c.state.fdaSummaryFiles=[raw('summary.pdf')];c.state.facts.changeDescription=original.changeDescription
 await c.state.submit();assert.match(c.state.error,/本次变更描述/);assert.equal(calls.length,0)
 c.state.facts.changeDescription='随附新说明和标签'
 await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls[0].has('approvalDate'),false);assert.equal(calls.length,1);assert.equal(calls[0].getAll('additionalPrimaryFiles').length,1)
 assert.equal(calls[0].getAll('fdaSummaryFiles').length,1);assert.equal(calls[0].getAll('fdaLabelingFiles').length,1)
 c.state.facts.changeDescription=original.changeDescription
 c.state.facts.kpNumber='P00002';await c.state.submit();assert.match(c.state.error,/本次变更描述/);assert.equal(calls.length,1)
 c.state.facts.changeDescription='新P号替代原批准信息';await c.state.submit();assert.equal(c.state.error,'');if(calls.length)assert.equal(calls.at(-1).has('approvalDate'),false);assert.equal(calls.length,2)
 c.state.facts.kpNumber=original.kpNumber;c.state.facts.changeDescription=original.changeDescription;c.state.descriptions=[raw('models.pdf')];await c.state.submit();assert.match(c.state.error,/本次变更描述/)
 c.state.facts.changeDescription='新增规格沿用原P号';await c.state.submit();assert.equal(c.state.error,'');if(calls.length)assert.equal(calls.at(-1).has('approvalDate'),false);assert.equal(calls.length,3)
 }finally{c.app.unmount()}
})

test('CE model adjustment requires a new explanation but unrelated edits preserve an empty original model list',()=>{
 const before={certificateType:'CE',ownProduct:false,classification:'Class IIa',certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01',changeDescription:'历史说明'}
 assert.doesNotThrow(()=>factsModule.validateChangeFacts({...before,certificateStatus:'SUSPENDED'},before))
 assert.throws(()=>factsModule.validateChangeFacts({...before,modelSpecifications:['A']},before),/本次调整说明/)
 assert.doesNotThrow(()=>factsModule.validateChangeFacts({...before,modelSpecifications:['A'],changeDescription:'本次增加A'},before))
})

test('new upload accepts several certificate files and a stated name independent of associated catalog products',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectProduct:async id=>({projectCodeId:id,productCatalogId:88,productCode:'P88',productName:'目录名称',bindings:[]}),submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{c.props.modelValue=true;await drain();c.state.facts={...domestic(),ownProduct:true,productCompanyId:10,productCompanyName:'公司'};await drain();c.state.projectCodeIds=[11];await drain();c.state.companyId=10;c.state.productName='证载产品中文名称';c.state.selfProduction=true;c.state.entrustedProduction=false;c.state.files=[raw('cert-1.pdf'),raw('cert-2.pdf')];await drain();await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls[0].get('productName'),'证载产品中文名称');assert.equal(calls[0].getAll('additionalPrimaryFiles').length,1);assert.deepEqual(JSON.parse(calls[0].get('factsJson')).projectCodeIds,[11]);assert.equal(Object.hasOwn(JSON.parse(calls[0].get('factsJson')),'projectProducts'),false)
 }finally{c.app.unmount()}
})

test('domestic and CE changes require this approval date',async()=>{
 for(const type of ['DOMESTIC','CE']){
 const facts=type==='DOMESTIC'?domestic():{certificateType:'CE',ownProduct:false,classification:'IIa',certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01',ceCertificates:[]};
 const calls=[],c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({...current(),factsJson:JSON.stringify(facts)}),getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>calls.push(data)});
 try{c.props.modelValue=true;await drain();c.state.values.PRODUCT_NAME='新产品';c.state.files=[raw('change.pdf')];await c.state.submit();assert.match(c.state.error,/批准日期/);assert.equal(calls.length,0);c.state.approvalDate='2026-11-26';await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls[0].get('approvalDate'),'2026-11-26')}finally{c.app.unmount()}
 }
})

test('change fields keep certificate facts separate and expose the correct domestic and CE supplements',async()=>{
 for(const type of ['DOMESTIC','CE']){
 const facts=type==='DOMESTIC'?domestic():{certificateType:'CE',ownProduct:false,classification:'IIa',certificateStatus:'VALID',approvalDate:'2026-01-01',expiryDate:'2030-01-01',modelSpecifications:['CE-A'],ceCertificates:[]};
 const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({...current(),factsJson:JSON.stringify(facts)}),getApprovedMaterials:async()=>({files:[]})});
 try{c.props.modelValue=true;await drain();const labels=c.state.fields.map(f=>f.label);assert.equal(labels.includes('注册人名称'),false);assert.equal(labels.includes('持证人名称'),false);if(type==='CE'){assert.equal(labels.includes('产品技术要求'),false);assert.ok(c.state.facts.modelSpecifications.includes('CE-A'));assert.ok(c.state.fields.some(f=>f.label==='持证人地址'))}else{assert.equal(labels.includes('产品技术要求'),false,'domestic technical requirements move from text editing to a file upload');const source=fs.readFileSync('src/views/dcc/registration-certificate/change/ChangeDialog.vue','utf8');assert.match(source,/变更附件 · 产品技术要求/)}}finally{c.app.unmount()}
 }
})

test('material errors clear as files are chosen and retained originals satisfy the existing required rules',async()=>{
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi())
  try{c.props.modelValue=true;await drain();c.state.facts.certificateType='FDA';await drain();await c.state.submit();assert.match(c.state.primaryMaterialError,/批准信函/);assert.match(c.state.summaryMaterialError,/Summary/);assert.match(c.state.labelingMaterialError,/Labeling/)
  c.state.files=[raw('letter.pdf')];await drain();assert.equal(c.state.primaryMaterialError,'');assert.match(c.state.summaryMaterialError,/Summary/)
  c.state.retainedFiles=[{id:1,fileKind:'FDA_PRODUCT_DESCRIPTION_SUMMARY',retained:true,originalName:'原Summary.pdf'},{id:2,fileKind:'FDA_PRODUCT_DESCRIPTION_LABELING',retained:true,originalName:'原Labeling.pdf'}];await drain();assert.equal(c.state.summaryMaterialError,'');assert.equal(c.state.labelingMaterialError,'')
  c.state.retainedFiles[0].retained=false;await drain();assert.match(c.state.summaryMaterialError,/Summary/)
 c.state.handleClosed();assert.equal(c.state.materialValidationAttempted,false);assert.equal(c.state.primaryMaterialError,'')
 }finally{c.app.unmount()}
 const changed=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>current(),getApprovedMaterials:async()=>({files:[]})})
 try{changed.props.modelValue=true;await drain();await changed.state.submit();assert.match(changed.state.primaryMaterialError,/变更批件/)
 changed.state.retainedFiles=[{id:8,fileKind:'CHANGE_APPROVAL',retained:true,originalName:'原批件.pdf'}];await drain();assert.equal(changed.state.primaryMaterialError,'')
 }finally{changed.app.unmount()}
})

 test('failed replacement prefill cannot submit retained content; loading blocks and valid reopening recovers', async()=>{
 let broken=false,release;const calls=[];
 const good=()=>({request:{status:'REJECTED',detailJson:JSON.stringify({factsJson:JSON.stringify(domestic()),ownerCompanyName:'原公司',draft:{productName:'Previous',ownerCompanyId:20,projectCodeId:11,entrustedProduction:false,selfProduction:true,entrustedEnterpriseIds:[]}})},files:[{id:1,fileKind:'REGISTRATION_CERTIFICATE',originalName:'原证.pdf'}]});
 const c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:'1'},uploadApi({getMyRegistrationCertificateUpload:async()=>broken?{request:{detailJson:'broken'},files:[]}:good(),submitRegistrationCertificateUpload:async data=>calls.push(data)}));
 try{c.props.modelValue=true;await drain();assert.equal(c.state.productName,'Previous');c.props.modelValue=false;await drain();c.props.requestId='2';broken=true;c.props.modelValue=true;await drain();assert.equal(c.state.productName,'');assert.equal(c.state.retainedFiles.length,0);assert.match(c.state.prefillError,/无法重提/);await c.state.submit();assert.equal(calls.length,0);
 c.props.modelValue=false;await drain();broken=false;c.props.modelValue=true;await drain();c.state.hydrating=true;await c.state.submit();assert.equal(calls.length,0);c.state.hydrating=false;await drain();assert.equal(c.state.prefillError,'');await c.state.submit();assert.equal(calls.length,1);
 }finally{c.app.unmount()}
})

test('reopening a rejected domestic upload preserves the actual approval date', async()=>{
 const calls=[],legacy={...domestic(),approvalDate:'2024-01-01',projectCodeIds:[11]};
 const c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:'42'},uploadApi({getMyRegistrationCertificateUpload:async()=>({request:{status:'REJECTED',detailJson:JSON.stringify({factsJson:JSON.stringify(legacy),draft:{productName:'原产品',ownerCompanyId:10,entrustedProduction:false,selfProduction:true,entrustedEnterpriseIds:[]}})},files:[{id:1,fileKind:'REGISTRATION_CERTIFICATE',originalName:'原证.pdf'}]}),submitRegistrationCertificateUpload:async data=>calls.push(data)}));
 try{c.props.modelValue=true;await drain();assert.equal(c.state.facts.approvalDate,'2024-01-01');await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1);assert.equal(JSON.parse(calls[0].get('factsJson')).approvalDate,'2024-01-01')}finally{c.app.unmount()}
})

test('新建注册证往返切换保留各类型填写内容和附件，关闭后清空', async () => {
 const c = mount('upload/UploadDialog.vue', {modelValue:false}, uploadApi())
 const s = c.state
 const select = async type => { s.facts.certificateType = type; await drain() }
 try {
  c.props.modelValue = true
  await drain()
  await fillUpload(s, domestic())
  s.projectCodeIds = ['501']
  s.projects = [{id:'501',projectCode:'P501'}]
  s.entrustedProduction = true
  s.entrustedEnterpriseIds = [9]
  const file = raw('国内.pdf')
  s.files = [file]
  await select('CE')
  s.companyId = 20
  s.productName = '欧盟产品'
  s.facts.ceCertificates.push({revision:'Rev.01',certificateNo:'CE-1'})
  s.ceDocFiles = [raw('doc.pdf')]
  await select('FDA')
  s.facts.submissionType = 'PMA'
  await drain()
  s.files = [raw('letter.pdf')]
  s.fdaSummaryFiles = [raw('summary.pdf')]
  await select('DOMESTIC')
  assert.equal(s.companyId, 10)
  assert.equal(s.productName, '测试产品')
  assert.deepEqual(s.projectCodeIds, ['501'])
  assert.equal(s.projects[0].projectCode, 'P501')
  assert.equal(s.facts.certificateNo, '原证号')
  assert.equal(s.entrustedProduction, true)
  assert.deepEqual(s.entrustedEnterpriseIds, [9])
  assert.equal(s.files[0].raw, file.raw)
  assert.equal(s.fdaSummaryFiles.length, 0)
  s.facts.classification = '第一类'
  await drain()
  s.facts.certificateNo = '备案号'
  await select('CE')
  assert.equal(s.productName, '欧盟产品')
  assert.equal(s.facts.ceCertificates[0].certificateNo, 'CE-1')
  assert.equal(s.ceDocFiles[0].name, 'doc.pdf')
  await select('FDA')
  assert.equal(s.facts.submissionType, 'PMA')
  assert.equal(s.files[0].name, 'letter.pdf')
  assert.equal(s.fdaSummaryFiles[0].name, 'summary.pdf')
  await select('DOMESTIC')
  assert.equal(s.facts.certificateNo, '备案号')
  c.props.modelValue = false
  await drain()
  s.handleClosed()
  c.props.modelValue = true
  await drain()
  await select('CE')
  assert.equal(s.productName, '')
  assert.equal(s.ceDocFiles.length, 0)
 } finally { c.app.unmount() }
})

for (const from of ['DOMESTIC','CE','FDA']) {
 for (const to of ['DOMESTIC','CE','FDA'].filter(type=>type!==from)) {
  test(`new certificate ${from} -> ${to} clears selected projects and stale product facts`,async()=>{
   let resolved=0
   const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectProduct:async()=>{resolved++;throw Error('unexpected catalog resolution')}}))
   try {
    c.props.modelValue=true;await drain();c.state.facts.certificateType=from;await drain()
    c.state.projectCodeIds=['501'];await drain()
    c.state.facts.projectProducts=[{projectCodeId:'old',productCode:'OLD'}];c.state.facts.projectProduct=c.state.facts.projectProducts[0];c.state.productName='旧产品'
    c.state.facts.certificateType=to;await drain()
    assert.deepEqual([...c.state.projectCodeIds],[]);assert.equal(c.state.productName,'');assert.equal(c.state.facts.projectProduct,undefined);assert.equal(c.state.facts.projectProducts?.length??0,0)
    assert.equal(resolved,0);assert.equal(c.state.productName,'');assert.equal(c.state.facts.projectProduct,undefined)
   } finally { c.app.unmount() }
  })
 }
}

test('application columns ignore Element Plus probe rows but validate real request JSON',async()=>{
 const c=mount('upload/MyApplications.vue',{}, {getMyRegistrationCertificateUploads:async()=>[]})
 const source=fs.readFileSync('src/views/dcc/registration-certificate/upload/MyApplications.vue','utf8')
 const originalError=console.error
 const errors=[]
 console.error=(...args)=>errors.push(args)
 try{
  await drain()
  const row={detailJson:JSON.stringify({productName:'测试注册人产品',factsJson:JSON.stringify({certificateType:'DOMESTIC'})})}
  for(const label of ['产品','证件类型','操作']){
   const content=source.match(new RegExp('<el-table-column label="'+label+'"><template #default="[^\"]+">([\\s\\S]*?)</template>'))[1]
   const compiled=compileTemplate({id:'probe-'+label,source:'<div>'+content+'</div>',compilerOptions:{isCustomElement:tag=>tag==='el-button'}})
   assert.deepEqual(compiled.errors,[])
   const out={};new Function('exports','require',transpile(compiled.code))(out,()=>vue)
   const context={$index:-1,row:{},summary:c.state.summary,applicationNames:c.state.applicationNames,certificateTypeLabel:c.state.certificateTypeLabel,canRetry:c.state.canRetry}
   assert.doesNotThrow(()=>out.render(context,[]),'column setup probe must not parse a fake request')
   assert.equal(errors.length,0)
   const actual=out.render({...context,$index:0,row},[])
   if(label!=='操作') assert.match(JSON.stringify(actual.children[0].children),/测试注册人产品|国内/)
   assert.throws(()=>out.render({...context,$index:0,row:{detailJson:'invalid'}},[]),/格式错误，无法读取/,'a malformed real request remains an explicit failure')
   errors.length=0
  }
 }finally{console.error=originalError;c.app.unmount()}
})

const filingExample=()=>({certificateType:'DOMESTIC',classification:'第一类',ownProduct:false,certificateNo:'备-001',approvalDate:'2026-01-01'})
test('filing predicates recognize only domestic aliases and never foreign class I or unknown numbers',()=>{
  for (const classification of ['第一类','一类','Ⅰ类','I类','I','Ⅰ','i 类']) {
    assert.equal(factsModule.isFiling({certificateType:'DOMESTIC',classification}),true,classification)
  }
  for (const certificateType of ['FDA','CE']) {
    for (const classification of ['I','Class I','第一类']) assert.equal(factsModule.isFiling({certificateType,classification}),false)
  }
  for (const classification of ['第二类','第三类','3112','Class I','']) assert.equal(factsModule.isFiling({certificateType:'DOMESTIC',classification}),false)
})
test('filing keeps owner, projects and production while removing dates, files and validation errors in both directions',async()=>{
  const submitted=[]
  const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadOwnerCompanies:async()=>[{id:10,name:'上海瑛泰医疗器械股份有限公司'}],submitRegistrationCertificateUpload:async data=>submitted.push(data)}))
  try {
    c.props.modelValue=true;await drain()
    const s=c.state
    await fillUpload(s,domestic())
    s.files=[raw('old.pdf')];s.domesticOtherFiles=[raw('other.pdf')];s.retainedFiles=[{id:21,retained:true}]
    s.projectCodeIds=[91,92];s.error='隐藏错误'
    for (const back of ['第二类','第三类']) {
      s.facts.classification='第一类';await drain()
      assert.equal(s.companyId,10);assert.equal(s.facts.ownProduct,false);assert.deepEqual(s.projectCodeIds,[91,92])
      assert.equal(s.facts.expiryDate,undefined);assert.equal(s.facts.effectiveDate,undefined);assert.equal(s.facts.firstObtainedDate,undefined)
      assert.equal(s.error,'')
      for(const key of ['files','domesticOtherFiles','retainedFiles','domesticTechnicalFiles','domesticInstructionFiles'])assert.equal(s[key].length,0,key)
      Object.assign(s.facts,filingExample())
      s.facts.classification=back;await drain()
      assert.equal(s.facts.approvalDate,undefined)
      await s.submit();assert.ok(s.error);assert.equal(submitted.length,0)
      Object.assign(s.facts,{...domestic(),classification:back});await drain();assert.equal(s.missingMaterial,'');assert.equal(s.formHint,'')
    }
    s.facts.classification='第一类';await drain()
    Object.assign(s.facts,{...filingExample(),certificateNo:'  备-001  ',expiryDate:'2020-01-01',remark:'隐藏内容'})
    s.files=[raw('stale.pdf')];s.productName='  备案产品  '
    await s.submit();assert.equal(s.error,'');assert.equal(submitted.length,1)
    const payload=submitted[0]
    assert.equal(payload.get('productName'),'备案产品');assert.equal(payload.get('companyId'),'10');assert.equal(payload.get('projectCodeId'),'91')
    assert.deepEqual(JSON.parse(payload.get('factsJson')),{...filingExample(),projectCodeIds:[91,92]})
    for(const key of ['file','attachments','retainedFileIds','remark','expiryDate','firstObtainedDate','effectiveDate'])assert.equal(payload.has(key),false,key)
  } finally {c.app.unmount()}
})
test('filing requires four facts, owner and both production answers, accepts all existing combinations without files',async()=>{
  for (const [entrusted,self] of [[false,true],[true,false],[true,true],[false,false]]) {
    const submitted=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>submitted.push(data)}))
    try {
      c.props.modelValue=true;await drain()
      const s=c.state
      s.facts.classification='第一类';await drain();await fillUpload(s,filingExample())
      for(const [target,key] of [[s.facts,'ownProduct'],[s,'companyId'],[s,'productName'],[s.facts,'certificateNo'],[s.facts,'approvalDate'],[s,'entrustedProduction'],[s,'selfProduction']]) {
        const original=target[key];target[key]=key==='productName'?'  ':undefined
        await drain();await s.submit();assert.ok(s.error,key);assert.equal(submitted.length,0,key);target[key]=original;await drain()
      }
      s.entrustedProduction=entrusted;s.selfProduction=self
      if(entrusted){await s.submit();assert.match(s.error,/受托企业/);assert.equal(submitted.length,0);s.entrustedEnterpriseIds=[123]}
      await s.submit();assert.equal(s.error,'');assert.equal(submitted.length,1)
      const data=submitted[0]
      assert.equal(data.get('file'),null);assert.equal(data.get('projectCodeId'),'11')
      assert.equal(data.get('entrustedProduction'),String(entrusted));assert.equal(data.get('selfProduction'),String(self))
      assert.deepEqual(data.getAll('entrustedEnterpriseNames'),entrusted?['123']:[])
    } finally {c.app.unmount()}
  }
})
test('filing changes prefill entrusted enterprises and send only the edited fact without a change file or event date',async()=>{
  const original={...filingExample(),classification:'Ⅰ类',expiryDate:'2020-01-01',projectCodeIds:[91]}
  for (const key of ['PRODUCT_NAME','certificateNo','approvalDate','PRODUCTION_RELATION']) {
    const submitted=[],c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{
      getRegistrationCertificateDetail:async()=>({...current(),factsJson:JSON.stringify(original),entrustedProduction:true,selfProduction:false,
        entrustedEnterprisesJson:JSON.stringify([{enterpriseId:'9007199254740993',enterpriseName:'受托工厂'}])}),
      getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>submitted.push(data)
    })
    try {
      c.props.modelValue=true;await drain()
      const s=c.state
      assert.equal(s.error,'');assert.deepEqual(s.enterpriseIds,['9007199254740993'])
      assert.equal(s.values.PRODUCT_NAME,current().productName);assert.equal(s.facts.approvalDate,original.approvalDate)
      await s.submit();assert.match(s.error,/至少修改/);assert.equal(submitted.length,0)
      if(key==='PRODUCT_NAME')s.values.PRODUCT_NAME='  备案新名称  '
      else if(key==='PRODUCTION_RELATION')s.self=true
      else s.facts[key]=key==='approvalDate'?'2026-01-02':'备-002'
      await s.submit();assert.equal(s.error,'');assert.equal(submitted.length,1)
      const data=submitted[0]
      assert.equal(data.get('file'),null);assert.equal(data.get('approvalDate'),null)
      assert.deepEqual(data.getAll('changeTypes'),[key.startsWith('PRODUCT')?key:'CERTIFICATE_INFORMATION'])
      if(key==='PRODUCTION_RELATION')assert.deepEqual(JSON.parse(data.get('entrustedEnterprisesJson')),[{enterpriseName:'受托工厂'}])
      else assert.equal(data.has('entrustedEnterprisesJson'),false)
      if(!key.startsWith('PRODUCT'))assert.deepEqual(JSON.parse(data.get('structuredValues[CERTIFICATE_INFORMATION]')),{...filingExample(),[key]:s.facts[key]})
    } finally {c.app.unmount()}
  }
})

test('each type requires either a project or an explicit no-project selection',async()=>{
  for(const [certificateType,classification] of [['DOMESTIC','第一类'],['DOMESTIC','第二类'],['DOMESTIC','第三类'],['CE','Class III'],['FDA','Class II']]) {
    const submitted=[]
    const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>submitted.push(data)}))
    try {
      c.props.modelValue=true
      await drain()
      const s=c.state
      s.facts.certificateType=certificateType
      await drain()
      s.facts.classification=classification
      await drain()
      assert.deepEqual(s.projectCodeIds,[])
      const {completed,total}=s.completion
      s.projectSelection=['11']
      assert.equal(s.completion.completed,completed+1)
      assert.equal(s.completion.total,total)
      s.projectSelection=[]
      await s.submit()
      assert.equal(s.completion.completed,completed)
      assert.ok(s.completion.missing.includes('系统项目代码'))
      s.projectSelection=['none']
      assert.equal(s.completion.completed,completed+1)
      assert.deepEqual(s.projectCodeIds,[])
      assert.equal(s.facts.noProjectCode,true)
      assert.equal(submitted.length,0)
    } finally {c.app.unmount()}
  }
})
test('a company switch removes unavailable projects, preserving certificate names and product codes',async()=>{
  let rows=[{id:11,projectCode:'P11'},{id:12,projectCode:'P12'}]
  const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadProjectCodes:async()=>rows}))
  try {
    c.props.modelValue=true
    await drain()
    const s=c.state
    s.facts.certificateType='FDA'
    await drain()
    await fillUpload(s,{certificateType:'FDA',productNameEn:'Main',tradeName:'Brand',productCode:'ABC',remark:'general'})
    s.projectCodeIds=[11,12]
    rows=[{id:12,projectCode:'P12'}]
    s.companyId=20
    await drain()
    assert.deepEqual(s.projectCodeIds,[12])
    assert.match(s.error,/重新选择系统项目代码/)
    assert.equal(s.productName,'测试产品')
    assert.deepEqual([s.facts.productNameEn,s.facts.tradeName,s.facts.productCode,s.facts.remark],['Main','Brand','ABC','general'])
  } finally {c.app.unmount()}
})


test('驳回重提等待材料回填完成才能显示和提交，关闭后迟到的回填不能覆盖新表单', async () => {
 for (const change of [true,false]) {
  let finishFirst, finishSecond, count=0
  const first=new Promise(resolve=>{finishFirst=resolve})
  const second=new Promise(resolve=>{finishSecond=resolve})
  const calls=[]
  const c=mount(change?'change/ChangeDialog.vue':'modify/ModifyDialog.vue',{modelValue:false,requestId:'42'},{
   getMyRegistrationCertificateUpload:async id=>{
    const productName='驳回产品'+id
    const input={ownerCompanyId:10,projectCodeIds:[11],reason:'复核',snapshotChanges:{productName}}
    const frozen=change?{operation:'CHANGE_CERTIFICATE',factsJson:current().factsJson,draft:{...current(),productName},
      structuredValues:{PRODUCT_NAME:productName},approvalDate:'2026-10-01'}:{operation:'MODIFY_CERTIFICATE_ATTRIBUTES',input}
    return {request:{certificateId:100,status:'REJECTED',detailJson:JSON.stringify(frozen)},files:[]}
   },
   getRegistrationCertificateDetail:async()=>({...current(),ownerCompanyId:10,status:'CURRENT',projectCodeId:11}),
   getRegistrationArchive:async()=>({version:{versionType:'INITIAL'}}),
   getApprovedMaterials:()=>++count===1?first:second,
   getAttributeCompanies:async()=>[],getAttributeProjects:async()=>[{id:11,projectCode:'P11'}],
   submitCertificateAttributes:async()=>calls.push('modify'),submitRegistrationCertificateChange:async()=>calls.push('change')
  },['dcc:registration-certificate:change:submit'],['tenant_admin'])
  try {
   c.props.modelValue=true
   await drain()
   assert.equal(count,1)
   assert.equal(c.state.loading,true)
   assert.equal(c.state.detail,undefined)
   await c.state.submit()
   assert.equal(c.state.error,'')
   assert.deepEqual(calls,[])
   c.props.modelValue=false
   await drain()
   c.props.requestId='43'
   c.props.modelValue=true
   await drain()
   assert.equal(count,2)
   finishSecond({files:[{originalName:'新材料.pdf',fileKind:'REGISTRATION_CERTIFICATE'}]})
   await drain()
   finishFirst({files:[{originalName:'旧材料.pdf',fileKind:'REGISTRATION_CERTIFICATE'}]})
   await drain()
   assert.equal(c.state.error,'')
   assert.equal(c.state.loading,false)
   assert.equal(c.state.detail.certificateId,100)
   assert.equal(change?c.state.values.PRODUCT_NAME:c.state.snapshotChanges.productName,'驳回产品43')
   assert.equal(c.state.approvedFiles[0].originalName,'新材料.pdf')
  } finally { c.app.unmount() }
 }
})

const modificationFixture = async (original, archive) => {
 const calls=[]
 const api={
  getRegistrationCertificateDetail:async()=>({...current(),certificateId:100,versionId:200,snapshotId:50,status:'CURRENT',
   ownerCompanyId:10,ownerCompanyName:'本公司',projectCodeId:11,factsJson:JSON.stringify(original)}),
  getApprovedMaterials:async()=>({files:[]}),
  getRegistrationArchive:async()=>archive ?? ({version:{status:'CURRENT',id:200},snapshotId:50,
   fdaSelections:[{snapshotId:50,kpNumber:original.kpNumber,parts:[]}],files:[]}),
  getRegistrationCertificateHistory:async()=>[],
  getAttributeCompanies:async()=>[{id:10,name:'本公司'}],getAttributeProjects:async()=>[{id:11,projectCode:'P11'}]
 }
 for(const name of ['submitRegistrationCertificateRenewal','submitRegistrationCertificateChange','submitCertificateAttributes'])
   api[name]=async(id,data)=>calls.push({name,id,data})
 const c=mount('modify/ModifyDialog.vue',{modelValue:false,certificateId:100},api,
   ['dcc:registration-certificate:change:submit','dcc:registration-certificate:renewal:upload'],['tenant_admin'])
 c.props.modelValue=true
 await drain()
 assert.equal(c.state.error,'')
 return {...c,calls}
}
const heldK = () => ({certificateType:'FDA',ownProduct:true,classification:'Class II',tradeName:'TEST',submissionType:'TRADITIONAL_510K',
 kpNumber:'K123456',regulationCode:'21 CFR 870.1330',listingNumber:'D498215',listingDate:'2026-01-01',customerHeld:true,
 productNameEn:'K example',customerTradeName:'Client brand',certificateHolder:'Holder A',approvalDate:'2025-12-01',approvalLetterStatus:'VALID',
 factoryRegistrationStatus:'ACTIVE',productCode:'DYB',projectCodeIds:[11]})

test('审批后重开 FDA 豁免修改，只回填本次适用的列名截图',async()=>{
 const {kpNumber,approvalDate,approvalLetterStatus,...original}=heldK()
 original.submissionType='EXEMPT'
 const archive=approvedFdaArchive(original)
 const {state,app,calls}=await modificationFixture(original,archive)
 try{
  assert.deepEqual(state.approvedFiles.map(file=>file.fileKind),['FDA_LISTING_SCREENSHOT'])
  assert.equal(calls.length,0)
  assert.equal(archive.files.length,1)
 }finally{app.unmount()}
})

test('修改 FDA 从 510(k) 切换豁免可恢复草稿，提交不带旧审批字段、客户持证信息或临时文件',async()=>{
 const original=heldK()
 const {state:s,app,calls}=await modificationFixture(original)
 try{
  s.materialChanges={file:[raw('SE.pdf')],fdaIndicationsFiles:[raw('indications.pdf')]}
  s.factsChanges.submissionType='EXEMPT'
  s.factsChanges.customerHeld=false
  await drain()
  assert.deepEqual(s.materialChanges,{})
  const inactive=['kpNumber','approvalDate','approvalLetterStatus','customerTradeName','customerHeld','certificateHolder']
  for(const key of inactive){
   assert.equal(s.selectedFactFields.includes(key),false)
   assert.equal(s.displayedComparison.input.factsChanges[key],null)
   assert.equal(key in s.targetFacts,false)
  }
  s.factsChanges.submissionType=original.submissionType
  s.factsChanges.customerHeld=true
  await drain()
  assert.deepEqual(s.targetFacts,original)
  assert.deepEqual(s.displayedComparison.input.factsChanges,{})
  s.factsChanges.submissionType='EXEMPT'
  s.factsChanges.customerHeld=false
  s.factsChanges.changeDescription='本次改为豁免'
  await drain()
  s.reason='管理员修正审批信息'
  s.materialChanges={fdaListingFiles:[raw('listing.png')]}
  await s.submit()
  assert.equal(s.error,'')
  assert.equal(calls.length,1)
  const {name,data}=calls[0]
  assert.equal(name,'submitCertificateAttributes')
  const payload={...original,...data.factsChanges};for(const key of inactive)delete payload[key]
  assert.equal(payload.submissionType,'EXEMPT')
  assert.equal(payload.productCode,'DYB')
  assert.deepEqual(payload.projectCodeIds,[11])
  assert.equal(payload.customerHeld,undefined)
  for(const key of inactive)assert.equal(key in payload,false,key)
  assert.equal('fdaIndicationsFiles' in data,false)
  assert.deepEqual(s.beforeFacts,original)
 }finally{app.unmount()}
})

test('FDA 仅改非客户持证时归属更正只发送开关，审批的豁免字段不显示旧批准数据', async()=>{
 const {state:s,app,calls}=await modificationFixture(heldK())
 try{
  s.factsChanges.customerHeld=false
  s.reason='改为非客户持证'
  await s.submit()
  assert.equal(s.error,'')
  assert.equal(calls[0].name,'submitCertificateAttributes')
  assert.deepEqual(calls[0].data.factsChanges,{customerHeld:false})
  const {approvalFactFields}=loadTs('src/views/dcc/registration-certificate/approval/fields.ts')
  for(const op of ['UPLOAD_CERTIFICATE','CHANGE_CERTIFICATE','MODIFY_CERTIFICATE_ATTRIBUTES']){
   const keys=approvalFactFields({...heldK(),submissionType:'EXEMPT'},op)
   for(const field of ['kpNumber','approvalDate','approvalLetterStatus'])assert.equal(keys.includes(field),false)
   for(const field of ['productCode','productNameEn','listingDate'])assert.ok(keys.includes(field))
   for(const field of ['customerName','customerTradeName','customerHeld','certificateHolder'])assert.equal(keys.includes(field),false)
  }
 }finally{app.unmount()}
})

test('国内二三类管理员修改始终直接保存，不再按日期或附件猜测变更和延续',async()=>{
 for(const classification of ['第二类','第三类']){
  const facts={...domestic(),classification,projectCodeIds:[11]}
  const {state:s,app,calls}=await modificationFixture(facts)
  try{s.factsChanges.expiryDate='2031-02-01';s.materialChanges={file:[raw('corrected.pdf')]};s.reason='日期和主件纠错';await s.submit();assert.equal(s.error,'');assert.equal(calls.length,1);assert.equal(calls[0].name,'submitCertificateAttributes');assert.equal(calls[0].data.factsChanges.expiryDate,'2031-02-01');assert.deepEqual(s.beforeFacts,facts)}finally{app.unmount()}
 }
})

test('驳回重提由 510(k) 切至豁免或 PMA，引用只取已批准快照，不能代替本次材料', async () => {
 for (const submissionType of ['EXEMPT','PMA']) {
  const refs={FDA_SE_LETTER:[801],FDA_INDICATIONS_FOR_USE:[802]}
  const original={...heldK(),fdaFileReferences:refs}
  const target={...heldK(),submissionType,changeDescription:'替换批准信息'}
  if(submissionType==='EXEMPT'){
   delete target.kpNumber
   delete target.approvalDate
   delete target.approvalLetterStatus
  }else {target.kpNumber='P2026001';target.customerName='PMA client'}
  const frozen={operation:'CHANGE_CERTIFICATE',draft:current(),factsJson:JSON.stringify(target)}
  const calls=[]
  const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:'42'},{
   getMyRegistrationCertificateUpload:async()=>({request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},
    files:(submissionType==='EXEMPT'?['FDA_LISTING_SCREENSHOT']:['CHANGE_APPROVAL','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING']).map((fileKind,i)=>({id:i+7,fileKind,originalName:'新材料'+i+'.pdf'}))}),
   getRegistrationCertificateDetail:async()=>({...current(),snapshotId:50,factsJson:JSON.stringify(original)}),
   getRegistrationArchive:async()=>({version:{status:'CURRENT',id:200},snapshotId:50,
    fdaSelections:[{snapshotId:50,kpNumber:original.kpNumber,parts:[]}],files:[]}),
   submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try{
   c.props.modelValue=true
   await drain()
   const s=c.state
   assert.equal(s.error,'')
   assert.deepEqual(s.facts.fdaFileReferences,refs)
   await s.submit()
   assert.equal(s.error,'')
   const payload=JSON.parse(calls[0].get('structuredValues[CERTIFICATE_INFORMATION]'))
   assert.deepEqual(payload.fdaFileReferences,refs)
   assert.deepEqual(calls[0].getAll('retainedFileIds'),submissionType==='EXEMPT'?['7']:['7','8','9'])
   assert.equal(payload.submissionType,submissionType)
   if(submissionType==='EXEMPT')for(const key of ['kpNumber','approvalDate','approvalLetterStatus'])assert.equal(key in payload,false)
   else assert.equal(payload.kpNumber,'P2026001')
  }finally{c.app.unmount()}
 }
})

test('国内二三类和 CE 带批件修改产品技术要求，驳回后回填申请值，重提和审批保留该项',async()=>{
 const {approvalSnapshotFields}=loadTs('src/views/dcc/registration-certificate/approval/fields.ts')
 for(const model of [domestic(),{...domestic(),classification:'第三类'},
  {certificateType:'CE',ownProduct:true,classification:'Class IIa',productNameEn:'Device A',notifiedBodyCode:'0123',
   approvalDate:'2024-01-01',expiryDate:'2030-01-01',ceCertificates:[{revision:'Rev.00',certificateNo:'C-001'}]}]){
  const original={...current(),factsJson:JSON.stringify(model),technicalRequirements:'已批准技术要求'}
  const draft={...original,technicalRequirements:'本次修改技术要求'}
  const frozen={operation:'CHANGE_CERTIFICATE',draft,factsJson:original.factsJson,approvalDate:'2026-01-01'}
  const calls=[]
  const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:'42'},{
   getMyRegistrationCertificateUpload:async()=>({request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},
    files:[{id:7,fileKind:'CHANGE_APPROVAL',originalName:'已提交.pdf'}]}),
   getRegistrationCertificateDetail:async()=>original,getApprovedMaterials:async()=>({files:[]}),
   submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try{
   c.props.modelValue=true
   await drain()
   assert.equal(c.state.error,'')
   assert.equal(c.state.values.TECHNICAL_REQUIREMENTS,draft.technicalRequirements)
   assert.ok(approvalSnapshotFields(model,'CHANGE_CERTIFICATE').includes('technicalRequirements'))
   await c.state.submit()
   assert.equal(c.state.error,'')
   assert.equal(calls[0].get('structuredValues[TECHNICAL_REQUIREMENTS]'),draft.technicalRequirements)
  }finally{c.app.unmount()}
 }
})

for (const [type, classification, slot, submissionType] of [
 ['DOMESTIC','第二类','file'], ['CE','Class IIa','file'], ['FDA','Class I','fdaListingFiles','EXEMPT']
]) test('private upload draft restores active slots and retries exactly once: ' + type, async () => {
 let pending, saved
 const saves = [], submissions = []
 const c = mount('upload/UploadDialog.vue', { modelValue:false }, uploadApi({
  saveUploadDraft: async data => {
   saves.push(data)
   if (saves.length === 1) throw new Error('暂存连接失败')
   const form = JSON.parse(data.get('formJson'))
   const files = [{id:38,slot,name:'test.png',type:'image/png',size:8}]
   saved = {id:data.get('id'), revision:Number(data.get('revision'))+1, form, files}
   return saved
  },
  getUploadDraft: async id => { assert.equal(id,saved.id); return structuredClone(saved) },
  submitRegistrationCertificateUpload: async (data, key) => {
    submissions.push({data, key})
    if(submissions.length === 1) throw Object.assign(new Error('拒绝本次送审'), { code: 400 })
    await new Promise(resolve=>{pending=resolve})
  }
 }))
 try {
  c.props.modelValue = true
  await drain()
  const s = c.state
  s.facts.certificateType = type
  await drain()
  s.facts.classification = classification
  if (submissionType) s.facts.submissionType = submissionType
  if (type === 'CE') s.facts.ceCertificates = [{revision:'Rev.00',certificateNo:'ABC',issueDate:'2025-10-10'},{revision:'Rev.01',certificateNo:'DEF',issueDate:'2026-03-02'}]
  s.companyId=10
  await drain()
  s.projectCodeIds=['11','12']
  s.domesticTechnicalFiles=[]
  s.domesticInstructionFiles=[]
  const key = slot === 'file' ? 'files' : slot
  s[key] = [raw('test.png')]
  assert.equal(s.readyForApproval,false)
  await s.saveDraft()
  assert.match(s.error,/暂存连接失败/)
  assert.ok(s[key][0].raw)
  await s.saveDraft()
  assert.equal(saves[0].get('id'),saves[1].get('id'))
  assert.equal(saves[0].get('saveKey'),saves[1].get('saveKey'))
  assert.equal(saves[1].getAll(slot).length,1)
  assert.equal(s.draftRevision,1)
  s.productName = '已更新'
  await s.saveDraft()
  assert.equal(saves[2].get('id'),saved.id)
  assert.equal(saves[2].get('revision'),'1')
  assert.notEqual(saves[1].get('saveKey'),saves[2].get('saveKey'))
  assert.deepEqual(saves[2].getAll('draftFileIds'),['38'])
  assert.equal(saves[2].has(slot),false)
  assert.equal(submissions.length,0)
  c.props.modelValue=false
  await drain()
  s.handleClosed()
  c.props.draftId=saved.id
  c.props.modelValue=true
  await drain()
  assert.equal(s.prefillError,'')
  assert.equal(s.productName,'已更新')
  assert.equal(s.facts.certificateType,type)
  assert.equal(s.facts.classification,classification)
  assert.deepEqual([...s.projectCodeIds],['11','12'])
  assert.equal(s[key][0].draftFileId,38)
  assert.equal(s.draftRevision,2)
  if(type==='DOMESTIC')Object.assign(s.facts,domestic())
  if(type==='CE'){
   assert.deepEqual(s.facts.ceCertificates.map(row=>[row.certificateNo,row.issueDate]),[['ABC','2025-10-10'],['DEF','2026-03-02']])
   Object.assign(s.facts,{productNameEn:'Test CE',notifiedBodyCode:'0123',approvalDate:'2026-01-01',expiryDate:'2030-01-01'})
  }
  if(type==='FDA')Object.assign(s.facts,{productNameEn:'Test FDA',productCode:'ABC',regulationCode:'CFR1',listingNumber:'D1',listingDate:'2026-01-01',factoryRegistrationStatus:'ACTIVE'})
  if(type!=='DOMESTIC') { s.productName='';s.facts.ownProduct=false }
  s.entrustedProduction=false
  s.selfProduction=true
  await drain()
  assert.equal(s.readyForApproval,true,s.formHint)
  await s.submit()
  assert.match(s.error,/拒绝本次送审/)
  assert.equal(s[key][0].draftFileId,38)
  assert.equal(s.readyForApproval,true)
  const a=s.submit(), b=s.submit()
  await drain()
  assert.equal(submissions.length,2)
  assert.equal(submissions[0].key,submissions[1].key)
  assert.equal(submissions[1].data.get('draftId'),saved.id)
  assert.equal(submissions[1].data.get('draftRevision'),'2')
  assert.deepEqual(submissions[1].data.getAll('draftFileIds'),['38'])
  assert.equal(submissions[1].data.has(slot),false)
  pending()
  await Promise.all([a,b])
  assert.equal(c.messages.at(-1)[0],'success')
 } finally { c.app.unmount() }
})

for (const submissionType of ['TRADITIONAL_510K','SPECIAL_510K','ABBREVIATED_510K'])
 test(submissionType+' 仅按当前客户、信函状态计入进度，保留两种商品名和日期，往返豁免清空材料',async()=>{
 const calls=[]
 const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>{
   calls.push(data)
   if (calls.length === 1) throw Object.assign(new Error('退回修改申报类型'), { code: 400 })
 }}))
 try{
  c.props.modelValue=true
  await drain()
  const s=c.state
  s.facts.certificateType='FDA'
  await drain()
  await fillUpload(s,{...heldK(),submissionType,customerName:'历史不可带入'})
  s.productName=''
  s.files=[raw('se.pdf')]
  s.fdaSummaryFiles=[raw('summary.pdf')]
  assert.deepEqual(s.completion.missing,['Indications for Use'])
  s.fdaIndicationsFiles=[raw('indications.pdf')]
  assert.equal(s.readyForApproval,true,s.formHint)
  for(const key of ['productNameEn','productCode','approvalDate','customerTradeName','certificateHolder','customerHeld']){
    const prev=s.facts[key]
    s.facts[key]=key==='customerHeld'?undefined:'   '
    assert.equal(s.readyForApproval,false,key)
    assert.ok(s.completion.missing.includes(factsModule.certificateFactLabel(s.facts,key)),s.formHint)
    s.facts[key]=prev
  }
  s.facts.tradeName=''
  assert.equal(s.readyForApproval,true)
  s.facts.customerHeld=false
  assert.deepEqual(s.completion.missing,['商品名'])
  s.facts.tradeName='Internal'
  assert.equal(s.readyForApproval,true)
  s.facts.customerHeld=true
  s.facts.approvalLetterStatus='REVOKED'
  assert.deepEqual(s.completion.missing,['撤销日期'])
  s.facts.approvalLetterRevocationDate='2026-01-12'
  assert.equal(s.readyForApproval,true)
  await s.submit()
  assert.equal(calls.length, 1, s.error)
  assert.equal(s.error, '退回修改申报类型')
  const sent=JSON.parse(calls[0].get('factsJson'))
  assert.equal(sent.customerName,undefined)
  assert.equal(sent.customerTradeName,'Client brand')
  assert.equal(sent.tradeName,'Internal')
  assert.equal(sent.approvalDate,'2025-12-01')
  assert.equal(sent.approvalLetterRevocationDate,'2026-01-12')
  assert.equal(calls[0].get('productName'),'')
  assert.equal(calls[0].getAll('fdaIndicationsFiles').length,1)
  const valid={...sent,approvalLetterStatus:'VALID'}
  factsModule.validateCreationFacts(valid)
  assert.equal('approvalLetterRevocationDate' in valid,false)
  assert.equal(valid.approvalDate,sent.approvalDate)
  s.facts.submissionType='EXEMPT'
  await drain()
  assert.equal(s.files.length+s.fdaIndicationsFiles.length+s.fdaSummaryFiles.length,0)
  assert.equal(s.readyForApproval,true,s.formHint)
  s.fdaListingFiles=[raw('listing.png')]
  await s.submit()
  assert.equal(calls.length, 2, s.error)
  const exempt=JSON.parse(calls[1].get('factsJson'))
  for(const key of ['approvalDate','approvalLetterStatus','approvalLetterRevocationDate','kpNumber','customerName','customerHeld','certificateHolder','customerTradeName'])assert.equal(key in exempt,false,key)
  assert.equal(calls[1].has('file'),false)
  assert.equal(calls[1].getAll('fdaListingFiles').length,1)
  s.facts.submissionType=submissionType
  await drain()
  assert.equal(s.fdaListingFiles.length,0)
  assert.equal(s.readyForApproval,false)
 }finally{c.app.unmount()}
})
