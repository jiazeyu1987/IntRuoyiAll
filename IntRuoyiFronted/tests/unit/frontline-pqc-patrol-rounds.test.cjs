const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const ts=require('typescript')
const {ref,reactive,computed}=require('vue')
const source=fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue','utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast=ts.createSourceFile('panel.ts',source,ts.ScriptTarget.Latest,true)
function extract(names,deps){
  deps={isPqcMode:ref(true),confirmPqcPieceContextSwitch:()=>true,...deps}
  const statements=ast.statements.filter(s=>ts.isVariableStatement(s)&&s.declarationList.declarations.every(d=>names.includes(d.name.getText(ast))))
  assert.equal(statements.length,names.length)
  const code=ts.transpileModule(statements.map(s=>s.getText(ast)).join('\n')+`\nreturn {${names.join(',')}}`,{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText
  return new Function(...Object.keys(deps),code)(...Object.values(deps))
}
const today='2026-11-04'
const makeTask=(n,businessDate=today)=>({pqcTaskId:100+n,inspectionType:'PATROL',inspectionRuleKey:'PATROL',roundNo:n,
  regulationVersionId:20,qaProcessId:30,businessDate,shiftCode:'PATROL',taskStatus:'PENDING',
  plannedInspectionQuantity:5,inspectionItems:[{itemCode:'A'}]})

test('the fill page cannot add or select another patrol round',()=>{
  assert.doesNotMatch(source,/createFrontlinePqcPatrolRound|selectPqcPatrolRound|pqcAvailablePatrolRounds/)
})
function harness(){
  const tasks=[1,2,3,12].map(roundNo=>makeTask(roundNo))
  const process={activeOrderId:10,qaProcessId:30,regulationVersionId:20,pqcTaskOptions:tasks}
  const dependencies={ref,reactive,computed,deviceState:reactive({selectedProcess:process,selectedEmployee:{userId:1},template:{}}),
    selectedPqcDailyProcesses:ref([process]),selectedPqcDailyProcessIds:ref(new Set([30])),selectedPqcBusinessDate:ref(today),selectedPqcPatrolRound:ref(1),selectedPqcInspectionRuleKey:ref('PATROL'),activePqcTaskOptionId:ref(101),
    pqcExpandedNumericItemKey:ref(),selectedPqcInspectionKey:ref('A'),activePqcTabKey:ref('A'),isPqcProcessNavigationBlocked:ref(false),
    pqcDraft:reactive({inspectionQuantity:9,scrapQuantity:1}),pqcTaskDrafts:reactive({}),
    pqcSignatureDialogVisible:ref(false),pqcSignaturePassword:ref(''),pqcSubmitResultUncertain:ref(false),
    context:{actualEmployeeId:1},employeeTemplateCode:ref('PQC'),payloadPreview:ref({}),
    allSwitchablePqcProcessOptions:ref([process]),PQC_INSPECTION_RULE_LABELS:{PATROL:'巡检'},
    isFrontlinePqcProcess:p=>Boolean(p?.qaProcessId),hasPqcTaskOptionSnapshot:t=>t.taskStatus==='PENDING',
    resolveFrontlinePqcTaskInvalidFields:()=>[],
    pqcTaskOptionIncludesItem:(t,key)=>!key||t.inspectionItems.some(i=>i.itemCode===key),
    resolveSelectedPqcInspectionItemKey:()=> 'A',normalizePqcTaskOptionItemKey:()=> 'A',
    applyPqcItemEquipmentDefaults:()=>{},mapPqcInspectionItem:i=>i,
    showFrontlineError:e=>{throw new Error(String(e))},clearPqcTaskOptionDraft:()=>{throw new Error('unexpected clear')},
    findFirstPqcProcessForInspectionRule:()=>{throw new Error('round exists on current process')},
    handleSelectProcess:()=>{throw new Error('same process must retain round drafts')},
    switchPqcCurrentLoginEmployeeForActiveTask:async()=>{dependencies.deviceState.selectedEmployee={userId:1}}
  }
  const functions=extract(['getPqcProcessForTaskOption','getPqcTaskOptions','getBrowsablePqcTaskOptions','getPqcTaskOptionsForInspectionItem','getPqcTaskOptionsByRule',
    'getPqcTaskOptionForRule','getSelectedPqcTaskOption','getPqcTaskDraftKey','createPqcTaskDraftState',
    'getPqcTaskDraft','persistCurrentPqcTaskDraft','hydrateReturnedPqcTask','applyPqcTaskOptionToDraft','applyPqcTaskOptionToSelectedProcess',
    'selectPqcInspectionRule','getPqcItemSelectionKey'],dependencies)
  return {...dependencies,...functions,tasks,process}
}
test('selecting arbitrary patrol rounds binds the exact task and preserves separate quantity drafts',async()=>{
  const h=harness()
  assert.deepEqual(h.getPqcTaskOptionsByRule(h.process,'PATROL').map(t=>t.roundNo),[1])
  await h.selectPqcInspectionRule('PATROL', 3)
  assert.equal(h.activePqcTaskOptionId.value,103)
  assert.equal(h.pqcDraft.inspectionQuantity,5)
  assert.equal(h.getSelectedPqcTaskOption(h.process).roundNo,3)
  h.pqcDraft.inspectionQuantity=13
  h.pqcDraft.scrapQuantity=2
  await h.selectPqcInspectionRule('PATROL', 12)
  assert.equal(h.activePqcTaskOptionId.value,112)
  assert.equal(h.pqcDraft.inspectionQuantity,5)
  await h.selectPqcInspectionRule('PATROL', 1)
  assert.equal(h.activePqcTaskOptionId.value,101)
  assert.equal(h.pqcDraft.inspectionQuantity,9)
  assert.equal(h.pqcDraft.scrapQuantity,1)
  await h.selectPqcInspectionRule('PATROL', 3)
  assert.equal(h.pqcDraft.inspectionQuantity,13)
  assert.equal(h.pqcDraft.scrapQuantity,2)
  assert.notEqual(h.getPqcTaskDraftKey(h.tasks[0]),h.getPqcTaskDraftKey(h.tasks[2]))
  assert.notEqual(h.getPqcItemSelectionKey(h.tasks[0],'A'),h.getPqcItemSelectionKey(h.tasks[2],'A'))
})
test('an old task ID cannot select another patrol round; completed rounds are browsable but not executable',()=>{
  const h=harness()
  h.selectedPqcPatrolRound.value=12
  assert.equal(h.getSelectedPqcTaskOption(h.process).pqcTaskId,112)
  h.tasks[3].taskStatus='SUBMITTED'
  assert.equal(h.getSelectedPqcTaskOption(h.process).pqcTaskId,112)
  assert.deepEqual(h.getPqcTaskOptionsByRule(h.process,'PATROL').map(task=>task.pqcTaskId),[112])
  assert.ok(!h.getPqcTaskOptions(h.process).some(task=>task.pqcTaskId===112))
})
const operationHarness=()=>{
  const h=harness();h.deviceState.selectedActiveOrder={activeOrderId:10};
  h.pqcDraft.inspectionQuantity=9;h.pqcDraft.scrapQuantity=1;h.persistCurrentPqcTaskDraft();
  const pieces={'101:A':['合格','不合格']},selections={};
  const selected=h.getPqcItemSelectionKey(h.tasks[0],'A');selections[selected]={equipmentId:77};
  const deps={...h,pqcPatrolRoundCreating:ref(false),pqcRoundOperation:reactive({mode:'DRAFT',targetTaskId:103,businessDate:today,error:''}),
    pqcRoundOperationSource:ref({task:h.tasks[0]}),pqcRoundOperationTargets:ref([{task:h.tasks[2]}]),
    activePqcTaskOption:computed(()=>h.tasks.find(t=>t.pqcTaskId===h.activePqcTaskOptionId.value)),
    pqcTouchedTaskIds:new Set([101]),pqcPieceValues:pieces,pqcItemSelections:selections,
    pqcNumericDraftValues:{},pqcNumericEntryConfirmed:{},pqcChoiceEditingStateKeys:{},
    getPqcPieceStateKeyForTask:(code,task)=>`${task.pqcTaskId}:${code}`,
    clearPqcLocalTaskData:ids=>{for(const id of ids){
      const task=h.tasks.find(t=>t.pqcTaskId===id);delete h.pqcTaskDrafts[h.getPqcTaskDraftKey(task)];
      delete pieces[`${id}:A`];delete selections[h.getPqcItemSelectionKey(task,'A')];deps.pqcTouchedTaskIds.delete(id)
    }},
    pqcRoundOperationTasks:ref(h.tasks.map(task=>({task}))),
    ProFeedbackApi:{cancelFrontlinePqcPatrolRound:async()=>{},correctFrontlinePqcPatrolRound:async()=>{}},
    refreshPqcRoundProcesses:async()=>{},
    pqcRoundVisible:ref(true),pqcRoundCredential:ref(''),
    pqcRoundFields:{capture(){throw Error('未挂载本次签名')}},
    message:{success(){}},resolveErrorMessage:e=>e.message
  };
  const functions=extract(['executePqcRoundOperation'],deps);
  return {...deps,...functions};
}
test('moving a process draft transfers quantity, piece values and equipment, clearing source draft',async()=>{
  const h=operationHarness();await h.executePqcRoundOperation();
  assert.equal(h.pqcRoundOperation.error,'');assert.equal(h.activePqcTaskOptionId.value,103);
  assert.equal(h.pqcDraft.inspectionQuantity,9);assert.equal(h.pqcDraft.scrapQuantity,1);
  assert.deepEqual(h.pqcPieceValues['103:A'],['合格','不合格']);assert.equal(h.pqcPieceValues['101:A'],undefined);
  assert.equal(h.pqcItemSelections[h.getPqcItemSelectionKey(h.tasks[2],'A')].equipmentId,77);
  assert.equal(h.pqcTaskDrafts[h.getPqcTaskDraftKey(h.tasks[0])],undefined);
  await h.selectPqcInspectionRule('PATROL', 1);assert.equal(h.pqcDraft.inspectionQuantity,5);
})
test('moving to a locally edited target refuses overwrite and retains the source',async()=>{
  const h=operationHarness();h.pqcTouchedTaskIds.add(103);await h.executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/禁止覆盖/);assert.equal(h.activePqcTaskOptionId.value,101);
  assert.deepEqual(h.pqcPieceValues['101:A'],['合格','不合格']);assert.equal(h.pqcPieceValues['103:A'],undefined);
})


test('cancelling an empty round needs only confirmation and preserves local drafts for recovery',async()=>{
  const h=operationHarness(),calls=[];
  h.pqcRoundOperation.mode='CANCEL';h.pqcRoundOperation.roundNo=3;
  h.ProFeedbackApi.cancelFrontlinePqcPatrolRound=async body=>calls.push(body);
  await h.executePqcRoundOperation();
  assert.equal(h.pqcRoundOperation.error,'');
  assert.deepEqual(calls,[{activeOrderId:10,businessDate:today,roundNo:3}]);
  assert.deepEqual(h.pqcPieceValues['101:A'],['合格','不合格']);
  assert.equal(h.pqcItemSelections[h.getPqcItemSelectionKey(h.tasks[0],'A')].equipmentId,77);
  assert.equal(h.pqcTaskDrafts[h.getPqcTaskDraftKey(h.tasks[0])].inspectionQuantity,9);
});

test('restoring a cancelled round confirms its original number and selects it without clearing drafts',async()=>{
  const h=operationHarness(),calls=[];
  h.pqcRoundOperation.mode='RESTORE';h.pqcRoundOperation.roundNo=1;
  h.ProFeedbackApi.restoreFrontlinePqcPatrolRound=async body=>calls.push(body);
  h.refreshPqcRoundProcesses=async round=>calls.push({selectedRound:round});
  const deps={...h};delete deps.executePqcRoundOperation;
  const {executePqcRoundOperation}=extract(['executePqcRoundOperation'],deps);
  await executePqcRoundOperation();
  assert.equal(h.pqcRoundOperation.error,'');
  assert.deepEqual(calls,[{activeOrderId:10,businessDate:today,roundNo:1},{selectedRound:1}]);
  assert.deepEqual(h.pqcPieceValues['101:A'],['合格','不合格']);
  assert.equal(h.pqcTaskDrafts[h.getPqcTaskDraftKey(h.tasks[0])].inspectionQuantity,9);
});

test('failed round recovery keeps the confirmation open and reports the backend error',async()=>{
  const h=operationHarness();let refreshed=false;
  h.pqcRoundOperation.mode='RESTORE';h.pqcRoundOperation.roundNo=1;
  h.ProFeedbackApi.restoreFrontlinePqcPatrolRound=async()=>{throw Error('放行申请已锁定')};
  h.refreshPqcRoundProcesses=async()=>{refreshed=true};
  const deps={...h};delete deps.executePqcRoundOperation;
  const {executePqcRoundOperation}=extract(['executePqcRoundOperation'],deps);
  await executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/放行申请已锁定/);
  assert.equal(h.pqcRoundVisible.value,true);assert.equal(refreshed,false);
  assert.equal(h.pqcPatrolRoundCreating.value,false);
});
const correctionHarness=()=>{
  const h=operationHarness(),calls=[];
  h.pqcRoundOperation.mode='SUBMITTED';
  h.pqcRoundOperation.sourceTaskId=101;
  Object.assign(h.pqcRoundOperationSource.value.task,{
    submittedEventId:77, submittedContentHash:'original-hash', taskStatus:'SUBMITTED'
  });
  h.ProFeedbackApi.correctFrontlinePqcPatrolRound=async (...args)=>calls.push(args);
  return {h,calls};
}
test('submitted correction requires a credential and captures time from its own dialog',async()=>{
  const {h,calls}=correctionHarness();
  await h.executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/签名凭据/);
  h.pqcRoundCredential.value='012345';
  await h.executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/未挂载本次签名/);
  assert.equal(h.pqcRoundVisible.value,true);
  assert.equal(calls.length,0);

  const fields={signatureBusinessOccurredAt:'2026-12-23T23:59:58'};
  h.pqcRoundFields.capture=()=>fields;
  await h.executePqcRoundOperation();
  assert.equal(h.pqcRoundOperation.error,'');
  assert.equal(h.pqcRoundVisible.value,false);
  assert.deepEqual(calls,[[{
    sourceTaskId:101,targetTaskId:103,expectedSubmittedEventId:77,expectedContentHash:'original-hash',
    signaturePassword:'012345'
  },fields]]);
});
test('a rejected correction stays open, and clearing the selected time omits it on retry',async()=>{
  const {h,calls}=correctionHarness();
  h.pqcRoundCredential.value='test-credential';
  h.pqcRoundFields.capture=()=>({});
  h.ProFeedbackApi.correctFrontlinePqcPatrolRound=async()=>{throw Error('签名失败')};
  await h.executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/签名失败/);
  assert.equal(h.pqcRoundVisible.value,true);
  assert.equal(h.pqcPatrolRoundCreating.value,false);
  h.ProFeedbackApi.correctFrontlinePqcPatrolRound=async (...args)=>calls.push(args);
  await h.executePqcRoundOperation();
  assert.equal(calls.length,1);
  assert.deepEqual(calls[0][1],{});
});
test('a submitted correction cannot overwrite a local draft or consume its signature',async()=>{
  const {h,calls}=correctionHarness();
  h.pqcRoundCredential.value='012345';
  h.pqcTouchedTaskIds.add(103);
  await h.executePqcRoundOperation();
  assert.match(h.pqcRoundOperation.error,/禁止覆盖/);
  assert.equal(h.pqcRoundVisible.value,true);
  assert.equal(calls.length,0);
  assert.equal(h.pqcTouchedTaskIds.has(101),true);
  assert.equal(h.pqcTouchedTaskIds.has(103),true);
});
test('a committed correction closes the dialog even when loading the updated order fails',async()=>{
  const {h,calls}=correctionHarness(),errors=[];
  h.pqcRoundCredential.value='012345';
  h.pqcRoundFields.capture=()=>({});
  const {executePqcRoundOperation,...deps}=h;
  deps.refreshPqcRoundProcesses=async()=>{throw Error('刷新失败')};
  deps.showFrontlineError=value=>errors.push(value);
  await extract(['executePqcRoundOperation'],deps).executePqcRoundOperation();
  assert.equal(calls.length,1);
  assert.equal(h.pqcRoundVisible.value,false);
  assert.equal(h.pqcPatrolRoundCreating.value,false);
  assert.deepEqual(errors,['调整已保存，请刷新订单后继续：刷新失败']);
});
test('correction dialog identity changes when the source record or target changes',()=>{
  const {h}=correctionHarness();
  const {pqcRoundContext}=extract(['pqcRoundContext'],{...h,computed});
  const original=pqcRoundContext.value;
  h.pqcRoundOperation.targetTaskId=102;
  const retargeted=pqcRoundContext.value;
  assert.notEqual(retargeted,original);
  h.pqcRoundOperationSource.value.task.submittedContentHash='updated-hash';
  assert.notEqual(pqcRoundContext.value,retargeted);
});

test('switching inspection items keeps the selected patrol round and its quantity draft',async()=>{
  const h=harness();h.tasks.forEach(task=>task.inspectionItems.push({itemCode:'B'}));
  await h.selectPqcInspectionRule('PATROL', 3);h.pqcDraft.inspectionQuantity=9;
  const {selectPqcInspectionTab}=extract(['selectPqcInspectionTab'],h);
  await selectPqcInspectionTab('B');
  assert.equal(h.selectedPqcPatrolRound.value,3);
  assert.equal(h.activePqcTaskOptionId.value,103);
  assert.equal(h.selectedPqcInspectionKey.value,'B');
  assert.equal(h.pqcDraft.inspectionQuantity,9);
});
