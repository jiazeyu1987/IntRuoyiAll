import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'

const source = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
const names = new Set([
  'readFrontlineFormalSubmitContext', 'buildProductionSelectedDeviceFromDevice',
  'buildProductionSelectedDevicesFromMaterialDetails',
  'buildProductionDeviceMeteringValidityFromSelectedDevices',
  'findProductionDeviceCardById', 'hasProductionRequiredParameterReading'
])
const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(value => names.has(value.name.getText(ast))))
assert.equal(declarations.length, names.size)
const code = ts.transpileModule(declarations.map(value => value.getText(ast)).join('\n') +
  `\nObject.assign(globalThis, { ${[...names].join(',')} })`,
{ compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText

function harness(id) {
  const device = { key: String(id), deviceId: id, deviceCode: 'B09393', label: '清洗设备' }
  const r = {
    activeProductionDevice: { value: device }, visibleDeviceCards: { value: [device] },
    deviceState: { runtimeConfig: {}, selectedActiveOrder: {} }, userStore: { getUser: { id: 1 } },
    context: { actualEmployeeId: 2 }, productionSignaturePassword: { value: ' ' },
    isBooleanParameter: () => false, isSelectParameter: () => false,
    toFiniteProductionParameterNumber: value => Number(value)
  }
  runInNewContext(code, r)
  return r
}

test('formal context and selected device preserve the same exact server identity across JSON transport', () => {
  for (const id of ['2123251871389360001', '2123251871389360002', 123]) {
    const r = harness(id)
    const selected = r.buildProductionSelectedDeviceFromDevice(r.activeProductionDevice.value, {})
    const sent = JSON.parse(JSON.stringify({ context: r.readFrontlineFormalSubmitContext(), selected }))
    assert.equal(sent.context.deviceId, id)
    assert.equal(sent.selected.deviceId, id)
  }
  const r = harness(123)
  r.activeProductionDevice.value = undefined
  assert.equal(r.readFrontlineFormalSubmitContext().deviceId, undefined)
})

test('adjacent long device IDs never match another device or its parameter readings', () => {
  const id = '2123251871389360001', other = '2123251871389360002'
  assert.equal(Number(id), Number(other)) // The previous conversion merged these identities.
  const r = harness(id), parameter = { parameterCode: 'temperature' }
  assert.equal(r.findProductionDeviceCardById(id).deviceId, id)
  assert.equal(r.findProductionDeviceCardById(other), undefined)
  assert.equal(r.hasProductionRequiredParameterReading([{ deviceId: other, parameterCode: 'temperature', value: 25 }], id, parameter), false)
  assert.equal(r.hasProductionRequiredParameterReading([{ deviceId: id, parameterCode: 'temperature', value: 25 }], id, parameter), true)
  const devices = [{ deviceId: id }, { deviceId: other }]
  assert.equal(r.buildProductionSelectedDevicesFromMaterialDetails([{ selectedDevices: devices }]).length, 2)
  const metering = r.buildProductionDeviceMeteringValidityFromSelectedDevices(devices)
  assert.deepEqual(Array.from(metering, device => device.deviceId), [id, other])
})
