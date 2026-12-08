const {test}=require('node:test'), assert=require('node:assert/strict'), fs=require('node:fs'), path=require('node:path'), vm=require('node:vm'), ts=require('typescript')
const {ref,watch,computed,reactive,nextTick}=require('vue')
const source=fs.readFileSync(path.resolve(__dirname,'../../src/views/mes/pro/production-release/components/MarketReleaseNegativeDecision.vue'),'utf8')
function harness(overrides={}){
 const props=reactive({releaseTransactionId:'1',workTaskId:'2',expectedVersion:3,pending:true,active:true}), events=[]
 let resolve;const pending=new Promise(r=>resolve=r)
 const context={ref,watch,computed,onBeforeUnmount:()=>{},defineProps:()=>props,defineEmits:()=>((...x)=>events.push(x)),generateUUID:()=> 'key',getEdhrRelease:async()=>({releaseTransactionId:'1',releaseStatus:'PENDING_APPROVAL',releaseApprovalWorkTaskId:'2',version:3}),rejectEdhrRelease:()=>pending,withdrawEdhrRelease:()=>pending,...overrides}
 const script=source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
 const ast=ts.createSourceFile('x.ts',script,ts.ScriptTarget.Latest,true)
 const clean=ast.statements.filter(s=>!ts.isImportDeclaration(s)).map(s=>s.getText(ast)).join('\n')
 vm.runInNewContext(ts.transpileModule(clean+'\nglobalThis.api={open,submit,visible,password,receipt,action,submitting,uncertain,verifyLatest}',{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText,context)
 return {...context.api,props,events,resolve}
}
test('task/version identity and parent lifecycle invalidate credentials',async()=>{const h=harness();await h.open('reject');assert.ok(h.receipt.value);h.password.value='credential';h.props.expectedVersion=4;await nextTick();assert.equal(h.visible.value,false);assert.equal(h.password.value,'');await h.open('reject');assert.equal(h.receipt.value,undefined);h.props.active=false;await nextTick();assert.equal(h.visible.value,false)})
test('inflight negative decision cannot switch action or reopen',async()=>{const h=harness();await h.open('reject');const writing=h.submit();assert.equal(h.submitting.value,true);await h.open('withdraw');assert.equal(h.action.value,'reject');h.resolve({});await writing;assert.ok(h.events.some(e=>e[0]==='changed'))})
test('real task entry passes formal task and version and blocks parent approval',()=>{const s=fs.readFileSync(path.resolve(__dirname,'../../src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue'),'utf8');assert.match(s,/:work-task-id="releaseContext.releaseApprovalWorkTaskId"/);assert.match(s,/:expected-version="releaseContext.version"/);assert.match(s,/if \(!releaseDialogVisible.value \|\| releaseNegativeBusy.value \|\| releaseNegativeUncertain.value/);assert.match(s,/:active="releaseDialogVisible"/)})

test('business rejection permits retry but transport failure locks same scope across reopen',async()=>{
 const business=harness({rejectEdhrRelease:async()=>{throw {code:400,message:'invalid'}}});await business.open('reject');await business.submit();assert.equal(business.uncertain.value,false)
 const network=harness({rejectEdhrRelease:async()=>{throw new Error('network')}});await network.open('reject');await network.submit();assert.equal(network.uncertain.value,true);network.visible.value=false;await nextTick();await network.open('reject');assert.equal(network.visible.value,false);assert.equal(network.uncertain.value,true)
})
test('pending readback preserves uncertainty while exact terminal receipt clears scope',async()=>{
 let status='PENDING_APPROVAL';const h=harness({rejectEdhrRelease:async()=>{throw new Error('network')},getEdhrRelease:async()=>({releaseTransactionId:'1',releaseApprovalWorkTaskId:'2',version:3,releaseStatus:status})});await h.open('reject');await h.submit();await h.verifyLatest();assert.equal(h.uncertain.value,true);status='REJECTED';await h.verifyLatest();assert.equal(h.uncertain.value,false);assert.ok(h.events.some(e=>e[0]==='verified'))
})

test('remounted child inherits parent scope lock and keeps verification reachable',async()=>{const old=harness();await old.open('reject');old.visible.value=false;const remount=harness();remount.props.scopeUncertain=true;await remount.open('reject');assert.equal(remount.visible.value,false);assert.equal(remount.uncertain.value,true);assert.match(source,/v-if="uncertain"[^>]*@click="verifyLatest"/)})
test('signing rejects receipt for a different batch',async()=>{const h=harness({getEdhrRelease:async()=>({releaseTransactionId:'1',batchExecutionId:'wrong',releaseStatus:'PENDING_APPROVAL',releaseApprovalWorkTaskId:'2',version:3})});h.props.batchExecutionId='expected';await h.open('reject');assert.equal(h.receipt.value,undefined)})
