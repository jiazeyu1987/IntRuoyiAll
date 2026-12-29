const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm'), ts = require('typescript')
const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/edhr-deviation/DeviationDetail.vue'), 'utf8')
const stateModule = { exports: {} }
const stateCode = ts.transpileModule(fs.readFileSync(path.resolve(__dirname, '../../src/store/modules/approvalCenterInvalidationState.ts'), 'utf8'),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
vm.runInNewContext(stateCode, { exports: stateModule.exports, module: stateModule })
const session = { key: 'deviation-test-session' }
const currentDependencies = {
  useApprovalCenterInvalidationStore: () => ({ syncSession: () => session, isCurrent: key => key === session.key }),
  createFormalActionGuard: stateModule.exports.createFormalActionGuard,
  createSignature: () => ({ capture: () => ({ signatureBusinessOccurredAt: '2026-12-23T23:59:58' }) }),
  useUserStore: () => ({ getUser: { id: 7, username: 'preparer' } }),
  checkPermi: permissions => permissions.every(p => p.startsWith('mes:pro-edhr-deviation:')),
  useRouter: () => ({ currentRoute: { value: { fullPath: '/mes/pro/feedback/edhr-deviation?deviationId=1' } }, push() {} }),
  onBeforeUnmount() {}, onDeactivated() {}
}
function harness(overrides = {}) {
 const messages = [], calls = []
 const context = { dayjs: require('dayjs'), ref: value => ({value}), reactive: value => value, computed: fn => ({get value(){return fn()}}), watch:()=>{}, useRouter:()=>({push:()=>{}}), defineProps:()=>({id:1,readonly:false}), withDefaults:v=>v, defineEmits:()=>()=>{}, ElMessage:{error:v=>messages.push(v),success:()=>{},warning:v=>messages.push(v)}, ElMessageBox:{confirm:async()=>{}}, getDeviation:async id=>({id,status:'OPEN'}), getDeviationHandling:async()=>undefined, saveDeviationHandling:async(id,body)=>{calls.push(body);return {id:1,deviationId:id,...body,contentVersion:body.expectedContentVersion+1,contentHash:'hash',reviewReady:true}}, signDeviationHandling:async body=>calls.push(body), ...currentDependencies, ...overrides }
 context.useMessage = () => ({confirm: (...args) => context.ElMessageBox.confirm(...args)})
 let script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import .*$/gm,'')
 script += '\nglobalThis.api={props,detail,handling,handlingForm,load,loadHandling,saveHandling,startHandling,signHandling,openSignDialog,signVisible,signForm,signing,handlingSaving,closeHandling};'
 vm.runInNewContext(ts.transpileModule(script,{compilerOptions:{target:ts.ScriptTarget.ES2020,module:ts.ModuleKind.None}}).outputText,context)
 return {...context.api,messages,calls}
}
const fixtureOwners = { PREPARER: 7, VERIFIER: 8, DEPARTMENT_OWNER: 9, QA: 10, QUALITY_OWNER: 11 }
function saveWithAssignedOwners(h) {
 h.handlingForm.reviewerAssignments = { ...fixtureOwners }
 return h.saveHandling()
}
test('save refreshes version and clears reason',async()=>{const h=harness();h.detail.value={id:1,status:'OPEN'};h.startHandling();await saveWithAssignedOwners(h);assert.equal(h.handlingForm.expectedContentVersion,1);h.handlingForm.revisionReason='revision';await saveWithAssignedOwners(h);assert.equal(h.calls[1].expectedContentVersion,1);assert.equal(h.handlingForm.expectedContentVersion,2);assert.equal(h.handlingForm.revisionReason,'')})
test('missing revision reason prevents submit',async()=>{const h=harness();h.handling.value={id:1,contentVersion:1};h.handlingForm.expectedContentVersion=1;await saveWithAssignedOwners(h);assert.equal(h.calls.length,0);assert.ok(h.messages.length)})
test('cleared date submits null',async()=>{const h=harness();h.handlingForm.completedAt=null;await saveWithAssignedOwners(h);assert.equal(h.calls.length,1);assert.equal(h.calls[0].completedAt,null)})
test('server epoch dates survive reopening and a correction save',async()=>{
 const dates={investigationStartedAt:1794013754000,plannedCompletedAt:1794100154000,completedAt:1794017354000,correctiveDueAt:1794186554000}
 const h=harness({getDeviationHandling:async()=>({id:11,deviationId:1,contentVersion:1,...dates,reviewerAssignments:fixtureOwners})})
 h.detail.value={id:1,status:'OPEN'}
 await h.loadHandling()
 const dayjs=require('dayjs')
 for(const [key,value] of Object.entries(dates))assert.equal(h.handlingForm[key],dayjs(value).format('YYYY-MM-DDTHH:mm:ss'))
 h.handlingForm.revisionReason='Complete correction without changing investigation times'
 await h.saveHandling()
 assert.equal(h.calls.length,1)
 for(const [key,value] of Object.entries(dates))assert.equal(dayjs(h.calls[0][key]).valueOf(),value)
})
test('switch resets and ignores late detail',async()=>{let resolve;const h=harness({getDeviation:id=>id===1?new Promise(r=>resolve=r):Promise.resolve({id,status:'OPEN'})});h.handlingForm.rootCauseAnalysis='old';const old=h.load();h.props.id=2;await h.load();resolve({id:1,status:'OPEN'});await old;assert.equal(h.detail.value.id,2);assert.equal(h.handlingForm.rootCauseAnalysis,'');assert.equal(h.handlingForm.expectedContentVersion,0)})
test('switch ignores late handling',async()=>{let resolve;const h=harness({getDeviationHandling:id=>id===1?new Promise(r=>resolve=r):Promise.resolve(undefined)});h.detail.value={id:1,status:'OPEN'};const old=h.loadHandling();h.props.id=2;await h.load();resolve({id:9,deviationId:1,contentVersion:4,rootCauseAnalysis:'old'});await old;assert.equal(h.handling.value,undefined);assert.equal(h.handlingForm.rootCauseAnalysis,'')})
test('unsaved content cannot sign',async()=>{const h=harness();h.detail.value={id:1,status:'OPEN'};h.startHandling();await saveWithAssignedOwners(h);h.handlingForm.rootCauseAnalysis='new';h.openSignDialog('PREPARER');assert.equal(h.signVisible.value,false);h.signForm.password='输入内容';await h.signHandling();assert.equal(h.calls.length,1);assert.ok(h.messages.length)})
test('签名提交本人审阅的版本、时间及完整凭据，成功后清空凭据', async () => {
  const h = harness()
  h.detail.value = { id: 1, status: 'OPEN' }
  await saveWithAssignedOwners(h)
  h.openSignDialog('PREPARER')
  assert.equal(h.signVisible.value, true)
  h.signForm.password = ' 输入内容 '
  await h.signHandling()
  assert.equal(h.calls[1].expectedContentVersion, 1)
  assert.equal(h.calls[1].expectedContentHash, 'hash')
  assert.equal(h.calls[1].signatureBusinessOccurredAt, '2026-12-23T23:59:58')
  assert.equal(h.calls[1].password, ' 输入内容 ')
  assert.equal(h.signForm.password, '')
  assert.equal(h.signVisible.value, false)
})
test('冲突由签名弹框显示，清空凭据并保留意见，不提示成功', async () => {
  const conflict = new Error('时间或意见与原记录不一致')
  const h = harness({ signDeviationHandling: async () => { throw conflict } })
  h.detail.value = { id: 1, status: 'OPEN' }
  await saveWithAssignedOwners(h)
  h.openSignDialog('PREPARER')
  h.signForm.password = '输入内容'
  h.signForm.comment = '保留输入的意见'
  await assert.rejects(h.signHandling(), error => error === conflict)
  assert.equal(h.signForm.password, '')
  assert.equal(h.signForm.comment, '保留输入的意见')
  assert.equal(h.signVisible.value, true)
  assert.equal(h.signing.value, false)
  assert.deepEqual(h.messages, [])
})
test('revision reason field exists',()=>assert.ok(source.includes('v-model="handlingForm.revisionReason"')))
test('single formal trace tab',()=>{const p=fs.readFileSync(path.join(root,'src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'),'utf8');assert.equal((p.match(/name="deviation"/g)||[]).length,1);assert.match(p,/<DeviationTracePane/);assert.match(p,/:active-order-id="props\.detail\.activeOrderId"/);assert.doesNotMatch(p,/nonconformanceOperationFacts/)})

test('old save completion cannot clear new save loading',async()=>{const pending=[];const h=harness({saveDeviationHandling:(id,body)=>new Promise(resolve=>pending.push(()=>resolve({id,deviationId:id,contentVersion:1,contentHash:'h'})))});const old=saveWithAssignedOwners(h);h.props.id=2;await h.load();const current=saveWithAssignedOwners(h);pending[0]();await old;assert.equal(h.handlingSaving.value,true);pending[1]();await current})
test('switch during close confirmation does not close another deviation',async()=>{let confirm;const closes=[];const h=harness({ElMessageBox:{confirm:()=>new Promise(r=>confirm=r)},closeDeviationHandling:async id=>closes.push(id)});await saveWithAssignedOwners(h);const close=h.closeHandling();h.props.id=2;await h.load();confirm();await close;assert.equal(closes.length,0)})
test('close rejects unsaved edits',async()=>{const closes=[];const h=harness({closeDeviationHandling:async id=>closes.push(id)});await saveWithAssignedOwners(h);h.handlingForm.rootCauseAnalysis='unsaved';await h.closeHandling();assert.equal(closes.length,0);assert.ok(h.messages.length)})

function traceHarness(getDeviationPage) {
  const p = fs.readFileSync(path.join(root, 'src/views/mes/pro/edhr/components/DeviationTracePane.vue'), 'utf8')
  const script = p.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import .*$/gm, '')
  const context = { ref: value => ({ value }), watch: () => {}, defineProps: () => ({ activeOrderId: 12 }), getDeviationPage }
  vm.runInNewContext(ts.transpileModule(script + '\nglobalThis.api={props,load,loading,rows,error}', {
    compilerOptions: { target: ts.ScriptTarget.ES2020 }
  }).outputText, context)
  return context.api
}
test('trace uses authoritative active order and preserves multiple formal batches', async () => {
  const ids = []
  const h = traceHarness(async query => {
    ids.push(query.activeOrderId)
    assert.equal(query.batchExecutionId, undefined)
    return { list: [{ id: 1, batchExecutionId: 1 }, { id: 2, batchExecutionId: 2 }], total: 2 }
  })
  await h.load()
  assert.deepEqual(ids, [12])
  assert.deepEqual(Array.from(h.rows.value, row => row.batchExecutionId), [1, 2])
  assert.equal(h.error.value, '')
})
test('trace distinguishes empty results from failed query and invalid identity', async () => {
  const empty = traceHarness(async () => ({ list: [], total: 0 }))
  await empty.load()
  assert.equal(empty.error.value, '')
  assert.equal(empty.rows.value.length, 0)
  const failed = traceHarness(async () => { throw Error('network') })
  await failed.load()
  assert.ok(failed.error.value)
  let called = false
  const invalid = traceHarness(async () => { called = true })
  invalid.props.activeOrderId = undefined
  await invalid.load()
  assert.ok(invalid.error.value)
  assert.equal(called, false)
})
test('trace ignores a late previous order response', async () => {
  let resolve
  const h = traceHarness(({ activeOrderId }) => activeOrderId === 12
    ? new Promise(r => { resolve = r })
    : Promise.resolve({ list: [{ id: 2, batchExecutionId: 20 }], total: 1 }))
  const old = h.load()
  h.props.activeOrderId = 13
  await h.load()
  resolve({ list: [{ id: 1, batchExecutionId: 10 }], total: 1 })
  await old
  assert.equal(h.rows.value[0].batchExecutionId, 20)
})
test('trace preserves exact Long active-order identity', async () => {
  const ids = []
  const h = traceHarness(async query => { ids.push(query.activeOrderId); return { list: [], total: 0 } })
  h.props.activeOrderId = '9007199254740993'
  await h.load()
  assert.deepEqual(ids, ['9007199254740993'])
})

test('formal deviation pane preserves exact Long batch identity',async()=>{
 const p=fs.readFileSync(path.join(root,'src/views/mes/pro/edhr/components/DeviationTracePane.vue'),'utf8')
 const ids=[];const context={ref:value=>({value}),watch:()=>{},defineProps:()=>({batchExecutionId:'9007199254740993'}),getDeviationPage:async q=>{ids.push(q.batchExecutionId);return {list:[],total:0}}}
 const script=p.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import .*$/gm,'')+'\nglobalThis.api={load}'
 vm.runInNewContext(ts.transpileModule(script,{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText,context)
 await context.api.load();assert.deepEqual(ids,['9007199254740993'])
})
