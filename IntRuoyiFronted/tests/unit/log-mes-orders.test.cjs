const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
let response, call
const request = { default: { get: async args => { call = args; return response } } }
function load(file, dependencies) {
 const exports = {}
 vm.runInNewContext(ts.transpileModule(fs.readFileSync(__dirname+'/../../src/views/system/operatelog/'+file,'utf8'),{compilerOptions:{module:ts.ModuleKind.CommonJS}}).outputText,{exports,require:n=>dependencies[n]})
 return exports
}
const helpers=load('logSourceTypes.ts',{'@/config/axios':request})
const sources=load('sources/mesOrders.ts',{'@/config/axios':request,'../logSourceTypes':helpers}).mesOrderLogSources

test('allocation audit preserves identity and pages the real returned array',async()=>{
 const source=sources.find(s=>s.id==='submission-allocation-audit')
 assert.deepEqual(Array.from(source.fields,f=>[f.key,f.required]),[['eventId',true],['leaderType',true]])
 response=[{id:11},{id:12},{id:13}]
 const params={eventId:123,leaderType:'PQC',pageNo:2,pageSize:2}
 const result=await source.read(params)
 assert.equal(call.url,'/mes/pro/process-pool/team-leader/submission/allocation/audit')
 assert.equal(call.params,params)
 assert.equal(result.total,3)
 assert.deepEqual(result.list,[{id:13}])
 response={list:[]}
 await assert.rejects(source.read(params),/日志列表响应无效/)
})
test('Gxp details keep object identity and selected event',async()=>{
 for(const [id,key] of [['team-gxp','activeOrderId'],['pqc-gxp','applicationId'],['batch-gxp','batchExecutionId'],['batch-order-gxp','activeOrderId']]){
 const source=sources.find(s=>s.id===id)
 assert.equal(source.audit,true)
 await source.detail({id:55},{[key]:88})
 assert.equal(call.params[key],88)
 assert.equal(call.params.eventId,55)
 }
 assert.ok(sources.find(s=>s.id==='team-gxp').permissions.includes('mes:pro-in-process-order:query'))
})
test('allocation and employee audit permissions match Controller',()=>{
 const controller=fs.readFileSync(__dirname+'/../../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/processpool/team/MesProcessPoolTeamLeaderController.java','utf8')
 for(const [id,path] of [['submission-allocation-audit','/submission/allocation/audit'],['employee-profile-audit','/employee-profile/audit/list']]){
  const source=sources.find(s=>s.id===id)
  const method=controller.split('@GetMapping("'+path+'")')[1].split('public ')[0]
  assert.ok(method.includes("hasPermission('"+source.permissions[0]+"')"),id)
 }
})
