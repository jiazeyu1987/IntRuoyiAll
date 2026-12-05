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
  assert.equal(c.successText.value,'员工甲提交成功')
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
