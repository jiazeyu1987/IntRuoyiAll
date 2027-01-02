const assert = require('node:assert/strict')
const { test } = require('node:test')
const { computed, ref } = require('vue')
const { loadPanelFunctions } = require('../e2e/frontline-production-panel.cjs')

function setup() {
  const task = (id, minimum) => ({
    pqcTaskId: id, taskStatus: 'PENDING', inspectionRuleKey: 'PATROL', inspectionType: 'PATROL',
    roundNo: id, plannedInspectionQuantity: minimum,
    inspectionItems: [{ itemCode: 'A', plannedInspectionQuantity: minimum }],
    draft: { itemQuantities: {}, scrapQuantity: 1 }
  })
  const first = task(1, 125), second = task(2, 50)
  const process = { activeOrderId: 9, qaProcessName: '组装', pqcTaskOptions: [first] }
  const next = { qaProcessName: '包装', pqcTaskOptions: [second] }
  const row = { process, taskOption: first, item: { key: 'A' }, ruleKey: 'PATROL' }
  const errors = [], saves = []
  const ctx = {
    computed, pqcBatchSignatureTaskIds: ref([]), pqcRowSignatureTaskId: ref(),
    allSwitchablePqcProcessOptions: { value: [process, next] },
    getPqcCurrentSubmitTaskContexts: () => [{ process: next, taskOption: second }],
    hasPqcTaskOptionSnapshot: t => t.taskStatus === 'PENDING',
    pqcEmptyInspectionQuantities: new Set(), pqcPatrolQuantitySavingKeys: new Set(), pqcPatrolQuantityInputs: new Map(),
    getPqcItemQuantity: (key, t) => t.draft.itemQuantities[key] ?? t.plannedInspectionQuantity,
    getPqcTaskDraft: t => t.draft, normalizePqcQuantity: Number,
    mapPqcInspectionItem: item => ({ key: item.itemCode }),
    isPqcReceiptAwaitingDetail: () => false, isPqcInspectionRowSigned: () => false,
    getPqcStoredPieceValues: () => [], getPqcExactPieceValuesForTask() {},
    getPqcDisplayedPieceValues: () => Array(125).fill('合格'), hasPqcEquipmentOptions: () => false,
    resizePqcPieceValuesForCurrentTask() {}, markPqcTaskTouched() {}, activePqcTaskOption: ref(),
    pqcMissingInspectionCell: ref(), frontlineQuantityErrorKey: undefined,
    showFrontlineError(e, key) { errors.push(String(e)); ctx.frontlineQuantityErrorKey = key },
    clearFrontlineError() { ctx.frontlineQuantityErrorKey = undefined; errors.push('') },
    ProFeedbackApi: { async saveFrontlinePqcPatrolItemQuantityDraft(request) {
      saves.push(request.quantity)
      return { A: request.quantity }
    } }
  }
  const api = loadPanelFunctions([
    'createPqcTaskDraftState', 'getPqcPlannedQuantityForItem', 'getPqcInspectionQuantityForItem', 'getPqcInspectionQuantityForTask',
    'getPqcInspectionRowQuantityKey', 'getPqcPatrolQuantitySavingKey', 'getPqcInspectionRowQuantity',
    'isPqcPatrolQuantitySaving', 'trackPqcPatrolQuantityInput', 'finishPqcPatrolQuantityInput',
    'isPqcValidationCellMissing', 'clearPqcQuantityError', 'savePqcPatrolRowQuantity', 'updatePqcRouteRowInspectionQuantity', 'findPqcMissingInspectionCell',
    'assertPqcSubmissionSampleQuantitiesForTask', 'formatPqcTaskOptionLabel', 'pqcSignatureQuantityRows'
  ], ctx)
  async function enter(n) {
    const target = { value: String(n), valueAsNumber: n }
    await api.updatePqcRouteRowInspectionQuantity(row, { target })
    return target.value
  }
  return { api, ctx, first, row, errors, saves, enter }
}

test('20 below 125 stays blank and blocks both validation and submission until corrected', async () => {
  const { api, first, row, errors, saves, enter } = setup()
  for (const n of [20, 125.5, NaN]) {
    assert.equal(await enter(n), '')
    assert.equal(api.getPqcInspectionRowQuantity(row), '')
    assert.match(errors.at(-1), /未保存.*125/)
    assert.equal(api.findPqcMissingInspectionCell(first).field, 'quantity')
    assert.throws(() => api.assertPqcSubmissionSampleQuantitiesForTask(first), /巡检数量未填写/)
  }
  assert.equal(await enter(125), '125')
  assert.equal(api.findPqcMissingInspectionCell(first), undefined)
  api.assertPqcSubmissionSampleQuantitiesForTask(first)
  assert.deepEqual(saves, [])
})

test('failed correction remains blank and a successful retry saves the larger quantity', async () => {
  const { api, ctx, first, errors, saves, enter } = setup()
  await enter(20)
  const save = ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = async () => { throw Error('保存失败') }
  assert.equal(await enter(130), '')
  assert.match(errors.at(-1), /保存失败/)
  assert.equal(api.findPqcMissingInspectionCell(first).field, 'quantity')
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = save
  assert.equal(await enter(130), '130')
  assert.deepEqual(saves, [130])
  assert.equal(first.draft.inspectionQuantity, 130)
  assert.equal(ctx.pqcEmptyInspectionQuantities.size, 0)
})

test('rapid re-entry stays visible through validation and blur while only acknowledged quantities can be signed', async () => {
  const { api, ctx, first, row, enter } = setup()
  await enter(20)
  const target = { value: '133', valueAsNumber: 133 }
  const visible = () => ctx.pqcPatrolQuantityInputs.get('1:A') ?? api.getPqcInspectionRowQuantity(row)
  api.trackPqcPatrolQuantityInput(row, { target })
  ctx.pqcMissingInspectionCell.value = api.findPqcMissingInspectionCell(first)
  assert.equal(visible(), '133')
  let release
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = () => new Promise(resolve => { release = resolve })
  const saving = api.updatePqcRouteRowInspectionQuantity(row, { target })
  api.finishPqcPatrolQuantityInput(row)
  assert.equal(visible(), '133')
  assert.throws(() => api.assertPqcSubmissionSampleQuantitiesForTask(first), /尚未保存/)
  first.draft = { ...first.draft }
  release({ A: 133 })
  await saving
  assert.equal(ctx.pqcPatrolQuantityInputs.size, 0)
  assert.equal(visible(), 133)
  api.assertPqcSubmissionSampleQuantitiesForTask(first)
})

test('resetting to the frozen minimum removes only that item from the saved overrides', async () => {
  const { api, ctx, row, first, enter, errors } = setup()
  first.inspectionItems.push({ itemCode: 'B', plannedInspectionQuantity: 30 })
  await enter(130)
  await enter(20)
  let request
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = async payload => {
    request = payload
    return { B: 37 }
  }
  assert.equal(await enter(125), '125')
  assert.equal(Object.hasOwn(request, 'returnSource'), false)
  assert.equal(api.getPqcInspectionRowQuantity(row), 125)
  assert.equal(first.draft.itemQuantities.B, 37)
  assert.equal(first.draft.inspectionQuantity, 125)
  assert.equal(errors.at(-1), '')
  api.assertPqcSubmissionSampleQuantitiesForTask(first)
  assert.equal(await enter(131), '')
  assert.match(errors.at(-1), /保存结果不一致/)
})

test('returned patrol requires a revision-bound explicit minimum receipt and retains other signed quantities', async () => {
  const { api, ctx, first, enter, errors } = setup()
  const source = { eventId: 100, rejectedReviewId: 201, expectedRevisionId: 301 }
  first.inspectionItems.push({ itemCode: 'B', plannedInspectionQuantity: 30 })
  first.returnedSubmission = {
    row: { ...source, returnTaskId: 401 },
    pqc: { actualInspectionQuantity: 135, scrapQuantity: 1, items: [
      { itemCode: 'A', sampleValues: Array(135).fill('合格') },
      { itemCode: 'B', sampleValues: Array(129).fill('合格') }
    ] }
  }
  first.draft = api.createPqcTaskDraftState(first)
  const requests = []
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = async payload => {
    requests.push(JSON.parse(JSON.stringify(payload)))
    return requests.length === 1 ? {} : { A: payload.quantity }
  }
  assert.equal(await enter(125), '')
  assert.match(errors.at(-1), /保存结果不一致/)
  assert.equal(first.draft.itemQuantities.A, 135)
  assert.throws(() => api.assertPqcSubmissionSampleQuantitiesForTask(first), /未填写/)
  assert.equal(await enter(125), '125')
  assert.equal(errors.at(-1), '')
  assert.equal(first.draft.itemQuantities.B, 129)
  assert.equal(first.draft.inspectionQuantity, 129)
  assert.equal(await enter(137), '137')
  assert.equal(first.draft.inspectionQuantity, 137)
  assert.deepEqual(requests, [125, 125, 137].map(quantity => ({
    activeOrderId: 9, pqcTaskId: 1, itemCode: 'A', quantity, returnSource: source
  })))
})

test('a mismatched save response cannot substitute a different quantity at signature', async () => {
  const { api, ctx, first, enter, errors } = setup()
  ctx.ProFeedbackApi.saveFrontlinePqcPatrolItemQuantityDraft = async () => ({ A: 125 })
  assert.equal(await enter(133), '')
  assert.match(errors.at(-1), /保存结果不一致/)
  assert.throws(() => api.assertPqcSubmissionSampleQuantitiesForTask(first), /未填写/)
})

test('single, batch and current submission show task totals and all corresponding item quantities', async () => {
  const { api, ctx, first, enter } = setup()
  first.inspectionItems.push({ itemCode: 'B', plannedInspectionQuantity: 30 })
  await enter(130)
  const rows = () => Array.from(api.pqcSignatureQuantityRows.value, r =>
    [r.processName, r.itemName, r.taskLabel, r.taskQuantity, r.quantity])
  const single = [['组装', 'A', '巡检 · 第 1 轮', 130, 130], ['组装', 'B', '巡检 · 第 1 轮', 130, 30]]
  const other = [['包装', 'A', '巡检 · 第 2 轮', 50, 50]]
  assert.deepEqual(rows(), other)
  ctx.pqcRowSignatureTaskId.value = 1
  assert.deepEqual(rows(), single)
  ctx.pqcRowSignatureTaskId.value = undefined
  ctx.pqcBatchSignatureTaskIds.value = [1, 2]
  assert.deepEqual(rows(), [...single, ...other])
})

test('first inspection and signed patrol rows do not change the draft', async () => {
  const { row, enter, saves, errors } = setup()
  row.ruleKey = 'FIRST'
  await enter(130)
  row.ruleKey = 'PATROL'
  row.taskOption.taskStatus = 'SUBMITTED'
  await enter(130)
  assert.deepEqual(saves, [])
  assert.deepEqual(errors, [])
})

test('correcting a quantity clears only its own alert and signature highlight', async () => {
  const { ctx, enter, errors, api, first } = setup()
  await enter(20)
  ctx.pqcMissingInspectionCell.value = api.findPqcMissingInspectionCell(first)
  await enter(125)
  assert.equal(errors.at(-1), '')
  assert.equal(ctx.pqcMissingInspectionCell.value, undefined)
  await enter(20)
  await enter(130)
  assert.equal(errors.at(-1), '')
  await enter(20)
  ctx.showFrontlineError('another item', '2:A')
  await enter(130)
  assert.equal(errors.at(-1), 'another item')
})
