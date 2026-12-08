const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const dayjs = require('dayjs')
const { parse } = require('vue/compiler-sfc')
const source = file => parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content
const workbench = source('src/views/mes/pro/scheduler-workbench/index.vue')
const calendar = source('src/views/mes/pro/task/calendar/index.vue')
function binding(script, name, dependencies) {
  const ast = ts.createSourceFile('binding.ts', script, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
  assert.ok(statement, name)
  const code = ts.transpileModule(statement.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return Function(...Object.keys(dependencies), `${code}; return ${name}`)(...Object.values(dependencies))
}
test('manual start preview crosses month and ignores future simulation date', () => {
  const form = { manualReplanStartOffsetDays: 2 }
  const actual = binding(workbench, 'manualReplanStartDatePreview', {
    computed: fn => ({ get value() { return fn() } }),
    policySettingsForm: form,
    scheduleRulesForm: { simulationCurrentDate: '2035-01-01' },
    dayjs: () => dayjs('2026-12-31T12:00:00')
  })
  assert.equal(actual.value, '2027-01-02')
  form.manualReplanStartOffsetDays = 0
  assert.equal(actual.value, '2026-12-31')
  const submit = source('src/views/mes/pro/scheduleorder/index.vue')
  assert.match(submit, /const startDate = dayjs\(\).add\(settings.manualReplanStartOffsetDays, 'day'\).startOf\('day'\)/)
})
test('work order copy uses full code and reports clipboard rejection', async () => {
  const copied = [], successes = [], errors = []
  const copy = binding(calendar, 'copyDayWorkOrderCode', {
    navigator: { clipboard: { writeText: async value => copied.push(value) } },
    message: { success: text => successes.push(text), error: text => errors.push(text) }
  })
  await copy('881MO101955')
  assert.deepEqual(copied, ['881MO101955'])
  assert.equal(successes.length, 1)
  const fail = binding(calendar, 'copyDayWorkOrderCode', {
    navigator: { clipboard: { writeText: async () => { throw new Error('denied') } } },
    message: { success: text => successes.push(text), error: text => errors.push(text) }
  })
  await fail('881MO101955')
  assert.equal(successes.length, 1)
  assert.match(errors[0], /复制失败/)
})

test('settings drafts survive close, discard restores baseline, successful save alone advances baseline', async () => {
  const vue = require('vue')
  const ast = ts.createSourceFile('workbench.ts', workbench, ts.ScriptTarget.Latest, true)
  const a = workbench.indexOf('const loadedSettingsSnapshot')
  const b = workbench.indexOf('const routeActiveOrdersListRef', a)
  const code = ts.transpileModule(workbench.slice(a, b), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const forms = vue.reactive({ shifts: { shiftHours: 8 }, policy: { manualReplanStartOffsetDays: 1 }, rules: { weekendRestMode: 'DOUBLE' } })
  const loaded = vue.ref(false), saving = vue.ref(false), visible = vue.ref(true), error = vue.ref('')
  const scope = vue.effectScope()
  const state = scope.run(() => Function('ref', 'computed', 'watch', 'shiftHoursForm', 'policySettingsForm', 'scheduleRulesForm', 'schedulerSettingsLoaded', 'schedulerSettingsSaving', 'schedulerSettingsDialogVisible', 'schedulerSettingsSaveError', `${code}; return {settingsDirty, discardSettingsDraft}`)(
    vue.ref, vue.computed, vue.watch, forms.shifts, forms.policy, forms.rules, loaded, saving, visible, error))
  loaded.value = true
  await vue.nextTick()
  assert.equal(state.settingsDirty.value, false)
  forms.policy.manualReplanStartOffsetDays = 3
  assert.equal(state.settingsDirty.value, true)
  visible.value = false
  await vue.nextTick()
  visible.value = true
  await vue.nextTick()
  assert.equal(forms.policy.manualReplanStartOffsetDays, 3)
  assert.equal(state.settingsDirty.value, true)
  state.discardSettingsDraft()
  assert.equal(forms.policy.manualReplanStartOffsetDays, 1)
  assert.equal(state.settingsDirty.value, false)
  forms.policy.manualReplanStartOffsetDays = 4
  saving.value = true
  await vue.nextTick()
  visible.value = false
  saving.value = false
  await vue.nextTick()
  assert.equal(state.settingsDirty.value, false)
  forms.policy.manualReplanStartOffsetDays = 5
  visible.value = true
  saving.value = true
  await vue.nextTick()
  error.value = '保存失败'
  saving.value = false
  await vue.nextTick()
  assert.equal(state.settingsDirty.value, true)
  state.discardSettingsDraft()
  assert.equal(forms.policy.manualReplanStartOffsetDays, 4)
  scope.stop()
})
