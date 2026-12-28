const { test } = require('node:test')
const assert = require('node:assert/strict')
const { ref, watch } = require('vue')
const { productionFunctions, releaseHarness, ownedBatch, formalContext, other, otherBatch } =
  require('../helpers/market-release-dialog.cjs')
const preview = require('../helpers/market-release-preview.cjs')

function harness(overrides = {}) {
  const messages = []
  let unmount
  const h = releaseHarness([formalContext(), other], {
    watch, onBeforeUnmount: fn => { unmount = fn },
    message: { success: text => messages.push(text), warning: text => messages.push(text), error: text => messages.push(text) },
    ...overrides
  })
  const open = async (batch = ownedBatch()) => {
    await h.openReleaseDialog(batch)
    h.context.releaseForm.password = 'sample'
  }
  return { ...h, ...h.context, open, unmount, messages }
}

const receipt = request => ({ receiptId: '1', signatureId: '2',
  prepareId: request.prepareId, idempotencyKey: request.idempotencyKey })

for (const same of [false, true]) test('上市放行旧详情不能覆盖' + (same ? '重开的同单' : '新订单'), async () => {
  const late = Promise.withResolvers()
  let reads = 0
  const h = harness({ getEdhrRelease: id => ++reads === 1 ? late.promise :
    Promise.resolve(id === other.releaseTransactionId ? other : formalContext()) })
  const first = h.openReleaseDialog(ownedBatch())
  await Promise.resolve()
  assert.equal(reads, 1)
  h.releaseDialogVisible.value = false
  await h.open(same ? ownedBatch() : otherBatch)
  late.resolve({ ...formalContext(), releaseStatus: 'RELEASED' })
  await first
  assert.equal(h.releaseCompletedReadOnly.value, false)
  assert.equal(h.releasePreview.value.prepareId, same ? 'prepared-2735' : 'prepared-2736')
})

test('旧读取失败不会取消新单加载', async () => {
  const a = Promise.withResolvers(), b = Promise.withResolvers()
  let n = 0
  const h = harness({ getEdhrReleasePage: () => ++n === 1 ? a.promise : b.promise })
  const first = h.openReleaseDialog(ownedBatch())
  const second = h.open(otherBatch)
  a.reject(Error('old'))
  await first
  assert.equal(h.releaseError.value, '')
  assert.equal(h.releaseContextLoading.value, true)
  b.resolve({ list: [other] })
  await second
  assert.equal(h.releasePreview.value.prepareId, 'prepared-2736')
})

for (const mode of ['成功', '明确拒绝', '结果未知', '回执不匹配']) test('旧签署返回' + mode + '时不干扰新单', async () => {
  const late = Promise.withResolvers()
  let written
  const h = harness({ reviewApprovalTask: data => { written = data; return late.promise } })
  await h.open()
  const first = h.submitRelease()
  assert.equal(written.sourceTaskId, '2735')
  h.releaseDialogVisible.value = false
  await h.open(otherBatch)
  h.releaseForm.password = 'new'
  if (mode === '成功') late.resolve(receipt(written))
  if (mode === '回执不匹配') late.resolve({ ...receipt(written), prepareId: 'wrong' })
  if (mode === '明确拒绝') late.reject({ code: 422, message: 'old' })
  if (mode === '结果未知') late.reject(Error('network'))
  await first
  assert.equal(h.releaseForm.password, 'new')
  assert.equal(h.releaseError.value, '')
  assert.equal(h.releaseResultUncertain.value, false)
  assert.equal(h.releasePreview.value.prepareId, 'prepared-2736')
  assert.equal(h.navigation.length, 0)
  assert.equal(h.messages.length, 0)
  assert.deepEqual(h.invalidations.map(item => item.sourceTaskId), mode === '成功' ? ['2735'] : [])
})

test('当前上市放行成功后跳转历史，读取错误可见', async () => {
  const h = harness()
  await h.open()
  await h.submitRelease()
  assert.equal(h.navigation[0].query.batchExecutionId, ownedBatch().id)
  assert.equal(h.messages.length, 1)
  const bad = harness({ getEdhrRelease: async () => { throw Error('current') } })
  await bad.open()
  assert.equal(bad.releaseError.value, 'current')
})

test('卸载时未完成的读取作废', async () => {
  const late = Promise.withResolvers()
  const h = harness({ getEdhrReleasePage: () => late.promise })
  const first = h.openReleaseDialog(ownedBatch())
  h.unmount()
  late.resolve({ list: [formalContext()] })
  await first
  assert.equal(h.releaseContext.value, undefined)
  assert.equal(h.releasePreview.value, undefined)
})

test('核验后重新读取的预览不能写入新订单', async () => {
  const late = Promise.withResolvers()
  let reads = 0
  const h = harness({ reviewApprovalTask: async () => { throw Error('network') },
    getApprovalReviewPreview: ({sourceTaskId}) => ++reads === 2 ? late.promise :
      preview(sourceTaskId === '2735' ? formalContext() : other) })
  await h.open()
  await h.submitRelease()
  assert.equal(h.releaseResultUncertain.value, true)
  const retry = h.allowVerifiedMarketReleaseRetry()
  assert.equal(reads, 2)
  await h.open(otherBatch)
  late.resolve(preview(formalContext(), 'late'))
  await retry
  assert.equal(h.releasePreview.value.prepareId, 'prepared-2736')
  assert.equal(h.releaseError.value, '')
})

test('过期批次列表不得改变当前列表和总数', async () => {
  const late = Promise.withResolvers()
  let current = true
  const context = { list: ref([otherBatch]), total: ref(1), loading: ref(false), loadError: ref(''),
    route: { fullPath: '/batch' }, approvalInvalidation: { syncSession: () => ({key:'session'}) },
    buildQuery: () => ({}), getEdhrBatchExecutionPage: () => late.promise }
  const h = productionFunctions(['batchListReadGeneration', 'batchListRequestsInFlight', 'loadBatchList'], context)
  const pending = h.loadBatchList(() => current)
  current = false
  late.resolve({ list: [ownedBatch()], total: 99 })
  assert.equal(await pending, false)
  assert.equal(context.total.value, 1)
  assert.equal(context.list.value[0].id, otherBatch.id)
})

test('同单重开后先核验在途签署，禁止再次写入', async () => {
  const late = Promise.withResolvers()
  let count = 0
  const h = harness({ reviewApprovalTask: () => { count++; return late.promise } })
  await h.open()
  const first = h.submitRelease()
  h.releaseDialogVisible.value = false
  await h.open()
  assert.equal(h.releaseResultUncertain.value, true)
  await h.submitRelease()
  assert.equal(count, 1)
  late.reject(Error('network'))
  await first
  assert.match(h.releaseError.value, /待核验/)
})

test('预览未完成时切换当前批次不能提交旧单', async () => {
  const late = Promise.withResolvers(), started = Promise.withResolvers()
  const h = harness({ getApprovalReviewPreview: ({sourceTaskId}) => {
    if (sourceTaskId === '2736') return preview(other)
    started.resolve()
    return late.promise
  } })
  const first = h.openReleaseDialog(ownedBatch())
  await started.promise
  await h.submitRelease()
  await h.open(otherBatch)
  late.resolve(preview(formalContext()))
  await first
  assert.equal(h.writes.length, 0)
  assert.equal(h.releasePreview.value.prepareId, 'prepared-2736')
})

test('上市放行连续点击只写一次', async () => {
  const late = Promise.withResolvers()
  const writes = []
  const h = harness({ reviewApprovalTask: data => { writes.push(data); return late.promise } })
  await h.open()
  const first = h.submitRelease()
  await h.submitRelease()
  assert.equal(writes.length, 1)
  late.resolve(receipt(writes[0]))
  await first
  assert.equal(h.navigation.length, 1)
})
