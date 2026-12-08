const fs = require('node:fs')
const assert = require('node:assert/strict')
const ts = require('typescript')
const vm = require('node:vm')
const source = fs.readFileSync('src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue', 'utf8')
const extract = (start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)))
const code = extract('const toNumberOrUndefined =', 'const sumProductionRecordQuantities') + extract('const buildProductionRecordTotals =', 'const productionRecordTotals =')
const context = {}
vm.runInNewContext(ts.transpile(code + '\nglobalThis.calculate = buildProductionRecordTotals'), context)
const result = context.calculate([
  { reviewStatus: 'APPROVED', outputQuantity: 7, lossQuantity: 2, totalQuantity: 9 },
  { reviewStatus: 'PENDING', outputQuantity: 11, lossQuantity: 3, totalQuantity: 14 },
  { reviewStatus: 'REJECTED', outputQuantity: 13, lossQuantity: 5, totalQuantity: 18 },
  { outputQuantity: 17, lossQuantity: 7, totalQuantity: 24 }
])
assert.equal(result.outputQuantity, 48)
assert.equal(result.lossQuantity, 17)
assert.equal(result.approvedOutputQuantity, 7)
assert.equal(result.approvedLossQuantity, 2)
assert.equal(result.totalQuantity, 65)
console.log('PASS: submitted totals retain all records; approved output and loss exclude pending, rejected and unknown states')
