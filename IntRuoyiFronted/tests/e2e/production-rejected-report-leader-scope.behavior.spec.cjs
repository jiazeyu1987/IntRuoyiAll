const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { test } = require('node:test')

const sourcePath = path.resolve(__dirname, '../../src/views/mes/pro/feedback/productionRejectedReport.ts')
const source = fs.readFileSync(sourcePath, 'utf8')
const compiled = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const evaluatedModule = { exports: {} }
vm.runInNewContext(compiled, {
  module: evaluatedModule,
  exports: evaluatedModule.exports,
  require(id) {
    if (id === '@/utils/formatTime') return require('./production-return-time.cjs')
    if (id === '@/utils/exactJavaLong') {
      return { requireExactJavaLong(value, label) {
        const identity = String(value)
        if (!/^[1-9]\d*$/.test(identity)) throw new Error(`缺少有效${label}。`)
        return identity
      } }
    }
    throw new Error(`Unexpected module: ${id}`)
  }
})
const { isProductionReturnTask, matchProductionReturn } = evaluatedModule.exports

const lookupScope = {
  actualEmployeeId: 52,
  identityDomain: 'SYSTEM_USER',
  leaderId: 80,
  activeOrderId: 100,
  workOrderId: 200,
  routeId: 300,
  routeProcessId: 400,
  processId: 500
}
const rejectedTask = {
  id: '9001',
  taskType: 'PRODUCTION_REVIEW',
  sourceType: 'PROCESS_POOL_EVENT_REJECTED_REVIEW',
  status: 'TODO',
  notificationOnly: false,
  activeOrderId: 100,
  workOrderId: 200,
  routeProcessId: 400,
  sourceId: 600,
  roundId: 700
}
const rejectedEvent = {
  id: 600,
  actualEmployeeUserId: 52,
  originalPayloadJson: JSON.stringify({ activeOrderId: 100, signatureIdentityDomain: 'SYSTEM_USER' }),
  expectedReviews: [{ eventId: 600, reviewId: 700, reviewStatus: 'REJECTED' }],
  workOrderId: 200,
  routeId: 300,
  routeProcessId: 400,
  processId: 500,
  submissionReviewLeaderUserId: 80,
  submissionReviewStatus: 'REJECTED',
  released: false,
  reportAllocations: [],
  temporaryFrozen: false,
  nonconformanceReviewPending: false
}

test('当前员工与原签名身份相符时，按原订单、工序和复核轮次展示退回待办', () => {
  assert.equal(isProductionReturnTask(rejectedTask, lookupScope), true)
  const record = matchProductionReturn(rejectedTask, rejectedEvent, lookupScope)
  assert.ok(record)
  assert.equal(record.scope.actualEmployeeId, 52)
  assert.equal(record.scope.identityDomain, 'SYSTEM_USER')
  assert.equal(record.scope.leaderId, 80)
})

test('同一工序的其他员工和编号相同的另一类身份都不能显示原报工', () => {
  assert.equal(matchProductionReturn(rejectedTask, rejectedEvent, { ...lookupScope, actualEmployeeId: 53 }), undefined)
  const profile = { ...lookupScope, identityDomain: 'MES_EMPLOYEE_PROFILE' }
  assert.equal(matchProductionReturn(rejectedTask, rejectedEvent, profile), undefined)
  const profileEvent = { ...rejectedEvent, originalPayloadJson: JSON.stringify({ activeOrderId: 100, signatureIdentityDomain: profile.identityDomain }) }
  assert.ok(matchProductionReturn(rejectedTask, profileEvent, profile))
})

test('驳回轮次变化时不展示旧整改记录', () => {
  const changedEvent = {
    ...rejectedEvent,
    expectedReviews: [{ eventId: 600, reviewId: 701, reviewStatus: 'REJECTED' }]
  }
  assert.throws(() => matchProductionReturn(rejectedTask, changedEvent, lookupScope), /复核轮次不一致/)
})


test('班长与本人待办混排仍取最早一笔，同一时间不丢失长编号精度', () => {
  const first = evaluatedModule.exports.firstProductionReturn
  const record = { task: { id: '1900000000000000002' }, event: { submissionReviewedAt: 2000 } }
  const own = { ...lookupScope, returnTaskId: '1900000000000000001', rejectedAt: '2000' }
  assert.equal(first(lookupScope, [record], [own]).own, own)
  assert.equal(first(lookupScope, [record], [{ ...own, rejectedAt: 3000 }]).leader, record)
  assert.equal(first({ ...lookupScope, identityDomain: 'MES_EMPLOYEE_PROFILE' }, [], [own]), undefined)
  assert.throws(() => first(lookupScope, [], [{ ...own, processId: 100 }]), /不一致/)
  assert.throws(() => first(lookupScope, [], [{ ...own, rejectedAt: '' }]), /时间无效/)
})
