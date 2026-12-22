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
const { buildFields } = load('detail/fields')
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
const flat = data => Object.fromEntries([...data.primary,...data.groups.flatMap(g=>g.fields)].map(f=>[f.key,f.text]))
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
  strict.equal(info.entrustedProduction,'否')
  strict.equal(info.ownProduct,'否')
  strict.equal(info.structureComposition,'材料\n结构')
  for(const key of ['projectCode','classification','firstObtainedDate','effectiveDate','expiryDate','registrationLink','modelSpecification',
    'registrantName','residenceAddress','productionAddress','intendedUse','otherContentDescription','remark','ownerCompanyName','formalizedAt'])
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
  strict.equal(renewalDecisions(next,[next]).filter(s=>s.includes('未返回可查看原件')).length,3)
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
})

const ceFacts = { productNameEn:'English Name', tradeName:'Trademark', notifiedBodyCode:'2189', productCode:'ARCHIVE-ONLY',
  ceCertificates:[{revision:'00',certificateNo:'CE-1',issueDate:'2021-01-01'},{revision:'02',certificateNo:'CE-2',issueDate:null}] }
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
  strict.equal(flat(fields(empty)).firstObtainedDate,'—')
  strict.equal(fields(empty).number,null)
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

test('PMA and exempt do not expose 510(k) status or sections, customer holder is conditional',()=>{
  const a=archive('FDA',{submissionType:'PMA',customerHeld:false,customerName:'hide',kpNumber:'P001'})
  addFiles(a,[initial,kinds[1],'FDA_PRODUCT_DESCRIPTION_LABELING'])
  strict.deepEqual(rows(view(a),'initial').map(r=>r.label),['批准信函','Summary','Labeling'])
  strict.equal(flat(fields(a)).certificateHolder,undefined)
  strict.equal(flat(fields(a)).customerName,undefined)
  const ex=archive('FDA',{submissionType:'EXEMPT',customerHeld:true,kpNumber:'hide',approvalLetterStatus:'VALID'})
  strict.equal(fields(ex).number,undefined)
  for (const key of ['certificateHolder','approvalDate','approvalLetterStatus','kpNumber']) strict.equal(flat(fields(ex))[key],undefined)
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
  strict.equal(flat(prior).projectCode,'—')
  strict.equal(prior.unrecordedProjects,true)
  strict.equal(flat(prior).ownerCompanyName,'历史公司')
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
    const filename = path.join(root,name==='ActionPanel'?'workflow':'detail',name+'.vue')
    const { descriptor } = parse(fs.readFileSync(filename,'utf8'), { filename })
    for (const m of descriptor.template.content.matchAll(/<(el-[a-z-]+)/g)) tags.add(m[1])
    const script = compileScript(descriptor,{id:name})
    const template = compileTemplate({id:name, filename, source:descriptor.template.content,
      compilerOptions:{bindingMetadata:script.bindings}})
    const result = {}
    const local = id => {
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
        getRegistrationCertificateFileDownloadGrantStatuses:async ids=>ids.map(businessFileId=>({businessFileId,canDownload:true}))
      }
      if (id==='@/api/dcc/registrationCertificate/archive') return api
      if (id.endsWith('.svg?url')) return { default:id }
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
  const create=type=>({type,props:{},children:[],scrollIntoView(){this.scrolled=true}})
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
    factsJson:a.snapshots[0].factsJson, ownerCompanyName:'当前公司', projectCode:'项目甲'}
  const tab=vue.ref('basic'), authorized=vue.ref(new Set(a.files.map(row=>String(row.id))))
  const host=create('root')
  let summary
  const listen=event=>(...args)=>events.push([event,...args])
  const app=renderer.createApp(page ? component('index') : {render:()=>vue.h(workspace,{
    detail,activeTab:tab.value,historicalRecord:false,authorized:authorized.value,canDownload:true,busy:'',
    'onUpdate:activeTab':v=>tab.value=v,onDownload:listen('download'),onMerge:listen('merge'),onArchive:listen('archive'),
    onPreview:listen('preview'),onResetPreview:listen('reset'),onLoadError:listen('error')
  },{summary:values=>{summary=values;return vue.h('div')}})})
  tags.add('ContentWrap')
  for(const tag of tags) app.component(tag,{inheritAttrs:false,setup(_,ctx){
    return ()=>vue.h(tag,ctx.attrs,tag==='el-table-column'?[]:[ctx.slots.header?.(),ctx.slots.default?.()])
  }})
  app.mount(host)
  const flush=async()=>{for(let round=0;round<16;round++)await vue.nextTick()}
  await flush()
  function walk(node) { return [node,...node.children.flatMap(walk)] }
  const label=node=>(node.text||'')+node.children.map(label).join('')
  const buttons=name=>walk(host).filter(el=>el.type==='el-button'&&label(el).trim()===name)
  const click=async(name,index=0)=>{
    const button=buttons(name)[index]
    strict.ok(button,'missing action '+name)
    strict.ok(!button.props.disabled)
    button.props.onClick()
    await flush()
  }
  return {app,instances,events,errors,flush,authorized,tab,summary:()=>summary,buttons,click,route,walk,label,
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
    strict.equal(c.summary().certificateFacts.certificateType,'FDA')
    strict.equal(c.tab.value,'basic')
    await c.click('查看全部')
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

test('mounted CE search includes the header, company, products and 1:1 revision rows',async()=>{
  const a=archive('CE',{...ceFacts,ownProduct:true,projectProducts:[{productName:'产品甲',productCode:'TX'}]})
  addFiles(a,[initial])
  const c=await mountWorkspace(a)
  try{
    strict.equal(c.summary().certificateFacts.firstObtainedDate,'2022-08-02')
    for(const [q,group] of [['项目甲','顶部摘要'],['English','顶部摘要'],['当前公司','证件信息'],
      ['CE-1','CE 证书记录'],['2021-01-01','CE 证书记录'],['产品甲','关联产品']]){
      c.state.keyword=q
      await c.flush()
      strict.ok(c.state.locations.includes(group),q)
      c.state.locate(group)
      strict.equal(c.state.groupElements.get(group).scrolled,true)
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
    const cards=()=>c.nodes('el-card').filter(el=>el.props['data-testid']==='registration-certificate-change-history')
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
      strict.ok(c.walk(card).some(el=>el.type==='el-tag' && c.label(el)===status))
      strict.equal(c.walk(card).filter(el=>el.type==='el-table')[0].props.data.length,values.length)
      if (status==='已变更') continue
      strict.equal(row.snapshotId,undefined)
      strict.deepEqual(row.materials,[])
      strict.doesNotMatch(c.label(card),/查看当时详情|本次材料|单独下载|预览/)
      if(status==='已驳回')strict.match(c.label(card),/证载内容有误/)
      c.walk(card).find(el=>el.type==='el-button'&&c.label(el)==='对应审批').props.onClick()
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
    const cards=c.nodes('el-card').filter(el=>el.props['data-testid']==='registration-certificate-renewal-history')
    strict.equal(cards.length,1)
    const card=cards[0], nodes=c.walk(card)
    const rendered=Object.fromEntries(nodes.filter(el=>el.type==='el-descriptions-item').map(el=>[el.props.label,c.label(el)]))
    strict.equal(rendered['批准日期'],'2025-04-01')
    strict.equal(rendered['生效日期'],'2025-05-02')
    strict.equal(rendered['有效期至'],'2030-05-01')
    strict.equal(rendered['产品分类是否变更'],'是')
    strict.equal(rendered['变更后注册证号'],'延续编号')
    strict.equal(rendered['变更后类别'],'III')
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
const auditCards = c => c.nodes('el-card')
  .filter(n=>n.props['data-testid']==='registration-certificate-renewal-history')
  .map(card=>Object.fromEntries(c.walk(card).filter(n=>n.type==='el-descriptions-item').map(n=>[n.props.label,c.label(n)])))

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
    const filing=c.nodes('el-card').find(n=>c.label(n).includes('上传与建档'))
    const lines=c.walk(filing).filter(n=>n.type==='div' && n.children.some(child=>child.type==='dt'))
    strict.deepEqual(lines.map(c.label),['上传人上传人','上传时间（北京时间）2025-06-20 09:00:00','上传审批人主管','首次正式建档时间（北京时间）2025-06-20 13:00:00'])
    const missing=flat(buildFields({versionId:12,snapshotId:120,factsJson:a.snapshots[0].factsJson},a,a.snapshots[0],false))
    for(const key of ['uploader','uploadedAt','approver','formalizedAt']) strict.equal(missing[key],'—')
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
    const expiry=()=>c.summary().primary.find(f=>f.key==='expiryDate')
    strict.equal(expiry().label,'有效期至')
    strict.equal(expiry().text,'2030-04-05')
    strict.equal(c.state.data.status,'暂停')
    c.state.switchSnapshot('10/100')
    await c.flush()
    strict.equal(expiry().label,'原有效期至')
    strict.equal(expiry().text,'2025-01-02')
    strict.equal(c.summary().primary.find(f=>f.key==='effectiveDate').text,'2020-01-03')
    strict.equal(c.state.data.status,'有效')
    strict.equal(c.summary().certificateFacts.certificateStatus,'VALID')
    const fields=c.nodes('dl').map(c.label).join('\n')
    strict.match(fields,/受托企业原厂甲、原厂乙/)
    strict.match(fields,/备注旧备注/)
    strict.doesNotMatch(fields,/新备注/)
  }finally{c.app.unmount()}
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
    const anchors=()=>c.nodes('el-button').map(b=>b.props['data-testid'])
    for(const prefix of ['detail','renewal','change'])for(const suffix of ['preview','download']){
      strict.ok(anchors().includes('registration-certificate-'+prefix+'-attachment-'+suffix))
    }
    const rendered=id=>c.nodes('div').filter(n=>String(n.props['data-business-file-id'])===String(id))
    for (const [id,area] of [[1000,'detail'],[1001,'detail'],[1100,'renewal'],[2200,'change']]){
      strict.ok(rendered(id).length,'missing business file '+id)
      const buttons=row=>c.walk(row).filter(el=>el.type==='el-button')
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

test('eligible employee has no inline request on ungranted rows and the central access link keeps its file id',async()=>{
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
      strict.deepEqual(c.walk(row).filter(n=>n.type==='el-button').map(c.label),['预览'])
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
    await c.click('查看全部')
    strict.equal(page.activeTab,'files')
    strict.equal(page.viewMode,'current')
    strict.equal(c.nodes('access-panel').length,0)
    strict.equal(c.buttons('下载申请').length,1)
    await c.click('下载申请')
    strict.equal(page.viewMode,'access-request')
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.accessRequestType,'DOWNLOAD_FILE')
    strict.deepEqual(c.instances.ActionPanel.downloadFileOptions.map(f=>f.businessFileId),[1000,1001])
    strict.deepEqual(c.nodes('el-tab-pane').map(n=>n.props.name),['basic','files','access','changes','approvals'])
    strict.equal(c.buttons('提交访问申请').length,1)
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
      await c.click('查看全部')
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
    await c.click('查看全部')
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
    strict.equal(c.instances.ActionPanel.selectedDownloadBusinessFileId,1001)
    c.route.query.downloadFileId='1000'
    await c.flush()
    strict.equal(c.instances.ActionPanel.selectedDownloadBusinessFileId,1000)
    c.route.query.mode='access-request'
    c.route.query.downloadFileId=['1001']
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.selectedDownloadBusinessFileId,1001)
    for(const id of ['9999','-1','',null,['1000','1001']]){
      c.route.query.downloadFileId=id
      await c.flush()
      strict.equal(c.nodes('access-panel').length,0)
      strict.equal(c.buttons('提交访问申请').length,0)
      strict.ok(c.nodes('el-alert').some(el=>el.props.title?.includes('链接指定的文件')))
    }
    c.route.query.downloadFileId='1001'
    await c.flush()
    strict.equal(c.instances.ActionPanel.selectedDownloadBusinessFileId,1001)
    strict.equal(c.instances.ActionPanel.accessRequestType,'DOWNLOAD_FILE')
    delete c.route.query.downloadFileId
    await c.flush()
    strict.equal(c.nodes('access-panel').length,1)
    strict.equal(c.instances.ActionPanel.accessRequestType,'VIEW_OLD_CERTIFICATE')
    strict.equal(c.instances.ActionPanel.selectedDownloadBusinessFileId,1000)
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
  const c=await mountWorkspace(a,[],undefined,true)
  try{
    const page=c.instances.index
    strict.equal(page.activeTab,'basic')
    await c.click('查看全部')
    strict.equal(page.activeTab,'files')
    c.panel.scope='history'
    await c.flush()
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[1001])
    await c.click('预览',c.buttons('预览').length-1)
    strict.equal(page.previewDialogVisible,true)
    strict.equal(page.selectedPreviewTitle,'独立历史证明信.pdf')
    strict.deepEqual(page.selectedPreviewSource,{type:'DCC_REGISTRATION_CERTIFICATE',businessFileId:1001})
    await c.click('放大')
    strict.equal(page.expanded,true)
    c.nodes('el-dialog')[0].props.onClose()
    await c.flush()
    strict.equal(page.previewDialogVisible,false)
    strict.equal(page.expanded,false)
    strict.equal(page.selectedPreviewSource,null)
    strict.deepEqual(page.previewItems,[])
    await c.click('预览',c.buttons('预览').length-1)
    c.panel.scope='initial'
    await c.flush()
    strict.equal(page.selectedPreviewSource,null)
    strict.deepEqual(c.panel.groups.flatMap(g=>g.rows.map(f=>f.id)),[1000,1002])
    await c.click('预览',0)
    await c.click('下一份')
    strict.equal(page.selectedPreviewSource.businessFileId,1002)
    await c.click('上一份')
    strict.equal(page.selectedPreviewSource.businessFileId,1000)
    c.route.params.id='502'
    await c.flush()
    strict.equal(page.detail.certificateId,'502')
    strict.equal(page.activeTab,'basic')
    strict.equal(page.previewDialogVisible,false)
    strict.equal(page.selectedPreviewSource,null)
    strict.equal(page.selectedPreviewTitle,'')
    strict.equal(c.instances.MaterialPanel.scope,'current')
    strict.deepEqual(c.errors,[])
  }finally{c.app.unmount()}
})
