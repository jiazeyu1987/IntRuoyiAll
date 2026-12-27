const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),ts=require('typescript'),path=require('node:path')
const source=fs.readFileSync(path.resolve(__dirname,'../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),'utf8')
const block=source.slice(source.indexOf('const refreshPqcActiveOrdersAndEnsureSelection ='),source.indexOf('const initializePqcReturnedSelection ='))
const refreshCode=ts.transpileModule(block,{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
function makeRefresh(state, orders, chosen, lastId, errors = []) {
 const bindings = {
  deviceState:state, initialHandoffEpoch:1, frontlinePagePath:'/pqc', route:{path:'/pqc',query:{}},
  hasReturnNotification:{value:false}, isPqcMode:{value:true}, hasInitialHandoffQuery:{value:false},
  pqcActiveOrderRefreshPromise:undefined, pqcAutomaticOrderSelectionAttempted:false,
  payloadLoading:{value:false}, pqcActionInProgress:{value:false}, currentLoginUserId:{value:1},
  pqcPatrolRoundCreating:{value:false}, pqcAppendDialog:{value:undefined}, selectedPqcBusinessDate:{value:''},
  selectInitialPqcTaskScope(){}, applyPqcTaskLocks(){}, isFrontlinePqcProcess:()=>false, readLastSelectedPqcActiveOrderId:()=>lastId,
  loadFrontlinePqcActiveOrders:orders, handleSelectActiveOrder:async o=>{chosen.push(o);state.selectedActiveOrder=o},
  ProFeedbackApi:{getPqcProcesses:async()=>[]}, showFrontlineError:error=>errors.push(error),
  clearUnavailablePqcActiveOrder:()=>errors.push(state.lastError || '当前订单已不可用，请重新选择订单。')
 }
 return Function(...Object.keys(bindings),refreshCode+';return refreshPqcActiveOrdersAndEnsureSelection')(...Object.values(bindings))
}
test('PQC unavailable selected order stops; later focus does not silently select another order',async()=>{
 const state={selectedActiveOrder:{activeOrderId:1}},chosen=[],errors=[]
 const run=makeRefresh(state,async()=>{state.selectedActiveOrder=undefined;return [{activeOrderId:2}]},chosen,2,errors)
 await run();await run();assert.equal(chosen.length,0);assert.equal(errors.length,1)
})
test('PQC first entry restores the remembered available order once',async()=>{
 const state={},chosen=[],order={activeOrderId:2};const run=makeRefresh(state,async()=>[{activeOrderId:1},order],chosen,2)
 await run();await run();assert.deepEqual(chosen,[order]);assert.equal(state.selectedActiveOrder,order)
})
test('PQC refresh retains an available selected order instead of selecting the first order',async()=>{
 const selected={activeOrderId:2},state={selectedActiveOrder:selected},chosen=[]
 await makeRefresh(state,async()=>[{activeOrderId:1},selected],chosen,1)();assert.equal(state.selectedActiveOrder,selected);assert.deepEqual(chosen,[])
})
const contextFile=path.resolve(__dirname,'../../src/views/mes/pro/feedback/frontlineDeviceEmployeeContext.ts')
const ast=ts.createSourceFile(contextFile,fs.readFileSync(contextFile,'utf8'),ts.ScriptTarget.Latest,true)
const contextFunction=(name,bindings={})=>{
 const statement=ast.statements.find(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>d.name.getText(ast)===name))
 const code=ts.transpileModule(statement.getText(ast).replace('export ',''),{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 return Function(...Object.keys(bindings),code+`;return ${name}`)(...Object.values(bindings))
}
for(const kind of ['process','employee'])test(`invalidated PQC order rejects late ${kind} response state changes`,async()=>{
 const state={selectedActiveOrder:{activeOrderId:1},selectedProcess:{qaProcessId:1},pqcActiveOrderSelectionRequestToken:0,processSelectionRequestToken:0,employeeSwitchRequestToken:0,employeeOptions:[{userId:9}]}
 let finish
 const pendingResponse=()=>new Promise(resolve=>{finish=resolve})
 const run=kind==='process'?contextFunction('selectFrontlinePqcProcess',{getFrontlinePqcEmployeeCandidatesWithCache:pendingResponse,resolveFrontlineErrorMessage:e=>e.message}):contextFunction('switchFrontlinePqcActualEmployee',{buildFrontlinePqcEmployeeSwitchPayload:()=>({}),ProFeedbackApi:{switchFrontlinePqcActualEmployee:pendingResponse},resolveFrontlineErrorMessage:e=>e.message})
 const pending=kind==='process'?run(state,{qaProcessId:1}):run(state,{pqcTaskId:1},9)
 contextFunction('clearFrontlinePqcSelectionIfUnavailable')(state,[{activeOrderId:2}])
 finish(kind==='process'?[{userId:9}]:{actualEmployeeId:9,template:{id:1}});await pending
 assert.equal(state.selectedActiveOrder,undefined);assert.equal(state.selectedProcess,undefined);assert.equal(state.selectedEmployee,undefined);assert.equal(state.template,undefined);assert.deepEqual(state.employeeOptions,[]);assert.equal(state.loadingEmployees,false);assert.equal(state.loadingTemplate,false);assert.match(state.lastError,/当前订单已不可用/)
})


const {reactive,toRaw}=require('vue')
const panelFunction=(name,end,bindings)=>{
 bindings={pqcPostSubmitRefreshing:{value:false},toRaw,confirmPqcPieceContextSwitch:()=>true,...bindings}
 const chunk=source.slice(source.indexOf(`const ${name} =`),source.indexOf(`const ${end} =`))
 const code=ts.transpileModule(chunk,{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 return Function(...Object.keys(bindings),code+`;return ${name}`)(...Object.values(bindings))
}
for(const action of ['clear','switch'])test(`Panel process callback stops after order ${action}`,async()=>{
 let finish;const state={selectedActiveOrder:{activeOrderId:1}},effects=[]
 const process={qaProcessId:1};const ref={value:false}
 const run=panelFunction('handleSelectProcess','handlePickerProcessClick',{deviceState:state,processSelectionRequestId:0,isPqcMode:{value:true},isFrontlinePqcProcess:()=>true,selectedPqcInspectionRuleKey:ref,closePicker:()=>{},persistCurrentPqcTaskDraft:()=>{},clearPqcExecutionSelection:()=>{},selectFrontlinePqcProcess:async(s,p)=>{s.selectedProcess=p;await new Promise(r=>finish=r)},applyProcessToContext:()=>effects.push('context'),getBrowsablePqcTaskOptions:()=>{effects.push('hydrate');return []},applyPqcTaskSnapshotToDraft:()=>effects.push('draft'),isFrontlineProductionProcess:()=>false})
 const pending=run(process,false,undefined,true);state.selectedActiveOrder=action==='clear'?undefined:{activeOrderId:2};state.selectedProcess=undefined;finish();await pending;assert.deepEqual(effects,[])
})
for(const action of ['clear','switch'])test(`Panel employee callback stops after order ${action}`,async()=>{
 let finish;const state={selectedActiveOrder:{activeOrderId:1},selectedProcess:{qaProcessId:1},employeeSwitchRequestToken:0},context={},ref={value:false}
 const start=source.indexOf('const handleSelectEmployee =');const chunk=source.slice(start,source.indexOf('watch(currentLoginUserId',start));const code=ts.transpileModule(chunk,{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 const bindings={confirmPqcPieceContextSwitch:()=>true,deviceState:state,context,isPqcMode:{value:true},isCurrentLoginEmployee:()=>true,pqcSelectedTaskReadonly:ref,activePqcTaskOption:{value:{pqcTaskId:1}},switchFrontlinePqcActualEmployee:async()=>{state.employeeSwitchRequestToken++;return new Promise(r=>finish=r)},showFrontlineError:()=>{throw Error('stale error')}}
 const run=Function(...Object.keys(bindings),code+';return handleSelectEmployee')(...Object.values(bindings))
 const pending=run({userId:9});state.selectedActiveOrder=action==='clear'?undefined:{activeOrderId:2};state.selectedProcess=undefined;state.employeeSwitchRequestToken++;finish({actualEmployeeId:9,template:{templateNo:'old'}});await pending
 assert.deepEqual(context,{});assert.equal(state.selectedEmployee,undefined)
})

for(const scenario of ['validation failure','stale failure','success'])test(`Panel employee selection ${scenario}`,async()=>{
 const state={selectedActiveOrder:{activeOrderId:1},selectedProcess:{qaProcessId:1},employeeSwitchRequestToken:0},context={},errors=[],employeeTemplateCode={},payloadPreview={value:'old'}
 let rejectPending
 const bindings={confirmPqcPieceContextSwitch:()=>true,deviceState:state,context,isPqcMode:{value:true},isCurrentLoginEmployee:()=>true,pqcSelectedTaskReadonly:{value:false},activePqcTaskOption:{value:{pqcTaskId:1}},employeeTemplateCode,payloadPreview,closePicker:()=>{},resolveTemplateCode:()=> 'formal-template',showFrontlineError:e=>errors.push(e.message),switchFrontlinePqcActualEmployee:async()=>{
 if(scenario==='validation failure')throw Error('missing task')
 state.employeeSwitchRequestToken++
 if(scenario==='stale failure')return new Promise((resolve,reject)=>rejectPending=reject)
 return {actualEmployeeId:9,template:{templateNo:'formal'}}
 }}
 const start=source.indexOf('const handleSelectEmployee ='),code=ts.transpileModule(source.slice(start,source.indexOf('watch(currentLoginUserId',start)),{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 const run=Function(...Object.keys(bindings),code+';return handleSelectEmployee')(...Object.values(bindings))
 const pending=run({userId:9})
 if(scenario==='stale failure'){state.employeeSwitchRequestToken++;errors.push('current error');rejectPending(Error('old error'))}
 await pending
 if(scenario==='validation failure')assert.deepEqual(errors,['missing task'])
 if(scenario==='stale failure')assert.deepEqual(errors,['current error'])
 if(scenario==='success'){assert.equal(context.actualEmployeeId,9);assert.equal(state.selectedEmployee.userId,9);assert.equal(employeeTemplateCode.value,'formal-template');assert.equal(payloadPreview.value,undefined);assert.deepEqual(errors,[])}
})

for(const stale of [false,true])test(`Panel process ${stale?'stale':'current'} failure ${stale?'stops':'throws'}`,async()=>{
 let rejectPending;const state={selectedActiveOrder:{activeOrderId:1}},process={qaProcessId:1}
 const run=panelFunction('handleSelectProcess','handlePickerProcessClick',{deviceState:state,processSelectionRequestId:0,isPqcMode:{value:true},isFrontlinePqcProcess:()=>true,selectedPqcInspectionRuleKey:{value:false},closePicker:()=>{},persistCurrentPqcTaskDraft:()=>{},clearPqcExecutionSelection:()=>{},selectFrontlinePqcProcess:async()=>new Promise((resolve,reject)=>rejectPending=reject)})
 const pending=run(process,false,undefined,true);if(stale)state.selectedActiveOrder=undefined;rejectPending(Error('process failed'))
 if(stale)await pending;else await assert.rejects(pending,/process failed/)
})

for(const proxyInput of [false,true])test(`Panel initial process accepts ${proxyInput?'proxy':'raw API'} process with Vue reactive state`,async()=>{
 const process={qaProcessId:1},state=reactive({selectedActiveOrder:{activeOrderId:1}}),effects=[]
 const run=panelFunction('handleSelectProcess','handlePickerProcessClick',{deviceState:state,processSelectionRequestId:0,isPqcMode:{value:true},isFrontlinePqcProcess:()=>true,isFrontlineProductionProcess:()=>false,selectedPqcInspectionRuleKey:{value:false},closePicker:()=>{},persistCurrentPqcTaskDraft:()=>{},clearPqcExecutionSelection:()=>{},selectFrontlinePqcProcess:async(s,p)=>{s.selectedProcess=p},applyProcessToContext:()=>effects.push('context'),getBrowsablePqcTaskOptions:()=>[{returnedSubmission:{}}],hydrateReturnedPqcTask:()=>effects.push('hydrate'),applyPqcTaskSnapshotToDraft:()=>effects.push('draft'),employeeTemplateCode:{},payloadPreview:{},pqcSubmitResultUncertain:{},findInitialEmployee:()=>({userId:9}),handleSelectEmployee:async()=>effects.push('employee')})
 await run(proxyInput?reactive(process):process,false,undefined,true);assert.deepEqual(effects,['context','hydrate','draft','employee'])
})

for(const name of ['handleSelectProcess','handleSelectEmployee'])test(`${name} cancelled piece switch preserves selection and performs no request`,async()=>{
 const original={qaProcessId:1},state={selectedProcess:original,selectedEmployee:{userId:2}}
 const ast=ts.createSourceFile('panel.ts',source,ts.ScriptTarget.Latest,true)
 const statement=ast.statements.find(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.some(d=>d.name.getText(ast)===name))
 const code=ts.transpileModule(statement.getText(ast),{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 const run=Function('isPqcMode','confirmPqcPieceContextSwitch','deviceState',code+`;return ${name}`)({value:true},()=>false,state)
 await run({qaProcessId:3,userId:4})
 assert.equal(state.selectedProcess,original);assert.equal(state.selectedEmployee.userId,2)
})
