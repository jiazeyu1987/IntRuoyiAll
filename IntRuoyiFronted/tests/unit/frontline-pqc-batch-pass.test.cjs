const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { test } = require('node:test')

const root = path.resolve(__dirname, '../..')
const utilityPath = path.join(root, 'src/views/mes/pro/feedback/frontlinePqcBatchPass.ts')
const componentPath = path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const utilitySource = fs.readFileSync(utilityPath, 'utf8')
const compiledUtility = ts.transpileModule(utilitySource, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 }
}).outputText
const utilityModule = { exports: {} }
new Function('module', 'exports', compiledUtility)(utilityModule, utilityModule.exports)
const { fillMissingPqcChoiceValues } = utilityModule.exports

test('batch pass fills blank choice samples and preserves existing pass/fail results', () => {
  assert.deepEqual(fillMissingPqcChoiceValues(['', '不合格', '合格', '  '], 4),
    ['合格', '不合格', '合格', '合格'])
})

test('batch pass rejects invalid sample counts instead of silently filling them', () => {
  assert.throws(() => fillMissingPqcChoiceValues(['合格'], 2), /检验结果数量与当前检验数量不一致/)
  assert.throws(() => fillMissingPqcChoiceValues([], 0), /检验结果数量与当前检验数量不一致/)
})

test('toolbar batch pass only targets applicable pending choice rows and does not sign', () => {
  const component = fs.readFileSync(componentPath, 'utf8')
  assert.match(component, /data-pqc-batch-pass[\s\S]*@click="handlePqcBatchPass"/)
  const handlerStart = component.indexOf('const handlePqcBatchPass = () => {')
  const handlerEnd = component.indexOf('const isPqcBatchRowSelectable', handlerStart)
  assert.ok(handlerStart >= 0 && handlerEnd > handlerStart, 'batch pass handler must exist')
  const handler = component.slice(handlerStart, handlerEnd)
  assert.match(handler, /row\.isApplicable && row\.item\.type === 'choice' && row\.taskOption\?\.taskStatus === 'PENDING'/)
  assert.match(handler, /fillMissingPqcChoiceValues\(currentValues, quantity\)/)
  assert.doesNotMatch(handler, /handlePqcBatchSignatureAction|handleValidate|submitPqc/)
  assert.match(component, /title="[^"]*已填写结果保留[^"]*数值类检验项目跳过"/)
})
