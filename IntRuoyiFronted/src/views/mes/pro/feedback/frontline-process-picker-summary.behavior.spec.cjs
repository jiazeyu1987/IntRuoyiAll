const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')

const panel = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const source = panel.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
const names = ['getProcessPickerSummary', 'formatOrderPickerProgress', 'formatProcessPickerQuantity']
const declarations = names.map(name => ast.statements.find(statement =>
  ts.isVariableStatement(statement) && statement.declarationList.declarations.some(value =>
    value.name.getText(ast) === name)).getText(ast))
const code = ts.transpileModule(declarations.join('\n') + '\nreturn getProcessPickerSummary',
  { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText
const summarize = new Function('isFrontlinePqcProcess', 'selectedActiveOrder', 'selectedPqcBusinessDate',
  'selectedPqcInspectionRuleKey', code)(
  process => 'qaProcessId' in process, { value: { quantity: 100 } }, { value: '2026-12-14' },
  { value: 'FIRST' })

test('production uses submitted quantity and formal loss, with uncapped excess progress', () => {
  assert.deepEqual(summarize({ submittedQuantity: 120, totalLossQuantity: 7 }),
    { completed: '120', loss: '7', total: '100', progress: '120%' })
  assert.equal(summarize({ submittedQuantity: 0 }).loss, '数据缺失')
})

test('inspection excludes drafts, cancelled tasks, other dates and other inspection rules', () => {
  const task = { businessDate: '2026-12-14', plannedInspectionQuantity: 10, inspectionRuleKey: 'FIRST', taskStatus: 'SUBMITTED',
    submittedInspection: { actualInspectionQuantity: 10, scrapQuantity: 2 } }
  const process = { qaProcessId: 1, pqcTaskOptions: [task,
    { ...task, taskStatus: 'PENDING' }, { ...task, taskStatus: 'CANCELLED' },
    { ...task, businessDate: '2026-12-13' }, { ...task, inspectionRuleKey: 'PATROL' }] }
  assert.deepEqual(summarize(process), { completed: '10', loss: '2', total: '20', progress: '50%' })
  assert.equal(summarize({ ...process, pqcTaskOptions: [] }).progress, '暂无检验任务')
  assert.equal(summarize({ ...process, pqcTaskOptions: [{ ...task, submittedInspection: undefined }] }).loss, '数据缺失')
})


test('zero completion and loss render for unstarted production and inspection processes', () => {
  assert.deepEqual(summarize({ submittedQuantity: 0, totalLossQuantity: 0 }),
    { completed: '0', loss: '0', total: '100', progress: '0%' })
  assert.deepEqual(summarize({ qaProcessId: 1, pqcTaskOptions: [] }),
    { completed: '0', loss: '0', total: '0', progress: '暂无检验任务' })
})
