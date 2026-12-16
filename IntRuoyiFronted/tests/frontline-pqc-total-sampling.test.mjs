import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
import { reactive, computed } from 'vue'

const source = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const between = (start, end) => {
  const a = source.indexOf(start), b = source.indexOf(end, a)
  assert.ok(a >= 0 && b > a)
  return source.slice(a, b)
}

function harness(inspectionType, preview) {
  const option = reactive({
    pqcTaskId: 17, inspectionType, inspectionTotal: 230, plannedInspectionQuantity: 13,
    inspectionItems: [
      { itemCode: 'appearance', plannedInspectionQuantity: 13 },
      { itemCode: 'pressure', plannedInspectionQuantity: 13 }
    ]
  })
  const drafts = new Map()
  const getPqcTaskDraft = task => {
    if (!drafts.has(task.inspectionTotal)) {
      drafts.set(task.inspectionTotal, reactive({ inspectionQuantity: task.plannedInspectionQuantity }))
    }
    return drafts.get(task.inspectionTotal)
  }
  const errors = [], calls = [], resized = []
  let current = true
  const runtime = {
    activePqcTaskOption: { value: option },
    pqcSelectedTaskReadonly: { value: false },
    isPqcProcessNavigationBlocked: { value: false },
    pqcPatrolRoundCreating: { value: false },
    pqcSamplingPreviewPending: { value: false },
    pqcSubmitGuard: { capture: () => () => current },
    pqcDraft: reactive({ inspectionQuantity: 13 }),
    getPqcTaskDraft,
    ProFeedbackApi: { previewInspectionSampling: async (id, total) => {
      calls.push([id, total])
      return preview(total)
    } },
    persistCurrentPqcTaskDraft() {
      getPqcTaskDraft(option).inspectionQuantity = runtime.pqcDraft.inspectionQuantity
    },
    resizePqcPieceValuesForCurrentTask(task) { resized.push(task.plannedInspectionQuantity) },
    markPqcTaskTouched() {},
    showFrontlineError: message => errors.push(message),
    resolveErrorMessage: error => error.message
  }
  const code = between('const getPqcPlannedQuantityForItem =', 'const getPqcItemQuantity = (')
    + between('const adjustPqcInspectionTotal =', 'const setPqcQuantity =')
    + between('const assertPqcFormalSubmissionReady =', 'const handleValidate =')
    + '\nglobalThis.change = changePqcInspectionTotal; globalThis.adjust = adjustPqcInspectionTotal; globalThis.quantity = getPqcInspectionQuantityForItem; globalThis.assertReady = assertPqcFormalSubmissionReady;'
  runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, runtime)
  const displayed = computed(() => runtime.quantity(option, 'appearance'))
  return { option, runtime, displayed, getPqcTaskDraft, errors, calls, resized, leave: () => { current = false } }
}

// Quantities returned by the sampling service, independently for each item.
const evidence = (appearance, pressure) => ({
  appearance: { inspectionQuantity: appearance }, pressure: { inspectionQuantity: pressure }
})

test('FIRST: changing production total keeps each fixed first-inspection quantity', async () => {
  const h = harness('FIRST', () => { throw Error('首检不应请求巡检抽样矩阵') })
  h.option.inspectionItems[1].plannedInspectionQuantity = 5
  h.option.plannedInspectionQuantity = 13
  h.option.inspectionItems[0].inspectionLevel = 'I'
  h.option.inspectionItems[1].inspectionLevel = 'S3'
  await h.runtime.change({ target: { valueAsNumber: 130, value: '130' } })
  assert.deepEqual(h.calls, [])
  assert.equal(h.option.inspectionTotal, 130)
  assert.equal(h.displayed.value, 13)
  assert.equal(h.runtime.quantity(h.option, 'pressure'), 5)
  assert.equal(h.option.plannedInspectionQuantity, 13)
  assert.equal(h.runtime.pqcDraft.inspectionQuantity, 13)
  assert.equal(h.option.inspectionItems[0].samplingEvidence, undefined)
  assert.deepEqual(h.resized, [])
  assert.deepEqual(h.errors, [])
})

test('FIRST: changing the lot does not truncate additional inspection results', async () => {
  const h = harness('FIRST', () => { throw Error('首检不应请求巡检抽样矩阵') })
  h.option.inspectionItems[1].plannedInspectionQuantity = 5
  h.getPqcTaskDraft(h.option).itemQuantities = { appearance: 15, pressure: 6 }
  h.runtime.pqcDraft.inspectionQuantity = 15
  await h.runtime.change(10030)
  assert.equal(h.option.inspectionTotal, 10030)
  assert.equal(h.option.plannedInspectionQuantity, 13)
  assert.equal(h.displayed.value, 15)
  assert.equal(h.runtime.quantity(h.option, 'pressure'), 6)
  assert.equal(h.getPqcTaskDraft(h.option).inspectionQuantity, 15)
  assert.deepEqual(h.resized, [])
  assert.deepEqual(h.calls, [])
})

for (const type of ['PATROL', 'FINAL']) {
  test(`${type}: total changes update displayed item quantities and task maximum from sampling results`, async () => {
    const h = harness(type, () => evidence(8, 5))
    assert.equal(h.displayed.value, 13)
    h.getPqcTaskDraft({ inspectionTotal: 130, plannedInspectionQuantity: 13 }).itemQuantities = { appearance: 20 }
    await h.runtime.change({ target: { valueAsNumber: 130, value: '130' } })
    assert.deepEqual(h.calls, [[17, 130]])
    assert.equal(h.option.inspectionTotal, 130)
    assert.equal(h.displayed.value, 8)
    assert.equal(h.runtime.quantity(h.option, 'pressure'), 5)
    assert.equal(h.option.plannedInspectionQuantity, 8)
    assert.equal(h.runtime.pqcDraft.inspectionQuantity, 8)
    assert.equal(h.option.inspectionItems[0].samplingEvidence.inspectionQuantity, 8)
    assert.deepEqual(h.resized, [8])
    assert.deepEqual(h.errors, [])
  })
}

test('plus/minus change the total without changing fixed FIRST quantities', async () => {
  const h = harness('FIRST', () => { throw Error('首检不应请求巡检抽样矩阵') })
  h.option.inspectionItems[1].plannedInspectionQuantity = 5
  h.option.plannedInspectionQuantity = 13
  await h.runtime.adjust(1)
  assert.equal(h.option.inspectionTotal, 231)
  assert.equal(h.displayed.value, 13)
  await h.runtime.adjust(-1)
  assert.equal(h.option.inspectionTotal, 230)
  assert.equal(h.displayed.value, 13)
})

for (const [name, preview] of [
  ['missing item', () => ({ appearance: { inspectionQuantity: 8 } })],
  ['invalid quantity', () => evidence(8, 0)],
  ['service failure', () => { throw Error('sampling unavailable') }]
]) {
  test(`${name}: preserves previous total and quantities and surfaces the failure`, async () => {
    const h = harness('PATROL', preview)
    await h.runtime.change(130)
    assert.equal(h.option.inspectionTotal, 230)
    assert.equal(h.displayed.value, 13)
    assert.equal(h.option.inspectionItems[0].samplingEvidence, undefined)
    assert.equal(h.errors.length, 1)
    assert.deepEqual(h.resized, [])
    assert.equal(h.runtime.pqcPatrolRoundCreating.value, false)
    assert.equal(h.runtime.pqcSamplingPreviewPending.value, false)
  })
}

test('late sampling response does not update a departed task', async () => {
  let finish
  const h = harness('PATROL', () => new Promise(resolve => { finish = resolve }))
  const pending = h.runtime.change(130)
  h.leave()
  finish(evidence(8, 5))
  await pending
  assert.equal(h.option.inspectionTotal, 230)
  assert.equal(h.displayed.value, 13)
  assert.equal(h.runtime.pqcSamplingPreviewPending.value, false)
})

test('pending sampling prevents duplicate increments without changing the round operation state', async () => {
  let finish
  const h = harness('PATROL', () => new Promise(resolve => { finish = resolve }))
  const pending = h.runtime.adjust(1)
  assert.equal(h.runtime.pqcSamplingPreviewPending.value, true)
  assert.equal(h.runtime.pqcPatrolRoundCreating.value, false)
  assert.throws(() => h.runtime.assertReady(), /检验抽样数量正在计算/)
  await h.runtime.adjust(1)
  assert.deepEqual(h.calls, [[17, 231]])
  assert.equal(h.option.inspectionTotal, 230)
  finish(evidence(13, 5))
  await pending
  assert.equal(h.option.inspectionTotal, 231)
  assert.equal(h.runtime.pqcSamplingPreviewPending.value, false)
})
