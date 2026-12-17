const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { ref, reactive } = require('vue')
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

function createHarness(refreshedProcesses) {
  const calls = []
  const errors = []
  const deviceState = reactive({ selectedActiveOrder: { activeOrderId: 7 }, processOptions: [] })
  const deps = {
    deviceState,
    isPqcProcessNavigationBlocked: ref(false),
    pqcPatrolRoundCreating: ref(false),
    currentLoginUserId: ref(8),
    persistCurrentPqcTaskDraft: () => calls.push('persist'),
    ProFeedbackApi: {
      createFrontlinePqcDailySelection: async request => { calls.push(request); return 4 },
      getPqcProcesses: async () => refreshedProcesses
    },
    invalidateFrontlinePqcProcessCacheForActiveOrder: () => calls.push('invalidate'),
    showPqcTaskDate: async day => calls.push(['show', day]),
    showFrontlineError: error => errors.push(String(error)),
    resolveErrorMessage: error => error.message
  }
  return { deps, calls, errors, create: load(['createPqcDailyInspectionTasks'], deps).createPqcDailyInspectionTasks }
}

test('daily task creation sends the confirmed date and processes, then shows that date', async () => {
  const date = '2026-12-14'
  const h = createHarness([
    process(31, [task(311, 31, date, 'FIRST'), task(312, 31, date, 'PATROL')]),
    process(32, [task(321, 32, date, 'FIRST'), task(322, 32, date, 'PATROL')])
  ])
  await h.create(date, [process(31), process(32)])
  assert.deepEqual(h.errors, [])
  assert.deepEqual(h.calls, [
    'persist',
    { activeOrderId: 7, businessDate: date, qaProcessIds: [31, 32] },
    'invalidate',
    ['show', date]
  ])
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
})

test('a successful write with incomplete refreshed tasks reports the saved selection', async () => {
  const date = '2026-12-14'
  const h = createHarness([process(31, [task(311, 31, date, 'FIRST')])])
  await h.create(date, [process(31), process(32)])
  assert.deepEqual(h.calls, [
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

for (const found of [true, false]) {
  test(`manual final inspection ${found ? 'opens the order-wide task' : 'reports missing readback instead of switching tasks'}`, async () => {
    const tasks = [task(1, 31, '2026-12-14', 'FIRST')]
    if (found) tasks.push(task(2, 31, '2026-12-17', 'FINAL'))
    const h = createHarness([process(31, tasks)])
    const selectedPqcPatrolRound = ref(3)
    h.deps.ProFeedbackApi.createFrontlinePqcFinalInspection = async id => h.calls.push(['create', id])
    const { createPqcFinalInspection } = load(['getPqcTaskOptions', 'refreshPqcRoundProcesses', 'createPqcFinalInspection'], {
      ...h.deps, selectedPqcPatrolRound, selectedPqcBusinessDate: ref('2026-12-14'),
      hasPqcTaskOptionSnapshot: option => option.taskStatus === 'PENDING',
      isFrontlinePqcProcess: process => Boolean(process?.qaProcessId),
      selectPqcInspectionRule: async rule => h.calls.push(['select', rule])
    })
    await createPqcFinalInspection()
    const expected = ['persist', ['create', 7], 'invalidate']
    if (found) expected.push(['select', 'FINAL'])
    assert.deepEqual(h.calls, expected)
    if (found) assert.deepEqual(h.errors, [])
    else assert.match(h.errors[0], /末检已创建.*未读取到可填写的末检任务/)
    assert.equal(selectedPqcPatrolRound.value, 3)
    assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
  })
}
