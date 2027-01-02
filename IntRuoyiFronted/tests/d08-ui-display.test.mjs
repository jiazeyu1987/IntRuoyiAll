import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {stripTypeScriptTypes} from 'node:module'
import {runInNewContext} from 'node:vm'
const source=readFileSync(new URL('../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue',import.meta.url),'utf8')
const take=(a,b)=>source.slice(source.indexOf(a),source.indexOf(b,source.indexOf(a)))
const runtime={normalizeActiveOrderPqcText:v=>v==null?'':String(v).trim()}
runInNewContext(stripTypeScriptTypes(take('const formatActiveOrderPqcItemSampleSummary =','const formatActiveOrderPqcItemResultSummary =')+take('const normalizePqcInspectionJudgement =','const formatPqcInspectionMeasuredValues =')+take('const resolvePqcReviewStatusText =','const resolvePqcInspectionActiveTab =')+';Object.assign(globalThis,{summary:formatActiveOrderPqcItemSampleSummary,status:resolvePqcReviewStatusText,tabs:buildPqcInspectionTabs})'),runtime)
test('all passed summary compresses repeated OK',()=>assert.equal(runtime.summary([{sampleNo:1,judgement:'OK'},{sampleNo:2,judgement:'PASS'}]),'OK 2 支 · NG 0 支'))
test('numeric result uses formal judgement and highlights NG position',()=>assert.equal(runtime.summary([{sampleNo:1,measuredValue:'30',judgement:'PASS'},{sampleNo:2,measuredValue:'40',judgement:'FAIL'}]),'OK 1 支 · NG 1 支（样本 2）'))
test('signed QA concession is shown without inventing a leader approval', () => {
  assert.equal(runtime.status({ reviewStatuses: ['PENDING'], qaConcessionClosed: true }), '未复核、QA 已批准让步')
  assert.equal(runtime.status({ reviewStatuses: ['REJECTED'], qaConcessionClosed: true }), '已退回、QA 已批准让步')
})
test('mixed review statuses remain explicit',()=>assert.equal(runtime.status({reviewStatuses:['APPROVED','PENDING']}),'已批准、待复核'))
test('closed dispositions do not imply a reviewer signature or change a separate submission', () => {
  const pending = { reviewStatuses: ['PENDING'] }
  assert.equal(runtime.status({ ...pending, qaClosedDisposition: 'void' }), '未复核、QA 已判定作废（本批已作废）')
  assert.equal(runtime.status({ ...pending, qaClosedDisposition: 'rework' }), '未复核、QA 已判定返工（原周期结束）')
  assert.equal(runtime.status({ reviewStatuses: ['APPROVED'], qaClosedDisposition: 'concession_release' }), '已批准、QA 已批准让步')
  assert.equal(runtime.status({ reviewStatuses: ['REJECTED'], qaClosedDisposition: 'rework' }), '已退回、QA 已判定返工（原周期结束）')
  assert.equal(runtime.status(pending), '待复核')
})
test('summary counts only outstanding reviews and retains concessions after a separate review', () => {
  const pending = { reviewStatuses: ['PENDING'] }
  const submissions = [pending, { ...pending, qaClosedDisposition: 'rework' },
    { ...pending, qaClosedDisposition: 'void' }, { ...pending, qaClosedDisposition: 'concession_release', qaConcessionClosed: true },
    { reviewStatuses: ['APPROVED'], qaClosedDisposition: 'concession_release' }]
  const ctx = { computed: fn => fn(), props: {}, pqcProcessGroups: { value: [{ submissions }] },
    pqcInspectionRecordRows: { value: [] }, formatTraceQuantity: String, summarizePqcInspectionJudgements: () => '不合格' }
  runInNewContext(stripTypeScriptTypes(take('const pqcInspectionRecordSummary =', 'const activeOrderDetailProcessTabName =')
    + ';globalThis.summary = pqcInspectionRecordSummary'), ctx)
  assert.equal(ctx.summary.submissionCount, 5)
  assert.equal(ctx.summary.pendingCount, 1)
  assert.equal(ctx.summary.concessionCount, 2)
})
test('inspection tabs retain FIRST PATROL FINAL order and missing group is explicit',()=>{const tabs=runtime.tabs([{inspectionType:'FINAL'},{inspectionType:'PATROL',inspectionGroupNo:2,roundNo:1},{inspectionType:'FIRST',inspectionGroupNo:1}]);assert.match(tabs[0].label,/首检/);assert.match(tabs[1].label,/巡检/);assert.match(tabs[2].label,/末检.*组号未记录/)})

const frontline=readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue',import.meta.url),'utf8')
const extract=(a,b)=>frontline.slice(frontline.indexOf(a),frontline.indexOf(b,frontline.indexOf(a)))
test('invalid loss leaves stored quantity unchanged and explains integer requirement', () => {
  const errors = []
  const r = { productionDefectDraft: { loss: 2 }, showFrontlineError: error => errors.push(error),
    getProductionDefectQuantity: () => 2, normalizeProductionQuantity: Number }
  runInNewContext(stripTypeScriptTypes(
    extract('const ProductionQuantityInputError =', 'const isProductionQuantityInputError =') +
    extract('const updateProductionDefectQuantity =', 'const adjustProductionDefectQuantity =') +
    ';globalThis.update=updateProductionDefectQuantity'
  ), r)
  for (const value of ['-1', '1.5', 'abc']) {
    const input = { value }
    r.update('loss', { target: input })
    assert.equal(r.productionDefectDraft.loss, 2)
    assert.equal(input.value, '2')
  }
  assert.equal(errors.length, 3)
  for (const error of errors) assert.match(error.message, /大于或等于零的整数/)
})
test('explicit cleared equipment is not initialized again on group return',()=>{const selection={equipmentSelectionExplicit:true},r={getPqcItemSelection:()=>selection,getUniquePqcEquipmentOptions:()=>[{equipmentId:1,equipmentNumber:'A'}]};runInNewContext(stripTypeScriptTypes(extract('const applyPqcItemEquipmentDefaults =','const inspectionDraftKey =')+';globalThis.apply=applyPqcItemEquipmentDefaults'),r);r.apply([{key:'x'}],{});assert.equal(selection.selectedEquipmentId,undefined);const untouched={};r.getPqcItemSelection=()=>untouched;r.apply([{key:'x'}],{});assert.equal(untouched.selectedEquipmentId,1)})
test('cancel reducing sample count preserves quantities and filled results',()=>{let touched=false;const option={inspectionItems:[{itemCode:'x'}]},draft={itemQuantities:{x:3}},r={pqcSelectedTaskReadonly:{value:false},normalizePqcQuantity:v=>Number(v||0),activePqcTaskOption:{value:option},activePqcTabKey:{value:'x'},getPqcPlannedQuantityForItem:()=>1,getPqcInspectionQuantityForItem:()=>3,pqcDraft:{scrapQuantity:0,inspectionQuantity:3},getPqcStoredPieceValues:()=>['OK','OK','NG'],window:{confirm:()=>false},markPqcTaskTouched:()=>{touched=true},getPqcTaskDraft:()=>draft};runInNewContext(stripTypeScriptTypes(extract('const setPqcQuantity =','const updatePqcQuantity =')+';globalThis.set=setPqcQuantity'),r);r.set('inspectionQuantity',2);assert.equal(touched,false);assert.equal(draft.itemQuantities.x,3);assert.equal(r.pqcDraft.inspectionQuantity,3)})
