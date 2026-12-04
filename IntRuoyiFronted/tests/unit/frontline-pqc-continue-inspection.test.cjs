const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { computed, ref } = require('vue')
const { parse } = require('vue/compiler-sfc')

const source = fs.readFileSync('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', 'utf8')
const ast = ts.createSourceFile('panel.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function load(names, deps) {
  const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.every(d => names.includes(d.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n') +
    `\nreturn { ${names.join(',')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return new Function(...Object.keys(deps), code)(...Object.values(deps))
}

test('submitted and approved first inspections offer another first inspection; patrol offers another patrol', () => {
  const activePqcTaskOption = ref({ inspectionType: 'FIRST', taskStatus: 'CONFIRMED' })
  const process = { inspectionTypeRules: [{ key: 'PATROL', required: true }],
    inspectionItems: [{ applicableInspectionTypes: ['PATROL'] }] }
  const h = load(['pqcSelectedTaskReadonly', 'pqcNextInspectionAction'], {
    computed, activePqcTaskOption, deviceState: { selectedProcess: process }, isFrontlinePqcProcess: () => true
  })
  assert.equal(h.pqcNextInspectionAction.value, 'FIRST')
  activePqcTaskOption.value.taskStatus = 'SUBMITTED'
  assert.equal(h.pqcNextInspectionAction.value, 'FIRST')
  activePqcTaskOption.value.inspectionType = 'PATROL'
  assert.equal(h.pqcNextInspectionAction.value, 'PATROL')
  activePqcTaskOption.value.inspectionType = 'FINAL'
  assert.equal(h.pqcNextInspectionAction.value, undefined)
  activePqcTaskOption.value = { inspectionType: 'FIRST', taskStatus: 'PENDING' }
  assert.equal(h.pqcNextInspectionAction.value, undefined)
})

test('same-day first task selection prefers the newest round and preserves other stages', () => {
  const tasks = [
    { inspectionRuleKey: 'FIRST', businessDate: '2026-12-04', roundNo: 1 },
    { inspectionRuleKey: 'FIRST', businessDate: '2026-12-03', roundNo: 5 },
    { inspectionRuleKey: 'FIRST', businessDate: '2026-12-04', roundNo: 2 }
  ]
  const h = load(['getPqcTaskOptionsByRule'], {
    getPqcTaskOptionsForInspectionItem: () => tasks.slice(), selectedPqcPatrolRound: ref()
  })
  assert.deepEqual(h.getPqcTaskOptionsByRule({}, 'FIRST').map(t => t.roundNo), [2, 1, 5])
  assert.equal(tasks[0].roundNo, 1)
})

function harness(action = 'FIRST') {
  const calls = [], errors = []
  const activePqcTaskOption = ref({ pqcTaskId: 7, taskStatus: 'CONFIRMED' })
  const deps = { isPqcProcessNavigationBlocked: ref(false), pqcNextInspectionAction: ref(action),
    deviceState: { selectedProcess: {} }, activePqcTaskOption, isFrontlinePqcProcess: () => true,
    getPqcTaskOptionsByRule: () => [],
    selectPqcInspectionRule: async (...args) => calls.push(['select', ...args]),
    createPqcPatrolRound: async () => calls.push(['patrol']),
    persistCurrentPqcTaskDraft: () => calls.push(['draft']), pqcPatrolRoundCreating: ref(false),
    ProFeedbackApi: { createDailyFirstInspection: async id => calls.push(['first', id]) },
    refreshPqcRoundProcesses: async (...args) => {
      calls.push(['refresh', ...args])
      activePqcTaskOption.value = { pqcTaskId: 8, taskStatus: 'PENDING' }
    },
    showFrontlineError: e => errors.push(String(e)), resolveErrorMessage: e => e.message }
  return { deps, calls, errors, ...load(['continuePqcInspection'], deps) }
}

test('continue first creates and selects a fresh task without changing the signed record', async () => {
  const h = harness(), prior = h.deps.activePqcTaskOption.value
  await h.continuePqcInspection()
  assert.deepEqual(h.calls, [['draft'], ['first', 7], ['refresh', undefined, 'FIRST']])
  assert.equal(prior.taskStatus, 'CONFIRMED')
  assert.equal(h.deps.activePqcTaskOption.value.pqcTaskId, 8)
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
  assert.deepEqual(h.errors, [])
})

test('continue patrol uses the existing round creation flow and waiting blocks duplicate actions', async () => {
  const h = harness('PATROL')
  await h.continuePqcInspection()
  assert.deepEqual(h.calls, [['patrol']])
  h.deps.isPqcProcessNavigationBlocked.value = true
  await h.continuePqcInspection()
  assert.equal(h.calls.length, 1)
})

test('a failure to refresh after creation reports the saved action and releases the lock', async () => {
  const h = harness()
  h.deps.refreshPqcRoundProcesses = async () => { throw new Error('network failed') }
  const runtime = load(['continuePqcInspection'], h.deps)
  await runtime.continuePqcInspection()
  assert.match(h.errors[0], /首检已创建.*network failed/)
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
})
