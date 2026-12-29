const assert = require('node:assert/strict')
const { test } = require('node:test')
const { loadPanelFunctions } = require('./frontline-production-panel.cjs')

// Exercise the panel's real quantity, confirmation and request builders without sending a request.
function prepare({ output, losses = [], reasonIds = ['-1'], defects = {}, materials = [], anyOutput = false }) {
  const state = {
    computed: get => ({ get value() { return get() } }),
    submittedProductionQuantity: { value: output },
    captureInputLosses: require('../../src/views/mes/pro/feedback/inputLoss.ts').captureInputLosses,
    inputLossRows: { value: losses },
    inputLossReasonIds: { value: reasonIds },
    productionDefectDraft: defects,
    configuredDefectReasons: { value: [
      { key: '1', reasonId: 1, label: '其他损耗' },
      { key: '2', reasonId: 2, label: '划伤' },
      { key: '5', reasonId: 5, label: '脱管' },
      { key: '-1', reasonId: -1, label: '其他损耗' },
      { key: '3', reasonId: 3, reasonCode: 'R03' },
      { key: '4', reasonId: 4 }
    ] },
    configuredProductionMaterials: { value: materials },
    productionMaterialDrafts: Object.fromEntries(materials.map(m => [m.key, m])),
    reportAnyOutput: { value: anyOutput },
    persistActiveProductionMaterialDraft() {},
    findMissingProductionDeviceParameters: () => [],
    buildProductionSelectedDevicesFromKeys: () => [],
    buildProductionSelectedDevicesForSubmitScope: () => [],
    buildProductionParameterReadingsForSubmitScope: () => [],
    buildProductionDeviceMeteringValidityForSubmitScope: () => [],
    buildProductionEquipmentParameterRulesPayloadFromMaterialDetails: () => ({}),
    buildProductionClearanceConfirmationPayload: () => [],
    confirmedPickLots: () => ({}),
    draft: { fieldValues: { recordbookOnly: '保留原字段' } },
    FRONTLINE_FIELD_CODES: { DEVICE: 'device', DEVICE_PARAMETERS: 'parameters', OUTPUT_QUANTITY: 'output', SCRAP_QUANTITY: 'loss' },
    readFrontlineFormalSubmitContext: () => ({ recordbookId: 1 }),
    assertProductionSubmitSnapshotContext() {},
    assertFrontlineFormalSubmitContext() {},
    productionSignaturePassword: { value: '' },
    buildFrontlineProductionSubmitIdempotencyKey: () => 'request-1',
    firstRouteQueryText: () => '',
    selectedEmployeeLabel: { value: '操作员' },
    selectedProcessLabel: { value: '组装' },
    productionOrderLabel: { value: '订单' },
    deviceState: { runtimeConfig: {} },
    context: { templateCode: 'PRODUCTION_SIMPLIFIED' }
  }
  const panel = loadPanelFunctions([
    'productionScrapQuantity', 'ProductionQuantityInputError', 'assertProductionWholeQuantity', 'productionMaterialOutputQuantity',
    'assertProductionSubmissionReady', 'resolveProductionProgressQuantity', 'tryResolveProductionProgressQuantity',
    'resolveProductionLossQuantity', 'buildProductionLossDetailsFromDraft', 'buildProductionLossDetailsPayload',
    'buildProductionLossDetailsForSubmitScope', 'buildProductionMaterialDetailsPayload', 'buildProductionFieldValues',
    'buildProductionFormalSubmitConfirmation', 'buildFrontlineFormalSubmitPayload', 'buildProductionStructuredRawPayload'
  ], state)
  const rows = panel.assertProductionSubmissionReady()
  const fieldValues = panel.buildProductionFieldValues(rows)
  Object.assign(state.draft.fieldValues, fieldValues)
  const pending = panel.buildProductionFormalSubmitConfirmation(rows)
  return {
    state,
    text: pending.text,
    signedPayload() {
      state.productionSignaturePassword.value = 'test-only'
      const payload = panel.buildFrontlineFormalSubmitPayload({ fieldValues }, pending)
      const { feedbackPayload: feedback, rawPayload: raw, recordbookPayload: { entryContent } } = payload
      assert.equal(feedback.outputQuantity, fieldValues.output)
      assert.equal(feedback.lossQuantity, fieldValues.loss)
      assert.equal(feedback.laborScrapQuantity, feedback.lossQuantity)
      assert.deepEqual(raw.lossDetails, feedback.lossDetails)
      assert.deepEqual(raw.lossReasonDetails, feedback.lossDetails)
      assert.deepEqual(raw.materialDetails, payload.materialDetails)
      assert.deepEqual(entryContent.materialDetails, payload.materialDetails)
      assert.equal(entryContent.fieldValues.recordbookOnly, '保留原字段')
      assert.equal(entryContent.fieldValues.output, feedback.outputQuantity)
      assert.equal(entryContent.fieldValues.loss, feedback.lossQuantity)
      assert.equal(Object.hasOwn(raw.fieldValues, 'recordbookOnly'), false)
      return payload
    }
  }
}

test('组装配件损耗在签名前固定，产量和不合格数量保持独立', () => {
  const losses = [{ materialId: '7', materialName: '弹簧', materialCode: 'A',
    quantity: 10, unitName: '个' }, { materialId: '8', materialName: '套筒', materialCode: 'B', quantity: 3, unitName: '支' }]
  const reasonIds = ['2', '5', '-1']
  const { text, signedPayload } = prepare({ output: 1000, losses, reasonIds })
  assert.match(text, /配件损耗 弹簧 \/ A · 10个\n配件损耗 套筒 \/ B · 3支\n本次配件损耗原因：划伤、脱管、其他损耗$/)
  losses[0].quantity = 99
  reasonIds.pop()
  const result = signedPayload()
  assert.equal(result.feedbackPayload.outputQuantity, 1000)
  assert.equal(result.feedbackPayload.lossQuantity, 0)
  assert.deepEqual(Array.from(result.rawPayload.inputLossReasonIds), ['2', '5', '-1'])
  assert.deepEqual(result.rawPayload.inputLosses, [{ materialId: '7', quantity: 10 }, { materialId: '8', quantity: 3 }])
})

test('普通报工同时展示完成量与成品损耗，等待签名时草稿变化不改写产出和损耗', () => {
  const { state, text, signedPayload } = prepare({ output: 116, defects: { 1: 1, 2: 0, 99: 100 } })
  assert.equal(text, '完成数量：116支\n成品损耗 1支 · 其他损耗')
  state.submittedProductionQuantity.value = 999
  state.productionDefectDraft[1] = 88
  state.draft.fieldValues.output = 999
  state.draft.fieldValues.recordbookOnly = '变更后'
  const payload = signedPayload()
  assert.equal(payload.feedbackPayload.outputQuantity, 116)
  assert.equal(payload.feedbackPayload.lossQuantity, 1)
  assert.equal(payload.feedbackPayload.lossDetails.length, 1)
  assert.equal(payload.feedbackPayload.lossDetails[0].quantity, 1)
  assert.equal(payload.recordbookPayload.entryContent.defects[1], 1)
})

test('不展示零损耗，多项成品损耗分别列出并按实际损耗提交', () => {
  const zero = prepare({ output: 15 })
  assert.equal(zero.text, '完成数量：15支')
  assert.equal(zero.signedPayload().feedbackPayload.lossDetails.length, 0)
  const multiple = prepare({ output: 1, defects: { 2: 1, 3: 4, 4: 2 } })
  assert.equal(multiple.text, '完成数量：1支\n成品损耗 1支 · 划伤\n成品损耗 4支\n成品损耗 2支')
  assert.equal(multiple.signedPayload().feedbackPayload.lossQuantity, 7)
})

const material = (id, outputQuantity, loss, quantityFactor) => ({
  key: String(id), materialId: id, materialName: '压力表', materialCode: `P${id}`,
  materialSpecification: `${id}型`, quantityFactor, outputQuantity, defectQuantities: { 2: loss }
})

test('单物料展示实际完成数量，提交时仍按系数折算工序进度', () => {
  const { text, signedPayload } = prepare({ materials: [material(1, 2000, 1, 2)] })
  assert.equal(text, '完成数量：2000支\n压力表 / P1 损耗 1支')
  assert.equal(signedPayload().feedbackPayload.outputQuantity, 1000)
})

test('多物料逐行列出实际数量及带编码的损耗归属，签后保持同一快照', () => {
  const materials = [material(1, 11, 2, 2), material(2, 6, 1, 1)]
  const { text, signedPayload } = prepare({ materials, output: 999, defects: { 2: 2 } })
  assert.equal(text, '压力表 11支\n压力表 6支\n压力表 / P1 损耗 2支\n压力表 / P2 损耗 1支')
  materials[0].outputQuantity = 100
  materials[1].defectQuantities[2] = 100
  const { feedbackPayload, materialDetails } = signedPayload()
  assert.equal(feedbackPayload.outputQuantity, 6)
  assert.equal(feedbackPayload.lossQuantity, 3)
  assert.deepEqual(Array.from(feedbackPayload.lossDetails, d => d.quantity), [2, 1])
  assert.deepEqual(Array.from(materialDetails, d => [d.outputQuantity, d.lossQuantity]), [[11, 2], [6, 1]])
})

test('任选一种时只显示有产出的数量，零产出行的真实损耗不漏报', () => {
  const materials = [material(1, 0, 3, 1), material(2, 6, 0, 0.2)]
  const { text, signedPayload } = prepare({ materials, anyOutput: true })
  assert.equal(text, '完成数量：6支\n压力表 / P1 损耗 3支')
  const { feedbackPayload } = signedPayload()
  assert.equal(feedbackPayload.outputQuantity, 30)
  assert.equal(feedbackPayload.lossQuantity, 3)
})
