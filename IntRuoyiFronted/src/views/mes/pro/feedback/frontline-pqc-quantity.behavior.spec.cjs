const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const { ref, reactive, computed, compile, proxyRefs } = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const decimalModule = {}
new Function('exports', ts.transpileModule(fs.readFileSync(
  `${__dirname}/../../../../utils/decimalDisplay.ts`, 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(decimalModule)
const panel = fs.readFileSync(`${__dirname}/FrontlineFixedTemplatePanel.vue`, 'utf8').replace(/\r\n/g, '\n')
const { descriptor } = parse(panel)
const ast = ts.createSourceFile('panel.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function compileMethods(names) {
  const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.every(d => names.includes(d.name.getText(ast))))
  assert.equal(statements.length, names.length)
  return ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
    `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
}
const executable = compileMethods(['normalizePqcQuantity', 'setPqcQuantity', 'updatePqcQuantity', 'adjustPqcQuantity',
  'getPqcInspectionQuantityForTask', 'getPqcInspectionQuantityForItem',
  'getPqcItemQuantity', 'pqcSelectedItemQuantity', 'pqcSelectedItemMinimum',
  'getPqcPlannedQuantityForItem', 'resizePqcPieceValuesForCurrentTask', 'assertPqcSignatureAndQuantityReady',
  'requirePqcScrapQuantity', 'ensurePqcPieceValuesForTask', 'getPqcStoredPieceValuesForTask', 'getPqcStoredPieceValues'])

function harness() {
  const task = { plannedInspectionQuantity: 2,
    inspectionItems: [{ itemCode: 'A', plannedInspectionQuantity: 1 }, { itemCode: 'B', plannedInspectionQuantity: 2 }] }
  const pqcDraft = reactive({ inspectionQuantity: 2, scrapQuantity: 0 })
  const stored = reactive({})
  const errors = []
  const dependencies = {
    computed, window: { confirm: () => true },
    pqcSelectedTaskReadonly: ref(false), pqcSubmittedItem: ref(undefined),
    pqcOrderTotalQuantity: ref(10), resolveErrorMessage: error => error.message,
    pqcDraft, activePqcTaskOption: ref(task), activePqcTabKey: ref('A'),
    pqcInspectionQuantity: computed(() => pqcDraft.inspectionQuantity),
    pqcSignaturePassword: ref(''), pqcPieceValues: { A: ['合格'], B: ['合格', '不合格'] }, pqcNumericDraftValues: {},
    markPqcTaskTouched: () => {}, showFrontlineError: text => errors.push(text),
    persistCurrentPqcTaskDraft: () => Object.assign(stored, pqcDraft), getPqcTaskDraft: () => stored,
    mapPqcInspectionItem: item => ({ key: item.itemCode }), getPqcPieceStateKeyForTask: key => key
  }
  Object.assign(stored, pqcDraft)
  return { ...dependencies, task, errors, stored,
    ...new Function(...Object.keys(dependencies), executable)(...Object.values(dependencies)) }
}

test('quantity follows the selected item, edits stay isolated and task quantity remains the maximum', () => {
  const h = harness()
  assert.equal(h.pqcSelectedItemQuantity.value, 1)
  h.activePqcTabKey.value = 'B'
  assert.equal(h.pqcSelectedItemQuantity.value, 2)
  h.adjustPqcQuantity('inspectionQuantity', 1)
  assert.equal(h.pqcDraft.inspectionQuantity, 3)
  assert.equal(h.getPqcInspectionQuantityForTask(h.task), 3)
  assert.equal(h.getPqcInspectionQuantityForItem(h.task, 'A'), 1)
  assert.equal(h.getPqcInspectionQuantityForItem(h.task, 'B'), 3)
  assert.deepEqual(h.pqcPieceValues.B, ['合格', '不合格', ''])
  h.pqcPieceValues.B[2] = '合格'
  h.adjustPqcQuantity('inspectionQuantity', -1)
  assert.equal(h.pqcDraft.inspectionQuantity, 2)
  assert.deepEqual(h.pqcPieceValues.B, ['合格', '不合格'])
  h.adjustPqcQuantity('inspectionQuantity', -1)
  assert.equal(h.pqcDraft.inspectionQuantity, 2)
  assert.match(h.errors.at(-1), /规程/)
  h.activePqcTabKey.value = 'A'
  assert.equal(h.pqcSelectedItemQuantity.value, 1)
  assert.equal(h.pqcSelectedItemMinimum.value, 1)
  h.adjustPqcQuantity('inspectionQuantity', 1)
  assert.equal(h.pqcSelectedItemQuantity.value, 2)
  h.activePqcTabKey.value = 'B'
  assert.equal(h.pqcSelectedItemQuantity.value, 2)
})

test('5000-piece patrol displays 80 for appearance and 20 for no-jump, retaining independent edits', () => {
  const h = harness()
  h.pqcOrderTotalQuantity.value = 5000
  h.task.inspectionItems[0].plannedInspectionQuantity = 80
  h.task.inspectionItems[1].plannedInspectionQuantity = 20
  h.pqcDraft.inspectionQuantity = h.stored.inspectionQuantity = h.task.plannedInspectionQuantity = 80
  assert.equal(h.pqcSelectedItemQuantity.value, 80)
  h.activePqcTabKey.value = 'B'
  assert.equal(h.pqcSelectedItemQuantity.value, 20)
  assert.equal(h.pqcSelectedItemMinimum.value, 20)
  h.adjustPqcQuantity('inspectionQuantity', 1)
  assert.equal(h.pqcSelectedItemQuantity.value, 21)
  assert.equal(h.getPqcInspectionQuantityForTask(h.task), 80)
  h.activePqcTabKey.value = 'A'
  assert.equal(h.pqcSelectedItemQuantity.value, 80)
  h.activePqcTabKey.value = 'B'
  assert.equal(h.pqcSelectedItemQuantity.value, 21)
  h.updatePqcQuantity('inspectionQuantity', { target: { value: '20' } })
  const input = { value: '19' }
  h.updatePqcQuantity('inspectionQuantity', { target: input })
  assert.equal(input.value, '20')
  assert.equal(h.getPqcInspectionQuantityForItem(h.task, 'A'), 80)
})

test('loss cannot exceed inspection via buttons, direct input or submission; equality is allowed', () => {
  const h = harness()
  h.adjustPqcQuantity('scrapQuantity', 1)
  h.adjustPqcQuantity('scrapQuantity', 1)
  assert.equal(h.pqcDraft.scrapQuantity, 2)
  assert.doesNotThrow(() => h.assertPqcSignatureAndQuantityReady())
  h.adjustPqcQuantity('scrapQuantity', 1)
  assert.equal(h.pqcDraft.scrapQuantity, 2)
  const input = { value: '9' }
  h.updatePqcQuantity('scrapQuantity', { target: input })
  assert.equal(input.value, '2')
  assert.equal(h.stored.scrapQuantity, 2)
  h.updatePqcQuantity('inspectionQuantity', { target: { value: '4' } })
  h.updatePqcQuantity('scrapQuantity', { target: { value: '4' } })
  h.adjustPqcQuantity('inspectionQuantity', -1)
  assert.equal(h.pqcDraft.inspectionQuantity, 4)
  h.stored.scrapQuantity = 5
  assert.throws(() => h.assertPqcSignatureAndQuantityReady(), /损耗数量不能大于检验数量/)
  h.pqcDraft.scrapQuantity = 0
  h.adjustPqcQuantity('scrapQuantity', -1)
  assert.equal(h.pqcDraft.scrapQuantity, 0)
})

test('real template compiles and the inspection page keeps only the route table after the order header', () => {
  const script = compileScript(descriptor, { id: 'pqc-quantity-regression' })
  const compiled = compileTemplate({ source: descriptor.template.content,
    filename: 'FrontlineFixedTemplatePanel.vue', id: 'pqc-quantity-regression',
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(compiled.errors, [])
  const template = descriptor.template.content
  assert.match(template, /data-pqc-page-toolbar[\s\S]*data-pqc-order-summary-card/)
  assert.match(template, /data-pqc-inspection-item-table/)
  assert.match(template, /label="检验数量（支）"[\s\S]*label="损耗数量（支）"[\s\S]*data-pqc-row-scrap-quantity[\s\S]*label="检验结果"/)
  assert.doesNotMatch(template, /data-pqc-setup-collapse|工序与检验类型设置|frontline-pqc-quantity-toolbar/)
  assert.doesNotMatch(template, /frontlinePqcInspectionTotal|frontlinePqcInspectionQuantity|frontlinePqcScrapQuantity/)
})

const renderScrap = compile(descriptor.template.content.match(
  /<el-table-column label="损耗数量（支）"[^>]*>\s*<template #default="\{ row \}">([\s\S]*?)<\/template>\s*<\/el-table-column>/
)[1])
const rowMethods = compileMethods(['getPqcProcessForTaskOption', 'getPqcTaskDraftKey', 'createPqcTaskDraftState',
  'getPqcTaskDraft', 'persistCurrentPqcTaskDraft', 'normalizePqcQuantity', 'getPqcInspectionQuantityForTask',
  'updatePqcRouteRowScrapQuantity', 'markPqcTaskTouched', 'isPqcInspectionRowSigned', 'isPqcReceiptAwaitingDetail', 'requirePqcScrapQuantity',
  'assertPqcSignatureAndQuantityReady', 'buildPqcInspectionSubmitPayloadForTask', 'syncPqcSubmissionReceipts',
  'withPqcTaskOptions', 'updatePqcSubmittedTasksInProcess', 'syncPqcSubmittedTasksInProcessOptions'])

function scrapRows() {
  const task = (pqcTaskId, qaProcessId, inspectionType) => ({ pqcTaskId, qaProcessId, inspectionType,
    regulationVersionId: 20, taskStatus: 'PENDING', plannedInspectionQuantity: 5, quantitySourceEventId: 7 })
  const first = task(1, 10, 'FIRST'), patrol = task(2, 10, 'PATROL'), final = task(3, 11, 'FINAL')
  const processes = [10, 11].map(qaProcessId => ({ activeOrderId: 8, regulationVersionId: 20, qaProcessId,
    pqcTaskOptions: [first, patrol, final].filter(t => t.qaProcessId === qaProcessId) }))
  const deviceState = { selectedProcess: processes[0], processOptions: processes, selectedEmployee: { userId: 1 } }
  const deps = {
    displayDecimal: decimalModule.displayDecimal, deviceState, allSwitchablePqcProcessOptions: computed(() => deviceState.processOptions),
    isFrontlinePqcProcess: p => !!p?.pqcTaskOptions, getPqcTaskOptions: p => p.pqcTaskOptions,
    activePqcTaskOptionId: ref(1), pqcTaskDrafts: reactive({}), pqcDraft: reactive({}), pqcTouchedTaskIds: new Set(),
    isPqcProcessNavigationBlocked: ref(false), pqcBatchSignatureValidating: ref(false),
    PQC_INSPECTION_RULE_LABELS: { FIRST: '首检', PATROL: '巡检', FINAL: '末检' },
    pqcSignaturePassword: ref(''), FRONTLINE_FIELD_CODES: { PQC_RESULT: 'result' },
    assertPqcInspectionDisplayFieldsReady() {}, assertPqcSubmissionSampleQuantitiesForTask() {},
    resolvePqcResultForTask: () => '合格', buildPqcItemResultsPayload: () => [], buildPqcItemDetailsPayload: () => [],
    buildPqcPieceValuesPayloadForTask: () => ({}), buildPqcSelectedProcessSnapshot: p => p, formatLocalDateTime: () => ''
  }
  const methods = new Function(...Object.keys(deps), rowMethods)(...Object.values(deps))
  const cell = taskOption => renderScrap(proxyRefs({ ...deps, ...methods,
    row: { taskOption, ruleKey: taskOption?.inspectionType, item: { label: '外观' } } }), [])
  const edit = (task, value) => cell(task).props.onInput({ target: { value: String(value), valueAsNumber: Number(value) } })
  return { ...deps, ...methods, first, patrol, final, cell, edit }
}

test('the editable cell, signature request and raw record agree for each inspection task', () => {
  const h = scrapRows()
  const tasks = [h.first, h.patrol, h.final]
  assert.deepEqual(tasks.map(t => h.cell(t).props.value), [0, 0, 0])
  h.edit(h.first, 2)
  h.edit(h.patrol, 5)
  h.persistCurrentPqcTaskDraft()
  assert.deepEqual([...h.pqcTouchedTaskIds], [1, 2])
  const batch = tasks.map(h.buildPqcInspectionSubmitPayloadForTask)
  assert.deepEqual(batch.map(p => [p.scrapQuantity, p.rawPayload.pqcDraft.scrapQuantity]), [[2, 2], [5, 5], [0, 0]])
  h.edit(h.first, 0)
  assert.equal(h.buildPqcInspectionSubmitPayloadForTask(h.first).scrapQuantity, 0)
})

test('rejected inspections retain the original loss until edited; signed rows only show saved values', () => {
  const h = scrapRows()
  h.patrol.returnedSubmission = { pqc: { actualInspectionQuantity: 5, scrapQuantity: 3, items: [] } }
  assert.equal(h.cell(h.patrol).props.value, 3)
  h.edit(h.patrol, 1)
  assert.equal(h.buildPqcInspectionSubmitPayloadForTask(h.patrol).scrapQuantity, 1)
  for (const taskStatus of ['SUBMITTED', 'CONFIRMED']) {
    const saved = h.cell({ ...h.patrol, taskStatus, submittedInspection: { scrapQuantity: 4 } })
    assert.equal(saved.children[0].children, '4')
  }
  assert.notEqual(h.cell(undefined).type, 'input')
})

test('empty, fractional, negative and excessive loss block signing and are not rounded or submitted', () => {
  const h = scrapRows()
  for (const value of ['', 1.5, -1, 6]) {
    h.edit(h.patrol, value)
    assert.throws(() => h.assertPqcSignatureAndQuantityReady(false, h.patrol), /损耗数量/)
    assert.throws(() => h.buildPqcInspectionSubmitPayloadForTask(h.patrol), /损耗数量/)
  }
})

test('signing across processes locks the submitted rows without erasing other loss drafts', () => {
  const h = scrapRows()
  h.edit(h.patrol, 3)
  const receipts = [{ pqcTaskId: 1, pqcEventId: 8 }, { pqcTaskId: 3, pqcEventId: 9 }]
  h.syncPqcSubmittedTasksInProcessOptions(h.deviceState.selectedProcess, new Set([1, 3]), new Map())
  h.syncPqcSubmissionReceipts(8, receipts)
  const tasks = h.deviceState.processOptions.flatMap(p => p.pqcTaskOptions)
  assert.deepEqual(tasks.map(t => t.taskStatus), ['SUBMITTED', 'PENDING', 'SUBMITTED'])
  assert.equal(h.cell(tasks[1]).props.value, 3)
  assert.equal(h.buildPqcInspectionSubmitPayloadForTask(tasks[1]).scrapQuantity, 3)
})

test('actual quantities can exceed the work order and remain valid for submission', () => {
  const h = harness()
  const input = { value: '3000' }
  h.updatePqcQuantity('inspectionQuantity', { target: input })
  assert.equal(input.value, '3000')
  assert.equal(h.getPqcInspectionQuantityForItem(h.task, 'A'), 3000)
  h.adjustPqcQuantity('inspectionQuantity', 1)
  assert.equal(h.stored.inspectionQuantity, 3001)
  assert.doesNotThrow(() => h.assertPqcSignatureAndQuantityReady())
})

test('daily table scope contains only selected processes and tasks on the selected date, while retaining final tasks', () => {
  const declaration = ast.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations[0].name.getText(ast) === 'selectedPqcDailyProcesses')
  const run = ts.transpileModule(declaration.getText(ast) + '\nreturn selectedPqcDailyProcesses', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const date = ref('2026-12-03')
  const selectedIds = ref(new Set([2]))
  const tasks = [
    { pqcTaskId: 1, inspectionRuleKey: 'FIRST', businessDate: '2026-12-02' },
    { pqcTaskId: 2, inspectionRuleKey: 'FIRST', businessDate: '2026-12-03' },
    { pqcTaskId: 3, inspectionRuleKey: 'PATROL', businessDate: '2026-12-03' },
    { pqcTaskId: 4, inspectionRuleKey: 'FINAL', businessDate: '2026-12-01' }
  ]
  const processes = ref([1, 2, 3].map(qaProcessId => ({ qaProcessId, pqcTaskOptions: tasks })))
  const daily = new Function('computed', 'allSwitchablePqcProcessOptions', 'selectedPqcDailyProcessIds', 'selectedPqcBusinessDate',
    run)(computed, processes, selectedIds, date)
  assert.deepEqual(daily.value.map(process => process.qaProcessId), [2])
  assert.deepEqual(daily.value[0].pqcTaskOptions.map(task => task.pqcTaskId), [2, 3, 4])
  date.value = '2026-12-02'
  selectedIds.value = new Set([1, 3])
  assert.deepEqual(daily.value.map(process => process.qaProcessId), [1, 3])
  assert.deepEqual(daily.value[0].pqcTaskOptions.map(task => task.pqcTaskId), [1, 4])
  assert.equal(processes.value[0].pqcTaskOptions.length, 4, 'date filtering must not remove saved tasks')
})
