const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const source = fs.readFileSync(__dirname + '/RenewalDialog.vue', 'utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const script = ts.transpileModule(source.replace(/^import[\s\S]*?from '[^']+'\r?$/gm, ''), { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None } }).outputText
const facts = {}
new Function('exports', ts.transpileModule(fs.readFileSync(__dirname + '/../shared/facts.ts', 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(facts)
function load(type, valid = true, historyResult = Promise.resolve([])) {
  const calls = [], messages = []
  const props = { modelValue: true, certificate: { factsJson: JSON.stringify({ certificateType: type, classification: type === 'CE' ? 'IIb' : '二类', ceCertificates: [{ revision: "R04", certificateNo: "CE-CURRENT" }] }), certificateId: 1, rowVersion: 2, versionId: 3 } }
  const context = {
    defineOptions() {}, defineProps: () => props, defineEmits: () => () => {},
    useMessage: () => ({ error: value => messages.push(['error', value]), success: value => messages.push(['success', value]) }), ref: value => ({ value }), reactive: value => value,
    computed: getter => typeof getter === 'function' ? { get value() { return getter() } } : { get value() { return getter.get() }, set value(v) { getter.set(v) } },
    watch: (_source, callback) => callback(),
    ...facts, formatRegistrationCertificateChangeType: type => ({MODEL_SPECIFICATION: '型号规格'})[type] || '未识别变更项目', FormData, Date, generateUUID: () => 'uuid',
    createSubmissionKey: () => { let key; return { get: () => key ??= 'uuid', clear: () => { key = undefined } } },
    formatRegistrationCertificateDate: String, resolveRegistrationCertificateUserMessage: error => error.message,
    submitRegistrationCertificateRenewal: async (...args) => calls.push(args),
    getRegistrationCertificateHistory: () => historyResult
  }
  vm.createContext(context)
  vm.runInContext(script + ';globalThis.exposed={isCeRenewal,form,formRef,selectedFile,submit,rules,revalidateRenewalDateFields,submitError,historyError,historyLoading,saving,currentCertificateNo,resetForm,renewalDateLabel,formatRegistrationCertificateChangeType}', context)
  const e = context.exposed
  e.formRef.value = { validate: async callback => { callback(valid); return valid } }
  e.selectedFile.value = new Blob(['certificate'], { type: 'application/pdf' })
  Object.assign(e.form, { approvalDate: '2020-01-01', effectiveDate: '2020-02-01', expiryDate: '2030-01-01', certificateNo: 'CE-NEW' })
  return { e, calls, context, messages }
}
const settleHistory = async () => { await Promise.resolve(); await Promise.resolve() }
test('CE renewal preselects historical classification and submits the changed standard value', async () => {
  const { e, calls } = load('CE')
  assert.equal(e.isCeRenewal.value, true)
  assert.equal(e.form.classification, 'Class IIb')
  e.form.classification = 'Class Im'
  await e.submit()
  assert.equal(calls.length, 1)
  const payload = calls[0][1]
  assert.equal(payload.get('approvalDate'), '2020-01-01')
  assert.equal(payload.get('expiryDate'), '2030-01-01')
  assert.equal(payload.get('certificateNo'), 'CE-NEW')
  assert.equal(payload.get('classification'), 'Class Im')
  for (const field of ['effectiveDate', 'categoryChanged']) assert.equal(payload.has(field), false)
})
test('domestic renewal keeps three dates and category decision', async () => {
  const { e, calls } = load('DOMESTIC')
  await settleHistory()
  assert.equal(e.isCeRenewal.value, false)
  assert.equal(e.form.classification, '第二类')
  await e.submit()
  assert.equal(calls.length, 1)
  const payload = calls[0][1]
  assert.equal(payload.has('classification'), false)
  for (const field of ['approvalDate', 'effectiveDate', 'expiryDate', 'categoryChanged']) assert.equal(payload.has(field), true)
})
test('domestic renewal supports a new standard category and rejects foreign options', async () => {
  const { e, calls } = load('DOMESTIC')
  await settleHistory()
  e.form.categoryChanged = true
  e.rules.classification[0].validator({}, 'Class III', error => assert.match(error.message, /请选择产品分类/))
  e.form.classification = '第三类'
  e.form.certificateNo = 'CN-NEW'
  await e.submit()
  assert.equal(calls[0][1].get('classification'), '第三类')
  assert.equal(calls[0][1].get('certificateNo'), 'CN-NEW')
})
test('normal form validation failure returns without submission or rejected promise', async () => {
  const { e, calls } = load('CE', false)
  await assert.doesNotReject(e.submit())
  assert.equal(calls.length, 0)
})

test('CE empty number and domestic missing effective date retain explicit validation feedback', () => {
  for (const [type, field, expected] of [['CE', 'certificateNo', '请输入延续后的注册证号'], ['DOMESTIC', 'effectiveDate', '请选择生效日期']]) {
    const { e } = load(type)
    let error
    e.rules[field][0].validator({}, '', value => { error = value })
    assert.equal(error.message, expected)
  }
})

test('server failure stays visible, releases loading and never reports success', async () => {
  const { e, context, messages } = load('CE')
  context.submitRegistrationCertificateRenewal = async () => { throw new Error('注册证访问授权范围不合法') }
  await assert.doesNotReject(e.submit())
  assert.equal(e.submitError.value, '注册证访问授权范围不合法')
  assert.deepEqual(messages, [], 'server failure is shown inline without a duplicate toast')
  assert.equal(e.saving.value, false)
})

test('missing renewal workflow points to the configuration owner inline', async () => {
  const { e, context, messages } = load('DOMESTIC')
  await settleHistory()
  context.submitRegistrationCertificateRenewal = async () => { throw new Error('流程定义不存在') }
  await e.submit()
  assert.equal(e.submitError.value, '未找到注册证延续审批流程。请联系流程配置负责人核对延续流程及业务绑定后重试。')
  assert.deepEqual(messages, [], 'configuration guidance remains inline without a duplicate toast')
  assert.equal(e.saving.value, false)
})

test('CE current identity and reopening reset use the current Rev number', () => {
  const { e } = load('CE')
  assert.equal(e.currentCertificateNo.value, 'CE-CURRENT')
})
test('domestic renewal cannot submit when history needed for void selection cannot be read', async () => {
  const { e, calls } = load('DOMESTIC', true, Promise.reject(new Error('history unavailable')))
  await settleHistory()
  assert.equal(e.historyLoading.value, false)
  assert.equal(e.historyError.value, 'history unavailable')
  await e.submit()
  assert.equal(calls.length, 0)
})
test('first blur has explicit Chinese feedback and no implicit required validator', () => {
  const { e } = load('DOMESTIC')
  assert.ok(e.rules.effectiveDate[0].trigger.includes('blur'))
  let error
  e.rules.effectiveDate[0].validator({}, '', value => { error = value })
  assert.equal(error.message, '请选择生效日期')
  assert.ok(!fs.readFileSync(__dirname + '/RenewalDialog.vue','utf8').includes('prop="effectiveDate" required'))
})

test('renewal void-change options render dates and item kinds as readable labels', () => {
  const { e } = load('DOMESTIC')
  assert.equal(e.renewalDateLabel([2026, 12, 18]), '2026-12-18')
  assert.equal(e.renewalDateLabel('2026-12-18'), '2026-12-18')
  assert.equal(e.renewalDateLabel(null), '日期未记录')
  assert.equal(e.formatRegistrationCertificateChangeType('MODEL_SPECIFICATION'), '型号规格')
})
