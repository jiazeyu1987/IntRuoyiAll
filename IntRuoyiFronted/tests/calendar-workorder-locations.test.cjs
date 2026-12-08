const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const { runInNewContext } = require('node:vm')
const { test } = require('node:test')
const assert = require('node:assert/strict')
const ts = require('typescript')
const source = readFileSync(resolve(__dirname, '../src/views/mes/pro/task/calendar/index.vue'), 'utf8')
const helper = source.slice(source.indexOf('function requireWorkOrderQuantity('), source.indexOf('function resolveTaskDailyQuantity('))
const aggregation = source.slice(source.indexOf('const selectedDayWorkOrderRows ='), source.indexOf('const selectedDayOrderCount ='))
function calculate(rows) {
  const context = { selectedDayTaskRows: { value: rows }, computed: fn => ({ get value() { return fn() } }), resolveTaskDailyQuantity: t => t.dailyQuantity, buildTaskKey: t => t.taskId }
  runInNewContext(ts.transpileModule(helper + '\n' + aggregation + '\nresult = selectedDayWorkOrderRows.value', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return JSON.parse(JSON.stringify(context.result))
}
const base = { workOrderId: 1, workOrderQuantity: 100, quantity: 20, dailyQuantity: 10, workshopId: 1, workshopCode: 'CJ1', workshopTitle: 'CJ1 / 车间', lineId: 1, lineCode: 'L1', lineTitle: 'L1 / 产线', lineNameTitle: '产线' }
test('duplicate locations are collected once while all task quantities are retained', () => {
  const [row] = calculate([base, { ...base }])
  assert.equal(row.workshopNames, 'CJ1 / 车间')
  assert.equal(row.lineNames, '产线')
  assert.equal(row.taskCount, 2)
  assert.equal(row.totalQuantity, 100)
  assert.equal(row.dailyProcessQuantity, 20)
  assert.equal(row.processTaskQuantity, 40)
})
test('different IDs retain distinct locations even when names are identical', () => {
  const [row] = calculate([base, { ...base, workshopId: 2, lineId: 2 }])
  assert.equal(row.workshopNames, 'CJ1 / 车间 / CJ1 / 车间')
  assert.equal(row.lineNames, '产线 / 产线')
})
test('multiple workshop and line labels containing separators remain whole', () => {
  const [row] = calculate([base, { ...base, lineId: 2, lineTitle: 'L2 / 二线', lineNameTitle: '二 / 线' }, { ...base, workshopId: 2, workshopTitle: 'CJ2 / 二车间', lineId: 3, lineNameTitle: '三线' }, base])
  assert.equal(row.workshopNames, 'CJ1 / 车间 / CJ2 / 二车间')
  assert.equal(row.lineNames, '产线 / 二 / 线 / 三线')
  assert.equal(row.taskCount, 4)
  assert.equal(row.totalQuantity, 100)
  assert.equal(row.dailyProcessQuantity, 40)
  assert.equal(row.processTaskQuantity, 80)
})
test('each work order collects its own locations', () => {
  const rows = calculate([base, { ...base, workOrderId: 2, workshopId: 2, workshopTitle: '第二车间' }, base])
  assert.equal(rows[0].workshopNames, base.workshopTitle)
  assert.equal(rows[1].workshopNames, '第二车间')
  assert.equal(rows[0].taskCount, 2)
  assert.equal(rows[1].taskCount, 1)
})
test('preview without IDs deduplicates complete separator-containing labels', () => {
  const preview = { ...base, workshopId: undefined, workshopCode: undefined, lineId: undefined, lineCode: undefined, workshopTitle: '预览任务', lineTitle: '预览 / 产线', lineNameTitle: '预览 / 产线' }
  const [row] = calculate([preview, { ...preview }, { ...preview, lineTitle: '另一 / 产线', lineNameTitle: '另一 / 产线' }])
  assert.equal(row.workshopNames, '预览任务')
  assert.equal(row.lineNames, '预览 / 产线 / 另一 / 产线')
  assert.equal(row.totalQuantity, 100)
  assert.equal(row.processTaskQuantity, 60)
})
