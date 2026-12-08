const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/scheduler-workbench/index.vue'), 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('workbench.ts', script, ts.ScriptTarget.Latest, true)
const handlers = ['buildScheduleRulesPayload', 'saveSchedulerSettings'].map(name => {
  const node = ast.statements.find(item => item.declarationList?.declarations.some(d => d.name.text === name))
  assert.ok(node, `Missing handler: ${name}`)
  return node.getText(ast)
}).join('\n')
const code = ts.transpileModule(handlers + '\nreturn saveSchedulerSettings', {
  compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
}).outputText

function harness(options = {}) {
  const calls = []
  const error = new Error('test failure')
  const step = async name => {
    calls.push(name)
    if (options.fail === name) throw error
  }
  const bindings = {
    schedulerSettingsLoaded: { value: options.loaded !== false },
    schedulerSettingsSaving: { value: false },
    schedulerSettingsSaveError: { value: '' },
    schedulerSettingsDialogVisible: { value: true },
    activeSchedulerSettingsTab: { value: 'policy' },
    shiftHoursForm: { shiftHours: options.shiftHours ?? 8.5 },
    shiftHoursSetting: { value: {} },
    scheduleRulesForm: { skipStatutoryHolidays: true, weekendRestMode: 'SINGLE', dateShiftModeByDate: { '2026-12-10': 'NIGHT' } },
    policySettingsForm: { nightlyReplanTime: '03:00', defaultWorkerQuantity: 7, manualReplanReason: '旧原因', manualReplanPreserveManualTasks: false, defaultScheduleUseEnabled: false, defaultNightShiftEnabled: false },
    shiftHoursFormRef: { value: { validate: () => step('validate-shifts') } },
    policySettingsFormRef: { value: { validate: () => step('validate-policy') } },
    SchedulerWorkbenchApi: {
      saveShiftHoursSetting: async payload => { await step('save-shifts'); calls.push(['shifts', payload]); return payload },
      savePolicySettings: async payload => { await step('save-policy'); calls.push(['policy', payload]); return payload }
    },
    ProScheduleCalendarApi: { updateRules: async payload => { await step('save-rules'); calls.push(['rules', payload]) } },
    loadSummary: async () => { await step('summary'); if (options.waitForRefresh) await options.waitForRefresh },
    loadProcessWipStatistics: () => step('wip'),
    resolveSchedulerWorkbenchErrorMessage: e => e.message,
    ElMessage: { success: message => calls.push(['success', message]) }
  }
  const save = new Function(...Object.keys(bindings), code)(...Object.values(bindings))
  return { save, calls, error, ...bindings }
}

test('one save validates all tabs, persists every section, refreshes and closes', async () => {
  const h = harness()
  await h.save()
  assert.deepEqual(h.calls.slice(0, 2), ['validate-shifts', 'validate-policy'])
  assert.deepEqual(h.calls.find(c => c[0] === 'shifts')[1], { shiftHours: 8.5 })
  assert.deepEqual(h.calls.find(c => c[0] === 'rules')[1], h.scheduleRulesForm)
  assert.deepEqual(h.calls.find(c => c[0] === 'policy')[1], { nightlyReplanTime: '03:00', defaultWorkerQuantity: 7, manualReplanReason: '', manualReplanPreserveManualTasks: true, defaultScheduleUseEnabled: true, defaultNightShiftEnabled: true, defaultScheduleCapacityMode: 'MANUAL_OVERRIDE' })
  assert.ok(h.calls.indexOf('save-shifts') < h.calls.indexOf('save-rules'))
  assert.ok(h.calls.indexOf('save-rules') < h.calls.indexOf('save-policy'))
  assert.ok(h.calls.indexOf('save-policy') < h.calls.indexOf('summary'))
  assert.equal(h.calls.filter(c => c[0] === 'success').length, 1)
  assert.equal(h.schedulerSettingsDialogVisible.value, false)
  assert.equal(h.schedulerSettingsSaving.value, false)
})

for (const tab of ['shifts', 'policy']) {
  test(`invalid ${tab} activates that tab before any writes`, async () => {
    const h = harness({ fail: `validate-${tab}` })
    await assert.rejects(h.save(), error => error === h.error)
    assert.equal(h.activeSchedulerSettingsTab.value, tab)
    assert.equal(h.schedulerSettingsDialogVisible.value, true)
    assert.equal(h.calls.some(c => typeof c === 'string' && c.startsWith('save-')), false)
    assert.ok(h.schedulerSettingsSaveError.value)
    assert.equal(h.schedulerSettingsSaving.value, false)
  })
}

for (const [fail, message] of [['save-shifts', '保存班次'], ['save-rules', '保存休息日规则'], ['save-policy', '保存排产策略'], ['summary', '刷新工作台']]) {
  test(`${fail} failure stays open and reports the failed section`, async () => {
    const h = harness({ fail })
    await assert.rejects(h.save(), error => error === h.error)
    assert.equal(h.schedulerSettingsDialogVisible.value, true)
    assert.ok(h.schedulerSettingsSaveError.value.startsWith(message + '失败：'))
    assert.equal(h.calls.some(c => c[0] === 'success'), false)
    assert.equal(h.schedulerSettingsSaving.value, false)
    if (fail === 'save-shifts') assert.equal(h.calls.includes('save-rules'), false)
    if (fail === 'save-rules') assert.equal(h.calls.includes('save-policy'), false)
  })
}

test('dialog closes only after refresh and repeated clicks cannot duplicate writes', async () => {
  let release
  const waitForRefresh = new Promise(resolve => { release = resolve })
  const h = harness({ waitForRefresh })
  const saving = h.save()
  await h.save()
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(h.schedulerSettingsDialogVisible.value, true)
  assert.equal(h.schedulerSettingsSaving.value, true)
  release()
  await saving
  assert.equal(h.calls.filter(c => c === 'save-shifts').length, 1)
  assert.equal(h.schedulerSettingsDialogVisible.value, false)
})

test('unloaded settings cannot be saved', async () => {
  const h = harness({ loaded: false })
  await assert.rejects(h.save(), /尚未成功加载/)
  assert.deepEqual(h.calls, [])
  assert.equal(h.schedulerSettingsDialogVisible.value, true)
})

test('invalid shift duration cannot reach persistence', async () => {
  const h = harness({ shiftHours: -1 })
  await assert.rejects(h.save(), /必须大于 0/)
  assert.equal(h.activeSchedulerSettingsTab.value, 'shifts')
  assert.equal(h.calls.some(c => typeof c === 'string' && c.startsWith('save-')), false)
})
