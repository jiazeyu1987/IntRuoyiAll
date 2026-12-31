const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const source = fs.readFileSync(__dirname + '/RenewalDialog.vue', 'utf8').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const script = ts.transpileModule(source.replace(/^import[\s\S]*?from '[^']+'\r?$/gm, ''), { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None } }).outputText
const facts = {}
const validity = {};new Function('exports', ts.transpileModule(fs.readFileSync(__dirname + '/../shared/validityDates.ts','utf8'), {compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText)(validity)
new Function('exports', ts.transpileModule(fs.readFileSync(__dirname + '/../shared/facts.ts', 'utf8'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText)(facts)
function load(type, valid = true, historyResult = Promise.resolve([])) {
  const calls = [], messages = []
  const props = { modelValue: true, certificate: { factsJson: JSON.stringify({ certificateType: type, classification: type === 'CE' ? 'IIb' : '二类', ceCertificates: [{ revision: "R04", certificateNo: "CE-CURRENT" }] }), certificateId: 1, rowVersion: 2, versionId: 3, expiryDate:'2025-02-28' } }
  const context = {
    defineOptions() {}, defineProps: () => props, defineEmits: () => () => {},
    useMessage: () => ({ error: value => messages.push(['error', value]), success: value => messages.push(['success', value]) }), ref: value => ({ value }), reactive: value => value,
    computed: getter => typeof getter === 'function' ? { get value() { return getter() } } : { get value() { return getter.get() }, set value(v) { getter.set(v) } },
    watch: (_source, callback) => callback(),
    ...facts, ...validity, trackDraft() {}, formatRegistrationCertificateChangeType: type => ({MODEL_SPECIFICATION: '型号规格'})[type] || '未识别变更项目', FormData, Date, generateUUID: () => 'uuid',
    ...require('../../../../../tests/unit/registration-form-session.cjs'),
    createSubmissionKey: () => { let key; return { get: () => key ??= 'uuid', clear: () => { key = undefined } } },
    formatRegistrationCertificateDate: String, resolveRegistrationCertificateUserMessage: error => error.message,
    submitRegistrationCertificateRenewal: async (...args) => calls.push(args),
    getRegistrationCertificateHistory: () => historyResult
  }
  vm.createContext(context)
  vm.runInContext(script + ';globalThis.exposed={ceFacts,isCeRenewal,form,formRef,selectedFile,submit,rules,revalidateRenewalDateFields,submitError,nextEffective,renewalDifference,saving,currentCertificateNo,domesticInstructionFiles,resetForm}', context)
  const e = context.exposed
  const initialExpiry = e.form.expiryDate
  e.formRef.value = { clearValidate() {}, validate: async callback => { callback(valid); return valid } }
  e.selectedFile.value = new Blob(['certificate'], { type: 'application/pdf' })
  Object.assign(e.form, { approvalDate: '2020-01-01', effectiveDate: '2020-02-01', expiryDate: type === 'CE' ? '2030-01-01' : initialExpiry, certificateNo: 'CE-NEW' })
  return { e, calls, context, messages, initialExpiry }
}
const settleHistory = async () => { await Promise.resolve(); await Promise.resolve() }
test('CE renewal preselects historical classification and submits the changed standard value', async () => {
  const { e, calls } = load('CE')
  assert.equal(e.isCeRenewal.value, true)
  assert.equal(e.form.classification, 'Class IIb')
  e.form.classification = 'Class Im'
  e.ceFacts.value.classification = e.form.classification
  const records = [{revision:'R04',certificateNo:'CE-CURRENT'}, {revision:'R05',certificateNo:'CE-NEW',issueDate:'2020-01-01'}]
  e.ceFacts.value.ceCertificates = records
  await e.submit()
  assert.equal(calls.length, 1)
  const payload = calls[0][1]
  assert.equal(payload.get('approvalDate'), '2020-01-01')
  assert.equal(payload.get('expiryDate'), '2030-01-01')
  assert.deepEqual(JSON.parse(payload.get('ceCertificatesJson')), records)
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

test('CE empty number and domestic missing effective date retain explicit validation feedback', async () => {
  const ce = load('CE')
  ce.e.ceFacts.value.ceCertificates[0].certificateNo = ''
  await ce.e.submit()
  assert.equal(ce.calls.length, 0)
  assert.match(ce.e.submitError.value, /第1条CE证书编号/)
  for (const [field, expected] of [['certificateNo', '请输入延续后的注册证号'], ['effectiveDate', '请选择生效日期']]) {
    const { e } = load('DOMESTIC')
    e.form.categoryChanged = true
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
test('domestic renewal no longer depends on history for manual void selection', async () => {
  let reads=0
  const { e, calls, context } = load('DOMESTIC')
  context.getRegistrationCertificateHistory=()=>{reads++;throw new Error('must not read retired manual choices')}
  await settleHistory()
  assert.equal(e.submitError.value, '')
  assert.doesNotMatch(source, /getRegistrationCertificateHistory|voidChangeIds|voidOriginalCertificate/)
  await e.submit()
  assert.equal(calls.length, 1)
  assert.equal(reads,0)
  assert.equal(calls[0][1].has('voidChangeIds'),false)
})
test('first blur has explicit Chinese feedback and no implicit required validator', () => {
  const { e } = load('DOMESTIC')
  assert.ok(e.rules.effectiveDate[0].trigger.includes('blur'))
  let error
  e.rules.effectiveDate[0].validator({}, '', value => { error = value })
  assert.equal(error.message, '请选择生效日期')
  assert.ok(!fs.readFileSync(__dirname + '/RenewalDialog.vue','utf8').includes('prop="effectiveDate" required'))
})

test('renewal compares entered dates with day after prior expiry without changing the entered value', () => {
  const { e } = load('DOMESTIC')
  assert.equal(e.nextEffective.value,'2025-03-01')
  assert.match(e.renewalDifference.value,/重叠/)
  e.form.effectiveDate='2025-03-02'
  assert.match(e.renewalDifference.value,/空档/)
  assert.equal(e.form.effectiveDate,'2025-03-02')
  e.form.effectiveDate='2025-03-01'
  assert.equal(e.renewalDifference.value,'')
})

test('domestic expiry comes from the original expiry plus five years and instructions stay optional and independent',async()=>{
 const {e,calls,initialExpiry}=load('DOMESTIC')
 assert.equal(initialExpiry,'2030-02-28')
 e.resetForm()
 // Reopening loads the server-derived prior expiry, independently from approval dates.
 // The helper used by the actual watcher must retain the calendar-day boundary.
 assert.equal(validity.addNaturalYears('2025-02-28',5),'2030-02-28')
 Object.assign(e.form,{approvalDate:'2020-01-01',effectiveDate:'2020-02-01',expiryDate:'2030-02-28'})
 e.selectedFile.value=new Blob(['main'],{type:'application/pdf'})
 e.domesticInstructionFiles.value=[{raw:new Blob(['one'])},{raw:new Blob(['two'])}]
 await e.submit()
 assert.equal(calls.length,1)
 const data=calls[0][1]
 assert.equal(data.get('expiryDate'),'2030-02-28')
 assert.equal(data.getAll('domesticInstructionFiles').length,2)
 assert.equal(data.has('voidOriginalCertificate'),false)
 assert.equal(data.has('voidChangeIds'),false)
})

test('FDA and first-class filing cannot enter the renewal submission chain',async()=>{
 for(const type of ['FDA','DOMESTIC']){
  const {e,calls}=load(type)
  if(type==='DOMESTIC')e.form.classification='第一类'
  await e.submit()
  assert.equal(calls.length,0)
  assert.match(e.submitError.value,type==='FDA'?/FDA不适用/:/备案凭证不办理延续/)
 }
})
