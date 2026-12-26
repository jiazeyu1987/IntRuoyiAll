const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),ts=require('typescript'),vue=require('vue')
const {parse,compileScript}=require('vue/compiler-sfc')
const {descriptor}=parse(fs.readFileSync('src/views/dcc/controlled-file/detail/index.vue','utf8')),ast=ts.createSourceFile('detail.ts',descriptor.scriptSetup.content,ts.ScriptTarget.Latest,true)
const decl=(name,required=true)=>{const node=ast.statements.find(n=>ts.isVariableStatement(n)&&n.declarationList.declarations.some(d=>d.name.text===name));if(required)assert.ok(node,name);return node?node.getText(ast):''}
function flowHelper(){const c={exports:{}};vm.runInNewContext(ts.transpileModule(fs.readFileSync('src/views/dcc/controlled-file/detail/native-approval-progress.ts','utf8'),{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText,c);return c.exports}
function host(type='OBSOLETE',changes={}){
 const c={exports:{},String,computed:vue.computed,viewerMode:vue.ref(false),isBrowserTraceabilityPage:vue.ref(false),showDetailManagementActions:vue.ref(false),isApprovalUploadHandlingPage:vue.ref(true),signoffAssignmentState:vue.ref(undefined),fileDetail:vue.ref({id:'4033',needTraining:true}),approvalProcessInstanceId:vue.ref('actual-obsolete-bpm'),approvalTodoTask:vue.ref({id:'actual-task',processInstanceId:'actual-obsolete-bpm',taskDefinitionKey:'MATRIX_REVIEW',status:1,assigneeUserId:'1'}),approvalProgressScope:vue.ref({fileId:'4033',bpmRound:'actual-obsolete-bpm',applicationType:type}),applicationRoundSelection:vue.ref({primaryBpmRound:'actual-obsolete-bpm',blockedReason:'',lockPrimaryRound:true}),applicationRoundContextKey:vue.ref('actual-context'),applicationApprovalRead:vue.ref({contextKey:'actual-context',processInstanceId:'actual-obsolete-bpm',taskId:'actual-task'}),currentUserId:vue.ref('1'),checkPermi:()=>true,...changes}
 const script=decl('isExternalReviewProcess')+decl('isSignoffTask')+decl('currentApprovalApplicationType')+decl('currentApprovalTaskName')+decl('canShowSignoffAssignment')+decl('approvalHandlingTrainingText')+'\nexports.allowed=canShowSignoffAssignment;exports.taskName=currentApprovalTaskName;exports.training=approvalHandlingTrainingText;'
 Object.assign(c,flowHelper())
 if(!Object.hasOwn(changes,'approvalProgressScope'))c.approvalProgressScope.value.flowContract={controlledFileId:'4033',bpmRound:'actual-obsolete-bpm',applicationType:type,status:'READY',processDefinitionId:'exact',deploymentId:'deployment',definitionDigest:'a'.repeat(64),executionContract:'PUBLIC_MATRIX_NATIVE_V1',flowRule:type==='OBSOLETE'?'PUBLIC_V5_OBSOLETE_APPROVAL_END':'PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL',needTraining:type==='OBSOLETE'?null:true,formInstanceId:type==='OBSOLETE'?'50':null,formInstanceCode:type==='OBSOLETE'?'FORM-50':null}
 vm.runInNewContext(ts.transpileModule(script,{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText,c)
 return{c,...c.exports}
}
function renderAssignment(h){
 const find=n=>{if(n.type===1&&n.tag==='DetailSignoffAssignment')return n;for(const ch of [...(n.children||[]),...(n.branches||[])]){const found=find(ch);if(found)return found}}
 const node=find(descriptor.template.ast);assert.ok(node)
 const compiled=compileScript(parse('<template>'+node.loc.source+'</template><script setup>const canShowSignoffAssignment=__host.allowed;const fileDetail=__host.c.fileDetail;const approvalProcessInstanceId=__host.c.approvalProcessInstanceId;const approvalTodoTask=__host.c.approvalTodoTask;const isSignoffTask=true;const showDetailManagementActions=false;let signoffAssignmentState;const handleSignoffAssignmentState=()=>{};const handleSignoffAssignmentSaved=()=>{};const reloadAll=()=>{};</script>').descriptor,{id:'actual-todo-signoff',inlineTemplate:true})
 const c={exports:{},require:()=>vue,__host:h};vm.runInNewContext(ts.transpileModule(compiled.content,{compilerOptions:{module:ts.ModuleKind.CommonJS}}).outputText,c)
 const renderer=vue.createRenderer({createElement:type=>({type,children:[]}),createText:text=>({text}),createComment:()=>({}),insert:(n,p)=>p.children.push(n),remove(){},setText(){},setElementText:(n,t)=>{n.text=t},patchProp(){},parentNode:()=>null,nextSibling:()=>null})
 const seen=[];const app=renderer.createApp(c.exports.default);app.component('el-button',{setup:(_p,ctx)=>()=>vue.h('button',ctx.slots.default?.())});app.component('DetailSignoffAssignment',{props:['fileId','taskId','processInstanceId'],setup:p=>{seen.push({...p});return()=>vue.h('button','原签名指派面板')}});app.mount({children:[]});app.unmount();return seen
}
test('actual parent normal center todo renders original assignment for each verified native type without granting management',()=>{
 for(const type of ['UPLOAD','REVISION','OBSOLETE']){const h=host(type);const seen=renderAssignment(h);assert.equal(seen.length,1);assert.equal(h.allowed.value,true);assert.deepEqual(seen[0],{fileId:'4033',taskId:'actual-task',processInstanceId:'actual-obsolete-bpm'});assert.equal(h.c.showDetailManagementActions.value,false)}
})
test('actual entry denies readonly, mismatched task/round/file, user or external review while original eligible management remains available',()=>{
 for(const changes of [{viewerMode:vue.ref(true)},{isBrowserTraceabilityPage:vue.ref(true)},{fileDetail:vue.ref({id:'4033',processType:'EXTERNAL_REVIEW'}),checkPermi:()=>false},{approvalProgressScope:vue.ref(undefined)},{approvalProgressScope:vue.ref({fileId:'other',bpmRound:'actual-obsolete-bpm',applicationType:'OBSOLETE'})},{approvalTodoTask:vue.ref({id:'bad',processInstanceId:'another-bpm',taskDefinitionKey:'MATRIX_REVIEW',status:1,assigneeUserId:'1'})},{currentUserId:vue.ref('2')},{applicationRoundSelection:vue.ref({primaryBpmRound:null,blockedReason:'未核验',lockPrimaryRound:true})}])assert.equal(host('OBSOLETE',changes).allowed.value,false)
 for(const read of [undefined,{contextKey:'stale-context',processInstanceId:'actual-obsolete-bpm',taskId:'actual-task'},{contextKey:'actual-context',processInstanceId:'actual-obsolete-bpm',taskId:'another-dept-task'}])assert.equal(host('OBSOLETE',{applicationApprovalRead:vue.ref(read)}).allowed.value,false)
 // Native assignment uses the verified current task and leader, independent of the external review menu.
 assert.equal(host('REVISION',{checkPermi:()=>false}).allowed.value,true)
 assert.equal(host('REVISION',{showDetailManagementActions:vue.ref(true),isApprovalUploadHandlingPage:vue.ref(false)}).allowed.value,true)
})
test('verified assignment hides the assignment panel from the actual signer',()=>{
 const h=host('UPLOAD');assert.equal(h.allowed.value,true)
 h.c.signoffAssignmentState.value={fileId:'4033',taskId:'actual-task',assigned:true}
 assert.equal(h.allowed.value,false)
})

test('current task title separates leader assignment and actual review only after exact task state is read',()=>{
 const h=host('UPLOAD')
 assert.match(h.taskName.value,/正在核验/)
 h.c.signoffAssignmentState.value={fileId:'4033',taskId:'actual-task',assigned:false}
 assert.equal(h.taskName.value,'部门负责人签名指派')
 h.c.signoffAssignmentState.value={fileId:'4033',taskId:'actual-task',assigned:true}
 assert.equal(h.taskName.value,'实际会签人会签')
 h.c.signoffAssignmentState.value={fileId:'4033',taskId:'old-task',assigned:true}
 assert.match(h.taskName.value,/正在核验/)
})
test('actual handling application copy uses current verified obsolete round rather than original file training flag',()=>{
 assert.ok(descriptor.template.content.includes('label="培训要求">{{ approvalHandlingTrainingText }}'))
 const obsolete=host('OBSOLETE');assert.match(obsolete.training.value,/无需培训/)
 for(const type of ['UPLOAD','REVISION']){const h=host(type);assert.equal(h.training.value,'需要培训');h.c.approvalProgressScope.value.flowContract.needTraining=false;assert.equal(h.training.value,'无需培训')}
 assert.equal(host('OBSOLETE',{approvalProgressScope:vue.ref(undefined)}).training.value,'本次申请身份尚未核验')
})
