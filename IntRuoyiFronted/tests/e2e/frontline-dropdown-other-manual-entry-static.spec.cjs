const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const source = fs
  .readFileSync(
    path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
    'utf8'
  )
  .replace(/\r\n/g, '\n')

assert.match(
  source,
  /const FRONTLINE_OTHER_OPTION_VALUE = ['"]__FRONTLINE_OTHER__['"]/,
  '一线下拉框必须使用统一且不可提交的“其他”占位值。'
)
assert.match(
  source,
  /<el-option\s+:label="FRONTLINE_OTHER_OPTION_LABEL"\s+:value="FRONTLINE_OTHER_OPTION_VALUE"\s*\/>/,
  '生产设备枚举参数下拉框末尾必须提供“其他（手动输入）”。'
)
assert.match(
  source,
  /<el-select[\s\S]*?data-frontline-select-parameter[\s\S]*?placeholder="请选择"/,
  '生产设备枚举参数下拉框的空值提示必须显示“请选择”。'
)
assert.match(
  source,
  /placeholder="请输入"[\s\S]*data-frontline-production-select-custom-input[\s\S]*updateProductionDeviceCustomParameter/,
  '生产设备枚举参数选择其他后必须显示并保存手工输入。'
)
assert.match(
  source,
  /updateProductionDeviceSelectParameter[\s\S]*value === FRONTLINE_OTHER_OPTION_VALUE/,
  '生产下拉框必须显式处理“其他”模式。'
)
assert.match(
  source,
  /<option\s+v-if="!row.taskOption\?\.returnedSubmission"\s+:value="FRONTLINE_OTHER_OPTION_VALUE">\{\{ FRONTLINE_OTHER_OPTION_LABEL \}\}<\/option>/,
  'PQC 检验设备下拉框末尾必须提供“其他（手动输入）”。'
)
assert.match(
  source,
  /data-pqc-custom-equipment-input[\s\S]*updatePqcCustomEquipmentText/,
  'PQC 选择其他后必须显示手工设备输入框。'
)
assert.match(
  source,
  /const isPqcCustomEquipmentSelection[\s\S]*!selection\.selectedEquipmentId[\s\S]*selectedEquipmentNumber/,
  'PQC 手工设备必须使用空设备 ID 和非空设备文本表达。'
)

const { loadPanelFunctions } = require('./frontline-production-panel.cjs')
const device = { equipmentId: 7, equipmentNumber: 'E7' }
const item = { key: 'A', label: '外观', equipmentOptions: [device] }
const task = { pqcTaskId: 42, inspectionItems: [item] }
const selection = {}
const api = loadPanelFunctions(
  [
    'FRONTLINE_OTHER_OPTION_VALUE',
    'hasPqcEquipmentOptions',
    'hasCompletedPqcEquipmentSelection',
    'findPqcMissingInspectionCell',
    'assertPqcItemEquipmentSelection',
    'updatePqcCustomEquipmentText'
  ],
  {
    getPqcItemSelection: (key, option) => {
      assert.equal(key, item.key)
      assert.equal(option, task)
      return selection
    },
    mapPqcInspectionItem: (row) => row,
    pqcEmptyInspectionQuantities: new Set(),
    getPqcInspectionQuantityForItem: () => 1,
    getPqcDisplayedPieceValues: () => ['合格'],
    payloadLoading: { value: false },
    pqcSubmitResultUncertain: { value: false },
    markPqcTaskTouched: () => {}
  }
)
for (const value of ['', '   ', api.FRONTLINE_OTHER_OPTION_VALUE]) {
  api.updatePqcCustomEquipmentText(item.key, { target: { value } }, task)
  assert.equal(api.findPqcMissingInspectionCell(task)?.field, 'equipment')
  assert.throws(() => api.assertPqcItemEquipmentSelection(item, task), /未选择检验设备/)
}
for (const value of ['目测', ' 量具A ']) {
  api.updatePqcCustomEquipmentText(item.key, { target: { value } }, task)
  assert.equal(api.findPqcMissingInspectionCell(task), undefined)
  assert.equal(api.assertPqcItemEquipmentSelection(item, task).customEquipmentText, value.trim())
}
Object.assign(selection, { selectedEquipmentId: 7, selectedEquipmentNumber: 'E7' })
assert.equal(api.findPqcMissingInspectionCell(task), undefined)
assert.equal(api.assertPqcItemEquipmentSelection(item, task).selectedOption, device)
item.equipmentOptions = []
assert.throws(() => api.assertPqcItemEquipmentSelection(item, task), /未配置检验设备/)
Object.assign(selection, { selectedEquipmentId: undefined, selectedEquipmentNumber: undefined })
assert.equal(api.findPqcMissingInspectionCell(task), undefined)
assert.equal(api.assertPqcItemEquipmentSelection(item, task).selectedOption, undefined)
