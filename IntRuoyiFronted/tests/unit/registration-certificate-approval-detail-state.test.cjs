const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const ts=require('typescript')
const vue=require('vue')
const {parse,compileScript,compileTemplate}=require('vue/compiler-sfc')
const transpile=source=>ts.transpileModule(source,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
function moduleFrom(path,imports=()=>({})){const out={};new Function('exports','require',transpile(fs.readFileSync(path,'utf8')))(out,imports);return out}
const facts=moduleFrom('src/views/dcc/registration-certificate/shared/facts.ts')
const approvalFields=moduleFrom('src/views/dcc/registration-certificate/approval/fields.ts',()=>facts)
const previewApi=moduleFrom('src/api/common/filePreview.ts')
const businessTime=moduleFrom('src/utils/businessTime.ts')
const dateTime=moduleFrom('src/views/dcc/registration-certificate/shared/dateTimeDisplay.ts',id=>{assert.equal(id,'@/utils/businessTime');return businessTime})
const registrationState=moduleFrom('src/views/dcc/registration-certificate/shared/state.ts')
const changes=moduleFrom('src/views/dcc/registration-certificate/shared/changeDisplay.ts',id=>{if(id==='./facts')return facts;throw Error('unexpected display import '+id)})
const drain=async()=>{for(let i=0;i<20;i++)await Promise.resolve();await vue.nextTick()}
const deferred=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b});return {promise,resolve,reject}}
const snapshot=(name='本次冻结产品')=>({status:'BPM_BOUND',requestedAt:1794933475000,purpose:'本次说明',submission:{ownerCompanyName:'冻结公司',factsJson:JSON.stringify({certificateType:'DOMESTIC',certificateNo:'旧顶层数据',ceCertificates:[]}),draft:{productName:name,registrantName:'冻结注册人',factsJson:JSON.stringify({certificateType:'FDA',submissionType:'EXEMPT',registrationNumber:'FDA-冻结号',ceCertificates:[]})}},changes:[{itemType:'PRODUCT_NAME',beforeValueJson:JSON.stringify({value:'变更前产品'}),afterValueJson:JSON.stringify({value:'变更后产品'})}],files:[{id:'71',fileKind:'REGISTRATION_CERTIFICATE',originalName:'批准信函.pdf'},{id:'72',fileKind:'CERTIFICATE_ATTACHMENT',originalName:'本次附件.pdf'},{id:'73',fileKind:'FDA_PRODUCT_DESCRIPTION',originalName:'产品描述.pdf'}]})
function mount(get,downloads={}){
 const path='src/views/dcc/registration-certificate/approval/RequestDetailPanel.vue',descriptor=parse(fs.readFileSync(path,'utf8')).descriptor
 const script=compileScript(descriptor,{id:path}),compiled=compileTemplate({id:path,source:descriptor.template.content,compilerOptions:{bindingMetadata:script.bindings}});assert.deepEqual(compiled.errors,[])
 const exports={},template={}
 const field=vue.defineComponent({props:['modelValue'],setup:p=>()=>vue.h('facts',{facts:p.modelValue},JSON.stringify(p.modelValue))})
  const comparison=vue.defineComponent({props:['before','after'],setup:p=>()=>vue.h('comparison',{},JSON.stringify([p.before,p.after]))})
 const viewer=vue.defineComponent({props:['previewSource'],setup:p=>()=>vue.h('viewer',{previewSource:p.previewSource})})
 new Function('exports','require','ref','computed','watch','shallowRef',transpile(script.content))(exports,id=>{
  if(id==='vue')return vue
  if(id==='@/config/axios')return {default:{get}}
  if(id==='@/utils/permission')return {checkPermi:()=>true,checkRole:roles=>roles.includes(downloads.role)}
  if(id==='element-plus')return {ElMessageBox:downloads.messageBox}
  if(id==='@/utils/filt'||id==='@/api/dcc/registrationCertificate'||id==='@/api/dcc/registrationCertificate/archive')return downloads
  if(id.endsWith('/facts'))return facts
  if(id==='./fields')return approvalFields
  if(id==='@/api/common/filePreview')return previewApi
  if(id.endsWith('/dateTimeDisplay'))return dateTime
  if(id.endsWith('/state'))return registrationState
  if(id.endsWith('/changeDisplay'))return changes
  if(id.endsWith('/shared/CatalogProductPicker.vue'))return {default:vue.defineComponent({name:'CatalogProductPicker',render:()=>null})}
  if(id.includes('FactsFields'))return {default:field}
  if(id.endsWith('/modify/AttributeComparison.vue'))return {default:comparison}
  if(id.includes('controlled-file/view'))return {default:viewer}
  throw Error('unexpected import '+id)
 },vue.ref,vue.computed,vue.watch,vue.shallowRef)
 new Function('exports','require',transpile(compiled.code))(template,()=>vue);exports.default.render=template.render
 const node=(type,text='')=>({type,text,props:{},children:[],parent:null})
 const renderer=vue.createRenderer({createElement:tag=>node(tag),createText:s=>node('#text',s),createComment:s=>node('#comment',s),insert(c,p,anchor){if(c.parent){const old=c.parent.children.indexOf(c);if(old>=0)c.parent.children.splice(old,1)}const i=anchor?p.children.indexOf(anchor):-1;if(i<0)p.children.push(c);else p.children.splice(i,0,c);c.parent=p},remove(c){if(c.parent)c.parent.children.splice(c.parent.children.indexOf(c),1)},setText:(n,s)=>n.text=s,setElementText:(n,s)=>{n.text=s;n.children=[]},parentNode:n=>n.parent,nextSibling:n=>n.parent?.children[n.parent.children.indexOf(n)+1],patchProp:(n,k,old,v)=>n.props[k]=v})
 const active=vue.ref(true)
 const props=vue.reactive({requestId:42,processInstanceId:'process-A'}),root=node('root'),app=renderer.createApp({render:()=>vue.h(vue.KeepAlive,null,{default:()=>active.value?vue.h(exports.default,props):null})})
 const ordinary=tag=>vue.defineComponent({inheritAttrs:false,setup:(_,ctx)=>()=>vue.h(tag,ctx.attrs,[ctx.slots.header?.(),ctx.slots.default?.()])})
 for(const tag of ['el-card','el-descriptions','el-descriptions-item','el-form','el-button'])app.component(tag,ordinary(tag))
 app.component('el-alert',vue.defineComponent({props:['title'],setup:p=>()=>vue.h('alert',{},p.title)}))
 app.component('el-dialog',vue.defineComponent({props:['modelValue'],setup:(p,ctx)=>()=>p.modelValue?vue.h('dialog',{},ctx.slots.default?.()):null}))
 app.component('el-table',vue.defineComponent({props:['data'],setup:(p,ctx)=>{vue.provide('rows',()=>p.data);return()=>vue.h('table',{},ctx.slots.default?.())}}))
 app.component('el-table-column',vue.defineComponent({props:['label','prop'],setup:(p,ctx)=>{const rows=vue.inject('rows');return()=>vue.h('column',{},[p.label,...rows().map(row=>ctx.slots.default?ctx.slots.default({row}):String(row[p.prop]??''))])}}))
 app.directive('loading',{})
 app.mount(root)
 const nodes=(type,n=root)=>[...(n.type===type?[n]:[]),...n.children.flatMap(c=>nodes(type,c))]
 const text=(n=root)=>n.type==='#comment'?'':n.text+n.children.map(text).join(' ')
 return {props,app,nodes,text,active,state:app._instance.subTree.component.subTree.component.setupState}
}
test('审批通过后重新查看同一申请，下载第二行对应文件',async()=>{
 let status='BPM_BOUND'
 const ids=[]
 const panel=mount(async()=>({...snapshot(),requestType:'DOWNLOAD_FILE',status}),{
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:72,canDownload:true}],
  downloadRegistrationCertificateFile:async id=>{ids.push(id);return {blob:new Blob(['pdf']),fileName:'本次附件.pdf'}},
  downloadByData:(_,name)=>ids.push(name)
 })
 try {
  await drain()
  const buttons=()=>panel.nodes('el-button').filter(n=>panel.text(n).trim()==='下载')
  assert.equal(buttons().length,0)
  panel.active.value=false
  await drain()
  status='APPROVED'
  panel.active.value=true
  await drain()
  assert.equal(buttons().length,1)
  await buttons()[0].props.onClick()
  assert.deepEqual(ids,['72','本次附件.pdf'])
 } finally {panel.app.unmount()}
})
test('仅已批准且当前有授权的文件可下载，保存后刷新授权',async()=>{
 let available=true
 const saved=[]
 const panel=mount(async()=>({...snapshot(),requestType:'DOWNLOAD_FILE',status:'APPROVED'}),{
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:71,canDownload:available},{businessFileId:72,canDownload:false}],
  downloadRegistrationCertificateFile:async id=>{assert.equal(id,'71');available=false;return {blob:new Blob(['pdf']),fileName:'证件.pdf'}},
  downloadByData:(_,name)=>saved.push(name)
 })
 await drain()
 const buttons=()=>panel.nodes('el-button').filter(n=>panel.text(n).trim()==='下载')
 assert.equal(buttons().length,1)
 await buttons()[0].props.onClick()
 await drain()
 assert.deepEqual(saved,['证件.pdf'])
 assert.equal(buttons().length,0)
 assert.match(panel.text(),/在线查看/)
 panel.app.unmount()
})

test('domestic renewal explains date-based activation and preserves explicit historical choices for audit only',async()=>{
 for(const [original,ids,expected] of [
  [true,[78,'9007199254740993'],'作废原注册证，作废变更批件 #78、#9007199254740993'],
  [false,[],'同日及以后获批且仍有效的批件沿用'],
  [undefined,[],'作废选择记录不完整'],[true,undefined,'作废选择记录不完整']
 ]){
  const data=snapshot()
  data.submission.draft.factsJson=JSON.stringify({certificateType:'DOMESTIC',classification:'第二类',domesticChangeIds:[42]})
  Object.assign(data.submission,{operation:'RENEWAL_CERTIFICATE',voidOriginalCertificate:original,voidChangeIds:ids})
  const c=mount(async()=>data)
  try{
   await drain()
   assert.ok(c.nodes('el-descriptions-item').some(n=>n.props.label==='延续生效规则'))
   assert.match(c.text(), /早于延续获批日的批件失效/)
   if (original === false) assert.doesNotMatch(c.text(), /未选择作废|原注册证不作废/)
   if (ids?.length) assert.match(c.text(), /手工选择仅供追溯/)
   assert.ok(c.text().includes(expected));assert.ok(!c.text().includes('#42'))
  }finally{c.app.unmount()}
 }
 assert.equal(approvalFields.renewalDisposition({certificateType:'CE'},{operation:'RENEWAL_CERTIFICATE'}),'')
 assert.equal(approvalFields.renewalDisposition({certificateType:'DOMESTIC'},{operation:'CHANGE_CERTIFICATE'}),'')
})

test('actual approval render uses current frozen draft facts, all file kinds and change before/after',async()=>{
 const c=mount(async()=>snapshot())
 try{await drain();const text=c.text();for(const expected of ['本次冻结产品','冻结注册人','FDA-冻结号','批准信函.pdf','本次附件.pdf','产品描述.pdf','变更前产品','变更后产品','2026-11-18 00:37:55'])assert.ok(text.includes(expected),expected);assert.ok(!text.includes('旧顶层数据'));assert.equal(c.nodes('facts')[0].props.facts.certificateType,'FDA');assert.equal(c.nodes('el-button').length,3);assert.ok(!text.includes('下载'))}finally{c.app.unmount()}
})

test('creation and change use their complete snapshot fields and pass readonly business context',async()=>{
 for(const operation of ['UPLOAD_CERTIFICATE','CHANGE_CERTIFICATE']){
  const data=snapshot();data.submission.operation=operation
  data.submission.draft.factsJson=JSON.stringify({certificateType:'DOMESTIC',ownProduct:true})
  Object.assign(data.submission.draft,{entrustedProduction:true,selfProduction:false,entrustedEnterprisesJson:'[{"enterpriseName":"受托企业甲"}]',modelSpecification:'未改动的型号',structureComposition:'未改动的结构',technicalRequirements:'本次变更的产品技术要求'})
  const c=mount(async()=>data)
  try{await drain();const labels=c.nodes('el-descriptions-item').map(n=>n.props.label)
   assert.equal(labels.includes('型号规格'),operation==='CHANGE_CERTIFICATE')
   assert.equal(labels.includes('结构组成'),operation==='CHANGE_CERTIFICATE')
   assert.equal(labels.includes('技术要求'),operation==='CHANGE_CERTIFICATE')
   assert.equal(c.text().includes('本次变更的产品技术要求'),operation==='CHANGE_CERTIFICATE')
   assert.ok(c.text().includes('受托企业甲'))
   if(operation==='CHANGE_CERTIFICATE')for(const value of ['未改动的型号','未改动的结构'])assert.ok(c.text().includes(value))
   const props=c.nodes('facts')[0].props;assert.equal(props['approval-operation'],operation);assert.ok('approval-readonly' in props);assert.ok('readonly' in props)
   const form=c.nodes('el-form').find(n=>n.props.inert!==undefined);assert.ok(form,'the complete approval facts section must be inert and non-clickable')
  }finally{c.app.unmount()}
 }
})

test('approval materials show entrusted enterprise names and an explicit empty or invalid value',async()=>{
 const data=snapshot();data.submission.draft.entrustedEnterprisesJson='[]'
 const c=mount(async()=>data)
 try{await drain();assert.equal(c.state.display('[]','entrustedEnterprisesJson'),'无')
  const names=JSON.stringify([{enterpriseId:7,enterpriseName:'模拟受托企业甲'},{enterpriseName:'模拟受托企业乙'}])
  assert.equal(c.state.display(names,'entrustedEnterprisesJson'),'模拟受托企业甲、模拟受托企业乙')
  assert.equal(c.state.display('{bad','entrustedEnterprisesJson'),'受托企业数据格式异常')
  assert.equal(c.state.display('[{"enterpriseId":7}]','entrustedEnterprisesJson'),'受托企业数据格式异常')
  const items=c.nodes('el-descriptions-item');const item=items.find(n=>n.props.label==='受托企业')
  assert.ok(item);assert.equal(c.text(item).trim(),'无')
 }finally{c.app.unmount()}
})

test('switching request and process drops late old response and clears old exact preview',async()=>{
 const pending=[],calls=[],c=mount(args=>{calls.push(args);const d=deferred();pending.push(d);return d.promise})
 try{pending[0].resolve(snapshot('旧申请'));await drain();c.nodes('el-button')[0].props.onClick();await drain();assert.equal(c.nodes('viewer').length,1)
  c.props.requestId=99;c.props.processInstanceId='process-B';await drain();assert.equal(c.nodes('viewer').length,0);assert.ok(!c.text().includes('旧申请'))
  c.props.requestId=100;c.props.processInstanceId='process-C';await drain();pending[2].resolve(snapshot('最终申请'));await drain();pending[1].resolve(snapshot('过时申请'));await drain();assert.ok(c.text().includes('最终申请'));assert.ok(!c.text().includes('过时申请'));assert.deepEqual(calls[1].params,{requestId:99,processInstanceId:'process-B'});assert.deepEqual(calls[2].params,{requestId:100,processInstanceId:'process-C'})
 }finally{c.app.unmount()}
})

test('online preview uses actual approval source builder with exact request process and file identity',async()=>{
 const c=mount(async()=>snapshot())
 try{await drain();c.nodes('el-button')[2].props.onClick();await drain();assert.deepEqual(c.nodes('viewer')[0].props.previewSource,{type:'DCC_REGISTRATION_CERTIFICATE_APPROVAL',businessFileId:'73',requestId:42,processInstanceId:'process-A'});assert.equal(c.nodes('a').length,0);assert.ok(!c.text().includes('下载'))}finally{c.app.unmount()}
})

test('authorization denial is explicit and removes another submission and its preview',async()=>{
 const c=mount(async({params})=>{if(params.requestId===42)return snapshot('可读旧申请');throw Error('当前任务无权查看该申请')})
 try{await drain();c.nodes('el-button')[0].props.onClick();await drain();c.props.requestId=43;await drain();assert.ok(c.text().includes('当前任务无权查看该申请'));assert.ok(!c.text().includes('可读旧申请'));assert.equal(c.nodes('facts').length,0);assert.equal(c.nodes('table').length,0);assert.equal(c.nodes('viewer').length,0);assert.equal(c.state.loading,false)}finally{c.app.unmount()}
})


test('CE approval shows both same-revision certificates by type and labels the new letter', async () => {
 const data=snapshot()
 const facts={certificateType:'CE',classification:'Class III',ceCertificates:[
  {certificateType:'EU_QMS',revision:'Rev.00',certificateNo:'QMS-1'},
  {certificateType:'EU_TD',revision:'Rev.00',certificateNo:'TD-1',issueDate:'2026-12-01'}
 ]}
 data.submission.draft.factsJson=JSON.stringify(facts)
 data.files=[{id:'77',fileKind:'CE_PRODUCT_LIST_PROOF',originalName:'清单.pdf'}]
 data.changes=[{itemType:'CERTIFICATE_INFORMATION',afterValueJson:JSON.stringify({value:JSON.stringify(facts)})}]
 const c=mount(async()=>data)
 try {
  await drain()
  for(const expected of ['EU QMS Rev.00 / 证书编号：QMS-1','EU TD Rev.00 / 证书编号：TD-1','产品清单证明信']) assert.ok(c.text().includes(expected),expected)
 }finally{c.app.unmount()}
})

test('actual change rendering decodes nested facts JSON and localized CE revisions enums and booleans',async()=>{
 const data=snapshot(),before={certificateType:'CE',certificateStatus:'SUSPENDED',ownProduct:true,productCompanyName:'上海七木医疗器械有限公司',ceCertificates:[{revision:'1',certificateNo:'CE-OLD',issueDate:''}]},after={certificateType:'CE',certificateStatus:'VALID',ownProduct:false,ceCertificates:[{revision:'2',certificateNo:'',issueDate:'2026-10-30'}]}
 data.changes=[{itemType:'CERTIFICATE_INFORMATION',beforeValueJson:JSON.stringify({value:JSON.stringify(before)}),afterValueJson:JSON.stringify({value:JSON.stringify(after)})}]
 const c=mount(async()=>data)
 try{await drain();const rendered=c.nodes('table')[0];const text=n=>n.text+n.children.map(text).join(' '),content=text(rendered);for(const expected of ['证件状态：暂停','证件状态：有效','产品归属：上海七木医疗器械有限公司','产品归属：其他','证书Rev.记录','Rev. 1','Rev. 2','证书编号：CE-OLD','签发日期：未填写','签发日期：2026-10-30'])assert.ok(content.includes(expected),expected);assert.ok(!content.includes('factsJson'));assert.ok(!content.includes('SUSPENDED'));assert.ok(!content.includes('certificateStatus'));assert.ok(!content.includes('{"'))}finally{c.app.unmount()}
})

const headerDownload=c=>c.nodes('el-button').find(n=>/ZIP（|下载原件/.test(c.text(n)))
const downloadRequest=()=>({...snapshot(),certificateId:183,requestType:'DOWNLOAD_FILE',status:'APPROVED',
 files:[{id:507,versionId:192,sourceSnapshotId:903,originalName:'主证.pdf'},
        {id:508,versionId:192,originalName:'说明书.pdf'},
        {id:506,versionId:191,sourceSnapshotId:899,originalName:'主证.pdf'}]})
test('批准单一次下载 ZIP，只包含本单的现行和历史同名原件，忙时禁止重复点击',async()=>{
 const data=downloadRequest(),calls=[],saved=[],pending=deferred()
 const c=mount(async()=>data,{
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[507,508,506,999].map(businessFileId=>({businessFileId,canDownload:true})),
  downloadRegistrationZip:async(...args)=>{calls.push(args);return pending.promise},
  downloadByData:(_,name)=>saved.push(name)
 })
 try{
  await drain()
  const button=headerDownload(c)
  assert.match(c.text(button),/全部下载 ZIP（3 份）/)
  assert.equal(c.nodes('el-button').filter(n=>c.text(n).trim()==='下载').length,3)
  const first=button.props.onClick()
  await drain()
  assert.equal(button.props.disabled,true)
  await button.props.onClick()
  assert.deepEqual(calls,[[183,[
   {businessFileId:507,versionId:192,sourceSnapshotId:903},
   {businessFileId:508,versionId:192,sourceSnapshotId:undefined},
   {businessFileId:506,versionId:191,sourceSnapshotId:899}
  ]]])
  pending.resolve({blob:new Blob(['zip'],{type:'application/zip'}),fileName:'注册证材料.zip'})
  await first
  assert.deepEqual(saved,['注册证材料.zip'])
 }finally{c.app.unmount()}
})
test('部分失效仅打包仍有权的文件，下载失败不保存，刷新剩一件后直下原件',async()=>{
 let ids=[507,506]
 const saved=[],calls=[]
 const c=mount(async()=>downloadRequest(),{
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>ids.map(businessFileId=>({businessFileId,canDownload:true})),
  downloadRegistrationZip:async(_,files)=>{calls.push(files.map(f=>f.businessFileId));ids=[506];throw Error('授权已变更')},
  downloadRegistrationCertificateFile:async id=>{calls.push(id);ids=[];return {blob:new Blob(['pdf']),fileName:'主证.pdf'}},
  downloadByData:(_,name)=>saved.push(name)
 })
 try{
  await drain()
  assert.match(c.text(),/当前可下载 2 份/)
  await headerDownload(c).props.onClick()
  await drain()
  assert.deepEqual(saved,[])
  assert.match(c.text(),/授权已变更/)
  assert.match(c.text(headerDownload(c)),/下载原件/)
  await headerDownload(c).props.onClick()
  await drain()
  assert.deepEqual(calls,[[507,506],506])
  assert.deepEqual(saved,['主证.pdf'])
  assert.equal(headerDownload(c),undefined)
 }finally{c.app.unmount()}
})
test('在审、驳回、撤回、非下载申请不显示统一下载入口',async()=>{
 for(const state of [{status:'BPM_BOUND'},{status:'REJECTED'},{status:'WITHDRAWN'},{requestType:'UPLOAD'}]){
  const c=mount(async()=>({...downloadRequest(),...state}),{getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:507,canDownload:true}]})
  try{await drain();assert.equal(headerDownload(c),undefined)}finally{c.app.unmount()}
 }
})

test('下载审批人按本单文件撤权，原因必填且撤权后其余文件保持授权', async()=>{
 const calls=[]
 const grants=[71,72].map(id=>({businessFileId:id,grantId:id+500,grantType:'DOWNLOAD',status:'ACTIVE'}))
 const panel=mount(async()=>({...snapshot(),requestType:'DOWNLOAD_FILE',status:'APPROVED'}),{
  role:'dcc_registration_certificate_approver',
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[],
  getRegistrationCertificateAccessRequestStatus:async()=>({requestId:'42',requestType:'DOWNLOAD_FILE',requestStatus:'APPROVED',bpmProcessInstanceId:'process-A',grants}),
  messageBox:{prompt:async(msg,title,o)=>{
   assert.match(msg,/本次附件/);assert.notEqual(o.inputValidator('  '),true);assert.notEqual(o.inputValidator('字'.repeat(513)),true)
   return {value:' 到期收回 '}
  }},
  revokeRegistrationCertificateGrant:async(id,body)=>{calls.push([id,body]);grants[1].status='REVOKED'}
 })
 try {
  await drain()
  const buttons=()=>panel.nodes('el-button').filter(n=>panel.text(n).trim()==='撤销下载授权')
  assert.equal(buttons().length,2)
  await buttons()[1].props.onClick()
  await drain()
  assert.deepEqual(calls,[[572,{reason:'到期收回'}]])
  assert.equal(buttons().length,1)
  assert.match(panel.text(),/已撤权/)
 } finally { panel.app.unmount() }
})
test('无审批角色的申请人不加载撤权操作',async()=>{
 let checks=0
 const panel=mount(async()=>({...snapshot(),requestType:'DOWNLOAD_FILE',status:'APPROVED'}),{
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[],
  getRegistrationCertificateAccessRequestStatus:async()=>{checks++;throw Error('无授权')}
 })
 try {await drain(); assert.equal(checks,0);assert.doesNotMatch(panel.text(),/撤销下载授权/)}
 finally { panel.app.unmount() }
})
