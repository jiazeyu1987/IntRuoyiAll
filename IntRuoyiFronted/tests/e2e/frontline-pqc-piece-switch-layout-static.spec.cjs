const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const panelPath = path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const source = fs.readFileSync(panelPath, 'utf8').replace(/\r\n/g, '\n')
const numericEntry = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlinePqcNumericEntry.vue'),
  'utf8'
).replace(/\r\n/g, '\n')

assert.doesNotMatch(source, /data-pqc-piece-modal|frontline-pqc-piece-dialog/)
assert.match(source, /data-pqc-inspection-item-table/)
const tableStart = source.indexOf("<el-table", source.indexOf("data-pqc-inspection-item-table") - 200)
const tableEnd = source.indexOf("</el-table>", tableStart)
const inspectionTable = source.slice(tableStart, tableEnd)
assert.doesNotMatch(inspectionTable, /<el-table-column label="检验日期"|<el-table-column label="操作"/)
assert.match(source, /<el-table-column label="检验项目"/)
assert.match(source, /<el-table-column label="检验数量"/)
assert.match(source, /<el-table-column label="检验结果"/)
assert.match(source, /<el-table-column label="判定"/)
assert.match(source, /<el-table-column label="检验员 \/ 日期"/)
assert.match(source, /<el-table-column label="批准人"[\s\S]*data-pqc-row-review-signature/)

const resultCell = source.slice(source.indexOf('<el-table-column label="检验结果"'), source.indexOf('<el-table-column label="检验设备"'))
assert.match(resultCell, /data-pqc-bulk-pass[\s\S]*selectPqcInspectionRowResult\(row, '合格'\)/)
assert.match(resultCell, /data-pqc-bulk-fail[\s\S]*selectPqcInspectionRowResult\(row, '不合格'\)/)
assert.match(resultCell, /data-pqc-numeric-open/)
assert.match(resultCell, /<FrontlinePqcNumericEntry[\s\S]*initial-mode="table"[\s\S]*:autofocus="false"/)
assert.match(resultCell, /@update:model-value="updatePqcNumericDraftValues\(row\.item\.key, \$event, row\.taskOption\)"/)
assert.match(source, /data-pqc-no-equipment>目测<\/span>/)

assert.match(numericEntry, /initialMode\?: 'continuous' \| 'paste' \| 'table'/)
assert.match(numericEntry, /autofocus\?: boolean/)
assert.match(numericEntry, /if \(props\.autofocus !== false\) locateMissing\(\)/)
assert.doesNotMatch(numericEntry, /数据暂存在本次填写中，点击“完成”保留/)

console.log('PASS: PQC standard inspection list and inline measurement entry contract')
