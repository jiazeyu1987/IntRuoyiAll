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
  if(id==='vue')return vue
  if(id==='@/utils/businessTime')return loadTs('src/utils/businessTime.ts')
  if (id === '../shared/interruptedSubmission') return require('./registration-form-session.cjs')
  if(id==='element-plus')return {ElDialog:{}}
  if(id==='@/config/axios')return {default:{post:api.directSave}}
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
  if(id.startsWith('../shared/')&&!id.endsWith('.vue'))return loadTs('src/views/dcc/registration-certificate/shared/'+id.split('/').pop()+'.ts')
  if(id==='./modifyMaterials')return loadTs('src/views/dcc/registration-certificate/modify/modifyMaterials.ts')
  if(id==='./renewalPayload'){
   const out={}
   new Function('exports','require',transpile(fs.readFileSync('src/views/dcc/registration-certificate/modify/renewalPayload.ts','utf8')))(out,name=>name.endsWith('/facts')?factsModule:api)
   return out
  }
  if(id==='./fdaChange'||id==='../change/fdaChange')return loadTs('src/views/dcc/registration-certificate/change/fdaChange.ts')
  if(id.endsWith('.vue'))return {default:{}}
  throw Error('unexpected import '+id)
 },()=>({success:value=>messages.push(['success',value]),error:value=>messages.push(['error',value]),alert:async value=>messages.push(['alert',value])}),{getElementById:()=>null})
 exports.default.render=()=>vue.h('section')
 const renderer=vue.createRenderer({createElement:()=>({children:[]}),createComment:()=>({children:[]}),createText:()=>({children:[]}),insert:(c,p)=>p.children.push(c),remove(){},setText(){},setElementText(){},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const reactive=vue.reactive(props),app=renderer.createApp({render:()=>vue.h(exports.default,reactive)}),host=app.mount({children:[]})
 const state=host.$.subTree.component.setupState
 if(path==='upload/UploadDialog.vue')vue.watch(()=>state.hydrating,loading=>{if(!loading){state.domesticTechnicalFiles=[raw('technical.pdf')];state.domesticInstructionFiles=[raw('instructions.pdf')]}},{flush:'post'})
 return {props:reactive,state,app,messages}
}
const domestic=()=>({certificateType:'DOMESTIC',ownProduct:false,certificateStatus:'VALID',classification:'第二类',certificateNo:'原证号',projectCode:'CUSTOMER-PRJ-01',firstObtainedDate:'2024-01-01',effectiveDate:'2024-01-02',expiryDate:'2030-01-01',ceCertificates:[]})
const uploadApi=extra=>({getUploadOwnerCompanies:async()=>[{id:10,name:'公司'}],getUploadProjectCodes:async()=>[{id:11,projectCode:'P-11'},{id:12,projectCode:'P-12'}],getUploadEntrustedEnterprises:async()=>[],...extra})
async function fillUpload(s,facts){s.facts=facts;await drain();s.companyId=10;await drain();if(!s.projectCodeIds.length)s.projectCodeIds=[11];s.productName='测试产品';s.entrustedProduction=false;s.selfProduction=true;await drain()}
const managerPermissions=['dcc:registration-certificate:access-request:approve','dcc:registration-certificate:upload:create','dcc:registration-certificate:query-current']
const raw=name=>({name,raw:new Blob([name],{type:'application/pdf'})})


const dates=loadTs('src/views/dcc/registration-certificate/shared/validityDates.ts')
test('自然年首批及延续日期精确计算',()=>{assert.equal(dates.initialExpiryFromEffectiveDate('2026-06-19'),'2031-06-18');assert.equal(dates.initialExpiryFromEffectiveDate('2024-02-29'),'2029-02-27');assert.equal(dates.addNaturalYears('2026-12-28',5),'2031-12-28');assert.equal(dates.addNaturalYears('2024-02-29',5),'2029-02-28')})
const fixture=async(roles,versionType)=>{
 const calls=[]
 const api={getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,snapshotId:50,rowVersion:3,snapshotRevision:2,versionNo:2,status:'PENDING_EFFECTIVE',ownerCompanyId:10,ownProduct:false,projectCodeId:11,projectCode:'P11',productName:'原产品',entrustedProduction:false,selfProduction:true,factsJson:JSON.stringify({...domestic(),approvalDate:'2024-01-01',projectCodeIds:[11]})}),getApprovedMaterials:async()=>({files:[]}),getAttributeCompanies:async()=>[{id:10,name:'本公司'}],getAttributeProjects:async()=>[{id:11,projectCode:'P11'}],directSave:async data=>{calls.push(data);return {impact:'待生效证已重算'}}}
 const c=mount('modify/ModifyDialog.vue',{modelValue:false,certificateId:100,versionId:200,versionType},api,[],roles);c.props.modelValue=true;await drain();return {...c,calls}
}
test('经理无直接修改权，管理员可载入待生效版本',async()=>{const m=await fixture(['dcc_registration_certificate_manager']);try{assert.match(m.state.error,/仅系统管理员/)}finally{m.app.unmount()}const a=await fixture(['tenant_admin']);try{assert.equal(a.state.error,'');assert.equal(a.state.detail.versionId,200);assert.equal('canRenew' in a.state,false)}finally{a.app.unmount()}})
test('管理员单更说明书与日期纠错始终保存目标版本',async()=>{const c=await fixture(['super_admin']);try{const s=c.state;s.reason='日期和说明书修正';s.factsChanges.expiryDate='2031-05-07';s.materialChanges={domesticInstructionFiles:[raw('新说明书.pdf')]};await drain();await s.submit();await drain();assert.equal(s.error,'');assert.equal(c.calls.length,1);const data=c.calls[0].data;assert.equal(data.get('versionId'),'200');assert.equal(data.get('snapshotId'),'50');assert.equal(data.getAll('domesticInstructionFiles').length,1);assert.equal(JSON.parse(data.get('input')).factsChanges.expiryDate,'2031-05-07');assert.ok(c.messages.some(row=>row[0]==='alert'))}finally{c.app.unmount()}})

test('说明书单更只发本页签材料和INSTRUCTIONS_ONLY，不带正式批件或其他字段',async()=>{
 const calls=[]
 const api={getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,snapshotId:50,rowVersion:3,productName:'原产品',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]',factsJson:JSON.stringify({...domestic(),approvalDate:'2024-01-01'})}),getApprovedMaterials:async()=>({files:[]}),submitRegistrationCertificateChange:async(id,data)=>calls.push({id,data})}
 const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100,versionId:200}},api)
 try{c.props.modelValue=true;await drain();assert.equal(c.state.error,'');c.state.instructionsOnly=true;c.state.instructionFiles=[raw('说明书一.pdf'),raw('说明书二.pdf')];c.state.approvalDate='2026-01-01';c.state.instructionDate='2026-12-24';c.state.values.PRODUCT_NAME='不应提交';await c.state.submit();await drain();assert.equal(c.state.error,'');assert.equal(calls.length,1);const data=calls[0].data;assert.equal(data.get('approvalDate'),'2026-12-24');assert.deepEqual(data.getAll('changeTypes'),['INSTRUCTIONS_ONLY']);assert.equal(data.getAll('domesticInstructionFiles').length,2);assert.equal(data.has('file'),false);assert.equal(data.has('structuredValues[PRODUCT_NAME]'),false)}finally{c.app.unmount()}
})

test('各类型修改带出所有适用事实和历史文本，附件与系统项目归属独立发送',async()=>{
 const variants=[{...domestic(),approvalDate:'2024-01-01'}, {certificateType:'DOMESTIC',classification:'第一类',certificateNo:'备案001',approvalDate:'2026-01-01',ownProduct:true}, {certificateType:'CE',classification:'Class I',productNameEn:'CE Device',notifiedBodyCode:'0123',approvalDate:'2024-01-01',expiryDate:'2030-01-01',effectiveDate:'2024-02-01',ceCertificates:[{revision:'Rev.00',certificateNo:'CE01'}],modelSpecifications:['Model A'],ownProduct:true}, ...['TRADITIONAL_510K','PMA','EXEMPT'].map(submissionType=>({certificateType:'FDA',classification:'Class II',productNameEn:'FDA Device',tradeName:'Trade',submissionType,regulationCode:'21 CFR 870.1330',productCode:'DYB',listingNumber:'D001',listingDate:'2026-01-01',customerHeld:false,factoryRegistrationStatus:'ACTIVE',...(submissionType==='EXEMPT'?{}:{kpNumber:submissionType==='PMA'?'P001':'K001',approvalDate:'2025-01-01',approvalLetterStatus:'VALID'}),ownProduct:true}))]
 for(const source of variants){
  const facts={...source,projectCodeIds:[11],remark:'历史备注'}
  const writes=[];const detail={certificateId:100,versionId:200,snapshotId:50,rowVersion:3,snapshotRevision:2,versionNo:2,status:'CURRENT',ownerCompanyId:10,productName:'历史中文名',modelSpecification:'历史型号文本',technicalRequirements:'历史技术要求',intendedUse:'历史用途',entrustedProduction:false,selfProduction:true,factsJson:JSON.stringify(facts)}
  const api={getRegistrationCertificateDetail:async()=>detail,getApprovedMaterials:async()=>({files:[]}),getRegistrationArchive:async()=>({version:{id:200,status:'CURRENT'},snapshotId:50,snapshots:[{id:50,versionId:200,revisionNo:1,factsJson:JSON.stringify(facts)}],changes:[],applications:[],renewal:undefined,modifications:[],fdaSelections:[{snapshotId:50,kpNumber:facts.kpNumber,parts:[],errors:[]}],files:[]}),getAttributeCompanies:async()=>[{id:10,name:'本公司'}],getAttributeProjects:async()=>[{id:11,projectCode:'P11'}],directSave:async options=>{writes.push(options);return {}}}
  const c=mount('modify/ModifyDialog.vue',{modelValue:false,certificateId:100,versionId:200},api,[],['tenant_admin'])
  try{c.props.modelValue=true;await drain();const x=c.state;assert.equal(x.error,'');assert.equal(x.snapshotChanges.productName,'历史中文名');assert.equal(x.snapshotChanges.technicalRequirements,'历史技术要求');assert.equal(x.factsChanges.remark,'历史备注');assert.deepEqual(x.projectIds,['11']);for(const key of x.selectedFactFields)assert.equal(x.lockedFields.includes(key),key==='certificateStatus'||(key==='expiryDate'&&facts.certificateType==='DOMESTIC'),key);x.reason='逐类型管理员修正';if(source.classification==='第一类'){x.snapshotChanges.productName='备案新名称'}else{x.factsChanges.remark='新备注';x.snapshotChanges.technicalRequirements='修订技术要求'}await x.submit();assert.equal(x.error,'');assert.equal(writes.length,1);const input=JSON.parse(writes[0].data.get('input'));assert.deepEqual(input.projectCodeIds,['11']);assert.equal(input.reason,'逐类型管理员修正');assert.equal(writes[0].data.get('versionId'),'200');assert.equal(x.beforeFacts.remark,'历史备注');assert.equal(detail.technicalRequirements,'历史技术要求')}finally{c.app.unmount()}
 }
})


test('国内正式变更锁主证日期与分类，备案批准日期仍可改，CE/FDA不套国内锁',async()=>{
 for(const source of [{...domestic(),approvalDate:'2024-01-01'}, {...domestic(),classification:'第一类'}, {certificateType:'CE',classification:'Class I'}, {certificateType:'FDA',classification:'Class II',submissionType:'EXEMPT'}]){
  const api={getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,snapshotId:50,rowVersion:3,productName:'原产品',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]',factsJson:JSON.stringify(source)}),getRegistrationCertificateEvidence:async()=>({files:[]}),getRegistrationArchive:async()=>({files:[],snapshots:[],fdaSelections:[]})}
  const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100,versionId:200}},api)
  try{c.props.modelValue=true;await drain();const locks=JSON.parse(JSON.stringify(c.state.domesticCertificateLocks));assert.deepEqual(locks,source.certificateType==='DOMESTIC'&&source.classification!=='第一类'?['approvalDate','firstObtainedDate','effectiveDate','expiryDate']:[]);assert.equal(c.state.lockedFields.includes('classification'),source.certificateType==='DOMESTIC')}finally{c.app.unmount()}
 }
 const source=fs.readFileSync('src/views/dcc/registration-certificate/change/ChangeDialog.vue','utf8')
 assert.match(source, /section="certificate" :approved="facts.certificateType === 'DOMESTIC'" :locked-fields="domesticCertificateLocks"/)
})

test('国内管理员修改必填字段被清空时在提交前给出具体提示',async()=>{
 for(const key of ['certificateNo','approvalDate','firstObtainedDate','effectiveDate']){
  const c=await fixture(['tenant_admin'])
  try{c.state.reason='必填核验';c.state.factsChanges[key]='';await drain();await c.state.submit();assert.equal(c.calls.length,0,key);assert.match(c.state.error,/请填写/,key)}finally{c.app.unmount()}
 }
})

test('新建仅按生效日期计算，支持暂存回填、未填写、清空、跨年和闰年',async()=>{
  for(const classification of ['第二类','第三类']){
    const modelValue={...domestic(),classification,approvalDate:'2025-06-30',effectiveDate:'2026-06-19',expiryDate:'2030-06-29'}
    const c=mount('upload/CreationFactsFields.vue',{section:'certificate',modelValue})
    try{
      const model=c.props.modelValue
      assert.equal(model.expiryDate,'2031-06-18')
      model.approvalDate='2025-07-01'
      await drain()
      assert.equal(model.expiryDate,'2031-06-18')
      for(const [effective,expiry] of [['2027-01-01','2031-12-31'],['2028-02-29','2033-02-27'],['2027-03-01','2032-02-29'],[null,undefined]]){
        model.effectiveDate=effective
        await drain()
        assert.equal(model.expiryDate,expiry)
      }
    }finally{c.app.unmount()}
  }
})
test('备案、CE、FDA 和变更保持原有效期',async()=>{
  for(const [certificateType,classification,approved] of [['DOMESTIC','第一类',false],['CE','Class IIa',false],['FDA','Class II',false],['DOMESTIC','第二类',true]]){
    const modelValue={certificateType,classification,expiryDate:certificateType==='CE'||approved?'2034-01-01':undefined}
    const expiry=modelValue.expiryDate
    const c=mount('upload/CreationFactsFields.vue',{section:'certificate',modelValue,approved})
    try{
      c.props.modelValue.effectiveDate='2026-06-19'
      await drain()
      assert.equal(c.props.modelValue.expiryDate,expiry)
    }finally{c.app.unmount()}
  }
})
test('修改批准日期保留历史有效期，改生效日期仅重算首次注册，撤回修改还原',async()=>{
  for(const type of ['INITIAL_CERTIFICATE','RENEWAL_CERTIFICATE']){
    const c=await fixture(['super_admin'],type)
    try{
      const model=c.state.factsChanges
      model.approvalDate='2024-01-02'
      await drain()
      assert.equal(model.expiryDate,'2030-01-01')
      model.effectiveDate='2026-06-19'
      await drain()
      assert.equal(model.expiryDate,type==='INITIAL_CERTIFICATE'?'2031-06-18':'2030-01-01')
      model.effectiveDate='2024-01-02'
      await drain()
      assert.equal(model.expiryDate,'2030-01-01')
    }finally{c.app.unmount()}
  }
})
