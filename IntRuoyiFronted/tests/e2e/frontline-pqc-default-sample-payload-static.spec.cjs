const assert = require('node:assert/strict')
const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const task = {
  pqcTaskId: 1,
  inspectionItems: [{ key: 'A', itemCode: 'A', label: '外观', plannedInspectionQuantity: 2 }]
}
const ctx = {
  mapPqcInspectionItem: (item) => item,
  getPqcTaskDraft: () => ({}),
  getPqcPieceStateKeyForTask: (key, option) => {
    assert.equal(option, task)
    return key
  },
  pqcPieceValues: {},
  getPqcItemSelection: () => ({}),
  hasPqcEquipmentOptions: () => false
}
const api = loadPanelFunctions(
  [
    'getPqcPlannedQuantityForItem',
    'getPqcInspectionQuantityForItem',
    'ensurePqcPieceValuesForTask',
    'getPqcExactPieceValuesForTask',
    'assertPqcItemEquipmentSelection',
    'requirePqcItemSelection',
    'buildPqcPieceValuesPayloadForTask',
    'buildPqcItemResultsPayload',
    'buildPqcItemDetailsPayload'
  ],
  ctx
)
const payload = declaration('buildPqcInspectionSubmitPayloadForTask')
for (const builder of [
  'buildPqcPieceValuesPayloadForTask',
  'buildPqcItemResultsPayload',
  'buildPqcItemDetailsPayload'
]) {
  assert.ok(payload.includes(`${builder}(taskOption)`))
  ctx.pqcPieceValues.A = ['合格']
  assert.throws(() => api[builder](task), /第2个检验结果尚未填写/)
  ctx.pqcPieceValues.A = [' 合格 ', '不合格']
  const result = api[builder](task)
  const values = builder === 'buildPqcPieceValuesPayloadForTask' ? result.A : result[0].sampleValues
  assert.deepEqual(Array.from(values), ['合格', '不合格'])
}
