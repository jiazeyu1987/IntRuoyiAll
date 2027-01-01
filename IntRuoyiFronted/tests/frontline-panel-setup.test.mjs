import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { parse } from 'vue/compiler-sfc'
import * as vue from 'vue'
import mitt from 'mitt'

const require = createRequire(import.meta.url)
const ts = require('typescript')
const source = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const script = parse(source).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', script, ts.ScriptTarget.Latest, true)
const withoutImports = ast.statements.filter(statement => !ts.isImportDeclaration(statement))
  .map(statement => statement.getText(ast)).join('\n')
const code = ts.transpileModule(withoutImports, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText

// Load the real template keys and draft reset logic without starting the HTTP client.
function loadModule(path, imports) {
  const source = readFileSync(new URL(path, import.meta.url), 'utf8')
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  })
  const exports = {}
  new Function('exports', 'require', outputText)(exports, () => imports)
  return exports
}
const codes = loadModule('../src/api/mes/pro/feedbackFrontlineTemplate.ts', {})
const { createSignature } = loadModule('../src/components/SignatureCredentialInput/signatureTime.ts', {})
const template = loadModule('../src/views/mes/pro/feedback/frontlineTemplate.ts', codes)
const inputLoss = loadModule('../src/views/mes/pro/feedback/inputLoss.ts', {})
const { ALL_PQC_RANGES } = loadModule('../src/views/mes/pro/processpool/qaBatchRanges.ts', {})
const { MES_OUTPUT_RULES_RECALCULATED } = loadModule('../src/views/mes/pro/shared/scheduleEvents.ts', {})

function panelTest(mode, name, verify) {
  test(name, async () => {
    const errors = [], scope = vue.effectScope()
    const emitter = mitt()
    const deps = {
      ...vue,
      useEmitt: () => ({ emitter }),
      MES_OUTPUT_RULES_RECALCULATED,
      createSignature,
      defineProps: () => ({ mode }), withDefaults: (props, defaults) => ({ ...defaults, ...props }),
      onMounted() {}, onUnmounted() {}, onBeforeUnmount() {}, onDeactivated() {},
      watch: (source, callback, options) => vue.watch(source, (...args) => {
        try { return Promise.resolve(callback(...args)).catch(error => errors.push(error)) }
        catch (error) { errors.push(error) }
      }, options),
      useRoute: () => ({ query: {}, fullPath: '/mes/frontline/' + mode }),
      useRouter: () => ({}), useMessage: () => ({}),
      useTagsView: () => ({}), useTagsViewStore: () => ({}), useAppStore: () => ({}),
      onBeforeRouteLeave() {}, onBeforeRouteUpdate() {}, onActivated() {},
      useUserStore: () => ({ getUser: { id: 1 } }),
      getTenantId: () => 1, getVisitTenantId: () => undefined,
      preferencesEnabled: vue.ref(false), readPreference: () => undefined, rememberPreference() {},
      ALL_PQC_RANGES,
      useInternalReporting: loadModule('../src/hooks/web/useInternalReporting.ts', {
        ...vue, onMounted() {}, onActivated() {}, onDeactivated() {}, onBeforeUnmount() {},
        authContextRevision: vue.ref(0)
      }).useInternalReporting,
      useWorkflowInteractionLog: () => ({ saveError: vue.ref(''), saving: vue.ref(false) }),
      useApprovalCenterInvalidationStore: () => ({ syncSession: () => ({ key: 'test-session' }) }),
      createFormalActionGuard: () => ({ invalidate() {} }),
      createFormalWriteReceiptState: () => ({ has: () => false, isWriting: () => false }),
      ...codes, ...template, ...inputLoss,
      ProFeedbackApi: { getFrontlineProductionProcessSop: async ({ processId }) => ({ processId }) },
      localStorage: { getItem: () => null },
      switchFrontlineActualEmployee: async (state, actualEmployeeId) => {
        state.selectedEmployee = { userId: actualEmployeeId }
        return { actualEmployeeId, template: { templateType: 'PRODUCTION' } }
      },
      createFrontlineDeviceEmployeeState: () => ({
        activeOrderOptions: [], processOptions: [], productionProcessOptions: [], employeeOptions: [],
        loadingActiveOrders: false, loadingProcesses: false, loadingEmployees: false, loadingTemplate: false,
        productionRuntimeCache: { runtimeConfigByProcessKey: {}, employeeSwitchByKey: {} },
        pqcProcessOptionsCache: new Map(), pqcProcessOptionsRequests: new Map()
      }),
      document: { visibilityState: 'visible' }, window: { innerWidth: 1920, innerHeight: 1080 },
      getPqcReviewLabel: () => '未选择检验任务', getPqcReviewCounts: () => ({ pending: 0, confirmed: 0, returned: 0 })
    }
    try {
      const page = scope.run(() => new Function('deps', `with (deps) { ${code}
        return { deviceState, context, draft, handleSelectEmployee, productionSignaturePassword,
          internalReporting, internalProcessNames, internalProcessSequence, buildProductionFormalSubmitConfirmation,
          submittedProductionQuantity,
          productionDefectDraft, getProductionDefectQuantity, deviceParameterDraft, deviceMeteringValidityDraft,
          visibleDeviceCards, toggleProductionDeviceSelection, activeProductionDevice,
          selectedProductionDeviceKeys, selectedProductionMaterialKey, productionMaterialDrafts,
          switchProductionMaterial, buildProductionMaterialDetailsPayload, resetProductionSubmissionDraft }
      }`)(deps))
      await vue.nextTick()
      if (verify) await verify(page)
      await vue.nextTick()
      await Promise.resolve()
      assert.deepEqual(errors, [])
    } finally { scope.stop() }
  })
}

for (const mode of ['production', 'pqc']) {
  panelTest(mode, `${mode} setup and immediate watchers initialize without errors`)
}

for (const materials of [[], [1, 2]]) {
  panelTest('production', `employee switch retains loss and device readings (${materials.length} outputs)`, async page => {
    const { deviceState, context } = page
    deviceState.selectedActiveOrder = { activeOrderId: 1, routeId: 2, routeVersionId: 3, productId: 4 }
    deviceState.selectedProcess = { routeProcessId: 5, processId: 6 }
    deviceState.runtimeConfig = {
      defectReasons: [{ reasonId: 7, reasonName: '破损' }],
      materials: materials.map(materialId => ({ materialId, quantityFactor: 1 })),
      devices: [8, 9].map(deviceId => ({
        deviceId, deviceCode: `D${deviceId}`, deviceGroupKey: 'A', selectionMode: 'SINGLE',
        parameters: [{ parameterCode: 'TEMP', defaultValue: 20 }]
      }))
    }
    await vue.nextTick()
    Object.assign(context, deviceState.selectedProcess)
    await page.handleSelectEmployee({ userId: 10 })
    if (materials.length) {
      page.productionDefectDraft[7] = 2
      page.deviceParameterDraft[8].TEMP = 32
      page.productionMaterialDrafts[1].outputQuantity = 12
      page.switchProductionMaterial('2')
    }
    page.productionDefectDraft[7] = 3
    page.toggleProductionDeviceSelection(page.visibleDeviceCards.value[1])
    page.deviceParameterDraft[9].TEMP = 46
    page.deviceMeteringValidityDraft[9] = false
    page.productionSignaturePassword.value = 'previous'
    await page.handleSelectEmployee({ userId: 11 })
    await vue.nextTick()
    assert.equal(context.actualEmployeeId, 11)
    assert.equal(page.productionSignaturePassword.value, '')
    assert.equal(page.productionDefectDraft[7], 3)
    assert.deepEqual(page.selectedProductionDeviceKeys.value, ['9'])
    assert.equal(page.activeProductionDevice.value.key, '9')
    assert.equal(page.deviceParameterDraft[9].TEMP, 46)
    assert.equal(page.deviceMeteringValidityDraft[9], false)
    assert.equal(page.draft.fieldValues.SCRAP_QUANTITY, materials.length ? 5 : 3)
    if (materials.length) {
      assert.equal(page.selectedProductionMaterialKey.value, '2')
      const details = page.buildProductionMaterialDetailsPayload()
      assert.deepEqual(details.map(d => [d.outputQuantity, d.lossQuantity, d.deviceParameterReadings[0].value]),
        [[0, 2, 32], [0, 3, 46]])
    }
    page.resetProductionSubmissionDraft()
    assert.equal(page.getProductionDefectQuantity('7'), 0)
    assert.equal(page.deviceParameterDraft[9].TEMP, 20)
    page.productionDefectDraft[7] = 4
    context.routeProcessId = 99
    assert.equal(page.getProductionDefectQuantity('7'), 0)
  })
}

panelTest('production', 'internal step follows the order snapshot and is captured before signing', page => {
  const { deviceState, internalProcessNames, internalProcessSequence } = page
  const names = ['压活塞', '套外套', '目测二代异物', '点胶二代压力泵']
  const select = (id, mapping, internalReportingEnabled = true) => {
    deviceState.latestInternalReportingSetting = { enabled: internalReportingEnabled }
    deviceState.runtimeConfig = {
      materials: [], devices: [], defectReasons: [], internalReportingEnabled,
      productionSubmitContext: {
        activeOrderProcessSnapshotId: id,
        productionConfigSnapshotJson: JSON.stringify({ internalProcessMapping: mapping })
      }
    }
  }
  select(1, { mode: 'PIECE', names })
  assert.deepEqual(internalProcessNames.value, names)
  page.submittedProductionQuantity.value = 370
  assert.throws(() => page.buildProductionFormalSubmitConfirmation([]), /请选择内部工序/)
  internalProcessSequence.value = 4
  const pending = page.buildProductionFormalSubmitConfirmation([])
  assert.equal(pending.text, '内部工序：4. 点胶二代压力泵\n报工数量：370 支')
  assert.equal(pending.internalProcessSequence, 4)
  deviceState.latestInternalReportingSetting = { enabled: false }
  assert.equal(internalProcessSequence.value, undefined)
  assert.equal(internalProcessNames.value, undefined)
  const original = page.buildProductionFormalSubmitConfirmation([])
  assert.equal(original.text, '完成数量：370支')
  assert.equal(original.internalProcessSequence, undefined)
  deviceState.latestInternalReportingSetting = { enabled: true }
  assert.deepEqual(internalProcessNames.value, names)
  internalProcessSequence.value = 4
  select(2, { mode: 'PIECE', names })
  assert.equal(internalProcessSequence.value, undefined)
  for (const mode of [{ mode: 'TIME' }, undefined]) {
    select(3, mode)
    assert.equal(internalProcessNames.value, undefined)
    assert.equal(page.buildProductionFormalSubmitConfirmation([]).internalProcessSequence, undefined)
  }
})

test('production setting follows fresh responses, never old process cache or pending focus reads', async () => {
  const scope = vue.effectScope()
  let mount, focus, resolveRequest
  const errors = []
  const runtime = vue.ref({ enabled: false })
  const oldWindow = globalThis.window
  globalThis.window = { addEventListener(type, callback) { if (type === 'focus') focus = callback } }
  try {
    const hook = loadModule('../src/hooks/web/useInternalReporting.ts', {
      ...vue, onMounted(fn) { mount = fn }, onActivated() {}, onDeactivated() {}, onBeforeUnmount() {},
      authContextRevision: vue.ref(0), ElMessage: { error: v => errors.push(v) },
      default: { get: () => new Promise(resolve => { resolveRequest = resolve }) }
    })
    const enabled = scope.run(() => hook.useInternalReporting(() => true, () => runtime.value))
    mount()
    assert.equal(resolveRequest, undefined)
    assert.equal(enabled.value, false)
    const refresh = focus()
    resolveRequest({ enabled: true })
    await refresh
    assert.equal(enabled.value, true)
    runtime.value = { enabled: false }
    assert.equal(enabled.value, false)
    const late = focus()
    runtime.value = { enabled: true }
    resolveRequest({ enabled: false })
    await late
    assert.equal(enabled.value, true)
    const invalid = focus()
    resolveRequest({})
    await invalid
    assert.deepEqual(errors, ['内部工序报工设置无效'])
    assert.equal(enabled.value, true)
  } finally {
    scope.stop()
    if (oldWindow === undefined) delete globalThis.window
    else globalThis.window = oldWindow
  }
})
