const assert = require('assert')
const fs = require('fs')
const path = require('path')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/scheduleorder/index.vue'), 'utf8')
const options = Function('return ' + source.match(/const scheduleOrderExportColumnOptions = (\[[\s\S]*?\n\])/)[1])()
const mapping = Function('return ' + source.match(/const scheduleOrderExportTableKeys: Record<string, string> = (\{[\s\S]*?\n\})/)[1])()
const body = source.match(/const openScheduleOrderExportDialog = \(\) => \{([\s\S]*?)\n\}/)[1]
function open(columns, previous = ['productName']) {
  const selected = { value: previous }, visible = { value: false }, warnings = []
  Function('scheduleOrderColumns', 'scheduleOrderExportColumns', 'scheduleOrderExportVisible', 'scheduleOrderExportColumnOptions', 'scheduleOrderExportTableKeys', 'message', body)(
    { value: columns }, selected, visible, options, mapping, { warning: text => warnings.push(text) }
  )
  return { selected: selected.value, visible: visible.value, warnings }
}
const partial = open([
  { key: 'code', visible: true },
  { key: 'productCode', visible: false },
  { key: 'progressPercent', visible: true },
  { key: 'productionMaterialList', visible: true },
  { key: 'operation', visible: true, business: false },
  { key: 'createTime', visible: true, business: false }
])
assert.deepStrictEqual(partial.selected, ['code', 'quantityProgress', 'productionMaterialListSummary'])
assert.equal(partial.visible, true)
assert.deepStrictEqual(partial.warnings, [])
const empty = open([{ key: 'operation', visible: true, business: false }])
assert.deepStrictEqual(empty.selected, [])
assert.equal(empty.visible, false)
assert.equal(empty.warnings.length, 1)
assert.match(empty.warnings[0], /没有可导出的可见业务列/)
assert.deepStrictEqual(open(options.map(c => ({ key: mapping[c.key] ?? c.key, visible: true }))).selected, options.map(c => c.key))
assert.deepStrictEqual(open([{ key: 'productCode', visible: true }], partial.selected).selected, ['productCode'])
assert(options.some(c => c.key === 'productCode'), '隐藏列仍在完整可选项中')
console.log('PASS mes-pro-schedule-order-export-visible-columns')
