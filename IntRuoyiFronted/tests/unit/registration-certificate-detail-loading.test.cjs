const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const factsModule = {}; new Function('exports', transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/facts.ts', 'utf8')))(factsModule)
const stateModule = {}; new Function('exports', transpile(fs.readFileSync('src/views/dcc/registration-certificate/shared/state.ts', 'utf8')))(stateModule)
const load = (path, deps = {}) => {
  const result = {}
  new Function('exports', 'require', transpile(fs.readFileSync('src/' + path + '.ts', 'utf8')))(result, id => {
    assert.ok(Object.hasOwn(deps, id), 'unexpected material dependency ' + id)
    return deps[id]
  })
  return result
}
const dateTime = load('views/dcc/registration-certificate/shared/dateTimeDisplay', {
  '@/utils/businessTime': load('utils/businessTime')
})
const materials=load('views/dcc/registration-certificate/detail/materials',{
  '../shared/facts':factsModule,'../shared/dateTimeDisplay':dateTime,'../shared/state':stateModule
})
const drain = async () => { for (let i = 0; i < 40; i++) await Promise.resolve(); await vue.nextTick() }
function mount(api, initialId, access={roles:['dcc_registration_certificate_approver'],allowed:true}) {
  const route = vue.reactive({ params: { id: initialId }, query: {} })
  const descriptor = parse(fs.readFileSync('src/views/dcc/registration-certificate/detail/index.vue', 'utf8')).descriptor
  const script = compileScript(descriptor, { id: 'registration-detail-test' })
  assert.deepEqual(compileTemplate({ id: 'registration-detail-test', source: descriptor.template.content, compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  const routeUtils = {}
  new Function('exports', transpile(fs.readFileSync('src/utils/routeQueryId.ts', 'utf8')))(routeUtils)
  const exports = {}
  new Function('exports', 'require', 'useMessage', 'window', transpile(script.content))(exports, id => {
    if (id === '@/api/common/filePreview') return {buildDccRegistrationCertificatePreviewSource:id=>({businessFileId:id})}
    if (id === '@/api/dcc/registrationCertificate/archive' || id === '@/utils/filt') return api
    if (id === './materials') return materials
    if (id === 'vue') return vue
    if (id === '@/store/modules/user') return {useUserStore:()=>({getRoles:access.roles})}
    if (id === '@/utils/permission') return {checkPermi:()=>access.allowed}
    if (id.endsWith('/state')) return {...stateModule,resolveRegistrationCertificateUserMessage:(error,fallback)=>error?.message || fallback}
    if (id === 'vue-router') return { useRoute: () => route }
    if (id === '@/utils/routeQueryId') return routeUtils
    if (id === '@/api/dcc/registrationCertificate') return { getRegistrationCertificateHistory: async () => [], getRegistrationCertificateFileDownloadGrantStatuses: async () => [], ...api }
    if (id.endsWith('.vue')) return { default: {} }
    if (id.endsWith('/facts')) return factsModule
    return {}
  }, () => ({ error() {}, success() {} }), { innerWidth: 1280, addEventListener() {}, removeEventListener() {} })
  exports.default.render = () => vue.h('section')
  const renderer = vue.createRenderer({ createElement: () => ({ children: [] }), createComment: () => ({}), createText: () => ({}), insert(c, p) { p.children.push(c) }, remove() {}, setText() {}, setElementText() {}, patchProp() {}, parentNode: () => null, nextSibling: () => null })
  const app = renderer.createApp(exports.default), host = app.mount({ children: [] })
  return { route, state: host.$.setupState, instance: host.$, app }
}
test('detail loads when navigation supplies the certificate after mount and when cached page is activated', async () => {
  const calls = [], c = mount({ getRegistrationCertificateDetail: async (id, version) => { calls.push([id, version]); return { factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId: id, versionId: version || '24' } } })
  try {
    await drain(); assert.equal(calls.length, 0)
    c.route.params.id = '23'; await drain()
    assert.deepEqual(calls, [['23', '']]); assert.equal(c.state.detail.certificateId, '23')
    c.state.detail = undefined
    for (const activate of c.instance.a || []) activate()
    await drain(); assert.equal(c.state.detail.certificateId, '23'); assert.equal(calls.length, 2)
    c.route.query.versionId = '22'; await drain(); assert.deepEqual(calls.at(-1), ['23', '22'])
  } finally { c.app.unmount() }
})
test('CE detail renders the initial issue separately from approval and leaves missing history empty', async () => {
  const { buildFields } = load('views/dcc/registration-certificate/detail/fields', {
    '../shared/facts': factsModule, '../shared/dateTimeDisplay': dateTime, '../shared/state': stateModule, './materials': materials
  })
  const facts = { certificateType: 'CE', approvalDate: '2025-06-07', firstObtainedDate: '2021-02-03',
    ceCertificates: [{ revision: '02', issueDate: '2025-06-08' }] }
  const c = mount({ getRegistrationCertificateDetail: async id => ({
    certificateId: id, versionId: '22', factsJson: JSON.stringify(facts)
  }) }, '13')
  try {
    await drain()
    const summary = () => {
      const snapshot = { id: '1', factsJson: c.state.detail.factsJson }
      const archive = { version: { id: '22', status: 'CURRENT' }, snapshotId: snapshot.id }
      return buildFields({ ...c.state.detail, snapshotId: snapshot.id }, archive, snapshot, false).summaryRows.flat()
    }
    assert.deepEqual(summary().find(item => item.key === 'firstObtainedDate'), {
      key: 'firstObtainedDate', label: '首次获证日期', text: '2021-02-03', link: undefined
    })
    assert.equal(c.state.certificateFacts.firstObtainedDate, '2021-02-03')
    assert.doesNotMatch(JSON.stringify(summary()), /2025-06-07|2025-06-08/)
    assert.equal(c.state.certificateFacts.approvalDate, '2025-06-07')
    for (const firstObtainedDate of [null, undefined, '']) {
      c.state.detail.factsJson = JSON.stringify({ ...facts, firstObtainedDate })
      await drain()
      assert.doesNotMatch(JSON.stringify(summary()), /首次获证日期|首次批准日期|2025-06-07|2025-06-08/)
      assert.equal(c.state.certificateFacts.approvalDate, '2025-06-07')
    }
  } finally { c.app.unmount() }
})
test('switching certificate clears content and ignores a late response from the preceding certificate', async () => {
  const pending = [], c = mount({ getRegistrationCertificateDetail: id => new Promise(resolve => pending.push({ id, resolve })) }, '19')
  try {
    await drain(); c.route.params.id = '23'; await drain()
    assert.equal(c.state.detail, undefined); assert.equal(c.state.loading, true)
    pending[1].resolve({ factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId: '23', versionId: '24' }); await drain()
    pending[0].resolve({ factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId: '19', versionId: '20' }); await drain()
    assert.equal(c.state.detail.certificateId, '23'); assert.equal(c.state.loading, false)
  } finally { c.app.unmount() }
})
test('query denial displays its actual error and clears the preceding certificate', async () => {
  const c = mount({ getRegistrationCertificateDetail: async id => { if (id === '23') throw Error('无权查看注册证'); return { factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId: id, versionId: '20' } } }, '19')
  try {
    await drain(); assert.equal(c.state.detail.certificateId, '19')
    c.route.params.id = '23'; await drain()
    assert.equal(c.state.detail, undefined); assert.equal(c.state.loadError, '无权查看注册证'); assert.equal(c.state.loading, false)
  } finally { c.app.unmount() }
})
test('returning from approval context on the same detail route loads the formal certificate', async () => {
  const calls = [], c = mount({ getRegistrationCertificateDetail: async id => { calls.push(id); return { factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId: id, versionId: '24' } } }, '23')
  try {
    await drain(); c.route.query.requestId = '41'; c.route.query.processInstanceId = 'approval-process'; await drain()
    assert.equal(c.state.detail, undefined)
    delete c.route.query.requestId; delete c.route.query.processInstanceId; await drain()
    assert.deepEqual(calls, ['23', '23']); assert.equal(c.state.detail.certificateId, '23')
  } finally { c.app.unmount() }
})
test('empty detail response is an explicit query error rather than a silent empty page', async () => {
  const c = mount({ getRegistrationCertificateDetail: async () => null }, '23')
  try {
    await drain(); assert.equal(c.state.detail, undefined); assert.match(c.state.loadError, /未返回数据/)
  } finally { c.app.unmount() }
})

test('all evidence files share the manager authorization status', async () => {
  const requests = []
  const c = mount({getRegistrationCertificateDetail: async id => ({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20'}), getRegistrationCertificateFileDownloadGrantStatuses: async ids => {requests.push(ids);return [{businessFileId:11,canDownload:false,pendingRequestId:603},{businessFileId:12,canDownload:true}]}}, '19')
  try {await drain();await c.state.handleEvidenceFilesLoaded([11,12]);await drain();
    assert.deepEqual(requests.at(-1),[11,12]);assert.equal(c.state.downloadAuthorizedFileIds.has('11'),false);assert.equal(c.state.downloadAuthorizedFileIds.has('12'),true)
  } finally {c.app.unmount()}
})

test('ordinary employee reads per-file authorization and exposes only approved files', async () => {
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20'}),getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:12,canDownload:true},{businessFileId:13,canDownload:false}]},'19',{roles:['dcc_registration_certificate_visitor'],allowed:true})
 try {await drain();await c.state.handleEvidenceFilesLoaded([12,13]);await drain();assert.equal(c.state.canDirectDownload(12),true);assert.equal(c.state.canDirectDownload(13),false);assert.equal(c.state.canRequestFileDownload,true)} finally {c.app.unmount()}
})

test('manager role without permission cannot download',async()=>{
 let downloads=0
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20'}),downloadRegistrationCertificateFile:async()=>downloads++},'19',{roles:['dcc_registration_certificate_approver'],allowed:false})
 try{await drain();await c.state.downloadAttachment(12);assert.equal(downloads,0);assert.equal(c.state.canDirectDownload(12),false)}finally{c.app.unmount()}
})

test('revoked file authorization removes the download action after refresh', async () => {
 let allowed=true
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20'}),getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:12,canDownload:allowed}]},'19',{roles:['dcc_registration_certificate_visitor'],allowed:true})
 try {await drain();await c.state.handleEvidenceFilesLoaded([12]);await drain();assert.equal(c.state.canDirectDownload(12),true);allowed=false;await c.state.handleEvidenceFilesLoaded([12]);await drain();assert.equal(c.state.canDirectDownload(12),false);assert.equal(c.state.canRequestFileDownload,true)} finally {c.app.unmount()}
})

test('detail tabs default to basic, keep the selected tab after refresh, and open download links in files', async () => {
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20',uploadOperatorName:'上传人'}),getRegistrationCertificateHistory:async()=>[{eventType:'RENEWAL_UPLOADED',targetVersionId:21}]},'19')
 try {
  await drain();assert.equal(c.state.activeTab,'basic')
  c.state.activeTab='renewals';await c.state.loadDetail();await drain();assert.equal(c.state.activeTab,'renewals')
  c.route.params.id='23';await drain();assert.equal(c.state.activeTab,'basic')
  c.route.query.downloadFileId='12';await drain();assert.equal(c.state.activeTab,'files')
  delete c.route.query.downloadFileId;c.route.query.mode='access-request';await drain();assert.equal(c.state.activeTab,'files')
 } finally {c.app.unmount()}
})

test('attachment tab deduplicates formal files and clears them when changing certificates', async () => {
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:true}),certificateId:id,versionId:'20',registrationFileId:10})},'19')
 try {
  await drain()
  c.state.evidenceAttachments=[{id:10,originalName:'主证.pdf',fileKind:'REGISTRATION_CERTIFICATE',materialLabel:'注册证'},
   {id:11,originalName:'附件.pdf',fileKind:'CERTIFICATE_ATTACHMENT',materialLabel:'附件'}]
  c.state.history=[{businessFileId:11,originalFileName:'附件.pdf',fileKind:'REGISTRATION_CERTIFICATE',fileStatus:'BOUND'},
   {businessFileId:12,originalFileName:'批件.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND',changeStatus:'APPLIED'},
   {businessFileId:13,originalFileName:'未批准.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND',changeStatus:'PENDING_APPROVAL'},
   {businessFileId:14,originalFileName:'作废.pdf',fileKind:'REGISTRATION_CERTIFICATE',fileStatus:'VOIDED'}]
  assert.deepEqual(c.state.otherAttachments.map(file=>file.id),[11,12]);assert.equal(c.state.attachmentCount,3)
  assert.equal(c.state.downloadableFiles.filter(file=>String(file.businessFileId)==='11').length,1)
  c.state.evidenceError='读取失败';c.state.approvalCount=3
  c.route.params.id='23';await drain()
  assert.deepEqual(c.state.evidenceAttachments,[]);assert.equal(c.state.evidenceError,'');assert.equal(c.state.approvalCount,0)
 } finally {c.app.unmount()}
})

test('empty main tabs disappear after loading while real records and errors stay visible', async () => {
 const c=mount({getRegistrationCertificateDetail:async id=>({certificateId:id,versionId:'20',status:'OLD',entrustedEnterprisesJson:'[]',factsJson:JSON.stringify({certificateType:'DOMESTIC',ownProduct:false,remark:' ',changeDescription:'',otherContentDescription:null})})},'19')
 try {
  await drain()
  assert.ok(c.state.visibleMainTabs.includes('approvals'),'loader must mount before its result is known')
  c.state.handleEvidenceHistoryLoaded(0);c.state.confirmationState={loading:false,count:0,error:''};await drain()
  assert.deepEqual(c.state.visibleMainTabs,['basic'])
  c.state.detail.selfProduction=false;c.state.detail.remark='实际备注';await drain()
  c.state.confirmationState={loading:false,count:1,error:''};await drain();assert.ok(c.state.visibleMainTabs.includes('changes'))
  c.state.activeTab='changes';c.state.confirmationState={loading:false,count:0,error:''};await drain();assert.equal(c.state.activeTab,'basic')
  c.state.handleEvidenceError('没有读取权限');c.state.confirmationState={loading:false,count:0,error:'通知加载失败'};await drain()
  assert.ok(c.state.visibleMainTabs.includes('approvals'));assert.ok(c.state.visibleMainTabs.includes('files'));assert.ok(c.state.visibleMainTabs.includes('changes'))
  assert.equal(factsModule.hasFactValue(false),true);assert.equal(factsModule.hasFactValue(0),true)
  assert.equal(factsModule.hasFactValue([' ',null,{}]),false)
 } finally {c.app.unmount()}
})


test('material filtering preserves records, distinguishes selected-version evidence and deduplicates previews',async()=>{
 const c=mount({getRegistrationCertificateDetail:async id=>({factsJson:JSON.stringify({certificateType:'CE',ownProduct:true}),certificateId:id,versionId:'20',registrationFileId:10,registrationFileName:'CE主证.pdf'})},'19')
 try {
  await drain()
  c.state.evidenceAttachments=[{id:10,originalName:'CE主证.pdf',fileKind:'REGISTRATION_CERTIFICATE',materialLabel:'CE证书'},{id:11,originalName:'技术规格.pdf',fileKind:'CERTIFICATE_ATTACHMENT',materialLabel:'附件'}]
  c.state.history=[{businessFileId:'11',originalFileName:'重复规格.pdf',fileKind:'CERTIFICATE_ATTACHMENT',fileStatus:'BOUND'},{businessFileId:12,originalFileName:'历史批件.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND',changeStatus:'APPLIED'}]
  const ids=c.state.otherAttachments.map(file=>String(file.id))
  assert.deepEqual(ids,['11','12'])
  // The material view now owns selection, grouping, deduplication and filters.
  const {materialView,filterGroups,same}=materials
  const archive = (id, status, files) => ({
    version:{id,status,versionType:'INITIAL_CERTIFICATE'}, files, applications:[], changes:[], modifications:[],
    snapshotId:1, snapshots:[{id:1,versionId:id,revisionNo:1,factsJson:c.state.detail.factsJson}],
    fdaSelections:[], domesticDecisions:[]
  })
  const current=archive('20','CURRENT',c.state.evidenceAttachments.map(file=>({...file,ownerType:'VERSION',ownerId:'20',fileStatus:'BOUND'})))
  const old=archive('18','OLD',[{id:12,ownerType:'CHANGE',ownerId:90,originalName:'历史批件.pdf',fileKind:'CHANGE_APPROVAL',fileStatus:'BOUND'}])
  old.changes.push({id:90,status:'APPLIED',sourceSnapshotId:1,resultingSnapshotId:1,approvalDate:'2021-12-01'})
  const view=materialView([current,old],current,current.snapshots[0],false)
  const selected=view.all.filter(file=>same(file.source.archive.version.id,current.version.id))
  assert.equal(selected.some(file=>same(file.id,'10')),true)
  assert.equal(selected.some(file=>same(file.id,'11')),true)
  assert.equal(selected.some(file=>same(file.id,12)),false)
  assert.ok(view.all.some(file=>file.section==='附件'))
  const history=(keyword='',category='')=>filterGroups(view,'history','',keyword,category).flatMap(g=>g.rows)
  assert.deepEqual(history('技术').map(file=>file.id),[11])
  assert.deepEqual(history('技术','变更批件'),[])
  const approvalLabel=history().find(file=>file.id===12).label
  assert.deepEqual(history('',approvalLabel).map(file=>file.id),[12])
  assert.deepEqual(history('技术',approvalLabel),[])
  assert.deepEqual(c.state.otherAttachments.map(f=>String(f.id)),ids)
  assert.equal(history().length,2)
  assert.equal(view.current.filter(f=>String(f.id)==='10').length,1)
  assert.equal(view.current.some(f=>String(f.id)==='12'),false)
  c.state.openMaterial(view.all.find(file=>file.id===10),view.all)
  assert.equal(c.state.previewItems.filter(f=>String(f.id)==='11').length,1)
  assert.equal(c.state.previewId,'10');assert.ok(c.state.selectedPreviewSource)
  c.state.switchPreview(1);assert.equal(c.state.previewId,'11');assert.equal(c.state.selectedPreviewTitle,'技术规格.pdf')
  c.state.switchPreview(0);assert.equal(c.state.previewId,'10')
  c.state.expanded=true;c.state.closePreview();assert.equal(c.state.selectedPreviewSource,null);assert.equal(c.state.previewId,'');assert.equal(c.state.expanded,false)
  c.state.openAttachmentPreview(99,'独立历史材料.pdf');assert.equal(c.state.previewItems[0].meta,'所选历史材料')
  assert.equal(c.state.previewId,'99');assert.equal(c.state.selectedPreviewTitle,'独立历史材料.pdf')
  assert.equal(c.state.previewItems.length,1)
  c.route.params.id='23';await drain();assert.equal(c.state.previewItems.length,0);assert.equal(c.state.selectedPreviewSource,null);assert.equal(c.state.previewId,'')
 }finally{c.app.unmount()}
})

test('select all targets authorized ids only, leaving requests separate across material tabs', async () => {
  const calls = [], saves = []
  const c = mount({
    downloadRegistrationZip: async (...args) => { calls.push(args); return {blob:'bytes',fileName:'材料.zip'} },
    downloadByData: (...args) => saves.push(args),
    getRegistrationCertificateDetail: async id => ({certificateId:id, versionId:20, factsJson:'{"certificateType":"CE"}'}),
    getRegistrationCertificateFileDownloadGrantStatuses: async () =>
      [11,12,13,14].map(id=>({businessFileId:id,canDownload:id<=12}))
  }, '19', {roles:['dcc_registration_certificate_visitor'],allowed:true})
  try {
    await drain()
    await c.state.handleEvidenceFilesLoaded([11,12,13,14])
    c.state.selectable = new Map([['13',''],['14','审批中']])
    c.state.checkedIds.add('13')
    c.state.toggleAllAuthorized(true)
    assert.deepEqual(c.state.selectedDownloads, ['11','12'])
    assert.deepEqual(c.state.selectedRequests, ['13'])
    await c.state.downloadSelection(ids => ids.map(id => id === '11'
      ? {id,versionId:20} : {id,versionId:18,source:{sourceSnapshotId:35}}))
    assert.deepEqual(calls, [['19',[
      {businessFileId:'11',versionId:20,sourceSnapshotId:undefined},
      {businessFileId:'12',versionId:18,sourceSnapshotId:35}
    ]]])
    assert.deepEqual(saves, [['bytes','材料.zip','application/zip']])
    c.state.toggleAllAuthorized(false)
    assert.deepEqual([...c.state.checkedIds], ['13'])
  } finally {c.app.unmount()}
})

test('旧页单独下载被撤权时立即清除该文件勾选，保留其他文件的授权', async () => {
 let allowed=true
 const c=mount({
  getRegistrationCertificateDetail:async id=>({certificateId:id,versionId:20,factsJson:'{"certificateType":"CE"}'}),
  getRegistrationCertificateFileDownloadGrantStatuses:async()=>[{businessFileId:12,canDownload:allowed},{businessFileId:13,canDownload:true}],
  downloadRegistrationCertificateFile:async()=>{allowed=false;throw new Error('注册证访问授权已撤销')}
 },'19',{roles:['dcc_registration_certificate_visitor'],allowed:true})
 try {
  await drain();await c.state.handleEvidenceFilesLoaded([12,13]);c.state.toggleAllAuthorized(true)
  await c.state.downloadAttachment(12)
  assert.equal(allowed,false);assert.equal(c.state.canDirectDownload(12),false)
  assert.deepEqual([...c.state.checkedIds],['13']);assert.equal(c.state.canDirectDownload(13),true)
  assert.match(c.state.attachmentActionError,/撤销/)
 } finally {c.app.unmount()}
})
