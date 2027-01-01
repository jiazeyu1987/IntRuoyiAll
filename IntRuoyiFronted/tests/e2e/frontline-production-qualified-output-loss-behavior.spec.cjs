const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, reactive, computed } = require('vue')
const { parse } = require('vue/compiler-sfc')
const source = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
)
const ast = ts.createSourceFile(
  'panel.ts',
  parse(source).descriptor.scriptSetup.content,
  ts.ScriptTarget.Latest,
  true
)
const names = [
  'frontlineErrorMessage',
  'isProductionQuantityInputError',
  'showFrontlineError',
  'clearFrontlineError',
  'isProductionSubmitErrorAcknowledgementPending',
  'isProductionEmployeeSwitchLocked',
  'isProductionSelectionSwitchLocked',
  'isProductionProcessNavigationBlocked',
  'productionScrapQuantity',
  'normalizeProductionQuantity',
  'ProductionQuantityInputError',
  'assertProductionWholeQuantity',
  'productionMaterialOutputQuantity',
  'tryResolveProductionProgressQuantity',
  'updateProductionOutputQuantity',
  'adjustProductionOutputQuantity',
  'getProductionDefectQuantity',
  'updateProductionDefectQuantity',
  'adjustProductionDefectQuantity',
  'assertProductionSubmissionReady',
  'resolveProductionProgressQuantity',
  'resolveProductionLossQuantity',
  'buildProductionFormalSubmitConfirmation',
  'buildFrontlineFormalSubmitPayload',
  'buildProductionLossDetailsFromDraft',
  'buildProductionLossDetailsPayload',
  'buildProductionLossDetailsForSubmitScope',
  'buildProductionMaterialDetailsPayload',
  'buildProductionFieldValues'
]
const selected = ast.statements
  .filter(ts.isVariableStatement)
  .flatMap((s) => [...s.declarationList.declarations])
  .filter((d) => names.includes(d.name.getText(ast)))
assert.equal(
  selected.length,
  names.length,
  'test must execute every real component quantity function'
)
const code = ts.transpileModule(selected.map((d) => `const ${d.getText(ast)}`).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

function harness(materials = false, output = 10, loss = 2, missingParameters = []) {
  const deps = {
    ref,
    computed,
    isPqcMode: ref(false),
    returnDialogLocked: ref(false),
    returnReadMode: ref('idle'),
    payloadLoading: ref(false),
    activeOrderSelectionLoading: ref(false),
    submitConfirmationOpen: ref(false),
    productionSubmitSuccessOpen: ref(false),
    configuredProductionMaterials: ref(
      materials ? [{ key: '100', materialId: 100, materialName: '正式输出物料', quantityFactor: 1 }] : []
    ),
    configuredDefectReasons: ref([{ key: '7', reasonId: 7, reasonCode: 'SCRATCH', label: '划伤' }]),
    submittedProductionQuantity: ref(output),
    internalReporting: ref(true),
    internalProcessSequence: ref(),
    internalProcessNames: ref(),
    reportAnyOutput: ref(false),
    switchProductionMaterial() {},
    resolveErrorMessage: error => error.message ?? error,
    workflowLog: { blocked: message => deps.errors.push(message) },
    errors: [],
    captureInputLosses: require('../../src/views/mes/pro/feedback/inputLoss.ts').captureInputLosses,
    inputLossRows: { value: [] },
    productionDefectDraft: reactive({ 7: loss }),
    productionMaterialDrafts: reactive({
      100: {
        outputQuantity: output,
        defectQuantities: { 7: loss },
        selectedDeviceKeys: [],
        deviceParameters: {}
      }
    }),
    persistActiveProductionMaterialDraft() {},
    findMissingProductionDeviceParameters: () => missingParameters,
    buildProductionSelectedDevicesFromKeys: () => [],
    buildProductionDeviceParameterReadingsFromDraft: () => [],
    visibleDeviceCards: ref([]),
    buildProductionSelectedDevicesForSubmitScope: () => [],
    buildProductionParameterReadingsForSubmitScope: () => [],
    buildProductionEquipmentParameterRulesPayloadFromMaterialDetails: () => [],
    buildProductionClearanceConfirmationPayload: () => [],
    productionOrderLabel: ref('WO-OWN'),
    selectedProcessLabel: ref('装配'),
    selectedEmployeeLabel: ref('正式员工'),
    readFrontlineFormalSubmitContext: () => ({
      activeOrderId: 437,
      routeId: 11,
      routeProcessId: 15,
      processId: 21,
      workstationId: 3,
      approveUserId: 99,
      signatureEmployeeId: 341,
      deviceAccountUserId: 341
    }),
    assertProductionSubmitSnapshotContext() {},
    assertFrontlineFormalSubmitContext() {},
    productionSignaturePassword: ref('test-only-signature'),
    buildFrontlineProductionSubmitIdempotencyKey: () => 'fixed-request-key',
    firstRouteQueryText: () => '',
    draft: { fieldValues: {} },
    deviceState: {
      loadingProcesses: false,
      runtimeConfig: {
        frontlineSessionSnapshotId: 'frozen-id',
        frontlineSessionSnapshotHash: 'frozen-hash'
      },
      selectedEmployee: { systemUserId: 341 }
    },
    context: { actualEmployeeId: 341, templateCode: 'PRODUCTION' },
    expectedTemplateCode: ref('PRODUCTION'),
    buildProductionStructuredRawPayload: (raw, formal, materialDetails) => ({
      ...raw,
      materialDetails
    }),
    FRONTLINE_FIELD_CODES: {
      DEVICE: 'device',
      DEVICE_PARAMETERS: 'parameters',
      OUTPUT_QUANTITY: 'output',
      SCRAP_QUANTITY: 'scrap'
    }
  }
  const panel = Function(
    ...Object.keys(deps),
    `${code}; return {${names.join(',')}}`
  )(...Object.values(deps))
  return { panel, deps }
}

test('本次报工数量不合法时拦截提交，但允许换人、换订单和切工序', () => {
  for (const [materials, output] of [[false, undefined], [false, 0], [false, 1.5], [true, -1], [true, 0]]) {
    const { panel, deps } = harness(materials, output)
    deps.submittedProductionQuantity.value = output
    deps.reportAnyOutput.value = materials
    const assertLocked = expected => {
      assert.equal(panel.isProductionEmployeeSwitchLocked.value, expected)
      assert.equal(panel.isProductionSelectionSwitchLocked.value, expected)
      assert.equal(panel.isProductionProcessNavigationBlocked.value, expected)
    }
    assert.throws(() => panel.assertProductionSubmissionReady(), error => {
      panel.showFrontlineError(error)
      return error instanceof panel.ProductionQuantityInputError
    })
    assert.match(panel.frontlineErrorMessage.value, /数量/)
    assert.deepEqual(deps.errors, [panel.frontlineErrorMessage.value])
    assertLocked(false)
    for (const flag of [deps.payloadLoading, deps.submitConfirmationOpen, deps.productionSubmitSuccessOpen]) {
      flag.value = true
      assertLocked(true)
      flag.value = false
    }
    // 即使服务端返回相同文案，也不能当作本地输入错误。
    panel.showFrontlineError(new Error(panel.frontlineErrorMessage.value))
    assertLocked(true)
    panel.clearFrontlineError()
    assertLocked(false)
  }
})

for (const materials of [false, true]) {
  for (const [output, loss] of [
    [10, 2],
    [1, 3],
    [10, 12]
  ]) {
    test(`${materials ? 'material' : 'no-material'} submission keeps qualified ${output} and independent loss ${loss}`, () => {
      const { panel } = harness(materials, output, loss)
      const details = panel.assertProductionSubmissionReady()
      const pending = panel.buildProductionFormalSubmitConfirmation(details)
      assert.equal(pending.text, `报工数量：${output} 支\n成品损耗：${loss} 支 · ${materials ? '正式输出物料' : '划伤'}`)
      const payload = panel.buildFrontlineFormalSubmitPayload({ fieldValues: {} }, pending)
      assert.equal(payload.feedbackPayload.outputQuantity, output)
      assert.equal(payload.feedbackPayload.lossQuantity, loss)
      assert.equal(payload.feedbackPayload.laborScrapQuantity, loss)
      assert.equal(payload.actualEmployeeId, 341)
      assert.equal(payload.signatureEmployeeId, 341)
      assert.deepEqual(payload.feedbackPayload.lossDetails, [
        { reasonId: 7, reasonCode: 'SCRATCH', reasonName: '划伤', quantity: loss }
      ])
      assert.equal(panel.buildProductionFieldValues(details).output, output)
      assert.equal(panel.buildProductionFieldValues(details).scrap, loss)
      if (materials) {
        assert.equal(payload.materialDetails[0].outputQuantity, output)
        assert.equal(payload.materialDetails[0].lossQuantity, loss)
      }
    })
  }
  test(`${materials ? 'material' : 'no-material'} rejects invalid completion before confirmation`, () => {
    for (const output of materials ? [-1, 1.5] : [0, -1]) {
      const { panel } = harness(materials, output, 2)
      assert.throws(() => panel.assertProductionSubmissionReady(), materials ? /完成数量必须为非负整数/ : /报工生产数量.*大于 0/)
    }
  })
}
test('actual quantity inputs keep nonnegative integer bounds without a completion-based loss cap', () => {
  const { panel, deps } = harness(true, 1, 0)
  panel.adjustProductionOutputQuantity('100', -2)
  assert.equal(deps.productionMaterialDrafts['100'].outputQuantity, 0)
  for (const value of ['-2', 'Infinity', '-Infinity', 'NaN']) {
    panel.updateProductionOutputQuantity('100', { target: { value, valueAsNumber: Number(value) } })
    assert.throws(() => panel.assertProductionSubmissionReady(), /完成数量必须为非负整数/)
  }
  panel.updateProductionOutputQuantity('100', { target: { value: '1', valueAsNumber: 1 } })
  panel.updateProductionDefectQuantity('7', { target: { value: '3.8' } })
  assert.equal(panel.productionScrapQuantity.value, 0)
  panel.updateProductionDefectQuantity('7', { target: { value: '3' } })
  assert.equal(panel.productionScrapQuantity.value, 3)
  panel.adjustProductionDefectQuantity('7', 1)
  assert.equal(panel.productionScrapQuantity.value, 4)
  panel.updateProductionDefectQuantity('7', { target: { value: '-9' } })
  assert.equal(deps.errors.length, 2)
  assert.equal(panel.productionScrapQuantity.value, 4)
  panel.updateProductionDefectQuantity('7', { target: { value: '0' } })
  panel.adjustProductionDefectQuantity('7', -1)
  assert.equal(panel.productionScrapQuantity.value, 0)
})
test('loss payload uses only formal configured reasons and positive detail quantities', () => {
  const { panel } = harness()
  assert.deepEqual(panel.buildProductionLossDetailsFromDraft({ 7: 2, 999: 10 }), [
    { reasonId: 7, reasonCode: 'SCRATCH', reasonName: '划伤', quantity: 2 }
  ])
  assert.deepEqual(panel.buildProductionLossDetailsFromDraft({ 7: 0 }), [])
})
test('multiple materials show actual output while progress uses the maximum converted quantity', () => {
  const { panel, deps } = harness(true)
  deps.configuredProductionMaterials.value[0].quantityFactor = 2
  deps.configuredProductionMaterials.value.push({ materialId: 101, materialName: '杠杆', quantityFactor: 1 })
  const details = [
    { materialId: 100, materialName: '弹簧', outputQuantity: 10, lossQuantity: 2 },
    { materialId: 101, materialName: '杠杆', outputQuantity: 7, lossQuantity: 9 }
  ]
  const pending = panel.buildProductionFormalSubmitConfirmation(details)
  assert.equal(pending.text, '报工数量：10 支 · 弹簧\n报工数量：7 支 · 杠杆\n成品损耗：2 支 · 弹簧\n成品损耗：9 支 · 杠杆')
  assert.equal(pending.quantities.outputQuantity, 7)
  assert.equal(pending.quantities.lossQuantity, 11)
})
test('missing signature password and required device parameters still block real payload/readiness', () => {
  const { panel, deps } = harness()
  deps.productionSignaturePassword.value = ' '
  const pending = panel.buildProductionFormalSubmitConfirmation(panel.assertProductionSubmissionReady())
  assert.throws(() => panel.buildFrontlineFormalSubmitPayload({}, pending), /电子签名凭据/)
  const missing = harness(false, 10, 2, ['温度'])
  assert.throws(() => missing.panel.assertProductionSubmissionReady(), /请填写设备参数：温度/)
})
