const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const read = (relativePath) =>
  fs.readFileSync(path.join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const apiSource = read('src/api/mes/pro/feedback/index.ts')
const panelSource = read('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const contextSource = read('src/views/mes/pro/feedback/frontlineDeviceEmployeeContext.ts')
const backendRespSource = read(
  '../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/feedback/vo/frontline/MesFrontlinePqcProcessRespVO.java'
)
const backendServiceSource = read(
  '../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java'
)
const pieceMapperSource = read(
  '../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/processpool/pqc/MesPqcInspectionPieceDetailMapper.java'
)

assert.match(
  backendRespSource,
  /private Long lastSelectedEquipmentId;[\s\S]*private String lastSelectedEquipmentNumber;/,
  'PQC process response item must expose the current employee last-selected equipment.'
)
assert.match(
  apiSource,
  /lastSelectedEquipmentId\?: number[\s\S]*lastSelectedEquipmentNumber\?: string/,
  'PQC frontend API item contract must include last-selected equipment fields.'
)
assert.match(
  pieceMapperSource,
  /selectLatestSelectedEquipmentByActualEmployeeAndItemCode/,
  'Backend must query the latest selected equipment by actual employee and inspection item.'
)
assert.match(
  pieceMapperSource,
  /e\.actual_employee_id = #\{actualEmployeeId\}[\s\S]*d\.item_code = #\{itemCode\}/,
  'Latest equipment query must be scoped by actual employee and inspection item code.'
)
assert.match(
  backendServiceSource,
  /applyLastSelectedEquipmentDefaults\(/,
  'PQC process response assembly must apply last selected equipment defaults.'
)
assert.match(
  backendServiceSource,
  /requirePqcEmployee\(loginUserId, actualEmployeeId\)/,
  'Last equipment default lookup must verify the requested actual PQC employee.'
)
assert.match(
  panelSource,
  /lastSelectedEquipmentId\?: number[\s\S]*lastSelectedEquipmentNumber\?: string/,
  'PQC local item model must preserve last-selected equipment fields.'
)
assert.match(
  panelSource,
  /applyPqcItemEquipmentDefaults\(/,
  'PQC page must initialize equipment for the current task.'
)
assert.match(
  panelSource,
  /const selectionUserId = currentLoginUserId\.value[\s\S]*selectFrontlinePqcActiveOrder\(\s*deviceState,\s*activeOrder,\s*selectionUserId\s*\)/,
  'Initial PQC active-order loading must pass the current login employee to load defaults.'
)
assert.match(
  contextSource,
  /selectFrontlinePqcActiveOrder = async[\s\S]{0,700}invalidateFrontlinePqcProcessCacheForActiveOrder\(state, activeOrder\.activeOrderId\)/,
  'Selecting a PQC active order must invalidate old tenant equipment options before loading.'
)
const { loadPanelFunctions } = require('./frontline-production-panel.cjs')
const item = {
  key: 'A',
  equipmentOptions: [
    { equipmentId: 1, equipmentNumber: 'E1' },
    { equipmentId: 2, equipmentNumber: 'E2' }
  ]
}
for (const [initial, returnedSubmission, expected] of [
  [{}, undefined, { selectedEquipmentId: 1, selectedEquipmentNumber: 'E1' }],
  [{ equipmentSelectionExplicit: true }, undefined, { equipmentSelectionExplicit: true }],
  [
    { selectedEquipmentId: 2, selectedEquipmentNumber: 'E2' },
    undefined,
    { selectedEquipmentId: 2, selectedEquipmentNumber: 'E2' }
  ],
  [{ selectedEquipmentNumber: '目测' }, undefined, { selectedEquipmentNumber: '目测' }],
  [{}, {}, {}]
]) {
  const task = { returnedSubmission }
  const { applyPqcItemEquipmentDefaults } = loadPanelFunctions(
    ['getUniquePqcEquipmentOptions', 'applyPqcItemEquipmentDefaults'],
    {
      getPqcItemSelection: (key, option) => {
        assert.equal(key, item.key)
        assert.equal(option, task)
        return initial
      }
    }
  )
  applyPqcItemEquipmentDefaults([item], task)
  assert.deepEqual(initial, expected)
}
