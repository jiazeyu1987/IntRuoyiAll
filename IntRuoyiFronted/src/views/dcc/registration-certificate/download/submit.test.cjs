const {test} = require('node:test')
const assert = require('node:assert/strict')
const ts = require('typescript')
const fs = require('node:fs')
const code = ts.transpileModule(fs.readFileSync(__dirname+'/submit.ts','utf8'), {
  compilerOptions: {module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022}
}).outputText
function submitter(post, find) {
  const exports = {}
  let counter = 0
  const imports = {
    '@/api/dcc/registrationCertificate': { submitRegistrationCertificateAccessRequest:post, findRegistrationDownloadSubmission:find },
    '@/utils': {generateUUID:()=>String(++counter)},
    '../shared/state': {formatRegistrationCertificateWorkflowStatus:status=>status==='BPM_BOUND'?'审批中':status}
  }
  new Function('exports','require',code)(exports,id=>imports[id])
  return exports.createDownloadSubmitter(501)
}
const revisions = new Map(['1','2','3','4','9007199254740993'].map(id=>[id,'v'+id]))
const selection = {businessFileIds:[1,'1',2,3,4,'9007199254740993'],purpose:'  核对资料  '}
test('一次 POST 去重、保留长编号、统一用途和逐份版本，重复点击不再送审',async()=>{
  const calls=[]
  const send=submitter(async data=>{calls.push(data);return 901},async()=>({requestId:901,status:'BPM_BOUND'}))
  const first=send(selection,revisions)
  await assert.rejects(send(selection,revisions),/重复/)
  assert.deepEqual(await first,{requestId:901,status:'审批中'})
  assert.equal(calls.length,1)
  assert.deepEqual(calls[0].businessFileIds,['1',2,3,4,'9007199254740993'])
  assert.equal(calls[0].purpose,'核对资料')
  assert.deepEqual(calls[0].fileRevisions,Object.fromEntries(revisions))
})
test('超时后按原键核对建单，未查到的同一请求再次确认仍使用同一个键',async()=>{
  const events=[]
  let submitted=false
  const send=submitter(async (_,key)=>{events.push('post'+key);throw Error('超时')},async key=>{
    events.push('get'+key)
    return submitted ? {requestId:777,status:'BPM_BOUND'} : {}
  })
  await assert.rejects(send(selection,revisions),/超时/)
  await assert.rejects(send(selection,revisions),/超时/)
  submitted=true
  assert.equal((await send(selection,revisions)).requestId,777)
  assert.deepEqual(events,['post1','get1','get1','post1','get1','get1'])
})
test('仅一份缺版本也整单阻止，空用途和空选择不提交',async()=>{
  let count=0
  const send=submitter(async()=>{count++},async()=>({}))
  await assert.rejects(send(selection,new Map([['1','v']])),/不可申请/)
  await assert.rejects(send({...selection,purpose:'  '},revisions),/用途/)
  await assert.rejects(send({...selection,businessFileIds:[]},revisions),/选择/)
  assert.equal(count,0)
})
test('超时已落单直接返回真实编号，核单服务异常不会盲目发第二次',async()=>{
  let posts=0, online=false
  const send=submitter(async()=>{posts++;throw Object.assign(Error('timeout'),{code:'ETIMEDOUT'})},async()=>{
    if (!online) throw Error('network')
    return {requestId:'800',status:'BPM_BOUND'}
  })
  await assert.rejects(send(selection,revisions),/无法核实/)
  await assert.rejects(send(selection,revisions),/无法核实/)
  online=true
  assert.equal((await send(selection,revisions)).requestId,'800')
  assert.equal(posts,1)
})
