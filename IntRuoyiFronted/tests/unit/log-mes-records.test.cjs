const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
const raw = fs.readFileSync(__dirname + '/../../src/views/system/operatelog/sources/mesRecords.ts', 'utf8')
const calls = []
const moduleObject = { exports: {} }
vm.runInNewContext(ts.transpileModule(raw, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, {
  exports: moduleObject.exports,
  require: name => name === 'vue' ? { defineAsyncComponent: f => f } : name.includes('logSourceTypes') ? {
    field: (key,label,required=false) => ({key,label,required}),
    page: url => async params => { calls.push({url,params}); return {list:[],total:0} },
    list: url => async params => { calls.push({url,params}); return {list:[],total:0} }
  } : { default: { get: async () => ({}) } }
})
const sources = moduleObject.exports.mesRecordLogSources

test('independent MES records do not opt into the unified Gxp switch', () => {
  assert.equal(sources.length,14)
  for (const source of sources) assert.notEqual(source.audit,true,source.id)
})
test('leader report revisions preserve required event identity and read endpoint', async () => {
  const source=sources.find(s=>s.id==='production-report-revision')
  assert.equal(source.fields[0].key,'eventId')
  assert.equal(source.fields[0].required,true)
  assert.deepEqual(Array.from(source.permissions),['mes:pro-process-pool-team-leader:query'])
  await source.read({eventId:42,pageNo:1,pageSize:10})
  assert.equal(calls.at(-1).params.eventId,42)
  assert.equal(calls.at(-1).url,'/mes/pro/process-pool/event-revision/production-report-logs')
})
test('report export exposes only accepted server filters', () => {
  assert.deepEqual(Array.from(sources.find(s=>s.id==='report-export').fields,f=>f.key),['reportCode','operationType','resultStatus'])
})
const backendRoot = __dirname + '/../../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/'
const readBackend = file => fs.readFileSync(backendRoot + file,'utf8')
test('event registrations match Controller endpoint permissions', async () => {
  for (const [id,controller,endpoint] of [
    ['release-event','MesProEdhrReleaseController','/event/page'],
    ['recordbook-event','MesProEdhrRecordbookEntryController','/event/page'],
    ['form-event','MesProEdhrFormInstanceController','/event/page'],
    ['traveler-event','MesProEdhrTravelerController','/event/page'],
    ['change-event','MesProEdhrUnifiedChangeController','/event/page'],
    ['flow','MesProEdhrFlowInterventionController','/event/page'],
    ['report-export','MesProEdhrReportQueryController','/export-audit/page']
  ]) {
    const java = readBackend('controller/admin/pro/batchrecord/'+controller+'.java')
    const source = sources.find(s=>s.id===id)
    const method = java.split('@GetMapping("'+endpoint+'")')[1].split('public ')[0]
    assert.ok(method.includes("hasPermission('"+source.permissions[0]+"')"),id)
    await source.read({pageNo:1,pageSize:10})
    const prefix=java.match(/@RequestMapping\("([^"]+)"\)/)[1]
    assert.equal(calls.at(-1).url,prefix+endpoint,id)
  }
})
test('recordbook filters are carried from VO through Service to Mapper', () => {
  const source=sources.find(s=>s.id==='recordbook-event')
  const vo=readBackend('controller/admin/pro/batchrecord/vo/MesProEdhrRecordbookEventPageReqVO.java')
  const mapper=readBackend('dal/mysql/pro/batchrecord/MesProEdhrRecordbookEventMapper.java')
  const service=readBackend('service/pro/batchrecord/MesProEdhrRecordbookServiceImpl.java')
  assert.ok(service.includes('eventMapper.selectPage(reqVO)'))
  for(const field of source.fields) {
    assert.ok(vo.includes(field.key+';'))
    assert.ok(mapper.includes('reqVO.get'+field.key[0].toUpperCase()+field.key.slice(1)+'()'))
  }
})
