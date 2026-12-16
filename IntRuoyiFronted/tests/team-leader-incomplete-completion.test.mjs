import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { parse, compileTemplate } from 'vue/compiler-sfc'
const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: 'Leader.vue', id: 'leader' }).errors, [])
const names = ['canApplyActiveOrderRelease', 'submitActiveOrderReleaseApplication']
const ast = ts.createSourceFile('leader.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const statements = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') + `\nObject.assign(globalThis, { ${names.join(',')} })`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
function harness(action) {
  const sent = [], dialogs = [], errors = []
  const c = {
    handoffReadOnly: { value: false }, activeOrderTestResetSubmitting: { value: false }, releaseApplicationSubmittingId: {}, releaseApplicationLocks: new Map(),
    releaseApplicationBlockers: {}, releaseApplicationErrorMessage: {}, releaseApplicationErrorOrder: {}, releaseApplicationUncertainMessage: {},
    leaderReleaseGuard: { invalidate() {}, capture: () => () => true }, requireWritableHandoff: () => true,
    isActiveOrderReleaseApplicationLocked: () => false, isActiveOrderProgressComplete: n => Number(n) >= 100,
    resolveActiveOrderReleaseApplyDisabledReason: () => 'blocked',
    freezeActiveOrderReleaseRequest: row => ({ rowId: row.id, activeOrderId: String(row.id), idempotencyKey: 'request' }),
    h: (tag, props, children) => ({ tag, props, children }), formatActiveOrderProgressPercent: n => `${n}%`,
    ElMessageBox: { confirm: async (...args) => { dialogs.push(args); if (action) throw action } },
    ElMessage: { error: m => errors.push(m), warning: m => errors.push(m) },
    applyTeamLeaderActiveOrderRelease: async data => { sent.push(data); throw new Error('stop after request') },
    approvalInvalidation: { syncSession: () => ({ key: 'session' }) }, isActiveOrderReleaseTransportTimeout: () => false,
    resolveActiveOrderReleaseFailure: () => undefined, resolveErrorMessage: e => e.message
  }
  runInNewContext(code, c)
  return { c, sent, dialogs, errors }
}
const row = (p=90,q=100) => ({ id:81, workOrderCode:'ORDER-1000', version:2, productionProgressPercent:p, inspectionProgressPercent:q, formalProductionReviewComplete:p>=100&&q>=100 })
for (const [p,q] of [[7.1,0],[0,0],[90,100],[100,90],[90,90],[100,100]]) {
  test(`progress ${p}/${q}: confirm then submit`, async () => {
    const h=harness(), order=row(p,q)
    assert.equal(h.c.canApplyActiveOrderRelease(order),true)
    await h.c.submitActiveOrderReleaseApplication(order)
    assert.equal(h.dialogs.length,1); assert.equal(h.sent.length,1)
    assert.equal(h.sent[0].confirmIncompleteProgress,p<100||q<100)
    assert.equal(h.dialogs[0][1],p<100||q<100 ? '确认完工' : '提交生产放行申请')
    if(p<100||q<100) { const text=JSON.stringify(h.dialogs[0][0]); assert.ok(text.includes(`${p}%`)&&text.includes(`${q}%`)) }
  })
}
test('fully reported but unapproved order still requires incomplete progress confirmation', async () => {
  const h = harness()
  await h.c.submitActiveOrderReleaseApplication({ ...row(0, 100), reportedProductionProgressPercent: 100 })
  assert.equal(h.sent[0].confirmIncompleteProgress, true)
  assert.equal(h.dialogs[0][1], '确认完工')
  const metrics = h.dialogs[0][0].children[1].children
  assert.equal(metrics[0].children[0].children, '生产进度（已批准）')
  assert.equal(metrics[0].children[1].children, '0%')
})
for(const action of ['cancel','close']) test(`${action} sends nothing`,async()=>{
  const h=harness(action); await h.c.submitActiveOrderReleaseApplication(row()); assert.equal(h.sent.length,0); assert.equal(h.c.releaseApplicationLocks.size,0)
})
test('formal review, abnormal, read and application guards remain effective',()=>{
  const h=harness()
  for(const patch of [{abnormal:true},{readBlocked:true},{releaseApplyBlockReason:'missing source'},{releaseApplicationStatus:'PQC_RELEASE_PENDING'}]) assert.equal(h.c.canApplyActiveOrderRelease({...row(),...patch}),false)
  h.c.handoffReadOnly.value=true; assert.equal(h.c.canApplyActiveOrderRelease(row()),false)
})
