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
  assert.equal(sources.length,13)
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
