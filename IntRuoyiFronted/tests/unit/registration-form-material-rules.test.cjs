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
const loadTs=file=>{const exports={};new Function('exports','require',transpile(fs.readFileSync(file,'utf8')))(exports,id=>id==='vue'?vue:id==='@/utils/uuid'?{createSecureUuid:()=>require('node:crypto').randomUUID()}:loadTs(id.startsWith('@/')?'src/'+id.slice(2)+'.ts':pathModule.join(pathModule.dirname(file),id+'.ts')));return exports}
const drain=async()=>{for(let i=0;i<30;i++)await Promise.resolve();await vue.nextTick()}
function mount(path,props,api={},permissions=[],roles=[]){
 const source=fs.readFileSync('src/views/dcc/registration-certificate/'+path,'utf8')
 const script=compileScript(parse(source).descriptor,{id:path})
 const template=compileTemplate({id:path,source:parse(source).descriptor.template.content,compilerOptions:{bindingMetadata:script.bindings}});assert.deepEqual(template.errors,[])
 const exports={},messages=[]
 new Function('exports','require','useMessage',transpile(script.content))(exports,id=>{
  if (id === '../shared/interruptedSubmission') return require('./registration-form-session.cjs')
  if(id==='vue')return vue
  if(id==='element-plus')return {ElDialog:{}}
  if(id==='@/utils/uuid')return {createSecureUuid:()=>require('node:crypto').randomUUID()}
  if(id==='./draftMaterials')return loadTs('src/views/dcc/registration-certificate/upload/draftMaterials.ts')
  if(id==='@/store/modules/user')return {useUserStore:()=>({getRoles:roles})}
  if(id==='element-plus/es/locale/lang/zh-cn')return require('element-plus/lib/locale/lang/zh-cn')
  if(id==='@/api/dcc/registrationCertificate')return {getUploadEntrustedEnterprises:async()=>[],...api}
  if(id==='../shared/approvedMaterials')return {getApprovedMaterials:async(id,version,snapshot)=> (await api.getApprovedMaterials(id,version,snapshot)).files}
  if(id==='@/api/dcc/registrationCertificate/archive')return {getRegistrationArchive:api.getRegistrationArchive}
  if(id==='@/api/common/filePreview')return {buildDccRegistrationCertificatePreviewSource:businessFileId=>({type:'DCC_REGISTRATION_CERTIFICATE',businessFileId})}
  if(id==='@/utils')return {generateUUID:()=> 'test-key'}
  if(id==='@/utils/permission')return {checkPermi:requested=>requested.some(permission=>permissions.includes(permission))}
  if(id.endsWith('/applicationDisplay'))return loadDisplayModule('src/views/dcc/registration-certificate/shared/applicationDisplay.ts')
  if(id.endsWith('/state')){const state={};new Function('exports',transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/state.ts','utf8')))(state);return state}
  if(id.endsWith('/facts'))return factsModule
  if(id.startsWith('../shared/')&&!id.endsWith('.vue'))return loadTs('src/views/dcc/registration-certificate/shared/'+id.split('/').pop()+'.ts')
  if(id==='./fdaChange')return loadTs('src/views/dcc/registration-certificate/change/fdaChange.ts')
  if(id.endsWith('.vue'))return {default:{}}
  throw Error('unexpected import '+id)
 },()=>({success:value=>messages.push(['success',value]),error:value=>messages.push(['error',value])}))
 exports.default.render=()=>vue.h('section')
 const renderer=vue.createRenderer({createElement:()=>({children:[]}),createComment:()=>({children:[]}),createText:()=>({children:[]}),insert:(c,p)=>p.children.push(c),remove(){},setText(){},setElementText(){},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const reactive=vue.reactive(props),app=renderer.createApp({render:()=>vue.h(exports.default,reactive)}),host=app.mount({children:[]})
 const state=host.$.subTree.component.setupState

 return {props:reactive,state,app,messages}
}
const domestic=()=>({certificateType:'DOMESTIC',ownProduct:false,certificateStatus:'VALID',classification:'第二类',certificateNo:'原证号',projectCode:'CUSTOMER-PRJ-01',approvalDate:'2024-01-01',firstObtainedDate:'2024-01-01',effectiveDate:'2024-01-02',expiryDate:'2028-12-31',ceCertificates:[]})
test('驳回的延续回填原申请，重新按当前证件复算日期，提交保留来源', async () => {
  const calls=[]
  const certificate={certificateId:100,versionId:200,rowVersion:8,expiryDate:'2026-12-28',factsJson:JSON.stringify(domestic())}
  const retry={id:471,approvalDate:'2026-04-10',effectiveDate:'2026-12-29',expiryDate:'2031-12-27'}
  const c=mount('renewal/RenewalDialog.vue',{modelValue:true,certificate,retry},{submitRegistrationCertificateRenewal:async(id,data)=>calls.push(data)})
  try {
    await drain()
    assert.equal(c.state.form.approvalDate,'2026-04-10')
    assert.equal(c.state.form.effectiveDate,'2026-12-29')
    assert.equal(c.state.form.expiryDate,'2031-12-28')
    assert.equal(c.state.renewalDifference,'')
    c.state.form.effectiveDate='2026-12-28'
    assert.match(c.state.renewalDifference,/重叠/)
    c.state.form.effectiveDate='2026-12-30'
    assert.match(c.state.renewalDifference,/空档/)
    c.state.form.effectiveDate='2026-12-29'
    c.state.formRef={validate:async()=>true}
    c.state.selectedFile=new Blob(['renewal'],{type:'application/pdf'})
    await c.state.submit()
    assert.equal(calls[0].get('sourceRequestId'),'471')
    assert.equal(calls[0].get('expiryDate'),'2031-12-28')
  } finally {c.app.unmount()}
})
test('二次延续不读取或提交历史手工作废选择，由审批后的日期切换处理批件', async () => {
  const visits = [], submitted = []
  const certificate = { certificateId:100, versionId:200, rowVersion:8,
    factsJson:JSON.stringify({...domestic(), domesticChangeIds:['901',902,903,906]}) }
  const c = mount('renewal/RenewalDialog.vue', {modelValue:true, certificate}, {
    getRegistrationArchive: async (id, version) => {
      assert.equal(id,100); assert.equal(version,200)
      return {relatedVersionIds:[198], files:[
        {id:41,ownerType:'CHANGE',ownerId:906,originalName:'F.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND',accessVersionId:'200'},
        {id:42,ownerType:'CHANGE',ownerId:902,originalName:'other-version.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND',accessVersionId:199},
        {id:43,ownerType:'CHANGE',ownerId:902,originalName:'void.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'VOIDED',accessVersionId:200}
      ], domesticDecisions:[
        {changeId:901,sourceVersionId:198,approvalDate:'2026-01-01',status:'APPLIED'},
        {changeId:'902',sourceVersionId:199,approvalDate:'2026-02-01',status:'APPLIED'},
        {changeId:906,sourceVersionId:199,approvalDate:'2026-02-02',status:'APPLIED'},
        {changeId:903,sourceVersionId:197,status:'VOIDED'}, {changeId:900,sourceVersionId:197,status:'APPLIED'}
      ]}
    },
    getRegistrationCertificateHistory:async (id, version) => {
      assert.equal(id,100); visits.push(String(version))
      if(String(version)==='198')return [{changeId:'901',changeStatus:'APPLIED',originalFileName:'A.pdf'}]
      return [{changeId:904,changeStatus:'APPLIED',originalFileName:'D.pdf'},
        {changeId:'904',changeStatus:'APPLIED',originalFileName:'D.pdf'}, {changeId:905,changeStatus:'REJECTED'}]
    },
    submitRegistrationCertificateRenewal:async(id,data)=>submitted.push(data)
  })
  try {
    await drain()
    assert.equal(c.state.submitError,'')
    assert.deepEqual(visits,[])
    assert.equal('appliedChanges' in c.state,false)
    c.state.formRef={validate:async()=>true}
    Object.assign(c.state.form,{approvalDate:'2026-02-02',effectiveDate:'2026-02-03',expiryDate:'2031-01-01'})
    c.state.selectedFile=new Blob(['primary'],{type:'application/pdf'})
    c.state.voidChangeIds=['901','904']
    await c.state.submit()
    assert.deepEqual(submitted[0].getAll('voidChangeIds'),[])
    assert.equal(submitted[0].get('voidOriginalCertificate'),null)
    assert.equal(submitted[0].get('currentVersionId'),'200')
    assert.equal(submitted[0].get('approvalDate'),'2026-02-02')
  } finally { c.app.unmount() }
})
test('延续不依赖旧勾选记录且重新打开清除旧选择，缺本次主件仍阻止提交', async () => {
  let submitted=0
  const certificate={certificateId:100,versionId:200,rowVersion:8,factsJson:JSON.stringify({...domestic(),domesticChangeIds:[901]})}
  const c=mount('renewal/RenewalDialog.vue',{modelValue:false,certificate},{
    getRegistrationCertificateHistory:async()=>[],getRegistrationArchive:async()=>({relatedVersionIds:[],domesticDecisions:[]}),
    submitRegistrationCertificateRenewal:async()=>submitted++
  })
  try {
    c.props.modelValue=true;await drain()
    assert.equal('voidChangeIds' in c.state,false)
    assert.equal(c.state.submitError,'')
    c.state.formRef={validate:async()=>true}
    Object.assign(c.state.form,{approvalDate:'2026-02-02',effectiveDate:'2026-02-03',expiryDate:'2033-12-31'})
    await c.state.submit();assert.equal(submitted,0)
  } finally {c.app.unmount()}
})
const uploadApi=extra=>({getUploadOwnerCompanies:async()=>[{id:10,name:'公司'}],getUploadProjectCodes:async()=>[{id:11,projectCode:"P-11"}],getUploadEntrustedEnterprises:async()=>[],...extra})
async function fillUpload(s,facts){s.facts=facts;await drain();s.companyId=10;await drain();s.projectCodeIds=['11'];s.productName='测试产品';s.entrustedProduction=false;s.selfProduction=true}
const managerPermissions=['dcc:registration-certificate:access-request:approve','dcc:registration-certificate:upload:create','dcc:registration-certificate:query-current']
const raw=name=>({name,raw:new Blob([name],{type:'application/pdf'})})

test('Shanghai domestic creation requires all five material categories; removal restores the error',async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({getUploadOwnerCompanies:async()=>[{id:10,name:"上海瑛泰医疗器械股份有限公司"}],submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{
  c.props.modelValue=true;await drain();await fillUpload(c.state,{...domestic(),certificateStatus:undefined});c.state.files=[raw('certificate.pdf')]
  await c.state.submit();assert.match(c.state.error,/型号规格表/)
  c.state.domesticModelFiles=[raw('model.pdf')]
  await c.state.submit();assert.match(c.state.error,/技术要求/);assert.equal(calls.length,0)
  c.state.domesticTechnicalFiles=[raw('tech1.pdf'),raw('tech2.pdf')]
  await c.state.submit();assert.match(c.state.error,/说明书/)
  c.state.domesticInstructionFiles=[raw('instructions.pdf')]
  await c.state.submit();assert.match(c.state.error,/其他/)
  c.state.domesticOtherFiles=[raw('other.pdf')]
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].getAll('domesticTechnicalFiles').length,2);assert.equal(calls[0].getAll('domesticInstructionFiles').length,1)
  assert.equal(calls[0].getAll('domesticModelFiles').length,1)
  c.state.domesticTechnicalFiles=[];await c.state.submit();assert.match(c.state.error,/技术要求/);assert.equal(calls.length,1)
 }finally{c.app.unmount()}
})

for(const submissionType of ['TRADITIONAL_510K','SPECIAL_510K','ABBREVIATED_510K'])test(`${submissionType} requires three separate categories and does not accept old Labeling`,async()=>{
 const calls=[],c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
 try{
  c.props.modelValue=true;await drain();c.state.facts.certificateType='FDA';await drain()
  await fillUpload(c.state,{certificateType:'FDA',approvalDate:'2026-01-01',productNameEn:'Test device',productCode:'DQY',ownProduct:false,classification:'Class II',tradeName:'无',submissionType,kpNumber:'K260001',regulationCode:'21 CFR 870',listingNumber:'D1',listingDate:'2026-01-01',customerHeld:false,approvalLetterStatus:'VALID',factoryRegistrationStatus:'ACTIVE'})
  c.state.files=[raw('SE.pdf')];c.state.fdaOtherFiles=[raw('other.pdf')]
  await c.state.submit();assert.match(c.state.error,/Indications|Summary/);assert.equal(calls.length,0)
  c.state.fdaSummaryFiles=[raw('summary.pdf')];c.state.fdaLabelingFiles=[raw('old-label.pdf')]
  await c.state.submit();assert.match(c.state.error,/Indications for Use/);assert.equal(calls.length,0)
  c.state.fdaLabelingFiles=[];c.state.fdaIndicationsFiles=[raw('ifu.pdf')]
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1)
  assert.equal(calls[0].getAll('fdaIndicationsFiles').length,1);assert.equal(calls[0].getAll('fdaLabelingFiles').length,0)
  c.state.facts.submissionType='PMA';await drain();assert.equal(c.state.files.length,0);assert.equal(c.state.fdaIndicationsFiles.length,0)
 }finally{c.app.unmount()}
})

const fda=()=>({certificateType:'FDA',approvalDate:'2026-01-01',productNameEn:'Test device',productCode:'DQY',ownProduct:false,classification:'Class II',tradeName:'无',submissionType:'TRADITIONAL_510K',kpNumber:'K260001',regulationCode:'21 CFR 870',listingNumber:'D1',listingDate:'2026-01-01',customerHeld:false,approvalLetterStatus:'VALID',factoryRegistrationStatus:'ACTIVE',fdaFileReferences:{FDA_SE_LETTER:[1],FDA_PRODUCT_DESCRIPTION_SUMMARY:[2],FDA_INDICATIONS_FOR_USE:[3]}})
const kKinds=['FDA_SE_LETTER','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_INDICATIONS_FOR_USE']
const kNames=['A1.pdf','B1.pdf','C1.pdf']
const current510=(facts=fda(),ids=[1,2,3])=>{
  const files=kKinds.map((kind,i)=>({
    id:i+1,ownerType:'VERSION',ownerId:200,fileKind:i===0?'REGISTRATION_CERTIFICATE':kind,
    originalName:kNames[i],fileStatus:'BOUND'
  }))
  return {
    version:{id:200,status:'CURRENT'},snapshotId:300,
    snapshots:[{id:300,versionId:200,revisionNo:1,factsJson:JSON.stringify(facts)}],
    changes:[],files:[...files,{...files[0],id:4,fileKind:'FDA_PRODUCT_DESCRIPTION_LABELING',originalName:'legacy.pdf'}],
    fdaSelections:[{snapshotId:300,kpNumber:facts.kpNumber,errors:[],parts:files.filter(f=>ids.includes(f.id)).map(f=>({
      category:kKinds[f.id-1],fileId:f.id,sourceSnapshotId:300,ownerType:f.ownerType,ownerId:f.ownerId,fileKind:f.fileKind
    }))}]
  }
}
const open510=async(original=fda(),archive=current510(original),rejected)=>{
  const calls=[]
  const draft={productName:'原产品',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'}
  const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100},requestId:rejected?91:undefined},{
    getRegistrationCertificateDetail:async()=>({...draft,certificateId:100,versionId:200,snapshotId:300,rowVersion:8,factsJson:JSON.stringify(original)}),
    getRegistrationArchive:async(id,v)=>{assert.equal(id,100);assert.equal(v,200);return archive},
    getMyRegistrationCertificateUpload:async()=>({
      request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify({
        operation:'CHANGE_CERTIFICATE',draft,targetKpNumber:rejected.kpNumber,factsJson:JSON.stringify(rejected)
      })},
      files:kKinds.map((fileKind,i)=>({id:100+i,fileKind,originalName:'新号'+kNames[i]}))
    }),
    submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  c.props.modelValue=true
  await drain()
  return {...c,calls}
}
test('510(k) field-only changes reuse files; Summary replacement is the only new material and undo restores reuse',async()=>{
 const calls=[],original=fda(),c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,snapshotId:300,rowVersion:8,productName:'原产品',factsJson:JSON.stringify(original),entrustedProduction:false,selfProduction:false,entrustedEnterprisesJson:'[]'}),getRegistrationArchive:async()=>current510(original),getApprovedMaterials:async()=>({files:[{id:1,fileKind:'REGISTRATION_CERTIFICATE',originalName:'A1.pdf'},{id:2,fileKind:'FDA_PRODUCT_DESCRIPTION_SUMMARY',originalName:'B1.pdf'},{id:3,fileKind:'FDA_INDICATIONS_FOR_USE',originalName:'C1.pdf'},{id:4,fileKind:'FDA_PRODUCT_DESCRIPTION_LABELING',originalName:'legacy.pdf'}]}),submitRegistrationCertificateChange:async(id,data)=>calls.push(data)})
 try{
  c.props.modelValue=true;await drain();assert.equal(c.state.currentFiles.length,3)
  c.state.values.PRODUCT_NAME='新产品';await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls.length,1);assert.equal(calls[0].get('file'),null)
  c.state.facts.changeDescription='只更新Summary';c.state.fdaSummaryFiles=[raw('B2.pdf')]
  await c.state.submit();assert.equal(c.state.error,'');assert.equal(calls[1].getAll('fdaSummaryFiles').length,1);assert.equal(calls[1].get('fdaIndicationsFiles'),null)
  c.state.fdaSummaryFiles=[];await c.state.submit();assert.equal(calls[2].get('fdaSummaryFiles'),null)
  assert.deepEqual(c.state.facts.fdaFileReferences,original.fdaFileReferences)
 }finally{c.app.unmount()}
})

test('国内变更保留型号规格文字，批件必传，三类对比材料分别提交', async () => {
  const calls = []
  const c = mount('change/ChangeDialog.vue', {modelValue:false,certificate:{certificateId:100}}, {
    getRegistrationCertificateDetail:async()=>({
      certificateId:100,versionId:200,rowVersion:8,productName:'原产品',modelSpecification:'原型号',
      factsJson:JSON.stringify(domestic()),entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'
    }),
    getApprovedMaterials:async()=>({files:[]}),
    submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try {
    c.props.modelValue=true
    await drain()
    assert.equal(c.state.values.MODEL_SPECIFICATION,'原型号')
    c.state.values.MODEL_SPECIFICATION='新型号'
    c.state.approvalDate='2026-01-03'
    await c.state.submit()
    assert.match(c.state.error,/请上传变更批件文件/)
    assert.equal(calls.length,0)
    c.state.files=[raw('批件.pdf')]
    await c.state.submit()
    assert.equal(c.state.error,'')
    assert.equal(calls.length,1)
    assert.equal(calls[0].get('structuredValues[MODEL_SPECIFICATION]'),'新型号')
    const materials = {modelSpecificationFiles:['型号一.pdf','型号二.pdf'],technicalRequirementFiles:['技术.pdf'],otherChangeFiles:['其他.pdf']}
    for (const [key,names] of Object.entries(materials)) {
      assert.equal(calls[0].has(key),false)
      c.state[key]=names.map(raw)
    }
    await c.state.submit()
    assert.equal(calls.length,2)
    assert.equal(await calls[1].get('file').text(),'批件.pdf')
    for (const [key,names] of Object.entries(materials)) {
      assert.deepEqual(await Promise.all(calls[1].getAll(key).map(file=>file.text())),names)
    }
    assert.equal(calls[1].get('structuredValues[MODEL_SPECIFICATION]'),'新型号')
    assert.equal(calls[1].has('attachments'),false)
  } finally {c.app.unmount()}
})

test('驳回的历史批准日期补录不能把依据文件带入普通变更', async () => {
  const calls=[]
  const frozen={operation:'CHANGE_CERTIFICATE',historicalApprovalDateSupplement:true,
    draft:{productName:'旧证',entrustedEnterprisesJson:'[]'},factsJson:JSON.stringify(ce()),approvalDate:'2026-01-03'}
  const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:94},{
    getMyRegistrationCertificateUpload:async()=>({
      request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},
      files:[{id:99,fileKind:'CHANGE_APPROVAL',originalName:'旧证依据.pdf'}]
    }),
    getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,rowVersion:8,productName:'现证',factsJson:frozen.factsJson}),
    getApprovedMaterials:async()=>({files:[]}),
    submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try {
    c.props.modelValue=true
    await drain()
    assert.match(c.state.error,/历史批准日期补录/)
    assert.equal(c.state.retainedFiles.length,0)
    assert.equal(c.state.detail,undefined)
    await c.state.submit()
    assert.equal(calls.length,0)
  } finally {c.app.unmount()}
})

test('CE always shows DOC, IFU and other in order and preserves each group when another is cleared',async()=>{
 const c=mount('shared/OptionalCeMaterials.vue',{
  doc:[],ifu:[],other:[],
  'onUpdate:doc':value=>{c.props.doc=value},
  'onUpdate:ifu':value=>{c.props.ifu=value},
  'onUpdate:other':value=>{c.props.other=value}
 })
 try{
  const groups=()=>c.state.categories.map(({key,label})=>[key,label,c.state.files(key).map(file=>file.name)])
  const empty=[['doc','DOC',[]],['ifu','说明书',[]],['other','其他',[]]]
  assert.deepEqual(groups(),empty)
  c.props.doc=[raw('DOC.pdf')];await drain()
  assert.deepEqual(groups(),[['doc','DOC',['DOC.pdf']],['ifu','说明书',[]],['other','其他',[]]])
  c.state.updateFiles('ifu',[raw('IFU.pdf'),raw('IFU2.pdf')])
  c.state.updateFiles('other',[raw('other.pdf')]);await drain()
  assert.deepEqual(groups(),[['doc','DOC',['DOC.pdf']],['ifu','说明书',['IFU.pdf','IFU2.pdf']],['other','其他',['other.pdf']]])
  c.state.updateFiles('doc',[]);await drain()
  assert.deepEqual(groups(),[['doc','DOC',[]],['ifu','说明书',['IFU.pdf','IFU2.pdf']],['other','其他',['other.pdf']]])
  c.state.updateFiles('ifu',[]);c.state.updateFiles('other',[]);await drain()
  assert.deepEqual(groups(),empty)
 }finally{c.app.unmount()}
})

const ce=()=>({certificateType:'CE',ownProduct:false,classification:'Class IIa',tradeName:'测试商品名',approvalDate:'2026-01-01',expiryDate:'2031-01-01',ceCertificates:[{revision:'1',certificateNo:'CE-1'},{revision:'2',certificateNo:'CE-2',issueDate:'2026-01-02'}]})
const ceUpload=()=>({...ce(),productNameEn:'CE Product',notifiedBodyCode:'0123',ceCertificates:[{revision:'Rev.00',certificateNo:'CE-1'}]})
for(const category of ['Class I','Class Is','Class Im','Class Ir','Class IIa','Class IIb','Class III'])test(`CE延续 ${category} 完整提交独立多证号Rev和签发日`,async()=>{
 const calls=[],certificate={certificateId:100,versionId:200,rowVersion:8,factsJson:JSON.stringify(ce())}
 const c=mount('renewal/RenewalDialog.vue',{modelValue:true,certificate},{submitRegistrationCertificateRenewal:async(id,data)=>calls.push(data)})
 try{
  await drain();c.state.formRef={validate:async()=>true};c.state.form.classification=category;await drain()
  const rows=category==='Class III'?[{certificateType:'EU_QMS',revision:'Rev.02',certificateNo:'QMS-2',issueDate:'2026-01-02'},{certificateType:'EU_TD',revision:'Rev.02',certificateNo:'TD-2',issueDate:'2026-01-03'}]:[{revision:'Rev.02',certificateNo:'CE-2',issueDate:'2026-01-02'},{revision:'Rev.03',certificateNo:'CE-3',issueDate:null}]
  c.state.ceFacts.ceCertificates=rows;c.state.form.approvalDate='2026-01-03';c.state.form.expiryDate='2032-01-01';c.state.selectedFile=new Blob(['primary'],{type:'application/pdf'})
  await c.state.submit();assert.equal(calls.length,1,c.state.submitError);assert.deepEqual(JSON.parse(calls[0].get('ceCertificatesJson')),rows);assert.equal(calls[0].get('classification'),category);assert.equal(calls[0].get('certificateNo'),rows.at(-1).certificateNo)
  if(category==='Class III'){c.state.ceFacts.ceCertificates=rows.slice(0,1);await c.state.submit();assert.equal(calls.length,1);assert.match(c.state.submitError,/EU QMS.*EU TD/)}
  else{c.state.ceFacts.ceCertificates=[...rows,{revision:'Rev.03',certificateNo:'DUP'}];await c.state.submit();assert.equal(calls.length,1);assert.match(c.state.submitError,/重复/)}
 }finally{c.app.unmount()}
})
for(const scene of ['upload','change','renewal'])test(`CE ${scene}: primary required, optional DOC/IFU/other retain exact categories without contract or quotation`,async()=>{
 const calls=[],original=ce()
 const props=scene==='upload'?{modelValue:false}:{modelValue:false,certificate:{certificateId:100,versionId:200,rowVersion:8,factsJson:JSON.stringify(original)}}
 const api={...uploadApi(),getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,rowVersion:8,productName:'原产品',factsJson:JSON.stringify(original),entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'}),getApprovedMaterials:async()=>({files:[{id:11,fileKind:'CE_PRODUCT_PROOF_LETTER',originalName:'历史证明信.pdf'}]}),getRegistrationCertificateHistory:async()=>[],submitRegistrationCertificateUpload:async data=>calls.push(data),submitRegistrationCertificateChange:async(id,data)=>calls.push(data),submitRegistrationCertificateRenewal:async(id,data)=>calls.push(data)}
 const path={upload:'upload/UploadDialog.vue',change:'change/ChangeDialog.vue',renewal:'renewal/RenewalDialog.vue'}[scene]
 const c=mount(path,props,api)
 try{
  c.props.modelValue=true;await drain()
  if(scene==='upload'){c.state.facts.certificateType='CE';await drain();await fillUpload(c.state,ceUpload())}
  if(scene==='change'){c.state.values.PRODUCT_NAME='CE新产品';c.state.approvalDate='2026-01-03';assert.equal(c.state.currentFiles[0].fileKind,'CE_PRODUCT_PROOF_LETTER')}
  if(scene==='renewal'){c.state.formRef={validate:async()=>true};c.state.form.approvalDate='2026-01-03';c.state.form.expiryDate='2032-01-01';c.state.form.certificateNo='CE-2'}
  await c.state.submit();assert.equal(calls.length,0,'missing primary must prevent submission')
  if(scene==='renewal')c.state.selectedFile=new Blob(['primary'],{type:'application/pdf'})
  else c.state.files=[raw('primary.pdf')]
  await c.state.submit();assert.equal(calls.length,1,`optional materials are not required${c.state.error?`: ${c.state.error}`:''}`)
  c.state.ceDocFiles=[raw('DOC1.pdf'),raw('DOC2.pdf')];c.state.ceIfuFiles=[raw('IFU.pdf')];c.state.ceOtherFiles=[raw('other.pdf')]
  await c.state.submit();assert.equal(calls.length,2)
  const data=calls[1]
  assert.equal(data.getAll('ceDocFiles').length,2);assert.equal(data.getAll('ceIfuFiles').length,1);assert.equal(data.getAll('ceOtherFiles').length,1)
  for(const key of ['ceContracts','ceQuotations','ceProductProofFiles'])assert.equal(data.getAll(key).length,0)
  const source=fs.readFileSync('src/views/dcc/registration-certificate/'+path,'utf8').split('<script')[0]
  assert.match(source,/<OptionalCeMaterials/);assert.doesNotMatch(source,/ceContracts|ceQuotations|v-model="ceProductProofFiles"/)
 }finally{c.app.unmount()}
})

for (const fileKind of ['REGISTRATION_CERTIFICATE','CHANGE_APPROVAL']) {
  test(`CE 驳回重提保留 ${fileKind} 原证，不以 DOC 代替主件`, async () => {
    const calls=[],original=ce()
    const draft={productName:'本次变更',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'}
    const frozen={operation:'CHANGE_CERTIFICATE',draft,factsJson:JSON.stringify(original),approvalDate:'2026-01-03'}
    const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:91},{
      getMyRegistrationCertificateUpload:async()=>({
        request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},
        files:[{id:95,fileKind,originalName:'原证.pdf'},{id:96,fileKind:'CE_DOC',originalName:'DOC.pdf'}]
      }),
      getRegistrationCertificateDetail:async()=>({...draft,productName:'原产品',certificateId:100,versionId:200,rowVersion:8,factsJson:frozen.factsJson}),
      getApprovedMaterials:async()=>({files:[]}),
      submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
    })
    try {
      c.props.modelValue=true;await drain()
      assert.equal(c.state.error,'')
      assert.equal(c.state.retainedFiles.length,2)
      c.state.retainedFiles[0].retained=false
      await c.state.submit()
      assert.equal(calls.length,0)
      assert.match(c.state.primaryMaterialError,/请上传/)
      c.state.retainedFiles[0].retained=true
      await vue.nextTick()
      assert.equal(c.state.primaryMaterialError,'')
      assert.equal(c.state.error,'')
      assert.equal(calls.length,0)
      await c.state.submit()
      assert.equal(c.state.error,'')
      assert.equal(c.state.primaryMaterialError,'')
      assert.equal(calls.length,1)
      assert.equal(calls[0].get('sourceRequestId'),'91')
      assert.deepEqual(calls[0].getAll('retainedFileIds'),['95','96'])
      assert.equal(calls[0].has('file'),false)
    } finally {c.app.unmount()}
  })
}


for(const submissionType of ['TRADITIONAL_510K','SPECIAL_510K','ABBREVIATED_510K']){
  test(submissionType+' 换号三类各需重新上传，旧件、Labeling 和其他不抵扣，删除一件立即恢复拦截',async()=>{
    const c=await open510({...fda(),submissionType})
    try{
      const s=c.state
      assert.equal(s.error,'')
      assert.equal(s.currentFiles.length,3)
      s.facts.kpNumber='K260002'
      s.facts.changeDescription='新 K 号'
      await drain()
      assert.equal(s.newKNumber,true)
      assert.deepEqual(s.currentFiles,[])
      s.fdaOtherFiles=[raw('其他.pdf')]
      s.fdaLabelingFiles=[raw('旧标签.pdf')]
      await s.submit()
      assert.equal(c.calls.length,0)
      assert.match(s.error,/SE.*Summary.*Indications for Use/)
      s.fdaLabelingFiles=[]
      const fields=['files','fdaSummaryFiles','fdaIndicationsFiles']
      for(const [i,field] of fields.entries()){
        fields.forEach((key,index)=>{s[key]=[raw(kNames[index])]})
        s[field]=[]
        await drain();await s.submit()
        assert.equal(c.calls.length,0)
        assert.match(s.error,[/SE/,/Summary/,/Indications for Use/][i])
      }
      s.fdaIndicationsFiles=[raw('新IFU.pdf')]
      await drain()
      assert.equal(s.error,'')
      await s.submit()
      assert.equal(s.error,'')
      assert.equal(c.calls.length,1)
      for(const name of ['file','fdaSummaryFiles','fdaIndicationsFiles','fdaOtherFiles'])assert.equal(c.calls[0].getAll(name).length,1)
      assert.equal(c.calls[0].has('retainedFileIds'),false)
      assert.equal(JSON.parse(c.calls[0].get('structuredValues[CERTIFICATE_INFORMATION]')).kpNumber,'K260002')
    }finally{c.app.unmount()}
  })
}
test('本机草稿隔离租户、访问租户、账号、证件、版本、快照、行版本及驳回申请',()=>{
  const {draftKey}=loadTs('src/views/dcc/registration-certificate/change/fdaChangeDraft.ts')
  const detail={certificateId:100,versionId:200,snapshotId:300,rowVersion:7}
  const base=draftKey(1,1,23,detail)
  assert.deepEqual(base,draftKey('1',1,23,{...detail,snapshotId:'300'}))
  for(const key of [draftKey(2,1,23,detail),draftKey(1,2,23,detail),draftKey(1,1,24,detail),draftKey(1,1,23,detail,90),
    ...Object.keys(detail).map(k=>draftKey(1,1,23,{...detail,[k]:detail[k]+1}))])assert.notDeepEqual(base,key)
  assert.throws(()=>draftKey(1,1,0,detail),/账号或版本/)
  assert.throws(()=>draftKey(1,1,23,{...detail,snapshotId:undefined}),/账号或版本/)
})

test('缺件草稿只保存用户输入及文件，恢复后仍须齐件才能送审',async()=>{
  const c=await open510()
  const selected=(name)=>({name,raw:new File(['test-'+name],name,{type:'application/pdf'})})
  try{
    const s=c.state
    s.facts.kpNumber='K260002'
    s.facts.changeDescription='保存后补件'
    s.values.PRODUCT_NAME='变更后名称'
    s.other='草稿备注'
    s.fdaSummaryFiles=[selected('B2.pdf')]
    const draft=s.collectDraft()
    assert.equal(c.calls.length,0)
    assert.equal(draft.summary.length,1)
    s.facts.kpNumber='K260003'
    s.values.PRODUCT_NAME='另一名称'
    s.other='未保存的输入'
    assert.equal(s.fdaSummaryFiles.length,0)
    draft.facts.fdaFileReferences={FDA_SE_LETTER:[999]}
    s.restoreDraft(draft)
    assert.equal(s.facts.kpNumber,'K260002')
    assert.equal(s.other,'草稿备注')
    assert.equal(s.values.PRODUCT_NAME,'变更后名称')
    assert.equal(await s.fdaSummaryFiles[0].raw.text(),'test-B2.pdf')
    assert.deepEqual(s.facts.fdaFileReferences,fda().fdaFileReferences)
    assert.equal(s.currentFiles.length,0)
    await s.submit()
    assert.match(s.error,/SE.*Indications for Use/)
    assert.equal(c.calls.length,0)
    s.files=[selected('A2.pdf')]
    s.fdaIndicationsFiles=[selected('C2.pdf')]
    await s.submit()
    assert.equal(s.error,'')
    assert.equal(c.calls.length,1)
    assert.equal(c.calls[0].get('fdaSummaryFiles').name,'B2.pdf')
    assert.equal(c.calls[0].get('fdaIndicationsFiles').name,'C2.pdf')
    assert.equal(c.calls[0].get('file').name,'A2.pdf')
  }finally{c.app.unmount()}
})

test('之前退出关联的其他附件不得因换回旧号重新成为现行，当前号其他附件仍可见',async()=>{
  const facts=fda()
  facts.fdaFileReferences.FDA_PRODUCT_DESCRIPTION_OTHER=[5,6,7]
  const a=current510(facts)
  a.snapshots=[
    {...a.snapshots[0],id:298},
    {...a.snapshots[0],id:299,revisionNo:2,factsJson:JSON.stringify({...fda(),kpNumber:'K260002'})},
    {...a.snapshots[0],revisionNo:3}
  ]
  a.changes=[{id:8,resultingSnapshotId:299,status:'APPLIED'},{id:9,resultingSnapshotId:300,status:'APPLIED'}]
  for(const [id,ownerType,ownerId] of [[5,'VERSION',200],[6,'CHANGE',8],[7,'CHANGE',9]]){
    a.files.push({id,ownerType,ownerId,originalName:id+'.pdf',fileKind:'FDA_PRODUCT_DESCRIPTION_OTHER',fileStatus:'BOUND'})
  }
  const c=await open510(facts,a)
  try{
    assert.equal(c.state.error,'')
    assert.deepEqual(c.state.currentFiles.filter(f=>f.fileKind==='FDA_PRODUCT_DESCRIPTION_OTHER').map(f=>f.id),[7])
  }finally{c.app.unmount()}
})

test('切换草稿目标 K 号不能把已选文件带到另一个号码，恢复原号后沿用原批准件',async()=>{
  const c=await open510()
  try{
    const s=c.state
    assert.equal(s.error,'')
    s.facts.kpNumber='K260002';await drain()
    s.facts.changeDescription='切换测试'
    s.files=[raw('SE.pdf')];s.fdaSummaryFiles=[raw('Summary.pdf')];s.fdaIndicationsFiles=[raw('IFU.pdf')]
    s.facts.kpNumber='K260003';await drain()
    assert.equal(s.files.length+s.fdaIndicationsFiles.length+s.fdaSummaryFiles.length,0)
    await s.submit();assert.equal(c.calls.length,0)
    s.facts.kpNumber='K260001';await drain()
    assert.equal(s.newKNumber,false)
    assert.deepEqual(s.currentFiles.map(f=>f.originalName),kNames)
    assert.equal(s.error,'')
    s.values.PRODUCT_NAME='更新名称'
    await s.submit()
    assert.equal(c.calls.length,1)
    assert.equal(c.calls[0].has('file'),false)
  }finally{c.app.unmount()}
})
test('换号前的历史缺件只展示同一有效快照的现行件，同号允许单件补换',async()=>{
  const facts={...fda(),kpNumber:'K260002'}
  const archive=current510(facts,[2])
  archive.fdaSelections[0].errors=['SE Letter 属于其他 K 号，不能沿用','Indications for Use 缺件']
  archive.fdaSelections.unshift({...current510().fdaSelections[0],snapshotId:299})
  const c=await open510(facts,archive)
  try{
    assert.equal(c.state.error,'')
    assert.deepEqual(c.state.currentFiles.map(f=>f.id),[2])
    assert.deepEqual(c.state.missingApprovedKinds,[kKinds[0],kKinds[2]])
    c.state.facts.changeDescription='只替换本号 Summary'
    c.state.fdaSummaryFiles=[raw('B2.pdf')]
    await c.state.submit()
    assert.equal(c.state.error,'')
    assert.equal(c.calls.length,1)
    assert.equal(c.calls[0].has('fdaIndicationsFiles'),false)
  }finally{c.app.unmount()}
})
test('申请驳回重提只允许同目标 K 号的原申请三件，改号后不可带入或冒充已批准件',async()=>{
  const rejected={...fda(),kpNumber:'K260002',changeDescription:'驳回后修改',fdaFileReferences:{FDA_SE_LETTER:[100],FDA_PRODUCT_DESCRIPTION_SUMMARY:[101],FDA_INDICATIONS_FOR_USE:[102]}}
  const c=await open510(fda(),current510(),rejected)
  try{
    const s=c.state
    assert.equal(s.error,'')
    assert.equal(s.newKNumber,true)
    assert.equal(s.currentFiles.length,0)
    s.retainedFiles[2].retained=false
    await s.submit()
    assert.equal(c.calls.length,0)
    assert.match(s.error,/Indications for Use/)
    s.retainedFiles[2].retained=true
    await s.submit()
    assert.equal(s.error,'')
    assert.deepEqual(c.calls[0].getAll('retainedFileIds'),['100','101','102'])
    assert.deepEqual(JSON.parse(c.calls[0].get('structuredValues[CERTIFICATE_INFORMATION]')).fdaFileReferences,fda().fdaFileReferences)
    s.facts.kpNumber='K260003';await drain()
    await s.submit()
    assert.equal(c.calls.length,1)
    assert.match(s.error,/SE.*Summary.*Indications for Use/)
    s.files=[raw('新SE.pdf')];s.fdaSummaryFiles=[raw('新Summary.pdf')];s.fdaIndicationsFiles=[raw('新IFU.pdf')]
    await s.submit()
    assert.equal(c.calls.length,2)
    assert.equal(c.calls[1].has('retainedFileIds'),false)
    s.facts.kpNumber='K260001';await drain()
    s.values.PRODUCT_NAME='改回原号'
    await s.submit()
    assert.equal(c.calls.length,3)
    assert.equal(c.calls[2].has('retainedFileIds'),false)
    assert.deepEqual(s.currentFiles.map(f=>f.id),[1,2,3])
  }finally{c.app.unmount()}
})
test('版本、快照、K 号不一致时中止回填，不能提交',async()=>{
  for(const mutate of [a=>a.version.id=201,a=>a.version.status='OLD',a=>a.snapshotId=301,a=>a.fdaSelections[0].kpNumber='K260004']){
    const archive=current510()
    mutate(archive)
    const c=await open510(fda(),archive)
    try{
      assert.match(c.state.error,/版本|快照|K 号/)
      assert.equal(c.state.detail,undefined)
      await c.state.submit()
      assert.equal(c.calls.length,0)
    }finally{c.app.unmount()}
  }
})

for (const [original,primary,kind] of [
  [domestic(), 'CHANGE_APPROVAL', 'CHANGE_MODEL_SPECIFICATION'],
  [ce(), 'REGISTRATION_CERTIFICATE', 'CE_DOC'],
  [fda(), undefined, 'FDA_SE_LETTER']
]) {
  test(`驳回后保留原申请的 ${kind} 可按材料变更重提，取消全部本次材料则拦截空提交`,async()=>{
    const calls=[]
    const draft={productName:'原产品',entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'}
    const frozen={operation:'CHANGE_CERTIFICATE',draft,factsJson:JSON.stringify(original),approvalDate:'2026-01-03'}
    const files=[{id:97,fileKind:kind,originalName:'替换件.pdf'}]
    if(primary)files.unshift({id:96,fileKind:primary,originalName:'主件.pdf'})
    const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:92},{
      getMyRegistrationCertificateUpload:async()=>({
        request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},files
      }),
      getRegistrationCertificateDetail:async()=>({...draft,certificateId:100,versionId:200,snapshotId:300,rowVersion:9,factsJson:frozen.factsJson}),
      getRegistrationArchive:async()=>current510(original),
    getApprovedMaterials:async()=>({files:[]}),
      submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
    })
    try {
      c.props.modelValue=true;await drain()
      assert.equal(c.state.error,'')
      const replacement=c.state.retainedFiles.find(file=>file.id===97)
      assert.equal(replacement.retained,true)
      // 驳回材料均未生效。只取消辅件时，已选中的本次主件仍算变更。
      replacement.retained=false
      const main=c.state.retainedFiles.find(file=>file.id===96)
      if (primary) {
        assert.ok(main?.retained)
        main.retained=false
      }
      await c.state.submit()
      assert.match(c.state.error,primary ? /请上传变更批件文件|请上传证书文件/ : /请至少修改一项内容/)
      assert.equal(calls.length,0)
      if (main) main.retained=true
      replacement.retained=true
      await c.state.submit()
      assert.equal(c.state.error,'')
      assert.equal(calls.length,1)
      assert.equal(calls[0].get('sourceRequestId'),'92')
      assert.deepEqual(calls[0].getAll('retainedFileIds'),files.map(file=>String(file.id)))
      assert.deepEqual(calls[0].getAll('changeTypes'),['CERTIFICATE_INFORMATION'])
      assert.equal(calls[0].has('file'),false)
    } finally {c.app.unmount()}
  })
}

test('FDA 驳回后沿用 Indications for Use 仍要填写本次说明，保留后无需重传',async()=>{
  const original=fda(),calls=[]
  const draft={productName:'原产品',entrustedProduction:false,selfProduction:false,entrustedEnterprisesJson:'[]'}
  const frozen={operation:'CHANGE_CERTIFICATE',draft,factsJson:JSON.stringify({...original,changeDescription:'变更适用范围'})}
  const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:93},{
    getMyRegistrationCertificateUpload:async()=>({
      request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify(frozen)},
      files:[{id:98,fileKind:'FDA_INDICATIONS_FOR_USE',originalName:'C2.pdf'}]
    }),
    getRegistrationCertificateDetail:async()=>({...draft,certificateId:100,versionId:200,snapshotId:300,rowVersion:9,factsJson:JSON.stringify(original)}),
    getRegistrationArchive:async()=>current510(original),
    getApprovedMaterials:async()=>({files:[]}),
    submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
  })
  try {
    c.props.modelValue=true;await drain()
    assert.equal(c.state.facts.changeDescription,'变更适用范围')
    c.state.facts.changeDescription=''
    await c.state.submit()
    assert.equal(calls.length,0)
    assert.match(c.state.error,/本次变更描述/)
    c.state.facts.changeDescription='补充适用范围'
    await c.state.submit()
    assert.equal(c.state.error,'')
    assert.equal(calls.length,1)
    assert.deepEqual(calls[0].getAll('retainedFileIds'),['98'])
    assert.equal(calls[0].has('fdaIndicationsFiles'),false)
  } finally {c.app.unmount()}
})

for (const [type,status] of [['DOMESTIC','VALID'],['CE','EXPIRED'],['DOMESTIC','REVOKED'],['CE','SUSPENDED']]) {
  test(`${type} 变更从详情回填 ${status} 时只提交人工特殊状态`,async()=>{
    const calls=[], facts={...(type==='CE'?ceUpload():domestic()),certificateStatus:status}
    const c=mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}},{
      getRegistrationCertificateDetail:async()=>({certificateId:100,versionId:200,rowVersion:8,productName:'原产品',factsJson:JSON.stringify(facts),entrustedProduction:false,selfProduction:true,entrustedEnterprisesJson:'[]'}),
      getApprovedMaterials:async()=>({files:[]}),
      submitRegistrationCertificateChange:async(id,data)=>calls.push(data)
    })
    try {
      c.props.modelValue=true;await drain()
      assert.equal(c.state.facts.certificateStatus,status)
      c.state.facts.remark='核对状态'
      c.state.approvalDate='2026-01-03'
      c.state.files=[raw('primary.pdf')]
      await c.state.submit()
      assert.equal(c.state.error,'')
      assert.equal(calls.length,1)
      const sent=JSON.parse(calls[0].get('structuredValues[CERTIFICATE_INFORMATION]'))
      assert.equal(sent.remark,'核对状态')
      assert.equal(sent.certificateStatus,['VALID','EXPIRED'].includes(status)?undefined:status)
      assert.equal(c.state.facts.certificateStatus,status)
    } finally {c.app.unmount()}
  })
  test(`${type} 新建回填 ${status} 时只提交人工特殊状态`, async () => {
    const calls=[]
    const c=mount('upload/UploadDialog.vue',{modelValue:false},uploadApi({submitRegistrationCertificateUpload:async data=>calls.push(data)}))
    try {
      c.props.modelValue=true;await drain()
      c.state.facts.certificateType=type;await drain()
      await fillUpload(c.state,{...(type==='CE'?ceUpload():domestic()),certificateStatus:status})
      c.state.files=[raw('certificate.pdf')]
      if(type==='DOMESTIC'){
        c.state.domesticTechnicalFiles=[raw('technical.pdf')]
        c.state.domesticInstructionFiles=[raw('instructions.pdf')]
      }
      await c.state.submit()
      assert.equal(c.state.error,'');assert.equal(calls.length,1)
      const saved=JSON.parse(calls[0].get('factsJson'))
      assert.equal(saved.certificateStatus,['VALID','EXPIRED'].includes(status)?undefined:status)
    } finally { c.app.unmount() }
  })
}

test('CN renewal submits independent optional materials and never sends legacy manual void choices',async()=>{
 const calls=[],c=mount('renewal/RenewalDialog.vue',{modelValue:false,certificate:{certificateId:100,versionId:200,rowVersion:8,factsJson:JSON.stringify(domestic())}},{getRegistrationCertificateHistory:async()=>[{changeId:'901',changeStatus:'APPLIED',approvalDate:'2026-01-01',originalFileName:'A.pdf'},{changeId:'902',changeStatus:'APPLIED',originalFileName:'B.pdf'}],submitRegistrationCertificateRenewal:async(id,data)=>calls.push(data)})
 try{
  c.props.modelValue=true;await drain();c.state.formRef={validate:async()=>true};c.state.form.approvalDate='2026-01-01';c.state.form.effectiveDate='2026-01-01';c.state.form.expiryDate='2031-01-01';c.state.selectedFile=new Blob(['primary'],{type:'application/pdf'});c.state.voidChangeIds=['901'];c.state.voidOriginalCertificate=true
  await c.state.submit();assert.equal(c.state.submitError,'');assert.equal(calls.length,1);assert.deepEqual(calls[0].getAll('voidChangeIds'),[]);assert.equal(calls[0].get('domesticInstructionFiles'),null)
  c.state.domesticTechnicalFiles=[raw('tech.pdf')];c.state.domesticInstructionFiles=[raw('instructions-1.pdf'),raw('instructions-2.pdf')]
  await c.state.submit();assert.equal(calls[1].getAll('domesticTechnicalFiles').length,1)
  assert.equal(calls[1].getAll('domesticInstructionFiles').length,2)
  assert.deepEqual(calls[1].getAll('voidChangeIds'),[])
  assert.equal(calls[1].get('voidOriginalCertificate'),null)
  c.state.domesticTechnicalFiles=[]
  await c.state.submit();assert.equal(calls[2].getAll('domesticTechnicalFiles').length,0)
  assert.equal(calls[2].getAll('domesticInstructionFiles').length,2)
 }finally{c.app.unmount()}
})

function holdRequest() {
  let resolve, reject
  const promise = new Promise((ok, fail) => { resolve = ok; reject = fail })
  return { promise, resolve, reject }
}

const ceRow = id => ({ certificateId:id, versionId:id+100, rowVersion:8, factsJson:JSON.stringify(ce()) })
const chooseRenewal = (state, validate) => {
  state.formRef = {validate, clearValidate: () => assert.equal(state.selectedFile, null)}
  state.form.approvalDate='2026-01-03'
  state.form.expiryDate='2032-01-01'
  state.form.certificateNo='CE-2'
  state.selectedFile=raw('CE-2.pdf').raw
  state.ceDocFiles=[raw('CE-2-DOC.pdf')]
}

for (const scene of ['change', 'renewal']) {
  test('CE ' + scene + ' coalesces simultaneous submits and preserves the request key for a retry', async () => {
    const calls=[], gate=holdRequest()
    const send=async (id,payload,key) => {
      calls.push({id,payload,key})
      if (calls.length===1) await gate.promise
    }
    const c=mount(scene==='change'?'change/ChangeDialog.vue':'renewal/RenewalDialog.vue',
      {modelValue:false,certificate:ceRow(100)}, {
        getRegistrationCertificateDetail:async()=>({...ceRow(100),productName:'原产品',entrustedProduction:false,
          selfProduction:true,entrustedEnterprisesJson:'[]'}),
        getApprovedMaterials:async()=>({files:[]}),
        submitRegistrationCertificateChange:send,submitRegistrationCertificateRenewal:send
      })
    try {
      c.props.modelValue=true
      await drain()
      if(scene==='change'){
        c.state.values.PRODUCT_NAME='CE新产品'
        c.state.approvalDate='2026-01-03'
        c.state.files=[raw('CE-2.pdf')]
        c.state.ceDocFiles=[raw('CE-2-DOC.pdf')]
      }else chooseRenewal(c.state,async()=>true)
      const first=c.state.submit(), second=c.state.submit()
      await drain()
      const sendsBeforeRetry=calls.length, savingWhilePending=c.state.saving
      gate.reject(new Error('本次请求未确认'))
      await Promise.all([first,second])
      assert.equal(sendsBeforeRetry,1)
      assert.equal(savingWhilePending,true)
      assert.equal(c.state.saving,false)
      assert.match(scene==='change'?c.state.error:c.state.submitError,/本次请求未确认/)
      assert.equal(c.messages.filter(([kind])=>kind==='success').length,0)
      await c.state.submit()
      assert.equal(calls.length,2)
      assert.equal(calls[0].id,100)
      assert.match(calls[0].key,new RegExp('^DCC-REG-CERT-'+scene.toUpperCase()+'-'))
      assert.equal(calls[1].key,calls[0].key)
      assert.equal(calls[1].payload.get('expectedRowVersion'),'8')
      assert.equal(await calls[1].payload.get('file').text(),'CE-2.pdf')
      assert.equal(await calls[1].payload.get('ceDocFiles').text(),'CE-2-DOC.pdf')
      assert.equal(c.messages.filter(([kind])=>kind==='success').length,1)
    } finally {c.app.unmount()}
  })
}

test('renewal validation cannot send old files to a different certificate or a closed dialog', async () => {
  for (const action of ['switch','close']) {
    const calls=[], gate=holdRequest()
    const c=mount('renewal/RenewalDialog.vue',{modelValue:false,certificate:ceRow(100)},{
      submitRegistrationCertificateRenewal:async(id,data)=>calls.push([id,data])
    })
    try {
      c.props.modelValue=true
      await drain()
      chooseRenewal(c.state,()=>gate.promise)
      const pending=c.state.submit()
      if(action==='switch') c.props.certificate=ceRow(101)
      else c.props.modelValue=false
      await drain()
      gate.resolve(true)
      await pending
      assert.equal(calls.length,0,action)
      assert.equal(c.state.saving,false)
      if(action==='switch') {
        assert.equal(c.state.selectedFile,null)
        assert.deepEqual(c.state.ceDocFiles,[])
        assert.equal(c.state.form.approvalDate,'')
        chooseRenewal(c.state,async()=>true)
        c.state.selectedFile=raw('证件101.pdf').raw
        await c.state.submit()
        assert.equal(calls.length,1)
        assert.equal(calls[0][0],101)
        assert.equal(calls[0][1].get('currentVersionId'),'201')
        assert.equal(await calls[0][1].get('file').text(),'证件101.pdf')
      }
    } finally {c.app.unmount()}
  }
})

test('late domestic enterprise lookup cannot restore a rejected draft into a newly opened CE change', async () => {
  const gate=holdRequest(), reads=[]
  const original={...ceRow(100),factsJson:JSON.stringify(domestic()),productName:'国内原产品',entrustedProduction:true,
    selfProduction:false,entrustedEnterprisesJson:'[]'}
  const c=mount('change/ChangeDialog.vue',{modelValue:false,requestId:31,certificate:{certificateId:100}},{
    getMyRegistrationCertificateUpload:async()=>({
      request:{status:'REJECTED',certificateId:100,detailJson:JSON.stringify({operation:'CHANGE_CERTIFICATE',
        factsJson:original.factsJson,draft:{...original,productName:'驳回的国内草稿'},approvalDate:'2026-01-03'})},
      files:[{id:999,fileKind:'CHANGE_APPROVAL',originalName:'旧批件.pdf'}]}),
    getRegistrationCertificateDetail:async id=>id===100?original:{...original,...ceRow(101),entrustedProduction:false,selfProduction:true,productName:'CE原产品'},
    getUploadEntrustedEnterprises:()=>gate.promise,
    getApprovedMaterials:async id=>{reads.push(id);return {files:[]}}
  })
  try {
    c.props.modelValue=true
    await drain()
    assert.equal(c.state.loading,true)
    c.props.modelValue=false
    await drain()
    c.props.requestId=undefined
    c.props.certificate={certificateId:101}
    c.props.modelValue=true
    await drain()
    assert.equal(c.state.detail.certificateId,101)
    gate.resolve([{id:10,name:'旧企业'}])
    await drain()
    assert.equal(c.state.facts.certificateType,'CE')
    assert.equal(c.state.values.PRODUCT_NAME,'CE原产品')
    assert.deepEqual(c.state.retainedFiles,[])
    assert.deepEqual(c.state.enterprises,[])
    assert.deepEqual(reads,[101])
  } finally { c.app.unmount() }
})

const rejectedUpload = (id, facts, kinds) => ({
  request:{status:'REJECTED',detailJson:JSON.stringify({
    draft:{productName:'产品'+id,ownerCompanyId:10,projectCodeId:11,entrustedProduction:false,selfProduction:true},
    factsJson:JSON.stringify(facts)
  })},
  files:kinds.map((fileKind,i)=>({id:id+i,fileKind,originalName:id+'-'+i+'.pdf'}))
})

for (const fail of [false,true]) {
  test('新建重提切换申请后忽略上次迟到的'+(fail?'错误':'资料和文件'), async () => {
    let release
    const calls=[]
    const c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:11},uploadApi({
      getMyRegistrationCertificateUpload: id=>id===11
        ? new Promise((resolve,reject)=>{release=()=>fail?reject(new Error('旧申请失败')):resolve(rejectedUpload(11,domestic(),['REGISTRATION_CERTIFICATE']))})
        : Promise.resolve(rejectedUpload(21,ceUpload(),['REGISTRATION_CERTIFICATE','CE_DOC'])),
      submitRegistrationCertificateUpload:async data=>calls.push(data)
    }))
    try{
      c.props.modelValue=true; await drain()
      assert.equal(c.state.hydrating,true)
      c.props.modelValue=false; await drain()
      c.props.requestId=21; c.props.modelValue=true; await drain()
      assert.equal(c.state.productName,'产品21')
      release(); await drain()
      assert.equal(c.state.prefillError,'')
      assert.equal(c.state.productName,'产品21')
      assert.equal(c.state.facts.certificateType,'CE')
      assert.deepEqual(c.state.retainedFiles.map(f=>f.id),[21,22])
      await c.state.submit()
      assert.equal(calls.length,1,c.state.error)
      assert.equal(calls[0].get('sourceRequestId'),'21')
      assert.deepEqual(calls[0].getAll('retainedFileIds'),['21','22'])
    }finally{ c.app.unmount() }
  })
}

test('驳回新建切换证件类型，不能拿国内证和国内附件提交 CE，切回仍可勾选原件', async()=>{
  const calls=[]
  const c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:31},uploadApi({
    getMyRegistrationCertificateUpload:async()=>rejectedUpload(31,domestic(),['REGISTRATION_CERTIFICATE','DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_INSTRUCTIONS']),
    submitRegistrationCertificateUpload:async data=>calls.push(data)
  }))
  try{
    c.props.modelValue=true;await drain()
    assert.equal(c.state.retainedFiles.length,3)
    c.state.facts.certificateType='CE';await drain()
    Object.assign(c.state.facts,ceUpload());c.state.projectCodeIds=['11'];c.state.productName='新产品'
    c.state.selfProduction=true;c.state.entrustedProduction=false
    await c.state.submit()
    assert.equal(calls.length,0)
    assert.match(c.state.primaryMaterialError,/注册证/)
    c.state.facts.certificateType='DOMESTIC';await drain()
    assert.deepEqual(c.state.retainedFiles.map(f=>f.id),[31,32,33])
  }finally{ c.app.unmount() }
})

test('FDA 新建重提从 PMA 切至 510(k) 不带入 PMA 批准信函或 Labeling',async()=>{
  const calls=[]
  const c=mount('upload/UploadDialog.vue',{modelValue:false,requestId:51},uploadApi({
    getMyRegistrationCertificateUpload:async()=>rejectedUpload(51,{...fda(),fdaFileReferences:undefined,submissionType:'PMA',kpNumber:'P123456'},['REGISTRATION_CERTIFICATE','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING']),
    submitRegistrationCertificateUpload:async data=>calls.push(data)
  }))
  try{
    c.props.modelValue=true;await drain()
    assert.equal(c.state.retainedFiles.length,3)
    Object.assign(c.state.facts,{submissionType:'TRADITIONAL_510K',kpNumber:'K260001'});await drain()
    await c.state.submit()
    assert.equal(calls.length,0)
    assert.match(c.state.primaryMaterialError,/批准信函/)
    assert.match(c.state.indicationsMaterialError,/Indications/)
    c.state.files=[raw('se.pdf')];c.state.fdaSummaryFiles=[raw('summary.pdf')];c.state.fdaIndicationsFiles=[raw('indications.pdf')]
    await c.state.submit()
    assert.equal(calls.length,1,c.state.error)
    assert.deepEqual(calls[0].getAll('retainedFileIds'),[])
  }finally{ c.app.unmount() }
})

test('补件或恢复留用后，页脚只提示仍缺的材料，不能清掉服务端错误', async () => {
  let attempts = 0
  const c = mount('upload/UploadDialog.vue', {modelValue:false}, uploadApi({
    getUploadOwnerCompanies:async()=>[{id:10,name:'上海瑛泰医疗器械股份有限公司'}],
    submitRegistrationCertificateUpload: async () => { attempts++; throw new Error('本次申请保存失败') }
  }))
  try {
    c.props.modelValue = true
    await drain()
    const s = c.state
    await fillUpload(s, {...domestic(),certificateStatus:undefined})
    await s.submit()
    assert.equal(s.error, '请上传正式注册证文件')
    s.files = [raw('证书.pdf')]
    s.domesticModelFiles = [raw('型号.pdf')]
    s.domesticOtherFiles = [raw('其他.pdf')]
    await vue.nextTick()
    assert.equal(s.error, '请上传技术要求')
    s.domesticTechnicalFiles = [raw('技术要求.pdf')]
    await vue.nextTick()
    assert.equal(s.domesticTechnicalError, '')
    assert.equal(s.error, '请上传说明书')
    s.retainedFiles = [{id:9,fileKind:'DOMESTIC_INSTRUCTIONS',originalName:'说明书.pdf',retained:true}]
    await vue.nextTick()
    assert.equal(s.domesticInstructionError, '')
    assert.equal(s.error, '')
    assert.equal(attempts, 0)
    s.domesticInstructionFiles = [raw('说明书.pdf')]
    s.retainedFiles = []
    await s.submit()
    assert.equal(attempts, 1)
    assert.equal(s.error, '本次申请保存失败')
    s.files = []
    await vue.nextTick()
    s.files = [raw('新主件.pdf')]
    await vue.nextTick()
    assert.equal(s.error, '本次申请保存失败')
    assert.equal(attempts, 1)
  } finally { c.app.unmount() }
})

for (const submissionType of ['TRADITIONAL_510K', 'PMA']) {
  test('FDA ' + submissionType + ' 补齐分组附件后立即解除缺件提示', async () => {
    const calls = []
    const c = mount('upload/UploadDialog.vue', {modelValue:false}, uploadApi({
      submitRegistrationCertificateUpload: async data => calls.push(data)
    }))
    try {
      c.props.modelValue = true
      await drain()
      const s = c.state
      s.facts.certificateType = 'FDA'
      await drain()
      await fillUpload(s, {...fda(), submissionType, fdaFileReferences:undefined})
      s.files = [raw('主件.pdf')]
      await s.submit()
      assert.match(s.error, /Summary|Indications for Use/)
      if (submissionType === 'PMA') s.fdaLabelingFiles = [raw('label.pdf')]
      else s.fdaIndicationsFiles = [raw('ifu.pdf')]
      await vue.nextTick()
      assert.match(s.error, /Summary/)
      s.fdaSummaryFiles = [raw('summary.pdf')]
      await vue.nextTick()
      assert.equal(s.summaryMaterialError, '')
      assert.equal(s.error, '')
      assert.equal(calls.length, 0)
    } finally { c.app.unmount() }
  })
}

test('注册证新建、变更、延续多文件提交保留原表单和幂等键，并给上传预留两分钟', async () => {
  const api = {}, calls = []
  const source = fs.readFileSync('src/api/dcc/registrationCertificate/index.ts', 'utf8')
  new Function('exports','require',transpile(source))(api, id => {
    if (id==='@/config/axios') return {default:{upload:async options=>calls.push(options)}}
    if (id==='qs') return {default:require('qs')}
    if (id==='@/utils') return {generateUUID:()=> 'test-uuid'}
    throw new Error('unexpected import ' + id)
  })
  const data = new FormData()
  data.append('file', raw('材料.pdf').raw, '材料.pdf')
  await api.submitRegistrationCertificateUpload(data,'new')
  await api.submitRegistrationCertificateChange(8,data,'change')
  await api.submitRegistrationCertificateRenewal(8,data,'renew')
  assert.deepEqual(calls.map(c=>c.url), ['uploads','8/changes','8/renewals'].map(s=>'/dcc/registration-certificates/'+s))
  assert.deepEqual(calls.map(c=>c.headers['Idempotency-Key']), ['new','change','renew'])
  assert.equal(calls[0].headers['X-DCC-Request-Id'], 'new')
  for (const call of calls) {
    assert.equal(call.data, data)
    assert.equal(call.timeout, 120000)
  }
})

test('原证其他和变更其他可区分，保留原变更附件分组，三类对比材料不暴露内部代码', async () => {
  const c = mount('change/ChangeDialog.vue',{modelValue:false,certificate:{certificateId:100}})
  try {
    const {state:s} = c
    assert.equal(s.materialName('DOMESTIC_OTHER_FILE'), '其他')
    assert.equal(s.changeAttachmentLabels.DOMESTIC_OTHER_FILE, undefined)
    assert.equal(s.changeAttachmentLabels.CHANGE_OTHER_FILE, '变更附件 · 其他文件')
    assert.equal(s.changeAttachmentLabels.CHANGE_TECHNICAL_REQUIREMENTS, '变更附件 · 产品技术要求')
    assert.equal(s.changeAttachmentLabels.CHANGE_MODEL_SPECIFICATION, '变更附件 · 型号规格')
    assert.equal(s.materialName('CHANGE_TECHNICAL_REQUIREMENTS'), '技术要求变更对比表')
    assert.equal(s.materialName('CHANGE_MODEL_SPECIFICATION'), '型号规格变更对比表')
    s.facts = ce()
    assert.equal(s.materialName('REGISTRATION_CERTIFICATE'), '注册证')
    s.facts = fda()
    assert.equal(s.materialName('REGISTRATION_CERTIFICATE'), 'Substantially Equivalent (SE) Letter')
    assert.equal(s.materialName('FDA_INDICATIONS_FOR_USE'), 'Indications for Use')
  } finally { c.app.unmount() }
})
