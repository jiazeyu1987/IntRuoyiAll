const assert = require('node:assert/strict')
const { existsSync, readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const repoRoot = resolve(__dirname, '../..')
const pagePath = resolve(repoRoot, 'src/views/mes/pro/task/index.vue')
const componentPath = resolve(repoRoot, 'src/views/mes/pro/task/components/GanttChart.vue')
const helperPath = resolve(repoRoot, 'src/views/mes/pro/task/components/ganttReadability.ts')

assert.ok(existsSync(pagePath), 'missing production task page')
assert.ok(existsSync(componentPath), 'missing production task gantt component')
assert.ok(existsSync(helperPath), 'missing gantt readability helper')

const loadTsModule = (path) => {
  const source = readFileSync(path, 'utf8')
  const output = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      strict: true
    }
  }).outputText
  const module = { exports: {} }
  vm.runInNewContext(
    output,
    {
      module,
      exports: module.exports,
      require,
      console
    },
    { filename: path }
  )
  return module.exports
}

const { normalizeGanttTasksForReadability } = loadTsModule(helperPath)
// Formal tooltip values must remain independent of minimum-width bar geometry.
const { buildGanttScheduleTooltipRows } = loadTsModule(helperPath)
const formal = { id: 'tooltip', startDate: '2026-12-02 08:13:17', endDate: '2026-12-02 08:14:23', quantity: 123.5 }
const normalizedTooltipTask = normalizeGanttTasksForReadability([formal])[0]
normalizedTooltipTask.end_date = new Date('2030-01-01')
const tooltipRows = buildGanttScheduleTooltipRows(normalizedTooltipTask)
assert.ok(tooltipRows.includes('2026-12-02 08:13:17'))
assert.ok(tooltipRows.includes('2026-12-02 08:14:23'))
assert.ok(tooltipRows.includes('123.5'))
assert.ok(!tooltipRows.includes('2030'))
assert.ok(buildGanttScheduleTooltipRows({ ...formal, type: 'project' }).includes('123.5'))
assert.ok(buildGanttScheduleTooltipRows({ ...formal, quantity: '<img onerror="alert(1)">' }).includes('&lt;img'))
assert.ok(!buildGanttScheduleTooltipRows({ ...formal, quantity: '<img>' }).includes('<img>'))
assert.equal(buildGanttScheduleTooltipRows({ unscheduled: true }), '')
assert.ok(!buildGanttScheduleTooltipRows({}).includes('>0<'))
assert.ok(readFileSync(componentPath, 'utf8').includes('buildGanttScheduleTooltipRows(task)'))

assert.ok(buildGanttScheduleTooltipRows({ ...formal, quantity: 0 }).includes('<strong>0</strong>'))
assert.throws(() => buildGanttScheduleTooltipRows({ ...formal, startDate: 'invalid' }), /startDate/)
assert.throws(() => buildGanttScheduleTooltipRows({ ...formal, endDate: 'invalid' }), /endDate/)
