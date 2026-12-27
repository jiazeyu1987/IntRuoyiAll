const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const root = path.join(__dirname, '../..')
const { scriptSetup, template } = parse(fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor
const source = scriptSetup.content
function declaration(source, name) {
  const ast = ts.createSourceFile('source.ts', source, ts.ScriptTarget.Latest, true)
  for (const statement of ast.statements) {
    if (!ts.isVariableStatement(statement)) continue
    const d = statement.declarationList.declarations.find(d => d.name.getText(ast) === name)
    if (d) return `const ${d.getText(ast)};`
  }
  throw Error(`Missing ${name}`)
}
const deviceSource = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/frontlineDeviceEmployeeContext.ts'), 'utf8')
const poolSource = [
  ...['applyFrontlineProductionActiveOrders', 'isSameFrontlineActiveOrder'].map(name => declaration(deviceSource, name)),
  ...['refreshProductionOrderPool', 'selectNextProductionOrder', 'applyActiveOrderToContext'].map(name => declaration(source, name))
].join('\n') + '\n'
const names = ['handleProductionFormalSubmit', 'refreshProductionSelectedProcessSubmittedQuantity', 'retryProductionSubmitRead', 'openProductionSubmitSuccessDialog', 'closeProductionSubmitSuccessDialog', 'selectedEmployeeLabel', 'productionSubmitSuccessText']
const receiptSource = fs.readFileSync(path.join(root, 'src/store/modules/approvalCenterInvalidationState.ts'), 'utf8')
const recovery = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/frontlineRecovery.ts'), 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(recovery)
names.push('requireProductionReceipt', 'productionReceiptKey', 'productionReceiptState', 'productionReceiptUncertain')
const code = ts.transpileModule(poolSource + declaration(receiptSource, 'createFormalWriteReceiptState') + '\n' + names.map(n => declaration(source,n)).join('\n') + '\nglobalThis.handlers = { handleProductionFormalSubmit, retryProductionSubmitRead, closeProductionSubmitSuccessDialog }; globalThis.receipts = createFormalWriteReceiptState(); globalThis.successText = productionSubmitSuccessText;', {compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
function deferred() { let resolve,reject; const promise=new Promise((a,b)=>{resolve=a;reject=b});return {promise,resolve,reject} }
function fixture() {
  const read=deferred(), started=deferred(), errors=[]; let posts=0, resets=0
  const ref=value=>({value})
  const ctx={ computed:fn=>({get value(){return fn()}}), isPqcMode:ref(false), formatEmployeeLabel:e=>e.name, deviceState:{selectedEmployee:{name:'员工甲'},selectedActiveOrder:{activeOrderId:1},selectedProcess:{id:2}}, hasReturnNotification:ref(false),payloadLoading:ref(false),submitConfirmationOpen:ref(false),productionSubmitSuccessOpen:ref(false),productionActionInProgress:ref(false),productionSubmitReceiptRevision:ref(0),quantityDraftId:ref(5),quantityDraftMessage:ref('draft'),productionSignaturePassword:ref('pin'), productionSubmitContextKey:()=> 'context',productionSubmitGuard:{capture:()=>()=>true},assertProductionSubmissionReady:()=>[],draft:{fieldValues:{}},buildProductionFieldValues:()=>({}),assertFormalPayloadContext(){},buildFrontlineTemplatePayload:()=>({}),context:{},requestProductionFormalSubmitConfirmation:async()=>true,buildProductionFormalSubmitConfirmation:()=>({}),buildFrontlineFormalSubmitPayload:()=>({processPoolContext:{activeOrderId:1}}),approvalInvalidation:{captureHandoffSourceSuccess:()=>({session:{key:'s'}}),isCurrent:()=>true,publishEdhrSuccess(){}},message:{warning(){}},rememberProductionMaterialDeviceDrafts(){},resetProductionSubmissionDraft(){resets++},showParameterAuditWarning(){},clearFrontlineError(){},showFrontlineError:e=>errors.push(String(e)),resolveErrorMessage:e=>e.message,isFrontlineProductionProcess:()=>true,isSameProcess:(a,b)=>a.id===b.id,ProFeedbackApi:{frontlineSubmit:async()=>{posts++;return {submissionStatus:'SUBMITTED',processPoolEventId:7}},getFrontlineProductionActiveOrderProcesses:()=>{started.resolve();return read.promise}}}
  const storage = new Map()
  Object.assign(ctx, recovery, {
    displayDecimal: require('../helpers/decimalDisplay.cjs').displayDecimal,
    localStorage: { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key) },
    recoveryOwner: () => [1, 7],
    ref, showingProductionReturn: ref(false), returnReadPending: ref(false), productionProcessLoading: ref(false), selectedProcessLabel: ref('03 清洗工序'),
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
  assert.equal(c.successText.value,'员工甲 · 03 清洗工序 · 报工生产数量 100支 · 输出物料 齿条 99支')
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

const returns = {}
const returnSource = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/productionRejectedReport.ts'), 'utf8')
Function('exports', 'require', ts.transpileModule(returnSource, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(returns, id => {
  if (id === '@/utils/formatTime') return require('./production-return-time.cjs')
  assert.equal(id, '@/utils/exactJavaLong')
  return { requireExactJavaLong: String }
})
const returnNames = [
  'selectedLeaderReturn', 'currentOwnReturn',
  'productionProcessLoading', 'isProductionSelectionSwitchLocked', 'isProductionProcessNavigationBlocked',
  'returnReadMode', 'returnReadPending', 'showReturnReadNotice', 'showingProductionReturn', 'isSubmitBlocked',
  'loadLeaderReturns', 'resetLeaderReturns', 'handleLeaderReturnCorrected', 'handleOwnReturnCorrected',
  'refreshProductionReturnsOnFocus', 'fillableActiveOrderOptions', 'productionOrderPoolNotice', 'showProductionOrderPoolNotice',
  'refreshProductionSelectedProcessSubmittedQuantity', 'selectedProductionProcessSubmittedQuantityLabel',
  'formatProductionSubmittedQuantity', 'productionOutputSubmittedQuantity', 'isSameProcess', 'isFrontlineProductionProcess'
]
const returnCode = ts.transpileModule(poolSource + returnNames.map(n => declaration(source, n)).join('\n') +
  `\nglobalThis.handlers = { ${returnNames.join(',')} };`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

function returnFixture() {
  const { ref, computed, reactive } = require('vue')
  const current = reactive({ activeOrderId: 1, routeId: 2, routeProcessId: 3, processId: 4,
    submittedQuantity: 99, outputSubmittedQuantities: { 5: 100, 6: 99 }, totalLossQuantity: 1 })
  const read = deferred(), started = deferred()
  const ctx = {
    displayDecimal: require('../helpers/decimalDisplay.cjs').displayDecimal,
    computed, deviceState: reactive({ selectedActiveOrder: { activeOrderId: 1 }, selectedProcess: current,
      selectedEmployee: { userId: 7 }, loadingEmployees: false, loadingTemplate: false, loadingProcesses: false }),
    isProductionEmployeeSwitchLocked: ref(false), productionReceiptUncertain: ref(false),
    pendingProductionReturn: require('vue').shallowRef(), isPqcMode: ref(false),
    payloadLoading: ref(false), productionSubmitReadPending: ref(false), productionSubmitWritePending: ref(false),
    isInitialHandoffBlocked: ref(false), submitConfirmationOpen: ref(false), productionSubmitSuccessOpen: ref(false),
    templateModeMismatch: ref(false), templateBindingMissing: ref(false),
    ref, returnReadVersion: 0, returnReadError: ref(''),
    leaderReturnScope: { value: { identityDomain: 'SYSTEM_USER', actualEmployeeId: 7, activeOrderId: 1, routeId: 2, routeProcessId: 3, processId: 4, workOrderId: 11 } },
    checkPermi: () => true, currentLoginUserId: ref(9), firstProductionReturn: returns.firstProductionReturn,
    productionSubmitGuard: { capture: () => () => ctx.deviceState.selectedProcess === current },
    myHandoffs: async () => [], hasReturnNotification: { value: false }, listOwnReturns: async () => [],
    isFrontlinePqcProcess: () => false, message: { success() {} }, resolveErrorMessage: e => e.message,
    ProFeedbackApi: { getFrontlineProductionActiveOrderProcesses(id) {
      assert.equal(id, 1); started.resolve(); return read.promise
    } }
  }
  vm.runInNewContext(returnCode, ctx)
  return { ctx, current, read, started, handlers: ctx.handlers }
}

test('小明误选小红后重新报工，小红名下仍有历史普通驳回也能直接报工', async () => {
  const { ctx, current, read, handlers } = returnFixture()
  ctx.currentLoginUserId.value = 7
  const old = { ...ctx.leaderReturnScope.value, returnTaskId: '800', rejectedAt: 1000, approvalWithdrawn: false }
  ctx.pendingProductionReturn.value = { leader: { task: { id: '799' } } }
  ctx.myHandoffs = async () => [{ id: '800', sourceId: 6, approvalWithdrawn: false }]
  ctx.isProductionReturnTask = () => true
  ctx.getTeamLeaderSubmissionDetail = async () => assert.fail('普通驳回不应读取原报工明细')
  ctx.listOwnReturns = async () => [old]
  read.resolve([{ ...current, submittedQuantity: 7, lastSubmittedQuantity: 7 }])
  handlers.resetLeaderReturns()
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '7')
  assert.equal(ctx.returnReadError.value, '')
  assert.equal(handlers.selectedLeaderReturn.value, undefined)
  assert.equal(handlers.currentOwnReturn.value, undefined)
  assert.equal(handlers.showingProductionReturn.value, false)
  assert.equal(handlers.isSubmitBlocked.value, false)
})

test('普通进入生产作业时保留报工表，核对结束前禁止提交', async () => {
  const { current, read, handlers } = returnFixture()
  current.lastSubmittedQuantity = 7
  const pending = handlers.loadLeaderReturns('selection')
  assert.equal(handlers.showReturnReadNotice.value, false)
  assert.equal(handlers.returnReadPending.value, true)
  assert.equal(handlers.isSubmitBlocked.value, true)
  assert.match(template.content, /v-if="showReturnReadNotice" class="production-return-notice"/)
  assert.equal(handlers.isProductionProcessNavigationBlocked.value, false)
  assert.equal(handlers.productionProcessLoading.value, false)
  assert.match(template.content, /<main[^>]*frontline-production-main[^>]*:inert="productionProcessLoading \|\| undefined"/)
  read.resolve([{ ...current, submittedQuantity: 0, lastSubmittedQuantity: undefined }])
  await pending
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '0')
  assert.equal(current.lastSubmittedQuantity, undefined)
  assert.equal(handlers.returnReadPending.value, false)
  assert.equal(handlers.isSubmitBlocked.value, false)
})

test('切回生产页统一核对本人和组长待办，没有待办也要撤掉已驳回的工序数量', async () => {
  const { ctx, current, read, handlers } = returnFixture()
  ctx.currentLoginUserId.value = 7
  const calls = []
  ctx.myHandoffs = async () => { calls.push('leader'); return [] }
  ctx.listOwnReturns = async type => { calls.push(type); return [] }
  read.resolve([{ ...current, submittedQuantity: 0 }])
  await handlers.loadLeaderReturns('refresh')
  assert.deepEqual(calls.sort(), ['PRODUCTION', 'leader'])
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '0')
  assert.equal(handlers.showingProductionReturn.value, false)
  assert.equal(handlers.isSubmitBlocked.value, false)
})

test('切换工序和后台核对时正式提交保持图标和亮度，但不能点击', () => {
  const { ctx, handlers } = returnFixture()
  const button = template.content.match(/<button\s+v-else\s+class="frontline-production-submit-button submit-btn"[^>]*data-production-submit-open-confirmation[\s\S]*?<\/button>/)[0]
  const render = require('vue').compile(button.replace('v-else', ''))
  const style = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/frontlineFixedTemplate.scss'), 'utf8')
  assert.match(style, /\.frontline-production-submit-button\s*\{[^{}]+&:disabled\s*\{[^{}]*\}\s*&:disabled:not\(\[aria-busy='true'\]\)\s*\{\s*opacity: 0\.48;/)
  for (const phase of ['ready', 'loadingEmployees', 'loadingTemplate', 'background', 'ready']) {
    ctx.deviceState.loadingEmployees = phase === 'loadingEmployees'
    ctx.deviceState.loadingTemplate = phase === 'loadingTemplate'
    handlers.returnReadMode.value = phase === 'background' ? 'background' : undefined
    const node = render({
      isSubmitBlocked: handlers.isSubmitBlocked.value, productionProcessLoading: handlers.productionProcessLoading.value,
      returnReadPending: handlers.returnReadPending.value, payloadLoading: false, submitConfirmationOpen: false
    }, [])
    assert.equal(node.props.disabled, phase !== 'ready')
    assert.equal(node.props['aria-busy'], phase !== 'ready')
    assert.equal(node.props['aria-label'], '正式提交')
    assert.equal(node.children.length, 1)
    assert.equal(node.children[0].children[0].type, 'svg')
  }
})

test('撤回批准后整改不能另报一笔，但仍可切换其他工序；签名、提交和订单加载锁定导航', () => {
  const { ctx, handlers } = returnFixture()
  for (const flag of ['loadingEmployees', 'loadingTemplate']) {
    ctx.deviceState[flag] = true
    assert.equal(handlers.isProductionProcessNavigationBlocked.value, false)
    assert.equal(handlers.isSubmitBlocked.value, true)
    ctx.deviceState[flag] = false
  }
  for (const record of [{ own: {} }, { leader: {} }]) {
    ctx.pendingProductionReturn.value = record
    assert.equal(handlers.isProductionProcessNavigationBlocked.value, false)
    assert.equal(handlers.isSubmitBlocked.value, true)
  }
  ctx.isProductionEmployeeSwitchLocked.value = true
  assert.equal(handlers.isProductionProcessNavigationBlocked.value, true)
  ctx.isProductionEmployeeSwitchLocked.value = false
  ctx.deviceState.loadingProcesses = true
  assert.equal(handlers.isProductionProcessNavigationBlocked.value, true)
})

test('切回生产页后核对失败时明确报错，不允许按原数量提交', async () => {
  const { ctx, read, started, handlers } = returnFixture()
  const pending = handlers.loadLeaderReturns('refresh')
  await started.promise
  read.reject(new Error('读取超时'))
  await pending
  assert.equal(handlers.showReturnReadNotice.value, true)
  assert.match(ctx.returnReadError.value, /读取超时/)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '')
  assert.equal(handlers.isSubmitBlocked.value, true)
})

for (const own of [false, true]) test(`整改后待办为空时仍核对工序和物料累计量：${own ? '本人退回' : '班长退回'}`, async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  if (own) {
    ctx.leaderReturnScope.value = undefined
    handlers.handleOwnReturnCorrected()
  } else handlers.handleLeaderReturnCorrected()
  await started.promise
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '')
  assert.equal(handlers.showReturnReadNotice.value, true)
  const previous = own ? 500 : 0
  read.resolve([{ ...current, submittedQuantity: previous, outputSubmittedQuantities: { 5: previous, 6: previous }, totalLossQuantity: 0 }])
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(ctx.returnReadError.value, '')
  assert.equal(handlers.returnReadPending.value, false)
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
  assert.equal(handlers.showReturnReadNotice.value, true)
  const retry = handlers.loadLeaderReturns('refresh')
  assert.equal(handlers.showReturnReadNotice.value, true)
  await retry
  assert.equal(handlers.showReturnReadNotice.value, false)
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
  assert.equal(handlers.returnReadPending.value, false)
})

test('进入撤回批准整改时先核对工序数量，再展示原报工明细', async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  const task = { id: '42', sourceId: 6, roundId: 7, approvalWithdrawn: true }
  const record = { task, event: { id: 6, outputQuantity: 100, submissionReviewedAt: 1000 } }
  Object.assign(ctx, {
    myHandoffs: async () => [task], isProductionReturnTask: () => true,
    getTeamLeaderSubmissionDetail: async () => record.event, matchProductionReturn: () => record,
    handoffNavigationContext: async () => ({ current: true, processable: true, profileLeaderCorrection: true, task }),
    configuredDefectReasons: { value: [] }, createReturnDraft() {}
  })
  const pending = handlers.loadLeaderReturns()
  await started.promise
  assert.equal(ctx.pendingProductionReturn.value, undefined)
  read.resolve([{ ...current, submittedQuantity: 0, outputSubmittedQuantities: { 5: 0, 6: 0 } }])
  await pending
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '0')
  assert.equal(handlers.selectedLeaderReturn.value, record)
  assert.equal(record.event.outputQuantity, 100)
})

test('回到可见生产页时重新读取累计量，后台、整改弹窗和检验页不打断操作', async () => {
  const { ctx, current, read, started, handlers } = returnFixture()
  const { ref } = require('vue')
  let requests = 0
  Object.assign(ctx, {
    route: { path: '/production' }, frontlinePagePath: '/production', document: { visibilityState: 'hidden' },
    isPqcMode: ref(false), hasInitialHandoffQuery: ref(false), frontlineInitializing: ref(false),
    activePicker: ref(), productionSubmitReadPending: ref(false),
    myHandoffs: async () => { requests++; return [] }
  })
  handlers.refreshProductionReturnsOnFocus()
  ctx.document.visibilityState = 'visible'
  for (const flag of [ctx.isProductionEmployeeSwitchLocked, ctx.isPqcMode, ctx.productionSubmitReadPending]) {
    flag.value = true
    handlers.refreshProductionReturnsOnFocus()
    flag.value = false
  }
  assert.equal(requests, 0)
  handlers.refreshProductionReturnsOnFocus()
  await started.promise
  assert.equal(handlers.showReturnReadNotice.value, false)
  assert.equal(handlers.isSubmitBlocked.value, true)
  assert.equal(handlers.isProductionProcessNavigationBlocked.value, false)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '99')
  read.resolve([{ ...current, submittedQuantity: 110, outputSubmittedQuantities: { 5: 110, 6: 110 }, lastOutputQuantities: { 5: 10, 6: 11 } }])
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(requests, 1)
  assert.equal(handlers.returnReadPending.value, false)
  assert.equal(handlers.isSubmitBlocked.value, false)
  assert.equal(handlers.selectedProductionProcessSubmittedQuantityLabel.value, '110')
  assert.equal(current.outputSubmittedQuantities[6], 110)
  assert.equal(current.lastOutputQuantities[6], 11)
})

function setupOrderPool(ctx, orders) {
  const { ref } = require('vue')
  const selected = []
  Object.assign(ctx, {
    hasInitialHandoffQuery: ref(false), activePicker: ref(), frontlineInitializing: ref(false),
    frontlineErrorMessage: ref(''), employeeTemplateCode: ref('previous'),
    context: { workOrderId: 101, routeId: 2, routeProcessId: 3, processId: 4, actualEmployeeId: 7 },
    quantityDraftId: ref(13), quantityDraftMessage: ref('旧草稿'),
    handleSelectActiveOrder: async order => { selected.push(order.activeOrderId); ctx.deviceState.selectedActiveOrder = order }
  })
  ctx.productionSubmitContextKey ??= () => 'context'
  ctx.productionSubmitReceipts ??= new Map()
  Object.assign(ctx.deviceState, {
    productionActiveOrdersLoaded: true, activeOrderOptions: [ctx.deviceState.selectedActiveOrder],
    productionProcessOptions: [ctx.deviceState.selectedProcess], processOptions: [ctx.deviceState.selectedProcess],
    runtimeConfig: {}, template: {}, employeeOptions: [ctx.deviceState.selectedEmployee]
  })
  ctx.ProFeedbackApi.getFrontlineProductionActiveOrders = async () => orders
  return selected
}

for (const cause of ['原工序消失', '原活跃订单已放行']) test(`${cause}：按实时顺序选择第一条可填订单，不回写旧工序`, async () => {
  const { ctx, handlers, read } = returnFixture()
  const selected = setupOrderPool(ctx, [{ activeOrderId: 8, readBlocked: true }, { activeOrderId: 7 }, { activeOrderId: 6 }])
  const pending = handlers.loadLeaderReturns('refresh')
  if (cause === '原工序消失') read.resolve([])
  else read.reject(Object.assign(Error('活跃订单不存在'), { code: 1040760306 }))
  await pending
  assert.deepEqual(selected, [7])
  assert.equal(ctx.returnReadError.value, '')
  assert.equal(ctx.deviceState.selectedProcess, undefined)
  assert.equal(ctx.quantityDraftId.value, undefined)
  assert.equal(handlers.showProductionOrderPoolNotice.value, false)
})

test('最后一单离池清空旧表单，显示没有活跃订单；再次刷新可载入新订单', async () => {
  const { ctx, handlers, read } = returnFixture()
  const selected = setupOrderPool(ctx, [])
  read.resolve([])
  await handlers.loadLeaderReturns('refresh')
  for (const key of ['selectedActiveOrder', 'selectedProcess', 'selectedEmployee', 'template', 'runtimeConfig']) {
    assert.equal(ctx.deviceState[key], undefined)
  }
  for (const key of ['processOptions', 'productionProcessOptions', 'employeeOptions']) assert.equal(ctx.deviceState[key].length, 0)
  assert.ok(Object.values(ctx.context).every(value => value === undefined))
  assert.equal(handlers.showReturnReadNotice.value, false)
  assert.equal(handlers.showProductionOrderPoolNotice.value, true)
  assert.equal(handlers.productionOrderPoolNotice.value, '没有活跃订单')
  assert.match(template.content, /v-else-if="showProductionOrderPoolNotice"[\s\S]*?{{ productionOrderPoolNotice }}[\s\S]*?刷新订单/)
  ctx.productionSubmitGuard.capture = () => () => true
  ctx.ProFeedbackApi.getFrontlineProductionActiveOrders = async () => [{ activeOrderId: 9 }]
  await handlers.loadLeaderReturns('refresh')
  assert.deepEqual(selected, [9])
  assert.equal(handlers.showProductionOrderPoolNotice.value, false)
})

test('订单仍活跃时不掩盖工序异常，订单池查询失败也不能当作空池', async () => {
  const { ctx, handlers, read, current } = returnFixture()
  const selected = setupOrderPool(ctx, [{ activeOrderId: 1 }, { activeOrderId: 2 }])
  read.resolve([])
  await handlers.loadLeaderReturns('refresh')
  assert.match(ctx.returnReadError.value, /找不到当前工序/)
  ctx.ProFeedbackApi.getFrontlineProductionActiveOrders = async () => { throw Error('查询超时') }
  await handlers.loadLeaderReturns('refresh')
  assert.match(ctx.returnReadError.value, /查询超时/)
  assert.equal(ctx.deviceState.selectedProcess, current)
  assert.deepEqual(selected, [])
})

test('查询订单池期间手动换单，过期结果不能接管新订单', async () => {
  const { ctx, handlers, read } = returnFixture()
  const pool = deferred(), started = deferred()
  const selected = setupOrderPool(ctx, [])
  ctx.ProFeedbackApi.getFrontlineProductionActiveOrders = () => { started.resolve(); return pool.promise }
  read.resolve([])
  const pending = handlers.loadLeaderReturns('refresh')
  await started.promise
  ctx.deviceState.selectedActiveOrder = { activeOrderId: 11 }
  ctx.deviceState.selectedProcess = { activeOrderId: 11, routeProcessId: 12 }
  pool.resolve([{ activeOrderId: 10 }])
  await pending
  assert.equal(ctx.deviceState.selectedActiveOrder.activeOrderId, 11)
  assert.deepEqual(selected, [])
})

test('正式提交成功后订单离池，结清原回执，不重复报工', async () => {
  const { ctx, read, posts, errors, started, resets } = fixture()
  const selected = setupOrderPool(ctx, [{ activeOrderId: 2 }])
  const pending = ctx.handlers.handleProductionFormalSubmit()
  await started.promise
  read.resolve([])
  await pending
  assert.deepEqual(errors, [])
  assert.deepEqual(selected, [2])
  assert.equal(posts(), 1)
  assert.equal(resets(), 1)
  assert.equal(ctx.productionSubmitReadPending.value, false)
  assert.equal(ctx.deviceState.loadingProcesses, false)
})

test('首次进入须等订单池确认，区分空池和有订单但不可填写', () => {
  const { ctx, handlers } = returnFixture()
  setupOrderPool(ctx, [])
  Object.assign(ctx.deviceState, { productionActiveOrdersLoaded: false, activeOrderOptions: [], selectedActiveOrder: undefined })
  assert.equal(handlers.showProductionOrderPoolNotice.value, false)
  ctx.deviceState.productionActiveOrdersLoaded = true
  assert.equal(handlers.showProductionOrderPoolNotice.value, true)
  assert.equal(handlers.productionOrderPoolNotice.value, '没有活跃订单')
  ctx.deviceState.activeOrderOptions = [{ activeOrderId: 2, readBlocked: true, readBlockReason: '缺少产品资料' }]
  assert.equal(handlers.productionOrderPoolNotice.value, '缺少产品资料')
})

test('指定交接只允许原订单，不自动改成其他订单', async () => {
  const { ctx, handlers, read } = returnFixture()
  const selected = setupOrderPool(ctx, [{ activeOrderId: 2 }])
  ctx.hasInitialHandoffQuery.value = true
  read.resolve([])
  await handlers.loadLeaderReturns('refresh')
  assert.match(ctx.returnReadError.value, /找不到当前工序/)
  assert.deepEqual(selected, [])
})


test('本人撤回批准待办按原工序、员工和订单自动逐笔整改，成功即隐藏，最后一笔完成后可正常报工', async () => {
  const { ctx, current, read, handlers } = returnFixture()
  ctx.currentLoginUserId.value = 7
  ctx.checkPermi = () => false
  const first = { ...ctx.leaderReturnScope.value, returnTaskId: '1900000000000000001', rejectedAt: 1000, approvalWithdrawn: true }
  const second = { ...first, returnTaskId: '1900000000000000002', rejectedAt: 2000 }
  let rows = [{ ...first, approvalWithdrawn: false, rejectedAt: 1 }, second, first, { ...first, actualEmployeeId: 8, rejectedAt: 200 }, { ...first, activeOrderId: 2, rejectedAt: 300 }, { ...first, routeProcessId: 4, rejectedAt: 400 }]
  ctx.listOwnReturns = async () => rows
  read.resolve([{ ...current }])
  const pending = handlers.loadLeaderReturns()
  assert.equal(handlers.isSubmitBlocked.value, true)
  await pending
  assert.equal(handlers.currentOwnReturn.value, first)
  for (const next of [second, undefined]) {
    rows = rows.filter(r => r !== handlers.currentOwnReturn.value)
    handlers.handleOwnReturnCorrected()
    assert.equal(handlers.currentOwnReturn.value, undefined)
    assert.equal(handlers.isSubmitBlocked.value, true)
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(handlers.currentOwnReturn.value, next)
    assert.equal(handlers.isSubmitBlocked.value, !!next)
  }
})

test('本人待办核对失败不开放普通提交；切换工序后旧请求不得恢复原驳回', async () => {
  const { ctx, current, handlers } = returnFixture()
  ctx.currentLoginUserId.value = 7
  ctx.listOwnReturns = async () => { throw Error('待办读取失败') }
  await handlers.loadLeaderReturns()
  assert.match(ctx.returnReadError.value, /待办读取失败/)
  assert.equal(handlers.isSubmitBlocked.value, true)
  const delayed = deferred()
  ctx.listOwnReturns = () => delayed.promise
  const pending = handlers.loadLeaderReturns()
  ctx.deviceState.selectedProcess = { ...current, routeProcessId: 9 }
  delayed.resolve([{ ...ctx.leaderReturnScope.value, returnTaskId: '9', rejectedAt: 100, approvalWithdrawn: true }])
  await pending
  assert.equal(ctx.pendingProductionReturn.value, undefined)
})


test('从原退回通知成功提交后清除退回参数，不再打开旧记录', async () => {
  const { ctx, handlers } = returnFixture()
  const targets = []
  ctx.hasReturnNotification.value = true
  ctx.frontlinePagePath = '/production'
  ctx.router = { replace: async location => { targets.push(location) } }
  await handlers.handleOwnReturnCorrected()
  assert.equal(targets.length, 1)
  assert.equal(targets[0].path, '/production')
  assert.deepEqual(Object.keys(targets[0].query), [])
  assert.equal(handlers.returnReadPending.value, false)
})
