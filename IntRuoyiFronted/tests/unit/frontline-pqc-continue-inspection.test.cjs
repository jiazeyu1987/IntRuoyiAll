const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { ref } = require('vue')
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

function harness() {
  const calls = [], errors = []
  const activePqcTaskOption = ref({ pqcTaskId: 7, taskStatus: 'CONFIRMED' })
  const deps = { isPqcProcessNavigationBlocked: ref(false),
    deviceState: { selectedActiveOrder: { activeOrderId: 1 }, selectedProcess: {} }, activePqcTaskOption, isFrontlinePqcProcess: () => true,
    getPqcTaskOptionsByRule: () => [],
    selectPqcInspectionRule: async (...args) => calls.push(['select', ...args]),
    persistCurrentPqcTaskDraft: () => calls.push(['draft']), pqcPatrolRoundCreating: ref(false),
    selectedPqcGroupNo: ref(1), pqcInspectionGroups: ref([{ groupNo: 1 }]),
    clearPqcExecutionSelection: preserve => calls.push(['clear', preserve]),
    ProFeedbackApi: { createFrontlinePqcInspectionGroup: async id => { calls.push(['group', id]); return 2 } },
    refreshPqcRoundProcesses: async (...args) => {
      calls.push(['refresh', ...args])
      activePqcTaskOption.value = { pqcTaskId: 8, taskStatus: 'PENDING' }
      deps.pqcInspectionGroups.value.push({ groupNo: 2 })
    },
    showFrontlineError: e => errors.push(String(e)), resolveErrorMessage: e => e.message }
  return { deps, calls, errors, ...load(['createPqcInspectionGroup'], deps) }
}

test('tab add creates a new inspection group without changing the signed record', async () => {
  const h = harness(), prior = h.deps.activePqcTaskOption.value
  await h.createPqcInspectionGroup()
  assert.deepEqual(h.calls, [['draft'], ['group', 1], ['clear', true], ['refresh', undefined, 'FIRST']])
  assert.equal(h.deps.selectedPqcGroupNo.value, 2)
  assert.equal(prior.taskStatus, 'CONFIRMED')
  assert.equal(h.deps.activePqcTaskOption.value.pqcTaskId, 8)
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
  assert.deepEqual(h.errors, [])
})

test('group creation lock blocks duplicate actions', async () => {
  const h = harness()
  await h.createPqcInspectionGroup()
  assert.deepEqual(h.calls, [['draft'], ['group', 1], ['clear', true], ['refresh', undefined, 'FIRST']])
  h.deps.isPqcProcessNavigationBlocked.value = true
  await h.createPqcInspectionGroup()
  assert.equal(h.calls.length, 4)
})

test('a failure to refresh after creation reports the saved action and releases the lock', async () => {
  const h = harness()
  h.deps.refreshPqcRoundProcesses = async () => { throw new Error('network failed') }
  const runtime = load(['createPqcInspectionGroup'], h.deps)
  await runtime.createPqcInspectionGroup()
  assert.match(h.errors[0], /检验组已创建.*network failed/)
  assert.equal(h.deps.pqcPatrolRoundCreating.value, false)
})
