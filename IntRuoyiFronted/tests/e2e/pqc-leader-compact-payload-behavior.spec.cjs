const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8').replace(/\r\n/g, '\n')
const helpers = source.slice(source.indexOf('const parsePqcOriginalPayload ='),
  source.indexOf('const normalizeProductionParameterStatus ='))
const resolver = source.slice(source.indexOf('const resolvePqcItemSnapshotDetails ='),
  source.indexOf('const pagedPqcDetailRows ='))
const quantities = source.slice(source.indexOf('const formatSubmissionQuantity ='),
  source.indexOf('const resolveSubmissionLossQuantityValue ='))
const inspectionType = source.slice(source.indexOf('const resolvePqcInspectionTypeText ='),
  source.indexOf('const resolveSubmissionReviewStatusText ='))
const context = {
  displayDecimal: require('../helpers/decimalDisplay.cjs').displayDecimal,
  parseExactIntegerJson: JSON.parse,
  isRecord: value => value !== null && typeof value === 'object' && !Array.isArray(value),
  activeLeaderTab: { value: 'PQC' }, isPqcFormHistoryTab: { value: false },
  computed: getter => ({ get value() { return getter() } }), submissionList: { value: [] }, detail: {}, console
}
vm.createContext(context)
vm.runInContext(ts.transpileModule(helpers + resolver + quantities + inspectionType + `
globalThis.resolveItems = resolvePqcItemSnapshotDetails
globalThis.displayItems = resolvePqcInspectionItemItems
globalThis.sampleSummary = resolvePqcSampleSummary
Object.assign(globalThis, { submissionTableRows, submissionCellSpan, submissionTableRowKey,
  pqcDetailRows, pqcDetailProductionQuantity, missingPqcSubmissions,
  resolveSubmissionCompletionQuantity, resolvePqcListJudgement, isSubmissionHead, submissionEvent, formatPqcQuantitySummary })
`, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)
const snapshot = (code, loss) => JSON.stringify({
  scrapQuantity: loss,
  pqcItemDetails: [{ itemCode: code, itemName: code, selectedEquipmentNumber: 'EQ-1',
    standardText: '10±1', inspectionMethod: '实测', sampleValues: ['9.5', '10.0'], itemResult: 'PASS' }]
})
const first = snapshot('A', 1)
const second = snapshot('B', 2)
const single = context.resolveItems({ originalPayloadJson: first })
assert.deepEqual(JSON.parse(JSON.stringify(single)), JSON.parse(JSON.stringify(context.resolveItems({
  originalPayloadJson: first, groupedOriginalPayloadJsons: [first]
}))), 'Single-member display must remain identical without a duplicate snapshot')
const grouped = context.resolveItems({ originalPayloadJson: first, groupedOriginalPayloadJsons: [first, second] })
assert.equal(grouped.length, 2)
assert.equal(grouped[0].itemCode, 'A')
assert.equal(grouped[1].itemCode, 'B')
assert.equal(grouped[1].lossQuantity, 2)
assert.equal(grouped[1].selectedEquipmentNumber, 'EQ-1')
assert.equal(grouped[1].standardText, '10±1')
assert.equal(grouped[1].inspectionMethod, '实测')
assert.equal(grouped[1].sampleValues.join(','), '9.5,10.0')
assert.equal(grouped[1].itemResult, 'PASS')
console.log('PASS compact PQC snapshots preserve single/group detail fields and measured values')

const fill = JSON.stringify({
  selectedProcess: { inspectionItems: [
    { itemCode: 'Z', itemName: '外观' },
    { itemCode: 'A', itemName: '撤压' },
    { itemCode: 'B', itemName: '无跳压' },
    { itemCode: 'C', itemName: '其他任务项目' }
  ] },
  pqcItemDetails: [
    { itemCode: 'A', itemName: '明细名称', resultType: 'NUMERIC', sampleValues: ['1', '2'] },
    { itemCode: 'B', itemName: '无跳压' },
    { itemCode: 'Z', itemName: '外观' }
  ]
})
const filledRow = { originalPayloadJson: fill }
const names = row => Array.from(context.displayItems(row), item => item.displayItemName)
assert.deepEqual(names(filledRow), ['外观', '撤压', '无跳压'], '按编码匹配填报名称和顺序，不带入未提交项目')
assert.equal(context.sampleSummary(filledRow), '撤压：2 个数据', '结果摘要与项目名称、样本对应')
assert.equal(context.resolveItems(filledRow)[0].itemName, '明细名称', '不改变原始检验明细')
const another = JSON.stringify({
  selectedProcess: { inspectionItems: [{ itemCode: 'Z', itemName: '光固旋转接头 / 外观' }] },
  pqcItemDetails: [{ itemCode: 'Z' }]
})
assert.deepEqual(names({ originalPayloadJson: fill, groupedOriginalPayloadJsons: [fill, another] }),
  ['外观', '撤压', '无跳压', '光固旋转接头 / 外观'], '不同任务的同编码项目各自匹配，不重复显示汇总行')
assert.deepEqual(names({ originalPayloadJson: JSON.stringify({
  selectedProcess: { inspectionItems: [{ itemCode: 'X', itemName: ' ' }] },
  pqcItemDetails: [{ itemCode: 'X' }, { itemCode: 'Y' }]
}) }), ['未配置检验项目名称', '检验项目与填报记录不匹配'], '不能将内部编码或其他项目名称当作填报名')
assert.deepEqual(names({ originalPayloadJson: JSON.stringify({
  pqcItemDetails: [{ itemCode: 'X', itemName: '正式明细项目' }]
}) }), ['正式明细项目'])
console.log('PASS PQC leader display follows the submitted task names and order')

const projects = ['光固旋转接头 / 外观', '光固旋转接头 / 牢固度', '光固压力表 / 外观', '光固压力表 / 牢固度', '光固压力表 / 扭力值']
const inspectionItems = projects.map((itemName, index) => ({ itemName, itemCode: `P${index}` }))
const task = (id, inspectionType, counts) => ({
  id, inspectionType, roundNo: 1, pqcResult: 'FAILURE',
  originalPayloadJson: JSON.stringify({
    inspectionType, roundNo: 1, actualInspectionQuantity: counts[0], scrapQuantity: id,
    selectedProcess: { inspectionItems },
    pqcItemDetails: inspectionItems.map(({ itemCode }, index) => ({
      itemCode, judgement: index === 1 ? 'FAILURE' : 'SUCCESS', resultType: 'BOOLEAN',
      sampleValues: Array.from({ length: counts[index] }, (_, i) => index === 1 && !i ? '不合格' : '合格')
    })).reverse()
  })
})
const patrol = task(2, 'PATROL', [125, 32, 125, 32, 32])
const initial = task(1, 'FIRST', [13, 5, 13, 5, 5])
const submissions = [patrol, initial]
const submitted = (row, total) => ({
  ...row, actualEmployeeUserName: '检验员' + row.id, submittedAt: row.id,
  originalPayloadJson: JSON.stringify({ ...JSON.parse(row.originalPayloadJson), inspectionTotal: total })
})
context.detail.value = {
  ...patrol,
  pqcProcessSubmissions: [submitted(initial, 1800), submitted(patrol, 1800),
    submitted({ ...patrol, id: 3, roundNo: 2 }, 900)]
}
const processRows = Array.from(context.pqcDetailRows.value)
assert.equal(processRows.length, 15, 'Show every task without duplicating the selected snapshot')
assert.equal(context.pqcDetailProductionQuantity.value, '1800 支、900 支')
assert.deepEqual(processRows.filter(row => row.itemCode === 'P0').map(row =>
  [row.inspectionType, row.roundNo, row.actualEmployeeUserName, row.submittedAt,
    row.inspectionTotal, row.submittedSampleCount, row.lossQuantity]), [
  ['FIRST', 1, '检验员1', 1, 1800, 13, 1],
  ['PATROL', 1, '检验员2', 2, 1800, 125, 2],
  ['PATROL', 2, '检验员3', 3, 900, 125, 2]
])
context.detail.value.pqcProcessSubmissions.push({ id: 4, originalPayloadJson: '{}' })
assert.deepEqual(Array.from(context.missingPqcSubmissions.value), [4])
const detailTab = source.slice(source.indexOf('data-pqc-leader-detail-tab'), source.indexOf('</ContentWrap>', source.indexOf('data-pqc-leader-detail-tab')))
assert.match(detailTab, /<PqcInspectionReviewTable\s+:detail="detail"/)
assert.match(detailTab, /label="生产数量"[\s\S]*pqcDetailProductionQuantity/)
const reviewTable = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/PqcInspectionReviewTable.vue'), 'utf8')
assert.match(reviewTable, /row.inspectionTotal/)
assert.match(reviewTable, /<FrontlinePqcSampleResults/)
context.submissionList.value = submissions
const rows = Array.from(context.submissionTableRows.value)
assert.equal(rows.length, 10)
assert.equal(new Set(rows.map(context.submissionTableRowKey)).size, 10)
assert.deepEqual(rows.map(r => r.pqcLine.item.displayItemName), [...projects, ...projects])
assert.deepEqual(rows.map(context.resolveSubmissionCompletionQuantity),
  [125, 32, 125, 32, 32, 13, 5, 13, 5, 5].map(n => `${n} 支`))
assert.equal(context.resolvePqcListJudgement(rows[0]), 'SUCCESS', '整次提交不合格不改变其他项目的正式判定')
assert.equal(context.resolvePqcListJudgement(rows[1]), 'FAILURE')
assert.equal(context.sampleSummary(rows[1]), '（1/32 支）')
assert.equal(context.sampleSummary(rows[0]), '')
assert.ok(context.formatPqcQuantitySummary(initial).includes('光固压力表 / 扭力值：5 支'))
const span = (row, property) => context.submissionCellSpan({ row, column: { property } }).rowspan
for (const prop of ['inspectionItems', 'completionQuantity', 'pqcResult']) {
  assert.ok(rows.every(row => span(row, prop) === 1))
}
for (const prop of [undefined, 'operation', 'lossQuantity', 'inspectionTask']) {
  assert.deepEqual(rows.map(row => span(row, prop)), [5, 0, 0, 0, 0, 5, 0, 0, 0, 0])
}
assert.deepEqual(rows.filter(context.isSubmissionHead).map(context.submissionEvent), submissions)
context.submissionList.value = [{ ...patrol, groupedOriginalPayloadJsons: submissions.map(s => s.originalPayloadJson) }]
const members = Array.from(context.submissionTableRows.value)
assert.equal(members.length, 10)
assert.equal(members[5].inspectionType, 'FIRST')
assert.equal(context.displayItems(context.submissionList.value[0])[5].inspectionType, 'FIRST')
assert.ok(context.formatPqcQuantitySummary(context.submissionList.value[0]).includes('首检 光固旋转接头 / 牢固度：5 支'))
assert.equal(members[5].pqcLine.lossQuantity, 1)
assert.equal(span(members[5], 'lossQuantity'), 5)
assert.equal(span(members[0], 'operation'), 10)
assert.equal(members.filter(context.isSubmissionHead).length, 1)
context.submissionList.value = [{ id: 3, pqcResult: 'SUCCESS', originalPayloadJson: JSON.stringify({
  actualInspectionQuantity: 125, pqcItemDetails: [{ itemCode: 'Z', sampleValues: [] }, { itemCode: 'A', measuredValue: '10' }]
}) }, { id: 4, originalPayloadJson: '{"actualInspectionQuantity":13}' }]
const [empty, noSamples, missing] = context.submissionTableRows.value
assert.equal(context.resolveSubmissionCompletionQuantity(empty), '未取得样本')
assert.equal(context.resolvePqcListJudgement(empty), undefined)
assert.equal(context.resolveSubmissionCompletionQuantity(noSamples), '未取得样本')
assert.equal(context.resolveSubmissionCompletionQuantity(missing), '缺少检验项目明细')
assert.equal(context.submissionTableRows.value.filter(row => row.pqcLine?.item).length, 2)
context.submissionList.value = submissions
context.isPqcFormHistoryTab.value = true
assert.equal(context.submissionTableRows.value, submissions)
context.isPqcFormHistoryTab.value = false
context.activeLeaderTab.value = 'PRODUCTION'
assert.equal(context.submissionTableRows.value, submissions)
console.log('PASS PQC管理逐项目显示实际样本数量和判定，复核按提交、损耗按任务')
