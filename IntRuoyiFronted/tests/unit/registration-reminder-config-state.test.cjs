const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const drain = async () => { for (let i = 0; i < 30; i++) await Promise.resolve(); await vue.nextTick() }
const defaults = () => ({
  id: 1, enabled: true, dailyRunTime: '09:00', timezone: 'Asia/Shanghai',
  thresholdDaysJson: '[30,8,2,1]', rowVersion: 1,
  thresholdRecipientUserIds: { T_30: [], T_8: [], T_2: [], T_1: [], CE_T_18: [], CE_T_12: [], CE_T_3: [] }
})
function mount(path, api, props = { canUpdate: true }) {
  const descriptor = parse(fs.readFileSync('src/views/dcc/registration-certificate/config/' + path, 'utf8')).descriptor
  const script = compileScript(descriptor, { id: path })
  assert.deepEqual(compileTemplate({ id: path, source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  const exports = {}, messages = []
  const globals = { ref: vue.ref, reactive: vue.reactive, computed: vue.computed, onMounted: vue.onMounted, nextTick: vue.nextTick,
    useMessage: () => ({ error: text => messages.push(text), success: text => messages.push(text) }) }
  const js = ts.transpileModule(script.content, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText
  new Function('exports', 'require', ...Object.keys(globals), js)(exports, id => {
    if (id === 'vue') return vue
    if (id === '@/utils/errorMessage') {
      const loadTs = (file, requireModule) => {
        const exports = {}
        const js = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
          compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
        }).outputText
        new Function('exports', 'require', js)(exports, requireModule)
        return exports
      }
      return loadTs('src/utils/errorMessage.ts', dependency => {
        assert.equal(dependency, '../config/axios/errorCode')
        return loadTs('src/config/axios/errorCode.ts', dependency => { throw Error('unexpected import ' + dependency) })
      })
    }
    if (id === 'element-plus') return { ElCard: {} }
    if (id === '@/components/Dialog') return { Dialog: {} }
    if (id === '@/api/dcc/registrationCertificate/reminderConfig') return {
      getRegistrationCertificateReminderCompanies: async () => [{ id: 31, name: 'Company A' }, { id: 32, name: 'Company B' }],
      getRegistrationCertificateCompanyReminderConfig: api.getRegistrationCertificateReminderConfig,
      ...api
    }
    if (id === '@/api/dcc/registrationCertificate/handlingTasks') return api
    if (id === '@/utils/businessConfigAccess') return { hasExplicitConfigPermission: () => true }
    if (id === '@/api/system/user') return { getSimpleUserList: async () => [] }
    if (id.endsWith('.vue')) return { default: {} }
    throw Error('unexpected import ' + id)
  }, ...Object.values(globals))
  exports.default.render = () => vue.h('section')
  const renderer = vue.createRenderer({ createElement: () => ({ children: [] }), createComment: () => ({ children: [] }),
    createText: () => ({ children: [] }), insert: (c, p) => p.children.push(c), remove() {}, setText() {},
    setElementText() {}, patchProp() {}, parentNode: () => null, nextSibling: () => null })
  const app = renderer.createApp({ render: () => vue.h(exports.default, props) })
  const host = app.mount({ children: [] })
  return { state: host.$.subTree.component.setupState, app, messages }
}

test('actual schedule accepts the explicit default DTO empty lists as unconfigured without writing anything', async () => {
  let writes = 0
  const c = mount('components/ReminderScheduleSetting.vue', {
    getRegistrationCertificateReminderConfig: async () => defaults(),
    updateRegistrationCertificateReminderConfig: async () => { writes++ }
  })
  try {
    await drain()
    assert.equal(c.state.loaded, true)
    assert.equal(c.state.loadError, '')
    assert.equal(c.state.recipientsUnconfigured, true)
    assert.deepEqual(c.state.form.thresholdRecipientUserIds, defaults().thresholdRecipientUserIds)
    assert.equal(writes, 0)
  } finally { c.app.unmount() }
})

test('actual settings dialog allows explicitly choosing recipients after default initialization and saves only those choices', async () => {
  const writes = []
  const c = mount('ReminderConfigDialog.vue', {
    getRegistrationCertificateReminderConfig: async () => defaults(),
    updateRegistrationCertificateReminderConfig: async data => { writes.push(data); return { rowVersion: 2 } }
  })
  try {
    c.state.ownerCompanyId = 31
    await c.state.open()
    assert.equal(c.state.loaded, true)
    assert.equal(c.state.recipientsUnconfigured, true)
    for (const key of ['T_30', 'T_8', 'T_2', 'T_1', 'CE_T_18', 'CE_T_12', 'CE_T_3', 'CHANGE_CONFIRMATION']) {
      assert.deepEqual(c.state.formData.thresholdRecipientUserIds[key], [])
      c.state.formData.thresholdRecipientUserIds[key] = [101]
    }
    c.state.formRef = { validate: async () => true, clearValidate() {} }
    await c.state.submit()
    assert.equal(writes.length, 1)
    assert.equal(writes[0].ownerCompanyId, 31)
    assert.equal(writes[0].expectedRowVersion, 1)
    assert.deepEqual(writes[0].thresholdRecipientUserIds,
      { T_30: [101], T_8: [101], T_2: [101], T_1: [101], CE_T_18: [101], CE_T_12: [101], CE_T_3: [101], CHANGE_CONFIRMATION: [101] })
    assert.equal(c.state.dialogVisible, false)
  } finally { c.app.unmount() }
})

test('both actual configuration UIs reject partial and nonarray recipient shapes instead of treating them as defaults', async () => {
  for (const invalid of [{ T_30: [] }, { T_30: true, T_8: [], T_2: [], T_1: [], CE_T_18: [], CE_T_12: [], CE_T_3: [] }]) {
    let writes = 0
    const api = { getRegistrationCertificateReminderConfig: async () => ({ ...defaults(), thresholdRecipientUserIds: invalid }),
      updateRegistrationCertificateReminderConfig: async () => { writes++ } }
    const schedule = mount('components/ReminderScheduleSetting.vue', api)
    try {
      await drain()
      assert.equal(schedule.state.loaded, false)
      assert.match(schedule.state.loadError, /收件人必须为数组/)
    } finally { schedule.app.unmount() }
    const dialog = mount('ReminderConfigDialog.vue', api)
    try {
      dialog.state.ownerCompanyId = 31
      await assert.rejects(dialog.state.open(), /收件人必须为数组/)
      assert.equal(dialog.state.loaded, false)
      assert.equal(dialog.state.dialogVisible, false)
      assert.equal(writes, 0)
    } finally { dialog.app.unmount() }
  }
})


test('schedule shows separate domestic and CE windows and flags missing CE recipients', async () => {
  const data = defaults()
  for (const key of ['T_30', 'T_8', 'T_2', 'T_1']) data.thresholdRecipientUserIds[key] = [101]
  const c = mount('components/ReminderScheduleSetting.vue', {
    getRegistrationCertificateReminderConfig: async () => data,
    updateRegistrationCertificateReminderConfig: async () => { throw Error('unexpected write') }
  })
  try {
    await drain()
    assert.equal(c.state.loaded, true)
    assert.deepEqual(c.state.domesticThresholdMonths, [30, 8, 2, 1])
    assert.deepEqual(c.state.ceThresholdMonths, [18, 12, 3])
    assert.equal(c.state.recipientsUnconfigured, true)
    for (const key of ['CE_T_18', 'CE_T_12', 'CE_T_3']) c.state.form.thresholdRecipientUserIds[key] = [102]
    assert.equal(c.state.recipientsUnconfigured, false)
    c.state.form.thresholdRecipientUserIds.CE_T_12 = []
    assert.equal(c.state.recipientsUnconfigured, true)
  } finally { c.app.unmount() }
})


test('separate saves synchronize persisted values and version without overwriting the other editor draft', async () => {
  const config = defaults()
  const api = { getRegistrationCertificateReminderConfig: async () => config }
  const schedule = mount('components/ReminderScheduleSetting.vue', api)
  const recipients = mount('ReminderConfigDialog.vue', api)
  try {
    await drain()
    recipients.state.ownerCompanyId = 31
    await recipients.state.open()
    schedule.state.form.dailyRunTime = '10:30'
    recipients.state.formData.thresholdRecipientUserIds.T_30 = [101]
    const recipientResult = { ...config, rowVersion: 2, thresholdRecipientUserIds: { ...config.thresholdRecipientUserIds, T_30: [101] } }
    schedule.state.syncRecipientConfig(recipientResult)
    assert.equal(schedule.state.form.dailyRunTime, '10:30')
    assert.equal(schedule.state.form.rowVersion, 2)
    assert.deepEqual(schedule.state.form.thresholdRecipientUserIds.T_30, [101])
    recipients.state.formData.thresholdRecipientUserIds.T_8 = [202]
    recipients.state.syncScheduleConfig({ ...recipientResult, rowVersion: 3, dailyRunTime: '10:30' })
    assert.equal(recipients.state.formData.dailyRunTime, '10:30')
    assert.equal(recipients.state.formData.rowVersion, 3)
    assert.deepEqual(recipients.state.formData.thresholdRecipientUserIds.T_8, [202])
  } finally { schedule.app.unmount(); recipients.app.unmount() }
})


test('handling configuration rejects fractional deadlines and marks configured only after successful persistence', async () => {
  const writes = []
  const api = {
    getHandlingConfig: async () => null,
    saveHandlingConfig: async value => { writes.push(value); return { ...value, responsibleName: '注册负责人' } }
  }
  const c = mount('components/HandlingTaskSettings.vue', api)
  try {
    await drain()
    assert.equal(c.state.configured, false)
    Object.assign(c.state.form, { responsibleUserId: '101', projectUploadDays: 1.5, renewalDays: 30 })
    await c.state.save()
    assert.equal(writes.length, 0)
    assert.match(c.state.error, /整数/)
    c.state.form.projectUploadDays = 10
    await c.state.save()
    assert.equal(writes.length, 1)
    assert.equal(c.state.configured, true)
  } finally { c.app.unmount() }
  const readonly = mount('components/HandlingTaskSettings.vue', api, { canUpdate: false })
  try {
    await drain()
    Object.assign(readonly.state.form, { responsibleUserId: '101', projectUploadDays: 10, renewalDays: 30 })
    await readonly.state.save()
    assert.equal(writes.length, 1)
  } finally { readonly.app.unmount() }
})

test('configuration page compiles with all three configuration sections', () => {
  const descriptor = parse(fs.readFileSync('src/views/dcc/registration-certificate/config/index.vue', 'utf8')).descriptor
  const script = compileScript(descriptor, { id: 'config-page' })
  assert.deepEqual(compileTemplate({ id: 'config-page', source: descriptor.template.content,
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
})


test('refreshing recipients clears previous form validation', async () => {
  const c = mount('ReminderConfigDialog.vue', { getRegistrationCertificateReminderConfig: async () => defaults() })
  let cleared = 0
  try {
    c.state.formRef = { clearValidate: () => { cleared++ } }
    c.state.ownerCompanyId = 31
    await c.state.open()
    assert.equal(cleared, 1)
    c.state.ownerCompanyId = 31
    await c.state.open()
    assert.equal(cleared, 2)
  } finally { c.app.unmount() }
})


test('runtime settings save independently with unconfigured recipients and send no recipient data', async () => {
  const writes = []
  const c = mount('components/ReminderScheduleSetting.vue', {
    getRegistrationCertificateReminderConfig: async () => defaults(),
    updateRegistrationCertificateReminderSchedule: async data => {
      writes.push(data)
      return { ...defaults(), enabled: data.enabled, dailyRunTime: data.dailyRunTime, rowVersion: 2 }
    }
  })
  try {
    await drain()
    c.state.form.enabled = false
    c.state.form.dailyRunTime = '10:30'
    await c.state.handleSave()
    assert.deepEqual(writes, [{ enabled: false, dailyRunTime: '10:30', expectedRowVersion: 1 }])
    assert.equal(c.state.form.rowVersion, 2)
    assert.deepEqual(c.state.form.thresholdRecipientUserIds, defaults().thresholdRecipientUserIds)
  } finally { c.app.unmount() }
})


test('company selection loads only that company recipients and cannot save before selection', async () => {
  const writes = [], selected = []
  const api = {
    getRegistrationCertificateReminderConfig: async () => defaults(),
    getRegistrationCertificateCompanyReminderConfig: async id => {
      selected.push(id)
      const config = defaults()
      config.thresholdRecipientUserIds.CE_T_18 = [id === 31 ? 101 : 202]
      return config
    },
    updateRegistrationCertificateReminderConfig: async data => { writes.push(data); return { rowVersion: 2 } }
  }
  const c = mount('ReminderConfigDialog.vue', api)
  try {
    await c.state.open()
    c.state.formRef = { validate: async () => true, clearValidate() {} }
    await c.state.submit()
    assert.equal(writes.length, 0)
    c.state.ownerCompanyId = 31
    await c.state.open()
    assert.deepEqual(c.state.formData.thresholdRecipientUserIds.CE_T_18, [101])
    c.state.ownerCompanyId = 32
    await c.state.open()
    assert.deepEqual(c.state.formData.thresholdRecipientUserIds.CE_T_18, [202])
    assert.deepEqual(selected, [31, 32])
    await c.state.submit()
    assert.equal(writes[0].ownerCompanyId, 32)
    assert.deepEqual(writes[0].thresholdRecipientUserIds.CE_T_18, [202])
  } finally { c.app.unmount() }
})
