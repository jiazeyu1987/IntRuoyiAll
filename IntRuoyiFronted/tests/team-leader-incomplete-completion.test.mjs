import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { compile, createSSRApp, h as vnode } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { parse, compileTemplate } from 'vue/compiler-sfc'
const source = readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', import.meta.url), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename: 'Leader.vue', id: 'leader' }).errors, [])
const names = ['isActiveOrderReleaseApplicationLocked', 'canApplyActiveOrderRelease', 'submitActiveOrderReleaseApplication',
  'confirmSimulationCompletion', 'handleGenerateStage1Forms', 'handleSimulateStage2_5', 'handleSimulateStage1']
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
    isActiveOrderProgressComplete: n => Number(n) >= 100,
    resolveActiveOrderReleaseApplyDisabledReason: () => 'blocked',
    freezeActiveOrderReleaseRequest: row => ({ rowId: row.id, activeOrderId: String(row.id), idempotencyKey: 'request' }),
    h: (tag, props, children) => ({ tag, props, children }), formatActiveOrderProgressPercent: n => `${n}%`,
    ElMessageBox: { confirm: async (...args) => { dialogs.push(args); if (action) throw action } },
    ElMessage: { error: m => errors.push(m), warning: m => errors.push(m) },
    ActiveOrderCompletionExceptions: 'active-order-completion-exceptions',
    ActiveOrderOutputSelection: 'active-order-output-selection',
    getTeamLeaderActiveOrderCompletionExceptions: async () => ({ orderExceptions: [] }),
    applyTeamLeaderActiveOrderRelease: async data => { sent.push(data); throw new Error('stop after request') },
    approvalInvalidation: { syncSession: () => ({ key: 'session' }) }, isActiveOrderReleaseTransportTimeout: () => false,
    resolveActiveOrderReleaseFailure: () => undefined, resolveErrorMessage: e => e.message
  }
  runInNewContext(code, c)
  return { c, sent, dialogs, errors }
}
const row = (p=90,q=100) => ({ id:81, workOrderCode:'ORDER-1000', batchCode:'LOT-1000', version:2, productionProgressPercent:p, inspectionProgressPercent:q, formalProductionReviewComplete:p>=100&&q>=100 })
for (const [p,q] of [[7.1,0],[0,0],[90,100],[100,90],[90,90],[100,100]]) {
  test(`progress ${p}/${q}: confirm then submit`, async () => {
    const h=harness(), order=row(p,q)
    assert.equal(h.c.canApplyActiveOrderRelease(order),true)
    await h.c.submitActiveOrderReleaseApplication(order)
    assert.equal(h.dialogs.length,1); assert.equal(h.sent.length,1)
    assert.equal(h.dialogs[0][2].confirmButtonText, p<100||q<100 ? '确认完工' : '申请放行')
    assert.equal(h.sent[0].confirmIncompleteProgress,p<100||q<100)
    assert.equal(h.dialogs[0][1],p<100||q<100 ? '确认完工' : '提交生产放行申请')
    if(p<100||q<100) { const text=JSON.stringify(h.dialogs[0][0]); assert.ok(text.includes(`${p}%`)&&text.includes(`${q}%`)) }
  })
}
for (const p of [73.3, 100]) test(`zero completion at ${p}% requires confirmation without changing quantity`, async () => {
  for (const action of ['cancel', undefined]) {
    const h = harness(action)
    h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
      orderExceptions: [{ code: 'PRODUCTION_ZERO_CONFIRMED', message: '清洗工序原始确认数量为 0，待核实。' }]
    })
    await h.c.submitActiveOrderReleaseApplication(row(p, 100))
    assert.equal(h.dialogs[0][2].confirmButtonText, '确认异常并继续')
    const text = JSON.stringify(h.dialogs[0][0])
    assert.ok(text.includes('不会补填产量'))
    assert.equal(text.includes('生产或检验尚未全部完成'), p < 100)
    assert.equal(h.sent.length, action ? 0 : 1)
    if (!action) {
      assert.equal(h.sent[0].confirmIncompleteProgress, true)
      assert.deepEqual(Object.keys(h.sent[0]).sort(), ['activeOrderId', 'applyRemark', 'confirmIncompleteProgress', 'idempotencyKey'])
    }
  }
})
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
  for(const patch of [{batchCode:undefined},{batchCode:'  '},{abnormal:true},{readBlocked:true},{releaseApplyBlockReason:'missing source'},{releaseApplicationStatus:'PQC_RELEASE_PENDING'}]) assert.equal(h.c.canApplyActiveOrderRelease({...row(),...patch}),false)
  h.c.handoffReadOnly.value=true; assert.equal(h.c.canApplyActiveOrderRelease(row()),false)
})

test('完工和申请放行共用一次确认，异常不改变进度标志和提交参数', async () => {
  for (const progress of [90, 100]) {
    const h = harness()
    const result = { orderExceptions: [{ code: 'MATERIAL', message: '物料数量不一致' }] }
    const order = { ...row(progress, 100), id: '9007199254740993' }
    const previews = []
    h.c.getTeamLeaderActiveOrderCompletionExceptions = async id => { previews.push(id); return result }
    await h.c.submitActiveOrderReleaseApplication(order)
    assert.deepEqual(previews, [order.id])
    assert.equal(h.dialogs.length, 1)
    const [body, , options] = h.dialogs[0]
    const display = body.children.find(child => child.tag === h.c.ActiveOrderCompletionExceptions)
    assert.equal(display.props.result, result)
    assert.equal(display.props.confirming, true)
    assert.equal(options.confirmButtonText, '确认异常并继续')
    assert.equal(h.sent.length, 1)
    assert.equal(h.sent[0].activeOrderId, order.id)
    assert.equal(h.sent[0].confirmIncompleteProgress, progress < 100)
    assert.equal(h.sent[0].idempotencyKey, 'request')
    assert.equal('orderExceptions' in h.sent[0], false)
  }
})

test('异常确认取消后不写入、不留锁，再次点击重新预览', async () => {
  const h = harness('cancel')
  let reads = 0
  h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => {
    reads++
    return { orderExceptions: [{ code: 'MATERIAL', message: '用量差异' }] }
  }
  for (let i = 0; i < 2; i++) await h.c.submitActiveOrderReleaseApplication(row())
  assert.equal(reads, 2)
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationSubmittingId.value, undefined)
  assert.equal(h.c.releaseApplicationLocks.size, 0)
  assert.deepEqual(h.errors, [])
})

test('预览失败明确报错，不弹确认、不写入，可重试', async () => {
  const h = harness()
  h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => { throw Error('缺少工序记录') }
  await h.c.submitActiveOrderReleaseApplication(row())
  assert.match(h.errors[0], /完工异常预览失败.*未提交.*缺少工序记录/)
  assert.equal(h.dialogs.length, 0)
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationSubmittingId.value, undefined)
  assert.equal(h.c.releaseApplicationLocks.size, 0)
  h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({ orderExceptions: [] })
  await h.c.submitActiveOrderReleaseApplication(row())
  assert.equal(h.sent.length, 1)
})

test('预览中防止重复操作，过期结果不进入确认', async () => {
  const h = harness(), order = row()
  let resolvePreview
  const preview = new Promise(resolve => { resolvePreview = resolve })
  let reads = 0
  h.c.getTeamLeaderActiveOrderCompletionExceptions = () => { reads++; return preview }
  const pending = h.c.submitActiveOrderReleaseApplication(order)
  const repeated = h.c.submitActiveOrderReleaseApplication(order)
  order.version++
  resolvePreview({ orderExceptions: [] })
  await Promise.all([pending, repeated])
  assert.equal(reads, 1)
  assert.equal(h.dialogs.length, 0)
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationSubmittingId.value, undefined)
})

test('确认过程中订单进入只读状态不再提交', async () => {
  const h = harness()
  h.c.ElMessageBox.confirm = async () => { h.c.handoffReadOnly.value = true }
  await h.c.submitActiveOrderReleaseApplication(row())
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationSubmittingId.value, undefined)
})

test('真实完工按钮只在处理期间防重，loading 不会反锁本次确认，失败后恢复可点击', async () => {
  const template = descriptor.template.content
  const marker = template.indexOf('data-team-leader-active-order-release-apply')
  const button = compile(template.slice(template.lastIndexOf('<el-button', marker), template.indexOf('</el-button>', marker) + 12))
  const { c, dialogs, sent } = harness()
  const order = row(100, 100)
  const renderButton = async () => {
    let props
    const app = createSSRApp({
      setup: () => ({
        ...c, row: order, handoffReadOnly: c.handoffReadOnly.value,
        releaseApplicationSubmittingId: c.releaseApplicationSubmittingId.value,
        activeOrderTestResetSubmitting: c.activeOrderTestResetSubmitting.value,
        activeOrderSimulationSubmittingId: undefined
      }),
      render: button
    })
    app.directive('hasPermi', {})
    app.component('ElButton', attrs => { props = attrs; return vnode('button') })
    await renderToString(app)
    return props
  }
  let finishPreview
  c.getTeamLeaderActiveOrderCompletionExceptions = () => new Promise(resolve => { finishPreview = resolve })
  const before = await renderButton()
  assert.equal(before.disabled, false)
  assert.equal(before.loading, false)
  const pending = before.onClick()
  const busy = await renderButton()
  assert.equal(busy.disabled, true)
  assert.equal(busy.loading, true)
  finishPreview({ orderExceptions: [{ code: 'DIFF', message: '差异' }] })
  await pending
  assert.equal(dialogs.length, 1)
  assert.equal(sent.length, 1)
  const after = await renderButton()
  assert.equal(after.disabled, false)
  assert.equal(after.loading, false)
})

const packaging = { snapshotId: '9007199254740993', processName: '包装' }
const sealing = { snapshotId: 17, processName: '封箱' }
for (const [name, candidates, rework, change, expected] of [
  ['无候选继续提交', [], false, null, {}],
  ['单候选默认选中并保留长 ID', [packaging], false, null, { outputSnapshotId: packaging.snapshotId }],
  ['单候选可改为待核实', [packaging], false, [undefined, false], {}],
  ['多候选不自动选', [sealing, packaging], false, null, {}],
  ['手动选择数字 ID，非返工禁止传整单确认', [packaging, sealing], false, [17, true], { outputSnapshotId: 17 }],
  ['返工默认不传整单确认', [sealing], true, null, { outputSnapshotId: 17 }],
  ['返工勾选整单并手动选择', [sealing, packaging], true, [packaging.snapshotId, true],
    { outputSnapshotId: packaging.snapshotId, wholeOrderRework: true }],
  ['整单返工未选工序也可提交', [], true, [undefined, true], { wholeOrderRework: true }]
]) {
  test(name, async () => {
    const { c, sent } = harness()
    const result = { orderExceptions: [], outputCandidates: candidates, rework }
    c.getTeamLeaderActiveOrderCompletionExceptions = async () => result
    c.ElMessageBox.confirm = async body => {
      const { props } = body.children.find(child => child.tag === c.ActiveOrderOutputSelection)
      assert.equal(props.result, result)
      assert.equal(props.initialSnapshotId, candidates.length === 1 ? candidates[0].snapshotId : undefined)
      if (change) props.onChange(...change)
    }
    await c.submitActiveOrderReleaseApplication(row())
    assert.equal(sent.length, 1)
    const { activeOrderId, idempotencyKey, confirmIncompleteProgress, applyRemark, ...output } = sent[0]
    assert.deepEqual(output, expected)
  })
}

test('取消后重开不带上次选择，确认时订单版本变化不提交', async () => {
  const { c, sent } = harness()
  const order = row(100, 100)
  c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
    orderExceptions: [], outputCandidates: [packaging, sealing], rework: true
  })
  c.ElMessageBox.confirm = async body => {
    body.children.find(child => child.tag === c.ActiveOrderOutputSelection).props.onChange(17, true)
    throw 'cancel'
  }
  await c.submitActiveOrderReleaseApplication(order)
  c.ElMessageBox.confirm = async () => { order.version++ }
  await c.submitActiveOrderReleaseApplication(order)
  assert.equal(sent.length, 0)
  c.ElMessageBox.confirm = async () => {}
  await c.submitActiveOrderReleaseApplication(order)
  assert.equal(sent.length, 1)
  assert.equal('outputSnapshotId' in sent[0], false)
  assert.equal('wholeOrderRework' in sent[0], false)
})

test('93.3%/100%：零数量仅待确认时可继续，混有生产阻断时不显示确认且不提交', async () => {
  const h = harness(), alerts = []
  const order = row(93.3, 100)
  const result = {
    orderExceptions: [{ code: 'PRODUCTION_ZERO_CONFIRMED', message: '粗洗原始确认数量为 0，待核实' }],
    productionBlockers: [{ code: 'PRODUCTION_COMPLETION', message: '工序“粗洗”：缺少组长复核确认记录' }]
  }
  h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => result
  h.c.ElMessageBox.alert = async (...args) => { alerts.push(args) }
  await h.c.submitActiveOrderReleaseApplication(order)
  assert.equal(alerts[0][0].props.result, result)
  assert.equal(alerts[0][1], '暂不能完工')
  assert.equal(alerts[0][2].confirmButtonText, '返回核实')
  assert.equal(h.dialogs.length, 0)
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationSubmittingId.value, undefined)
  assert.equal(h.c.releaseApplicationLocks.size, 0)
  result.productionBlockers = []
  await h.c.submitActiveOrderReleaseApplication(order)
  assert.equal(h.dialogs[0][2].confirmButtonText, '确认异常并继续')
  assert.equal(h.sent.length, 1)
  assert.equal(h.sent[0].confirmIncompleteProgress, true)
})

test('预览已定位损耗来源错误，只展示原因，不能误提交', async () => {
  const h = harness(), alerts = []
  const result = { orderExceptions: [], lossBlockers: [{ code: 'LOSS_SOURCE_INVALID', message: '粗洗：签名来源归属不明' }] }
  h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => result
  h.c.ElMessageBox.alert = async (...args) => { alerts.push(args) }
  await h.c.submitActiveOrderReleaseApplication(row(100, 100))
  assert.equal(alerts.length, 1)
  assert.equal(alerts[0][0].props.result, result)
  assert.equal(alerts[0][2].confirmButtonText, '返回核实')
  assert.equal(h.dialogs.length, 0)
  assert.equal(h.sent.length, 0)
  assert.equal(h.c.releaseApplicationLocks.size, 0)
})

test('旧模拟零损耗须明确确认，取消不提交，提交只携带本次核对值', async () => {
  for (const action of ['cancel', undefined]) {
    const h = harness(action)
    const simulationLossReviewKey = 'a'.repeat(64)
    h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
      orderExceptions: [{ code: 'STAGE1_SIMULATION_ZERO_REVIEW', message: '模拟报工' }],
      simulationLossReviewKey
    })
    await h.c.submitActiveOrderReleaseApplication(row(100, 100))
    assert.equal(h.dialogs[0][2].confirmButtonText, '确认模拟零损耗并提交')
    assert.equal(h.sent.length, action ? 0 : 1)
    if (!action) assert.equal(h.sent[0].simulationLossReviewKey, simulationLossReviewKey)
    assert.equal(h.c.releaseApplicationLocks.size, 0)
  }
})

function simulationHarness(action) {
  const h = harness(action)
  Object.assign(h.c, {
    activeOrderSimulationSubmittingId: {}, requirePositiveNumber: value => value,
    canGenerateStage1Forms: () => true, loadActiveOrders: async () => {},
    simulateStage2_5BackfillBatchExecution: async data => { h.sent.push(data); return { detailPath: '/batch' } },
    simulateStage1ActiveOrderCompletion: async data => { h.sent.push(data); return data },
    assertStage1SimulationDouble100: () => {}, router: { push: async () => {} }
  })
  h.c.ElMessage.success = () => {}
  return h
}

test('重复 P1 沿用当前模拟批次，缺失原批次不得新建替换', async () => {
  const h = simulationHarness()
  const order = { ...row(100, 100), simulated: true, simulationStage: 'STAGE1' }
  await h.c.handleSimulateStage1({ ...order, simulationRunId: 'first-run' })
  await h.c.handleSimulateStage1(order)
  assert.equal(h.sent.length, 1)
  assert.equal(h.sent[0].simulationRunId, 'first-run')
  assert.match(h.errors[0], /缺少原 P1 模拟批次/)
})

for (const handler of ['handleGenerateStage1Forms', 'handleSimulateStage2_5']) {
  test(`${handler} 工序复核阻断时不进入模拟确认或提交`, async () => {
    const h = simulationHarness(), alerts = []
    h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
      orderExceptions: [], productionBlockers: [{ code: 'PRODUCTION_COMPLETION', message: '粗洗：缺少复核记录' }]
    })
    h.c.ElMessageBox.alert = async (...args) => { alerts.push(args) }
    await h.c[handler](row(100, 100))
    assert.match(alerts[0][1], /暂不能完工/)
    assert.equal(h.dialogs.length, 0)
    assert.equal(h.sent.length, 0)
    assert.deepEqual(h.errors, [])
  })

  test(`${handler} 预览后须明确确认才能传递模拟核对值`, async () => {
    for (const action of ['cancel', undefined]) {
      const h = simulationHarness(action)
      const simulationLossReviewKey = 'd'.repeat(64)
      h.c.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
        orderExceptions: [{ code: 'STAGE1_SIMULATION_ZERO_REVIEW', message: '模拟报工' }], simulationLossReviewKey
      })
      await h.c[handler](row(100, 100))
      assert.equal(h.dialogs[0][2].confirmButtonText, '确认模拟零损耗并继续')
      assert.equal(h.sent.length, action ? 0 : 1)
      if (!action) assert.equal(h.sent[0].simulationLossReviewKey, simulationLossReviewKey)
      assert.deepEqual(h.errors, [])
    }
  })
}
