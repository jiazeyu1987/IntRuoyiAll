const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const filename = path.resolve(__dirname, '../../src/api/mes/pro/feedback/pqcReturnedSubmission.ts')
const source = ts.transpileModule(fs.readFileSync(filename, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
function harness(rows, detail, receipt = {eventId: detail.row.eventId, revisionId: 99}) {
  const calls = []
  const module = { exports: {} }
  new Function('require', 'module', 'exports', source)(() => ({
    listOwnReturns: async type => { assert.equal(type, 'PQC'); return rows },
    getOwnReturnDetail: async () => detail,
    resubmitOwnPqc: async (payload, options) => { calls.push({payload, options}); return receipt }
  }), module, module.exports)
  return {...module.exports, calls}
}
const row = {eventId: 101, activeOrderId: 1, rejectedReviewId: 31, expectedRevisionId: 2, returnTaskId: '123', rejectionReason: '数值不正确'}
const detail = {row, pqc: {actualInspectionQuantity: 2, scrapQuantity: 0, items: [{itemCode: 'A', sampleValues: ['2', '3']}]}}
const process = () => ({pqcTaskOptions: [
  {pqcTaskId: 11, submittedEventId: 101, taskStatus: 'SUBMITTED'},
  {pqcTaskId: 12, submittedEventId: 102, taskStatus: 'SUBMITTED'},
  {pqcTaskId: 13, taskStatus: 'CONFIRMED'}
], taskSummary: {totalCount: 3}})
test('only the original owner return becomes writable; other submissions stay locked', async () => {
  const h = harness([row, {...row, activeOrderId: 2, eventId: 999}], detail)
  const p = process()
  await h.restoreReturnedPqcProcesses([p], 1)
  assert.equal(p.pqcTaskOptions[0].taskStatus, 'PENDING')
  assert.deepEqual(p.pqcTaskOptions[0].returnedSubmission.pqc.items[0].sampleValues, ['2', '3'])
  assert.equal(p.pqcTaskOptions[1].taskStatus, 'SUBMITTED')
  assert.equal(p.pqcTaskOptions[2].taskStatus, 'CONFIRMED')
  assert.equal(p.taskSummary.pendingCount, 1)
})
test('stale rejection rounds and missing original tasks fail without opening another record', async () => {
  await assert.rejects(harness([row], {...detail, row: {...row, rejectedReviewId: 32}}).restoreReturnedPqcProcesses([process()], 1))
  await assert.rejects(harness([{...row, eventId: 999}], detail).restoreReturnedPqcProcesses([process()], 1))
})
test('normal submit carries changed values, current signature and original rejected version to resubmission', async () => {
  const h = harness([], detail)
  const itemResults = [{itemCode: 'A', sampleValues: ['4', '5', '6']}]
  const receipt = await h.submitReturnedPqcInspection(detail, {inspectionTotal: 120, actualInspectionQuantity: 3, scrapQuantity: 1, itemResults, signaturePassword: 'test-pin'}, {isRequestContextCurrent: () => true})
  assert.equal(receipt.eventId, row.eventId)
  assert.equal(h.calls[0].payload.expectedRevisionId, 2)
  assert.equal(h.calls[0].payload.rejectedReviewId, 31)
  assert.deepEqual(h.calls[0].payload.correction.itemResults, itemResults)
  assert.equal(h.calls[0].payload.correction.inspectionTotal, 120)
  assert.equal(h.calls[0].payload.correction.actualInspectionQuantity, 3)
  assert.equal(h.calls[0].payload.correction.signaturePassword, 'test-pin')
  assert.equal(h.calls[0].payload.correction.eventId, 101)
  assert.equal(h.calls[0].payload.correction.changeReason, 'PQC组长退回后重新签名提交')
})

test('a previous revision, missing receipt or different event cannot confirm a new signature', async () => {
  for (const receipt of [null, { eventId: 101 }, { eventId: 101, revisionId: 2 }, { eventId: 102, revisionId: 3 }]) {
    const h = harness([], detail, receipt)
    await assert.rejects(h.submitReturnedPqcInspection(detail, { itemResults: [] }), {code: 'INVALID_RECEIPT'})
    assert.equal(h.calls.length, 1)
  }
})

test('a returned inspection without item results fails before resubmitting', async () => {
  const h = harness([], detail)
  await assert.rejects(h.submitReturnedPqcInspection(detail, {
    actualInspectionQuantity: 3, scrapQuantity: 0, signaturePassword: 'test-pin'
  }), /必须包含检验项目结果/)
  assert.equal(h.calls.length, 0)
})

test('unchanged return resubmits original values with a fresh signature and exact rejected round', async () => {
  const h = harness([], detail)
  await h.submitReturnedPqcInspection(detail, {
    actualInspectionQuantity: detail.pqc.actualInspectionQuantity,
    scrapQuantity: detail.pqc.scrapQuantity,
    itemResults: detail.pqc.items.map(({itemCode, sampleValues}) => ({itemCode, sampleValues: [...sampleValues]})),
    signaturePassword: 'fresh-test-pin'
  })
  const submitted = h.calls[0].payload
  assert.equal(submitted.rejectedReviewId, row.rejectedReviewId)
  assert.equal(submitted.expectedRevisionId, row.expectedRevisionId)
  assert.equal(submitted.correction.eventId, row.eventId)
  assert.equal(submitted.correction.actualInspectionQuantity, 2)
  assert.equal(submitted.correction.scrapQuantity, 0)
  assert.deepEqual(submitted.correction.itemResults, [{itemCode: 'A', sampleValues: ['2', '3']}])
  assert.equal(submitted.correction.signaturePassword, 'fresh-test-pin')
})

const { parse } = require('vue/compiler-sfc')
const panel = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const script = parse(panel).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
function extract(names) {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.every(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length)
  return ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') + `\nreturn {${names.join(',')}}`, {compilerOptions: {target: ts.ScriptTarget.ES2022}}).outputText
}
test('original form hydrates every returned sample and quantity without replacing edits', () => {
  const option = {returnedSubmission: detail, plannedInspectionQuantity: 1, inspectionItems: [{itemCode: 'A'}]}
  const values = {}, selections = {}
  const deps = {
    mapPqcInspectionItem: item => ({key: item.itemCode, type: 'number'}), getPqcInspectionQuantityForItem: () => 2,
    isPqcNumericValue: value => Number.isFinite(Number(value)), pqcNumericEntryConfirmed: {},
    getPqcTaskDraft: () => ({}), getPqcPieceStateKeyForTask: key => key,
    pqcPieceValues: values, getPqcItemSelection: key => selections[key] ||= {}
  }
  const methods = new Function(...Object.keys(deps), extract(['createPqcTaskDraftState', 'hydrateReturnedPqcTask']))(...Object.values(deps))
  assert.deepEqual(methods.createPqcTaskDraftState(option), {inspectionQuantity: 2, scrapQuantity: 0, itemQuantities: {A: 2}})
  methods.hydrateReturnedPqcTask(option)
  assert.deepEqual(values.A, ['2', '3'])
  assert.equal(deps.pqcNumericEntryConfirmed.A, true)
  selections.A = { selectedEquipmentId: 24, selectedEquipmentNumber: 'FM-E-24' }
  values.A[0] = '4'
  methods.hydrateReturnedPqcTask(option)
  assert.deepEqual(values.A, ['4', '3'])
  assert.deepEqual(selections.A, { selectedEquipmentId: 24, selectedEquipmentNumber: 'FM-E-24' })
  assert.deepEqual(detail.pqc.items[0].sampleValues, ['2', '3'])
})
test('returned patrol reload truncates or pads original samples without confirming new slots', () => {
  const items = [
    { itemCode: 'A', sampleValues: ['1', '2', '3', '4', '5'] },
    { itemCode: 'B', sampleValues: ['6'] },
    { itemCode: 'C', sampleValues: ['合格'] },
    { itemCode: 'D', sampleValues: ['8', '9'] }
  ]
  const option = {
    inspectionType: 'PATROL', plannedInspectionQuantity: 1, inspectionItems: items,
    returnedSubmission: { pqc: { actualInspectionQuantity: 5, scrapQuantity: 1, items } },
    draftInspectionItemQuantities: { A: 1, B: 3, C: 2 }
  }
  const values = {}, confirmed = {}
  const deps = {
    mapPqcInspectionItem: item => ({ key: item.itemCode, type: item.itemCode === 'C' ? 'choice' : 'number' }),
    getPqcTaskDraft: task => task.draft,
    getPqcPieceStateKeyForTask: key => key,
    getPqcItemQuantity: (key, task) => task.draft.itemQuantities[key],
    getPqcDisplayedPieceValues: item => values[item.key],
    isPqcNumericValue: value => Number.isFinite(Number(value)),
    pqcNumericEntryConfirmed: confirmed, pqcPieceValues: values
  }
  const methods = new Function(...Object.keys(deps), extract([
    'createPqcTaskDraftState', 'getPqcInspectionQuantityForItem', 'hydrateReturnedPqcTask', 'getPqcUniformChoiceResult'
  ]))(...Object.values(deps))
  option.draft = methods.createPqcTaskDraftState(option)
  assert.deepEqual(option.draft, { inspectionQuantity: 3, scrapQuantity: 1, itemQuantities: { A: 1, B: 3, C: 2, D: 2 } })
  methods.hydrateReturnedPqcTask(option)
  assert.deepEqual(values, { A: ['1'], B: ['6', '', ''], C: ['合格', ''], D: ['8', '9'] })
  assert.deepEqual(confirmed, { A: true, B: false, D: true })
  assert.equal(methods.getPqcUniformChoiceResult({ key: 'C', type: 'choice' }, option), undefined)
  values.B[1] = '7'
  methods.hydrateReturnedPqcTask(option)
  assert.deepEqual(values.B, ['6', '7', ''])
  assert.deepEqual(items[1].sampleValues, ['6'])
  assert.deepEqual(methods.createPqcTaskDraftState({ ...option, inspectionType: 'FIRST' }),
    { inspectionQuantity: 5, scrapQuantity: 1, itemQuantities: { A: 5, B: 1, C: 1, D: 2 } })
})

test('PQC uses its original editable screen while the separate return dialog remains production-only', () => {
  assert.match(panel, /FrontlineReturnCorrectionPanel v-if="!isPqcMode"/)
  assert.match(script, /submitReturnedPqcInspection\(returned, first, options\)/)
  assert.match(script, /if \(option.returnedSubmission\) hydrateReturnedPqcTask\(option\)/)
})

test('readonly and in-flight equipment changes cannot mutate selections', () => {
  const { ref } = require('vue')
  const activePqcTaskOption = ref({taskStatus: 'SUBMITTED'}), payloadLoading = ref(false), pqcSubmitResultUncertain = ref(false)
  const h = new Function('activePqcTaskOption', 'payloadLoading', 'pqcSubmitResultUncertain',
    extract(['updatePqcItemSelectedEquipment']))(activePqcTaskOption, payloadLoading, pqcSubmitResultUncertain)
  assert.doesNotThrow(() => h.updatePqcItemSelectedEquipment('A', {}))
  activePqcTaskOption.value.taskStatus = 'PENDING'
  payloadLoading.value = true
  assert.doesNotThrow(() => h.updatePqcItemSelectedEquipment('A', {}))
  payloadLoading.value = false
  pqcSubmitResultUncertain.value = true
  assert.doesNotThrow(() => h.updatePqcItemSelectedEquipment('A', {}))
})

test('returned tasks do not silently auto-select the first device', () => {
  const h = new Function(extract(['applyPqcItemEquipmentDefaults']))()
  assert.doesNotThrow(() => h.applyPqcItemEquipmentDefaults([{ key: 'A' }], { returnedSubmission: detail }))
})
