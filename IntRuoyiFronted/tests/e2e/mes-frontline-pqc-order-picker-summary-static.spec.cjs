const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const source = fs
  .readFileSync(path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
  .replace(/\r\n/g, '\n')

const styles = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/frontlineFixedTemplate.scss'), 'utf8'
)
const pickerStart = source.indexOf('v-if="activePicker && (isPqcMode || activePicker === \'order\')"')
const pickerEnd = source.indexOf('</section>', pickerStart)
assert.ok(pickerStart >= 0 && pickerEnd > pickerStart, 'Shared order picker must exist.')
const picker = source.slice(pickerStart, pickerEnd)
for (const column of ['生产订单号', '批次号', '产品', '数量', '操作']) {
  assert.ok(picker.includes(`<el-table-column label="${column}"`), `Missing order column: ${column}`)
}
for (const field of ['workOrderCode', 'batchCode', 'productName', 'quantity']) {
  assert.ok(picker.includes(`row.activeOrder.${field}`), `Order column must use real ${field}`)
}
assert.match(source, /if \(activePicker\.value === 'order'\) \{[\s\S]*filteredActiveOrderOptions\.value\.map\(\(order\) => \(\{[\s\S]*activeOrder: order/)
assert.match(picker, /:disabled="row.activeOrder.readBlocked"/)
assert.match(picker, /:title="row.activeOrder.readBlockReason"/)
assert.match(picker, /@click="row.onClick\(\)"/)
assert.match(styles, /\.frontline-picker__order-cell \{[\s\S]*?white-space: normal;[\s\S]*?overflow-wrap: anywhere;/)
console.log('PASS: order table preserves real summary fields, blocked status and full wrapped text')
