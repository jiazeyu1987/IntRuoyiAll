const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const panel = fs.readFileSync(`${__dirname}/FrontlineFixedTemplatePanel.vue`, 'utf8').replace(/\r\n/g, '\n')
const { descriptor } = parse(panel)
const ast = ts.createSourceFile('panel.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['normalizePqcQuantity', 'setPqcQuantity', 'updatePqcQuantity', 'adjustPqcQuantity',
  'getPqcInspectionQuantityForTask', 'getPqcInspectionQuantityForItem',
  'getPqcItemQuantity', 'pqcSelectedItemQuantity', 'pqcSelectedItemMinimum',
  'getPqcPlannedQuantityForItem', 'resizePqcPieceValuesForCurrentTask', 'assertPqcSignatureAndQuantityReady',
  'ensurePqcPieceValuesForTask', 'getPqcStoredPieceValuesForTask', 'getPqcStoredPieceValues']
const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.every(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const executable = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
  `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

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
    pqcSignaturePassword: ref(''), pqcPieceValues: { A: ['合格'], B: ['合格', '不合格'] },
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
  assert.deepEqual(h.pqcPieceValues.B, ['合格', '不合格'])
  h.pqcPieceValues.B.push('合格')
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
  h.pqcDraft.scrapQuantity = 5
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
  assert.doesNotMatch(template, /data-pqc-setup-collapse|工序与检验类型设置|frontline-pqc-quantity-toolbar/)
  assert.doesNotMatch(template, /frontlinePqcInspectionTotal|frontlinePqcInspectionQuantity|frontlinePqcScrapQuantity/)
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
