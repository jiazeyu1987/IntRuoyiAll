import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {runInNewContext} from 'node:vm'
import ts from 'typescript'
const source=readFileSync(new URL('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue',import.meta.url),'utf8')
const util=readFileSync(new URL('../src/utils/exactJavaLong.ts',import.meta.url),'utf8').replace('export ','')
const start=source.indexOf('const requireCorrectionDeviceId =')
const end=source.indexOf('const resolveCorrectionParameterSnapshotKey',start)
const ctx={isRecord:x=>x&&typeof x==='object',optionalCorrectionNumber:Number,normalizeCorrectionOptionValues:()=>[],normalizeProductionParameterStatus:()=> 'NORMAL'}
runInNewContext(ts.transpileModule(util+source.slice(start,end)+';globalThis.row=toCorrectionParameterRow',{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText,ctx)
test('device identity survives correction rows exactly',()=>{
 for(const id of ['2121333283992751767','2121333283992751768','9223372036854775807']){
  assert.equal(ctx.row({deviceId:id,parameterCode:'TEMP',value:85}).deviceId,id)
  assert.throws(()=>ctx.row({deviceId:Number(id),parameterCode:'TEMP'}),/不是精确标识/)
 }
 assert.throws(()=>ctx.row({deviceId:'9223372036854775808',parameterCode:'TEMP'}),/有效/)
})

test('correction caller preserves device identities in every request location',()=>{
 const buildStart=source.indexOf('const buildProductionCorrectionRequest =')
 const buildEnd=source.indexOf('const buildPqcCorrectionRequest =',buildStart)
 const id='2121333283992751767'
 Object.assign(ctx,{requiresOwnProductionReturnCorrection:()=>false,correctionEvent:{value:{id:7}},correctionForm:{eventId:7,expectedRevisionId:0,expectedPayloadHash:'hash',outputQuantity:2,lossDetails:[],materialDetails:[{materialId:'8',outputQuantity:2,lossQuantity:0,lossDetails:[],selectedDevice:{deviceId:id},selectedDevices:[{deviceId:id}],deviceParameterReadings:[{deviceId:id,parameterCode:'TEMP',value:85}]}]},requirePositiveNumber:v=>v,requireCorrectionAuditFields:()=>({}),resolveCorrectionMaterialDevices:r=>r.selectedDevices,correctionParameterRows:()=>[{deviceId:id,parameterCode:'TEMP',value:85}],optionalCorrectionNumber:Number,normalizeCorrectionParameterSubmitValue:r=>({value:r.value})})
 runInNewContext(ts.transpileModule(source.slice(buildStart,buildEnd)+';globalThis.build=buildProductionCorrectionRequest',{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText,ctx)
 const request=ctx.build()
 assert.equal(request.materialDetails[0].selectedDevice.deviceId,id)
 assert.equal(request.materialDetails[0].deviceParameterReadings[0].deviceId,id)
 assert.equal(request.deviceParameterReadings[0].deviceId,id)
})


test('recorded parameter label uses the full string identity',()=>{
 const panel=readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineReturnCorrectionPanel.vue',import.meta.url),'utf8')
 const start=panel.indexOf('const recordedParameterLabel =')
 const end=panel.indexOf('</script>',start)
 const id='2121333283992751767'
 const context={draft:{value:{productionDisplayNames:{parameters:{[`${id}:TEMP`]:{name:'温度'}}}}}}
 runInNewContext(ts.transpileModule(panel.slice(start,end)+';globalThis.label=recordedParameterLabel',{compilerOptions:{target:ts.ScriptTarget.ES2020}}).outputText,context)
 assert.equal(context.label(id,'TEMP'),'温度（TEMP）')
})
