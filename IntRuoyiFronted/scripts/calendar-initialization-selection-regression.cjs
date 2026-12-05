const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const assert = require('node:assert/strict')
const dayjs = require('dayjs')
const source = fs.readFileSync('src/views/mes/pro/task/calendar/index.vue', 'utf8')
function fn(name) {
 const start = source.indexOf(`async function ${name}(`)
 let brace = source.indexOf('{', start), depth = 1, end = brace + 1
 for (; depth; end++) { if(source[end] === '{') depth++; if(source[end] === '}') depth-- }
 return source.slice(start,end)
}
async function scenario(interact, query) {
 let resolve
 const context = {dayjs, normalizeDate:v=>v, defaultRules:()=>({}),buildRulesPayload:()=>({}), extractErrorMessage:String,
 ProScheduleCalendarApi:{getRules:()=>new Promise(r=>resolve=r)}, rulesForm:{}, rulesSnapshot:{}, rulesLoading:{}, rulesLoaded:{},rulesError:{},
 selectedDate:{value:'2026-01-01'},currentMonth:{value:dayjs('2026-01-01')},calendarShiftEditorDate:{},monthLoading:{},detailLoading:{},monthLoaded:{}, visibleMonthDays:{},dayDetail:{},
 loadMonthCalendar:async()=>{},loadDayDetail:async()=>{},resolveCalendarQueryDate:()=>query,shouldOpenShiftEditorFromQuery:()=>false,
 applyCalendarQueryContext:()=>{if(!query)return;context.selectedDate.value=query;context.currentMonth.value=dayjs(query).startOf('month')},
 openCalendarDateFromQuery:async()=>{context.selectedDate.value=query}, result:null}
 vm.createContext(context)
 vm.runInContext(ts.transpile(`let initializationSerial=0,monthRequestSerial=0,detailRequestSerial=0,rulesRequestSerial=0,selectionSerial=0;${fn('loadRules')}\n${fn('initializePage')}\n${fn('changeMonth')}\nthis.run=initializePage;this.change=changeMonth;`),context)
 const init=context.run()
 if(interact) await context.change(1)
 resolve({simulationCurrentDate:'2026-08-15'})
 await init
 assert.equal(context.selectedDate.value,interact?'2026-02-01':query || '2026-08-15')
 assert.equal(context.rulesForm.simulationCurrentDate,'2026-08-15')
}
(async()=>{await scenario(true,'');await scenario(true,'2026-09-10');await scenario(false,'');await scenario(false,'2026-09-10');console.log('PASS: slow rules, user month priority, query priority, simulation initialization (4 scenarios)')})().catch(e=>{console.error(e);process.exitCode=1})
