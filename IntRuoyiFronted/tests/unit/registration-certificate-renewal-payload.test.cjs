const {test}=require('node:test')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const {stripTypeScriptTypes}=require('node:module')
const source=fs.readFileSync('src/views/dcc/registration-certificate/modify/renewalPayload.ts','utf8')
const js=stripTypeScriptTypes(source.replace(/^import .*$/gm,'').replace(/export /g,''))
const {ceRecordError}=require('../helpers/load-source-module.cjs')('src/views/dcc/registration-certificate/shared/facts.ts')
const load=(history=async()=>[],archive=async()=>({}))=>new Function('getRegistrationCertificateHistory','getRegistrationArchive','isFiling','isStandardClassification','parseFacts','ceRecordError',js+';return {buildRenewalPayload,loadRenewalDecisions}') (history,archive,f=>f.classification==='第一类',(_,c)=>['第二类','第三类','IIa'].includes(c),JSON.parse,ceRecordError)
const base={certificateType:'DOMESTIC',classification:'第二类',approvalDate:'2020-01-01',effectiveDate:'2020-01-02',expiryDate:'2030-01-01',certificateNo:'OLD'}
const detail={certificateId:1,versionId:2,rowVersion:3,factsJson:JSON.stringify(base)}
const upload={renewalFile:[{raw:new File(['pdf'],'renewal.pdf')}]}
test('国内延续沿用并发版本及附件键',()=>{const data=load().buildRenewalPayload(detail,base,{...base,expiryDate:'2031-01-01'}, {...upload,domesticOtherFiles:[{raw:new File(['x'],'a.pdf')}]},true,['9']);assert.equal(data.get('currentVersionId'),'2');assert.equal(data.get('categoryChanged'),'false');assert.equal(data.get('voidChangeIds'),'9');assert.equal(data.get('domesticOtherFiles').name,'a.pdf')})
test('缺失新证、混合字段和日期错误均阻止',()=>{const build=load().buildRenewalPayload;assert.throws(()=>build(detail,base,base,{},false,[]),/延续新证/);assert.throws(()=>build(detail,base,{...base,remark:'x'},upload,false,[]),/remark/);assert.throws(()=>build(detail,base,{...base,expiryDate:'2019-01-01'},upload,false,[]),/日期顺序/)})
test('分类变化须提供编号，原分类时不能更改编号',()=>{const build=load().buildRenewalPayload;assert.throws(()=>build(detail,base,{...base,classification:'第三类',certificateNo:''},upload,false,[]),/注册证号/);assert.throws(()=>build(detail,base,{...base,certificateNo:'NEW'},upload,false,[]),/不能变更证号/)})
test('CE延续保留完整多证记录，拒绝同类重复Rev',()=>{const before={certificateType:'CE',classification:'IIa',approvalDate:'2020-01-01',expiryDate:'2030-01-01',ceCertificates:[{revision:'1',certificateNo:'A',issueDate:'2020-01-01'}]};const after={...before,approvalDate:'2021-01-01',ceCertificates:[{revision:'1',certificateNo:'B',issueDate:'2020-01-01'}]};
 const build=load().buildRenewalPayload
 const ceCertificates=[after.ceCertificates[0],{revision:'2',certificateNo:'C',issueDate:'2021-01-01'}]
 const data=build(detail,before,{...after,ceCertificates},upload,false,[])
 assert.equal(data.get('certificateNo'),'C')
 assert.deepEqual(JSON.parse(data.get('ceCertificatesJson')),ceCertificates)
 assert.throws(()=>build(detail,before,{...after,ceCertificates:[ceCertificates[0],ceCertificates[0]]},upload,false,[]),/Rev/)
})
test('沿用批件缺失须报错，不静默漏项',async()=>{const api=load(async()=>[],async()=>({domesticDecisions:[]}));await assert.rejects(()=>api.loadRenewalDecisions({...detail,factsJson:JSON.stringify({...base,domesticChangeIds:[9]})}),/不完整/)})
