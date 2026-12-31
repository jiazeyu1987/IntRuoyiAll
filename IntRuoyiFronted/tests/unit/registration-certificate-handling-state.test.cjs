const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs'),ts=require('typescript'),vue=require('vue')
const {parse,compileScript,compileTemplate}=require('vue/compiler-sfc')
const transpile=s=>ts.transpileModule(s,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
const drafts={};new Function('exports','require',transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/draftState.ts','utf8')))(drafts,id=>{assert.equal(id,'vue');return vue})
const drain=async()=>{for(let i=0;i<30;i++)await Promise.resolve();await vue.nextTick()}
test('草稿从回填结束建基线，模型下拉修改和附件删除均被捕获，提交busy独立',async()=>{
 const ready=vue.ref(false),busy=vue.ref(false),model=vue.reactive({selected:[],files:[]}),states=[]
 const stop=drafts.trackDraft(()=>ready.value,()=>busy.value,()=>model,state=>states.push(state))
 try{model.selected=['旧选项'];model.files=[{raw:new Blob(['original'])}];ready.value=true;await drain();assert.deepEqual(states.at(-1),{dirty:false,busy:false});model.selected=['新选项'];await drain();assert.equal(states.at(-1).dirty,true);model.selected=['旧选项'];await drain();assert.equal(states.at(-1).dirty,false);model.files=[];await drain();assert.equal(states.at(-1).dirty,true);busy.value=true;await drain();assert.deepEqual(states.at(-1),{dirty:true,busy:true});ready.value=false;await drain();assert.equal(states.at(-1).dirty,false)}finally{stop()}
})
function mountPage(overrides={}){
 const route=vue.reactive({params:{id:'10'},query:{versionId:'20',action:overrides.action}}),moves=[],guards={},confirmations=[]
 const router={options:{history:{state:{back:overrides.back??null}}},back:()=>moves.push('back'),push:path=>moves.push(path),replace:value=>moves.push(value)}
 const source=fs.readFileSync('src/views/dcc/registration-certificate/handling/HandlingPage.vue','utf8'),descriptor=parse(source).descriptor
 const compiled=compileScript(descriptor,{id:'handling'});assert.deepEqual(compileTemplate({id:'handling',source:descriptor.template.content,compilerOptions:{bindingMetadata:compiled.bindings}}).errors,[])
 const exports={},queries=[];const detail={certificateId:10,versionId:20,snapshotId:30,rowVersion:1,versionNo:2,currentVersionId:20,pendingVersionId:21,status:'CURRENT',expiryDate:'2099-12-31',factsJson:JSON.stringify({certificateType:'DOMESTIC',classification:'第二类',certificateStatus:'VALID'}),...overrides.detail}
 const archive={version:{id:20},snapshotId:30,snapshots:[{id:30,versionId:20,productName:'真实摘要'}]}
 new Function('exports','require','window','crypto',transpile(compiled.content))(exports,function resolve(id){
  if(id==='@/store/modules/user')return {useUserStore:()=>({getRoles:overrides.roles??['tenant_admin','dcc_registration_certificate_approver']})}
  if(id==='./options'){
   const mod={}
   new Function('exports','require',transpile(fs.readFileSync('src/views/dcc/registration-certificate/handling/options.ts','utf8')))(mod,resolve)
   return mod
  }
  if (id === '@/utils/sessionExit') return { sessionExit: { pending: false } }
  if(id==='vue')return vue
  if(id==='vue-router')return {useRoute:()=>route,useRouter:()=>router,onBeforeRouteLeave:fn=>guards.leave=fn,onBeforeRouteUpdate:fn=>guards.update=fn}
  if(id==='element-plus')return {ElMessageBox:{confirm:async(...args)=>{confirmations.push(args);if(overrides.cancel)throw Error('cancel')}}}
  if(id==='@/utils/permission')return {
   checkRole:keys=>overrides.roles===undefined||keys.some(k=>overrides.roles.includes(k)),
   checkPermi:keys=>overrides.permissions===undefined||keys.some(k=>overrides.permissions.includes(k))
  }
  if(id==='@/api/dcc/registrationCertificate')return {getRegistrationCertificateDetail:async(...args)=>{queries.push(args);return {...detail,certificateId:args[0],versionId:args[1]}},voidRegistrationCertificate:overrides.revoke || (async()=>{})}
  if(id==='@/api/dcc/registrationCertificate/archive')return {getRegistrationArchive:async(_id,versionId)=>({...archive,version:{id:versionId}})}
  if(id==='../detail/fields')return {buildFields:()=>({title:'真实摘要',number:'证号',summaryRows:[],status:'有效'})}
  if(id==='../detail/materials')return {snapshotFor:()=>archive.snapshots[0]}
  if(id==='../shared/facts')return {parseFacts:value=>JSON.parse(value||'{}'),isFiling:()=>false}
  if(id==='../shared/state')return {isRegistrationCertificateExpired:value=>value==='2000-01-01'}
  if(id.endsWith('.vue'))return {default:{}}
  throw Error('unexpected '+id)
 },{addEventListener(){},removeEventListener(){}},{randomUUID:()=> 'key'})
 exports.default.render=()=>vue.h('div')
 const renderer=vue.createRenderer({createElement:()=>({children:[]}),createComment:()=>({}),createText:()=>({}),insert:(c,p)=>p.children.push(c),remove(){},setText(){},setElementText(){},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const app=renderer.createApp(exports.default),vm=app.mount({children:[]})
 return {state:vm.$.setupState,app,route,moves,guards,confirmations,queries}
}
test('保存本页签不丢弃其他页签草稿；深链接成功返回真实列表',async()=>{
 const c=mountPage();try{await drain();c.state.setDraft('renewal',{dirty:true,busy:false});c.state.saved('modify');await drain();assert.equal(c.moves.length,0);assert.equal(c.state.drafts.renewal.dirty,true);assert.equal(c.state.active,'renewal');assert.match(c.state.notice,/仍保留/);c.state.setDraft('renewal',{dirty:false,busy:false});c.state.saved('renewal');assert.deepEqual(c.moves,['/mdm/registration-certificate'])}finally{c.app.unmount()}
})
test('同组件路由更新必须询问未保存内容；取消不重置原稿，繁忙时不允许离开',async()=>{
 const c=mountPage({cancel:true});try{await drain();c.state.setDraft('change',{dirty:true,busy:false});assert.equal(await c.guards.update({params:{id:'11'},query:{versionId:'22'}}),false);assert.equal(c.state.drafts.change.dirty,true);assert.equal(c.confirmations.length,1);c.state.setDraft('change',{dirty:true,busy:true});assert.equal(await c.guards.leave({ path: '/other' }),false);assert.match(c.state.error,/正在读取或提交/)}finally{c.app.unmount()}
})
test('切换证件重新查询版本，失效证管理员直接修改页签关闭',async()=>{
 const c=mountPage({detail:{expiryDate:'2000-01-01'}});try{await drain();assert.equal(c.state.mayModify,false);c.route.params.id='11';c.route.query.versionId='21';await drain();assert.equal(c.queries.length,2);assert.deepEqual(c.queries[1],['11','21'])}finally{c.app.unmount()}
})

for(const [label,roles,permissions,status,expected] of [
 ['仅有变更提交权',[],['change:submit'],'CURRENT',['change']],
 ['注册部经理只有审批权',['dcc_registration_certificate_approver'],['access-request:approve'],'CURRENT',['void']],
 ['普通查看用户',['dcc_registration_certificate_visitor'],['query-current'],'CURRENT',[]],
 ['仅管理员角色可修正待生效证',['tenant_admin'],[],'PENDING_EFFECTIVE',['modify']],
 ['有上传及变更权也不能修正待生效证',['dcc_registration_certificate_upload'],['change:submit'],'PENDING_EFFECTIVE',[]],
 ['旧撤销权限不能代替角色',[],['void'],'CURRENT',[]],
 ['项目代码管理员',['dcc_project_code_admin'],[],'CURRENT',['void']],
 ['仅租户管理员',['tenant_admin'],['void'],'CURRENT',['modify']],
 ['仅超级管理员',['super_admin'],['void'],'CURRENT',['modify']]
]){
 test('按权限进入办理页 '+label,async()=>{
  const c=mountPage({roles,permissions:permissions.map(p=>'dcc:registration-certificate:'+p),detail:{status}})
  try {
   await drain()
   const {mayChange:change,mayRenew:renewal,mayModify:modify,mayVoid:voidPermission}=c.state
   const actual=Object.entries({change,renewal,modify,void:voidPermission}).filter(([,allowed])=>allowed).map(([action])=>action)
   assert.deepEqual(actual,expected)
   assert.equal(c.state.active,expected[0]||'')
   if(!expected.length)assert.match(c.state.error,/没有可办理业务/)
  } finally { c.app.unmount() }
 })
}

for(const action of ['renewal','change','modify','void']){
 test('弹窗选择后直接进入 '+action,async()=>{
  const c=mountPage({action})
  try{await drain();assert.equal(c.state.active,action);assert.deepEqual(c.state.options.map(i=>i.label),['延续','变更','修改','撤销'])
   c.state.setDraft('change',{dirty:true,busy:false})
   c.route.query.action='modify';await drain();assert.equal(c.state.active,'modify');assert.equal(c.queries.length,1);assert.equal(c.state.drafts.change.dirty,true)
  }finally{c.app.unmount()}
 })
}
test('FDA 豁免展示四项，管理员可修改，不能越权撤销或延续',async()=>{
 const c=mountPage({action:'void',roles:['tenant_admin'],detail:{factsJson:JSON.stringify({certificateType:'FDA',submissionType:'EXEMPT'})}})
 try{await drain();assert.deepEqual(c.state.options.map(i=>i.disabled),[true,false,false,true]);assert.equal(c.state.active,'');assert.match(c.state.error,/项目代码管理员或注册部经理/)}finally{c.app.unmount()}
})
test('撤销需要六位 PIN，失败后清空，成功返回列表',async()=>{
 let calls=0
 const c=mountPage({action:'void',revoke:async(id,payload)=>{assert.equal(payload.signaturePin.length,6);if(++calls===1)throw Error('PIN 校验失败')}})
 try{
  await drain();c.state.voidDate='2026-12-24';c.state.voidReason='测试';await drain()
  c.state.confirmVoid();assert.equal(c.state.confirming,true)
  c.state.signaturePin='12';await c.state.revoke();assert.equal(calls,0)
  c.state.signaturePin='123456';await c.state.revoke();assert.equal(calls,1);assert.equal(c.state.signaturePin,'');assert.match(c.state.voidError,/PIN/);assert.equal(c.moves.length,0)
  c.state.signaturePin='654321';await c.state.revoke();assert.equal(calls,2);assert.equal(c.state.signaturePin,'');assert.deepEqual(c.moves,['/mdm/registration-certificate'])
 }finally{c.app.unmount()}
})
