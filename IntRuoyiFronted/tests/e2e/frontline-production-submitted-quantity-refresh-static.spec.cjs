const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const root = path.join(__dirname, '../..')
const source = parse(fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor.scriptSetup.content
function declaration(source, name) {
  const ast = ts.createSourceFile('source.ts', source, ts.ScriptTarget.Latest, true)
  for (const statement of ast.statements) {
    if (!ts.isVariableStatement(statement)) continue
    const d = statement.declarationList.declarations.find(d => d.name.getText(ast) === name)
    if (d) return `const ${d.getText(ast)};`
  }
  throw Error(`Missing ${name}`)
}
const names = ['handleProductionFormalSubmit', 'refreshProductionSelectedProcessSubmittedQuantity', 'retryProductionSubmitRead', 'openProductionSubmitSuccessDialog', 'closeProductionSubmitSuccessDialog', 'selectedEmployeeLabel', 'productionSubmitSuccessText']
const receiptSource = fs.readFileSync(path.join(root, 'src/store/modules/approvalCenterInvalidationState.ts'), 'utf8')
const code = ts.transpileModule(declaration(receiptSource, 'createFormalWriteReceiptState') + '\n' + names.map(n => declaration(source,n)).join('\n') + '\nglobalThis.handlers = { handleProductionFormalSubmit, retryProductionSubmitRead, closeProductionSubmitSuccessDialog }; globalThis.receipts = createFormalWriteReceiptState(); globalThis.successText = productionSubmitSuccessText;', {compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
function deferred() { let resolve,reject; const promise=new Promise((a,b)=>{resolve=a;reject=b});return {promise,resolve,reject} }
function fixture() {
  const read=deferred(), started=deferred(), errors=[]; let posts=0, resets=0
  const ref=value=>({value})
  const ctx={ computed:fn=>({get value(){return fn()}}), isPqcMode:ref(false), formatEmployeeLabel:e=>e.name, deviceState:{selectedEmployee:{name:'员工甲'},selectedActiveOrder:{activeOrderId:1},selectedProcess:{id:2}}, hasReturnNotification:ref(false),payloadLoading:ref(false),submitConfirmationOpen:ref(false),productionSubmitSuccessOpen:ref(false),productionActionInProgress:ref(false),productionSubmitReceiptRevision:ref(0),quantityDraftId:ref(5),quantityDraftMessage:ref('draft'),productionSignaturePassword:ref('pin'), productionSubmitContextKey:()=> 'context',productionSubmitGuard:{capture:()=>()=>true},assertProductionSubmissionReady:()=>[],draft:{fieldValues:{}},buildProductionFieldValues:()=>({}),assertFormalPayloadContext(){},buildFrontlineTemplatePayload:()=>({}),context:{},requestProductionFormalSubmitConfirmation:async()=>true,buildProductionFormalSubmitConfirmation:()=>({}),buildFrontlineFormalSubmitPayload:()=>({processPoolContext:{activeOrderId:1}}),approvalInvalidation:{captureHandoffSourceSuccess:()=>({session:{key:'s'}}),isCurrent:()=>true,publishEdhrSuccess(){}},message:{warning(){}},rememberProductionMaterialDeviceDrafts(){},resetProductionSubmissionDraft(){resets++},showParameterAuditWarning(){},clearFrontlineError(){},showFrontlineError:e=>errors.push(String(e)),resolveErrorMessage:e=>e.message,isFrontlineProductionProcess:()=>true,isSameProcess:(a,b)=>a.id===b.id,ProFeedbackApi:{frontlineSubmit:async()=>{posts++;return {submissionStatus:'SUBMITTED',processPoolEventId:7}},getFrontlineProductionActiveOrderProcesses:()=>{started.resolve();return read.promise}}}
  Object.assign(ctx, {
    ref, showingProductionReturn: ref(false), selectedProcessLabel: ref('03 清洗工序'),
    buildProductionMaterialDetailsPayload: () => [{ materialName: '齿条', outputQuantity: 99 }],
    resolveProductionProgressQuantity: () => 100
  })
  vm.runInNewContext(code,ctx)
  ctx.productionSubmitReceipts=ctx.receipts
  ctx.productionSubmitReadPending={get value(){return ctx.receipts.has('context')}}
  return {ctx,read,started,errors,posts:()=>posts,resets:()=>resets}
}
for(const fail of [false,true]) test(`formal receipt shown while quantity pending; read ${fail?'fails and manually reconciles':'succeeds'}`,async()=>{
  const f=fixture(), c=f.ctx
  const pending=c.handlers.handleProductionFormalSubmit()
  await f.started.promise
  assert.equal(c.productionSubmitSuccessOpen.value,true)
  assert.equal(c.successText.value,'员工甲 · 03 清洗工序 · 报工生产数量 100 · 输出物料 齿条 99')
  assert.equal(c.productionSubmitReadPending.value,true)
  assert.equal(f.resets(),0)
  c.handlers.closeProductionSubmitSuccessDialog()
  await c.handlers.handleProductionFormalSubmit()
  assert.equal(f.posts(),1)
  const refreshed={id:2,activeOrderId:1,submittedQuantity:17}
  if(fail) f.read.reject(Error('GET timeout')); else f.read.resolve([refreshed])
  await pending
  if(fail){
    assert.equal(c.productionSubmitReadPending.value,true)
    assert.match(f.errors[0],/生产提交已成功.*GET timeout/)
    await c.handlers.handleProductionFormalSubmit()
    assert.equal(f.posts(),1)
    c.ProFeedbackApi.getFrontlineProductionActiveOrderProcesses=async()=>[refreshed]
    await c.handlers.retryProductionSubmitRead()
  }
  assert.equal(f.posts(),1)
  assert.equal(f.resets(),1)
  assert.equal(c.productionSubmitReadPending.value,false)
  assert.equal(c.quantityDraftId.value,undefined)
  assert.equal(c.deviceState.selectedProcess,refreshed)
  assert.equal(c.deviceState.processOptions[0],refreshed)
  assert.equal(c.deviceState.productionProcessOptions[0],refreshed)
  assert.equal(c.productionSubmitSuccessOpen.value,false,'read must not reopen dismissed receipt')
})

const returnNames = [
  'loadLeaderReturns', 'resetLeaderReturns', 'handleLeaderReturnCorrected', 'handleOwnReturnCorrected',
  'refreshProductionReturnsOnFocus',
  'refreshProductionSelectedProcessSubmittedQuantity', 'selectedProductionProcessSubmittedQuantityLabel',
  'formatProductionSubmittedQuantity', 'productionOutputSubmittedQuantity', 'isSameProcess', 'isFrontlineProductionProcess'
]
const returnCode = ts.transpileModule(returnNames.map(n => declaration(source, n)).join('\n') +
  `\nglobalThis.handlers = { ${returnNames.join(',')} };`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function returnFixture() {
  const { ref, computed, reactive } = require('vue')
  const current = reactive({ activeOrderId: 1, routeId: 2, routeProcessId: 3, processId: 4,
    submittedQuantity: 99, outputSubmittedQuantities: { 5: 100, 6: 99 }, totalLossQuantity: 1 })
  const read = deferred(), started = deferred()
  const ctx = {
    computed, deviceState: { selectedActiveOrder: { activeOrderId: 1 }, selectedProcess: current },
    returnReadVersion: 0, returnReadPending: ref(false), returnReadError: ref(''),
    leaderReturnScope: { value: {} }, leaderReturnsForSelectedEmployee: { value: [] },
    selectedLeaderReturnId: { value: '42' }, leaderReturnsDismissed: { value: false },
    productionSubmitGuard: { capture: () => () => ctx.deviceState.selectedProcess === current },
    myHandoffs: async () => [], hasReturnNotification: { value: false }, refreshOwnProductionReturns() {},
    isFrontlinePqcProcess: () => false, message: { success() {} }, resolveErrorMessage: e => e.message,
    ProFeedbackApi: { getFrontlineProductionActiveOrderProcesses(id) {
      assert.equal(id, 1); started.resolve(); return read.promise
    } }
  }
  vm.runInNewContext(returnCode, ctx)
  return { ctx, current, read, started, handlers: ctx.handlers }
}

for (const own of [false, true]) test(`整改后待办为空时仍核对工序和物料累计量：${own ? '本人退回' : '班长退回'}`, async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  if (own) {
    ctx.leaderReturnScope.value = undefined
    handlers.handleOwnReturnCorrected()
  } else handlers.handleLeaderReturnCorrected()
  await started.promise
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '')
  const previous = own ? 500 : 0
  read.resolve([{ ...current, submittedQuantity: previous, outputSubmittedQuantities: { 5: previous, 6: previous }, totalLossQuantity: 0 }])
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(ctx.returnReadError.value, '')
  assert.equal(ctx.returnReadPending.value, false)
  assert.equal(ctx.deviceState.selectedProcess, current)
  assert.equal(ctx.deviceState.processOptions[0], current)
  assert.equal(ctx.deviceState.productionProcessOptions[0], current)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, String(previous))
  for (const materialId of [5, 6]) assert.equal(handlers.productionOutputSubmittedQuantity({ materialId, plannedQuantity: 2537 }), `${previous}/2537`)
  assert.equal(current.totalLossQuantity, 0)
})

test('整改已提交但读回失败时隐藏旧量，仅重新加载，不重复提交', async () => {
  const { ctx, current, read, handlers } = returnFixture()
  const pending = handlers.loadLeaderReturns('corrected')
  read.reject(new Error('读取失败'))
  await pending
  assert.match(ctx.returnReadError.value, /已重新提交.*请勿重复提交.*读取失败/)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '')
  ctx.ProFeedbackApi.getFrontlineProductionActiveOrderProcesses = async () => [{ ...current, submittedQuantity: 100 }]
  await handlers.loadLeaderReturns('refresh')
  assert.equal(ctx.returnReadError.value, '')
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '100')
})

test('工序切换期间返回的旧数量不得覆盖新选择', async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  const pending = handlers.loadLeaderReturns('refresh')
  await started.promise
  ctx.deviceState.selectedProcess = { ...current, routeProcessId: 9, submittedQuantity: 50 }
  read.resolve([{ ...current, submittedQuantity: 0 }])
  await pending
  assert.equal(ctx.deviceState.selectedProcess.submittedQuantity, 50)
  assert.equal(current.submittedQuantity, 99)
  assert.equal(ctx.returnReadPending.value, false)
})

test('进入驳回整改时先核对工序数量，再展示原报工明细', async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  const task = { id: '42', sourceId: 6, roundId: 7 }
  const record = { task, event: { id: 6, outputQuantity: 100 } }
  Object.assign(ctx, {
    myHandoffs: async () => [task], isProductionReturnTask: () => true,
    getTeamLeaderSubmissionDetail: async () => record.event, matchProductionReturn: () => record,
    handoffNavigationContext: async () => ({ current: true, processable: true, profileLeaderCorrection: true, task }),
    configuredDefectReasons: { value: [] }, createReturnDraft() {}
  })
  const pending = handlers.loadLeaderReturns()
  await started.promise
  assert.equal(ctx.leaderReturnsForSelectedEmployee.value.length, 0)
  read.resolve([{ ...current, submittedQuantity: 0, outputSubmittedQuantities: { 5: 0, 6: 0 } }])
  await pending
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '0')
  assert.equal(ctx.leaderReturnsForSelectedEmployee.value[0], record)
  assert.equal(record.event.outputQuantity, 100)
})

test('回到可见生产页时重新读取累计量，后台、整改弹窗和检验页不打断操作', async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  const { ref } = require('vue')
  let requests = 0
  Object.assign(ctx, {
    route: { path: '/production' }, frontlinePagePath: '/production', document: { visibilityState: 'hidden' },
    isPqcMode: ref(false), hasInitialHandoffQuery: ref(false), frontlineInitializing: ref(false),
    isProductionSelectionSwitchLocked: ref(false), activePicker: ref(), productionSubmitReadPending: ref(false),
    myHandoffs: async () => { requests++; return [] }
  })
  handlers.refreshProductionReturnsOnFocus()
  ctx.document.visibilityState = 'visible'
  for (const flag of [ctx.isProductionSelectionSwitchLocked, ctx.isPqcMode, ctx.productionSubmitReadPending]) {
    flag.value = true
    handlers.refreshProductionReturnsOnFocus()
    flag.value = false
  }
  assert.equal(requests, 0)
  handlers.refreshProductionReturnsOnFocus()
  await started.promise
  read.resolve([{ ...current, submittedQuantity: 110, outputSubmittedQuantities: { 5: 110, 6: 110 } }])
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(requests, 1)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '110')
  assert.equal(current.outputSubmittedQuantities[6], 110)
})
