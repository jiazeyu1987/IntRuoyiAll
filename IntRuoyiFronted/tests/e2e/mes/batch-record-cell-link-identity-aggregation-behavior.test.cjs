const fs = require('node:fs')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const ts = require('typescript')
const page = fs.readFileSync('src/views/mes/pro/batchrecordcelllink/index.vue', 'utf8')
const body = page.match(/const availableAggregationOptions = computed\(\(\) => \{([\s\S]*?)\n\}\)/)[1]
const compiled = ts.transpileModule(`function available(selectedSourceCell, PROCESS_POOL_REPORT_AGGREGATION_OPTIONS) {${body}}`,
  { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
const context = {}
vm.runInNewContext(compiled, context)
const options = ['SUM', 'MIN', 'MAX', 'FIRST', 'LAST'].map(value => ({ value, sourceValueTypes: ['NUMBER'] }))
for (const sourceFieldCode of ['operatorUserId', 'actualEmployeeId']) {
  assert.equal(context.available({ value: { sourceFieldCode, valueType: 'NUMBER' } }, options)
    .map(option => option.value).join(','), 'FIRST,LAST')
}
assert.equal(context.available({ value: { sourceFieldCode: 'outputQuantity', valueType: 'NUMBER' } }, options)
  .map(option => option.value).join(','), 'SUM,MIN,MAX,FIRST,LAST')
console.log('PASS identity mapping options: only FIRST/LAST; existing quantity options preserved')

const exactLong = fs.readFileSync('src/utils/exactJavaLong.ts', 'utf8')
const parseId = page.match(/function parseNumber\([\s\S]*?\n\}/)[0]
const selectRoute = page.match(/const selectedProcessPoolRouteProcess = computed\([\s\S]*?\n\)/)[0]
const targetForms = page.match(/const targetForms = computed\([\s\S]*?\n\}\)/)[0]
const ids = ['2121453181393523898', '2121453181393523899']
const selection = {
  exports: {}, computed: getter => getter(),
  processPoolRouteProcesses: { value: ids.map(id => ({ id })) },
  selectedProcessPoolRouteProcessId: { value: ids[1] },
  activeTargetRouteProcessId: { value: ids[1] },
  isStructuredSourceSelected: { value: true }, isProcessPoolReportSelected: { value: true },
  forms: { value: ids.map(routeProcessId => ({ routeProcessId })) }
}
const queryTest = ts.transpileModule(
  [exactLong, parseId, selectRoute, targetForms,
    'exports.selection = { parseNumber, selectedProcessPoolRouteProcess, targetForms }'].join('\n'),
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }
)
vm.runInNewContext(queryTest.outputText, selection)
const result = selection.exports.selection
assert.equal(result.parseNumber(undefined), undefined)
assert.equal(result.parseNumber('42'), 42)
assert.equal(result.parseNumber(ids[0]), ids[0])
assert.equal(result.parseNumber([ids[1]]), ids[1])
assert.throws(() => result.parseNumber(Number(ids[1])), /不是精确标识/)
assert.equal(result.selectedProcessPoolRouteProcess.id, ids[1])
assert.deepEqual(result.targetForms, [{ routeProcessId: ids[1] }])
console.log('PASS cell link query, process selection and target form preserve distinct 19-digit IDs')
