const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const ts = require('typescript')
const dayjs = require('dayjs')
const { ref } = require('vue')
const source = fs.readFileSync('src/views/mes/pro/task/calendar/index.vue','utf8')
const ast = ts.createSourceFile('calendar.ts', source.slice(source.indexOf('<script'), source.indexOf('</script>')).replace(/^.*?>/,''), ts.ScriptTarget.Latest,true)
const names=['loadMonthCalendar','loadDayDetail','selectCalendarDate','openCalendarMetricDetail','openCalendarDateFromQuery','changeMonth','loadRules','initializePage']
const code=names.map(name=> {
 const node=ast.statements.find(s=>ts.isFunctionDeclaration(s)&&s.name?.text===name)
 assert.ok(node,name); return ts.transpile(node.getText(ast),{target:ts.ScriptTarget.ES2022})
}).join('\n')
function deferred(){let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b});return {promise,resolve,reject}}
function harness(){
 const state={selectedDate:ref('2026-01-01'),currentMonth:ref(dayjs('2026-01-01')),dayDetail:ref(null),calendarShiftEditorDate:ref(''),monthLoaded:ref(false),monthLoading:ref(false),monthErrorMessage:ref(''),monthData:ref({}),visibleMonthDays:ref([]),detailLoading:ref(false),detailErrorMessage:ref(''),calendarRecoveryState:ref(null),activeSidebarTab:ref(''),rulesLoading:ref(false),rulesLoaded:ref(false),rulesError:ref(''),rulesSnapshot:ref(''),rulesForm:{}}
 const requests=[],windows=[]
 const request=(kind,value)=>{const gate=deferred();requests.push({kind,value,...gate});return gate.promise}
 const deps={...state,dayjs,ProScheduleCalendarApi:{getMonthCalendar:({month})=>request('month',month),getDayDetail:({date})=>request('detail',date),getRules:()=>request('rules','')},normalizeDate:x=>x,resolveCalendarVisibleMonths:x=>[x.format('YYYY-MM')],normalizeMonthCalendarData:x=>x,validateDayDetailWorkOrderQuantities:()=>{},clearCalendarRecovery:()=>{},buildCalendarRecoveryState:()=>({title:'failed'}),defaultMonthData:()=>({}),selectedDayShortages:ref([]),openShortageDialog:()=>windows.push(state.dayDetail.value?.date),showDaySummaryDialog:()=>windows.push(state.dayDetail.value?.date),canEditCalendarDate:()=>true,defaultRules:()=>({}),buildRulesPayload:()=>({}),resolveCalendarQueryDate:()=>'',shouldOpenShiftEditorFromQuery:()=>false,extractErrorMessage:String}
 const api=Function(...Object.keys(deps),`let monthRequestSerial=0,detailRequestSerial=0,selectionSerial=0,rulesRequestSerial=0,initializationSerial=0;${code};return {${names.join(',')}}`)(...Object.values(deps))
 return {...state,...api,requests,windows}
}
const tick=async()=>{for(let i=0;i<12;i++)await Promise.resolve()}
async function resolve(h,kind,value,data){const r=h.requests.find(r=>r.kind===kind&&r.value===value&&!r.done);assert.ok(r,kind+value);r.done=true;r.resolve(data??(kind==='month'?{days:[]}:{date:value}));await tick()}
for(const entry of ['selectCalendarDate','openCalendarMetricDetail','openCalendarDateFromQuery']) test(entry+' ignores old cross-month continuation',async()=>{
 const h=harness();const old=h[entry]('2026-02-02',entry==='openCalendarMetricDetail'?'tasks':true)
 const current=h.selectCalendarDate('2026-03-03');await resolve(h,'month','2026-03');await resolve(h,'detail','2026-03-03');await current
 await resolve(h,'month','2026-02');await old
 assert.equal(h.selectedDate.value,'2026-03-03');assert.equal(h.dayDetail.value.date,'2026-03-03');assert.equal(h.requests.filter(r=>r.kind==='detail'&&r.value==='2026-02-02').length,0);assert.deepEqual(h.windows,[]);assert.equal(h.calendarShiftEditorDate.value,'')
})
test('same-month later selection rejects old detail and metric window',async()=>{
 const h=harness();const old=h.openCalendarMetricDetail('2026-01-02','tasks');const current=h.selectCalendarDate('2026-01-03');await resolve(h,'detail','2026-01-03');await current;await resolve(h,'detail','2026-01-02');await old;assert.equal(h.dayDetail.value.date,'2026-01-03');assert.deepEqual(h.windows,[])
})
test('current metric and route editor still work',async()=>{
 const h=harness();const route=h.openCalendarDateFromQuery('2026-01-02',true);await resolve(h,'detail','2026-01-02');await route;assert.equal(h.calendarShiftEditorDate.value,'2026-01-02');const metric=h.openCalendarMetricDetail('2026-01-02','tasks');await resolve(h,'detail','2026-01-02');await metric;assert.deepEqual(h.windows,['2026-01-02'])
})
test('initial rules response does not restore old selection',async()=>{
 const h=harness();const init=h.initializePage();const select=h.selectCalendarDate('2026-02-02');await resolve(h,'month','2026-02');await resolve(h,'detail','2026-02-02');await select;await resolve(h,'rules','',{simulationCurrentDate:'2030-01-01'});await resolve(h,'month','2026-02');await resolve(h,'detail','2026-02-02');await init;assert.equal(h.selectedDate.value,'2026-02-02');assert.equal(h.currentMonth.value.format('YYYY-MM'),'2026-02')
})
test('direct month changes ignore old responses',async()=>{const h=harness();const old=h.changeMonth(1);const next=h.changeMonth(1);await resolve(h,'month','2026-03');await resolve(h,'detail','2026-03-01');await next;await resolve(h,'month','2026-02');await resolve(h,'detail','2026-02-01');await old;assert.equal(h.dayDetail.value.date,'2026-03-01')})
