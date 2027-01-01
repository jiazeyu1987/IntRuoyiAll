const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const start = source.indexOf('const submitActiveOrderReleaseApplication =')
const end = source.indexOf('\nconst submitActiveOrderVersionUpgrade', start)
assert.ok(start > 0 && end > start)
const resolver = source.slice(source.indexOf('const resolveActiveOrderReleaseFailure ='),
  source.indexOf('const isActiveOrderReleaseTransportTimeout ='))
const handler = ts.transpileModule(resolver + source.slice(start, end), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText
const ref = value => ({ value })
const { toChineseErrorMessage } = require('../helpers/load-chinese-errors.cjs')()
const errorResolver = source.slice(source.indexOf('const resolveErrorMessage ='), source.indexOf('const normalizePositiveNumber ='))

function harness(failure) {
  let writes = 0
  const errors = [], successes = []
  const context = {
    requireWritableHandoff: () => true,
    activeOrderTestResetSubmitting: ref(false), releaseApplicationSubmittingId: ref(undefined),
    releaseApplicationErrorMessage: ref('上次错误'),
    releaseApplicationErrorOrder: ref(undefined), releaseApplicationUncertainMessage: ref(''),
    releaseApplicationLocks: new Map(),
    leaderReleaseGuard: { invalidate() {}, capture: () => () => true },
    canApplyActiveOrderRelease: () => true, isActiveOrderReleaseApplicationLocked: () => false,
    isActiveOrderProgressComplete: value => Number(value) >= 100,
    formatActiveOrderProgressPercent: value => `${Number(value) || 0}%`,
    freezeActiveOrderReleaseRequest: row => ({ rowId: row.id, activeOrderId: String(row.id) }),
    h: (tag, ...args) => args.at(-1), ElMessageBox: { confirm: async () => {} },
    ElMessage: { error: value => errors.push(value), success: value => successes.push(value) },
    ActiveOrderCompletionExceptions: 'active-order-completion-exceptions',
    getTeamLeaderActiveOrderCompletionExceptions: async () => ({ orderExceptions: [] }),
    applyTeamLeaderActiveOrderRelease: async () => { writes++; throw failure },
    approvalInvalidation: { syncSession: () => ({ key: 'session' }) },
    isActiveOrderReleaseTransportTimeout: () => false,
    Error, toChineseErrorMessage
  }
  vm.createContext(context)
  vm.runInContext(ts.transpile(errorResolver, { target: ts.ScriptTarget.ES2022 }) + handler + '\nglobalThis.run = submitActiveOrderReleaseApplication', context)
  return { context, errors, successes, get writes() { return writes } }
}

for (const structured of [false, true]) {
  test(`${structured ? 'structured' : 'ordinary'} rejection remains visible with its order and never reports success`, async () => {
    const blocker = { blockerType: 'MATERIAL', objectType: 'ACTIVE_ORDER', reason: '补料单物料尚未关联所属工序', suggestion: '请打开订单详情签名关联' }
    const failure = Object.assign(new Error('申请被拒绝'), structured ? { details: { blockers: [blocker] } } : {})
    const h = harness(failure)
    const row = { id: 1009200589, workOrderCode: 'TEST-RELEASE-001', workOrderId: '30', routeId: '40', routeVersionId: '50', version: 1 }
    await h.context.run(row)
    assert.equal(h.context.releaseApplicationErrorMessage.value, structured ? `${blocker.reason}；${blocker.suggestion}` : failure.message)
    assert.deepEqual({ ...h.context.releaseApplicationErrorOrder.value }, row)
    row.workOrderCode = 'ANOTHER-ORDER'
    assert.equal(h.context.releaseApplicationErrorOrder.value.workOrderCode, 'TEST-RELEASE-001')
    assert.equal(h.context.releaseApplicationSubmittingId.value, undefined)
    assert.equal(h.context.releaseApplicationLocks.has(row.id), false)
    assert.equal(h.errors.length, structured ? 0 : 1)
    assert.equal(h.successes.length, 0)
    assert.equal(h.writes, 1)
  })
}

test('show just the next missing report, then the next outstanding issue after each retry', async () => {
  const issue = (fieldCode, suggestion) => ({
    blockerType: 'PRODUCTION_PROGRESS_NOT_COMPLETED', objectType: 'ACTIVE_ORDER',
    fieldCode, reason: '生产复核校验未通过', suggestion
  })
  const zero = issue('PRODUCTION_COMPLETION', '“清洗工序”的完成数量为 0，请在“报工管理”中核对各物料的产出数量。')
  const first = issue('PRODUCTION_REPORT_REQUIRED', '请先填写“单包装工序”的报工记录。')
  const second = issue('PRODUCTION_REPORT_REQUIRED', '请先填写“中包装工序”的报工记录。')
  const details = { blockers: [zero, first, second] }
  const h = harness({ details })
  const row = { id: 112, workOrderCode: 'MO-001', productionProgressPercent: 66.7, inspectionProgressPercent: 100 }
  for (const next of [first, second, zero]) {
    await h.context.run(row)
    assert.equal(h.context.releaseApplicationErrorMessage.value, next.suggestion)
    details.blockers = details.blockers.filter(item => item !== next)
  }
  assert.equal(h.errors.length, 0, 'no duplicate toast')
  assert.equal(h.writes, 3)
  assert.equal(h.successes.length, 0)
})

test('persistent feedback can be dismissed and clears its message for the next error', () => {
  const panel = source.slice(source.indexOf('v-if="releaseApplicationErrorMessage"'),
    source.indexOf('table-key="mes.processPool.teamLeader.activeOrders"'))
  assert.match(panel, /:closable="true"/)
  assert.match(panel, /@close="releaseApplicationErrorMessage = ''"/)
  assert.match(panel, /订单号：\{\{ releaseApplicationErrorOrder\.workOrderCode \}\}/)
  assert.doesNotMatch(panel, /openActiveOrderSubmissionDetail|查看订单详情并处理缺项/)
})

test('missing pick list keeps the order number and actionable business instruction without integration terms', async () => {
  const message = '当前系统缺少生产订单(MO-001)对应的领料单,请在确保ERP里存在然后在系统里进行同步'
  const h = harness(new Error(message))
  await h.context.run({ id: 1009200589, workOrderId: '30', routeId: '40', routeVersionId: '50', version: 1 })
  const expected = '当前系统缺少生产订单(MO-001)对应的领料单,请确认原领料单存在后重新获取'
  assert.equal(h.context.releaseApplicationErrorMessage.value, expected)
  assert.equal(h.errors[0], expected)
  assert.doesNotMatch(h.errors[0], /ERP|金蝶|同步/)
  assert.equal(h.successes.length, 0)
})

test('无报工、无检验时可人工确认带异常申请，不补写数量、签名、批号或模拟确认', async () => {
  const h = harness()
  const row = { id: 110, workOrderCode: 'MO-110', batchCode: 'LOT-1', productionProgressPercent: 0, inspectionProgressPercent: 0 }
  const pending = { code: 'LOSS_SOURCE_NOT_FORMED', message: '清洗缺少报工，损耗待核实' }
  h.context.getTeamLeaderActiveOrderCompletionExceptions = async () => ({ orderExceptions: [pending], lossBlockers: [] })
  let button, payload
  h.context.ElMessageBox.confirm = async (body, title, options) => {
    assert.equal(body[0].join(''), '订单号MO-110')
    assert.equal(body[1].join(''), '批次号LOT-1')
    assert.doesNotMatch(body.flat(Infinity).join(''), /申请编号|工单号/)
    button = options.confirmButtonText
  }
  h.context.applyTeamLeaderActiveOrderRelease = async data => { payload = data }
  await h.context.run(row)
  assert.equal(button, '确认完工')
  assert.equal(payload.confirmIncompleteProgress, true)
  assert.deepEqual(Object.keys(payload).sort(), ['activeOrderId', 'applyRemark', 'confirmIncompleteProgress', 'idempotencyKey'])
  assert.deepEqual(h.errors, [])
  payload = undefined
  h.context.ElMessageBox.confirm = async () => { throw 'cancel' }
  await h.context.run(row)
  assert.equal(payload, undefined)
  h.context.ElMessageBox.confirm = async () => { row.batchCode = 'LOT-2' }
  await h.context.run(row)
  assert.equal(payload, undefined)
})

test('签名归属错误仍在确认前拦截，不能因同时存在缺失工序而放行', async () => {
  const h = harness()
  h.context.getTeamLeaderActiveOrderCompletionExceptions = async () => ({
    orderExceptions: [{ code: 'LOSS_SOURCE_NOT_FORMED', message: '包装缺少报工' }],
    lossBlockers: [{ code: 'PRODUCTION_SIGNATURE_REQUIRED', message: '清洗签名归属错误' }]
  })
  let title, confirmed = false
  h.context.ElMessageBox.alert = async (_, text) => { title = text }
  h.context.ElMessageBox.confirm = async () => { confirmed = true }
  await h.context.run({ id: 111, batchCode: 'LOT-1', workOrderCode: 'MO-002' })
  assert.equal(title, '请先核实损耗来源')
  assert.equal(confirmed, false)
  assert.equal(h.writes, 0)
  assert.equal(h.context.releaseApplicationSubmittingId.value, undefined)
})
