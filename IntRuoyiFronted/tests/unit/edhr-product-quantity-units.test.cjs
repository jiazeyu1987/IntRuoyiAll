const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const ts = require('typescript')

const read = file => fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro', file), 'utf8')
const detail = read('processpool/components/ActiveOrderSubmissionDetailPanel.vue')
const leader = read('processpool/TeamLeaderWorkbenchPage.vue')

test('一线共用选单和抽样依据标明数量单位', () => {
  const panel = read('feedback/FrontlineFixedTemplatePanel.vue')
  assert.ok(panel.includes('label="数量（支）" prop="activeOrder.quantity"'))
  for (const [key, label] of Object.entries({ completed: '已完成', loss: '总损耗', total: '总量' })) {
    assert.ok(panel.includes(`label="${label}（支）" prop="processSummary.${key}"`))
  }
  assert.ok(panel.includes('批量 {{ displayDecimal(activePqcFactsItem.samplingEvidence.totalQuantity) }} 支'))
})

test('历史明细和两处汇总使用支，零值和缺失值不混淆', () => {
  const start = detail.indexOf('const formatIntegerQuantity =')
  const end = detail.indexOf('const formatActiveOrderBatchCodes =', start)
  assert.ok(start >= 0 && end > start)
  const script = ts.transpileModule(detail.slice(start, end), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const format = Function(script + '\nreturn formatProductQuantity')()
  assert.equal(format('2020.00'), '2020 支')
  assert.equal(format(0), '0 支')
  for (const empty of [null, undefined, '']) assert.equal(format(empty), '-')
  for (const key of ['outputQuantity', 'lossQuantity', 'totalQuantity']) {
    assert.equal(detail.split('formatProductQuantity(output.' + key + ')').length - 1, 2)
    assert.ok(detail.includes('formatProductQuantity(productionRecordTotals.' + key + ')'))
    assert.ok(detail.includes('formatProductQuantity(buildProductionRecordTotals(buildProductionRecordRows(process)).' + key + ')'))
  }
  assert.ok(read('edhr-batch/BatchRecordHistoryPage.vue').includes('订单生产数量（支）'))
})

test('班长单笔和批量审批沿用报工列表的数量单位，ERP 筛选保留数字', () => {
  assert.ok(leader.includes('formatSubmissionQuantity(reviewEvent?.outputQuantity)'))
  assert.ok(leader.includes('formatPqcQuantitySummary(row) : formatSubmissionQuantity(row.outputQuantity)'))
  assert.ok(leader.includes('formatActiveOrderErpQuantity(row.erpFixedQuantitySnapshot, true)'))
  assert.ok(leader.includes('getValue: (row) => [formatActiveOrderErpQuantity(row.erpFixedQuantitySnapshot)]'))
})
