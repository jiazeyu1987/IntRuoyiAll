const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const source = fs.readFileSync(
  path.join(process.cwd(), 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
).replace(/\r\n/g, '\n')

const resultStart = source.indexOf('<el-table-column label="检验结果"')
const resultEnd = source.indexOf('<el-table-column label="检验设备"', resultStart)
assert.ok(resultStart >= 0 && resultEnd > resultStart, '检验结果列必须存在')
const resultColumn = source.slice(resultStart, resultEnd)
assert.match(resultColumn, /v-if="isPqcInspectionRowEditable\(row\)"/, '每个可编辑检验行都要显示结果选择')
assert.match(resultColumn, /@click="selectPqcInspectionRowResult\(row, '合格'\)"/)
assert.match(resultColumn, /@click="selectPqcInspectionRowResult\(row, '不合格'\)"/)
assert.match(source, /const isPqcInspectionRowEditable = \(row: PqcRouteInspectionRow\) =>[\s\S]*row\.taskOption && row\.item\.type === 'choice'[\s\S]*'SUBMITTED', 'CONFIRMED', 'CANCELLED'/)

const handlerStart = source.indexOf('const selectPqcInspectionRowResult = async (')
const handlerEnd = source.indexOf('const signPqcInspectionRow =', handlerStart)
assert.ok(handlerStart >= 0 && handlerEnd > handlerStart, '行结果选择处理器必须存在')
const handler = source.slice(handlerStart, handlerEnd)
assert.match(handler, /await activatePqcInspectionRow\(row\)/, '选择结果前必须激活被点击的行任务')
assert.match(handler, /activePqcTaskOptionId\.value !== row\.taskOption\?\.pqcTaskId/, '必须确认激活的是被点击行的任务')
assert.match(handler, /applyPqcBulkChoice\(row\.item\.key, result, row\.taskOption\)/, '结果只能写入当前行任务及检验项目')

console.log('PASS: PQC row results are selectable and task-scoped')
