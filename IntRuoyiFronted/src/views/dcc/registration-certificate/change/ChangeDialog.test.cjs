const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const vm=require('node:vm')
const ts=require('typescript')
const {parse}=require('vue/compiler-sfc')
const source=fs.readFileSync(__dirname+'/ChangeDialog.vue','utf8')

const script=parse(source).descriptor.scriptSetup.content
const ast=ts.createSourceFile('ChangeDialog.ts',script,ts.ScriptTarget.Latest,true)
const loadSearch=context=>{
 const declarations=ast.statements.filter(ts.isVariableStatement).filter(s=>
  s.declarationList.declarations.some(d=>['generation','enterpriseSearchVersion','searchEnterprises'].includes(d.name.getText(ast))))
 assert.equal(declarations.length,3)
 const code=declarations.map(node=>node.getText(ast)).join('\n')
 vm.runInNewContext(ts.transpileModule(code+';globalThis.search=searchEnterprises;globalThis.switchDialog=()=>++generation',{
  compilerOptions:{target:ts.ScriptTarget.ES2022}
 }).outputText,context)
}

test('remote search retains already selected enterprise options',async()=>{
 const context={enterprises:{value:[{id:12,name:'Selected enterprise'},{id:20,name:'Old result'}]},enterpriseIds:{value:['12']},facts:{value:{certificateType:'DOMESTIC'}},getUploadEntrustedEnterprises:async()=>[{id:30,name:'New result'}]}
 loadSearch(context)
 await context.search('new')
 assert.deepEqual(JSON.parse(JSON.stringify(context.enterprises.value)),[{id:12,name:'Selected enterprise'},{id:'New result',name:'New result'}])
})

test('a lookup that finishes after the dialog switches must not update enterprise options',async()=>{
 let finish
 const current=[{id:21,name:'新申请受托企业'}]
 const context={enterprises:{value:[]},enterpriseIds:{value:['21']},facts:{value:{certificateType:'CE'}},
  getUploadEntrustedEnterprises:()=>new Promise(resolve=>{finish=resolve})}
 loadSearch(context)
 const pending=context.search('旧申请')
 context.switchDialog()
 context.enterprises.value=current
 finish([{id:31,name:'旧企业'}])
 await pending
 assert.strictEqual(context.enterprises.value,current)
 assert.deepEqual(context.enterprises.value,[{id:21,name:'新申请受托企业'}])
})


test('enterprise search sends the current certificate type and latest keyword wins',async()=>{
 const requests=[],pending=[]
 const context={enterprises:{value:[]},enterpriseIds:{value:[]},facts:{value:{certificateType:'FDA'}},
  getUploadEntrustedEnterprises:params=>{requests.push(params);return new Promise(resolve=>pending.push(resolve))}}
 loadSearch(context)
 const old=context.search('old'),latest=context.search('new')
 pending[1]([{id:2,name:'新名单'}]);await latest
 pending[0]([{id:1,name:'旧名单'}]);await old
 assert.deepEqual(JSON.parse(JSON.stringify(requests)),[{keyword:'old',certificateType:'FDA'},{keyword:'new',certificateType:'FDA'}])
 assert.deepEqual(JSON.parse(JSON.stringify(context.enterprises.value)),[{id:'新名单',name:'新名单'}])
})
