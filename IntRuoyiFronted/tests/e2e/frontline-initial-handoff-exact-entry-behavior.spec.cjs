const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),ts=require('typescript'),vue=require('vue')
const {test}=require('node:test'),{parse,compileTemplate}=require('vue/compiler-sfc')
const root=path.resolve(__dirname,'../..'),filename=path.join(root,'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const descriptor=parse(fs.readFileSync(filename,'utf8')).descriptor
const ast=ts.createSourceFile('frontline.ts',descriptor.scriptSetup.content,ts.ScriptTarget.Latest,true)
const wanted=new Set(['initialHandoffTask','initialHandoffPqcRound','initialHandoffLoading','initialHandoffInvalid','initialHandoffEpoch','initialHandoffPageMounted','hasInitialHandoffQuery','isInitialHandoffBlocked','hasPqcTaskOptionSnapshot','initializeInitialHandoffSelection','clearFrontlineEntryState','initializePqcReturnedSelection','deactivatedPqcRouteFullPath',
 'pqcPostSubmitSyncVersion','pqcPostSubmitSyncError','pqcSuccessfulReturnCleanup',
 'selectedPqcBusinessDate','selectedPqcDailyProcessIds','pqcAutomaticOrderSelectionAttempted'])
const body=ast.statements.filter(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>wanted.has(d.name.getText(ast)))).map(s=>s.getText(ast)).join('\n')
assert.equal(ast.statements.filter(s=>ts.isVariableStatement(s)).flatMap(s=>[...s.declarationList.declarations]).filter(d=>wanted.has(d.name.getText(ast))).length,wanted.size)
const navigationCode=ts.transpileModule(fs.readFileSync(path.join(root,'src/utils/activeOrderHandoffNavigation.ts'),'utf8'),{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.CommonJS}}).outputText
const exportsNav={},moduleNav={exports:exportsNav};Function('exports','module','require','window',navigationCode)(exportsNav,moduleNav,()=>({}),{location:{origin:'http://localhost:8081'}})
const availabilityExports={};Function('exports',ts.transpileModule(fs.readFileSync(path.join(root,'src/views/mes/pro/feedback/frontlinePqcTaskAvailability.ts'),'utf8'),{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.CommonJS}}).outputText)(availabilityExports)
const pqcOption=(id,rule)=>({pqcTaskId:id,inspectionRuleKey:rule,taskStatus:'PENDING',regulationVersionId:17,qaProcessId:31,inspectionType:rule==='FIRST'?'FIRST':'PATROL',businessDate:'2026-11-06',shiftCode:'DAY',roundNo:1,plannedInspectionQuantity:5,inspectionItems:[{id:1}]})
const taskId='1900000000000000001',otherTaskId='1900000000000000002'
function task(mode='production',active='413',id=taskId){const pqc=mode==='pqc',type=pqc?'PQC_HANDOFF':'PRODUCTION_HANDOFF',source=pqc?'55':active,key=pqc?'pqcTaskId':'cycleId';return{id,activeOrderId:active,workOrderId:'274',routeProcessId:pqc?'91':undefined,taskType:type,sourceType:pqc?'PQC_INSPECTION_TASK':'ACTIVE_ORDER',sourceId:source,roundId:source,status:'TODO',actionUrl:(pqc?'/mes/pro/feedback/edhr-batch-pqc-fill':'/mes/pro/feedback/edhr-batch-production-fill')+'?activeOrderId='+active+'&'+key+'='+source+'&handoffTaskId='+id+'&roundId='+source+'&handoffType='+type}}
const query=t=>Object.fromEntries(new URL(t.actionUrl,'http://localhost:8081').searchParams)
const order=active=>({activeOrderId:Number(active),workOrderId:274,routeId:98})
function harness(mode='production',initial=task(mode),selectionPorts=()=>({})){
 const route=vue.reactive({path:'/fill',query:query(initial)}),state=vue.reactive({}),selectedId=vue.ref(),calls=[],errors=[];let context={task:initial,current:true,processable:true};let orders=[order('414'),order('413')]
 let processes=mode==='pqc'?[{activeOrderId:413,qaProcessId:31,pqcTaskOptions:[pqcOption(54,'FIRST'),pqcOption(55,'PATROL_AM')]}]:[{activeOrderId:413,routeProcessId:91,processId:15}]
 let routeWatch;const values={ProFeedbackApi:{getPqcProcesses:async()=>[]},invalidateFrontlinePqcProcessCacheForActiveOrder:()=>{},selectedPqcPatrolRound:vue.ref(),handleSelectActiveOrder:async()=>{},frontlinePagePath:'/fill',hasReturnNotification:vue.ref(false),watch:(_,callback)=>{routeWatch=callback},hydrateContextFromRoute:()=>calls.push(['hydrate']),initializeProductionSelection:async()=>calls.push(['ordinary']),refreshPqcActiveOrdersAndEnsureSelection:async()=>calls.push(['ordinaryPqc']),clearFrontlineError:()=>{errors.length=0},context:{},closePicker:()=>{},cancelProductionFormalSubmitConfirmation:()=>{},productionSignaturePassword:vue.ref(''),pqcSignaturePassword:vue.ref(''),pqcSignatureDialogVisible:vue.ref(false),productionSubmitSuccessOpen:vue.ref(false),resetProductionSubmissionDraft:()=>{},isExecutableFrontlinePqcTaskOption:availabilityExports.isExecutableFrontlinePqcTaskOption,ref:vue.ref,computed:vue.computed,route,deviceState:state,isPqcMode:vue.ref(mode==='pqc'),activePqcTaskOptionId:selectedId,payloadPreview:vue.ref(),employeeTemplateCode:vue.ref(),selectedPqcInspectionRuleKey:vue.ref(),currentLoginUserId:vue.ref(344),
 handoffNavigationContext:async id=>{calls.push(['context',id]);return typeof context==='function'?context(id):context},resolveActiveOrderHandoffTarget:exportsNav.resolveActiveOrderHandoffTarget,
 loadFrontlinePqcActiveOrders:async()=>{calls.push(['orders']);return orders},loadFrontlineProductionActiveOrders:async()=>{calls.push(['orders']);return orders},applyActiveOrderToContext:()=>{},
 selectFrontlineProductionActiveOrder:async(_,o)=>{calls.push(['order',o.activeOrderId]);state.selectedActiveOrder=o;return processes},selectFrontlinePqcActiveOrder:async(_,o)=>{calls.push(['order',o.activeOrderId]);state.selectedActiveOrder=o;return processes},
 handleSelectProcess:async p=>{calls.push(['process',p.routeProcessId]);state.selectedProcess=p;state.selectedEmployee={userId:342}},
 clearPqcExecutionSelection:()=>{selectedId.value=undefined},getPqcTaskOptions:p=>p.pqcTaskOptions,selectFrontlinePqcProcess:async(_,p)=>{calls.push(['qaProcess',p.qaProcessId]);state.selectedProcess=p},applyProcessToContext:()=>{},applyPqcTaskOptionToDraft:o=>{calls.push(['pqcTask',o.pqcTaskId]);selectedId.value=o.pqcTaskId},findCurrentLoginEmployee:()=>({userId:344}),handleSelectEmployee:async e=>{state.selectedEmployee=e},showFrontlineError:e=>errors.push(e.message||e)}
 values.setPqcDailyProcessSelectionFromTasks=(date,rows)=>calls.push(['daily',date,rows.length])
 Object.assign(values,selectionPorts({state,selectedId,calls}) || {})
 const routeWatcher=ast.statements.find(s=>ts.isExpressionStatement(s)&&s.expression.expression?.getText(ast)==='watch'&&s.getText(ast).startsWith('watch(() => [route.path, JSON.stringify(route.query)]')).getText(ast);
 const code=ts.transpileModule('let pqcActiveOrderRefreshPromise,activeOrderSelectionRequestId=0,processSelectionRequestId=0,productionEmployeeSelectionRequestId=0;'+body+';initialHandoffPageMounted=true;'+routeWatcher,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.None}}).outputText
 const page=Function(...Object.keys(values),code+';return {initialHandoffTask,initialHandoffLoading,initialHandoffInvalid,hasInitialHandoffQuery,isInitialHandoffBlocked,initializeInitialHandoffSelection};')(...Object.values(values))
 return{watchRoute:()=>routeWatch(),page,route,state,selectedId,calls,errors,setContext:v=>context=v,setOrders:v=>orders=v,setProcesses:v=>processes=v}
}
test('真实父 SFC 可编译且保留独立本人 RETURN watcher，初始交接优先于泛用自动工单',()=>{
 assert.deepEqual(compileTemplate({source:descriptor.template.content,filename,id:'initial-handoff'}).errors,[])
 const mount=ast.statements.find(s=>ts.isExpressionStatement(s)&&s.expression.expression?.getText(ast)==='onMounted').getText(ast)
 assert.ok(mount.indexOf('if (hasInitialHandoffQuery.value)')<mount.indexOf('refreshPqcActiveOrdersAndEnsureSelection()'));assert.match(descriptor.scriptSetup.content,/returnTaskId !== undefined[\s\S]*\.openTask\(route.query\)/)
 assert.match(descriptor.scriptSetup.content,/isPqcSubmitBlocked = computed\([\s\S]*?isInitialHandoffBlocked.value/)
})
test('生产整单交接只定位冻结原周期正式路线，不采用列表第一条其他周期',async()=>{const h=harness();await h.page.initializeInitialHandoffSelection();assert.equal(h.state.selectedActiveOrder.activeOrderId,413);assert.deepEqual(h.calls.filter(c=>c[0]==='order'),[['order',413]]);assert.equal(h.state.selectedProcess.routeProcessId,91);assert.equal(h.page.isInitialHandoffBlocked.value,false)})
test('PQC交接定位准确source任务和规程工序，不采用同工序首个不同任务',async()=>{const h=harness('pqc');await h.page.initializeInitialHandoffSelection();assert.equal(h.selectedId.value,55);assert.deepEqual(h.calls.filter(c=>c[0]==='pqcTask'),[['pqcTask',55]]);assert.equal(h.state.selectedProcess.qaProcessId,31);assert.equal(h.page.isInitialHandoffBlocked.value,false)})
test('PQC接手允许同轮全部适用QA工序，阻断跨轮和跨检验阶段',async()=>{
 const h=harness('pqc');await h.page.initializeInitialHandoffSelection()
 const next=pqcOption(56,'PATROL_AM');next.qaProcessId=32
 h.state.selectedProcess={activeOrderId:413,qaProcessId:32,pqcTaskOptions:[next]};h.selectedId.value=56
 assert.equal(h.page.isInitialHandoffBlocked.value,false)
 next.roundNo=2;h.state.selectedProcess.pqcTaskOptions=[{...next}];assert.equal(h.page.isInitialHandoffBlocked.value,true)
 next.roundNo=1;next.inspectionType='FIRST';h.state.selectedProcess.pqcTaskOptions=[{...next}];assert.equal(h.page.isInitialHandoffBlocked.value,true)
})
test('过期周期、DONE或错误类型链接清空旧选择且不读泛用订单',async()=>{for(const context of [{task:task(),current:false,processable:false},{task:{...task(),status:'DONE'},current:true,processable:false},{task:task('pqc'),current:true,processable:true}]){const h=harness();h.state.selectedActiveOrder=order('414');h.setContext(context);await h.page.initializeInitialHandoffSelection();assert.equal(h.state.selectedActiveOrder,undefined);assert.equal(h.page.isInitialHandoffBlocked.value,true);assert.equal(h.calls.filter(c=>c[0]==='orders').length,0);assert.match(h.errors[0],/已失效|不一致/)}})
test('改task/cycle/source额外参数或伪readOnly均不可选择任务',async()=>{for(const mutation of [{activeOrderId:'414'},{cycleId:'414'},{handoffTaskId:otherTaskId},{handoffReadOnly:'1'},{processId:'15'}]){const h=harness();Object.assign(h.route.query,mutation);await h.page.initializeInitialHandoffSelection();assert.equal(h.state.selectedActiveOrder,undefined);assert.equal(h.page.isInitialHandoffBlocked.value,true)}})
test('原周期不存在或原PQC任务缺失必须明确失败而不默认其他任务',async()=>{const h=harness();h.setOrders([order('414')]);await h.page.initializeInitialHandoffSelection();assert.equal(h.state.selectedActiveOrder,undefined);assert.match(h.errors[0],/本人正式/);const p=harness('pqc');p.setProcesses([{activeOrderId:413,qaProcessId:31,pqcTaskOptions:[pqcOption(54,'FIRST')]}]);await p.page.initializeInitialHandoffSelection();assert.equal(p.selectedId.value,undefined);assert.equal(p.state.selectedActiveOrder,undefined);assert.match(p.errors[0],/PQC任务/);assert.equal(p.page.isInitialHandoffBlocked.value,true)})
test('任务读取异常显式失败，旧选中工单不能继续提交',async()=>{const h=harness();h.setContext(()=>{throw Error('formal navigation failed')});h.state.selectedActiveOrder=order('414');await h.page.initializeInitialHandoffSelection();assert.deepEqual(h.errors,['formal navigation failed']);assert.equal(h.page.isInitialHandoffBlocked.value,true);assert.equal(h.state.selectedActiveOrder,undefined)})
test('异步A交接迟到不能覆盖已定位B原周期',async()=>{const h=harness();let resolve;const a=new Promise(ok=>resolve=ok),b=task('production','414',otherTaskId);h.setContext(id=>id===taskId?a:{task:b,current:true,processable:true});const first=h.page.initializeInitialHandoffSelection();h.route.query=query(b);h.setProcesses([{activeOrderId:414,routeProcessId:92,processId:16}]);const second=h.page.initializeInitialHandoffSelection();await second;resolve({task:task(),current:true,processable:true});await first;assert.equal(h.state.selectedActiveOrder.activeOrderId,414);assert.equal(h.page.initialHandoffTask.value.id,otherTaskId);assert.equal(h.page.isInitialHandoffBlocked.value,false)})
test('已定位后切错工单或PQC任务阻止提交',async()=>{const p=harness('pqc');await p.page.initializeInitialHandoffSelection();p.selectedId.value=54;assert.equal(p.page.isInitialHandoffBlocked.value,true);p.selectedId.value=55;p.state.selectedActiveOrder=order('414');assert.equal(p.page.isInitialHandoffBlocked.value,true)})
test('失效交接在真实签名打开与确认方法入口阻止业务动作',async()=>{
 const statements=ast.statements.filter(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>['handleValidate','handleConfirmPqcSubmit'].includes(d.name.getText(ast)))).map(s=>s.getText(ast)).join('\n')
 const errors=[],code=ts.transpileModule(statements,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.None}}).outputText
 const handlers=Function('payloadLoading','hasReturnNotification','isInitialHandoffBlocked','showFrontlineError',code+';return {handleValidate,handleConfirmPqcSubmit};')({value:false},{value:false},{value:true},e=>errors.push(e))
 await handlers.handleValidate();await handlers.handleConfirmPqcSubmit();assert.equal(errors.length,2);assert.ok(errors.every(e=>e.includes('交接任务已失效')))
})

async function assertSubmissionBlocked(h){
 const statements=ast.statements.filter(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>['handleValidate','handleConfirmPqcSubmit'].includes(d.name.getText(ast)))).map(s=>s.getText(ast)).join('\n')
 const errors=[],code=ts.transpileModule(statements,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.None}}).outputText
 const handlers=Function('payloadLoading','hasReturnNotification','isInitialHandoffBlocked','showFrontlineError',code+';return {handleValidate,handleConfirmPqcSubmit};')({value:false},{value:false},h.page.isInitialHandoffBlocked,e=>errors.push(e))
 await handlers.handleValidate();await handlers.handleConfirmPqcSubmit()
 assert.equal(errors.length,2);assert.ok(errors.every(e=>e.includes('交接任务已失效')))
 // No other dependencies are injected: reaching any signature/submit work would throw.
}
for(const mode of ['production','pqc'])for(const defect of ['missing-order','wrong-order','missing-process','missing-employee'])test(`${mode}末尾真实选择缺失或错配 ${defect} 明确阻断签名和提交`,async()=>{
 const h=harness(mode,task(mode),({state})=>{
  const selectOrder=async(_,o)=>{state.selectedActiveOrder=defect==='missing-order'?undefined:defect==='wrong-order'?order('414'):o;return mode==='pqc'?[{activeOrderId:413,qaProcessId:31,pqcTaskOptions:[pqcOption(55,'PATROL_AM')]}]:[{activeOrderId:413,routeProcessId:91,processId:15}]}
  return{selectFrontlineProductionActiveOrder:selectOrder,selectFrontlinePqcActiveOrder:selectOrder,
   handleSelectProcess:async p=>{state.selectedProcess=defect==='missing-process'?undefined:p;state.selectedEmployee=defect==='missing-employee'?undefined:{userId:342}},
   selectFrontlinePqcProcess:async(_,p)=>{state.selectedProcess=defect==='missing-process'?undefined:p},handleSelectEmployee:async e=>{state.selectedEmployee=defect==='missing-employee'?undefined:e}}
 })
 await h.page.initializeInitialHandoffSelection();assert.deepEqual(h.errors,['原交接定位未完成，禁止提交。']);assert.equal(h.state.selectedActiveOrder,undefined);assert.equal(h.state.selectedProcess,undefined);assert.equal(h.state.selectedEmployee,undefined);assert.equal(h.page.initialHandoffLoading.value,false)
 await assertSubmissionBlocked(h)
})
test('生产正式路线校验清空选中订单后，末尾不得采用请求初始订单',async()=>{
 const statement=ast.statements.find(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>d.name.getText(ast)==='handleSelectProcess')).getText(ast)
 const h=harness('production',task(),({state})=>{
  const values={toRaw:vue.toRaw,isPqcMode:{value:false},deviceState:state,isFrontlinePqcProcess:()=>false,isFrontlineProductionProcess:()=>true,selectedPqcInspectionRuleKey:{value:undefined},closePicker:()=>{},
   selectFrontlineProcess:async(_,p)=>{state.selectedProcess=p},applyProcessToContext:()=>{},context:{workOrderId:274},employeeTemplateCode:{value:undefined},payloadPreview:{value:undefined},pqcSubmitResultUncertain:{value:false},findInitialEmployee:()=>({userId:342}),handleSelectEmployee:async e=>{state.selectedEmployee=e}}
  const code=ts.transpileModule(statement,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.None}}).outputText
  const handleSelectProcess=Function(...Object.keys(values),'let processSelectionRequestId=0;'+code+';return handleSelectProcess;')(...Object.values(values))
  return{handleSelectProcess}
 })
 h.setProcesses([{activeOrderId:413,routeId:99,routeProcessId:91,processId:15}])
 await h.page.initializeInitialHandoffSelection();assert.deepEqual(h.errors,['原交接定位未完成，禁止提交。']);await assertSubmissionBlocked(h)
})
test('PQC员工切换失败和source选项错配保持明确阻断',async()=>{
 for(const fail of ['employee','source']){
  const h=harness('pqc',task('pqc'),({state,selectedId})=>({handleSelectEmployee:async e=>{if(fail==='employee')throw Error('formal employee switch failed');state.selectedEmployee=e;selectedId.value=54}}))
  await h.page.initializeInitialHandoffSelection();assert.deepEqual(h.errors,[fail==='employee'?'formal employee switch failed':'原交接定位未完成，禁止提交。']);await assertSubmissionBlocked(h)
 }
})
for(const mode of ['production','pqc'])test(`${mode}最后选择await迟到后保留B的epoch和loading`,async()=>{
 let resolveA,enteredA;const entered=new Promise(ok=>enteredA=ok),pending=new Promise(ok=>resolveA=ok)
 const h=harness(mode,task(mode),({state})=>{
  const finalSelection=async value=>{if(state.selectedActiveOrder.activeOrderId===413){enteredA();await pending;return}state.selectedEmployee=mode==='pqc'?value:{userId:342};if(mode==='production')state.selectedProcess=value}
  return mode==='pqc'?{handleSelectEmployee:finalSelection}:{handleSelectProcess:finalSelection}
 })
 const first=h.page.initializeInitialHandoffSelection();await entered
 const b=task(mode,'414',otherTaskId);h.route.query=query(b);h.setOrders([order('414')]);h.setContext({task:b,current:true,processable:true});h.setProcesses(mode==='pqc'?[{activeOrderId:414,qaProcessId:32,pqcTaskOptions:[pqcOption(55,'PATROL_AM')]}]:[{activeOrderId:414,routeProcessId:92,processId:16}])
 await h.page.initializeInitialHandoffSelection();resolveA();await first
 assert.equal(h.page.initialHandoffTask.value.id,otherTaskId);assert.equal(h.state.selectedActiveOrder.activeOrderId,414);assert.equal(h.page.isInitialHandoffBlocked.value,false);assert.equal(h.page.initialHandoffLoading.value,false);assert.deepEqual(h.errors,[])
})


test('真实清理入口使旧失败红条在新交接成功后释放，loading归零',async()=>{const h=harness();h.setContext(()=>{throw Error('旧入口失败')});await h.page.initializeInitialHandoffSelection();assert.equal(h.errors.length,1);assert.equal(h.page.initialHandoffLoading.value,false);h.setContext({task:task(),current:true,processable:true});await h.page.initializeInitialHandoffSelection();assert.deepEqual(h.errors,[]);assert.equal(h.page.initialHandoffInvalid.value,false);assert.equal(h.page.initialHandoffLoading.value,false)})

test('真实route watcher离页不初始化QA任务，交接回普通入口重建上下文',async()=>{const h=harness();await h.page.initializeInitialHandoffSelection();h.route.path='/qa';h.route.query={handoffTaskId:otherTaskId};const count=h.calls.length;await h.watchRoute();assert.equal(h.calls.length,count);assert.equal(h.state.selectedActiveOrder.activeOrderId,413);h.route.path='/fill';h.route.query={};await h.watchRoute();assert.equal(h.state.selectedActiveOrder,undefined);assert.deepEqual(h.calls.slice(count),[['hydrate'],['ordinary']]);assert.match(descriptor.scriptSetup.content,/watch\(leaderReturnScope, \(\) => resetLeaderReturns\(\)\)/);assert.equal(h.page.initialHandoffInvalid.value,false)})

test('真实returned route watcher旧请求失败不写新红条，当前失败仍可见',async()=>{
 let rejectOld
 const h=harness('pqc',task('pqc'),()=>({loadFrontlinePqcActiveOrders:()=>new Promise((resolve,reject)=>{rejectOld=reject})}))
 h.route.query={returnTaskId:'returned',activeOrderId:'413'}
 h.state.processSelectionRequestToken=7;h.state.employeeSwitchRequestToken=9;h.state.selectedEmployee={userId:99};h.state.runtimeConfig={old:true};h.state.loadingEmployees=true
 const old=h.watchRoute()
 assert.equal(h.state.processSelectionRequestToken,8);assert.equal(h.state.employeeSwitchRequestToken,10);assert.equal(h.state.selectedEmployee,undefined);assert.equal(h.state.runtimeConfig,undefined);assert.equal(h.state.loadingEmployees,false)
 h.route.query={};await h.watchRoute()
 rejectOld(Error('旧入口读取失败'));await old
 assert.deepEqual(h.errors,[])
 h.route.query={returnTaskId:'returned',activeOrderId:'413'}
 const current=h.watchRoute()
 rejectOld(Error('当前入口读取失败'));await current
 assert.deepEqual(h.errors,['当前入口读取失败'])
})
