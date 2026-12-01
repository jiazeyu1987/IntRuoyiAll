const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const component = fs.readFileSync(
  path.join(frontendRoot, 'src/views/mes/pro/route/RouteFlowGraphDesigner.vue'),
  'utf8'
)

const defaultKeysMatch = component.match(
  /const DEFAULT_PROCESS_DETAIL_FIELD_KEYS: ProcessDetailFieldKey\[\] = \[([\s\S]*?)\]\.filter/
)
assert.ok(defaultKeysMatch, '流转关系图必须声明默认左侧配置 item 列表')
assert.ok(
  !defaultKeysMatch[1].includes("'batchRecordFormNames'"),
  '批记录表单不再作为默认左侧配置项显示'
)

assert.ok(
  component.includes("key: 'batchRecordFormNames'") &&
    component.includes("label: getRouteProcessSettingColumnLabel('batchRecordFormNames', '批记录表单')"),
  '批记录表单必须保留独立字段定义'
)
assert.ok(
  component.includes("key: 'formSlots'") &&
    component.includes("label: getRouteProcessSettingColumnLabel('formSlots', '表单槽位')"),
  '表单槽位必须继续保留为独立字段，不能替代批记录表单'
)

const hiddenKeysMatch = component.match(
  /const PROCESS_DETAIL_HIDDEN_FIELD_KEYS = new Set<RouteProcessSettingColumnKey>\(\[([\s\S]*?)\]\)/
)
assert.ok(hiddenKeysMatch, '流转关系图必须声明隐藏配置项集合')
for (const key of ['batchRecordFormNames', 'formSlots']) {
  assert.ok(hiddenKeysMatch[1].includes(`'${key}'`), `${key} 必须隐藏`)
}
assert.match(
  component,
  /const PROCESS_DETAIL_FIELD_KEYS[\s\S]*!PROCESS_DETAIL_HIDDEN_FIELD_KEYS.has\(key\)/,
  '默认配置、已保存配置和添加下拉必须排除隐藏字段'
)
assert.match(
  component,
  /const selectedProcessDetailFields = computed\([\s\S]*?\.filter\(\(key\) => !PROCESS_DETAIL_HIDDEN_FIELD_KEYS.has\(key as RouteProcessSettingColumnKey\)\)/,
  '只读显示全部字段时也必须排除隐藏配置项'
)

console.log('PASS: MES route flow batch record item restore static contract')
