// 班长工作台组件逻辑单测。仅在内存中运行，不访问业务服务。
const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const { randomUUID } = require('node:crypto')
const { ref } = require('vue')
const { transpileModule, ScriptTarget } = require('typescript')

const page = readFileSync(join(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8')
const section = (from, to) => {
  const start = page.indexOf(`const ${from} =`)
  const end = page.indexOf(`const ${to} =`, start)
  assert.ok(start >= 0 && end > start)
  return page.slice(start, end)
}
const logic = transpileModule(
  section('disposition', 'resetAbnormalForm') + section('canApplyActiveOrderRelease', 'resolveActiveOrderReleaseApplyDisabledReason'),
  { compilerOptions: { target: ScriptTarget.ES2022 } }
).outputText

// 生产环境旧 leader_payload 没有 abnormalId，冻结对象防止本地乐观解锁。
const row = Object.freeze({ id: 11, workOrderCode: '881MO090889', batchCode: '34126020001',
  abnormal: true, activeStatus: 'ACTIVE', businessStatus: 'ACTIVE' })
const live = { activeOrderId: '11', workOrderCode: row.workOrderCode, batchCode: row.batchCode,
  abnormalId: '9007199254740993', expectedVersion: 'a'.repeat(64), abnormalDescription: 'E2E流程验证' }
function setup(overrides = {}) {
  const calls = { reads: [], writes: [], errors: [], refreshes: 0, scope: 'original' }
  const deps = {
    ref, abnormalSubmitting: ref(false), isProductionLeader: ref(true), handoffReadOnly: ref(false),
    checkPermi: () => true, isOwnedActiveOrder: () => true, isActiveOrderFrozen: () => false,
    isActiveOrderNcrClosed: () => false, requireWritableHandoff: () => true,
    activeOrderReadScope: () => calls.scope,
    getWorkOrderAbnormalDisposition: async id => { calls.reads.push(id); return live },
    closeWorkOrderAbnormal: async data => { calls.writes.push(data); return true },
    handleRefreshActiveOrders: async () => { calls.refreshes++ },
    ElMessage: { error: msg => calls.errors.push(msg), success: () => {} },
    resolveErrorMessage: error => error.message, ...overrides
  }
  const create = new Function(...Object.keys(deps), `${logic}\nreturn { openAbnormalDisposition, submitDisposition,
    disposition, closeCredential, closeRemark, canApplyActiveOrderRelease }`)
  return { ...create(...Object.values(deps)), calls }
}

test('旧汇总从实时处置详情获取异常编号，签署后只刷新一次，保留原完工限制', async () => {
  assert.match(page, /@click="openAbnormalDisposition\(row\)"/)
  assert.match(page, /\{\{ disposition\.abnormalId \}\}/)
  const vm = setup()
  await vm.openAbnormalDisposition(row)
  assert.deepEqual(vm.calls.reads, ['11'])
  assert.equal(vm.disposition.value.abnormalId, live.abnormalId)
  vm.closeRemark.value = ' E2E已核对 '
  await vm.submitDisposition()
  assert.equal(vm.calls.writes.length, 0)
  vm.closeCredential.value = randomUUID()
  await Promise.all([vm.submitDisposition(), vm.submitDisposition()])
  assert.equal(vm.calls.writes.length, 1)
  const [write] = vm.calls.writes
  assert.equal(write.activeOrderId, '11')
  assert.equal(write.abnormalId, live.abnormalId)
  assert.equal(write.expectedVersion, live.expectedVersion)
  assert.equal(write.closeRemark, 'E2E已核对')
  assert.equal(vm.calls.refreshes, 1)
  assert.equal(vm.closeCredential.value, '')
  assert.equal(vm.disposition.value, undefined)
  assert.equal(vm.canApplyActiveOrderRelease(row), false)
  assert.equal(vm.canApplyActiveOrderRelease({ ...row, abnormal: false, releaseApplyBlockReason: '检验未完成' }), false)
})

test('错单、错批次、缺失异常编号或版本都不能打开签署窗口', async () => {
  for (const change of [{ activeOrderId: '12' }, { workOrderCode: 'other' }, { batchCode: 'other' },
    { abnormalId: undefined }, { expectedVersion: undefined }]) {
    const vm = setup({ getWorkOrderAbnormalDisposition: async () => ({ ...live, ...change }) })
    await vm.openAbnormalDisposition(row)
    assert.equal(vm.calls.errors.length, 1)
    assert.equal(vm.disposition.value, undefined)
    assert.equal(vm.calls.writes.length, 0)
  }
})

test('只读、非本人、冻结、缺上报或复核权限时不查询异常详情', async () => {
  for (const rule of [{ handoffReadOnly: ref(true) }, { isOwnedActiveOrder: () => false },
    { isActiveOrderFrozen: () => true }, { checkPermi: ([key]) => !key.endsWith(':review') },
    { checkPermi: ([key]) => !key.endsWith(':abnormal') }]) {
    const vm = setup(rule)
    await vm.openAbnormalDisposition(row)
    assert.deepEqual(vm.calls.reads, [])
  }
})

test('查询或签署前切换上下文不会把旧单带入新会话', async () => {
  const vm = setup()
  const pending = vm.openAbnormalDisposition(row)
  vm.calls.scope = 'changed'
  await pending
  assert.equal(vm.disposition.value, undefined)
  await vm.openAbnormalDisposition(row)
  vm.closeCredential.value = randomUUID()
  vm.closeRemark.value = 'E2E'
  vm.calls.scope = 'another'
  await vm.submitDisposition()
  assert.equal(vm.calls.writes.length, 0)
  assert.equal(vm.closeCredential.value, '')
})

test('无成功回执不解除异常，清空签名凭据', async () => {
  const vm = setup({ closeWorkOrderAbnormal: async () => false })
  await vm.openAbnormalDisposition(row)
  vm.closeCredential.value = randomUUID()
  vm.closeRemark.value = 'E2E'
  await vm.submitDisposition()
  assert.equal(vm.calls.errors.length, 1)
  assert.equal(vm.calls.refreshes, 0)
  assert.equal(vm.closeCredential.value, '')
  assert.equal(vm.canApplyActiveOrderRelease(row), false)
})
