const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const file = path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const { descriptor } = parse(fs.readFileSync(file, 'utf8'))
const ast = ts.createSourceFile('panel.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declarations = new Map(ast.statements.filter(ts.isVariableStatement).flatMap(statement =>
  statement.declarationList.declarations.map(d => [d.name.getText(ast), statement.getText(ast)])))
function load(names, deps) {
  deps = { pqcPostSubmitRefreshing: ref(false), confirmPqcPieceContextSwitch: () => true, ...deps }
  const code = names.map(name => { assert.ok(declarations.has(name), name); return declarations.get(name) }).join('\n')
  return new Function(...Object.keys(deps), ts.transpileModule(code + `\nreturn { ${names.join(',')} }`,
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)(...Object.values(deps))
}
test('completed tasks remain browsable alongside pending tasks; cancelled and malformed tasks do not', () => {
  const { getBrowsablePqcTaskOptions } = load(['getBrowsablePqcTaskOptions'], {
    selectedPqcBusinessDate: ref('2026-12-14'),
    resolveFrontlinePqcTaskInvalidFields: option => option.valid ? [] : ['task identity']
  })
  const tasks = ['PENDING', 'SUBMITTED', 'CONFIRMED', 'CANCELLED'].map((taskStatus, i) => ({ pqcTaskId: i, businessDate: '2026-12-14', taskStatus, valid: true }))
  tasks.push({ pqcTaskId: 10, businessDate: '2026-12-13', taskStatus: 'SUBMITTED', valid: true })
  tasks.push({ taskStatus: 'SUBMITTED', valid: false })
  assert.deepEqual(getBrowsablePqcTaskOptions({ pqcTaskOptions: tasks }).map(t => t.taskStatus), ['PENDING', 'SUBMITTED', 'CONFIRMED'])
})
test('card and task switching display persisted sample counts and loss, without substituting the plan or draft', () => {
  const activePqcTaskOption = ref({ taskStatus: 'SUBMITTED', plannedInspectionQuantity: 80,
    submittedInspection: { scrapQuantity: 2, items: [
      { itemCode: 'A', sampleValues: ['合格', '不合格', '合格'] },
      { itemCode: 'B', sampleValues: ['1.2'] }
    ] } })
  const activePqcTabKey = ref('A')
  const h = load(['pqcSelectedTaskReadonly', 'pqcSubmittedItem', 'pqcDisplayedScrapQuantity', 'pqcSelectedItemQuantity'], {
    computed, activePqcTaskOption, activePqcTabKey, pqcDraft: reactive({ scrapQuantity: 99 }), getPqcItemQuantity: () => 80
  })
  assert.equal(h.pqcSelectedItemQuantity.value, 3)
  assert.equal(h.pqcDisplayedScrapQuantity.value, 2)
  activePqcTabKey.value = 'B'
  assert.equal(h.pqcSelectedItemQuantity.value, 1)
  activePqcTaskOption.value = { taskStatus: 'CONFIRMED', submittedInspection: {
    scrapQuantity: 0, items: [{ itemCode: 'B', sampleValues: ['5', '6'] }] } }
  assert.equal(h.pqcSelectedItemQuantity.value, 2)
  assert.equal(h.pqcDisplayedScrapQuantity.value, 0)
  activePqcTaskOption.value = { taskStatus: 'PENDING' }
  assert.equal(h.pqcSelectedTaskReadonly.value, false)
  assert.equal(h.pqcSelectedItemQuantity.value, 80)
  assert.equal(h.pqcDisplayedScrapQuantity.value, 99)
})
test('submitted quantity changes and reset cannot mutate the draft even if handlers are invoked', () => {
  const h = load(['setPqcQuantity', 'handleResetPqc'], { pqcSelectedTaskReadonly: ref(true) })
  assert.doesNotThrow(() => h.setPqcQuantity('inspectionQuantity', 100))
  assert.doesNotThrow(() => h.setPqcQuantity('scrapQuantity', 10))
  assert.doesNotThrow(() => h.handleResetPqc())
})
test('submitted task disables formal submission', () => {
  const h = load(['isPqcSubmitBlocked'], { computed, pqcSelectedTaskReadonly: ref(true) })
  assert.equal(h.isPqcSubmitBlocked.value, true)
})
test('completed patrol rounds can be selected for viewing; cancelled rounds and navigation locks cannot', () => {
  const selector = fs.readFileSync(path.join(path.dirname(file), 'FrontlinePqcInspectionTypeSelector.vue'), 'utf8')
  const content = parse(selector).descriptor.scriptSetup.content
  const selectorAst = ts.createSourceFile('selector.ts', content, ts.ScriptTarget.Latest, true)
  const selectRound = selectorAst.statements.find(s => ts.isFunctionDeclaration(s) && s.name.text === 'selectRound')
  const props = { disabled: false, patrolRounds: [{ roundNo: 1, pendingCount: 0, cancelled: false },
    { roundNo: 2, pendingCount: 0, cancelled: true }] }
  const events = []
  const select = new Function('props', 'patrolDialog', 'emit', ts.transpileModule(selectRound.getText(selectorAst) + '\nreturn selectRound',
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)(props, ref({ close() {} }), (...args) => events.push(args))
  select(1)
  select(2)
  props.disabled = true
  select(1)
  assert.deepEqual(events, [['select-round', 1]])
})
test('PQC panel script and template compile', () => {
  const script = compileScript(descriptor, { id: 'pqc-submitted' })
  const result = compileTemplate({ id: 'pqc-submitted', source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(result.errors, [])
})

test('submitted result cards derive bulk status from formal samples, including mixed and empty results', () => {
  const pqcSubmittedItem = ref({ sampleValues: ['合格', '合格'] })
  const h = load(['isPqcSubmittedChoiceActive'], { pqcSubmittedItem })
  assert.equal(h.isPqcSubmittedChoiceActive('合格'), true)
  assert.equal(h.isPqcSubmittedChoiceActive('不合格'), false)
  pqcSubmittedItem.value.sampleValues = ['合格', '不合格']
  assert.equal(h.isPqcSubmittedChoiceActive('合格'), false)
  assert.equal(h.isPqcSubmittedChoiceActive('不合格'), false)
  pqcSubmittedItem.value.sampleValues = ['不合格']
  assert.equal(h.isPqcSubmittedChoiceActive('不合格'), true)
  pqcSubmittedItem.value.sampleValues = []
  assert.equal(h.isPqcSubmittedChoiceActive('合格'), false)
})

test('signed receipt before detail sync does not present a missing sample or pending judgement', () => {
  const h = load(['getPqcInspectionRowQuantity', 'getPqcInspectionRowJudgement', 'getPqcInspectionRowResultSummary',
    'isPqcInspectionRowSigned', 'isPqcReceiptAwaitingDetail'], {
    getPqcItemJudgement: () => '合格', getPqcDisplayedPieceValues: () => ['合格'], getPqcUniformChoiceResult: () => '合格'
  })
  const row = { item: { type: 'choice' }, isApplicable: true, taskOption: { taskStatus: 'SUBMITTED', submittedEventId: 45 } }
  assert.equal(h.getPqcInspectionRowQuantity(row), '待同步')
  assert.equal(h.getPqcInspectionRowJudgement(row), '待同步')
  assert.equal(h.getPqcInspectionRowResultSummary(row), '已签署，明细待同步')
  row.taskOption.submittedInspection = { items: [{ sampleValues: ['合格'] }] }
  assert.equal(h.getPqcInspectionRowQuantity(row), 1)
  assert.equal(h.getPqcInspectionRowJudgement(row), '合格')
  assert.equal(h.getPqcInspectionRowResultSummary(row), '合格')
})

test('submitted result detail copies formal samples and never saves or bulk-modifies them', async () => {
  const activePqcResultDetail = ref()
  const pqcResultDetailValues = ref([])
  const errors = []
  const h = load(['openPqcInspectionRowResultDetail', 'closePqcInspectionRowResultDetail',
    'activePqcResultDetailEditable', 'activePqcResultDetailSamples', 'getPqcDisplayedPieceValues',
    'getPqcInspectionRowQuantity', 'isPqcInspectionRowSigned', 'isPqcReceiptAwaitingDetail', 'updatePqcResultDetailChoice',
    'setAllPqcResultDetailChoices', 'savePqcInspectionRowResultDetail'], {
    computed, activePqcResultDetail, pqcResultDetailValues, showFrontlineError: message => errors.push(message),
    getPqcNumericDraftValues: () => ['99'], pqcEmptyInspectionQuantities: new Set(),
    getPqcInspectionRowQuantityKey: () => '31:A'
  })
  for (const [taskStatus, type, samples] of [
    ['SUBMITTED', 'choice', ['合格', '不合格']], ['CONFIRMED', 'number', ['0.5', '0.6']]
  ]) {
    const taskOption = { taskStatus, submittedInspection: { items: [{ itemCode: 'A', sampleValues: samples }] } }
    const row = { ruleKey: 'FIRST', item: { type, key: 'A', firstInspectionQuantity: 8 }, taskOption, isApplicable: true }
    await h.openPqcInspectionRowResultDetail(row)
    assert.equal(h.getPqcInspectionRowQuantity(row), samples.length)
    assert.deepEqual(h.activePqcResultDetailSamples.value.map(sample => sample.value), samples)
    assert.equal(h.activePqcResultDetailEditable.value, false)
    assert.deepEqual(pqcResultDetailValues.value, samples)
    assert.notEqual(pqcResultDetailValues.value, samples)
    const expected = samples.slice()
    h.updatePqcResultDetailChoice(1, false)
    h.setAllPqcResultDetailChoices('合格')
    h.savePqcInspectionRowResultDetail()
    assert.deepEqual(pqcResultDetailValues.value, expected)
    h.closePqcInspectionRowResultDetail()
    assert.equal(activePqcResultDetail.value, undefined)
    assert.deepEqual(samples, expected)
  }
  assert.deepEqual(errors, [])
  const missing = { ruleKey: 'FIRST', item: { type: 'number', key: 'A', firstInspectionQuantity: 8 },
    taskOption: { taskStatus: 'SUBMITTED' }, isApplicable: true }
  await h.openPqcInspectionRowResultDetail(missing)
  assert.equal(h.getPqcInspectionRowQuantity(missing), '未取得样本')
  assert.deepEqual(pqcResultDetailValues.value, [])
  assert.match(errors[0], /尚未取得.*正式样本/)
  assert.equal(activePqcResultDetail.value, undefined)
  await h.openPqcInspectionRowResultDetail({ isApplicable: false })
  assert.equal(activePqcResultDetail.value, undefined)
})
