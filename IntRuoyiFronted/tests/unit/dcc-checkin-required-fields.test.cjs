const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const existing = fs.readFileSync('tests/unit/dcc-browser-checkin-minor-only.test.cjs', 'utf8')
const setup = existing.slice(0, existing.indexOf("test('actual submit always"))
const { stateFor } = new Function('require', setup + '\nreturn { stateFor }')(require)

for (const field of ['changeDescription', 'remark']) {
  for (const value of ['', '   ']) {
    for (const withSource of [false, true]) {
      test(`${field} rejects blank input with source=${withSource}, whitespace=${value.length}`, async () => {
        const { state, calls } = stateFor()
        state.checkinForm[field] = value
        if (!withSource) state.checkinUpload.value = undefined
        await state.exports.submit()
        assert.equal(calls.writes.length, 0)
        assert.deepEqual(calls.errors, [field === 'remark' ? '请输入检入备注。' : '请输入修改说明。'])
      })
    }
  }
}

for (const withSource of [false, true]) {
  test(`both fields permit the original remark with source=${withSource} and trim saved values`, async () => {
    const { state, calls } = stateFor()
    state.checkinForm.changeDescription = '  本次修改说明  '
    state.checkinForm.remark = `  ${state.checkinTarget.value.remark}  `
    if (!withSource) state.checkinUpload.value = undefined
    await state.exports.submit()
    assert.equal(calls.writes.length, 1)
    assert.equal(calls.writes[0][1].changeDescription, '本次修改说明')
    assert.equal(calls.writes[0][1].remark, 'old')
    assert.equal(calls.successes.length, 1)
  })
}
