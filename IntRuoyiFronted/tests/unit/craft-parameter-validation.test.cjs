const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const root = path.resolve(__dirname, '../../src/views/mes/pro/craft')
const transpile = source => ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const helper = { exports: {} }
vm.runInNewContext(transpile(fs.readFileSync(path.join(root, 'craftParameterValidation.ts'), 'utf8')), helper)
const validate = helper.exports.validateCraftParameterDefaults
const ranges = { exports: {}, require: require('../helpers/decimalDisplay.cjs').requireDisplay }
vm.runInNewContext(transpile(fs.readFileSync(path.join(root, '../shared/parameterRanges.ts'), 'utf8')), ranges)
const filename = path.join(root, 'index.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const ast = ts.createSourceFile(filename, descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
const functions = ast.statements.filter(statement =>
  (ts.isFunctionDeclaration(statement) && statement.name?.text === 'saveOrPreview') ||
  (ts.isVariableStatement(statement) && statement.declarationList.declarations.some(d =>
    d.name.getText(ast) === 'resetTypeFields'))).map(statement => statement.getText(ast)).join('\n')

const parameter = (type, changes = {}) => ({ parameterCode: 'SIM-TEXT', parameterName: '模拟参数',
  standardText: '仅测试，不作生产', valueType: type, ...changes })
function setup(id) {
  const out = {}, calls = []
  const scope = { exports: out, validateCraftParameterDefaults: validate, ...ranges.exports,
    form: vue.reactive({ id, name: '专用测试工艺', processId: 22, reason: '仅测试',
      parameters: [parameter('BOOLEAN')] }),
    editorError: vue.ref(''), saving: vue.ref(false), editorVisible: vue.ref(true),
    creatingTarget: vue.ref(false),
    impact: vue.ref(), impactError: vue.ref(''), impactVisible: vue.ref(false),
    CraftApi: {
      create: async () => { calls.push('create') },
      preview: async () => { calls.push('preview'); return { impactToken: 'confirmed', routes: [] } }
    },
    explain: error => error.message, message: { success() {} }, load: async () => {}
  }
  vm.runInNewContext(transpile(functions + '\nObject.assign(exports, {saveOrPreview, resetTypeFields})'), scope)
  return { ...scope, ...out, calls }
}

test('craft page script and template compile', () => {
  compileScript(descriptor, { id: 'craft-parameter-validation' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename,
    id: 'craft-parameter-validation' }).errors, [])
})
test('boolean default errors identify row, parameter code and corrective action', () => {
  for (const defaultValue of [null, undefined, 2, '0']) {
    const error = validate([parameter('TEXT_STANDARD'), parameter('BOOLEAN', { defaultValue })])
    assert.match(error, /第2行/)
    assert.match(error, /模拟参数/)
    assert.match(error, /SIM-TEXT/)
    assert.match(error, /请选择“是”或“否”/)
    assert.doesNotMatch(error, /快照|routeVersionId/)
  }
  for (const defaultValue of [0, 1]) assert.equal(validate([parameter('BOOLEAN', { defaultValue })]), '')
})
test('selection defaults require valid options and a member value', () => {
  for (const options of ['bad-json', '{}', '[]', '[""]']) {
    assert.match(validate([parameter('SELECT', { optionValuesJson: options })]), /下拉选项/)
  }
  const selection = parameter('SELECT', { optionValuesJson: '["正常","异常"]' })
  assert.match(validate([selection]), /默认值/)
  assert.match(validate([{ ...selection, defaultText: '其他' }]), /默认值/)
  assert.equal(validate([{ ...selection, defaultText: ' 正常 ' }]), '')
})
test('text and numeric types keep their existing optional-default behavior', () => {
  assert.equal(validate(['TEXT_STANDARD', 'DECIMAL', 'INTEGER'].map(type => parameter(type))), '')
})
test('both create and preview stop before HTTP when the boolean default is missing, then resume', async () => {
  for (const id of [undefined, 55]) {
    const h = setup(id)
    await h.saveOrPreview()
    assert.equal(h.calls.length, 0)
    assert.match(h.editorError.value, /SIM-TEXT.*默认值/)
    h.form.parameters[0].defaultValue = 0
    await h.saveOrPreview()
    assert.deepEqual(h.calls, [id ? 'preview' : 'create'])
    assert.equal(h.editorError.value, '')
    if (id) assert.equal(h.impactVisible.value, true)
  }
})
test('new and existing crafts need a standard and complete ranges, but no invented default', async () => {
  for (const id of [undefined, 55]) {
    const h = setup(id)
    h.form.parameters = [parameter('INTEGER', { validationMode: 'REQUIRED', standardText: ' ', ranges: [{}] })]
    const row = h.form.parameters[0]
    await h.saveOrPreview()
    assert.match(h.editorError.value, /标准说明/)
    row.standardText = '按工单型号'
    await h.saveOrPreview()
    assert.match(h.editorError.value, /上下限/)
    row.ranges = [{ productSpecification: 'A', lowerLimit: 0, upperLimit: 0 },
      { productSpecification: 'B', lowerLimit: 2, upperLimit: 3 }]
    row.defaultValue = 0
    await h.saveOrPreview()
    assert.match(h.editorError.value, /型号 B/)
    assert.deepEqual(h.calls, [])
    row.defaultValue = null
    await h.saveOrPreview()
    assert.deepEqual(h.calls, [id ? 'preview' : 'create'])
    h.resetTypeFields(row)
    assert.equal(row.validationMode, undefined)
    assert.equal(row.ranges, undefined)
  }
})
test('changing one row clears incompatible values without touching adjacent rows', () => {
  const h = setup(55)
  const previous = parameter('INTEGER', { parameterCode: 'BEFORE', defaultValue: 2 })
  const changed = parameter('BOOLEAN', { defaultValue: 2, lowerLimit: 1, upperLimit: 3,
    defaultText: '旧值', optionValuesJson: '["旧值"]', decimalScale: 1 })
  const next = parameter('TEXT_STANDARD', { parameterCode: 'AFTER' })
  const before = JSON.stringify([previous, next])
  h.form.parameters = [previous, changed, next]
  h.resetTypeFields(h.form.parameters[1])
  for (const key of ['defaultValue', 'lowerLimit', 'upperLimit', 'defaultText', 'optionValuesJson', 'decimalScale']) {
    assert.equal(changed[key], null)
  }
  assert.equal(JSON.stringify([previous, next]), before)
  assert.match(validate(h.form.parameters), /第2行.*默认值/)
})
