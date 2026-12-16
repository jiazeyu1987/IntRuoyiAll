const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')

const panelPath = path.resolve('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const source = fs.readFileSync(panelPath, 'utf8')
const ast = ts.createSourceFile('panel.ts', source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1], ts.ScriptTarget.Latest, true)
function load(names, deps) {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.every(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') +
    `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}

const makeProcess = (qaProcessId, tasks = []) => ({ qaProcessId, regulationVersionId: 9, pqcTaskOptions: tasks })
const makeTask = (qaProcessId, businessDate, inspectionRuleKey) => ({
  pqcTaskId: qaProcessId * 100 + (inspectionRuleKey === 'FIRST' ? 1 : 2),
  qaProcessId,
  businessDate,
  inspectionRuleKey,
  roundNo: 1
})

test('date selection contains only processes with first or patrol work on that date', () => {
  const today = '2026-12-14'
  const yesterday = '2026-12-13'
  const processA = makeProcess(1, [makeTask(1, today, 'FIRST'), makeTask(1, yesterday, 'PATROL')])
  const processB = makeProcess(2, [makeTask(2, yesterday, 'FIRST')])
  const allSwitchablePqcProcessOptions = ref([processA, processB])
  const selectedPqcDailyProcessIds = ref(new Set())
  const h = load(['setPqcDailyProcessSelectionFromTasks'], {
    allSwitchablePqcProcessOptions,
    selectedPqcDailyProcessIds
  })

  h.setPqcDailyProcessSelectionFromTasks(today)
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [1])
  h.setPqcDailyProcessSelectionFromTasks(yesterday)
  assert.deepEqual([...selectedPqcDailyProcessIds.value], [1, 2])
})

test('daily selection submits the chosen date and processes, then opens the first inspection', async () => {
  const businessDate = '2026-12-14'
  const processA = makeProcess(11)
  const processB = makeProcess(12)
  const selectedPqcDailyProcessIds = ref(new Set([11, 12]))
  const calls = []
  const errors = []
  const deviceState = reactive({ selectedActiveOrder: { activeOrderId: 50 }, processOptions: [] })
  const deps = {
    deviceState,
    selectedPqcDailyProcessIds,
    selectedPqcDailyProcesses: computed(() => deps.allSwitchablePqcProcessOptions.value
      .filter(process => selectedPqcDailyProcessIds.value.has(process.qaProcessId))
      .map(process => ({ ...process, pqcTaskOptions: process.pqcTaskOptions.filter(task =>
        task.businessDate === businessDate || task.inspectionRuleKey === 'FINAL') }))),
    selectedPqcBusinessDate: ref(businessDate),
    selectedPqcPatrolRound: ref(undefined),
    isPqcProcessNavigationBlocked: ref(false),
    pqcPatrolRoundCreating: ref(false),
    currentLoginUserId: ref(7),
    allSwitchablePqcProcessOptions: computed(() => deviceState.processOptions),
    persistCurrentPqcTaskDraft: () => calls.push('persist'),
    ProFeedbackApi: {
      createFrontlinePqcDailySelection: async request => { calls.push(request); return 4 },
      getPqcProcesses: async () => [
        { ...processA, pqcTaskOptions: [makeTask(11, businessDate, 'FIRST'), makeTask(11, businessDate, 'PATROL')] },
        { ...processB, pqcTaskOptions: [makeTask(12, businessDate, 'FIRST'), makeTask(12, businessDate, 'PATROL')] }
      ]
    },
    invalidateFrontlinePqcProcessCacheForActiveOrder: () => calls.push('invalidate'),
    selectPqcInspectionRule: async rule => calls.push(['select', rule]),
    showFrontlineError: error => errors.push(String(error)),
    resolveErrorMessage: error => error.message
  }
  const { createPqcDailyInspectionTasks } = load(['createPqcDailyInspectionTasks', 'setPqcDailyProcessSelectionFromTasks'], deps)
  await createPqcDailyInspectionTasks()

  assert.deepEqual(errors, [])
  assert.deepEqual(calls, [
    'persist',
    { activeOrderId: 50, businessDate, qaProcessIds: [11, 12] },
    'invalidate',
    ['select', 'FIRST']
  ])
  assert.equal(deps.pqcPatrolRoundCreating.value, false)
  assert.deepEqual(errors, [])
})

test('reset clears drafts only for submitted tasks, or all when no task ids are supplied', () => {
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(declaration =>
      ['clearPqcTaskDraftsByTaskIds', 'clearPqcLocalTaskData', 'resetPqcSubmissionDrafts'].includes(declaration.name.getText(ast))))
  assert.equal(statements.length, 3)
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n') +
    '\nreturn resetPqcSubmissionDrafts', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const drafts = { '1:11:version': { inspectionQuantity: 3 }, '1:21:version': { inspectionQuantity: 5 } }
  const pieces = { '1:11:version:item': ['合格'], '1:21:version:item': ['不合格'] }
  const equipment = { '11:item': { selectedEquipmentId: 31 }, '21:item': { selectedEquipmentId: 41 } }
  const touched = new Set([11, 21])
  const deps = {
    pqcTaskDrafts: drafts,
    pqcPieceValues: pieces,
    pqcItemSelections: equipment,
    pqcTouchedTaskIds: touched,
    selectedPqcDailyProcesses: { value: [{ pqcTaskOptions: [{ pqcTaskId: 21 }] }] },
    pqcDraft: {}, payloadPreview: {}, pqcSignatureDialogVisible: {}, pqcSignaturePassword: {},
    markPqcTaskSubmittedAndSelectNext() {},
    markPqcTasksSubmittedAndSelectNext() {}
  }
  const reset = new Function(...Object.keys(deps), code)(...Object.values(deps))
  reset([11])
  assert.deepEqual(Object.keys(drafts), ['1:21:version'])
  assert.deepEqual(pieces, { '1:21:version:item': ['不合格'] })
  assert.deepEqual(equipment, { '21:item': { selectedEquipmentId: 41 } })
  assert.deepEqual([...touched], [21])
  reset()
  assert.deepEqual(drafts, {})
  assert.deepEqual(pieces, {})
  assert.deepEqual(equipment, {})
})
