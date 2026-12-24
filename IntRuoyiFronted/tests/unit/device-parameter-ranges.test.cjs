const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const root = path.resolve(__dirname, '../../src/views/mes/pro')
const read = name => fs.readFileSync(path.join(root, name), 'utf8')
const plain = value => JSON.parse(JSON.stringify(value))
function load(source, scope = {}) {
  const context = { exports: {}, ...scope }
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, context)
  return context.exports
}
const { requireDisplay } = require('../helpers/decimalDisplay.cjs')
const rules = load(read('shared/parameterRanges.ts'), { require: requireDisplay })
const range = (lowerLimit, upperLimit, productSpecification) => ({ lowerLimit, upperLimit, productSpecification })
const required = { valueType: 'DECIMAL', decimalScale: 1, validationMode: 'REQUIRED',
  ranges: [range(-2.5, -1, 'M1'), range(0, 0, 'M1'), range(5, 6, 'M1')] }
const reference = { ...required, validationMode: 'REFERENCE' }

// Execute the actual handlers with only the page state used by the parameter controls.
function handlers(filename, names, scope) {
  const { descriptor, errors } = parse(read(filename), { filename })
  assert.deepEqual(errors, [])
  const ast = ts.createSourceFile('handlers.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(s => (ts.isFunctionDeclaration(s) && names.includes(s.name.text)) ||
    (ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast)))))
  assert.equal(selected.length, names.length)
  return load(selected.map(s => s.getText(ast)).join('\n') + `\nObject.assign(exports, { ${names.join(',')} })`,
    { ...rules, ...scope })
}

test('range editor moves legacy limits once, edits fixed zero and preserves rows across mode changes', () => {
  const filename = 'shared/ParameterRangesEditor.vue'
  const { descriptor } = parse(read(filename), { filename })
  const script = compileScript(descriptor, { id: 'ranges' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'ranges',
    compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
  const editor = load(script.content, { require: requireDisplay }).default
  const parameter = { lowerLimit: 0, upperLimit: 1 }
  const state = editor.setup({ parameter }, { expose() {}, emit: (event, patch) => {
    assert.equal(event, 'change')
    Object.assign(parameter, patch)
  } })
  state.switchMode('REFERENCE')
  assert.deepEqual(plain(parameter), { validationMode: 'REFERENCE', ranges: [{ lowerLimit: 0, upperLimit: 1 }] })
  state.update(0, { upperLimit: parameter.ranges[0].lowerLimit })
  state.add()
  assert.match(rules.validateParameterRanges(parameter), /第 2 个区间/)
  state.update(1, range(5, 6))
  state.switchMode('REQUIRED')
  assert.equal(rules.formatParameterRanges(parameter), '强制 · 固定 0、5～6')
  const precise = [range(0.125, 1.234)]
  assert.equal(rules.formatParameterRanges({ ...parameter, ranges: precise }), '强制 · 0.13～1.23')
  assert.equal(rules.inParameterRanges(precise, 0.126), true)
  assert.equal(rules.inParameterRanges(precise, 1.235), false)
  state.remove(1)
  assert.equal(rules.validateParameterRanges(parameter, 0), '')
  state.switchMode('LEGACY')
  assert.deepEqual(plain(parameter), {})
})

test('each model needs its own complete standard and an optional common default', () => {
  const both = { ...required, ranges: [...required.ranges, range(0, 2, 'M2')] }
  assert.equal(rules.validateParameterRanges(both), '')
  assert.equal(rules.validateParameterRanges(both, 0), '')
  assert.match(rules.validateParameterRanges(both, 5), /型号 M2/)
  assert.match(rules.parameterReadingError(both, 0), /多个产品型号/)
  for (const ranges of [[], [{}], [range(null, 0)], [range(2, 1)], [range(1, 1, ' ')],
    [range(1, 1, 'M1'), range(1, 2)], [range(0, 1.01)]]) {
    assert.ok(rules.validateParameterRanges({ ...reference, ranges }))
  }
  assert.ok(rules.validateParameterRanges({ ranges: required.ranges }))
  assert.ok(rules.parameterReadingError({ validationMode: 'REFERENCE' }, 1))
  assert.ok(rules.parameterReadingError({ ...reference, ranges: [{}] }, 1))
  assert.equal(rules.validateParameterRanges({}), '')
  assert.equal(rules.parameterReadingError({ lowerLimit: 2 }, 0), '')
})

test('route parameter save and reopen preserve device, version, model rules and empty default without mutating the older version', async () => {
  const saved = [], errors = []
  const form = vue.reactive({})
  const page = handlers('route/RouteFlowGraphDesigner.vue', [
    'isRouteProcessDeviceParameterNumericForm', 'splitRouteProcessDeviceParameterOptions',
    'resetRouteProcessDeviceParameterForm', 'reportRouteProcessDeviceParameterFormError',
    'validateRouteProcessDeviceParameterForm', 'saveSelectedRouteProcessDeviceParameterRule',
    'submitRouteProcessDeviceParameterRule'
  ], {
    computed: vue.computed, routeProcessDeviceParameterForm: form, routeProcessDeviceParameterOriginalCode: {},
    routeProcessDeviceParameterDialogDevice: { value: { deviceId: 31 } }, selectedRouteProcessId: { value: 22 },
    routeProcessDeviceParameterDialogVisible: {}, recordBindingEditorDisabled: { value: false },
    hasProductionProcessConfigJsonDraftChanges: () => false, requireRouteProcessDeviceParameterVersionId: () => 55,
    routeProcessDeviceParameterConfig: { value: { routeSnapshotSha256: 'sha' } }, routeProcessDeviceParameterSaving: {},
    routeProcessDeviceParameterRequestId: 1, isRouteProcessDeviceParameterMutationCurrent: () => true,
    refreshProductionProcessConfigSnapshot() {}, syncProductionProcessConfigJsonDraftFromCache() {},
    message: { success() {}, error: msg => errors.push(msg) },
    ProRouteFlowConfigApi: { saveRouteProcessDeviceParameterRule: payload => saved.push(plain(payload)) }
  })
  const old = { ...required, parameterCode: 'temp', parameterName: '温度', standardText: '按型号' }
  page.resetRouteProcessDeviceParameterForm(old)
  form.ranges[0].lowerLimit = -3
  form.ranges.push(range(1, 3, 'M2'))
  form.standardText = ' '
  await page.submitRouteProcessDeviceParameterRule()
  assert.match(errors.pop(), /标准说明/)
  form.standardText = old.standardText
  form.targetValue = 0
  await page.submitRouteProcessDeviceParameterRule()
  assert.match(errors.pop(), /型号 M2/)
  assert.equal(saved.length, 0)
  form.targetValue = undefined
  await page.submitRouteProcessDeviceParameterRule()
  assert.equal(saved.length, 1)
  assert.equal(saved[0].expectedRouteSnapshotSha256, 'sha')
  assert.equal(saved[0].routeVersionId, 55)
  assert.equal(saved[0].deviceId, 31)
  assert.equal(saved[0].targetValue, null)
  assert.equal(saved[0].lowerLimit, null)
  assert.equal(saved[0].upperLimit, null)
  assert.equal(old.ranges[0].lowerLimit, -2.5)
  page.resetRouteProcessDeviceParameterForm(saved[0])
  assert.deepEqual(plain(form.ranges), saved[0].ranges)
  assert.equal(form.validationMode, 'REQUIRED')
  page.resetRouteProcessDeviceParameterForm({ ...old, validationMode: null, ranges: null, lowerLimit: 0 })
  assert.equal(form.ranges, undefined)
  assert.equal(form.lowerLimit, 0)
})

test('version preview does not collapse parameters on the same device or join different devices', () => {
  const config = (deviceId, parameterCode) => ({ ...required, processId: 5, deviceId, parameterCode })
  const before = [config(31, 'TEMP'), config(31, 'POWER'), config(32, 'TEMP')]
  const after = plain(before)
  after[0].ranges[0].lowerLimit = -3
  after[2].validationMode = 'REFERENCE'
  const changes = [{ field: 'configSnapshots.productionProcessConfigs.parameterRules', before, after }]
  const filename = 'route/RouteTreePublishPreview.vue'
  const source = parse(read(filename), { filename }).descriptor.scriptSetup.content
  const state = load(source + '\nObject.assign(exports, { parentChanges, matrixNodes })', {
    require: name => name === 'vue' ? vue : {}, defineEmits() {},
    defineProps: () => ({ preview: { changes, affected: [{ changes }], blockers: [] } })
  })
  for (const rows of [state.parentChanges.value, state.matrixNodes.value[0].changes]) {
    assert.equal(rows.length, 2)
    assert.match(rows[0].field, /设备 31.*TEMP.*ranges/)
    assert.equal(rows[0].after[0].lowerLimit, -3)
    assert.match(rows[1].field, /设备 32.*TEMP.*validationMode/)
    assert.equal(rows[1].before, '强制')
    assert.equal(rows[1].after, '参考')
  }
})

test('production checks the selected device for material and direct submissions without rounding or treating an empty reading as zero', () => {
  const devices = [required, reference].map((rule, i) => ({ key: `d${i}`, deviceId: i + 1, label: `设备${i + 1}`,
    parameters: [{ ...rule, parameterName: '温度', parameterCode: 'temp' }] }))
  const selectedDevices = devices.map(({ deviceId }) => ({ deviceId }))
  const draft = { d0: { temp: 0 }, d1: { temp: 3 } }
  const readings = () => devices.flatMap(d => page.buildProductionDeviceParameterReadingsFromDraft(d, draft))
  const page = handlers('feedback/FrontlineFixedTemplatePanel.vue', [
    'isNumericProductionParameter', 'isBooleanParameter', 'isTextStandardParameter', 'isSelectParameter',
    'normalizeProductionParameter', 'toFiniteProductionParameterNumber', 'resolveProductionParameterStatus',
    'ensureProductionDeviceParameters', 'updateProductionDeviceParameter', 'isRoomTemperatureWashParameter',
    'getProductionSubmittableParameters', 'findProductionDeviceCardById', 'formatProductionDeviceValidationLabel',
    'hasProductionRequiredParameterReading', 'findMissingProductionDeviceParameters',
    'buildProductionDeviceParameterReadingsFromDraft'
  ], { isProductionSelfCheckNarrativeDevice: () => false, visibleDeviceCards: { value: devices },
    deviceParameterDraft: draft, activeProductionDevice: { value: devices[0] },
    selectedProcessLabel: { value: '热合' }, buildProductionSelectedDevicesPayload: () => selectedDevices,
    buildProductionDeviceParameterReadingsPayload: readings })
  const check = () => page.findMissingProductionDeviceParameters([{ materialName: '物料', selectedDevices,
    deviceParameterReadings: readings() }])
  assert.equal(readings()[0].parameterStatus, 'NORMAL')
  assert.equal(readings()[1].parameterStatus, 'OUT_OF_RANGE')
  assert.equal(check().length, 0)
  for (const value of [-2.5, -1, 0, 5, 6]) {
    draft.d0.temp = value
    assert.equal(page.findMissingProductionDeviceParameters([]).length, 0)
  }
  for (const value of ['-', '-2.', '-2.5']) {
    page.updateProductionDeviceParameter('d0', 'temp', { target: { value } })
    assert.equal(draft.d0.temp, value)
  }
  assert.equal(readings()[0].value, -2.5)
  page.updateProductionDeviceParameter('d0', 'temp', { target: { value: '0,0' } })
  assert.match(check()[0], /设备1.*温度/)
  draft.d0.temp = 3
  assert.throws(check, /物料.*设备1.*温度.*强制/)
  assert.throws(() => page.findMissingProductionDeviceParameters([]), /热合.*设备1.*温度.*强制/)
  draft.d0.temp = page.normalizeProductionParameter(required, '6.01')
  assert.equal(draft.d0.temp, 6.01)
  assert.throws(check, /1 位小数/)
  draft.d0.temp = page.normalizeProductionParameter(required, ' ')
  assert.match(check()[0], /设备1.*温度/)
  assert.equal(page.resolveProductionParameterStatus(0, { lowerLimit: 1 }), 'BELOW_LOWER')
  assert.equal(page.resolveProductionParameterStatus(1, { upperLimit: 0 }), 'ABOVE_UPPER')
  assert.equal(page.resolveProductionParameterStatus(42, {}), 'NORMAL')
  assert.equal(page.normalizeProductionParameter({ valueType: 'INTEGER' }, 1.9), 1)
})
