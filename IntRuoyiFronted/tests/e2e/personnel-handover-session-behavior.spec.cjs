const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('fs'),path=require('path'),ts=require('typescript'),vue=require('vue'),{parse}=require('vue/compiler-sfc')
const filename=path.resolve(__dirname,'../../src/views/Profile/components/PersonnelHandoverRecords.vue')
const source=parse(fs.readFileSync(filename,'utf8')).descriptor.scriptSetup.content.replace(/^import .*$/gm,'')
function harness(){
 const callbacks={},requests=[],user={getUser:vue.reactive({id:1})}
 const code=ts.transpileModule(source,{compilerOptions:{target:ts.ScriptTarget.ES2022}}).outputText
 const api={get:()=>new Promise((resolve,reject)=>requests.push({resolve,reject}))}
 const values={ref:vue.ref,watch:vue.watch,useUserStore:()=>user,request:api,onMounted:f=>callbacks.mount=f,onActivated:f=>callbacks.activate=f,onDeactivated:f=>callbacks.deactivate=f,onBeforeUnmount:f=>callbacks.unmount=f}
 const state=Function(...Object.keys(values),code+';return {rows,total,loading,error,load};')(...Object.values(values))
 return {state,callbacks,requests,user}
}
test('卸载或缓存失活后，旧回包不能恢复人员记录或错误',async()=>{
 for(const hook of ['unmount','deactivate'])for(const failure of [true,false]){
  const h=harness(),pending=h.state.load();h.callbacks[hook]()
  if(failure)h.requests[0].reject(Error('old'));else h.requests[0].resolve({list:[{documentNo:'private'}],total:1})
  await pending;assert.deepEqual(h.state.rows.value,[]);assert.equal(h.state.error.value,'');assert.equal(h.state.loading.value,false)
 }
})
test('换账号立即清空，旧账号迟到响应不能覆盖新账号记录',async()=>{
 const h=harness(),old=h.state.load();h.user.getUser.id=2;await vue.nextTick()
 assert.deepEqual(h.state.rows.value,[]);assert.equal(h.requests.length,2)
 h.requests[1].resolve({list:[{documentNo:'new'}],total:1});await new Promise(setImmediate)
 h.requests[0].resolve({list:[{documentNo:'private'}],total:99});await old
 assert.equal(h.state.rows.value[0].documentNo,'new');assert.equal(h.state.total.value,1)
})
