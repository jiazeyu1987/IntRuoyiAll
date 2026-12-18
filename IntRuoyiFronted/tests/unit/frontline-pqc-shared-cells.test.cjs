const assert = require('node:assert/strict')
const { test } = require('node:test')
const { computed, reactive, ref, nextTick } = require('vue')
const { isEqual } = require('lodash-es')
const { loadPanelFunctions, panel } = require('../e2e/frontline-production-panel.cjs')

function setup() {
  const device = { equipmentId: 5, equipmentNumber: 'FM-E-24' }
  const row = (ruleKey, id) => ({
    rowKey: `${ruleKey}:${id}`, ruleKey, process: { qaProcessId: 2, regulationVersionId: 7 },
    item: { key: 'A', label: '外观', inspectionMethod: '目视', standardText: '无划痕', equipmentOptions: [device] },
    taskOption: { pqcTaskId: id, taskStatus: 'PENDING', inspectionItems: [{ key: 'A', equipmentOptions: [device] }] }
  })
  const rows = ref([row('FIRST', 1), row('PATROL', 2), row('FINAL', 3)])
  const [first, patrol] = rows.value
  const selections = reactive({})
  const missing = ref()
  const activePqcFacts = ref()
  const api = loadPanelFunctions([
    'isFrontlinePqcProcess', 'isSameProcess', 'normalizePqcInspectionMethodLabel', 'formatPqcMethodSummary',
    'isPqcInspectionRowSigned', 'hasPqcEquipmentOptions', 'getPqcSubmittedEquipmentNumber',
    'getPqcItemSelectionKey', 'getPqcItemSelection', 'canSharePqcEquipment', 'pqcInspectionPairs',
    'pqcInspectionCellSpanMethod', 'activePqcFactsPair', 'isPqcActiveInspectionRow', 'isPqcEquipmentCellActive',
    'FRONTLINE_OTHER_OPTION_VALUE', 'FRONTLINE_VISUAL_INSPECTION_VALUE', 'FRONTLINE_VISUAL_INSPECTION_LABEL',
    'editPqcEquipmentCell', 'updatePqcItemSelectedEquipment', 'updatePqcCustomEquipmentText',
    'returnToPqcEquipmentOptions', 'focusPqcMissingInspectionCell'
  ], {
    computed, isEqual, nextTick, pqcRouteInspectionRows: rows, pqcItemSelections: selections,
    activePqcFacts, activePqcTaskOption: ref(patrol.taskOption), pqcMissingInspectionCell: missing,
    document: { querySelectorAll: () => [] }, payloadLoading: ref(false), pqcSubmitResultUncertain: ref(false),
    mapPqcInspectionItem: item => item, markPqcTaskTouched() {}
  })
  const spans = columnKey => rows.value.map((row, rowIndex) =>
    api.pqcInspectionCellSpanMethod({ row, rowIndex, column: { columnKey } }).rowspan)
  return { api, first, patrol, activePqcFacts, selections, missing, spans }
}

test('only matching first and patrol cells span two rows, with both detail views accessible', () => {
  const { api, first, patrol, spans, activePqcFacts } = setup()
  assert.match(panel, /label="检验方法 \/ 标准" column-key="pqc-method"/)
  assert.match(panel, /label="检验设备" column-key="pqc-equipment"/)
  first.item.equipmentOptions = patrol.item.equipmentOptions = []
  assert.deepEqual(spans('pqc-method'), [2, 0, 1])
  assert.deepEqual(spans('pqc-equipment'), [2, 0, 1])
  for (const row of [first, patrol]) {
    activePqcFacts.value = { rowKey: row.rowKey }
    assert.equal(api.activePqcFactsPair.value.first, first)
    assert.equal(api.activePqcFactsPair.value.patrol, patrol)
  }
  patrol.item.standardText = '其他标准'
  assert.deepEqual(spans('pqc-method'), [1, 1, 1])
  assert.deepEqual(spans('pqc-equipment'), [2, 0, 1])
  patrol.item.standardText = first.item.standardText
  patrol.item.key = 'B'
  assert.deepEqual(spans('pqc-method'), [1, 1, 1])
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
  patrol.item.key = 'A'
  patrol.process.qaProcessId++
  assert.deepEqual(spans('pqc-method'), [1, 1, 1])
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
})

test('one equipment control edits both drafts and anchors patrol validation to the visible cell', async () => {
  const { api, first, spans, selections, missing } = setup()
  assert.equal(api.isPqcEquipmentCellActive(first), true)
  const edit = (action, value, expected) => {
    api.editPqcEquipmentCell(first, action, { target: { value } })
    assert.deepEqual(spans('pqc-equipment'), [2, 0, 1])
    assert.equal(selections['1:A'].selectedEquipmentNumber, expected)
    assert.deepEqual(selections['2:A'], selections['1:A'])
    assert.equal(selections['3:A'], undefined)
  }
  edit('select', '5', 'FM-E-24')
  edit('select', api.FRONTLINE_VISUAL_INSPECTION_VALUE, '目测')
  edit('select', api.FRONTLINE_OTHER_OPTION_VALUE, api.FRONTLINE_OTHER_OPTION_VALUE)
  edit('input', '手填设备', '手填设备')
  edit('reset', '', undefined)
  await api.focusPqcMissingInspectionCell({ taskId: 2, itemKey: 'A', field: 'equipment' })
  assert.equal(missing.value.taskId, 1)
  await api.focusPqcMissingInspectionCell({ taskId: 2, itemKey: 'A', field: 'result' })
  assert.equal(missing.value.taskId, 2)
})

test('different choices, returned tasks and signed records cannot overwrite each other', () => {
  const { api, first, patrol, spans, selections } = setup()
  selections['1:A'] = { selectedEquipmentNumber: '旧设备' }
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
  api.editPqcEquipmentCell(patrol, 'select', { target: { value: '5' } })
  assert.equal(selections['1:A'].selectedEquipmentNumber, '旧设备')
  selections['1:A'] = { ...selections['2:A'] }
  patrol.taskOption.returnedSubmission = {}
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
  delete patrol.taskOption.returnedSubmission
  first.taskOption.taskStatus = 'SUBMITTED'
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
  patrol.taskOption.taskStatus = 'CONFIRMED'
  const submitted = number => ({ items: [{ itemCode: 'A', selectedEquipmentNumber: number }] })
  first.taskOption.submittedInspection = submitted('A1')
  patrol.taskOption.submittedInspection = submitted('A2')
  assert.deepEqual(spans('pqc-equipment'), [1, 1, 1])
  patrol.taskOption.submittedInspection = submitted('A1')
  assert.deepEqual(spans('pqc-equipment'), [2, 0, 1])
})
