const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { compile, createSSRApp } = require('vue')
const { renderToString } = require('vue/server-renderer')

const read = (name) => fs.readFileSync(path.join(__dirname, 'components', name), 'utf8')
const { outputText } = ts.transpileModule(read('activeOrderSummaryReportReview.ts'), {
  compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
})
const reviewLines = new Function('exports', outputText + '\nreturn exports.summaryReportReviewLines')({})
const processRow = (submittedQuantity, submissions) => ({
  submittedQuantity, submissionCount: submissions.length, submissions
})
const approved = (submittedQuantity) => ({ submittedQuantity, reviewStatus: 'APPROVED' })

test('左右工序总量计入已通过的报工，不额外显示复核通过分项', async () => {
  const left = processRow('11.000000', [
    { ...approved('10.000000'), originalOutputQuantity: 25, currentOutputQuantity: 15,
      materials: [20, 30, 10].map(outputQuantity => ({ outputQuantity })) },
    { submittedQuantity: 1, eventId: 329476 }
  ])
  left.requiredQuantity = 8
  const right = processRow(4, [approved(4)])
  const panel = read('ActiveOrderSubmissionDetailPanel.vue')
  assert.match(panel, /reviewQuantityLines: summaryReportReviewLines\(process\)/)
  const table = panel.match(/<table\b[^>]*data-active-order-summary-process-personnel-table[^>]*>[\s\S]*?<\/table>/)[0]
  const row = process => ({ submittedQuantityText: String(Number(process.submittedQuantity)), reviewQuantityLines: reviewLines(process) })
  const html = await renderToString(createSSRApp({
    render: compile(table),
    setup: () => ({ blankSummaryField: '', summaryProcessPersonnelPairs: [
      { key: 'pair', left: row(left), right: row(right) }, { key: 'odd', left: row(right) }
    ] })
  }))
  const cells = [...html.matchAll(/<td data-active-order-summary-process-reported-quantity[^>]*>([\s\S]*?)<\/td>/g)]
  assert.deepEqual(cells.map(cell => cell[1].replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()),
    ['11 未见批准记录 1', '4', '4', ''])
  assert.doesNotMatch(html, /报工总数量按本单分配量统计|不代表完工批准产量/)
})

test('待复核、驳回、缺记录和未知状态分开显示，不推断批准或拒绝', () => {
  assert.deepEqual(reviewLines(processRow(15, [
    { submittedQuantity: 1, reviewStatus: 'PENDING' },
    { submittedQuantity: 2, reviewStatus: 'PENDING_REVIEW' },
    { submittedQuantity: 3, reviewStatus: 'REJECTED' },
    { submittedQuantity: 4, reviewStatus: null },
    { submittedQuantity: 5, reviewStatus: 'OTHER' }
  ])), ['待复核 3', '已驳回 3', '未见批准记录 4', '复核状态未知 5'])
})

test('按分配精度合计，先核对再展示，不逐笔取整', () => {
  assert.deepEqual(reviewLines(processRow('0.300000', [approved(0.1), approved('0.2')])),
    ['取整前 0.3'])
  assert.deepEqual(reviewLines(processRow(0, [])), [])
})

test('单独报损不增加产量，未报损的零分配仍不可计入', () => {
  const loss = { ...approved('0.000000'), originalOutputQuantity: 0, originalLossQuantity: 2 }
  assert.deepEqual(reviewLines(processRow(0, [loss])), [])
  assert.deepEqual(reviewLines(processRow(11023, [loss, approved(11023)])), [])
  assert.deepEqual(reviewLines(processRow(11025, [loss, approved(11023)])), ['报工明细与总量不符'])
  for (const change of [{ originalOutputQuantity: 1 }, { originalLossQuantity: 0 }, { originalLossQuantity: -1 }]) {
    assert.deepEqual(reviewLines(processRow(0, [{ ...loss, ...change }])), ['报工分配量无效'])
  }
})

test('明细缺失、分配量非法或总量不符时不展示推算值', () => {
  assert.deepEqual(reviewLines({ submittedQuantity: 1, submissionCount: 1 }), ['报工明细不完整'])
  assert.deepEqual(reviewLines({ ...processRow(1, [approved(1)]), submissionCount: 2 }), ['报工明细不完整'])
  assert.deepEqual(reviewLines(processRow(11, [approved(10)])), ['报工明细与总量不符'])
  for (const value of [0, -1, '', null, NaN, '0.0000001']) {
    assert.deepEqual(reviewLines(processRow(1, [approved(value)])), ['报工分配量无效'])
  }
  assert.deepEqual(reviewLines(processRow(null, [])), ['报工总量无效'])
})
