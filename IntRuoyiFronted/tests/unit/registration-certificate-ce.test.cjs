const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs'),vm=require('node:vm'),ts=require('typescript'),path=require('node:path')
const context={exports:{},console,Intl,Date};vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.resolve(__dirname,'../../src/views/dcc/registration-certificate/shared/facts.ts'),'utf8'),{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText,context)
const {validateCreationFacts:validateFacts,initializeCeCertificates}=context.exports
const facts=()=>({certificateType:'CE',classification:'Class III',productNameEn:'Device',notifiedBodyCode:'0123',approvalDate:'2026-01-01',expiryDate:'2027-01-01',ceCertificates:[{certificateType:'EU_QMS',revision:'Rev.00',certificateNo:'QMS'},{certificateType:'EU_TD',revision:'Rev.00',certificateNo:'TD'}]})
test('III accepts same revisions and optional issue dates',()=>assert.doesNotThrow(()=>validateFacts(facts())))
test('required English name, body and independent certificate numbers',()=>{for(const change of [f=>f.productNameEn=' ',f=>f.notifiedBodyCode='9999',f=>f.ceCertificates[1].certificateNo='',f=>f.ceCertificates[1].certificateType='EU_QMS',f=>f.ceCertificates.pop()]){const f=facts();change(f);assert.throws(()=>validateFacts(f))}})
test('single-certificate classes require at least one record and disallow QMS or TD types',()=>{for(const classification of ['Class I','Class Is','Class Im','Class Ir','Class IIa','Class IIb']){const f=facts();f.classification=classification;assert.throws(()=>validateFacts(f));f.ceCertificates=[{revision:'Rev.00',certificateNo:'CE'}];assert.doesNotThrow(()=>validateFacts(f))}})
test('new CE certificate initializes revision zero and III has separate records',()=>{const f={certificateType:'CE',classification:'Class I'};initializeCeCertificates(f);assert.equal(f.ceCertificates[0].revision,'Rev.00');f.classification='Class III';initializeCeCertificates(f);assert.equal(f.ceCertificates.length,2);assert.equal(f.ceCertificates[1].certificateType,'EU_TD')})

const { createCeClassificationSwitch, validateCeFields, validateChangeFacts, formatAttributeValue } = context.exports

test('分类切回恢复各自编号、版本与日期，仅提交当前分类', () => {
  const change = createCeClassificationSwitch()
  const draft = facts()
  draft.ceCertificates[1].issueDate = '2026-12-01'
  draft.classification = 'Class IIa'
  change(draft, 'Class III')
  assert.equal(draft.ceCertificates.length, 1)
  assert.equal(draft.ceCertificates[0].revision, 'Rev.00')
  draft.ceCertificates[0].certificateNo = 'single'
  draft.ceCertificates[0].revision = 'Rev.01'
  draft.classification = 'Class IIb'
  change(draft, 'Class IIa')
  assert.equal(draft.ceCertificates[0].certificateNo, 'single')
  draft.classification = 'Class III'
  change(draft, 'Class IIb')
  assert.equal(draft.ceCertificates[0].certificateNo, 'QMS')
  assert.equal(draft.ceCertificates[1].issueDate, '2026-12-01')
  assert.doesNotMatch(JSON.stringify(draft), /single/)
  draft.classification = 'Class I'
  change(draft, 'Class III')
  assert.equal(draft.ceCertificates[0].revision, 'Rev.01')
  assert.doesNotMatch(JSON.stringify(draft), /EU_TD|EU_QMS/)
})

test('完整单证更正及材料变更不能清空必填数据或保留错误分类', () => {
  const base = { ...facts(), ownProduct: true, classification: 'Class IIa',
    ceCertificates: [{ revision: 'Rev.00', certificateNo: 'single' }] }
  for (const patch of [
    { productNameEn: ' ' }, { notifiedBodyCode: '0000' }, { notifiedBodyCode: null },
    { ceCertificates: [] }, { ceCertificates: [{ revision: 'Rev.00', certificateNo: ' ' }] },
    { ceCertificates: facts().ceCertificates.slice(0, 1) }, { classification: 'Class III' }
  ]) {
    assert.throws(() => validateCeFields({ ...base, ...patch }, base))
    assert.throws(() => validateChangeFacts({ ...base, ...patch }, base))
  }
  const dual = { ...facts(), ownProduct: true }
  assert.doesNotThrow(() => validateChangeFacts(dual, base))
  assert.doesNotThrow(() => validateChangeFacts(base, dual))
  assert.throws(() => validateCeFields({ ...dual, classification: 'Class IIb' }, dual))
})

test('旧 CE 原有缺项不拦截无关更正，改动缺项本身则校验', () => {
  const old = { ...facts(), ownProduct: true, productNameEn: null, notifiedBodyCode: 'legacy',
    ceCertificates: [{ revision: '1' }] }
  assert.doesNotThrow(() => validateChangeFacts({ ...old, remark: '补充备注' }, old))
  assert.doesNotThrow(() => validateCeFields({ ...old, notifiedBodyCode: '0123' }, old))
  assert.throws(() => validateCeFields({ ...old, notifiedBodyCode: '0000' }, old))
  assert.throws(() => validateCeFields({ ...old, ceCertificates: [] }, old))
  assert.throws(() => validateFacts(old))
})

test('同版本仅更正 TD 时前后对照保留类别、双编号与各自日期', () => {
  const rows = facts().ceCertificates
  const before = formatAttributeValue(rows, 'ceCertificates')
  rows[1].issueDate = '2026-12-02'
  const after = formatAttributeValue(rows, 'ceCertificates')
  assert.notEqual(before, after)
  assert.equal(before.split('；')[0], after.split('；')[0])
  assert.match(after, /EU QMS \/ Rev\.00 \/ QMS .+EU TD \/ Rev\.00 \/ TD \/ 2026-12-02/)
})


test('各单证分类可以追加版本，必填进度与新建、修改、变更的校验一致', () => {
  for (const classification of ['Class I', 'Class Is', 'Class Im', 'Class Ir', 'Class IIa', 'Class IIb']) {
    const before = { ...facts(), ownProduct: true, classification,
      ceCertificates: [{ revision: 'Rev.00', certificateNo: 'CE-00', issueDate: '2026-02-02' }] }
    const draft = structuredClone(before)
    const extra = { revision: 'Rev.00', certificateNo: '' }
    draft.ceCertificates.push(extra)
    assert.match(context.exports.ceRecordError(draft), /第2条CE证书编号/)
    extra.certificateNo = 'CE-01'
    assert.throws(() => validateFacts(draft), /重复/)
    assert.throws(() => validateCeFields(draft, before), /重复/)
    extra.revision = 'Rev.01'
    assert.equal(context.exports.ceRecordError(draft), '')
    assert.doesNotThrow(() => validateFacts(draft))
    assert.doesNotThrow(() => validateChangeFacts(draft, before))
    initializeCeCertificates(draft)
    assert.equal(draft.ceCertificates.length, 2)
    assert.equal(draft.ceCertificates[0].issueDate, '2026-02-02')
    assert.equal(draft.ceCertificates[1].issueDate, undefined)
  }
})

test('双证可以各追加相同版本，不能用同类多行替代另一类，分类切回保留完整草稿', () => {
  const draft = facts()
  const change = createCeClassificationSwitch()
  draft.ceCertificates.push(
    { certificateType: 'EU_QMS', revision: 'Rev.01', certificateNo: 'Q-1' },
    { certificateType: 'EU_TD', revision: 'Rev.01', certificateNo: 'T-1', issueDate: '2026-01-12' }
  )
  const original = JSON.stringify(draft.ceCertificates)
  assert.doesNotThrow(() => validateFacts(draft))
  initializeCeCertificates(draft)
  draft.classification = 'Class IIa'
  change(draft, 'Class III')
  draft.ceCertificates.push({ revision: 'Rev.01', certificateNo: 'S-1' })
  draft.classification = 'Class III'
  change(draft, 'Class IIa')
  assert.equal(JSON.stringify(draft.ceCertificates), original)
  draft.ceCertificates[3].revision = ' Rev.00 '
  assert.throws(() => validateFacts(draft), /重复/)
  draft.ceCertificates = draft.ceCertificates.filter(row => row.certificateType === 'EU_QMS')
  assert.throws(() => validateFacts(draft), /EU TD/)
})

test('历史重复版本可更正编号，不可增加同类别同版本记录', () => {
  const old = { ...facts(), classification: 'Class I', ceCertificates: [
    { revision: 'Rev.00', certificateNo: 'C1' }, { revision: 'Rev.00', certificateNo: 'C2' }] }
  const draft = structuredClone(old)
  draft.ceCertificates[1].certificateNo = 'C2a'
  assert.doesNotThrow(() => validateCeFields(draft, old))
  draft.ceCertificates.push({ revision: 'Rev.00', certificateNo: 'C3' })
  assert.throws(() => validateCeFields(draft, old), /重复/)
  draft.ceCertificates[2].revision = 'Rev.01'
  assert.doesNotThrow(() => validateCeFields(draft, old))
})
