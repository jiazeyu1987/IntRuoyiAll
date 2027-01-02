const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const source = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
).replace(/\r\n/g, '\n')

assert.match(source, /data-pqc-inspection-item-table/)
assert.match(source, /:data="pqcRouteInspectionRows"/)
assert.match(source, /aria-label="工艺路线全部工序检验项目"/)
assert.match(source, /<el-form-item label="生产数量">[\s\S]*data-pqc-production-order-quantity[\s\S]*selectedProductionOrderQuantityLabel/)
const tableStart = source.indexOf("<el-table", source.indexOf("data-pqc-inspection-item-table") - 200)
const tableEnd = source.indexOf("</el-table>", tableStart)
const inspectionTable = source.slice(tableStart, tableEnd)
assert.doesNotMatch(inspectionTable, /label="检验日期"|label="操作"/)
const quantityColumnStart = inspectionTable.indexOf('<el-table-column label="检验数量（支）"')
const quantityColumnEnd = inspectionTable.indexOf('</el-table-column>', quantityColumnStart)
const quantityColumn = inspectionTable.slice(inspectionTable.indexOf('<template', quantityColumnStart), quantityColumnEnd)
assert.match(quantityColumn, /getPqcInspectionRowQuantity\(row\)/)
const minimumHint = /<small\s+v-if="row.ruleKey === 'PATROL' && row.taskOption\?\.taskStatus === 'PENDING'"\s+class="frontline-pqc-minimum"[^>]*>[^<]*最少检验 \{\{ getPqcPlannedQuantityForItem\(row.taskOption, row.item.key\) \}\} 支\s*<\/small>/
assert.match(quantityColumn, minimumHint, '巡检下限单独显示计划数量和单位。')
assert.doesNotMatch(quantityColumn.replace(minimumHint, ''), /支|件|个|只|套/, '检验数量只显示数字，不附加单位。')
for (const label of ['检验项目', '检验方法 \/ 标准', '检验数量（支）', '检验结果', '检验设备', '判定', '检验员 \/ 日期']) {
  assert.match(source, new RegExp(`label="${label}"`), `检查列表缺少“${label}”列。`)
}

assert.ok(inspectionTable.includes('label="检验方式"') &&
  inspectionTable.includes('<span>{{ PQC_INSPECTION_RULE_LABELS[row.ruleKey] }}</span>') &&
  !inspectionTable.includes('data-pqc-row-activate') &&
  !inspectionTable.includes('@click="activatePqcInspectionRow(row)"'))
const inspectorColumn = inspectionTable.slice(inspectionTable.indexOf('column-key="pqc-signature"'), inspectionTable.indexOf('label="批准人"'))
assert.match(inspectorColumn, /pqcSignatureGroups.get\(row.rowKey\)\?\.signers[\s\S]*data-pqc-row-signed :class="\{ 'pqc-time-warning': signer\.timeWarning \}">\{\{ signer.name \}\}[\s\S]*signatureRecordSignedAt\(signer.businessOccurredAt, false\)[\s\S]*data-pqc-row-signature/)
assert.doesNotMatch(inspectorColumn, /signer\.at\b|submittedAt|signatureTimeLines/)
assert.match(inspectionTable, /data-pqc-row-inspection-quantity[\s\S]*updatePqcRouteRowInspectionQuantity/)
assert.match(source, /row\.ruleKey === 'FIRST' && row\.item\.firstInspectionQuantity/)
const resultStart = source.indexOf('<el-table-column label="检验结果"')
const resultEnd = source.indexOf('<el-table-column label="检验设备"', resultStart)
assert.ok(resultStart >= 0 && resultEnd > resultStart, '检验项目结果列必须存在。')
const resultColumn = source.slice(resultStart, resultEnd)
assert.match(resultColumn, /data-pqc-bulk-pass/)
assert.match(resultColumn, /data-pqc-bulk-fail/)
assert.match(resultColumn, /FrontlinePqcNumericEntry/)
assert.match(resultColumn, /@update:model-value="updatePqcNumericDraftValues\(row\.item\.key, \$event, row\.taskOption\)"/)
assert.match(resultColumn, /data-pqc-numeric-confirm/)
assert.match(resultColumn, /v-if="row.taskOption && row.isApplicable && !isPqcInspectionRowEditable\(row\) && row.taskOption.taskStatus !== 'CANCELLED'"[^>]*data-pqc-row-result-detail[^>]*@click="openPqcInspectionRowResultDetail\(row\)"/,
  '已签名的适用行应可打开只读详情，取消的任务不显示入口。')
assert.match(source, /updatePqcItemPieceValues\(itemKey, draftValues, taskOption\)/)
assert.doesNotMatch(source, /data-pqc-piece-modal/)
assert.match(inspectionTable, /data-pqc-no-equipment>\{\{ getPqcUnconfiguredEquipmentLabel\(row\) \}\}<\/span>/)
assert.match(source, /data-pqc-item-judgement/)
assert.match(resultColumn, /v-if="getPqcInspectionRowResultSummary\(row\)"\s+data-pqc-item-result-summary\s*>\{\{ getPqcInspectionRowResultSummary\(row\) \}\}/)
assert.match(source, /task\?\.taskStatus === 'SUBMITTED' \|\| task\?\.taskStatus === 'CONFIRMED'[\s\S]*submittedById, submittedByName, submittedAt[\s\S]*time > previous.at[\s\S]*group.signers.set\(submittedById/)
assert.doesNotMatch(inspectionTable, /label="复核员 \/ 日期"/)

const exactSamplesStart = source.indexOf('const getPqcExactPieceValuesForTask = (')
const exactSamplesEnd = source.indexOf('const getPqcExactPieceValuesForSubmit = (', exactSamplesStart)
const exactSamples = source.slice(exactSamplesStart, exactSamplesEnd)
assert.match(exactSamples, /values\.length !== quantity/)
assert.match(exactSamples, /findIndex\(value => !value\)/)
assert.match(exactSamples, /isPqcNumericValue\(value, item\.standardPrecision\)/)
assert.match(inspectionTable, /data-pqc-row-signature/)
assert.match(source, /data-pqc-batch-signature-submit/)
assert.match(source, /data-pqc-signature-dialog/)

console.log('PASS: eDHR frontline PQC inspection form contract')
