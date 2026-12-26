const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const vm=require('node:vm')
const ts=require('typescript')
const {parse}=require('vue/compiler-sfc')
const compile=source=>ts.transpileModule(source,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.CommonJS}}).outputText
const model={exports:{},require:()=>({})}
vm.runInNewContext(compile(fs.readFileSync(__dirname+'/listModel.ts','utf8')),model)
function load(filters){
 const query={value:{combinedFilters:filters,pageNo:8,pageSize:20,keyword:' product ',directoryId:42,sortField:'productName',sortOrder:'desc'}}
 const computed=fn=>({get value(){return fn()}})
 let calls=0
 const context={...model.exports,query,props:{applied:{directoryId:42},tree:undefined},computed,ref:value=>({value}),emit:()=>calls++}
 const script=parse(fs.readFileSync(__dirname+'/ListFilters.vue','utf8')).descriptor.scriptSetup.content
 const ast=ts.createSourceFile('ListFilters.ts',script,ts.ScriptTarget.Latest,true)
 const names=['filters','types','scope','visibleDates','sortKeys','quickType','selectQuickType','changeTypes','clearInapplicable','syncDirection','apply','clear','expanded']
 const statements=ast.statements.filter(ts.isVariableStatement).filter(s=>s.declarationList.declarations.some(d=>names.includes(d.name.getText(ast))))
 vm.runInNewContext(compile(statements.map(s=>s.getText(ast)).join('\n')+';globalThis.actions={selectQuickType,clear,quickType};'),context)
 return {query,actions:context.actions,calls:()=>calls}
}
test('quick FDA query resets page and removes domestic fields while keeping company keyword and directory',()=>{
 const s=load({certificateType:['DOMESTIC'],classification:['DOMESTIC|第二类'],certificateNo:['原证'],ownerCompanyId:['7'],firstObtainedDateStart:['2020-01-01'],expiryDateEnd:['2030-01-01']})
 s.actions.selectQuickType('FDA')
 assert.equal(s.query.value.pageNo,1)
 assert.equal(s.calls(),1)
 assert.equal(s.query.value.directoryId,42)
 assert.equal(s.query.value.keyword,'product')
 assert.equal(s.query.value.sortField,'productName')
 assert.deepEqual(JSON.parse(JSON.stringify(s.query.value.combinedFilters)),{certificateType:['FDA'],ownerCompanyId:['7']})
 assert.equal(s.actions.quickType.value,'FDA')
})
test('manual combination has no single shortcut highlight and reset restores all',()=>{
 const s=load({certificateType:['DOMESTIC','CE'],ownerCompanyId:['7']})
 assert.equal(s.actions.quickType.value,'')
 s.actions.clear()
 assert.equal(s.actions.quickType.value,'ALL')
 assert.equal(s.query.value.pageNo,1)
 assert.equal(s.query.value.directoryId,42)
 assert.equal(s.calls(),1)
})
test('all shortcut preserves compatible company dates and clears mutually exclusive classification',()=>{
 const s=load({certificateType:['CE'],classification:['CE|Class IIa'],ownerCompanyId:['7'],expiryDateEnd:['2030-01-01']})
 s.actions.selectQuickType('ALL')
 assert.equal(s.actions.quickType.value,'ALL')
 assert.equal(s.query.value.combinedFilters.classification,undefined)
 assert.deepEqual(JSON.parse(JSON.stringify(s.query.value.combinedFilters.ownerCompanyId)),['7'])
 assert.deepEqual(JSON.parse(JSON.stringify(s.query.value.combinedFilters.expiryDateEnd)),['2030-01-01'])
})
