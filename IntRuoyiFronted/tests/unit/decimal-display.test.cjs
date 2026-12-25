const assert = require('node:assert/strict')
const { test } = require('node:test')
const { displayDecimal, decimalColumn } = require('../helpers/decimalDisplay.cjs')

test('超过两位才舍入，不给短小数或整数补零', () => {
  for (const [input, expected] of [
    [0, '0'], [5, '5'], [1.2, '1.2'], ['1.20', '1.20'], [1.23, '1.23'],
    [61.666667, '61.67'], [1.005, '1.01'], [-1.005, '-1.01'], [9.999, '10'],
    [-0.0001, '0'], [1e-7, '0'], ['999999999999999999.125', '999999999999999999.13']
  ]) assert.equal(displayDecimal(input), expected)
})

test('空值、单位说明和非数字内容不转换为零', () => {
  assert.equal(displayDecimal(null), '')
  assert.equal(displayDecimal(undefined), '')
  for (const text of ['', '无限大', '未记录', '1.234 mm', 'AW.107.02.01.2006']) {
    assert.equal(displayDecimal(text), text)
  }
})

test('显示精度不影响原始数量', () => {
  const row = Object.freeze({ quantity: 0.000001 })
  assert.equal(decimalColumn(row, {}, row.quantity), '0')
  assert.equal(row.quantity, 0.000001)
})
