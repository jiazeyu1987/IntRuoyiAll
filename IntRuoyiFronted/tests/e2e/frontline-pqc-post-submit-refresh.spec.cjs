const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const source = parse(fs.readFileSync(require('node:path').join(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
function declaration(name) {
  for (const statement of ast.statements) {
    if (!ts.isVariableStatement(statement)) continue
    const found = statement.declarationList.declarations.find(d => d.name.getText(ast) === name)
    if (found) return `const ${found.getText(ast)};`
  }
  throw new Error(`Missing ${name}`)
}
const names = ['handleConfirmPqcSubmit', 'handleSelectProcess', 'handleSelectActiveOrder']
const code = ts.transpileModule(names.map(declaration).join('\n') + '\nglobalThis.handlers = { handleConfirmPqcSubmit, handleSelectProcess, handleSelectActiveOrder };', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function deferred() { let resolve, reject; const promise = new Promise((a,b) => { resolve=a; reject=b }); return { promise, resolve, reject } }
function fixture() {
  const get = deferred(), started = deferred(), errors = []
  const ref = value => ({ value })
  const process = { regulationVersionId: 1, qaProcessId: 2, pqcTaskOptions: [{ pqcTaskId: 3 }] }
  const ctx = { console, processSelectionRequestId: 0, isPqcMode: ref(true), pqcPostSubmitRefreshing: ref(false), hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false), payloadLoading: ref(false), pqcSubmitResultUncertain: ref(false), pqcSignatureCredentialType: ref('PIN'), pqcSignaturePassword: ref('888888'), pqcActionInProgress: ref(false), pqcSubmitGuard: { capture: () => () => true }, approvalInvalidation: { syncSession: () => ({ key:'session' }), captureHandoffSourceSuccess: () => ({session:{key:'session'}}), publishEdhrSuccess() {} }, assertPqcFormalSubmissionReady() {}, assertPqcSignatureAndQuantityReady() {}, assertPqcCurrentProcessAllMethodSubmissionReady() {}, cloneDeep: x => structuredClone(x), buildPqcInspectionSubmitPayloads: () => [{activeOrderId:1,pqcTaskId:3}], pqcMethodKey: () => 'method', pqcMethodWrites: new Set(), pqcUncertainMethods: new Set(), pqcMethodReceipts: new Map(), deviceState: { selectedActiveOrder:{activeOrderId:1}, selectedProcess:process }, isFrontlinePqcProcess: () => true, ProFeedbackApi: { submitFrontlinePqcInspection: async () => ({pqcEventId:4}), getPqcProcesses: () => {started.resolve(); return get.promise} }, clearFrontlineError() {}, message: {success(){}}, resetPqcSubmissionDrafts() {}, currentLoginUserId:ref(1), applyPqcTaskSnapshotToDraft(p) {ctx.applied=p}, route:{query:{}}, showFrontlineError: e => errors.push(String(e)), resolveErrorMessage: e => e.message }
  vm.runInNewContext(code, ctx)
  return {ctx,get,started,errors,process}
}
for (const fail of [false,true]) test(`PQC post-submit refresh ${fail ? 'failure' : 'success'} holds navigation and submit lock`, async () => {
  const f=fixture(), {ctx}=f
  const submission=ctx.handlers.handleConfirmPqcSubmit()
  await f.started.promise
  assert.equal(ctx.pqcPostSubmitRefreshing.value,true)
  // Execute the real entry guards; any continuation would need absent dependencies and fail.
  await ctx.handlers.handleSelectProcess({qaProcessId:9})
  await ctx.handlers.handleSelectActiveOrder({activeOrderId:9})
  await ctx.handlers.handleConfirmPqcSubmit()
  assert.equal(ctx.deviceState.selectedProcess,f.process)
  assert.equal(ctx.deviceState.selectedActiveOrder.activeOrderId,1)
  assert.equal(ctx.pqcMethodReceipts.size,1)
  f.errors.length=0
  const refreshed={...f.process,pqcTaskOptions:[{pqcTaskId:3,quantitySourceEventId:4}]}
  if(fail) f.get.reject(new Error('network unavailable')); else f.get.resolve([refreshed])
  await submission
  assert.equal(ctx.pqcPostSubmitRefreshing.value,false)
  if(fail) assert.match(f.errors[0],/提交已成功.*刷新失败.*network unavailable.*请刷新订单/)
  else { assert.equal(ctx.deviceState.selectedProcess,refreshed); assert.equal(ctx.applied,refreshed); assert.equal(f.errors.length,0) }
})
