const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('fs'),path=require('path'),ts=require('typescript')
const script=fs.readFileSync(path.resolve(__dirname,'../../src/views/mes/pro/scheduleorder/index.vue'),'utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast=ts.createSourceFile('page.ts',script,ts.ScriptTarget.Latest,true)
const names=['getScheduleOrderList','applyRouteProcessFilter','syncScheduleOrderRoute']
const text=names.map(name=>ast.statements.find(n=>n.declarationList?.declarations.some(d=>d.name.text===name)).getText(ast)).join('\n')
function harness(){
 const calls=[],pending=[]
 const state={scheduleOrderActiveTab:{value:'workOrderAdmission'},route:{name:'MesProScheduleOrder',fullPath:'/mes/pro/schedule-order',query:{}},sourceRouteError:{value:''},scheduleOrderLoading:{value:false},scheduleOrderList:{value:[]},scheduleOrderTotal:{value:0},scheduleOrderQueryParams:{pageNo:1},MesProScheduleOrderApi:{getScheduleOrderPage:params=>{calls.push(JSON.parse(JSON.stringify(params)));return new Promise((resolve,reject)=>pending.push({resolve,reject}))}},sortScheduleOrderListForDisplay:rows=>rows,syncScheduleOrderPriorityAriaSort:()=>{}}
 const code=ts.transpileModule('let getScheduleOrderListRequestSequence=0;\n'+text+'\nreturn {syncScheduleOrderRoute,getScheduleOrderList}',{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText
 return {...state,...new Function(...Object.keys(state),code)(...Object.values(state)),calls,pending}
}
const source=id=>({currentProcessId:'4',source:'scheduler-workbench',sourceApplyLogId:'10',sourceRouteId:'1',sourceRouteVersionId:'2',sourceRouteProcessId:'3',sourceScheduleOrderIds:[id]})
const response=id=>({list:[{id}],total:1})
test('ordinary cached page -> source260 -> other source -> ordinary clears old scope',async()=>{
 const h=harness();let p=h.syncScheduleOrderRoute();h.pending.shift().resolve(response(59));await p
 for(const id of ['260','261']){h.route.query=source(id);p=h.syncScheduleOrderRoute();assert.equal(h.scheduleOrderList.value.length,0);assert.deepEqual(h.calls.at(-1).sourceScheduleOrderIds,[id]);h.pending.shift().resolve(response(id));await p;assert.equal(h.scheduleOrderList.value[0].id,id)}
 h.route.query={};p=h.syncScheduleOrderRoute();assert.equal(h.calls.at(-1).sourceApplyLogId,undefined);assert.equal(h.calls.at(-1).currentProcessId,undefined);h.pending.shift().resolve(response(59));await p
})
test('older success cannot overwrite a newer source result',async()=>{
 const h=harness();const old=h.syncScheduleOrderRoute();h.route.query=source('260');const next=h.syncScheduleOrderRoute();h.pending[1].resolve(response(260));await next;h.pending[0].resolve(response(59));await old;assert.equal(h.scheduleOrderList.value[0].id,260)
})
test('leaving cached page invalidates pending success without querying another route',async()=>{
 const h=harness();const old=h.syncScheduleOrderRoute();h.route.name='MesProSchedulerWorkbench';await h.syncScheduleOrderRoute();h.pending[0].resolve(response(59));await old;assert.equal(h.calls.length,1);assert.equal(h.scheduleOrderList.value.length,0)
})
test('partial and illegal scopes show an explicit error and cannot query unscoped data',async()=>{
 const h=harness();h.route.query={source:'scheduler-workbench',currentProcessId:'4',sourceApplyLogId:'10'};await h.syncScheduleOrderRoute();assert.match(h.sourceRouteError.value,/来源统计范围/);assert.equal(h.calls.length,0);await h.getScheduleOrderList();assert.equal(h.calls.length,0)
 h.route.query={currentProcessId:'bad'};await h.syncScheduleOrderRoute();assert.match(h.sourceRouteError.value,/有效编号/);assert.equal(h.calls.length,0)
})
test('older failure is ignored after a newer successful response',async()=>{
 const h=harness();const old=h.syncScheduleOrderRoute();h.route.query=source('260');const next=h.syncScheduleOrderRoute();h.pending[1].resolve(response(260));await next;h.pending[0].reject(new Error('old'));await old;assert.equal(h.scheduleOrderList.value[0].id,260);assert.equal(h.scheduleOrderLoading.value,false)
})
