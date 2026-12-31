const { test } = require('node:test')
const strict = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve('src/views/dcc/registration-certificate')
const modules = new Map()
const transform = source => ts.transpileModule(source, { compilerOptions: {
  module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
} }).outputText
function load(name) {
  if (modules.has(name)) return modules.get(name)
  const filename = path.resolve(root, name + '.ts')
  const result = {}
  const local = id => {
    if (id === '@/utils/businessTime') return load(path.relative(root, path.resolve('src/utils/businessTime')))
    if (id.startsWith('.')) return load(path.relative(root, path.resolve(path.dirname(filename), id)))
    throw Error('Unexpected module ' + id)
  }
  new Function('exports', 'require', transform(fs.readFileSync(filename, 'utf8')))(result, local)
  modules.set(name, result)
  return result
}
const { materialView, filterGroups, fileIconKind, classify, entriesFor } = load('detail/materials')
const { archiveFields, buildFields } = load('detail/fields')
const { buildRecords, renewalDecisions } = load('detail/records')
const { parseFacts } = load('shared/facts')
const kinds = ['FDA_SE_LETTER','FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_INDICATIONS_FOR_USE']
const initial = 'REGISTRATION_CERTIFICATE'
const at = Date.UTC(2025, 5, 21, 1)
const snapshot = (version, id, revisionNo, facts) => ({
  id, versionId: version, revisionNo, factsJson: JSON.stringify(facts), productName:'中文名', registrantName:'甲',
  modelSpecification:'M-2', structureComposition:'材料\n结构', intendedUse:'用途', technicalRequirements:'技术内容',
  residenceAddress:'住所', productionAddress:'生产地址', entrustedProduction:false, selfProduction:true,
  enterpriseNames:[], recordedAt: at + revisionNo*86400000, effectiveAt:at
})
const file = (id, ownerType, ownerId, fileKind, name='相同.pdf') => ({
  id, ownerType, ownerId, fileKind, originalName:name, fileStatus:'BOUND', status:'APPROVED'
})
function archive(type, extra={}, id=10, renewal=false) {
  const facts = { certificateType:type, ownProduct:false, certificateHolder:'Holder', approvalDate:'2024-04-21',
    registrationLink:'https://example.invalid/link', firstObtainedDate:'2022-08-02', certificateNo:'N-1',
    certificateStatus:'SUSPENDED', classification:'II', projectCode:'A01', effectiveDate:'2024-04-22',
    expiryDate:'2028-04-20', otherContentDescription:'其它说明', remark:'备注', ...extra }
  const s = snapshot(id,id*10,1,facts)
  return {
    version:{ id, versionType:renewal ? 'RENEWAL_CERTIFICATE' : 'INITIAL_CERTIFICATE', status:'CURRENT',
      categoryChanged:false, formalizedAt:at+3600000, effectiveDate:facts.effectiveDate, approvalDate:facts.approvalDate,
      expiryDate:facts.expiryDate },
    snapshots:[s],snapshotId:s.id,relatedVersionIds:[], files:[], applications:[], changes:[],modifications:[],
    changeItems:[],unapprovedChanges:[],domesticDecisions:[],fdaSelections:[]
  }
}
function addFiles(a,kinds) {
  a.files.push(...kinds.map((k,n)=>file(a.version.id*100+n,'VERSION',a.version.id,k)))
  a.applications.push({ id:a.version.id*1000,requestedAt:at, completedAt:at+5000,status:'APPROVED',requesterName:'申请人',
    detailJson: JSON.stringify({ operation: a.version.versionType === 'RENEWAL_CERTIFICATE' ? 'RENEWAL_CERTIFICATE' : 'UPLOAD_CERTIFICATE',
      ownerCompanyName:'历史公司' }), files:[...a.files] })
}
function addChange(a,id,files,details={}) {
  const before = a.snapshots[0]
  const s = snapshot(a.version.id,before.id+1,before.revisionNo+1,{...parseFacts(before.factsJson),...details})
  a.changes.push({ id, sourceSnapshotId:before.id, resultingSnapshotId:s.id, requestId:id*100,appliedAt:s.recordedAt,
    approvalDate:'2025-06-25',status:'APPLIED',historicalSupplement:false })
  a.changeItems.push({ changeId:id,itemType:'MODEL_SPECIFICATION',beforeValueJson:'{"value":"M-1"}',afterValueJson:'{"value":"M-2"}' })
  a.files.push(...files.map((k,n)=>file(id*100+n,'CHANGE',id,k)))
  a.snapshotId=s.id
  a.snapshots.unshift(s)
  return s
}
const initialAudit = { uploadOperatorName:'上传人', uploadedAt:at-86400000,
  uploadApproverName:'主管', uploadApprovedAt:at-72000000 }
const fields = (a, historical=false, s=a.snapshots[0]) => buildFields({
  versionId:a.version.id, snapshotId:a.snapshotId, factsJson:a.snapshots[0].factsJson, ownerCompanyName:'当前公司',
  projectCode:'当前项目', ...initialAudit
},a,s,historical)
const visibleFields = data => [...data.summaryRows.flat(), ...data.groups.flatMap(g => g.fields)]
const flat = data => Object.fromEntries(visibleFields(data).map(f => [f.key, f.text]))
const keys = items => items.map(item => item.key)
const rows = (v,scope,search='',label='') => filterGroups(v,scope,'',search,label).flatMap(g=>g.rows)
const view = (a, all=[a], hist=false, s=a.snapshots[0]) => materialView(all,a,s,hist)

test('国内新建 preserves text, false, date semantics and distinct business identities', () => {
  const a = archive('DOMESTIC',{ approvalDate:null, certificateStatus:'REVOKED' })
  addFiles(a,[initial,'DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_INSTRUCTIONS','DOMESTIC_OTHER_FILE','DOMESTIC_OTHER_FILE'])
  a.files.push({...a.files[4]})
  const v=view(a), data=fields(a), info=flat(data)
  strict.equal(data.status,'撤销')
  strict.equal(data.title,'中文名')
  strict.equal(info.approvalDate,undefined)
  strict.equal(info.selfProduction,'是')
  strict.equal(info.entrustedProduction,undefined)
  strict.equal(info.ownProduct,'其他')
  strict.equal(info.structureComposition,'材料\n结构')
  for(const key of ['projectCode','classification','firstObtainedDate','effectiveDate','expiryDate','registrationLink','modelSpecification',
    'registrantName','residenceAddress','productionAddress','intendedUse','otherContentDescription','remark','ownerCompanyName'])
    strict.ok(info[key] && info[key] !== '—',key)
  strict.equal(v.current.length,6)
  strict.deepEqual(rows(v,'initial').map(r=>r.label),['注册证主件','技术要求','型号规格表','说明书','其他','其他'])
  strict.equal(rows(v,'initial','相同','其他').length,2)
  strict.equal(rows(v,'initial','2025-06-21').length,6)
  strict.equal(rows(v,'initial','2024-04-21').length,0)
  strict.equal(rows(v,'change').length,0)
})

test('国内变更 uses CHANGE owner, comparison file classes and independent approval date',()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial])
  addChange(a,21,['CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS','CHANGE_OTHER_FILE'])
  const v=view(a)
  strict.deepEqual(rows(v,'change').map(r=>r.label),['变更批件','型号规格变更对比表','技术要求变更对比表','其他'])
  strict.equal(rows(v,'change')[0].section,'批件')
  strict.equal(rows(v,'change')[0].source.date,'2025-06-25')
  const record=buildRecords(v,[a])[0]
  strict.equal(record.changes[0].before,'M-1')
  strict.equal(record.changes[0].after,'M-2')
  strict.equal(flat(fields(a)).modelSpecification,'M-2')
  strict.equal(view(a,[a],true,a.snapshots[1]).all.length,1)
})

test('国内延续 distinguishes pending choices, void A, keep B, replay C and carried instructions',()=>{
  const old=archive('DOMESTIC')
  addFiles(old,[initial,'DOMESTIC_INSTRUCTIONS'])
  addChange(old,21,['CHANGE_APPROVAL'])
  addChange(old,22,['CHANGE_APPROVAL'])
  const next=archive('DOMESTIC',{certificateNo:'N2'},11,true)
  addFiles(next,[initial,'DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_OTHER_FILE'])
  next.version.status='PENDING_EFFECTIVE'
  next.renewal={sourceVersionId:10,sourceSnapshotId:102,targetSnapshotId:110,submittedAt:at,voidOriginalCertificate:true,
    voidChangeIds:[21],sourceStatus:'CURRENT'}
  const all=[old,next]
  strict.equal(view(old,all).current.length,4)
  strict.deepEqual(view(next,all).groups.map(g=>g.entry.key),['version-11'])
  strict.ok(view(next,all).current.every(f=>f.status==='待生效'))
  strict.ok(view(old,all).current.every(r=>r.source.archive===old))
  strict.ok(renewalDecisions(next,all).some(s=>s.includes('拟作废')))
  addChange(old,23,['CHANGE_APPROVAL'])
  strict.equal(view(old,all).current.length,5)
  old.version.status='OLD'
  old.changes[0].status='VOIDED'
  old.files=old.files.filter(file=>file.ownerId!==21)
  next.version.status='CURRENT'
  next.snapshots.unshift(snapshot(11,111,2,{...parseFacts(next.snapshots[0].factsJson),domesticChangeIds:[22,23]}))
  next.snapshotId=111
  Object.assign(next.renewal,{activatedSnapshotId:111,activatedAt:at+60000,sourceStatus:'VOIDED'})
  next.domesticDecisions=[21,22,23].map(id=>({changeId:id,status:id===21?'VOIDED':'APPLIED',approvalDate:'2025-06-24',replayed:id===23}))
  const v=view(next,all)
  strict.deepEqual(v.current.filter(f=>f.section==='批件').map(f=>f.ownerId),[22,23])
  strict.equal(v.current.filter(f=>f.section==='批件').every(f=>f.treatment==='沿用'),true)
  strict.deepEqual(rows(v,'renewal').map(r=>r.label),['延续注册证主件','型号规格表','技术要求','其他'])
  strict.equal(v.current.some(f=>f.label==='说明书'),false)
  const relation=renewalDecisions(next,all)
  strict.equal(relation.length,4)
  strict.ok(relation[0].includes('已作废') && relation[1].includes('已作废'))
  strict.ok(relation[2].includes('生效时沿用') && relation[3].includes('待生效期间新增'))
  strict.equal(renewalDecisions(next,[next]).filter(s=>s.includes('未返回可查看原件')).length,2)
  strict.match(renewalDecisions(next,[next])[1],/原件已作废/)
  strict.ok(view(next).notices.some(s=>s.includes('2 项')))
  strict.equal(view(next).notices.filter(s=>s.includes('2025-06-24')).length,2)
  strict.ok(view(next).notices.some(s=>s.includes('待生效期间新增')))
  const atActivation=view(next,all,true,next.snapshots[0])
  strict.deepEqual(rows(atActivation,'current','','变更批件').map(f=>f.ownerId),[22,23])
  strict.ok(!atActivation.groups.some(g=>g.entry.key==='change-23'))
  const beforeActivation=view(next,all,true,next.snapshots[1])
  const initialRecord=buildRecords(beforeActivation,[next],110)[0]
  strict.match(initialRecord.title,/待生效/)
  strict.equal(initialRecord.fields.find(f=>f.label==='实际生效时间').value,'—')
  strict.ok(initialRecord.relations.every(t=>!t.includes('生效时沿用')&&!t.includes('待生效期间新增')))
  strict.equal(rows(beforeActivation,'current','','变更批件').length,0)
  next.files.push(file(1110,'VERSION',11,'DOMESTIC_INSTRUCTIONS'))
  strict.equal(rows(view(next,all),'renewal').length,4)
  strict.equal(view(next,all).current.find(f=>f.id===1110).treatment,'沿用')
  strict.equal(buildRecords(v,all).find(r=>r.title==='延续').fields.find(f=>f.label==='产品分类是否变更').value,'否')
  const carried = old.files.filter(f=>f.ownerType==='CHANGE').map(f=>({...f, accessVersionId:11,sourceSnapshotId:102}))
  next.files.push(...carried,
    {...file(2222,'CHANGE',22,'CHANGE_OTHER_FILE'),accessVersionId:11,sourceSnapshotId:102},
    {...file(2111,'CHANGE',21,'CHANGE_APPROVAL'),accessVersionId:11,sourceSnapshotId:101},
    {...file(4444,'CHANGE',44,'CHANGE_APPROVAL'),accessVersionId:11,sourceSnapshotId:104})
  const currentOnly=view(next)
  strict.deepEqual(currentOnly.current.filter(f=>f.section==='批件').map(f=>f.ownerId),[22,23])
  strict.equal(currentOnly.current.find(f=>f.id===2222).treatment,'沿用')
  strict.equal(currentOnly.current.find(f=>f.id===2222).sourceSnapshotId,102)
  strict.equal(currentOnly.all.some(f=>[2111,4444].includes(f.id)),false)
  strict.equal(currentOnly.notices.length,0)
  strict.equal(renewalDecisions(next,[next]).some(s=>s.includes('未返回可查看原件')),false)
  strict.equal(view(next,all).current.filter(f=>f.section==='批件').length,2)
  strict.equal(view(next,[next],true,next.snapshots[1]).current.some(f=>f.ownerType==='CHANGE'),false)
  const retainedCatalog=downloadCatalog([next]).files.filter(f=>f.source.includes('变更批件 #'))
  strict.equal(retainedCatalog.length,3)
  strict.ok(retainedCatalog.every(f=>!f.historical && f.materialStatus==='当前适用 · 沿用'))
})

const ceFacts = { productNameEn:'English Name', tradeName:'Trademark', notifiedBodyCode:'2189', productCode:'ARCHIVE-ONLY',
  ceCertificates:[{revision:'00',certificateNo:'CE-1',issueDate:'2021-01-01'},{revision:'02',certificateNo:'CE-2',issueDate:null}] }
test('CE 双证可按类别定位并保留各自的编号，产品清单证明信作为上传附件显示', async () => {
  const ceCertificates = [
    { certificateType: 'EU_QMS', revision: 'Rev.00', certificateNo: 'QMS-1' },
    { certificateType: 'EU_TD', revision: 'Rev.00', certificateNo: 'TD-1', issueDate: '2026-01-01' }
  ]
  const a = archive('CE', { classification: 'Class III', ceCertificates })
  addFiles(a, [initial, 'CE_PRODUCT_LIST_PROOF'])
  strict.deepEqual(fields(a).revisionRows, ceCertificates)
  strict.deepEqual(rows(view(a), 'initial').map(row => row.label), ['注册证文件', '产品清单证明信'])
  const c = await mountWorkspace(a)
  try {
    for (const [query, expected] of [['证书类别', ceCertificates], ['EU QMS', [ceCertificates[0]]], ['EU TD', [ceCertificates[1]]]]) {
      c.state.keyword = query
      await c.flush()
      strict.deepEqual(c.state.matching.map(group => group.title), ['证件信息'])
      strict.deepEqual(c.state.matching[0].revisions, expected, query)
    }
  } finally { c.app.unmount() }
})
test('CE 空列不显示也不可搜索，留档与详情使用同一行的有效编号和日期', async () => {
  const a=archive('CE',{ceCertificates:[
    {revision:' Rev.00 ',certificateNo:' CE-A ',issueDate:'—'},
    {revision:'Rev.01',certificateNo:'--',issueDate:' '},
    {revision:'—',certificateNo:'',issueDate:null}
  ]})
  addFiles(a,[initial])
  const c=await mountWorkspace(a)
  try {
    strict.deepEqual(c.state.data.revisionColumns.map(col=>col.label),['Rev.','证书编号'])
    const table=c.walk(c.state.fieldScroll).find(el=>el.type==='table')
    strict.deepEqual(c.walk(table).filter(el=>el.type==='th').map(c.label),['Rev.','证书编号'])
    strict.deepEqual(c.walk(table).filter(el=>el.type==='td').map(el=>c.label(el).trim()),['Rev.00','CE-A 复制','Rev.01',''])
    const saved=c.instances.ArchiveSnapshots.rows[0].fields.filter(f=>f.label==='CE 证书记录')
    strict.deepEqual(saved.map(f=>f.text),['Rev.00 · CE-A','Rev.01'])
    for (const key of ['证书类别','签发日期','--']) {
      c.state.keyword=key
      await c.flush()
      strict.equal(c.state.matching.length,0,key)
    }
    c.state.keyword='CE-A'
    await c.flush()
    strict.deepEqual(c.state.matching[0].revisions.map(row=>row.revision),[' Rev.00 '])
  } finally { c.app.unmount() }
})
test('CE 新建 keeps optional Rev. rows paired and proof letter in history only',()=>{
  const a=archive('CE',ceFacts)
  addFiles(a,[initial,'CE_DOC','CE_IFU','CE_OTHER_FILE','CE_PRODUCT_PROOF_LETTER'])
  const data=fields(a), info=flat(data), v=view(a)
  strict.equal(data.title,'English Name')
  strict.equal(data.subtitle,'中文名')
  strict.equal(data.number,'CE-2')
  strict.deepEqual(data.revisionRows,ceFacts.ceCertificates)
  strict.equal(info.productCode,undefined)
  strict.equal(info.notifiedBodyCode,'2189')
  strict.equal(info.tradeName,'Trademark')
  strict.equal(info.approvalDate,'2024-04-21')
  strict.equal(info.effectiveDate,'2024-04-22')
  strict.equal(data.facts.firstObtainedDate,'2022-08-02')
  strict.deepEqual(rows(v,'initial').map(r=>r.label),['注册证文件','DOC','说明书','其他'])
  strict.equal(rows(v,'history')[0].label,'产品证明信')
  strict.equal(fileIconKind(rows(v,'initial')[1].originalName),'pdf')
  const empty=archive('CE',{...ceFacts,certificateNo:null,ceCertificates:[],firstObtainedDate:null})
  strict.deepEqual(fields(empty).revisionRows,[])
  strict.equal(flat(fields(empty)).firstObtainedDate,undefined)
  strict.equal(fields(empty).number,undefined)
  strict.equal(view(empty).current.length,0)
})
test('CE 变更 distinguishes historical approval, current and former primary and identical names',()=>{
  const a=archive('CE',ceFacts)
  addFiles(a,[initial,'CE_DOC'])
  addChange(a,21,['CHANGE_APPROVAL'])
  addChange(a,22,[initial,'CE_DOC','CE_IFU','CE_OTHER_FILE'],{modelSpecifications:['A','B']})
  const v=view(a)
  strict.deepEqual(rows(v,'change').map(r=>r.label),['变更注册证文件','DOC','说明书','其他'])
  strict.equal(rows(v,'history').find(r=>r.ownerId===21).label,'变更批件文件')
  strict.equal(v.current.filter(r=>r.section==='主件').length,1)
  strict.equal(v.current.find(r=>r.section==='主件').ownerId,22)
  strict.equal(view(a,[a],true,a.snapshots[2]).current.find(r=>r.section==='主件').ownerId,10)
  strict.equal(flat(fields(a)).modelSpecifications,'A\nB')
  strict.equal(v.current.filter(r=>r.fileKind==='CE_DOC').length,2)
  strict.equal(flat(fields(a,true,a.snapshots[2])).ownerCompanyName,'历史公司')
})
test('CE 延续 uses only the single number, never copied issue dates or invented revision',()=>{
  const a=archive('CE',{...ceFacts,certificateNo:'CE-NEW'},11,true)
  addFiles(a,[initial,'CE_DOC','CE_IFU','CE_OTHER_FILE'])
  a.files.push(file(1110,'VERSION',11,'CERTIFICATE_ATTACHMENT'))
  const v=view(a)
  strict.equal(fields(a).number,'CE-NEW')
  strict.deepEqual(fields(a).revisionRows,[])
  strict.deepEqual(rows(v,'renewal').map(r=>r.label),['延续注册证文件','DOC','说明书','其他'])
  strict.equal(v.current.find(r=>r.id===1110).treatment,'沿用')
  strict.ok(!buildRecords(v,[a]).some(r=>r.fields.some(f=>f.label==='产品分类是否变更')))
  strict.equal(rows(v,'renewal','不存在').length,0)
})
test('CE 延续按来源快照取已变更的主件，不混入最初主件、后续版本或未授权原证', () => {
  const old = archive('CE', ceFacts)
  addFiles(old, [initial, 'CE_DOC'])
  const change = addChange(old, 21, [initial, 'CE_DOC'])
  const changed = view(old)
  strict.equal(changed.current.find(row => row.section === '主件').id, 2100)
  strict.deepEqual(changed.current.filter(row => row.fileKind === 'CE_DOC').map(row => row.id), [1001, 2101])
  const next = archive('CE', { ...ceFacts, certificateNo: 'CE-NEW' }, 11, true)
  addFiles(next, [initial, 'CE_IFU'])
  next.renewal = { sourceVersionId: 10, sourceSnapshotId: change.id, targetSnapshotId: 110,
    submittedAt: at, activatedSnapshotId: 110, sourceStatus: 'OLD' }
  addChange(old, 22, [initial])
  old.version.status = 'OLD'
  const renewal = archives => view(next, archives).groups.find(g => g.entry.operation === 'renewal').rows
  strict.deepEqual(renewal([next, old]).filter(f => f.treatment === '已替换').map(f => f.id), [2100])
  strict.deepEqual(renewal([next]).map(f => f.id), [1100, 1101])
  strict.deepEqual(view(next, [next, old]).current.map(f => f.id), [1100, 1101])
  strict.equal(changed.all.find(row => row.id === 1000).status, '已替换')
  strict.equal(view(old, [old], true, change).current.find(row => row.section === '主件').id, 2100)
})

test('shared field snapshots never imply an earlier change and do not select an ambiguous CE main',()=>{
  const a=archive('CE',ceFacts)
  addFiles(a,[initial])
  const shared=id=>{
    a.changes.push({id,sourceSnapshotId:100,resultingSnapshotId:100,status:'APPLIED',appliedAt:at})
    a.files.push(file(id*100,'CHANGE',id,initial))
  }
  shared(23)
  strict.deepEqual(view(a).current.map(row=>row.id),[2300])
  strict.deepEqual(view(a,[a],true).current.map(row=>row.id),[1000])
  shared(24)
  strict.equal(view(a).current.length,0)
  strict.match(view(a).notices.join(''),/无法确认适用原件/)
  strict.equal(rows(view(a),'change').length,2)
})
function fda(submissionType) {
  const a=archive('FDA',{ productNameEn:'English', submissionType, kpNumber:'K1', customerHeld:true,
    customerName:'客户', certificateHolder:'持证主体', productCode:'FX', regulationCode:'123', listingNumber:'L',
    tradeName:'商标', listingDate:'2025-03-01', approvalLetterStatus:'VALID', factoryRegistrationStatus:'ACTIVE' })
  addFiles(a,[initial,kinds[1],kinds[2],'FDA_PRODUCT_DESCRIPTION_LABELING','FDA_PRODUCT_DESCRIPTION_OTHER'])
  a.fdaSelections.push(selection(100, 'K1',[1000,1001,1002]))
  return a
}
function selection(snapshotId,kpNumber,files) {
  return {snapshotId,kpNumber,errors:[],parts:files.map((fileId,i)=>({category:kinds[i],fileId}))}
}
for (const type of ['TRADITIONAL_510K','ABBREVIATED_510K','SPECIAL_510K']) {
  test('FDA 新建及变更 ' + type + ' freezes material identity across partial replacement, field-only and new K',()=>{
    const a=fda(type)
    const data=fields(a), info=flat(data)
    strict.equal(data.number,'K1')
    strict.equal(info.certificateHolder,'持证主体')
    strict.equal(info.customerName,'客户')
    for (const key of ['productCode','regulationCode','listingNumber','listingDate','tradeName','approvalDate',
      'approvalLetterStatus','factoryRegistrationStatus','customerHeld','submissionType']) strict.notEqual(info[key],'—')
    strict.equal(info.entrustedProduction,undefined)
    strict.equal(view(a).current.some(f=>f.section==='主件'),false)
    strict.deepEqual(view(a).current.slice(0,3).map(f=>f.label),['Substantially Equivalent (SE) Letter','510(k) Summary','Indications for Use'])
    strict.equal(rows(view(a),'history')[0].label,'Labeling')
    const after=addChange(a,21,[kinds[1]])
    a.fdaSelections.push(selection(101,'K1',[1000,2100,1002]))
    const changes=view(a)
    strict.deepEqual(changes.current.slice(0,3).map(f=>f.id),[1000,2100,1002])
    strict.deepEqual(rows(changes,'change').map(f=>f.id),[2100])
    const group=changes.groups.find(g=>g.entry.change?.id===21)
    strict.deepEqual(group.rows.filter(r=>r.treatment==='沿用').map(r=>r.id),[1000,1002])
    strict.equal(group.rows.find(f=>f.id===1001).treatment,'已替换')
    strict.deepEqual(view(a,[a],true,a.snapshots[1]).current.slice(0,3).map(f=>f.id),[1000,1001,1002])
    addChange(a,22,[],{listingNumber:'L2'})
    a.fdaSelections.push(selection(102,'K1',[1000,2100,1002]))
    const kept=view(a).groups.find(g=>g.entry.change?.id===22)
    strict.deepEqual(kept.rows.map(f=>f.treatment),['沿用','沿用','沿用'])
    addChange(a,23,kinds,{kpNumber:'K2'})
    a.fdaSelections.push(selection(103,'K2',[2300,2301,2302]))
    const changed=view(a)
    strict.deepEqual(changed.current.map(f=>f.id),[2300,2301,2302])
    strict.equal(rows(changed,'current','K1').length,0)
    strict.equal(rows(changed,'current','K2','510(k) Summary').length,1)
    strict.equal(changed.groups.find(g=>g.entry.change?.id===23).rows.filter(r=>r.treatment==='退出关联').length,3)
    strict.deepEqual(view(a,[a],true,after).current.slice(0,3).map(f=>f.id),[1000,2100,1002])
    strict.equal(rows(changed,'renewal').length,0)
  })
}

test('FDA 重新使用原 K 号时与变更表单一致，旧号其他附件仅留在当时快照', () => {
  const { approvedFdaFiles } = load('change/fdaChange')
  const a = fda('TRADITIONAL_510K')
  const original = a.snapshots[0]
  const other = 'FDA_PRODUCT_DESCRIPTION_OTHER'
  const switchK = (id, kpNumber, additional) => {
    const references = Object.fromEntries(kinds.map((kind, i) => [kind, [id * 100 + i]]))
    if (additional) references[other] = [id * 100 + 3, id * 100 + 4]
    const snapshot = addChange(a, id, additional ? [...kinds, other, other] : kinds,
      { kpNumber, fdaFileReferences: references })
    a.fdaSelections.push({ snapshotId: snapshot.id, kpNumber, errors: [], parts: kinds.map((kind, i) => ({
      fileId: id * 100 + i, category: kind, fileKind: kind, ownerType: 'CHANGE', ownerId: id,
      sourceSnapshotId: snapshot.id
    })) })
    return snapshot
  }
  const intermediate = switchK(21, 'K2', true)
  const latest = switchK(22, 'K1', false)
  const approved = approvedFdaFiles(a, { versionId: a.version.id, snapshotId: latest.id }, parseFacts(latest.factsJson))
  strict.deepEqual(approved.map(f => f.id), [2200, 2201, 2202])
  strict.deepEqual(view(a).current.map(f => f.id), approved.map(f => f.id))
  strict.equal(view(a).all.find(f => f.id === 1004).status, '退出关联')
  strict.deepEqual(view(a, [a], true, intermediate).current.map(f => f.id), [2100, 2101, 2102, 2103, 2104])
  strict.deepEqual(view(a, [a], true, original).current.map(f => f.id), [1000, 1001, 1002, 1004])
})

test('PMA 转 510(k) 后只显示新号三件，PMA 批准信和 Labeling 留在原快照', () => {
  const a = archive('FDA', { submissionType: 'PMA', kpNumber: 'P1' })
  addFiles(a, [initial, kinds[1], 'FDA_PRODUCT_DESCRIPTION_LABELING'])
  const original = a.snapshots[0]
  addChange(a, 21, kinds, { submissionType: 'SPECIAL_510K', kpNumber: 'K2' })
  a.fdaSelections.push(selection(101, 'K2', [2100, 2101, 2102]))
  strict.deepEqual(view(a).current.map(f => f.id), [2100, 2101, 2102])
  strict.deepEqual(view(a, [a], true, original).current.map(f => f.id), [1000, 1001, 1002])
})

test('510(k) 切换为豁免或 PMA 后，修改页只使用详情当前适用的材料，原三件仅保留在历史', () => {
  const { approvedFdaFiles } = load('change/fdaChange')
  for (const submissionType of ['EXEMPT', 'PMA']) {
    const a = archive('FDA', { submissionType: 'TRADITIONAL_510K', kpNumber: 'K1' })
    addFiles(a, [initial, kinds[1], kinds[2]])
    const prior = a.snapshots[0]
    a.fdaSelections.push(selection(prior.id, 'K1', [1000,1001,1002]))
    addChange(a, 21, submissionType==='EXEMPT' ? ['FDA_LISTING_SCREENSHOT'] : ['CHANGE_APPROVAL', kinds[1], 'FDA_PRODUCT_DESCRIPTION_LABELING'],
      { submissionType, kpNumber: submissionType === 'PMA' ? 'P2' : undefined })
    const detail = { versionId:a.version.id, snapshotId:a.snapshotId }
    const facts = parseFacts(a.snapshots.find(s=>s.id===a.snapshotId).factsJson)
    const files = approvedFdaFiles(a, detail, facts)
    strict.deepEqual(files.map(f=>f.id), submissionType === 'PMA' ? [2100,2101,2102] : [2100])
    strict.deepEqual(view(a,[a],true,prior).current.map(f=>f.id),[1000,1001,1002])
    strict.throws(()=>approvedFdaFiles(a, { ...detail, snapshotId:prior.id }, facts), /版本或快照已变化/)
    strict.throws(()=>approvedFdaFiles(a, detail, { ...facts, submissionType:submissionType==='PMA'?'EXEMPT':'PMA' }), /提交类型不一致/)
  }
})

test('FDA 工作簿只记录编号时，当前与历史均保留原号且不推断为 PMA 或 510(k)',()=>{
  const imported=archive('FDA',{kpNumber:'K012345',submissionType:null})
  for (const historical of [false,true]) {
    const data=fields(imported,historical)
    strict.deepEqual(data.heading.find(item=>item.key==='number'),{key:'number',label:'K/P号',text:'K012345'})
    strict.equal(flat(data).submissionType,undefined)
  }
  const missing=archive('FDA',{kpNumber:'—'})
  strict.equal(fields(missing,true).heading.some(item=>item.key==='number'),false)
})
test('PMA and exempt do not expose 510(k) status or sections, customer holder is conditional',()=>{
  const a=archive('FDA',{submissionType:'PMA',customerHeld:false,customerName:'hide',kpNumber:'P001'})
  addFiles(a,[initial,kinds[1],'FDA_PRODUCT_DESCRIPTION_LABELING'])
  strict.deepEqual(rows(view(a),'initial').map(r=>r.label),['批准信函','Summary','Labeling'])
  strict.equal(flat(fields(a)).certificateHolder,undefined)
  strict.equal(flat(fields(a)).customerName,undefined)
  const ex=archive('FDA',{submissionType:'EXEMPT',customerHeld:true,kpNumber:'hide',approvalLetterStatus:'VALID'})
  strict.equal(fields(ex).number,undefined)
  for (const key of ['certificateHolder','customerHeld','customerName','approvalDate','approvalLetterStatus','kpNumber','approvalLetterRevocationDate'])
    strict.equal(flat(fields(ex))[key],undefined)
  const old=archive('FDA',{submissionType:'TRADITIONAL_510K',customerHeld:true,customerName:'Legacy customer',tradeName:'Internal',approvalLetterStatus:'REVOKED'})
  strict.equal(flat(fields(old)).certificateHolder,'Holder')
  strict.equal(flat(fields(old)).customerName,'Legacy customer')
  strict.equal(flat(fields(old)).customerTradeName,undefined)
  strict.equal(flat(fields(old)).approvalLetterRevocationDate,undefined)
})
test('ordinary modification remains separate with frozen before, after, reason and exact approval',()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial])
  a.snapshots.unshift(snapshot(10,101,2,{...parseFacts(a.snapshots[0].factsJson),remark:'修改后'}))
  a.snapshotId=101
  const detailJson=JSON.stringify({operation:'MODIFY_CERTIFICATE_ATTRIBUTES',snapshotId:100,before:{ownerCompanyName:'旧公司'},
    after:{ownerCompanyName:'新公司'},input:{reason:'补正',factsChanges:{remark:'修改后'}}})
  a.modifications=[{snapshotId:101,eventType:'MODIFY_CERTIFICATE_ATTRIBUTES',occurredAt:at,requestId:77,detailJson}]
  a.applications.push({id:77,detailJson,status:'APPROVED',files:[],completedAt:at+100})
  const record=buildRecords(view(a),[a])[0]
  strict.equal(record.reason,'补正')
  strict.equal(record.title,'普通修改')
  strict.deepEqual(record.changes.map(r=>r.after),['新公司','修改后'])
  strict.equal(record.request.completedAt,at+100)
  strict.equal(flat(fields(a,true,a.snapshots[1])).ownerCompanyName,'旧公司')
  strict.equal(flat(fields(a,true,a.snapshots[1])).remark,'备注')
})
test('file icons stay offline and extension recognition does not classify business materials',()=>{
  strict.deepEqual(['a.DOC','a.docX','a.xls','a.XLSX','a.PDF','a.TxT','unknown','a.pdf.zip'].map(fileIconKind),
    ['word','word','excel','excel','pdf','text','generic','generic'])
  for(const name of ['document','word','excel','pdf']) {
    const svg=fs.readFileSync(path.join(root,'detail/fluent',name+'.svg'),'utf8')
    strict.match(svg,/<svg/)
    strict.doesNotMatch(svg,/<script|<image|href=/)
  }
  strict.match(fs.readFileSync(path.join(root,'detail/fluent/LICENSE.txt'),'utf8'),/Microsoft/)
})
test('download calls carry only record identifiers, enforce server filename and reject non-PDF merge responses',async()=>{
  const api={}, files={}, requests=[]
  let response
  const local = id=>{
    if(id==='@/config/axios') return {default:{downloadOriginal:async options=>{requests.push(options);return response}}}
    if(id==='@/utils') return {generateUUID:()=>String(requests.length+1)}
    if(id==='qs') return {default:require('qs')}
    if(id==='./index')return api
    throw new Error('Unexpected dependency '+id)
  }
  for(const [name,mod] of [['index',api],['archive',files]]){
    const source=fs.readFileSync('src/api/dcc/registrationCertificate/'+name+'.ts','utf8')
    new Function('exports','require',transform(source))(mod,local)
  }
  const original = '自测  + 50%; 资料.V1.PdF'
  for (const value of ['attachment; filename="' + original + '"', "attachment; filename*=UTF-8''" + encodeURIComponent(original)]) {
    const blob = new Blob([new Uint8Array([0, 10, 255])])
    const result = api.registrationCertificateDownloadResult({headers:{'content-disposition':value},data:blob})
    strict.equal(result.fileName,original)
    strict.equal(result.blob,blob)
  }
  const params={certificateId:'501',versionId:'601',snapshotId:'701',historical:true}
  const headers={'content-disposition':"attachment; filename*=UTF-8''"+encodeURIComponent('K123456_归档.pdf')}
  response={headers,data:new Blob(['%PDF-1.7'],{type:'application/pdf'})}
  const merged=await files.downloadFdaMergedPdf(params)
  strict.equal(merged.fileName,'K123456_归档.pdf')
  strict.equal(merged.blob,response.data)
  strict.deepEqual(requests[0].params,params)
  strict.equal(requests[0].url,'/dcc/registration-certificates/files/fda-510k/merged-pdf')
  const source={certificateId:'501',versionId:'601',sourceSnapshotId:'701'}
  await files.downloadRegistrationSource('987654321012345678',source)
  strict.deepEqual(requests[1].params,source)
  strict.match(requests[1].url,/987654321012345678\/source-download$/)
  strict.notEqual(requests[0].headers['X-DCC-Download-Attempt-Key'],requests[1].headers['X-DCC-Download-Attempt-Key'])
  const selected=[{businessFileId:'11',versionId:'601'},{businessFileId:'12',versionId:'600',sourceSnapshotId:'690'}]
  response={headers:{'content-disposition':'attachment; filename="files.zip"'},data:new Blob(['PK\x03\x04'],{type:'application/zip'})}
  const zipped=await files.downloadRegistrationZip('501',selected)
  strict.equal(zipped.fileName,'files.zip')
  strict.equal(requests.length,3)
  strict.equal(requests[2].method,'POST')
  strict.equal(requests[2].url,'/dcc/registration-certificates/files/download-zip')
  strict.deepEqual(requests[2].data,{certificateId:'501',files:selected})
  response={headers,data:new Blob(['错误信息'],{type:'application/zip'})}
  await strict.rejects(files.downloadRegistrationZip('501',selected),/有效的 ZIP/)
  response={headers,data:new Blob(['错误信息'],{type:'application/pdf'})}
  await strict.rejects(files.downloadFdaMergedPdf(params),/有效的 PDF/)
  response={headers:{},data:new Blob(['%PDF-'],{type:'application/pdf'})}
  await strict.rejects(files.downloadFdaMergedPdf(params),/服务端文件名/)
  await strict.rejects(files.downloadRegistrationSource(3,source),/服务端文件名/)
})
test('an old project identifier cannot result in the live project text being displayed as historical',()=>{
  const a=archive('DOMESTIC',{projectCodeIds:[101,102],projectCode:null})
  addFiles(a,[initial])
  strict.equal(flat(fields(a)).projectCode,'当前项目')
  const prior=fields(a,true)
  strict.equal(flat(prior).projectCode,undefined)
  strict.equal(prior.unrecordedProjects,true)
  strict.equal(flat(prior).ownerCompanyName,'历史公司')
})
test('复用同一快照的补录不改变历史公司的名称、项目代码和当时适用材料',()=>{
  const a=archive('DOMESTIC',{projectCode:null,projectCodeIds:[101]})
  addFiles(a,[initial])
  a.applications[0].detailJson=JSON.stringify({operation:'UPLOAD_CERTIFICATE',ownerCompanyName:'历史公司',projectCodes:['原项目']})
  a.changes.push({id:21,requestId:2100,sourceSnapshotId:'100',resultingSnapshotId:100,status:'APPLIED',appliedAt:at+9000})
  a.applications.push({id:2100,status:'APPROVED',detailJson:JSON.stringify({
    operation:'CHANGE_CERTIFICATE',ownerCompanyName:'后来公司',projectCodes:['后来项目']}),files:[]})
  a.files.push(file(2100,'CHANGE',21,'CHANGE_APPROVAL'))
  const saved=flat(fields(a,true))
  strict.equal(saved.ownerCompanyName,'历史公司')
  strict.equal(saved.projectCode,'原项目')
  strict.deepEqual(view(a,[a],true).current.map(row=>row.id),[1000])
})
test('历史项目代码按当时的项目选择回显，空选择与未留存的旧绑定分开处理',()=>{
  const original=archive('DOMESTIC',{projectCode:null,projectProducts:[{projectCodeId:101},{projectCodeId:'101'}],
    projectProduct:{projectCodeId:102}})
  addFiles(original,[initial])
  const previous=original.snapshots[0]
  const next=snapshot(10,101,2,{...parseFacts(previous.factsJson),projectCodeIds:[]})
  original.snapshots.unshift(next)
  original.snapshotId=101
  original.modifications.push({eventType:'MODIFY_CERTIFICATE_ATTRIBUTES',snapshotId:101,detailJson:JSON.stringify({
    snapshotId:100,before:{projectCodeIds:['101',102],projectCodes:['旧甲','旧乙']},after:{projectCodeIds:[],projectCodes:[]}})})
  strict.equal(flat(fields(original,true,previous)).projectCode,'旧甲、旧乙')
  strict.equal(flat(fields(original,true,next)).projectCode,undefined)
  strict.equal(fields(original,true,next).unrecordedProjects,false)
  previous.factsJson=JSON.stringify({...parseFacts(previous.factsJson),projectCodeIds:[103]})
  strict.equal(flat(fields(original,true,previous)).projectCode,undefined)
  strict.equal(fields(original,true,previous).unrecordedProjects,true)
})
test('两行摘要只保留适用字段，委托和自行生产分别读取，长名称和代码保留原文', () => {
  const company = '受托企业全称'.repeat(22)
  for (const [entrusted, names, expected] of [
    [true, [company, '', ' ', '—', '乙'], ['entrustedProduction','entrustedEnterpriseName']],
    [1, [], ['entrustedProduction']], [true, [' '], ['entrustedProduction']],
    [false, ['残留'], []], [0, ['残留'], []], [undefined, ['残留'], []]
  ]) {
    const a=archive('DOMESTIC',{approvalDate:null,registrationLink:' https://example.invalid/certificate ',classification:'Ⅱ类'})
    Object.assign(a.snapshots[0], { entrustedProduction:entrusted, enterpriseNames:names, selfProduction:true })
    const data=fields(a)
    strict.deepEqual(keys(data.summaryRows[0]), ['certificateType','classification','certificateHolder',
      'firstObtainedDate','effectiveDate','expiryDate',...expected])
    strict.deepEqual(keys(data.summaryRows[1]),['projectCode','registrationLink'])
    strict.equal(data.summaryRows[1][1].link,'https://example.invalid/certificate')
    strict.equal(flat(data).classification,'第二类')
    strict.equal(flat(data).selfProduction,'是')
    if(expected.length===2)strict.equal(flat(data).entrustedEnterpriseName,company+'、乙')
    strict.deepEqual(data.groups.map(g=>g.title),['补充说明'])
    strict.equal(new Set(keys(visibleFields(data))).size,visibleFields(data).length)
  }
  const a=archive('DOMESTIC',{firstObtainedDate:'  ',certificateHolder:'—',approvalDate:'2024-04-21'})
  Object.assign(a.snapshots[0],{entrustedProduction:true,selfProduction:0,
    entrustedEnterprisesJson:JSON.stringify([{enterpriseName:'原始受托企业'}])})
  const data=fields(a)
  strict.equal(flat(data).selfProduction,'否')
  strict.equal(flat(data).entrustedEnterpriseName,'原始受托企业')
  strict.deepEqual(keys(data.summaryRows[0]),['certificateType','classification','effectiveDate','expiryDate','entrustedProduction','entrustedEnterpriseName'])
  strict.deepEqual(keys(data.groups[0].fields),['approvalDate'])
})

test('历史委托记录只展示已留存的企业名称，空归属不当成瑛泰产品',()=>{
  const a=archive('DOMESTIC',{ownProduct:' ',projectCode:''})
  const s=a.snapshots[0]
  s.entrustedProduction=true
  for (const entries of [[],[{}],[{enterpriseName:' '},{enterpriseName:'—'}]]) {
    s.entrustedEnterprisesJson=JSON.stringify(entries)
    const info=flat(fields(a,true))
    strict.equal(info.entrustedProduction,'是')
    strict.equal(info.entrustedEnterpriseName,undefined)
    strict.equal(info.ownProduct,undefined)
  }
  s.entrustedEnterprisesJson=JSON.stringify([{enterpriseName:'甲'}, {}, {enterpriseName:' 乙 '}])
  strict.equal(flat(fields(a,true)).entrustedEnterpriseName,'甲、乙')
  s.entrustedEnterprisesJson='{}'
  strict.throws(()=>fields(a,true),/数据格式无效/)
  s.entrustedEnterprisesJson='['
  strict.throws(()=>fields(a,true),SyntaxError)
})

test('第一类备案只保留备案字段，批准日期与独立的生产方式都可核对',()=>{
  const a=archive('DOMESTIC',{classification:'第一类',certificateNo:'备案-1',approvalDate:'2025-02-03'})
  Object.assign(a.snapshots[0],{entrustedProduction:1,enterpriseNames:['备案企业'],selfProduction:0})
  const data=fields(a)
  strict.equal(data.numberLabel,'备案编号')
  strict.deepEqual(data.summaryRows.map(keys),[['certificateType','classification','entrustedProduction','entrustedEnterpriseName'],['projectCode']])
  strict.deepEqual(data.groups.map(g=>keys(g.fields)),[['approvalDate'],['selfProduction','ownProduct','ownerCompanyName']])
  strict.equal(flat(data).selfProduction,'否')
})

test('FDA 系统项目代码和产品代码独立取值，零值和客户持证条件不丢失',()=>{
  const project='SYSTEM'.repeat(21)
  for (const [projectCode,productCode,expected] of [
    [project,'FDA-01',['projectCode','productCode']],[project,null,['projectCode']],
    ['   ',0,['productCode']],[null,'--',[]]
  ]) {
    const a=archive('FDA',{classification:'II',submissionType:'PMA',kpNumber:'P0001',productCode,
      registrationLink:'javascript:alert(1)',customerHeld:false,customerName:'不展示',listingNumber:'listing',
      regulationCode:'reg',approvalLetterStatus:'VALID',listingDate:'2025-04-02',factoryRegistrationStatus:'ACTIVE'})
    const s=a.snapshots[0]
    const data=buildFields({versionId:a.version.id,snapshotId:s.id,factsJson:s.factsJson,projectCode},a,s,false)
    strict.equal(data.numberLabel, 'P 号')
    strict.deepEqual(keys(data.summaryRows[0]),['certificateType','classification'])
    strict.deepEqual(keys(data.summaryRows[1]),expected)
    strict.equal(flat(data).classification,'Class II')
    strict.equal(flat(data).customerHeld,'否')
    strict.equal(flat(data).customerName,undefined)
    strict.deepEqual(keys(data.groups[0].fields),['submissionType','regulationCode','approvalDate','approvalLetterStatus',
      'listingNumber','listingDate','factoryRegistrationStatus','customerHeld'])
    if (productCode===0) strict.equal(flat(data).productCode,'0')
    if (projectCode===project) strict.equal(flat(data).projectCode, project)
  }
  const a=archive('FDA',{submissionType:'SPECIAL_510K',customerHeld:true,customerName:'客户',certificateHolder:' ',kpNumber:'K9000'})
  strict.equal(fields(a).numberLabel,'K 号')
  strict.equal(flat(fields(a)).customerName,'客户')
  strict.equal(flat(fields(a)).certificateHolder,undefined)
})

test('CE 只剩 Rev. 与无字段两种情况均不制造空面板和摘要行',async()=>{
  const a=archive('CE',{...ceFacts,firstObtainedDate:'—',effectiveDate:'',approvalDate:'',expiryDate:'--',
    tradeName:'',notifiedBodyCode:'',registrationLink:'   ',projectCode:'',ownProduct:null,remark:' ',otherContentDescription:null,
    modelSpecifications:[' ', '—'],certificateHolder:undefined})
  const s=a.snapshots[0]
  for(const key of ['registrantName','modelSpecification','structureComposition','intendedUse','technicalRequirements',
    'residenceAddress','productionAddress','selfProduction','entrustedProduction']) delete s[key]
  const info=()=>buildFields({versionId:a.version.id,snapshotId:s.id,factsJson:s.factsJson},a,s,false)
  strict.deepEqual(info().summaryRows.map(keys),[['certificateType','classification'],[]])
  strict.deepEqual(info().groups.map(g=>g.title),['证件信息'])
  strict.deepEqual(info().groups[0].fields,[])
  strict.equal(info().groups[0].revisions.length,2)
  s.factsJson=JSON.stringify({...parseFacts(s.factsJson),ceCertificates:[]})
  strict.deepEqual(info().groups,[])
  addFiles(a,[initial])
  const c=await mountWorkspace(a,[],undefined,false,undefined,{detail:{projectCode:null,ownerCompanyName:null}})
  try {
    strict.equal(c.nodes('div').some(n=>n.props.class==='nav'||n.props.class==='facts line1'),false)
    strict.equal(c.nodes('section').some(n=>c.label(n).includes('当前适用材料')),true)
    await c.click('查看全部材料 ›')
    strict.equal(c.panel.currentRows.length,1)
  } finally {c.app.unmount()}
})

test('历史往返隔离证号、三个日期、原件、审批申请、字段留档和首次建档来源',async()=>{
  const a=archive('DOMESTIC',{certificateNo:'原证',firstObtainedDate:'2020-02-02',effectiveDate:'2021-03-03',
    expiryDate:'2025-04-04',projectCode:null,projectProducts:[{productName:'绑定记录'}]})
  addFiles(a,[initial])
  Object.assign(a.applications[0],{requesterName:'原上传人',reviewerName:'原上传审批人'})
  addChange(a,21,['CHANGE_APPROVAL'],{certificateNo:'现证',firstObtainedDate:'2021-09-09',
    effectiveDate:'2025-09-09',expiryDate:'2030-09-09'})
  a.applications.push({id:2100,requesterName:'变更申请人',reviewerName:'变更审批人',status:'APPROVED',
    detailJson:JSON.stringify({operation:'CHANGE_CERTIFICATE'}),files:[]})
  const c=await mountWorkspace(a)
  try {
    c.state.keyword='生效日期'
    c.state.location='证件信息'
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.equal(c.state.keyword,'')
    strict.equal(c.state.location,'')
    strict.match(c.label(c.state.header),/原证.*2020-02-02.*2021-03-03.*2025-04-04/s)
    strict.doesNotMatch(c.label(c.state.header), /现证|2030-09-09|项目甲|绑定记录/)
    strict.equal(c.state.view.current.some(f=>f.id===2100),false)
    strict.deepEqual(c.state.approvalEvidence.applications.map(item=>item.id),[10000])
    strict.deepEqual(c.state.auditFields.map(f=>f.text),['原上传人','2025-06-21 09:00:00','原上传审批人','2025-06-21 10:00:00'])
    strict.equal(c.instances.ArchiveSnapshots.rows.length,1)
    const saved=c.instances.ArchiveSnapshots.rows[0].fields
    strict.equal(saved.filter(f=>f.key==='firstObtainedDate').length,1)
    strict.equal(saved.some(f=>/绑定记录|原上传人|项目甲|现证/.test(f.text)),false)
    await c.click('返回当前详情')
    strict.match(c.label(c.state.header),/现证.*2021-09-09.*2025-09-09.*2030-09-09/s)
    strict.equal(c.state.view.current.some(f=>f.id===2100),true)
    strict.equal(c.state.approvalEvidence.applications.length,2)
    strict.equal(c.state.auditFields[0].text,'上传人')
    delete a.applications[0].reviewerName
    strict.equal(archiveFields(initialAudit,[a],true).some(f=>f.key==='approver'),false)
  } finally {c.app.unmount()}
})

test('all new templates compile with the project Vue compiler',()=>{
  for (const file of fs.readdirSync(path.join(root,'detail')).filter(name=>name.endsWith('.vue'))) {
    const { descriptor, errors }=parse(fs.readFileSync(path.join(root,'detail',file),'utf8'))
    strict.deepEqual(errors,[])
    const script=compileScript(descriptor,{id:file})
    strict.deepEqual(compileTemplate({id:file,source:descriptor.template.content,compilerOptions:{bindingMetadata:script.bindings}}).errors,[])
  }
})

// Offline component mount. Vue compiles and renders the real workspace, material panel, rows and records.
// Only the UI library shell, network boundary and unrelated sibling components are substituted.
async function mountWorkspace(a, others=[], lookup, page=false, readHistory=async()=>[], access={}) {
  const instances = {}, components = {}, errors = [], events = [], tags = new Set()
  const api = { getRegistrationArchive: lookup ?? (async (_,id) => [a,...others].find(x=>x.version.id===id)) }
  const route = vue.reactive({ path:'/mdm/registration-certificate/detail/501',params:{id:'501'},query:{} })
  const preview = {}
  new Function('exports','require',transform(fs.readFileSync('src/api/common/filePreview.ts','utf8')))(preview,()=>({}))
  function component(name) {
    if (components[name]) return components[name]
    const filename = path.join(root,name==='ActionPanel'?'workflow':name.startsWith('Download')?'download':'detail',name+'.vue')
    const { descriptor } = parse(fs.readFileSync(filename,'utf8'), { filename })
    for (const m of descriptor.template.content.matchAll(/<(el-[a-z-]+)/g)) tags.add(m[1])
    const script = compileScript(descriptor,{id:name})
    const template = compileTemplate({id:name, filename, source:descriptor.template.content,
      compilerOptions:{bindingMetadata:script.bindings}})
    const result = {}
    const local = id => {
      if (access.transport && (id==='@/api/dcc/registrationCertificate' || id==='./submit')) {
        const output={}
        const source=id==='./submit'?path.join(root,'download/submit.ts'):'src/api/dcc/registrationCertificate/index.ts'
        new Function('exports','require',transform(fs.readFileSync(source,'utf8')))(output,dep=>{
          if(dep==='@/config/axios')return {default:access.transport}
          if(dep==='@/utils')return {generateUUID:()=> 'key'}
          if(dep==='qs')return {default:require('qs')}
          return local(dep)
        })
        return output
      }
      if (access.transport && id.endsWith('/DownloadRequest.vue')) return {default:component('DownloadRequest')}
      if (id==='vue') return vue
      if (id==='vue-router') return {useRoute:()=>route}
      if (id==='@/router' || id==='@/utils/filt') return {}
      if (id==='@/utils/permission') return {checkPermi:()=>access.allowed!==false}
      if (id==='@/store/modules/user') return {useUserStore:()=>({getRoles:access.roles??[]})}
      if (id==='@/utils') return {generateUUID:()=>{throw Error('offline tests must not submit a workflow')}}
      if (id==='@/utils/routeQueryId') return load(path.relative(root,path.resolve('src/utils/routeQueryId')))
      if (id==='@/api/common/filePreview') return preview
      if (id==='@/api/dcc/registrationCertificate') return {
        getRegistrationCertificateDetail:async id=>({...detail,certificateId:id}),
        getRegistrationCertificateHistory:readHistory,
        getRegistrationDownloadOptions: async (_,ids)=>ids.map(businessFileId=>({businessFileId,status:'AVAILABLE',revision:'v1'})),
        getRegistrationCertificateFileDownloadGrantStatuses:async ids=>ids.map(businessFileId=>({businessFileId,canDownload:true}))
      }
      if (id==='@/api/dcc/registrationCertificate/archive') return api
      if (id.endsWith('.svg?url')) return { default:id }
      if (id==='../shared/CatalogProductPicker.vue') return {default:{inheritAttrs:false,setup(_,ctx){
        return ()=>vue.h('catalog-table',ctx.attrs)
      }}}
      if (id==='../workflow/ActionPanel.vue') {
        const panel=component('ActionPanel')
        return {default:{inheritAttrs:false,setup(_,ctx){
          return ()=>vue.h('access-panel',ctx.attrs,[vue.h(panel,ctx.attrs)])
        }}}
      }
      if (id.endsWith('.vue')) return { default:id.startsWith('./') && !id.includes('Supplement') ? component(path.basename(id,'.vue'))
        : {inheritAttrs:false, render:()=>vue.h('aside')} }
      return load(path.relative(root,path.resolve(path.dirname(filename),id)))
    }
    new Function('exports','require','useMessage','window',transform(script.content))(result,local,()=>({error:e=>errors.push(e)}),
      {innerWidth:1300,addEventListener(){},removeEventListener(){}})
    new Function('exports','require',transform(template.code))(result,local)
    Object.assign(result.default,{render:result.render, mounted(){ instances[name]=this.$.setupState }})
    return components[name]=result.default
  }
  const workspace=component('ArchiveWorkspace')
  // The native v-model text directive reads the focused element on updates.
  const previousDocument=global.document
  if(!previousDocument) global.document={activeElement:null}
  const create=type=>({type,props:{},children:[],scrollTop:0,showModal(){this.open=true},close(){this.open=false},addEventListener(name,listener){this.props['on'+name]=listener},
    get options(){return this.children.filter(n=>n.type==='option')},getBoundingClientRect(){return {top:this.top??0}},
    scrollTo({top,behavior}){this.scrollTop=top;this.behavior=behavior}})
  const detach=el=>{ if(el.parent){const list=el.parent.children;list.splice(list.indexOf(el),1);el.parent=null} }
  const renderer=vue.createRenderer({
    createElement:create, createComment:()=>create('comment'), createText:text=>({...create('text'),text}),
    insert(el,parent,anchor){detach(el);el.parent=parent
      parent.children.splice(anchor ? parent.children.indexOf(anchor) : parent.children.length,0,el)},
    remove:detach, setText(el,text){el.text=text}, setElementText(el,text){el.children=[];el.text=text},
    patchProp(el,key,_,value){el.props[key]=value}, parentNode:el=>el.parent,
    nextSibling(el){const list=el.parent?.children;return list?.[list.indexOf(el)+1] ?? null}
  })
  const detail = {certificateId:501, versionId:a.version.id, snapshotId:a.snapshotId, status:a.version.status, ...initialAudit,
    factsJson:a.snapshots[0].factsJson, ownerCompanyName:'当前公司', projectCode:'项目甲', ...access.detail}
  const tab=vue.ref('basic'), authorized=vue.ref(new Set(a.files.map(row=>String(row.id))))
  const host=create('root')
  const listen=event=>(...args)=>events.push([event,...args])
  const app=renderer.createApp(page ? component('index') : {render:()=>vue.h(workspace,{
    detail,activeTab:tab.value,historicalRecord:false,authorized:authorized.value,canDownload:true,busy:'',
    'onUpdate:activeTab':v=>tab.value=v,onDownload:listen('download'),onMerge:listen('merge'),onArchive:listen('archive'),
    onPreview:listen('preview'),onResetPreview:listen('reset'),onLoadError:listen('error')
  })})
  tags.add('ContentWrap')
  for(const tag of tags) app.component(tag,{inheritAttrs:false,setup(_,ctx){
    return ()=>vue.h(tag,ctx.attrs,tag==='el-table-column'?[]:[ctx.slots.header?.({titleId:'title'}),ctx.slots.default?.()])
  }})
  app.onUnmount(()=>{if(!previousDocument) delete global.document})
  app.mount(host)
  const flush=async()=>{for(let round=0;round<16;round++)await vue.nextTick()}
  await flush()
  function walk(node) { return [node,...node.children.flatMap(walk)] }
  const label=node=>(node.text||'')+node.children.map(label).join('')
  const visible=el=>!el || (!el.props.hidden && visible(el.parent))
  const buttons=name=>walk(host).filter(el=>visible(el) && ['el-button','button'].includes(el.type)&&(el.props['aria-label'] || label(el).trim())===name)
  const click=async(name,index=0)=>{
    const button=buttons(name)[index]
    strict.ok(button,'missing action '+name)
    strict.ok(!button.props.disabled)
    button.props.onClick()
    await flush()
  }
  return {app,instances,events,errors,flush,authorized,tab,buttons,click,route,walk,label,
    nodes:tag=>walk(host).filter(el=>el.type===tag),
    state:instances.ArchiveWorkspace,panel:instances.MaterialPanel}
}

test('mounted 510(k) workspace pins source downloads, keeps hidden merge parts and closes stale previews',async()=>{
  const a=fda('SPECIAL_510K')
  addChange(a,21,[kinds[1]])
  a.fdaSelections.push(selection(101,'K1',[1000,2100,1002]))
  const c=await mountWorkspace(a)
  try{
    strict.deepEqual(c.errors,[])
    strict.equal(c.state.data.facts.certificateType,'FDA')
    strict.equal(c.tab.value,'basic')
    await c.click('查看全部材料 ›')
    strict.equal(c.tab.value,'files')
    c.panel.keyword='510(k) Summary'
    await c.flush()
    strict.deepEqual(c.panel.currentRows.map(r=>r.id),[2100])
    await c.click('合并 PDF 下载')
    strict.deepEqual(c.events.at(-1),['merge',10,101,false])
    c.authorized.value.delete('1002')
    await c.flush()
    strict.ok(c.buttons('合并 PDF 下载')[0].props.disabled)
    strict.match(c.panel.mergeReason,/授权/)
    c.panel.merge()
    strict.equal(c.events.filter(e=>e[0]==='merge').length,1)
    c.authorized.value.add('1002')
    await c.click('预览')
    strict.equal(c.events.at(-1)[0],'preview')
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.ok(c.events.slice(-4).some(e=>e[0]==='reset'))
    strict.equal(c.panel.keyword,'')
    strict.equal(c.state.historical,true)
    await c.click('查看全部材料 ›')
    strict.deepEqual(c.panel.currentRows.slice(0,3).map(r=>r.id),[1000,1001,1002])
    await c.click('单独下载',1)
    strict.deepEqual(c.events.at(-1),['download',1001,{certificateId:501,versionId:10,sourceSnapshotId:100}])
    await c.click('合并 PDF 下载')
    strict.deepEqual(c.events.at(-1),['merge',10,100,true])
    await c.click('返回当前详情')
    strict.equal(c.state.selectionKey,'10/101')
    c.state.goToFiles('change-21')
    await c.flush()
    strict.deepEqual(c.panel.groups[0].rows.map(r=>r.id).sort(),[1000,1001,1002,2100])
    await c.click('返回全部记录')
    strict.equal(c.panel.scope,'current')
    strict.equal(c.state.focus,'')
  }finally{c.app.unmount()}
})

test('CE search locates the real header, company and Rev. rows without product or filing entries',async()=>{
  const a=archive('CE',{...ceFacts,ownProduct:true,projectProducts:[{productName:'产品甲',productCode:'TX'}]})
  addFiles(a,[initial])
  const c=await mountWorkspace(a)
  try{
    const summary = c.nodes('div').filter(n=>n.props.class?.includes('facts line'))
    strict.equal(summary.length,2)
    strict.match(c.label(summary[0]),/首次获证日期2022-08-02/)
    strict.doesNotMatch(c.label(summary[1]), /产品代码|ARCHIVE-ONLY/)
    for (const [q,key] of [['项目甲','projectCode'],['English','title'],['首次获证日期','firstObtainedDate']]) {
      c.state.keyword=q
      await c.flush()
      strict.deepEqual(keys(c.state.topMatches),[key])
      strict.equal(c.nodes('div').filter(n=>n.props.id==='leftscroll').some(n=>c.label(n).includes(c.state.topMatches[0].text)),false)
      strict.equal(c.nodes('div').filter(n=>n.props.class==='nav').length,0)
    }
    for (const query of ['产品甲','关联产品','追加产品','上传人','上传审批人','建档信息']) {
      c.state.keyword=query
      await c.flush()
      strict.deepEqual(c.state.topMatches,[])
      strict.deepEqual(c.state.matching,[])
    }
    for(const [q,group] of [['当前公司','补充说明'],['CE-1','证件信息'],['2021-01-01','证件信息']]){
      c.state.keyword=q
      await c.flush()
      strict.deepEqual(c.state.matching.map(g=>g.title),[group],q)
      if (group === '证件信息') strict.deepEqual(c.state.matching[0].revisions,[ceFacts.ceCertificates[0]])
      const pane=c.state.fieldScroll
      pane.scrollTop=50
      pane.top=30
      c.state.groupElements.get(group).top=170
      c.state.locate(group)
      strict.equal(c.state.location,group)
      strict.equal(pane.behavior,'smooth')
      strict.equal(pane.scrollTop,190)
    }
    strict.equal(c.buttons('合并 PDF 下载').length,0)
    strict.deepEqual(c.errors,[])
  }finally{c.app.unmount()}
})

test('K filters use full K number, distinguish K1 and K10 and clear on scope change',async()=>{
  const a=fda('TRADITIONAL_510K')
  addChange(a,21,[kinds[1]])
  a.fdaSelections.push(selection(101,'K1',[1000,2100,1002]))
  addChange(a,22,kinds,{kpNumber:'K10'})
  a.fdaSelections.push(selection(102,'K10',[2200,2201,2202]))
  const c=await mountWorkspace(a)
  try{
    await c.click('查看全部材料 ›')
    c.panel.scope='change'
    await c.flush()
    strict.deepEqual([...c.panel.numbers].sort(),['K1','K10'])
    c.panel.kpNumber='K1'
    await c.flush()
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[2100])
    c.panel.scope='current'
    await c.flush()
    strict.equal(c.panel.kpNumber,'')
    strict.deepEqual(c.panel.currentRows.map(r=>r.id),[2200,2201,2202])
    await c.click('合并 PDF 下载')
    strict.deepEqual(c.events.at(-1),['merge',10,102,false])
  }finally{c.app.unmount()}
})

test('change cards group field items by formal ID, show real statuses and isolate pending and rejected proposals',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial])
  addChange(a,21,['CHANGE_APPROVAL'])
  const item=(changeId, after)=>({changeId,itemType:'PRODUCT_NAME',beforeValueJson:'{"value":"原名"}',
    afterValueJson:JSON.stringify({value:after})})
  a.changeItems.push(item('21','正式名称'),item(22,'待审批名称'),item('23','驳回名称'),
    {...item('22','待审批型号'),itemType:'MODEL_SPECIFICATION'})
  a.unapprovedChanges.push(
    {id:'22',sourceSnapshotId:101,requestId:2200,status:'PENDING_APPROVAL'},
    {id:23,sourceSnapshotId:101,requestId:2300,status:'REJECTED'})
  for(const [id,status] of [[2100,'APPROVED'],[2200,'BPM_BOUND'],[2300,'REJECTED']]){
    a.applications.push({id,requestedAt:at,status,requesterName:'申请人'+id,reviewerName:id===2200?undefined:'审批人'+id,
      rejectReason:id===2300?'证载内容有误':undefined,
      detailJson:JSON.stringify({operation:'CHANGE_CERTIFICATE',changeId:id/100}),
      files:[file(id+1,'CHANGE',id/100,'CHANGE_APPROVAL')]})
  }
  const c=await mountWorkspace(a)
  try {
    c.tab.value='changes'
    await c.flush()
    const cards=()=>c.nodes('div').filter(el=>el.props['data-testid']==='registration-certificate-change-history')
    strict.equal(cards().length,3)
    const expected=[['change-21','已变更',['M-2','正式名称']],['change-22','待审批',['待审批名称','待审批型号']],
      ['change-23','已驳回',['驳回名称']]]
    for (const [key,status,values] of expected) {
      const matches=c.state.records.filter(r=>r.key===key)
      strict.equal(matches.length,1)
      const row=matches[0]
      strict.equal(row.changeStatus,status)
      strict.deepEqual(row.changes.map(r=>r.after),values)
      const card=cards().find(el=>c.label(el).includes(row.request.requesterName))
      strict.ok(card)
      strict.ok(c.walk(card).some(el=>el.props.class==='chip' && c.label(el)===status))
      strict.equal(c.walk(card).filter(el=>el.type==='tbody')[0].children.filter(n=>n.type==='tr').length,values.length)
      if (status==='已变更') continue
      strict.equal(row.snapshotId,undefined)
      strict.deepEqual(row.materials,[])
      strict.doesNotMatch(c.label(card),/查看当时详情|本次材料|单独下载|预览/)
      if(status==='已驳回')strict.match(c.label(card),/证载内容有误/)
      c.walk(card).find(el=>el.type==='button'&&c.label(el)==='对应审批').props.onClick()
      await c.flush()
      strict.deepEqual(c.state.approvalEvidence.applications.map(r=>r.id),[row.request.id])
      c.tab.value='changes'
      await c.flush()
    }
    strict.deepEqual(c.state.view.all.map(x=>x.id).sort(),[1000,2100])
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.equal(cards().length,0)
    strict.ok(c.state.approvalEvidence.applications.every(app=>app.id===10000))
  } finally {c.app.unmount()}
})

test('renewal cards read the event snapshot, format independent dates and expose only bound original files',async()=>{
  const a=archive('DOMESTIC',{certificateNo:'延续编号',classification:'III'},11,true)
  addFiles(a,[initial,initial])
  a.files[0].originalName='延续主件甲.pdf'
  a.files[1].originalName='延续主件乙.pdf'
  a.files.push({...file(1102,'VERSION',11,initial,'作废.pdf'),fileStatus:'VOIDED'},
    file(1103,'VERSION',12,initial,'另一版本.pdf'))
  Object.assign(a.version,{categoryChanged:true,approvalDate:[2025,4,1],effectiveDate:[2025,5,2],expiryDate:[2030,5,1]})
  a.renewal={sourceVersionId:10,sourceSnapshotId:100,targetSnapshotId:110,sourceStatus:'OLD',
    activatedSnapshotId:110,activatedAt:at,voidChangeIds:[]}
  addChange(a,22,['CHANGE_APPROVAL'],{certificateNo:'后续编号',classification:'II'})
  const c=await mountWorkspace(a)
  try {
    c.tab.value='changes'
    await c.flush()
    const cards=c.nodes('div').filter(el=>el.props['data-testid']==='registration-certificate-renewal-history')
    strict.equal(cards.length,1)
    const card=cards[0], nodes=c.walk(card)
    const rendered=renderedValues(c,nodes)
    strict.equal(rendered['批准日期'],'2025-04-01')
    strict.equal(rendered['生效日期'],'2025-05-02')
    strict.equal(rendered['有效期至'],'2030-05-01')
    strict.equal(rendered['产品分类是否变更'],'是')
    strict.equal(rendered['变更后注册证号'],'延续编号')
    strict.equal(rendered['变更后类别'],'第三类')
    strict.match(c.label(card),/延续注册证主件.*延续主件甲\.pdf.*延续主件乙\.pdf/)
    strict.doesNotMatch(c.label(card),/作废\.pdf|另一版本\.pdf|后续编号/)
    strict.deepEqual(c.state.view.all.map(row=>row.id).sort(),[1100,1101,2200])
    const action=kind=>c.walk(card).filter(el=>el.props['data-testid']==='registration-certificate-renewal-attachment-'+kind)
    strict.equal(action('download').length,2)
    action('preview')[1].props.onClick()
    strict.equal(c.events.at(-1)[0],'preview')
    strict.equal(c.events.at(-1)[1].id,1101)
    action('download')[1].props.onClick()
    strict.deepEqual(c.events.at(-1),['download',1101,{certificateId:501,versionId:11,sourceSnapshotId:110}])
    c.authorized.value.delete('1101')
    await c.flush()
    strict.equal(action('download').length,1)
    strict.equal(action('preview').length,2)
  } finally {c.app.unmount()}
  a.version.categoryChanged=false
  const unchanged=buildRecords(view(a),[a]).find(r=>r.entry?.operation==='renewal')
  strict.equal(unchanged.fields.find(f=>f.label==='产品分类是否变更').value,'否')
  strict.ok(!unchanged.fields.some(f=>f.label.startsWith('变更后')))
  const ce=archive('CE',{certificateNo:'CE-NEW'},12,true)
  addFiles(ce,[initial])
  const record=buildRecords(view(ce),[ce])[0]
  strict.equal(record.fields.find(f=>f.label==='证书编号').value,'CE-NEW')
  strict.ok(!record.fields.some(f=>f.label.includes('变更')))
  strict.equal(record.materials[0].label,'延续注册证文件')
})

const renewalFixture = (id, status='CURRENT') => {
  const a=archive('DOMESTIC',{certificateNo:'续证'+id},id,true)
  a.version.status=status
  a.renewal={sourceVersionId:id-1,sourceSnapshotId:(id-1)*10,targetSnapshotId:a.snapshotId,
    sourceStatus:'OLD',activatedSnapshotId:a.snapshotId,activatedAt:at,voidChangeIds:[]}
  addFiles(a,[initial])
  Object.assign(a.applications[0],{requesterName:'本次提交人',reviewerName:'本次审核人'})
  return a
}
const auditEvent = id => ({eventType:'RENEWAL_UPLOADED',targetVersionId:String(id),
  renewalOperatorName:'操作人'+id,renewalOperatedAt:String(at+1000),
  renewalApproverName:'签批人'+id,renewalApprovedAt:at+9000})
function renderedValues(c,nodes) {
  return Object.fromEntries(nodes.filter(n=>n.children.some(child=>child.props.class==='label')).map(n=>
    ['label','fieldval'].map(cls=>c.label(n.children.find(child=>child.props.class===cls)))))
}
const auditCards = c => c.nodes('div')
  .filter(n=>n.props['data-testid']==='registration-certificate-renewal-history')
  .map(card=>renderedValues(c,c.walk(card)))

test('initial filing and each authorized renewal render distinct formal audit names and Beijing times',async()=>{
  const a=renewalFixture(12), old=renewalFixture(11,'OLD')
  a.relatedVersionIds=[11]
  const calls=[]
  const c=await mountWorkspace(a,[old],undefined,false,async(certificateId,versionId)=>{
    calls.push([certificateId,versionId])
    return [auditEvent(999),{...auditEvent(versionId),eventType:'CHANGE_APPLIED',renewalOperatorName:'别的操作'},auditEvent(versionId)]
  })
  try {
    strict.deepEqual(calls,[])
    strict.equal(c.buttons('建档信息').length,0)
    strict.equal(c.state.data.groups.some(g=>g.fields.some(f=>f.key==='uploader')),false)
    await c.click('审批记录')
    const filing=c.nodes('section').find(n=>c.label(n).includes('建档信息'))
    strict.equal(filing.parent.parent.props.hidden,false)
    strict.equal(c.nodes('section').filter(n=>c.label(n).includes('建档信息')).length,1)
    const lines=c.walk(filing).filter(n=>n.type==='div' && n.children.some(child=>child.props.class==='label'))
    strict.deepEqual(lines.map(c.label),['上传人上传人','上传时间（北京时间）2025-06-20 09:00:00','上传审批人主管','首次正式建档时间（北京时间）2025-06-20 13:00:00'])
    strict.deepEqual(archiveFields({},[a],false),[])
    strict.deepEqual(archiveFields(initialAudit,[a,old],true),[])
    c.tab.value='changes'
    await c.flush()
    strict.deepEqual(calls.sort(),[[501,11],[501,12]])
    const cards=auditCards(c)
    strict.equal(cards.length,2)
    for(const id of [11,12]){
      const card=cards.find(item=>item['延续操作人']==='操作人'+id)
      strict.equal(card['延续审批人'],'签批人'+id)
      strict.equal(card['延续操作时间（北京时间）'],'2025-06-21 09:00:01')
      strict.equal(card['延续正式建档时间（北京时间）'],'2025-06-21 09:00:09')
      strict.equal(card['审批完成时间'],'2025-06-21 09:00:05')
    }
    c.state.switchSnapshot('11/110')
    await c.flush()
    c.tab.value='changes'
    await c.flush()
    strict.deepEqual(auditCards(c).map(card=>card['延续操作人']),['操作人11'])
    strict.equal(calls.length,2)
  }finally{c.app.unmount()}
})

test('renewal audit reports missing, duplicate and denied histories, never guesses from an application',async()=>{
  const a=renewalFixture(11)
  const outcomes=[
    async()=>[auditEvent(55)], async()=>[auditEvent(11),auditEvent(11)],
    async()=>{throw Error('该版本不可访问')},
    async()=>[{eventType:'RENEWAL_UPLOADED',targetVersionId:11,renewalOperatorName:'  ',actorId:789}]
  ]
  const c=await mountWorkspace(a,[],undefined,false,()=>outcomes.shift()())
  try{
    for(const message of ['未找到该版本的延续审计记录','延续审计记录不唯一','该版本不可访问']){
      c.tab.value='changes'
      await c.flush()
      const [card]=auditCards(c)
      strict.equal(card['延续审计'],message)
      strict.equal(card['延续操作人'],undefined)
      c.tab.value='basic'
      await c.flush()
    }
    c.tab.value='changes'
    await c.flush()
    const [card]=auditCards(c)
    for (const label of ['延续操作人','延续审批人','延续操作时间（北京时间）','延续正式建档时间（北京时间）']) strict.equal(card[label],'—')
    strict.equal(card['延续审计'],undefined)
    strict.equal(outcomes.length,0)
  }finally{c.app.unmount()}
})

test('a late renewal response cannot supply an audit to the next certificate',async()=>{
  let finish
  const a=renewalFixture(11)
  const c=await mountWorkspace(a,[],undefined,true,async id=>{
    if(String(id)==='501') return await new Promise(resolve=>{finish=resolve})
    return [{...auditEvent(11),renewalOperatorName:'第二张证'}]
  })
  try{
    c.instances.index.activeTab='changes'
    await c.flush()
    strict.equal(auditCards(c)[0]['延续审计'],'正在读取延续审计记录')
    c.route.params.id='502'
    await c.flush()
    c.instances.index.activeTab='changes'
    await c.flush()
    strict.equal(auditCards(c)[0]['延续操作人'],'第二张证')
    finish([auditEvent(11)])
    await c.flush()
    strict.equal(auditCards(c)[0]['延续操作人'],'第二张证')
  }finally{c.app.unmount()}
})

test('snapshot summary keeps historical labels, recorded status, formatted dates, notes and entrusted enterprises',async()=>{
  const a=archive('DOMESTIC',{certificateStatus:'VALID',effectiveDate:[2020,1,3],expiryDate:[2025,1,2],remark:'旧备注'})
  addFiles(a,[initial])
  Object.assign(a.snapshots[0],{entrustedProduction:true,enterpriseNames:['原厂甲','原厂乙']})
  addChange(a,21,['CHANGE_APPROVAL'],{certificateStatus:'SUSPENDED',expiryDate:[2030,4,5],remark:'新备注'})
  const c=await mountWorkspace(a)
  try{
    const expiry=()=>c.state.data.summaryRows[0].find(f=>f.key==='expiryDate')
    strict.equal(expiry().label,'有效期至')
    strict.equal(expiry().text,'2030-04-05')
    strict.equal(c.state.data.status,'暂停')
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.equal(expiry().label,'有效期至')
    strict.equal(expiry().text,'2025-01-02')
    strict.equal(flat(c.state.data).effectiveDate,'2020-01-03')
    strict.equal(c.state.data.status,'有效')
    strict.equal(c.state.data.facts.certificateStatus,'VALID')
    const fields=c.nodes('div').filter(n=>n.props.class==='fields').map(c.label).join('\n')
    strict.match(c.label(c.state.header),/受托企业名称原厂甲、原厂乙/)
    strict.doesNotMatch(fields,/受托企业名称|首次获证日期|原厂甲/)
    strict.match(fields,/备注旧备注/)
    strict.doesNotMatch(fields,/新备注/)
  }finally{c.app.unmount()}
})

test('fileless domestic filing retains its unique approved request and hides file sections and legacy dates',async()=>{
  const a=archive('DOMESTIC',{classification:'Ⅰ类',expiryDate:'2020-01-01',certificateNo:'旧备案号'})
  addFiles(a,[])
  a.applications.unshift({...a.applications[0],status:'REJECTED',id:2})
  const c=await mountWorkspace(a)
  try{
    strict.equal(entriesFor(a)[0].request.id,10000)
    strict.equal(c.state.showFileTab,false)
    strict.equal(c.state.showSidePanel,false)
    strict.equal(fields(a).numberLabel,'备案编号')
    strict.equal(flat(fields(a)).expiryDate,undefined)
    strict.equal(flat(fields(a)).effectiveDate,undefined)
    strict.equal(c.nodes('button').filter(b=>b.props['data-tab']==='files').length,0)
    strict.equal(fields(a,true).groups.flatMap(g=>g.fields).find(f=>f.key==='ownerCompanyName').text,'历史公司')
    a.applications.push({...a.applications[1],id:3})
    strict.throws(()=>entriesFor(a),/多次正式建档/)
  } finally {c.app.unmount()}
})

test('fileless exempt FDA initial approval retains its source; 510(k) and PMA cannot claim an unrelated empty application',()=>{
  for (const submissionType of ['EXEMPT','PMA','TRADITIONAL_510K']) {
    const a=archive('FDA',{submissionType,productNameEn:'Guide Wire',listingNumber:'D123'})
    addFiles(a,[])
    a.applications.unshift({...a.applications[0],status:'REJECTED',id:2})
    strict.equal(entriesFor(a)[0].request?.id,submissionType==='EXEMPT'?10000:undefined)
    if(submissionType==='EXEMPT'){
      strict.equal(fields(a,true).groups.flatMap(g=>g.fields).find(f=>f.key==='ownerCompanyName').text,'历史公司')
      a.applications.push({...a.applications[1],id:3})
      strict.throws(()=>entriesFor(a),/多次正式建档/)
    }
  }
})

test('legacy domestic filing preserves authorized material and hides downloads after a grant is removed',async()=>{
  const a=archive('DOMESTIC',{classification:'第一类',expiryDate:'2020-01-01'})
  addFiles(a,[initial,'CERTIFICATE_ATTACHMENT'])
  const c=await mountWorkspace(a)
  try{
    strict.equal(c.state.showFileTab,true)
    await c.click('查看全部材料 ›')
    c.panel.scope='history'
    await c.flush()
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[1001])
    const fileRows=()=>c.nodes('div').filter(n=>String(n.props['data-business-file-id'])==='1001')
    const buttons=row=>c.walk(row).filter(el=>el.type==='button' && el.props['data-testid'])
    strict.ok(fileRows().length)
    for(const row of fileRows()) strict.deepEqual(buttons(row).map(c.label),['预览','单独下载'])
    c.authorized.value.delete('1001')
    await c.flush()
    strict.ok(fileRows().length)
    for(const row of fileRows()){
      strict.deepEqual(buttons(row).map(c.label),['预览'])
      strict.match(c.label(row),/未获下载授权/)
    }
  } finally {c.app.unmount()}
})

test('real material rows expose independent preview and download actions for creation, renewal and change',async()=>{
  const a=archive('DOMESTIC'), pending=archive('DOMESTIC',{},11,true)
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  addChange(a,22,['CHANGE_APPROVAL'])
  addFiles(pending,[initial])
  pending.version.status='PENDING_EFFECTIVE'
  pending.renewal={sourceVersionId:10,sourceSnapshotId:101,targetSnapshotId:110,sourceStatus:'CURRENT',voidChangeIds:[]}
  a.relatedVersionIds=[11]
  const c=await mountWorkspace(a,[pending])
  try{
    c.authorized.value.add('1100')
    await c.flush()
    const anchors=()=>c.nodes('button').map(b=>b.props['data-testid'])
    for(const prefix of ['detail','renewal','change'])for(const suffix of ['preview','download']){
      strict.ok(anchors().includes('registration-certificate-'+prefix+'-attachment-'+suffix))
    }
    const rendered=id=>c.nodes('div').filter(n=>String(n.props['data-business-file-id'])===String(id))
    for (const [id,area] of [[1000,'detail'],[1001,'detail'],[1100,'renewal'],[2200,'change']]){
      strict.ok(rendered(id).length,'missing business file '+id)
      const buttons=row=>c.walk(row).filter(el=>el.type==='button' && el.props['data-testid'])
      for(const row of rendered(id)){
        const actions=buttons(row)
        strict.deepEqual(actions.map(b=>b.props['data-testid']),['preview','download'].map(s=>'registration-certificate-'+area+'-attachment-'+s))
        strict.deepEqual(actions.map(c.label),['预览','单独下载'])
        actions[0].props.onClick()
        strict.equal(c.events.at(-1)[0],'preview')
        strict.equal(c.events.at(-1)[1].id,id)
        actions[1].props.onClick()
        strict.deepEqual(c.events.at(-1).slice(0,2),['download',id])
      }
      c.authorized.value.delete(String(id))
      await c.flush()
      strict.ok(rendered(id).length)
      for(const row of rendered(id)){
        strict.deepEqual(buttons(row).map(c.label),['预览'])
        strict.match(c.label(row),/未获下载授权/)
        buttons(row)[0].props.onClick()
        strict.equal(c.events.at(-1)[0],'preview')
        strict.equal(c.events.at(-1)[1].id,id)
      }
      c.authorized.value.add(String(id))
      await c.flush()
    }
    c.authorized.value.delete('1100')
    await c.flush()
    strict.ok(!anchors().includes('registration-certificate-renewal-attachment-download'))
    strict.ok(anchors().includes('registration-certificate-renewal-attachment-preview'))
    c.state.switchSnapshot('11/110')
    await c.flush()
    strict.ok(c.state.pending)
    strict.deepEqual(c.state.view.current.map(f=>f.id),[1100])
    strict.deepEqual(c.state.approvalEvidence.applications.map(app=>app.id),[11000])
    await c.click('返回当前详情')
    strict.equal(c.state.pending,false)
    strict.ok(c.state.view.current.every(f=>f.ownerId!==11))
  }finally{c.app.unmount()}
})

test('basic detail keeps direct download guarded and the central access link keeps its file id',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  const c=await mountWorkspace(a,[],undefined,true)
  try {
    const page=c.instances.index
    strict.equal(page.canRequestFileDownload,true)
    page.downloadAuthorizedFileIds.delete('1001')
    await c.flush()
    const rows=c.nodes('div').filter(n=>String(n.props['data-business-file-id'])==='1001')
    strict.ok(rows.length)
    for(const row of rows){
      strict.match(c.label(row),/未获下载授权/)
      strict.deepEqual(c.walk(row).filter(n=>n.type==='button' && n.props['data-testid']).map(c.label),['预览'])
    }
    c.route.query.mode='access-request'
    c.route.query.downloadFileId='1001'
    await c.flush()
    strict.equal(page.activeTab,'files')
    const panels=c.nodes('access-panel')
    strict.equal(panels.length,1)
    const options=panels[0].props
    strict.equal(options['initial-action'],'access')
    strict.ok(Object.hasOwn(options,'read-only'))
    strict.equal(options['initial-access-request-type'],'DOWNLOAD_FILE')
    strict.equal(options['initial-download-business-file-id'],'1001')
    strict.equal(options['business-file-id'],'1001')
    strict.equal(options['version-id'],10)
    strict.deepEqual(options['downloadable-files'].map(file=>file.businessFileId),[1000,1001])
    strict.equal(page.canDirectDownload(1001),false)
    delete c.route.query.downloadFileId
    await c.flush()
    strict.equal(c.nodes('access-panel')[0].props['initial-download-business-file-id'],'')
  }finally{c.app.unmount()}
})

test('normal detail keeps workflow unmounted until an eligible employee opens the central download request',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  const c=await mountWorkspace(a,[],undefined,true)
  try {
    const page=c.instances.index
    strict.equal(c.nodes('access-panel').length,0)
    await c.click('查看全部材料 ›')
    strict.equal(page.activeTab,'files')
    strict.equal(page.viewMode,'current')
    strict.equal(c.nodes('access-panel').length,0)
    strict.equal(c.buttons('下载申请').length,1)
    await c.click('下载申请')
    strict.equal(page.viewMode,'access-request')
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.accessRequestType,'DOWNLOAD_FILE')
    strict.deepEqual(c.instances.ActionPanel.downloadFileOptions.map(f=>f.businessFileId),[1000,1001])
    strict.deepEqual(c.nodes('button').filter(n=>n.props.role==='tab').map(n=>n.props['data-tab']),['basic','files','changes','approvals'])
    strict.ok(c.nodes('div').some(n=>n.props.class==='left' && !n.props.hidden && c.walk(n).includes(c.nodes('access-panel')[0])))
    strict.equal(c.buttons('提交访问申请').length,0)
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[])
    await c.click('收起申请')
    strict.equal(page.viewMode,'current')
    strict.equal(page.activeTab,'files')
    strict.equal(c.nodes('access-panel').length,0)
    await c.click('下载申请')
    page.activeTab='changes'
    await c.flush()
    strict.equal(c.nodes('access-panel').length,0)
    page.activeTab='files'
    await c.flush()
    strict.equal(c.nodes('access-panel').length,0)
    await c.click('下载申请')
    c.route.params.id='502'
    await c.flush()
    strict.equal(page.activeTab,'basic')
    strict.equal(c.nodes('access-panel').length,0)
  }finally{c.app.unmount()}
})

test('ordinary details keep the central download request hidden without create permission or for the approving role',async()=>{
  for(const access of [{allowed:false},{roles:['dcc_registration_certificate_approver']}]){
    const a=archive('DOMESTIC')
    addFiles(a,[initial])
    const c=await mountWorkspace(a,[],undefined,true,undefined,access)
    try {
      await c.click('查看全部材料 ›')
      strict.equal(c.instances.index.canRequestFileDownload,false)
      strict.equal(c.buttons('下载申请').length,0)
      strict.equal(c.nodes('access-panel').length,0)
      c.route.query.downloadFileId='1000'
      await c.flush()
      strict.equal(c.nodes('access-panel').length,0)
    }finally{c.app.unmount()}
  }
})

test('a dedicated access link requires the existing upload role or create permission before mounting the form',async()=>{
  const access=vue.reactive({allowed:false,roles:[]})
  const a=archive('DOMESTIC')
  addFiles(a,[initial])
  const c=await mountWorkspace(a,[],undefined,true,undefined,access)
  try{
    c.route.query.mode='access-request'
    await c.flush()
    strict.equal(c.nodes('access-panel').length,0)
    strict.ok(c.nodes('el-alert').some(n=>n.props.title==='当前账号没有注册证访问申请权限。'))
    access.roles.push('dcc_registration_certificate_upload')
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.accessRequestType,'VIEW_OLD_CERTIFICATE')
    strict.equal(c.instances.index.canRequestFileDownload,false)
    strict.equal(c.instances.index.canDirectDownload(1000),false)
    access.roles.pop()
    access.allowed=true
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    access.allowed=false
    await c.flush()
    strict.equal(c.nodes('access-panel').length,0)
    strict.equal(c.buttons('提交访问申请').length,0)
  }finally{c.app.unmount()}
})

test('只读目录只显示接口授权给本证、本快照的明细，历史不借用当前绑定', async()=>{
  const a=archive('DOMESTIC',{catalogDetailIds:[90]})
  addFiles(a,[initial])
  addChange(a,21,['CHANGE_APPROVAL'])
  const mount=detail=>mountWorkspace(a,[],undefined,false,undefined,{detail})
  const unauthorized=await mount({})
  try { strict.equal(unauthorized.nodes('catalog-table').length,0) } finally { unauthorized.app.unmount() }
  const c=await mount({catalogDetailIds:[91,92]})
  try {
    const props=c.nodes('catalog-table')[0].props
    strict.deepEqual(props['model-value'],[91,92])
    strict.ok(Object.hasOwn(props,'readonly'))
    strict.equal(Object.keys(props).some(key=>key.startsWith('onUpdate')),false)
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.equal(c.nodes('catalog-table').length,0)
    await c.click('返回当前详情')
    strict.deepEqual(c.nodes('catalog-table')[0].props['model-value'],[91,92])
  } finally { c.app.unmount() }
  a.version.status='OLD'
  const old=await mount({catalogDetailIds:[90]})
  try {
    strict.deepEqual(old.nodes('catalog-table')[0].props['model-value'],[90])
    strict.match(old.label(old.state.fieldScroll),/关联关系取自本次留档/)
    strict.equal(old.buttons('追加产品').length,0)
  } finally { old.app.unmount() }
})
test('opening the request on an old certificate preserves the old version, query and historical facts',async()=>{
  const a=archive('DOMESTIC',{certificateNo:'历史编号'})
  a.version.status='OLD'
  addFiles(a,[initial])
  const c=await mountWorkspace(a,[],undefined,true)
  try{
    c.route.query={mode:'old-detail',versionId:'10'}
    await c.flush()
    const page=c.instances.index
    strict.equal(page.viewMode,'old-detail')
    await c.click('查看全部材料 ›')
    await c.click('下载申请')
    strict.equal(c.nodes('access-panel')[0].props['version-id'],10)
    strict.equal(page.isOldRegistrationCertificateDetail,true)
    strict.equal(c.instances.ArchiveWorkspace.data.number,'历史编号')
    strict.equal(c.instances.ArchiveWorkspace.historical,true)
    await c.click('收起申请')
    strict.equal(page.viewMode,'old-detail')
    strict.deepEqual({...c.route.query},{mode:'old-detail',versionId:'10'})
    strict.equal(page.activeTab,'files')
  }finally{c.app.unmount()}
})

test('access links bind only the specified formal file, never substitute the first file or retain a previous selection',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  const c=await mountWorkspace(a,[],undefined,true)
  try{
    c.route.query.downloadFileId='1001'
    await c.flush()
    strict.equal(c.instances.index.activeTab,'files')
    strict.equal(c.nodes('access-panel').length,1)
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[1001])
    c.route.query.downloadFileId='1000'
    await c.flush()
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[1000])
    c.route.query.mode='access-request'
    c.route.query.downloadFileId=['1001']
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[1001])
    for(const id of ['9999','-1','',null,['1000','1001']]){
      c.route.query.downloadFileId=id
      await c.flush()
      strict.equal(c.nodes('access-panel').length,0)
      strict.equal(c.buttons('提交访问申请').length,0)
      strict.ok(c.nodes('el-alert').some(el=>el.props.title?.includes('链接指定的文件')))
    }
    c.route.query.downloadFileId='1001'
    await c.flush()
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[1001])
    strict.equal(c.instances.ActionPanel.accessRequestType,'DOWNLOAD_FILE')
    delete c.route.query.downloadFileId
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.accessRequestType,'VIEW_OLD_CERTIFICATE')
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[])
    delete c.route.query.mode
    await c.flush()
    strict.equal(c.nodes('access-panel').length,0)
  }finally{c.app.unmount()}
})

test('mounted workspace never shows missing or late archives as a success',async()=>{
  const a=archive('CE',ceFacts)
  addFiles(a,[initial])
  let finish
  const c=await mountWorkspace(a,[],()=>new Promise(resolve=>{finish=resolve}))
  c.app.unmount()
  finish(a)
  await c.flush()
  strict.equal(c.events.some(e=>e[0]==='archive'),false)
  const d=await mountWorkspace(a,[],async()=>({...a,snapshotId:999}))
  try{
    strict.match(d.state.error,/已变动/)
    strict.equal(d.events.some(e=>e[0]==='archive'),false)
    strict.ok(d.events.some(e=>e[0]==='error'))
  }finally{d.app.unmount()}
})

test('detail keeps historical-only CE evidence accessible and clears preview on close, scope and certificate switches',async()=>{
  const a=archive('CE',ceFacts)
  addFiles(a,[initial,'CE_PRODUCT_PROOF_LETTER','CE_DOC'])
  a.files[1].originalName='独立历史证明信.pdf'
  a.files[2].originalName='初始声明.pdf'
  const c=await mountWorkspace(a,[],undefined,true)
  try{
    const page=c.instances.index
    strict.equal(page.activeTab,'basic')
    await c.click('查看全部材料 ›')
    strict.equal(page.activeTab,'files')
    c.panel.scope='history'
    await c.flush()
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[1001])
    await c.click('预览',c.buttons('预览').length-1)
    strict.equal(c.nodes('dialog')[0].open,true)
    strict.equal(c.nodes('nav').length,1)
    strict.equal(page.selectedPreviewTitle,'独立历史证明信.pdf')
    strict.deepEqual(page.selectedPreviewSource,{type:'DCC_REGISTRATION_CERTIFICATE',businessFileId:1001})
    await c.click('附件目录')
    strict.equal(c.nodes('nav').length,0)
    await c.click('关闭预览')
    await c.flush()
    strict.equal(c.nodes('dialog').length,0)
    strict.equal(page.selectedPreviewSource,null)
    strict.deepEqual(page.previewItems,[])
    await c.click('预览',c.buttons('预览').length-1)
    c.panel.scope='initial'
    await c.flush()
    strict.equal(page.selectedPreviewSource,null)
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[1000,1002])
    await c.click('预览',0)
    await c.click('预览 '+page.previewItems[1].originalName)
    strict.equal(page.selectedPreviewSource.businessFileId,1002)
    await c.click('预览 '+page.previewItems[0].originalName)
    strict.equal(page.selectedPreviewSource.businessFileId,1000)
    c.route.params.id='502'
    await c.flush()
    strict.equal(page.detail.certificateId,'502')
    strict.equal(page.activeTab,'basic')
    strict.equal(c.nodes('dialog').length,0)
    strict.equal(page.selectedPreviewSource,null)
    strict.equal(page.selectedPreviewTitle,'')
    strict.equal(c.instances.MaterialPanel.scope,'current')
    strict.deepEqual(c.errors,[])
  }finally{c.app.unmount()}
})

test('field links use the authorized snapshot, exact category and matching business value',async()=>{
  const a=archive('DOMESTIC',{certificateNo:'D1'})
  a.snapshots[0].modelSpecification='M-8'
  addFiles(a,[initial,'DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_OTHER_FILE'])
  a.files[2].originalName=a.files[1].originalName
  const c=await mountWorkspace(a,[],undefined,true)
  try{
    strict.deepEqual(c.state.numberFiles.map(r=>r.id),[1000])
    strict.deepEqual(c.state.fieldFiles.modelSpecification.map(r=>r.id),[1001])
    c.state.fieldScroll.scrollTop=85
    c.state.materialScroll.scrollTop=60
    await c.click('查看原件')
    strict.equal(c.instances.index.selectedPreviewSource.businessFileId,1001)
    c.state.fieldScroll.scrollTop=0
    c.state.materialScroll.scrollTop=0
    await c.click('关闭预览')
    strict.equal(c.state.fieldScroll.scrollTop,85)
    strict.equal(c.state.materialScroll.scrollTop,60)
    const links=load('detail/fieldMaterials').fieldMaterials
    strict.deepEqual(links(a,{...a.snapshots[0],modelSpecification:'M-9'},fields(a),view(a).current).fields,{})
  }finally{c.app.unmount()}
})
test('a new K number separates one uploaded item and three retired references, with bounded snapshots',async()=>{
  const a=fda('SPECIAL_510K')
  addChange(a,21,[kinds[1]],{kpNumber:'K2'})
  a.fdaSelections.push(selection(101,'K2',[null,2100,null]))
  const c=await mountWorkspace(a)
  try {
    const group=c.state.view.groups.find(g=>g.entry.change)
    strict.equal(load('detail/materials').materialCountText(group.rows),'本次上传 1 份 · 退出关联 3 份')
    strict.equal(c.instances.ArchiveSnapshots.rows.length,2)
    strict.equal(c.instances.RegistrationRecords.opened.size,1)
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.deepEqual(c.instances.ArchiveSnapshots.rows.map(r=>r.snapshot.id),[100])
    strict.ok(c.state.view.current.every(r=>r.source.facts.kpNumber==='K1'))
  }finally{c.app.unmount()}
})

test('换号只留新 Summary 时逐项列缺件，不能合并，原号三份保留在原快照',async()=>{
  const a=fda('TRADITIONAL_510K')
  addChange(a,21,[kinds[1]],{kpNumber:'K2'})
  const selected=selection(101,'K2',[1000,2100,1002])
  selected.parts=selected.parts.filter(p=>p.category===kinds[1])
  a.fdaSelections.push(selected)
  const c=await mountWorkspace(a)
  try {
    strict.deepEqual(c.state.view.current.map(f=>f.id),[2100])
    strict.match(c.panel.mergeReason,/缺少 .*SE.*Indications for Use/)
    strict.equal(c.state.view.groups.find(g=>g.entry.change?.id===21).rows.filter(r=>r.treatment==='退出关联').length,3)
    c.panel.merge()
    strict.ok(!c.events.some(e=>e[0]==='merge'))
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.deepEqual(c.panel.currentRows.slice(0,3).map(r=>r.id),[1000,1001,1002])
  } finally { c.app.unmount() }
})

const { downloadCatalog, applyOptions } = load('download/catalog')
test('国内沿用批件保留原始编号，旧证不在可见档案时不返回原件',()=>{
  const old=archive('DOMESTIC',{certificateNo:'国内原证'},9)
  old.version.status='OLD'
  addFiles(old,[initial])
  addChange(old,21,['CHANGE_APPROVAL'])
  const current=archive('DOMESTIC',{certificateNo:'国内新证',domesticChangeIds:[21]})
  addFiles(current,[initial])
  const list=downloadCatalog([old,current])
  strict.equal(list.certificateNo,'国内新证')
  strict.equal(list.files.find(f=>f.id===2100).historical,false)
  strict.match(list.files.find(f=>f.id===2100).source,/沿用.*国内原证/)
  strict.match(list.files.find(f=>f.id===900).groupName,/历史材料.*国内原证/)
  strict.deepEqual(downloadCatalog([current]).files.map(f=>f.id),[1000])
})
test('CE 同名文件与旧版本编号按源快照保留，禁选与授权独立于适用性',()=>{
  const old=archive('CE',{ceCertificates:[{certificateNo:'原CE'}]},9)
  old.version.status='OLD'
  addFiles(old,[initial])
  const current=archive('CE',{ceCertificates:[{certificateNo:'新CE'}]})
  addFiles(current,[initial,'CE_DOC','CE_IFU','CE_OTHER_FILE'])
  current.files.push({...current.files[1]})
  const list=downloadCatalog([current,old])
  strict.equal(list.files.length,5)
  strict.equal(list.files.filter(f=>!f.historical).length,4)
  strict.match(list.files[4].groupName,/原CE/)
  const {files,revisions}=applyOptions(list.files,[
    {businessFileId:'1000',status:'PENDING'}, {businessFileId:1001,status:'AUTHORIZED'},
    {businessFileId:1002,status:'REJECTED',rejectReason:'用途',revision:'3'},
    {businessFileId:900,status:'WITHDRAWN',revision:'4'}
  ])
  strict.deepEqual(files.map(f=>f.status),['PENDING','AUTHORIZED','REJECTED','BLOCKED','WITHDRAWN'])
  strict.equal(files[2].rejectReason,'用途')
  strict.deepEqual([...revisions.keys()],['1002','900'])
  old.snapshots[0].factsJson=JSON.stringify({certificateType:'CE'})
  strict.match(downloadCatalog([current,old]).files[4].groupName,/未记录/)
})
test('FDA 三件套只通过当前快照的文件引用勾选，历史 K 号单列',()=>{
  const a=fda('TRADITIONAL_510K')
  addChange(a,23,kinds,{kpNumber:'K2'})
  const next=selection(101,'K2',[2300,2301,2302])
  next.parts.forEach(p=>p.sourceSnapshotId=101)
  a.fdaSelections.push(next)
  const {files}=downloadCatalog([a])
  strict.deepEqual(files.filter(f=>f.currentFdaTrio).map(f=>f.id),[2300,2301,2302])
  strict.ok(files.filter(f=>f.id<2300).every(f=>f.historical && f.groupName.includes('K1')))
})

test('材料页已勾选的文件与单份入口一起带入，返回后刷新在审状态',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  const c=await mountWorkspace(a,[],undefined,true)
  try {
    const page=c.instances.index
    await c.click('查看全部材料 ›')
    page.downloadAuthorizedFileIds.clear()
    await c.flush()
    const row=id=>c.nodes('div').find(n=>String(n.props['data-business-file-id'])===id &&
      c.walk(n).some(child=>child.type==='input' && child.props.type==='checkbox'))
    const box=id=>c.walk(row(id)).find(n=>n.type==='input')
    box('1000').props.onChange()
    await c.flush()
    strict.equal(box('1000').props.checked,true)
    c.walk(row('1001')).find(n=>n.type==='button' && c.label(n)==='申请下载').props.onClick()
    await c.flush()
    strict.deepEqual(c.instances.ActionPanel.selectedDownloadBusinessFileIds,[1000,1001])
    c.instances.ActionPanel.closeRequest(true)
    await c.flush()
    strict.equal(page.checkedIds.size,0)
    strict.equal(page.activeTab,'files')
    strict.equal(c.nodes('access-panel').length,0)
    page.downloadAuthorizedFileIds.clear()
    page.selectable.set('1000','审批中')
    await c.flush()
    strict.equal(box('1000').props.disabled,true)
    strict.match(c.label(row('1000')),/审批中/)
  } finally {c.app.unmount()}
})

test('从材料页打开真实申请弹窗，混合提交一单并读取真实接口格式的回执',async()=>{
  const current=archive('CE',{certificateNo:'CE2'})
  const old=archive('CE',{certificateNo:'CE1'},9)
  old.version.status='OLD'
  current.relatedVersionIds=[9]
  addFiles(current,[initial,'CE_DOC','CE_IFU','CE_OTHER_FILE'])
  addFiles(old,[initial])
  const sent=[]
  const transport={
    get:async ({url,params,headers})=>{
      if(url.endsWith('/download-grants'))return params.businessFileIds.split(',').map(businessFileId=>({businessFileId,canDownload:false}))
      if(url.endsWith('/download-submission')){
        strict.equal(headers['Idempotency-Key'],'key')
        return {requestId:'777',status:'BPM_BOUND'}
      }
      if(url.includes('/501') && !url.includes('history'))return {certificateId:501,versionId:10,snapshotId:100,status:'CURRENT',factsJson:current.snapshots[0].factsJson}
      throw Error('unexpected read '+url)
    },
    post:async ({url,params,data,headers})=>{
      if(url.endsWith('/download-options')){
        strict.equal(params.certificateId,501)
        return data.map(businessFileId=>({businessFileId,status:'AVAILABLE',revision:'snapshot-'+businessFileId}))
      }
      strict.equal(url,'/dcc/registration-certificates/access-requests')
      strict.equal(headers['Idempotency-Key'],'key')
      sent.push(data)
      return '777'
    }
  }
  const c=await mountWorkspace(current,[old],undefined,true,undefined,{transport})
  try {
    await c.click('查看全部材料 ›')
    await c.click('下载申请')
    const dialog=c.instances.DownloadDialog
    strict.equal(dialog.groups.length,2)
    for(const group of dialog.groups)dialog.setPicked(group.can,true)
    await c.flush()
    await c.click('下一步，填写用途')
    dialog.purpose='  客户核查  '
    await c.flush()
    await c.click('提交下载申请（5 份）')
    strict.equal(sent.length,1)
    strict.deepEqual(sent[0].businessFileIds,[1000,1001,1002,1003,900])
    strict.equal(sent[0].fileRevisions[900],'snapshot-900')
    strict.equal(sent[0].purpose,'客户核查')
    strict.equal(dialog.receipt.requestId,'777')
    strict.equal(dialog.receipt.status,'审批中')
    await c.click('返回材料列表')
    strict.equal(c.nodes('access-panel').length,0)
  } finally {c.app.unmount()}
})


test('管理员替换材料按审计文件 ID 与真实修订隔离，旧快照不出现后续文件', () => {
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS','DOMESTIC_TECHNICAL_REQUIREMENTS'])
  const old=a.snapshots[0]
  const next=snapshot(10,101,2,parseFacts(old.factsJson))
  a.snapshots.unshift(next); a.snapshotId=next.id
  a.files.push({...file(2000,'VERSION',10,'DOMESTIC_INSTRUCTIONS','新说明书.pdf'),sourceSnapshotId:101})
  a.modifications.push({snapshotId:101,eventType:'MODIFY_CERTIFICATE_ATTRIBUTES',occurredAt:at+86400000,
    detailJson:JSON.stringify({mode:'DIRECT',snapshotId:100,input:{reason:'更新说明书'},fileChanges:[
      {kind:'DOMESTIC_INSTRUCTIONS',previous:[{id:1001,name:'旧说明书.pdf'}],replacement:[{id:2000,name:'新说明书.pdf'}]}]})})
  const now=view(a), prior=view(a,[a],true,old)
  strict.ok(!prior.all.some(row=>row.id===2000))
  strict.ok(prior.current.some(row=>row.id===1001))
  strict.equal(now.all.find(row=>row.id===1001).status,'已替换')
  strict.deepEqual(now.current.map(row=>row.id),[1000,1002,2000])
  const audit=buildRecords(now,[a]).find(row=>row.title==='管理员直接修改')
  strict.equal(audit.materials[0].id,2000)
  strict.ok(audit.changes.some(row=>row.before==='旧说明书.pdf'&&row.after==='新说明书.pdf'))
  strict.ok(!buildRecords(prior,[a],old.id).some(row=>row.title==='管理员直接修改'))
})

test('单独变更国内说明书替换旧说明书，不产生缺批件提醒', () => {
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS','DOMESTIC_TECHNICAL_REQUIREMENTS'])
  addChange(a,21,['DOMESTIC_INSTRUCTIONS'],{domesticChangeIds:[21]})
  a.changes[0].instructionsOnly=true
  strict.equal(view(a).all.find(row=>row.id===1001).status,'已替换')
  strict.ok(view(a).current.some(row=>row.id===2100))
  strict.deepEqual(view(a).notices,[])
  const renewal=archive('DOMESTIC',{},11,true)
  addFiles(renewal,[initial,'DOMESTIC_INSTRUCTIONS'])
  strict.equal(view(renewal).current.find(row=>row.fileKind==='DOMESTIC_INSTRUCTIONS').treatment,'本次上传')
})

test('CE 单更说明书与 FDA 列名截图保留真实分类', () => {
  const ce=archive('CE',ceFacts)
  addFiles(ce,[initial,'CE_IFU'])
  addChange(ce,21,['CE_IFU'])
  strict.equal(view(ce).all.find(row=>row.id===1001).status,'已替换')
  strict.ok(view(ce).current.some(row=>row.id===2100))
  const fda=archive('FDA',{submissionType:'EXEMPT'})
  addFiles(fda,['FDA_LISTING_SCREENSHOT'])
  strict.equal(view(fda).current[0].label,'列名截图')
})

test('迟批作废且无生效快照的变更仅留历史记录，不进入适用材料', () => {
  const old=archive('DOMESTIC')
  addFiles(old,[initial])
  const next=archive('DOMESTIC',{},11,true)
  addFiles(next,[initial])
  next.changes.push({id:21,sourceVersionId:10,sourceSnapshotId:100,resultingSnapshotId:null,status:'VOIDED',historicalSupplement:false,approvalDate:'2025-01-01'})
  const result=view(next,[next,old])
  strict.ok(!result.groups.some(group=>group.entry.change?.id===21))
  const record=buildRecords(result,[next,old]).find(row=>row.key==='change-21')
  strict.equal(record.changeStatus,'已作废')
  strict.equal(record.snapshotId,undefined)
  const restricted=buildRecords(view(next,[next]),[next]).find(row=>row.key==='change-21')
  strict.deepEqual(restricted.changes,[])
  strict.ok(restricted.relations[0].includes('未返回原始字段快照'))
})


test('跨期变更按实际结果版本及修订显示，不把新证结果挂回原证', () => {
  const old=archive('DOMESTIC')
  addFiles(old,[initial])
  const next=archive('DOMESTIC',{},11,true)
  addFiles(next,[initial])
  const target=addChange(next,21,['CHANGE_APPROVAL'],{domesticChangeIds:[21]})
  next.changes[0].sourceSnapshotId=100
  next.changes[0].sourceVersionId=10
  strict.ok(!buildRecords(view(old,[old,next],true,old.snapshots[0]),[old,next],100).some(row=>row.key==='change-21'))
  const record=buildRecords(view(next,[next,old]),[next,old]).find(row=>row.key==='change-21')
  strict.equal(record.snapshotId,target.id)
  strict.equal(record.materials[0].source.archive.version.id,11)
  strict.equal(record.materials[0].source.snapshot.id,target.id)
})

test('豁免与 PMA 往返时原材料只在所属历史快照中适用，不自动恢复旧截图',()=>{
  const a=archive('FDA',{submissionType:'EXEMPT'})
  addFiles(a,['FDA_LISTING_SCREENSHOT'])
  const first=a.snapshots[0]
  strict.deepEqual(view(a).current.map(f=>f.fileKind),['FDA_LISTING_SCREENSHOT'])
  addChange(a,21,['CHANGE_APPROVAL',kinds[1],'FDA_PRODUCT_DESCRIPTION_LABELING'],{submissionType:'PMA',kpNumber:'P2'})
  const second=a.snapshots.find(s=>s.id===a.snapshotId)
  strict.deepEqual(view(a).current.map(f=>f.id),[2100,2101,2102])
  addChange(a,22,[],{submissionType:'EXEMPT',kpNumber:undefined})
  strict.deepEqual(view(a).current,[])
  strict.deepEqual(view(a,[a],true,first).current.map(f=>f.id),[1000])
  strict.deepEqual(view(a,[a],true,second).current.map(f=>f.id),[2100,2101,2102])
  strict.equal(view(a).all.length,4)
})

test('办理表单与详情使用同一快照的当前文件，替换的说明书只归历史，版本变动停止回填', () => {
  const { approvedVersionFiles } = load('detail/materials')
  const a = archive('DOMESTIC')
  addFiles(a, [initial, 'DOMESTIC_INSTRUCTIONS', 'DOMESTIC_TECHNICAL_REQUIREMENTS'])
  const original = a.snapshotId
  addChange(a, 27, ['DOMESTIC_INSTRUCTIONS', 'DOMESTIC_INSTRUCTIONS'])
  const files = approvedVersionFiles(a, a.version.id, a.snapshotId)
  strict.deepEqual(files.map(f => f.id), [1000, 1002, 2700, 2701])
  strict.equal(a.files.length, 5)
  strict.throws(() => approvedVersionFiles(a, a.version.id, original), /版本或快照已变化/)
  strict.throws(() => approvedVersionFiles(a, 50, a.snapshotId), /版本或快照已变化/)
  a.version.status = 'OLD'
  strict.throws(() => approvedVersionFiles(a, a.version.id, a.snapshotId), /版本或快照已变化/)
})

test('预览申请下载仅打开申请表，保留当前材料勾选',async()=>{
  const a=archive('DOMESTIC')
  addFiles(a,[initial,'DOMESTIC_INSTRUCTIONS'])
  const c=await mountWorkspace(a,[],undefined,true)
  try {
    await c.click('查看全部材料 ›')
    const page=c.instances.index
    page.downloadAuthorizedFileIds.clear()
    await c.flush()
    await c.click('预览')
    const id=page.previewId
    const dialog=c.nodes('dialog')[0]
    c.walk(dialog).find(n=>n.type==='el-button' && c.label(n)==='申请下载').props.onClick()
    await c.flush()
    strict.equal(dialog.open,false)
    strict.equal(page.checkedIds.has(id),true)
    strict.equal(c.nodes('access-panel').length,1)
  } finally {c.app.unmount()}
})

test('CE 详情中文名、证书编号和复制按钮位于同一行',async()=>{
  const c=await mountWorkspace(archive('CE',ceFacts))
  try {
    const row=c.nodes('div').find(node=>node.props.class==='row certificate-identity')
    strict.match(c.label(row),/中文名.*CE-2.*复制/)
    strict.ok(c.walk(row).some(node=>node.props['data-field']==='number'))
  } finally {c.app.unmount()}
})
