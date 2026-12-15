const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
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
  taskStatus: 'PENDING'
})
const process = (qaProcessId, tasks = []) => ({ qaProcessId, regulationVersionId: 20, pqcTaskOptions: tasks })

function createHarness(refreshedProcesses) {
  const date = '2026-12-14'
  const selectedPqcDailyProcessIds = ref(new Set([31, 32]))
  const calls = []
  const errors = []
  const deviceState = reactive({ selectedActiveOrder: { activeOrderId: 7 }, processOptions: [] })
  const deps = {
    deviceState,
    selectedPqcDailyProcessIds,
    selectedPqcBusinessDate: ref(date),
    selectedPqcPatrolRound: ref(undefined),
    isPqcProcessNavigationBlocked: ref(false),
    pqcPatrolRoundCreating: ref(false),
    currentLoginUserId: ref(8),
    allSwitchablePqcProcessOptions: computed(() => deviceState.processOptions),
    selectedPqcDailyProcesses: computed(() => deps.allSwitchablePqcProcessOptions.value
      .filter(value => selectedPqcDailyProcessIds.value.has(value.qaProcessId))
      .map(value => ({ ...value, pqcTaskOptions: value.pqcTaskOptions.filter(option =>
        option.businessDate === date || option.inspectionRuleKey === 'FINAL') }))),
    persistCurrentPqcTaskDraft: () => calls.push('persist'),
    ProFeedbackApi: {
      createFrontlinePqcDailySelection: async request => { calls.push(request); return 4 },
      getPqcProcesses: async () => refreshedProcesses
    },
    invalidateFrontlinePqcProcessCacheForActiveOrder: () => calls.push('invalidate'),
    selectPqcInspectionRule: async ruleKey => calls.push(['select', ruleKey]),
    showFrontlineError: error => errors.push(String(error)),
    resolveErrorMessage: error => error.message
  }
  return { ...deps, deps, calls, errors, create: load([
    'createPqcDailyInspectionTasks', 'setPqcDailyProcessSelectionFromTasks'
  ], deps).createPqcDailyInspectionTasks }
}

test('daily task creation sends the selected date and processes, then opens first inspection', async () => {
  const date = '2026-12-14'
  const h = createHarness([
    process(31, [task(311, 31, date, 'FIRST'), task(312, 31, date, 'PATROL')]),
    process(32, [task(321, 32, date, 'FIRST'), task(322, 32, date, 'PATROL')])
  ])
  await h.create()
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.calls, [
    'persist',
    { activeOrderId: 7, businessDate: date, qaProcessIds: [31, 32] },
    'invalidate',
    ['select', 'FIRST']
  ])
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
  assert.deepEqual(h.errors, [])
})

test('a successful write with incomplete refreshed tasks reports the saved selection', async () => {
  const date = '2026-12-14'
  const h = createHarness([process(31, [task(311, 31, date, 'FIRST')])])
  await h.create()
  assert.deepEqual(h.calls.slice(0, 3), [
    'persist',
    { activeOrderId: 7, businessDate: date, qaProcessIds: [31, 32] },
    'invalidate'
  ])
  assert.match(h.errors[0], /已创建 4 条首检和巡检记录.*任务缺失/)
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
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
