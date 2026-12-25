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
const pickerStart = source.indexOf('v-if="activePicker && (isPqcMode || activePicker !== \'employee\')"')
const pickerEnd = source.indexOf('</section>', pickerStart)
assert.ok(pickerStart >= 0 && pickerEnd > pickerStart, 'Production and PQC must share the order picker.')
const picker = source.slice(pickerStart, pickerEnd)
assert.match(picker, /<UnifiedListTemplate[\s\S]*:rows="pickerOptions"/)
assert.ok(picker.includes('mes.pro.feedback.pqc-order-picker'))
assert.ok(picker.includes('mes.pro.feedback.production-order-picker'))
assert.match(picker, /<el-table[\s\S]*height="100%"/)
assert.match(picker, /:current-row-key="pickerOptions.find\(\(option\) => option.active\)\?\.key"/)
assert.match(picker, /<el-table-column\s+v-if="isPqcMode"\s+label="生产进度"\s+prop="activeOrder.productionProgressPercent"[\s\S]*?<PqcProductionProgress\s+:key="row.activeOrder.activeOrderId"\s+:order="row.activeOrder"/)
assert.match(picker, /:label="isPqcMode \? '检验进度' : '生产进度'"\s+:prop="isPqcMode \? 'activeOrder.inspectionProgressPercent' : 'activeOrder.productionProgressPercent'"/)
assert.match(styles, /\.frontline-picker--production-order \{[\s\S]*position: fixed;/)
assert.match(styles, /\.frontline-picker__card \{[\s\S]*height: min\(760px, calc\(100dvh - 64px\)\);/)
assert.match(styles, /\.frontline-picker__heading \.frontline-picker__close \{[\s\S]*height: 32px;/)
assert.doesNotMatch(styles, /\.frontline-picker--production-order \.frontline-picker__options/)
console.log('PASS: production and PQC share a paginated order table with compact controls')
