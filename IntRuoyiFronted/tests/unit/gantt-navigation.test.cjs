const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const test = require('node:test')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/task/components/GanttChart.vue')
const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'))
assert.deepEqual(errors, [])
const source = ts.createSourceFile(filename + '.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
function productionFunction(name, gantt, initialized = true) {
  let initializer
  for (const statement of source.statements) {
    if (!ts.isVariableStatement(statement)) continue
    for (const declaration of statement.declarationList.declarations) {
      if (declaration.name.getText(source) === name) initializer = declaration.initializer
    }
  }
  assert.ok(initializer, `Missing production function ${name}`)
  const javascript = ts.transpileModule(`const extracted = ${initializer.getText(source)}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
  }).outputText
  return new Function('gantt', 'ganttInited', 'requestCollapsedProjectOverflowSync', `${javascript}; return extracted`)(gantt, { value: initialized }, () => {})
}
function fixture() {
  const tasks = {
    project: { id: 'project', type: 'project' },
    late: { id: 'late', parent: 'project', type: 'task', start_date: new Date(2026, 1, 4) },
    early: { id: 'early', parent: 'project', type: 'task', start_date: new Date(2026, 1, 2) },
    unscheduled: { id: 'unscheduled', parent: 'project', type: 'task', unscheduled: true, start_date: new Date(2026, 0, 1) },
    invalid: { id: 'invalid', parent: 'project', type: 'task', start_date: new Date(NaN) }
  }
  const calls = { dates: [], tasks: [], opened: [] }
  let selected = null
  const gantt = {
    config: { types: { project: 'project' } },
    getState: () => ({ min_date: new Date(2026, 1, 1, 8), max_date: new Date(2026, 1, 28, 18) }),
    showDate: date => calls.dates.push(date),
    showTask: id => calls.tasks.push(id),
    getSelectedId: () => selected,
    isTaskExists: id => Boolean(tasks[id]),
    getTask: id => tasks[id],
    eachTask: (callback, parent) => Object.values(tasks).filter(task => task.parent === parent).forEach(callback),
    getParent: id => tasks[id].parent,
    open: id => calls.opened.push(id)
  }
  return { gantt, calls, tasks, select: id => { selected = id } }
}
test('valid date locates its natural day', () => {
  const f = fixture()
  assert.equal(productionFunction('locateDate', f.gantt)(new Date(2026, 1, 10, 14)), true)
  assert.deepEqual(f.calls.dates, [new Date(2026, 1, 10)])
})
test('boundary natural day locates earliest available time', () => {
  const f = fixture()
  assert.equal(productionFunction('locateDate', f.gantt)(new Date(2026, 1, 1)), true)
  assert.deepEqual(f.calls.dates, [new Date(2026, 1, 1, 8)])
})
test('outside date is rejected without scrolling', () => {
  const f = fixture()
  const locate = productionFunction('locateDate', f.gantt)
  assert.equal(locate(new Date(2026, 0, 31)), false)
  assert.equal(locate(new Date(2026, 2, 1)), false)
  assert.deepEqual(f.calls.dates, [])
})
test('no selection returns false', () => {
  const f = fixture()
  assert.equal(productionFunction('locateSelectedFirstTask', f.gantt)(), false)
  assert.deepEqual(f.calls.tasks, [])
})
test('collapsed project opens and locates earliest valid child', () => {
  const f = fixture()
  f.tasks.project.$open = false
  f.select('project')
  assert.equal(productionFunction('locateSelectedFirstTask', f.gantt)(), true)
  assert.deepEqual(f.calls.tasks, ['early'])
  assert.deepEqual(f.calls.opened, ['project'])
  assert.deepEqual(f.calls.dates, [f.tasks.early.start_date])
})
test('selected task locates itself', () => {
  const f = fixture()
  f.select('late')
  assert.equal(productionFunction('locateSelectedFirstTask', f.gantt)(), true)
  assert.deepEqual(f.calls.tasks, ['late'])
  assert.deepEqual(f.calls.dates, [f.tasks.late.start_date])
})
test('uninitialized chart rejects both navigation actions', () => {
  const f = fixture()
  f.select('project')
  assert.equal(productionFunction('locateDate', f.gantt, false)(new Date(2026, 1, 10)), false)
  assert.equal(productionFunction('locateSelectedFirstTask', f.gantt, false)(), false)
  assert.deepEqual(f.calls, { dates: [], tasks: [], opened: [] })
})
