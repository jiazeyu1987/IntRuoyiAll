const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { ref } = require('vue')
const { parse } = require('vue/compiler-sfc')

const source = fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', 'utf8')
const script = parse(source).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
function load(names, deps) {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.every(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') +
    `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}

const task = (id, qaProcessId, businessDate, inspectionRuleKey) => ({
  pqcTaskId: id,
  qaProcessId,
  businessDate,
  inspectionRuleKey,
  roundNo: 1,
  taskStatus: 'PENDING',
  inspectionItems: [{ itemCode: 'A' }]
})
const process = (qaProcessId, tasks = []) => ({
  qaProcessId, regulationVersionId: 20, pqcTaskOptions: tasks,
  inspectionTypeRules: [{ key: 'FIRST', required: true }, { key: 'PATROL', required: true }],
  inspectionItems: [{ itemCode: 'A', applicableInspectionTypes: ['FIRST', 'PATROL'] }]
})

test('the fill page has no entry point for creating additional inspection tasks', () => {
  assert.doesNotMatch(script, /createFrontlinePqcDailySelection|createFrontlinePqcFinalInspection|createFrontlinePqcPatrolRound/)
})

test('opening a date derives only that day’s selected process set', () => {
  const options = ref([
    process(31, [task(311, 31, '2026-12-14', 'FIRST'), task(312, 31, '2026-12-13', 'PATROL')]),
    process(32, [task(321, 32, '2026-12-13', 'FIRST')])
  ])
  const selectedPqcDailyProcessIds = ref(new Set())
  const { setPqcDailyProcessSelectionFromTasks } = load(['setPqcDailyProcessSelectionFromTasks'], {
    allSwitchablePqcProcessOptions: options,
    selectedPqcDailyProcessIds
  })
  setPqcDailyProcessSelectionFromTasks('2026-12-14')
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [31])
  setPqcDailyProcessSelectionFromTasks('2026-12-13')
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [31, 32])
})

test('an explicit return or handoff can still select its original date and round', () => {
  const extra = { ...task(313, 31, '2026-12-15', 'PATROL'), roundNo: 3 }
  const original = task(312, 31, '2026-12-14', 'PATROL')
  const { getPqcTaskOptionsByRule } = load(['getBrowsablePqcTaskOptions', 'getPqcTaskOptionsForInspectionItem', 'getPqcTaskOptionsByRule'], {
    selectedPqcBusinessDate: ref(extra.businessDate), selectedPqcPatrolRound: ref(3),
    pqcTaskOptionIncludesItem: () => true, resolveFrontlinePqcTaskInvalidFields: () => []
  })
  assert.deepEqual(getPqcTaskOptionsByRule(process(31, [original, extra]), 'PATROL'), [extra])
})
