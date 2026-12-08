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
    loadedSettingsSnapshot: { value: 'old-snapshot' },
    schedulerSyncRetryNeeded: { value: false },
    serializeSettings: () => 'saved-snapshot',
    scheduleRulesForm: { skipStatutoryHolidays: true, weekendRestMode: 'SINGLE', dateShiftModeByDate: { '2026-12-10': 'NIGHT' } },
    policySettingsForm: { nightlyReplanTime: '03:00', defaultWorkerQuantity: 7, manualReplanReason: '旧原因', manualReplanPreserveManualTasks: false, defaultScheduleUseEnabled: false, defaultNightShiftEnabled: false },
    shiftHoursFormRef: { value: { validate: () => step('validate-shifts') } },
    policySettingsFormRef: { value: { validate: () => step('validate-policy') } },
    SchedulerWorkbenchApi: {
      saveSettings: async payload => {
        await step('save-settings')
        calls.push(['settings', payload])
        return { shiftHours: payload.shiftHours, rules: payload.rules, policy: payload.policy,
          schedulerSyncError: typeof options.syncError === 'function' ? options.syncError() : options.syncError }
      },
      saveShiftHoursSetting: () => { throw new Error('must use atomic settings endpoint') },
      savePolicySettings: () => { throw new Error('must use atomic settings endpoint') }
    },
    ProScheduleCalendarApi: { updateRules: () => { throw new Error('must use atomic settings endpoint') } },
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
  const payload = h.calls.find(c => c[0] === 'settings')[1]
  assert.deepEqual(payload.shiftHours, { shiftHours: 8.5 })
  assert.deepEqual(payload.rules, h.scheduleRulesForm)
  assert.deepEqual(payload.policy, { nightlyReplanTime: '03:00', defaultWorkerQuantity: 7, manualReplanReason: '', manualReplanPreserveManualTasks: true, defaultScheduleUseEnabled: true, defaultNightShiftEnabled: true, defaultScheduleCapacityMode: 'MANUAL_OVERRIDE' })
  assert.equal(h.calls.filter(c => c === 'save-settings').length, 1)
  assert.equal(payload.retrySchedulerSync, false)
  assert.ok(h.calls.indexOf('save-settings') < h.calls.indexOf('summary'))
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

for (const [fail, message] of [['save-settings', '保存排产设置失败：'], ['summary', '排产设置已保存，但刷新工作台失败：'], ['wip', '排产设置已保存，但刷新工作台失败：']]) {
  test(`${fail} failure stays open and reports the failed section`, async () => {
    const h = harness({ fail })
    await assert.rejects(h.save(), error => error === h.error)
    assert.equal(h.schedulerSettingsDialogVisible.value, true)
    assert.ok(h.schedulerSettingsSaveError.value.startsWith(message))
    assert.equal(h.calls.some(c => c[0] === 'success'), false)
    assert.equal(h.schedulerSettingsSaving.value, false)
    if (fail === 'save-settings') {
      assert.deepEqual(h.shiftHoursSetting.value, {})
      assert.equal(h.policySettingsForm.manualReplanReason, '旧原因')
      assert.equal(h.calls.includes('summary'), false)
      assert.equal(h.loadedSettingsSnapshot.value, 'old-snapshot')
    }
  })
}

test('committed settings with scheduler sync failure report saved status and retain committed baseline', async () => {
  let syncError = 'Quartz unavailable'
  const h = harness({ syncError: () => syncError })
  await assert.rejects(h.save(), /Quartz unavailable/)
  assert.equal(h.loadedSettingsSnapshot.value, 'saved-snapshot')
  assert.equal(h.schedulerSettingsDialogVisible.value, true)
  assert.match(h.schedulerSettingsSaveError.value, /^排产设置已保存，但同步定时调度失败：Quartz unavailable$/)
  assert.equal(h.calls.some(c => c[0] === 'success'), false)
  assert.equal(h.calls.includes('summary'), false)
  assert.equal(h.schedulerSyncRetryNeeded.value, true)
  syncError = undefined
  await h.save()
  assert.equal(h.calls.filter(c => c[0] === 'settings').at(-1)[1].retrySchedulerSync, true)
  assert.equal(h.schedulerSyncRetryNeeded.value, false)
  assert.equal(h.schedulerSettingsDialogVisible.value, false)
})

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
  assert.equal(h.calls.filter(c => c === 'save-settings').length, 1)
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

test('combined save requires both existing permissions in the UI', () => {
  const declaration = ast.statements.find(item => item.declarationList?.declarations.some(d => d.name.text === 'canUpdateSettings'))
  const compiled = ts.transpileModule(declaration.getText(ast) + '\nreturn canUpdateSettings', {
    compilerOptions: { target: ts.ScriptTarget.ES2020 }
  }).outputText
  for (const permissions of [[], ['mes:pro-scheduler-workbench:update'], ['mes:pro-task:create'],
    ['mes:pro-scheduler-workbench:update', 'mes:pro-task:create']]) {
    const allowed = new Function('computed', 'checkPermi', compiled)(fn => fn(), required => required.some(p => permissions.includes(p)))
    assert.equal(allowed, permissions.length === 2)
  }
})
