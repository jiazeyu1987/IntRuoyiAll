const {test}=require('node:test'),assert=require('node:assert/strict')
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm'),ts=require('typescript'),{parse}=require('vue/compiler-sfc')
const root=path.resolve(__dirname,'../..'),file='9223372036854775701'
const compile=source=>ts.transpileModule(source,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
function moduleAt(relative){const c={exports:{},URLSearchParams,TextEncoder,TextDecoder,Uint8Array,atob,btoa,Error,BigInt,require:id=>{assert.equal(id,'@/utils/errorMessage');return require('../helpers/load-chinese-errors.cjs')()}};vm.runInNewContext(compile(fs.readFileSync(path.join(root,relative),'utf8')),c);return c.exports}
const presentation=moduleAt('src/views/dcc/controlled-file/view/presentation.ts'),body=moduleAt('src/api/dcc/controlledFile/bodyReadContext.ts')
function fixture(){
 const script=parse(fs.readFileSync(path.join(root,'src/views/dcc/controlled-file/browser/ProjectBrowserPanel.vue'),'utf8')).descriptor.scriptSetup.content
 const ast=ts.createSourceFile('actual.ts',script,ts.ScriptTarget.Latest,true)
 const defs=['previewReference','preview'].map(name=>{const statement=ast.statements.find(n=>ts.isVariableStatement(n)&&n.declarationList.declarations.some(d=>d.name.getText(ast)===name));assert.ok(statement);return statement.getText(ast)})
 const opened=[],row={reference:{selectedControlledFileId:file},selectedVersion:{controlledFileId:file,versionNo:'A/1',status:'OBSOLETE',canPreview:true}}
 const c={exports:{},...presentation,...body,Error,String,route:{fullPath:'/dcc/controlled-file/browser?scope=directory'},state:{readReferenceForAction:async()=>row},
   router:{push:async url=>{opened.push({url})}},window:{open:()=>assert.fail('preview must use the current app router')}}
 vm.runInNewContext(compile(defs.join('\n')+'\nexports.reference=previewReference;exports.daily=preview;'),c)
 return {c,row,opened,...c.exports}
}
test('actual folder reference callback navigates with the exact saved historical version context',async()=>{
 const f=fixture();await f.reference(f.row,()=>true);assert.equal(f.opened.length,1)
 const url=new URL(f.opened[0].url,'http://local');assert.equal(url.pathname,'/dcc/controlled-file/detail/'+file)
 assert.ok(url.searchParams.has('bodyReadContext'),'fixed reference must not fall back to DAILY')
 const context=body.readDccBodyReadContextRoute(file,Object.fromEntries(url.searchParams));assert.equal(context.intent,'VERSION_HISTORY');assert.equal(context.expectedVersionNo,'A/1');assert.equal(context.controlledFileId,file)
 assert.equal(decodeURIComponent(url.searchParams.get('returnTo')),f.c.route.fullPath)
})
test('a refreshed reference uses the corrected version label without changing its controlled file ID',async()=>{
 const f=fixture()
 const updated={...f.row.selectedVersion,status:'ACTIVE',versionNo:'B/5',fileNumber:'INT/PD',fileName:'文件控制程序.pdf'}
 f.c.state.readReferenceForAction=async()=>({...f.row,selectedVersion:updated})
 await f.reference(f.row,()=>true)
 const url=new URL(f.opened[0].url,'http://local')
 assert.equal(url.pathname,'/dcc/controlled-file/detail/'+file)
 const context=body.readDccBodyReadContextRoute(file,Object.fromEntries(url.searchParams))
 assert.equal(context.intent,'VERSION_HISTORY')
 assert.equal(context.expectedVersionNo,'B/5')
 assert.equal(context.controlledFileId,file)
})
test('a reference that loses permission or selection while being checked cannot open a body window',async()=>{
 const f=fixture();f.c.state.readReferenceForAction=async()=>{throw Error('VIEW revoked')}
 await assert.rejects(f.reference(f.row,()=>true),/VIEW revoked/);assert.equal(f.opened.length,0)
 f.c.state.readReferenceForAction=async()=>f.row;await f.reference(f.row,()=>false);assert.equal(f.opened.length,0)
 f.row.selectedVersion.canPreview=false;await assert.rejects(f.reference(f.row,()=>true),/没有该文件正文查看权限/);assert.equal(f.opened.length,0)
})
test('ordinary file preview retains DAILY and the exact selected file identity',async()=>{
 const f=fixture();await f.daily({...f.row.selectedVersion,status:'ACTIVE'})
 const url=new URL(f.opened[0].url,'http://local');assert.equal(url.pathname,'/dcc/controlled-file/detail/'+file)
 const context=body.readDccBodyReadContextRoute(file,Object.fromEntries(url.searchParams));assert.equal(context.intent,'DAILY')
})
